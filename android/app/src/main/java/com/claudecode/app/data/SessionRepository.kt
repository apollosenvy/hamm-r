package com.claudecode.app.data

import com.claudecode.app.model.ChatMessage
import com.claudecode.app.model.MessageRole
import com.claudecode.app.model.Session
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class SessionRepository(
    private val sessionDao: SessionDao,
    private val messageDao: MessageDao
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun getAllSessions(): Flow<List<SessionEntity>> = sessionDao.getAllSessions()

    suspend fun saveSession(session: Session) {
        sessionDao.insertSession(
            SessionEntity(
                id = session.id,
                title = session.title,
                claudeSessionId = session.claudeSessionId,
                createdAt = session.createdAt,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun saveMessage(sessionId: String, message: ChatMessage) {
        messageDao.insertMessage(
            MessageEntity(
                id = message.id,
                sessionId = sessionId,
                role = message.role.name.lowercase(),
                content = message.content,
                tool = message.tool,
                toolInput = message.toolInput?.let { json.encodeToString(it) },
                timestamp = message.timestamp
            )
        )
        sessionDao.touchSession(sessionId)
    }

    suspend fun updateMessageContent(messageId: String, content: String) {
        messageDao.updateContent(messageId, content)
    }

    suspend fun loadSession(sessionId: String): Session? {
        val entity = sessionDao.getSession(sessionId) ?: return null
        val messages = messageDao.getMessagesForSessionSync(sessionId)

        return Session(
            id = entity.id,
            title = entity.title,
            claudeSessionId = entity.claudeSessionId,
            messages = messages.map { it.toChatMessage() },
            createdAt = entity.createdAt
        )
    }

    suspend fun loadAllSessions(): List<Session> {
        val entities = sessionDao.getAllSessions().first()
        return entities.map { entity ->
            val messages = messageDao.getMessagesForSessionSync(entity.id)
            Session(
                id = entity.id,
                title = entity.title,
                claudeSessionId = entity.claudeSessionId,
                messages = messages.map { it.toChatMessage() },
                createdAt = entity.createdAt
            )
        }
    }

    suspend fun deleteSession(sessionId: String) {
        sessionDao.deleteSessionById(sessionId)
    }

    suspend fun clearSession(sessionId: String) {
        messageDao.deleteMessagesForSession(sessionId)
        sessionDao.updateTitle(sessionId, "New Chat")
        sessionDao.updateClaudeSessionId(sessionId, null)
    }

    suspend fun updateTitle(sessionId: String, title: String) {
        sessionDao.updateTitle(sessionId, title)
    }

    suspend fun updateClaudeSessionId(sessionId: String, claudeSessionId: String?) {
        sessionDao.updateClaudeSessionId(sessionId, claudeSessionId)
    }

    private fun MessageEntity.toChatMessage(): ChatMessage {
        val messageRole = when (role) {
            "user" -> MessageRole.USER
            "assistant" -> MessageRole.ASSISTANT
            "tool_use" -> MessageRole.TOOL_USE
            else -> MessageRole.SYSTEM
        }
        val parsedInput = toolInput?.let {
            try {
                json.decodeFromString<Map<String, String>>(it)
            } catch (e: Exception) {
                null
            }
        }
        return ChatMessage(
            id = id,
            role = messageRole,
            content = content,
            tool = tool,
            toolInput = parsedInput,
            timestamp = timestamp
        )
    }
}
