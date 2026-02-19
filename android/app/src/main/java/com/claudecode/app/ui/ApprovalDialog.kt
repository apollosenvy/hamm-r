package com.claudecode.app.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.claudecode.app.R
import com.claudecode.app.model.ApprovalRequest
import com.claudecode.app.ui.theme.TerminalColors
import kotlinx.coroutines.delay

private const val APPROVAL_TIMEOUT_SECONDS = 55

@Composable
fun ApprovalDialog(
    request: ApprovalRequest,
    onApprove: (Boolean) -> Unit,
    onDeny: () -> Unit
) {
    var remainingSeconds by remember { mutableIntStateOf(APPROVAL_TIMEOUT_SECONDS) }
    var alwaysApprove by remember { mutableStateOf(false) }

    // Countdown timer
    LaunchedEffect(request.requestId) {
        while (remainingSeconds > 0) {
            delay(1000)
            remainingSeconds--
        }
        // Auto-deny on timeout
        onDeny()
    }

    AlertDialog(
        onDismissRequest = { /* Don't dismiss on outside click */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        ),
        containerColor = TerminalColors.Surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = TerminalColors.Warning,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.approval_title),
                    color = TerminalColors.OnSurface,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column {
                // Tool name with icon
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 12.dp)
                ) {
                    Icon(
                        imageVector = getToolIcon(request.tool),
                        contentDescription = request.tool,
                        tint = TerminalColors.Secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = request.tool,
                        color = TerminalColors.Secondary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                // Description
                Text(
                    text = request.description,
                    color = TerminalColors.OnSurface,
                    fontSize = 14.sp
                )

                // Input details (if any)
                request.input?.let { input ->
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(TerminalColors.CodeBackground)
                            .padding(12.dp)
                    ) {
                        Column {
                            input.entries.forEach { (key, value) ->
                                Row {
                                    Text(
                                        text = "$key: ",
                                        color = TerminalColors.Secondary,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = value,
                                        color = TerminalColors.Primary,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Always allow checkbox
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { alwaysApprove = !alwaysApprove }
                        .padding(vertical = 4.dp)
                ) {
                    Checkbox(
                        checked = alwaysApprove,
                        onCheckedChange = { alwaysApprove = it },
                        colors = CheckboxDefaults.colors(
                            checkedColor = TerminalColors.Primary,
                            uncheckedColor = TerminalColors.OnSurface.copy(alpha = 0.6f),
                            checkmarkColor = TerminalColors.Surface
                        )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.approval_always_allow),
                        color = TerminalColors.OnSurface,
                        fontSize = 14.sp
                    )
                }

                // Timeout indicator
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.approval_auto_deny, remainingSeconds),
                    color = if (remainingSeconds <= 10) TerminalColors.Error else TerminalColors.OnSurface.copy(alpha = 0.6f),
                    fontSize = 12.sp
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onApprove(alwaysApprove) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = TerminalColors.Primary
                )
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.approval_approve),
                    color = TerminalColors.OnPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDeny,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = TerminalColors.Error
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.approval_deny),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    )
}

private fun getToolIcon(tool: String): ImageVector {
    return when (tool.lowercase()) {
        "bash" -> Icons.Default.Terminal
        "edit" -> Icons.Default.Edit
        "write" -> Icons.Default.Description
        "read" -> Icons.Default.Folder
        "grep", "glob" -> Icons.Default.Search
        else -> Icons.Default.Code
    }
}
