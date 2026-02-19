import SwiftUI
import ClaudeCodeCore

/// Main chat view with message list, session tabs, and input bar.
struct ChatView: View {
    @EnvironmentObject var viewModel: MultiSessionViewModel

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
