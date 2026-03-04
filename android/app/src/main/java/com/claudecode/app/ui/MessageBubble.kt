package com.claudecode.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
        isSystem -> TerminalColors.SystemBubble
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
            .padding(
                start = if (isUser) 48.dp else 12.dp,
                end = if (isUser) 12.dp else 48.dp,
                top = 3.dp,
                bottom = 3.dp
            )
            .semantics {
                contentDescription = "$a11yDescription: ${message.content.take(200)}"
            },
        contentAlignment = alignment
    ) {
        if (!isUser && !isTool && !isSystem) {
            // Assistant messages get a left accent bar
            Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(2.dp))
                        .background(TerminalColors.AssistantAccent.copy(alpha = 0.6f))
                )
                Spacer(modifier = Modifier.width(8.dp))
                BubbleContent(
                    message = message,
                    bubbleColor = bubbleColor,
                    isUser = false,
                    isTool = false,
                    isSystem = false
                )
            }
        } else {
            BubbleContent(
                message = message,
                bubbleColor = bubbleColor,
                isUser = isUser,
                isTool = isTool,
                isSystem = isSystem
            )
        }
    }
}

@Composable
private fun BubbleContent(
    message: ChatMessage,
    bubbleColor: androidx.compose.ui.graphics.Color,
    isUser: Boolean,
    isTool: Boolean,
    isSystem: Boolean
) {
    Surface(
        shape = RoundedCornerShape(
            topStart = if (isUser) 16.dp else 4.dp,
            topEnd = if (isUser) 4.dp else 16.dp,
            bottomStart = 16.dp,
            bottomEnd = 16.dp
        ),
        color = bubbleColor
    ) {
        Column(
            modifier = Modifier
                .padding(14.dp)
                .animateContentSize()
        ) {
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
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 18.sp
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
        shape = RoundedCornerShape(6.dp),
        color = TerminalColors.SurfaceBright
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 5.dp)
                .semantics {
                    contentDescription = attachment.filename
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isImage) Icons.Default.Image else Icons.Default.InsertDriveFile,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = TerminalColors.Ember
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = attachment.filename,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = TerminalColors.OnSurfaceDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 90.dp)
            )
        }
    }
}

@Composable
private fun ToolHeader(tool: String) {
    val icon = getToolIcon(tool)
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = TerminalColors.Ember.copy(alpha = 0.12f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = tool,
                tint = TerminalColors.Ember,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = tool,
                color = TerminalColors.EmberGlow,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.5.sp
            )
        }
    }
}

@Composable
private fun MessageContent(content: String, isCode: Boolean) {
    if (isCode) {
        val parts = parseCodeBlocks(content)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            parts.forEach { part ->
                if (part.isCode) {
                    if (part.isInline) {
                        InlineCode(code = part.text)
                    } else {
                        CodeBlock(code = part.text)
                    }
                } else {
                    Text(
                        text = part.text,
                        color = TerminalColors.OnSurface,
                        fontSize = 14.sp,
                        lineHeight = 21.sp
                    )
                }
            }
        }
    } else {
        Text(
            text = content,
            color = TerminalColors.OnSurface,
            fontSize = 14.sp,
            lineHeight = 21.sp
        )
    }
}

@Composable
private fun CodeBlock(code: String) {
    val accentColor = TerminalColors.CodeAccent
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .drawBehind {
                // Left accent bar
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset.Zero,
                    size = Size(4.dp.toPx(), size.height),
                    cornerRadius = CornerRadius(2.dp.toPx())
                )
            }
            .background(TerminalColors.CodeBackground)
            .horizontalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)
            .semantics {
                contentDescription = "Code block"
            }
    ) {
        Text(
            text = code.trim(),
            color = TerminalColors.CodeText,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun InlineCode(code: String) {
    // Rendered inline within text flow
    Text(
        text = code,
        color = TerminalColors.CodeText,
        fontSize = 13.sp,
        fontFamily = FontFamily.Monospace,
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(TerminalColors.InlineCodeBg)
            .padding(horizontal = 5.dp, vertical = 1.dp)
    )
}

@Composable
private fun ToolInputDisplay(input: Map<String, String>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(TerminalColors.CodeBackground)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        input.entries.take(3).forEach { (key, value) ->
            Row {
                Text(
                    text = "$key: ",
                    color = TerminalColors.Ember,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = value.take(100) + if (value.length > 100) "..." else "",
                    color = TerminalColors.OnSurfaceDim,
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

private data class TextPart(val text: String, val isCode: Boolean, val isInline: Boolean = false)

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

        val blockCode = match.groupValues[1]
        val inlineCode = match.groupValues[2]
        if (blockCode.isNotEmpty()) {
            parts.add(TextPart(blockCode, true, isInline = false))
        } else if (inlineCode.isNotEmpty()) {
            parts.add(TextPart(inlineCode, true, isInline = true))
        }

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
