package com.claudecode.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.claudecode.app.R
import com.claudecode.app.Settings
import com.claudecode.app.ui.theme.TerminalColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit
) {
    var host by remember { mutableStateOf(Settings.serverHost) }
    var port by remember { mutableStateOf(Settings.serverPort.toString()) }
    var skipPermissions by remember { mutableStateOf(Settings.skipPermissionsEnabled) }
    var useWss by remember { mutableStateOf(Settings.useWssEnabled) }
    var authToken by remember { mutableStateOf(Settings.authToken) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = stringResource(R.string.settings_back),
                            tint = TerminalColors.OnSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = TerminalColors.Surface,
                    titleContentColor = TerminalColors.Primary
                )
            )
        },
        containerColor = TerminalColors.Background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Server Connection Section
            Text(
                text = stringResource(R.string.settings_server_connection),
                color = TerminalColors.Secondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = host,
                onValueChange = {
                    host = it
                    Settings.serverHost = it
                },
                label = { Text(stringResource(R.string.settings_host_label)) },
                placeholder = { Text(stringResource(R.string.settings_host_hint)) },
                modifier = Modifier.fillMaxWidth(),
                colors = settingsTextFieldColors(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = port,
                onValueChange = {
                    port = it
                    it.toIntOrNull()?.let { p -> Settings.serverPort = p }
                },
                label = { Text(stringResource(R.string.settings_port_label)) },
                placeholder = { Text(stringResource(R.string.settings_port_hint)) },
                modifier = Modifier.fillMaxWidth(),
                colors = settingsTextFieldColors(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(16.dp))

            // WSS Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_use_wss),
                        color = TerminalColors.OnSurface,
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = stringResource(R.string.settings_use_wss_desc),
                        color = TerminalColors.OnSurface.copy(alpha = 0.5f),
                        fontSize = 11.sp
                    )
                }
                Switch(
                    checked = useWss,
                    onCheckedChange = {
                        useWss = it
                        Settings.useWssEnabled = it
                    },
                    colors = settingsSwitchColors()
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Auth Token
            OutlinedTextField(
                value = authToken,
                onValueChange = {
                    authToken = it
                    Settings.authToken = it
                },
                label = { Text(stringResource(R.string.settings_auth_token_label)) },
                placeholder = { Text(stringResource(R.string.settings_auth_token_hint)) },
                modifier = Modifier.fillMaxWidth(),
                colors = settingsTextFieldColors(),
                singleLine = true,
                visualTransformation = PasswordVisualTransformation()
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Permissions Section
            Text(
                text = stringResource(R.string.settings_permissions),
                color = TerminalColors.Secondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_skip_permissions),
                        color = TerminalColors.OnSurface,
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = stringResource(R.string.settings_skip_permissions_desc),
                        color = TerminalColors.OnSurface.copy(alpha = 0.5f),
                        fontSize = 11.sp
                    )
                }
                Switch(
                    checked = skipPermissions,
                    onCheckedChange = {
                        skipPermissions = it
                        Settings.skipPermissionsEnabled = it
                    },
                    colors = settingsSwitchColors()
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = stringResource(R.string.settings_current_url, Settings.getWebSocketUrl()),
                color = TerminalColors.Primary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.settings_changes_note),
                color = TerminalColors.OnSurface.copy(alpha = 0.5f),
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun settingsTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TerminalColors.OnSurface,
    unfocusedTextColor = TerminalColors.OnSurface,
    focusedContainerColor = TerminalColors.SurfaceVariant,
    unfocusedContainerColor = TerminalColors.SurfaceVariant,
    cursorColor = TerminalColors.Primary,
    focusedBorderColor = TerminalColors.Primary,
    unfocusedBorderColor = TerminalColors.SurfaceVariant,
    focusedLabelColor = TerminalColors.Primary,
    unfocusedLabelColor = TerminalColors.OnSurface.copy(alpha = 0.6f)
)

@Composable
private fun settingsSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = TerminalColors.Primary,
    checkedTrackColor = TerminalColors.Primary.copy(alpha = 0.5f),
    uncheckedThumbColor = TerminalColors.OnSurface.copy(alpha = 0.6f),
    uncheckedTrackColor = TerminalColors.SurfaceVariant
)
