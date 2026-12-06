package com.ledgekit.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import java.io.File
import kotlin.math.abs

data class CashewImportSummary(
    val wallets: Int,
    val categories: Int,
    val transactions: Int,
    val budgets: Int,
    val goals: Int,
    val associatedTitles: Int
)

object CashewSqlImporter {

    private fun parseCashewColor(raw: String?, fallback: Long): Long {
        if (raw.isNullOrBlank()) return fallback
        return try {
            val cleaned = raw.trim().removePrefix("0x").removePrefix("0X").removePrefix("#")
            cleaned.toLong(16)
        } catch (_: Exception) {
            fallback
        }
    }

    private fun toEpochMillis(raw: Long): Long {
        return when {
            raw <= 0L -> System.currentTimeMillis()
            raw < 10_000_000_000L -> raw * 1000L
            else -> raw
        }
    }

    suspend fun importFromUri(context: Context, uri: Uri, dao: AppDao): CashewImportSummary {
        val tempFile = File(context.cacheDir, "cashew_import_${System.currentTimeMillis()}.sqlite")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { output -> input.copyTo(output) }
            } ?: throw IllegalArgumentException("Could not open selected file.")

            val db = SQLiteDatabase.openDatabase(tempFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            try {
                dao.clearTransactions()
                dao.clearAssociatedTitles()
                dao.clearBudgets()
                dao.clearGoals()
                dao.clearCategories()
                dao.clearWallets()

                // 1. Import Wallets
                val walletPkToId = mutableMapOf<String, Long>()
                val defaultPalette = listOf(0xFF6366F1L, 0xFF10B981L, 0xFF0EA5E9L, 0xFFF59E0BL, 0xFFEC4899L)
                var wCount = 0
                db.rawQuery("SELECT wallet_pk, name, colour, currency FROM wallets ORDER BY \"order\" ASC", null).use { c ->
                    while (c.moveToNext()) {
                        val pk = c.getString(0) ?: continue
                        val name = c.getString(1) ?: "Wallet"
                        val col = parseCashewColor(c.getString(2), defaultPalette[wCount % defaultPalette.size])
                        val curr = when ((c.getString(3) ?: "inr").lowercase()) {
                            "inr" -> "₹"
                            "usd" -> "$"
                            "eur" -> "€"
                            "gbp" -> "£"
                            else -> "₹"
                        }
                        val newId = dao.insertWallet(WalletEntity(name = name, currencySymbol = curr, initialBalance = 0.0, colorHex = col))
                        walletPkToId[pk] = newId
                        wCount++
                    }
                }
                val fallbackWalletId = walletPkToId.values.firstOrNull()
                    ?: dao.insertWallet(WalletEntity(name = "Expense Tracker", currencySymbol = "₹"))

                // 2. Import Categories (Two-pass: parents first, then subcategories)
                val catPkToId = mutableMapOf<String, Long>()
                data class RawCat(val pk: String, val name: String, val colour: String?, val income: Int, val mainPk: String?)
                val rawCats = mutableListOf<RawCat>()
                db.rawQuery("SELECT category_pk, name, colour, income, main_category_pk FROM categories ORDER BY \"order\" ASC", null).use { c ->
                    while (c.moveToNext()) {
                        rawCats.add(
                            RawCat(
                                pk = c.getString(0) ?: continue,
                                name = c.getString(1) ?: "Category",
                                colour = c.getString(2),
                                income = c.getInt(3),
                                mainPk = c.getString(4)
                            )
                        )
                    }
                }

                for (rc in rawCats.filter { it.mainPk.isNullOrBlank() }) {
                    val col = parseCashewColor(rc.colour, if (rc.income == 1) 0xFF10B981L else 0xFFEF4444L)
                    val newId = dao.insertCategory(
                        CategoryEntity(name = rc.name, parentCategoryId = null, colorHex = col, isIncome = rc.income == 1)
                    )
                    catPkToId[rc.pk] = newId
                }
                for (rc in rawCats.filter { !it.mainPk.isNullOrBlank() }) {
                    val parentId = catPkToId[rc.mainPk]
                    val col = parseCashewColor(rc.colour, if (rc.income == 1) 0xFF10B981L else 0xFF6366F1L)
                    val newId = dao.insertCategory(
                        CategoryEntity(name = rc.name, parentCategoryId = parentId, colorHex = col, isIncome = rc.income == 1)
                    )
                    catPkToId[rc.pk] = newId
                }
                val fallbackCatId = catPkToId.values.firstOrNull()
                    ?: dao.insertCategory(CategoryEntity(name = "Other"))

                // 3. Import Transactions
                val importedTxs = mutableListOf<TransactionEntity>()
                val txQuery = "SELECT transaction_pk, paired_transaction_fk, name, amount, note, category_fk, sub_category_fk, wallet_fk, date_created, income, type, paid FROM transactions ORDER BY date_created DESC"
                db.rawQuery(txQuery, null).use { c ->
                    while (c.moveToNext()) {
                        val name = c.getString(2).orEmpty()
                        val rawAmount = c.getDouble(3)
                        val note = c.getString(4).orEmpty()
                        val catFk = c.getString(5)
                        val subCatFk = c.getString(6)
                        val walletFk = c.getString(7)
                        val dateSec = c.getLong(8)
                        val incomeFlag = c.getInt(9)
                        val cashewType = if (c.isNull(10)) null else c.getInt(10)
                        val paidFlag = c.getInt(11)

                        val mappedWalletId = walletPkToId[walletFk] ?: fallbackWalletId
                        val mappedCatId = (if (!subCatFk.isNullOrBlank()) catPkToId[subCatFk] else null)
                            ?: catPkToId[catFk]
                            ?: fallbackCatId

                        val txType = when {
                            cashewType == 4 -> TxType.BORROWED
                            cashewType == 5 -> TxType.LENT
                            incomeFlag == 1 || rawAmount > 0 -> TxType.INCOME
                            else -> TxType.EXPENSE
                        }

                        importedTxs.add(
                            TransactionEntity(
                                walletId = mappedWalletId,
                                categoryId = mappedCatId,
                                title = name.ifBlank { "Transaction" },
                                note = note,
                                amount = abs(rawAmount),
                                type = txType,
                                dateMillis = toEpochMillis(dateSec),
                                isPaid = paidFlag == 1
                            )
                        )
                    }
                }
                if (importedTxs.isNotEmpty()) {
                    importedTxs.chunked(500).forEach { batch -> dao.insertTransactions(batch) }
                }

                // 4. Import Budgets
                var bCount = 0
                try {
                    db.rawQuery("SELECT name, amount, colour FROM budgets WHERE archived = 0", null).use { c ->
                        while (c.moveToNext()) {
                            val bName = c.getString(0) ?: "Budget"
                            val bAmt = abs(c.getDouble(1))
                            val bCol = parseCashewColor(c.getString(2), 0xFF6366F1L)
                            if (bAmt > 0) {
                                dao.insertBudget(BudgetEntity(name = bName, limitAmount = bAmt, categoryId = null, colorHex = bCol))
                                bCount++
                            }
                        }
                    }
                } catch (_: Exception) {}

                // 5. Import Objectives (Goals & Loans)
                var gCount = 0
                try {
                    db.rawQuery("SELECT name, amount, colour FROM objectives WHERE archived = 0", null).use { c ->
                        while (c.moveToNext()) {
                            val gName = c.getString(0) ?: "Goal"
                            val gAmt = abs(c.getDouble(1))
                            val gCol = parseCashewColor(c.getString(2), 0xFF3B82F6L)
                            if (gAmt > 0) {
                                dao.insertGoal(GoalEntity(name = gName, targetAmount = gAmt, savedAmount = 0.0, colorHex = gCol))
                                gCount++
                            }
                        }
                    }
                } catch (_: Exception) {}

                // 6. Import Associated Titles
                val assocList = mutableListOf<AssociatedTitleEntity>()
                try {
                    db.rawQuery("SELECT title, category_fk, is_exact_match FROM associated_titles WHERE archived = 0", null).use { c ->
                        while (c.moveToNext()) {
                            val t = c.getString(0)?.trim().orEmpty()
                            val catId = catPkToId[c.getString(1)] ?: continue
                            if (t.isNotBlank()) {
                                assocList.add(AssociatedTitleEntity(title = t, categoryId = catId, isExactMatch = c.getInt(2) == 1))
                            }
                        }
                    }
                    if (assocList.isNotEmpty()) dao.insertAssociatedTitles(assocList)
                } catch (_: Exception) {}

                return CashewImportSummary(
                    wallets = wCount,
                    categories = catPkToId.size,
                    transactions = importedTxs.size,
                    budgets = bCount,
                    goals = gCount,
                    associatedTitles = assocList.size
                )
            } finally {
                db.close()
            }
        } finally {
            if (tempFile.exists()) tempFile.delete()
        }
    }
}
