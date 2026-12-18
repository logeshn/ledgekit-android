package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryIconPackTest {

    @Test
    fun packContains30UniqueIconsWithValidFallbacks() {
        assertEquals(30, CategoryIconPack.ALL_ICONS.size)
        val ids = CategoryIconPack.ALL_ICONS.map { it.id }.toSet()
        assertEquals(30, ids.size)
        for (icon in CategoryIconPack.ALL_ICONS) {
            assertTrue(icon.label.isNotBlank())
            assertTrue(icon.fallbackEmoji.isNotBlank())
            assertTrue(icon.keywords.isNotEmpty())
            assertEquals("pack:${icon.id}", CategoryIconPack.encodePackIcon(icon.id))
            assertEquals(icon.id, CategoryIconPack.extractPackIconId("pack:${icon.id}"))
        }
    }

    @Test
    fun suggestPackIconsRanksBestDynamicMatchFirst() {
        assertEquals("coffee", CategoryIconPack.suggestPackIcons("Tea & Coffee").first().id)
        assertEquals("fuel", CategoryIconPack.suggestPackIcons("Petrol - Chennai", "Vehicle & Fuel").first().id)
        assertEquals("medicine", CategoryIconPack.suggestPackIcons("PSG - Hair Medicine").first().id)
        assertEquals("kulfi", CategoryIconPack.suggestPackIcons("Kulfi Business").first().id)
        assertEquals("travel", CategoryIconPack.suggestPackIcons("Trip - Ooty").first().id)
        assertEquals("devotional", CategoryIconPack.suggestPackIcons("Sabarimala", "Devotional").first().id)
        assertEquals("transfer", CategoryIconPack.suggestPackIcons("Amma", "Transfer to Family").first().id)
    }

    @Test
    fun emojiForResolvesPackIconKeyToFallbackEmoji() {
        assertEquals("☕", CategoryEmojiHelper.emojiFor("Custom", iconKey = "pack:coffee"))
        assertEquals("⛽", CategoryEmojiHelper.emojiFor("Custom", iconKey = "pack:fuel"))
        assertEquals("🪔", CategoryEmojiHelper.emojiFor("Custom", iconKey = "pack:devotional"))
        assertNotNull(CategoryIconPack.drawableResForIconKey("pack:food"))
        assertNull(CategoryIconPack.drawableResForIconKey("pack:nonexistent"))
    }
}
