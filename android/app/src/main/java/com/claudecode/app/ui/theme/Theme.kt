package com.claudecode.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.view.WindowCompat

// Black and amber color palette
object TerminalColors {
    val Background = Color(0xFF000000)       // Pure black
    val Surface = Color(0xFF121212)          // Near black
    val SurfaceVariant = Color(0xFF1E1E1E)   // Dark gray
    val Primary = Color(0xFFFFBF00)          // Amber
    val PrimaryVariant = Color(0xFFE5AC00)
    val Secondary = Color(0xFFFF9800)        // Orange accent
    val SecondaryVariant = Color(0xFFFFAB40)
    val Error = Color(0xFFCF6679)
    val Warning = Color(0xFFFFBF00)
    val OnBackground = Color(0xFFE0E0E0)
    val OnSurface = Color(0xFFE0E0E0)
    val OnPrimary = Color(0xFF000000)
    val OnSecondary = Color(0xFF000000)
    val UserBubble = Color(0xFF2A2000)       // Dark amber tint
    val AssistantBubble = Color(0xFF1A1A1A)  // Dark gray
    val ToolBubble = Color(0xFF1E1A10)       // Subtle amber tint
    val CodeBackground = Color(0xFF0A0A0A)   // Near black
}

private val DarkColorScheme = darkColorScheme(
    primary = TerminalColors.Primary,
    onPrimary = TerminalColors.OnPrimary,
    secondary = TerminalColors.Secondary,
    onSecondary = TerminalColors.OnSecondary,
    background = TerminalColors.Background,
    onBackground = TerminalColors.OnBackground,
    surface = TerminalColors.Surface,
    onSurface = TerminalColors.OnSurface,
    surfaceVariant = TerminalColors.SurfaceVariant,
    error = TerminalColors.Error,
    onError = Color.White
)

// Keep same dark theme for light mode too (terminal aesthetic)
private val LightColorScheme = DarkColorScheme

@Composable
fun ClaudeCodeTheme(
    darkTheme: Boolean = true, // Always use dark theme for terminal look
    content: @Composable () -> Unit
) {
    val colorScheme = DarkColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            window.navigationBarColor = colorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
