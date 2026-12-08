package com.ledgekit.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.withTransaction
import org.json.JSONArray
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
            val parsed = cleaned.toLong(16)
            if (cleaned.length <= 6) (0xFF000000L or parsed) else parsed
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

    private fun getTableColumns(db: SQLiteDatabase, table: String): Set<String> {
        val cols = mutableSetOf<String>()
        runCatching {
            db.rawQuery("PRAGMA table_info($table)", null).use { c ->
                val nameIdx = c.getColumnIndex("name")
                while (c.moveToNext() && nameIdx >= 0) {
                    cols.add(c.getString(nameIdx).lowercase())
                }
            }
        }
        return cols
    }

    private data class StagedTx(
        val pk: String,
        val pairedPk: String?,
        val name: String,
        val rawAmount: Double,
        val note: String,
        val catFk: String?,
        val subCatFk: String?,
        val walletFk: String?,
        val dateMillis: Long,
        val incomeFlag: Int,
        val cashewType: Int?,
        val paidFlag: Boolean,
        val objectiveFk: String?,
        val objectiveLoanFk: String?
    )

    suspend fun importFromUri(context: Context, db: AppDatabase, uri: Uri): CashewImportSummary {
        val dao = db.dao()
        val tempFile = File(context.cacheDir, "cashew_import_${System.currentTimeMillis()}.sqlite")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { output -> input.copyTo(output) }
            } ?: throw IllegalArgumentException("Could not open selected file.")

            val sqlDb = SQLiteDatabase.openDatabase(tempFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            try {
                // 1. Parse Wallets into memory
                data class RawWallet(val pk: String, val name: String, val col: Long, val curr: String, val idx: Int)
                val defaultPalette = listOf(0xFF6366F1L, 0xFF10B981L, 0xFF0EA5E9L, 0xFFF59E0BL, 0xFFEC4899L)
                val rawWallets = mutableListOf<RawWallet>()
                val wCols = getTableColumns(sqlDb, "wallets")
                if (wCols.isNotEmpty()) {
                    val colSel = if ("colour" in wCols) "colour" else "'#6366F1'"
                    val currSel = if ("currency" in wCols) "currency" else "'inr'"
                    val orderClause = if ("order" in wCols) "ORDER BY \"order\" ASC" else ""
                    sqlDb.rawQuery("SELECT wallet_pk, name, $colSel, $currSel FROM wallets $orderClause", null).use { c ->
                        while (c.moveToNext()) {
                            val pk = c.getString(0)?.takeIf { it.isNotBlank() } ?: continue
                            val name = c.getString(1)?.takeIf { it.isNotBlank() } ?: "Wallet"
                            val col = parseCashewColor(c.getString(2), defaultPalette[rawWallets.size % defaultPalette.size])
                            val curr = when ((c.getString(3) ?: "inr").lowercase()) {
                                "inr" -> "₹"
                                "usd" -> "$"
                                "eur" -> "€"
                                "gbp" -> "£"
                                else -> "₹"
                            }
                            rawWallets.add(RawWallet(pk, name, col, curr, rawWallets.size))
                        }
                    }
                }

                // 2. Parse Categories into memory
                data class RawCat(val pk: String, val name: String, val colour: String?, val income: Int, val mainPk: String?)
                val rawCats = mutableListOf<RawCat>()
                val cCols = getTableColumns(sqlDb, "categories")
                if (cCols.isNotEmpty()) {
                    val colSel = if ("colour" in cCols) "colour" else "NULL"
                    val mainSel = if ("main_category_pk" in cCols) "main_category_pk" else "NULL"
                    val orderClause = if ("order" in cCols) "ORDER BY \"order\" ASC" else ""
                    sqlDb.rawQuery("SELECT category_pk, name, $colSel, income, $mainSel FROM categories $orderClause", null).use { c ->
                        while (c.moveToNext()) {
                            rawCats.add(
                                RawCat(
                                    pk = c.getString(0)?.takeIf { it.isNotBlank() } ?: continue,
                                    name = c.getString(1)?.takeIf { it.isNotBlank() } ?: "Category",
                                    colour = c.getString(2),
                                    income = c.getInt(3),
                                    mainPk = c.getString(4)
                                )
                            )
                        }
                    }
                }

                // 3. Parse Transactions into memory
                val stagedTxs = mutableListOf<StagedTx>()
                val txCols = getTableColumns(sqlDb, "transactions")
                if (txCols.isNotEmpty()) {
                    val pairedExpr = if ("paired_transaction_fk" in txCols) "paired_transaction_fk" else "NULL"
                    val subExpr = if ("sub_category_fk" in txCols) "sub_category_fk" else "NULL"
                    val typeExpr = if ("type" in txCols) "type" else "NULL"
                    val objExpr = if ("objective_fk" in txCols) "objective_fk" else "NULL"
                    val loanObjExpr = if ("objective_loan_fk" in txCols) "objective_loan_fk" else "NULL"
                    val paidExpr = if ("paid" in txCols) "paid" else "1"

                    val query = """
                        SELECT transaction_pk, $pairedExpr, name, amount, note, category_fk, $subExpr,
                               wallet_fk, date_created, income, $typeExpr, $paidExpr, $objExpr, $loanObjExpr
                        FROM transactions
                        ORDER BY date_created DESC
                    """.trimIndent()
                    sqlDb.rawQuery(query, null).use { c ->
                        while (c.moveToNext()) {
                            stagedTxs.add(
                                StagedTx(
                                    pk = c.getString(0).orEmpty(),
                                    pairedPk = c.getString(1)?.takeIf { it.isNotBlank() },
                                    name = c.getString(2).orEmpty(),
                                    rawAmount = c.getDouble(3),
                                    note = c.getString(4).orEmpty(),
                                    catFk = c.getString(5),
                                    subCatFk = c.getString(6),
                                    walletFk = c.getString(7),
                                    dateMillis = toEpochMillis(c.getLong(8)),
                                    incomeFlag = c.getInt(9),
                                    cashewType = if (c.isNull(10)) null else c.getInt(10),
                                    paidFlag = c.getInt(11) == 1,
                                    objectiveFk = c.getString(12)?.takeIf { it.isNotBlank() },
                                    objectiveLoanFk = c.getString(13)?.takeIf { it.isNotBlank() }
                                )
                            )
                        }
                    }
                }

                // 4. Parse Budgets into memory
                data class RawBudget(val name: String, val amount: Double, val colour: String?, val catFksJson: String?, val periodDays: Int, val walletFk: String?)
                val rawBudgets = mutableListOf<RawBudget>()
                val bCols = getTableColumns(sqlDb, "budgets")
                if (bCols.isNotEmpty()) {
                    val colSel = if ("colour" in bCols) "colour" else "NULL"
                    val catFksSel = if ("category_fks" in bCols) "category_fks" else "NULL"
                    val periodSel = if ("period_length" in bCols) "period_length" else "1"
                    val reoccSel = if ("reoccurrence" in bCols) "reoccurrence" else "3"
                    val walletSel = if ("wallet_fk" in bCols) "wallet_fk" else "NULL"
                    val whereClause = if ("archived" in bCols) "WHERE archived = 0" else ""
                    sqlDb.rawQuery("SELECT name, amount, $colSel, $catFksSel, $periodSel, $walletSel, $reoccSel FROM budgets $whereClause", null).use { c ->
                        while (c.moveToNext()) {
                            val bName = c.getString(0)?.takeIf { it.isNotBlank() } ?: "Budget"
                            val bAmt = abs(c.getDouble(1))
                            if (bAmt > 0) {
                                val pLen = c.getInt(4).coerceAtLeast(1)
                                val reocc = if (c.isNull(6)) 3 else c.getInt(6)
                                val periodDays = when (reocc) {
                                    0, 1 -> pLen
                                    2 -> pLen * 7
                                    4 -> pLen * 365
                                    else -> pLen * 30
                                }.coerceIn(1, 3650)
                                rawBudgets.add(RawBudget(bName, bAmt, c.getString(2), c.getString(3), periodDays, c.getString(5)))
                            }
                        }
                    }
                }

                // 5. Parse Objectives (Goals) into memory
                data class RawGoal(val pk: String, val name: String, val amount: Double, val colour: String?)
                val rawGoals = mutableListOf<RawGoal>()
                val gCols = getTableColumns(sqlDb, "objectives")
                if (gCols.isNotEmpty()) {
                    val colSel = if ("colour" in gCols) "colour" else "NULL"
                    val whereClause = if ("archived" in gCols) "WHERE archived = 0" else ""
                    sqlDb.rawQuery("SELECT objective_pk, name, amount, $colSel FROM objectives $whereClause", null).use { c ->
                        while (c.moveToNext()) {
                            val gAmt = abs(c.getDouble(2))
                            if (gAmt > 0) {
                                rawGoals.add(RawGoal(c.getString(0).orEmpty(), c.getString(1)?.takeIf { it.isNotBlank() } ?: "Goal", gAmt, c.getString(3)))
                            }
                        }
                    }
                }

                // 6. Parse Associated Titles into memory
                data class RawAssoc(val title: String, val catFk: String?, val exact: Boolean)
                val rawAssoc = mutableListOf<RawAssoc>()
                val aCols = getTableColumns(sqlDb, "associated_titles")
                if (aCols.isNotEmpty()) {
                    val whereClause = if ("archived" in aCols) "WHERE archived = 0" else ""
                    sqlDb.rawQuery("SELECT title, category_fk, is_exact_match FROM associated_titles $whereClause", null).use { c ->
                        while (c.moveToNext()) {
                            val t = c.getString(0)?.trim().orEmpty()
                            if (t.isNotBlank()) {
                                rawAssoc.add(RawAssoc(t, c.getString(1), c.getInt(2) == 1))
                            }
                        }
                    }
                }

                // Build final entities in memory before touching Room
                val walletPkToId = mutableMapOf<String, Long>()
                val finalWallets = mutableListOf<WalletEntity>()
                var nextWalletId = 1L
                for (rw in rawWallets) {
                    val id = nextWalletId++
                    walletPkToId[rw.pk] = id
                    finalWallets.add(WalletEntity(id = id, name = rw.name, currencySymbol = rw.curr, initialBalance = 0.0, colorHex = rw.col))
                }
                val fallbackWalletId = finalWallets.firstOrNull()?.id ?: run {
                    val id = nextWalletId++
                    finalWallets.add(WalletEntity(id = id, name = "Expense Tracker", currencySymbol = "₹"))
                    id
                }

                val catPkToId = mutableMapOf<String, Long>()
                val finalCats = mutableListOf<CategoryEntity>()
                var nextCatId = 1L
                for (rc in rawCats.filter { it.mainPk.isNullOrBlank() }) {
                    val id = nextCatId++
                    catPkToId[rc.pk] = id
                    finalCats.add(
                        CategoryEntity(
                            id = id,
                            name = rc.name,
                            parentCategoryId = null,
                            colorHex = parseCashewColor(rc.colour, if (rc.income == 1) 0xFF10B981L else 0xFFEF4444L),
                            isIncome = rc.income == 1
                        )
                    )
                }
                for (rc in rawCats.filter { !it.mainPk.isNullOrBlank() }) {
                    val id = nextCatId++
                    catPkToId[rc.pk] = id
                    finalCats.add(
                        CategoryEntity(
                            id = id,
                            name = rc.name,
                            parentCategoryId = catPkToId[rc.mainPk],
                            colorHex = parseCashewColor(rc.colour, if (rc.income == 1) 0xFF10B981L else 0xFF6366F1L),
                            isIncome = rc.income == 1
                        )
                    )
                }
                val fallbackCatId = finalCats.firstOrNull()?.id ?: run {
                    val id = nextCatId++
                    finalCats.add(CategoryEntity(id = id, name = "Other"))
                    id
                }

                // Collapse paired_transaction_fk transfers so they don't inflate both Income and Expense
                val stagedByPk = stagedTxs.associateBy { it.pk }
                val consumedPks = mutableSetOf<String>()
                val finalTxs = mutableListOf<TransactionEntity>()
                val savedByGoalPk = mutableMapOf<String, Double>()

                for (st in stagedTxs) {
                    if (st.pk.isNotBlank() && st.pk in consumedPks) continue

                    val objKey = st.objectiveFk ?: st.objectiveLoanFk
                    if (objKey != null && st.paidFlag) {
                        savedByGoalPk[objKey] = (savedByGoalPk[objKey] ?: 0.0) + abs(st.rawAmount)
                    }

                    val partner = st.pairedPk?.let { stagedByPk[it] }
                    val mappedWalletId = walletPkToId[st.walletFk] ?: fallbackWalletId
                    val mappedCatId = (if (!st.subCatFk.isNullOrBlank()) catPkToId[st.subCatFk] else null)
                        ?: catPkToId[st.catFk]
                        ?: fallbackCatId

                    if (partner != null && partner.walletFk != st.walletFk) {
                        val outRow = if (st.rawAmount < 0 || st.incomeFlag == 0) st else partner
                        val inRow = if (outRow === st) partner else st
                        if (inRow.pk.isNotBlank()) consumedPks.add(inRow.pk)
                        if (st.pk.isNotBlank()) consumedPks.add(st.pk)

                        finalTxs.add(
                            TransactionEntity(
                                walletId = walletPkToId[outRow.walletFk] ?: fallbackWalletId,
                                toWalletId = walletPkToId[inRow.walletFk] ?: fallbackWalletId,
                                categoryId = mappedCatId,
                                title = outRow.name.ifBlank { "Wallet Transfer" },
                                note = outRow.note.ifBlank { inRow.note },
                                amount = abs(outRow.rawAmount),
                                type = TxType.TRANSFER,
                                dateMillis = outRow.dateMillis,
                                isPaid = outRow.paidFlag
                            )
                        )
                        continue
                    }

                    if (st.pk.isNotBlank()) consumedPks.add(st.pk)

                    // Cashew TransactionSpecialType: 3=credit (lent), 4=debt (borrowed).
                    val txType = when (st.cashewType) {
                        3 -> TxType.LENT
                        4 -> TxType.BORROWED
                        else -> if (st.incomeFlag == 1 || st.rawAmount > 0) TxType.INCOME else TxType.EXPENSE
                    }

                    finalTxs.add(
                        TransactionEntity(
                            walletId = mappedWalletId,
                            categoryId = mappedCatId,
                            title = st.name.ifBlank { "Transaction" },
                            note = st.note,
                            amount = abs(st.rawAmount),
                            type = txType,
                            dateMillis = st.dateMillis,
                            isPaid = st.paidFlag
                        )
                    )
                }

                val finalBudgets = rawBudgets.map { rb ->
                    var mappedCat: Long? = null
                    if (!rb.catFksJson.isNullOrBlank()) {
                        runCatching {
                            val arr = JSONArray(rb.catFksJson)
                            for (k in 0 until arr.length()) {
                                val fk = arr.optString(k)
                                if (catPkToId.containsKey(fk)) {
                                    mappedCat = catPkToId[fk]
                                    break
                                }
                            }
                        }
                    }
                    BudgetEntity(
                        name = rb.name,
                        limitAmount = rb.amount,
                        categoryId = mappedCat,
                        colorHex = parseCashewColor(rb.colour, 0xFF6366F1L),
                        periodDays = rb.periodDays,
                        walletId = rb.walletFk?.let { walletPkToId[it] }
                    )
                }

                val finalGoals = rawGoals.map { rg ->
                    GoalEntity(
                        name = rg.name,
                        targetAmount = rg.amount,
                        savedAmount = savedByGoalPk[rg.pk] ?: 0.0,
                        colorHex = parseCashewColor(rg.colour, 0xFF3B82F6L)
                    )
                }

                val finalAssoc = rawAssoc.mapNotNull { ra ->
                    val cid = catPkToId[ra.catFk] ?: return@mapNotNull null
                    AssociatedTitleEntity(title = ra.title, categoryId = cid, isExactMatch = ra.exact)
                }

                db.withTransaction {
                    dao.clearAssociatedTitles()
                    dao.clearTransactions()
                    dao.clearBudgets()
                    dao.clearGoals()
                    dao.clearCategories()
                    dao.clearWallets()

                    finalWallets.forEach { dao.insertWallet(it) }
                    finalCats.forEach { dao.insertCategory(it) }
                    if (finalTxs.isNotEmpty()) {
                        finalTxs.chunked(500).forEach { batch -> dao.insertTransactions(batch) }
                    }
                    finalBudgets.forEach { dao.insertBudget(it) }
                    finalGoals.forEach { dao.insertGoal(it) }
                    if (finalAssoc.isNotEmpty()) dao.insertAssociatedTitles(finalAssoc)
                }

                return CashewImportSummary(
                    wallets = finalWallets.size,
                    categories = finalCats.size,
                    transactions = finalTxs.size,
                    budgets = finalBudgets.size,
                    goals = finalGoals.size,
                    associatedTitles = finalAssoc.size
                )
            } finally {
                sqlDb.close()
            }
        } finally {
            if (tempFile.exists()) tempFile.delete()
        }
    }
}
