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
        val uri = Hub2027Store.buildUpiPaymentUri("user.vault@okicici", "2027 Vault", 75, "Day 13")
        assertTrue(uri.startsWith("upi://pay?pa=user.vault@okicici&pn=2027%20Vault"))
        assertFalse(uri.contains("%40"))
        assertFalse(uri.contains("+"))
        assertTrue(uri.contains("am=75.00"))
        assertTrue(uri.contains("cu=INR"))
        assertTrue(uri.contains("tn=Day%2013"))

        assertTrue(Hub2027Store.isUpiResponseSuccess("txnId=123&Status=SUCCESS&ApprovalRefNo=99"))
        assertTrue(Hub2027Store.isUpiResponseSuccess("status=success"))
        assertFalse(Hub2027Store.isUpiResponseSuccess("txnId=123&Status=FAILURE"))
        assertFalse(Hub2027Store.isUpiResponseSuccess(null))
    }

    @Test
    fun freshInstallDefaults_areEmptyForPrivacy() {
        assertTrue(Hub2027Store.defaultResolutions().isEmpty())
        assertTrue(Hub2027Store.defaultScorecard().isEmpty())
        assertTrue(Hub2027Store.defaultRules().isEmpty())
    }

    @Test
    fun parseAndSerializePlanJson_roundTripsCleanly() {
        val sample = Plan2027Payload(
            motto = Motto2027("2027: EXECUTE", "Finish what you start", "Consistency over urgency"),
            rules = listOf("Rule 1", "Rule 2"),
            scorecard = listOf(Scorecard2027Item("sc1", "Goal A", "Health", false)),
            resolutions = listOf(
                Resolution2027Item(
                    id = "r1",
                    number = 1,
                    title = "Stay fit",
                    category = "Health",
                    priorityBadge = "Priority #1",
                    goalSummary = "Stronger by Dec 2027",
                    actions = listOf(ResolutionActionItem("a1", "Walk daily", false))
                )
            )
        )
        val raw = Hub2027Store.serializePlanJson(sample)
        val parsed = Hub2027Store.parsePlanJson(raw).getOrThrow()
        assertEquals("2027: EXECUTE", parsed.motto.badge)
        assertEquals(2, parsed.rules.size)
        assertEquals(1, parsed.scorecard.size)
        assertEquals(1, parsed.resolutions.size)
        assertEquals("Walk daily", parsed.resolutions.first().actions.first().text)

        assertTrue(Hub2027Store.parsePlanJson("{}").isFailure)
        assertTrue(Hub2027Store.parsePlanJson("not json").isFailure)
    }

    @Test
    fun preferredUpiApp_defaultsToBhimAndMapsAllOptions() {
        assertEquals(PreferredUpiApp.BHIM, PreferredUpiApp.fromId(null))
        assertEquals(PreferredUpiApp.BHIM, PreferredUpiApp.fromId("unknown"))
        assertEquals("in.org.npci.upiapp", PreferredUpiApp.BHIM.packageName)
        assertFalse(PreferredUpiApp.BHIM.usesCopyAndOpenLauncher)

        assertEquals(PreferredUpiApp.PAYTM, PreferredUpiApp.fromId("paytm"))
        assertEquals("net.one97.paytm", PreferredUpiApp.PAYTM.packageName)
        assertFalse(PreferredUpiApp.PAYTM.usesCopyAndOpenLauncher)

        assertEquals(PreferredUpiApp.ASK, PreferredUpiApp.fromId("ask"))
        assertNull(PreferredUpiApp.ASK.packageName)

        assertEquals(PreferredUpiApp.PHONEPE_COPY, PreferredUpiApp.fromId("phonepe_copy"))
        assertTrue(PreferredUpiApp.PHONEPE_COPY.usesCopyAndOpenLauncher)
        assertEquals(PreferredUpiApp.GPAY_COPY, PreferredUpiApp.fromId("gpay_copy"))
        assertTrue(PreferredUpiApp.GPAY_COPY.usesCopyAndOpenLauncher)
    }
}
