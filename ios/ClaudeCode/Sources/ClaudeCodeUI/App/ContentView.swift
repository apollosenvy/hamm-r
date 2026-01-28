import SwiftUI
import ClaudeCodeCore

/// Root content view with navigation to Settings.
struct ContentView: View {
    @EnvironmentObject var viewModel: MultiSessionViewModel
    @State private var showSettings = false

    var body: some View {
        NavigationStack {
            ChatView()
                .navigationDestination(isPresented: $showSettings) {
                    SettingsView()
                }
                .toolbar {
                    ToolbarItem(placement: .topBarTrailing) {
                        Menu {
                            Button {
                                showSettings = true
                            } label: {
                                Label("Settings", systemImage: "gear")
                            }

                            Button {
                                viewModel.clearSession(viewModel.activeSessionId)
                            } label: {
                                Label("Clear Chat", systemImage: "trash")
                            }

                            if viewModel.connectionState == .disconnected ||
                               viewModel.connectionState == .error {
                                Button {
                                    viewModel.connect()
                                } label: {
                                    Label("Reconnect", systemImage: "arrow.clockwise")
                                }
                            }
                        } label: {
                            Image(systemName: "ellipsis.circle")
                                .foregroundColor(TerminalColors.onSurface)
                        }
                    }

                    ToolbarItem(placement: .topBarLeading) {
                        HStack(spacing: 8) {
                            Text("Claude Code")
                                .font(Typography.mono(size: 17, weight: .bold))
                                .foregroundColor(TerminalColors.primary)
                            ConnectionIndicator(state: viewModel.connectionState)
                        }
                    }
                }
                .toolbarBackground(TerminalColors.surface, for: .navigationBar)
                .toolbarBackground(.visible, for: .navigationBar)
        }
        .tint(TerminalColors.primary)
    }
}
