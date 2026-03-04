# HAMM-R -- Architecture

## System Overview

HAMM-R is a cross-platform mobile client that connects to a self-hosted bridge server, which in turn spawns and manages Claude Code CLI subprocesses. The system is designed so that all computation and API access happens on the server side; the mobile clients are thin presentation layers that send prompts, receive streaming responses, and handle tool approval dialogs.

```
+-------------------+          WebSocket (WS/WSS)          +-------------------+
|                   | <----------------------------------> |                   |
|   Android App     |          JSON messages               |   Bridge Server   |
|   (Kotlin/Compose)|                                      |   (Python/asyncio)|
|                   |                                      |                   |
+-------------------+                                      +--------+----------+
                                                                    |
+-------------------+          WebSocket (WS/WSS)                   |  stdin/stdout
|                   | <----------------------------------> |        |  (stream-json)
|   iOS App         |          JSON messages               |        v
|   (SwiftUI)       |                                      +-------------------+
|                   |                                      |                   |
+-------------------+                                      |   Claude Code CLI |
                                                           |   (one per tab    |
                                                           |    session)       |
                                                           +-------------------+
                                                                    |
                                                                    | Anthropic API
                                                                    v
                                                           +-------------------+
                                                           |                   |
                                                           |   Claude API      |
                                                           |                   |
                                                           +-------------------+
```

## Architecture Diagram

```
+============================================================================+
|                              MOBILE CLIENT                                  |
|                                                                            |
|  +------------------+    +-------------------+    +--------------------+   |
|  | SessionTabBar    |    | ChatScreen/View   |    | SettingsScreen     |   |
|  | (tab management) |    | (message list,    |    | (host, port, WSS, |   |
|  |                  |    |  input bar,       |    |  auth token,       |   |
|  |                  |    |  approval dialog) |    |  skip permissions) |   |
|  +--------+---------+    +--------+----------+    +--------------------+   |
|           |                       |                                        |
|  +--------+-----------------------+----------+                             |
|  |         MultiSessionViewModel             |                             |
|  |  - manages List<Session> (up to 5)        |                             |
|  |  - routes server messages by session_id   |                             |
|  |  - handles streaming delta accumulation   |                             |
|  |  - persists to Room DB (Android) /        |                             |
|  |    UserDefaults (iOS)                     |                             |
|  +--------+----------------------------------+                             |
|           |                                                                |
|  +--------+-------------+                                                  |
|  |   WebSocketClient    |                                                  |
|  |  - OkHttp (Android)  |                                                  |
|  |  - URLSession (iOS)  |                                                  |
|  |  - auto-reconnect    |                                                  |
|  |  - exponential       |                                                  |
|  |    backoff            |                                                  |
|  +-----------+-----------+                                                  |
+============================================================================+
               |
               | WebSocket (WS or WSS)
               | JSON protocol (see protocol.md)
               |
+============================================================================+
|                            BRIDGE SERVER                                    |
|                                                                            |
|  +-------------------+                                                     |
|  | handle_client()   |  <-- one coroutine per WebSocket connection         |
|  |  - auth handshake |                                                     |
|  |  - message router |                                                     |
|  +--------+----------+                                                     |
|           |                                                                |
|  +--------+------------+                                                   |
|  |   SessionManager    |                                                   |
|  |  - Dict[str, Bridge]|  <-- up to --max-sessions (default 5)            |
|  |  - rate limiters    |                                                   |
|  |  - task tracking    |                                                   |
|  +--------+------------+                                                   |
|           |                                                                |
|  +--------+------------+    +--------+------------+                        |
|  |   ClaudeBridge #1   |    |   ClaudeBridge #2   |   ...                  |
|  |  - subprocess mgmt  |    |  - subprocess mgmt  |                       |
|  |  - stream parsing   |    |  - stream parsing   |                       |
|  |  - approval routing |    |  - approval routing |                       |
|  |  - attachment temp  |    |  - attachment temp  |                       |
|  +--------+------------+    +---------------------+                        |
|           |                                                                |
+============================================================================+
            |
            | stdin: stream-json (prompt, approval)
            | stdout: stream-json (assistant, delta, tool_use, result)
            |
+============================================================================+
|                          CLAUDE CODE CLI                                    |
|  claude --output-format stream-json --input-format stream-json             |
|         --permission-mode delegate [--resume <session_id>]                 |
+============================================================================+
```

## Component Descriptions

### Android App (`android/`)

- **Language:** Kotlin with Jetpack Compose
- **Min SDK:** API 26 (Android 8.0)
- **Key packages:**
  - `com.hammr.app.ui` -- Compose UI: `ChatScreen`, `MessageBubble`, `InputBar`, `ApprovalDialog`, `SessionTabBar`, `SettingsScreen`
  - `com.hammr.app.viewmodel` -- `MultiSessionViewModel` manages session state, message routing, attachment conversion, and persistence
  - `com.hammr.app.network` -- `WebSocketClient` wraps OkHttp WebSocket with auto-reconnect and exponential backoff
  - `com.hammr.app.model` -- Data classes: `Session`, `ChatMessage`, `ClientMessage`, `ServerMessage`, `Attachment`, `ActiveTask`
  - `com.hammr.app.data` -- Room database: `AppDatabase`, `SessionEntity`, `MessageEntity`, `SessionDao`, `MessageDao`, `SessionRepository`
  - `com.hammr.app` -- `Settings` (EncryptedSharedPreferences), `MainActivity`

### iOS App (`ios/ClaudeCode/`)

- **Language:** Swift with SwiftUI
- **Structure:** Swift Package Manager with two targets:
  - `ClaudeCodeCore` -- Models, network client, view models
  - `ClaudeCodeUI` -- SwiftUI views, app entry point
- **Key files:**
  - `Sources/ClaudeCodeCore/Models/` -- `ChatMessage`, `Session`, `ServerMessage`, `ClientMessage`, `Attachment`, `ApprovalRequest`, `ConnectionState`
  - `Sources/ClaudeCodeCore/Network/` -- `WebSocketClient` (URLSession-based), `MessageParser`
  - `Sources/ClaudeCodeCore/ViewModels/` -- `MultiSessionViewModel`, `SettingsManager`
  - `Sources/ClaudeCodeUI/Views/Chat/` -- `ChatView`, `MessageBubble`, `MessageContent`, `InputBar`, `ActiveTasksIndicator`, `EmptyStateView`
  - `Sources/ClaudeCodeUI/Views/Sessions/` -- `SessionTabBar`

### Bridge Server (`termux/server.py`)

- **Language:** Python 3 with asyncio
- **Dependencies:** `websockets>=12.0`
- **Key classes:**
  - `ClaudeBridge` -- Manages a single Claude CLI subprocess. Handles prompt execution, stdout stream parsing, tool approval routing, attachment file management, and subprocess lifecycle.
  - `SessionManager` -- Manages multiple `ClaudeBridge` instances keyed by tab session ID. Enforces `--max-sessions` limit with LRU eviction. Tracks per-session rate limiters and asyncio tasks.
  - `RateLimiter` -- Sliding-window rate limiter (default 30 prompts/minute per session).
- **Features:**
  - Token-based authentication (optional, via `AUTH_TOKEN` env or `--auth-token`)
  - WSS support via `--ssl-cert` and `--ssl-key`
  - Health check HTTP endpoint on port+1
  - Graceful signal handling (SIGTERM, SIGINT)
  - Inbound JSON validation with max message size (50MB)
  - Subprocess inactivity timeout (10 minutes)

## WebSocket Protocol Overview

The protocol uses JSON messages over a single WebSocket connection. Each message carries a `type` field for dispatch and a `session_id` field for routing to the correct tab. See [protocol.md](protocol.md) for the full specification.

Key message flows:
1. **Auth** (optional): Client sends `auth` with token, server responds with `auth_ok` or closes the connection.
2. **Prompt**: Client sends `prompt` with text, optional attachments, and an optional `model` field (e.g. `"claude-sonnet-4-20250514"`). Server streams back `delta` messages, then `message` for complete blocks, and finally `complete` with the CLI session ID.
3. **Tool Approval**: Server sends `approval_request` when Claude needs permission. Client responds with `approval_response`. Server forwards the decision to the CLI subprocess via stdin.
4. **Cancel**: Client sends `cancel` to terminate the running subprocess for a session.

### Reconnect Protocol

Every server-to-client message includes an `event_id` (monotonically increasing integer per session). When the client reconnects after a disconnect, it sends a `reconnect` message containing its `last_event_id`. The server replays any events the client missed from its replay buffer, then resumes normal streaming.

```
Client                          Server
  |                                |
  |--- reconnect {last_event_id} ->|
  |                                |--- (replay missed events) -->
  |<-- delta {event_id: N+1} ------|
  |<-- delta {event_id: N+2} ------|
  |<-- ...                         |
  |<-- (live stream resumes) ------|
```

## Security Architecture

### Client-Side Security

- **EncryptedSharedPreferences (Android):** Server host, port, and auth token are stored using AES-256-GCM encryption backed by Android Keystore. The `MasterKey` uses `AES256_GCM` key scheme. Key names are encrypted with AES-256-SIV, values with AES-256-GCM.
- **Keychain (iOS):** Settings stored via the platform keychain through `SettingsManager`.
- **Network Security Config (Android):** Cleartext traffic is restricted to trusted hosts only. WSS mode available for all connections.
- **No Embedded Secrets:** The app contains no API keys. The Anthropic API key lives on the server only.

### Transport Security

- **WSS Support:** The bridge server accepts `--ssl-cert` and `--ssl-key` for TLS termination. Clients toggle WSS in settings.
- **Token Authentication:** When `AUTH_TOKEN` is set on the server, clients must send an `auth` message with the correct token within 10 seconds of connecting or the connection is closed with code 4003.
- **Tailscale / WireGuard:** The recommended deployment model uses Tailscale MagicDNS for encrypted point-to-point connectivity without exposing ports to the public internet.

### Server-Side Security

- **Rate Limiting:** 30 prompts per minute per session (sliding window).
- **Message Size Limit:** 50MB maximum inbound message size.
- **Input Validation:** All inbound messages are validated against a schema of known types and required fields before processing.
- **Permission Delegation:** Claude CLI runs with `--permission-mode delegate` by default, sending permission requests back through the bridge to the mobile client for explicit approval. Users can opt into `--dangerously-skip-permissions` via the settings toggle.
- **Subprocess Isolation:** Each tab session gets its own Claude CLI subprocess with its own temp directory for attachments. Temp directories are cleaned up on session close.

## Store-and-Forward

HAMM-R is designed for mobile networks where connectivity is intermittent. A store-and-forward mechanism ensures no messages are lost during disconnects.

### Client-Side Pending Message Queue

When the WebSocket is disconnected, prompts are queued locally rather than discarded:

- **Android:** Pending messages are stored in the Room database (`PendingMessageEntity` table) with the full prompt text, attachments, session ID, and a timestamp. On reconnect, the queue is drained in FIFO order.
- **iOS:** Pending messages are held in an in-memory queue within `MultiSessionViewModel` and retried on reconnect.

### Server-Side Replay Buffer

The bridge server maintains a circular replay buffer of the most recent 200 server-to-client events per session. Each event is tagged with a monotonically increasing `event_id`. When a client reconnects and sends a `reconnect` message with its `last_event_id`, the server replays all buffered events after that ID before resuming live streaming. This ensures the client does not miss deltas, completion messages, or approval requests that arrived while it was disconnected.

### Event ID Tracking

Every server-to-client message within a session carries an integer `event_id` field. The client persists the highest received `event_id` per session and includes it in `reconnect` messages. This allows the server to determine exactly which events the client has already received and replay only the gap.

## Data Flow

### Prompt to Response

```
1. User types prompt in InputBar (or attaches files)
2. MultiSessionViewModel.sendMessage()
   a. Creates ChatMessage with role=USER, persists to Room/UserDefaults
   b. Converts attachments to base64 AttachmentData
   c. Calls WebSocketClient.sendPrompt(text, tabSessionId, claudeSessionId, attachments, skipPermissions, model)
3. WebSocketClient serializes to JSON, sends over WebSocket
4. Bridge server handle_client() receives message
   a. Validates JSON structure
   b. Checks rate limit for this session
   c. Gets or creates ClaudeBridge for this tab session ID
   d. Spawns asyncio task: bridge.handle_prompt()
5. ClaudeBridge.handle_prompt()
   a. Saves attachments to temp dir (if any)
   b. Builds claude CLI command with flags (includes `--model` if specified in the prompt)
   c. Spawns subprocess with stdin/stdout pipes
   d. Sends prompt via stdin as stream-json
   e. Reads stdout line by line, parsing stream-json events
6. For each stream event:
   - content_block_delta -> sends {"type": "delta"} to client
   - assistant (complete block) -> sends {"type": "message"} to client
   - tool_use -> sends {"type": "tool_status", "status": "running"} + optionally {"type": "message", "role": "tool_use"}
   - permission_request -> sends {"type": "approval_request"} to client, waits for response via stdin
   - result -> sets result_received flag, sends {"type": "complete"} after process exits
7. Client MultiSessionViewModel receives messages via SharedFlow
   a. Routes by session_id to correct Session
   b. Delta messages accumulate into streamingContent
   c. Complete messages finalize streaming, update claudeSessionId, generate title
   d. All changes persisted to Room DB
```

### Tool Approval Flow

```
1. Claude CLI outputs permission_request event on stdout
2. ClaudeBridge sends approval_request to client via WebSocket
3. Client shows ApprovalDialog with tool name, description, and input details
4. User taps Approve or Deny
5. Client sends approval_response with request_id and approved flag
6. ClaudeBridge receives approval_response, sends follow-up user message to CLI via stdin
7. CLI proceeds or skips the tool accordingly
```

## Session Management

The system has two distinct session ID concepts:

### Tab Session ID (Client-Generated)

- A UUID generated by the client when a new tab is created
- Used to route WebSocket messages to the correct tab in the UI
- The `session_id` field in all protocol messages refers to this ID
- The `SessionManager` on the server uses this ID to look up the correct `ClaudeBridge` instance
- Persisted in Room DB (`SessionEntity.id`) on Android

### Claude CLI Session ID (Server-Generated)

- Assigned by Claude Code CLI and returned in `system` and `result` events
- Used with `--resume` flag to continue a conversation across subprocess restarts
- Stored as `claudeSessionId` in the client `Session` model
- Returned to the client in `complete` messages so the client can include it in subsequent prompts

### Lifecycle

1. User opens app -- sessions are loaded from Room DB (Android) or UserDefaults (iOS)
2. User creates new tab -- a new `Session` with a fresh UUID is created and persisted
3. User sends first prompt -- server spawns a CLI subprocess; on completion, `complete` message returns the CLI session ID, which the client stores
4. User sends subsequent prompt in same tab -- client includes `claude_session_id` in the prompt message; server passes it as `--resume` to the CLI
5. User closes tab -- session is deleted from Room DB; server cancels the corresponding subprocess
6. Maximum 5 concurrent tabs (enforced on both client and server)

## Persistence

### Android (Room Database)

- **Database:** `claude_code_db` via Room (`AppDatabase`)
- **Tables:**
  - `SessionEntity` -- id, title, claudeSessionId, createdAt
  - `MessageEntity` -- id, sessionId (FK), role, content, tool, timestamp
- **Access:** `SessionDao` and `MessageDao` provide suspend functions for CRUD
- **Repository:** `SessionRepository` bridges between Room entities and domain `Session`/`ChatMessage` models
- **Migration:** `fallbackToDestructiveMigration()` (schema changes wipe data -- acceptable for chat history)

### iOS (UserDefaults + Codable)

- **Settings:** Stored via `SettingsManager` using UserDefaults and/or Keychain
- **Chat History:** Sessions and messages serialized as Codable structs

### Server (In-Memory Only)

- The bridge server holds no persistent state on disk. Session data and the replay buffer (up to 200 events per session) live only in memory for the duration of a WebSocket connection.
- Attachment temp directories are created per-session and cleaned up on disconnect.
- The health check endpoint reports uptime and active connection count only.
