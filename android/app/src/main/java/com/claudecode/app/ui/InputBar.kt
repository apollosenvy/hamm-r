package com.claudecode.app.ui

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
import androidx.compose.material.icons.filled.Send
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

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .imePadding(),
        color = TerminalColors.Surface,
        shadowElevation = 8.dp
    ) {
        Column {
            // Show pending attachments
            if (pendingAttachments.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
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
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Attach button
                IconButton(
                    onClick = onAttachFile,
                    enabled = !isLoading,
                    modifier = Modifier.size(48.dp),
                    colors = IconButtonDefaults.iconButtonColors(
                        contentColor = TerminalColors.Secondary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.AttachFile,
                        contentDescription = stringResource(R.string.chat_attach_file),
                        modifier = Modifier.size(24.dp)
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp, max = 120.dp),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.chat_message_placeholder),
                            color = TerminalColors.OnSurface.copy(alpha = 0.5f)
                        )
                    },
                    enabled = !isLoading,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TerminalColors.OnSurface,
                        unfocusedTextColor = TerminalColors.OnSurface,
                        disabledTextColor = TerminalColors.OnSurface.copy(alpha = 0.5f),
                        focusedContainerColor = TerminalColors.SurfaceVariant,
                        unfocusedContainerColor = TerminalColors.SurfaceVariant,
                        disabledContainerColor = TerminalColors.SurfaceVariant.copy(alpha = 0.5f),
                        cursorColor = TerminalColors.Primary,
                        focusedBorderColor = TerminalColors.Primary,
                        unfocusedBorderColor = Color.Transparent,
                        disabledBorderColor = Color.Transparent
                    ),
                    shape = RoundedCornerShape(24.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Send
                    ),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if ((text.isNotBlank() || pendingAttachments.isNotEmpty()) && !isLoading) {
                                onSend(text)
                                text = ""
                            }
                        }
                    ),
                    maxLines = 5
                )

                Spacer(modifier = Modifier.width(8.dp))

                if (isLoading) {
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .size(48.dp)
                            .background(TerminalColors.Error, CircleShape),
                        colors = IconButtonDefaults.iconButtonColors(
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = stringResource(R.string.chat_cancel),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                } else {
                    val canSend = text.isNotBlank() || pendingAttachments.isNotEmpty()
                    IconButton(
                        onClick = {
                            if (canSend) {
                                onSend(text)
                                text = ""
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .background(
                                if (canSend) TerminalColors.Primary else TerminalColors.SurfaceVariant,
                                CircleShape
                            ),
                        enabled = canSend,
                        colors = IconButtonDefaults.iconButtonColors(
                            contentColor = if (canSend) TerminalColors.OnPrimary else TerminalColors.OnSurface.copy(alpha = 0.3f)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Send,
                            contentDescription = stringResource(R.string.chat_send),
                            modifier = Modifier.size(24.dp)
                        )
                    }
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
            .clip(RoundedCornerShape(16.dp))
            .semantics {
                contentDescription = attachment.filename
            },
        color = TerminalColors.SurfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isImage) Icons.Default.Image else Icons.Default.InsertDriveFile,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = TerminalColors.Secondary
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = attachment.filename,
                fontSize = 12.sp,
                color = TerminalColors.OnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 100.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onRemove)
                    .background(TerminalColors.OnSurface.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.chat_remove_attachment),
                    modifier = Modifier.size(12.dp),
                    tint = TerminalColors.OnSurface.copy(alpha = 0.7f)
                )
            }
        }
    }
}
