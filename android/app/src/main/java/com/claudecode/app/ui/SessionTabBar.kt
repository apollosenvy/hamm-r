package com.claudecode.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.claudecode.app.R
import com.claudecode.app.model.MAX_SESSIONS
import com.claudecode.app.model.Session
import com.claudecode.app.ui.theme.TerminalColors

@Composable
fun SessionTabBar(
    sessions: List<Session>,
    activeSessionId: String,
    onSelectSession: (String) -> Unit,
    onCloseSession: (String) -> Unit,
    onNewSession: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = TerminalColors.Surface,
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            sessions.forEach { session ->
                SessionTab(
                    session = session,
                    isActive = session.id == activeSessionId,
                    onSelect = { onSelectSession(session.id) },
                    onClose = { onCloseSession(session.id) }
                )
            }

            // New tab button (only show if under max)
            if (sessions.size < MAX_SESSIONS) {
                NewTabButton(onClick = onNewSession)
            }
        }
    }
}

@Composable
private fun SessionTab(
    session: Session,
    isActive: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit
) {
    val backgroundColor = if (isActive) {
        TerminalColors.Primary.copy(alpha = 0.2f)
    } else {
        TerminalColors.SurfaceVariant
    }

    val borderColor = if (isActive) {
        TerminalColors.Primary
    } else {
        TerminalColors.SurfaceVariant
    }

    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onSelect)
            .semantics {
                contentDescription = session.title
                selected = isActive
            },
        color = backgroundColor,
        shape = RoundedCornerShape(8.dp),
        border = if (isActive) {
            androidx.compose.foundation.BorderStroke(1.dp, borderColor)
        } else null
    ) {
        Row(
            modifier = Modifier
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                .widthIn(min = 80.dp, max = 160.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Loading indicator or title
            if (session.isLoading) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(TerminalColors.Warning, CircleShape)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }

            Text(
                text = session.title,
                color = if (isActive) TerminalColors.Primary else TerminalColors.OnSurface,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(4.dp))

            // Close button
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose)
                    .background(
                        if (isActive) TerminalColors.Primary.copy(alpha = 0.1f)
                        else TerminalColors.OnSurface.copy(alpha = 0.05f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.session_close_tab),
                    modifier = Modifier.size(12.dp),
                    tint = if (isActive) {
                        TerminalColors.Primary
                    } else {
                        TerminalColors.OnSurface.copy(alpha = 0.5f)
                    }
                )
            }
        }
    }
}

@Composable
private fun NewTabButton(onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        color = TerminalColors.SurfaceVariant,
        shape = RoundedCornerShape(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = stringResource(R.string.session_new_tab),
                modifier = Modifier.size(16.dp),
                tint = TerminalColors.OnSurface.copy(alpha = 0.7f)
            )
        }
    }
}
