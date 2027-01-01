package com.ledgekit.app.data

import android.content.Context
import androidx.room.withTransaction
import com.ledgekit.app.BuildConfig
import com.ledgekit.app.security.SecurePrefsHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.util.Base64
import java.util.Locale
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToLong

data class SplitExpenseItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val amount: Double,
    val paidBy: String,
    val splitAmong: List<String>,
    val customShares: Map<String, Double> = emptyMap(),
    val dateMillis: Long = System.currentTimeMillis(),
    val note: String = ""
)

data class SplitSettlementRecord(
    val id: String = UUID.randomUUID().toString(),
    val fromMember: String,
    val toMember: String,
    val amount: Double,
    val dateMillis: Long = System.currentTimeMillis(),
    val loggedToWallet: Boolean = false
)

data class SplitGroup(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val members: List<String> = listOf("You"),
    val upiId: String = "",
    val expenses: List<SplitExpenseItem> = emptyList(),
    val settlements: List<SplitSettlementRecord> = emptyList(),
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class MemberBalance(
    val name: String,
    val totalPaid: Double,
    val totalShare: Double,
    val netBalance: Double // positive = owed money, negative = owes money
)

data class SuggestedTransfer(
    val from: String,
    val to: String,
    val amount: Double
)

data class SplitGroupSummary(
    val totalSpend: Double,
    val memberBalances: List<MemberBalance>,
    val suggestedTransfers: List<SuggestedTransfer>,
    val yourNetBalance: Double
)

data class SplitMemberInsight(
    val name: String,
    val totalPaid: Double,
    val totalShare: Double,
    val netBalance: Double,
    val paidCount: Int,
    val paidPct: Double,
    val sharePct: Double
)

data class SplitDaySpend(
    val dayKey: String,
    val label: String,
    val amount: Double,
    val count: Int
)

data class SplitPatternStat(
    val label: String,
    val count: Int,
    val amount: Double
)

data class SplitGroupInsights(
    val totalSpend: Double,
    val expenseCount: Int,
    val avgPerExpense: Double,
    val avgPerMember: Double,
    val largestExpense: SplitExpenseItem?,
    val smallestExpense: SplitExpenseItem?,
    val topExpenses: List<SplitExpenseItem>,
    val memberInsights: List<SplitMemberInsight>,
    val topPayer: SplitMemberInsight?,
    val highestShareMember: SplitMemberInsight?,
    val dailySpend: List<SplitDaySpend>,
    val splitPatterns: List<SplitPatternStat>,
    val settledAmount: Double,
    val settlementCount: Int,
    val remainingDebt: Double,
    val settlementProgressPct: Int
)

object SplitBillsStore {
    private const val PREFS_NAME = "ledgekit_split_bills_v1"
    private const val KEY_GROUPS = "split_groups_json"
    private const val KEY_ROOM_MIGRATED = "room_migrated_v11"
    private const val KEY_VIEWER_BASE_URL = "split_viewer_base_url"
    val DEFAULT_VIEWER_BASE_URL: String = BuildConfig.SPLIT_VIEWER_BASE_URL
    private const val LEGACY_PLACEHOLDER_VIEWER_URL = "https://ledgekit.github.io/ledgekit-gitrepo/split.html"

    private val migrationMutex = Mutex()
    @Volatile
    private var migratedInProcess = false

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getViewerBaseUrl(context: Context): String {
        val saved = prefs(context).getString(KEY_VIEWER_BASE_URL, null)?.trim()
        if (saved.isNullOrBlank() || saved.equals(LEGACY_PLACEHOLDER_VIEWER_URL, ignoreCase = true)) {
            return DEFAULT_VIEWER_BASE_URL
        }
        return saved
    }

    fun setViewerBaseUrl(context: Context, url: String) {
        prefs(context).edit().putString(KEY_VIEWER_BASE_URL, url.trim()).apply()
    }

    private fun encodeStringList(items: List<String>): String =
        JSONArray().apply { items.forEach { put(it) } }.toString()

    private fun decodeStringList(raw: String): List<String> = runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i).trim()
                if (s.isNotBlank()) add(s)
            }
        }
    }.getOrDefault(emptyList())

    private fun encodeCustomShares(map: Map<String, Double>): String =
        JSONObject().apply { map.forEach { (k, v) -> put(k, v) } }.toString()

    private fun decodeCustomShares(raw: String): Map<String, Double> = runCatching {
        val obj = JSONObject(raw)
        val out = linkedMapOf<String, Double>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out[k] = obj.optDouble(k, 0.0)
        }
        out
    }.getOrDefault(emptyMap())

    private suspend fun upsertGroupInTx(db: AppDatabase, group: SplitGroup) {
        val dao = db.secondaryDao()
        db.withTransaction {
            dao.upsertSplitGroup(
                SplitGroupEntity(
                    id = group.id,
                    name = group.name,
                    membersJson = encodeStringList(group.members),
                    upiId = group.upiId,
                    createdAtMillis = group.createdAtMillis
                )
            )
            dao.deleteSplitExpensesForGroup(group.id)
            if (group.expenses.isNotEmpty()) {
                dao.upsertSplitExpenses(
                    group.expenses.map { e ->
                        SplitExpenseEntity(
                            id = e.id,
                            groupId = group.id,
                            title = e.title,
                            amount = e.amount,
                            paidBy = e.paidBy,
                            splitAmongJson = encodeStringList(e.splitAmong),
                            customSharesJson = encodeCustomShares(e.customShares),
                            dateMillis = e.dateMillis,
                            note = e.note
                        )
                    }
                )
            }
            dao.deleteSplitSettlementsForGroup(group.id)
            if (group.settlements.isNotEmpty()) {
                dao.upsertSplitSettlements(
                    group.settlements.map { s ->
                        SplitSettlementEntity(
                            id = s.id,
                            groupId = group.id,
                            fromMember = s.fromMember,
                            toMember = s.toMember,
                            amount = s.amount,
                            dateMillis = s.dateMillis,
                            loggedToWallet = s.loggedToWallet
                        )
                    }
                )
            }
        }
    }

    private suspend fun readAllGroupsFromRoom(dao: SecondaryDao): List<SplitGroup> {
        val groups = dao.getSplitGroups()
        if (groups.isEmpty()) return emptyList()
        val expensesByGroup = dao.getAllSplitExpenses().groupBy { it.groupId }
        val settlementsByGroup = dao.getAllSplitSettlements().groupBy { it.groupId }
        return groups.map { g ->
            SplitGroup(
                id = g.id,
                name = g.name,
                members = decodeStringList(g.membersJson).ifEmpty { listOf("You") },
                upiId = g.upiId,
                expenses = (expensesByGroup[g.id] ?: emptyList()).map { e ->
                    SplitExpenseItem(
                        id = e.id,
                        title = e.title,
                        amount = e.amount,
                        paidBy = e.paidBy,
                        splitAmong = decodeStringList(e.splitAmongJson),
                        customShares = decodeCustomShares(e.customSharesJson),
                        dateMillis = e.dateMillis,
                        note = e.note
                    )
                },
                settlements = (settlementsByGroup[g.id] ?: emptyList()).map { s ->
                    SplitSettlementRecord(
                        id = s.id,
                        fromMember = s.fromMember,
                        toMember = s.toMember,
                        amount = s.amount,
                        dateMillis = s.dateMillis,
                        loggedToWallet = s.loggedToWallet
                    )
                },
                createdAtMillis = g.createdAtMillis
            )
        }
    }

    suspend fun ensureMigratedToRoomSuspend(context: Context) {
        if (migratedInProcess) return
        val appCtx = context.applicationContext
        migrationMutex.withLock {
            if (migratedInProcess) return
            withContext(Dispatchers.IO) {
                val p = prefs(appCtx)
                if (p.getBoolean(KEY_ROOM_MIGRATED, false)) {
                    migratedInProcess = true
                    return@withContext
                }
                val db = AppDatabase.getInstance(appCtx)
                val dao = db.secondaryDao()
                val legacyRaw = SecurePrefsHelper.getString(p, KEY_GROUPS, null)
                if (!legacyRaw.isNullOrBlank() && dao.countSplitGroups() == 0) {
                    val legacyGroups = parseGroupsJson(legacyRaw)
                    legacyGroups.forEach { upsertGroupInTx(db, it) }
                }
                p.edit().putBoolean(KEY_ROOM_MIGRATED, true).remove(KEY_GROUPS).apply()
                migratedInProcess = true
            }
        }
    }

    suspend fun loadGroupsSuspend(context: Context): List<SplitGroup> {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        return withContext(Dispatchers.IO) {
            readAllGroupsFromRoom(AppDatabase.getInstance(appCtx).secondaryDao())
        }
    }

    suspend fun upsertGroupSuspend(context: Context, group: SplitGroup): List<SplitGroup> {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        return withContext(Dispatchers.IO) {
            val db = AppDatabase.getInstance(appCtx)
            upsertGroupInTx(db, group)
            SplitLiveSyncClient.syncGroupIfLiveEnabled(appCtx, group)
            readAllGroupsFromRoom(db.secondaryDao())
        }
    }

    suspend fun replaceAllGroupsSuspend(context: Context, groups: List<SplitGroup>) {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        withContext(Dispatchers.IO) {
            val db = AppDatabase.getInstance(appCtx)
            db.withTransaction {
                db.secondaryDao().clearSplitGroups()
                groups.forEach { upsertGroupInTx(db, it) }
            }
        }
    }

        suspend fun deleteGroupSuspend(context: Context, groupId: String): List<SplitGroup> {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        return withContext(Dispatchers.IO) {
            val dao = AppDatabase.getInstance(appCtx).secondaryDao()
            dao.deleteSplitGroupById(groupId)
            readAllGroupsFromRoom(dao)
        }
    }

    fun computeSummary(group: SplitGroup): SplitGroupSummary {
        val allMembers = linkedSetOf<String>()
        group.members.forEach { if (it.isNotBlank()) allMembers.add(it.trim()) }
        group.expenses.forEach { e ->
            if (e.paidBy.isNotBlank()) allMembers.add(e.paidBy.trim())
            e.splitAmong.forEach { m -> if (m.isNotBlank()) allMembers.add(m.trim()) }
            e.customShares.keys.forEach { m -> if (m.isNotBlank()) allMembers.add(m.trim()) }
        }
        group.settlements.forEach { s ->
            if (s.fromMember.isNotBlank()) allMembers.add(s.fromMember.trim())
            if (s.toMember.isNotBlank()) allMembers.add(s.toMember.trim())
        }

        val paidMap = mutableMapOf<String, Double>()
        val shareMap = mutableMapOf<String, Double>()
        val netMap = mutableMapOf<String, Double>()
        allMembers.forEach { m ->
            paidMap[m] = 0.0
            shareMap[m] = 0.0
            netMap[m] = 0.0
        }

        var totalSpend = 0.0
        for (e in group.expenses) {
            if (e.amount <= 0.0) continue
            totalSpend += e.amount
            val payer = e.paidBy.trim()
            if (payer.isNotBlank()) {
                paidMap[payer] = (paidMap[payer] ?: 0.0) + e.amount
                netMap[payer] = (netMap[payer] ?: 0.0) + e.amount
            }

            if (e.customShares.isNotEmpty()) {
                val customSum = e.customShares.values.sum()
                val scale = if (customSum > 0.0) e.amount / customSum else 1.0
                e.customShares.forEach { (rawMember, share) ->
                    val member = rawMember.trim()
                    if (member.isNotBlank()) {
                        val normalized = share * scale
                        shareMap[member] = (shareMap[member] ?: 0.0) + normalized
                        netMap[member] = (netMap[member] ?: 0.0) - normalized
                    }
                }
            } else {
                val targets = e.splitAmong.map { it.trim() }.filter { it.isNotBlank() }.ifEmpty { allMembers.toList() }
                if (targets.isNotEmpty()) {
                    val perPerson = e.amount / targets.size.toDouble()
                    targets.forEach { member ->
                        shareMap[member] = (shareMap[member] ?: 0.0) + perPerson
                        netMap[member] = (netMap[member] ?: 0.0) - perPerson
                    }
                }
            }
        }

        // Apply recorded settlements: if A pays B ₹X, A's net goes +X and B's net goes -X
        for (s in group.settlements) {
            if (s.amount <= 0.0) continue
            val from = s.fromMember.trim()
            val to = s.toMember.trim()
            if (from.isNotBlank()) netMap[from] = (netMap[from] ?: 0.0) + s.amount
            if (to.isNotBlank()) netMap[to] = (netMap[to] ?: 0.0) - s.amount
        }

        val memberBalances = allMembers.map { m ->
            MemberBalance(
                name = m,
                totalPaid = round2(paidMap[m] ?: 0.0),
                totalShare = round2(shareMap[m] ?: 0.0),
                netBalance = round2(netMap[m] ?: 0.0)
            )
        }

        // Greedy minimal transfer matching
        val debtors = memberBalances
            .filter { it.netBalance < -0.5 }
            .map { it.name to abs(it.netBalance) }
            .sortedByDescending { it.second }
            .toMutableList()
        val creditors = memberBalances
            .filter { it.netBalance > 0.5 }
            .map { it.name to it.netBalance }
            .sortedByDescending { it.second }
            .toMutableList()

        val transfers = mutableListOf<SuggestedTransfer>()
        var di = 0
        var ci = 0
        while (di < debtors.size && ci < creditors.size) {
            val (debtor, debtAmt) = debtors[di]
            val (creditor, credAmt) = creditors[ci]
            val pay = round2(min(debtAmt, credAmt))
            if (pay >= 0.5) {
                transfers.add(SuggestedTransfer(from = debtor, to = creditor, amount = pay))
            }
            val remDebt = round2(debtAmt - pay)
            val remCred = round2(credAmt - pay)
            if (remDebt < 0.5) di++ else debtors[di] = debtor to remDebt
            if (remCred < 0.5) ci++ else creditors[ci] = creditor to remCred
        }

        val yourNet = memberBalances.firstOrNull { it.name.equals("You", ignoreCase = true) }?.netBalance ?: 0.0
        return SplitGroupSummary(
            totalSpend = round2(totalSpend),
            memberBalances = memberBalances,
            suggestedTransfers = transfers,
            yourNetBalance = yourNet
        )
    }

    fun computeInsights(
        group: SplitGroup,
        summary: SplitGroupSummary = computeSummary(group)
    ): SplitGroupInsights {
        val validExpenses = group.expenses.filter { it.amount > 0.0 }
        val totalSpend = summary.totalSpend
        val expenseCount = validExpenses.size
        val memberCount = summary.memberBalances.size.coerceAtLeast(1)
        val avgPerExpense = if (expenseCount > 0) round2(totalSpend / expenseCount) else 0.0
        val avgPerMember = if (totalSpend > 0.0) round2(totalSpend / memberCount) else 0.0

        val sortedByAmount = validExpenses.sortedByDescending { it.amount }
        val largestExpense = sortedByAmount.firstOrNull()
        val smallestExpense = sortedByAmount.lastOrNull()
        val topExpenses = sortedByAmount.take(5)

        val paidCountMap = validExpenses.groupingBy { it.paidBy.trim() }.eachCount()
        val memberInsights = summary.memberBalances
            .map { mb ->
                val paidPct = if (totalSpend > 0.0) (mb.totalPaid / totalSpend) * 100.0 else 0.0
                val sharePct = if (totalSpend > 0.0) (mb.totalShare / totalSpend) * 100.0 else 0.0
                SplitMemberInsight(
                    name = mb.name,
                    totalPaid = mb.totalPaid,
                    totalShare = mb.totalShare,
                    netBalance = mb.netBalance,
                    paidCount = paidCountMap[mb.name] ?: 0,
                    paidPct = round2(paidPct),
                    sharePct = round2(sharePct)
                )
            }
            .sortedByDescending { it.totalPaid }

        val topPayer = memberInsights.maxByOrNull { it.totalPaid }?.takeIf { it.totalPaid > 0.0 }
        val highestShareMember = memberInsights.maxByOrNull { it.totalShare }?.takeIf { it.totalShare > 0.0 }

        val dailySpend = validExpenses
            .groupBy { DateTimeFormatters.formatIsoDate(it.dateMillis) }
            .entries
            .sortedByDescending { it.key }
            .map { (dayKey, items) ->
                val firstMs = items.first().dateMillis
                SplitDaySpend(
                    dayKey = dayKey,
                    label = DateTimeFormatters.formatDayMonth(firstMs),
                    amount = round2(items.sumOf { it.amount }),
                    count = items.size
                )
            }

        val equalShared = validExpenses.filter { it.customShares.isEmpty() && it.splitAmong.size > 1 }
        val personal = validExpenses.filter { it.customShares.isEmpty() && it.splitAmong.size <= 1 }
        val custom = validExpenses.filter { it.customShares.isNotEmpty() }
        val splitPatterns = buildList {
            if (equalShared.isNotEmpty()) {
                add(SplitPatternStat("Equal Split", equalShared.size, round2(equalShared.sumOf { it.amount })))
            }
            if (personal.isNotEmpty()) {
                add(SplitPatternStat("Personal (1)", personal.size, round2(personal.sumOf { it.amount })))
            }
            if (custom.isNotEmpty()) {
                add(SplitPatternStat("Custom", custom.size, round2(custom.sumOf { it.amount })))
            }
        }

        val settledAmount = round2(group.settlements.filter { it.amount > 0.0 }.sumOf { it.amount })
        val remainingDebt = round2(summary.suggestedTransfers.sumOf { it.amount })
        val totalMovement = settledAmount + remainingDebt
        val settlementProgressPct = when {
            remainingDebt < 0.5 -> 100
            totalMovement > 0.0 -> ((settledAmount / totalMovement) * 100.0).toInt().coerceIn(0, 99)
            else -> 100
        }

        return SplitGroupInsights(
            totalSpend = totalSpend,
            expenseCount = expenseCount,
            avgPerExpense = avgPerExpense,
            avgPerMember = avgPerMember,
            largestExpense = largestExpense,
            smallestExpense = smallestExpense,
            topExpenses = topExpenses,
            memberInsights = memberInsights,
            topPayer = topPayer,
            highestShareMember = highestShareMember,
            dailySpend = dailySpend,
            splitPatterns = splitPatterns,
            settledAmount = settledAmount,
            settlementCount = group.settlements.count { it.amount > 0.0 },
            remainingDebt = remainingDebt,
            settlementProgressPct = settlementProgressPct
        )
    }

    /**
     * Encodes a SplitGroup into a compact URL-safe Base64 string (GZIP-compressed JSON)
     * so it can be shared via https://.../split.html#<payload> or ledgekit://split?d=<payload>
     * with zero backend server required.
     */
    fun encodeSharePayload(group: SplitGroup): String {
        val json = groupToJson(group).toString()
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { gzip ->
            gzip.write(json.toByteArray(Charsets.UTF_8))
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bos.toByteArray())
    }

    private const val MAX_SHARE_PAYLOAD_CHARS = 32_768
    private const val MAX_SHARE_DECOMPRESSED_BYTES = 256 * 1024

    fun decodeSharePayload(payload: String): SplitGroup? {
        return runCatching {
            val cleaned = payload.trim()
                .substringAfter("#")
                .substringAfter("d=")
                .substringBefore("&")
            if (cleaned.isBlank() || cleaned.length > MAX_SHARE_PAYLOAD_CHARS) return null
            val compressed = Base64.getUrlDecoder().decode(cleaned)
            val jsonStr = GZIPInputStream(ByteArrayInputStream(compressed)).use { gz ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                var total = 0
                while (true) {
                    val n = gz.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > MAX_SHARE_DECOMPRESSED_BYTES) {
                        throw IllegalArgumentException("Split link payload exceeds 256 KB safety limit.")
                    }
                    out.write(buf, 0, n)
                }
                out.toString(Charsets.UTF_8.name())
            }
            jsonToGroup(JSONObject(jsonStr))
        }.getOrNull()
    }

    fun buildWebShareUrl(group: SplitGroup, baseUrl: String): String {
        val cleanBase = baseUrl.trim().ifBlank { DEFAULT_VIEWER_BASE_URL }
        val payload = encodeSharePayload(group)
        return "$cleanBase#$payload"
    }

    fun buildAppDeepLink(group: SplitGroup): String {
        return "ledgekit://split?d=${encodeSharePayload(group)}"
    }

    private val UPI_ID_REGEX = Regex("^[a-zA-Z0-9._-]{2,256}@[a-zA-Z]{2,64}$")

    fun buildUpiPayUrl(upiId: String, payeeName: String, amount: Double, note: String): String? {
        val cleanUpi = upiId.trim()
        if (!UPI_ID_REGEX.matches(cleanUpi)) return null
        val encUpi = cleanUpi
        val encName = URLEncoder.encode(payeeName.ifBlank { "Split Settlement" }, "UTF-8")
            .replace("+", "%20")
        val encNote = URLEncoder.encode(note.take(40), "UTF-8")
            .replace("+", "%20")
        val amtStr = "%.2f".format(Locale.US, amount)
        return "upi://pay?pa=$encUpi&pn=$encName&am=$amtStr&cu=INR&tn=$encNote"
    }

    fun buildWhatsAppShareText(group: SplitGroup, webShareUrl: String, currencySymbol: String = "₹"): String {
        val summary = computeSummary(group)
        val sb = StringBuilder()
        sb.append("🧾 *${group.name}* — Split Bill Summary\n")
        sb.append("Total Spend: ${Money.format(summary.totalSpend, currencySymbol)} (${group.members.size} people)\n\n")
        if (group.expenses.isNotEmpty()) {
            sb.append("*Expenses:*\n")
            group.expenses.take(15).forEach { e ->
                sb.append("• ${e.title}: ${Money.format(e.amount, currencySymbol)} (paid by ${e.paidBy})\n")
            }
            if (group.expenses.size > 15) {
                sb.append("• ...and ${group.expenses.size - 15} more\n")
            }
            sb.append("\n")
        }
        if (summary.suggestedTransfers.isEmpty()) {
            sb.append("✅ All settled! No pending balances.\n")
        } else {
            sb.append("*Who Owes Whom:*\n")
            summary.suggestedTransfers.forEach { t ->
                sb.append("→ ${t.from} pays ${t.to}: ${Money.format(t.amount, currencySymbol)}\n")
            }
        }
        if (group.upiId.isNotBlank()) {
            sb.append("\nUPI ID: ${group.upiId}\n")
        }
        sb.append("\n🔗 View full breakdown:\n$webShareUrl")
        return sb.toString()
    }

    /**
     * Generates a self-contained dark-mode HTML file that works offline in any browser
     * when shared via WhatsApp/Telegram/Email.
     */
    fun buildStandaloneHtmlReport(group: SplitGroup, currencySymbol: String = "₹"): String {
        val summary = computeSummary(group)
        val esc = { s: String ->
            s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;")
        }
        val transfersHtml = if (summary.suggestedTransfers.isEmpty()) {
            "<div class='settled'>✅ All settled! Everyone is square.</div>"
        } else {
            summary.suggestedTransfers.joinToString("") { t ->
                val upiBtn = if (group.upiId.isNotBlank() && t.to.equals("You", ignoreCase = true)) {
                    val upiUrl = buildUpiPayUrl(group.upiId, group.name, t.amount, "${group.name} split")
                    if (upiUrl != null) "<a class='upi-btn' href='${esc(upiUrl)}'>Pay ${esc(Money.format(t.amount, currencySymbol))} via UPI</a>" else ""
                } else ""
                "<div class='transfer-row'><div><strong>${esc(t.from)}</strong> → <strong>${esc(t.to)}</strong></div><div class='amt'>${esc(Money.format(t.amount, currencySymbol))} $upiBtn</div></div>"
            }
        }
        val expensesHtml = group.expenses.joinToString("") { e ->
            "<div class='exp-row'><div><div class='exp-title'>${esc(e.title)}</div><div class='exp-sub'>Paid by ${esc(e.paidBy)} • ${DateTimeFormatters.formatDayMonthYear(e.dateMillis)}</div></div><div class='exp-amt'>${esc(Money.format(e.amount, currencySymbol))}</div></div>"
        }
        val balancesHtml = summary.memberBalances.joinToString("") { b ->
            val cls = when {
                b.netBalance > 0.5 -> "pos"
                b.netBalance < -0.5 -> "neg"
                else -> "zero"
            }
            val sign = if (b.netBalance > 0.5) "+" else ""
            "<div class='bal-row'><span>${esc(b.name)} (paid ${esc(Money.format(b.totalPaid, currencySymbol))})</span><span class='$cls'>${sign}${esc(Money.format(b.netBalance, currencySymbol))}</span></div>"
        }

        return """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1" />
<title>${esc(group.name)} — LedgeKit Split</title>
<style>
body{margin:0;padding:18px;background:#0B0D12;color:#F8FAFC;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;}
.wrap{max-width:560px;margin:0 auto;}
.card{background:#151922;border:1px solid #262D40;border-radius:16px;padding:16px;margin-bottom:14px;}
h1{font-size:22px;margin:0 0 6px 0;}
.meta{color:#94A3B8;font-size:13px;}
.total{font-size:28px;font-weight:800;color:#34D399;margin-top:8px;}
h2{font-size:14px;text-transform:uppercase;letter-spacing:.6px;color:#818CF8;margin:0 0 10px 0;}
.transfer-row,.exp-row,.bal-row{display:flex;justify-content:space-between;align-items:center;padding:10px 0;border-bottom:1px solid #1E2433;gap:10px;}
.transfer-row:last-child,.exp-row:last-child,.bal-row:last-child{border-bottom:none;}
.amt,.exp-amt{font-weight:700;color:#F8FAFC;white-space:nowrap;}
.exp-title{font-weight:600;font-size:14px;}
.exp-sub{color:#94A3B8;font-size:12px;margin-top:2px;}
.pos{color:#34D399;font-weight:700;}.neg{color:#FB7185;font-weight:700;}.zero{color:#94A3B8;}
.settled{color:#34D399;font-weight:600;padding:8px 0;}
.upi-btn{display:inline-block;margin-left:8px;padding:4px 10px;border-radius:99px;background:#10B981;color:#052E16;font-size:12px;font-weight:700;text-decoration:none;}
.footer{text-align:center;color:#64748B;font-size:12px;margin-top:16px;}
</style>
</head>
<body>
<div class="wrap">
  <div class="card">
    <h1>🧾 ${esc(group.name)}</h1>
    <div class="meta">${group.members.size} members • ${group.expenses.size} expenses${if (group.upiId.isNotBlank()) " • UPI: ${esc(group.upiId)}" else ""}</div>
    <div class="total">${esc(Money.format(summary.totalSpend, currencySymbol))}</div>
  </div>
  <div class="card">
    <h2>Who Owes Whom</h2>
    $transfersHtml
  </div>
  <div class="card">
    <h2>Member Balances</h2>
    $balancesHtml
  </div>
  <div class="card">
    <h2>Expenses</h2>
    ${expensesHtml.ifBlank { "<div class='meta'>No expenses added yet.</div>" }}
  </div>
  <div class="footer">Shared via LedgeKit • Offline & Private</div>
</div>
</body>
</html>"""
    }

    private fun round2(v: Double): Double = (v * 100.0).roundToLong() / 100.0

    internal fun serializeGroupsJson(groups: List<SplitGroup>): String {
        val arr = JSONArray()
        groups.forEach { arr.put(groupToJson(it)) }
        return arr.toString()
    }

    internal fun parseGroupsJson(raw: String): List<SplitGroup> {
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    add(jsonToGroup(arr.getJSONObject(i)))
                }
            }
        }.getOrDefault(emptyList())
    }

    internal fun groupToJson(g: SplitGroup): JSONObject {
        return JSONObject().apply {
            put("id", g.id)
            put("name", g.name)
            put("upiId", g.upiId)
            put("createdAtMillis", g.createdAtMillis)
            put("members", JSONArray(g.members))
            put("expenses", JSONArray().apply {
                g.expenses.forEach { e ->
                    put(JSONObject().apply {
                        put("id", e.id)
                        put("title", e.title)
                        put("amount", e.amount)
                        put("paidBy", e.paidBy)
                        put("splitAmong", JSONArray(e.splitAmong))
                        put("dateMillis", e.dateMillis)
                        put("note", e.note)
                        if (e.customShares.isNotEmpty()) {
                            put("customShares", JSONObject().apply {
                                e.customShares.forEach { (k, v) -> put(k, v) }
                            })
                        }
                    })
                }
            })
            put("settlements", JSONArray().apply {
                g.settlements.forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id)
                        put("fromMember", s.fromMember)
                        put("toMember", s.toMember)
                        put("amount", s.amount)
                        put("dateMillis", s.dateMillis)
                        put("loggedToWallet", s.loggedToWallet)
                    })
                }
            })
        }
    }

    private fun jsonToGroup(o: JSONObject): SplitGroup {
        val members = buildList {
            val mArr = o.optJSONArray("members")
            if (mArr != null) {
                for (i in 0 until mArr.length()) {
                    val m = mArr.optString(i).trim()
                    if (m.isNotBlank()) add(m)
                }
            }
        }.ifEmpty { listOf("You") }

        val expenses = buildList {
            val eArr = o.optJSONArray("expenses")
            if (eArr != null) {
                for (i in 0 until eArr.length()) {
                    val eo = eArr.getJSONObject(i)
                    val splitAmong = buildList {
                        val sArr = eo.optJSONArray("splitAmong")
                        if (sArr != null) {
                            for (j in 0 until sArr.length()) {
                                val m = sArr.optString(j).trim()
                                if (m.isNotBlank()) add(m)
                            }
                        }
                    }
                    val customShares = mutableMapOf<String, Double>()
                    val csObj = eo.optJSONObject("customShares")
                    if (csObj != null) {
                        val keys = csObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            customShares[k] = csObj.optDouble(k, 0.0)
                        }
                    }
                    add(
                        SplitExpenseItem(
                            id = eo.optString("id", UUID.randomUUID().toString()),
                            title = eo.optString("title", "Expense"),
                            amount = eo.optDouble("amount", 0.0),
                            paidBy = eo.optString("paidBy", members.first()),
                            splitAmong = splitAmong.ifEmpty { members },
                            customShares = customShares,
                            dateMillis = eo.optLong("dateMillis", System.currentTimeMillis()),
                            note = eo.optString("note", "")
                        )
                    )
                }
            }
        }

        val settlements = buildList {
            val sArr = o.optJSONArray("settlements")
            if (sArr != null) {
                for (i in 0 until sArr.length()) {
                    val so = sArr.getJSONObject(i)
                    add(
                        SplitSettlementRecord(
                            id = so.optString("id", UUID.randomUUID().toString()),
                            fromMember = so.optString("fromMember", ""),
                            toMember = so.optString("toMember", ""),
                            amount = so.optDouble("amount", 0.0),
                            dateMillis = so.optLong("dateMillis", System.currentTimeMillis()),
                            loggedToWallet = so.optBoolean("loggedToWallet", false)
                        )
                    )
                }
            }
        }

        return SplitGroup(
            id = o.optString("id", UUID.randomUUID().toString()),
            name = o.optString("name", "Shared Group"),
            members = members,
            upiId = o.optString("upiId", ""),
            expenses = expenses,
            settlements = settlements,
            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis())
        )
    }
}
