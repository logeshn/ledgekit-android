package com.ledgekit.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

val LedgeKitTypography = Typography(
    displayLarge = LedgeKitTextStyles.Heading2,
    displayMedium = LedgeKitTextStyles.Heading3,
    headlineLarge = LedgeKitTextStyles.Heading4,
    headlineMedium = LedgeKitTextStyles.Heading5,
    headlineSmall = LedgeKitTextStyles.Heading6,
    titleLarge = LedgeKitTextStyles.Title1,
    titleMedium = LedgeKitTextStyles.Title3,
    titleSmall = LedgeKitTextStyles.Title4,
    bodyLarge = LedgeKitTextStyles.Body3,
    bodyMedium = LedgeKitTextStyles.Body6,
    bodySmall = LedgeKitTextStyles.Caption5,
    labelLarge = LedgeKitTextStyles.ButtonSm,
    labelMedium = LedgeKitTextStyles.Caption3,
    labelSmall = LedgeKitTextStyles.Caption4
)

@Composable
fun LedgeKitTheme(
    darkTheme: Boolean = true,
    accentHex: Long = 0xFF2F66E8,
    content: @Composable () -> Unit
) {
    val accent = Color(accentHex)
    val colorSystem = if (darkTheme) darkColorSystem(accent) else lightColorSystem(accent)

    val materialColors = if (darkTheme) {
        darkColorScheme(
            primary = colorSystem.actionPrimary,
            onPrimary = Color.White,
            primaryContainer = colorSystem.actionPrimary.copy(alpha = 0.16f),
            onPrimaryContainer = colorSystem.textPrimary,
            secondary = colorSystem.textSuccess,
            onSecondary = colorSystem.textInverted,
            background = colorSystem.background,
            surface = colorSystem.surfacePrimary,
            surfaceVariant = colorSystem.surfaceSecondary,
            onBackground = colorSystem.textPrimary,
            onSurface = colorSystem.textPrimary,
            onSurfaceVariant = colorSystem.textTertiary,
            outline = colorSystem.borderPrimary,
            error = colorSystem.textError
        )
    } else {
        lightColorScheme(
            primary = colorSystem.actionPrimary,
            onPrimary = Color.White,
            primaryContainer = colorSystem.actionPrimary.copy(alpha = 0.12f),
            onPrimaryContainer = colorSystem.textPrimary,
            secondary = colorSystem.textSuccess,
            onSecondary = Color.White,
            background = colorSystem.background,
            surface = colorSystem.surfacePrimary,
            surfaceVariant = colorSystem.surfaceSecondary,
            onBackground = colorSystem.textPrimary,
            onSurface = colorSystem.textPrimary,
            onSurfaceVariant = colorSystem.textSecondary,
            outline = colorSystem.borderPrimary,
            error = colorSystem.textError
        )
    }

    CompositionLocalProvider(LocalColorSystem provides colorSystem) {
        MaterialTheme(
            colorScheme = materialColors,
            typography = LedgeKitTypography,
            content = content
        )
    }
}
