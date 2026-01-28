import Foundation

/// Parses raw JSON data into ServerMessage instances.
public enum MessageParser {

    private static let decoder: JSONDecoder = {
        let decoder = JSONDecoder()
        return decoder
    }()

    /// Parse raw JSON data into a ServerMessage.
    /// Returns nil if the data cannot be parsed or the message type is unknown.
    public static func parse(_ data: Data) -> ServerMessage? {
        do {
            let message = try decoder.decode(ServerMessage.self, from: data)
            return message
        } catch {
            print("[MessageParser] Failed to parse: \(error.localizedDescription)")
            if let jsonString = String(data: data, encoding: .utf8) {
                print("[MessageParser] Raw JSON: \(jsonString)")
            }
            return nil
        }
    }

    /// Parse a JSON string into a ServerMessage.
    public static func parse(_ string: String) -> ServerMessage? {
        guard let data = string.data(using: .utf8) else { return nil }
        return parse(data)
    }

    /// Encode a ClientMessage to JSON Data.
    public static func encode(_ message: ClientMessage) -> Data? {
        let encoder = JSONEncoder()
        do {
            return try encoder.encode(message)
        } catch {
            print("[MessageParser] Failed to encode: \(error.localizedDescription)")
            return nil
        }
    }

    /// Encode a ClientMessage to a JSON string.
    public static func encodeToString(_ message: ClientMessage) -> String? {
        guard let data = encode(message) else { return nil }
        return String(data: data, encoding: .utf8)
    }
}
