import SwiftUI
import ClaudeCodeCore

/// Dialog for AskUserQuestion tool -- presents multiple-choice questions to the user.
struct InputRequestDialog: View {
    let request: ServerMessage.InputRequestMsg
    let onRespond: ([String: String]) -> Void
    let onDismiss: () -> Void

    @State private var selections: [String: Set<String>] = [:]
    @State private var customInputs: [String: String] = [:]
    @State private var showCustomFor: Set<String> = []

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            // Header
            HStack(spacing: 12) {
                Image(systemName: "questionmark.circle.fill")
                    .font(.system(size: 24))
                    .foregroundColor(TerminalColors.primary)

                Text("Question")
                    .font(.system(size: 18, weight: .bold))
                    .foregroundColor(TerminalColors.onSurface)
            }
            .padding(.top, 8)

            Divider()
                .background(TerminalColors.surfaceVariant)

            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    ForEach(Array(request.questions.enumerated()), id: \.offset) { _, question in
                        QuestionBlock(
                            question: question,
                            selectedOptions: selections[question.question] ?? [],
                            onOptionToggle: { option in
                                var current = selections[question.question] ?? []
                                if question.multiSelect == true {
                                    if current.contains(option) {
                                        current.remove(option)
                                    } else {
                                        current.insert(option)
                                    }
                                } else {
                                    current = [option]
                                }
                                if option != "__custom__" {
                                    showCustomFor.remove(question.question)
                                    customInputs.removeValue(forKey: question.question)
                                }
                                selections[question.question] = current
                            },
                            showCustomInput: showCustomFor.contains(question.question),
                            customInputText: Binding(
                                get: { customInputs[question.question] ?? "" },
                                set: { customInputs[question.question] = $0 }
                            ),
                            onShowCustom: {
                                showCustomFor.insert(question.question)
                                selections[question.question] = ["__custom__"]
                            }
                        )
                    }
                }
            }

            // Action buttons
            HStack(spacing: 16) {
                Button {
                    onDismiss()
                } label: {
                    HStack(spacing: 8) {
                        Text("Skip")
                            .fontWeight(.bold)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 12)
                    .foregroundColor(TerminalColors.onSurface.opacity(0.6))
                    .background(TerminalColors.surfaceVariant)
                    .clipShape(RoundedRectangle(cornerRadius: 10))
                    .overlay(
                        RoundedRectangle(cornerRadius: 10)
                            .stroke(TerminalColors.surfaceVariant, lineWidth: 1)
                    )
                }

                Button {
                    HapticManager.medium()
                    var answers: [String: String] = [:]
                    for question in request.questions {
                        let selected = selections[question.question] ?? []
                        let answer: String
                        if selected.contains("__custom__") {
                            answer = customInputs[question.question] ?? ""
                        } else {
                            answer = selected.joined(separator: ", ")
                        }
                        if !answer.isEmpty {
                            answers[question.question] = answer
                        }
                    }
                    onRespond(answers)
                } label: {
                    HStack(spacing: 8) {
                        Image(systemName: "paperplane.fill")
                            .font(.system(size: 14, weight: .bold))
                        Text("Submit")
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
    }
}

// MARK: - Question Block

private struct QuestionBlock: View {
    let question: ServerMessage.InputQuestion
    let selectedOptions: Set<String>
    let onOptionToggle: (String) -> Void
    let showCustomInput: Bool
    let customInputText: Binding<String>
    let onShowCustom: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            // Header chip
            if let header = question.header {
                Text(header)
                    .font(Typography.mono(size: 11, weight: .bold))
                    .foregroundColor(TerminalColors.primary)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .background(TerminalColors.primary.opacity(0.1))
                    .clipShape(RoundedRectangle(cornerRadius: 4))
            }

            // Question text
            Text(question.question)
                .font(.system(size: 14))
                .foregroundColor(TerminalColors.onSurface)
                .fixedSize(horizontal: false, vertical: true)

            if question.multiSelect == true {
                Text("Select all that apply")
                    .font(Typography.mono(size: 11))
                    .foregroundColor(TerminalColors.onSurface.opacity(0.4))
            }

            // Options
            ForEach(question.options, id: \.label) { option in
                let isSelected = selectedOptions.contains(option.label)

                if question.multiSelect == true {
                    MultiSelectOptionView(
                        label: option.label,
                        description: option.description,
                        isSelected: isSelected,
                        onToggle: { onOptionToggle(option.label) }
                    )
                } else {
                    SingleSelectOptionView(
                        label: option.label,
                        description: option.description,
                        isSelected: isSelected,
                        onSelect: { onOptionToggle(option.label) }
                    )
                }
            }

            // "Other" option
            if !showCustomInput {
                Button {
                    onShowCustom()
                } label: {
                    HStack {
                        Text("Other...")
                            .font(Typography.mono(size: 13))
                            .foregroundColor(TerminalColors.onSurface.opacity(0.5))
                        Spacer()
                    }
                    .padding(12)
                    .background(TerminalColors.codeBackground)
                    .clipShape(RoundedRectangle(cornerRadius: 6))
                    .overlay(
                        RoundedRectangle(cornerRadius: 6)
                            .stroke(TerminalColors.surfaceVariant, lineWidth: 1)
                    )
                }
            } else {
                TextField("Your answer", text: customInputText)
                    .textFieldStyle(.plain)
                    .font(.system(size: 14))
                    .foregroundColor(TerminalColors.onSurface)
                    .padding(12)
                    .background(TerminalColors.codeBackground)
                    .clipShape(RoundedRectangle(cornerRadius: 6))
                    .overlay(
                        RoundedRectangle(cornerRadius: 6)
                            .stroke(TerminalColors.primary, lineWidth: 1)
                    )
            }
        }
    }
}

// MARK: - Single Select Option

private struct SingleSelectOptionView: View {
    let label: String
    let description: String?
    let isSelected: Bool
    let onSelect: () -> Void

    var body: some View {
        Button(action: onSelect) {
            HStack(spacing: 10) {
                // Radio indicator
                Circle()
                    .strokeBorder(
                        isSelected ? TerminalColors.primary : TerminalColors.onSurface.opacity(0.3),
                        lineWidth: 2
                    )
                    .background(
                        Circle()
                            .fill(isSelected ? TerminalColors.primary : Color.clear)
                            .padding(4)
                    )
                    .frame(width: 18, height: 18)

                VStack(alignment: .leading, spacing: 2) {
                    Text(label)
                        .font(.system(size: 14, weight: isSelected ? .semibold : .regular))
                        .foregroundColor(TerminalColors.onSurface)

                    if let desc = description {
                        Text(desc)
                            .font(.system(size: 12))
                            .foregroundColor(TerminalColors.onSurface.opacity(0.5))
                    }
                }

                Spacer()
            }
            .padding(12)
            .background(
                isSelected
                    ? TerminalColors.primary.opacity(0.08)
                    : TerminalColors.codeBackground
            )
            .clipShape(RoundedRectangle(cornerRadius: 6))
            .overlay(
                RoundedRectangle(cornerRadius: 6)
                    .stroke(
                        isSelected ? TerminalColors.primary : TerminalColors.surfaceVariant,
                        lineWidth: 1
                    )
            )
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Multi Select Option

private struct MultiSelectOptionView: View {
    let label: String
    let description: String?
    let isSelected: Bool
    let onToggle: () -> Void

    var body: some View {
        Button(action: onToggle) {
            HStack(spacing: 10) {
                // Checkbox indicator
                RoundedRectangle(cornerRadius: 4)
                    .strokeBorder(
                        isSelected ? TerminalColors.primary : TerminalColors.onSurface.opacity(0.3),
                        lineWidth: 2
                    )
                    .background(
                        RoundedRectangle(cornerRadius: 4)
                            .fill(isSelected ? TerminalColors.primary : Color.clear)
                    )
                    .overlay(
                        Group {
                            if isSelected {
                                Image(systemName: "checkmark")
                                    .font(.system(size: 10, weight: .bold))
                                    .foregroundColor(TerminalColors.onPrimary)
                            }
                        }
                    )
                    .frame(width: 18, height: 18)

                VStack(alignment: .leading, spacing: 2) {
                    Text(label)
                        .font(.system(size: 14, weight: isSelected ? .semibold : .regular))
                        .foregroundColor(TerminalColors.onSurface)

                    if let desc = description {
                        Text(desc)
                            .font(.system(size: 12))
                            .foregroundColor(TerminalColors.onSurface.opacity(0.5))
                    }
                }

                Spacer()
            }
            .padding(12)
            .background(
                isSelected
                    ? TerminalColors.primary.opacity(0.08)
                    : TerminalColors.codeBackground
            )
            .clipShape(RoundedRectangle(cornerRadius: 6))
            .overlay(
                RoundedRectangle(cornerRadius: 6)
                    .stroke(
                        isSelected ? TerminalColors.primary : TerminalColors.surfaceVariant,
                        lineWidth: 1
                    )
            )
        }
        .buttonStyle(.plain)
    }
}
