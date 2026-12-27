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
 * 2. 2027 Resolutions, 3 Personal Rules & 8-Item Scorecard
 * 3. Unified Daily Normal Notification settings across LedgeKit services
 */
object Hub2027Store {
    private const val PREFS_NAME = "ledgekit_hub_2027_v1"
    private const val KEY_TARGET_UPI = "vault_target_upi_id"
    private const val KEY_TARGET_NAME = "vault_target_payee_name"
    private const val KEY_UNLOCK_MILLIS = "vault_unlock_millis"
    private const val KEY_DEPOSITS_JSON = "vault_deposits_json"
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

    val PERSONAL_RULES_2027: List<String> = listOf(
        "Don't chase shortcuts. Whether it's losing 5 kg quickly, learning Java in a week, or growing a business overnight, choose consistency over urgency.",
        "Don't start 10 things simultaneously. Finish the important things first.",
        "Don't compare your timeline with someone else's. Your progress is your own."
    )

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
        val encPn = URLEncoder.encode(payeeName.trim().ifBlank { DEFAULT_PAYEE_NAME }, "UTF-8")
        val encTn = URLEncoder.encode(note.trim(), "UTF-8")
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
    // 2. 2027 Resolutions & 8-Item Scorecard
    // -------------------------------------------------------------------------

    fun defaultResolutions(): List<Resolution2027Item> = listOf(
        Resolution2027Item(
            id = "res_health",
            number = 1,
            title = "Make health your biggest non-negotiable",
            category = "Health",
            priorityBadge = "Priority #1",
            goalSummary = "Become stronger, fitter and healthier by December 2027.",
            actions = listOf(
                ResolutionActionItem("h1", "Work towards your 82 kg target"),
                ResolutionActionItem("h2", "Gym 5 days a week"),
                ResolutionActionItem("h3", "Walk every day, even on rest days"),
                ResolutionActionItem("h4", "Prioritise sleep and proper nutrition"),
                ResolutionActionItem("h5", "Focus on strength, not just weight")
            )
        ),
        Resolution2027Item(
            id = "res_java",
            number = 2,
            title = "Transition from Automation Tester to Java Developer",
            category = "Career",
            goalSummary = "Make 2027 the year you move closer to the developer role you want.",
            actions = listOf(
                ResolutionActionItem("j1", "Master Java OOP"),
                ResolutionActionItem("j2", "Learn Spring and Spring Boot properly"),
                ResolutionActionItem("j3", "Build 2 real-world backend projects"),
                ResolutionActionItem("j4", "Understand REST APIs, SQL, microservices and system design"),
                ResolutionActionItem("j5", "Start applying for Java Developer opportunities")
            )
        ),
        Resolution2027Item(
            id = "res_kulfi",
            number = 3,
            title = "Turn Chennai Kulfi into a stronger business",
            category = "Business",
            goalSummary = "Make the business more organised, profitable and less dependent on daily involvement.",
            actions = listOf(
                ResolutionActionItem("k1", "Maintain daily sales and inventory records"),
                ResolutionActionItem("k2", "Track actual profit, not just revenue"),
                ResolutionActionItem("k3", "Improve marketing and Instagram presence"),
                ResolutionActionItem("k4", "Build repeat customers"),
                ResolutionActionItem("k5", "Explore expansion only when the numbers support it")
            )
        ),
        Resolution2027Item(
            id = "res_finance",
            number = 4,
            title = "Build financial stability",
            category = "Finance",
            goalSummary = "Make your money work towards your future, not just monthly expenses.",
            actions = listOf(
                ResolutionActionItem("f1", "Maintain a monthly budget"),
                ResolutionActionItem("f2", "Build an emergency fund"),
                ResolutionActionItem("f3", "Track every major expense"),
                ResolutionActionItem("f4", "Avoid unnecessary loans and impulsive purchases"),
                ResolutionActionItem("f5", "Invest consistently after establishing your safety net")
            )
        ),
        Resolution2027Item(
            id = "res_finish",
            number = 5,
            title = "Finish what you start",
            category = "Personal projects",
            goalSummary = "Fewer unfinished ideas, more completed products.",
            actions = listOf(
                ResolutionActionItem("p1", "Pick one major personal tech project"),
                ResolutionActionItem("p2", "Finish it properly"),
                ResolutionActionItem("p3", "Test it thoroughly"),
                ResolutionActionItem("p4", "Publish it"),
                ResolutionActionItem("p5", "Get real users and feedback")
            )
        ),
        Resolution2027Item(
            id = "res_life",
            number = 6,
            title = "Make time for life outside work",
            category = "Life",
            goalSummary = "Don't make your entire life about working towards the next milestone.",
            actions = listOf(
                ResolutionActionItem("l1", "Take at least 3 memorable trips"),
                ResolutionActionItem("l2", "Spend quality time with family"),
                ResolutionActionItem("l3", "Meet friends regularly"),
                ResolutionActionItem("l4", "Try new experiences"),
                ResolutionActionItem("l5", "Take occasional breaks without feeling guilty")
            )
        )
    )

    fun defaultScorecard(): List<Scorecard2027Item> = listOf(
        Scorecard2027Item("sc1", "Reach 82 kg with good strength", "Health"),
        Scorecard2027Item("sc2", "Become job-ready in Java + Spring Boot", "Career"),
        Scorecard2027Item("sc3", "Build and publish 2 backend projects", "Career"),
        Scorecard2027Item("sc4", "Improve Chennai Kulfi profitability", "Business"),
        Scorecard2027Item("sc5", "Build an emergency fund", "Finance"),
        Scorecard2027Item("sc6", "Complete one major software product", "Personal projects"),
        Scorecard2027Item("sc7", "Take 3 memorable trips", "Life"),
        Scorecard2027Item("sc8", "Spend more quality time with family", "Relationships")
    )

    fun loadResolutions(context: Context): List<Resolution2027Item> {
        val raw = prefs(context).getString(KEY_RESOLUTIONS_JSON, null) ?: return defaultResolutions()
        return parseResolutionsJson(raw).ifEmpty { defaultResolutions() }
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
        return parseScorecardJson(raw).ifEmpty { defaultScorecard() }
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

    fun resetResolutionsAndScorecard(context: Context): Pair<List<Resolution2027Item>, List<Scorecard2027Item>> {
        val freshRes = defaultResolutions()
        val freshScore = defaultScorecard()
        saveResolutions(context, freshRes)
        saveScorecard(context, freshScore)
        return freshRes to freshScore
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
                    val actArr = o.optJSONArray("actions") ?: JSONArray()
                    val actions = buildList<ResolutionActionItem> {
                        for (j in 0 until actArr.length()) {
                            val ao = actArr.optJSONObject(j) ?: continue
                            add(
                                ResolutionActionItem(
                                    id = ao.optString("id", "a_$j"),
                                    text = ao.optString("text", ""),
                                    done = ao.optBoolean("done", false)
                                )
                            )
                        }
                    }
                    add(
                        Resolution2027Item(
                            id = o.optString("id", "res_$i"),
                            number = o.optInt("number", i + 1),
                            title = o.optString("title", ""),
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
