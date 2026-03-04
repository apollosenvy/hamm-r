import Foundation

/// Messages received from the WebSocket server.
/// Manually decoded via the `type` field discriminator.
public enum ServerMessage: Sendable {
    case message(Message)
    case delta(Delta)
    case approvalRequest(ApprovalRequestMsg)
    case complete(Complete)
    case error(Error)
    case toolStatus(ToolStatus)
    case replayStart(ReplayStart)
    case replayEnd(ReplayEnd)
    case sessionExpired(SessionExpired)
    case inputRequest(InputRequestMsg)

    // MARK: - Associated Value Types

    public struct Message: Codable, Sendable {
        public let sessionId: String?
        public let role: String
        public let content: String?
        public let tool: String?
        public let input: [String: String]?

        enum CodingKeys: String, CodingKey {
            case sessionId = "session_id"
            case role
            case content
            case tool
            case input
        }
    }

    public struct Delta: Codable, Sendable {
        public let sessionId: String?
        public let content: String

        enum CodingKeys: String, CodingKey {
            case sessionId = "session_id"
            case content
        }
    }

    public struct ApprovalRequestMsg: Codable, Sendable {
        public let sessionId: String?
        public let requestId: String
        public let tool: String
        public let description: String
        public let input: [String: String]?

        enum CodingKeys: String, CodingKey {
            case sessionId = "session_id"
            case requestId = "request_id"
            case tool
            case description
            case input
        }
    }

    public struct Complete: Codable, Sendable {
        public let sessionId: String?
        public let claudeSessionId: String?

        enum CodingKeys: String, CodingKey {
            case sessionId = "session_id"
            case claudeSessionId = "claude_session_id"
        }
    }

    public struct Error: Codable, Sendable {
        public let sessionId: String?
        public let message: String

        enum CodingKeys: String, CodingKey {
            case sessionId = "session_id"
            case message
        }
    }

    public struct ToolStatus: Codable, Sendable {
        public let sessionId: String?
        public let status: String
        public let toolId: String
        public let tool: String?
        public let description: String?

        enum CodingKeys: String, CodingKey {
            case sessionId = "session_id"
            case status
            case toolId = "tool_id"
            case tool
            case description
        }
    }

    public struct ReplayStart: Codable, Sendable {
        public let sessionId: String?
        public let partial: Bool?

        enum CodingKeys: String, CodingKey {
            case sessionId = "session_id"
            case partial
        }
    }

    public struct ReplayEnd: Codable, Sendable {
        public let sessionId: String?

        enum CodingKeys: String, CodingKey {
            case sessionId = "session_id"
        }
    }

    public struct SessionExpired: Codable, Sendable {
        public let sessionId: String?

        enum CodingKeys: String, CodingKey {
            case sessionId = "session_id"
        }
    }

    public struct InputRequestMsg: Codable, Sendable {
        public let sessionId: String?
        public let toolUseId: String
        public let questions: [InputQuestion]

        enum CodingKeys: String, CodingKey {
            case sessionId = "session_id"
            case toolUseId = "tool_use_id"
            case questions
        }
    }

    public struct InputQuestion: Codable, Sendable {
        public let question: String
        public let header: String?
        public let options: [InputOption]
        public let multiSelect: Bool?

        enum CodingKeys: String, CodingKey {
            case question
            case header
            case options
            case multiSelect
        }
    }

    public struct InputOption: Codable, Sendable {
        public let label: String
        public let description: String?
    }

    /// Extract the tab session ID from any server message variant.
    public var tabSessionId: String? {
        switch self {
        case .message(let m): return m.sessionId
        case .delta(let d): return d.sessionId
        case .approvalRequest(let a): return a.sessionId
        case .complete(let c): return c.sessionId
        case .error(let e): return e.sessionId
        case .toolStatus(let t): return t.sessionId
        case .replayStart(let r): return r.sessionId
        case .replayEnd(let r): return r.sessionId
        case .sessionExpired(let s): return s.sessionId
        case .inputRequest(let i): return i.sessionId
        }
    }
}

// MARK: - Manual Decodable

extension ServerMessage: Decodable {
    private enum TypeKey: String, CodingKey {
        case type
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: TypeKey.self)
        let type = try container.decode(String.self, forKey: .type)

        let singleContainer = try decoder.singleValueContainer()

        switch type {
        case "message":
            let value = try singleContainer.decode(Message.self)
            self = .message(value)
        case "delta":
            let value = try singleContainer.decode(Delta.self)
            self = .delta(value)
        case "approval_request":
            let value = try singleContainer.decode(ApprovalRequestMsg.self)
            self = .approvalRequest(value)
        case "complete":
            let value = try singleContainer.decode(Complete.self)
            self = .complete(value)
        case "error":
            let value = try singleContainer.decode(Error.self)
            self = .error(value)
        case "tool_status":
            let value = try singleContainer.decode(ToolStatus.self)
            self = .toolStatus(value)
        case "replay_start":
            let value = try singleContainer.decode(ReplayStart.self)
            self = .replayStart(value)
        case "replay_end":
            let value = try singleContainer.decode(ReplayEnd.self)
            self = .replayEnd(value)
        case "session_expired":
            let value = try singleContainer.decode(SessionExpired.self)
            self = .sessionExpired(value)
        case "input_request":
            let value = try singleContainer.decode(InputRequestMsg.self)
            self = .inputRequest(value)
        default:
            throw DecodingError.dataCorruptedError(
                forKey: .type,
                in: container,
                debugDescription: "Unknown server message type: \(type)"
            )
        }
    }
}
