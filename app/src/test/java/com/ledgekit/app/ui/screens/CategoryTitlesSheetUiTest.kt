package com.ledgekit.app.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.CategoryTitleItem
import com.ledgekit.app.ui.theme.LedgeKitTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class CategoryTitlesSheetUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val billsCategory = CategoryEntity(
        id = 7L,
        name = "Bills & Utilities",
        colorHex = 0xFF0284C7L,
        isIncome = false,
        iconKey = "pack:bills"
    )

    private val sampleTitles = listOf(
        CategoryTitleItem("SunDirect Recharge", txCount = 5, totalPaise = 246500L, lastDateMillis = 1_758_500_000_000L),
        CategoryTitleItem("Sun Direct Recharge", txCount = 4, totalPaise = 121900L, lastDateMillis = 1_755_500_000_000L),
        CategoryTitleItem("EB - Karur", txCount = 4, totalPaise = 858500L, lastDateMillis = 1_763_800_000_000L)
    )

    @Test
    fun categoryTitlesDialog_shows3dCategoryHeaderDuplicateHintAndMergesPair() {
        var mergedSources: Set<String> = emptySet()
        var mergedTarget = ""

        composeRule.setContent {
            LedgeKitTheme(darkTheme = false) {
                CategoryTitlesDialog(
                    category = billsCategory,
                    parentName = null,
                    titles = sampleTitles,
                    currencySymbol = "₹",
                    onRenameOrMergeTitles = { sources, target ->
                        mergedSources = sources
                        mergedTarget = target
                    },
                    onAddTitle = {},
                    onEditCategoryDetails = {},
                    onDismiss = {},
                    wrapInDialog = false
                )
            }
        }

        composeRule.onNodeWithText("Bills & Utilities").assertIsDisplayed()
        composeRule.onNodeWithText("SunDirect Recharge").assertIsDisplayed()
        composeRule.onNodeWithText("Sun Direct Recharge").assertIsDisplayed()
        composeRule.onNodeWithText("Merge pair").assertIsDisplayed()

        // Tap Merge pair -> opens Merge dialog with 2 titles pre-selected -> confirm
        composeRule.onNodeWithText("Merge pair").performClick()
        composeRule.onNodeWithText("Merge titles in Bills & Utilities").assertIsDisplayed()
        composeRule.onNodeWithText("Merge 2 titles").performClick()

        assertEquals(setOf("SunDirect Recharge", "Sun Direct Recharge"), mergedSources)
        assertEquals("SunDirect Recharge", mergedTarget)
    }

    @Test
    fun categoryTitlesDialog_editTitleDetectsCollisionAndRenames() {
        var renamedSources: Set<String> = emptySet()
        var renamedTarget = ""

        composeRule.setContent {
            LedgeKitTheme(darkTheme = false) {
                CategoryTitlesDialog(
                    category = billsCategory,
                    parentName = null,
                    titles = sampleTitles,
                    currencySymbol = "₹",
                    onRenameOrMergeTitles = { sources, target ->
                        renamedSources = sources
                        renamedTarget = target
                    },
                    onAddTitle = {},
                    onEditCategoryDetails = {},
                    onDismiss = {},
                    wrapInDialog = false
                )
            }
        }

        // Click first Edit button (SunDirect Recharge) and rename to "Sun Direct Recharge" (collision!)
        composeRule.onAllNodesWithText("Edit").onFirst().performClick()
        composeRule.onNodeWithText("Edit title").assertIsDisplayed()
        composeRule.onNodeWithText("Title in Bills & Utilities").performTextClearance()
        composeRule.onNodeWithText("Title in Bills & Utilities").performTextInput("Sun Direct Recharge")
        composeRule.onNodeWithText("Merge & save").assertIsDisplayed().performClick()

        assertEquals(setOf("SunDirect Recharge"), renamedSources)
        assertEquals("Sun Direct Recharge", renamedTarget)
    }

    @Test
    fun categoryTitlesDialog_addTitleCallbackFires() {
        var addedTitle = ""

        composeRule.setContent {
            LedgeKitTheme(darkTheme = false) {
                CategoryTitlesDialog(
                    category = billsCategory,
                    parentName = null,
                    titles = emptyList(),
                    currencySymbol = "₹",
                    onRenameOrMergeTitles = { _, _ -> },
                    onAddTitle = { addedTitle = it },
                    onEditCategoryDetails = {},
                    onDismiss = {},
                    wrapInDialog = false
                )
            }
        }

        composeRule.onNodeWithText("Add title").performClick()
        composeRule.onNodeWithText("Add title for Bills & Utilities").assertIsDisplayed()
        composeRule.onNodeWithText("e.g., Dinner - Karur Shawarma").performTextInput("Broadband - ACT")
        composeRule.onAllNodesWithText("Add title").onFirst().performClick()
        // Wait — if two "Add title" nodes exist (toolbar + dialog button), click the dialog button specifically
        if (addedTitle.isEmpty()) {
            composeRule.onAllNodesWithText("Add title")[1].performClick()
        }
        assertEquals("Broadband - ACT", addedTitle)
    }
}
