package com.ledgekit.app

import com.ledgekit.app.ui.theme.D3Radii
import com.ledgekit.app.ui.theme.D3SpringMath
import com.ledgekit.app.ui.theme.D3SpringPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class D3MotionTokensTest {

    @Test
    fun concentricRadius_subtractsPaddingAndClampsAt4dp() {
        assertEquals(18f, D3Radii.concentricRadiusDp(28f, 10f), 0.001f)
        assertEquals(12f, D3Radii.concentricRadiusDp(18f, 6f), 0.001f)
        assertEquals(4f, D3Radii.concentricRadiusDp(10f, 10f), 0.001f)
        assertEquals(4f, D3Radii.concentricRadiusDp(8f, 16f), 0.001f)
    }

    @Test
    fun springPresets_computeAccuratePhysicalDampingRatios() {
        // follow: 50 / (2 * sqrt(900)) = 50 / 60 = 0.8333
        assertEquals(0.8333f, D3SpringPreset.FOLLOW.dampingRatio, 0.001f)
        // pop: 16 / (2 * sqrt(520)) ~= 0.3508 (bouncy underdamped)
        assertTrue(D3SpringPreset.POP.dampingRatio in 0.30f..0.40f)
        // settle: 22 / (2 * sqrt(280)) ~= 0.6574 (1 subtle overshoot)
        assertTrue(D3SpringPreset.SETTLE.dampingRatio in 0.60f..0.72f)
        // soft: 24 / (2 * sqrt(260)) ~= 0.7442 (smooth panel settling)
        assertTrue(D3SpringPreset.SOFT.dampingRatio in 0.70f..0.80f)

        // All presets must have strictly positive stiffness and damping ratio
        for (preset in D3SpringPreset.entries) {
            assertTrue(preset.stiffness > 0f)
            assertTrue(preset.dampingRatio > 0f)
        }
    }

    @Test
    fun springMath_dampingRatioMatchesAnalyticalFormula() {
        // Critically damped case: k = 100, c = 20 => zeta = 20 / (2 * 10) = 1.0
        assertEquals(1.0f, D3SpringMath.dampingRatio(100f, 20f), 0.0001f)
    }
}
