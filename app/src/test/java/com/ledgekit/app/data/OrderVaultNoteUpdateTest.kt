package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class OrderVaultNoteUpdateTest {

    private fun epochMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    private val foodCategories = listOf(
        CategoryEntity(id = 1L, name = "Food", isIncome = false),
        CategoryEntity(id = 2L, name = "Dinner", isIncome = false, parentCategoryId = 1L),
        CategoryEntity(id = 3L, name = "Lunch", isIncome = false, parentCategoryId = 1L)
    )

    @Test
    fun smsImportedOrderGetsCleanExpectedOrderVaultNoteAndPreservesTags() {
        val ts = epochMillis(2026, 12, 23, 21, 44)
        val order = VaultOrder(
            id = "ZOMATO_8994334468",
            platform = "Zomato",
            restaurant = "Karur Shawarma",
            amount = 216.14,
            dateMillis = ts,
            itemsSummary = "1 x Peri Peri Shawarma Roll, 1 x classic Chicken Shawarma Roll",
            district = "Karur",
            hasValidDate = true,
            hasTimeComponent = true
        )
        val smsTx = TransactionEntity(
            id = 42L,
            walletId = 1L,
            categoryId = 2L,
            type = TxType.EXPENSE,
            amount = 216.14,
            amountPaise = 21614L,
            title = "Dinner",
            note = "Imported from SMS • Pluxee • Account: Pluxee Meal Card wallet, card no.xx0620 • Rs. 216.14 spent #karur_online",
            dateMillis = ts
        )

        val candidates = OrderVaultReconciliation.planNoteUpdatesByDateAndAmount(
            vaultOrders = listOf(order),
            existingTransactions = listOf(smsTx),
            categories = foodCategories
        )

        assertEquals(1, candidates.size)
        val cand = candidates.first()
        assertEquals(42L, cand.transaction.id)
        assertEquals(
            "Zomato | Karur Shawarma | Karur | Items: 1 x Peri Peri Shawarma Roll, 1 x classic Chicken Shawarma Roll #karur_online",
            cand.proposedNote
        )
        assertEquals("Dinner - Karur Online Order", cand.proposedTitle)
    }

    @Test
    fun manualFoodRecordPreservesShortManualNoteInParentheses() {
        val ts = epochMillis(2026, 7, 5, 18, 59)
        val order = VaultOrder(
            id = "SWIGGY_12345",
            platform = "Swiggy",
            restaurant = "Nashville Fried Chicken - NFC",
            amount = 111.0,
            dateMillis = ts,
            itemsSummary = "Fried Chicken x1",
            district = "Karur",
            hasValidDate = true,
            hasTimeComponent = true
        )
        val manualTx = TransactionEntity(
            id = 55L,
            walletId = 1L,
            categoryId = 2L,
            type = TxType.EXPENSE,
            amount = 111.0,
            amountPaise = 11100L,
            title = "Transaction",
            note = "Fried chicken",
            dateMillis = ts
        )

        val candidates = OrderVaultReconciliation.planNoteUpdatesByDateAndAmount(
            vaultOrders = listOf(order),
            existingTransactions = listOf(manualTx),
            categories = foodCategories
        )

        assertEquals(1, candidates.size)
        assertEquals(
            "Swiggy | Nashville Fried Chicken - NFC | Karur | Items: Fried Chicken x1 (Fried chicken)",
            candidates.first().proposedNote
        )
    }

    @Test
    fun alreadyFormattedOrderVaultNoteIsSkipped() {
        val ts = epochMillis(2026, 12, 26, 19, 6)
        val order = VaultOrder(
            id = "ZOMATO_9004100346",
            platform = "Zomato",
            restaurant = "Kvr Hotels",
            amount = 307.69,
            dateMillis = ts,
            itemsSummary = "1 x Hyderabadi Mutton Biryani",
            district = "Karur",
            hasValidDate = true,
            hasTimeComponent = true
        )
        val alreadyCleanTx = TransactionEntity(
            id = 99L,
            walletId = 1L,
            categoryId = 2L,
            type = TxType.EXPENSE,
            amount = 307.69,
            amountPaise = 30769L,
            title = "Dinner - Karur Online Order",
            note = "Zomato | Kvr Hotels | Karur | Items: 1 x Hyderabadi Mutton Biryani",
            dateMillis = ts,
            sourceOrderId = "ZOMATO_9004100346"
        )

        val candidates = OrderVaultReconciliation.planNoteUpdatesByDateAndAmount(
            vaultOrders = listOf(order),
            existingTransactions = listOf(alreadyCleanTx),
            categories = foodCategories
        )

        assertTrue(candidates.isEmpty())
    }

    @Test
    fun hasOrderVaultLinkIgnoresSmsStatementAndFuelSourceIds() {
        assertFalse(OrderVaultStore.hasOrderVaultLink(null))
        assertFalse(OrderVaultStore.hasOrderVaultLink(""))
        assertFalse(OrderVaultStore.hasOrderVaultLink("stmt:fp:a1b2c3d4"))
        assertFalse(OrderVaultStore.hasOrderVaultLink("stmt:ref:125221137484"))
        assertFalse(OrderVaultStore.hasOrderVaultLink("fuel:fill_123"))
        assertTrue(OrderVaultStore.hasOrderVaultLink("ZOMATO_9004100346"))
        assertTrue(OrderVaultStore.hasOrderVaultLink("MERGED:ZOMATO_9004100346"))
    }

    @Test
    fun ledgerMatcherAndAutoMatchRecognizePluxeeEternalLimSmsImportWithoutDuplicating() {
        val ts = epochMillis(2026, 12, 26, 19, 6)
        val zomatoOrder = VaultOrder(
            id = "ZOMATO_9004100346",
            platform = "Zomato",
            restaurant = "Kvr Hotels",
            amount = 307.69,
            dateMillis = ts,
            itemsSummary = "1 x Hyderabadi Mutton Biryani",
            district = "Karur",
            hasValidDate = true,
            hasTimeComponent = true
        )
        val pluxeeSmsTx = TransactionEntity(
            id = 77L,
            walletId = 1L,
            categoryId = 2L,
            type = TxType.EXPENSE,
            amount = 307.69,
            amountPaise = 30769L,
            title = "Dinner - Karur Online Order",
            note = "Imported from Live • SMS • Account: Pluxee Meal Card • Rs. 307.69 spent at ETERNAL LIM",
            dateMillis = ts,
            sourceOrderId = "stmt:fp:pluxee30769"
        )

        val matcher = OrderVaultStore.LedgerMatcher(listOf(pluxeeSmsTx))
        val matched = matcher.findMatchingLedgerTx(zomatoOrder)
        assertNotNull(matched)
        assertEquals(77L, matched?.id)

        val plan = OrderVaultReconciliation.planAutoMatchReconciliation(
            unmatchedOrders = listOf(zomatoOrder),
            allVaultOrders = listOf(zomatoOrder),
            allTransactions = listOf(pluxeeSmsTx)
        )
        assertEquals(1, plan.actions.size)
        assertEquals(77L, plan.actions.first().transaction.id)
        assertEquals(0, plan.unmatchedCount)
    }
}
