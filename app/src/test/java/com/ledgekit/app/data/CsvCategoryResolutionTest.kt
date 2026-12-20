package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CsvCategoryResolutionTest {

    @Test
    fun resolvesScopedParentChildCategoriesWithoutCollision() {
        val cats = listOf(
            CategoryEntity(id = 1L, name = "Food", parentCategoryId = null, iconKey = "food", colorHex = 0L, isIncome = false),
            CategoryEntity(id = 2L, name = "Shopping", parentCategoryId = null, iconKey = "shop", colorHex = 0L, isIncome = false),
            CategoryEntity(id = 3L, name = "Gifts", parentCategoryId = null, iconKey = "gift", colorHex = 0L, isIncome = false),
            CategoryEntity(id = 4L, name = "Dress", parentCategoryId = 2L, iconKey = "dress", colorHex = 0L, isIncome = false),
            CategoryEntity(id = 5L, name = "Dress", parentCategoryId = 3L, iconKey = "dress", colorHex = 0L, isIncome = false),
            CategoryEntity(id = 6L, name = "Electronics", parentCategoryId = 2L, iconKey = "tech", colorHex = 0L, isIncome = false)
        )

        assertEquals(4L, BackupAndCsvManager.resolveCsvCategoryId("Shopping > Dress", cats, 1L))
        assertEquals(5L, BackupAndCsvManager.resolveCsvCategoryId("Gifts > Dress", cats, 1L))
        assertEquals(6L, BackupAndCsvManager.resolveCsvCategoryId("Shopping – Electronics", cats, 1L))
        // Missing child falls back to exact parent ("Shopping"), not default ("Food")
        assertEquals(2L, BackupAndCsvManager.resolveCsvCategoryId("Shopping > Shoes", cats, 1L))
    }
}
