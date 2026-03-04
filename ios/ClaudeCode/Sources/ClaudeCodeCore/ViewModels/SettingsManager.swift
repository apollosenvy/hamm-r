import Foundation

// MARK: - Protocol

/// Protocol for settings persistence, abstracted for testability.
public protocol SettingsStore: AnyObject, Sendable {
    var serverHost: String { get set }
    var serverPort: Int { get set }
    var useWSS: Bool { get set }
    var authToken: String { get set }
    var skipPermissions: Bool { get set }
    var modelName: String { get set }
}

// MARK: - UserDefaults Implementation

/// Settings manager backed by UserDefaults.
/// On a real iOS device, consider migrating to Keychain for the auth token.
public final class SettingsManager: SettingsStore, ObservableObject, @unchecked Sendable {

    public static let shared = SettingsManager()

    private let defaults: UserDefaults
    private let lock = NSLock()

    private enum Keys {
        static let serverHost = "claude_server_host"
        static let serverPort = "claude_server_port"
        static let useWSS = "claude_use_wss"
        static let authToken = "claude_auth_token"
        static let skipPermissions = "claude_skip_permissions"
        static let modelName = "claude_model_name"
    }

    private static let defaultHost = "your-server.example.com"
    private static let defaultPort = 8765
    private static let defaultModel = "sonnet"

    public init(defaults: UserDefaults = .standard) {
        self.defaults = defaults

        // Register defaults
        defaults.register(defaults: [
            Keys.serverHost: Self.defaultHost,
            Keys.serverPort: Self.defaultPort,
            Keys.useWSS: false,
            Keys.authToken: "",
            Keys.skipPermissions: false,
            Keys.modelName: Self.defaultModel
        ])
    }

    // MARK: - Properties

    public var serverHost: String {
        get {
            lock.lock()
            defer { lock.unlock() }
            return defaults.string(forKey: Keys.serverHost) ?? Self.defaultHost
        }
        set {
            lock.lock()
            defaults.set(newValue, forKey: Keys.serverHost)
            lock.unlock()
            objectWillChange.send()
        }
    }

    public var serverPort: Int {
        get {
            lock.lock()
            defer { lock.unlock() }
            let val = defaults.integer(forKey: Keys.serverPort)
            return val == 0 ? Self.defaultPort : val
        }
        set {
            lock.lock()
            defaults.set(newValue, forKey: Keys.serverPort)
            lock.unlock()
            objectWillChange.send()
        }
    }

    public var useWSS: Bool {
        get {
            lock.lock()
            defer { lock.unlock() }
            return defaults.bool(forKey: Keys.useWSS)
        }
        set {
            lock.lock()
            defaults.set(newValue, forKey: Keys.useWSS)
            lock.unlock()
            objectWillChange.send()
        }
    }

    public var authToken: String {
        get {
            lock.lock()
            defer { lock.unlock() }
            return defaults.string(forKey: Keys.authToken) ?? ""
        }
        set {
            lock.lock()
            defaults.set(newValue, forKey: Keys.authToken)
            lock.unlock()
            objectWillChange.send()
        }
    }

    public var skipPermissions: Bool {
        get {
            lock.lock()
            defer { lock.unlock() }
            return defaults.bool(forKey: Keys.skipPermissions)
        }
        set {
            lock.lock()
            defaults.set(newValue, forKey: Keys.skipPermissions)
            lock.unlock()
            objectWillChange.send()
        }
    }

    public var modelName: String {
        get {
            lock.lock()
            defer { lock.unlock() }
            return defaults.string(forKey: Keys.modelName) ?? Self.defaultModel
        }
        set {
            lock.lock()
            defaults.set(newValue, forKey: Keys.modelName)
            lock.unlock()
            objectWillChange.send()
        }
    }

    // MARK: - Computed

    /// Build the full WebSocket URL from current settings.
    public var webSocketUrl: String {
        let scheme = useWSS ? "wss" : "ws"
        return "\(scheme)://\(serverHost):\(serverPort)"
    }
}
