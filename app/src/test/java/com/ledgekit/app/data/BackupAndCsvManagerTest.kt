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
}
