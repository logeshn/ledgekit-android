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
    val associatedTitles: Int,
    val partialCategoryBudgets: Int = 0
)

object CashewSqlImporter {

    internal fun isLedgeKitOpeningBalance(name: String, note: String): Boolean {
        return name.trim().equals("Opening Balance", ignoreCase = true) &&
            note.trim().equals("LedgeKit Opening Balance", ignoreCase = true)
    }

    internal fun computeSignedOpeningBalance(rawAmount: Double, incomeFlag: Int): Double {
        return if (rawAmount < 0 || incomeFlag == 0) {
            -Money.sanitize(abs(rawAmount))
        } else {
            Money.sanitize(abs(rawAmount))
        }
    }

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
        val objectiveLoanFk: String?,
        val budgetFksExclude: String? = null
    )

    /**
     * Resolves a Cashew category's `emoji_icon_name` and `icon_name` into LedgeKit's
     * [CategoryEntity.iconKey], prioritizing explicit emojis via [CategoryEmojiHelper.CUSTOM_EMOJI_PREFIX]
     * while preserving custom Cashew icon filenames (e.g. `loan.png`) for lossless round-trip export.
     */
    internal fun resolveImportedCategoryIconKey(
        emojiIconName: String?,
        iconName: String?
    ): String {
        val encodedEmoji = emojiIconName
            ?.takeIf { it.isNotBlank() }
            ?.let { CategoryEmojiHelper.encodeCustomEmoji(it) }
        if (encodedEmoji != null) return encodedEmoji
        val cleanIcon = iconName?.trim()?.takeIf { it.isNotBlank() }
        return cleanIcon ?: "category"
    }

    /**
     * Converts a Cashew tag name (e.g. "Karur Online Order") into a portable LedgeKit `#tag`
     * token (e.g. "karur_online_order").
     */
    internal fun cashewTagToPortableTag(rawName: String): String {
        val underscored = rawName.trim().replace(Regex("\\s+"), "_")
        return TransactionTagEngine.normalizeTag(underscored)
    }

    suspend fun importFromUri(context: Context, db: AppDatabase, uri: Uri): CashewImportSummary {
        val dao = db.dao()
        val maxImportBytes = 100L * 1024L * 1024L
        val sqliteMagic = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        val tempFile = File(context.cacheDir, "cashew_import_${System.currentTimeMillis()}.sqlite")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var totalBytes = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > maxImportBytes) {
                            throw IllegalArgumentException("Selected Cashew database exceeds the 100 MB safety limit.")
                        }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: throw IllegalArgumentException("Could not open selected file.")

            if (tempFile.length() < sqliteMagic.size) {
                throw IllegalArgumentException("Selected file is not a valid SQLite database.")
            }
            val header = ByteArray(sqliteMagic.size)
            tempFile.inputStream().use { it.read(header) }
            if (!header.contentEquals(sqliteMagic)) {
                throw IllegalArgumentException("Selected file is not a valid SQLite database (invalid SQLite header).")
            }

            val sqlDb = SQLiteDatabase.openDatabase(tempFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            try {
                // 1. Parse Wallets into memory
                data class RawWallet(val pk: String, val name: String, val col: Long, val curr: String, val initialBalance: Double, val idx: Int)
                val defaultPalette = listOf(0xFF6366F1L, 0xFF10B981L, 0xFF0EA5E9L, 0xFFF59E0BL, 0xFFEC4899L)
                val rawWallets = mutableListOf<RawWallet>()
                val wCols = getTableColumns(sqlDb, "wallets")
                if (wCols.isNotEmpty()) {
                    val colSel = if ("colour" in wCols) "colour" else "'#6366F1'"
                    val currSel = if ("currency" in wCols) "currency" else "'inr'"
                    val initBalSel = if ("initial_balance" in wCols) "initial_balance" else "0.0"
                    val orderClause = if ("order" in wCols) "ORDER BY \"order\" ASC" else ""
                    sqlDb.rawQuery("SELECT wallet_pk, name, $colSel, $currSel, $initBalSel FROM wallets $orderClause", null).use { c ->
                        while (c.moveToNext()) {
                            val pk = c.getString(0)?.takeIf { it.isNotBlank() } ?: continue
                            val name = c.getString(1)?.takeIf { it.isNotBlank() } ?: "Wallet"
                            val col = parseCashewColor(c.getString(2), defaultPalette[rawWallets.size % defaultPalette.size])
                            val rawCurr = (c.getString(3) ?: "inr").trim().lowercase()
                            val curr = when (rawCurr) {
                                "", "inr" -> "₹"
                                "usd" -> "$"
                                "eur" -> "€"
                                "gbp" -> "£"
                                "jpy" -> "¥"
                                "cny" -> "CN¥"
                                "cad" -> "CA$"
                                "aud" -> "A$"
                                "sgd" -> "S$"
                                "krw" -> "₩"
                                "brl" -> "R$"
                                "mxn" -> "MX$"
                                "rub" -> "₽"
                                "myr" -> "RM"
                                "thb" -> "฿"
                                "php" -> "₱"
                                "idr" -> "Rp"
                                else -> rawCurr.uppercase()
                            }
                            val initBal = if (c.isNull(4)) 0.0 else Money.sanitize(c.getDouble(4))
                            rawWallets.add(RawWallet(pk, name, col, curr, initBal, rawWallets.size))
                        }
                    }
                }

                // 2. Parse Categories into memory (preserving emoji_icon_name & icon_name)
                data class RawCat(
                    val pk: String,
                    val name: String,
                    val colour: String?,
                    val income: Int,
                    val mainPk: String?,
                    val iconName: String?,
                    val emojiIconName: String?
                )
                val rawCats = mutableListOf<RawCat>()
                val cCols = getTableColumns(sqlDb, "categories")
                if (cCols.isNotEmpty()) {
                    val colSel = if ("colour" in cCols) "colour" else "NULL"
                    val mainSel = if ("main_category_pk" in cCols) "main_category_pk" else "NULL"
                    val iconSel = if ("icon_name" in cCols) "icon_name" else "NULL"
                    val emojiSel = if ("emoji_icon_name" in cCols) "emoji_icon_name" else "NULL"
                    val orderClause = if ("order" in cCols) "ORDER BY \"order\" ASC" else ""
                    val catSql = "SELECT category_pk, name, $colSel, income, $mainSel, $iconSel, $emojiSel FROM categories $orderClause"
                    sqlDb.rawQuery(catSql, null).use { c ->
                        while (c.moveToNext()) {
                            rawCats.add(
                                RawCat(
                                    pk = c.getString(0)?.takeIf { it.isNotBlank() } ?: continue,
                                    name = c.getString(1)?.takeIf { it.isNotBlank() } ?: "Category",
                                    colour = c.getString(2),
                                    income = c.getInt(3),
                                    mainPk = c.getString(4),
                                    iconName = c.getString(5)?.takeIf { it.isNotBlank() },
                                    emojiIconName = c.getString(6)?.takeIf { it.isNotBlank() }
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
                    val budgetExcludeExpr = if ("budget_fks_exclude" in txCols) "budget_fks_exclude" else "NULL"

                    val query = """
                        SELECT transaction_pk, $pairedExpr, name, amount, note, category_fk, $subExpr,
                               wallet_fk, date_created, income, $typeExpr, $paidExpr, $objExpr, $loanObjExpr, $budgetExcludeExpr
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
                                    objectiveLoanFk = c.getString(13)?.takeIf { it.isNotBlank() },
                                    budgetFksExclude = c.getString(14)?.takeIf { it.isNotBlank() }
                                )
                            )
                        }
                    }
                }

                // 4. Parse Budgets into memory
                data class RawBudget(
                    val name: String,
                    val amount: Double,
                    val colour: String?,
                    val catFksJson: String?,
                    val periodDays: Int,
                    val walletFk: String?,
                    val walletFksJson: String?,
                    val hasWalletFksColumn: Boolean
                )
                val rawBudgets = mutableListOf<RawBudget>()
                val bCols = getTableColumns(sqlDb, "budgets")
                if (bCols.isNotEmpty()) {
                    val colSel = if ("colour" in bCols) "colour" else "NULL"
                    val catFksSel = if ("category_fks" in bCols) "category_fks" else "NULL"
                    val periodSel = if ("period_length" in bCols) "period_length" else "1"
                    val reoccSel = if ("reoccurrence" in bCols) "reoccurrence" else "3"
                    val walletSel = if ("wallet_fk" in bCols) "wallet_fk" else "NULL"
                    val hasWalletFksCol = "wallet_fks" in bCols
                    val walletFksSel = if (hasWalletFksCol) "wallet_fks" else "NULL"
                    val whereClause = if ("archived" in bCols) "WHERE archived = 0" else ""
                    sqlDb.rawQuery("SELECT name, amount, $colSel, $catFksSel, $periodSel, $walletSel, $reoccSel, $walletFksSel FROM budgets $whereClause", null).use { c ->
                        while (c.moveToNext()) {
                            val bName = c.getString(0)?.takeIf { it.isNotBlank() } ?: "Budget"
                            val bAmt = Money.sanitize(abs(c.getDouble(1)))
                            if (Money.isValidAmount(bAmt)) {
                                val pLen = c.getInt(4).coerceAtLeast(1)
                                val reocc = if (c.isNull(6)) 3 else c.getInt(6)
                                val periodDays = when (reocc) {
                                    0, 1 -> pLen
                                    2 -> pLen * 7
                                    4 -> pLen * 365
                                    else -> pLen * 30
                                }.coerceIn(1, 3650)
                                rawBudgets.add(
                                    RawBudget(
                                        name = bName,
                                        amount = bAmt,
                                        colour = c.getString(2),
                                        catFksJson = c.getString(3),
                                        periodDays = periodDays,
                                        walletFk = c.getString(5),
                                        walletFksJson = c.getString(7),
                                        hasWalletFksColumn = hasWalletFksCol
                                    )
                                )
                            }
                        }
                    }
                }

                // 5. Parse Objectives (Goals + type=1 People Loans) into memory
                data class RawGoal(val pk: String, val name: String, val amount: Double, val colour: String?)
                val rawGoals = mutableListOf<RawGoal>()
                val loanObjectiveNamesByPk = mutableMapOf<String, String>()
                val gCols = getTableColumns(sqlDb, "objectives")
                if (gCols.isNotEmpty()) {
                    val colSel = if ("colour" in gCols) "colour" else "NULL"
                    val typeSel = if ("type" in gCols) "type" else "0"
                    val whereClause = if ("archived" in gCols) "WHERE archived = 0" else ""
                    sqlDb.rawQuery("SELECT objective_pk, name, amount, $colSel, $typeSel FROM objectives $whereClause", null).use { c ->
                        while (c.moveToNext()) {
                            val objPk = c.getString(0).orEmpty()
                            val objName = c.getString(1)?.trim().orEmpty()
                            val objType = if (c.isNull(4)) 0 else c.getInt(4)
                            if (objType == 1) {
                                if (objPk.isNotBlank() && objName.isNotBlank()) {
                                    loanObjectiveNamesByPk[objPk] = objName
                                }
                                continue
                            }
                            val gAmt = Money.sanitize(abs(c.getDouble(2)))
                            if (Money.isValidAmount(gAmt)) {
                                rawGoals.add(RawGoal(objPk, objName.ifBlank { "Goal" }, gAmt, c.getString(3)))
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

                // 7. Parse Tags & Transaction-Tag Links into memory (mapped to portable #tags in note)
                val tagPkToToken = mutableMapOf<String, String>()
                val tagCols = getTableColumns(sqlDb, "tags")
                if ("tag_pk" in tagCols && "name" in tagCols) {
                    val whereClause = if ("archived" in tagCols) "WHERE archived = 0" else ""
                    sqlDb.rawQuery("SELECT tag_pk, name FROM tags $whereClause", null).use { c ->
                        while (c.moveToNext()) {
                            val pk = c.getString(0)?.takeIf { it.isNotBlank() } ?: continue
                            val token = cashewTagToPortableTag(c.getString(1).orEmpty())
                            if (token.isNotBlank()) tagPkToToken[pk] = token
                        }
                    }
                }
                val tagsByTxPk = mutableMapOf<String, MutableList<String>>()
                val linkCols = getTableColumns(sqlDb, "transaction_to_tag_links")
                if ("transaction_pk" in linkCols && "tag_pk" in linkCols && tagPkToToken.isNotEmpty()) {
                    sqlDb.rawQuery("SELECT transaction_pk, tag_pk FROM transaction_to_tag_links", null).use { c ->
                        while (c.moveToNext()) {
                            val txPk = c.getString(0)?.takeIf { it.isNotBlank() } ?: continue
                            val tagPk = c.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                            val token = tagPkToToken[tagPk] ?: continue
                            tagsByTxPk.getOrPut(txPk) { mutableListOf() }.add(token)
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
                    finalWallets.add(WalletEntity(id = id, name = rw.name, currencySymbol = rw.curr, initialBalance = rw.initialBalance, colorHex = rw.col))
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
                            iconKey = resolveImportedCategoryIconKey(rc.emojiIconName, rc.iconName),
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
                            iconKey = resolveImportedCategoryIconKey(rc.emojiIconName, rc.iconName),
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
                val openingBalanceCatIds = mutableSetOf<Long>()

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

                        val transferAmt = Money.sanitize(abs(outRow.rawAmount))
                        if (Money.isValidAmount(transferAmt)) {
                            finalTxs.add(
                                TransactionEntity(
                                    walletId = walletPkToId[outRow.walletFk] ?: fallbackWalletId,
                                    toWalletId = walletPkToId[inRow.walletFk] ?: fallbackWalletId,
                                    categoryId = mappedCatId,
                                    title = Money.sanitizeText(outRow.name.ifBlank { "Wallet Transfer" }),
                                    note = (tagsByTxPk[outRow.pk].orEmpty() + tagsByTxPk[inRow.pk].orEmpty())
                                        .distinct()
                                        .fold(Money.sanitizeText(outRow.note.ifBlank { inRow.note })) { acc, tag ->
                                            TransactionTagEngine.appendTag(acc, tag)
                                        },
                                    amount = transferAmt,
                                    type = TxType.TRANSFER,
                                    dateMillis = outRow.dateMillis,
                                    isPaid = outRow.paidFlag
                                )
                            )
                        }
                        continue
                    }

                    if (st.pk.isNotBlank()) consumedPks.add(st.pk)

                    // Fold LedgeKit-exported Opening Balance transaction back into wallet.initialBalance
                    if (isLedgeKitOpeningBalance(st.name, st.note)) {
                        openingBalanceCatIds.add(mappedCatId)
                        val signedOpening = computeSignedOpeningBalance(st.rawAmount, st.incomeFlag)
                        val wIdx = finalWallets.indexOfFirst { it.id == mappedWalletId }
                        if (wIdx >= 0) {
                            val cur = finalWallets[wIdx]
                            val updatedBal = Money.sanitize(cur.initialBalance + signedOpening)
                            finalWallets[wIdx] = cur.copy(initialBalance = updatedBal, initialBalancePaise = Money.toPaise(updatedBal))
                        }
                        continue
                    }

                    val sanitizedAmt = Money.sanitize(abs(st.rawAmount))
                    if (!Money.isValidAmount(sanitizedAmt)) continue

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
                            title = Money.sanitizeText(st.name.ifBlank { "Transaction" }),
                            note = run {
                                var enriched = tagsByTxPk[st.pk].orEmpty()
                                    .distinct()
                                    .fold(Money.sanitizeText(st.note)) { acc, tag ->
                                        TransactionTagEngine.appendTag(acc, tag)
                                    }
                                val loanName = st.objectiveLoanFk?.let { loanObjectiveNamesByPk[it] }
                                if (!loanName.isNullOrBlank()) {
                                    enriched = LoanDebtEngine.appendLoanMarker(enriched, loanName)
                                }
                                val excl = st.budgetFksExclude?.trim().orEmpty()
                                if (excl.isNotEmpty() && excl != "[]" && !excl.equals("null", ignoreCase = true)) {
                                    enriched = BudgetEnhancementsStore.setBudgetExcluded(enriched, excluded = true)
                                }
                                enriched
                            },
                            amount = sanitizedAmt,
                            type = txType,
                            dateMillis = st.dateMillis,
                            isPaid = st.paidFlag
                        )
                    )
                }

                val usedCatIds = finalTxs.map { it.categoryId }.toSet()
                if (finalCats.size > 1 && openingBalanceCatIds.isNotEmpty()) {
                    val toRemoveIds = finalCats
                        .filter { c ->
                            c.id in openingBalanceCatIds &&
                                c.name.equals("Opening Balance", ignoreCase = true) &&
                                c.id !in usedCatIds
                        }
                        .map { it.id }
                        .toSet()
                    if (toRemoveIds.isNotEmpty() && finalCats.size - toRemoveIds.size >= 1) {
                        finalCats.removeAll { it.id in toRemoveIds }
                        catPkToId.entries.removeAll { it.value in toRemoveIds }
                    }
                }
                val catById = finalCats.associateBy { it.id }
                var partialCategoryBudgetCount = 0
                val finalBudgets = rawBudgets.map { rb ->
                    val mappedCats = mutableListOf<Long>()
                    if (!rb.catFksJson.isNullOrBlank()) {
                        runCatching {
                            val arr = JSONArray(rb.catFksJson)
                            for (k in 0 until arr.length()) {
                                val fk = arr.optString(k)
                                catPkToId[fk]?.let { mappedCats.add(it) }
                            }
                        }
                    }
                    val mappedCat: Long? = when {
                        mappedCats.isEmpty() -> null
                        mappedCats.size == 1 -> mappedCats.first()
                        else -> {
                            // Only widen to a common parent if every child of that parent is included;
                            // otherwise import as unscoped (all categories) and warn in the summary.
                            val parents = mappedCats.map { cid -> catById[cid]?.parentCategoryId ?: cid }.distinct()
                            val singleParent = parents.singleOrNull()
                            val allChildrenOfParent = if (singleParent != null) {
                                finalCats.filter { it.parentCategoryId == singleParent }.map { it.id }.toSet()
                            } else emptySet()
                            if (singleParent != null && allChildrenOfParent.isNotEmpty() && mappedCats.toSet().containsAll(allChildrenOfParent)) {
                                singleParent
                            } else {
                                partialCategoryBudgetCount++
                                null
                            }
                        }
                    }
                    val mappedWalletId: Long? = if (rb.hasWalletFksColumn) {
                        if (rb.walletFksJson.isNullOrBlank()) {
                            null
                        } else {
                            var found: Long? = null
                            runCatching {
                                val arr = JSONArray(rb.walletFksJson)
                                if (arr.length() == 1) {
                                    found = walletPkToId[arr.optString(0)]
                                }
                            }
                            found
                        }
                    } else {
                        rb.walletFk?.let { walletPkToId[it] }
                    }
                    BudgetEntity(
                        name = rb.name,
                        limitAmount = rb.amount,
                        categoryId = mappedCat,
                        colorHex = parseCashewColor(rb.colour, 0xFF6366F1L),
                        periodDays = rb.periodDays,
                        walletId = mappedWalletId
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

                    finalWallets.forEach { dao.insertWallet(LedgerInvariants.syncWalletFromMajor(it)) }
                    finalCats.forEach { dao.insertCategory(it) }
                    if (finalTxs.isNotEmpty()) {
                        finalTxs.map { LedgerInvariants.syncTransactionFromMajor(it) }
                            .chunked(500)
                            .forEach { batch -> dao.insertTransactions(batch) }
                    }
                    finalBudgets.forEach { dao.insertBudget(LedgerInvariants.syncBudgetFromMajor(it)) }
                    finalGoals.forEach { dao.insertGoal(LedgerInvariants.syncGoalFromMajor(it)) }
                    if (finalAssoc.isNotEmpty()) dao.insertAssociatedTitles(finalAssoc)
                }

                return CashewImportSummary(
                    wallets = finalWallets.size,
                    categories = finalCats.size,
                    transactions = finalTxs.size,
                    budgets = finalBudgets.size,
                    goals = finalGoals.size,
                    associatedTitles = finalAssoc.size,
                    partialCategoryBudgets = partialCategoryBudgetCount
                )
            } finally {
                sqlDb.close()
            }
        } finally {
            if (tempFile.exists()) tempFile.delete()
        }
    }
}
