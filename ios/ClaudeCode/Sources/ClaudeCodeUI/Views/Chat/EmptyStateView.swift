import SwiftUI
import ClaudeCodeCore

/// Shown when there are no messages in the active session.
struct EmptyStateView: View {
    let connectionState: ConnectionState

    var body: some View {
        VStack(spacing: 16) {
            Spacer()

            if connectionState == .disconnected || connectionState == .error {
                Image(systemName: "wifi.slash")
                    .font(.system(size: 48))
                    .foregroundColor(TerminalColors.onSurface.opacity(0.3))

                Text("Not Connected")
                    .font(.system(size: 18, weight: .semibold))
                    .foregroundColor(TerminalColors.onSurface.opacity(0.6))

                VStack(spacing: 4) {
                    Text("Make sure the bridge server is running:")
                        .foregroundColor(TerminalColors.onSurface.opacity(0.4))
                    Text("python server.py")
                        .font(Typography.mono(size: 14))
                        .foregroundColor(TerminalColors.primary.opacity(0.6))
                }
                .font(.system(size: 14))
                .multilineTextAlignment(.center)
            } else {
                Text("> _")
                    .font(Typography.display())
                    .foregroundColor(TerminalColors.primary)

                Text("Ask Claude anything")
                    .font(.system(size: 16))
                    .foregroundColor(TerminalColors.onSurface.opacity(0.6))
            }

            Spacer()
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(TerminalColors.background)
    }
}
