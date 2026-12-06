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
            onPrimary = Color.White,
            primaryContainer = accent.copy(alpha = 0.18f),
            onPrimaryContainer = Color(0xFFE0E7FF),
            secondary = Color(0xFF10B981),
            background = Color(0xFF0B0E14),
            surface = Color(0xFF131823),
            surfaceVariant = Color(0xFF1C2333),
            onBackground = Color(0xFFF8FAFC),
            onSurface = Color(0xFFF1F5F9),
            onSurfaceVariant = Color(0xFF94A3B8),
            outline = Color(0xFF283145)
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accent.copy(alpha = 0.12f),
            onPrimaryContainer = Color(0xFF312E81),
            secondary = Color(0xFF059669),
            background = Color(0xFFF4F6FA),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFEFF2F7),
            onBackground = Color(0xFF0F172A),
            onSurface = Color(0xFF0F172A),
            onSurfaceVariant = Color(0xFF64748B),
            outline = Color(0xFFE2E8F0)
        )
    }

    MaterialTheme(colorScheme = colors, content = content)
}
