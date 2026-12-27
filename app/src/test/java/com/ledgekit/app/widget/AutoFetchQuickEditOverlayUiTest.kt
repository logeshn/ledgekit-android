package com.ledgekit.app.widget

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.ledgekit.app.data.AssociatedTitleEntity
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.PendingCapturedNotification
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.theme.LedgeKitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class AutoFetchQuickEditOverlayUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val wallets = listOf(
        WalletEntity(id = 1L, name = "Expense Tracker", currencySymbol = "₹", colorHex = 0xFF10B981L, initialBalancePaise = 0L),
        WalletEntity(id = 2L, name = "Kulfi Business", currencySymbol = "₹", colorHex = 0xFF6366F1L, initialBalancePaise = 0L)
    )

    private val categories = listOf(
        CategoryEntity(id = 10L, name = "Food & Dining", colorHex = 0xFFEA580CL, isIncome = false, iconKey = "pack:food"),
        CategoryEntity(id = 11L, name = "Restaurant", parentCategoryId = 10L, colorHex = 0xFFEA580CL, isIncome = false, iconKey = "pack:food"),
        CategoryEntity(id = 20L, name = "Snacks", colorHex = 0xFFD97706L, isIncome = false, iconKey = "pack:snacks"),
        CategoryEntity(id = 21L, name = "Ice Cream & Sweets", parentCategoryId = 20L, colorHex = 0xFFEC4899L, isIncome = false, iconKey = "pack:ice_cream_cone")
    )

    private val transactions = listOf(
        TransactionEntity(
            id = 1L,
            walletId = 1L,
            categoryId = 21L,
            title = "Ice Cream",
            amount = Money.fromPaise(12000L),
            amountPaise = 12000L,
            type = TxType.EXPENSE,
            dateMillis = 1_760_000_000_000L
        ),
        TransactionEntity(
            id = 2L,
            walletId = 1L,
            categoryId = 11L,
            title = "Kongu Mess",
            amount = Money.fromPaise(18000L),
            amountPaise = 18000L,
            type = TxType.EXPENSE,
            dateMillis = 1_760_010_000_000L
        )
    )

    private val associatedTitles = listOf(
        AssociatedTitleEntity(id = 1L, title = "Ice Cream", categoryId = 21L)
    )

    private val capturedItem = PendingCapturedNotification(
        id = "cap_1",
        packageName = "com.android.mms",
        appLabel = "SMS",
        merchant = "KONGU MESS",
        amountPaise = 18000L,
        txType = TxType.EXPENSE,
        timestampMillis = 1_760_020_000_000L
    )

    @Test
    fun quickEditOverlay_showsTitleSuggestionsSubcategoryAndSavesPayload() {
        var saved: QuickEditSavePayload? = null

        composeRule.setContent {
            LedgeKitTheme(darkTheme = false) {
                AutoFetchQuickEditContent(
                    item = capturedItem,
                    wallets = wallets,
                    categories = categories,
                    transactions = transactions,
                    associatedTitles = associatedTitles,
                    onDismiss = {},
                    onSaveAndAdd = { saved = it }
                )
            }
        }

        // Verify Title label and matching suggestion chip for "KONGU MESS"
        composeRule.onNodeWithText("Title").assertIsDisplayed()
        composeRule.onNodeWithText("Kongu Mess • Restaurant").assertIsDisplayed()

        // Type "ice cream" (lowercase) -> exact match stays visible and selects Ice Cream & Sweets subcategory on tap
        composeRule.onNodeWithText("Title").performTextClearance()
        composeRule.onNodeWithText("Title").performTextInput("ice cream")
        composeRule.onNodeWithText("Ice Cream • Ice Cream & Sweets").assertIsDisplayed().performClick()

        // Subcategory row should now display "Ice Cream & Sweets"
        composeRule.onNodeWithText("Subcategory").assertIsDisplayed()
        composeRule.onNodeWithText("Ice Cream & Sweets").assertIsDisplayed()

        // Save & Add
        composeRule.onNodeWithText("Save & Add").performClick()

        assertNotNull(saved)
        assertEquals("Ice Cream", saved?.title)
        assertEquals(21L, saved?.categoryId)
        assertEquals(18000L, saved?.amountPaise)
        assertEquals(1L, saved?.walletId)
        assertEquals(1_760_020_000_000L, saved?.dateMillis)
    }
}
