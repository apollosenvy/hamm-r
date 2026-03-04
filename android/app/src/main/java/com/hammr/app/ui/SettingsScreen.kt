package com.hammr.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hammr.app.R
import com.hammr.app.Settings
import com.hammr.app.ui.theme.TerminalColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit
) {
    var host by remember { mutableStateOf(Settings.serverHost) }
    var port by remember { mutableStateOf(Settings.serverPort.toString()) }
    var skipPermissions by remember { mutableStateOf(Settings.skipPermissionsEnabled) }
    var useWss by remember { mutableStateOf(Settings.useWssEnabled) }
    var authToken by remember { mutableStateOf(Settings.authToken) }
    var selectedModel by remember { mutableStateOf(Settings.modelNameSetting) }
    var isCustomModel by remember {
        val current = Settings.modelNameSetting
        mutableStateOf(current != "sonnet" && current != "opus" && current != "haiku")
    }
    var customModelText by remember {
        val current = Settings.modelNameSetting
        mutableStateOf(if (current != "sonnet" && current != "opus" && current != "haiku") current else "")
    }
    val presetModels = listOf("sonnet", "opus", "haiku")

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title).uppercase(),
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp,
                        fontSize = 16.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = stringResource(R.string.settings_back),
                            tint = TerminalColors.OnSurfaceDim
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
            SectionHeader(text = stringResource(R.string.settings_server_connection))

            Spacer(modifier = Modifier.height(12.dp))

            SettingsCard {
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

                Spacer(modifier = Modifier.height(12.dp))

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

                Spacer(modifier = Modifier.height(14.dp))

                SettingsToggle(
                    title = stringResource(R.string.settings_use_wss),
                    subtitle = stringResource(R.string.settings_use_wss_desc),
                    checked = useWss,
                    onCheckedChange = {
                        useWss = it
                        Settings.useWssEnabled = it
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))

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
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Permissions Section
            SectionHeader(text = stringResource(R.string.settings_permissions))

            Spacer(modifier = Modifier.height(12.dp))

            SettingsCard {
                SettingsToggle(
                    title = stringResource(R.string.settings_skip_permissions),
                    subtitle = stringResource(R.string.settings_skip_permissions_desc),
                    checked = skipPermissions,
                    onCheckedChange = {
                        skipPermissions = it
                        Settings.skipPermissionsEnabled = it
                    }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Model Section
            SectionHeader(text = "MODEL")

            Spacer(modifier = Modifier.height(12.dp))

            SettingsCard {
                Text(
                    text = "Default Model",
                    color = TerminalColors.OnSurface,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(modifier = Modifier.height(10.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    presetModels.forEach { model ->
                        val isSelected = selectedModel == model && !isCustomModel
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedModel = model
                                isCustomModel = false
                                Settings.modelNameSetting = model
                            },
                            label = {
                                Text(
                                    text = model,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TerminalColors.Primary.copy(alpha = 0.2f),
                                selectedLabelColor = TerminalColors.Primary,
                                containerColor = TerminalColors.SurfaceBright,
                                labelColor = TerminalColors.OnSurfaceDim
                            )
                        )
                    }

                    FilterChip(
                        selected = isCustomModel,
                        onClick = {
                            isCustomModel = true
                            if (customModelText.isNotBlank()) {
                                selectedModel = customModelText
                                Settings.modelNameSetting = customModelText
                            }
                        },
                        label = {
                            Text(
                                text = "Custom",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TerminalColors.Primary.copy(alpha = 0.2f),
                            selectedLabelColor = TerminalColors.Primary,
                            containerColor = TerminalColors.SurfaceBright,
                            labelColor = TerminalColors.OnSurfaceDim
                        )
                    )
                }

                if (isCustomModel) {
                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = customModelText,
                        onValueChange = {
                            customModelText = it
                            if (it.isNotBlank()) {
                                selectedModel = it
                                Settings.modelNameSetting = it
                            }
                        },
                        label = { Text("Full Model ID") },
                        placeholder = { Text("e.g., claude-sonnet-4-6") },
                        modifier = Modifier.fillMaxWidth(),
                        colors = settingsTextFieldColors(),
                        singleLine = true
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Applied to new sessions. Override per-session from the chat screen.",
                    color = TerminalColors.OnSurfaceDim.copy(alpha = 0.5f),
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Status
            Text(
                text = stringResource(R.string.settings_current_url, Settings.getWebSocketUrl()),
                color = TerminalColors.Primary.copy(alpha = 0.7f),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = stringResource(R.string.settings_changes_note),
                color = TerminalColors.OnSurfaceDim.copy(alpha = 0.4f),
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text.uppercase(),
        color = TerminalColors.Ember,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        letterSpacing = 1.5.sp
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(TerminalColors.SurfaceVariant)
            .padding(16.dp)
    ) {
        content()
    }
}

@Composable
private fun SettingsToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = TerminalColors.OnSurface,
                fontSize = 14.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = subtitle,
                color = TerminalColors.OnSurfaceDim.copy(alpha = 0.5f),
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = settingsSwitchColors()
        )
    }
}

@Composable
private fun settingsTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TerminalColors.OnSurface,
    unfocusedTextColor = TerminalColors.OnSurface,
    focusedContainerColor = TerminalColors.SurfaceBright,
    unfocusedContainerColor = TerminalColors.SurfaceBright,
    cursorColor = TerminalColors.Primary,
    focusedBorderColor = TerminalColors.Primary.copy(alpha = 0.5f),
    unfocusedBorderColor = Color.Transparent,
    focusedLabelColor = TerminalColors.Primary,
    unfocusedLabelColor = TerminalColors.OnSurfaceDim
)

@Composable
private fun settingsSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = TerminalColors.Primary,
    checkedTrackColor = TerminalColors.Primary.copy(alpha = 0.3f),
    uncheckedThumbColor = TerminalColors.OnSurfaceDim,
    uncheckedTrackColor = TerminalColors.SurfaceBright
)
