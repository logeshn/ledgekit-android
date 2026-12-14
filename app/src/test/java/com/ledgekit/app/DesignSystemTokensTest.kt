package com.ledgekit.app

import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitMotion
import com.ledgekit.app.ui.theme.LedgeKitRadius
import com.ledgekit.app.ui.theme.LedgeKitSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.ui.theme.darkColorSystem
import com.ledgekit.app.ui.theme.lightColorSystem
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignSystemTokensTest {

    @Test
    fun spacingScale_matchesExact13Steps() {
        assertEquals(
            listOf(0, 2, 4, 8, 12, 16, 24, 32, 40, 48, 64, 80, 96),
            LedgeKitSpacing.AllStepsDp
        )
    }

    @Test
    fun nestedRadiusFormula_followsOuterMinusGapAndSnapsToTailwind() {
        // Card at 16dp with 8dp padding -> 8dp inner radius
        assertEquals(8f, LedgeKitRadius.nestedRadiusDp(16f, 8f), 0.001f)
        // Floating nav bar 24dp with 8dp padding -> 16dp inner pill radius
        assertEquals(16f, LedgeKitRadius.nestedRadiusDp(24f, 8f), 0.001f)
        // Result <= 2dp returns 0dp (square)
        assertEquals(0f, LedgeKitRadius.nestedRadiusDp(8f, 6f), 0.001f)
        // Gap >= 32dp does not apply formula
        assertEquals(0f, LedgeKitRadius.nestedRadiusDp(48f, 32f), 0.001f)
    }

    @Test
    fun darkColorSystem_usesOnlyAllowedDarkSurfaces() {
        val dark = darkColorSystem()
        assertTrue(dark.isDark)
        assertEquals(CoreColors.Grayscale1000, dark.background)
        assertEquals(CoreColors.Grayscale870, dark.surfacePrimary)
        assertEquals(CoreColors.Grayscale850, dark.surfacePrimarySubtle)
        assertEquals(CoreColors.Grayscale800, dark.surfaceSecondary)
        assertEquals(CoreColors.Grayscale750, dark.borderPrimary)
        // Hero text gradient stops: #FFFFFF -> #9B9B9B
        assertEquals(Color(0xFFFFFFFF), dark.heroGradientStart)
        assertEquals(Color(0xFF9B9B9B), dark.heroGradientEnd)
    }

    @Test
    fun lightColorSystem_mirrorsDarkAndSetsLightHeroGradient() {
        val light = lightColorSystem()
        assertFalse(light.isDark)
        assertEquals(CoreColors.Grayscale50, light.background)
        assertEquals(CoreColors.Grayscale00, light.surfacePrimary)
        // Hero text gradient stops: #000000 -> #666666
        assertEquals(Color(0xFF000000), light.heroGradientStart)
        assertEquals(Color(0xFF666666), light.heroGradientEnd)
    }

    @Test
    fun typography_noItalicsAndNoWeightsAboveSemiBold() {
        val styles = listOf(
            LedgeKitTextStyles.Heading1,
            LedgeKitTextStyles.Heading4,
            LedgeKitTextStyles.Heading6,
            LedgeKitTextStyles.Title1,
            LedgeKitTextStyles.Body1,
            LedgeKitTextStyles.ButtonMd,
            LedgeKitTextStyles.Caption4
        )
        for (style in styles) {
            assertEquals(FontStyle.Normal, style.fontStyle)
            val weight = style.fontWeight ?: FontWeight.Normal
            assertTrue("Weight must not exceed Bold/SemiBold", weight.weight <= FontWeight.Bold.weight)
        }
    }

    @Test
    fun motionTokens_use500msLayoutAnd300msState() {
        assertEquals(500, LedgeKitMotion.DurationLayout)
        assertEquals(300, LedgeKitMotion.DurationState)
    }
}
