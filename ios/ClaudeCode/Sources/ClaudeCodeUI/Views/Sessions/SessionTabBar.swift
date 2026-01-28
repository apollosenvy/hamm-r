import SwiftUI
import ClaudeCodeCore

/// Horizontal scrolling tab bar for managing multiple sessions.
struct SessionTabBar: View {
    let sessions: [Session]
    let activeSessionId: String
    let onSelectSession: (String) -> Void
    let onCloseSession: (String) -> Void
    let onNewSession: () -> Void

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 4) {
                ForEach(sessions) { session in
                    SessionTab(
                        session: session,
                        isActive: session.id == activeSessionId,
                        onSelect: { onSelectSession(session.id) },
                        onClose: { onCloseSession(session.id) }
                    )
                }

                // New tab button
                if sessions.count < maxSessions {
                    Button {
                        HapticManager.light()
                        onNewSession()
                    } label: {
                        Image(systemName: "plus")
                            .font(.system(size: 12, weight: .medium))
                            .foregroundColor(TerminalColors.onSurface.opacity(0.7))
                            .frame(width: 32, height: 32)
                            .background(TerminalColors.surfaceVariant)
                            .clipShape(RoundedRectangle(cornerRadius: 8))
                    }
                }
            }
            .padding(.horizontal, 8)
            .padding(.vertical, 6)
        }
        .background(TerminalColors.surface)
    }
}
