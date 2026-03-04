package com.hammr.app.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hammr.app.Settings
import com.hammr.app.data.AppDatabase
import com.hammr.app.data.PendingMessageEntity
import com.hammr.app.data.SessionRepository
import com.hammr.app.model.ActiveTask
import com.hammr.app.model.ApprovalRequest
import com.hammr.app.model.Attachment
import com.hammr.app.model.AttachmentData
import com.hammr.app.model.ChatMessage
import com.hammr.app.model.ConnectionState
import com.hammr.app.model.MAX_SESSIONS
import com.hammr.app.model.MessageRole
import com.hammr.app.model.ServerMessage
import com.hammr.app.model.Session
import com.hammr.app.network.WebSocketClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * ViewModel for managing multiple chat sessions (tabs) with Room persistence.
 */
class MultiSessionViewModel(application: Application) : AndroidViewModel(application) {

    private val wsClient = WebSocketClient(Settings.getWebSocketUrl())

    private val db = AppDatabase.getInstance(application)
    private val repository = SessionRepository(db.sessionDao(), db.messageDao())
    private val pendingDao = db.pendingMessageDao()
    private val maxQueueDepth = 10
    private val queueExpiryMs = 3600_000L  // 1 hour

    // All sessions
    private val _sessions = MutableStateFlow<List<Session>>(listOf(Session()))
    val sessions: StateFlow<List<Session>> = _sessions.asStateFlow()

    // Currently active session ID
    private val _activeSessionId = MutableStateFlow(_sessions.value.first().id)
    val activeSessionId: StateFlow<String> = _activeSessionId.asStateFlow()

    // Connection state (shared across all sessions)
    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    // Helper to extract the tab session ID from a server message
    private fun ServerMessage.tabSessionId(): String? = when (this) {
        is ServerMessage.Message -> sessionId
        is ServerMessage.Delta -> sessionId
        is ServerMessage.ApprovalRequest -> sessionId
        is ServerMessage.Complete -> sessionId
        is ServerMessage.Error -> sessionId
        is ServerMessage.ToolStatus -> sessionId
        is ServerMessage.ReplayStart -> sessionId
        is ServerMessage.ReplayEnd -> sessionId
        is ServerMessage.SessionExpired -> sessionId
        is ServerMessage.InputRequest -> sessionId
    }

    init {
        loadPersistedSessions()
        observeConnection()
        observeMessages()
        observeServerUrl()

        wsClient.onReconnected = { lastEventIds ->
            viewModelScope.launch {
                lastEventIds.forEach { (sid, eid) -> wsClient.sendReconnect(sid, eid) }
                flushPendingQueue()
            }
        }

        connect()
    }

    // ==================== Persistence ====================

    private fun loadPersistedSessions() {
        viewModelScope.launch(Dispatchers.IO) {
            val saved = repository.loadAllSessions()
            if (saved.isNotEmpty()) {
                _sessions.value = saved
                _activeSessionId.value = saved.first().id
            } else {
                // Persist the initial default session so FK constraints work
                repository.saveSession(_sessions.value.first())
            }
        }
    }

    private fun persistSession(session: Session) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveSession(session)
        }
    }

    private fun persistMessage(sessionId: String, message: ChatMessage) {
        viewModelScope.launch(Dispatchers.IO) {
            // Ensure session exists in DB before inserting message (FK constraint)
            val session = _sessions.value.find { it.id == sessionId }
            if (session != null) {
                repository.saveSession(session)
            }
            repository.saveMessage(sessionId, message)
        }
    }

    private fun persistMessageUpdate(messageId: String, content: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateMessageContent(messageId, content)
        }
    }

    // ==================== Session Management ====================

    val activeSession: Session?
        get() = _sessions.value.find { it.id == _activeSessionId.value }

    fun createSession(): Boolean {
        if (_sessions.value.size >= MAX_SESSIONS) {
            return false
        }
        val newSession = Session(modelName = Settings.modelNameSetting)
        _sessions.update { it + newSession }
        _activeSessionId.value = newSession.id
        persistSession(newSession)
        return true
    }

    fun switchToSession(sessionId: String) {
        if (_sessions.value.any { it.id == sessionId }) {
            _activeSessionId.value = sessionId
        }
    }

    fun closeSession(sessionId: String) {
        val currentSessions = _sessions.value
        if (currentSessions.size <= 1) {
            // Don't close the last session, just clear it
            clearSession(sessionId)
            return
        }

        val index = currentSessions.indexOfFirst { it.id == sessionId }
        _sessions.update { it.filter { s -> s.id != sessionId } }

        // If we closed the active session, switch to an adjacent one
        if (_activeSessionId.value == sessionId) {
            val newIndex = (index - 1).coerceAtLeast(0)
            _activeSessionId.value = _sessions.value[newIndex].id
        }

        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteSession(sessionId)
        }
    }

    fun clearSession(sessionId: String) {
        updateSession(sessionId) { session ->
            session.copy(
                messages = emptyList(),
                claudeSessionId = null,
                title = "New Chat",
                isLoading = false,
                streamingContent = null,
                streamingMessageId = null,
                pendingAttachments = emptyList(),
                pendingApproval = null,
                pendingInputRequest = null
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearSession(sessionId)
        }
    }

    fun setSessionModel(sessionId: String, model: String) {
        updateSession(sessionId) { session ->
            session.copy(modelName = model)
        }
    }

    private fun updateSession(sessionId: String, transform: (Session) -> Session) {
        _sessions.update { sessions ->
            sessions.map { if (it.id == sessionId) transform(it) else it }
        }
    }

    // ==================== Connection ====================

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

    fun connect() {
        wsClient.connect()
    }

    fun disconnect() {
        wsClient.disconnect()
    }

    // ==================== Message Handling ====================

    private fun observeMessages() {
        viewModelScope.launch {
            wsClient.messages.collect { serverMessage ->
                handleServerMessage(serverMessage)
            }
        }
    }

    private fun handleServerMessage(message: ServerMessage) {
        // Route message by the server-provided session_id tag
        val targetSessionId = message.tabSessionId() ?: _activeSessionId.value

        when (message) {
            is ServerMessage.Message -> {
                // Finalize any streaming content first
                finalizeStreamingMessage(targetSessionId)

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
                addMessage(targetSessionId, chatMessage)
            }

            is ServerMessage.Delta -> {
                updateSession(targetSessionId) { session ->
                    val currentContent = session.streamingContent ?: ""
                    val newContent = currentContent + message.content

                    if (session.streamingMessageId == null) {
                        // Create new streaming message
                        val newMessage = ChatMessage(
                            role = MessageRole.ASSISTANT,
                            content = message.content
                        )
                        persistMessage(targetSessionId, newMessage)
                        session.copy(
                            messages = session.messages + newMessage,
                            streamingContent = newContent,
                            streamingMessageId = newMessage.id
                        )
                    } else {
                        // Update existing streaming message
                        persistMessageUpdate(session.streamingMessageId!!, newContent)
                        session.copy(
                            messages = session.messages.map { msg ->
                                if (msg.id == session.streamingMessageId) {
                                    msg.copy(content = newContent)
                                } else msg
                            },
                            streamingContent = newContent
                        )
                    }
                }
            }

            is ServerMessage.ApprovalRequest -> {
                updateSession(targetSessionId) { session ->
                    session.copy(
                        pendingApproval = ApprovalRequest(
                            requestId = message.requestId,
                            tool = message.tool,
                            description = message.description,
                            input = message.input
                        )
                    )
                }
            }

            is ServerMessage.Complete -> {
                finalizeStreamingMessage(targetSessionId)
                updateSession(targetSessionId) { session ->
                    val updatedSession = session.copy(
                        isLoading = false,
                        activeTasks = emptyList(),
                        claudeSessionId = message.claudeSessionId ?: session.claudeSessionId,
                        title = session.generateTitle()
                    )
                    viewModelScope.launch(Dispatchers.IO) {
                        repository.updateTitle(targetSessionId, updatedSession.title)
                        message.claudeSessionId?.let {
                            repository.updateClaudeSessionId(targetSessionId, it)
                        }
                    }
                    updatedSession
                }
            }

            is ServerMessage.Error -> {
                finalizeStreamingMessage(targetSessionId)
                val errorMessage = ChatMessage(
                    role = MessageRole.SYSTEM,
                    content = "Error: ${message.message}"
                )
                updateSession(targetSessionId) { session ->
                    session.copy(
                        isLoading = false,
                        activeTasks = emptyList(),
                        messages = session.messages + errorMessage
                    )
                }
                persistMessage(targetSessionId, errorMessage)
            }

            is ServerMessage.ToolStatus -> {
                updateSession(targetSessionId) { session ->
                    when (message.status) {
                        "running" -> {
                            val task = ActiveTask(
                                toolId = message.toolId,
                                tool = message.tool ?: "Unknown",
                                description = message.description ?: ""
                            )
                            session.copy(activeTasks = session.activeTasks + task)
                        }
                        "complete" -> {
                            session.copy(
                                activeTasks = session.activeTasks.filter { it.toolId != message.toolId }
                            )
                        }
                        else -> session
                    }
                }
            }

            is ServerMessage.ReplayStart -> {
                Log.d("MultiSessionViewModel", "Replay start for session $targetSessionId (partial=${message.partial})")
            }

            is ServerMessage.ReplayEnd -> {
                Log.d("MultiSessionViewModel", "Replay end for session $targetSessionId")
            }

            is ServerMessage.SessionExpired -> {
                Log.d("MultiSessionViewModel", "Session expired: $targetSessionId")
                // Clear the CLI session ID so the next message starts a fresh session
                updateSession(targetSessionId) { session ->
                    session.copy(claudeSessionId = null)
                }
            }

            is ServerMessage.InputRequest -> {
                Log.d("MultiSessionViewModel", "Input request for session $targetSessionId: ${message.questions.size} question(s)")
                updateSession(targetSessionId) { session ->
                    session.copy(pendingInputRequest = message)
                }
            }
        }
    }

    private fun finalizeStreamingMessage(sessionId: String) {
        updateSession(sessionId) { session ->
            session.copy(
                streamingContent = null,
                streamingMessageId = null
            )
        }
    }

    private fun addMessage(sessionId: String, message: ChatMessage) {
        updateSession(sessionId) { session ->
            session.copy(messages = session.messages + message)
        }
        persistMessage(sessionId, message)
    }

    // ==================== Offline Queue ====================

    private suspend fun flushPendingQueue() {
        withContext(Dispatchers.IO) {
            pendingDao.deleteExpired(System.currentTimeMillis() - queueExpiryMs)
            val pending = pendingDao.getPendingMessages()
            for (msg in pending.take(maxQueueDepth)) {
                val session = _sessions.value.find { it.id == msg.sessionId }
                if (session != null) {
                    pendingDao.updateStatus(msg.id, "sent")
                    wsClient.sendPrompt(
                        msg.text,
                        msg.sessionId,
                        session.claudeSessionId,
                        null,
                        Settings.skipPermissionsEnabled,
                        msg.model
                    )
                    // Set loading state for the session
                    updateSession(msg.sessionId) { s -> s.copy(isLoading = true) }
                }
            }
            pendingDao.deleteSent()
        }
    }

    // ==================== User Actions ====================

    fun sendMessage(text: String) {
        val sessionId = _activeSessionId.value
        val session = _sessions.value.find { it.id == sessionId } ?: return

        if (text.isBlank() && session.pendingAttachments.isEmpty()) return

        val attachments = session.pendingAttachments.toList()

        // Add user message to UI immediately
        val userMessage = ChatMessage(
            role = MessageRole.USER,
            content = text,
            attachments = attachments
        )

        updateSession(sessionId) { s ->
            s.copy(
                messages = s.messages + userMessage,
                isLoading = _connectionState.value == ConnectionState.CONNECTED,
                pendingAttachments = emptyList()
            )
        }
        persistMessage(sessionId, userMessage)

        // If disconnected, queue the message for later delivery
        if (_connectionState.value != ConnectionState.CONNECTED) {
            Log.d("MultiSessionViewModel", "Offline: queuing message for session $sessionId")
            viewModelScope.launch(Dispatchers.IO) {
                val model = session.modelName ?: Settings.modelNameSetting
                pendingDao.insert(PendingMessageEntity(
                    id = UUID.randomUUID().toString(),
                    sessionId = sessionId,
                    text = text,
                    model = model,
                    attachmentsJson = null  // attachments not supported in offline queue
                ))
            }
            return
        }

        // Send to server with tab session ID for routing
        viewModelScope.launch {
            val attachmentData = convertAttachments(attachments)
            val currentSession = _sessions.value.find { it.id == sessionId }
            val claudeSessionId = currentSession?.claudeSessionId
            val model = currentSession?.modelName ?: Settings.modelNameSetting
            wsClient.sendPrompt(text, sessionId, claudeSessionId, attachmentData, Settings.skipPermissionsEnabled, model)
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
        updateSession(_activeSessionId.value) { session ->
            session.copy(pendingAttachments = session.pendingAttachments + attachment)
        }
    }

    fun removeAttachment(attachment: Attachment) {
        updateSession(_activeSessionId.value) { session ->
            session.copy(pendingAttachments = session.pendingAttachments - attachment)
        }
    }

    fun respondToInputRequest(sessionId: String, answers: Map<String, String>) {
        val session = _sessions.value.find { it.id == sessionId } ?: return
        if (session.pendingInputRequest == null) return
        wsClient.sendInputResponse(sessionId, answers)
        updateSession(sessionId) { it.copy(pendingInputRequest = null) }
    }

    fun approveRequest(approved: Boolean, alwaysApprove: Boolean = false) {
        val sessionId = _activeSessionId.value
        val session = _sessions.value.find { it.id == sessionId } ?: return

        session.pendingApproval?.let { request ->
            wsClient.sendApprovalResponse(sessionId, request.requestId, approved, alwaysApprove)
            updateSession(sessionId) { s -> s.copy(pendingApproval = null) }
        }
    }

    fun cancelRequest() {
        val sessionId = _activeSessionId.value
        wsClient.sendCancel(sessionId)
        updateSession(sessionId) { session ->
            session.copy(
                isLoading = false,
                streamingContent = null,
                streamingMessageId = null
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        wsClient.disconnect()
    }
}
