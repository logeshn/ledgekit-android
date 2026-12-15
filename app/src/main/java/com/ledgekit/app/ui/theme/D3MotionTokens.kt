package com.ledgekit.app.ui.theme

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.sqrt

/**
 * Surface & motion token aliases mapped directly to the strict DesignSystemTokens
 * allowed dark palette (#000000, #181818, #1F1F1F, #272727, #313131).
 */
object D3Colors {
    // Theme-aware surface, border, and text tokens backed by LedgeKitDesign.colors
    // (preserves exact dark grayscale palette in Dark Mode while adapting seamlessly to Light Mode).
    val DarkBgApp: Color
        @Composable get() = LedgeKitDesign.colors.background
    val DarkBgWindow: Color
        @Composable get() = LedgeKitDesign.colors.surfacePrimary
    val DarkBgCard: Color
        @Composable get() = LedgeKitDesign.colors.surfacePrimary
    val DarkBgElevated: Color
        @Composable get() = LedgeKitDesign.colors.surfaceSecondary
    val DarkBgInput: Color
        @Composable get() = LedgeKitDesign.colors.surfacePrimaryHover

    val DarkBorderSubtle: Color
        @Composable get() = LedgeKitDesign.colors.borderPrimary
    val DarkBorderMedium: Color
        @Composable get() = LedgeKitDesign.colors.borderSecondary
    val DarkBorderStrong: Color
        @Composable get() = LedgeKitDesign.colors.borderPrimary

    val DarkTextPrimary: Color
        @Composable get() = LedgeKitDesign.colors.textPrimary
    val DarkTextSecondary: Color
        @Composable get() = LedgeKitDesign.colors.textSecondary
    val DarkTextMuted: Color
        @Composable get() = LedgeKitDesign.colors.textTertiary

    val LightBgApp: Color = CoreColors.Grayscale50
    val LightBgTray: Color = CoreColors.Grayscale100
    val LightBgCard: Color = CoreColors.Grayscale00

    val LightBorderSubtle: Color = CoreColors.Grayscale150
    val LightBorderStrong: Color = CoreColors.Grayscale200

    val LightTextPrimary: Color = CoreColors.Grayscale870
    val LightTextSecondary: Color = CoreColors.Grayscale600
    val LightTextMuted: Color = CoreColors.Grayscale500

    // Single restrained hero accent (<80% saturation)
    val SignalPrimary: Color = CoreColors.Primary500
    val SignalLight: Color = CoreColors.Primary500
    val SignalBright: Color = CoreColors.Primary350
    val SignalHover: Color = CoreColors.Primary600
    val SignalSubtle: Color = CoreColors.Primary700.copy(alpha = 0.24f)

    // Semantic status colors
    val Success: Color = CoreColors.Green500
    val Warning: Color = CoreColors.Yellow500
    val Error: Color = CoreColors.Red500
}

object D3Radii {
    val Card: Dp = LedgeKitRadius.R24
    val Sheet: Dp = LedgeKitRadius.R24
    val Panel: Dp = LedgeKitRadius.R16
    val Tile: Dp = LedgeKitRadius.R12
    val Row: Dp = LedgeKitRadius.R8
    val Small: Dp = LedgeKitRadius.R8
    val Xs: Dp = LedgeKitRadius.R4
    val Pill: Dp = LedgeKitRadius.Full

    fun concentricRadiusDp(outerDp: Float, paddingDp: Float): Float =
        maxOf(4f, outerDp - paddingDp)

    fun concentric(outer: Dp, padding: Dp): Dp =
        concentricRadiusDp(outer.value, padding.value).dp
}

object D3SpringMath {
    fun dampingRatio(stiffness: Float, damping: Float): Float {
        require(stiffness > 0f) { "stiffness must be > 0" }
        require(damping > 0f) { "damping must be > 0" }
        return (damping / (2.0 * sqrt(stiffness.toDouble()))).toFloat()
    }
}

enum class D3SpringPreset(val stiffness: Float, val damping: Float) {
    FOLLOW(stiffness = 900f, damping = 50f),
    SETTLE(stiffness = 280f, damping = 22f),
    SOFT(stiffness = 260f, damping = 24f),
    LEAD(stiffness = 620f, damping = 36f),
    TRAIL(stiffness = 190f, damping = 19f),
    POP(stiffness = 520f, damping = 16f),
    FADE(stiffness = 420f, damping = 32f);

    val dampingRatio: Float
        get() = D3SpringMath.dampingRatio(stiffness, damping)
}

object D3Springs {
    fun <T> spec(preset: D3SpringPreset): SpringSpec<T> =
        spring(dampingRatio = preset.dampingRatio, stiffness = preset.stiffness)
}
