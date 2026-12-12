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
}
