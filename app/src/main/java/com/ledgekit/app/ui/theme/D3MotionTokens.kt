package com.ledgekit.app.ui.theme

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.sqrt

/**
 * D3 Motion Pro visual & physics tokens for LedgeKit.
 *
 * Design principles:
 * - Zero blue-tinted dark cards (pure neutral charcoal obsidian #09090B -> #141417 -> #1C1C20).
 * - Single hero accent (Royal Signal Blue #2563EB / #3B82F6) + restrained semantic status hues.
 * - Concentric corner radii: innerRadius = max(4dp, outerRadius - padding).
 * - Physical spring presets derived from (stiffness, damping) via zeta = damping / (2 * sqrt(stiffness)).
 */
object D3Colors {
    // Dark theme neutral obsidian surfaces (zero blue tint)
    val DarkBgApp = Color(0xFF09090B)
    val DarkBgWindow = Color(0xFF0F0F12)
    val DarkBgCard = Color(0xFF141417)
    val DarkBgElevated = Color(0xFF1C1C20)
    val DarkBgInput = Color(0xFF101014)

    val DarkBorderSubtle = Color(0x14FFFFFF) // rgba(255,255,255,0.08)
    val DarkBorderMedium = Color(0x24FFFFFF) // rgba(255,255,255,0.14)
    val DarkBorderStrong = Color(0xFF27272A)

    val DarkTextPrimary = Color(0xFFF4F4F5)
    val DarkTextSecondary = Color(0xFF9095A2)
    val DarkTextMuted = Color(0xFF5A6070)

    // Light theme airy warm neutral surfaces
    val LightBgApp = Color(0xFFF7F7F5)
    val LightBgTray = Color(0xFFEEEEEA)
    val LightBgCard = Color(0xFFFFFFFF)

    val LightBorderSubtle = Color(0x0F000000) // rgba(0,0,0,0.06)
    val LightBorderStrong = Color(0xFFE4E4E0)

    val LightTextPrimary = Color(0xFF141416)
    val LightTextSecondary = Color(0xFF5C5C58)
    val LightTextMuted = Color(0xFF8B8B87)

    // Single hero accent (Royal Signal Blue)
    val SignalPrimary = Color(0xFF2563EB)
    val SignalLight = Color(0xFF2F5BFF)
    val SignalBright = Color(0xFF3B82F6)
    val SignalHover = Color(0xFF1D4ED8)
    val SignalSubtle = Color(0x262563EB)

    // Semantic status colors
    val Success = Color(0xFF22C55E)
    val Warning = Color(0xFFF59E0B)
    val Error = Color(0xFFEF4444)
}

object D3Radii {
    val Card: Dp = 28.dp
    val Sheet: Dp = 24.dp
    val Panel: Dp = 18.dp
    val Tile: Dp = 14.dp
    val Row: Dp = 12.dp
    val Small: Dp = 8.dp
    val Xs: Dp = 6.dp
    val Pill: Dp = 999.dp

    /** Pure math concentric radius formula: inner = max(4dp, outer - padding). */
    fun concentricRadiusDp(outerDp: Float, paddingDp: Float): Float =
        maxOf(4f, outerDp - paddingDp)

    /** Compose Dp helper for nested concentric surfaces. */
    fun concentric(outer: Dp, padding: Dp): Dp =
        concentricRadiusDp(outer.value, padding.value).dp
}

/** Pure JVM-testable spring physics math for D3 Motion Pro presets. */
object D3SpringMath {
    fun dampingRatio(stiffness: Float, damping: Float): Float {
        require(stiffness > 0f) { "stiffness must be > 0" }
        require(damping > 0f) { "damping must be > 0" }
        return (damping / (2.0 * sqrt(stiffness.toDouble()))).toFloat()
    }
}

enum class D3SpringPreset(val stiffness: Float, val damping: Float) {
    /** Pointer tracking & drag — fast, near-critically damped. */
    FOLLOW(stiffness = 900f, damping = 50f),
    /** Drag release, snap landing, number roll — 1 subtle overshoot. */
    SETTLE(stiffness = 280f, damping = 22f),
    /** Large panels, sheets, progress fills, layout shifts. */
    SOFT(stiffness = 260f, damping = 24f),
    /** Leading edge of elastic indicator pills. */
    LEAD(stiffness = 620f, damping = 36f),
    /** Trailing edge of elastic indicator pills. */
    TRAIL(stiffness = 190f, damping = 19f),
    /** Icon bounce, tactile press release, badge pop. */
    POP(stiffness = 520f, damping = 16f),
    /** Opacity crossfades and subtle micro-slides. */
    FADE(stiffness = 420f, damping = 32f);

    val dampingRatio: Float
        get() = D3SpringMath.dampingRatio(stiffness, damping)
}

object D3Springs {
    fun <T> spec(preset: D3SpringPreset): SpringSpec<T> =
        spring(dampingRatio = preset.dampingRatio, stiffness = preset.stiffness)
}
