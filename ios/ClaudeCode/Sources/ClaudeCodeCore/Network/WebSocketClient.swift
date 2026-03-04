import Foundation

// MARK: - Protocol

/// Protocol for WebSocket communication with the bridge server.
public protocol WebSocketClientProtocol: AnyObject, Sendable {
    var connectionState: ConnectionState { get }
    var onConnectionStateChanged: (@Sendable (ConnectionState) -> Void)? { get set }
    var onMessageReceived: (@Sendable (ServerMessage) -> Void)? { get set }
    var onReconnected: (@Sendable ([String: Int]) -> Void)? { get set }

    func connect()
    func disconnect()
    func send(_ message: ClientMessage)
    func sendRaw(_ jsonString: String)
    func updateServerUrl(_ url: String)
    func updateLastEventId(_ sessionId: String, eventId: Int)
    func sendReconnect(tabSessionId: String, lastEventId: Int)
}

// MARK: - Implementation

/// WebSocket client using URLSessionWebSocketTask for communicating
/// with the Claude Code bridge server.
public final class WebSocketClient: NSObject, WebSocketClientProtocol, @unchecked Sendable {

    // MARK: - Properties

    private var serverUrl: String
    private var urlSession: URLSession?
    private var webSocketTask: URLSessionWebSocketTask?

    private let encoder = JSONEncoder()
    private let lock = NSLock()

    private var _connectionState: ConnectionState = .disconnected
    public var connectionState: ConnectionState {
        lock.lock()
        defer { lock.unlock() }
        return _connectionState
    }

    public var onConnectionStateChanged: (@Sendable (ConnectionState) -> Void)?
    public var onMessageReceived: (@Sendable (ServerMessage) -> Void)?
    public var onReconnected: (@Sendable ([String: Int]) -> Void)?

    /// Track highest event_id per session for reconnect replay
    private var lastEventIds: [String: Int] = [:]

    private var reconnectAttempts = 0
    private let maxReconnectAttempts = 5
    private var reconnectWorkItem: DispatchWorkItem?
    private var intentionalDisconnect = false

    // MARK: - Init

    public init(serverUrl: String = "ws://localhost:8765") {
        self.serverUrl = serverUrl
        super.init()
        self.urlSession = URLSession(
            configuration: .default,
            delegate: self,
            delegateQueue: OperationQueue()
        )
    }

    // MARK: - Public Methods

    public func connect() {
        lock.lock()
        guard _connectionState != .connecting && _connectionState != .connected else {
            lock.unlock()
            return
        }
        intentionalDisconnect = false
        setConnectionState(.connecting)
        lock.unlock()

        guard let url = URL(string: serverUrl) else {
            setConnectionState(.error)
            return
        }

        var request = URLRequest(url: url)
        request.timeoutInterval = 10

        let task = urlSession?.webSocketTask(with: request)
        lock.lock()
        webSocketTask = task
        lock.unlock()

        task?.resume()
        receiveMessage()
    }

    public func disconnect() {
        lock.lock()
        intentionalDisconnect = true
        reconnectAttempts = maxReconnectAttempts
        reconnectWorkItem?.cancel()
        reconnectWorkItem = nil
        let task = webSocketTask
        webSocketTask = nil
        lock.unlock()

        task?.cancel(with: .normalClosure, reason: nil)
        setConnectionState(.disconnected)
    }

    public func send(_ message: ClientMessage) {
        guard connectionState == .connected else {
            return
        }

        do {
            let data = try encoder.encode(message)
            guard let jsonString = String(data: data, encoding: .utf8) else { return }
            sendRaw(jsonString)
        } catch {
            print("[WebSocketClient] Encode error: \(error.localizedDescription)")
        }
    }

    public func sendRaw(_ jsonString: String) {
        let wsMessage = URLSessionWebSocketTask.Message.string(jsonString)

        lock.lock()
        let task = webSocketTask
        lock.unlock()

        task?.send(wsMessage) { error in
            if let error = error {
                print("[WebSocketClient] Send error: \(error.localizedDescription)")
            }
        }
    }

    public func updateLastEventId(_ sessionId: String, eventId: Int) {
        lock.lock()
        lastEventIds[sessionId] = eventId
        lock.unlock()
    }

    public func sendReconnect(tabSessionId: String, lastEventId: Int) {
        let msg = """
        {"type":"reconnect","session_id":"\(tabSessionId)","last_event_id":\(lastEventId)}
        """.trimmingCharacters(in: .whitespacesAndNewlines)
        sendRaw(msg)
    }

    public func updateServerUrl(_ url: String) {
        lock.lock()
        guard url != serverUrl else {
            lock.unlock()
            return
        }
        serverUrl = url
        lock.unlock()

        disconnect()

        lock.lock()
        reconnectAttempts = 0
        intentionalDisconnect = false
        lock.unlock()

        connect()
    }

    // MARK: - Private Methods

    private func setConnectionState(_ state: ConnectionState) {
        lock.lock()
        _connectionState = state
        lock.unlock()
        onConnectionStateChanged?(state)
    }

    private func receiveMessage() {
        lock.lock()
        let task = webSocketTask
        lock.unlock()

        task?.receive { [weak self] result in
            guard let self = self else { return }

            switch result {
            case .success(let wsMessage):
                switch wsMessage {
                case .string(let text):
                    if let data = text.data(using: .utf8) {
                        // Track event_id for reconnect replay
                        self.trackEventId(from: data)
                        let parsed = MessageParser.parse(data)
                        if let serverMessage = parsed {
                            self.onMessageReceived?(serverMessage)
                        }
                    }
                case .data(let data):
                    self.trackEventId(from: data)
                    if let serverMessage = MessageParser.parse(data) {
                        self.onMessageReceived?(serverMessage)
                    }
                @unknown default:
                    break
                }
                // Continue receiving
                self.receiveMessage()

            case .failure(let error):
                print("[WebSocketClient] Receive error: \(error.localizedDescription)")
                self.handleDisconnection()
            }
        }
    }

    private func trackEventId(from data: Data) {
        // Best-effort extraction of event_id and session_id from raw JSON
        guard let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let eventId = json["event_id"] as? Int,
              let sessionId = json["session_id"] as? String else { return }
        updateLastEventId(sessionId, eventId: eventId)
    }

    private func handleDisconnection() {
        lock.lock()
        webSocketTask = nil
        let wasIntentional = intentionalDisconnect
        lock.unlock()

        if wasIntentional {
            setConnectionState(.disconnected)
        } else {
            setConnectionState(.error)
            scheduleReconnect()
        }
    }

    private func scheduleReconnect() {
        lock.lock()
        guard reconnectAttempts < maxReconnectAttempts else {
            lock.unlock()
            print("[WebSocketClient] Max reconnect attempts reached")
            return
        }
        let attempt = reconnectAttempts
        reconnectAttempts += 1
        lock.unlock()

        let delaySeconds = min(Double(1 << attempt), 30.0)
        print("[WebSocketClient] Reconnecting in \(delaySeconds)s (attempt \(attempt + 1))")

        let workItem = DispatchWorkItem { [weak self] in
            self?.connect()
        }

        lock.lock()
        reconnectWorkItem = workItem
        lock.unlock()

        DispatchQueue.global().asyncAfter(deadline: .now() + delaySeconds, execute: workItem)
    }
}

// MARK: - URLSessionWebSocketDelegate

extension WebSocketClient: URLSessionWebSocketDelegate {

    public func urlSession(
        _ session: URLSession,
        webSocketTask: URLSessionWebSocketTask,
        didOpenWithProtocol protocol: String?
    ) {
        print("[WebSocketClient] Connected")
        lock.lock()
        reconnectAttempts = 0
        let eventIds = lastEventIds
        lock.unlock()
        setConnectionState(.connected)

        // Notify ViewModel to send reconnect messages and flush offline queue
        onReconnected?(eventIds)
    }

    public func urlSession(
        _ session: URLSession,
        webSocketTask: URLSessionWebSocketTask,
        didCloseWith closeCode: URLSessionWebSocketTask.CloseCode,
        reason: Data?
    ) {
        print("[WebSocketClient] Closed with code: \(closeCode.rawValue)")
        handleDisconnection()
    }

    public func urlSession(
        _ session: URLSession,
        task: URLSessionTask,
        didCompleteWithError error: (any Swift.Error)?
    ) {
        if let error = error {
            print("[WebSocketClient] Task error: \(error.localizedDescription)")
            handleDisconnection()
        }
    }
}
