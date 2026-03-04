import Foundation

/// Messages sent from client to server.
public enum ClientMessage: Encodable, Sendable {
    case auth(Auth)
    case prompt(Prompt)
    case approvalResponse(ApprovalResponse)
    case cancel(Cancel)
    case inputResponse(InputResponse)

    // MARK: - Associated Value Types

    public struct Auth: Encodable, Sendable {
        public let type: String = "auth"
        public let token: String

        public init(token: String) {
            self.token = token
        }
    }

    public struct Prompt: Encodable, Sendable {
        public let type: String = "prompt"
        public let sessionId: String
        public let text: String
        public let claudeSessionId: String?
        public let attachments: [AttachmentData]?
        public let skipPermissions: Bool
        public let model: String?

        public init(
            sessionId: String,
            text: String,
            claudeSessionId: String? = nil,
            attachments: [AttachmentData]? = nil,
            skipPermissions: Bool = false,
            model: String? = nil
        ) {
            self.sessionId = sessionId
            self.text = text
            self.claudeSessionId = claudeSessionId
            self.attachments = attachments
            self.skipPermissions = skipPermissions
            self.model = model
        }

        public func encode(to encoder: Encoder) throws {
            var container = encoder.container(keyedBy: CodingKeys.self)
            try container.encode(type, forKey: .type)
            try container.encode(sessionId, forKey: .sessionId)
            try container.encode(text, forKey: .text)
            try container.encodeIfPresent(claudeSessionId, forKey: .claudeSessionId)
            try container.encodeIfPresent(attachments, forKey: .attachments)
            try container.encode(skipPermissions, forKey: .skipPermissions)
            try container.encodeIfPresent(model, forKey: .model)
        }

        enum CodingKeys: String, CodingKey {
            case type
            case sessionId = "session_id"
            case text
            case claudeSessionId = "claude_session_id"
            case attachments
            case skipPermissions = "skip_permissions"
            case model
        }
    }

    public struct ApprovalResponse: Encodable, Sendable {
        public let type: String = "approval_response"
        public let sessionId: String
        public let requestId: String
        public let approved: Bool
        public let alwaysApprove: Bool

        public init(
            sessionId: String,
            requestId: String,
            approved: Bool,
            alwaysApprove: Bool = false
        ) {
            self.sessionId = sessionId
            self.requestId = requestId
            self.approved = approved
            self.alwaysApprove = alwaysApprove
        }

        enum CodingKeys: String, CodingKey {
            case type
            case sessionId = "session_id"
            case requestId = "request_id"
            case approved
            case alwaysApprove = "always_approve"
        }
    }

    public struct Cancel: Encodable, Sendable {
        public let type: String = "cancel"
        public let sessionId: String

        public init(sessionId: String) {
            self.sessionId = sessionId
        }

        enum CodingKeys: String, CodingKey {
            case type
            case sessionId = "session_id"
        }
    }

    public struct InputResponse: Encodable, Sendable {
        public let type: String = "input_response"
        public let sessionId: String
        public let answers: [String: String]

        public init(sessionId: String, answers: [String: String]) {
            self.sessionId = sessionId
            self.answers = answers
        }

        enum CodingKeys: String, CodingKey {
            case type
            case sessionId = "session_id"
            case answers
        }
    }

    // MARK: - Encodable Conformance

    public func encode(to encoder: Encoder) throws {
        switch self {
        case .auth(let value):
            try value.encode(to: encoder)
        case .prompt(let value):
            try value.encode(to: encoder)
        case .approvalResponse(let value):
            try value.encode(to: encoder)
        case .cancel(let value):
            try value.encode(to: encoder)
        case .inputResponse(let value):
            try value.encode(to: encoder)
        }
    }
}
