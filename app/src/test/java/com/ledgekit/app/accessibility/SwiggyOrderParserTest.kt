package com.ledgekit.app.accessibility

import com.ledgekit.app.data.OrderVaultStore
import com.ledgekit.app.data.VaultOrder
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class SwiggyOrderParserTest {

    private val fixedNow = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 11, 0, 1, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    @Test
    fun parseCardNodes_extracts2026SwiggyPastOrdersCardFormat() {
        val card1 = listOf(
            "Amutha Surabhi Virunt...",
            "Delivered",
            "Karur",
            "1 X",
            "Chicken Biryani",
            "Your Food Rating",
            "Delivery Rating",
            "REORDER",
            "Ordered: December 10, 7:36 PM • Bill Total: ₹111"
        )
        val o1 = SwiggyOrderParser.parseCardNodes(card1, fixedNow)
        assertNotNull(o1)
        assertEquals("Swiggy", o1!!.platform)
        assertEquals("Amutha Surabhi Virunt...", o1.restaurant)
        assertEquals("Karur", o1.district)
        assertEquals(111.0, o1.amount, 0.001)
        assertEquals("1x Chicken Biryani", o1.itemsSummary)
        assertTrue(o1.hasValidDate)
        assertTrue(o1.hasTimeComponent)

        val cal = Calendar.getInstance().apply { timeInMillis = o1.dateMillis }
        assertEquals(2026, cal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, cal.get(Calendar.MONTH))
        assertEquals(10, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(19, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(36, cal.get(Calendar.MINUTE))

        val card2 = listOf(
            "Ambur Star Briyani",
            "Delivered",
            "Ramapuram",
            "1 X",
            "Boild Egg 1pcs",
            "1 X",
            "Chicken 65' Briyani",
            "Your Food Rating",
            "Delivery Rating",
            "REORDER",
            "Ordered: December 2, 9:58 PM • Bill Total: ₹269"
        )
        val o2 = SwiggyOrderParser.parseCardNodes(card2, fixedNow)
        assertNotNull(o2)
        assertEquals("Ambur Star Briyani", o2!!.restaurant)
        assertEquals("Ramapuram", o2.district)
        assertEquals(269.0, o2.amount, 0.001)
        assertEquals("1x Boild Egg 1pcs, 1x Chicken 65' Briyani", o2.itemsSummary)
    }

    @Test
    fun parseFlatScreenLines_parsesMultiple2026PastOrderCards() {
        val screen = listOf(
            "MY ACCOUNT",
            "Help",
            "PAST ORDERS",
            "Food",
            "Instamart",
            "Amutha Surabhi Virunt...",
            "Delivered",
            "Karur",
            "1 X",
            "Chicken Biryani",
            "Your Food Rating",
            "Delivery Rating",
            "REORDER",
            "Ordered: December 10, 7:36 PM • Bill Total: ₹111",
            "Ambur Star Briyani",
            "Delivered",
            "Ramapuram",
            "1 X",
            "Boild Egg 1pcs",
            "1 X",
            "Chicken 65' Briyani",
            "Your Food Rating",
            "Delivery Rating",
            "REORDER",
            "Ordered: December 2, 9:58 PM • Bill Total: ₹269"
        )
        assertTrue(SwiggyOrderParser.isOrdersScreen(screen))
        val parsed = SwiggyOrderParser.parseFlatScreenLines(screen, fixedNow)
        assertEquals(2, parsed.size)
        assertEquals(111.0, parsed[0].amount, 0.001)
        assertEquals(269.0, parsed[1].amount, 0.001)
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

        val cal = Calendar.getInstance().apply { timeInMillis = order.dateMillis }
        assertEquals(2026, cal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, cal.get(Calendar.MONTH))
        assertEquals(10, cal.get(Calendar.DAY_OF_MONTH))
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
        val menuItem = listOf(
            "Chicken Dum Biryani",
            "₹299",
            "Bestseller • Serves 1",
            "ADD"
        )
        assertNull(SwiggyOrderParser.parseCardNodes(menuItem, fixedNow))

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
    fun isOrdersScreen_blocksHomeReorderMenuAndCheckoutOtp() {
        assertTrue(SwiggyOrderParser.isOrdersScreen(listOf("PAST ORDERS", "Amutha Surabhi", "Ordered: December 10, 7:36 PM • Bill Total: ₹111")))
        assertFalse(SwiggyOrderParser.isOrdersScreen(listOf("What's on your mind?", "Biryani", "Pizza")))
        assertFalse(
            SwiggyOrderParser.isOrdersScreen(
                listOf("Trichy Sethuram Mess, serving South Indian, will be delivered in 30-40 min, costs ₹150 for two")
            )
        )
        assertFalse(
            SwiggyOrderParser.isOrdersScreen(
                listOf("REORDER", "Search by restaurant or dish", "KFC • 25-35 mins", "Chicken Mingles Bucket", "₹428.57")
            )
        )
        assertFalse(SwiggyOrderParser.isOrdersScreen(listOf("PAST ORDERS", "Enter OTP", "Proceed to Pay")))
        assertTrue(SwiggyOrderParser.isLoadMoreLabel("VIEW MORE ORDERS"))
    }

    @Test
    fun yearTracker_rollsBackAcrossMultipleYearsAndPreservesOverlappingFrames() {
        val tracker = SwiggyYearTracker(fixedNow)

        // Frame 1: Dec 2026 -> Jan 2026 -> Dec 2025
        val dec2026 = SwiggyOrderParser.parseCardNodes(
            listOf("Hotel A", "Delivered", "Ordered: December 10, 7:36 PM • Bill Total: ₹111"),
            fixedNow, "Swiggy", tracker
        )!!
        val jan2026 = SwiggyOrderParser.parseCardNodes(
            listOf("Hotel B", "Delivered", "Ordered: January 15, 1:20 PM • Bill Total: ₹220"),
            fixedNow, "Swiggy", tracker
        )!!
        val dec2025 = SwiggyOrderParser.parseCardNodes(
            listOf("Hotel C", "Delivered", "Ordered: December 28, 8:10 PM • Bill Total: ₹310"),
            fixedNow, "Swiggy", tracker
        )!!

        // Frame 2 overlaps Hotel B (still visible at top) and introduces Jan 2025 & Dec 2024
        val jan2026Again = SwiggyOrderParser.parseCardNodes(
            listOf("Hotel B", "Delivered", "Ordered: January 15, 1:20 PM • Bill Total: ₹220"),
            fixedNow, "Swiggy", tracker
        )!!
        val jan2025 = SwiggyOrderParser.parseCardNodes(
            listOf("Hotel D", "Delivered", "Ordered: January 8, 9:00 PM • Bill Total: ₹190"),
            fixedNow, "Swiggy", tracker
        )!!
        val dec2024 = SwiggyOrderParser.parseCardNodes(
            listOf("Hotel E", "Delivered", "Ordered: December 19, 8:00 PM • Bill Total: ₹450"),
            fixedNow, "Swiggy", tracker
        )!!

        fun yearOf(ms: Long) = Calendar.getInstance().apply { timeInMillis = ms }.get(Calendar.YEAR)
        assertEquals(2026, yearOf(dec2026.dateMillis))
        assertEquals(2026, yearOf(jan2026.dateMillis))
        assertEquals(2025, yearOf(dec2025.dateMillis))
        assertEquals(2026, yearOf(jan2026Again.dateMillis)) // Overlapping card kept 2026!
        assertEquals(jan2026.id, jan2026Again.id)
        assertEquals(2025, yearOf(jan2025.dateMillis))
        assertEquals(2024, yearOf(dec2024.dateMillis))
    }

    @Test
    fun parseFlatScreenLines_parsesTalkBackAccessibilityLayoutAndSkipsPartialTopFooter() {
        val screenLines = listOf(
            // Partial top-of-screen footer from card scrolled off top — must be ignored
            "REORDER",
            "Ordered on December 10, 7:36 PM. Total bill: ₹111 rupees.",
            // Complete card 1 (Delivered + TalkBack labels + duplicate item rows)
            "Restaurant image of Ambur Star Briyani",
            "Ambur Star Briyani",
            "Restaurant: Ambur Star Briyani",
            "Ramapuram",
            "Restaurant address: Ramapuram",
            "Order status: Delivered",
            "Boild Egg 1pcs, quantity 1",
            "1 X",
            "Boild Egg 1pcs",
            "Chicken 65' Briyani, quantity 1",
            "1 X",
            "Chicken 65' Briyani",
            "Your Food Rating",
            "Your Food Rating Star 1",
            "Delivery Rating, 5 out of 5",
            "REORDER",
            "Ordered on December 2, 9:58 PM. Total bill: ₹269 rupees.",
            // Complete card 2 (Cancelled — must be skipped)
            "Restaurant image of Kongu Mess",
            "Kongu Mess",
            "Restaurant: Kongu Mess",
            "Karur Locality",
            "Restaurant address: Karur Locality",
            "Order status: Cancelled",
            "Paneer Pepper Fry, quantity 1",
            "1 X",
            "Paneer Pepper Fry",
            "REORDER",
            "Ordered on October 1, 4:06 PM. Total bill: ₹180 rupees.",
            // Complete card 3 (Delivered with partial Refund Details button — must be kept)
            "Restaurant image of Hot Wings",
            "Karur",
            "Restaurant address: Karur",
            "Plate Shawarma, quantity 1",
            "1 X",
            "Plate Shawarma",
            "Refund Details",
            "Ordered on November 24, 8:22 PM. Total bill: ₹101 rupees."
        )

        val orders = SwiggyOrderParser.parseFlatScreenLines(screenLines, fixedNow)
        assertEquals(2, orders.size)

        assertEquals("Ambur Star Briyani", orders[0].restaurant)
        assertEquals("Ramapuram", orders[0].district)
        assertEquals(269.0, orders[0].amount, 0.001)
        assertEquals("1x Boild Egg 1pcs, 1x Chicken 65' Briyani", orders[0].itemsSummary)

        assertEquals("Hot Wings", orders[1].restaurant)
        assertEquals("Karur", orders[1].district)
        assertEquals(101.0, orders[1].amount, 0.001)
        assertEquals("1x Plate Shawarma", orders[1].itemsSummary)
    }

    @Test
    fun deduplicateOrders_mergesSwiggyWebViewAndA11yDuplicatesKeepingRealApiId() {
        val ts = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 2, 21, 58, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val webOrder = VaultOrder(
            id = "SWIGGY_192837465001",
            platform = "Swiggy",
            restaurant = "Ambur Star Briyani",
            amount = 269.0,
            dateMillis = ts + 25_000L, // API timestamp includes seconds
            itemsSummary = "Boild Egg 1pcs x1 (₹15), Chicken 65' Briyani x1 (₹195)",
            status = "Delivered",
            district = "Ramapuram",
            hasValidDate = true,
            hasTimeComponent = true
        )
        val a11yOrder = VaultOrder(
            id = "SWIGGY_A11Y_ABCDEF123456",
            platform = "Swiggy",
            restaurant = "Ambur Star Briyani",
            amount = 269.0,
            dateMillis = ts,
            itemsSummary = "1x Boild Egg 1pcs, 1x Chicken 65' Briyani",
            status = "Delivered",
            district = "Ramapuram",
            hasValidDate = true,
            hasTimeComponent = true
        )

        val deduped = OrderVaultStore.deduplicateOrders(listOf(a11yOrder, webOrder))
        assertEquals(1, deduped.size)
        assertEquals("SWIGGY_192837465001", deduped[0].id)
        assertTrue(deduped[0].itemsSummary.contains("₹195"))
    }

    @Test
    fun parseFlatScreenLines_splitsCardsOnVariantReorderLabelsAndNewOrderScreenMarkers() {
        val screen = listOf(
            "Previous Orders",
            "A2B Adyar Ananda Bhavan",
            "Karur",
            "Delivered",
            "1x Masala Dosa",
            "₹185",
            "Dec 10, 2026, 8:15 AM",
            "Reorder from A2B Adyar Ananda Bhavan",
            "SS Hyderabad Biryani",
            "Ramapuram",
            "Delivered",
            "1x Mutton Biryani",
            "₹340",
            "Dec 09, 2026, 1:20 PM",
            "Reorder from SS Hyderabad Biryani"
        )
        assertTrue(SwiggyOrderParser.isOrdersScreen(screen))
        val parsed = SwiggyOrderParser.parseFlatScreenLines(screen, fixedNow)
        assertEquals(2, parsed.size)
        assertEquals("A2B Adyar Ananda Bhavan", parsed[0].restaurant)
        assertEquals(185.0, parsed[0].amount, 0.001)
        assertEquals("SS Hyderabad Biryani", parsed[1].restaurant)
        assertEquals(340.0, parsed[1].amount, 0.001)
    }
}
