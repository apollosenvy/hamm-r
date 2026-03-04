# HEPH Publication Design

**Date:** 2026-03-03
**Goal:** Rename claude-termux-app to HEPH, add model selector, store-and-forward, detailed README, MIT license, and clean repo for GitHub publication.

---

## 1. Naming & Repo Cleanup

**Name:** HEPH -- Hybrid Endpoint for Programmable Hosting

### Rename Scope
- Repo directory: `heph`
- Android package: `com.heph.app` (from `com.claudecode.app`)
- App display name: "HEPH"
- All references in README, docs, privacy policy, strings.xml, AndroidManifest, build.gradle.kts
- iOS bundle identifier: update Package.swift and related files
- Default hostname placeholder: `your-server.example.com` (replace `aegis.stonecat-macaroni.ts.net`)

### Git Hygiene
- Remove from git tracking (not disk): `android/.gradle/`, `android/app/build/`, `android/local.properties`, `termux/__pycache__/`
- Keep `android/gradle/wrapper/gradle-wrapper.jar` (standard practice for Android repos)
- Add `local.properties.template` with placeholder SDK path
- Add MIT LICENSE file
- Clean commit history is not required (no filter-repo), just remove from tracking going forward

---

## 2. Model Selector

### Global Default (Settings Screen)
- New setting: `modelName` (String, default: `"sonnet"`)
- UI: Dropdown with preset aliases (`sonnet`, `opus`, `haiku`) plus "Custom" option
- "Custom" reveals a text field for full model IDs (e.g., `claude-sonnet-4-6`)
- Stored in EncryptedSharedPreferences (Android) / UserDefaults (iOS)
- Exposed as StateFlow (Android) / Published property (iOS)

### Per-Session Override (Chat UI)
- Model chip/pill displayed near session tab bar
- Tapping opens same picker (dropdown or bottom sheet)
- New tabs inherit global default
- Changing mid-session applies to next prompt only
- Model stored in Session data class: `val modelName: String? = null`

### Protocol Change
Add optional `model` field to `prompt` message:
```json
{
  "type": "prompt",
  "text": "...",
  "session_id": "...",
  "model": "opus"
}
```

### Server Change (server.py)
In `ClaudeBridge.handle_prompt()` command construction:
```python
model = data.get("model")
if model:
    cmd.extend(["--model", model])
```

### Files Changed
| File | Change |
|------|--------|
| `android/.../Settings.kt` | Add `modelName` property + StateFlow |
| `android/.../SettingsScreen.kt` | Add model dropdown UI |
| `android/.../model/Session.kt` | Add `modelName: String?` field |
| `android/.../model/ClientMessage.kt` | Add `model` field to `Prompt` |
| `android/.../network/WebSocketClient.kt` | Pass model in `sendPrompt()` |
| `android/.../viewmodel/MultiSessionViewModel.kt` | Read model from session, pass to sendPrompt |
| `android/.../ui/ChatScreen.kt` | Add model picker chip |
| `ios/.../SettingsManager.swift` | Add `modelName` property |
| `ios/.../ClientMessage.swift` | Add `model` field to `Prompt` |
| `ios/.../SettingsView.swift` | Add model picker UI |
| `ios/.../MultiSessionViewModel.swift` | Pass model through |
| `ios/.../Session.swift` | Add `modelName` field |
| `termux/server.py` | Extract model, add `--model` flag |
| `docs/protocol.md` | Document `model` field |

---

## 3. Store-and-Forward

### Client-Side Message Queue

**Outbound queue for disconnected state:**
- Messages typed while disconnected saved to Room DB (Android) with `status = "pending"`
- iOS: persisted in local storage
- UI shows clock/pending indicator on queued messages
- Auto-reconnect with exponential backoff: 1s, 2s, 4s, 8s, 16s, 30s cap
- On reconnect, queued messages sent in FIFO order
- Status transitions: `pending` -> `sent` -> `streaming` -> `complete`
- Queue persists across app restarts
- Max queue depth: 10 messages (prevent stale flood)
- Messages older than 1 hour auto-expire from queue

**New DB entity (Android):**
```kotlin
@Entity(tableName = "pending_messages")
data class PendingMessageEntity(
    @PrimaryKey val id: String,          // UUID
    val sessionId: String,               // Tab session
    val text: String,                    // Message content
    val model: String?,                  // Model override
    val attachments: String?,            // JSON-serialized attachments
    val createdAt: Long,                 // Timestamp
    val status: String = "pending"       // pending | sent | failed
)
```

### Server-Side Replay Buffer

**Per-session event buffering:**
- Each `ClaudeBridge` maintains a `deque(maxlen=200)` of recent events
- Every outbound event gets a sequential `event_id` (integer, per-session, monotonically increasing)
- Events sent to client include `"event_id": N` field
- Buffer is in-memory only (acceptable -- `claude_session_id` handles conversation continuity across server restarts)

**Reconnection protocol:**
1. Client detects WebSocket disconnect
2. Client begins exponential backoff reconnect loop
3. On successful reconnect, client sends auth + `reconnect` message per active session:
   ```json
   {
     "type": "reconnect",
     "session_id": "tab-uuid",
     "last_event_id": 42
   }
   ```
4. Server looks up session's event buffer
5. Server sends `{"type": "replay_start", "session_id": "..."}`
6. Server replays all events with `event_id > last_event_id` from buffer
7. Server sends `{"type": "replay_end", "session_id": "..."}`
8. Client processes replayed events (dedup by event_id, merge into existing state)
9. Normal streaming resumes

**Edge cases:**
- `last_event_id` older than buffer: server sends `replay_start` with `"partial": true` flag, replays what it has
- Session not found on server (server restarted): server responds with `{"type": "session_expired", "session_id": "..."}`, client shows reconnect prompt
- Multiple tabs reconnecting: each sends independent `reconnect` message, server handles per-session

### New Protocol Messages
| Direction | Type | Fields | Purpose |
|-----------|------|--------|---------|
| Client -> Server | `reconnect` | `session_id`, `last_event_id` | Request replay after disconnect |
| Server -> Client | `replay_start` | `session_id`, `partial` | Bracket start of replayed events |
| Server -> Client | `replay_end` | `session_id` | Bracket end of replayed events |
| Server -> Client | `session_expired` | `session_id` | Session lost (server restart) |

### Files Changed
| File | Change |
|------|--------|
| `android/.../data/PendingMessageEntity.kt` | New entity |
| `android/.../data/PendingMessageDao.kt` | New DAO |
| `android/.../data/AppDatabase.kt` | Add PendingMessage table, bump schema version |
| `android/.../network/WebSocketClient.kt` | Auto-reconnect, queue flush, reconnect message, event_id tracking |
| `android/.../viewmodel/MultiSessionViewModel.kt` | Queue management, pending status display, replay merge |
| `android/.../ui/MessageBubble.kt` | Pending indicator rendering |
| `android/.../ui/ChatScreen.kt` | Connection status indicator |
| `ios/.../WebSocketClient.swift` | Mirror reconnect/queue logic |
| `ios/.../MultiSessionViewModel.swift` | Mirror queue management |
| `termux/server.py` | Event ID assignment, replay buffer, reconnect handler |
| `docs/protocol.md` | Document new message types |

---

## 4. README Rewrite

### Structure
1. **Hero:** HEPH name, one-line description, architecture ASCII diagram
2. **Features:** Bullet list of capabilities
3. **Quick Start:** 3 steps (server, app, configure)
4. **Detailed Setup:**
   - Server setup (bare Python, Termux, Docker)
   - Android build instructions
   - iOS build instructions
   - Tailscale configuration
   - WSS/TLS setup
   - systemd service
   - Authentication
5. **Screenshots:** Section with placeholders (filled when Gary provides them)
6. **Configuration Reference:** Table of all settings, env vars, CLI flags
7. **Model Selection:** How the global default + per-session override works
8. **Store-and-Forward:** How offline queueing and replay work
9. **Architecture:** Brief overview + link to docs/architecture.md
10. **Protocol:** Brief overview + link to docs/protocol.md
11. **Contributing:** Link to CONTRIBUTING.md
12. **License:** MIT

---

## 5. License

MIT License, copyright Gary. Full text in LICENSE file at repo root.

---

## Implementation Order

1. **Git cleanup** -- remove build artifacts from tracking, add LICENSE
2. **Rename** -- package, app name, all string references, hostname placeholder
3. **Model selector** -- Settings -> Protocol -> Server -> Chat UI (both platforms)
4. **Store-and-forward** -- Client queue -> Server buffer -> Reconnect protocol (both platforms)
5. **README rewrite** -- After features exist so documentation is accurate
6. **Final commit + push** -- Clean state for publication
