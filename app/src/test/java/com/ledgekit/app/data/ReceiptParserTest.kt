package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReceiptParserTest {

    @Test
    fun extractsGrandTotalMerchantAndFoodCategoryFromIndianRestaurantReceipt() {
        val sample = """
            TAX INVOICE
            A2B Adyar Ananda Bhavan
            GSTIN: 33AABCA1234D1Z5
            Date: 14-12-2026
            Masala Dosa       120.00
            Filter Coffee      45.00
            Sub Total         165.00
            CGST 2.5%           4.13
            SGST 2.5%           4.12
            Grand Total       ₹173.25
            Thank you visit again!
        """.trimIndent()

        val parsed = ReceiptParser.parse(sample)
        assertEquals("A2B Adyar Ananda Bhavan", parsed.merchantName)
        assertEquals(17_325L, parsed.totalAmountPaise)
        assertEquals("Food", parsed.suggestedCategoryHint)
    }

    @Test
    fun extractsFuelTotalAndIgnoresPhoneAndInvoiceNumbers() {
        val sample = """
            INDIAN OIL PETROL BUNK
            Tel: 9876543210
            Inv No: 2026121499
            Petrol 5.00 L
            Net Payable
            Rs. 512.50
        """.trimIndent()

        val parsed = ReceiptParser.parse(sample)
        assertEquals("INDIAN OIL PETROL BUNK", parsed.merchantName)
        assertEquals(51_250L, parsed.totalAmountPaise)
        assertEquals("Fuel", parsed.suggestedCategoryHint)
    }

    @Test
    fun returnsNullsOnBlankText() {
        val parsed = ReceiptParser.parse("   \n  ")
        assertNull(parsed.merchantName)
        assertNull(parsed.totalAmountPaise)
        assertNull(parsed.suggestedCategoryHint)
    }
}
