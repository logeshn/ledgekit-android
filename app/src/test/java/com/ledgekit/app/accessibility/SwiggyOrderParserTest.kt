package com.ledgekit.app.accessibility

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class SwiggyOrderParserTest {

    private val fixedNow = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 10, 19, 30, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    @Test
    fun parseCardNodes_extractsSwiggyFoodOrderAccurately() {
        val lines = listOf(
            "Mani's Dum Biryani",
            "Ramapuram",
            "₹380.02",
            "Delivered",
            "Chicken Biryani (1), Egg Masala (1)",
            "Dec 09, 2026, 08:45 PM",
            "REORDER",
            "RATE ORDER"
        )
        val order = SwiggyOrderParser.parseCardNodes(lines, fixedNow)
        assertNotNull(order)
        assertEquals("Swiggy", order!!.platform)
        assertEquals("Mani's Dum Biryani", order.restaurant)
        assertEquals("Ramapuram", order.district)
        assertEquals(380.02, order.amount, 0.001)
        assertEquals("Chicken Biryani (1), Egg Masala (1)", order.itemsSummary)
        assertTrue(order.hasValidDate)
        assertTrue(order.hasTimeComponent)
        assertTrue(order.id.startsWith("SWIGGY_A11Y_"))

        // Deterministic ID: parsing the same card again produces the exact same ID
        val orderAgain = SwiggyOrderParser.parseCardNodes(lines, fixedNow)
        assertEquals(order.id, orderAgain?.id)
    }

    @Test
    fun parseCardNodes_extractsSwiggyInstamartOrderAndRelativeYesterdayDate() {
        val lines = listOf(
            "Swiggy Instamart",
            "Karur",
            "₹245",
            "Delivered",
            "Lays Classic x 2, Milk x 1",
            "Yesterday, 4:45 PM",
            "REORDER"
        )
        val order = SwiggyOrderParser.parseCardNodes(lines, fixedNow)
        assertNotNull(order)
        assertEquals("Swiggy Instamart", order!!.platform)
        assertEquals(245.0, order.amount, 0.001)
        assertTrue(order.id.startsWith("INSTAMART_A11Y_"))
        assertTrue(order.hasValidDate)
        assertTrue(order.hasTimeComponent)

        val cal = Calendar.getInstance().apply { timeInMillis = order.dateMillis }
        assertEquals(2026, cal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, cal.get(Calendar.MONTH))
        assertEquals(9, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(16, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(45, cal.get(Calendar.MINUTE))
    }

    @Test
    fun parseCardNodes_rejectsCancelledAndPaymentFailedOrders() {
        val cancelled = listOf(
            "KFC",
            "₹350",
            "Order Cancelled",
            "Dec 08, 2026, 07:30 PM",
            "REORDER"
        )
        assertNull(SwiggyOrderParser.parseCardNodes(cancelled, fixedNow))

        val failed = listOf(
            "Dominos Pizza",
            "₹499",
            "Payment Failed",
            "Dec 08, 2026, 09:10 PM"
        )
        assertNull(SwiggyOrderParser.parseCardNodes(failed, fixedNow))
    }

    @Test
    fun parseCardNodes_ignoresPromotionalDiscountPricesAndMenuItemsWithoutDate() {
        // Restaurant menu item has a price but no order date -> must return null
        val menuItem = listOf(
            "Chicken Dum Biryani",
            "₹299",
            "Bestseller • Serves 1",
            "ADD"
        )
        assertNull(SwiggyOrderParser.parseCardNodes(menuItem, fixedNow))

        // Order card with promotional "Saved ₹50" before real total "₹412.50"
        val withPromo = listOf(
            "SS Hyderabad Biryani",
            "Saved ₹50 with Swiggy One",
            "₹412.50",
            "Delivered on 8 Dec, 4:45 PM",
            "Chicken Biryani x 1",
            "REORDER"
        )
        val order = SwiggyOrderParser.parseCardNodes(withPromo, fixedNow)
        assertNotNull(order)
        assertEquals(412.50, order!!.amount, 0.001)
    }

    @Test
    fun parseFlatScreenLines_splitsMultipleOrdersCleanly() {
        val flat = listOf(
            "PAST ORDERS",
            "A2B - Adyar Ananda Bhavan",
            "Chennai",
            "₹215",
            "Delivered",
            "Ghee Roast (1), Filter Coffee (1)",
            "Dec 07, 2026, 09:15 AM",
            "REORDER",
            "RATE ORDER",
            "Swiggy Instamart",
            "₹180",
            "Delivered",
            "Bread (1), Eggs (1)",
            "Dec 06, 2026, 06:20 PM",
            "REORDER",
            "VIEW MORE ORDERS"
        )
        val parsed = SwiggyOrderParser.parseFlatScreenLines(flat, fixedNow)
        assertEquals(2, parsed.size)
        assertEquals("A2B - Adyar Ananda Bhavan", parsed[0].restaurant)
        assertEquals(215.0, parsed[0].amount, 0.001)
        assertEquals("Swiggy Instamart", parsed[1].platform)
        assertEquals(180.0, parsed[1].amount, 0.001)
    }

    @Test
    fun isOrdersScreen_detectsPastOrdersAndBlocksCheckoutOtp() {
        assertTrue(SwiggyOrderParser.isOrdersScreen(listOf("PAST ORDERS", "Mani's Dum Biryani", "REORDER")))
        assertFalse(SwiggyOrderParser.isOrdersScreen(listOf("What's on your mind?", "Biryani", "Pizza")))
        assertFalse(
            SwiggyOrderParser.isOrdersScreen(
                listOf("Trichy Sethuram Mess, serving South Indian, will be delivered in 30-40 min, costs ₹150 for two")
            )
        )
        assertFalse(SwiggyOrderParser.isOrdersScreen(listOf("PAST ORDERS", "Enter OTP", "Proceed to Pay")))
        assertTrue(SwiggyOrderParser.isLoadMoreLabel("VIEW MORE ORDERS"))
        assertFalse(SwiggyOrderParser.isLoadMoreLabel("REORDER"))
    }
}
