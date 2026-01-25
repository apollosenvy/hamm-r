package com.claudecode.app.network

import android.util.Log
import com.claudecode.app.model.AttachmentData
import com.claudecode.app.model.ClientMessage
import com.claudecode.app.model.ConnectionState
import com.claudecode.app.model.ServerMessage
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
 * WebSocket client for communicating with the Termux Claude bridge.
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

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState

    private val _messages = MutableSharedFlow<ServerMessage>()
    val messages: SharedFlow<ServerMessage> = _messages

    fun connect() {
        if (_connectionState.value == ConnectionState.CONNECTING ||
            _connectionState.value == ConnectionState.CONNECTED) {
            return
        }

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
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                Log.v(TAG, "Received: $text")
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
                scheduleReconnect()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.e(TAG, "WebSocket error", t)
                _connectionState.value = ConnectionState.ERROR
                scheduleReconnect()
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
        reconnectAttempts = maxReconnectAttempts // Prevent auto-reconnect
        webSocket?.close(1000, "User disconnect")
        webSocket = null
        _connectionState.value = ConnectionState.DISCONNECTED
    }

    fun sendPrompt(text: String, sessionId: String? = null, attachments: List<AttachmentData>? = null, skipPermissions: Boolean = false) {
        val message = ClientMessage.Prompt(
            text = text,
            sessionId = sessionId,
            attachments = attachments?.takeIf { it.isNotEmpty() },
            skipPermissions = skipPermissions
        )
        send(json.encodeToString(ClientMessage.Prompt.serializer(), message))
    }

    fun sendApprovalResponse(requestId: String, approved: Boolean, alwaysApprove: Boolean = false) {
        val message = ClientMessage.ApprovalResponse(requestId = requestId, approved = approved, alwaysApprove = alwaysApprove)
        send(json.encodeToString(ClientMessage.ApprovalResponse.serializer(), message))
    }

    fun sendCancel() {
        val message = ClientMessage.Cancel()
        send(json.encodeToString(ClientMessage.Cancel.serializer(), message))
    }

    private fun send(text: String) {
        if (_connectionState.value != ConnectionState.CONNECTED) {
            Log.w(TAG, "Cannot send: not connected")
            return
        }
        Log.d(TAG, "Sending: $text")
        webSocket?.send(text)
    }
}
