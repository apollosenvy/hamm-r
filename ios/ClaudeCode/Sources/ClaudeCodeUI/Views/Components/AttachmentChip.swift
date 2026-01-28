import SwiftUI
import ClaudeCodeCore

/// A compact chip showing an attached file with optional remove button.
struct AttachmentChip: View {
    let attachment: Attachment
    var removable: Bool = false
    var onRemove: (() -> Void)? = nil

    private var isImage: Bool {
        attachment.mimeType.hasPrefix("image/")
    }

    var body: some View {
        HStack(spacing: 4) {
            Image(systemName: isImage ? "photo" : "doc")
                .font(.system(size: 12))
                .foregroundColor(TerminalColors.secondary)

            Text(attachment.filename)
                .font(.system(size: 12))
                .foregroundColor(TerminalColors.onSurface)
                .lineLimit(1)
                .truncationMode(.middle)
                .frame(maxWidth: 100)

            if removable {
                Button {
                    onRemove?()
                } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 8, weight: .bold))
                        .foregroundColor(TerminalColors.onSurface.opacity(0.7))
                        .frame(width: 20, height: 20)
                        .background(TerminalColors.onSurface.opacity(0.1))
                        .clipShape(Circle())
                }
                .buttonStyle(.plain)
            }
        }
        .padding(.leading, 8)
        .padding(.trailing, removable ? 4 : 8)
        .padding(.vertical, 4)
        .background(TerminalColors.surfaceVariant)
        .clipShape(RoundedRectangle(cornerRadius: 16))
    }
}
