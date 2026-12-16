package com.ledgekit.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ledgekit.app.ui.components.LedgeKitFloatingNavBar
import com.ledgekit.app.ui.components.LedgeKitNavItem
import com.ledgekit.app.ui.components.TactileAnimatedBreakdownBar
import com.ledgekit.app.ui.components.TactileChunkedProgressBar
import com.ledgekit.app.ui.components.TactileCircularProgressRing
import com.ledgekit.app.ui.components.TactileExpandableAccordionCard
import com.ledgekit.app.ui.components.TactileSegmentedDotRow
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LedgeKitUiComponentsInstrumentedTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun floatingNavBarSwitchesTabsAndExposesSelectedSemantics() {
        var selectedTab by mutableIntStateOf(0)
        val navItems = listOf(
            LedgeKitNavItem(0, "Home", Icons.Default.Home),
            LedgeKitNavItem(1, "Activity", Icons.AutoMirrored.Filled.ReceiptLong),
            LedgeKitNavItem(2, "Budgets", Icons.Default.PieChart),
            LedgeKitNavItem(3, "Insights", Icons.Default.Analytics),
            LedgeKitNavItem(4, "More", Icons.Default.MoreHoriz)
        )

        composeRule.setContent {
            LedgeKitTheme(darkTheme = false) {
                LedgeKitFloatingNavBar(
                    items = navItems,
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it }
                )
            }
        }

        composeRule.onNodeWithText("Home").assertIsSelected()
        composeRule.onNodeWithText("Budgets").assertIsNotSelected()

        composeRule.onNodeWithText("Budgets").performClick()
        composeRule.waitForIdle()

        assertEquals(2, selectedTab)
        composeRule.onNodeWithText("Budgets").assertIsSelected()
        composeRule.onNodeWithText("Home").assertIsNotSelected()
    }

    @Test
    fun expandableAccordionCardTogglesContentAndStateDescription() {
        var expanded by mutableStateOf(false)

        composeRule.setContent {
            LedgeKitTheme(darkTheme = false) {
                TactileExpandableAccordionCard(
                    title = "Biryani & Mandhi",
                    countLabel = "286 orders",
                    expanded = expanded,
                    onToggle = { expanded = !expanded }
                ) {
                    Text("Chicken Biryani")
                }
            }
        }

        composeRule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed")
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Chicken Biryani").assertDoesNotExist()

        composeRule.onNodeWithText("Biryani & Mandhi").performClick()
        composeRule.waitForIdle()

        assertTrue(expanded)
        composeRule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded")
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Chicken Biryani").assertIsDisplayed()
    }

    @Test
    fun tactileMotionComponentsExposeMergedTalkBackSemantics() {
        composeRule.setContent {
            LedgeKitTheme(darkTheme = false) {
                Column {
                    TactileCircularProgressRing(
                        progress = 0.75f,
                        labelOverride = "75%"
                    )
                    TactileSegmentedDotRow(
                        filledCount = 3,
                        totalCount = 5
                    )
                    TactileAnimatedBreakdownBar(
                        label = "Food & Dining",
                        valueText = "₹4,250",
                        fraction = 0.65f,
                        barColor = Color(0xFF1D63ED)
                    )
                    TactileChunkedProgressBar(progress = 0.60f)
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("75%").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("3 of 5").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Food & Dining, ₹4,250").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("60 percent progress").assertIsDisplayed()
    }

    @Test
    fun lightAndDarkThemesMaintainHighTextToSurfaceLuminanceContrast() {
        var lightBgLum = 0f
        var lightTextLum = 0f
        var darkBgLum = 0f
        var darkTextLum = 0f

        composeRule.setContent {
            LedgeKitTheme(darkTheme = false) {
                val cs = LedgeKitDesign.colors
                lightBgLum = cs.surfacePrimary.luminance()
                lightTextLum = cs.textPrimary.luminance()
            }
            LedgeKitTheme(darkTheme = true) {
                val cs = LedgeKitDesign.colors
                darkBgLum = cs.surfacePrimary.luminance()
                darkTextLum = cs.textPrimary.luminance()
            }
        }

        composeRule.waitForIdle()
        assertTrue("Light theme surface should be brighter than primary text", lightBgLum > lightTextLum + 0.5f)
        assertTrue("Dark theme primary text should be brighter than surface", darkTextLum > darkBgLum + 0.5f)
    }
}
