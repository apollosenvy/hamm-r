package com.claudecode.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.claudecode.app.ui.ChatScreen
import com.claudecode.app.ui.SettingsScreen
import com.claudecode.app.ui.theme.ClaudeCodeTheme
import com.claudecode.app.ui.theme.TerminalColors

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize settings
        Settings.init(applicationContext)

        enableEdgeToEdge()
        setContent {
            ClaudeCodeTheme {
                var showSettings by remember { mutableStateOf(false) }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = TerminalColors.Background
                ) {
                    if (showSettings) {
                        SettingsScreen(
                            onBack = { showSettings = false }
                        )
                    } else {
                        ChatScreen(
                            onOpenSettings = { showSettings = true }
                        )
                    }
                }
            }
        }
    }
}
