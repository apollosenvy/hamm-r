# Claude Code Mobile -- Privacy Policy

**Last updated:** January 2026

## Summary

Claude Code Mobile is a self-hosted application. It connects exclusively to a server that you own and operate. The app developers do not collect, store, transmit, or have access to any of your data.

---

## What This App Does

Claude Code Mobile is a mobile client that connects to a WebSocket bridge server running on your own hardware. The bridge server communicates with the Claude Code CLI, which in turn calls the Anthropic API using your own API key. The app is a thin presentation layer; it sends your prompts to your server and displays the responses.

## Data Collection

**We collect nothing.**

- No telemetry
- No analytics
- No crash reporting
- No usage tracking
- No advertising identifiers
- No third-party SDKs that collect data

The app contains no code that transmits data to anyone other than the server you configure.

## Data Storage

### On Your Device

The app stores the following data locally on your device:

- **Server connection settings** (host, port, WSS toggle): Stored in EncryptedSharedPreferences (Android) using AES-256-GCM encryption backed by Android Keystore, or in the system Keychain (iOS).
- **Authentication token**: Stored in EncryptedSharedPreferences (Android) or Keychain (iOS). Never transmitted except to your own server during the WebSocket handshake.
- **Chat history**: Stored in a local Room database (Android) or UserDefaults (iOS). Messages never leave your device except as prompts sent to your own server.

### On Your Server

The bridge server holds session data in memory only for the duration of a WebSocket connection. No persistent storage is used on the server side. File attachments are saved to a temporary directory during processing and deleted when the session ends.

### With Anthropic

When you send a prompt, your server forwards it to the Anthropic API using your API key. Anthropic's data handling is governed by [Anthropic's Privacy Policy](https://www.anthropic.com/privacy) and [Terms of Service](https://www.anthropic.com/terms). The Claude Code Mobile app and its developers have no involvement in this communication.

## Network Communication

- The app communicates only with the server address you configure in Settings.
- All communication uses the WebSocket protocol (WS or WSS).
- When WSS is enabled, all traffic is encrypted with TLS.
- When using Tailscale or similar VPN, traffic is additionally encrypted end-to-end via WireGuard.
- No data is sent to any other endpoint, domain, or service.

## File Attachments

When you attach a file to a message:

1. The file is read from your device's storage.
2. It is base64-encoded in memory on your device.
3. It is transmitted to your server over the WebSocket connection.
4. Your server saves it to a temporary directory, passes the file path to the Claude CLI, and deletes the file when the session ends.

At no point does the file leave the path between your device and your server (and from your server to the Anthropic API, subject to Anthropic's policies).

## Third-Party Services

The app uses the following open-source libraries, none of which collect data:

**Android:**
- OkHttp (WebSocket client)
- Jetpack Compose (UI framework)
- Room (local database)
- AndroidX Security (encrypted preferences)
- Kotlinx Serialization (JSON parsing)

**iOS:**
- URLSession (WebSocket client, built into iOS)
- SwiftUI (UI framework)

**Server:**
- Python `websockets` library

## Children's Privacy

This app does not target or knowingly collect data from children. It has no data collection of any kind.

## Changes to This Policy

If this privacy policy is updated, the changes will be reflected in this document with an updated date. Since the app collects no data, material changes are unlikely.

## Contact

This is an open-source project. If you have questions about this privacy policy, open an issue on the project's GitHub repository.
