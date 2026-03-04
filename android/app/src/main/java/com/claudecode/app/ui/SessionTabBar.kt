package com.claudecode.app.ui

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
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.claudecode.app.R
import com.claudecode.app.model.MAX_SESSIONS
import com.claudecode.app.model.Session
import com.claudecode.app.ui.theme.ForgeBrushes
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
        color = TerminalColors.Surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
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
    Column(
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onSelect)
                .semantics {
                    contentDescription = session.title
                    selected = isActive
                },
            color = if (isActive) TerminalColors.SurfaceVariant else TerminalColors.Surface,
            shape = RoundedCornerShape(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .padding(start = 12.dp, end = 4.dp, top = 7.dp, bottom = 7.dp)
                    .widthIn(min = 80.dp, max = 150.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Loading pulse dot
                if (session.isLoading) {
                    val infiniteTransition = rememberInfiniteTransition(label = "tab_loading")
                    val pulse by infiniteTransition.animateFloat(
                        initialValue = 0.3f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(600),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "tab_pulse"
                    )
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .alpha(pulse)
                            .background(TerminalColors.Ember, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }

                Text(
                    text = session.title,
                    color = if (isActive) TerminalColors.Primary else TerminalColors.OnSurfaceDim,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(4.dp))

                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClose)
                        .background(
                            if (isActive) TerminalColors.Primary.copy(alpha = 0.08f)
                            else TerminalColors.OnSurface.copy(alpha = 0.04f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.session_close_tab),
                        modifier = Modifier.size(10.dp),
                        tint = if (isActive) {
                            TerminalColors.Primary.copy(alpha = 0.6f)
                        } else {
                            TerminalColors.OnSurfaceDim.copy(alpha = 0.3f)
                        }
                    )
                }
            }
        }

        // Active underline glow
        if (isActive) {
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(2.dp)
                    .background(
                        brush = ForgeBrushes.activeTabUnderline(),
                        shape = RoundedCornerShape(1.dp)
                    )
            )
        } else {
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

@Composable
private fun NewTabButton(onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onClick),
            color = TerminalColors.Surface,
            shape = RoundedCornerShape(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.session_new_tab),
                    modifier = Modifier.size(14.dp),
                    tint = TerminalColors.OnSurfaceDim.copy(alpha = 0.4f)
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
    }
}
