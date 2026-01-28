import SwiftUI

/// Renders a code block with monospace font, dark background, and horizontal scroll.
struct CodeBlockView: View {
    let code: String

    var body: some View {
        ScrollView(.horizontal, showsIndicators: true) {
            Text(code.trimmingCharacters(in: .whitespacesAndNewlines))
                .font(Typography.mono(size: 12))
                .foregroundColor(TerminalColors.primary)
                .lineSpacing(2)
                .textSelection(.enabled)
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(TerminalColors.codeBackground)
        .clipShape(RoundedRectangle(cornerRadius: 8))
    }
}
