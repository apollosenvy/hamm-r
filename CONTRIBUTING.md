# Contributing to Claude Code Mobile

## Getting Started

1. Fork the repository
2. Clone your fork
3. Create a feature branch from `master`

## Project Structure

```
claude-termux-app/
  android/          # Android app (Kotlin + Jetpack Compose)
  ios/              # iOS app (Swift + SwiftUI)
  termux/           # Bridge server (Python + asyncio)
  docs/             # Documentation
```

## Development Setup

### Bridge Server

```bash
cd termux
pip install -r requirements.txt
python server.py
```

### Android App

Open `android/` in Android Studio. Build target is API 26+ (Android 8.0).

### iOS App

Open `ios/ClaudeCode/` as a Swift Package in Xcode.

## Making Changes

### Code Style

- **Kotlin:** Follow the default Android Studio formatter. Use Jetpack Compose idioms.
- **Swift:** Follow standard Swift conventions. Use SwiftUI idioms.
- **Python:** Follow PEP 8. Use type hints. Keep asyncio patterns consistent with the existing codebase.

### Protocol Changes

If you modify the WebSocket protocol:

1. Update `termux/server.py` (server side)
2. Update `android/.../model/Message.kt` (Android client messages)
3. Update `ios/.../Models/ServerMessage.swift` and `ClientMessage.swift` (iOS client messages)
4. Update `docs/protocol.md` (specification)

All four must stay in sync.

### Commit Messages

Write clear, descriptive commit messages. Reference issue numbers where applicable.

## Submitting Changes

1. Ensure the Android app builds: `cd android && ./gradlew assembleDebug`
2. Ensure the server starts without errors: `python termux/server.py --help`
3. Test your changes against a running bridge server
4. Push your branch and open a pull request against `master`

## Reporting Issues

Open an issue on GitHub with:

- What you expected to happen
- What actually happened
- Steps to reproduce
- Server logs (if applicable)
- Device and OS version

## License

By contributing, you agree that your contributions will be licensed under the same license as the project.
