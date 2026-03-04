package com.hammr.app.model

import java.util.UUID

/**
 * Represents an active tool/task being executed.
 */
data class ActiveTask(
    val toolId: String,
    val tool: String,
    val description: String,
    val startTime: Long = System.currentTimeMillis()
)

/**
 * Represents a chat session (tab).
 */
data class Session(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New Chat",
    val messages: List<ChatMessage> = emptyList(),
    val claudeSessionId: String? = null,  // Server-side session ID for --resume
    val isLoading: Boolean = false,
    val streamingContent: String? = null,
    val streamingMessageId: String? = null,
    val pendingAttachments: List<Attachment> = emptyList(),
    val pendingApproval: ApprovalRequest? = null,
    val pendingInputRequest: ServerMessage.InputRequest? = null,
    val activeTasks: List<ActiveTask> = emptyList(),  // Currently running tools
    val modelName: String? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    /**
     * Generate a title from the first user message.
     */
    fun generateTitle(): String {
        val firstUserMessage = messages.firstOrNull { it.role == MessageRole.USER }
        return firstUserMessage?.content?.take(30)?.let {
            if (firstUserMessage.content.length > 30) "$it..." else it
        } ?: "New Chat"
    }
}

/**
 * Maximum number of concurrent sessions allowed.
 */
const val MAX_SESSIONS = 5
