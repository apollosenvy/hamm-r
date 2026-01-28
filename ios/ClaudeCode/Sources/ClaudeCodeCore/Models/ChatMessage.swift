import Foundation

/// Represents the role of a message sender.
public enum MessageRole: String, Codable, Sendable {
    case user
    case assistant
    case toolUse = "tool_use"
    case system
}

/// Represents a chat message in the conversation.
public struct ChatMessage: Identifiable, Codable, Sendable {
    public let id: String
    public let role: MessageRole
    public var content: String
    public let tool: String?
    public let toolInput: [String: String]?
    public let timestamp: Date
    public let attachments: [Attachment]

    public init(
        id: String = UUID().uuidString,
        role: MessageRole,
        content: String,
        tool: String? = nil,
        toolInput: [String: String]? = nil,
        timestamp: Date = Date(),
        attachments: [Attachment] = []
    ) {
        self.id = id
        self.role = role
        self.content = content
        self.tool = tool
        self.toolInput = toolInput
        self.timestamp = timestamp
        self.attachments = attachments
    }

    enum CodingKeys: String, CodingKey {
        case id
        case role
        case content
        case tool
        case toolInput = "tool_input"
        case timestamp
        case attachments
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        id = try container.decodeIfPresent(String.self, forKey: .id) ?? UUID().uuidString
        role = try container.decode(MessageRole.self, forKey: .role)
        content = try container.decodeIfPresent(String.self, forKey: .content) ?? ""
        tool = try container.decodeIfPresent(String.self, forKey: .tool)
        toolInput = try container.decodeIfPresent([String: String].self, forKey: .toolInput)
        timestamp = try container.decodeIfPresent(Date.self, forKey: .timestamp) ?? Date()
        attachments = try container.decodeIfPresent([Attachment].self, forKey: .attachments) ?? []
    }
}
