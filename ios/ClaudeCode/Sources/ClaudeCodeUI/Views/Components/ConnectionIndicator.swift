import SwiftUI
import ClaudeCodeCore

/// Small connection status indicator with colored dot and label.
struct ConnectionIndicator: View {
    let state: ConnectionState

    private var color: Color {
        switch state {
        case .connected: return TerminalColors.primary
        case .connecting: return TerminalColors.warning
        case .disconnected: return TerminalColors.onSurface.opacity(0.3)
        case .error: return TerminalColors.error
        }
    }

    private var label: String {
        switch state {
        case .connected: return "Connected"
        case .connecting: return "Connecting..."
        case .disconnected: return "Disconnected"
        case .error: return "Error"
        }
    }

    var body: some View {
        HStack(spacing: 4) {
            Circle()
                .fill(color)
                .frame(width: 8, height: 8)

            Text(label)
                .font(Typography.mono(size: 12))
                .foregroundColor(color)
        }
    }
}
