package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryIconPackTest {

    @Test
    fun packContains503UniqueIconsWithAtLeast55PerGroup() {
        assertEquals(503, CategoryIconPack.ALL_ICONS.size)
        val ids = CategoryIconPack.ALL_ICONS.map { it.id }.toSet()
        assertEquals(503, ids.size)
        for (icon in CategoryIconPack.ALL_ICONS) {
            assertTrue(icon.label.isNotBlank())
            assertTrue(icon.group in CategoryIconPack.PACK_GROUPS)
            assertTrue(icon.fallbackEmoji.isNotBlank())
            assertTrue(icon.keywords.isNotEmpty())
            assertEquals("pack:${icon.id}", CategoryIconPack.encodePackIcon(icon.id))
            assertEquals(icon.id, CategoryIconPack.extractPackIconId("pack:${icon.id}"))
        }
        assertEquals(503, CategoryIconPack.iconsInGroup("All").size)
        for (group in CategoryIconPack.PACK_GROUPS.filter { it != "All" }) {
            assertTrue("Group $group should have >= 55 icons", CategoryIconPack.iconsInGroup(group).size >= 55)
        }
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
        assertEquals("biryani_pot", CategoryIconPack.suggestPackIcons("Chicken Biryani").first().id)
        assertEquals("idli", CategoryIconPack.suggestPackIcons("Idli Sambar").first().id)
        assertEquals("chaat", CategoryIconPack.suggestPackIcons("Paani Poori").first().id)
        assertEquals("puffs", CategoryIconPack.suggestPackIcons("Egg Puffs").first().id)
        assertEquals("bonda", CategoryIconPack.suggestPackIcons("Mysore Bonda").first().id)
        assertEquals("vada", CategoryIconPack.suggestPackIcons("Medu Vada").first().id)
        assertEquals("masala_vada", CategoryIconPack.suggestPackIcons("Masala Vada").first().id)
        assertEquals("xray", CategoryIconPack.suggestPackIcons("Blood Test Lab").first().id)
        assertEquals("stocks_chart", CategoryIconPack.suggestPackIcons("Mutual Fund SIP").first().id)
        assertEquals("credit_card", CategoryIconPack.suggestPackIcons("Credit Card Bill").first().id)
    }

    @Test
    fun resolveIconForCategoryUpgradesExistingCategoriesAutomatically() {
        assertEquals("coffee", CategoryIconPack.resolveIconForCategory("Tea & Coffee", iconKey = "emoji:☕").id)
        assertEquals("fuel", CategoryIconPack.resolveIconForCategory("Petrol", iconKey = "category").id)
        assertEquals("bike", CategoryIconPack.resolveIconForCategory("Service", iconKey = "motor-bike(2).png").id)
        assertEquals("income", CategoryIconPack.resolveIconForCategory("Unknown", isIncome = true).id)
        assertEquals("tag_label", CategoryIconPack.resolveIconForCategory("Completely Random Xyz").id)
    }

    @Test
    fun emojiForResolvesPackIconKeyToFallbackEmoji() {
        assertEquals("☕", CategoryEmojiHelper.emojiFor("Custom", iconKey = "pack:coffee"))
        assertEquals("⛽", CategoryEmojiHelper.emojiFor("Custom", iconKey = "pack:fuel"))
        assertEquals("🚇", CategoryEmojiHelper.emojiFor("Custom", iconKey = "pack:metro"))
        assertEquals("🏗️", CategoryEmojiHelper.emojiFor("Custom", iconKey = "pack:construction"))
        assertNotNull(CategoryIconPack.drawableResForIconKey("pack:dosa"))
        assertNotNull(CategoryIconPack.drawableResForIconKey("pack:puffs"))
        assertNotNull(CategoryIconPack.drawableResForIconKey("pack:bonda"))
        assertNotNull(CategoryIconPack.drawableResForIconKey("pack:vada"))
        assertNotNull(CategoryIconPack.drawableResForIconKey("pack:masala_vada"))
        assertNull(CategoryIconPack.drawableResForIconKey("pack:nonexistent"))
    }
}
