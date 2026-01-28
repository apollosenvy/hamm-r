import SwiftUI
import Markdown

/// Renders message content with basic markdown support (code blocks, inline code, plain text).
struct MessageContent: View {
    let content: String

    var body: some View {
        let parts = parseContent(content)
        VStack(alignment: .leading, spacing: 4) {
            ForEach(Array(parts.enumerated()), id: \.offset) { _, part in
                switch part {
                case .text(let text):
                    Text(text)
                        .font(.system(size: 14))
                        .foregroundColor(TerminalColors.onSurface)
                        .lineSpacing(4)
                case .code(let code):
                    CodeBlockView(code: code)
                case .inlineCode(let code):
                    Text(code)
                        .font(Typography.mono(size: 13))
                        .foregroundColor(TerminalColors.primary)
                        .padding(.horizontal, 4)
                        .padding(.vertical, 1)
                        .background(TerminalColors.codeBackground)
                        .clipShape(RoundedRectangle(cornerRadius: 4))
                }
            }
        }
    }
}

// MARK: - Content Parsing

private enum ContentPart {
    case text(String)
    case code(String)
    case inlineCode(String)
}

private func parseContent(_ content: String) -> [ContentPart] {
    guard content.contains("`") else {
        return [.text(content)]
    }

    var parts: [ContentPart] = []
    var remaining = content[content.startIndex...]

    // Pattern: ```...``` for code blocks, `...` for inline code
    while !remaining.isEmpty {
        // Look for code block
        if let blockStart = remaining.range(of: "```") {
            // Text before the code block
            let before = remaining[remaining.startIndex..<blockStart.lowerBound]
            if !before.isEmpty {
                parts.append(.text(String(before)))
            }

            let afterFence = remaining[blockStart.upperBound...]

            // Skip optional language identifier on the same line
            var codeStart = afterFence.startIndex
            if let newline = afterFence.firstIndex(of: "\n") {
                codeStart = afterFence.index(after: newline)
            }

            // Find closing ```
            let searchRange = afterFence[codeStart...]
            if let blockEnd = searchRange.range(of: "```") {
                let code = String(afterFence[codeStart..<blockEnd.lowerBound])
                parts.append(.code(code))
                remaining = afterFence[blockEnd.upperBound...]
            } else {
                // No closing fence, treat rest as code
                let code = String(afterFence[codeStart...])
                parts.append(.code(code))
                break
            }
        } else if let inlineStart = remaining.range(of: "`") {
            // Text before inline code
            let before = remaining[remaining.startIndex..<inlineStart.lowerBound]
            if !before.isEmpty {
                parts.append(.text(String(before)))
            }

            let afterTick = remaining[inlineStart.upperBound...]
            if let inlineEnd = afterTick.range(of: "`") {
                let code = String(afterTick[afterTick.startIndex..<inlineEnd.lowerBound])
                parts.append(.inlineCode(code))
                remaining = afterTick[inlineEnd.upperBound...]
            } else {
                // No closing tick, treat as text
                parts.append(.text(String(remaining[inlineStart.lowerBound...])))
                break
            }
        } else {
            // No more code markers
            parts.append(.text(String(remaining)))
            break
        }
    }

    return parts.isEmpty ? [.text(content)] : parts
}
