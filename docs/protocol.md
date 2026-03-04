# HAMM-R -- WebSocket Protocol Specification

## Overview

The HAMM-R protocol is a JSON-over-WebSocket protocol that bridges mobile clients to the Claude Code CLI. A single WebSocket connection carries multiplexed messages for up to 5 concurrent tab sessions, identified by the `session_id` field.

## Connection

- **Default endpoint:** `ws://host:8765` (or `wss://host:8765` with TLS)
- **Max message size:** 50MB (enforced server-side)
- **Ping interval:** 30 seconds (client-side, OkHttp/URLSession)
- **Reconnect:** Exponential backoff, max 5 attempts, starting at 1s, capped at 30s

## Connection Handshake

### Without Authentication

The client connects and immediately begins sending messages. No handshake is required.

### With Authentication

When the server is started with `--auth-token` or the `AUTH_TOKEN` environment variable is set, the client must authenticate within 10 seconds of connecting.

**Step 1:** Client sends auth message:

```json
{
  "type": "auth",
  "token": "your-secret-token"
}
```

**Step 2a:** Server responds with success:

```json
{
  "type": "auth_ok"
}
```

**Step 2b:** Server responds with failure (then closes connection with code 4003):

```json
{
  "type": "error",
  "message": "Authentication failed"
}
```

**Timeout:** If the client does not send an auth message within 10 seconds, the server closes the connection with code 4001.

### Close Codes

| Code | Meaning |
|------|---------|
| 1000 | Normal close |
| 1001 | Server shutting down |
| 4001 | Authentication timeout |
| 4002 | Invalid JSON in auth message |
| 4003 | Authentication failed / message too large |

---

## Client to Server Messages

### `auth`

Authenticate with the server. Must be the first message when auth is enabled.

```json
{
  "type": "auth",
  "token": "your-secret-token"
}
```

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| `type` | string | yes | Must be `"auth"` |
| `token` | string | yes | Authentication token matching server's `AUTH_TOKEN` |

### `prompt`

Send a prompt to Claude Code. Spawns a new CLI subprocess (or resumes an existing session).

```json
{
  "type": "prompt",
  "session_id": "uuid-of-tab",
  "text": "Create a hello world script in Python",
  "claude_session_id": "cli-session-uuid-or-null",
  "skip_permissions": false,
  "attachments": [
    {
      "filename": "screenshot.png",
      "data": "base64-encoded-file-contents...",
      "mime_type": "image/png"
    }
  ]
}
```

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| `type` | string | yes | Must be `"prompt"` |
| `session_id` | string | no | Tab session ID for routing. Defaults to `"__default__"` if omitted. |
| `text` | string | conditional | Prompt text. Required if `attachments` is absent or empty. |
| `claude_session_id` | string | no | CLI session ID from a previous `complete` message. Passed as `--resume` to the CLI. |
| `skip_permissions` | boolean | no | If `true`, CLI runs with `--dangerously-skip-permissions` instead of `--permission-mode delegate`. Default `false`. |
| `model` | string | no | Model alias (`sonnet`, `opus`, `haiku`) or full model ID (e.g., `claude-sonnet-4-6`). Passed as `--model` to the CLI. If omitted, the CLI uses its default model. |
| `attachments` | array | no | File attachments. Each entry has `filename`, `data` (base64), and `mime_type`. |

**Rate limit:** 30 prompts per minute per session. If exceeded, the server responds with an `error` message containing the retry delay.

### `approval_response`

Respond to a tool approval request from the server.

```json
{
  "type": "approval_response",
  "session_id": "uuid-of-tab",
  "request_id": "tool-use-id-or-permission-id",
  "approved": true,
  "always_approve": false
}
```

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| `type` | string | yes | Must be `"approval_response"` |
| `session_id` | string | no | Tab session ID for routing. Defaults to `"__default__"`. |
| `request_id` | string | yes | The `request_id` from the corresponding `approval_request`. |
| `approved` | boolean | no | Whether to allow the tool execution. Default `false`. |
| `always_approve` | boolean | no | If `true`, tells Claude to auto-approve similar commands for the remainder of the session. Default `false`. |

### `input_response`

Respond to an `input_request` from the server (triggered by the `AskUserQuestion` tool). Contains the user's selections mapped by question text.

```json
{
  "type": "input_response",
  "session_id": "uuid-of-tab",
  "answers": {
    "What is your favorite color?": "Blue"
  }
}
```

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| `type` | string | yes | Must be `"input_response"` |
| `session_id` | string | yes | Tab session ID for routing. |
| `answers` | object | no | Map of question text to the user's selected answer(s). Multiple selections are joined with `", "`. Empty map means the user skipped the question. |

### `cancel`

Cancel the running Claude CLI subprocess for a session.

```json
{
  "type": "cancel",
  "session_id": "uuid-of-tab"
}
```

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| `type` | string | yes | Must be `"cancel"` |
| `session_id` | string | no | Tab session ID for routing. Defaults to `"__default__"`. |

The server sends SIGTERM to the subprocess, waits 0.5 seconds, then SIGKILL if still running.

### `reconnect`

Request replay of missed events after a connection drop. The server replays buffered events with `event_id` greater than the client's `last_event_id`.

```json
{
  "type": "reconnect",
  "session_id": "uuid-of-tab",
  "last_event_id": 42
}
```

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| `type` | string | yes | Must be `"reconnect"` |
| `session_id` | string | no | Tab session ID to replay events for. Defaults to `"__default__"`. |
| `last_event_id` | integer | no | Highest `event_id` the client received. Server replays all buffered events after this ID. Defaults to `0` (replay everything in buffer). |

**Response:** The server sends `replay_start`, then all buffered events with `event_id > last_event_id`, then `replay_end`. If the session no longer exists, the server sends `session_expired`.

---

## Server to Client Messages

All server-to-client messages include a `session_id` field set by the server to match the tab session ID of the originating request.

### Event IDs

All server-to-client events include an `event_id` field -- a monotonically increasing integer scoped to the `ClaudeBridge` session. Clients should track the highest `event_id` received per session to support reconnection replay.

The server maintains a replay buffer of the last 200 events per session. On reconnection, clients send a `reconnect` message with their `last_event_id`, and the server replays any buffered events with a higher `event_id`.

### `message`

A complete message block from Claude (assistant text or tool use).

```json
{
  "type": "message",
  "session_id": "uuid-of-tab",
  "role": "assistant",
  "content": "Here's your hello world script:\n\n```python\nprint('Hello, world!')\n```"
}
```

```json
{
  "type": "message",
  "session_id": "uuid-of-tab",
  "role": "tool_use",
  "tool": "Bash",
  "input": {
    "command": "python3 hello.py"
  }
}
```

| Field | Type | Description |
|-------|------|-------------|
| `type` | string | `"message"` |
| `session_id` | string | Tab session ID for routing |
| `role` | string | One of `"assistant"`, `"tool_use"`, or `"system"` |
| `content` | string | Text content (for `assistant` and `system` roles) |
| `tool` | string | Tool name (for `tool_use` role only) |
| `input` | object | Tool input parameters (for `tool_use` role only) |

**Note:** Tool use messages are only sent for "significant" tools. Read-only tools (Read, Glob, Grep, Task, TodoWrite, WebFetch, WebSearch) are suppressed from the chat stream but still emit `tool_status` events.

### `delta`

A streaming text fragment from Claude's response. Clients accumulate these into a single assistant message until the next `message` or `complete` event.

```json
{
  "type": "delta",
  "session_id": "uuid-of-tab",
  "content": "Here's your "
}
```

| Field | Type | Description |
|-------|------|-------------|
| `type` | string | `"delta"` |
| `session_id` | string | Tab session ID for routing |
| `content` | string | Text fragment to append to the current streaming message |

### `approval_request`

Claude needs permission to execute a tool. The client should display a dialog and respond with `approval_response`.

```json
{
  "type": "approval_request",
  "session_id": "uuid-of-tab",
  "request_id": "toolu_abc123",
  "tool": "Bash",
  "description": "Run command: rm -rf /tmp/test",
  "input": {
    "command": "rm -rf /tmp/test"
  }
}
```

| Field | Type | Description |
|-------|------|-------------|
| `type` | string | `"approval_request"` |
| `session_id` | string | Tab session ID for routing |
| `request_id` | string | Unique ID for this approval request. Use this in the `approval_response`. |
| `tool` | string | Tool name (e.g., `"Bash"`, `"Write"`, `"Edit"`) |
| `description` | string | Human-readable description of what the tool will do |
| `input` | object | Raw tool input parameters |

### `complete`

The Claude CLI subprocess has finished processing. Signals the end of a prompt-response cycle.

```json
{
  "type": "complete",
  "session_id": "uuid-of-tab",
  "claude_session_id": "cli-session-uuid"
}
```

| Field | Type | Description |
|-------|------|-------------|
| `type` | string | `"complete"` |
| `session_id` | string | Tab session ID for routing |
| `claude_session_id` | string | CLI session ID. Store this and include it as `claude_session_id` in the next `prompt` to continue the conversation. |

### `error`

An error occurred during processing.

```json
{
  "type": "error",
  "session_id": "uuid-of-tab",
  "message": "Rate limit exceeded (30 prompts/minute). Try again in 45 seconds."
}
```

| Field | Type | Description |
|-------|------|-------------|
| `type` | string | `"error"` |
| `session_id` | string | Tab session ID for routing (may be absent for connection-level errors) |
| `message` | string | Human-readable error description |

### `tool_status`

Status update for a tool execution. Used to show activity indicators in the client.

```json
{
  "type": "tool_status",
  "session_id": "uuid-of-tab",
  "status": "running",
  "tool_id": "toolu_abc123",
  "tool": "Bash",
  "description": "Run command: npm install"
}
```

```json
{
  "type": "tool_status",
  "session_id": "uuid-of-tab",
  "status": "complete",
  "tool_id": "toolu_abc123"
}
```

| Field | Type | Description |
|-------|------|-------------|
| `type` | string | `"tool_status"` |
| `session_id` | string | Tab session ID for routing |
| `status` | string | `"running"` when a tool starts, `"complete"` when it finishes |
| `tool_id` | string | Unique tool use ID from the CLI |
| `tool` | string | Tool name (present on `"running"` status) |
| `description` | string | Human-readable description (present on `"running"` status) |

### `replay_start`

Signals the beginning of an event replay sequence in response to a `reconnect` message.

```json
{
  "type": "replay_start",
  "session_id": "uuid-of-tab",
  "partial": false
}
```

| Field | Type | Description |
|-------|------|-------------|
| `type` | string | `"replay_start"` |
| `session_id` | string | Tab session ID |
| `partial` | boolean | `true` if the client's `last_event_id` is older than the replay buffer (some events are permanently lost). `false` if the replay covers the full gap. |

### `replay_end`

Signals the end of an event replay sequence.

```json
{
  "type": "replay_end",
  "session_id": "uuid-of-tab"
}
```

| Field | Type | Description |
|-------|------|-------------|
| `type` | string | `"replay_end"` |
| `session_id` | string | Tab session ID |

### `session_expired`

Sent in response to a `reconnect` message when the requested session no longer exists on the server (e.g., the server was restarted).

```json
{
  "type": "session_expired",
  "session_id": "uuid-of-tab"
}
```

| Field | Type | Description |
|-------|------|-------------|
| `type` | string | `"session_expired"` |
| `session_id` | string | Tab session ID that no longer exists |

The client should clear the `claude_session_id` for this session so the next prompt starts a fresh CLI subprocess.

### `input_request`

The CLI invoked the `AskUserQuestion` tool. The server intercepts this and forwards the questions to the client for user input. The client should display a selection dialog and respond with `input_response`.

```json
{
  "type": "input_request",
  "session_id": "uuid-of-tab",
  "tool_use_id": "toolu_019ZZzwzWBMvtQFfJZeomK3S",
  "questions": [
    {
      "question": "What is your favorite color?",
      "header": "Color",
      "options": [
        { "label": "Red", "description": "The color red" },
        { "label": "Blue", "description": "The color blue" },
        { "label": "Green", "description": "The color green" }
      ],
      "multiSelect": false
    }
  ]
}
```

| Field | Type | Description |
|-------|------|-------------|
| `type` | string | `"input_request"` |
| `session_id` | string | Tab session ID for routing |
| `tool_use_id` | string | The tool use ID from the CLI event |
| `questions` | array | Array of question objects |

**Question object:**

| Field | Type | Description |
|-------|------|-------------|
| `question` | string | The question text to display |
| `header` | string | Optional header/category label |
| `options` | array | Array of option objects (`label`, `description`) |
| `multiSelect` | boolean | If `true`, the user can select multiple options. Default `false`. |

**Note:** The CLI auto-fails the `AskUserQuestion` tool in `--print` mode. The user's answer is forwarded as a follow-up user message to the CLI stdin, so Claude receives it as the next conversational turn.

---

## Session Routing

### The `session_id` Field

Every message in both directions carries a `session_id` field that identifies which tab/session the message belongs to. This enables multiplexing multiple independent Claude conversations over a single WebSocket connection.

- **Client to server:** The client sets `session_id` to the UUID of the active tab.
- **Server to client:** The server tags every outbound message with the `session_id` of the `ClaudeBridge` that produced it.

### Backward Compatibility

For clients that do not send a `session_id`, the server uses the default value `"__default__"`. This maintains compatibility with single-session clients that predate the multi-tab feature.

Messages from the server that originate from the `"__default__"` session will have `session_id` set to `"__default__"`.

---

## Typical Message Sequence

### Simple Prompt

```
Client                          Server
  |                               |
  |--- prompt (session_id=A) ---->|
  |                               |  [spawns claude CLI subprocess]
  |                               |  [sends prompt via stdin]
  |<-- delta (session_id=A) ------|
  |<-- delta (session_id=A) ------|
  |<-- delta (session_id=A) ------|
  |<-- message (session_id=A) ----|  [complete assistant text block]
  |<-- complete (session_id=A) ---|  [includes claude_session_id]
  |                               |
```

### Prompt with Tool Approval

```
Client                          Server
  |                               |
  |--- prompt (session_id=A) ---->|
  |                               |  [claude wants to run a command]
  |<-- tool_status (running) -----|
  |<-- message (tool_use) --------|
  |<-- approval_request ----------|  [tool needs permission]
  |                               |
  |--- approval_response -------->|  [user approves]
  |                               |  [forwards approval to CLI stdin]
  |<-- tool_status (complete) ----|
  |<-- delta ---------------------|
  |<-- message -------------------|
  |<-- complete ------------------|
  |                               |
```

### Concurrent Sessions

```
Client                          Server
  |                               |
  |--- prompt (session_id=A) ---->|  [spawns CLI for session A]
  |--- prompt (session_id=B) ---->|  [spawns CLI for session B]
  |                               |
  |<-- delta (session_id=A) ------|  [responses interleave]
  |<-- delta (session_id=B) ------|
  |<-- delta (session_id=A) ------|
  |<-- complete (session_id=B) ---|
  |<-- delta (session_id=A) ------|
  |<-- complete (session_id=A) ---|
  |                               |
```

### Reconnection with Replay

```
Client                          Server
  |                               |
  |  [connection drops]           |
  |                               |
  |=== reconnect (new TCP) ======>|
  |                               |
  |--- reconnect (A, eid=42) --->|
  |<-- replay_start (A) ---------|
  |<-- delta (A, eid=43) --------|  [missed events replayed]
  |<-- message (A, eid=44) ------|
  |<-- replay_end (A) ----------|
  |                               |
  |--- prompt (queued msg) ----->|  [offline queue flushed]
  |<-- delta -------------------|
  |<-- complete ----------------|
  |                               |
```

---

## Error Handling

### Validation Errors

The server validates all inbound messages against the schema defined in `VALID_MESSAGE_TYPES`. Invalid messages receive an `error` response and are not processed.

### Subprocess Timeout

If a Claude CLI subprocess produces no output for 10 minutes, the server kills it and sends an error:

```json
{
  "type": "error",
  "session_id": "...",
  "message": "Claude CLI timed out after 10 minutes of inactivity"
}
```

### Rate Limiting

When a session exceeds 30 prompts per minute:

```json
{
  "type": "error",
  "session_id": "...",
  "message": "Rate limit exceeded (30 prompts/minute). Try again in 45 seconds."
}
```

### CLI Not Found

If the `claude` binary is not in PATH:

```json
{
  "type": "error",
  "message": "Claude Code CLI not found. Install with: curl -fsSL https://claude.ai/install.sh | bash"
}
```
