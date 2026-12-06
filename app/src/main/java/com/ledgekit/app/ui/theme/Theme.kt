package com.ledgekit.app.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun LedgeKitTheme(
    darkTheme: Boolean = true,
    accentHex: Long = 0xFF6366F1,
    content: @Composable () -> Unit
) {
    val accent = Color(accentHex)
    val colors = if (darkTheme) {
        darkColorScheme(
            primary = accent,
            secondary = accent.copy(alpha = 0.8f),
            background = Color(0xFF0F1117),
            surface = Color(0xFF181B24),
            surfaceVariant = Color(0xFF232735),
            onBackground = Color(0xFFF3F4F6),
            onSurface = Color(0xFFF3F4F6)
        )
    } else {
        lightColorScheme(
            primary = accent,
            secondary = accent.copy(alpha = 0.8f),
            background = Color(0xFFF8F9FA),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFF1F3F5),
            onBackground = Color(0xFF18181B),
            onSurface = Color(0xFF18181B)
        )
    }

    MaterialTheme(colorScheme = colors, content = content)
}
