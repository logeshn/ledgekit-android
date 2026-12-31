package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GmailBillAuditEngineTest {

    @Test
    fun `parses Google Pay TNPDCL electricity bill reminder`() {
        val bill = GmailBillAuditEngine.parseUtilityBillEmail(
            messageId = "gpay_eb_1",
            fromHeader = "Google Pay <google-pay-noreply@google.com>",
            subject = "New bill from Tamil Nadu Power (TNPDCL). Pay now on Google Pay",
            body = """
                New bill from Tamil Nadu Power (TNPDCL)
                Bill Amount:
                Rs. 1305.00
                Bill Category:
                Electricity
                Account Name:
                sample house street
                Due Date:
                Dec 7, 2026
            """.trimIndent(),
            dateMillis = 1_794_925_279_000L
        )
        assertNotNull(bill)
        assertEquals(WatchedBillKind.UTILITY, bill?.kind)
        assertEquals("Tamil Nadu Power (TNPDCL)", bill?.title)
        assertEquals("sample house street", bill?.subtitle)
        assertEquals(130_500L, bill?.amountPaise)
        assertEquals("Due Dec 7, 2026", bill?.dueDateLabel)
        assertEquals("Google Pay Reminder", bill?.source)
    }

    @Test
    fun `parses TANGEDCO direct bill email with SC number`() {
        val bill = GmailBillAuditEngine.parseUtilityBillEmail(
            messageId = "tangedco_1",
            fromHeader = "noreply@tnebnet.org",
            subject = "TANGEDCO Bill- SC.No: 06045012000/9/2026",
            body = "Dear Sir/Madam, Find the attached bill details.",
            pdfText = "TANGEDCO ELECTRICITY BILL Amount Payable: Rs. 2762.00 Due Date: 06/10/2026",
            dateMillis = 1_788_489_961_000L
        )
        assertNotNull(bill)
        assertEquals(WatchedBillKind.UTILITY, bill?.kind)
        assertTrue(bill?.title?.contains("06045012000/9/2026") == true)
        assertEquals(276_200L, bill?.amountPaise)
        assertEquals("TANGEDCO Direct", bill?.source)
    }

    @Test
    fun `parses Amazon Pay electricity bill reminder with same TNPDCL dedupe key`() {
        val gpay = GmailBillAuditEngine.parseUtilityBillEmail(
            messageId = "gpay_oct",
            fromHeader = "Google Pay <google-pay-noreply@google.com>",
            subject = "New bill from Tamil Nadu Power (TNPDCL). Pay now on Google Pay",
            body = "New bill from Tamil Nadu Power (TNPDCL) Bill Amount: Rs. 2762.00 Due Date: Oct 6, 2026",
            dateMillis = 1_789_623_306_000L
        )
        val amazon = GmailBillAuditEngine.parseUtilityBillEmail(
            messageId = "amz_oct",
            fromHeader = "Amazon Pay India <no-reply@amazonpay.in>",
            subject = "Payment Reminder",
            body = "Your electricity bill payment is due on 06 Oct 2026 Due for Amount TNPDCL ₹ 2762.00",
            dateMillis = 1_790_850_388_000L
        )
        assertNotNull(gpay)
        assertNotNull(amazon)
        assertEquals(276_200L, amazon?.amountPaise)
        assertEquals("Amazon Pay Reminder", amazon?.source)
    }

    @Test
    fun `parses ICICI credit card statement and flags hidden charges in unlocked PDF`() {
        val pdfText = """
            Amazon Pay ICICI Bank Credit Card Statement
            Total Amount Due: Rs. 12,598.04
            Minimum Amount Due: Rs. 4,900.00
            12/11/2026 FINANCE CHARGES 198.50
            12/11/2026 IGST ON FEES 88.80
            10/11/2026 FUEL SURCHARGE WAIVER 15.00
        """.trimIndent()
        val card = GmailBillAuditEngine.parseCreditCardStatementEmail(
            messageId = "cc_flagged_1",
            fromHeader = "credit_cards@icici.bank.in",
            subject = "Amazon Pay ICICI Bank Credit Card Statement for the period October 13, 2026 to November 12, 2026",
            body = "Credit Card Statement Payment due by November 30, 2026 ICICI Bank Credit Card XX7009",
            pdfText = pdfText,
            pdfUnlocked = true,
            pdfLockedNeedsPassword = false,
            dateMillis = 1_794_618_001_000L
        )
        assertNotNull(card)
        assertEquals(WatchedBillKind.CREDIT_CARD, card?.kind)
        assertEquals("Amazon Pay ICICI XX7009", card?.title)
        assertEquals(1_259_804L, card?.amountPaise)
        assertEquals(490_000L, card?.minDuePaise)
        assertEquals("Due November 30, 2026", card?.dueDateLabel)
        assertEquals(2, card?.hiddenCharges?.size)
        assertTrue(card?.hiddenCharges?.any { it.category == "FINANCE" && it.amountPaise == 19_850L } == true)
        assertTrue(card?.hiddenCharges?.any { it.category == "GST" && it.amountPaise == 8_880L } == true)
    }

    @Test
    fun `reports clean credit card statement when no hidden fees are present`() {
        val cleanPdf = """
            ICICI Bank Credit Card Statement XX3003
            Total Amount Due: Rs. 12,146.59
            Minimum Amount Due: Rs. 610.00
            01/12/2026 SWIGGY BANGALORE 320.00
            05/12/2026 FUEL SURCHARGE WAIVER 12.00
        """.trimIndent()
        val card = GmailBillAuditEngine.parseCreditCardStatementEmail(
            messageId = "cc_clean_1",
            fromHeader = "credit_cards@icici.bank.in",
            subject = "ICICI Bank Credit Card Statement for the period November 13 2026 to December 12 2026",
            body = "Credit Card Statement Payment due by December 30, 2026 ICICI Bank Credit Card XX3003",
            pdfText = cleanPdf,
            pdfUnlocked = true,
            pdfLockedNeedsPassword = false,
            dateMillis = 1_797_206_013_000L
        )
        assertNotNull(card)
        assertEquals(1_214_659L, card?.amountPaise)
        assertTrue(card?.hiddenCharges?.isEmpty() == true)
    }
}
