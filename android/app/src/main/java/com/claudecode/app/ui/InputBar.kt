package com.claudecode.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.claudecode.app.R
import com.claudecode.app.model.Attachment
import com.claudecode.app.ui.theme.TerminalColors

@Composable
fun InputBar(
    isLoading: Boolean,
    pendingAttachments: List<Attachment> = emptyList(),
    onSend: (String) -> Unit,
    onCancel: () -> Unit,
    onAttachFile: () -> Unit,
    onRemoveAttachment: (Attachment) -> Unit,
    modifier: Modifier = Modifier
) {
    var text by remember { mutableStateOf("") }
    val canSend = text.isNotBlank() || pendingAttachments.isNotEmpty()

    // Pulsing stop button when loading
    val infiniteTransition = rememberInfiniteTransition(label = "loading_pulse")
    val stopPulse by infiniteTransition.animateFloat(
        initialValue = 0.7f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(800),
            repeatMode = RepeatMode.Reverse
        ),
        label = "stop_pulse"
    )

    val borderColor by animateColorAsState(
        targetValue = if (canSend && !isLoading) TerminalColors.Primary.copy(alpha = 0.5f) else Color.Transparent,
        animationSpec = tween(300),
        label = "border_glow"
    )

    // Top divider line
    val dividerColor = TerminalColors.Divider
    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                drawLine(
                    color = dividerColor,
                    start = Offset.Zero,
                    end = Offset(size.width, 0f),
                    strokeWidth = 1f
                )
            }
            .background(TerminalColors.Surface)
            .imePadding()
    ) {
        // Pending attachments
        if (pendingAttachments.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pendingAttachments.forEach { attachment ->
                    AttachmentChip(
                        attachment = attachment,
                        onRemove = { onRemoveAttachment(attachment) }
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            // Attach button
            IconButton(
                onClick = onAttachFile,
                enabled = !isLoading,
                modifier = Modifier.size(42.dp),
                colors = IconButtonDefaults.iconButtonColors(
                    contentColor = TerminalColors.OnSurfaceDim
                )
            ) {
                Icon(
                    imageVector = Icons.Default.AttachFile,
                    contentDescription = stringResource(R.string.chat_attach_file),
                    modifier = Modifier.size(22.dp)
                )
            }

            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp, max = 120.dp),
                placeholder = {
                    Text(
                        text = stringResource(R.string.chat_message_placeholder),
                        color = TerminalColors.OnSurfaceDim.copy(alpha = 0.5f),
                        fontSize = 14.sp
                    )
                },
                enabled = !isLoading,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = TerminalColors.OnSurface,
                    unfocusedTextColor = TerminalColors.OnSurface,
                    disabledTextColor = TerminalColors.OnSurface.copy(alpha = 0.4f),
                    focusedContainerColor = TerminalColors.SurfaceVariant,
                    unfocusedContainerColor = TerminalColors.SurfaceVariant,
                    disabledContainerColor = TerminalColors.SurfaceVariant.copy(alpha = 0.5f),
                    cursorColor = TerminalColors.Primary,
                    focusedBorderColor = borderColor,
                    unfocusedBorderColor = Color.Transparent,
                    disabledBorderColor = Color.Transparent
                ),
                shape = RoundedCornerShape(22.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Send
                ),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (canSend && !isLoading) {
                            onSend(text)
                            text = ""
                        }
                    }
                ),
                maxLines = 5
            )

            Spacer(modifier = Modifier.width(8.dp))

            if (isLoading) {
                // Pulsing stop button
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .size(42.dp)
                        .background(
                            TerminalColors.Error.copy(alpha = stopPulse),
                            CircleShape
                        ),
                    colors = IconButtonDefaults.iconButtonColors(
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = stringResource(R.string.chat_cancel),
                        modifier = Modifier.size(22.dp)
                    )
                }
            } else {
                // Send button with glow when active
                IconButton(
                    onClick = {
                        if (canSend) {
                            onSend(text)
                            text = ""
                        }
                    },
                    modifier = Modifier
                        .size(42.dp)
                        .then(
                            if (canSend) {
                                Modifier.background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            TerminalColors.PrimaryGlow,
                                            TerminalColors.Primary,
                                        )
                                    ),
                                    CircleShape
                                )
                            } else {
                                Modifier.background(
                                    TerminalColors.SurfaceVariant,
                                    CircleShape
                                )
                            }
                        ),
                    enabled = canSend,
                    colors = IconButtonDefaults.iconButtonColors(
                        contentColor = if (canSend) TerminalColors.OnPrimary else TerminalColors.OnSurfaceDim.copy(alpha = 0.3f),
                        disabledContentColor = TerminalColors.OnSurfaceDim.copy(alpha = 0.3f)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = stringResource(R.string.chat_send),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AttachmentChip(
    attachment: Attachment,
    onRemove: () -> Unit
) {
    val isImage = attachment.mimeType.startsWith("image/")

    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .semantics {
                contentDescription = attachment.filename
            },
        color = TerminalColors.SurfaceBright
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isImage) Icons.Default.Image else Icons.Default.InsertDriveFile,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = TerminalColors.Ember
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = attachment.filename,
                fontSize = 12.sp,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                color = TerminalColors.OnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 100.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onRemove)
                    .background(TerminalColors.OnSurface.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.chat_remove_attachment),
                    modifier = Modifier.size(10.dp),
                    tint = TerminalColors.OnSurfaceDim
                )
            }
        }
    }
}
