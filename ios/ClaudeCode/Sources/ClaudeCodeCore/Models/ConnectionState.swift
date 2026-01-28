import Foundation

/// WebSocket connection state.
public enum ConnectionState: String, Sendable {
    case disconnected
    case connecting
    case connected
    case error
}
