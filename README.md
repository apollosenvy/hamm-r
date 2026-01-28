# Claude Code Mobile

A cross-platform mobile client for [Claude Code](https://docs.anthropic.com/en/docs/claude-code), Anthropic's agentic coding tool. Run Claude Code on your server and interact with it from your phone -- full streaming responses, tool approval dialogs, multi-tab sessions, file attachments, and markdown rendering.

```
+----------------+                              +----------------+
|                |         WebSocket             |                |
|  Android/iOS   | <--------------------------> | Bridge Server  |
|  Mobile App    |         (WS/WSS)             | (Python)       |
|                |                              |                |
+----------------+                              +-------+--------+
                                                        |
                                                        | stdin/stdout
                                                        | (stream-json)
                                                        v
                                                +----------------+
                                                |                |
                                                | Claude Code CLI|
                                                |                |
                                                +----------------+
                                                        |
                                                        | Anthropic API
                                                        v
                                                +----------------+
                                                |   Claude       |
                                                +----------------+
```

## Features

- **Multi-tab sessions** -- Up to 5 concurrent conversations, each with independent Claude CLI sessions
- **Streaming responses** -- Real-time token-by-token output from Claude
- **Tool approval** -- Approve or deny tool executions (Bash, Write, Edit, etc.) directly from your phone
- **Session persistence** -- Conversations survive app restarts (Room database on Android)
- **Session resume** -- Continue conversations across server restarts using Claude CLI session IDs
- **File attachments** -- Attach images and files from your device; base64-encoded and sent to Claude
- **Markdown rendering** -- Code blocks, inline code, and formatted text in responses
- **Active task indicators** -- See which tools Claude is currently running
- **Encrypted settings** -- Server credentials stored with AES-256-GCM (Android Keystore / iOS Keychain)
- **Token auth** -- Optional shared-secret authentication between client and server
- **WSS support** -- TLS-encrypted WebSocket connections
- **Tailscale ready** -- Access your server from anywhere via encrypted WireGuard tunnel

## Quick Start

### 1. Start the Bridge Server

```bash
# On your server / desktop / Termux
cd termux
pip install -r requirements.txt
export ANTHROPIC_API_KEY=your-key-here
python server.py
```

The server starts on `ws://0.0.0.0:8765` with a health check on port 8766.

### 2. Install the Mobile App

**Android:**
```bash
cd android
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

Or open `android/` in Android Studio and run directly.

**iOS:**
Open `ios/ClaudeCode/` in Xcode and build to your device.

### 3. Configure

Open the app, go to Settings, and enter your server's hostname and port. If you set an `AUTH_TOKEN` on the server, enter the same token in the app.

## Project Structure

```
claude-termux-app/
  android/                         # Android app
    app/src/main/java/.../
      MainActivity.kt              # App entry point
      Settings.kt                  # EncryptedSharedPreferences manager
      model/                       # Data classes (Message, Session, ClientMessage, ServerMessage)
      network/                     # WebSocketClient (OkHttp)
      viewmodel/                   # MultiSessionViewModel (state + persistence)
      data/                        # Room database (AppDatabase, DAOs, entities)
      ui/                          # Compose UI (ChatScreen, InputBar, MessageBubble, etc.)

  ios/ClaudeCode/                  # iOS app (Swift Package)
    Sources/ClaudeCodeCore/        # Models, network, view models
    Sources/ClaudeCodeUI/          # SwiftUI views

  termux/                          # Bridge server
    server.py                      # WebSocket bridge to Claude CLI
    install.sh                     # Termux setup script
    requirements.txt               # Python dependencies (websockets>=12.0)

  docs/                            # Documentation
    architecture.md                # System architecture and data flow
    protocol.md                    # WebSocket protocol specification
    deployment.md                  # Deployment and configuration guide
    privacy-policy.md              # Privacy policy
```

## Documentation

| Document | Description |
|----------|-------------|
| [Architecture](docs/architecture.md) | System overview, component descriptions, data flow, security model |
| [Protocol](docs/protocol.md) | WebSocket message types, session routing, message sequences |
| [Deployment](docs/deployment.md) | Termux, bare metal, Docker, Tailscale, WSS, systemd, troubleshooting |
| [Privacy Policy](docs/privacy-policy.md) | No telemetry, no analytics, self-hosted only |
| [Contributing](CONTRIBUTING.md) | How to contribute to the project |

## Screenshots

<!-- TODO: Add screenshots -->
<!-- ![Chat Screen](docs/screenshots/chat.png) -->
<!-- ![Tool Approval](docs/screenshots/approval.png) -->
<!-- ![Settings](docs/screenshots/settings.png) -->
<!-- ![Multi-tab](docs/screenshots/tabs.png) -->

## Requirements

- **Android:** API 26+ (Android 8.0 Oreo)
- **iOS:** iOS 16+
- **Server:** Python 3.10+, Claude Code CLI installed and authenticated
- **API Key:** Valid Anthropic API key (set on the server, not the app)

## Security Model

Your API key never touches the mobile app. It lives on your server only. The app connects to your server over WebSocket (optionally encrypted with TLS), sends prompts, and receives responses. Authentication is enforced via a shared token. All settings are stored in encrypted storage on the device.

For remote access, the recommended approach is [Tailscale](https://tailscale.com/) -- encrypted WireGuard tunnels with zero port exposure.

See [Architecture > Security Architecture](docs/architecture.md#security-architecture) for full details.

## How It Works

1. You type a prompt in the app
2. The app sends it over WebSocket to your bridge server
3. The server spawns a `claude` CLI subprocess with `--output-format stream-json`
4. Claude's streaming response flows back through the server to your phone in real time
5. When Claude wants to use a tool, the approval request appears on your phone
6. You approve or deny; the decision is forwarded to the CLI
7. On completion, the CLI session ID is returned so future prompts can resume the conversation
