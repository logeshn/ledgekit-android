package com.ledgekit.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BackupAndCsvManager {
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    // Smart auto-categorization rules (reduces manual tagging friction)
    fun suggestCategoryId(title: String, categories: List<CategoryEntity>, isIncome: Boolean): Long? {
        val t = title.lowercase()
        val pool = categories.filter { it.isIncome == isIncome }
        fun find(vararg keywords: String): Long? {
            return pool.firstOrNull { cat -> keywords.any { cat.name.contains(it, ignoreCase = true) } }?.id
        }

        if (isIncome) {
            return when {
                t.contains("salary") -> find("Monthly Salary", "Salary")
                t.contains("sale") || t.contains("kulfi") -> find("Daily Sales", "Business")
                t.contains("refund") || t.contains("cashback") -> find("Cashback", "Other Income")
                else -> null
            }
        }

        return when {
            t.contains("swiggy") || t.contains("zomato") || t.contains("biryani") || t.contains("briyani") -> find("Food Delivery", "Food")
            t.contains("zepto") || t.contains("blinkit") || t.contains("instamart") || t.contains("minutes") || t.contains("amazon now") -> find("Quick Commerce", "Grocer")
            t.contains("sweet") || t.contains("katli") || t.contains("cake") || t.contains("mithai") -> find("Sweets", "Food")
            t.contains("petrol") || t.contains("fuel") || t.contains("hpcl") || t.contains("indian oil") -> find("Fuel", "Transport")
            t.contains("metro") || t.contains("cmrl") || t.contains("irctc") || t.contains("train") -> find("Metro", "Transport")
            t.contains("service") || t.contains("wash") || t.contains("tyre") -> find("Bike Service", "Transport")
            t.contains("rent") -> find("Rent", "Housing")
            t.contains("jio") || t.contains("airtel") || t.contains("fiber") || t.contains("wifi") -> find("Broadband", "Mobile")
            t.contains("pvr") || t.contains("inox") || t.contains("movie") -> find("Movies", "Entertainment")
            t.contains("gym") || t.contains("protein") -> find("Gym", "Health")
            t.contains("stock") || t.contains("wholesale") -> find("Wholesale Stock", "Business")
            else -> null
        }
    }

    // Full JSON Snapshot (ideal for Google Drive Backup via Android's native Drive picker)
    suspend fun exportFullBackupJson(dao: AppDao): String {
        val root = JSONObject()
        root.put("app", "LedgeKit")
        root.put("version", 2)
        root.put("exportedAt", System.currentTimeMillis())

        val wArr = JSONArray()
        dao.getWalletsOnce().forEach { w ->
            wArr.put(JSONObject().apply {
                put("id", w.id); put("name", w.name); put("currencySymbol", w.currencySymbol)
                put("initialBalance", w.initialBalance); put("colorHex", w.colorHex)
            })
        }
        root.put("wallets", wArr)

        val cArr = JSONArray()
        dao.getCategoriesOnce().forEach { c ->
            cArr.put(JSONObject().apply {
                put("id", c.id); put("name", c.name); put("parentCategoryId", c.parentCategoryId ?: JSONObject.NULL)
                put("iconKey", c.iconKey); put("colorHex", c.colorHex); put("isIncome", c.isIncome)
            })
        }
        root.put("categories", cArr)

        val tArr = JSONArray()
        dao.getTransactionsOnce().forEach { t ->
            tArr.put(JSONObject().apply {
                put("id", t.id); put("walletId", t.walletId); put("toWalletId", t.toWalletId ?: JSONObject.NULL)
                put("categoryId", t.categoryId); put("title", t.title); put("note", t.note)
                put("amount", t.amount); put("type", t.type); put("dateMillis", t.dateMillis)
                put("isPaid", t.isPaid); put("isRecurring", t.isRecurring); put("recurringDays", t.recurringDays)
            })
        }
        root.put("transactions", tArr)

        val bArr = JSONArray()
        dao.getBudgetsOnce().forEach { b ->
            bArr.put(JSONObject().apply {
                put("id", b.id); put("name", b.name); put("limitAmount", b.limitAmount)
                put("categoryId", b.categoryId ?: JSONObject.NULL); put("colorHex", b.colorHex)
            })
        }
        root.put("budgets", bArr)

        val gArr = JSONArray()
        dao.getGoalsOnce().forEach { g ->
            gArr.put(JSONObject().apply {
                put("id", g.id); put("name", g.name); put("targetAmount", g.targetAmount)
                put("savedAmount", g.savedAmount); put("colorHex", g.colorHex)
            })
        }
        root.put("goals", gArr)

        return root.toString(2)
    }

    suspend fun restoreFullBackupJson(dao: AppDao, jsonStr: String): Int {
        val root = JSONObject(jsonStr)
        dao.clearTransactions()
        dao.clearBudgets()
        dao.clearGoals()
        dao.clearCategories()
        dao.clearWallets()

        val wArr = root.optJSONArray("wallets") ?: JSONArray()
        for (i in 0 until wArr.length()) {
            val o = wArr.getJSONObject(i)
            dao.insertWallet(WalletEntity(
                id = o.getLong("id"), name = o.getString("name"),
                currencySymbol = o.optString("currencySymbol", "₹"),
                initialBalance = o.optDouble("initialBalance", 0.0),
                colorHex = o.optLong("colorHex", 0xFF6366F1)
            ))
        }

        val cArr = root.optJSONArray("categories") ?: JSONArray()
        for (i in 0 until cArr.length()) {
            val o = cArr.getJSONObject(i)
            dao.insertCategory(CategoryEntity(
                id = o.getLong("id"), name = o.getString("name"),
                parentCategoryId = if (o.isNull("parentCategoryId")) null else o.getLong("parentCategoryId"),
                iconKey = o.optString("iconKey", "category"),
                colorHex = o.optLong("colorHex", 0xFFEF4444),
                isIncome = o.optBoolean("isIncome", false)
            ))
        }

        val tArr = root.optJSONArray("transactions") ?: JSONArray()
        val txs = mutableListOf<TransactionEntity>()
        for (i in 0 until tArr.length()) {
            val o = tArr.getJSONObject(i)
            txs.add(TransactionEntity(
                id = o.getLong("id"), walletId = o.getLong("walletId"),
                toWalletId = if (o.isNull("toWalletId")) null else o.getLong("toWalletId"),
                categoryId = o.getLong("categoryId"), title = o.getString("title"),
                note = o.optString("note", ""), amount = o.getDouble("amount"),
                type = o.optString("type", TxType.EXPENSE), dateMillis = o.optLong("dateMillis", System.currentTimeMillis()),
                isPaid = o.optBoolean("isPaid", true), isRecurring = o.optBoolean("isRecurring", false),
                recurringDays = o.optInt("recurringDays", 30)
            ))
        }
        dao.insertTransactions(txs)

        val bArr = root.optJSONArray("budgets") ?: JSONArray()
        for (i in 0 until bArr.length()) {
            val o = bArr.getJSONObject(i)
            dao.insertBudget(BudgetEntity(
                id = o.getLong("id"), name = o.getString("name"),
                limitAmount = o.getDouble("limitAmount"),
                categoryId = if (o.isNull("categoryId")) null else o.getLong("categoryId"),
                colorHex = o.optLong("colorHex", 0xFF10B981)
            ))
        }

        val gArr = root.optJSONArray("goals") ?: JSONArray()
        for (i in 0 until gArr.length()) {
            val o = gArr.getJSONObject(i)
            dao.insertGoal(GoalEntity(
                id = o.getLong("id"), name = o.getString("name"),
                targetAmount = o.getDouble("targetAmount"),
                savedAmount = o.optDouble("savedAmount", 0.0),
                colorHex = o.optLong("colorHex", 0xFF3B82F6)
            ))
        }
        return txs.size
    }

    private fun escape(s: String): String {
        return if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
            "\"" + s.replace("\"", "\"\"") + "\""
        } else s
    }

    fun exportTransactionsCsv(
        transactions: List<TransactionEntity>,
        wallets: Map<Long, WalletEntity>,
        categories: Map<Long, CategoryEntity>
    ): String {
        val sb = StringBuilder()
        sb.append("Date,Type,Wallet,ToWallet,Category,Title,Amount,Paid,Note\n")
        for (tx in transactions) {
            val dateStr = dateFmt.format(Date(tx.dateMillis))
            val walletName = wallets[tx.walletId]?.name ?: "Personal"
            val toWalletName = tx.toWalletId?.let { wallets[it]?.name } ?: ""
            val cat = categories[tx.categoryId]
            val parentName = cat?.parentCategoryId?.let { categories[it]?.name }
            val catLabel = if (parentName != null) "$parentName > ${cat.name}" else (cat?.name ?: "Other")
            sb.append(
                listOf(dateStr, tx.type, walletName, toWalletName, catLabel, tx.title, tx.amount.toString(), tx.isPaid.toString(), tx.note)
                    .joinToString(",") { escape(it) }
            ).append("\n")
        }
        return sb.toString()
    }

    fun parseCsvToTransactions(
        csvText: String,
        targetWalletId: Long,
        categories: List<CategoryEntity>
    ): List<TransactionEntity> {
        val lines = csvText.lines().filter { it.isNotBlank() }
        if (lines.size < 2) return emptyList()

        val header = parseCsvLine(lines.first().removePrefix("﻿")).map { it.trim().lowercase() }
        val isOrderVault = header.contains("platform") && header.contains("total paid")

        val foodCatId = categories.firstOrNull { it.name.contains("Food Delivery", true) }?.id
            ?: categories.firstOrNull { !it.isIncome }?.id ?: 1L
        val qcomCatId = categories.firstOrNull { it.name.contains("Quick Commerce", true) }?.id ?: foodCatId
        val defaultExpCatId = categories.firstOrNull { !it.isIncome }?.id ?: 1L
        val defaultIncCatId = categories.firstOrNull { it.isIncome }?.id ?: defaultExpCatId

        val out = mutableListOf<TransactionEntity>()
        val seenOrderIds = mutableSetOf<String>()

        for (i in 1 until lines.size) {
            val cols = parseCsvLine(lines[i])
            if (cols.isEmpty()) continue

            if (isOrderVault) {
                val pIdx = header.indexOf("platform")
                val idIdx = header.indexOf("order id")
                val dateIdx = header.indexOf("order date")
                val merchIdx = header.indexOf("merchant")
                val statusIdx = header.indexOf("status")
                val totalIdx = header.indexOf("total paid")
                val itemsIdx = header.indexOf("items summary").takeIf { it >= 0 } ?: header.indexOf("item name")

                val status = cols.getOrNull(statusIdx)?.lowercase() ?: ""
                if (status.contains("cancel") || status.contains("fail") || status.contains("refund")) continue

                val orderId = cols.getOrNull(idIdx) ?: "$i"
                if (!seenOrderIds.add(orderId)) continue

                val amount = cols.getOrNull(totalIdx)?.toDoubleOrNull() ?: continue
                if (amount <= 0) continue

                val platform = cols.getOrNull(pIdx)?.lowercase() ?: ""
                val merchant = cols.getOrNull(merchIdx).orEmpty().ifBlank { platform.replaceFirstChar { it.uppercase() } }
                val note = cols.getOrNull(itemsIdx).orEmpty()
                val isQCom = platform in listOf("zepto", "blinkit", "instamart", "flipkart_minutes", "amazon_now")

                out.add(
                    TransactionEntity(
                        walletId = targetWalletId,
                        categoryId = if (isQCom) qcomCatId else foodCatId,
                        title = merchant,
                        note = if (note.isNotBlank()) "[$platform] $note" else "Imported from $platform",
                        amount = amount,
                        type = TxType.EXPENSE,
                        dateMillis = parseFlexibleDate(cols.getOrNull(dateIdx)),
                        isPaid = true
                    )
                )
            } else {
                val dateIdx = header.indexOfFirst { it.contains("date") }.takeIf { it >= 0 } ?: 0
                val typeIdx = header.indexOfFirst { it.contains("type") }.takeIf { it >= 0 } ?: 1
                val catIdx = header.indexOfFirst { it.contains("cat") }.takeIf { it >= 0 } ?: 4
                val titleIdx = header.indexOfFirst { it.contains("title") || it.contains("name") }.takeIf { it >= 0 } ?: 5
                val amtIdx = header.indexOfFirst { it.contains("amount") || it.contains("total") }.takeIf { it >= 0 } ?: 6
                val noteIdx = header.indexOfFirst { it.contains("note") }.takeIf { it >= 0 } ?: 8

                val rawAmt = cols.getOrNull(amtIdx)?.replace("₹", "")?.replace(",", "")?.trim()?.toDoubleOrNull() ?: continue
                val type = cols.getOrNull(typeIdx)?.uppercase()?.takeIf {
                    it in listOf(TxType.EXPENSE, TxType.INCOME, TxType.TRANSFER, TxType.BORROWED, TxType.LENT)
                } ?: if (rawAmt < 0) TxType.EXPENSE else TxType.INCOME

                val catName = cols.getOrNull(catIdx).orEmpty().substringAfter(">").trim()
                val matchedCat = categories.firstOrNull { it.name.equals(catName, ignoreCase = true) }?.id
                    ?: if (type == TxType.INCOME) defaultIncCatId else defaultExpCatId

                out.add(
                    TransactionEntity(
                        walletId = targetWalletId,
                        categoryId = matchedCat,
                        title = cols.getOrNull(titleIdx).orEmpty().ifBlank { "Imported Transaction" },
                        note = cols.getOrNull(noteIdx).orEmpty(),
                        amount = kotlin.math.abs(rawAmt),
                        type = type,
                        dateMillis = parseFlexibleDate(cols.getOrNull(dateIdx)),
                        isPaid = true
                    )
                )
            }
        }
        return out
    }

    private fun parseFlexibleDate(raw: String?): Long {
        if (raw.isNullOrBlank()) return System.currentTimeMillis()
        val formats = listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd", "dd/MM/yyyy", "MM/dd/yyyy")
        for (f in formats) {
            try {
                val parsed = SimpleDateFormat(f, Locale.US).parse(raw.trim())
                if (parsed != null) return parsed.time
            } catch (_: Exception) {}
        }
        return System.currentTimeMillis()
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length && line[i + 1] == '"') { cur.append('"'); i++ }
                    else inQuotes = false
                } else cur.append(c)
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    ',' -> { result.add(cur.toString()); cur.clear() }
                    else -> cur.append(c)
                }
            }
            i++
        }
        result.add(cur.toString())
        return result
    }
}
