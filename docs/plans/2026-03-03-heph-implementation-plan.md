# HEPH Implementation Plan

> **For Claude:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Transform claude-termux-app into HEPH (Hybrid Endpoint for Programmable Hosting) with model selection, store-and-forward resilience, clean repo, and detailed README for GitHub publication.

**Architecture:** Vertical slices through Android (Kotlin/Compose) + iOS (Swift/SwiftUI) + Python bridge server. Each feature touches Settings -> Protocol -> Server -> UI layers. Store-and-forward adds a client-side message queue (Room DB on Android) and server-side replay buffer (in-memory deque).

**Tech Stack:** Kotlin 1.9.20 / Jetpack Compose / Room 2.6.1 / OkHttp 4.12.0 (Android), Swift 5.9 / SwiftUI / URLSession (iOS), Python 3.10+ / asyncio / websockets (Server)

---

## Phase 1: Git Cleanup & License (2 tasks)

### Task 1: Remove build artifacts from git tracking

**Files:**
- Modify: `.gitignore` (add `*.pyc` glob explicitly)
- Untrack: `android/.gradle/`, `android/app/build/`, `android/local.properties`, `termux/__pycache__/`

**Step 1: Remove tracked build artifacts**

```bash
cd /home/aegis/Projects/claude-termux-app
git rm -r --cached android/.gradle android/app/build android/local.properties termux/__pycache__
```

**Step 2: Verify .gitignore already covers them**

Read `.gitignore` and confirm these patterns exist:
- `android/.gradle/`
- `android/app/build/`
- `android/local.properties`
- `__pycache__/`

They do (lines 2-5 and 18). No changes needed to .gitignore.

**Step 3: Verify tracked file count dropped**

```bash
git ls-files | wc -l
```

Expected: ~107 files (down from 1059)

**Step 4: Commit**

```bash
git add -A
git commit -m "chore: remove build artifacts from git tracking

952 build files (.gradle, app/build, __pycache__) were committed before
.gitignore rules existed. Removes them from tracking, not from disk."
```

---

### Task 2: Add MIT LICENSE

**Files:**
- Create: `LICENSE`

**Step 1: Create LICENSE file**

```text
MIT License

Copyright (c) 2026 Gary

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

**Step 2: Commit**

```bash
git add LICENSE
git commit -m "chore: add MIT license"
```

---

## Phase 2: Rename to HEPH (5 tasks)

### Task 3: Rename Android package

This is the most invasive rename task. Every Kotlin file imports `com.claudecode.app`.

**Files:**
- Move: all files under `android/app/src/main/java/com/claudecode/app/` -> `android/app/src/main/java/com/heph/app/`
- Modify: every `.kt` file (package declaration + imports)
- Modify: `android/app/src/main/AndroidManifest.xml` (line 4: package)
- Modify: `android/app/build.gradle.kts` (line 12: namespace, line 17: applicationId)
- Modify: `android/app/src/main/res/xml/backup_rules.xml` (if it references package)
- Modify: `android/app/schemas/com.claudecode.app.data.AppDatabase/1.json` path

**Step 1: Move the source directory**

```bash
cd /home/aegis/Projects/claude-termux-app/android/app/src/main/java
mkdir -p com/heph/app
cp -r com/claudecode/app/* com/heph/app/
git rm -r com/claudecode
git add com/heph
```

**Step 2: Find-and-replace package declarations in all Kotlin files**

In every `.kt` file under `com/heph/app/`, replace:
- `package com.claudecode.app` -> `package com.heph.app`
- `import com.claudecode.app` -> `import com.heph.app`

Files to update (all under `android/app/src/main/java/com/heph/app/`):
- `MainActivity.kt` (line 1: package, lines 3-6: imports)
- `Settings.kt` (line 1: package)
- `data/AppDatabase.kt` (line 1: package, lines 3-5: imports)
- `data/MessageDao.kt` (line 1: package, line 3: import)
- `data/MessageEntity.kt` (line 1: package)
- `data/SessionDao.kt` (line 1: package, line 3: import)
- `data/SessionEntity.kt` (line 1: package)
- `data/SessionRepository.kt` (line 1: package, lines 3-8: imports)
- `model/Message.kt` (line 1: package)
- `model/Session.kt` (line 1: package, line 3: import)
- `network/WebSocketClient.kt` (line 1: package, lines 3-6: imports)
- `ui/ApprovalDialog.kt` (line 1: package, line ~3: import)
- `ui/ChatScreen.kt` (line 1: package, imports)
- `ui/InputBar.kt` (line 1: package, imports)
- `ui/MessageBubble.kt` (line 1: package, imports)
- `ui/SessionTabBar.kt` (line 1: package, imports)
- `ui/SettingsScreen.kt` (line 1: package, imports)
- `ui/theme/Theme.kt` (line 1: package)
- `viewmodel/MultiSessionViewModel.kt` (line 1: package, imports)

Use sed or manual edit:
```bash
find android/app/src/main/java/com/heph -name "*.kt" -exec sed -i 's/com\.claudecode\.app/com.heph.app/g' {} +
```

**Step 3: Update build.gradle.kts**

In `android/app/build.gradle.kts`:
- Line 12: `namespace = "com.claudecode.app"` -> `namespace = "com.heph.app"`
- Line 17: `applicationId = "com.claudecode.app"` -> `applicationId = "com.heph.app"`

**Step 4: Update AndroidManifest.xml**

If it contains a `package` attribute, update to `com.heph.app`. (Note: with namespace in build.gradle, manifest may not have it -- verify.)

**Step 5: Update Room schema export path**

Rename directory:
```bash
mv android/app/schemas/com.claudecode.app.data.AppDatabase android/app/schemas/com.heph.app.data.AppDatabase
```

Update the schema JSON if it contains package references.

**Step 6: Commit**

```bash
git add -A
git commit -m "refactor: rename Android package from com.claudecode.app to com.heph.app"
```

---

### Task 4: Update Android app name and strings

**Files:**
- Modify: `android/app/src/main/res/values/strings.xml` (line 2: app_name)
- Modify: `android/app/src/main/res/values-es/strings.xml` (line 2: app_name)

**Step 1: Update English strings**

In `strings.xml`:
- Line 2: `<string name="app_name">Claude Code</string>` -> `<string name="app_name">HEPH</string>`
- Update any other "Claude Code" references to "HEPH" throughout the file

**Step 2: Update Spanish strings**

In `values-es/strings.xml`:
- Line 2: `<string name="app_name">Claude Code</string>` -> `<string name="app_name">HEPH</string>`

**Step 3: Replace hardcoded Tailscale hostname**

In `Settings.kt` (now at `com/heph/app/Settings.kt`):
- Line 23: `private const val DEFAULT_HOST = "aegis.stonecat-macaroni.ts.net"` -> `private const val DEFAULT_HOST = "your-server.example.com"`

**Step 4: Commit**

```bash
git add -A
git commit -m "refactor: rename app to HEPH, replace default hostname placeholder"
```

---

### Task 5: Rename iOS references

**Files:**
- Modify: `ios/ClaudeCode/Package.swift` (package name, target names)
- Modify: `ios/ClaudeCode/Sources/ClaudeCodeCore/ViewModels/SettingsManager.swift` (line ~20: default host)
- Rename directories if desired (optional -- can keep ClaudeCode as internal Swift module name for now)

**Step 1: Update iOS default hostname**

In `SettingsManager.swift`:
- Replace `aegis.stonecat-macaroni.ts.net` -> `your-server.example.com`

**Step 2: Update app display name references**

Search all Swift files for "Claude Code" string literals and replace with "HEPH" where it's user-facing.

Key locations:
- `ClaudeCodeApp.swift` (window title if any)
- `ContentView.swift` (any title text)
- `EmptyStateView.swift` (placeholder text)

**Step 3: Commit**

```bash
git add -A
git commit -m "refactor: rename iOS app references to HEPH, replace default hostname"
```

---

### Task 6: Update documentation references

**Files:**
- Modify: `docs/architecture.md`
- Modify: `docs/deployment.md`
- Modify: `docs/protocol.md`
- Modify: `docs/privacy-policy.md`
- Modify: `CONTRIBUTING.md`

**Step 1: Find-and-replace across all docs**

Replace in all doc files:
- "Claude Code Mobile" -> "HEPH"
- "claude-termux-app" -> "heph"
- "com.claudecode.app" -> "com.heph.app"

Preserve "Claude Code CLI" and "Claude Code" when referring to Anthropic's product (not our app).

**Step 2: Update privacy policy header**

In `docs/privacy-policy.md`:
- Line 1: "Claude Code Mobile -- Privacy Policy" -> "HEPH -- Privacy Policy"
- All instances of "Claude Code Mobile" -> "HEPH"

**Step 3: Commit**

```bash
git add -A
git commit -m "docs: update all documentation references from Claude Code Mobile to HEPH"
```

---

### Task 7: Verify rename builds

**Step 1: Verify Android builds**

```bash
cd /home/aegis/Projects/claude-termux-app/android
./gradlew assembleDebug 2>&1 | tail -20
```

Expected: BUILD SUCCESSFUL

**Step 2: Fix any build errors from rename**

Common issues:
- Missed import references
- Room schema path mismatch
- Generated R class package change

**Step 3: Commit any fixes**

```bash
git add -A
git commit -m "fix: resolve build issues from package rename"
```

---

## Phase 3: Model Selector (8 tasks)

### Task 8: Add modelName to Android Settings.kt

**Files:**
- Modify: `android/app/src/main/java/com/heph/app/Settings.kt`

**Step 1: Add constants and StateFlow**

After line 14 (KEY_SKIP_PERMISSIONS), add:
```kotlin
private const val KEY_MODEL_NAME = "model_name"
private const val DEFAULT_MODEL = "sonnet"
```

After line 28 (the _skipPermissions StateFlow), add:
```kotlin
private val _modelName = MutableStateFlow(DEFAULT_MODEL)
val modelName: StateFlow<String> = _modelName.asStateFlow()
```

**Step 2: Add property**

After the `skipPermissionsEnabled` property block (~line 65), add:
```kotlin
var modelNameSetting: String
    get() = prefs.getString(KEY_MODEL_NAME, DEFAULT_MODEL) ?: DEFAULT_MODEL
    set(value) {
        prefs.edit().putString(KEY_MODEL_NAME, value).apply()
        _modelName.value = value
    }
```

**Step 3: Initialize in init block**

In the `init` function (around line 38), add:
```kotlin
_modelName.value = prefs.getString(KEY_MODEL_NAME, DEFAULT_MODEL) ?: DEFAULT_MODEL
```

**Step 4: Commit**

```bash
git add android/app/src/main/java/com/heph/app/Settings.kt
git commit -m "feat: add model name setting to encrypted preferences"
```

---

### Task 9: Add model dropdown to Android SettingsScreen.kt

**Files:**
- Modify: `android/app/src/main/java/com/heph/app/ui/SettingsScreen.kt`

**Step 1: Add model selector UI**

After the "Permissions" section (around line 170), add a new "Model" section:

```kotlin
// Model Selection
item {
    Text(
        "MODEL",
        color = TerminalColors.Primary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 2.sp,
        modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 8.dp)
    )
}

item {
    val modelOptions = listOf("sonnet", "opus", "haiku")
    var selectedModel by remember { mutableStateOf(Settings.modelNameSetting) }
    var showCustomField by remember { mutableStateOf(selectedModel !in modelOptions) }
    var customModel by remember { mutableStateOf(if (showCustomField) selectedModel else "") }

    Surface(
        color = TerminalColors.Surface,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Default Model", color = TerminalColors.TextPrimary, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(8.dp))

            // Preset model chips
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                modelOptions.forEach { model ->
                    FilterChip(
                        selected = selectedModel == model && !showCustomField,
                        onClick = {
                            selectedModel = model
                            showCustomField = false
                            Settings.modelNameSetting = model
                        },
                        label = {
                            Text(
                                model.replaceFirstChar { it.uppercase() },
                                color = if (selectedModel == model && !showCustomField)
                                    TerminalColors.Background else TerminalColors.TextPrimary
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TerminalColors.Primary,
                            containerColor = TerminalColors.SurfaceVariant
                        )
                    )
                }
                FilterChip(
                    selected = showCustomField,
                    onClick = {
                        showCustomField = true
                        if (customModel.isNotEmpty()) {
                            selectedModel = customModel
                            Settings.modelNameSetting = customModel
                        }
                    },
                    label = {
                        Text(
                            "Custom",
                            color = if (showCustomField)
                                TerminalColors.Background else TerminalColors.TextPrimary
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TerminalColors.Primary,
                        containerColor = TerminalColors.SurfaceVariant
                    )
                )
            }

            // Custom model text field
            if (showCustomField) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = customModel,
                    onValueChange = {
                        customModel = it
                        if (it.isNotEmpty()) {
                            selectedModel = it
                            Settings.modelNameSetting = it
                        }
                    },
                    label = { Text("Model ID", color = TerminalColors.TextSecondary) },
                    placeholder = { Text("claude-sonnet-4-6", color = TerminalColors.TextSecondary.copy(alpha = 0.5f)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TerminalColors.TextPrimary,
                        unfocusedTextColor = TerminalColors.TextPrimary,
                        focusedBorderColor = TerminalColors.Primary,
                        unfocusedBorderColor = TerminalColors.SurfaceVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "Applied to new sessions. Override per-session from the chat screen.",
                color = TerminalColors.TextSecondary,
                fontSize = 11.sp
            )
        }
    }
}
```

**Step 2: Add necessary imports at top of file**

```kotlin
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.foundation.layout.Arrangement
```

**Step 3: Commit**

```bash
git add android/app/src/main/java/com/heph/app/ui/SettingsScreen.kt
git commit -m "feat: add model selector dropdown to Android settings screen"
```

---

### Task 10: Add model field to Android data model and protocol

**Files:**
- Modify: `android/app/src/main/java/com/heph/app/model/Message.kt` (ClientMessage.Prompt)
- Modify: `android/app/src/main/java/com/heph/app/model/Session.kt`

**Step 1: Add model to ClientMessage.Prompt**

In `Message.kt`, find the `Prompt` data class (around line 64-74). Add `model` field:

```kotlin
@Serializable
@SerialName("prompt")
data class Prompt(
    val type: String = "prompt",
    val text: String,
    @SerialName("session_id")
    val sessionId: String,
    @SerialName("claude_session_id")
    val claudeSessionId: String? = null,
    val attachments: List<AttachmentData>? = null,
    @SerialName("skip_permissions")
    val skipPermissions: Boolean = false,
    val model: String? = null
) : ClientMessage()
```

**Step 2: Add model to Session data class**

In `Session.kt`, add `modelName` field to the Session data class:

```kotlin
data class Session(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New Session",
    val messages: List<ChatMessage> = emptyList(),
    val claudeSessionId: String? = null,
    val isLoading: Boolean = false,
    val streamingContent: String? = null,
    val streamingMessageId: String? = null,
    val pendingAttachments: List<Attachment> = emptyList(),
    val pendingApproval: ApprovalRequest? = null,
    val activeTasks: List<ActiveTask> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val modelName: String? = null
)
```

**Step 3: Commit**

```bash
git add android/app/src/main/java/com/heph/app/model/Message.kt android/app/src/main/java/com/heph/app/model/Session.kt
git commit -m "feat: add model field to Prompt message and Session data class"
```

---

### Task 11: Wire model through Android WebSocket and ViewModel

**Files:**
- Modify: `android/app/src/main/java/com/heph/app/network/WebSocketClient.kt`
- Modify: `android/app/src/main/java/com/heph/app/viewmodel/MultiSessionViewModel.kt`

**Step 1: Update WebSocketClient.sendPrompt()**

In `WebSocketClient.kt`, update the `sendPrompt` function signature (around line 186):

```kotlin
fun sendPrompt(
    text: String,
    tabSessionId: String,
    claudeSessionId: String? = null,
    attachments: List<AttachmentData>? = null,
    skipPermissions: Boolean = false,
    model: String? = null
) {
    val message = ClientMessage.Prompt(
        text = text,
        sessionId = tabSessionId,
        claudeSessionId = claudeSessionId,
        attachments = attachments?.takeIf { it.isNotEmpty() },
        skipPermissions = skipPermissions,
        model = model
    )
    send(json.encodeToString(ClientMessage.Prompt.serializer(), message))
}
```

**Step 2: Update MultiSessionViewModel.sendMessage()**

In `MultiSessionViewModel.kt`, find `sendMessage()` (around line 357). Update to pass model:

```kotlin
fun sendMessage(text: String) {
    val sessionId = _activeSessionId.value
    val session = _sessions.value.find { it.id == sessionId } ?: return

    // ... existing message creation code ...

    viewModelScope.launch {
        val attachmentData = convertAttachments(attachments)
        val claudeSessionId = session.claudeSessionId
        val model = session.modelName ?: Settings.modelNameSetting
        wsClient.sendPrompt(
            text, sessionId, claudeSessionId, attachmentData,
            Settings.skipPermissionsEnabled, model
        )
    }
}
```

**Step 3: Add session creation with default model**

In the `createSession()` function, set modelName from Settings default:

```kotlin
fun createSession(): String {
    // ... existing code ...
    val session = Session(
        id = sessionId,
        // ... existing fields ...
        modelName = Settings.modelNameSetting
    )
    // ... rest of function ...
}
```

**Step 4: Add model change function**

Add to MultiSessionViewModel:

```kotlin
fun setSessionModel(sessionId: String, model: String) {
    updateSession(sessionId) { it.copy(modelName = model) }
}
```

**Step 5: Commit**

```bash
git add android/app/src/main/java/com/heph/app/network/WebSocketClient.kt android/app/src/main/java/com/heph/app/viewmodel/MultiSessionViewModel.kt
git commit -m "feat: wire model selection through WebSocket client and ViewModel"
```

---

### Task 12: Add per-session model picker to Android ChatScreen

**Files:**
- Modify: `android/app/src/main/java/com/heph/app/ui/ChatScreen.kt`

**Step 1: Add model picker chip**

In `ChatScreen.kt`, find where `SessionTabBar` is rendered (around line 50-60). Add a model picker row just below it:

```kotlin
// Model picker chip - below session tabs
val currentSession = sessions.find { it.id == activeSessionId }
val currentModel = currentSession?.modelName ?: Settings.modelNameSetting
var showModelPicker by remember { mutableStateOf(false) }

Row(
    modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    Text("Model:", color = TerminalColors.TextSecondary, fontSize = 11.sp)
    Spacer(modifier = Modifier.width(6.dp))
    Surface(
        onClick = { showModelPicker = !showModelPicker },
        color = TerminalColors.SurfaceVariant,
        shape = RoundedCornerShape(12.dp)
    ) {
        Text(
            currentModel,
            color = TerminalColors.Primary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

// Dropdown when picker is shown
DropdownMenu(
    expanded = showModelPicker,
    onDismissRequest = { showModelPicker = false }
) {
    listOf("sonnet", "opus", "haiku").forEach { model ->
        DropdownMenuItem(
            text = { Text(model.replaceFirstChar { it.uppercase() }) },
            onClick = {
                viewModel.setSessionModel(activeSessionId, model)
                showModelPicker = false
            },
            trailingIcon = {
                if (currentModel == model) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = TerminalColors.Primary)
                }
            }
        )
    }
}
```

**Step 2: Add necessary imports**

```kotlin
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
```

**Step 3: Commit**

```bash
git add android/app/src/main/java/com/heph/app/ui/ChatScreen.kt
git commit -m "feat: add per-session model picker chip to chat screen"
```

---

### Task 13: Update server.py to pass --model flag

**Files:**
- Modify: `termux/server.py`

**Step 1: Extract model from client message**

In `server.py`, find where prompt messages are handled (around line 835-876). Add model extraction:

```python
if msg_type == "prompt":
    text = data.get("text", "")
    claude_session_id = data.get("claude_session_id")
    attachments = data.get("attachments")
    skip_permissions = data.get("skip_permissions", False)
    model = data.get("model")  # NEW

    bridge = manager.get_or_create(tab_session_id)
    manager.tasks[tab_session_id] = asyncio.create_task(
        bridge.handle_prompt(text, claude_session_id, attachments, skip_permissions, model)
    )
```

**Step 2: Update handle_prompt signature and command construction**

In `ClaudeBridge.handle_prompt()` (around line 237), add model parameter:

```python
async def handle_prompt(self, text, claude_session_id=None, attachments=None, skip_permissions=False, model=None):
```

In the command construction block (around line 261-290), add after the permission flags:

```python
if model:
    cmd.extend(["--model", model])
```

**Step 3: Commit**

```bash
git add termux/server.py
git commit -m "feat: pass --model flag to Claude CLI when model specified in prompt"
```

---

### Task 14: Mirror model selector in iOS

**Files:**
- Modify: `ios/ClaudeCode/Sources/ClaudeCodeCore/ViewModels/SettingsManager.swift`
- Modify: `ios/ClaudeCode/Sources/ClaudeCodeCore/Models/ClientMessage.swift`
- Modify: `ios/ClaudeCode/Sources/ClaudeCodeCore/Models/Session.swift`
- Modify: `ios/ClaudeCode/Sources/ClaudeCodeCore/ViewModels/MultiSessionViewModel.swift`
- Modify: `ios/ClaudeCode/Sources/ClaudeCodeUI/Views/Settings/SettingsView.swift`
- Modify: `ios/ClaudeCode/Sources/ClaudeCodeUI/Views/Chat/ChatView.swift`

**Step 1: Add modelName to SettingsManager.swift**

Add property (after skipPermissions, around line 80):

```swift
var modelName: String {
    get {
        lock.lock()
        defer { lock.unlock() }
        return store.string(forKey: "model_name") ?? "sonnet"
    }
    set {
        lock.lock()
        defer { lock.unlock() }
        store.set(newValue, forKey: "model_name")
        objectWillChange.send()
    }
}
```

**Step 2: Add model to ClientMessage.Prompt**

In `ClientMessage.swift`, find the `prompt` case and its encoding. Add `model: String?` field:

```swift
case prompt(text: String, sessionId: String, claudeSessionId: String?, attachments: [AttachmentData]?, skipPermissions: Bool, model: String?)
```

Update the encoding to include:
```swift
case .prompt(let text, let sessionId, let claudeSessionId, let attachments, let skipPermissions, let model):
    // ... existing encoding ...
    try container.encodeIfPresent(model, forKey: .model)
```

**Step 3: Add modelName to Session.swift**

```swift
var modelName: String?
```

**Step 4: Update MultiSessionViewModel.swift**

In `sendMessage()`, pass model:
```swift
let model = currentSession.modelName ?? settings.modelName
client.send(.prompt(text: text, sessionId: sessionId, claudeSessionId: claudeSessionId, attachments: attachmentData, skipPermissions: settings.skipPermissions, model: model))
```

Add `setSessionModel()`:
```swift
func setSessionModel(_ sessionId: String, model: String) {
    if let index = sessions.firstIndex(where: { $0.id == sessionId }) {
        sessions[index].modelName = model
    }
}
```

**Step 5: Add model picker to SettingsView.swift**

Add a section after Permissions with a Picker:
```swift
Section("Model") {
    Picker("Default Model", selection: $selectedModel) {
        Text("Sonnet").tag("sonnet")
        Text("Opus").tag("opus")
        Text("Haiku").tag("haiku")
    }
    .pickerStyle(.segmented)
}
```

**Step 6: Add model picker to ChatView.swift**

Add a small model indicator/picker between SessionTabBar and the message list, similar to the Android implementation.

**Step 7: Commit**

```bash
git add ios/
git commit -m "feat: add model selector to iOS app (settings + per-session)"
```

---

### Task 15: Update protocol documentation

**Files:**
- Modify: `docs/protocol.md`

**Step 1: Update prompt message specification**

Find the `prompt` message type documentation and add the `model` field:

```markdown
#### `prompt`

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| type | string | yes | `"prompt"` |
| text | string | yes | The user's message |
| session_id | string | yes | Tab session identifier |
| claude_session_id | string | no | Resume a previous CLI session |
| attachments | array | no | File attachments |
| skip_permissions | boolean | no | Skip tool approval prompts |
| model | string | no | Model alias (`sonnet`, `opus`, `haiku`) or full ID (`claude-sonnet-4-6`). If omitted, CLI uses its default. |
```

**Step 2: Commit**

```bash
git add docs/protocol.md
git commit -m "docs: add model field to prompt message specification"
```

---

## Phase 4: Store-and-Forward (8 tasks)

### Task 16: Add PendingMessage entity and DAO (Android)

**Files:**
- Create: `android/app/src/main/java/com/heph/app/data/PendingMessageEntity.kt`
- Create: `android/app/src/main/java/com/heph/app/data/PendingMessageDao.kt`

**Step 1: Create PendingMessageEntity**

```kotlin
package com.heph.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pending_messages")
data class PendingMessageEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val text: String,
    val model: String?,
    val attachmentsJson: String?,
    val createdAt: Long = System.currentTimeMillis(),
    val status: String = "pending"  // pending | sent | failed
)
```

**Step 2: Create PendingMessageDao**

```kotlin
package com.heph.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface PendingMessageDao {
    @Query("SELECT * FROM pending_messages WHERE status = 'pending' ORDER BY createdAt ASC")
    suspend fun getPendingMessages(): List<PendingMessageEntity>

    @Query("SELECT * FROM pending_messages WHERE sessionId = :sessionId AND status = 'pending' ORDER BY createdAt ASC")
    suspend fun getPendingForSession(sessionId: String): List<PendingMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: PendingMessageEntity)

    @Query("UPDATE pending_messages SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: String)

    @Query("DELETE FROM pending_messages WHERE status = 'sent'")
    suspend fun deleteSent()

    @Query("DELETE FROM pending_messages WHERE createdAt < :cutoff")
    suspend fun deleteExpired(cutoff: Long)

    @Query("SELECT COUNT(*) FROM pending_messages WHERE status = 'pending'")
    suspend fun pendingCount(): Int
}
```

**Step 3: Commit**

```bash
git add android/app/src/main/java/com/heph/app/data/PendingMessageEntity.kt android/app/src/main/java/com/heph/app/data/PendingMessageDao.kt
git commit -m "feat: add PendingMessage Room entity and DAO for offline queue"
```

---

### Task 17: Update AppDatabase for pending messages

**Files:**
- Modify: `android/app/src/main/java/com/heph/app/data/AppDatabase.kt`

**Step 1: Add PendingMessageEntity to database**

Update the `@Database` annotation and add the DAO:

```kotlin
@Database(
    entities = [SessionEntity::class, MessageEntity::class, PendingMessageEntity::class],
    version = 2,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun messageDao(): MessageDao
    abstract fun pendingMessageDao(): PendingMessageDao

    companion object {
        // ... existing singleton pattern ...
    }
}
```

Note: Version bumped from 1 to 2. Since the app uses `fallbackToDestructiveMigration()`, no migration needed.

**Step 2: Commit**

```bash
git add android/app/src/main/java/com/heph/app/data/AppDatabase.kt
git commit -m "feat: add PendingMessage table to Room database (schema v2)"
```

---

### Task 18: Add event_id and replay buffer to server.py

**Files:**
- Modify: `termux/server.py`

**Step 1: Add event_id counter and replay buffer to ClaudeBridge**

In the `ClaudeBridge.__init__()` method, add:

```python
from collections import deque

# In __init__:
self.event_counter = 0
self.replay_buffer = deque(maxlen=200)
```

**Step 2: Create a send_event helper**

Add a method to ClaudeBridge that wraps all outbound events with event_id:

```python
async def send_event(self, event: dict):
    """Send an event to the client with an event_id for replay support."""
    self.event_counter += 1
    event["event_id"] = self.event_counter
    self.replay_buffer.append(event)
    await self.websocket.send(json.dumps(event))
```

**Step 3: Replace all direct websocket.send() calls in ClaudeBridge**

Find every `await self.websocket.send(json.dumps(...))` in ClaudeBridge methods and replace with `await self.send_event(...)`.

Key locations in `_handle_stream_event()` and `_handle_tool_use()`:
- Line ~350: message events
- Line ~380: delta events
- Line ~400: approval_request events
- Line ~420: complete events
- Line ~440: error events
- Line ~460: tool_status events

**Step 4: Add reconnect handler to message dispatch**

In the main message handler (around line 835), add a new message type:

```python
elif msg_type == "reconnect":
    tab_session_id = data.get("session_id")
    last_event_id = data.get("last_event_id", 0)
    bridge = manager.sessions.get(tab_session_id)
    if bridge:
        # Replay buffered events
        await websocket.send(json.dumps({
            "type": "replay_start",
            "session_id": tab_session_id,
            "partial": last_event_id < (bridge.event_counter - len(bridge.replay_buffer))
        }))
        for event in bridge.replay_buffer:
            if event.get("event_id", 0) > last_event_id:
                await websocket.send(json.dumps(event))
        await websocket.send(json.dumps({
            "type": "replay_end",
            "session_id": tab_session_id
        }))
    else:
        await websocket.send(json.dumps({
            "type": "session_expired",
            "session_id": tab_session_id
        }))
```

**Step 5: Add "reconnect" to VALID_MESSAGE_TYPES**

Find the `VALID_MESSAGE_TYPES` set/dict and add `"reconnect"` with schema:
```python
"reconnect": {"required": ["session_id"], "optional": ["last_event_id"]}
```

**Step 6: Commit**

```bash
git add termux/server.py
git commit -m "feat: add event_id tracking and replay buffer to bridge server"
```

---

### Task 19: Add client-side message queue to Android WebSocketClient

**Files:**
- Modify: `android/app/src/main/java/com/heph/app/network/WebSocketClient.kt`

**Step 1: Add reconnect message support**

Add a method to send reconnect messages after WebSocket reconnection:

```kotlin
fun sendReconnect(tabSessionId: String, lastEventId: Int) {
    val message = """{"type":"reconnect","session_id":"$tabSessionId","last_event_id":$lastEventId}"""
    send(message)
}
```

**Step 2: Track last event_id per session**

Add to WebSocketClient:

```kotlin
private val lastEventIds = mutableMapOf<String, Int>()

fun updateLastEventId(sessionId: String, eventId: Int) {
    lastEventIds[sessionId] = eventId
}
```

**Step 3: Update onOpen callback to trigger reconnect**

In the WebSocket onOpen handler, after successful reconnection, notify the ViewModel so it can send reconnect messages for each active session:

```kotlin
// In the reconnection success path:
onReconnected?.invoke(lastEventIds.toMap())
```

Add a callback property:
```kotlin
var onReconnected: ((Map<String, Int>) -> Unit)? = null
```

**Step 4: Commit**

```bash
git add android/app/src/main/java/com/heph/app/network/WebSocketClient.kt
git commit -m "feat: add reconnect message and event_id tracking to WebSocket client"
```

---

### Task 20: Wire store-and-forward into Android ViewModel

**Files:**
- Modify: `android/app/src/main/java/com/heph/app/viewmodel/MultiSessionViewModel.kt`

**Step 1: Add pending message queue management**

Add to the ViewModel class:

```kotlin
private val pendingDao = AppDatabase.getInstance(application).pendingMessageDao()
private val maxQueueDepth = 10
private val queueExpiryMs = 3600_000L  // 1 hour

init {
    // ... existing init code ...

    // Set up reconnect handler
    wsClient.onReconnected = { lastEventIds ->
        viewModelScope.launch {
            // Send reconnect for each active session
            lastEventIds.forEach { (sessionId, eventId) ->
                wsClient.sendReconnect(sessionId, eventId)
            }
            // Flush pending message queue
            flushPendingQueue()
        }
    }
}
```

**Step 2: Update sendMessage to queue when disconnected**

Modify `sendMessage()` to check connection state:

```kotlin
fun sendMessage(text: String) {
    val sessionId = _activeSessionId.value
    val session = _sessions.value.find { it.id == sessionId } ?: return

    val userMessage = ChatMessage(role = MessageRole.USER, content = text)
    updateSession(sessionId) { s ->
        s.copy(messages = s.messages + userMessage, isLoading = true)
    }

    viewModelScope.launch {
        val model = session.modelName ?: Settings.modelNameSetting
        val attachmentData = convertAttachments(session.pendingAttachments)

        if (wsClient.isConnected) {
            wsClient.sendPrompt(
                text, sessionId, session.claudeSessionId,
                attachmentData, Settings.skipPermissionsEnabled, model
            )
        } else {
            // Queue for later
            val pending = PendingMessageEntity(
                id = UUID.randomUUID().toString(),
                sessionId = sessionId,
                text = text,
                model = model,
                attachmentsJson = attachmentData?.let { json.encodeToString(it) },
                createdAt = System.currentTimeMillis()
            )
            pendingDao.insert(pending)

            // Update message status to pending in UI
            updateSession(sessionId) { s ->
                s.copy(isLoading = false)  // Not loading since we're offline
            }
        }
    }
}
```

**Step 3: Add queue flush method**

```kotlin
private suspend fun flushPendingQueue() {
    // Delete expired messages first
    pendingDao.deleteExpired(System.currentTimeMillis() - queueExpiryMs)

    val pending = pendingDao.getPendingMessages()
    for (msg in pending.take(maxQueueDepth)) {
        val session = _sessions.value.find { it.id == msg.sessionId }
        if (session != null) {
            pendingDao.updateStatus(msg.id, "sent")
            wsClient.sendPrompt(
                msg.text, msg.sessionId, session.claudeSessionId,
                null, Settings.skipPermissionsEnabled, msg.model
            )
        }
    }
    pendingDao.deleteSent()
}
```

**Step 4: Track event_ids from server messages**

In the server message handler, extract event_id from every incoming message:

```kotlin
// In the message processing loop:
val eventId = jsonObject.optInt("event_id", -1)
if (eventId > 0) {
    val sessionId = jsonObject.optString("session_id")
    if (sessionId.isNotEmpty()) {
        wsClient.updateLastEventId(sessionId, eventId)
    }
}
```

**Step 5: Handle replay messages**

Add handling for `replay_start`, `replay_end`, and `session_expired`:

```kotlin
"replay_start" -> {
    // Mark session as replaying (suppress duplicate rendering)
    updateSession(sessionId) { it.copy(/* add isReplaying = true if needed */) }
}
"replay_end" -> {
    // Resume normal processing
    updateSession(sessionId) { it.copy(/* isReplaying = false */) }
}
"session_expired" -> {
    // Clear claude_session_id so next message starts fresh
    updateSession(sessionId) { it.copy(claudeSessionId = null) }
}
```

**Step 6: Commit**

```bash
git add android/app/src/main/java/com/heph/app/viewmodel/MultiSessionViewModel.kt
git commit -m "feat: wire store-and-forward queue into ViewModel with replay support"
```

---

### Task 21: Add pending message indicator to Android UI

**Files:**
- Modify: `android/app/src/main/java/com/heph/app/ui/MessageBubble.kt`
- Modify: `android/app/src/main/java/com/heph/app/ui/ChatScreen.kt`

**Step 1: Add connection status banner to ChatScreen**

At the top of the chat area (below model picker, above messages), add a conditional banner:

```kotlin
// Connection status banner
val connectionState by viewModel.connectionState.collectAsState()
if (connectionState != ConnectionState.CONNECTED) {
    Surface(
        color = TerminalColors.Ember.copy(alpha = 0.15f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Default.CloudOff,
                contentDescription = null,
                tint = TerminalColors.Ember,
                modifier = Modifier.size(14.dp)
            )
            Text(
                "Offline - messages will be sent when connection restores",
                color = TerminalColors.Ember,
                fontSize = 11.sp
            )
        }
    }
}
```

**Step 2: Add pending indicator to user messages**

This requires the ChatMessage model to carry a pending status. For simplicity, add a visual indicator based on whether the session is disconnected and the message is the last user message:

In `MessageBubble.kt`, for USER role messages, optionally show a clock icon:

```kotlin
// After the message content, if pending:
if (isPending) {
    Icon(
        Icons.Default.Schedule,
        contentDescription = "Pending",
        tint = TerminalColors.TextSecondary,
        modifier = Modifier.size(12.dp).padding(start = 4.dp)
    )
}
```

**Step 3: Add imports**

```kotlin
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Schedule
```

**Step 4: Commit**

```bash
git add android/app/src/main/java/com/heph/app/ui/ChatScreen.kt android/app/src/main/java/com/heph/app/ui/MessageBubble.kt
git commit -m "feat: add offline banner and pending message indicators to chat UI"
```

---

### Task 22: Mirror store-and-forward in iOS

**Files:**
- Modify: `ios/ClaudeCode/Sources/ClaudeCodeCore/Network/WebSocketClient.swift`
- Modify: `ios/ClaudeCode/Sources/ClaudeCodeCore/ViewModels/MultiSessionViewModel.swift`
- Modify: `ios/ClaudeCode/Sources/ClaudeCodeUI/Views/Chat/ChatView.swift`

**Step 1: Add reconnect support to iOS WebSocketClient**

Add event_id tracking and reconnect message:

```swift
private var lastEventIds: [String: Int] = [:]
var onReconnected: (([String: Int]) -> Void)?

func updateLastEventId(sessionId: String, eventId: Int) {
    lastEventIds[sessionId] = eventId
}

func sendReconnect(sessionId: String, lastEventId: Int) {
    let message = """{"type":"reconnect","session_id":"\(sessionId)","last_event_id":\(lastEventId)}"""
    send(message)
}
```

**Step 2: Add pending message queue to iOS ViewModel**

Use UserDefaults or a simple file-based queue for pending messages (iOS doesn't have Room):

```swift
private var pendingMessages: [(id: String, sessionId: String, text: String, model: String?)] = []

func sendMessage(_ text: String) {
    // ... existing message creation ...

    if client.isConnected {
        // send normally
    } else {
        pendingMessages.append((UUID().uuidString, sessionId, text, model))
    }
}

private func flushPendingQueue() {
    for msg in pendingMessages {
        if let session = sessions.first(where: { $0.id == msg.sessionId }) {
            client.send(.prompt(text: msg.text, sessionId: msg.sessionId, claudeSessionId: session.claudeSessionId, attachments: nil, skipPermissions: settings.skipPermissions, model: msg.model))
        }
    }
    pendingMessages.removeAll()
}
```

**Step 3: Add offline banner to ChatView**

Add a conditional banner similar to Android:

```swift
if viewModel.connectionState != .connected {
    HStack {
        Image(systemName: "wifi.slash")
            .font(.caption2)
        Text("Offline -- messages queued")
            .font(.caption2)
    }
    .foregroundColor(.orange)
    .padding(.horizontal, 12)
    .padding(.vertical, 4)
    .frame(maxWidth: .infinity)
    .background(Color.orange.opacity(0.1))
}
```

**Step 4: Commit**

```bash
git add ios/
git commit -m "feat: add store-and-forward support to iOS app"
```

---

### Task 23: Update protocol documentation for store-and-forward

**Files:**
- Modify: `docs/protocol.md`

**Step 1: Add new message types**

Add to the Client -> Server section:

```markdown
#### `reconnect`

Sent after WebSocket reconnection to request replay of missed events.

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| type | string | yes | `"reconnect"` |
| session_id | string | yes | Tab session to reconnect |
| last_event_id | integer | no | Last event_id received (default: 0) |
```

Add to the Server -> Client section:

```markdown
#### `replay_start`

Brackets the beginning of replayed events after a reconnect.

| Field | Type | Description |
|-------|------|-------------|
| type | string | `"replay_start"` |
| session_id | string | Tab session being replayed |
| partial | boolean | `true` if some events were lost (buffer overflow) |

#### `replay_end`

Signals the end of replayed events. Normal streaming resumes after this.

| Field | Type | Description |
|-------|------|-------------|
| type | string | `"replay_end"` |
| session_id | string | Tab session replay complete |

#### `session_expired`

Sent when a reconnect targets a session that no longer exists (server restarted).

| Field | Type | Description |
|-------|------|-------------|
| type | string | `"session_expired"` |
| session_id | string | The expired session |
```

**Step 2: Add event_id documentation**

Add a section explaining event_id:

```markdown
### Event IDs

All server-to-client events include an `event_id` field (monotonically increasing integer, per-session). Clients should track the highest `event_id` received per session to support reconnection replay.
```

**Step 3: Commit**

```bash
git add docs/protocol.md
git commit -m "docs: add store-and-forward protocol (reconnect, replay, event_id)"
```

---

## Phase 5: README Rewrite (1 task)

### Task 24: Write comprehensive README

**Files:**
- Rewrite: `README.md`

**Step 1: Write the new README**

The README should include these sections in order:

1. **Header:** HEPH name, subtitle "Hybrid Endpoint for Programmable Hosting", one-line description ("Run Claude Code from your phone"), architecture ASCII diagram (keep existing one, update names)

2. **Features:** Comprehensive bullet list including new features (model selection, store-and-forward)

3. **Quick Start:** 3 steps:
   - Start bridge server (`pip install -r requirements.txt && python server.py`)
   - Build and install app (Android: `./gradlew assembleDebug`, iOS: open in Xcode)
   - Configure (open Settings, enter server hostname)

4. **Detailed Setup Guide:**
   - **Server Setup:**
     - Prerequisites (Python 3.10+, Claude Code CLI, API key)
     - Bare metal: `python server.py --host 0.0.0.0 --port 8765`
     - Termux: `pkg install python && pip install websockets && python server.py`
     - Docker: `docker compose up`
     - Environment variables: `ANTHROPIC_API_KEY`, `AUTH_TOKEN`
   - **Android:**
     - Prerequisites (Android Studio, SDK 34, JDK 17)
     - Build: `cd android && ./gradlew assembleDebug`
     - Install: `adb install app/build/outputs/apk/debug/app-debug.apk`
   - **iOS:**
     - Prerequisites (Xcode 15+, iOS 16+ device)
     - Build: Open `ios/ClaudeCode/` in Xcode, select device, build
   - **Remote Access (Tailscale):**
     - Install Tailscale on server and phone
     - Use Tailscale hostname in app settings
     - No port forwarding needed
   - **TLS/WSS:**
     - Self-signed certs for testing
     - Let's Encrypt for production
     - `python server.py --ssl-cert cert.pem --ssl-key key.pem`
   - **Authentication:**
     - `python server.py --auth-token mysecret`
     - Or: `export AUTH_TOKEN=mysecret`
     - Enter same token in app Settings
   - **systemd Service:**
     - Full service file example
     - Enable/start commands
   - **Docker Compose:**
     - Full docker-compose.yml example

5. **Screenshots:** Section with image placeholders:
   ```markdown
   <!-- Screenshots coming soon -->
   <!-- ![Chat](docs/screenshots/chat.png) -->
   <!-- ![Model Selection](docs/screenshots/model.png) -->
   <!-- ![Settings](docs/screenshots/settings.png) -->
   ```

6. **Configuration Reference:**
   - Server CLI flags table (--host, --port, --ssl-cert, --ssl-key, --auth-token, --max-sessions, --health-port)
   - Environment variables table
   - App settings table (host, port, WSS, auth token, model, skip permissions)

7. **How It Works:** Numbered flow (existing content, updated)

8. **Store-and-Forward:** Brief explanation of offline queueing and server replay

9. **Model Selection:** How global default + per-session override works

10. **Security Model:** Existing content (API key stays on server, encrypted storage, token auth, WSS)

11. **Project Structure:** Updated directory tree

12. **Documentation:** Links to architecture.md, protocol.md, deployment.md, privacy-policy.md

13. **Contributing:** Link to CONTRIBUTING.md

14. **License:** MIT

**Step 2: Commit**

```bash
git add README.md
git commit -m "docs: comprehensive README rewrite for HEPH publication"
```

---

## Phase 6: Final Cleanup (2 tasks)

### Task 25: Update architecture.md and deployment.md

**Files:**
- Modify: `docs/architecture.md`
- Modify: `docs/deployment.md`

**Step 1: Update architecture.md**

- Replace all "Claude Code Mobile" with "HEPH"
- Add model selection to the data flow section
- Add store-and-forward to the architecture diagram description
- Add event_id and replay buffer to server component description

**Step 2: Update deployment.md**

- Replace all "Claude Code Mobile" with "HEPH"
- Add `--model` flag to command reference
- Mention store-and-forward behavior in the troubleshooting section (disconnects)

**Step 3: Commit**

```bash
git add docs/
git commit -m "docs: update architecture and deployment docs for HEPH features"
```

---

### Task 26: Final verification and clean commit

**Step 1: Verify Android builds**

```bash
cd /home/aegis/Projects/claude-termux-app/android && ./gradlew assembleDebug 2>&1 | tail -5
```

Expected: BUILD SUCCESSFUL

**Step 2: Verify no secrets in tracked files**

```bash
git ls-files | xargs grep -l "aegis.stonecat-macaroni" 2>/dev/null
```

Expected: no output

**Step 3: Verify git status is clean**

```bash
git status
```

Expected: clean working tree

**Step 4: Verify tracked file count is reasonable**

```bash
git ls-files | wc -l
```

Expected: ~110 files (source only, no build artifacts)

**Step 5: Tag for release**

```bash
git tag -a v1.0.0 -m "HEPH v1.0.0 - Initial public release

Features:
- Cross-platform mobile client for Claude Code (Android + iOS)
- Multi-tab sessions (up to 5 concurrent)
- Model selection (global default + per-session override)
- Store-and-forward (offline message queue + server replay)
- Streaming responses with tool approval
- Encrypted settings storage
- Token authentication + WSS support
- Tailscale ready"
```

---

## Implementation Summary

| Phase | Tasks | Estimated Commits |
|-------|-------|-------------------|
| 1. Git Cleanup & License | 2 | 2 |
| 2. Rename to HEPH | 5 | 5 |
| 3. Model Selector | 8 | 8 |
| 4. Store-and-Forward | 8 | 8 |
| 5. README Rewrite | 1 | 1 |
| 6. Final Cleanup | 2 | 2 |
| **Total** | **26** | **26** |

## Critical Path

```
Phase 1 (cleanup) -> Phase 2 (rename) -> Phase 3 (model) ─┐
                                                            ├─> Phase 5 (README) -> Phase 6 (final)
                                         Phase 4 (S&F) ────┘
```

Phase 3 and Phase 4 are independent and can run in parallel after Phase 2 completes.
