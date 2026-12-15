package com.ledgekit.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitBillsShareFormatTest {

    @Test
    fun buildWhatsAppShareText_usesActiveCurrencySymbolAndComputesSettlements() {
        val group = SplitGroup(
            id = "g1",
            name = "Goa Trip",
            members = listOf("You", "Alex"),
            expenses = listOf(
                SplitExpenseItem(
                    id = "e1",
                    title = "Hotel",
                    amount = 200.0,
                    paidBy = "You",
                    splitAmong = listOf("You", "Alex")
                )
            )
        )

        val usdShare = SplitBillsStore.buildWhatsAppShareText(
            group = group,
            webShareUrl = "https://example.com/split",
            currencySymbol = "$"
        )

        assertTrue(usdShare.contains("Total Spend: \$200"))
        assertTrue(usdShare.contains("Hotel: \$200"))
        assertTrue(usdShare.contains("→ Alex pays You: \$100"))
        assertFalse(usdShare.contains("₹"))
    }

    @Test
    fun buildStandaloneHtmlReport_escapesHtmlAndHonorsCurrencySymbol() {
        val group = SplitGroup(
            id = "g2",
            name = "Trip <script>alert(1)</script>",
            members = listOf("You", "Sam"),
            expenses = listOf(
                SplitExpenseItem(
                    id = "e2",
                    title = "Dinner & Drinks",
                    amount = 80.0,
                    paidBy = "Sam",
                    splitAmong = listOf("You", "Sam")
                )
            )
        )

        val html = SplitBillsStore.buildStandaloneHtmlReport(group, currencySymbol = "€")
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"))
        assertFalse(html.contains("<script>alert(1)</script>"))
        assertTrue(html.contains("€80"))
        assertTrue(html.contains("€40"))
        assertFalse(html.contains("₹"))
    }
}
