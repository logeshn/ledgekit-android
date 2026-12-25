package com.ledgekit.app.data

import com.ledgekit.app.widget.LedgeKitWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SecurityAndWidgetHardeningTest {

    @Test
    fun splitDeepLinkRejectsOversizedPayloads() {
        val oversized = "A".repeat(40_000)
        assertNull(SplitBillsStore.decodeSharePayload("ledgekit://split?d=$oversized"))
    }

    @Test
    fun splitDeepLinkRoundTripsValidGroup() {
        val group = SplitGroup(
            id = "g1",
            name = "Goa Trip",
            members = listOf("You", "Sam"),
            upiId = "you@upi",
            expenses = listOf(
                SplitExpenseItem(
                    id = "e1",
                    title = "Dinner",
                    amount = 1200.0,
                    paidBy = "You",
                    splitAmong = listOf("You", "Sam")
                )
            )
        )
        val link = SplitBillsStore.buildAppDeepLink(group)
        val decoded = SplitBillsStore.decodeSharePayload(link)
        assertNotNull(decoded)
        assertEquals("Goa Trip", decoded?.name)
        assertEquals(1, decoded?.expenses?.size)
    }

    @Test
    fun widgetFormatsExactPaiseWithDynamicCurrency() {
        assertEquals("₹450", LedgeKitWidgetProvider.formatCompactAmount(45_000L, "₹"))
        assertEquals("₹25.6", LedgeKitWidgetProvider.formatCompactAmount(2_560L, "₹"))
        assertEquals("₹25.02", LedgeKitWidgetProvider.formatCompactAmount(2_502L, "₹"))
        assertEquals("₹15.0k", LedgeKitWidgetProvider.formatCompactAmount(1_500_000L, "₹"))
        assertEquals("₹1.2L", LedgeKitWidgetProvider.formatCompactAmount(12_000_000L, "₹"))
        assertEquals("$99", LedgeKitWidgetProvider.formatCompactAmount(9_900L, "$"))
        assertEquals("$12.5k", LedgeKitWidgetProvider.formatCompactAmount(1_250_000L, "$"))
        assertEquals("$1.5M", LedgeKitWidgetProvider.formatCompactAmount(150_000_000L, "$"))
    }
}
