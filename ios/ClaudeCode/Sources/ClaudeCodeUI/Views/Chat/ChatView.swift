import SwiftUI
import ClaudeCodeCore

/// Main chat view with message list, session tabs, and input bar.
struct ChatView: View {
    @EnvironmentObject var viewModel: MultiSessionViewModel
    @State private var showModelPicker = false

    var body: some View {
        let activeSession = viewModel.activeSession
        let messages = activeSession?.messages ?? []
        let isLoading = activeSession?.isLoading ?? false
        let activeTasks = activeSession?.activeTasks ?? []
        let pendingAttachments = activeSession?.pendingAttachments ?? []

        VStack(spacing: 0) {
            // Session tab bar
            SessionTabBar(
                sessions: viewModel.sessions,
                activeSessionId: viewModel.activeSessionId,
                onSelectSession: { viewModel.switchToSession($0) },
                onCloseSession: { viewModel.closeSession($0) },
                onNewSession: { viewModel.createSession() }
            )

            // Per-session model indicator
            ModelIndicatorView(
                currentModel: activeSession?.modelName ?? "sonnet",
                onModelSelected: { model in
                    viewModel.setSessionModel(viewModel.activeSessionId, model: model)
                }
            )

            // Offline banner
            if viewModel.connectionState != .connected {
                OfflineBanner()
            }

            // Chat content
            if messages.isEmpty {
                EmptyStateView(connectionState: viewModel.connectionState)
            } else {
                ScrollViewReader { proxy in
                    ScrollView {
                        LazyVStack(spacing: 4) {
                            ForEach(messages) { message in
                                MessageBubble(message: message)
                                    .id(message.id)
                            }

                            if !activeTasks.isEmpty {
                                ActiveTasksIndicator(tasks: activeTasks)
                                    .id("active-tasks")
                            } else if isLoading {
                                LoadingIndicator()
                                    .id("loading")
                            }
                        }
                        .padding(.vertical, 8)
                    }
                    .onChange(of: messages.count) { _ in
                        withAnimation(.easeOut(duration: 0.2)) {
                            if let lastId = messages.last?.id {
                                proxy.scrollTo(lastId, anchor: .bottom)
                            }
                        }
                    }
                    .onChange(of: activeSession?.streamingContent) { _ in
                        if let lastId = messages.last?.id {
                            proxy.scrollTo(lastId, anchor: .bottom)
                        }
                    }
                }
            }

            // Input bar
            InputBar(
                isLoading: isLoading,
                pendingAttachments: pendingAttachments,
                onSend: { viewModel.sendMessage($0) },
                onCancel: { viewModel.cancelRequest() },
                onRemoveAttachment: { viewModel.removeAttachment($0) }
            )
        }
        .background(TerminalColors.background)
        .sheet(item: Binding(
            get: { activeSession?.pendingApproval },
            set: { _ in }
        )) { request in
            ApprovalDialog(
                request: request,
                onApprove: { always in
                    viewModel.approveRequest(true, alwaysApprove: always)
                },
                onDeny: { viewModel.approveRequest(false) }
            )
            .presentationDetents([.medium, .large])
            .presentationDragIndicator(.visible)
        }
        .sheet(isPresented: Binding(
            get: { activeSession?.pendingInputRequest != nil },
            set: { if !$0 { viewModel.respondToInputRequest(viewModel.activeSessionId, answers: [:]) } }
        )) {
            if let inputRequest = activeSession?.pendingInputRequest {
                InputRequestDialog(
                    request: inputRequest,
                    onRespond: { answers in
                        viewModel.respondToInputRequest(viewModel.activeSessionId, answers: answers)
                    },
                    onDismiss: {
                        viewModel.respondToInputRequest(viewModel.activeSessionId, answers: [:])
                    }
                )
                .presentationDetents([.medium, .large])
                .presentationDragIndicator(.visible)
            }
        }
    }
}

// MARK: - Model Indicator

private struct ModelIndicatorView: View {
    let currentModel: String
    let onModelSelected: (String) -> Void

    private let models = ["sonnet", "opus", "haiku"]

    var body: some View {
        HStack(spacing: 6) {
            Text("Model:")
                .font(Typography.mono(size: 11))
                .foregroundColor(TerminalColors.onSurface.opacity(0.5))

            Menu {
                ForEach(models, id: \.self) { model in
                    Button {
                        onModelSelected(model)
                    } label: {
                        HStack {
                            Text(model.capitalized)
                            if currentModel == model {
                                Image(systemName: "checkmark")
                            }
                        }
                    }
                }
            } label: {
                Text(currentModel)
                    .font(Typography.mono(size: 11, weight: .bold))
                    .foregroundColor(TerminalColors.primary)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 3)
                    .background(TerminalColors.surfaceVariant)
                    .cornerRadius(4)
            }

            Spacer()
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 4)
        .background(TerminalColors.surface)
    }
}

// MARK: - Offline Banner

private struct OfflineBanner: View {
    var body: some View {
        HStack(spacing: 8) {
            Image(systemName: "wifi.slash")
                .font(.system(size: 12))
                .foregroundColor(.orange)
            Text("Offline \u{2014} messages will be sent when connection restores")
                .font(Typography.mono(size: 11))
                .foregroundColor(.orange)
            Spacer()
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 6)
        .background(Color.orange.opacity(0.15))
    }
}

// MARK: - Loading Indicator

private struct LoadingIndicator: View {
    var body: some View {
        HStack(spacing: 8) {
            ProgressView()
                .scaleEffect(0.7)
                .tint(TerminalColors.primary)

            Text("Claude is thinking...")
                .font(Typography.caption())
                .foregroundColor(TerminalColors.onSurface.opacity(0.6))
        }
        .frame(maxWidth: .infinity)
        .padding(16)
    }
}
