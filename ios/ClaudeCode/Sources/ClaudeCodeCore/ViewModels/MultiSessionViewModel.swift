import Foundation

/// ViewModel for managing multiple chat sessions (tabs) and WebSocket communication.
/// Uses Foundation-only APIs so it compiles on Linux for the Core library target.
public final class MultiSessionViewModel: ObservableObject, @unchecked Sendable {

    // MARK: - Published State

    @Published public var sessions: [Session]
    @Published public var activeSessionId: String
    @Published public var connectionState: ConnectionState = .disconnected

    // MARK: - Dependencies

    private let wsClient: WebSocketClientProtocol
    private let settings: SettingsManager
    private let lock = NSLock()

    // MARK: - Offline Queue

    private struct PendingMessage {
        let id: String
        let sessionId: String
        let text: String
        let model: String?
        let createdAt: Date
    }

    private var pendingQueue: [PendingMessage] = []
    private let maxQueueDepth = 10
    private let queueExpiryInterval: TimeInterval = 3600  // 1 hour

    // MARK: - Computed

    public var activeSession: Session? {
        sessions.first { $0.id == activeSessionId }
    }

    // MARK: - Init

    public init(
        wsClient: WebSocketClientProtocol? = nil,
        settings: SettingsManager = .shared
    ) {
        let initialSession = Session()
        self.sessions = [initialSession]
        self.activeSessionId = initialSession.id
        self.settings = settings

        if let client = wsClient {
            self.wsClient = client
        } else {
            self.wsClient = WebSocketClient(serverUrl: settings.webSocketUrl)
        }

        setupCallbacks()
        connect()
    }

    // MARK: - Setup

    private func setupCallbacks() {
        wsClient.onConnectionStateChanged = { [weak self] state in
            DispatchQueue.main.async {
                self?.connectionState = state
            }
        }

        wsClient.onMessageReceived = { [weak self] message in
            DispatchQueue.main.async {
                self?.handleServerMessage(message)
            }
        }

        wsClient.onReconnected = { [weak self] lastEventIds in
            DispatchQueue.main.async {
                guard let self = self else { return }
                // Send reconnect messages for all tracked sessions
                for (sid, eid) in lastEventIds {
                    self.wsClient.sendReconnect(tabSessionId: sid, lastEventId: eid)
                }
                // Flush the offline queue
                self.flushPendingQueue()
            }
        }
    }

    // MARK: - Session Management

    @discardableResult
    public func createSession() -> Bool {
        guard sessions.count < maxSessions else { return false }
        let newSession = Session(modelName: settings.modelName)
        sessions.append(newSession)
        activeSessionId = newSession.id
        return true
    }

    public func switchToSession(_ sessionId: String) {
        if sessions.contains(where: { $0.id == sessionId }) {
            activeSessionId = sessionId
        }
    }

    public func closeSession(_ sessionId: String) {
        if sessions.count <= 1 {
            clearSession(sessionId)
            return
        }

        let index = sessions.firstIndex { $0.id == sessionId } ?? 0
        sessions.removeAll { $0.id == sessionId }

        if activeSessionId == sessionId {
            let newIndex = max(index - 1, 0)
            activeSessionId = sessions[newIndex].id
        }
    }

    public func clearSession(_ sessionId: String) {
        updateSession(sessionId) { session in
            var s = session
            s.messages = []
            s.claudeSessionId = nil
            s.title = "New Chat"
            s.isLoading = false
            s.streamingContent = nil
            s.streamingMessageId = nil
            s.pendingAttachments = []
            s.pendingApproval = nil
            s.pendingInputRequest = nil
            s.activeTasks = []
            return s
        }
    }

    public func setSessionModel(_ sessionId: String, model: String) {
        updateSession(sessionId) { session in
            var s = session
            s.modelName = model
            return s
        }
    }

    // MARK: - Connection

    public func connect() {
        wsClient.connect()
    }

    public func disconnect() {
        wsClient.disconnect()
    }

    public func reconnectWithCurrentSettings() {
        wsClient.updateServerUrl(settings.webSocketUrl)
    }

    // MARK: - User Actions

    public func sendMessage(_ text: String) {
        let sessionId = activeSessionId
        guard let session = sessions.first(where: { $0.id == sessionId }) else { return }

        let trimmedText = text.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmedText.isEmpty && session.pendingAttachments.isEmpty { return }

        let attachments = session.pendingAttachments
        let isConnected = connectionState == .connected

        let userMessage = ChatMessage(
            role: .user,
            content: trimmedText,
            attachments: attachments
        )

        updateSession(sessionId) { s in
            var s = s
            s.messages.append(userMessage)
            s.isLoading = isConnected
            s.pendingAttachments = []
            return s
        }

        // If disconnected, queue the message for later delivery
        if !isConnected {
            let model = session.modelName ?? settings.modelName
            let pending = PendingMessage(
                id: UUID().uuidString,
                sessionId: sessionId,
                text: trimmedText,
                model: model,
                createdAt: Date()
            )
            pendingQueue.append(pending)
            print("[MultiSessionViewModel] Offline: queued message for session \(sessionId)")
            return
        }

        // Convert attachments to wire format
        let attachmentData: [AttachmentData]? = attachments.isEmpty ? nil : attachments.compactMap { att in
            guard let data = att.data else { return nil }
            return AttachmentData(filename: att.filename, data: data, mimeType: att.mimeType)
        }

        let currentSession = sessions.first(where: { $0.id == sessionId })
        let claudeSessionId = currentSession?.claudeSessionId
        let model = currentSession?.modelName ?? settings.modelName

        let prompt = ClientMessage.Prompt(
            sessionId: sessionId,
            text: trimmedText,
            claudeSessionId: claudeSessionId,
            attachments: attachmentData?.isEmpty == true ? nil : attachmentData,
            skipPermissions: settings.skipPermissions,
            model: model
        )

        // Send auth if token is set
        let token = settings.authToken
        if !token.isEmpty {
            wsClient.send(.auth(ClientMessage.Auth(token: token)))
        }

        wsClient.send(.prompt(prompt))
    }

    public func addAttachment(_ attachment: Attachment) {
        updateSession(activeSessionId) { s in
            var s = s
            s.pendingAttachments.append(attachment)
            return s
        }
    }

    public func removeAttachment(_ attachment: Attachment) {
        updateSession(activeSessionId) { s in
            var s = s
            s.pendingAttachments.removeAll { $0.id == attachment.id }
            return s
        }
    }

    public func approveRequest(_ approved: Bool, alwaysApprove: Bool = false) {
        let sessionId = activeSessionId
        guard let session = sessions.first(where: { $0.id == sessionId }),
              let request = session.pendingApproval else { return }

        let response = ClientMessage.ApprovalResponse(
            sessionId: sessionId,
            requestId: request.requestId,
            approved: approved,
            alwaysApprove: alwaysApprove
        )
        wsClient.send(.approvalResponse(response))

        updateSession(sessionId) { s in
            var s = s
            s.pendingApproval = nil
            return s
        }
    }

    public func respondToInputRequest(_ sessionId: String, answers: [String: String]) {
        guard let session = sessions.first(where: { $0.id == sessionId }),
              session.pendingInputRequest != nil else { return }

        let response = ClientMessage.InputResponse(
            sessionId: sessionId,
            answers: answers
        )
        wsClient.send(.inputResponse(response))

        updateSession(sessionId) { s in
            var s = s
            s.pendingInputRequest = nil
            return s
        }
    }

    public func cancelRequest() {
        let sessionId = activeSessionId
        wsClient.send(.cancel(ClientMessage.Cancel(sessionId: sessionId)))

        updateSession(sessionId) { s in
            var s = s
            s.isLoading = false
            s.streamingContent = nil
            s.streamingMessageId = nil
            return s
        }
    }

    // MARK: - Offline Queue Flush

    private func flushPendingQueue() {
        // Remove expired messages
        let cutoff = Date().addingTimeInterval(-queueExpiryInterval)
        pendingQueue.removeAll { $0.createdAt < cutoff }

        // Send up to maxQueueDepth pending messages
        let toSend = Array(pendingQueue.prefix(maxQueueDepth))
        for msg in toSend {
            guard let session = sessions.first(where: { $0.id == msg.sessionId }) else { continue }

            let prompt = ClientMessage.Prompt(
                sessionId: msg.sessionId,
                text: msg.text,
                claudeSessionId: session.claudeSessionId,
                attachments: nil,
                skipPermissions: settings.skipPermissions,
                model: msg.model
            )
            wsClient.send(.prompt(prompt))

            updateSession(msg.sessionId) { s in
                var s = s
                s.isLoading = true
                return s
            }
        }

        // Remove sent messages
        let sentIds = Set(toSend.map { $0.id })
        pendingQueue.removeAll { sentIds.contains($0.id) }
    }

    // MARK: - Server Message Handling

    private func handleServerMessage(_ message: ServerMessage) {
        let targetSessionId = message.tabSessionId ?? activeSessionId

        switch message {
        case .message(let msg):
            finalizeStreamingMessage(targetSessionId)

            let role: MessageRole
            switch msg.role {
            case "assistant": role = .assistant
            case "tool_use": role = .toolUse
            default: role = .system
            }

            let chatMessage = ChatMessage(
                role: role,
                content: msg.content ?? "",
                tool: msg.tool,
                toolInput: msg.input
            )
            addMessage(targetSessionId, message: chatMessage)

        case .delta(let delta):
            updateSession(targetSessionId) { session in
                var s = session
                let currentContent = s.streamingContent ?? ""
                let newContent = currentContent + delta.content

                if s.streamingMessageId == nil {
                    let newMessage = ChatMessage(role: .assistant, content: delta.content)
                    s.messages.append(newMessage)
                    s.streamingContent = newContent
                    s.streamingMessageId = newMessage.id
                } else {
                    s.messages = s.messages.map { msg in
                        if msg.id == s.streamingMessageId {
                            var updated = msg
                            updated.content = newContent
                            return updated
                        }
                        return msg
                    }
                    s.streamingContent = newContent
                }
                return s
            }

        case .approvalRequest(let req):
            updateSession(targetSessionId) { s in
                var s = s
                s.pendingApproval = ApprovalRequest(
                    requestId: req.requestId,
                    tool: req.tool,
                    description: req.description,
                    input: req.input
                )
                return s
            }

        case .complete(let complete):
            finalizeStreamingMessage(targetSessionId)
            updateSession(targetSessionId) { s in
                var s = s
                s.isLoading = false
                s.activeTasks = []
                if let csId = complete.claudeSessionId {
                    s.claudeSessionId = csId
                }
                s.title = s.generateTitle()
                return s
            }

        case .error(let err):
            finalizeStreamingMessage(targetSessionId)
            updateSession(targetSessionId) { s in
                var s = s
                s.isLoading = false
                s.activeTasks = []
                s.messages.append(ChatMessage(
                    role: .system,
                    content: "Error: \(err.message)"
                ))
                return s
            }

        case .toolStatus(let status):
            updateSession(targetSessionId) { s in
                var s = s
                switch status.status {
                case "running":
                    let task = ActiveTask(
                        toolId: status.toolId,
                        tool: status.tool ?? "Unknown",
                        description: status.description ?? ""
                    )
                    s.activeTasks.append(task)
                case "complete":
                    s.activeTasks.removeAll { $0.toolId == status.toolId }
                default:
                    break
                }
                return s
            }

        case .replayStart(let replay):
            print("[MultiSessionViewModel] Replay start for session \(targetSessionId) (partial=\(replay.partial ?? false))")

        case .replayEnd:
            print("[MultiSessionViewModel] Replay end for session \(targetSessionId)")

        case .sessionExpired:
            print("[MultiSessionViewModel] Session expired: \(targetSessionId)")
            // Clear the CLI session ID so the next message starts a fresh session
            updateSession(targetSessionId) { s in
                var s = s
                s.claudeSessionId = nil
                return s
            }

        case .inputRequest(let req):
            print("[MultiSessionViewModel] Input request for session \(targetSessionId): \(req.questions.count) question(s)")
            updateSession(targetSessionId) { s in
                var s = s
                s.pendingInputRequest = req
                return s
            }
        }
    }

    // MARK: - Helpers

    private func finalizeStreamingMessage(_ sessionId: String) {
        updateSession(sessionId) { s in
            var s = s
            s.streamingContent = nil
            s.streamingMessageId = nil
            return s
        }
    }

    private func addMessage(_ sessionId: String, message: ChatMessage) {
        updateSession(sessionId) { s in
            var s = s
            s.messages.append(message)
            return s
        }
    }

    private func updateSession(_ sessionId: String, transform: (Session) -> Session) {
        sessions = sessions.map { session in
            if session.id == sessionId {
                return transform(session)
            }
            return session
        }
    }
}
