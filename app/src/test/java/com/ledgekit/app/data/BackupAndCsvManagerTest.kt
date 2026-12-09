package com.ledgekit.app.data

import org.junit.Assert.*
import org.junit.Test

class BackupAndCsvManagerTest {

    @Test
    fun exportTransactionsCsv_neutralizesFormulaInjection() {
        val wallets = mapOf(1L to WalletEntity(id = 1L, name = "Personal"))
        val cats = mapOf(1L to CategoryEntity(id = 1L, name = "Food"))
        val tx = TransactionEntity(
            id = 1L,
            walletId = 1L,
            categoryId = 1L,
            title = "=CMD|' /C calc'!A0",
            note = "+12345",
            amount = 150.0,
            type = TxType.EXPENSE,
            dateMillis = 1730000000000L
        )
        val csv = BackupAndCsvManager.exportTransactionsCsv(listOf(tx), wallets, cats)
        assertTrue(csv.contains("'=CMD|' /C calc'!A0"))
        assertTrue(csv.contains("'+12345"))
    }

    @Test
    fun parseStrictDateOrNull_parsesCommonFormatsAndRejectsGarbage() {
        assertNotNull(BackupAndCsvManager.parseStrictDateOrNull("2026-10-28 20:15:00"))
        assertNotNull(BackupAndCsvManager.parseStrictDateOrNull("2026-10-28"))
        assertNotNull(BackupAndCsvManager.parseStrictDateOrNull("28/10/2026"))
        assertNull(BackupAndCsvManager.parseStrictDateOrNull("not-a-date"))
        assertNull(BackupAndCsvManager.parseStrictDateOrNull(""))
    }

    @Test
    fun parseCsvRecords_handlesQuotedCommasAndEscapedQuotes() {
        val csv = "Date,Title,Note\n2026-10-28,\"Lunch, Chennai\",\"Said \"\"hi\"\"\""
        val rows = BackupAndCsvManager.parseCsvRecords(csv)
        assertEquals(2, rows.size)
        assertEquals("Lunch, Chennai", rows[1][1])
        assertEquals("Said \"hi\"", rows[1][2])
    }

    @Test
    fun exportAndReimportCsv_preservesLargeAmountsAndDeduplicatesAcrossMillis() {
        val wallet = WalletEntity(id = 1L, name = "Personal")
        val cat = CategoryEntity(id = 1L, name = "Food")
        val tx = TransactionEntity(
            id = 1L,
            walletId = 1L,
            categoryId = 1L,
            title = "+Large Deposit",
            note = "=SUM(A1)",
            amount = 15_000_000.0,
            type = TxType.INCOME,
            dateMillis = 1730000000456L
        )
        val csv = BackupAndCsvManager.exportTransactionsCsv(listOf(tx), mapOf(1L to wallet), mapOf(1L to cat))
        assertTrue(csv.contains("15000000.00"))
        assertFalse(csv.contains("E7"))

        // Re-importing into a fresh ledger restores original unescaped title/note and exact amount
        val imported = BackupAndCsvManager.parseCsvToTransactions(csv, 1L, listOf(cat), listOf(wallet), emptyList())
        assertEquals(1, imported.size)
        assertEquals(15_000_000.0, imported[0].amount, 0.001)
        assertEquals("+Large Deposit", imported[0].title)
        assertEquals("=SUM(A1)", imported[0].note)

        // Re-importing against existing transactions with non-zero ms deduplicates cleanly
        val reimported = BackupAndCsvManager.parseCsvToTransactions(csv, 1L, listOf(cat), listOf(wallet), listOf(tx))
        assertEquals(0, reimported.size)
    }

    @Test
    fun resolveRestoreCategories_allowsLegacyBackupWithoutCategoriesKeyAndRejectsEmptyKey() {
        val wallets = listOf(WalletEntity(id = 1L, name = "Personal"))
        val existingCats = listOf(CategoryEntity(id = 1L, name = "Food"))

        // Legacy v1/v2 backup with no "categories" key preserves existing categories
        val preserved = BackupAndCsvManager.resolveRestoreCategories(
            hasCategoriesKey = false,
            parsedWallets = wallets,
            parsedCats = emptyList(),
            existingCats = existingCats
        )
        assertEquals(existingCats, preserved)

        // Modern backup with an explicit empty "categories": [] key throws
        var threw = false
        try {
            BackupAndCsvManager.resolveRestoreCategories(
                hasCategoriesKey = true,
                parsedWallets = wallets,
                parsedCats = emptyList(),
                existingCats = existingCats
            )
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun cashewOpeningBalanceHelpers_identifyAndPreserveSign() {
        assertTrue(CashewSqlImporter.isLedgeKitOpeningBalance("Opening Balance", "LedgeKit Opening Balance"))
        assertFalse(CashewSqlImporter.isLedgeKitOpeningBalance("Opening Balance", "User manual note"))
        assertEquals(5000.0, CashewSqlImporter.computeSignedOpeningBalance(5000.0, 1), 0.001)
        assertEquals(-1250.5, CashewSqlImporter.computeSignedOpeningBalance(-1250.5, 0), 0.001)
        assertEquals(-1250.5, CashewSqlImporter.computeSignedOpeningBalance(1250.5, 0), 0.001)
    }
}
