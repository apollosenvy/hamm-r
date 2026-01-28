import Foundation

/// Represents a file attachment selected by the user.
public struct Attachment: Identifiable, Codable, Sendable, Equatable {
    public let id: String
    public let filename: String
    public let mimeType: String
    public let size: Int64
    /// Base64-encoded data, populated when ready to send.
    public var data: String?

    public init(
        id: String = UUID().uuidString,
        filename: String,
        mimeType: String,
        size: Int64 = 0,
        data: String? = nil
    ) {
        self.id = id
        self.filename = filename
        self.mimeType = mimeType
        self.size = size
        self.data = data
    }

    enum CodingKeys: String, CodingKey {
        case id
        case filename
        case mimeType = "mime_type"
        case size
        case data
    }
}

/// Attachment data for sending over WebSocket (base64 encoded).
public struct AttachmentData: Codable, Sendable {
    public let filename: String
    public let data: String
    public let mimeType: String

    public init(filename: String, data: String, mimeType: String) {
        self.filename = filename
        self.data = data
        self.mimeType = mimeType
    }

    enum CodingKeys: String, CodingKey {
        case filename
        case data
        case mimeType = "mime_type"
    }
}
