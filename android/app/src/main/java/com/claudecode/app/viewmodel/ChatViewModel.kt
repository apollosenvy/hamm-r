package com.claudecode.app.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.claudecode.app.Settings
import com.claudecode.app.model.ApprovalRequest
import com.claudecode.app.model.Attachment
import com.claudecode.app.model.AttachmentData
import com.claudecode.app.model.ChatMessage
import com.claudecode.app.model.ConnectionState
import com.claudecode.app.model.MessageRole
import com.claudecode.app.model.ServerMessage
import com.claudecode.app.network.WebSocketClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ViewModel for managing chat state and WebSocket communication.
 */
class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val wsClient = WebSocketClient(Settings.getWebSocketUrl())

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _pendingApproval = MutableStateFlow<ApprovalRequest?>(null)
    val pendingApproval: StateFlow<ApprovalRequest?> = _pendingApproval.asStateFlow()

    private val _currentStreamingContent = MutableStateFlow<String?>(null)
    val currentStreamingContent: StateFlow<String?> = _currentStreamingContent.asStateFlow()

    private val _pendingAttachments = MutableStateFlow<List<Attachment>>(emptyList())
    val pendingAttachments: StateFlow<List<Attachment>> = _pendingAttachments.asStateFlow()

    private var sessionId: String? = null

    // Track the current streaming message ID
    private var streamingMessageId: String? = null

    init {
        observeConnection()
        observeMessages()
        observeServerUrl()
        connect()
    }

    private fun observeServerUrl() {
        viewModelScope.launch {
            Settings.serverUrl.collect { url ->
                wsClient.updateServerUrl(url)
            }
        }
    }

    private fun observeConnection() {
        viewModelScope.launch {
            wsClient.connectionState.collect { state ->
                _connectionState.value = state
            }
        }
    }

    private fun observeMessages() {
        viewModelScope.launch {
            wsClient.messages.collect { serverMessage ->
                handleServerMessage(serverMessage)
            }
        }
    }

    private fun handleServerMessage(message: ServerMessage) {
        when (message) {
            is ServerMessage.Message -> {
                // Finalize any streaming content first
                finalizeStreamingMessage()

                val role = when (message.role) {
                    "assistant" -> MessageRole.ASSISTANT
                    "tool_use" -> MessageRole.TOOL_USE
                    else -> MessageRole.SYSTEM
                }

                val chatMessage = ChatMessage(
                    role = role,
                    content = message.content ?: "",
                    tool = message.tool,
                    toolInput = message.input
                )
                addMessage(chatMessage)
            }

            is ServerMessage.Delta -> {
                // Handle streaming text
                val currentContent = _currentStreamingContent.value ?: ""
                _currentStreamingContent.value = currentContent + message.content

                // Update or create the streaming message
                if (streamingMessageId == null) {
                    val newMessage = ChatMessage(
                        role = MessageRole.ASSISTANT,
                        content = message.content
                    )
                    streamingMessageId = newMessage.id
                    addMessage(newMessage)
                } else {
                    updateStreamingMessage(_currentStreamingContent.value ?: "")
                }
            }

            is ServerMessage.ApprovalRequest -> {
                _pendingApproval.value = ApprovalRequest(
                    requestId = message.requestId,
                    tool = message.tool,
                    description = message.description,
                    input = message.input
                )
            }

            is ServerMessage.Complete -> {
                finalizeStreamingMessage()
                _isLoading.value = false
                message.sessionId?.let { sessionId = it }
            }

            is ServerMessage.Error -> {
                finalizeStreamingMessage()
                _isLoading.value = false
                addMessage(ChatMessage(
                    role = MessageRole.SYSTEM,
                    content = "Error: ${message.message}"
                ))
            }

            is ServerMessage.ToolStatus -> {
                // Handled by MultiSessionViewModel, not used here
            }
        }
    }

    private fun finalizeStreamingMessage() {
        streamingMessageId = null
        _currentStreamingContent.value = null
    }

    private fun updateStreamingMessage(content: String) {
        streamingMessageId?.let { id ->
            _messages.value = _messages.value.map { msg ->
                if (msg.id == id) msg.copy(content = content) else msg
            }
        }
    }

    private fun addMessage(message: ChatMessage) {
        _messages.value = _messages.value + message
    }

    fun connect() {
        wsClient.connect()
    }

    fun disconnect() {
        wsClient.disconnect()
    }

    fun sendMessage(text: String) {
        if (text.isBlank() && _pendingAttachments.value.isEmpty()) return

        val attachments = _pendingAttachments.value.toList()

        // Add user message to list
        addMessage(ChatMessage(
            role = MessageRole.USER,
            content = text,
            attachments = attachments
        ))

        _isLoading.value = true

        // Convert attachments to base64 and send
        viewModelScope.launch {
            val attachmentData = convertAttachments(attachments)
            wsClient.sendPrompt(text, sessionId, attachmentData, Settings.skipPermissionsEnabled)
            _pendingAttachments.value = emptyList()
        }
    }

    private suspend fun convertAttachments(attachments: List<Attachment>): List<AttachmentData> {
        return withContext(Dispatchers.IO) {
            attachments.mapNotNull { attachment ->
                try {
                    val contentResolver = getApplication<Application>().contentResolver
                    val bytes = contentResolver.openInputStream(attachment.uri)?.use { it.readBytes() }
                    bytes?.let {
                        AttachmentData(
                            filename = attachment.filename,
                            data = Base64.encodeToString(it, Base64.NO_WRAP),
                            mimeType = attachment.mimeType
                        )
                    }
                } catch (e: Exception) {
                    null
                }
            }
        }
    }

    fun addAttachment(uri: Uri, filename: String, mimeType: String, size: Long) {
        val attachment = Attachment(uri, filename, mimeType, size)
        _pendingAttachments.value = _pendingAttachments.value + attachment
    }

    fun removeAttachment(attachment: Attachment) {
        _pendingAttachments.value = _pendingAttachments.value - attachment
    }

    fun clearAttachments() {
        _pendingAttachments.value = emptyList()
    }

    fun approveRequest(approved: Boolean) {
        _pendingApproval.value?.let { request ->
            wsClient.sendApprovalResponse(request.requestId, approved)
            _pendingApproval.value = null
        }
    }

    fun cancelRequest() {
        wsClient.sendCancel()
        _isLoading.value = false
        finalizeStreamingMessage()
    }

    fun clearMessages() {
        _messages.value = emptyList()
        sessionId = null
    }

    override fun onCleared() {
        super.onCleared()
        wsClient.disconnect()
    }
}
