# Claude Code Android App

An Android chat interface for Claude Code running in Termux.

## Architecture

```
Android App (Kotlin/Compose) <--WebSocket--> Termux Python Server <--> Claude Code CLI
```

## Quick Start

### 1. Set up Termux

```bash
# Install dependencies
cd termux
chmod +x install.sh
./install.sh

# Set your API key
export ANTHROPIC_API_KEY=your-key-here

# Start the server
python server.py
```

### 2. Build and Install Android App

```bash
cd android
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

Or open in Android Studio and run directly.

## Project Structure

```
claude-termux-app/
├── android/                    # Android app (Kotlin + Jetpack Compose)
│   ├── app/src/main/
│   │   ├── java/.../
│   │   │   ├── MainActivity.kt
│   │   │   ├── model/          # Data classes
│   │   │   ├── network/        # WebSocket client
│   │   │   ├── viewmodel/      # State management
│   │   │   └── ui/             # Compose UI
│   │   └── res/                # Resources
│   └── build.gradle.kts
│
└── termux/                     # Python WebSocket server
    ├── server.py               # Bridge to Claude Code CLI
    ├── requirements.txt
    └── install.sh
```

## Features

- Real-time streaming responses
- Tool approval dialogs (Bash, Write, Edit, etc.)
- Session persistence
- Terminal-inspired dark theme
- Markdown and code block rendering

## WebSocket Protocol

### Client -> Server

```json
{"type": "prompt", "text": "Create a hello world script", "session_id": null}
{"type": "approval_response", "request_id": "abc123", "approved": true}
{"type": "cancel"}
```

### Server -> Client

```json
{"type": "message", "role": "assistant", "content": "..."}
{"type": "delta", "content": "streaming text..."}
{"type": "approval_request", "request_id": "abc123", "tool": "Bash", "description": "..."}
{"type": "complete", "session_id": "xxx"}
{"type": "error", "message": "..."}
```

## Requirements

- Android 8.0+ (API 26+)
- Termux with Python 3
- Claude Code CLI installed in Termux
- Valid Anthropic API key

## Troubleshooting

**Connection Failed**
- Ensure Termux server is running: `python server.py`
- Check the server shows "Waiting for connections..."

**Claude Not Found**
- Install Claude Code in Termux: `curl -fsSL https://claude.ai/install.sh | bash`

**API Key Error**
- Set your key: `export ANTHROPIC_API_KEY=your-key`
