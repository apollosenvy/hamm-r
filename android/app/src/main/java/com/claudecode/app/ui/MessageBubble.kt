package com.claudecode.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.claudecode.app.R
import com.claudecode.app.model.Attachment
import com.claudecode.app.model.ChatMessage
import com.claudecode.app.model.MessageRole
import com.claudecode.app.ui.theme.TerminalColors

@Composable
fun MessageBubble(
    message: ChatMessage,
    modifier: Modifier = Modifier
) {
    val isUser = message.role == MessageRole.USER
    val isTool = message.role == MessageRole.TOOL_USE
    val isSystem = message.role == MessageRole.SYSTEM

    val bubbleColor = when {
        isUser -> TerminalColors.UserBubble
        isTool -> TerminalColors.ToolBubble
        isSystem -> TerminalColors.Error.copy(alpha = 0.2f)
        else -> TerminalColors.AssistantBubble
    }

    val alignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart

    val a11yDescription = when {
        isUser -> stringResource(R.string.a11y_message_user)
        isTool -> stringResource(R.string.a11y_message_tool, message.tool ?: "")
        isSystem -> stringResource(R.string.a11y_message_system)
        else -> stringResource(R.string.a11y_message_assistant)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .semantics {
                contentDescription = "$a11yDescription: ${message.content.take(200)}"
            },
        contentAlignment = alignment
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 320.dp),
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp
            ),
            color = bubbleColor
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (isTool && message.tool != null) {
                    ToolHeader(tool = message.tool)
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Show attachments for user messages
                if (isUser && message.attachments.isNotEmpty()) {
                    AttachmentsRow(attachments = message.attachments)
                    if (message.content.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                if (isSystem) {
                    Text(
                        text = message.content,
                        color = TerminalColors.Error,
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Monospace
                    )
                } else if (message.content.isNotBlank()) {
                    MessageContent(content = message.content, isCode = containsCode(message.content))
                }

                if (isTool && message.toolInput != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    ToolInputDisplay(input = message.toolInput)
                }
            }
        }
    }
}

@Composable
private fun AttachmentsRow(attachments: List<Attachment>) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        attachments.forEach { attachment ->
            AttachmentBadge(attachment = attachment)
        }
    }
}

@Composable
private fun AttachmentBadge(attachment: Attachment) {
    val isImage = attachment.mimeType.startsWith("image/")

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = TerminalColors.SurfaceVariant.copy(alpha = 0.5f)
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .semantics {
                    contentDescription = attachment.filename
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isImage) Icons.Default.Image else Icons.Default.InsertDriveFile,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = TerminalColors.Secondary
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = attachment.filename,
                fontSize = 11.sp,
                color = TerminalColors.OnSurface.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 80.dp)
            )
        }
    }
}

@Composable
private fun ToolHeader(tool: String) {
    val icon = getToolIcon(tool)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = tool,
            tint = TerminalColors.Secondary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = tool,
            color = TerminalColors.Secondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun MessageContent(content: String, isCode: Boolean) {
    if (isCode) {
        val parts = parseCodeBlocks(content)
        Column {
            parts.forEach { part ->
                if (part.isCode) {
                    CodeBlock(code = part.text)
                } else {
                    Text(
                        text = part.text,
                        color = TerminalColors.OnSurface,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                }
            }
        }
    } else {
        Text(
            text = content,
            color = TerminalColors.OnSurface,
            fontSize = 14.sp,
            lineHeight = 20.sp
        )
    }
}

@Composable
private fun CodeBlock(code: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(TerminalColors.CodeBackground)
            .horizontalScroll(rememberScrollState())
            .padding(12.dp)
            .semantics {
                contentDescription = "Code block"
            }
    ) {
        Text(
            text = code.trim(),
            color = TerminalColors.Primary,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            lineHeight = 16.sp
        )
    }
}

@Composable
private fun ToolInputDisplay(input: Map<String, String>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(TerminalColors.CodeBackground)
            .padding(8.dp)
    ) {
        input.entries.take(3).forEach { (key, value) ->
            Row {
                Text(
                    text = "$key: ",
                    color = TerminalColors.Secondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = value.take(100) + if (value.length > 100) "..." else "",
                    color = TerminalColors.OnSurface.copy(alpha = 0.7f),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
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

private data class TextPart(val text: String, val isCode: Boolean)

private fun containsCode(content: String): Boolean {
    return content.contains("```") || content.contains("`")
}

private fun parseCodeBlocks(content: String): List<TextPart> {
    val parts = mutableListOf<TextPart>()
    val regex = Regex("```(?:\\w+)?\\n?([\\s\\S]*?)```|`([^`]+)`")
    var lastEnd = 0

    regex.findAll(content).forEach { match ->
        if (match.range.first > lastEnd) {
            val text = content.substring(lastEnd, match.range.first)
            if (text.isNotBlank()) {
                parts.add(TextPart(text, false))
            }
        }

        val code = match.groupValues[1].ifEmpty { match.groupValues[2] }
        parts.add(TextPart(code, true))

        lastEnd = match.range.last + 1
    }

    if (lastEnd < content.length) {
        val text = content.substring(lastEnd)
        if (text.isNotBlank()) {
            parts.add(TextPart(text, false))
        }
    }

    return if (parts.isEmpty()) listOf(TextPart(content, false)) else parts
}
