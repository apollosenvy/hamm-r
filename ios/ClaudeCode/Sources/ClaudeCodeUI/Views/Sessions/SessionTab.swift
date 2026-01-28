import SwiftUI
import ClaudeCodeCore

/// A single session tab pill.
struct SessionTab: View {
    let session: Session
    let isActive: Bool
    let onSelect: () -> Void
    let onClose: () -> Void

    var body: some View {
        Button {
            HapticManager.light()
            onSelect()
        } label: {
            HStack(spacing: 4) {
                // Loading dot
                if session.isLoading {
                    Circle()
                        .fill(TerminalColors.warning)
                        .frame(width: 8, height: 8)
                }

                Text(session.title)
                    .font(Typography.mono(size: 12))
                    .foregroundColor(isActive ? TerminalColors.primary : TerminalColors.onSurface)
                    .lineLimit(1)
                    .truncationMode(.tail)

                // Close button
                Button {
                    HapticManager.light()
                    onClose()
                } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 8, weight: .bold))
                        .foregroundColor(
                            isActive
                                ? TerminalColors.primary
                                : TerminalColors.onSurface.opacity(0.5)
                        )
                        .frame(width: 20, height: 20)
                        .background(
                            isActive
                                ? TerminalColors.primary.opacity(0.1)
                                : TerminalColors.onSurface.opacity(0.05)
                        )
                        .clipShape(Circle())
                }
                .buttonStyle(.plain)
            }
            .padding(.leading, 12)
            .padding(.trailing, 4)
            .padding(.vertical, 6)
            .frame(minWidth: 80, maxWidth: 160)
            .background(
                isActive
                    ? TerminalColors.primary.opacity(0.2)
                    : TerminalColors.surfaceVariant
            )
            .clipShape(RoundedRectangle(cornerRadius: 8))
            .overlay(
                isActive
                    ? RoundedRectangle(cornerRadius: 8)
                        .stroke(TerminalColors.primary, lineWidth: 1)
                    : nil
            )
        }
        .buttonStyle(.plain)
    }
}
