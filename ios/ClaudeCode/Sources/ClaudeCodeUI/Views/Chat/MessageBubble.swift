import SwiftUI
import ClaudeCodeCore

/// A single message bubble, aligned by role.
struct MessageBubble: View {
    let message: ChatMessage

    private var isUser: Bool { message.role == .user }
    private var isTool: Bool { message.role == .toolUse }
    private var isSystem: Bool { message.role == .system }

    private var bubbleColor: Color {
        switch message.role {
        case .user: return TerminalColors.userBubble
        case .toolUse: return TerminalColors.toolBubble
        case .system: return TerminalColors.error.opacity(0.2)
        case .assistant: return TerminalColors.assistantBubble
        }
    }

    private var alignment: Alignment {
        isUser ? .trailing : .leading
    }

    var body: some View {
        HStack {
            if isUser { Spacer(minLength: 60) }

            VStack(alignment: .leading, spacing: 8) {
                // Tool header
                if isTool, let tool = message.tool {
                    ToolHeader(tool: tool)
                }

                // Attachment badges for user messages
                if isUser && !message.attachments.isEmpty {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(message.attachments) { attachment in
                                AttachmentChip(attachment: attachment, removable: false)
                            }
                        }
                    }
                }

                // Message content
                if isSystem {
                    Text(message.content)
                        .font(Typography.mono(size: 14))
                        .foregroundColor(TerminalColors.error)
                } else if !message.content.isEmpty {
                    MessageContent(content: message.content)
                }

                // Tool input
                if isTool, let input = message.toolInput {
                    ToolInputDisplay(input: input)
                }
            }
            .padding(12)
            .background(bubbleColor)
            .clipShape(RoundedRectangle(
                cornerRadii: .init(
                    topLeading: 16,
                    bottomLeading: isUser ? 16 : 4,
                    bottomTrailing: isUser ? 4 : 16,
                    topTrailing: 16
                )
            ))
            .frame(maxWidth: 320, alignment: alignment)

            if !isUser { Spacer(minLength: 60) }
        }
        .padding(.horizontal, 12)
    }
}

// MARK: - Tool Header

private struct ToolHeader: View {
    let tool: String

    private var iconName: String {
        switch tool.lowercased() {
        case "bash": return "terminal"
        case "edit": return "pencil"
        case "write": return "doc.text"
        case "read": return "folder"
        case "grep", "glob": return "magnifyingglass"
        default: return "chevron.left.forwardslash.chevron.right"
        }
    }

    var body: some View {
        HStack(spacing: 8) {
            Image(systemName: iconName)
                .font(.system(size: 14))
                .foregroundColor(TerminalColors.secondary)
            Text(tool)
                .font(Typography.mono(size: 12, weight: .bold))
                .foregroundColor(TerminalColors.secondary)
        }
    }
}

// MARK: - Tool Input Display

private struct ToolInputDisplay: View {
    let input: [String: String]

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            ForEach(Array(input.prefix(3)), id: \.key) { key, value in
                HStack(alignment: .top, spacing: 0) {
                    Text("\(key): ")
                        .font(Typography.mono(size: 11))
                        .foregroundColor(TerminalColors.secondary)
                    Text(value.prefix(100) + (value.count > 100 ? "..." : ""))
                        .font(Typography.mono(size: 11))
                        .foregroundColor(TerminalColors.onSurface.opacity(0.7))
                        .lineLimit(2)
                }
            }
        }
        .padding(8)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(TerminalColors.codeBackground)
        .clipShape(RoundedRectangle(cornerRadius: 8))
    }
}
