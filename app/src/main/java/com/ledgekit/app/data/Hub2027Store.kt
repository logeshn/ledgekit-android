package com.ledgekit.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale

enum class PreferredUpiApp(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val packageName: String?
) {
    BHIM("bhim", "BHIM (Direct)", "BHIM", "in.org.npci.upiapp"),
    PAYTM("paytm", "Paytm (Direct)", "Paytm", "net.one97.paytm"),
    ASK("ask", "Ask Every Time", "UPI", null),
    PHONEPE_COPY("phonepe_copy", "Copy UPI & Open PhonePe", "PhonePe", "com.phonepe.app"),
    GPAY_COPY("gpay_copy", "Copy UPI & Open GPay", "GPay", "com.google.android.apps.nbu.paisa.user");

    val usesCopyAndOpenLauncher: Boolean
        get() = this == PHONEPE_COPY || this == GPAY_COPY

    companion object {
        fun fromId(id: String?): PreferredUpiApp =
            entries.firstOrNull { it.id == id } ?: BHIM
    }
}

data class VaultDepositRecord(
    val dayKey: String,
    val amountInr: Int,
    val timestampMs: Long
)

data class ResolutionActionItem(
    val id: String,
    val text: String,
    val done: Boolean = false
)

data class Resolution2027Item(
    val id: String,
    val number: Int,
    val title: String,
    val category: String,
    val priorityBadge: String = "",
    val goalSummary: String,
    val actions: List<ResolutionActionItem>
)

data class Scorecard2027Item(
    val id: String,
    val title: String,
    val category: String,
    val completed: Boolean = false
)

data class Motto2027(
    val badge: String = "2027 GOALS HUB",
    val headline: String = "Your 2027 Plan & Scorecard",
    val subtitle: String = "Import your personal 2027 JSON plan or add goals below."
)

data class Plan2027Payload(
    val motto: Motto2027,
    val rules: List<String>,
    val scorecard: List<Scorecard2027Item>,
    val resolutions: List<Resolution2027Item>
)

enum class DailyReminderService(
    val id: String,
    val displayTitle: String,
    val routeKey: String,
    val notificationId: Int
) {
    VAULT_DAILY("vault_daily", "2027 Investment Vault", "hub_2027", 9201),
    VAULT_URGENT("vault_urgent", "2027 Vault · Urgent", "hub_2027", 9202),
    DAILY_EXPENSE("daily_expense", "Daily Expense Reminder", "home", 9203),
    FUEL_LOG("fuel_log", "Fuel Log & Odometer", "mileage", 9204),
    BILLS_DEBTS("bills_debts", "Bills & Debt Check-In", "bills", 9205)
}

data class DailyReminderSettings(
    val vaultEnabled: Boolean = true,
    val vaultHour: Int = 20,
    val vaultMinute: Int = 0,
    val vaultUrgentEnabled: Boolean = true,
    val expenseEnabled: Boolean = true,
    val expenseHour: Int = 21,
    val expenseMinute: Int = 0,
    val expenseSkipIfLoggedToday: Boolean = true,
    val fuelEnabled: Boolean = true,
    val fuelDayOfWeek: Int = Calendar.SUNDAY,
    val fuelHour: Int = 19,
    val fuelMinute: Int = 30,
    val billsEnabled: Boolean = true,
    val billsHour: Int = 10,
    val billsMinute: Int = 0
)

/**
 * Isolated SharedPreferences store for the 2027 Multi-Purpose Hub:
 * 1. Blind 2027 Investment Vault (unique daily amounts, strictly hidden total until Jan 1, 2028)
 * 2. 2027 Resolutions, Rules & Scorecard — starts 100% empty on fresh installs (privacy-safe for shared APKs)
 *    and supports 1-tap JSON import/export
 * 3. Unified Daily Normal Notification settings across LedgeKit services
 */
object Hub2027Store {
    private const val PREFS_NAME = "ledgekit_hub_2027_v1"
    private const val KEY_TARGET_UPI = "vault_target_upi_id"
    private const val KEY_TARGET_NAME = "vault_target_payee_name"
    private const val KEY_PREFERRED_UPI_APP = "vault_preferred_upi_app"
    private const val KEY_UNLOCK_MILLIS = "vault_unlock_millis"
    private const val KEY_DEPOSITS_JSON = "vault_deposits_json"
    private const val KEY_MOTTO_JSON = "motto_2027_json"
    private const val KEY_RULES_JSON = "rules_2027_json"
    private const val KEY_RESOLUTIONS_JSON = "resolutions_2027_json"
    private const val KEY_SCORECARD_JSON = "scorecard_2027_json"
    private const val KEY_REMINDER_SETTINGS_JSON = "daily_reminder_settings_json"

    private const val DEFAULT_PAYEE_NAME = "My 2027 Investment Vault"
    private const val TARGET_YEAR = 2027
    private const val DAYS_IN_2027 = 365
    private const val MAX_SUGGESTION_SCAN = 500
    private const val MIN_SUGGESTED_AMOUNT = 10

    private val DAY_KEY_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val DISPLAY_DATE_FMT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMM dd, yyyy", Locale.US)

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun defaultUnlockMillis(): Long = LocalDate.of(2028, 1, 1)
        .atStartOfDay(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()

    fun todayKey(nowDate: LocalDate = LocalDate.now()): String = nowDate.format(DAY_KEY_FMT)

    fun formatDayKeyForDisplay(dayKey: String): String =
        runCatching { LocalDate.parse(dayKey, DAY_KEY_FMT).format(DISPLAY_DATE_FMT) }
            .getOrDefault(dayKey)

    // -------------------------------------------------------------------------
    // 1. Blind Investment Vault (Target UPI, Deposits, Duplicate Guard, Streak)
    // -------------------------------------------------------------------------

    fun getTargetUpiId(context: Context): String =
        prefs(context).getString(KEY_TARGET_UPI, "").orEmpty().trim()

    fun getTargetPayeeName(context: Context): String =
        prefs(context).getString(KEY_TARGET_NAME, DEFAULT_PAYEE_NAME)
            .orEmpty()
            .ifBlank { DEFAULT_PAYEE_NAME }

    fun saveTargetUpi(context: Context, upiId: String, payeeName: String) {
        prefs(context).edit()
            .putString(KEY_TARGET_UPI, upiId.trim())
            .putString(KEY_TARGET_NAME, payeeName.trim().ifBlank { DEFAULT_PAYEE_NAME })
            .apply()
    }

    fun getPreferredUpiApp(context: Context): PreferredUpiApp =
        PreferredUpiApp.fromId(prefs(context).getString(KEY_PREFERRED_UPI_APP, null))

    fun savePreferredUpiApp(context: Context, app: PreferredUpiApp) {
        prefs(context).edit()
            .putString(KEY_PREFERRED_UPI_APP, app.id)
            .apply()
    }

    fun getUnlockDateMillis(context: Context): Long {
        val stored = prefs(context).getLong(KEY_UNLOCK_MILLIS, 0L)
        return if (stored > 0L) stored else defaultUnlockMillis()
    }

    fun loadDeposits(context: Context): List<VaultDepositRecord> {
        val raw = prefs(context).getString(KEY_DEPOSITS_JSON, null) ?: return emptyList()
        return parseDepositsJson(raw)
    }

    fun saveDeposits(context: Context, records: List<VaultDepositRecord>) {
        prefs(context).edit().putString(KEY_DEPOSITS_JSON, serializeDepositsJson(records)).apply()
    }

    fun recordTodayDeposit(
        context: Context,
        amountInr: Int,
        dayKey: String = todayKey(),
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<Boolean, String> {
        if (amountInr <= 0) return false to "Enter a valid amount greater than ₹0."
        val current = loadDeposits(context)
        if (hasDepositedOnDay(current, dayKey)) {
            return false to "Today's deposit is already sealed in your vault."
        }
        val duplicate = findDuplicateAmount(current, amountInr)
        if (duplicate != null) {
            val formattedDate = formatDayKeyForDisplay(duplicate.dayKey)
            return false to "₹$amountInr was already deposited on $formattedDate. Try a different amount."
        }
        val updated = current + VaultDepositRecord(
            dayKey = dayKey,
            amountInr = amountInr,
            timestampMs = nowMillis
        )
        saveDeposits(context, updated)
        return true to "Day sealed! Total stays hidden until Jan 1, 2028."
    }

    fun hasDepositedToday(context: Context, nowDate: LocalDate = LocalDate.now()): Boolean =
        hasDepositedOnDay(loadDeposits(context), todayKey(nowDate))

    fun findDuplicateAmount(
        deposits: List<VaultDepositRecord>,
        amountInr: Int
    ): VaultDepositRecord? = deposits.firstOrNull { it.amountInr == amountInr }

    fun hasDepositedOnDay(deposits: List<VaultDepositRecord>, dayKey: String): Boolean =
        deposits.any { it.dayKey == dayKey }

    fun suggestNearbyUnused(
        deposits: List<VaultDepositRecord>,
        baseAmountInr: Int,
        count: Int = 3
    ): List<Int> {
        val used = deposits.mapTo(HashSet()) { it.amountInr }
        val result = mutableListOf<Int>()
        var delta = 1
        while (result.size < count && delta < MAX_SUGGESTION_SCAN) {
            val up = baseAmountInr + delta
            if (up > 0 && up !in used) result.add(up)
            if (result.size < count) {
                val down = baseAmountInr - delta
                if (down >= MIN_SUGGESTED_AMOUNT && down !in used) result.add(down)
            }
            delta += 1
        }
        return result.sorted()
    }

    fun computeCurrentStreak(
        deposits: List<VaultDepositRecord>,
        today: LocalDate = LocalDate.now()
    ): Int {
        if (deposits.isEmpty()) return 0
        val daySet = deposits.mapTo(HashSet()) { it.dayKey }
        var cursor = if (today.format(DAY_KEY_FMT) in daySet) today else today.minusDays(1)
        var streak = 0
        while (cursor.format(DAY_KEY_FMT) in daySet) {
            streak += 1
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    fun computeDaysDoneInYear(
        deposits: List<VaultDepositRecord>,
        year: Int = TARGET_YEAR
    ): Int {
        val prefix = "$year-"
        return deposits.asSequence()
            .filter { it.dayKey.startsWith(prefix) }
            .map { it.dayKey }
            .distinct()
            .count()
    }

    fun yearProgressFraction(deposits: List<VaultDepositRecord>, year: Int = TARGET_YEAR): Float {
        val totalDays = if (year == TARGET_YEAR) DAYS_IN_2027 else LocalDate.of(year, 1, 1).lengthOfYear()
        return (computeDaysDoneInYear(deposits, year).toFloat() / totalDays.toFloat()).coerceIn(0f, 1f)
    }

    fun isVaultUnlocked(nowMillis: Long, unlockDateMillis: Long): Boolean =
        nowMillis >= unlockDateMillis

    /**
     * Returns total ₹ ONLY after unlockDateMillis (Jan 1, 2028); returns null while sealed
     * so UI callers can never accidentally display the blind vault total early.
     */
    fun getUnlockedTotalInrOrNull(
        deposits: List<VaultDepositRecord>,
        nowMillis: Long,
        unlockDateMillis: Long
    ): Long? = if (isVaultUnlocked(nowMillis, unlockDateMillis)) {
        deposits.sumOf { it.amountInr.toLong() }
    } else {
        null
    }

    fun buildUpiPaymentUri(
        vpa: String,
        payeeName: String,
        amountInr: Int,
        note: String
    ): String {
        val encPa = URLEncoder.encode(vpa.trim(), "UTF-8")
            .replace("%40", "@")
            .replace("+", "%20")
        val encPn = URLEncoder.encode(payeeName.trim().ifBlank { DEFAULT_PAYEE_NAME }, "UTF-8")
            .replace("+", "%20")
        val encTn = URLEncoder.encode(note.trim(), "UTF-8")
            .replace("+", "%20")
        return "upi://pay?pa=$encPa&pn=$encPn&am=$amountInr.00&cu=INR&tn=$encTn"
    }

    fun isUpiResponseSuccess(rawResponse: String?): Boolean {
        if (rawResponse.isNullOrBlank()) return false
        return rawResponse.split("&").any { part ->
            val kv = part.split("=", limit = 2)
            kv.size == 2 &&
                kv[0].trim().equals("Status", ignoreCase = true) &&
                kv[1].trim().equals("SUCCESS", ignoreCase = true)
        }
    }

    // -------------------------------------------------------------------------
    // 2. 2027 Resolutions, Rules & Scorecard (Empty by default; JSON Import/Export)
    // -------------------------------------------------------------------------

    fun defaultResolutions(): List<Resolution2027Item> = emptyList()

    fun defaultScorecard(): List<Scorecard2027Item> = emptyList()

    fun defaultRules(): List<String> = emptyList()

    fun loadMotto(context: Context): Motto2027 {
        val raw = prefs(context).getString(KEY_MOTTO_JSON, null) ?: return Motto2027()
        return parseMottoJson(raw)
    }

    fun saveMotto(context: Context, motto: Motto2027) {
        prefs(context).edit().putString(KEY_MOTTO_JSON, serializeMottoJson(motto)).apply()
    }

    fun loadPersonalRules(context: Context): List<String> {
        val raw = prefs(context).getString(KEY_RULES_JSON, null) ?: return defaultRules()
        return parseRulesJson(raw)
    }

    fun savePersonalRules(context: Context, rules: List<String>) {
        prefs(context).edit().putString(KEY_RULES_JSON, serializeRulesJson(rules)).apply()
    }

    fun loadResolutions(context: Context): List<Resolution2027Item> {
        val raw = prefs(context).getString(KEY_RESOLUTIONS_JSON, null) ?: return defaultResolutions()
        return parseResolutionsJson(raw)
    }

    fun saveResolutions(context: Context, list: List<Resolution2027Item>) {
        prefs(context).edit().putString(KEY_RESOLUTIONS_JSON, serializeResolutionsJson(list)).apply()
    }

    fun toggleResolutionAction(
        context: Context,
        resolutionId: String,
        actionId: String
    ): List<Resolution2027Item> {
        val updated = loadResolutions(context).map { res ->
            if (res.id != resolutionId) {
                res
            } else {
                res.copy(
                    actions = res.actions.map { act ->
                        if (act.id == actionId) act.copy(done = !act.done) else act
                    }
                )
            }
        }
        saveResolutions(context, updated)
        return updated
    }

    fun loadScorecard(context: Context): List<Scorecard2027Item> {
        val raw = prefs(context).getString(KEY_SCORECARD_JSON, null) ?: return defaultScorecard()
        return parseScorecardJson(raw)
    }

    fun saveScorecard(context: Context, list: List<Scorecard2027Item>) {
        prefs(context).edit().putString(KEY_SCORECARD_JSON, serializeScorecardJson(list)).apply()
    }

    fun toggleScorecardItem(context: Context, itemId: String): List<Scorecard2027Item> {
        val updated = loadScorecard(context).map { item ->
            if (item.id == itemId) item.copy(completed = !item.completed) else item
        }
        saveScorecard(context, updated)
        return updated
    }

    fun addCustomScorecardGoal(
        context: Context,
        title: String,
        category: String
    ): List<Scorecard2027Item> {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return loadScorecard(context)
        val current = loadScorecard(context)
        val next = current + Scorecard2027Item(
            id = "sc_custom_${System.currentTimeMillis()}",
            title = trimmed,
            category = category.trim().ifBlank { "Personal" },
            completed = false
        )
        saveScorecard(context, next)
        return next
    }

    fun resetCheckmarksOnly(context: Context): Pair<List<Resolution2027Item>, List<Scorecard2027Item>> {
        val resetRes = loadResolutions(context).map { r ->
            r.copy(actions = r.actions.map { it.copy(done = false) })
        }
        val resetScore = loadScorecard(context).map { it.copy(completed = false) }
        saveResolutions(context, resetRes)
        saveScorecard(context, resetScore)
        return resetRes to resetScore
    }

    fun clearPlan(context: Context) {
        saveMotto(context, Motto2027())
        savePersonalRules(context, emptyList())
        saveResolutions(context, emptyList())
        saveScorecard(context, emptyList())
    }

    fun parsePlanJson(rawJson: String): Result<Plan2027Payload> = runCatching {
        val root = JSONObject(rawJson.trim())
        val mottoObj = root.optJSONObject("motto")
        val motto = if (mottoObj != null) {
            Motto2027(
                badge = mottoObj.optString("badge", "2027 GOALS HUB").ifBlank { "2027 GOALS HUB" },
                headline = mottoObj.optString("headline", "Your 2027 Plan").ifBlank { "Your 2027 Plan" },
                subtitle = mottoObj.optString("subtitle", "")
            )
        } else {
            Motto2027()
        }

        val rulesArr = root.optJSONArray("rules") ?: JSONArray()
        val rules = buildList<String> {
            for (i in 0 until rulesArr.length()) {
                val txt = rulesArr.optString(i, "").trim()
                if (txt.isNotEmpty()) add(txt)
            }
        }

        val scoreArr = root.optJSONArray("scorecard") ?: JSONArray()
        val scorecard = parseScorecardJson(scoreArr.toString())

        val resArr = root.optJSONArray("resolutions") ?: JSONArray()
        val resolutions = parseResolutionsJson(resArr.toString())

        if (scorecard.isEmpty() && resolutions.isEmpty() && rules.isEmpty()) {
            throw IllegalArgumentException("JSON has no scorecard, resolutions, or rules.")
        }

        Plan2027Payload(
            motto = motto,
            rules = rules,
            scorecard = scorecard,
            resolutions = resolutions
        )
    }

    fun importPlanJson(context: Context, rawJson: String): Pair<Boolean, String> {
        val parsed = parsePlanJson(rawJson)
        return parsed.fold(
            onSuccess = { payload ->
                saveMotto(context, payload.motto)
                savePersonalRules(context, payload.rules)
                saveScorecard(context, payload.scorecard)
                saveResolutions(context, payload.resolutions)
                val summary = "Imported ${payload.resolutions.size} resolutions & ${payload.scorecard.size} goals."
                true to summary
            },
            onFailure = { err ->
                false to "Invalid 2027 JSON: ${err.message ?: "check format"}"
            }
        )
    }

    fun exportPlanJson(context: Context): String {
        val payload = Plan2027Payload(
            motto = loadMotto(context),
            rules = loadPersonalRules(context),
            scorecard = loadScorecard(context),
            resolutions = loadResolutions(context)
        )
        return serializePlanJson(payload)
    }

    fun serializePlanJson(payload: Plan2027Payload): String {
        val root = JSONObject().apply {
            put("schemaVersion", 1)
            put("year", TARGET_YEAR)
            put("motto", JSONObject(serializeMottoJson(payload.motto)))
            put("rules", JSONArray(serializeRulesJson(payload.rules)))
            put("scorecard", JSONArray(serializeScorecardJson(payload.scorecard)))
            put("resolutions", JSONArray(serializeResolutionsJson(payload.resolutions)))
        }
        return root.toString(2)
    }

    // -------------------------------------------------------------------------
    // 3. Daily Normal Notification Settings
    // -------------------------------------------------------------------------

    fun loadReminderSettings(context: Context): DailyReminderSettings {
        val raw = prefs(context).getString(KEY_REMINDER_SETTINGS_JSON, null)
            ?: return DailyReminderSettings()
        return parseReminderSettingsJson(raw)
    }

    fun saveReminderSettings(context: Context, settings: DailyReminderSettings) {
        prefs(context).edit()
            .putString(KEY_REMINDER_SETTINGS_JSON, serializeReminderSettingsJson(settings))
            .apply()
    }

    fun formatTime12h(hour24: Int, minute: Int): String {
        val amPm = if (hour24 >= 12) "PM" else "AM"
        val h12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format(Locale.US, "%02d:%02d %s", h12, minute, amPm)
    }

    // -------------------------------------------------------------------------
    // JSON Serialization Helpers
    // -------------------------------------------------------------------------

    private fun serializeMottoJson(m: Motto2027): String =
        JSONObject().apply {
            put("badge", m.badge)
            put("headline", m.headline)
            put("subtitle", m.subtitle)
        }.toString()

    private fun parseMottoJson(raw: String): Motto2027 =
        runCatching {
            val o = JSONObject(raw)
            Motto2027(
                badge = o.optString("badge", "2027 GOALS HUB"),
                headline = o.optString("headline", "Your 2027 Plan & Scorecard"),
                subtitle = o.optString("subtitle", "Import your personal 2027 JSON plan or add goals below.")
            )
        }.getOrDefault(Motto2027())

    private fun serializeRulesJson(rules: List<String>): String {
        val arr = JSONArray()
        rules.forEach { arr.put(it) }
        return arr.toString()
    }

    private fun parseRulesJson(raw: String): List<String> =
        runCatching {
            val arr = JSONArray(raw)
            buildList<String> {
                for (i in 0 until arr.length()) {
                    val txt = arr.optString(i, "").trim()
                    if (txt.isNotEmpty()) add(txt)
                }
            }
        }.getOrDefault(emptyList())

    internal fun serializeDepositsJson(list: List<VaultDepositRecord>): String {
        val arr = JSONArray()
        list.forEach { d ->
            arr.put(
                JSONObject().apply {
                    put("dayKey", d.dayKey)
                    put("amountInr", d.amountInr)
                    put("timestampMs", d.timestampMs)
                }
            )
        }
        return arr.toString()
    }

    internal fun parseDepositsJson(raw: String): List<VaultDepositRecord> =
        runCatching {
            val arr = JSONArray(raw)
            buildList<VaultDepositRecord> {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val dayKey = o.optString("dayKey", "").trim()
                    val amt = o.optInt("amountInr", 0)
                    val ts = o.optLong("timestampMs", 0L)
                    if (dayKey.isNotEmpty() && amt > 0) {
                        add(VaultDepositRecord(dayKey, amt, ts))
                    }
                }
            }
        }.getOrDefault(emptyList())

    private fun serializeResolutionsJson(list: List<Resolution2027Item>): String {
        val arr = JSONArray()
        list.forEach { res ->
            val actArr = JSONArray()
            res.actions.forEach { act ->
                actArr.put(
                    JSONObject().apply {
                        put("id", act.id)
                        put("text", act.text)
                        put("done", act.done)
                    }
                )
            }
            arr.put(
                JSONObject().apply {
                    put("id", res.id)
                    put("number", res.number)
                    put("title", res.title)
                    put("category", res.category)
                    put("priorityBadge", res.priorityBadge)
                    put("goalSummary", res.goalSummary)
                    put("actions", actArr)
                }
            )
        }
        return arr.toString()
    }

    private fun parseResolutionsJson(raw: String): List<Resolution2027Item> =
        runCatching {
            val arr = JSONArray(raw)
            buildList<Resolution2027Item> {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val title = o.optString("title", "").trim()
                    if (title.isEmpty()) continue
                    val actArr = o.optJSONArray("actions") ?: JSONArray()
                    val actions = buildList<ResolutionActionItem> {
                        for (j in 0 until actArr.length()) {
                            val ao = actArr.optJSONObject(j) ?: continue
                            val text = ao.optString("text", "").trim()
                            if (text.isNotEmpty()) {
                                add(
                                    ResolutionActionItem(
                                        id = ao.optString("id", "a_${i}_$j"),
                                        text = text,
                                        done = ao.optBoolean("done", false)
                                    )
                                )
                            }
                        }
                    }
                    add(
                        Resolution2027Item(
                            id = o.optString("id", "res_$i"),
                            number = o.optInt("number", i + 1),
                            title = title,
                            category = o.optString("category", "General"),
                            priorityBadge = o.optString("priorityBadge", ""),
                            goalSummary = o.optString("goalSummary", ""),
                            actions = actions
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())

    private fun serializeScorecardJson(list: List<Scorecard2027Item>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("category", item.category)
                    put("completed", item.completed)
                }
            )
        }
        return arr.toString()
    }

    private fun parseScorecardJson(raw: String): List<Scorecard2027Item> =
        runCatching {
            val arr = JSONArray(raw)
            buildList<Scorecard2027Item> {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val title = o.optString("title", "").trim()
                    if (title.isNotEmpty()) {
                        add(
                            Scorecard2027Item(
                                id = o.optString("id", "sc_$i"),
                                title = title,
                                category = o.optString("category", "Personal"),
                                completed = o.optBoolean("completed", false)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())

    private fun serializeReminderSettingsJson(s: DailyReminderSettings): String =
        JSONObject().apply {
            put("vaultEnabled", s.vaultEnabled)
            put("vaultHour", s.vaultHour)
            put("vaultMinute", s.vaultMinute)
            put("vaultUrgentEnabled", s.vaultUrgentEnabled)
            put("expenseEnabled", s.expenseEnabled)
            put("expenseHour", s.expenseHour)
            put("expenseMinute", s.expenseMinute)
            put("expenseSkipIfLoggedToday", s.expenseSkipIfLoggedToday)
            put("fuelEnabled", s.fuelEnabled)
            put("fuelDayOfWeek", s.fuelDayOfWeek)
            put("fuelHour", s.fuelHour)
            put("fuelMinute", s.fuelMinute)
            put("billsEnabled", s.billsEnabled)
            put("billsHour", s.billsHour)
            put("billsMinute", s.billsMinute)
        }.toString()

    private fun parseReminderSettingsJson(raw: String): DailyReminderSettings =
        runCatching {
            val o = JSONObject(raw)
            DailyReminderSettings(
                vaultEnabled = o.optBoolean("vaultEnabled", true),
                vaultHour = o.optInt("vaultHour", 20),
                vaultMinute = o.optInt("vaultMinute", 0),
                vaultUrgentEnabled = o.optBoolean("vaultUrgentEnabled", true),
                expenseEnabled = o.optBoolean("expenseEnabled", true),
                expenseHour = o.optInt("expenseHour", 21),
                expenseMinute = o.optInt("expenseMinute", 0),
                expenseSkipIfLoggedToday = o.optBoolean("expenseSkipIfLoggedToday", true),
                fuelEnabled = o.optBoolean("fuelEnabled", true),
                fuelDayOfWeek = o.optInt("fuelDayOfWeek", Calendar.SUNDAY),
                fuelHour = o.optInt("fuelHour", 19),
                fuelMinute = o.optInt("fuelMinute", 30),
                billsEnabled = o.optBoolean("billsEnabled", true),
                billsHour = o.optInt("billsHour", 10),
                billsMinute = o.optInt("billsMinute", 0)
            )
        }.getOrDefault(DailyReminderSettings())
}
