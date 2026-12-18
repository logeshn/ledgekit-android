package com.ledgekit.app.data

import org.junit.Assert.*
import org.junit.Test

class CategoryEmojiHelperTest {

    @Test
    fun emojiFor_avoidsSubstringCollisions() {
        // "car" must not match "care"
        assertNotEquals("⛽", CategoryEmojiHelper.emojiFor("Personal Care"))
        assertNotEquals("🚗", CategoryEmojiHelper.emojiFor("Personal Care"))

        // "Street Food & Quick Bites" under "Snacks" must get snack emoji, not generic food plate
        assertEquals("🍿", CategoryEmojiHelper.emojiFor("Street Food & Quick Bites", "Snacks"))

        // "ola" must not match "Cola"
        val colaEmoji = CategoryEmojiHelper.emojiFor("Cola")
        assertNotEquals("🛒", colaEmoji)
        assertNotEquals("🍨", colaEmoji)
        assertNotEquals("🚗", colaEmoji)

        // "eb" must not match "Debit", "fun" must not match "Fund", "mess" must not match "Message"
        assertNotEquals("💡", CategoryEmojiHelper.emojiFor("Debit Card"))
        assertNotEquals("🎬", CategoryEmojiHelper.emojiFor("Mutual Fund"))
        assertNotEquals("🍽️", CategoryEmojiHelper.emojiFor("Message"))
    }

    @Test
    fun emojiFor_checksSubcategoryBeforeParent() {
        assertEquals("🍨", CategoryEmojiHelper.emojiFor("Ice Cream & Sweets", "Food"))
        assertEquals("🍿", CategoryEmojiHelper.emojiFor("Street Food & Quick Bites", "Food"))
        // Falls back to parent when subcategory has no direct match
        assertEquals("🍽️", CategoryEmojiHelper.emojiFor("Custom Sub", "Food"))
    }

    @Test
    fun customEmojiEncodingAndPriorityWorkForPredefinedAndKeyboardEmojis() {
        assertEquals("emoji:🍕", CategoryEmojiHelper.encodeCustomEmoji("🍕"))
        assertEquals("emoji:🍔", CategoryEmojiHelper.encodeCustomEmoji("🍕🍔"))
        assertEquals("emoji:👨‍👩‍👧", CategoryEmojiHelper.encodeCustomEmoji("👨‍👩‍👧"))
        assertEquals(null, CategoryEmojiHelper.encodeCustomEmoji("   "))

        assertEquals("🍕", CategoryEmojiHelper.extractCustomEmoji("emoji:🍕"))
        assertEquals(null, CategoryEmojiHelper.extractCustomEmoji("category"))
        assertEquals(null, CategoryEmojiHelper.extractCustomEmoji("subdirectory_arrow_right"))

        // Custom iconKey takes priority over name-based auto-matching
        assertEquals("🎯", CategoryEmojiHelper.emojiFor("Food", iconKey = "emoji:🎯"))
        assertEquals("🍽️", CategoryEmojiHelper.emojiFor("Food", iconKey = "category"))
        assertTrue(CategoryEmojiHelper.PREDEFINED_EMOJI_GROUPS.size >= 6)
        assertTrue(CategoryEmojiHelper.CURATED_CATEGORY_COLORS.size >= 10)
    }

    @Test
    fun mapsCashewPngIconsAndStripsZeroWidthSpaceEmojis() {
        assertEquals("🥛", CategoryEmojiHelper.extractCustomEmoji(CategoryEmojiHelper.encodeCustomEmoji("\u200B🥛")))
        assertEquals("🏍️", CategoryEmojiHelper.emojiFor("Bike Service", "Vehicle & Fuel", false, "motor-bike(2).png"))
        assertEquals("💊", CategoryEmojiHelper.emojiFor("PSG - Hair Medicine", null, false, "multivitamin.png"))
        assertEquals("👓", CategoryEmojiHelper.emojiFor("Eye Hospital", null, false, "vision.png"))
        assertEquals("🧸", CategoryEmojiHelper.emojiFor("Toys", "Gifts", false, "teddy-bear.png"))
        assertEquals("🍛", CategoryEmojiHelper.emojiFor("Kaalan", "Snacks", false, "curry.png"))
        assertEquals("🌴", CategoryEmojiHelper.emojiFor("Beach Game", "Entertainment", false, "coconut-tree.png"))
        assertEquals("📺", CategoryEmojiHelper.emojiFor("Monitor", "Household Items", false, "television.png"))
        assertEquals("🏠", CategoryEmojiHelper.emojiFor("Chennai House", "Rent", false, "house(1).png"))
        assertEquals("🚕", CategoryEmojiHelper.emojiFor("Taxi", "Transportation", false, "taxi(1).png"))
        assertEquals("🤝", CategoryEmojiHelper.emojiFor("Lent", null, false, "loan.png"))
        // Generic Cashew image.png placeholder falls back to name matching
        assertEquals("🏦", CategoryEmojiHelper.emojiFor("Debt", null, true, "image.png"))
    }

    @Test
    fun extractCustomEmoji_normalizesTextPresentationCashewEmojisToColorPresentation() {
        assertEquals("☁️", CategoryEmojiHelper.extractCustomEmoji("emoji:☁"))
        assertEquals("🏘️", CategoryEmojiHelper.extractCustomEmoji("emoji:🏘"))
        assertEquals("🅿️", CategoryEmojiHelper.extractCustomEmoji("emoji:🅿"))
        assertEquals("🛠️", CategoryEmojiHelper.extractCustomEmoji("emoji:🛠"))
        assertEquals("💆‍♂️", CategoryEmojiHelper.extractCustomEmoji("emoji:💆\u200d♂"))
    }
}
