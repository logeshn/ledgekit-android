package com.ledgekit.app.data

import java.util.Locale
import kotlin.math.abs

/**
 * Aggregated loan/debt ledger for a single person or counterparty.
 *
 * Sign convention:
 * - [netBalancePaise] > 0 -> Counterparty owes YOU (net lent).
 * - [netBalancePaise] < 0 -> You owe COUNTERPARTY (net borrowed).
 * - [netBalancePaise] == 0 -> Settled.
 */
data class PersonLoanSummary(
    val personKey: String,
    val displayName: String,
    val lentPaise: Long,
    val borrowedPaise: Long,
    val netBalancePaise: Long,
    val transactionCount: Int,
    val lastDateMillis: Long,
    val transactions: List<TransactionEntity>
) {
    val isSettled: Boolean get() = netBalancePaise == 0L
    val theyOweYou: Boolean get() = netBalancePaise > 0L
    val youOweThem: Boolean get() = netBalancePaise < 0L
    val absNetBalancePaise: Long get() = abs(netBalancePaise)
}

data class LoansOverview(
    val totalTheyOweYouPaise: Long,
    val totalYouOweThemPaise: Long,
    val activeCount: Int,
    val settledCount: Int,
    val people: List<PersonLoanSummary>
)

/**
 * Pure-JVM People-Based Loans & Debts engine (zero Room schema changes).
 *
 * Recognizes:
 * 1. Transactions with [TxType.LENT] or [TxType.BORROWED]
 * 2. Any transaction whose note contains `[Loan: <Person Name>]` (such as imported
 *    Cashew `objectives` of `type = 1` linked via `objective_loan_fk`).
 */
object LoanDebtEngine {

    private val LOAN_MARKER_REGEX = Regex("""\[Loan:\s*([^\]]+)\]""", RegexOption.IGNORE_CASE)
    private val SUFFIX_CLEAN_REGEX = Regex("""\s*[-–—]\s*(debt|lent|loan|borrowed)$""", RegexOption.IGNORE_CASE)

    fun extractLoanPersonFromNote(note: String): String? {
        if (note.isBlank()) return null
        val match = LOAN_MARKER_REGEX.find(note) ?: return null
        return match.groupValues[1].trim().takeIf { it.isNotEmpty() }
    }

    fun appendLoanMarker(note: String, personName: String): String {
        val clean = personName.trim()
        if (clean.isEmpty()) return note
        if (extractLoanPersonFromNote(note)?.equals(clean, ignoreCase = true) == true) return note
        val marker = "[Loan: $clean]"
        val base = note.trim()
        return if (base.isEmpty()) marker else "$base $marker"
    }

    fun normalizeDisplayName(raw: String): String {
        val trimmed = raw.trim()
        val stripped = SUFFIX_CLEAN_REGEX.replace(trimmed, "").trim()
        return stripped.ifEmpty { trimmed }.ifEmpty { "Unknown" }
    }

    fun compute(
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity> = emptyList()
    ): LoansOverview {
        val catById = categories.associateBy { it.id }
        val grouped = linkedMapOf<String, MutableList<Pair<String, TransactionEntity>>>()

        for (tx in transactions) {
            val markerPerson = extractLoanPersonFromNote(tx.note)
            val isExplicitLoanType = tx.type == TxType.LENT || tx.type == TxType.BORROWED
            if (!isExplicitLoanType && markerPerson == null) continue

            val rawName = markerPerson
                ?: tx.title.trim().takeIf { it.isNotEmpty() }
                ?: catById[tx.categoryId]?.name?.trim()?.takeIf { it.isNotEmpty() }
                ?: "Unknown"

            val display = normalizeDisplayName(rawName)
            val key = display.lowercase(Locale.US)
            grouped.getOrPut(key) { mutableListOf() }.add(display to tx)
        }

        val summaries = grouped.map { (key, entries) ->
            val displayName = entries.first().first
            var lent = 0L
            var borrowed = 0L
            var lastDate = 0L

            for ((_, tx) in entries) {
                val amt = tx.effectiveAmountPaise.coerceAtLeast(0L)
                if (tx.dateMillis > lastDate) lastDate = tx.dateMillis
                when (tx.type) {
                    TxType.LENT, TxType.EXPENSE -> lent += amt
                    TxType.BORROWED, TxType.INCOME -> borrowed += amt
                    else -> { /* transfers do not alter loan balance */ }
                }
            }

            PersonLoanSummary(
                personKey = key,
                displayName = displayName,
                lentPaise = lent,
                borrowedPaise = borrowed,
                netBalancePaise = lent - borrowed,
                transactionCount = entries.size,
                lastDateMillis = lastDate,
                transactions = entries.map { it.second }.sortedByDescending { it.dateMillis }
            )
        }.sortedWith(
            compareBy<PersonLoanSummary> { it.isSettled }
                .thenByDescending { it.absNetBalancePaise }
                .thenByDescending { it.lastDateMillis }
        )

        val theyOwe = summaries.filter { it.theyOweYou }.sumOf { it.netBalancePaise }
        val youOwe = summaries.filter { it.youOweThem }.sumOf { abs(it.netBalancePaise) }
        val active = summaries.count { !it.isSettled }
        val settled = summaries.count { it.isSettled }

        return LoansOverview(
            totalTheyOweYouPaise = theyOwe,
            totalYouOweThemPaise = youOwe,
            activeCount = active,
            settledCount = settled,
            people = summaries
        )
    }

    /**
     * Builds an offsetting repayment or settlement transaction for [summary].
     * - If they owe you (`theyOweYou == true`), receiving repayment records [TxType.BORROWED]
     *   (inflow offsetting lent balance).
     * - If you owe them (`youOweThem == true`), paying back records [TxType.LENT]
     *   (outflow offsetting borrowed balance).
     */
    fun buildSettlementTransaction(
        summary: PersonLoanSummary,
        repaymentPaise: Long,
        walletId: Long,
        categoryId: Long,
        note: String = "",
        nowMillis: Long = System.currentTimeMillis()
    ): TransactionEntity {
        val safePaise = repaymentPaise.coerceAtLeast(1L)
        val isFull = safePaise >= summary.absNetBalancePaise
        val offsettingType = if (summary.theyOweYou) TxType.BORROWED else TxType.LENT
        val actionLabel = if (isFull) "Settled" else "Repayment"
        val finalNote = appendLoanMarker(
            BudgetEnhancementsStore.setBudgetExcluded(note, excluded = true),
            summary.displayName
        )
        return TransactionEntity(
            walletId = walletId,
            categoryId = categoryId,
            title = "${summary.displayName} • $actionLabel",
            note = finalNote,
            amount = Money.fromPaise(safePaise),
            amountPaise = safePaise,
            type = offsettingType,
            dateMillis = nowMillis,
            isPaid = true
        )
    }
}
