import SwiftUI
import ClaudeCodeCore

/// Settings screen for configuring server connection and app behavior.
struct SettingsView: View {
    @EnvironmentObject var settings: SettingsManager
    @EnvironmentObject var viewModel: MultiSessionViewModel
    @Environment(\.dismiss) private var dismiss

    @State private var host: String = ""
    @State private var port: String = ""
    @State private var authToken: String = ""
    @State private var useWSS: Bool = false
    @State private var skipPermissions: Bool = false
    @State private var selectedModel: String = "sonnet"

    var body: some View {
        List {
            // Server Connection
            Section {
                VStack(alignment: .leading, spacing: 4) {
                    Text("Host / IP Address")
                        .font(Typography.caption(weight: .medium))
                        .foregroundColor(TerminalColors.onSurface.opacity(0.6))
                    TextField("e.g., 192.168.1.100 or localhost", text: $host)
                        .font(Typography.mono(size: 14))
                        .foregroundColor(TerminalColors.onSurface)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                        .onChange(of: host) { newValue in
                            settings.serverHost = newValue
                        }
                }
                .listRowBackground(TerminalColors.surfaceVariant)

                VStack(alignment: .leading, spacing: 4) {
                    Text("Port")
                        .font(Typography.caption(weight: .medium))
                        .foregroundColor(TerminalColors.onSurface.opacity(0.6))
                    TextField("8765", text: $port)
                        .font(Typography.mono(size: 14))
                        .foregroundColor(TerminalColors.onSurface)
                        .keyboardType(.numberPad)
                        .onChange(of: port) { newValue in
                            if let p = Int(newValue) {
                                settings.serverPort = p
                            }
                        }
                }
                .listRowBackground(TerminalColors.surfaceVariant)

                Toggle(isOn: $useWSS) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Use WSS (Secure)")
                            .font(.system(size: 14))
                            .foregroundColor(TerminalColors.onSurface)
                        Text("Enable TLS encryption for WebSocket")
                            .font(.system(size: 11))
                            .foregroundColor(TerminalColors.onSurface.opacity(0.5))
                    }
                }
                .tint(TerminalColors.primary)
                .listRowBackground(TerminalColors.surfaceVariant)
                .onChange(of: useWSS) { newValue in
                    settings.useWSS = newValue
                }

                VStack(alignment: .leading, spacing: 4) {
                    Text("Auth Token")
                        .font(Typography.caption(weight: .medium))
                        .foregroundColor(TerminalColors.onSurface.opacity(0.6))
                    SecureField("Optional authentication token", text: $authToken)
                        .font(Typography.mono(size: 14))
                        .foregroundColor(TerminalColors.onSurface)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                        .onChange(of: authToken) { newValue in
                            settings.authToken = newValue
                        }
                }
                .listRowBackground(TerminalColors.surfaceVariant)
            } header: {
                Text("Server Connection")
                    .font(Typography.mono(size: 12, weight: .bold))
                    .foregroundColor(TerminalColors.secondary)
            }

            // Permissions
            Section {
                Toggle(isOn: $skipPermissions) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Skip Permission Prompts")
                            .font(.system(size: 14))
                            .foregroundColor(TerminalColors.onSurface)
                        Text("Bypass all approval dialogs (use with caution)")
                            .font(.system(size: 11))
                            .foregroundColor(TerminalColors.onSurface.opacity(0.5))
                    }
                }
                .tint(TerminalColors.primary)
                .listRowBackground(TerminalColors.surfaceVariant)
                .onChange(of: skipPermissions) { newValue in
                    settings.skipPermissions = newValue
                }
            } header: {
                Text("Permissions")
                    .font(Typography.mono(size: 12, weight: .bold))
                    .foregroundColor(TerminalColors.secondary)
            }

            // Model
            Section {
                Picker("Default Model", selection: $selectedModel) {
                    Text("Sonnet").tag("sonnet")
                    Text("Opus").tag("opus")
                    Text("Haiku").tag("haiku")
                }
                .pickerStyle(.segmented)
                .listRowBackground(TerminalColors.surfaceVariant)
                .onChange(of: selectedModel) { newValue in
                    settings.modelName = newValue
                }
            } header: {
                Text("Model")
                    .font(Typography.mono(size: 12, weight: .bold))
                    .foregroundColor(TerminalColors.secondary)
            } footer: {
                Text("Applied to new sessions. Override per-session from the chat screen.")
                    .font(.system(size: 12))
                    .foregroundColor(TerminalColors.onSurface.opacity(0.5))
            }

            // Status
            Section {
                HStack {
                    Text("Current URL")
                        .font(.system(size: 14))
                        .foregroundColor(TerminalColors.onSurface.opacity(0.6))
                    Spacer()
                    Text(settings.webSocketUrl)
                        .font(Typography.mono(size: 12))
                        .foregroundColor(TerminalColors.primary)
                }
                .listRowBackground(TerminalColors.surfaceVariant)

                Button {
                    viewModel.reconnectWithCurrentSettings()
                    HapticManager.medium()
                } label: {
                    HStack {
                        Image(systemName: "arrow.clockwise")
                        Text("Reconnect with Current Settings")
                    }
                    .foregroundColor(TerminalColors.primary)
                }
                .listRowBackground(TerminalColors.surfaceVariant)
            } header: {
                Text("Status")
                    .font(Typography.mono(size: 12, weight: .bold))
                    .foregroundColor(TerminalColors.secondary)
            } footer: {
                Text("Changes apply on next connection attempt.")
                    .font(.system(size: 12))
                    .foregroundColor(TerminalColors.onSurface.opacity(0.5))
            }
        }
        .scrollContentBackground(.hidden)
        .background(TerminalColors.background)
        .navigationTitle("Settings")
        .navigationBarTitleDisplayMode(.inline)
        .toolbarBackground(TerminalColors.surface, for: .navigationBar)
        .toolbarBackground(.visible, for: .navigationBar)
        .onAppear {
            host = settings.serverHost
            port = String(settings.serverPort)
            authToken = settings.authToken
            useWSS = settings.useWSS
            skipPermissions = settings.skipPermissions
            selectedModel = settings.modelName
        }
    }
}
