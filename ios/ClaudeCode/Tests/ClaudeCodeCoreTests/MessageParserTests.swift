import XCTest
@testable import ClaudeCodeCore

final class MessageParserTests: XCTestCase {

    // MARK: - Server Message Parsing

    func testParseMessageType() throws {
        let json = """
        {"type":"message","session_id":"tab-1","role":"assistant","content":"Hello!","tool":null,"input":null}
        """
        let result = MessageParser.parse(json)
        XCTAssertNotNil(result)

        if case .message(let msg) = result {
            XCTAssertEqual(msg.sessionId, "tab-1")
            XCTAssertEqual(msg.role, "assistant")
            XCTAssertEqual(msg.content, "Hello!")
            XCTAssertNil(msg.tool)
        } else {
            XCTFail("Expected .message, got \(String(describing: result))")
        }
    }

    func testParseDeltaType() throws {
        let json = """
        {"type":"delta","session_id":"tab-2","content":"streamed chunk"}
        """
        let result = MessageParser.parse(json)
        XCTAssertNotNil(result)

        if case .delta(let delta) = result {
            XCTAssertEqual(delta.sessionId, "tab-2")
            XCTAssertEqual(delta.content, "streamed chunk")
        } else {
            XCTFail("Expected .delta, got \(String(describing: result))")
        }
    }

    func testParseApprovalRequestType() throws {
        let json = """
        {"type":"approval_request","session_id":"tab-1","request_id":"req-abc","tool":"Bash","description":"Run ls -la","input":{"command":"ls -la"}}
        """
        let result = MessageParser.parse(json)
        XCTAssertNotNil(result)

        if case .approvalRequest(let req) = result {
            XCTAssertEqual(req.sessionId, "tab-1")
            XCTAssertEqual(req.requestId, "req-abc")
            XCTAssertEqual(req.tool, "Bash")
            XCTAssertEqual(req.description, "Run ls -la")
            XCTAssertEqual(req.input?["command"], "ls -la")
        } else {
            XCTFail("Expected .approvalRequest, got \(String(describing: result))")
        }
    }

    func testParseCompleteType() throws {
        let json = """
        {"type":"complete","session_id":"tab-1","claude_session_id":"sess-xyz"}
        """
        let result = MessageParser.parse(json)
        XCTAssertNotNil(result)

        if case .complete(let complete) = result {
            XCTAssertEqual(complete.sessionId, "tab-1")
            XCTAssertEqual(complete.claudeSessionId, "sess-xyz")
        } else {
            XCTFail("Expected .complete, got \(String(describing: result))")
        }
    }

    func testParseErrorType() throws {
        let json = """
        {"type":"error","session_id":"tab-1","message":"Something went wrong"}
        """
        let result = MessageParser.parse(json)
        XCTAssertNotNil(result)

        if case .error(let err) = result {
            XCTAssertEqual(err.sessionId, "tab-1")
            XCTAssertEqual(err.message, "Something went wrong")
        } else {
            XCTFail("Expected .error, got \(String(describing: result))")
        }
    }

    func testParseToolStatusType() throws {
        let json = """
        {"type":"tool_status","session_id":"tab-1","status":"running","tool_id":"tool-123","tool":"Bash","description":"Running command"}
        """
        let result = MessageParser.parse(json)
        XCTAssertNotNil(result)

        if case .toolStatus(let status) = result {
            XCTAssertEqual(status.sessionId, "tab-1")
            XCTAssertEqual(status.status, "running")
            XCTAssertEqual(status.toolId, "tool-123")
            XCTAssertEqual(status.tool, "Bash")
            XCTAssertEqual(status.description, "Running command")
        } else {
            XCTFail("Expected .toolStatus, got \(String(describing: result))")
        }
    }

    func testParseUnknownTypeReturnsNil() {
        let json = """
        {"type":"unknown_type","data":"whatever"}
        """
        let result = MessageParser.parse(json)
        XCTAssertNil(result)
    }

    func testParseInvalidJsonReturnsNil() {
        let result = MessageParser.parse("not json at all")
        XCTAssertNil(result)
    }

    func testParseEmptyDataReturnsNil() {
        let result = MessageParser.parse(Data())
        XCTAssertNil(result)
    }

    func testParseMessageWithNullSessionId() throws {
        let json = """
        {"type":"delta","content":"hello"}
        """
        let result = MessageParser.parse(json)
        XCTAssertNotNil(result)

        if case .delta(let delta) = result {
            XCTAssertNil(delta.sessionId)
            XCTAssertEqual(delta.content, "hello")
        } else {
            XCTFail("Expected .delta")
        }
    }

    func testParseMessageWithExtraFieldsSucceeds() throws {
        let json = """
        {"type":"message","session_id":"tab-1","role":"assistant","content":"hi","extra_field":"ignored","another":123}
        """
        let result = MessageParser.parse(json)
        XCTAssertNotNil(result, "Parser should ignore unknown fields")
    }

    // MARK: - Tab Session ID Extraction

    func testTabSessionIdExtraction() throws {
        let messageJson = """
        {"type":"message","session_id":"tab-abc","role":"assistant","content":"test"}
        """
        let deltaJson = """
        {"type":"delta","session_id":"tab-def","content":"chunk"}
        """

        let msg = MessageParser.parse(messageJson)!
        let delta = MessageParser.parse(deltaJson)!

        XCTAssertEqual(msg.tabSessionId, "tab-abc")
        XCTAssertEqual(delta.tabSessionId, "tab-def")
    }

    // MARK: - Client Message Encoding

    func testEncodePromptMessage() throws {
        let prompt = ClientMessage.prompt(ClientMessage.Prompt(
            sessionId: "tab-1",
            text: "Hello Claude",
            claudeSessionId: "sess-abc",
            skipPermissions: false
        ))

        let jsonString = MessageParser.encodeToString(prompt)
        XCTAssertNotNil(jsonString)

        let data = jsonString!.data(using: .utf8)!
        let decoded = try JSONSerialization.jsonObject(with: data) as! [String: Any]

        XCTAssertEqual(decoded["type"] as? String, "prompt")
        XCTAssertEqual(decoded["session_id"] as? String, "tab-1")
        XCTAssertEqual(decoded["text"] as? String, "Hello Claude")
        XCTAssertEqual(decoded["claude_session_id"] as? String, "sess-abc")
        XCTAssertEqual(decoded["skip_permissions"] as? Bool, false)
    }

    func testEncodeApprovalResponse() throws {
        let response = ClientMessage.approvalResponse(ClientMessage.ApprovalResponse(
            sessionId: "tab-1",
            requestId: "req-xyz",
            approved: true,
            alwaysApprove: false
        ))

        let jsonString = MessageParser.encodeToString(response)
        XCTAssertNotNil(jsonString)

        let data = jsonString!.data(using: .utf8)!
        let decoded = try JSONSerialization.jsonObject(with: data) as! [String: Any]

        XCTAssertEqual(decoded["type"] as? String, "approval_response")
        XCTAssertEqual(decoded["session_id"] as? String, "tab-1")
        XCTAssertEqual(decoded["request_id"] as? String, "req-xyz")
        XCTAssertEqual(decoded["approved"] as? Bool, true)
        XCTAssertEqual(decoded["always_approve"] as? Bool, false)
    }

    func testEncodeCancelMessage() throws {
        let cancel = ClientMessage.cancel(ClientMessage.Cancel(sessionId: "tab-2"))

        let jsonString = MessageParser.encodeToString(cancel)
        XCTAssertNotNil(jsonString)

        let data = jsonString!.data(using: .utf8)!
        let decoded = try JSONSerialization.jsonObject(with: data) as! [String: Any]

        XCTAssertEqual(decoded["type"] as? String, "cancel")
        XCTAssertEqual(decoded["session_id"] as? String, "tab-2")
    }

    func testEncodeAuthMessage() throws {
        let auth = ClientMessage.auth(ClientMessage.Auth(token: "my-secret-token"))

        let jsonString = MessageParser.encodeToString(auth)
        XCTAssertNotNil(jsonString)

        let data = jsonString!.data(using: .utf8)!
        let decoded = try JSONSerialization.jsonObject(with: data) as! [String: Any]

        XCTAssertEqual(decoded["type"] as? String, "auth")
        XCTAssertEqual(decoded["token"] as? String, "my-secret-token")
    }

    // MARK: - Round Trip

    func testCompleteRoundTrip() throws {
        // Simulate a full server message -> parse -> validate cycle
        let serverMessages = [
            """
            {"type":"message","session_id":"s1","role":"assistant","content":"Hi there"}
            """,
            """
            {"type":"delta","session_id":"s1","content":"streaming..."}
            """,
            """
            {"type":"tool_status","session_id":"s1","status":"running","tool_id":"t1","tool":"Bash","description":"ls"}
            """,
            """
            {"type":"tool_status","session_id":"s1","status":"complete","tool_id":"t1","tool":"Bash"}
            """,
            """
            {"type":"complete","session_id":"s1","claude_session_id":"cs-1"}
            """
        ]

        for json in serverMessages {
            let result = MessageParser.parse(json)
            XCTAssertNotNil(result, "Failed to parse: \(json)")
            XCTAssertEqual(result?.tabSessionId, "s1")
        }
    }
}
