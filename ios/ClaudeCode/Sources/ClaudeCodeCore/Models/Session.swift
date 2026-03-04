import Foundation

/// Maximum number of concurrent sessions allowed.
public let maxSessions = 5

/// Represents an active tool/task being executed.
public struct ActiveTask: Identifiable, Sendable {
    public let id: String
    public let tool: String
    public let description: String
    public let startTime: Date

    public var toolId: String { id }

    public init(
        toolId: String,
        tool: String,
        description: String,
        startTime: Date = Date()
    ) {
        self.id = toolId
        self.tool = tool
        self.description = description
        self.startTime = startTime
    }
}

/// Represents a chat session (tab).
public struct Session: Identifiable, Sendable {
    public let id: String
    public var title: String
    public var messages: [ChatMessage]
    public var claudeSessionId: String?
    public var isLoading: Bool
    public var streamingContent: String?
    public var streamingMessageId: String?
    public var pendingAttachments: [Attachment]
    public var pendingApproval: ApprovalRequest?
    public var pendingInputRequest: ServerMessage.InputRequestMsg?
    public var activeTasks: [ActiveTask]
    public var modelName: String?
    public let createdAt: Date

    public init(
        id: String = UUID().uuidString,
        title: String = "New Chat",
        messages: [ChatMessage] = [],
        claudeSessionId: String? = nil,
        isLoading: Bool = false,
        streamingContent: String? = nil,
        streamingMessageId: String? = nil,
        pendingAttachments: [Attachment] = [],
        pendingApproval: ApprovalRequest? = nil,
        pendingInputRequest: ServerMessage.InputRequestMsg? = nil,
        activeTasks: [ActiveTask] = [],
        modelName: String? = nil,
        createdAt: Date = Date()
    ) {
        self.id = id
        self.title = title
        self.messages = messages
        self.claudeSessionId = claudeSessionId
        self.isLoading = isLoading
        self.streamingContent = streamingContent
        self.streamingMessageId = streamingMessageId
        self.pendingAttachments = pendingAttachments
        self.pendingApproval = pendingApproval
        self.pendingInputRequest = pendingInputRequest
        self.activeTasks = activeTasks
        self.modelName = modelName
        self.createdAt = createdAt
    }

    /// Generate a title from the first user message.
    public func generateTitle() -> String {
        guard let firstUserMessage = messages.first(where: { $0.role == .user }) else {
            return "New Chat"
        }
        let text = firstUserMessage.content
        if text.count > 30 {
            return String(text.prefix(30)) + "..."
        }
        return text.isEmpty ? "New Chat" : text
    }
}
