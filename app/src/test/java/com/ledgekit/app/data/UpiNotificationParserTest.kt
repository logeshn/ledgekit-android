package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UpiNotificationParserTest {

    @Test
    fun parsesGPayDebitAlertInExactPaise() {
        val parsed = UpiNotificationParser.parse(
            title = "Google Pay",
            body = "You paid ₹245.50 to Swiggy Instamart via UPI. Ref 435198201234.",
            sourceApp = "GPay"
        )
        assertNotNull(parsed)
        assertEquals(24_550L, parsed?.amountPaise)
        assertEquals(TxType.EXPENSE, parsed?.type)
        assertEquals("Swiggy Instamart", parsed?.merchant)
        assertEquals("435198201234", parsed?.referenceId)
    }

    @Test
    fun parsesBankCreditSmsCleanly() {
        val parsed = UpiNotificationParser.parse(
            title = "HDFC Bank",
            body = "Rs. 1,500.00 credited to your A/c from Kulfi Wholesale on 13-12-26. UTR 987654321098",
            sourceApp = "HDFC"
        )
        assertNotNull(parsed)
        assertEquals(150_000L, parsed?.amountPaise)
        assertEquals(TxType.INCOME, parsed?.type)
        assertEquals("Kulfi Wholesale", parsed?.merchant)
        assertEquals("987654321098", parsed?.referenceId)
    }

    @Test
    fun ignoresOtpAndCollectRequestSpam() {
        assertNull(UpiNotificationParser.parse("Bank", "Your OTP for Rs. 500 transaction is 123456"))
        assertNull(UpiNotificationParser.parse("PhonePe", "Raj requested ₹400 on PhonePe"))
        assertNull(UpiNotificationParser.parse("Promo", "Win up to ₹500 cashback on your next payment"))
    }
}
