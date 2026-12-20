package com.ledgekit.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.util.UUID

object CashewSqlExporter {

    /**
     * Splits a LedgeKit [CategoryEntity.iconKey] back into Cashew's `(icon_name, emoji_icon_name)`
     * pair so both custom emojis and Cashew icon filenames round-trip cleanly.
     */
    internal fun splitCategoryIconForCashew(iconKey: String?): Pair<String?, String?> {
        val customEmoji = CategoryEmojiHelper.extractCustomEmoji(iconKey)
        if (customEmoji != null) return null to customEmoji
        val clean = iconKey?.trim()?.takeIf { it.isNotBlank() } ?: "category"
        return clean to null
    }

    internal fun portableTagToDisplayName(tag: String): String =
        tag.split('_', '-')
            .filter { it.isNotBlank() }
            .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }
            .ifBlank { tag }

    private fun hexToCashewColour(colorHex: Long): String {
        val rgb = colorHex and 0xFFFFFFL
        return "0xFF" + rgb.toString(16).uppercase().padStart(6, '0')
    }

    /**
     * Builds a Cashew-compatible SQLite 3 file in cacheDir and returns its bytes.
     * Compatible with Cashew's wallets, categories, transactions, budgets, and objectives tables.
     */
    suspend fun buildCashewSqliteBytes(context: Context, dao: AppDao): ByteArray {
        val outFile = File(context.cacheDir, "ledgekit_cashew_export_${System.currentTimeMillis()}.db")
        try {
            if (outFile.exists()) outFile.delete()
            val db = SQLiteDatabase.openOrCreateDatabase(outFile.absolutePath, null)
            try {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS "wallets" (
                        "wallet_pk" TEXT NOT NULL PRIMARY KEY,
                        "name" TEXT NOT NULL,
                        "colour" TEXT,
                        "icon_name" TEXT,
                        "emoji_icon_name" TEXT,
                        "date_created" INTEGER NOT NULL,
                        "date_time_modified" INTEGER,
                        "order" INTEGER NOT NULL DEFAULT 0,
                        "currency" TEXT,
                        "currency_format" TEXT,
                        "decimals" INTEGER NOT NULL DEFAULT 2,
                        "home_page_widget_display" TEXT,
                        "archived" INTEGER NOT NULL DEFAULT 0
                    )
                """.trimIndent())

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS "categories" (
                        "category_pk" TEXT NOT NULL PRIMARY KEY,
                        "name" TEXT NOT NULL,
                        "colour" TEXT,
                        "icon_name" TEXT,
                        "emoji_icon_name" TEXT,
                        "date_created" INTEGER NOT NULL,
                        "date_time_modified" INTEGER,
                        "order" INTEGER NOT NULL DEFAULT 0,
                        "income" INTEGER NOT NULL DEFAULT 0,
                        "method_added" INTEGER,
                        "main_category_pk" TEXT,
                        "archived" INTEGER NOT NULL DEFAULT 0
                    )
                """.trimIndent())

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS "transactions" (
                        "transaction_pk" TEXT NOT NULL PRIMARY KEY,
                        "paired_transaction_fk" TEXT,
                        "name" TEXT NOT NULL,
                        "amount" REAL NOT NULL,
                        "note" TEXT NOT NULL DEFAULT '',
                        "category_fk" TEXT NOT NULL,
                        "sub_category_fk" TEXT,
                        "wallet_fk" TEXT NOT NULL DEFAULT '0',
                        "date_created" INTEGER NOT NULL,
                        "date_time_modified" INTEGER,
                        "original_date_due" INTEGER,
                        "income" INTEGER NOT NULL DEFAULT 0,
                        "period_length" INTEGER,
                        "reoccurrence" INTEGER,
                        "end_date" INTEGER,
                        "upcoming_transaction_notification" INTEGER DEFAULT 1,
                        "type" INTEGER,
                        "paid" INTEGER NOT NULL DEFAULT 1,
                        "created_another_future_transaction" INTEGER DEFAULT 0,
                        "skip_paid" INTEGER DEFAULT 0,
                        "method_added" INTEGER,
                        "objective_fk" TEXT,
                        "objective_loan_fk" TEXT,
                        "budget_fks_exclude" TEXT,
                        "shared_key" TEXT,
                        "shared_old_key" TEXT,
                        "shared_status" INTEGER,
                        "shared_date_updated" INTEGER,
                        "shared_reference_budget_pk" TEXT,
                        "transaction_owner_email" TEXT,
                        "transaction_original_owner_email" TEXT
                    )
                """.trimIndent())

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS "budgets" (
                        "budget_pk" TEXT NOT NULL PRIMARY KEY,
                        "name" TEXT NOT NULL,
                        "amount" REAL NOT NULL,
                        "colour" TEXT,
                        "start_date" INTEGER NOT NULL,
                        "end_date" INTEGER NOT NULL,
                        "wallet_fks" TEXT,
                        "category_fks" TEXT,
                        "category_fks_exclude" TEXT,
                        "income" INTEGER NOT NULL DEFAULT 0,
                        "archived" INTEGER NOT NULL DEFAULT 0,
                        "added_transactions_only" INTEGER NOT NULL DEFAULT 0,
                        "period_length" INTEGER NOT NULL DEFAULT 1,
                        "reoccurrence" INTEGER,
                        "date_created" INTEGER NOT NULL,
                        "date_time_modified" INTEGER,
                        "pinned" INTEGER NOT NULL DEFAULT 0,
                        "order" INTEGER NOT NULL DEFAULT 0,
                        "wallet_fk" TEXT NOT NULL DEFAULT '0',
                        "is_absolute_spending_limit" INTEGER NOT NULL DEFAULT 0,
                        "budget_transaction_filters" TEXT,
                        "member_transaction_filters" TEXT,
                        "shared_key" TEXT,
                        "shared_owner_member" TEXT,
                        "shared_members" TEXT,
                        "shared_all_members_ever" TEXT,
                        "shared_date_updated" INTEGER
                    )
                """.trimIndent())

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS "associated_titles" (
                        "associated_title_pk" TEXT NOT NULL PRIMARY KEY,
                        "category_fk" TEXT NOT NULL,
                        "title" TEXT NOT NULL,
                        "date_created" INTEGER NOT NULL,
                        "date_time_modified" INTEGER,
                        "order" INTEGER NOT NULL DEFAULT 0,
                        "is_exact_match" INTEGER NOT NULL DEFAULT 0,
                        "archived" INTEGER NOT NULL DEFAULT 0
                    )
                """.trimIndent())

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS "tags" (
                        "date_created" INTEGER NOT NULL,
                        "date_time_modified" INTEGER,
                        "order" INTEGER NOT NULL DEFAULT 0,
                        "archived" INTEGER NOT NULL DEFAULT 0,
                        "name" TEXT NOT NULL,
                        "colour" TEXT,
                        "icon_name" TEXT,
                        "emoji_icon_name" TEXT,
                        "tag_pk" TEXT NOT NULL PRIMARY KEY
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS "transaction_to_tag_links" (
                        "transaction_pk" TEXT,
                        "tag_pk" TEXT,
                        PRIMARY KEY ("transaction_pk", "tag_pk")
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS "objectives" (
                        "objective_pk" TEXT NOT NULL PRIMARY KEY,
                        "type" INTEGER NOT NULL DEFAULT 0,
                        "name" TEXT NOT NULL,
                        "amount" REAL NOT NULL,
                        "order" INTEGER NOT NULL DEFAULT 0,
                        "colour" TEXT,
                        "date_created" INTEGER NOT NULL,
                        "end_date" INTEGER,
                        "date_time_modified" INTEGER,
                        "icon_name" TEXT,
                        "emoji_icon_name" TEXT,
                        "income" INTEGER NOT NULL DEFAULT 0,
                        "pinned" INTEGER NOT NULL DEFAULT 1,
                        "archived" INTEGER NOT NULL DEFAULT 0,
                        "wallet_fk" TEXT NOT NULL DEFAULT '0'
                    )
                """.trimIndent())

                val wallets = dao.getWalletsOnce()
                val categories = dao.getCategoriesOnce()
                val transactions = dao.getTransactionsOnce()
                val budgets = dao.getBudgetsOnce()
                val goals = dao.getGoalsOnce()
                val associatedTitles = dao.getAssociatedTitlesOnce()

                val walletIdToPk = mutableMapOf<Long, String>()
                val nowSec = System.currentTimeMillis() / 1000L

                db.beginTransaction()
                try {
                    wallets.forEachIndexed { idx, w ->
                        val pk = if (idx == 0) "0" else UUID.randomUUID().toString()
                        walletIdToPk[w.id] = pk
                        val currCode = when (w.currencySymbol.trim()) {
                            "₹" -> "inr"
                            "$" -> "usd"
                            "€" -> "eur"
                            "£" -> "gbp"
                            "¥" -> "jpy"
                            "CN¥" -> "cny"
                            "CA$" -> "cad"
                            "A$" -> "aud"
                            "S$" -> "sgd"
                            "₩" -> "krw"
                            "R$" -> "brl"
                            "MX$" -> "mxn"
                            "₽" -> "rub"
                            "RM" -> "myr"
                            "฿" -> "thb"
                            "₱" -> "php"
                            "Rp" -> "idr"
                            else -> w.currencySymbol.trim().lowercase().ifBlank { "inr" }
                        }
                        db.execSQL(
                            "INSERT INTO wallets (wallet_pk, name, colour, icon_name, date_created, date_time_modified, \"order\", currency, currency_format, decimals, archived) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 2, 0)",
                            arrayOf<Any?>(pk, w.name, hexToCashewColour(w.colorHex), "wallet", nowSec, nowSec, idx, currCode, "${w.currencySymbol}#,##0.00")
                        )
                    }
                    val defaultWalletPk = walletIdToPk.values.firstOrNull() ?: "0"

                    val catIdToPk = mutableMapOf<Long, String>()
                    categories.filter { it.parentCategoryId == null }.forEachIndexed { idx, c ->
                        val pk = UUID.randomUUID().toString()
                        catIdToPk[c.id] = pk
                        val (iconName, emojiIconName) = splitCategoryIconForCashew(c.iconKey)
                        db.execSQL(
                            "INSERT INTO categories (category_pk, name, colour, icon_name, emoji_icon_name, date_created, date_time_modified, \"order\", income, main_category_pk, archived) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, 0)",
                            arrayOf<Any?>(pk, c.name, hexToCashewColour(c.colorHex), iconName, emojiIconName, nowSec, nowSec, idx, if (c.isIncome) 1 else 0)
                        )
                    }
                    categories.filter { it.parentCategoryId != null }.forEachIndexed { idx, c ->
                        val pk = UUID.randomUUID().toString()
                        catIdToPk[c.id] = pk
                        val mainPk = c.parentCategoryId?.let { catIdToPk[it] }
                        val (iconName, emojiIconName) = splitCategoryIconForCashew(c.iconKey)
                        db.execSQL(
                            "INSERT INTO categories (category_pk, name, colour, icon_name, emoji_icon_name, date_created, date_time_modified, \"order\", income, main_category_pk, archived) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)",
                            arrayOf<Any?>(pk, c.name, hexToCashewColour(c.colorHex), iconName, emojiIconName, nowSec, nowSec, idx, if (c.isIncome) 1 else 0, mainPk)
                        )
                    }
                    val defaultCatPk = catIdToPk.values.firstOrNull() ?: "uncategorized"
                    val walletsWithOpening = wallets.mapNotNull { w ->
                        val initBal = Money.fromPaise(w.effectiveInitialBalancePaise)
                        if (kotlin.math.abs(initBal) >= 0.01) w to initBal else null
                    }
                    if (walletsWithOpening.isNotEmpty()) {
                        var obIncomeCatPk: String? = null
                        var obExpenseCatPk: String? = null
                        if (walletsWithOpening.any { it.second > 0.0 }) {
                            obIncomeCatPk = UUID.randomUUID().toString()
                            db.execSQL(
                                "INSERT INTO categories (category_pk, name, colour, icon_name, date_created, date_time_modified, \"order\", income, main_category_pk, archived) VALUES (?, ?, ?, ?, ?, ?, ?, 1, NULL, 0)",
                                arrayOf<Any?>(obIncomeCatPk, "Opening Balance", hexToCashewColour(0xFF64748BL), "account_balance", nowSec, nowSec, categories.size + 1)
                            )
                        }
                        if (walletsWithOpening.any { it.second < 0.0 }) {
                            obExpenseCatPk = UUID.randomUUID().toString()
                            db.execSQL(
                                "INSERT INTO categories (category_pk, name, colour, icon_name, date_created, date_time_modified, \"order\", income, main_category_pk, archived) VALUES (?, ?, ?, ?, ?, ?, ?, 0, NULL, 0)",
                                arrayOf<Any?>(obExpenseCatPk, "Opening Balance", hexToCashewColour(0xFF64748BL), "account_balance", nowSec, nowSec, categories.size + 2)
                            )
                        }
                        val earliestSec = (transactions.minOfOrNull { it.dateMillis / 1000L } ?: nowSec) - 1L
                        for ((w, initBal) in walletsWithOpening) {
                            val wPk = walletIdToPk[w.id] ?: defaultWalletPk
                            val obPk = UUID.randomUUID().toString()
                            val isPos = initBal >= 0.0
                            val obCatPk = (if (isPos) obIncomeCatPk else obExpenseCatPk) ?: defaultCatPk
                            db.execSQL(
                                "INSERT INTO transactions (transaction_pk, name, amount, note, category_fk, sub_category_fk, wallet_fk, date_created, date_time_modified, income, type, paid) VALUES (?, ?, ?, ?, ?, NULL, ?, ?, ?, ?, NULL, 1)",
                                arrayOf<Any?>(obPk, "Opening Balance", initBal, "LedgeKit Opening Balance", obCatPk, wPk, earliestSec, nowSec, if (isPos) 1 else 0)
                            )
                        }
                    }

                    val catMap = categories.associateBy { it.id }
                    val exportedTxTags = mutableListOf<Pair<String, List<String>>>()
                    for (tx in transactions) {
                        val txPk = UUID.randomUUID().toString()
                        val wPk = walletIdToPk[tx.walletId] ?: defaultWalletPk
                        val catObj = catMap[tx.categoryId]
                        val isSub = catObj?.parentCategoryId != null
                        val mainCatPk = if (isSub) {
                            catIdToPk[catObj?.parentCategoryId] ?: defaultCatPk
                        } else {
                            catIdToPk[tx.categoryId] ?: defaultCatPk
                        }
                        val subCatPk = if (isSub) catIdToPk[tx.categoryId] else null
                        val dateSec = tx.dateMillis / 1000L
                        val paidInt = if (tx.isPaid) 1 else 0

                        if (tx.type == TxType.TRANSFER && tx.toWalletId != null) {
                            val destPk = UUID.randomUUID().toString()
                            val toWPk = walletIdToPk[tx.toWalletId] ?: defaultWalletPk
                            val absAmt = kotlin.math.abs(Money.fromPaise(tx.effectiveAmountPaise))
                            db.execSQL(
                                "INSERT INTO transactions (transaction_pk, paired_transaction_fk, name, amount, note, category_fk, sub_category_fk, wallet_fk, date_created, date_time_modified, income, type, paid) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, NULL, ?)",
                                arrayOf<Any?>(txPk, destPk, tx.title, -absAmt, tx.note, mainCatPk, subCatPk, wPk, dateSec, dateSec, paidInt)
                            )
                            db.execSQL(
                                "INSERT INTO transactions (transaction_pk, paired_transaction_fk, name, amount, note, category_fk, sub_category_fk, wallet_fk, date_created, date_time_modified, income, type, paid) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, NULL, ?)",
                                arrayOf<Any?>(destPk, txPk, tx.title, absAmt, tx.note, mainCatPk, subCatPk, toWPk, dateSec, dateSec, paidInt)
                            )
                        } else {
                            val absAmt = kotlin.math.abs(Money.fromPaise(tx.effectiveAmountPaise))
                            val signedAmt = when (tx.type) {
                                TxType.INCOME, TxType.BORROWED -> absAmt
                                else -> -absAmt
                            }
                            val isIncFlag = if (tx.type == TxType.INCOME || tx.type == TxType.BORROWED) 1 else 0
                            val cashewType = when (tx.type) {
                                TxType.LENT -> 3
                                TxType.BORROWED -> 4
                                else -> null
                            }
                            db.execSQL(
                                "INSERT INTO transactions (transaction_pk, name, amount, note, category_fk, sub_category_fk, wallet_fk, date_created, date_time_modified, income, type, paid) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                                arrayOf<Any?>(txPk, tx.title, signedAmt, tx.note, mainCatPk, subCatPk, wPk, dateSec, dateSec, isIncFlag, cashewType, paidInt)
                            )
                        }
                        val txTags = TransactionTagEngine.extractTags(tx.note)
                        if (txTags.isNotEmpty()) {
                            exportedTxTags.add(txPk to txTags)
                        }
                    }

                    val tagTokenToPk = LinkedHashMap<String, String>()
                    exportedTxTags.forEach { (_, tagList) ->
                        tagList.forEach { token ->
                            if (token !in tagTokenToPk) {
                                val tagPk = UUID.randomUUID().toString()
                                tagTokenToPk[token] = tagPk
                                val displayName = portableTagToDisplayName(token)
                                val emoji = CategoryEmojiHelper.emojiFor(displayName)
                                db.execSQL(
                                    "INSERT INTO tags (date_created, date_time_modified, \"order\", archived, name, colour, icon_name, emoji_icon_name, tag_pk) VALUES (?, ?, ?, 0, ?, ?, NULL, ?, ?)",
                                    arrayOf<Any?>(nowSec, nowSec, tagTokenToPk.size - 1, displayName, hexToCashewColour(0xFF3B82F6L), emoji, tagPk)
                                )
                            }
                        }
                    }
                    exportedTxTags.forEach { (txPk, tagList) ->
                        tagList.distinct().forEach { token ->
                            val tagPk = tagTokenToPk[token] ?: return@forEach
                            db.execSQL(
                                "INSERT OR IGNORE INTO transaction_to_tag_links (transaction_pk, tag_pk) VALUES (?, ?)",
                                arrayOf<Any?>(txPk, tagPk)
                            )
                        }
                    }

                    budgets.forEachIndexed { idx, b ->
                        val bPk = UUID.randomUUID().toString()
                        val categoryFks = b.categoryId?.let { catIdToPk[it] }
                            ?.let { org.json.JSONArray().put(it).toString() }
                        val walletFks = b.walletId?.let { walletIdToPk[it] }
                            ?.let { org.json.JSONArray().put(it).toString() }
                        val budgetWalletPk = b.walletId?.let { walletIdToPk[it] } ?: defaultWalletPk
                        val days = b.periodDays.coerceAtLeast(1)
                        val (periodLength, reoccurrence) = when {
                            days % 365 == 0 -> (days / 365).coerceAtLeast(1) to 4
                            days % 30 == 0 -> (days / 30).coerceAtLeast(1) to 3
                            days % 7 == 0 -> (days / 7).coerceAtLeast(1) to 2
                            else -> days to 1
                        }
                        db.execSQL(
                            "INSERT INTO budgets (budget_pk, name, amount, colour, start_date, end_date, wallet_fks, category_fks, income, archived, period_length, reoccurrence, date_created, date_time_modified, pinned, \"order\", wallet_fk) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0, 0, ?, ?, ?, ?, 1, ?, ?)",
                            arrayOf<Any?>(bPk, b.name, Money.fromPaise(b.effectiveLimitAmountPaise), hexToCashewColour(b.colorHex), nowSec, nowSec + days * 86_400L, walletFks, categoryFks, periodLength, reoccurrence, nowSec, nowSec, idx, budgetWalletPk)
                        )
                    }

                    goals.forEachIndexed { idx, g ->
                        val gPk = UUID.randomUUID().toString()
                        db.execSQL(
                            "INSERT INTO objectives (objective_pk, type, name, amount, \"order\", colour, date_created, date_time_modified, income, pinned, archived, wallet_fk) VALUES (?, 0, ?, ?, ?, ?, ?, ?, 0, 1, 0, ?)",
                            arrayOf<Any?>(gPk, g.name, Money.fromPaise(g.effectiveTargetAmountPaise), idx, hexToCashewColour(g.colorHex), nowSec, nowSec, defaultWalletPk)
                        )
                    }

                    associatedTitles.forEachIndexed { idx, a ->
                        val aPk = UUID.randomUUID().toString()
                        val cPk = catIdToPk[a.categoryId] ?: defaultCatPk
                        db.execSQL(
                            "INSERT INTO associated_titles (associated_title_pk, category_fk, title, date_created, date_time_modified, \"order\", is_exact_match, archived) VALUES (?, ?, ?, ?, ?, ?, ?, 0)",
                            arrayOf<Any?>(aPk, cPk, a.title, nowSec, nowSec, idx, if (a.isExactMatch) 1 else 0)
                        )
                    }

                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            } finally {
                db.close()
            }
            return outFile.readBytes()
        } finally {
            if (outFile.exists()) outFile.delete()
        }
    }
}
