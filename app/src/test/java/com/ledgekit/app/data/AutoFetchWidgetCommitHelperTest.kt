package com.ledgekit.app.data

import com.ledgekit.app.widget.AutoFetchWidgetCommitHelper
import org.junit.Assert.assertEquals
import org.junit.Test

class AutoFetchWidgetCommitHelperTest {

    @Test
    fun shortensSourceLabelsCleanly() {
        assertEquals("GPay", AutoFetchWidgetCommitHelper.shortSourceLabel("Google Pay"))
        assertEquals("PhonePe", AutoFetchWidgetCommitHelper.shortSourceLabel("PhonePe"))
        assertEquals("Gmail", AutoFetchWidgetCommitHelper.shortSourceLabel("Gmail"))
        assertEquals("HDFC", AutoFetchWidgetCommitHelper.shortSourceLabel("HDFC Bank"))
        assertEquals("UPI", AutoFetchWidgetCommitHelper.shortSourceLabel(""))
    }

    @Test
    fun formatsRelativeTimeAndAmounts() {
        val now = 1_700_000_000_000L
        assertEquals("Just now", AutoFetchWidgetCommitHelper.formatRelativeTime(now - 20_000L, now))
        assertEquals("5m ago", AutoFetchWidgetCommitHelper.formatRelativeTime(now - 300_000L, now))
        assertEquals("2h ago", AutoFetchWidgetCommitHelper.formatRelativeTime(now - 7_200_000L, now))
        assertEquals("₹486", AutoFetchWidgetCommitHelper.formatAmount(48_600L, "₹"))
        assertEquals("₹486.5", AutoFetchWidgetCommitHelper.formatAmount(48_650L, "₹"))
        assertEquals("₹486.02", AutoFetchWidgetCommitHelper.formatAmount(48_602L, "₹"))
    }

    @Test
    fun matchesWalletAndCategoryFromMerchantAndHint() {
        val wallets = listOf(
            WalletEntity(id = 1L, name = "Cash", currencySymbol = "₹", colorHex = 0L, initialBalancePaise = 0L),
            WalletEntity(id = 2L, name = "HDFC Bank", currencySymbol = "₹", colorHex = 0L, initialBalancePaise = 0L)
        )
        val categories = listOf(
            CategoryEntity(id = 10L, name = "Other", isIncome = false),
            CategoryEntity(id = 11L, name = "Food & Dining", isIncome = false),
            CategoryEntity(id = 12L, name = "Fuel", isIncome = false)
        )
        val item = PendingCapturedNotification(
            id = "n1",
            packageName = "com.google.android.apps.nbu.paisa.user",
            appLabel = "Google Pay",
            merchant = "Swiggy Order",
            amountPaise = 42_000L,
            txType = TxType.EXPENSE,
            accountHint = "HDFC Bank A/c XX4321"
        )
        assertEquals(2L, AutoFetchWidgetCommitHelper.pickBestWalletId(item, wallets))
        assertEquals(11L, AutoFetchWidgetCommitHelper.pickBestCategoryId(item.merchant, item.rawText, item.txType, categories))
    }
}
