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
}
