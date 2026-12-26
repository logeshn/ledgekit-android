package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class SmsInboxExtractorTest {

    private val istZone: ZoneId = ZoneId.of("Asia/Kolkata")

    @Test
    fun `time range cutoffs match expected lookback days`() {
        val now = 1_800_000_000_000L
        val dayMs = 24L * 60L * 60L * 1000L

        assertEquals(now - 30L * dayMs, SmsTimeRange.ONE_MONTH.cutoffMillis(now))
        assertEquals(now - 90L * dayMs, SmsTimeRange.THREE_MONTHS.cutoffMillis(now))
        assertEquals(now - 180L * dayMs, SmsTimeRange.SIX_MONTHS.cutoffMillis(now))
        assertEquals(now - 365L * dayMs, SmsTimeRange.ONE_YEAR.cutoffMillis(now))
        assertNull(SmsTimeRange.ALL_TIME.cutoffMillis(now))
    }

    @Test
    fun `classifySourceApp maps major banks and UPI apps cleanly`() {
        assertEquals("Pluxee", SmsInboxExtractor.classifySourceApp("VM-Pluxee-S", "Rs. 173.16 spent from Pluxee Meal Card"))
        assertEquals("ICICI", SmsInboxExtractor.classifySourceApp("JD-ICICIB", "ICICI Bank Acct XX123 debited"))
        assertEquals("SBI", SmsInboxExtractor.classifySourceApp("VK-SBIUPI", "Dear UPI user A/C X1234 debited"))
        assertEquals("HDFC", SmsInboxExtractor.classifySourceApp("AD-HDFCBK", "Rs 500 spent on HDFC Bank Card"))
        assertEquals("Axis", SmsInboxExtractor.classifySourceApp("VM-AXISBK", "Spent Card no. XX99 INR 200"))
        assertEquals("Google Pay", SmsInboxExtractor.classifySourceApp("GPay", "Paid ₹150 via Google Pay"))
        assertEquals("PhonePe", SmsInboxExtractor.classifySourceApp("PhonePe", "Paid ₹99 on PhonePe"))
        assertEquals("Paytm", SmsInboxExtractor.classifySourceApp("PAYTM", "Paid Rs 50 via Paytm"))
    }

    @Test
    fun `parses exact Pluxee Meal Card SMS with embedded timestamp`() {
        val smsBody = "Rs. 173.16 spent from Pluxee  Meal Card wallet, card no.xx0620 on 31-10-2026 14:10:38 at ETERNAL LIM . Avl bal Rs.9352.90. Not you call 18002106919"
        val receivedLater = LocalDateTime.of(2026, 12, 21, 10, 0).atZone(istZone).toInstant().toEpochMilli()

        val entry = SmsInboxExtractor.parseSmsMessage(
            id = "42",
            sender = "VM-Pluxee-S",
            body = smsBody,
            receivedMillis = receivedLater,
            zoneId = istZone
        )

        assertNotNull(entry)
        entry!!
        assertEquals("ETERNAL LIM", entry.title)
        assertEquals(17_316L, entry.amountPaise)
        assertEquals(TxType.EXPENSE, entry.type)
        assertEquals("SMS • Pluxee", entry.sourceApp)
        assertEquals("Pluxee", SmsInboxExtractor.normalizeFilterChipApp(entry))
        assertTrue(entry.hasTimeComponent)

        val parsedDateTime = Instant.ofEpochMilli(entry.dateMillis).atZone(istZone).toLocalDateTime()
        assertEquals(2026, parsedDateTime.year)
        assertEquals(10, parsedDateTime.monthValue)
        assertEquals(31, parsedDateTime.dayOfMonth)
        assertEquals(14, parsedDateTime.hour)
        assertEquals(10, parsedDateTime.minute)
    }

    @Test
    fun `in-batch duplicate SMS alerts are flagged as possible duplicate and unchecked`() {
        val sms1 = SmsInboxExtractor.parseSmsMessage(
            id = "1",
            sender = "VM-Pluxee-S",
            body = "Rs. 173.16 spent from Pluxee Meal Card wallet, card no.xx0620 on 31-10-2026 14:10:38 at ETERNAL LIM . Avl bal Rs.9352.90.",
            receivedMillis = 1_793_436_038_000L,
            zoneId = istZone
        )!!
        val sms2 = SmsInboxExtractor.parseSmsMessage(
            id = "2",
            sender = "JK-PLUXEE",
            body = "Rs. 173.16 spent from Pluxee Meal Card wallet, card no.xx0620 on 31-10-2026 14:12:00 at ETERNAL LIM . Avl bal Rs.9352.90.",
            receivedMillis = 1_793_436_120_000L,
            zoneId = istZone
        )!!

        val wallets = listOf(WalletEntity(id = 1L, name = "Pluxee Meal Card", currencySymbol = "₹"))
        val categories = listOf(CategoryEntity(id = 10L, name = "Food", isIncome = false))

        val reconciled = StatementImportReconciler.reconcile(
            entries = listOf(sms1, sms2),
            existingTransactions = emptyList(),
            wallets = wallets,
            categories = categories,
            defaultWalletId = 1L,
            zoneId = istZone
        )

        assertEquals(2, reconciled.size)
        assertEquals(StatementMatchStatus.NEW, reconciled[0].matchStatus)
        assertTrue(reconciled[0].isSelected)
        assertEquals(StatementMatchStatus.DUPLICATE_REFERENCE, reconciled[1].matchStatus)
        assertTrue(!reconciled[1].isSelected)
    }

    @Test
    fun `same-day date-only bank SMS preserves actual SMS received time instead of noon`() {
        val smsBody = "INR 65.00 spent using ICICI Bank Card XX0009 on 21-Dec-26 on PAZHAMUD. Avl Limit: INR 50,000.00. Ref: 125221137484"
        val receivedMillis = LocalDateTime.of(2026, 12, 21, 17, 42, 15).atZone(istZone).toInstant().toEpochMilli()

        val (resolvedMillis, hasTime) = SmsInboxExtractor.parseSmsDateMillis(
            body = smsBody,
            fallbackMillis = receivedMillis,
            zoneId = istZone
        )

        assertTrue(hasTime)
        assertEquals(receivedMillis, resolvedMillis)
    }

    @Test
    fun `delayed next-day date-only bank SMS keeps transaction date at noon`() {
        val smsBody = "INR 120.00 spent using ICICI Bank Card XX0009 on 20-Dec-26 on RUSI BRI."
        val receivedNextDay = LocalDateTime.of(2026, 12, 21, 9, 15, 0).atZone(istZone).toInstant().toEpochMilli()

        val (resolvedMillis, hasTime) = SmsInboxExtractor.parseSmsDateMillis(
            body = smsBody,
            fallbackMillis = receivedNextDay,
            zoneId = istZone
        )

        assertTrue(!hasTime)
        val dt = Instant.ofEpochMilli(resolvedMillis).atZone(istZone).toLocalDateTime()
        assertEquals(20, dt.dayOfMonth)
        assertEquals(12, dt.hour)
        assertEquals(0, dt.minute)
    }
}
