import XCTest
@testable import ClaudeCodeCore

// MARK: - Mock WebSocket Client

final class MockWebSocketClient: WebSocketClientProtocol, @unchecked Sendable {
    var connectionState: ConnectionState = .disconnected
    var onConnectionStateChanged: (@Sendable (ConnectionState) -> Void)?
    var onMessageReceived: (@Sendable (ServerMessage) -> Void)?
    var onReconnected: (@Sendable ([String: Int]) -> Void)?

    var connectCalled = false
    var disconnectCalled = false
    var sentMessages: [ClientMessage] = []
    var sentRawMessages: [String] = []
    var lastUrl: String?
    var lastEventIds: [String: Int] = [:]

    func connect() {
        connectCalled = true
        connectionState = .connected
        onConnectionStateChanged?(.connected)
    }

    func disconnect() {
        disconnectCalled = true
        connectionState = .disconnected
        onConnectionStateChanged?(.disconnected)
    }

    func send(_ message: ClientMessage) {
        sentMessages.append(message)
    }

    func sendRaw(_ jsonString: String) {
        sentRawMessages.append(jsonString)
    }

    func updateServerUrl(_ url: String) {
        lastUrl = url
    }

    func updateLastEventId(_ sessionId: String, eventId: Int) {
        lastEventIds[sessionId] = eventId
    }

    func sendReconnect(tabSessionId: String, lastEventId: Int) {
        let msg = """
        {"type":"reconnect","session_id":"\(tabSessionId)","last_event_id":\(lastEventId)}
        """
        sentRawMessages.append(msg)
    }

    /// Simulate receiving a server message.
    func simulateMessage(_ message: ServerMessage) {
        onMessageReceived?(message)
    }
}

// MARK: - Tests

final class MultiSessionViewModelTests: XCTestCase {

    private var mockClient: MockWebSocketClient!
    private var viewModel: MultiSessionViewModel!

    override func setUp() {
        super.setUp()
        mockClient = MockWebSocketClient()
        viewModel = MultiSessionViewModel(wsClient: mockClient)
    }

    override func tearDown() {
        viewModel = nil
        mockClient = nil
        super.tearDown()
    }

    // MARK: - Session Management

    func testInitialState() {
        XCTAssertEqual(viewModel.sessions.count, 1)
        XCTAssertNotNil(viewModel.activeSession)
        XCTAssertEqual(viewModel.sessions.first?.title, "New Chat")
        XCTAssertTrue(mockClient.connectCalled)
    }

    func testCreateSession() {
        let result = viewModel.createSession()
        XCTAssertTrue(result)
        XCTAssertEqual(viewModel.sessions.count, 2)
        // Active session should be the new one
        XCTAssertEqual(viewModel.activeSessionId, viewModel.sessions.last?.id)
    }

    func testCreateSessionMaxLimit() {
        // Create up to max
        for _ in 1..<maxSessions {
            XCTAssertTrue(viewModel.createSession())
        }
        XCTAssertEqual(viewModel.sessions.count, maxSessions)

        // Should fail at max
        XCTAssertFalse(viewModel.createSession())
        XCTAssertEqual(viewModel.sessions.count, maxSessions)
    }

    func testSwitchToSession() {
        viewModel.createSession()
        let firstId = viewModel.sessions[0].id
        let secondId = viewModel.sessions[1].id

        viewModel.switchToSession(firstId)
        XCTAssertEqual(viewModel.activeSessionId, firstId)

        viewModel.switchToSession(secondId)
        XCTAssertEqual(viewModel.activeSessionId, secondId)
    }

    func testSwitchToInvalidSession() {
        let originalId = viewModel.activeSessionId
        viewModel.switchToSession("nonexistent-id")
        XCTAssertEqual(viewModel.activeSessionId, originalId)
    }

    func testCloseSessionWithMultiple() {
        viewModel.createSession()
        let firstId = viewModel.sessions[0].id
        let secondId = viewModel.sessions[1].id

        viewModel.switchToSession(secondId)
        viewModel.closeSession(secondId)

        XCTAssertEqual(viewModel.sessions.count, 1)
        XCTAssertEqual(viewModel.activeSessionId, firstId)
    }

    func testCloseLastSessionClearsInstead() {
        let sessionId = viewModel.sessions[0].id

        // Add a message first
        viewModel.sendMessage("test message")

        viewModel.closeSession(sessionId)

        // Session still exists but is cleared
        XCTAssertEqual(viewModel.sessions.count, 1)
        XCTAssertEqual(viewModel.sessions[0].id, sessionId)
        XCTAssertEqual(viewModel.sessions[0].title, "New Chat")
        XCTAssertTrue(viewModel.sessions[0].messages.isEmpty)
    }

    func testClearSession() {
        let sessionId = viewModel.activeSessionId
        viewModel.sendMessage("test")

        viewModel.clearSession(sessionId)

        XCTAssertTrue(viewModel.activeSession?.messages.isEmpty ?? true)
        XCTAssertNil(viewModel.activeSession?.claudeSessionId)
        XCTAssertEqual(viewModel.activeSession?.title, "New Chat")
        XCTAssertFalse(viewModel.activeSession?.isLoading ?? true)
    }

    // MARK: - Message Handling

    func testSendMessage() {
        viewModel.sendMessage("Hello")

        // Should have user message
        XCTAssertEqual(viewModel.activeSession?.messages.count, 1)
        XCTAssertEqual(viewModel.activeSession?.messages.first?.role, .user)
        XCTAssertEqual(viewModel.activeSession?.messages.first?.content, "Hello")
        XCTAssertTrue(viewModel.activeSession?.isLoading ?? false)

        // Should have sent via websocket (auth + prompt)
        XCTAssertFalse(mockClient.sentMessages.isEmpty)
    }

    func testSendEmptyMessageIgnored() {
        viewModel.sendMessage("")
        XCTAssertTrue(viewModel.activeSession?.messages.isEmpty ?? true)
    }

    func testSendWhitespaceOnlyMessageIgnored() {
        viewModel.sendMessage("   \n  ")
        XCTAssertTrue(viewModel.activeSession?.messages.isEmpty ?? true)
    }

    func testHandleServerMessageRouting() {
        // Create two sessions
        viewModel.createSession()
        let session1 = viewModel.sessions[0].id
        let session2 = viewModel.sessions[1].id

        // Send a message to session1
        let msg = ServerMessage.message(ServerMessage.Message(
            sessionId: session1,
            role: "assistant",
            content: "Response for session 1",
            tool: nil,
            input: nil
        ))
        mockClient.simulateMessage(msg)

        // Wait for main queue dispatch
        let expectation = expectation(description: "main queue")
        DispatchQueue.main.async { expectation.fulfill() }
        wait(for: [expectation], timeout: 1.0)

        // Session 1 should have the message
        let s1 = viewModel.sessions.first { $0.id == session1 }
        XCTAssertEqual(s1?.messages.count, 1)
        XCTAssertEqual(s1?.messages.first?.content, "Response for session 1")

        // Session 2 should be empty
        let s2 = viewModel.sessions.first { $0.id == session2 }
        XCTAssertTrue(s2?.messages.isEmpty ?? true)
    }

    func testHandleDeltaStreaming() {
        let sessionId = viewModel.activeSessionId

        // First delta creates streaming message
        mockClient.simulateMessage(ServerMessage.delta(ServerMessage.Delta(
            sessionId: sessionId,
            content: "Hello "
        )))

        let exp1 = expectation(description: "delta 1")
        DispatchQueue.main.async { exp1.fulfill() }
        wait(for: [exp1], timeout: 1.0)

        XCTAssertEqual(viewModel.activeSession?.messages.count, 1)
        XCTAssertEqual(viewModel.activeSession?.streamingContent, "Hello ")

        // Second delta appends
        mockClient.simulateMessage(ServerMessage.delta(ServerMessage.Delta(
            sessionId: sessionId,
            content: "World"
        )))

        let exp2 = expectation(description: "delta 2")
        DispatchQueue.main.async { exp2.fulfill() }
        wait(for: [exp2], timeout: 1.0)

        XCTAssertEqual(viewModel.activeSession?.messages.count, 1)
        XCTAssertEqual(viewModel.activeSession?.streamingContent, "Hello World")
        XCTAssertEqual(viewModel.activeSession?.messages.first?.content, "Hello World")
    }

    func testHandleComplete() {
        let sessionId = viewModel.activeSessionId

        // Send a message to set isLoading
        viewModel.sendMessage("test")

        // Simulate complete
        mockClient.simulateMessage(ServerMessage.complete(ServerMessage.Complete(
            sessionId: sessionId,
            claudeSessionId: "claude-session-123"
        )))

        let exp = expectation(description: "complete")
        DispatchQueue.main.async { exp.fulfill() }
        wait(for: [exp], timeout: 1.0)

        XCTAssertFalse(viewModel.activeSession?.isLoading ?? true)
        XCTAssertEqual(viewModel.activeSession?.claudeSessionId, "claude-session-123")
    }

    func testHandleError() {
        let sessionId = viewModel.activeSessionId

        mockClient.simulateMessage(ServerMessage.error(ServerMessage.Error(
            sessionId: sessionId,
            message: "Something broke"
        )))

        let exp = expectation(description: "error")
        DispatchQueue.main.async { exp.fulfill() }
        wait(for: [exp], timeout: 1.0)

        XCTAssertFalse(viewModel.activeSession?.isLoading ?? true)
        let lastMsg = viewModel.activeSession?.messages.last
        XCTAssertEqual(lastMsg?.role, .system)
        XCTAssertEqual(lastMsg?.content, "Error: Something broke")
    }

    func testHandleApprovalRequest() {
        let sessionId = viewModel.activeSessionId

        mockClient.simulateMessage(ServerMessage.approvalRequest(ServerMessage.ApprovalRequestMsg(
            sessionId: sessionId,
            requestId: "req-1",
            tool: "Bash",
            description: "Run dangerous command",
            input: ["command": "rm -rf /"]
        )))

        let exp = expectation(description: "approval")
        DispatchQueue.main.async { exp.fulfill() }
        wait(for: [exp], timeout: 1.0)

        XCTAssertNotNil(viewModel.activeSession?.pendingApproval)
        XCTAssertEqual(viewModel.activeSession?.pendingApproval?.tool, "Bash")
        XCTAssertEqual(viewModel.activeSession?.pendingApproval?.requestId, "req-1")
    }

    func testApproveRequest() {
        let sessionId = viewModel.activeSessionId

        // Set up approval request
        mockClient.simulateMessage(ServerMessage.approvalRequest(ServerMessage.ApprovalRequestMsg(
            sessionId: sessionId,
            requestId: "req-1",
            tool: "Bash",
            description: "test",
            input: nil
        )))

        let exp1 = expectation(description: "setup")
        DispatchQueue.main.async { exp1.fulfill() }
        wait(for: [exp1], timeout: 1.0)

        // Approve
        viewModel.approveRequest(true)

        XCTAssertNil(viewModel.activeSession?.pendingApproval)
        // Should have sent approval response
        let approvalMessages = mockClient.sentMessages.compactMap { msg -> ClientMessage.ApprovalResponse? in
            if case .approvalResponse(let resp) = msg { return resp }
            return nil
        }
        XCTAssertFalse(approvalMessages.isEmpty)
        XCTAssertTrue(approvalMessages.last?.approved ?? false)
    }

    func testHandleToolStatus() {
        let sessionId = viewModel.activeSessionId

        // Tool starts
        mockClient.simulateMessage(ServerMessage.toolStatus(ServerMessage.ToolStatus(
            sessionId: sessionId,
            status: "running",
            toolId: "tool-1",
            tool: "Bash",
            description: "Running ls"
        )))

        let exp1 = expectation(description: "running")
        DispatchQueue.main.async { exp1.fulfill() }
        wait(for: [exp1], timeout: 1.0)

        XCTAssertEqual(viewModel.activeSession?.activeTasks.count, 1)
        XCTAssertEqual(viewModel.activeSession?.activeTasks.first?.tool, "Bash")

        // Tool completes
        mockClient.simulateMessage(ServerMessage.toolStatus(ServerMessage.ToolStatus(
            sessionId: sessionId,
            status: "complete",
            toolId: "tool-1",
            tool: "Bash",
            description: nil
        )))

        let exp2 = expectation(description: "complete")
        DispatchQueue.main.async { exp2.fulfill() }
        wait(for: [exp2], timeout: 1.0)

        XCTAssertTrue(viewModel.activeSession?.activeTasks.isEmpty ?? true)
    }

    func testCancelRequest() {
        viewModel.sendMessage("test")

        viewModel.cancelRequest()

        XCTAssertFalse(viewModel.activeSession?.isLoading ?? true)
        XCTAssertNil(viewModel.activeSession?.streamingContent)

        let cancelMessages = mockClient.sentMessages.compactMap { msg -> ClientMessage.Cancel? in
            if case .cancel(let c) = msg { return c }
            return nil
        }
        XCTAssertFalse(cancelMessages.isEmpty)
    }

    // MARK: - Connection

    func testConnect() {
        XCTAssertTrue(mockClient.connectCalled)
    }

    func testDisconnect() {
        viewModel.disconnect()
        XCTAssertTrue(mockClient.disconnectCalled)
    }

    // MARK: - Attachments

    func testAddAttachment() {
        let attachment = Attachment(filename: "test.png", mimeType: "image/png", size: 1024)
        viewModel.addAttachment(attachment)
        XCTAssertEqual(viewModel.activeSession?.pendingAttachments.count, 1)
    }

    func testRemoveAttachment() {
        let attachment = Attachment(filename: "test.png", mimeType: "image/png", size: 1024)
        viewModel.addAttachment(attachment)
        viewModel.removeAttachment(attachment)
        XCTAssertTrue(viewModel.activeSession?.pendingAttachments.isEmpty ?? true)
    }
}
