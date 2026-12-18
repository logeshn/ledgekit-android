package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryIconPackTest {

    @Test
    fun packContains100UniqueIconsWithValidGroupsAndFallbacks() {
        assertEquals(100, CategoryIconPack.ALL_ICONS.size)
        val ids = CategoryIconPack.ALL_ICONS.map { it.id }.toSet()
        assertEquals(100, ids.size)
        for (icon in CategoryIconPack.ALL_ICONS) {
            assertTrue(icon.label.isNotBlank())
            assertTrue(icon.group in CategoryIconPack.PACK_GROUPS)
            assertTrue(icon.fallbackEmoji.isNotBlank())
            assertTrue(icon.keywords.isNotEmpty())
            assertEquals("pack:${icon.id}", CategoryIconPack.encodePackIcon(icon.id))
            assertEquals(icon.id, CategoryIconPack.extractPackIconId("pack:${icon.id}"))
        }
        assertEquals(100, CategoryIconPack.iconsInGroup("All").size)
    }

    @Test
    fun suggestPackIconsRanksBestDynamicMatchFirst() {
        assertEquals("coffee", CategoryIconPack.suggestPackIcons("Tea & Coffee").first().id)
        assertEquals("fuel", CategoryIconPack.suggestPackIcons("Petrol - Chennai", "Vehicle & Fuel").first().id)
        assertEquals("hair_care", CategoryIconPack.suggestPackIcons("PSG - Hair Minoxidil").first().id)
        assertEquals("kulfi", CategoryIconPack.suggestPackIcons("Kulfi Business").first().id)
        assertEquals("travel", CategoryIconPack.suggestPackIcons("Trip - Ooty").first().id)
        assertEquals("hills", CategoryIconPack.suggestPackIcons("Ooty Hills").first().id)
        assertEquals("metro", CategoryIconPack.suggestPackIcons("CMRL Card").first().id)
        assertEquals("eye_care", CategoryIconPack.suggestPackIcons("Eye Hospital").first().id)
        assertEquals("car_wash", CategoryIconPack.suggestPackIcons("Waterwash").first().id)
        assertEquals("construction", CategoryIconPack.suggestPackIcons("Home Construction").first().id)
        assertEquals("crackers", CategoryIconPack.suggestPackIcons("Crackers").first().id)
        assertEquals("devotional", CategoryIconPack.suggestPackIcons("Sabarimala", "Devotional").first().id)
        assertEquals("transfer", CategoryIconPack.suggestPackIcons("Amma", "Transfer to Family").first().id)
    }

    @Test
    fun emojiForResolvesPackIconKeyToFallbackEmoji() {
        assertEquals("☕", CategoryEmojiHelper.emojiFor("Custom", iconKey = "pack:coffee"))
        assertEquals("⛽", CategoryEmojiHelper.emojiFor("Custom", iconKey = "pack:fuel"))
        assertEquals("🚇", CategoryEmojiHelper.emojiFor("Custom", iconKey = "pack:metro"))
        assertEquals("🏗️", CategoryEmojiHelper.emojiFor("Custom", iconKey = "pack:construction"))
        assertNotNull(CategoryIconPack.drawableResForIconKey("pack:dosa"))
        assertNull(CategoryIconPack.drawableResForIconKey("pack:nonexistent"))
    }
}
