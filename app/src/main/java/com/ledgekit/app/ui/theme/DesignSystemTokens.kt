package com.ledgekit.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Layer 1: Core Colors — raw brand, semantic, and neutral grayscale palettes.
 * Allowed dark surfaces strictly follow: #000000, #181818, #1F1F1F, #272727, #313131, #131209.
 */
object CoreColors {
    // Grayscale (00 near-white -> 1000 pure black)
    val Grayscale00 = Color(0xFFFFFFFF)
    val Grayscale50 = Color(0xFFF5F5F5)
    val Grayscale100 = Color(0xFFEBEBEB)
    val Grayscale150 = Color(0xFFE0E0E0)
    val Grayscale200 = Color(0xFFD4D4D4)
    val Grayscale250 = Color(0xFFC2C2C2)
    val Grayscale300 = Color(0xFFA3A3A3)
    val Grayscale400 = Color(0xFF9B9B9B)
    val Grayscale450 = Color(0xFF7A7A7A)
    val Grayscale500 = Color(0xFF666666)
    val Grayscale600 = Color(0xFF525252)
    val Grayscale700 = Color(0xFF3D3D3D)
    val Grayscale750 = Color(0xFF313131)
    val Grayscale800 = Color(0xFF272727)
    val Grayscale850 = Color(0xFF1F1F1F)
    val Grayscale870 = Color(0xFF181818)
    val Grayscale900 = Color(0xFF131209)
    val Grayscale950 = Color(0xFF0A0A0A)
    val Grayscale1000 = Color(0xFF000000)

    // Grayscale Alpha Overlays (700 at 16%, 24%, 40%, 64%, 80%)
    val GrayscaleAlpha700_16 = Color(0x293D3D3D)
    val GrayscaleAlpha700_24 = Color(0x3D3D3D3D)
    val GrayscaleAlpha700_40 = Color(0x663D3D3D)
    val GrayscaleAlpha700_64 = Color(0xA33D3D3D)
    val GrayscaleAlpha700_80 = Color(0xCC3D3D3D)

    // Primary (restrained royal blue, <80% saturation)
    val Primary50 = Color(0xFFEFF4FF)
    val Primary150 = Color(0xFFD6E4FF)
    val Primary200 = Color(0xFFADC8FF)
    val Primary350 = Color(0xFF6B9BFF)
    val Primary400 = Color(0xFF4D82F7)
    val Primary500 = Color(0xFF2F66E8)
    val Primary600 = Color(0xFF2554C7)
    val Primary700 = Color(0xFF1E44A3)
    val Primary800 = Color(0xFF17357D)

    // Green (Success)
    val Green100 = Color(0xFFDCFCE7)
    val Green300 = Color(0xFF86EFAC)
    val Green400 = Color(0xFF4ADE80)
    val Green500 = Color(0xFF22C55E)
    val Green600 = Color(0xFF16A34A)
    val Green700 = Color(0xFF15803D)

    // Red (Error)
    val Red100 = Color(0xFFFEE2E2)
    val Red150 = Color(0xFFFECACA)
    val Red200 = Color(0xFFFCA5A5)
    val Red400 = Color(0xFFF87171)
    val Red500 = Color(0xFFEF4444)
    val Red700 = Color(0xFFB91C1C)
    val Red800 = Color(0xFF991B1B)

    // Yellow (Warning)
    val Yellow100 = Color(0xFFFEF3C7)
    val Yellow300 = Color(0xFFFCD34D)
    val Yellow500 = Color(0xFFF59E0B)
    val Yellow700 = Color(0xFFB45309)
    val Yellow800 = Color(0xFF92400E)

    /** Set of exact allowed dark background hex values from the design system. */
    val AllowedDarkBackgrounds: Set<Long> = setOf(
        0xFF000000L,
        0xFF181818L,
        0xFF1F1F1FL,
        0xFF272727L,
        0xFF313131L,
        0xFF131209L
    )
}

object LedgeKitBrandColors {
    val SwiggyOrange = Color(0xFFFC8019)
    val SwiggyOrangeAlt = Color(0xFFF97316)
    val SwiggyOrangeDeep = Color(0xFFEA580C)
    val ZomatoRed = Color(0xFFE23744)
}

object LedgeKitTerminalColors {
    val Bg = Color(0xFF1A1116)
    val Muted = Color(0xFF64748B)
    val Err = Color(0xFFEF4444)
    val Wrn = Color(0xFFF59E0B)
    val Vlt = Color(0xFF22C55E)
    val Inf = Color(0xFF38BDF8)
    val Default = Color(0xFF94A3B8)
}

object LedgeKitCategoryColors {
    val Violet = Color(0xFF8B5CF6)
    val Pink = Color(0xFFEC4899)
    val Cyan = Color(0xFF06B6D4)
    val Purple = Color(0xFFA855F7)
    val Amber = Color(0xFFEAB308)
    val IndigoDeep = Color(0xFF5B3FB8)
    val TealDeep = Color(0xFF0F766E)
    val RoseDeep = Color(0xFFBE185D)
}

object LedgeKitContrastColors {
    val OnBrightGreen = Color(0xFF052E16)
    val OnBrightSky = Color(0xFF082F49)
}

/**
 * Layer 2: Color System — semantic tokens with Light and Dark modes.
 * Every UI element binds to these semantic roles rather than raw hex values.
 */
@Immutable
data class ColorSystem(
    val isDark: Boolean,
    // Canvas & Surfaces
    val background: Color,
    val surfacePrimary: Color,
    val surfacePrimaryHover: Color,
    val surfacePrimarySubtle: Color,
    val surfaceSecondary: Color,
    val surfaceSecondarySubtle: Color,
    val surfaceInverted: Color,
    val surfaceSuccessSubtle: Color,
    val surfaceErrorSubtle: Color,
    val surfaceWarningSubtle: Color,
    // Borders (full all-around strokes or 1dp full-width dividers only)
    val borderPrimary: Color,
    val borderSecondary: Color,
    val borderTertiary: Color,
    val borderActionPrimary: Color,
    val borderSuccess: Color,
    val borderWarning: Color,
    val borderError: Color,
    // Actions
    val actionPrimary: Color,
    val actionPrimaryHover: Color,
    val actionPrimaryClick: Color,
    val actionPrimaryDisabled: Color,
    val actionSecondary: Color,
    val actionSecondaryHover: Color,
    val actionError: Color,
    val actionWarning: Color,
    // Text
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val textInverted: Color,
    val textDisabled: Color,
    val textInfo: Color,
    val textSuccess: Color,
    val textWarning: Color,
    val textError: Color,
    // Icons
    val iconDefault: Color,
    val iconSecondary: Color,
    val iconSubtle: Color,
    val iconInverted: Color,
    // Overlays
    val overlaySm: Color,
    val overlayMd: Color,
    // Hero Text Gradient (the sole permitted gradient — on hero heading text only)
    val heroGradientStart: Color,
    val heroGradientEnd: Color
)

fun darkColorSystem(accentColor: Color = CoreColors.Primary500): ColorSystem = ColorSystem(
    isDark = true,
    background = CoreColors.Grayscale1000,         // #000000
    surfacePrimary = CoreColors.Grayscale870,      // #181818
    surfacePrimaryHover = CoreColors.Grayscale800, // #272727
    surfacePrimarySubtle = CoreColors.Grayscale850,// #1F1F1F
    surfaceSecondary = CoreColors.Grayscale800,    // #272727
    surfaceSecondarySubtle = CoreColors.Grayscale750, // #313131
    surfaceInverted = CoreColors.Grayscale00,
    surfaceSuccessSubtle = CoreColors.Green700.copy(alpha = 0.22f),
    surfaceErrorSubtle = CoreColors.Red700.copy(alpha = 0.22f),
    surfaceWarningSubtle = CoreColors.Yellow700.copy(alpha = 0.22f),
    borderPrimary = CoreColors.Grayscale750,       // #313131
    borderSecondary = CoreColors.Grayscale750,     // #313131
    borderTertiary = CoreColors.Grayscale600,
    borderActionPrimary = accentColor.copy(alpha = 0.72f),
    borderSuccess = CoreColors.Green400,
    borderWarning = CoreColors.Yellow300,
    borderError = CoreColors.Red400,
    actionPrimary = accentColor,
    actionPrimaryHover = accentColor.copy(alpha = 0.85f),
    actionPrimaryClick = accentColor.copy(alpha = 0.75f),
    actionPrimaryDisabled = CoreColors.Grayscale750,
    actionSecondary = CoreColors.Grayscale800,
    actionSecondaryHover = CoreColors.Grayscale750,
    actionError = CoreColors.Red700,
    actionWarning = CoreColors.Yellow500,
    textPrimary = CoreColors.Grayscale50,
    textSecondary = CoreColors.Grayscale200,
    textTertiary = CoreColors.Grayscale400,
    textInverted = CoreColors.Grayscale850,
    textDisabled = CoreColors.Grayscale500,
    textInfo = CoreColors.Primary350,
    textSuccess = CoreColors.Green400,
    textWarning = CoreColors.Yellow500,
    textError = CoreColors.Red400,
    iconDefault = CoreColors.Grayscale50,
    iconSecondary = CoreColors.Grayscale200,
    iconSubtle = CoreColors.Grayscale400,
    iconInverted = CoreColors.Grayscale850,
    overlaySm = CoreColors.GrayscaleAlpha700_24,
    overlayMd = CoreColors.GrayscaleAlpha700_40,
    heroGradientStart = Color(0xFFFFFFFF),
    heroGradientEnd = Color(0xFF9B9B9B)
)

fun lightColorSystem(accentColor: Color = CoreColors.Primary500): ColorSystem = ColorSystem(
    isDark = false,
    background = Color(0xFFF7F9FC),
    surfacePrimary = CoreColors.Grayscale00,
    surfacePrimaryHover = Color(0xFFF1F5F9),
    surfacePrimarySubtle = Color(0xFFF1F5F9),
    surfaceSecondary = Color(0xFFF1F5F9),
    surfaceSecondarySubtle = Color(0xFFE5E9F0),
    surfaceInverted = Color(0xFF0F172A),
    surfaceSuccessSubtle = CoreColors.Green100,
    surfaceErrorSubtle = CoreColors.Red100,
    surfaceWarningSubtle = CoreColors.Yellow100,
    borderPrimary = Color(0xFFE8EEF7),
    borderSecondary = Color(0xFFD7E2F2),
    borderTertiary = CoreColors.Grayscale300,
    borderActionPrimary = accentColor,
    borderSuccess = CoreColors.Green600,
    borderWarning = CoreColors.Yellow700,
    borderError = CoreColors.Red500,
    actionPrimary = accentColor,
    actionPrimaryHover = accentColor.copy(alpha = 0.88f),
    actionPrimaryClick = accentColor.copy(alpha = 0.78f),
    actionPrimaryDisabled = CoreColors.Grayscale200,
    actionSecondary = CoreColors.Grayscale150,
    actionSecondaryHover = CoreColors.Grayscale200,
    actionError = CoreColors.Red700,
    actionWarning = CoreColors.Yellow500,
    textPrimary = CoreColors.Grayscale870,
    textSecondary = CoreColors.Grayscale600,
    textTertiary = CoreColors.Grayscale500,
    textInverted = CoreColors.Grayscale00,
    textDisabled = CoreColors.Grayscale400,
    textInfo = CoreColors.Primary600,
    textSuccess = CoreColors.Green700,
    textWarning = CoreColors.Yellow700,
    textError = CoreColors.Red700,
    iconDefault = CoreColors.Grayscale870,
    iconSecondary = CoreColors.Grayscale600,
    iconSubtle = CoreColors.Grayscale500,
    iconInverted = CoreColors.Grayscale00,
    overlaySm = CoreColors.GrayscaleAlpha700_16,
    overlayMd = CoreColors.GrayscaleAlpha700_24,
    heroGradientStart = Color(0xFF000000),
    heroGradientEnd = Color(0xFF666666)
)

val LocalColorSystem = staticCompositionLocalOf { darkColorSystem() }

object LedgeKitDesign {
    val colors: ColorSystem
        @Composable get() = LocalColorSystem.current
}

/**
 * Exact Spacing Token Scale (0, 2, 4, 8, 12, 16, 24, 32, 40, 48, 64, 80, 96).
 */
object LedgeKitSpacing {
    val S0: Dp = 0.dp
    val S25: Dp = 2.dp
    val S50: Dp = 4.dp
    val S75: Dp = 8.dp
    val S100: Dp = 12.dp
    val S200: Dp = 16.dp
    val S300: Dp = 24.dp
    val S400: Dp = 32.dp
    val S500: Dp = 40.dp
    val S600: Dp = 48.dp
    val S700: Dp = 64.dp
    val S800: Dp = 80.dp
    val S900: Dp = 96.dp

    val AllStepsDp: List<Int> = listOf(0, 2, 4, 8, 12, 16, 24, 32, 40, 48, 64, 80, 96)
}

/**
 * Exact Tailwind Corner Radius Scale + Nested Radius Formula:
 * When gap < 32 and (outer - gap) > 2, inner = snapToTailwindRadius(outer - gap).
 */
object LedgeKitRadius {
    val R0: Dp = 0.dp
    val R2: Dp = 2.dp
    val R4: Dp = 4.dp
    val R6: Dp = 6.dp
    val R8: Dp = 8.dp
    val R12: Dp = 12.dp
    val R16: Dp = 16.dp
    val R24: Dp = 24.dp
    val Full: Dp = 9999.dp

    val TailwindSteps: List<Float> = listOf(0f, 2f, 4f, 6f, 8f, 12f, 16f, 24f)

    fun snapToTailwindRadius(valueDp: Float): Float {
        if (valueDp <= 0f) return 0f
        if (valueDp >= 9999f) return 9999f
        return TailwindSteps.minByOrNull { kotlin.math.abs(it - valueDp) } ?: 0f
    }

    fun nestedRadiusDp(outerDp: Float, gapDp: Float): Float {
        if (gapDp >= 32f) return 0f
        val diff = outerDp - gapDp
        return if (diff > 2f) snapToTailwindRadius(diff) else 0f
    }

    fun nested(outer: Dp, gap: Dp): Dp = nestedRadiusDp(outer.value, gap.value).dp
}

/**
 * Named Text Styles strictly locked to the Tailwind type scale (12..60sp).
 * No italic styles; weights capped at SemiBold (never ExtraBold/Black).
 */
object LedgeKitTextStyles {
    val Heading1 = TextStyle(fontSize = 60.sp, lineHeight = 60.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Normal)
    val Heading2 = TextStyle(fontSize = 48.sp, lineHeight = 48.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Normal)
    val Heading3 = TextStyle(fontSize = 36.sp, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Normal)
    val Heading4 = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Normal)
    val Heading5 = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Normal)
    val Heading6 = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Normal)

    val Title1 = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Normal)
    val Title2 = TextStyle(fontSize = 18.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Normal)
    val Title3 = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Normal)
    val Title4 = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Normal)
    val Title5 = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Normal)

    val Body1 = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Normal)
    val Body2 = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Normal)
    val Body3 = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal, fontStyle = FontStyle.Normal)
    val Body4 = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Normal)
    val Body5 = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Normal)
    val Body6 = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal, fontStyle = FontStyle.Normal)

    val ButtonLg = TextStyle(fontSize = 18.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Normal)
    val ButtonMd = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Normal)
    val ButtonSm = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Normal)
    val ButtonXsm = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Normal)

    val Caption1 = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Normal)
    val Caption2 = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal, fontStyle = FontStyle.Normal)
    val Caption3 = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Normal)
    val Caption4 = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Normal)
    val Caption5 = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal, fontStyle = FontStyle.Normal)
    val Micro = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Normal)
    val MicroSm = TextStyle(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Normal)
    val MicroXs = TextStyle(fontSize = 9.sp, lineHeight = 11.sp, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Normal)

    /** Monospace tabular style for numeric financial figures. */
    fun numeric(base: TextStyle): TextStyle = base.copy(
        fontFamily = FontFamily.Monospace,
        fontFeatureSettings = "tnum"
    )
}

/**
 * Weighted deceleration motion tokens: cubic-bezier(0.22, 1, 0.36, 1).
 * 500ms for layout/position changes, 300ms for state/color/opacity shifts.
 */
object LedgeKitLetterSpacing {
    val Tighter = (-1.2).sp
    val Tight = (-0.5).sp
    val Snug = (-0.2).sp
    val Normal = 0.sp
    val Wide = 0.4.sp
    val Wider = 0.6.sp
    val Widest = 1.2.sp
}

object LedgeKitMotion {
    val EaseOutExpo = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    const val DurationLayout: Int = 500
    const val DurationState: Int = 300

    fun <T> layoutTween(delayMillis: Int = 0): TweenSpec<T> =
        tween(durationMillis = DurationLayout, delayMillis = delayMillis, easing = EaseOutExpo)

    fun <T> stateTween(delayMillis: Int = 0): TweenSpec<T> =
        tween(durationMillis = DurationState, delayMillis = delayMillis, easing = EaseOutExpo)
}
