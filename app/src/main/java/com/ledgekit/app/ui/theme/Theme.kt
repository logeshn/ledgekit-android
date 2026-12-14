package com.ledgekit.app.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

val D3Typography = Typography(
    displayLarge = TextStyle(
        fontSize = 36.sp,
        lineHeight = 42.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.03).em
    ),
    headlineLarge = TextStyle(
        fontSize = 30.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.028).em
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.025).em
    ),
    headlineSmall = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.02).em
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.01).em
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.04.em
    )
)

@Composable
fun LedgeKitTheme(
    darkTheme: Boolean = true,
    accentHex: Long = 0xFF2563EB,
    content: @Composable () -> Unit
) {
    val accent = Color(accentHex)
    val colors = if (darkTheme) {
        darkColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accent.copy(alpha = 0.16f),
            onPrimaryContainer = Color(0xFFDBEAFE),
            secondary = D3Colors.Success,
            onSecondary = Color(0xFF052E16),
            background = D3Colors.DarkBgApp,
            surface = D3Colors.DarkBgCard,
            surfaceVariant = D3Colors.DarkBgElevated,
            onBackground = D3Colors.DarkTextPrimary,
            onSurface = D3Colors.DarkTextPrimary,
            onSurfaceVariant = D3Colors.DarkTextSecondary,
            outline = D3Colors.DarkBorderStrong,
            error = D3Colors.Error
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accent.copy(alpha = 0.12f),
            onPrimaryContainer = Color(0xFF1E3A8A),
            secondary = D3Colors.Success,
            onSecondary = Color.White,
            background = D3Colors.LightBgApp,
            surface = D3Colors.LightBgCard,
            surfaceVariant = D3Colors.LightBgTray,
            onBackground = D3Colors.LightTextPrimary,
            onSurface = D3Colors.LightTextPrimary,
            onSurfaceVariant = D3Colors.LightTextSecondary,
            outline = D3Colors.LightBorderStrong,
            error = D3Colors.Error
        )
    }

    MaterialTheme(
        colorScheme = colors,
        typography = D3Typography,
        content = content
    )
}
