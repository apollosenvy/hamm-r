# HAMM-R

**H**eadless **A**gent **M**obile **M**anagement **R**elay

Run Claude Code from your phone.

HAMM-R is a cross-platform mobile client for [Claude Code](https://docs.anthropic.com/en/docs/claude-code), Anthropic's agentic coding tool. It lets you run Claude Code on your server and control it from your phone -- full streaming responses, tool approval, multi-tab sessions, and markdown rendering over a WebSocket connection.

```
+----------------+                              +----------------+
|                |         WebSocket             |                |
|  Android/iOS   | <--------------------------> | HAMM-R Bridge  |
|  Mobile App    |         (WS/WSS)             | Server (Python)|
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

**Core**

- **Multi-tab sessions** -- Up to 5 concurrent conversations, each with an independent Claude CLI process
- **Streaming responses** -- Real-time token-by-token output from Claude
- **Tool approval** -- Approve or deny tool executions (Bash, Write, Edit, etc.) directly from your phone
- **File attachments** -- Attach images and files from your device, base64-encoded over WebSocket
- **Markdown rendering** -- Code blocks, inline code, and formatted text in responses
- **Active task indicators** -- See which tools Claude is currently running
- **Model selection** -- Global default model in Settings, per-session override from the chat screen. Supports aliases (sonnet, opus, haiku) and full model IDs

**Resilience**

- **Session persistence** -- Conversations survive app restarts (Room database on Android, SwiftData on iOS)
- **Session resume** -- Continue conversations across server restarts using Claude CLI session IDs
- **Store-and-forward** -- Messages queue locally when offline, auto-sent on reconnect. Server maintains a 200-event replay buffer so the app catches up on missed events
- **Auto-reconnect** -- Exponential backoff with jitter on connection loss

**Security**

- **Encrypted settings** -- Server credentials stored with AES-256-GCM (Android Keystore / iOS Keychain)
- **Token auth** -- Optional shared-secret authentication between client and server
- **WSS support** -- TLS-encrypted WebSocket connections
- **Tailscale ready** -- Access your server from anywhere via encrypted WireGuard tunnel
- **Privacy-first** -- No telemetry, no analytics, no third-party services. Your data stays on your devices

## Quick Start

### 1. Start the bridge server

```bash
cd termux
pip install -r requirements.txt
export ANTHROPIC_API_KEY=your-key-here
python server.py
```

The server starts on `ws://0.0.0.0:8765` with a health check on port 8766.

### 2. Build the app

**Android:**
```bash
cd android
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

**iOS:**
Open `ios/ClaudeCode/` in Xcode, select your device, and build.

### 3. Configure

Open the app, go to Settings, and enter your server's hostname and port. If you set an auth token on the server, enter the same token in the app.

## Detailed Setup Guide

### Server Setup

**Prerequisites:**

- Python 3.10+
- [Claude Code CLI](https://docs.anthropic.com/en/docs/claude-code) installed and authenticated
- A valid Anthropic API key

**Bare metal (Linux/macOS/WSL):**

```bash
cd termux
pip install -r requirements.txt
export ANTHROPIC_API_KEY=your-key-here
python server.py --host 0.0.0.0 --port 8765
```

**Termux (Android):**

```bash
pkg install python
pip install websockets
export ANTHROPIC_API_KEY=your-key-here
python server.py
```

Or use the included setup script:

```bash
cd termux
bash install.sh
```

**Docker:**

```bash
cd termux

# Set your API key and optional auth token
export ANTHROPIC_API_KEY=your-key-here
export AUTH_TOKEN=your-secret

docker compose up -d
```

The Docker image installs Node.js, Claude Code CLI, and the Python bridge server. See `termux/docker-compose.yml` and `termux/Dockerfile` for the full configuration.

### Building the Android App

**Prerequisites:**

- Android Studio (Hedgehog or later)
- Android SDK 34
- JDK 17

```bash
cd android
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

Or open the `android/` directory in Android Studio and run directly on a connected device or emulator.

The app targets Android 8.0+ (API 26) and builds per-architecture APKs (arm64-v8a, armeabi-v7a, x86, x86_64) plus a universal APK.

### Building the iOS App

**Prerequisites:**

- Xcode 15+
- iOS 16+ device (or simulator)

Open `ios/ClaudeCode/` in Xcode. The project uses Swift Package Manager -- no CocoaPods or Carthage needed. Select your target device and build.

### Remote Access with Tailscale

The recommended way to access your server from outside your LAN. No port forwarding, no firewall rules, no exposed services.

1. Install [Tailscale](https://tailscale.com/) on your server and your phone
2. Start Tailscale on both devices
3. In the HAMM-R app Settings, enter your server's Tailscale hostname (e.g., `my-server`) or Tailscale IP as the host
4. Leave WSS off -- Tailscale already encrypts the tunnel with WireGuard

### TLS/WSS Encryption

For connections that don't go through Tailscale, use WSS to encrypt the WebSocket traffic.

**Generate a self-signed certificate (for testing):**

```bash
openssl req -x509 -newkey rsa:4096 -keyout key.pem -out cert.pem -days 365 -nodes
```

**Start the server with TLS:**

```bash
python server.py --ssl-cert cert.pem --ssl-key key.pem
```

**In the app:** Enable the WSS toggle in Settings.

For production, use a certificate from Let's Encrypt or your organization's CA.

### Authentication

Set a shared secret to prevent unauthorized access to your bridge server.

**Server side:**

```bash
# Via CLI flag
python server.py --auth-token your-secret

# Or via environment variable
export AUTH_TOKEN=your-secret
python server.py
```

**App side:** Enter the same token in Settings under "Auth Token".

Connections without a valid token are rejected immediately.

### Running as a Service (systemd)

A systemd unit file is included at `termux/systemd/claude-code-server.service`. To set it up:

```bash
# Copy the service file
sudo cp termux/systemd/claude-code-server.service /etc/systemd/system/hamm-r.service

# Edit for your environment (paths, user, API key)
sudo systemctl edit hamm-r.service
```

Or create your own user-level service at `~/.config/systemd/user/hamm-r.service`:

```ini
[Unit]
Description=HAMM-R Bridge Server
After=network-online.target
Wants=network-online.target

[Service]
Type=simple
WorkingDirectory=/path/to/claude-termux-app/termux
ExecStart=/usr/bin/python3 server.py --host 0.0.0.0 --port 8765
Restart=on-failure
RestartSec=5
Environment=ANTHROPIC_API_KEY=your-key-here
Environment=AUTH_TOKEN=your-secret

[Install]
WantedBy=default.target
```

```bash
systemctl --user daemon-reload
systemctl --user enable hamm-r
systemctl --user start hamm-r
```

## Screenshots

<!-- Screenshots coming soon -->

## Configuration Reference

### Server Configuration

| Flag | Environment Variable | Default | Description |
|------|---------------------|---------|-------------|
| `--host` | -- | `0.0.0.0` | Host address to bind to |
| `--port` | -- | `8765` | WebSocket port |
| `--ssl-cert` | -- | None | Path to TLS certificate file |
| `--ssl-key` | -- | None | Path to TLS private key file |
| `--auth-token` | `AUTH_TOKEN` | None | Shared authentication token |
| `--max-sessions` | -- | `5` | Maximum concurrent sessions per connection |
| `--health-port` | -- | Port + 1 | Health check HTTP endpoint port |
| -- | `ANTHROPIC_API_KEY` | -- | **Required.** Anthropic API key for Claude |

### App Settings

| Setting | Default | Description |
|---------|---------|-------------|
| Host | -- | Server hostname or IP address |
| Port | `8765` | Server WebSocket port |
| WSS | Off | Enable TLS-encrypted WebSocket |
| Auth Token | -- | Shared secret matching the server's token |
| Default Model | -- | Default Claude model for new sessions (e.g., sonnet, opus) |
| Skip Permissions | Off | Auto-approve tool executions (use with caution) |

## How It Works

1. You type a prompt in the app
2. The app sends it over WebSocket to your bridge server
3. The server spawns a `claude` CLI subprocess with `--output-format stream-json`
4. Claude's streaming response flows back through the server to your phone in real time
5. When Claude wants to use a tool, the approval request appears on your phone
6. You approve or deny -- the decision is forwarded to the CLI subprocess
7. On completion, the CLI session ID is returned so future prompts resume the same conversation

Each tab maintains its own CLI process and session ID. You can run up to 5 independent conversations simultaneously.

## Model Selection

Set a global default model in the app's Settings screen. This applies to all new sessions. You can also override the model for individual sessions from the chat screen without changing the global default.

Supported values:

- **Aliases:** `sonnet`, `opus`, `haiku` (resolved to the latest version by Claude Code)
- **Full model IDs:** Any valid Anthropic model identifier (e.g., `claude-sonnet-4-20250514`)

If no model is specified, Claude Code uses its own default.

## Store-and-Forward

HAMM-R handles network interruptions gracefully:

- **Client side:** When the app loses connection, outbound messages are queued in a local database (Room on Android, SwiftData on iOS). On reconnect, queued messages are sent automatically in order.
- **Server side:** The bridge server maintains a 200-event replay buffer per session. On reconnect, the app sends the ID of the last event it received, and the server replays everything after that point.
- **Reconnection:** Automatic with exponential backoff and jitter. No manual intervention needed.

Messages are never silently dropped. If you type a prompt while disconnected, it will be delivered when the connection is restored.

## Security Model

- **API key stays on the server.** Your Anthropic API key is never sent to or stored on the mobile device.
- **Encrypted storage.** Server credentials (host, token) are stored using AES-256-GCM with hardware-backed keys (Android Keystore / iOS Keychain).
- **Token authentication.** Optional shared-secret auth rejects unauthorized connections before any data is exchanged.
- **Transport encryption.** WSS (WebSocket over TLS) encrypts traffic between app and server.
- **Tailscale.** For remote access, Tailscale provides encrypted WireGuard tunnels with zero exposed ports. This is the recommended approach for accessing your server from outside your LAN.
- **No telemetry.** No analytics, no crash reporting, no phone-home behavior. Self-hosted only.

See [Architecture > Security Architecture](docs/architecture.md#security-architecture) for the full threat model.

## Project Structure

```
claude-termux-app/
  android/                         # Android app (Kotlin, Jetpack Compose)
    app/src/main/java/com/hammr/app/
      MainActivity.kt              # App entry point
      Settings.kt                  # EncryptedSharedPreferences manager
      model/                       # Data classes (Message, Session)
      network/                     # WebSocketClient (OkHttp)
      viewmodel/                   # MultiSessionViewModel (state + persistence)
      data/                        # Room database (AppDatabase, DAOs, entities)
      ui/                          # Compose UI (ChatScreen, InputBar, MessageBubble, etc.)

  ios/ClaudeCode/                  # iOS app (Swift, SwiftUI)
    Sources/ClaudeCodeCore/        # Models, network, view models
    Sources/ClaudeCodeUI/          # SwiftUI views, theme, components
    Tests/                         # Unit tests

  termux/                          # Bridge server
    server.py                      # WebSocket bridge to Claude CLI
    install.sh                     # Termux setup script
    requirements.txt               # Python dependencies (websockets>=12.0)
    Dockerfile                     # Docker image definition
    docker-compose.yml             # Docker Compose configuration
    systemd/                       # systemd service file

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

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for guidelines on submitting issues and pull requests.

## License

[MIT](LICENSE)
