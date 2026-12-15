package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitBillsStoreTest {

    @Test
    fun computeSummarySimplifiesGroupDebts() {
        val group = SplitGroup(
            name = "Ooty Trip",
            members = listOf("You", "Karthik", "Arun"),
            expenses = listOf(
                SplitExpenseItem(
                    title = "Hotel",
                    amount = 3000.0,
                    paidBy = "You",
                    splitAmong = listOf("You", "Karthik", "Arun")
                ),
                SplitExpenseItem(
                    title = "Fuel",
                    amount = 900.0,
                    paidBy = "Karthik",
                    splitAmong = listOf("You", "Karthik", "Arun")
                )
            )
        )

        val summary = SplitBillsStore.computeSummary(group)
        assertEquals(3900.0, summary.totalSpend, 0.01)
        // Each share = 1300. You paid 3000 (+1700), Karthik paid 900 (-400), Arun paid 0 (-1300)
        assertEquals(1700.0, summary.yourNetBalance, 0.01)
        assertEquals(2, summary.suggestedTransfers.size)
        assertEquals("Arun", summary.suggestedTransfers[0].from)
        assertEquals("You", summary.suggestedTransfers[0].to)
        assertEquals(1300.0, summary.suggestedTransfers[0].amount, 0.01)
        assertEquals("Karthik", summary.suggestedTransfers[1].from)
        assertEquals("You", summary.suggestedTransfers[1].to)
        assertEquals(400.0, summary.suggestedTransfers[1].amount, 0.01)
    }

    @Test
    fun encodeAndDecodeSharePayloadRoundTripsCleanly() {
        val original = SplitGroup(
            id = "g1",
            name = "Friday Dinner",
            members = listOf("You", "Ravi"),
            upiId = "you@upi",
            expenses = listOf(
                SplitExpenseItem(
                    id = "e1",
                    title = "Biryani",
                    amount = 800.0,
                    paidBy = "You",
                    splitAmong = listOf("You", "Ravi")
                )
            )
        )

        val url = SplitBillsStore.buildWebShareUrl(original, SplitBillsStore.DEFAULT_VIEWER_BASE_URL)
        assertTrue(url.contains("#"))
        val decoded = SplitBillsStore.decodeSharePayload(url)
        assertNotNull(decoded)
        assertEquals("Friday Dinner", decoded!!.name)
        assertEquals("you@upi", decoded.upiId)
        assertEquals(1, decoded.expenses.size)
        assertEquals(800.0, decoded.expenses.first().amount, 0.01)
    }

    @Test
    fun buildUpiPayUrl_rejectsInjectedQueryParamsAndEscapesHtmlQuotes() {
        assertEquals(null, SplitBillsStore.buildUpiPayUrl("attacker@upi&am=99999&pn=Fake", "Trip", 500.0, "Dinner"))
        assertEquals(null, SplitBillsStore.buildUpiPayUrl("not-a-upi", "Trip", 500.0, "Dinner"))
        val valid = SplitBillsStore.buildUpiPayUrl("alice.pay_1@okhdfcbank", "Trip", 500.0, "Dinner")
        assertNotNull(valid)
        assertTrue(valid!!.startsWith("upi://pay?pa=alice.pay_1%40okhdfcbank&pn="))

        val html = SplitBillsStore.buildStandaloneHtmlReport(
            SplitGroup(
                id = "g2",
                name = "O'Brien's Trip",
                members = listOf("You", "O'Brien"),
                upiId = "alice@okaxis",
                expenses = listOf(SplitExpenseItem(id = "e1", title = "Chef's Special", amount = 200.0, paidBy = "You", splitAmong = listOf("You", "O'Brien")))
            )
        )
        assertTrue(html.contains("O&#39;Brien&#39;s Trip"))
    }
}
