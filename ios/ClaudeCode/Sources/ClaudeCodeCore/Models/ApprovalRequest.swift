import Foundation

/// Pending approval request shown in a dialog.
public struct ApprovalRequest: Identifiable, Sendable {
    public let id: String
    public let requestId: String
    public let tool: String
    public let description: String
    public let input: [String: String]?

    public init(
        requestId: String,
        tool: String,
        description: String,
        input: [String: String]? = nil
    ) {
        self.id = requestId
        self.requestId = requestId
        self.tool = tool
        self.description = description
        self.input = input
    }
}
