package com.ledgekit.app.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.Base64

class GmailTransactionReaderTest {

    @Test
    fun `parses ICICI credit card UPI debit email with boilerplate and website URL`() {
        val entry = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_icici_1",
            fromHeader = "ICICI Bank <credit_cards@icicibank.com>",
            subject = "Transaction alert for your ICICI Bank Credit Card",
            body = "Dear Customer, Your ICICI Bank Credit Card XX0009 has been debited for INR 30.00 on 19-Dec-26 for UPI-124726571249-SUMATHY. To dispute call 18001080 or visit https://www.icicibank.com. Warm Regards, ICICI Bank.",
            dateMillis = 1_797_664_620_000L
        )
        assertNotNull(entry)
        assertEquals("gmail_msg_icici_1", entry?.id)
        assertEquals("SUMATHY", entry?.title)
        assertEquals(3000L, entry?.amountPaise)
        assertEquals(TxType.EXPENSE, entry?.type)
        assertEquals("124726571249", entry?.referenceId)
        assertTrue(entry?.accountHint?.contains("0009") == true)
        assertEquals("Gmail • ICICI Bank", entry?.sourceApp)
    }

    @Test
    fun `parses Axis Bank Debit INR email alert`() {
        val entry = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_axis_1",
            fromHeader = "Axis Bank Alerts <alerts@axisbank.com>",
            subject = "Debit Alert on your Axis Bank Account",
            body = "Debit INR 450.50 from Axis Bank A/c XX4321 on 19-12-26 Info: UPI/P2M/987654321012/SWIGGY INSTAMART. This is a system generated email.",
            dateMillis = 1_797_664_620_000L
        )
        assertNotNull(entry)
        assertEquals("SWIGGY INSTAMART", entry?.title)
        assertEquals(45_050L, entry?.amountPaise)
        assertEquals(TxType.EXPENSE, entry?.type)
        assertEquals("987654321012", entry?.referenceId)
    }

    @Test
    fun `parses HDFC Bank credit email as INCOME`() {
        val entry = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_hdfc_credit",
            fromHeader = "HDFC Bank InstaAlerts <alerts@hdfcbank.net>",
            subject = "Rs. 25,000.00 credited to your HDFC Bank Account",
            body = "Dear Customer, INR 25,000.00 has been credited to your HDFC Bank A/c XX8899 on 19-Dec-26. Ref No: NEFT99887766.",
            dateMillis = 1_797_664_620_000L
        )
        assertNotNull(entry)
        assertEquals(2_500_000L, entry?.amountPaise)
        assertEquals(TxType.INCOME, entry?.type)
        assertEquals("NEFT99887766", entry?.referenceId)
    }

    @Test
    fun `parses credit card bill payment confirmation as TRANSFER`() {
        val entry = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_cc_bill",
            fromHeader = "ICICI Bank <cards@icicibank.com>",
            subject = "Payment received for your ICICI Bank Credit Card",
            body = "Dear Customer, payment of INR 12,450.00 towards your ICICI Bank Credit Card XX0009 has been received on 19-Dec-26. Ref: BILL20261219.",
            dateMillis = 1_797_664_620_000L
        )
        assertNotNull(entry)
        assertEquals(1_245_000L, entry?.amountPaise)
        assertEquals(TxType.TRANSFER, entry?.type)
    }

    @Test
    fun `decodes Base64URL HTML-only Swiggy receipt email`() {
        val html = """
            <html><head><style>body{color:#222;}</style></head>
            <body>
              <div>Order confirmed! Thank you for ordering from <b>Swiggy</b>.</div>
              <p>Payment of &#8377;289.00 was successful for Order ID: SWG88991122.</p>
            </body></html>
        """.trimIndent()
        val encoded = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(html.toByteArray(StandardCharsets.UTF_8))

        val msgJson = JSONObject().apply {
            put("id", "html_swiggy_1")
            put("internalDate", "1797664620000")
            put(
                "payload",
                JSONObject().apply {
                    put("mimeType", "multipart/alternative")
                    put(
                        "headers",
                        JSONArray().apply {
                            put(JSONObject().put("name", "From").put("value", "Swiggy <noreply@swiggy.in>"))
                            put(JSONObject().put("name", "Subject").put("value", "Your Swiggy order is confirmed"))
                        }
                    )
                    put(
                        "parts",
                        JSONArray().apply {
                            put(
                                JSONObject().apply {
                                    put("mimeType", "text/html")
                                    put("body", JSONObject().put("data", encoded))
                                }
                            )
                        }
                    )
                }
            )
        }

        val entry = GmailTransactionReader.parseGmailMessageJson(msgJson)
        assertNotNull(entry)
        assertEquals("Swiggy", entry?.title)
        assertEquals(28_900L, entry?.amountPaise)
        assertEquals(TxType.EXPENSE, entry?.type)
        assertEquals("SWG88991122", entry?.referenceId)
    }

    @Test
    fun `rejects OTP, promo cashback, and statement due reminder emails`() {
        assertNull(
            GmailTransactionReader.parseEmailTransaction(
                messageId = "otp_1",
                fromHeader = "ICICI Bank <alerts@icicibank.com>",
                subject = "OTP for your transaction",
                body = "Your OTP is 482910 for a transaction of INR 500.00 on your ICICI Bank Card.",
                dateMillis = 1_797_664_620_000L
            )
        )
        assertNull(
            GmailTransactionReader.parseEmailTransaction(
                messageId = "promo_1",
                fromHeader = "Paytm <offers@paytm.com>",
                subject = "Unlock ₹250 Cashback Today!",
                body = "Pay above ₹750 and get up to ₹250 cashback on your next order. Use code SAVE250.",
                dateMillis = 1_797_664_620_000L
            )
        )
        assertNull(
            GmailTransactionReader.parseEmailTransaction(
                messageId = "stmt_1",
                fromHeader = "HDFC Bank <statements@hdfcbank.net>",
                subject = "Your HDFC Bank Credit Card Monthly Statement is ready",
                body = "Total Due: INR 18,200.00. Minimum Due: INR 910.00. Payment due on 05-Jan-27.",
                dateMillis = 1_797_664_620_000L
            )
        )
    }
}
