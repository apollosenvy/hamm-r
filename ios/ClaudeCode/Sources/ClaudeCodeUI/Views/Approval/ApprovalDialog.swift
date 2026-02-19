import SwiftUI
import ClaudeCodeCore

private let approvalTimeoutSeconds = 55

/// Modal dialog for tool approval requests with countdown timer.
struct ApprovalDialog: View {
    let request: ApprovalRequest
    let onApprove: (Bool) -> Void
    let onDeny: () -> Void

    @State private var remainingSeconds = approvalTimeoutSeconds
    @State private var alwaysApprove = false

    private let timer = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    private var iconName: String {
        switch request.tool.lowercased() {
        case "bash": return "terminal"
        case "edit": return "pencil"
        case "write": return "doc.text"
        case "read": return "folder"
        case "grep", "glob": return "magnifyingglass"
        default: return "chevron.left.forwardslash.chevron.right"
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            // Header
            HStack(spacing: 12) {
                Image(systemName: "exclamationmark.triangle.fill")
                    .font(.system(size: 24))
                    .foregroundColor(TerminalColors.warning)

                Text("Tool Approval Required")
                    .font(.system(size: 18, weight: .bold))
                    .foregroundColor(TerminalColors.onSurface)
            }
            .padding(.top, 8)

            Divider()
                .background(TerminalColors.surfaceVariant)

            // Tool name
            HStack(spacing: 8) {
                Image(systemName: iconName)
                    .font(.system(size: 16))
                    .foregroundColor(TerminalColors.secondary)

                Text(request.tool)
                    .font(Typography.mono(size: 16, weight: .semibold))
                    .foregroundColor(TerminalColors.secondary)
            }

            // Description
            Text(request.description)
                .font(.system(size: 14))
                .foregroundColor(TerminalColors.onSurface)
                .fixedSize(horizontal: false, vertical: true)

            // Input details
            if let input = request.input, !input.isEmpty {
                VStack(alignment: .leading, spacing: 2) {
                    ForEach(Array(input), id: \.key) { key, value in
                        HStack(alignment: .top, spacing: 0) {
                            Text("\(key): ")
                                .font(Typography.mono(size: 12))
                                .foregroundColor(TerminalColors.secondary)
                            Text(value)
                                .font(Typography.mono(size: 12))
                                .foregroundColor(TerminalColors.primary)
                                .lineLimit(3)
                        }
                    }
                }
                .padding(12)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(TerminalColors.codeBackground)
                .clipShape(RoundedRectangle(cornerRadius: 8))
            }

            // Always allow toggle
            Toggle(isOn: $alwaysApprove) {
                Text("Always allow this tool for this session")
                    .font(.system(size: 14))
                    .foregroundColor(TerminalColors.onSurface)
            }
            .toggleStyle(SwitchToggleStyle(tint: TerminalColors.primary))
            .padding(.vertical, 4)

            // Timeout indicator
            Text("Auto-deny in \(remainingSeconds)s")
                .font(.system(size: 12))
                .foregroundColor(
                    remainingSeconds <= 10
                        ? TerminalColors.error
                        : TerminalColors.onSurface.opacity(0.6)
                )

            // Action buttons
            HStack(spacing: 16) {
                Button {
                    HapticManager.warning()
                    onDeny()
                } label: {
                    HStack(spacing: 8) {
                        Image(systemName: "xmark")
                            .font(.system(size: 14, weight: .bold))
                        Text("Deny")
                            .fontWeight(.bold)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 12)
                    .foregroundColor(TerminalColors.error)
                    .background(TerminalColors.surfaceVariant)
                    .clipShape(RoundedRectangle(cornerRadius: 10))
                    .overlay(
                        RoundedRectangle(cornerRadius: 10)
                            .stroke(TerminalColors.error.opacity(0.5), lineWidth: 1)
                    )
                }

                Button {
                    HapticManager.heavy()
                    onApprove(alwaysApprove)
                } label: {
                    HStack(spacing: 8) {
                        Image(systemName: "checkmark.circle.fill")
                            .font(.system(size: 14, weight: .bold))
                        Text("Approve")
                            .fontWeight(.bold)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 12)
                    .foregroundColor(TerminalColors.onPrimary)
                    .background(TerminalColors.primary)
                    .clipShape(RoundedRectangle(cornerRadius: 10))
                }
            }
        }
        .padding(20)
        .background(TerminalColors.surface)
        .onReceive(timer) { _ in
            if remainingSeconds > 0 {
                remainingSeconds -= 1
            } else {
                onDeny()
            }
        }
    }
}
