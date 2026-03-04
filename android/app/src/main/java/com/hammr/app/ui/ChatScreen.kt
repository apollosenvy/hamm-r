package com.hammr.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hammr.app.R
import com.hammr.app.model.ActiveTask
import com.hammr.app.model.ConnectionState
import com.hammr.app.ui.theme.TerminalColors
import com.hammr.app.viewmodel.MultiSessionViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: MultiSessionViewModel = viewModel(),
    onOpenSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val sessions by viewModel.sessions.collectAsState()
    val activeSessionId by viewModel.activeSessionId.collectAsState()
    val connectionState by viewModel.connectionState.collectAsState()

    val activeSession = sessions.find { it.id == activeSessionId }
    val messages = activeSession?.messages ?: emptyList()
    val isLoading = activeSession?.isLoading ?: false
    val pendingApproval = activeSession?.pendingApproval
    val pendingAttachments = activeSession?.pendingAttachments ?: emptyList()
    val activeTasks = activeSession?.activeTasks ?: emptyList()

    val listState = rememberLazyListState()
    var showMenu by remember { mutableStateOf(false) }
    var showAttachmentChooser by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        uris.forEach { uri ->
            val contentResolver = context.contentResolver
            val mimeType = contentResolver.getType(uri) ?: "application/octet-stream"
            val cursor = contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val nameIndex = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = it.getColumnIndex(android.provider.OpenableColumns.SIZE)
                    val name = if (nameIndex >= 0) it.getString(nameIndex) else "file"
                    val size = if (sizeIndex >= 0) it.getLong(sizeIndex) else 0L
                    viewModel.addAttachment(uri, name, mimeType, size)
                }
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris: List<Uri> ->
        uris.forEach { uri ->
            val contentResolver = context.contentResolver
            val mimeType = contentResolver.getType(uri) ?: "image/*"
            val cursor = contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val nameIndex = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = it.getColumnIndex(android.provider.OpenableColumns.SIZE)
                    val name = if (nameIndex >= 0) it.getString(nameIndex) else "image.jpg"
                    val size = if (sizeIndex >= 0) it.getLong(sizeIndex) else 0L
                    viewModel.addAttachment(uri, name, mimeType, size)
                }
            }
        }
    }

    // Scroll to bottom when new messages arrive
    LaunchedEffect(messages.size, activeSessionId) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    // Approval dialog
    pendingApproval?.let { request ->
        ApprovalDialog(
            request = request,
            onApprove = { always -> viewModel.approveRequest(true, always) },
            onDeny = { viewModel.approveRequest(false) }
        )
    }

    // Input request dialog (AskUserQuestion)
    val pendingInputRequest = activeSession?.pendingInputRequest
    if (pendingInputRequest != null) {
        InputRequestDialog(
            inputRequest = pendingInputRequest,
            onRespond = { answers ->
                viewModel.respondToInputRequest(activeSessionId, answers)
            },
            onDismiss = {
                // Dismiss without answering
                viewModel.respondToInputRequest(activeSessionId, emptyMap())
            }
        )
    }

    // Attachment chooser
    if (showAttachmentChooser) {
        AlertDialog(
            onDismissRequest = { showAttachmentChooser = false },
            containerColor = TerminalColors.SurfaceVariant,
            title = {
                Text(
                    stringResource(R.string.attach_title),
                    color = TerminalColors.OnSurface
                )
            },
            text = {
                Text(
                    stringResource(R.string.attach_prompt),
                    color = TerminalColors.OnSurfaceDim
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showAttachmentChooser = false
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                    )
                }) {
                    Text(
                        stringResource(R.string.attach_photos),
                        color = TerminalColors.Primary
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAttachmentChooser = false
                    filePicker.launch(arrayOf("*/*"))
                }) {
                    Text(
                        stringResource(R.string.attach_files),
                        color = TerminalColors.Ember
                    )
                }
            }
        )
    }

    val dividerColor = TerminalColors.Divider

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "HEPH",
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 18.sp,
                                letterSpacing = 2.sp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            ConnectionIndicator(state = connectionState)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = TerminalColors.Surface,
                        titleContentColor = TerminalColors.Primary
                    ),
                    actions = {
                        AnimatedVisibility(
                            visible = connectionState == ConnectionState.DISCONNECTED ||
                                    connectionState == ConnectionState.ERROR
                        ) {
                            IconButton(onClick = { viewModel.connect() }) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = stringResource(R.string.chat_reconnect),
                                    tint = TerminalColors.Ember
                                )
                            }
                        }

                        IconButton(onClick = { showMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.chat_menu),
                                tint = TerminalColors.OnSurfaceDim
                            )
                        }

                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.chat_settings)) },
                                onClick = {
                                    showMenu = false
                                    onOpenSettings()
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Settings,
                                        contentDescription = null
                                    )
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.chat_clear)) },
                                onClick = {
                                    viewModel.clearSession(activeSessionId)
                                    showMenu = false
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = null
                                    )
                                }
                            )
                        }
                    }
                )

                // Session tabs with bottom divider
                Box(
                    modifier = Modifier.drawBehind {
                        drawLine(
                            color = dividerColor,
                            start = Offset(0f, size.height),
                            end = Offset(size.width, size.height),
                            strokeWidth = 1f
                        )
                    }
                ) {
                    SessionTabBar(
                        sessions = sessions,
                        activeSessionId = activeSessionId,
                        onSelectSession = { viewModel.switchToSession(it) },
                        onCloseSession = { viewModel.closeSession(it) },
                        onNewSession = { viewModel.createSession() }
                    )
                }

                // Per-session model indicator
                ModelIndicator(
                    currentModel = activeSession?.modelName ?: "sonnet",
                    onModelSelected = { model ->
                        viewModel.setSessionModel(activeSessionId, model)
                    }
                )
            }
        },
        bottomBar = {
            InputBar(
                isLoading = isLoading,
                pendingAttachments = pendingAttachments,
                onSend = { viewModel.sendMessage(it) },
                onCancel = { viewModel.cancelRequest() },
                onAttachFile = {
                    showAttachmentChooser = true
                },
                onRemoveAttachment = { viewModel.removeAttachment(it) }
            )
        },
        containerColor = TerminalColors.Background
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Offline banner
            AnimatedVisibility(
                visible = connectionState != ConnectionState.CONNECTED
            ) {
                OfflineBanner()
            }

            AnimatedContent(
                targetState = messages.isEmpty(),
                transitionSpec = {
                    fadeIn(tween(200)) togetherWith fadeOut(tween(150))
                },
                modifier = Modifier.weight(1f),
                label = "chat_content"
            ) { isEmpty ->
                if (isEmpty) {
                    EmptyState(
                        connectionState = connectionState,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        items(messages, key = { it.id }) { message ->
                            MessageBubble(message = message)
                        }

                        // Active tasks indicator
                        if (activeTasks.isNotEmpty()) {
                            item {
                                ActiveTasksIndicator(tasks = activeTasks)
                            }
                        } else if (isLoading) {
                            item {
                                ThinkingIndicator()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionIndicator(state: ConnectionState) {
    val color = when (state) {
        ConnectionState.CONNECTED -> TerminalColors.Success
        ConnectionState.CONNECTING -> TerminalColors.Warning
        ConnectionState.DISCONNECTED -> TerminalColors.OnSurfaceDim.copy(alpha = 0.3f)
        ConnectionState.ERROR -> TerminalColors.Error
    }

    val textResId = when (state) {
        ConnectionState.CONNECTED -> R.string.connection_connected
        ConnectionState.CONNECTING -> R.string.connection_connecting
        ConnectionState.DISCONNECTED -> R.string.connection_disconnected
        ConnectionState.ERROR -> R.string.connection_error
    }
    val text = stringResource(textResId)

    // Pulse animation for connecting state
    val infiniteTransition = rememberInfiniteTransition(label = "conn_pulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "conn_dot_pulse"
    )

    val dotAlpha = if (state == ConnectionState.CONNECTING) pulse else 1f

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics {
            contentDescription = text
            liveRegion = LiveRegionMode.Polite
        }
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .alpha(dotAlpha)
                .background(color, CircleShape)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = text.uppercase(),
            color = color.copy(alpha = 0.8f),
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
    }
}

@Composable
private fun EmptyState(
    connectionState: ConnectionState,
    modifier: Modifier = Modifier
) {
    // Pulsing cursor
    val infiniteTransition = rememberInfiniteTransition(label = "cursor_blink")
    val cursorAlpha by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cursor_alpha"
    )

    Box(
        modifier = modifier.background(
            Brush.radialGradient(
                colors = listOf(
                    TerminalColors.Primary.copy(alpha = 0.04f),
                    Color.Transparent,
                ),
                radius = 500f
            )
        ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (connectionState == ConnectionState.DISCONNECTED ||
                connectionState == ConnectionState.ERROR
            ) {
                Icon(
                    imageVector = Icons.Default.CloudOff,
                    contentDescription = stringResource(R.string.empty_not_connected),
                    modifier = Modifier.size(48.dp),
                    tint = TerminalColors.OnSurfaceDim.copy(alpha = 0.2f)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.empty_not_connected),
                    color = TerminalColors.OnSurfaceDim.copy(alpha = 0.5f),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.empty_server_hint),
                    color = TerminalColors.OnSurfaceDim.copy(alpha = 0.3f),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    fontFamily = FontFamily.Monospace
                )
            } else {
                // Pulsing forge cursor
                Text(
                    text = ">_",
                    color = TerminalColors.Primary.copy(alpha = cursorAlpha),
                    fontSize = 56.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.empty_ask_claude),
                    color = TerminalColors.OnSurfaceDim.copy(alpha = 0.4f),
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun ThinkingIndicator() {
    val infiniteTransition = rememberInfiniteTransition(label = "thinking")
    val dot1 by infiniteTransition.animateFloat(
        initialValue = 0.2f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(600, delayMillis = 0), RepeatMode.Reverse),
        label = "dot1"
    )
    val dot2 by infiniteTransition.animateFloat(
        initialValue = 0.2f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(600, delayMillis = 200), RepeatMode.Reverse),
        label = "dot2"
    )
    val dot3 by infiniteTransition.animateFloat(
        initialValue = 0.2f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(600, delayMillis = 400), RepeatMode.Reverse),
        label = "dot3"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, top = 8.dp, bottom = 8.dp)
            .semantics {
                liveRegion = LiveRegionMode.Polite
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(dot1, dot2, dot3).forEach { alpha ->
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .alpha(alpha)
                        .background(TerminalColors.Primary, CircleShape)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.chat_thinking),
                color = TerminalColors.OnSurfaceDim.copy(alpha = 0.4f),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun ModelIndicator(
    currentModel: String,
    onModelSelected: (String) -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val models = listOf("sonnet", "opus", "haiku")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(TerminalColors.Surface)
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Model:",
            color = TerminalColors.OnSurfaceDim,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace
        )
        Spacer(modifier = Modifier.width(6.dp))
        Box {
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { showMenu = true },
                color = TerminalColors.SurfaceVariant,
                shape = RoundedCornerShape(4.dp)
            ) {
                Text(
                    text = currentModel,
                    color = TerminalColors.Primary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }

            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false }
            ) {
                models.forEach { model ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = model.replaceFirstChar { it.uppercase() },
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp
                            )
                        },
                        onClick = {
                            onModelSelected(model)
                            showMenu = false
                        },
                        leadingIcon = {
                            if (currentModel == model) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = TerminalColors.Primary
                                )
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveTasksIndicator(tasks: List<ActiveTask>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .background(
                color = TerminalColors.SurfaceVariant,
                shape = RoundedCornerShape(8.dp)
            )
            .padding(12.dp)
    ) {
        tasks.forEach { task ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .semantics {
                        contentDescription = "${task.tool}: ${task.description}"
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Pulsing amber dot instead of spinner
                val infiniteTransition = rememberInfiniteTransition(label = "task_${task.toolId}")
                val taskPulse by infiniteTransition.animateFloat(
                    initialValue = 0.3f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(700),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "task_pulse"
                )
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .alpha(taskPulse)
                        .background(TerminalColors.Primary, CircleShape)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.tool,
                        color = TerminalColors.Ember,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    if (task.description.isNotEmpty()) {
                        Text(
                            text = task.description,
                            color = TerminalColors.OnSurfaceDim,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineBanner() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(TerminalColors.Warning.copy(alpha = 0.15f))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.CloudOff,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = TerminalColors.Warning
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "Offline \u2014 messages will be sent when connection restores",
            color = TerminalColors.Warning,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium
        )
    }
}
