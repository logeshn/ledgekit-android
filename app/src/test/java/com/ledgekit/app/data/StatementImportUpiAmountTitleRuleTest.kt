package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class StatementImportUpiAmountTitleRuleTest {

    @Test
    fun `applyCategoryEdit copies title when UPI ID and exact amount match, and keeps title when amount differs`() {
        val upi = "vyapar.12345@hdfcbank"
        val first = ReviewableStatementItem(
            entry = ParsedStatementEntry(
                id = "e1",
                title = "MESS (hdfcbank)",
                rawDetails = "UPI: $upi",
                amountPaise = 3000L,
                type = TxType.EXPENSE,
                dateMillis = 1_797_600_000_000L
            ),
            sourceOrderId = "stmt:1",
            matchStatus = StatementMatchStatus.NEW,
            selectedWalletId = 1L,
            selectedCategoryId = 10L,
            selectedType = TxType.EXPENSE,
            editedTitle = "MESS (hdfcbank)",
            upiId = upi
        )
        val sameAmountPeer = first.copy(
            entry = first.entry.copy(id = "e2", amountPaise = 3000L),
            sourceOrderId = "stmt:2",
            editedTitle = "MESS (hdfcbank)"
        )
        val differentAmountPeer = first.copy(
            entry = first.entry.copy(id = "e3", amountPaise = 10_000L, title = "MESS Dinner"),
            sourceOrderId = "stmt:3",
            editedTitle = "MESS Dinner"
        )

        val edited = first.copy(selectedCategoryId = 42L, editedTitle = "Coffee - Karur")
        val (result, peerCount) = StatementImportReconciler.applyCategoryEdit(
            items = listOf(first, sameAmountPeer, differentAmountPeer),
            updatedItem = edited,
            applyToSameUpiId = true
        )

        assertEquals(2, peerCount)
        assertEquals("Coffee - Karur", result[1].editedTitle)
        assertEquals(42L, result[1].selectedCategoryId)
        assertEquals("MESS Dinner", result[2].editedTitle)
        assertEquals(42L, result[2].selectedCategoryId)
    }

    @Test
    fun `reconcile auto-fills title and category from past transaction when UPI ID and exact amount match`() {
        val upi = "vyapar.80575@hdfcbank"
        val wallets = listOf(WalletEntity(id = 1L, name = "Expense Tracker", currencySymbol = "₹"))
        val categories = listOf(
            CategoryEntity(id = 10L, name = "Other", iconKey = "other", colorHex = 0xFF64748BL, isIncome = false),
            CategoryEntity(id = 20L, name = "Coffee", iconKey = "coffee", colorHex = 0xFF92400EL, isIncome = false),
            CategoryEntity(id = 30L, name = "Dinner", iconKey = "food", colorHex = 0xFFEF4444L, isIncome = false)
        )
        val pastTx = listOf(
            TransactionEntity(
                id = 100L,
                title = "Coffee - Karur",
                amount = 30.0,
                amountPaise = 3000L,
                type = TxType.EXPENSE,
                categoryId = 20L,
                walletId = 1L,
                dateMillis = 1_797_500_000_000L,
                note = "UPI: $upi • Ref: 111122223333"
            )
        )
        val newEntries = listOf(
            ParsedStatementEntry(
                id = "n1",
                title = "SHOP (hdfcbank)",
                rawDetails = "UPI: $upi • Ref: 999988887777",
                amountPaise = 3000L,
                type = TxType.EXPENSE,
                dateMillis = 1_797_660_000_000L,
                referenceId = "999988887777"
            ),
            ParsedStatementEntry(
                id = "n2",
                title = "SHOP (hdfcbank)",
                rawDetails = "UPI: $upi • Ref: 999988887778",
                amountPaise = 10_000L,
                type = TxType.EXPENSE,
                dateMillis = 1_797_665_000_000L,
                referenceId = "999988887778"
            )
        )

        val reconciled = StatementImportReconciler.reconcile(
            entries = newEntries,
            existingTransactions = pastTx,
            wallets = wallets,
            categories = categories,
            associatedTitles = emptyList(),
            defaultWalletId = 1L
        )

        assertEquals("Coffee - Karur", reconciled[0].editedTitle)
        assertEquals(20L, reconciled[0].selectedCategoryId)
        assertEquals("SHOP (hdfcbank)", reconciled[1].editedTitle)
        assertEquals(20L, reconciled[1].selectedCategoryId)
    }
}
