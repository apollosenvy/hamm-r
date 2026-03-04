package com.hammr.app.model

import android.net.Uri
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.util.UUID

/**
 * Represents a file attachment.
 */
data class Attachment(
    val uri: Uri,
    val filename: String,
    val mimeType: String,
    val size: Long = 0
)

/**
 * Attachment data for sending over WebSocket (base64 encoded).
 */
@Serializable
data class AttachmentData(
    val filename: String,
    val data: String,  // base64 encoded
    @SerialName("mime_type")
    val mimeType: String
)

/**
 * Represents a chat message in the conversation.
 */
@Serializable
data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val content: String,
    val tool: String? = null,
    val toolInput: Map<String, String>? = null,
    val timestamp: Long = System.currentTimeMillis(),
    @Transient
    val attachments: List<Attachment> = emptyList()
)

@Serializable
enum class MessageRole {
    @SerialName("user")
    USER,
    @SerialName("assistant")
    ASSISTANT,
    @SerialName("tool_use")
    TOOL_USE,
    @SerialName("system")
    SYSTEM
}

/**
 * Messages sent from client to server.
 */
@Serializable
sealed class ClientMessage {
    @Serializable
    @SerialName("prompt")
    data class Prompt(
        val type: String = "prompt",
        val text: String,
        @SerialName("session_id")
        val sessionId: String,  // Tab session ID for routing
        @SerialName("claude_session_id")
        val claudeSessionId: String? = null,  // CLI --resume ID
        val attachments: List<AttachmentData>? = null,
        @SerialName("skip_permissions")
        val skipPermissions: Boolean = false,
        val model: String? = null
    ) : ClientMessage()

    @Serializable
    @SerialName("approval_response")
    data class ApprovalResponse(
        val type: String = "approval_response",
        @SerialName("session_id")
        val sessionId: String,  // Tab session ID for routing
        @SerialName("request_id")
        val requestId: String,
        val approved: Boolean,
        @SerialName("always_approve")
        val alwaysApprove: Boolean = false
    ) : ClientMessage()

    @Serializable
    @SerialName("cancel")
    data class Cancel(
        val type: String = "cancel",
        @SerialName("session_id")
        val sessionId: String  // Tab session ID for routing
    ) : ClientMessage()

    @Serializable
    @SerialName("input_response")
    data class InputResponse(
        val type: String = "input_response",
        @SerialName("session_id")
        val sessionId: String,
        val answers: Map<String, String>
    ) : ClientMessage()
}

/**
 * Messages received from server.
 */
@Serializable
sealed class ServerMessage {
    @Serializable
    @SerialName("message")
    data class Message(
        val type: String = "message",
        @SerialName("session_id")
        val sessionId: String? = null,  // Tab session ID for routing
        val role: String,
        val content: String? = null,
        val tool: String? = null,
        val input: Map<String, String>? = null
    ) : ServerMessage()

    @Serializable
    @SerialName("delta")
    data class Delta(
        val type: String = "delta",
        @SerialName("session_id")
        val sessionId: String? = null,
        val content: String
    ) : ServerMessage()

    @Serializable
    @SerialName("approval_request")
    data class ApprovalRequest(
        val type: String = "approval_request",
        @SerialName("session_id")
        val sessionId: String? = null,
        @SerialName("request_id")
        val requestId: String,
        val tool: String,
        val description: String,
        val input: Map<String, String>? = null
    ) : ServerMessage()

    @Serializable
    @SerialName("complete")
    data class Complete(
        val type: String = "complete",
        @SerialName("session_id")
        val sessionId: String? = null,  // Tab session ID for routing
        @SerialName("claude_session_id")
        val claudeSessionId: String? = null  // CLI resume ID
    ) : ServerMessage()

    @Serializable
    @SerialName("error")
    data class Error(
        val type: String = "error",
        @SerialName("session_id")
        val sessionId: String? = null,
        val message: String
    ) : ServerMessage()

    @Serializable
    @SerialName("tool_status")
    data class ToolStatus(
        val type: String = "tool_status",
        @SerialName("session_id")
        val sessionId: String? = null,
        val status: String,  // "running" or "complete"
        @SerialName("tool_id")
        val toolId: String,
        val tool: String? = null,
        val description: String? = null
    ) : ServerMessage()

    @Serializable
    @SerialName("replay_start")
    data class ReplayStart(
        val type: String = "replay_start",
        @SerialName("session_id")
        val sessionId: String? = null,
        val partial: Boolean = false
    ) : ServerMessage()

    @Serializable
    @SerialName("replay_end")
    data class ReplayEnd(
        val type: String = "replay_end",
        @SerialName("session_id")
        val sessionId: String? = null
    ) : ServerMessage()

    @Serializable
    @SerialName("session_expired")
    data class SessionExpired(
        val type: String = "session_expired",
        @SerialName("session_id")
        val sessionId: String? = null
    ) : ServerMessage()

    @Serializable
    @SerialName("input_request")
    data class InputRequest(
        val type: String = "input_request",
        @SerialName("session_id")
        val sessionId: String? = null,
        @SerialName("tool_use_id")
        val toolUseId: String,
        val questions: List<InputQuestion>
    ) : ServerMessage()
}

@Serializable
data class InputQuestion(
    val question: String,
    val header: String? = null,
    val options: List<InputOption>,
    val multiSelect: Boolean = false
)

@Serializable
data class InputOption(
    val label: String,
    val description: String? = null
)

/**
 * Pending approval request shown in a dialog.
 */
data class ApprovalRequest(
    val requestId: String,
    val tool: String,
    val description: String,
    val input: Map<String, String>?
)

/**
 * WebSocket connection state.
 */
enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}
