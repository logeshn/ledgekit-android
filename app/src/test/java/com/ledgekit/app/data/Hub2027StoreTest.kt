package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class Hub2027StoreTest {

    @Test
    fun findDuplicateAmount_detectsPriorDeposit() {
        val deposits = listOf(
            VaultDepositRecord("2027-01-01", 30, 1000L),
            VaultDepositRecord("2027-01-02", 50, 2000L)
        )
        val dup = Hub2027Store.findDuplicateAmount(deposits, 30)
        assertNotNull(dup)
        assertEquals("2027-01-01", dup?.dayKey)
        assertNull(Hub2027Store.findDuplicateAmount(deposits, 35))
    }

    @Test
    fun suggestNearbyUnused_skipsAlreadyUsedAmounts() {
        val deposits = listOf(
            VaultDepositRecord("2027-01-01", 30, 1000L),
            VaultDepositRecord("2027-01-02", 31, 2000L),
            VaultDepositRecord("2027-01-03", 29, 3000L)
        )
        val suggestions = Hub2027Store.suggestNearbyUnused(deposits, 30, count = 3)
        assertEquals(3, suggestions.size)
        assertFalse(suggestions.contains(30))
        assertFalse(suggestions.contains(31))
        assertFalse(suggestions.contains(29))
        assertEquals(listOf(28, 32, 33), suggestions)
    }

    @Test
    fun getUnlockedTotalInrOrNull_hidesTotalBeforeUnlockDateAndRevealsAfter() {
        val deposits = listOf(
            VaultDepositRecord("2027-01-01", 30, 1000L),
            VaultDepositRecord("2027-01-02", 70, 2000L)
        )
        val unlockMs = 1_830_297_600_000L // Jan 1, 2028
        assertNull(Hub2027Store.getUnlockedTotalInrOrNull(deposits, unlockMs - 1000L, unlockMs))
        assertEquals(100L, Hub2027Store.getUnlockedTotalInrOrNull(deposits, unlockMs, unlockMs))
    }

    @Test
    fun computeCurrentStreak_countsConsecutiveDaysEndingTodayOrYesterday() {
        val deposits = listOf(
            VaultDepositRecord("2027-01-10", 40, 1L),
            VaultDepositRecord("2027-01-11", 55, 2L),
            VaultDepositRecord("2027-01-12", 90, 3L)
        )
        assertEquals(3, Hub2027Store.computeCurrentStreak(deposits, LocalDate.of(2027, 1, 13)))
        assertEquals(3, Hub2027Store.computeCurrentStreak(deposits, LocalDate.of(2027, 1, 12)))
        assertEquals(0, Hub2027Store.computeCurrentStreak(deposits, LocalDate.of(2027, 1, 15)))
    }

    @Test
    fun buildUpiPaymentUri_andResponseSuccessParser_workCorrectly() {
        val uri = Hub2027Store.buildUpiPaymentUri("logu.vault@okicici", "2027 Vault", 75, "Day 13")
        assertTrue(uri.startsWith("upi://pay?pa="))
        assertTrue(uri.contains("am=75.00"))
        assertTrue(uri.contains("cu=INR"))

        assertTrue(Hub2027Store.isUpiResponseSuccess("txnId=123&Status=SUCCESS&ApprovalRefNo=99"))
        assertTrue(Hub2027Store.isUpiResponseSuccess("status=success"))
        assertFalse(Hub2027Store.isUpiResponseSuccess("txnId=123&Status=FAILURE"))
        assertFalse(Hub2027Store.isUpiResponseSuccess(null))
    }

    @Test
    fun defaultResolutionsAndScorecard_containAllPlanned2027Items() {
        val resolutions = Hub2027Store.defaultResolutions()
        val scorecard = Hub2027Store.defaultScorecard()
        assertEquals(6, resolutions.size)
        assertEquals("Priority #1", resolutions.first().priorityBadge)
        assertEquals(8, scorecard.size)
        assertEquals(3, Hub2027Store.PERSONAL_RULES_2027.size)
    }
}
