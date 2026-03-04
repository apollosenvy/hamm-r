package com.hammr.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.hammr.app.model.InputQuestion
import com.hammr.app.model.ServerMessage
import com.hammr.app.ui.theme.TerminalColors

@Composable
fun InputRequestDialog(
    inputRequest: ServerMessage.InputRequest,
    onRespond: (Map<String, String>) -> Unit,
    onDismiss: () -> Unit
) {
    // Track selections per question
    val selections = remember { mutableStateMapOf<String, MutableSet<String>>() }
    var customInputs by remember { mutableStateOf(mapOf<String, String>()) }
    var showCustomFor by remember { mutableStateOf(setOf<String>()) }

    AlertDialog(
        onDismissRequest = { },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        ),
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .padding(vertical = 24.dp),
        containerColor = TerminalColors.SurfaceVariant,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.HelpOutline,
                    contentDescription = null,
                    tint = TerminalColors.Primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Question",
                    color = TerminalColors.OnSurface,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                inputRequest.questions.forEachIndexed { qIndex, question ->
                    if (qIndex > 0) {
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    QuestionBlock(
                        question = question,
                        selectedOptions = selections.getOrPut(question.question) { mutableSetOf() },
                        onOptionToggle = { option ->
                            val current = selections.getOrPut(question.question) { mutableSetOf() }
                            if (question.multiSelect) {
                                if (current.contains(option)) {
                                    current.remove(option)
                                } else {
                                    current.add(option)
                                }
                            } else {
                                current.clear()
                                current.add(option)
                            }
                            // Clear custom input when a regular option is selected
                            if (option != "__custom__") {
                                showCustomFor = showCustomFor - question.question
                                customInputs = customInputs - question.question
                            }
                        },
                        showCustomInput = showCustomFor.contains(question.question),
                        customInputText = customInputs[question.question] ?: "",
                        onShowCustom = {
                            showCustomFor = showCustomFor + question.question
                            val current = selections.getOrPut(question.question) { mutableSetOf() }
                            current.clear()
                            current.add("__custom__")
                        },
                        onCustomTextChange = { text ->
                            customInputs = customInputs + (question.question to text)
                        }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val answers = mutableMapOf<String, String>()
                    for (question in inputRequest.questions) {
                        val selected = selections[question.question] ?: emptySet()
                        val answer = if (selected.contains("__custom__")) {
                            customInputs[question.question] ?: ""
                        } else {
                            selected.joinToString(", ")
                        }
                        if (answer.isNotBlank()) {
                            answers[question.question] = answer
                        }
                    }
                    onRespond(answers)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = TerminalColors.Primary
                ),
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Send,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Submit",
                    color = TerminalColors.OnPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = TerminalColors.OnSurfaceDim
                ),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "Skip",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        }
    )
}

@Composable
private fun QuestionBlock(
    question: InputQuestion,
    selectedOptions: Set<String>,
    onOptionToggle: (String) -> Unit,
    showCustomInput: Boolean,
    customInputText: String,
    onShowCustom: () -> Unit,
    onCustomTextChange: (String) -> Unit
) {
    Column {
        // Header chip
        question.header?.let { header ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(TerminalColors.Primary.copy(alpha = 0.1f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = header,
                    color = TerminalColors.PrimaryGlow,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Question text
        Text(
            text = question.question,
            color = TerminalColors.OnSurface,
            fontSize = 14.sp,
            lineHeight = 20.sp
        )

        Spacer(modifier = Modifier.height(10.dp))

        if (question.multiSelect) {
            Text(
                text = "Select all that apply",
                color = TerminalColors.OnSurfaceDim.copy(alpha = 0.5f),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(6.dp))
        }

        // Options
        question.options.forEach { option ->
            val isSelected = selectedOptions.contains(option.label)

            if (question.multiSelect) {
                MultiSelectOption(
                    label = option.label,
                    description = option.description,
                    isSelected = isSelected,
                    onToggle = { onOptionToggle(option.label) }
                )
            } else {
                SingleSelectOption(
                    label = option.label,
                    description = option.description,
                    isSelected = isSelected,
                    onSelect = { onOptionToggle(option.label) }
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
        }

        // "Other" option
        Spacer(modifier = Modifier.height(4.dp))
        if (!showCustomInput) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .border(
                        width = 1.dp,
                        color = TerminalColors.Divider,
                        shape = RoundedCornerShape(6.dp)
                    )
                    .clickable { onShowCustom() }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Other...",
                    color = TerminalColors.OnSurfaceDim,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        } else {
            OutlinedTextField(
                value = customInputText,
                onValueChange = onCustomTextChange,
                modifier = Modifier.fillMaxWidth(),
                label = {
                    Text(
                        text = "Your answer",
                        color = TerminalColors.OnSurfaceDim
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = TerminalColors.OnSurface,
                    unfocusedTextColor = TerminalColors.OnSurface,
                    focusedBorderColor = TerminalColors.Primary,
                    unfocusedBorderColor = TerminalColors.Divider,
                    cursorColor = TerminalColors.Primary,
                    focusedLabelColor = TerminalColors.Primary,
                    unfocusedLabelColor = TerminalColors.OnSurfaceDim
                ),
                singleLine = true
            )
        }
    }
}

@Composable
private fun SingleSelectOption(
    label: String,
    description: String?,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .border(
                width = 1.dp,
                color = if (isSelected) TerminalColors.Primary else TerminalColors.Divider,
                shape = RoundedCornerShape(6.dp)
            )
            .background(
                if (isSelected) TerminalColors.Primary.copy(alpha = 0.08f)
                else TerminalColors.CodeBackground
            )
            .clickable { onSelect() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Radio-style indicator
        Box(
            modifier = Modifier
                .size(18.dp)
                .border(
                    width = 2.dp,
                    color = if (isSelected) TerminalColors.Primary else TerminalColors.OnSurfaceDim,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(TerminalColors.Primary, CircleShape)
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = if (isSelected) TerminalColors.OnSurface else TerminalColors.OnSurface,
                fontSize = 14.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
            )
            description?.let {
                Text(
                    text = it,
                    color = TerminalColors.OnSurfaceDim,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

@Composable
private fun MultiSelectOption(
    label: String,
    description: String?,
    isSelected: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .border(
                width = 1.dp,
                color = if (isSelected) TerminalColors.Primary else TerminalColors.Divider,
                shape = RoundedCornerShape(6.dp)
            )
            .background(
                if (isSelected) TerminalColors.Primary.copy(alpha = 0.08f)
                else TerminalColors.CodeBackground
            )
            .clickable { onToggle() }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = isSelected,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(
                checkedColor = TerminalColors.Primary,
                uncheckedColor = TerminalColors.OnSurfaceDim,
                checkmarkColor = TerminalColors.OnPrimary
            )
        )
        Spacer(modifier = Modifier.width(4.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = TerminalColors.OnSurface,
                fontSize = 14.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
            )
            description?.let {
                Text(
                    text = it,
                    color = TerminalColors.OnSurfaceDim,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
        }
    }
}
