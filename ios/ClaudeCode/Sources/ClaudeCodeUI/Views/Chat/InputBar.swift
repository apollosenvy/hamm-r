import SwiftUI
import ClaudeCodeCore

/// Message input bar with text field, send/cancel toggle, and attachment support.
struct InputBar: View {
    let isLoading: Bool
    let pendingAttachments: [Attachment]
    let onSend: (String) -> Void
    let onCancel: () -> Void
    let onRemoveAttachment: (Attachment) -> Void

    @State private var text = ""
    @FocusState private var isFocused: Bool

    private var canSend: Bool {
        !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || !pendingAttachments.isEmpty
    }

    var body: some View {
        VStack(spacing: 0) {
            // Pending attachments row
            if !pendingAttachments.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(pendingAttachments) { attachment in
                            AttachmentChip(
                                attachment: attachment,
                                removable: true,
                                onRemove: { onRemoveAttachment(attachment) }
                            )
                        }
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                }
            }

            HStack(alignment: .bottom, spacing: 8) {
                // Text field
                TextField("Message Claude...", text: $text, axis: .vertical)
                    .lineLimit(1...5)
                    .textFieldStyle(.plain)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 10)
                    .background(TerminalColors.surfaceVariant)
                    .clipShape(RoundedRectangle(cornerRadius: 24))
                    .foregroundColor(TerminalColors.onSurface)
                    .tint(TerminalColors.primary)
                    .focused($isFocused)
                    .disabled(isLoading)
                    .onSubmit {
                        if canSend && !isLoading {
                            sendMessage()
                        }
                    }

                // Send / Cancel button
                if isLoading {
                    Button {
                        HapticManager.medium()
                        onCancel()
                    } label: {
                        Image(systemName: "stop.fill")
                            .font(.system(size: 16, weight: .semibold))
                            .foregroundColor(.white)
                            .frame(width: 44, height: 44)
                            .background(TerminalColors.error)
                            .clipShape(Circle())
                    }
                } else {
                    Button {
                        if canSend {
                            sendMessage()
                        }
                    } label: {
                        Image(systemName: "arrow.up")
                            .font(.system(size: 16, weight: .semibold))
                            .foregroundColor(canSend ? TerminalColors.onPrimary : TerminalColors.onSurface.opacity(0.3))
                            .frame(width: 44, height: 44)
                            .background(canSend ? TerminalColors.primary : TerminalColors.surfaceVariant)
                            .clipShape(Circle())
                    }
                    .disabled(!canSend)
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
        }
        .background(TerminalColors.surface)
    }

    private func sendMessage() {
        HapticManager.medium()
        onSend(text)
        text = ""
    }
}
