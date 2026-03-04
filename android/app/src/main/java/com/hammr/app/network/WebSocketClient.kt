package com.hammr.app.network

import android.util.Log
import com.hammr.app.Settings
import com.hammr.app.model.AttachmentData
import com.hammr.app.model.ClientMessage
import com.hammr.app.model.ConnectionState
import com.hammr.app.model.ServerMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

/**
 * WebSocket client for communicating with the Claude Code bridge server.
 * Supports ws:// and wss://, optional auth token on connect.
 */
class WebSocketClient(
    private var serverUrl: String = "ws://localhost:8765"
) {
    fun updateServerUrl(url: String) {
        if (url != serverUrl) {
            serverUrl = url
            disconnect()
            reconnectAttempts = 0
            connect()
        }
    }

    private val TAG = "WebSocketClient"

    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(30, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private var webSocket: WebSocket? = null
    private var reconnectAttempts = 0
    private val maxReconnectAttempts = 5
    private var isManualDisconnect = false

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState

    private val _messages = MutableSharedFlow<ServerMessage>()
    val messages: SharedFlow<ServerMessage> = _messages

    // Queue messages while disconnected
    private val pendingMessages = mutableListOf<String>()

    // Track highest event_id per session for reconnect replay
    private val lastEventIds = mutableMapOf<String, Int>()

    // Callback fired after WebSocket reconnects (so ViewModel can flush queue)
    var onReconnected: ((Map<String, Int>) -> Unit)? = null

    fun connect() {
        if (_connectionState.value == ConnectionState.CONNECTING ||
            _connectionState.value == ConnectionState.CONNECTED) {
            return
        }

        isManualDisconnect = false
        _connectionState.value = ConnectionState.CONNECTING
        Log.d(TAG, "Connecting to $serverUrl")

        val request = Request.Builder()
            .url(serverUrl)
            .build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "WebSocket connected")
                _connectionState.value = ConnectionState.CONNECTED
                reconnectAttempts = 0

                // Send auth token if configured
                val token = Settings.authToken
                if (token.isNotBlank()) {
                    val authMsg = """{"type":"auth","token":"$token"}"""
                    webSocket.send(authMsg)
                    Log.d(TAG, "Sent auth token")
                }

                // Flush pending messages
                synchronized(pendingMessages) {
                    pendingMessages.forEach { msg ->
                        webSocket.send(msg)
                    }
                    pendingMessages.clear()
                }

                // Notify ViewModel to send reconnect messages and flush offline queue
                onReconnected?.invoke(lastEventIds.toMap())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                Log.v(TAG, "Received: $text")
                // Track event_id for reconnect replay
                try {
                    val jsonElement = json.parseToJsonElement(text)
                    val eventId = jsonElement.jsonObject["event_id"]?.jsonPrimitive?.content?.toIntOrNull()
                    val sessionId = jsonElement.jsonObject["session_id"]?.jsonPrimitive?.content
                    if (eventId != null && sessionId != null) {
                        updateLastEventId(sessionId, eventId)
                    }
                } catch (_: Exception) { /* best-effort tracking */ }
                scope.launch {
                    parseMessage(text)?.let { _messages.emit(it) }
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                Log.d(TAG, "WebSocket closing: $code - $reason")
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                Log.d(TAG, "WebSocket closed: $code - $reason")
                _connectionState.value = ConnectionState.DISCONNECTED
                if (!isManualDisconnect) {
                    scheduleReconnect()
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.e(TAG, "WebSocket error", t)
                _connectionState.value = ConnectionState.ERROR
                if (!isManualDisconnect) {
                    scheduleReconnect()
                }
            }
        })
    }

    private fun parseMessage(text: String): ServerMessage? {
        return try {
            val jsonElement = json.parseToJsonElement(text)
            val type = jsonElement.jsonObject["type"]?.jsonPrimitive?.content

            when (type) {
                "message" -> json.decodeFromString<ServerMessage.Message>(text)
                "delta" -> json.decodeFromString<ServerMessage.Delta>(text)
                "approval_request" -> json.decodeFromString<ServerMessage.ApprovalRequest>(text)
                "complete" -> json.decodeFromString<ServerMessage.Complete>(text)
                "error" -> json.decodeFromString<ServerMessage.Error>(text)
                "tool_status" -> json.decodeFromString<ServerMessage.ToolStatus>(text)
                "replay_start" -> json.decodeFromString<ServerMessage.ReplayStart>(text)
                "replay_end" -> json.decodeFromString<ServerMessage.ReplayEnd>(text)
                "session_expired" -> json.decodeFromString<ServerMessage.SessionExpired>(text)
                "input_request" -> json.decodeFromString<ServerMessage.InputRequest>(text)
                else -> {
                    Log.w(TAG, "Unknown message type: $type")
                    null
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse message: $text", e)
            null
        }
    }

    private fun scheduleReconnect() {
        if (reconnectAttempts >= maxReconnectAttempts) {
            Log.w(TAG, "Max reconnect attempts reached")
            return
        }

        scope.launch {
            val delayMs = (1000L * (1 shl reconnectAttempts)).coerceAtMost(30000L)
            Log.d(TAG, "Reconnecting in ${delayMs}ms (attempt ${reconnectAttempts + 1})")
            delay(delayMs)
            reconnectAttempts++
            connect()
        }
    }

    fun disconnect() {
        isManualDisconnect = true
        reconnectAttempts = maxReconnectAttempts
        webSocket?.close(1000, "User disconnect")
        webSocket = null
        _connectionState.value = ConnectionState.DISCONNECTED
    }

    fun sendPrompt(text: String, tabSessionId: String, claudeSessionId: String? = null, attachments: List<AttachmentData>? = null, skipPermissions: Boolean = false, model: String? = null) {
        val message = ClientMessage.Prompt(
            text = text,
            sessionId = tabSessionId,
            claudeSessionId = claudeSessionId,
            attachments = attachments?.takeIf { it.isNotEmpty() },
            skipPermissions = skipPermissions,
            model = model
        )
        send(json.encodeToString(ClientMessage.Prompt.serializer(), message))
    }

    fun sendApprovalResponse(tabSessionId: String, requestId: String, approved: Boolean, alwaysApprove: Boolean = false) {
        val message = ClientMessage.ApprovalResponse(sessionId = tabSessionId, requestId = requestId, approved = approved, alwaysApprove = alwaysApprove)
        send(json.encodeToString(ClientMessage.ApprovalResponse.serializer(), message))
    }

    fun sendCancel(tabSessionId: String) {
        val message = ClientMessage.Cancel(sessionId = tabSessionId)
        send(json.encodeToString(ClientMessage.Cancel.serializer(), message))
    }

    fun sendInputResponse(tabSessionId: String, answers: Map<String, String>) {
        val message = ClientMessage.InputResponse(sessionId = tabSessionId, answers = answers)
        send(json.encodeToString(ClientMessage.InputResponse.serializer(), message))
    }

    fun updateLastEventId(sessionId: String, eventId: Int) {
        lastEventIds[sessionId] = eventId
    }

    fun sendReconnect(tabSessionId: String, lastEventId: Int) {
        val msg = """{"type":"reconnect","session_id":"$tabSessionId","last_event_id":$lastEventId}"""
        send(msg)
    }

    private fun send(text: String) {
        if (_connectionState.value != ConnectionState.CONNECTED) {
            Log.w(TAG, "Not connected, queuing message")
            synchronized(pendingMessages) {
                pendingMessages.add(text)
            }
            return
        }
        Log.d(TAG, "Sending: $text")
        webSocket?.send(text)
    }
}
