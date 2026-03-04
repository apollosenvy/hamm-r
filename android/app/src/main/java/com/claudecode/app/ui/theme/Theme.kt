package com.claudecode.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

// Molten forge palette -- heat radiates from amber core
object TerminalColors {
    // Void tiers
    val Background = Color(0xFF050508)         // Deep void
    val Surface = Color(0xFF0C0C10)            // Raised surface
    val SurfaceVariant = Color(0xFF141418)     // Card / elevated
    val SurfaceBright = Color(0xFF1C1C22)      // Highlighted surface

    // Molten core
    val Primary = Color(0xFFFFBF00)            // Liquid gold
    val PrimaryDim = Color(0xFFCC9900)         // Cooled gold
    val PrimaryGlow = Color(0xFFFFD54F)        // Hot gold
    val Ember = Color(0xFFFF8F00)              // Deep ember
    val EmberGlow = Color(0xFFFFAB40)          // Bright ember

    // Functional
    val Error = Color(0xFFEF5350)
    val ErrorDim = Color(0xFFB71C1C)
    val Warning = Color(0xFFFFBF00)
    val Success = Color(0xFF66BB6A)

    // Text
    val OnBackground = Color(0xFFD8D8DC)
    val OnSurface = Color(0xFFD8D8DC)
    val OnSurfaceDim = Color(0xFF8A8A92)
    val OnPrimary = Color(0xFF0A0A00)

    // Bubbles
    val UserBubble = Color(0xFF1A1608)         // Dark warm
    val UserBubbleEdge = Color(0xFF2A2210)     // Slightly lighter edge
    val AssistantBubble = Color(0xFF0E0E14)    // Cool dark
    val AssistantAccent = Color(0xFFFFBF00)    // Left bar
    val ToolBubble = Color(0xFF12100C)         // Warm-tinted dark
    val SystemBubble = Color(0xFF1A0808)       // Error-tinted dark

    // Code
    val CodeBackground = Color(0xFF08080C)     // Deepest void
    val CodeAccent = Color(0xFF3D3200)         // Subtle gold for border
    val CodeText = Color(0xFFE0C878)           // Warm gold for code
    val InlineCodeBg = Color(0xFF1A1810)       // Subtle warm bg

    // Misc
    val Divider = Color(0xFF1E1E24)
    val Shimmer = Color(0x1AFFBF00)            // 10% gold overlay
}

// Gradient brushes for reuse
object ForgeBrushes {
    val surfaceGlow = Brush.verticalGradient(
        colors = listOf(
            TerminalColors.Surface,
            TerminalColors.Background,
        )
    )

    val topBarGradient = Brush.verticalGradient(
        colors = listOf(
            TerminalColors.SurfaceVariant,
            TerminalColors.Surface,
        )
    )

    val inputBarGradient = Brush.verticalGradient(
        colors = listOf(
            TerminalColors.Surface,
            TerminalColors.SurfaceVariant,
        )
    )

    val emptyStateGlow = Brush.radialGradient(
        colors = listOf(
            TerminalColors.Primary.copy(alpha = 0.06f),
            Color.Transparent,
        ),
        radius = 400f
    )

    fun activeTabUnderline() = Brush.horizontalGradient(
        colors = listOf(
            Color.Transparent,
            TerminalColors.Primary,
            TerminalColors.PrimaryGlow,
            TerminalColors.Primary,
            Color.Transparent,
        )
    )

    fun sendButtonGlow() = Brush.radialGradient(
        colors = listOf(
            TerminalColors.PrimaryGlow,
            TerminalColors.Primary,
        )
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = TerminalColors.Primary,
    onPrimary = TerminalColors.OnPrimary,
    secondary = TerminalColors.Ember,
    onSecondary = TerminalColors.OnPrimary,
    background = TerminalColors.Background,
    onBackground = TerminalColors.OnBackground,
    surface = TerminalColors.Surface,
    onSurface = TerminalColors.OnSurface,
    surfaceVariant = TerminalColors.SurfaceVariant,
    error = TerminalColors.Error,
    onError = Color.White
)

@Composable
fun ClaudeCodeTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = DarkColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = TerminalColors.Background.toArgb()
            window.navigationBarColor = TerminalColors.Background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
