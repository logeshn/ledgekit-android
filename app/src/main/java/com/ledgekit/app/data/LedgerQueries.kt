package com.ledgekit.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Half-open time interval [startInclusive, endExclusive) in epoch milliseconds.
 * Every period calculation across LedgeKit uses this single exclusive-end convention.
 */
data class TimeRange(
    val startInclusive: Long,
    val endExclusive: Long
) {
    operator fun contains(millis: Long): Boolean =
        millis >= startInclusive && millis < endExclusive

    /** Clamps the upper bound so future-dated transactions past end-of-today are never included. */
    fun clampedToNow(nowMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): TimeRange {
        val maxEnd = LedgerQueries.endOfDayExclusiveMillis(nowMillis, zoneId)
        val clampedEnd = minOf(endExclusive, maxEnd)
        return TimeRange(startInclusive = minOf(startInclusive, clampedEnd), endExclusive = clampedEnd)
    }
}

/**
 * Result of the shared Home-screen widget spend calculation.
 */
data class WidgetSpendSnapshot(
    val todaySpendPaise: Long,
    val monthSpendPaise: Long,
    val currencySymbol: String
) {
    val todaySpend: Double get() = Money.fromPaise(todaySpendPaise)
    val monthSpend: Double get() = Money.fromPaise(monthSpendPaise)
}

/**
 * Single source of truth for all LedgeKit financial calculations (pure Kotlin, zero Android/Compose deps).
 *
 * Canonical rules:
 * 1. Exact integer-paise arithmetic via [TransactionEntity.effectiveAmountPaise] everywhere.
 * 2. Counted rule: [isCounted] = `tx.isPaid && tx.dateMillis <= endOfDayMillis(now)`.
 *    Unpaid or future-dated rows NEVER count toward balances, income, expense, budgets, analytics, or widgets.
 * 3. Half-open ranges `[startInclusive, endExclusive)` everywhere.
 * 4. Lent / Borrowed affect wallet balances & net worth, NOT period income/expense totals
 *    (use [debtMovementPaise] or `includeDebt = true` when cash-movement including debt is explicitly wanted).
 * 5. Default unscoped wallet filter (`selectedWalletId == null`) restricts to primary-currency wallets
 *    across all screens and widgets so multi-currency amounts are never summed into one symbol.
 */
object LedgerQueries {

    private val FIXED_EXPENSE_REGEX = Regex("\\b(?:rent|business)\\b", RegexOption.IGNORE_CASE)

    fun localDateOf(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()

    fun endOfDayExclusiveMillis(
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long = localDateOf(nowMillis, zoneId)
        .plusDays(1)
        .atStartOfDay(zoneId)
        .toInstant()
        .toEpochMilli()

    fun endOfDayMillis(
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long = endOfDayExclusiveMillis(nowMillis, zoneId) - 1L

    /**
     * Canonical rule: a transaction counts toward totals iff it is paid AND dated on or before today.
     */
    fun isCounted(
        tx: TransactionEntity,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean = tx.isPaid && tx.dateMillis <= endOfDayMillis(nowMillis, zoneId)

    /** Inverse of [isCounted]: unpaid or future-dated transactions belong only in Upcoming. */
    fun isUpcoming(
        tx: TransactionEntity,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean = !isCounted(tx, nowMillis, zoneId)

    // --- Half-open [start, end) period helpers ---

    fun calendarMonth(
        yearMonth: YearMonth,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): TimeRange {
        val start = yearMonth.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = yearMonth.plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return TimeRange(start, end)
    }

    fun currentCalendarMonth(
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): TimeRange = calendarMonth(YearMonth.from(localDateOf(nowMillis, zoneId)), zoneId)

    fun day(
        date: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): TimeRange {
        val start = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return TimeRange(start, end)
    }

    fun todayRange(
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): TimeRange = day(localDateOf(nowMillis, zoneId), zoneId)

    fun week(
        startDate: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): TimeRange {
        val start = startDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = startDate.plusDays(7).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return TimeRange(start, end)
    }

    /**
     * Rolling window of the last [days] calendar days ending at the end of today (half-open).
     * For example, `rollingDays(30, now)` covers `[today - 29 days @ 00:00, tomorrow @ 00:00)`.
     */
    fun rollingDays(
        days: Int,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): TimeRange {
        val safeDays = days.coerceAtLeast(1)
        val today = localDateOf(nowMillis, zoneId)
        val start = today.minusDays((safeDays - 1).toLong()).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return TimeRange(start, end)
    }

    fun allTime(
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): TimeRange = TimeRange(0L, endOfDayExclusiveMillis(nowMillis, zoneId))

    // --- Wallet & primary-currency scoping ---

    fun primaryCurrencySymbol(wallets: List<WalletEntity>): String =
        wallets.firstOrNull()?.currencySymbol?.ifBlank { "₹" } ?: "₹"

    fun primaryCurrencyWalletIds(wallets: List<WalletEntity>): Set<Long> {
        if (wallets.isEmpty()) return emptySet()
        val primaryIso = CurrencyCatalog.resolveIsoCode(primaryCurrencySymbol(wallets))
        return wallets
            .filter { CurrencyCatalog.resolveIsoCode(it.currencySymbol) == primaryIso }
            .map { it.id }
            .toSet()
    }

    /**
     * Canonical wallet & currency scoping rule:
     * - When [selectedWalletId] is non-null: returns transactions belonging to that wallet
     *   (plus incoming transfers where `toWalletId == selectedWalletId` when [includeIncomingTransfers] is true).
     * - When [selectedWalletId] is null: restricts to primary-currency wallets (if wallets are non-empty)
     *   so multi-currency ledgers never sum USD + INR into one total.
     */
    fun scopeTransactions(
        transactions: List<TransactionEntity>,
        wallets: List<WalletEntity>,
        selectedWalletId: Long? = null,
        includeIncomingTransfers: Boolean = true
    ): List<TransactionEntity> {
        if (selectedWalletId != null) {
            return transactions.filter { tx ->
                tx.walletId == selectedWalletId ||
                    (includeIncomingTransfers && tx.toWalletId == selectedWalletId)
            }
        }
        if (wallets.isEmpty()) return transactions
        val primaryIds = primaryCurrencyWalletIds(wallets)
        if (primaryIds.isEmpty()) return transactions
        return transactions.filter { tx ->
            tx.walletId in primaryIds ||
                (includeIncomingTransfers && tx.toWalletId != null && tx.toWalletId in primaryIds)
        }
    }

    // --- Shared fixed-expense category rule ---

    fun isFixedExpenseCategory(parentName: String?, name: String?): Boolean {
        val p = parentName.orEmpty()
        val n = name.orEmpty()
        return FIXED_EXPENSE_REGEX.containsMatchIn(p) || FIXED_EXPENSE_REGEX.containsMatchIn(n)
    }

    // --- Paise-only aggregates ---

    fun incomePaise(
        transactions: List<TransactionEntity>,
        range: TimeRange? = null,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        includeIncome: Boolean = true
    ): Long {
        if (!includeIncome) return 0L
        var total = 0L
        for (tx in transactions) {
            if (tx.type != TxType.INCOME) continue
            if (!isCounted(tx, nowMillis, zoneId)) continue
            if (range != null && tx.dateMillis !in range) continue
            total += tx.effectiveAmountPaise
        }
        return total
    }

    fun expensePaise(
        transactions: List<TransactionEntity>,
        range: TimeRange? = null,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        var total = 0L
        for (tx in transactions) {
            if (tx.type != TxType.EXPENSE) continue
            if (!isCounted(tx, nowMillis, zoneId)) continue
            if (range != null && tx.dateMillis !in range) continue
            total += tx.effectiveAmountPaise
        }
        return total
    }

    fun lentPaise(
        transactions: List<TransactionEntity>,
        range: TimeRange? = null,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        var total = 0L
        for (tx in transactions) {
            if (tx.type != TxType.LENT) continue
            if (!isCounted(tx, nowMillis, zoneId)) continue
            if (range != null && tx.dateMillis !in range) continue
            total += tx.effectiveAmountPaise
        }
        return total
    }

    fun borrowedPaise(
        transactions: List<TransactionEntity>,
        range: TimeRange? = null,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        var total = 0L
        for (tx in transactions) {
            if (tx.type != TxType.BORROWED) continue
            if (!isCounted(tx, nowMillis, zoneId)) continue
            if (range != null && tx.dateMillis !in range) continue
            total += tx.effectiveAmountPaise
        }
        return total
    }

    /** Net cash movement from debt: `BORROWED - LENT` (in paise). */
    fun debtMovementPaise(
        transactions: List<TransactionEntity>,
        range: TimeRange? = null,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long = borrowedPaise(transactions, range, nowMillis, zoneId) -
        lentPaise(transactions, range, nowMillis, zoneId)

    /**
     * Period net in paise: `income - expense`, excluding Lent/Borrowed by default.
     * Pass `includeDebt = true` to include `borrowed - lent`.
     */
    fun netPaise(
        transactions: List<TransactionEntity>,
        range: TimeRange? = null,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        includeDebt: Boolean = false,
        includeIncome: Boolean = true
    ): Long {
        val base = incomePaise(transactions, range, nowMillis, zoneId, includeIncome = includeIncome) -
            expensePaise(transactions, range, nowMillis, zoneId)
        return if (includeDebt) base + debtMovementPaise(transactions, range, nowMillis, zoneId) else base
    }

    /**
     * Day net in paise for a list of transactions on a single day.
     * Excludes unpaid/future rows and excludes Lent/Borrowed by default so Home and Calendar agree.
     */
    fun dayNetPaise(
        dayTransactions: List<TransactionEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        includeDebt: Boolean = false
    ): Long = netPaise(
        transactions = dayTransactions,
        range = null,
        nowMillis = nowMillis,
        zoneId = zoneId,
        includeDebt = includeDebt
    )

    /**
     * Net of upcoming/unpaid transactions (intentionally does NOT filter by [isCounted]).
     * Excludes Lent/Borrowed by default for consistency with period net.
     */
    fun upcomingNetPaise(
        upcomingTransactions: List<TransactionEntity>,
        includeDebt: Boolean = false
    ): Long {
        var total = 0L
        for (tx in upcomingTransactions) {
            val amt = tx.effectiveAmountPaise
            when (tx.type) {
                TxType.INCOME -> total += amt
                TxType.EXPENSE -> total -= amt
                TxType.BORROWED -> if (includeDebt) total += amt
                TxType.LENT -> if (includeDebt) total -= amt
            }
        }
        return total
    }

    /**
     * Parent-category expense totals in paise for the given [range].
     * Groups subcategories under their parent category ID (or own ID if top-level).
     */
    fun expenseByCategoryPaise(
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        range: TimeRange? = null,
        excludeFixed: Boolean = false,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Map<Long, Long> {
        val catMap = categories.associateBy { it.id }
        val totals = linkedMapOf<Long, Long>()
        for (tx in transactions) {
            if (tx.type != TxType.EXPENSE) continue
            if (!isCounted(tx, nowMillis, zoneId)) continue
            if (range != null && tx.dateMillis !in range) continue
            val cat = catMap[tx.categoryId]
            val parentId = cat?.parentCategoryId ?: tx.categoryId
            val parentName = cat?.parentCategoryId?.let { catMap[it]?.name } ?: cat?.name
            if (excludeFixed && isFixedExpenseCategory(parentName, cat?.name)) continue
            totals[parentId] = (totals[parentId] ?: 0L) + tx.effectiveAmountPaise
        }
        return totals
    }

    /**
     * Exact integer-paise wallet balances including initial balance, INCOME, -EXPENSE,
     * TRANSFER (out/in), BORROWED (+), and LENT (-), strictly for [isCounted] rows.
     */
    fun walletBalancesPaise(
        wallets: List<WalletEntity>,
        transactions: List<TransactionEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        includeDebt: Boolean = true
    ): Map<Long, Long> {
        val balances = wallets.associate { it.id to it.effectiveInitialBalancePaise }.toMutableMap()
        for (tx in transactions) {
            if (!isCounted(tx, nowMillis, zoneId)) continue
            val amt = tx.effectiveAmountPaise
            when (tx.type) {
                TxType.INCOME -> balances[tx.walletId] = (balances[tx.walletId] ?: 0L) + amt
                TxType.EXPENSE -> balances[tx.walletId] = (balances[tx.walletId] ?: 0L) - amt
                TxType.TRANSFER -> {
                    balances[tx.walletId] = (balances[tx.walletId] ?: 0L) - amt
                    tx.toWalletId?.let { balances[it] = (balances[it] ?: 0L) + amt }
                }
                TxType.BORROWED -> if (includeDebt) balances[tx.walletId] = (balances[tx.walletId] ?: 0L) + amt
                TxType.LENT -> if (includeDebt) balances[tx.walletId] = (balances[tx.walletId] ?: 0L) - amt
            }
        }
        return balances
    }

    /**
     * Canonical budget spent calculation in paise:
     * - `periodDays == 30` -> current calendar month `[1st @ 00:00, next month 1st @ 00:00)`.
     * - Otherwise -> rolling `periodDays` window ending today.
     * - Wallet scope: `budget.walletId ?: selectedWalletId` (falling back to primary currency wallets).
     */
    fun budgetSpentPaise(
        budget: BudgetEntity,
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        wallets: List<WalletEntity> = emptyList(),
        selectedWalletId: Long? = null,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val childIds = if (budget.categoryId != null) {
            val result = mutableSetOf(budget.categoryId)
            val queue = ArrayDeque<Long>()
            queue.add(budget.categoryId)
            while (queue.isNotEmpty()) {
                val curr = queue.removeFirst()
                for (cat in categories) {
                    if (cat.parentCategoryId == curr && result.add(cat.id)) {
                        queue.add(cat.id)
                    }
                }
            }
            result
        } else {
            emptySet()
        }

        val range = if (budget.periodDays == 30) {
            currentCalendarMonth(nowMillis, zoneId)
        } else {
            rollingDays(budget.periodDays, nowMillis, zoneId)
        }

        val effectiveWalletId = budget.walletId ?: selectedWalletId
        val scoped = scopeTransactions(
            transactions = transactions,
            wallets = wallets,
            selectedWalletId = effectiveWalletId,
            includeIncomingTransfers = false
        )

        var total = 0L
        for (tx in scoped) {
            if (tx.type != TxType.EXPENSE) continue
            if (BudgetEnhancementsStore.isExcludedFromBudget(tx)) continue
            if (!isCounted(tx, nowMillis, zoneId)) continue
            if (tx.dateMillis !in range) continue
            if (budget.categoryId != null && tx.categoryId !in childIds) continue
            total += tx.effectiveAmountPaise
        }
        return total
    }

    /**
     * Removes budgets whose scope is strictly subsumed by another budget in [budgets] so combined
     * limit sums never double-count overlapping budgets (e.g. "Food" + "Food › Dining", or a global
     * budget + a wallet-specific budget). Duplicate identical `(walletId, categoryId)` scopes keep
     * the single budget with the highest effective limit.
     */
    fun dedupeOverlappingBudgets(
        budgets: List<BudgetEntity>,
        categories: List<CategoryEntity>
    ): List<BudgetEntity> {
        if (budgets.size <= 1) return budgets
        // 1. Collapse identical (walletId, categoryId) scopes to the largest limit
        val uniqueByScope = linkedMapOf<Pair<Long?, Long?>, BudgetEntity>()
        for (b in budgets) {
            val key = b.walletId to b.categoryId
            val existing = uniqueByScope[key]
            if (existing == null || b.effectiveLimitAmountPaise > existing.effectiveLimitAmountPaise) {
                uniqueByScope[key] = b
            }
        }
        val candidates = uniqueByScope.values.toList()
        if (candidates.size <= 1) return candidates

        // 2. Precompute full descendant sets (BFS) for each referenced categoryId
        val descendantsByRoot = mutableMapOf<Long, Set<Long>>()
        for (b in candidates) {
            val rootId = b.categoryId ?: continue
            if (rootId in descendantsByRoot) continue
            val result = mutableSetOf(rootId)
            val queue = ArrayDeque<Long>()
            queue.add(rootId)
            while (queue.isNotEmpty()) {
                val cur = queue.removeFirst()
                for (cat in categories) {
                    if (cat.parentCategoryId == cur && result.add(cat.id)) {
                        queue.add(cat.id)
                    }
                }
            }
            descendantsByRoot[rootId] = result
        }

        // 3. Drop any candidate strictly covered by a broader candidate
        return candidates.filter { child ->
            candidates.none { parent ->
                if (parent === child) return@none false
                val sameScope = parent.walletId == child.walletId && parent.categoryId == child.categoryId
                if (sameScope) return@none false
                val walletCovers = parent.walletId == null || parent.walletId == child.walletId
                val categoryCovers = parent.categoryId == null ||
                    (child.categoryId != null && child.categoryId in descendantsByRoot[parent.categoryId].orEmpty())
                walletCovers && categoryCovers
            }
        }
    }

    /**
     * Deduplicated total spent in paise across multiple [budgets] (e.g., for the Home combined
     * budget progress bar). If a transaction matches both a parent-category budget and a
     * child-category budget, it is counted at most once (deduped by [TransactionEntity.id]).
     */
    fun combinedBudgetsSpentPaise(
        budgets: List<BudgetEntity>,
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        wallets: List<WalletEntity> = emptyList(),
        selectedWalletId: Long? = null,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        if (budgets.isEmpty()) return 0L
        val matched = linkedMapOf<Long, Long>()
        var syntheticKey = -1L
        for (budget in budgets) {
            val window = if (budget.periodDays == 30) {
                currentCalendarMonth(nowMillis, zoneId)
            } else {
                rollingDays(budget.periodDays.coerceAtLeast(1), nowMillis, zoneId)
            }
            val effectiveWalletId = budget.walletId ?: selectedWalletId
            val scoped = scopeTransactions(
                transactions = transactions,
                wallets = wallets,
                selectedWalletId = effectiveWalletId,
                includeIncomingTransfers = false
            )
            val allowedCatIds: Set<Long>? = budget.categoryId?.let { rootId ->
                val result = mutableSetOf(rootId)
                val queue = ArrayDeque<Long>()
                queue.add(rootId)
                while (queue.isNotEmpty()) {
                    val cur = queue.removeFirst()
                    for (cat in categories) {
                        if (cat.parentCategoryId == cur && result.add(cat.id)) {
                            queue.add(cat.id)
                        }
                    }
                }
                result
            }
            for (tx in scoped) {
                if (isCounted(tx, nowMillis, zoneId) &&
                    tx.type == TxType.EXPENSE &&
                    tx.dateMillis in window &&
                    (allowedCatIds == null || tx.categoryId in allowedCatIds)
                ) {
                    val key = if (tx.id != 0L) tx.id else syntheticKey--
                    matched.putIfAbsent(key, tx.effectiveAmountPaise)
                }
            }
        }
        return matched.values.sum()
    }

    /**
     * Shared Home-screen widget snapshot calculation (used by both MainActivity and LedgeKitBackgroundWorker).
     * Uses primary-currency scoping and [isCounted] so widget numbers always match Home.
     */
    fun computeWidgetSnapshot(
        transactions: List<TransactionEntity>,
        wallets: List<WalletEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): WidgetSpendSnapshot {
        val scoped = scopeTransactions(
            transactions = transactions,
            wallets = wallets,
            selectedWalletId = null,
            includeIncomingTransfers = false
        )
        val today = expensePaise(scoped, todayRange(nowMillis, zoneId), nowMillis, zoneId)
        val month = expensePaise(scoped, currentCalendarMonth(nowMillis, zoneId), nowMillis, zoneId)
        return WidgetSpendSnapshot(
            todaySpendPaise = today,
            monthSpendPaise = month,
            currencySymbol = primaryCurrencySymbol(wallets)
        )
    }
}
