import SwiftUI
import ClaudeCodeCore

/// Shows currently running tools/tasks at the bottom of the chat.
struct ActiveTasksIndicator: View {
    let tasks: [ActiveTask]

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            ForEach(tasks) { task in
                HStack(spacing: 10) {
                    ProgressView()
                        .scaleEffect(0.6)
                        .tint(TerminalColors.primary)

                    VStack(alignment: .leading, spacing: 1) {
                        Text(task.tool)
                            .font(Typography.mono(size: 13, weight: .semibold))
                            .foregroundColor(TerminalColors.primary)

                        if !task.description.isEmpty {
                            Text(task.description)
                                .font(Typography.mono(size: 11))
                                .foregroundColor(TerminalColors.onSurface.opacity(0.7))
                                .lineLimit(1)
                                .truncationMode(.tail)
                        }
                    }

                    Spacer()
                }
                .padding(.vertical, 4)
            }
        }
        .padding(12)
        .background(TerminalColors.surfaceVariant)
        .clipShape(RoundedRectangle(cornerRadius: 8))
        .padding(.horizontal, 16)
        .padding(.vertical, 8)
    }
}
