package com.ledgekit.app.data

import android.content.Context
import androidx.room.withTransaction
import com.ledgekit.app.security.LedgeKitKeystoreManager

import org.json.JSONArray
import java.security.MessageDigest
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale

object BackupAndCsvManager {

    // Smart auto-categorization rules (subcategories checked first; word boundaries prevent false substring matches)
    fun suggestCategoryId(title: String, categories: List<CategoryEntity>, isIncome: Boolean): Long? {
        val t = title.lowercase()
        val pool = categories.filter { it.isIncome == isIncome }

        fun find(vararg keywords: String): Long? =
            CategoryMatcher.findFirst(keywords, pool)?.id

        fun hasWord(vararg words: String): Boolean {
            return words.any { w -> Regex("\\b" + Regex.escape(w) + "\\b").containsMatchIn(t) }
        }

        if (isIncome) {
            return when {
                hasWord("salary", "payroll") -> find("Monthly Salary", "Salary")
                hasWord("sale", "sales", "kulfi") -> find("Daily Sales", "Business")
                hasWord("refund", "cashback") -> find("Cashback", "Other Income")
                else -> null
            }
        }

        return when {
            t.contains("swiggy") || t.contains("zomato") || t.contains("biryani") || t.contains("briyani") -> find("Food Delivery", "Dinner", "Lunch", "Food")
            t.contains("zepto") || t.contains("blinkit") || t.contains("instamart") || t.contains("minutes") || t.contains("amazon now") -> find("Quick Commerce", "Grocer")
            t.contains("sweet") || t.contains("katli") || t.contains("cake") || t.contains("mithai") -> find("Sweets", "Snacks", "Food")
            hasWord("petrol", "fuel", "hpcl", "diesel") || t.contains("indian oil") -> find("Fuel", "Transport")
            hasWord("metro", "cmrl", "irctc", "train", "bus") -> find("Metro", "Transport")
            hasWord("service", "wash", "tyre", "waterwash") -> find("Bike Service", "Transport")
            hasWord("rent", "lease") -> find("Rent", "Housing")
            hasWord("jio", "airtel", "fiber", "wifi", "airfiber", "broadband") -> find("Broadband", "Mobile")
            hasWord("pvr", "inox", "movie", "cinema") -> find("Movies", "Entertainment")
            hasWord("gym", "protein") -> find("Gym", "Health")
            hasWord("stock", "wholesale") -> find("Wholesale Stock", "Business")
            else -> null
        }
    }

    internal fun resolveRestoreCategories(
        hasCategoriesKey: Boolean,
        parsedWallets: List<WalletEntity>,
        parsedCats: List<CategoryEntity>,
        existingCats: List<CategoryEntity>
    ): List<CategoryEntity> {
        if (parsedWallets.isEmpty() || (hasCategoriesKey && parsedCats.isEmpty())) {
            throw IllegalArgumentException("Backup is missing wallets or categories; restore aborted to protect existing data.")
        }
        return if (!hasCategoriesKey && parsedCats.isEmpty()) existingCats else parsedCats
    }

    private data class SnapshotBundle(
        val wallets: List<WalletEntity>,
        val categories: List<CategoryEntity>,
        val transactions: List<TransactionEntity>,
        val budgets: List<BudgetEntity>,
        val goals: List<GoalEntity>,
        val associatedTitles: List<AssociatedTitleEntity>,
        val vaultOrders: List<VaultOrderEntity>
    )

    // Full JSON Snapshot (reads all Room tables inside a single consistent transaction when db is provided)
    suspend fun exportFullBackupJson(
        dao: AppDao,
        context: Context? = null,
        db: AppDatabase? = null,
        writeShadow: Boolean = true
    ): String {
        val readSnapshot: suspend () -> SnapshotBundle = {
            SnapshotBundle(
                wallets = dao.getWalletsOnce(),
                categories = dao.getCategoriesOnce(),
                transactions = dao.getTransactionsOnce(),
                budgets = dao.getBudgetsOnce(),
                goals = dao.getGoalsOnce(),
                associatedTitles = dao.getAssociatedTitlesOnce(),
                vaultOrders = dao.getVaultOrdersOnce()
            )
        }
        val snap = if (db != null) db.withTransaction { readSnapshot() } else readSnapshot()

        val root = JSONObject()
        root.put("app", "LedgeKit")
        root.put("version", 4)
        root.put("schemaVersion", 13)
        root.put("exportedAt", System.currentTimeMillis())

        val wArr = JSONArray()
        snap.wallets.forEach { w ->
            wArr.put(JSONObject().apply {
                put("id", w.id); put("name", w.name); put("currencySymbol", w.currencySymbol)
                put("initialBalance", Money.fromPaise(w.effectiveInitialBalancePaise)); put("initialBalancePaise", w.effectiveInitialBalancePaise); put("colorHex", w.colorHex)
            })
        }
        root.put("wallets", wArr)

        val cArr = JSONArray()
        snap.categories.forEach { c ->
            cArr.put(JSONObject().apply {
                put("id", c.id); put("name", c.name); put("parentCategoryId", c.parentCategoryId ?: JSONObject.NULL)
                put("iconKey", c.iconKey); put("colorHex", c.colorHex); put("isIncome", c.isIncome)
            })
        }
        root.put("categories", cArr)

        val tArr = JSONArray()
        snap.transactions.forEach { t ->
            tArr.put(JSONObject().apply {
                put("id", t.id); put("walletId", t.walletId); put("toWalletId", t.toWalletId ?: JSONObject.NULL)
                put("categoryId", t.categoryId); put("title", t.title); put("note", t.note)
                put("amount", Money.fromPaise(t.effectiveAmountPaise)); put("amountPaise", t.effectiveAmountPaise); put("type", t.type); put("dateMillis", t.dateMillis)
                put("isPaid", t.isPaid); put("isRecurring", t.isRecurring); put("recurringDays", t.recurringDays)
                put("sourceOrderId", t.sourceOrderId ?: JSONObject.NULL)
                put("recurringAnchorDay", t.recurringAnchorDay ?: JSONObject.NULL)
            })
        }
        root.put("transactions", tArr)

        val bArr = JSONArray()
        snap.budgets.forEach { b ->
            bArr.put(JSONObject().apply {
                put("id", b.id); put("name", b.name); put("limitAmount", Money.fromPaise(b.effectiveLimitAmountPaise)); put("limitAmountPaise", b.effectiveLimitAmountPaise)
                put("categoryId", b.categoryId ?: JSONObject.NULL); put("colorHex", b.colorHex)
                put("periodDays", b.periodDays); put("walletId", b.walletId ?: JSONObject.NULL)
            })
        }
        root.put("budgets", bArr)

        val gArr = JSONArray()
        snap.goals.forEach { g ->
            gArr.put(JSONObject().apply {
                put("id", g.id); put("name", g.name); put("targetAmount", Money.fromPaise(g.effectiveTargetAmountPaise))
                put("targetAmountPaise", g.effectiveTargetAmountPaise); put("savedAmount", Money.fromPaise(g.effectiveSavedAmountPaise))
                put("savedAmountPaise", g.effectiveSavedAmountPaise); put("colorHex", g.colorHex)
            })
        }
        root.put("goals", gArr)

        val aArr = JSONArray()
        snap.associatedTitles.forEach { a ->
            aArr.put(JSONObject().apply {
                put("id", a.id); put("title", a.title)
                put("categoryId", a.categoryId); put("isExactMatch", a.isExactMatch)
            })
        }
        root.put("associatedTitles", aArr)

        val vArr = JSONArray()
        snap.vaultOrders.forEach { vo ->
            vArr.put(JSONObject().apply {
                put("canonicalId", vo.canonicalId)
                put("rawId", vo.rawId)
                put("platform", vo.platform)
                put("restaurant", vo.restaurant)
                put("amountPaise", vo.amountPaise)
                put("dateMillis", vo.dateMillis)
                put("itemsSummary", vo.itemsSummary)
                put("status", vo.status)
                put("district", vo.district)
                put("hasValidDate", vo.hasValidDate)
                put("hasTimeComponent", vo.hasTimeComponent)
                put("capturedAtMillis", vo.capturedAtMillis)
            })
        }
        root.put("vaultOrders", vArr)

        if (context != null) {
            if (WeightTrackerStore.isIncludedInBackup(context)) {
                runCatching {
                    val wtJson = WeightTrackerStore.exportSnapshotJsonSuspend(context)
                    root.put("weightTracker", JSONObject(wtJson))
                }
            }
            runCatching {
                val bills = RecurringBillsStore.loadBillsSuspend(context)
                root.put("recurringBills", JSONArray(RecurringBillsStore.serializeBillsJson(bills)))
            }
            runCatching {
                val groups = SplitBillsStore.loadGroupsSuspend(context)
                root.put("splitBills", JSONArray(SplitBillsStore.serializeGroupsJson(groups)))
            }
            runCatching {
                root.put("debtManager", DebtManagerStore.exportPeopleJsonArray(context))
            }
            runCatching {
                val mileageJson = MileageStore.exportSnapshotJsonSuspend(context)
                root.put("mileage", JSONObject(mileageJson))
            }.onFailure { AppLogger.warn("Failed exporting mileage: ${it.message}", tag = "Backup") }
            runCatching {
                val khataSnap = BusinessKhataAndInventoryStore.load(context)
                if (khataSnap.khataEntries.isNotEmpty() || khataSnap.inventoryItems.isNotEmpty()) {
                    root.put("businessKhataInventory", JSONObject(BusinessKhataAndInventoryStore.toJson(khataSnap)))
                }
            }.onFailure { AppLogger.warn("Failed exporting khata/inventory: ${it.message}", tag = "Backup") }
            SecondaryStoresBackupHelper.exportAllInto(context, root)
        }

        root.put("checksumSha256", computeBackupChecksum(root))
        val outJson = root.toString(2)
        if (context != null && writeShadow) {
            AtomicShadowBackup.writeAtomic(context, "full_ledger_backup", outJson)
        }
        return outJson
    }

    internal fun computeBackupChecksum(root: JSONObject): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val canonicalKeys = listOf(
            "wallets", "categories", "transactions", "budgets",
            "goals", "associatedTitles", "vaultOrders", "weightTracker"
        )
        for (k in canonicalKeys) {
            val v = root.opt(k)?.toString() ?: ""
            digest.update(k.toByteArray(Charsets.UTF_8))
            digest.update(':'.code.toByte())
            digest.update(v.toByteArray(Charsets.UTF_8))
            digest.update('\n'.code.toByte())
        }
        // Include v11 secondary stores in checksum when present while staying backward-compatible with v4 backups
        val optionalSecondaryKeys = listOf("recurringBills", "splitBills", "mileage", "businessKhataInventory", "debtManager") + SecondaryStoresBackupHelper.OPTIONAL_SNAPSHOT_KEYS
        for (k in optionalSecondaryKeys) {
            if (root.has(k)) {
                val v = root.opt(k)?.toString() ?: ""
                digest.update(k.toByteArray(Charsets.UTF_8))
                digest.update(':'.code.toByte())
                digest.update(v.toByteArray(Charsets.UTF_8))
                digest.update('\n'.code.toByte())
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    internal fun verifyBackupChecksumIfPresent(root: JSONObject) {
        val expected = root.optString("checksumSha256", "").trim()
        if (expected.isNotEmpty()) {
            val actual = computeBackupChecksum(root)
            if (!expected.equals(actual, ignoreCase = true)) {
                throw IllegalArgumentException("Backup checksum verification failed — file may be corrupted or truncated. Restore aborted to protect existing data.")
            }
        }
    }

    suspend fun restoreFullBackupJson(db: AppDatabase, dao: AppDao, jsonStr: String, context: Context? = null): Int {
        val decryptedJson = LedgeKitKeystoreManager.decryptBackupEnvelopeIfEncrypted(jsonStr)
        val root = JSONObject(decryptedJson)
        verifyBackupChecksumIfPresent(root)
        val backupVersion = root.optInt("version", 1)
        if (backupVersion > 4) {
            throw IllegalArgumentException("Unsupported backup version ($backupVersion). Please update LedgeKit first.")
        }
        if (!root.has("wallets") || !root.has("transactions") ||
            root.optJSONArray("wallets") == null || root.optJSONArray("transactions") == null
        ) {
            throw IllegalArgumentException("Invalid or incomplete LedgeKit backup file.")
        }

        val wArr = root.optJSONArray("wallets") ?: JSONArray()
        val parsedWallets = mutableListOf<WalletEntity>()
        for (i in 0 until wArr.length()) {
            val o = wArr.getJSONObject(i)
            parsedWallets.add(
                WalletEntity(
                    id = o.optLong("id", 0L),
                    name = o.getString("name"),
                    currencySymbol = o.optString("currencySymbol", "₹"),
                    initialBalance = Money.sanitize(o.optDouble("initialBalance", 0.0)),
                    colorHex = o.optLong("colorHex", 0xFF6366F1L),
                    initialBalancePaise = if (o.has("initialBalancePaise")) o.optLong("initialBalancePaise", 0L) else Money.toPaise(o.optDouble("initialBalance", 0.0))
                )
            )
        }

        val cArr = root.optJSONArray("categories") ?: JSONArray()
        val parsedCats = mutableListOf<CategoryEntity>()
        for (i in 0 until cArr.length()) {
            val o = cArr.getJSONObject(i)
            parsedCats.add(
                CategoryEntity(
                    id = o.optLong("id", 0L),
                    name = o.getString("name"),
                    parentCategoryId = if (o.isNull("parentCategoryId")) null else o.optLong("parentCategoryId"),
                    iconKey = o.optString("iconKey", "category"),
                    colorHex = o.optLong("colorHex", 0xFFEF4444L),
                    isIncome = o.optBoolean("isIncome", false)
                )
            )
        }

        val tArr = root.optJSONArray("transactions") ?: JSONArray()
        val parsedTxs = mutableListOf<TransactionEntity>()
        for (i in 0 until tArr.length()) {
            val o = tArr.getJSONObject(i)
            parsedTxs.add(
                TransactionEntity(
                    id = o.optLong("id", 0L),
                    walletId = o.getLong("walletId"),
                    toWalletId = if (o.isNull("toWalletId")) null else o.optLong("toWalletId"),
                    categoryId = o.getLong("categoryId"),
                    title = o.getString("title"),
                    note = o.optString("note", ""),
                    amount = Money.sanitize(o.getDouble("amount")).coerceAtLeast(0.0),
                    type = o.optString("type", TxType.EXPENSE),
                    dateMillis = o.optLong("dateMillis", System.currentTimeMillis()),
                    isPaid = o.optBoolean("isPaid", true),
                    isRecurring = o.optBoolean("isRecurring", false),
                    recurringDays = o.optInt("recurringDays", 30),
                    sourceOrderId = if (o.isNull("sourceOrderId")) null else o.optString("sourceOrderId").takeIf { it.isNotBlank() },
                    recurringAnchorDay = if (o.isNull("recurringAnchorDay")) null else o.optInt("recurringAnchorDay", -1).takeIf { it in 1..31 },
                    amountPaise = if (o.has("amountPaise")) o.optLong("amountPaise", 0L).coerceAtLeast(0L) else Money.toPaise(Money.sanitize(o.getDouble("amount")).coerceAtLeast(0.0))
                )
            )
        }

        val bArr = root.optJSONArray("budgets") ?: JSONArray()
        val parsedBudgets = mutableListOf<BudgetEntity>()
        for (i in 0 until bArr.length()) {
            val o = bArr.getJSONObject(i)
            parsedBudgets.add(
                BudgetEntity(
                    id = o.optLong("id", 0L),
                    name = o.getString("name"),
                    limitAmount = Money.sanitize(o.getDouble("limitAmount")).coerceAtLeast(0.0),
                    categoryId = if (o.isNull("categoryId")) null else o.optLong("categoryId"),
                    colorHex = o.optLong("colorHex", 0xFF10B981L),
                    periodDays = o.optInt("periodDays", 30),
                    walletId = if (o.isNull("walletId")) null else o.optLong("walletId"),
                    limitAmountPaise = if (o.has("limitAmountPaise")) o.optLong("limitAmountPaise", 0L).coerceAtLeast(0L) else Money.toPaise(Money.sanitize(o.getDouble("limitAmount")).coerceAtLeast(0.0))
                )
            )
        }

        val gArr = root.optJSONArray("goals") ?: JSONArray()
        val parsedGoals = mutableListOf<GoalEntity>()
        for (i in 0 until gArr.length()) {
            val o = gArr.getJSONObject(i)
            parsedGoals.add(
                GoalEntity(
                    id = o.optLong("id", 0L),
                    name = o.getString("name"),
                    targetAmount = Money.sanitize(o.getDouble("targetAmount")).coerceAtLeast(0.0),
                    savedAmount = Money.sanitize(o.optDouble("savedAmount", 0.0)).coerceAtLeast(0.0),
                    colorHex = o.optLong("colorHex", 0xFF3B82F6L),
                    targetAmountPaise = if (o.has("targetAmountPaise")) o.optLong("targetAmountPaise", 0L).coerceAtLeast(0L) else Money.toPaise(Money.sanitize(o.getDouble("targetAmount")).coerceAtLeast(0.0)),
                    savedAmountPaise = if (o.has("savedAmountPaise")) o.optLong("savedAmountPaise", 0L).coerceAtLeast(0L) else Money.toPaise(Money.sanitize(o.optDouble("savedAmount", 0.0)).coerceAtLeast(0.0))
                )
            )
        }

        val hasCategoriesKey = root.has("categories")
        val existingCats = if (!hasCategoriesKey && parsedCats.isEmpty()) dao.getCategoriesOnce() else emptyList()
        val effectiveCats = resolveRestoreCategories(hasCategoriesKey, parsedWallets, parsedCats, existingCats)

        val validCatIds = effectiveCats.map { it.id }.toSet()
        val aArr = root.optJSONArray("associatedTitles") ?: JSONArray()
        val parsedAssoc = mutableListOf<AssociatedTitleEntity>()
        for (i in 0 until aArr.length()) {
            val o = aArr.getJSONObject(i)
            val catId = o.optLong("categoryId", -1L)
            val t = o.optString("title", "").trim()
            if (t.isNotBlank() && catId in validCatIds) {
                parsedAssoc.add(
                    AssociatedTitleEntity(
                        id = o.optLong("id", 0L),
                        title = t,
                        categoryId = catId,
                        isExactMatch = o.optBoolean("isExactMatch", false)
                    )
                )
            }
        }

        val validWalletIds = parsedWallets.map { it.id }.toSet()
        val fallbackWalletId = parsedWallets.firstOrNull()?.id ?: 1L
        val fallbackCatId = effectiveCats.firstOrNull()?.id ?: 1L

        val validatedTxs = parsedTxs.map { tx ->
            tx.copy(
                walletId = if (tx.walletId in validWalletIds) tx.walletId else fallbackWalletId,
                toWalletId = tx.toWalletId?.takeIf { it in validWalletIds },
                categoryId = if (tx.categoryId in validCatIds) tx.categoryId else fallbackCatId
            )
        }
        val validatedBudgets = parsedBudgets.map { b ->
            b.copy(
                walletId = b.walletId?.takeIf { it in validWalletIds },
                categoryId = b.categoryId?.takeIf { it in validCatIds }
            )
        }

        val vArr = root.optJSONArray("vaultOrders") ?: JSONArray()
        val parsedVaultOrders = mutableListOf<VaultOrderEntity>()
        for (i in 0 until vArr.length()) {
            val o = vArr.getJSONObject(i)
            val canonId = o.optString("canonicalId", "").trim()
            if (canonId.isNotBlank()) {
                parsedVaultOrders.add(
                    VaultOrderEntity(
                        canonicalId = canonId,
                        rawId = o.optString("rawId", canonId),
                        platform = o.optString("platform", "Swiggy"),
                        restaurant = o.optString("restaurant", ""),
                        amountPaise = o.optLong("amountPaise", 0L).coerceAtLeast(0L),
                        dateMillis = o.optLong("dateMillis", 0L),
                        itemsSummary = o.optString("itemsSummary", ""),
                        status = o.optString("status", "Delivered"),
                        district = o.optString("district", ""),
                        hasValidDate = o.optBoolean("hasValidDate", true),
                        hasTimeComponent = o.optBoolean("hasTimeComponent", true),
                        capturedAtMillis = o.optLong("capturedAtMillis", System.currentTimeMillis())
                    )
                )
            }
        }

        // Retain a local pre-restore rollback snapshot before mutating Room tables
        if (context != null) {
            runCatching {
                val rollbackJson = exportFullBackupJson(dao, context, db, writeShadow = false)
                AtomicShadowBackup.writeAtomic(context, "pre_restore_rollback", rollbackJson)
            }
        }

        db.withTransaction {
            dao.clearAssociatedTitles()
            dao.clearTransactions()
            dao.clearBudgets()
            dao.clearGoals()
            if (hasCategoriesKey || parsedCats.isNotEmpty()) {
                dao.clearCategories()
            }
            dao.clearWallets()

            parsedWallets.forEach { dao.insertWallet(it) }
            if (hasCategoriesKey || parsedCats.isNotEmpty()) {
                effectiveCats.forEach { dao.insertCategory(it) }
            }
            if (validatedTxs.isNotEmpty()) validatedTxs.chunked(500).forEach { dao.insertTransactions(it) }
            validatedBudgets.forEach { dao.insertBudget(it) }
            parsedGoals.forEach { dao.insertGoal(it) }
            if (parsedAssoc.isNotEmpty()) dao.insertAssociatedTitles(parsedAssoc)
            if (root.has("vaultOrders")) {
                dao.clearVaultOrders()
                if (parsedVaultOrders.isNotEmpty()) {
                    parsedVaultOrders.chunked(400).forEach { dao.upsertVaultOrders(it) }
                }
            }
        }
        if (context != null) {
            if (root.has("weightTracker")) {
                val wtObj = root.optJSONObject("weightTracker")
                if (wtObj != null) {
                    runCatching { WeightTrackerStore.importSnapshotJsonSuspend(context, wtObj.toString()) }
                        .onFailure { AppLogger.warn("WeightTracker restore failed: ${it.message}", tag = "Restore") }
                }
            }
            if (root.has("recurringBills")) {
                val rbArr = root.optJSONArray("recurringBills")
                if (rbArr != null) {
                    runCatching {
                        val parsedBills = RecurringBillsStore.parseBillsJson(rbArr.toString())
                        RecurringBillsStore.saveBillsSuspend(context, parsedBills)
                    }.onFailure { AppLogger.warn("RecurringBills restore failed: ${it.message}", tag = "Restore") }
                }
            }
            if (root.has("splitBills")) {
                val sbArr = root.optJSONArray("splitBills")
                if (sbArr != null) {
                    runCatching {
                        val parsedGroups = SplitBillsStore.parseGroupsJson(sbArr.toString())
                        SplitBillsStore.replaceAllGroupsSuspend(context, parsedGroups)
                    }.onFailure { AppLogger.warn("SplitBills restore failed: ${it.message}", tag = "Restore") }
                }
            }
            if (root.has("debtManager")) {
                val dmArr = root.optJSONArray("debtManager")
                if (dmArr != null) {
                    runCatching { DebtManagerStore.importPeopleJsonArray(context, dmArr) }
                        .onFailure { AppLogger.warn("DebtManager restore failed: ${it.message}", tag = "Restore") }
                }
            }
            if (root.has("mileage")) {
                val mObj = root.optJSONObject("mileage")
                if (mObj != null) {
                    runCatching { MileageStore.importSnapshotJsonSuspend(context, mObj.toString()) }
                        .onFailure { AppLogger.warn("Mileage restore failed: ${it.message}", tag = "Restore") }
                }
            }
            if (root.has("businessKhataInventory")) {
                val khObj = root.optJSONObject("businessKhataInventory")
                if (khObj != null) {
                    runCatching {
                        val parsedKhata = BusinessKhataAndInventoryStore.fromJson(khObj.toString())
                        BusinessKhataAndInventoryStore.save(context, parsedKhata)
                    }.onFailure { AppLogger.warn("Khata/Inventory restore failed: ${it.message}", tag = "Restore") }
                }
            }
            SecondaryStoresBackupHelper.restoreAllFrom(context, root)
        }
        return parsedTxs.size
    }

    private fun escape(s: String): String {
        val safe = if (s.isNotEmpty() && s[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) "'$s" else s
        return if (safe.contains(",") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r")) {
            "\"" + safe.replace("\"", "\"\"") + "\""
        } else safe
    }

    private fun unescapeFormula(raw: String?): String {
        val s = raw.orEmpty()
        return if (s.length >= 2 && s[0] == '\'' && s[1] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            s.substring(1)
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
            val dateStr = DateTimeFormatters.formatSqlTimestamp(tx.dateMillis)
            val walletName = wallets[tx.walletId]?.name ?: "Personal"
            val toWalletName = tx.toWalletId?.let { wallets[it]?.name } ?: ""
            val cat = categories[tx.categoryId]
            val parentName = cat?.parentCategoryId?.let { categories[it]?.name }
            val catLabel = if (parentName != null) "$parentName > ${cat.name}" else (cat?.name ?: "Other")
            val formattedAmt = String.format(Locale.US, "%.2f", Money.fromPaise(tx.effectiveAmountPaise))
            sb.append(
                listOf(dateStr, tx.type, walletName, toWalletName, catLabel, tx.title, formattedAmt, tx.isPaid.toString(), tx.note)
                    .joinToString(",") { escape(it) }
            ).append("\n")
        }
        return sb.toString()
    }

    fun parseCsvToTransactions(
        csvText: String,
        targetWalletId: Long,
        categories: List<CategoryEntity>,
        wallets: List<WalletEntity> = emptyList(),
        existingTransactions: List<TransactionEntity> = emptyList()
    ): List<TransactionEntity> {
        val records = parseCsvRecords(csvText).filter { row -> row.any { it.isNotBlank() } }
        if (records.size < 2) return emptyList()

        val header = records.first().map { it.removePrefix("\uFEFF").trim().lowercase() }
        val isOrderVault = header.contains("platform") && header.contains("total paid")

        val walletByName = wallets.associateBy { it.name.trim().lowercase() }
        val validWalletIds = wallets.map { it.id }.toSet()
        val resolvedDefaultWalletId = if (targetWalletId in validWalletIds) targetWalletId
        else wallets.firstOrNull()?.id ?: targetWalletId

        val foodCatId = categories.firstOrNull { it.name.contains("Food Delivery", true) }?.id
            ?: categories.firstOrNull { !it.isIncome }?.id ?: 1L
        val qcomCatId = categories.firstOrNull { it.name.contains("Quick Commerce", true) }?.id ?: foodCatId
        val defaultExpCatId = categories.firstOrNull { !it.isIncome }?.id ?: 1L
        val defaultIncCatId = categories.firstOrNull { it.isIncome }?.id ?: defaultExpCatId

        val existingFingerprints = existingTransactions.map { tx ->
            "${tx.dateMillis / 1000L}|${tx.type}|${tx.walletId}|${tx.toWalletId ?: -1L}|${tx.effectiveAmountPaise}|${tx.title.trim().lowercase()}"
        }.toMutableSet()

        val out = mutableListOf<TransactionEntity>()
        val seenOrderIds = mutableSetOf<String>()

        for (i in 1 until records.size) {
            val cols = records[i]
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
                if (status.contains("cancel") || status.contains("fail") || status.contains("refund") || status.contains("reject")) continue

                val rawOrderId = cols.getOrNull(idIdx)?.trim().orEmpty()
                val orderId = if (rawOrderId.isNotBlank()) rawOrderId else "ROW_$i"
                if (!seenOrderIds.add(orderId)) continue

                val amount = cols.getOrNull(totalIdx)?.replace(Regex("[^0-9.]"), "")?.toDoubleOrNull() ?: continue
                if (amount <= 0) continue

                val parsedDate = parseStrictDateOrNull(cols.getOrNull(dateIdx)) ?: continue
                val platform = cols.getOrNull(pIdx)?.trim()?.lowercase().orEmpty()
                val merchant = unescapeFormula(cols.getOrNull(merchIdx)).ifBlank { platform.replaceFirstChar { it.uppercase() } }
                val note = unescapeFormula(cols.getOrNull(itemsIdx))
                val isQCom = platform in listOf("zepto", "blinkit", "instamart", "flipkart_minutes", "amazon_now")
                val cleanAmt = Money.sanitize(amount)
                if (!Money.isValidAmount(cleanAmt)) continue

                val candidate = TransactionEntity(
                    walletId = resolvedDefaultWalletId,
                    categoryId = if (isQCom) qcomCatId else foodCatId,
                    title = merchant,
                    note = if (note.isNotBlank()) "[$platform] $note" else "Imported from $platform",
                    amount = cleanAmt,
                    type = TxType.EXPENSE,
                    dateMillis = parsedDate,
                    isPaid = true,
                    sourceOrderId = "CSV_$orderId"
                )
                val fp = "${candidate.dateMillis / 1000L}|${candidate.type}|${candidate.walletId}|-1|${candidate.effectiveAmountPaise}|${candidate.title.trim().lowercase()}"
                if (fp in existingFingerprints) continue
                existingFingerprints.add(fp)
                out.add(candidate)
            } else {
                val dateIdx = header.indexOfFirst { it.contains("date") }.takeIf { it >= 0 } ?: 0
                val typeIdx = header.indexOfFirst { it == "type" || it.contains("type") }.takeIf { it >= 0 } ?: 1
                val walletIdx = header.indexOfFirst { it == "wallet" || it == "fromwallet" || it == "from_wallet" }.takeIf { it >= 0 } ?: -1
                val toWalletIdx = header.indexOfFirst { it == "towallet" || it == "to_wallet" }.takeIf { it >= 0 } ?: -1
                val catIdx = header.indexOfFirst { it.contains("cat") }.takeIf { it >= 0 } ?: 4
                val titleIdx = header.indexOfFirst { it.contains("title") || it.contains("name") }.takeIf { it >= 0 } ?: 5
                val amtIdx = header.indexOfFirst { it.contains("amount") || it.contains("total") }.takeIf { it >= 0 } ?: 6
                val paidIdx = header.indexOfFirst { it == "paid" || it == "ispaid" || it == "status" }.takeIf { it >= 0 } ?: -1
                val noteIdx = header.indexOfFirst { it.contains("note") }.takeIf { it >= 0 } ?: 8

                val rawAmtStr = unescapeFormula(cols.getOrNull(amtIdx)).trim()
                val rawAmt = rawAmtStr.toDoubleOrNull()
                    ?: rawAmtStr.replace(Regex("[^0-9.eE+-]"), "").toDoubleOrNull()
                    ?: continue
                val cleanAmt = Money.sanitize(kotlin.math.abs(rawAmt))
                if (!Money.isValidAmount(cleanAmt)) continue
                val parsedDate = parseStrictDateOrNull(cols.getOrNull(dateIdx)) ?: continue
                val type = cols.getOrNull(typeIdx)?.trim()?.uppercase()?.takeIf {
                    it in listOf(TxType.EXPENSE, TxType.INCOME, TxType.TRANSFER, TxType.BORROWED, TxType.LENT)
                } ?: if (rawAmt < 0) TxType.EXPENSE else TxType.INCOME

                val rowWalletId = unescapeFormula(cols.getOrNull(walletIdx)).trim().lowercase().let { wName ->
                    walletByName[wName]?.id
                } ?: resolvedDefaultWalletId

                val rowToWalletId: Long? = if (type == TxType.TRANSFER) {
                    val namedDest = unescapeFormula(cols.getOrNull(toWalletIdx)).trim().lowercase().let { wName ->
                        walletByName[wName]?.id
                    }
                    namedDest ?: wallets.firstOrNull { it.id != rowWalletId }?.id
                } else null

                val rawCat = unescapeFormula(cols.getOrNull(catIdx)).trim()
                val matchedCat = resolveCsvCategoryId(rawCat, categories, if (type == TxType.INCOME) defaultIncCatId else defaultExpCatId)

                val paidVal = if (paidIdx >= 0) {
                    val pStr = cols.getOrNull(paidIdx)?.trim()?.lowercase().orEmpty()
                    pStr == "true" || pStr == "1" || pStr == "yes" || pStr == "paid"
                } else true

                val cleanTitle = unescapeFormula(cols.getOrNull(titleIdx)).ifBlank {
                    if (type == TxType.TRANSFER) "Wallet Transfer" else "Imported Transaction"
                }

                val candidate = TransactionEntity(
                    walletId = rowWalletId,
                    toWalletId = rowToWalletId,
                    categoryId = matchedCat,
                    title = cleanTitle,
                    note = unescapeFormula(cols.getOrNull(noteIdx)),
                    amount = cleanAmt,
                    type = type,
                    dateMillis = parsedDate,
                    isPaid = paidVal
                )
                val fp = "${candidate.dateMillis / 1000L}|${candidate.type}|${candidate.walletId}|${candidate.toWalletId ?: -1L}|${candidate.effectiveAmountPaise}|${candidate.title.trim().lowercase()}"
                if (fp in existingFingerprints) continue
                existingFingerprints.add(fp)
                out.add(candidate)
            }
        }
        return out
    }


    internal fun resolveCsvCategoryId(
        rawCat: String,
        categories: List<CategoryEntity>,
        fallbackId: Long
    ): Long {
        if (rawCat.isBlank()) return fallbackId
        val byId = categories.associateBy { it.id }
        val sep = when {
            rawCat.contains(">") -> ">"
            rawCat.contains("–") -> "–"
            else -> null
        }
        if (sep != null) {
            val parentName = rawCat.substringBefore(sep).trim()
            val childName = rawCat.substringAfter(sep).trim()
            // 1. Exact scoped parent + child match (prevents "Gifts > Dress" vs "Shopping > Dress" collision)
            val exactScoped = categories.firstOrNull { cat ->
                cat.name.equals(childName, ignoreCase = true) &&
                    cat.parentCategoryId != null &&
                    byId[cat.parentCategoryId]?.name.equals(parentName, ignoreCase = true)
            }
            if (exactScoped != null) return exactScoped.id
            // 2. Fallback to exact parent category if child doesn't exist yet
            val parentMatch = categories.firstOrNull {
                it.parentCategoryId == null && it.name.equals(parentName, ignoreCase = true)
            }
            if (parentMatch != null) return parentMatch.id
            // 3. Fallback to child name only if unambiguous
            val childMatches = categories.filter { it.name.equals(childName, ignoreCase = true) }
            if (childMatches.size == 1) return childMatches.first().id
            return fallbackId
        }
        // Unscoped name: prefer top-level category before child category
        return categories.firstOrNull { it.parentCategoryId == null && it.name.equals(rawCat, ignoreCase = true) }?.id
            ?: categories.firstOrNull { it.name.equals(rawCat, ignoreCase = true) }?.id
            ?: fallbackId
    }

    fun parseStrictDateOrNull(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val s = raw.trim().replace(Regex("\\s+"), " ")
        val zone = ZoneId.systemDefault()
        val dateTimePatterns = listOf(
            "uuuu-MM-dd HH:mm:ss",
            "uuuu-MM-dd HH:mm",
            "dd/MM/uuuu HH:mm:ss",
            "MM/dd/uuuu HH:mm:ss",
            "dd MMM uuuu, hh:mm a",
            "d MMM uuuu, h:mm a"
        )
        for (pattern in dateTimePatterns) {
            try {
                val dtf = DateTimeFormatterBuilder()
                    .parseCaseInsensitive()
                    .appendPattern(pattern)
                    .toFormatter(Locale.US)
                    .withResolverStyle(ResolverStyle.STRICT)
                val ldt = LocalDateTime.parse(s, dtf)
                return ldt.atZone(zone).toInstant().toEpochMilli()
            } catch (_: DateTimeParseException) {
                continue
            }
        }
        val dateOnlyPatterns = listOf(
            "uuuu-MM-dd",
            "dd/MM/uuuu",
            "MM/dd/uuuu",
            "dd MMM uuuu",
            "d MMM uuuu"
        )
        for (pattern in dateOnlyPatterns) {
            try {
                val dtf = DateTimeFormatterBuilder()
                    .parseCaseInsensitive()
                    .appendPattern(pattern)
                    .toFormatter(Locale.US)
                    .withResolverStyle(ResolverStyle.STRICT)
                val ld = LocalDate.parse(s, dtf)
                return ld.atStartOfDay(zone).toInstant().toEpochMilli()
            } catch (_: DateTimeParseException) {
                continue
            }
        }
        return null
    }

    fun parseCsvRecords(csvText: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val curField = StringBuilder()
        var inQuotes = false
        var i = 0
        val quote = 34.toChar()
        val comma = 44.toChar()
        val cr = 13.toChar()
        val lf = 10.toChar()
        while (i < csvText.length) {
            val c = csvText[i]
            if (inQuotes) {
                if (c == quote) {
                    if (i + 1 < csvText.length && csvText[i + 1] == quote) {
                        curField.append(quote)
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    curField.append(c)
                }
            } else {
                when (c) {
                    quote -> inQuotes = true
                    comma -> {
                        currentRow.add(curField.toString())
                        curField.clear()
                    }
                    cr -> {
                        if (i + 1 < csvText.length && csvText[i + 1] == lf) i++
                        currentRow.add(curField.toString())
                        curField.clear()
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    lf -> {
                        currentRow.add(curField.toString())
                        curField.clear()
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    else -> curField.append(c)
                }
            }
            i++
        }
        if (curField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(curField.toString())
            rows.add(currentRow)
        }
        return rows
    }
}
