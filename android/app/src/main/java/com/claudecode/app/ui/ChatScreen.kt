package com.claudecode.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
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
import com.claudecode.app.R
import com.claudecode.app.model.ActiveTask
import com.claudecode.app.model.ConnectionState
import com.claudecode.app.ui.theme.TerminalColors
import com.claudecode.app.viewmodel.MultiSessionViewModel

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

    // Get the active session's data
    val activeSession = sessions.find { it.id == activeSessionId }
    val messages = activeSession?.messages ?: emptyList()
    val isLoading = activeSession?.isLoading ?: false
    val pendingApproval = activeSession?.pendingApproval
    val pendingAttachments = activeSession?.pendingAttachments ?: emptyList()
    val activeTasks = activeSession?.activeTasks ?: emptyList()

    val listState = rememberLazyListState()
    var showMenu by remember { mutableStateOf(false) }
    var showAttachmentChooser by remember { mutableStateOf(false) }

    // File picker for images and documents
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

    // Photo picker for images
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

    // Show approval dialog if there's a pending request
    pendingApproval?.let { request ->
        ApprovalDialog(
            request = request,
            onApprove = { always -> viewModel.approveRequest(true, always) },
            onDeny = { viewModel.approveRequest(false) }
        )
    }

    // Attachment type chooser dialog
    if (showAttachmentChooser) {
        AlertDialog(
            onDismissRequest = { showAttachmentChooser = false },
            title = { Text(stringResource(R.string.attach_title)) },
            text = { Text(stringResource(R.string.attach_prompt)) },
            confirmButton = {
                TextButton(onClick = {
                    showAttachmentChooser = false
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                    )
                }) {
                    Text(stringResource(R.string.attach_photos))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAttachmentChooser = false
                    filePicker.launch(arrayOf("*/*"))
                }) {
                    Text(stringResource(R.string.attach_files))
                }
            }
        )
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.chat_title),
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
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
                                    tint = TerminalColors.Secondary
                                )
                            }
                        }

                        IconButton(onClick = { showMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.chat_menu),
                                tint = TerminalColors.OnSurface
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

                // Session tabs
                SessionTabBar(
                    sessions = sessions,
                    activeSessionId = activeSessionId,
                    onSelectSession = { viewModel.switchToSession(it) },
                    onCloseSession = { viewModel.closeSession(it) },
                    onNewSession = { viewModel.createSession() }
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
        AnimatedContent(
            targetState = messages.isEmpty(),
            transitionSpec = {
                fadeIn() togetherWith fadeOut()
            },
            label = "chat_content"
        ) { isEmpty ->
            if (isEmpty) {
                EmptyState(
                    connectionState = connectionState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    items(messages, key = { it.id }) { message ->
                        MessageBubble(message = message)
                    }

                    // Active tasks indicator at bottom
                    if (activeTasks.isNotEmpty()) {
                        item {
                            ActiveTasksIndicator(tasks = activeTasks)
                        }
                    } else if (isLoading) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                                    .semantics {
                                        liveRegion = LiveRegionMode.Polite
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = TerminalColors.Primary,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.chat_thinking),
                                        color = TerminalColors.OnSurface.copy(alpha = 0.6f),
                                        fontSize = 12.sp
                                    )
                                }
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
        ConnectionState.CONNECTED -> TerminalColors.Primary
        ConnectionState.CONNECTING -> TerminalColors.Warning
        ConnectionState.DISCONNECTED -> TerminalColors.OnSurface.copy(alpha = 0.3f)
        ConnectionState.ERROR -> TerminalColors.Error
    }

    val textResId = when (state) {
        ConnectionState.CONNECTED -> R.string.connection_connected
        ConnectionState.CONNECTING -> R.string.connection_connecting
        ConnectionState.DISCONNECTED -> R.string.connection_disconnected
        ConnectionState.ERROR -> R.string.connection_error
    }
    val text = stringResource(textResId)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics {
            contentDescription = text
            liveRegion = LiveRegionMode.Polite
        }
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, CircleShape)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            color = color,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun EmptyState(
    connectionState: ConnectionState,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (connectionState == ConnectionState.DISCONNECTED ||
            connectionState == ConnectionState.ERROR) {
            Icon(
                imageVector = Icons.Default.CloudOff,
                contentDescription = stringResource(R.string.empty_not_connected),
                modifier = Modifier.size(64.dp),
                tint = TerminalColors.OnSurface.copy(alpha = 0.3f)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.empty_not_connected),
                color = TerminalColors.OnSurface.copy(alpha = 0.6f),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.empty_server_hint),
                color = TerminalColors.OnSurface.copy(alpha = 0.4f),
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                fontFamily = FontFamily.Monospace
            )
        } else {
            Text(
                text = stringResource(R.string.empty_cursor),
                color = TerminalColors.Primary,
                fontSize = 48.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.empty_ask_claude),
                color = TerminalColors.OnSurface.copy(alpha = 0.6f),
                fontSize = 16.sp
            )
        }
    }
}

@Composable
private fun ActiveTasksIndicator(tasks: List<ActiveTask>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .background(
                color = TerminalColors.SurfaceVariant,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
            )
            .padding(12.dp)
    ) {
        tasks.forEach { task ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .semantics {
                        contentDescription = "${task.tool}: ${task.description}"
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    color = TerminalColors.Primary,
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.tool,
                        color = TerminalColors.Primary,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (task.description.isNotEmpty()) {
                        Text(
                            text = task.description,
                            color = TerminalColors.OnSurface.copy(alpha = 0.7f),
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
