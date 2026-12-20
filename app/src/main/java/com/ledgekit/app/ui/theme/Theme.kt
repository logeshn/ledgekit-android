package com.ledgekit.app.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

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

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            @Suppress("DEPRECATION")
            window.statusBarColor = colorSystem.background.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = colorSystem.surfacePrimary.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    val materialColors = if (darkTheme) {
        darkColorScheme(
            primary = colorSystem.actionPrimary,
            onPrimary = Color.White,
            primaryContainer = colorSystem.actionPrimary.copy(alpha = 0.20f),
            onPrimaryContainer = colorSystem.textPrimary,
            secondary = colorSystem.textSuccess,
            onSecondary = colorSystem.textInverted,
            secondaryContainer = Color(0xFF1E3A5F),
            onSecondaryContainer = Color(0xFF93C5FD),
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
            primaryContainer = colorSystem.actionPrimary.copy(alpha = 0.14f),
            onPrimaryContainer = colorSystem.textPrimary,
            secondary = colorSystem.textSuccess,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFEAF1FF),
            onSecondaryContainer = Color(0xFF1D4ED8),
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
