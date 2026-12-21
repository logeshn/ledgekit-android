package com.ledgekit.app.data

import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs

/**
 * Reconciles parsed statement entries against existing LedgeKit transactions,
 * wallets, categories, and associated title / UPI ID rules without mutating the database.
 */
object StatementImportReconciler {

    private val REF_NUMBER_REGEX = Regex("\\b[0-9]{10,20}\\b")
    private val EXPLICIT_REF_REGEX = Regex("(?i)\\b(?:ref|utr|rrn|txn|txnid|reference)\\s*[:#\\-]?\\s*([a-z0-9]{6,24})\\b")
    private val LAST_FOUR_REGEX = Regex("(?<!\\d)(\\d{4})(?!\\d)")
    private val UPI_ID_REGEX = Regex(
        "(?i)(?<![a-z0-9._-])([a-z0-9][a-z0-9._-]{1,63}@[a-z][a-z0-9]{1,24})(?![a-z0-9.])"
    )
    private val EMAIL_PROVIDER_HANDLES = setOf(
        "gmail", "yahoo", "outlook", "hotmail", "icloud", "protonmail",
        "live", "msn", "ymail", "rediffmail", "aol", "zoho"
    )
    private const val NEAR_AMOUNT_TOLERANCE_PAISE = 1_000L // ±₹10.00 on same calendar day

    /**
     * Extracts and normalizes (lowercase) the first UPI ID (e.g. `merchant@okaxis`,
     * `paytm.xx11lve@pty`) from the given text fields, ignoring email addresses.
     */
    fun extractUpiId(vararg texts: String?): String? {
        for (raw in texts) {
            if (raw.isNullOrBlank()) continue
            for (match in UPI_ID_REGEX.findAll(raw)) {
                val candidate = match.groupValues[1].trim().lowercase(Locale.US)
                val handle = candidate.substringAfter('@', "")
                if (handle.isNotEmpty() && handle !in EMAIL_PROVIDER_HANDLES) {
                    return candidate
                }
            }
        }
        return null
    }

    /**
     * Formats a category or subcategory for display with its emoji and parent path
     * (e.g. `🍽️ Food › Dining` or `🍽️ Food`).
     */
    fun formatCategoryDisplayName(
        categoryId: Long,
        categoryMap: Map<Long, CategoryEntity>
    ): String {
        val cat = categoryMap[categoryId] ?: return "Uncategorized"
        val emoji = CategoryEmojiHelper.emojiFor(cat)
        val parentName = cat.parentCategoryId?.let { categoryMap[it]?.name }
        return if (!parentName.isNullOrBlank()) {
            "$emoji $parentName › ${cat.name}"
        } else {
            "$emoji ${cat.name}"
        }
    }

    /**
     * Applies an edited item to the review list. When [applyToSameUpiId] is true and the item
     * has a detected UPI ID, all other rows sharing the same normalized UPI ID and matching
     * income/expense polarity automatically receive the same category, while remaining editable.
     *
     * @return updated list and the number of *other* items whose category was auto-updated.
     */
    fun applyCategoryEdit(
        items: List<ReviewableStatementItem>,
        updatedItem: ReviewableStatementItem,
        applyToSameUpiId: Boolean = true
    ): Pair<List<ReviewableStatementItem>, Int> {
        val targetUpi = updatedItem.upiId?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() }
        val targetIsIncome = updatedItem.selectedType == TxType.INCOME
        val targetAmountPaise = updatedItem.entry.amountPaise
        val targetTitle = updatedItem.editedTitle.trim()
        var peerUpdatedCount = 0

        val updatedList = items.map { existing ->
            when {
                existing.entry.id == updatedItem.entry.id -> updatedItem
                applyToSameUpiId &&
                    targetUpi != null &&
                    existing.upiId?.trim()?.lowercase(Locale.US) == targetUpi &&
                    (existing.selectedType == TxType.INCOME) == targetIsIncome -> {
                    val sameExactAmount = existing.entry.amountPaise == targetAmountPaise
                    val nextTitle = if (sameExactAmount && targetTitle.isNotBlank()) {
                        targetTitle
                    } else {
                        existing.editedTitle
                    }
                    val changed = existing.selectedCategoryId != updatedItem.selectedCategoryId ||
                        existing.editedTitle != nextTitle
                    if (changed) {
                        peerUpdatedCount++
                    }
                    existing.copy(
                        selectedCategoryId = updatedItem.selectedCategoryId,
                        editedTitle = nextTitle
                    )
                }
                else -> existing
            }
        }
        return updatedList to peerUpdatedCount
    }

    /**
     * Splits a single reviewable statement item into multiple categorized/tagged items
     * in-place, assigning unique `entry.id` and `sourceOrderId` suffixes so Room dedupe
     * accepts every split leg cleanly.
     */
    fun splitStatementItem(
        items: List<ReviewableStatementItem>,
        targetItemId: String,
        parts: List<StatementSplitPart>
    ): List<ReviewableStatementItem> {
        val validParts = parts.filter { it.amountPaise > 0L }
        if (validParts.size < 2) return items
        return items.flatMap { existing ->
            if (existing.entry.id != targetItemId) {
                listOf(existing)
            } else {
                validParts.mapIndexed { idx, part ->
                    val partNum = idx + 1
                    val cleanTitle = part.title.trim().ifBlank { "${existing.editedTitle} ($partNum)" }
                    val newEntry = existing.entry.copy(
                        id = "${existing.entry.id}_split_$partNum",
                        title = cleanTitle,
                        amountPaise = part.amountPaise
                    )
                    existing.copy(
                        entry = newEntry,
                        sourceOrderId = "${existing.sourceOrderId}#split$partNum",
                        selectedCategoryId = part.categoryId,
                        editedTitle = cleanTitle,
                        editedNote = part.note.trim(),
                        isSelected = true
                    )
                }
            }
        }
    }

    /**
     * Appends one or more `#tags` (via [TransactionTagEngine]) to the `editedNote`
     * of every reviewable item in [targetItemIds].
     */
    fun applyTagsToItems(
        items: List<ReviewableStatementItem>,
        targetItemIds: Set<String>,
        rawTags: List<String>
    ): List<ReviewableStatementItem> {
        val normalized = rawTags.mapNotNull { t ->
            TransactionTagEngine.normalizeTag(t).takeIf { it.isNotEmpty() }
        }.distinct()
        if (targetItemIds.isEmpty() || normalized.isEmpty()) return items
        return items.map { item ->
            if (item.entry.id !in targetItemIds) {
                item
            } else {
                var nextNote = item.editedNote
                for (tag in normalized) {
                    nextNote = TransactionTagEngine.appendTag(nextNote, tag)
                }
                item.copy(editedNote = nextNote)
            }
        }
    }

    /**
     * Title suggestion paired with its learned category/subcategory ID and frequency.
     */
    data class TitleCategorySuggestion(
        val title: String,
        val categoryId: Long,
        val count: Int
    )

    /**
     * Builds ranked title suggestions from saved Associated Titles and existing LedgeKit
     * transactions matching the current income/expense polarity.
     */
    fun buildTitleSuggestions(
        isIncome: Boolean,
        categories: List<CategoryEntity>,
        associatedTitles: List<AssociatedTitleEntity>,
        existingTransactions: List<TransactionEntity>
    ): List<TitleCategorySuggestion> {
        val categoryById = categories.associateBy { it.id }
        val map = LinkedHashMap<String, TitleCategorySuggestion>()

        // 1. Real transaction history first (newest first, upgrading parent-only to subcategory if present)
        existingTransactions
            .asSequence()
            .filter { (it.type == TxType.INCOME) == isIncome }
            .sortedByDescending { it.dateMillis }
            .forEach { tx ->
                val clean = tx.title.trim()
                val cat = categoryById[tx.categoryId]
                if (clean.isNotBlank() && cat != null && cat.isIncome == isIncome) {
                    val key = clean.lowercase(Locale.US)
                    val prev = map[key]
                    if (prev == null) {
                        map[key] = TitleCategorySuggestion(clean, tx.categoryId, 1)
                    } else {
                        val prevIsSub = categoryById[prev.categoryId]?.parentCategoryId != null
                        val curIsSub = cat.parentCategoryId != null
                        val bestCatId = if (!prevIsSub && curIsSub) tx.categoryId else prev.categoryId
                        map[key] = prev.copy(categoryId = bestCatId, count = prev.count + 1)
                    }
                }
            }

        // 2. Associated titles fill in unseen titles (or upgrade a parent-only history entry to a subcategory)
        associatedTitles.asReversed().forEach { rule ->
            val cat = categoryById[rule.categoryId]
            val clean = rule.title.trim()
            if (cat != null && cat.isIncome == isIncome && clean.isNotBlank() && extractUpiId(clean) == null) {
                val key = clean.lowercase(Locale.US)
                val prev = map[key]
                if (prev == null) {
                    map[key] = TitleCategorySuggestion(clean, rule.categoryId, 2)
                } else {
                    val prevIsSub = categoryById[prev.categoryId]?.parentCategoryId != null
                    if (!prevIsSub && cat.parentCategoryId != null) {
                        map[key] = prev.copy(categoryId = rule.categoryId)
                    }
                }
            }
        }

        return map.values.sortedByDescending { it.count }
    }

    /**
     * Resolves the best matching category or subcategory ID for a user-edited title.
     * Checks saved Associated Titles, existing transaction history, direct category/subcategory
     * names, and built-in merchant heuristics. Returns null if no specific match is found.
     */
    fun suggestCategoryIdForTitle(
        title: String,
        isIncome: Boolean,
        categories: List<CategoryEntity>,
        associatedTitles: List<AssociatedTitleEntity> = emptyList(),
        existingTransactions: List<TransactionEntity> = emptyList()
    ): Long? {
        val clean = title.trim()
        if (clean.length < 2 || categories.isEmpty()) return null
        val lower = clean.lowercase(Locale.US)
        val categoryById = categories.associateBy { it.id }
        val pool = categories.filter { it.isIncome == isIncome }.ifEmpty { categories }

        // 1. Exact title match in existing transaction history (newest subcategory match wins over stale parent-only rules)
        val exactHistory = existingTransactions
            .filter {
                (it.type == TxType.INCOME) == isIncome &&
                    it.title.trim().equals(clean, ignoreCase = true) &&
                    categoryById[it.categoryId]?.isIncome == isIncome
            }
        exactHistory
            .filter { categoryById[it.categoryId]?.parentCategoryId != null }
            .maxByOrNull { it.dateMillis }
            ?.let { return it.categoryId }
        exactHistory
            .maxByOrNull { it.dateMillis }
            ?.let { return it.categoryId }

        // 2. Exact match in Associated Titles (prefer subcategory over parent-only)
        val exactAssoc = associatedTitles.filter { rule ->
            rule.title.trim().equals(clean, ignoreCase = true) &&
                categoryById[rule.categoryId]?.isIncome == isIncome
        }
        exactAssoc
            .lastOrNull { categoryById[it.categoryId]?.parentCategoryId != null }
            ?.let { return it.categoryId }
        exactAssoc.lastOrNull()?.let { return it.categoryId }

        // 3. Substring Associated Titles rule match (prefer subcategory over parent-only)
        val subAssoc = associatedTitles.filter { rule ->
            val key = rule.title.trim().lowercase(Locale.US)
            !rule.isExactMatch &&
                key.length >= 2 &&
                lower.contains(key) &&
                categoryById[rule.categoryId]?.isIncome == isIncome
        }
        subAssoc
            .lastOrNull { categoryById[it.categoryId]?.parentCategoryId != null }
            ?.let { return it.categoryId }
        subAssoc.lastOrNull()?.let { return it.categoryId }

        // 4. Direct category or subcategory name match (prefers exact subcategory if typed)
        pool.firstOrNull { it.parentCategoryId != null && it.name.equals(clean, ignoreCase = true) }
            ?.let { return it.id }
        CategoryMatcher.find(clean, pool)?.let { return it.id }

        // 5. Shared BackupAndCsvManager & extended heuristics
        BackupAndCsvManager.suggestCategoryId(lower, categories, isIncome)?.let { return it }
        return matchExtendedHeuristics(lower, isIncome, pool)?.id
    }

    fun buildSourceOrderId(
        entry: ParsedStatementEntry,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val cleanRef = entry.referenceId?.trim()?.uppercase(Locale.US)
            ?.replace(Regex("[^A-Z0-9]"), "")
            ?.takeIf { it.length >= 6 }
        if (cleanRef != null) {
            return "stmt:ref:$cleanRef"
        }
        val localDay = Instant.ofEpochMilli(entry.dateMillis).atZone(zoneId).toLocalDate().toString()
        val normTitle = entry.title.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), " ").trim()
        val raw = "$localDay|${entry.amountPaise}|${entry.type}|$normTitle"
        return "stmt:fp:${sha256Hex(raw).take(24)}"
    }

    fun reconcile(
        entries: List<ParsedStatementEntry>,
        existingTransactions: List<TransactionEntity>,
        wallets: List<WalletEntity>,
        categories: List<CategoryEntity>,
        associatedTitles: List<AssociatedTitleEntity> = emptyList(),
        defaultWalletId: Long? = null,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<ReviewableStatementItem> {
        val fallbackWalletId = defaultWalletId
            ?.takeIf { id -> wallets.any { it.id == id } }
            ?: wallets.firstOrNull()?.id
            ?: 1L

        val existingBySourceId = HashMap<String, TransactionEntity>()
        val existingByNoteRef = HashMap<String, TransactionEntity>()
        val existingUpiCategoryHistory = HashMap<Pair<String, Boolean>, Long>()
        val existingUpiAmountTitleHistory = HashMap<Triple<String, Long, Boolean>, String>()
        val existingUpiAmountCategoryHistory = HashMap<Triple<String, Long, Boolean>, Long>()
        val validCategoryIds = categories.map { it.id }.toHashSet()

        for (tx in existingTransactions.sortedByDescending { it.dateMillis }) {
            val normSrc = tx.sourceOrderId?.trim()?.lowercase(Locale.US).orEmpty()
            if (normSrc.isNotEmpty()) {
                existingBySourceId.putIfAbsent(normSrc, tx)
            }
            if (tx.note.isNotBlank()) {
                REF_NUMBER_REGEX.findAll(tx.note).forEach { m ->
                    existingByNoteRef.putIfAbsent(m.value.lowercase(Locale.US), tx)
                }
            }
            if (normSrc.startsWith("stmt:ref:")) {
                existingByNoteRef.putIfAbsent(normSrc.substringAfter("stmt:ref:"), tx)
            }
            val txUpi = extractUpiId(tx.title, tx.note)
            if (txUpi != null) {
                val isInc = tx.type == TxType.INCOME
                val exactKey = Triple(txUpi, tx.effectiveAmountPaise, isInc)
                val cleanTitle = tx.title.trim()
                if (cleanTitle.isNotBlank() && !cleanTitle.equals(txUpi, ignoreCase = true)) {
                    existingUpiAmountTitleHistory.putIfAbsent(exactKey, cleanTitle)
                }
                if (tx.categoryId in validCategoryIds) {
                    existingUpiCategoryHistory.putIfAbsent(txUpi to isInc, tx.categoryId)
                    existingUpiAmountCategoryHistory.putIfAbsent(exactKey, tx.categoryId)
                }
            }
        }

        val existingByDay = existingTransactions.groupBy {
            Instant.ofEpochMilli(it.dateMillis).atZone(zoneId).toLocalDate()
        }
        val seenBatchSourceIds = HashSet<String>()
        val seenBatchAmountDayType = HashSet<String>()

        return entries.map { entry ->
            val sourceOrderId = buildSourceOrderId(entry, zoneId)
            val normSourceId = sourceOrderId.lowercase(Locale.US)
            val normRef = entry.referenceId?.trim()?.lowercase(Locale.US)
                ?.replace(Regex("[^a-z0-9]"), "")
            val normSecRef = entry.secondaryRefId?.trim()?.lowercase(Locale.US)
                ?.replace(Regex("[^a-z0-9]"), "")

            val exactRefTx = existingBySourceId[normSourceId]
                ?: normRef?.takeIf { it.length >= 8 }?.let { existingByNoteRef[it] }
                ?: normSecRef?.takeIf { it.length >= 8 }?.let { existingByNoteRef[it] }

            val entryDay = Instant.ofEpochMilli(entry.dateMillis).atZone(zoneId).toLocalDate()
            val (matchStatus, matchReason, matchedExistingTx) = when {
                !entry.isSuccessfulStatus -> {
                    Triple(StatementMatchStatus.SKIPPED_STATUS, "Status: ${entry.status}", null)
                }
                exactRefTx != null -> {
                    Triple(
                        StatementMatchStatus.DUPLICATE_REFERENCE,
                        "Matching reference already in LedgeKit",
                        exactRefTx
                    )
                }
                !seenBatchSourceIds.add(normSourceId) -> {
                    Triple(
                        StatementMatchStatus.DUPLICATE_REFERENCE,
                        "Duplicate entry inside this statement",
                        null
                    )
                }
                else -> {
                    val fuzzyMatch = findSameDayMatch(entry, existingByDay[entryDay].orEmpty())
                    if (fuzzyMatch != null) {
                        val diffPaise = entry.amountPaise - fuzzyMatch.effectiveAmountPaise
                        val matchTitle = fuzzyMatch.title.trim().take(32)
                        val titleSuffix = if (matchTitle.isNotEmpty()) " • $matchTitle" else ""
                        val reason = when {
                            diffPaise == 0L -> "Same day & exact amount$titleSuffix"
                            diffPaise > 0L -> "Same day (+${Money.format(Money.fromPaise(diffPaise), "₹")})$titleSuffix"
                            else -> "Same day (-${Money.format(Money.fromPaise(abs(diffPaise)), "₹")})$titleSuffix"
                        }
                        Triple(StatementMatchStatus.POSSIBLE_DUPLICATE, reason, fuzzyMatch)
                    } else if (!seenBatchAmountDayType.add(buildBatchFuzzyKey(entry, zoneId))) {
                        Triple(
                            StatementMatchStatus.POSSIBLE_DUPLICATE,
                            "Duplicate amount & date in this batch",
                            null
                        )
                    } else {
                        Triple(StatementMatchStatus.NEW, null, null)
                    }
                }
            }

            val detectedUpiId = extractUpiId(entry.rawDetails, entry.title)
            val matchedWalletId = matchWalletId(entry.accountHint, wallets) ?: fallbackWalletId
            val matchedToWalletId = if (entry.type == TxType.TRANSFER) {
                matchWalletId(entry.toAccountHint, wallets)?.takeUnless { it == matchedWalletId }
                    ?: wallets.firstOrNull { it.id != matchedWalletId }?.id
            } else {
                null
            }
            val exactUpiAmountKey = detectedUpiId?.let {
                Triple(it, entry.amountPaise, entry.type == TxType.INCOME)
            }
            val exactMatchedCatId = exactUpiAmountKey?.let { existingUpiAmountCategoryHistory[it] }
            val suggestedCatId = exactMatchedCatId ?: resolveCategoryId(
                entry = entry,
                categories = categories,
                associatedTitles = associatedTitles,
                detectedUpiId = detectedUpiId,
                existingUpiCategoryHistory = existingUpiCategoryHistory
            )
            val resolvedTitle = exactUpiAmountKey?.let { existingUpiAmountTitleHistory[it] } ?: entry.title

            ReviewableStatementItem(
                entry = entry,
                sourceOrderId = sourceOrderId,
                matchStatus = matchStatus,
                matchReason = matchReason,
                selectedWalletId = matchedWalletId,
                selectedToWalletId = matchedToWalletId,
                selectedCategoryId = suggestedCatId,
                selectedType = entry.type,
                editedTitle = resolvedTitle,
                upiId = detectedUpiId,
                matchedExistingTransaction = matchedExistingTx,
                isSelected = matchStatus == StatementMatchStatus.NEW && entry.isSuccessfulStatus
            )
        }
    }

    fun buildStatementProvenanceLine(item: ReviewableStatementItem): String {
        val entry = item.entry
        val parts = buildList {
            if (!item.upiId.isNullOrBlank()) add("UPI: ${item.upiId}")
            if (!entry.referenceId.isNullOrBlank()) add("Ref: ${entry.referenceId}")
            if (!entry.secondaryRefId.isNullOrBlank() && entry.secondaryRefId != entry.referenceId) {
                add("Txn: ${entry.secondaryRefId}")
            }
            if (!entry.accountHint.isNullOrBlank()) add(entry.accountHint)
            if (isEmpty() && entry.rawDetails.isNotBlank()) {
                add(entry.rawDetails.take(160))
            }
        }
        return parts.joinToString(" • ").ifBlank { "Imported from ${entry.sourceApp}" }
    }

    fun buildTransactionEntity(item: ReviewableStatementItem): TransactionEntity {
        val entry = item.entry
        val cleanTitle = Money.sanitizeText(item.editedTitle.ifBlank { entry.title })
            .ifBlank { "Payment" }
        val userNote = Money.sanitizeText(item.editedNote.trim())
        val provenance = buildStatementProvenanceLine(item)
        val noteParts = buildList {
            if (userNote.isNotBlank()) add(userNote)
            val userAlreadyUsedProvenance = userNote.isNotBlank() &&
                provenance.isNotBlank() &&
                userNote.contains(provenance, ignoreCase = true)
            if (!userAlreadyUsedProvenance) {
                add("Imported from ${entry.sourceApp}")
                if (!item.upiId.isNullOrBlank()) add("UPI: ${item.upiId}")
                if (!entry.referenceId.isNullOrBlank()) add("Ref: ${entry.referenceId}")
                if (!entry.secondaryRefId.isNullOrBlank() && entry.secondaryRefId != entry.referenceId) {
                    add("Txn: ${entry.secondaryRefId}")
                }
                if (!entry.accountHint.isNullOrBlank()) add("Account: ${entry.accountHint}")
                val detailsAlreadyCovered = entry.rawDetails.equals(cleanTitle, ignoreCase = true) ||
                    (!item.upiId.isNullOrBlank() && entry.rawDetails.equals(item.upiId, ignoreCase = true))
                if (entry.rawDetails.isNotBlank() && !detailsAlreadyCovered) {
                    add(entry.rawDetails.take(160))
                }
            }
        }
        val tx = TransactionEntity(
            walletId = item.selectedWalletId,
            toWalletId = if (item.selectedType == TxType.TRANSFER) item.selectedToWalletId else null,
            categoryId = item.selectedCategoryId,
            title = cleanTitle,
            note = Money.sanitizeText(noteParts.joinToString(" • ").take(400)),
            amount = Money.fromPaise(entry.amountPaise),
            amountPaise = entry.amountPaise,
            type = item.selectedType,
            dateMillis = entry.dateMillis,
            isPaid = true,
            sourceOrderId = item.sourceOrderId
        )
        return LedgerInvariants.synchronizeTransactionAmounts(tx)
    }

    /**
     * Merges bank/UPI provenance details (and optionally the incoming amount on a ±₹10 near-match)
     * into an existing LedgeKit transaction without creating a duplicate row.
     */
    fun buildMergedTransaction(
        existing: TransactionEntity,
        incoming: ReviewableStatementItem,
        useIncomingAmount: Boolean = false
    ): TransactionEntity {
        val provenance = buildStatementProvenanceLine(incoming).trim()
        val existingNote = existing.note.trim()
        val mergedNote = when {
            provenance.isBlank() -> existingNote
            existingNote.isBlank() -> provenance
            existingNote.contains(provenance, ignoreCase = true) -> existingNote
            else -> "$existingNote • $provenance"
        }
        val mergedSourceOrderId = existing.sourceOrderId?.takeIf { it.isNotBlank() }
            ?: incoming.sourceOrderId
        val nextAmountPaise = if (useIncomingAmount) incoming.entry.amountPaise else existing.effectiveAmountPaise
        val updated = existing.copy(
            note = Money.sanitizeText(mergedNote.take(400)),
            sourceOrderId = mergedSourceOrderId,
            amount = Money.fromPaise(nextAmountPaise),
            amountPaise = nextAmountPaise
        )
        return LedgerInvariants.synchronizeTransactionAmounts(updated)
    }

    internal fun matchWalletId(accountHint: String?, wallets: List<WalletEntity>): Long? {
        if (accountHint.isNullOrBlank() || wallets.isEmpty()) return null
        val hintLower = accountHint.lowercase(Locale.US)

        // 1. Last-4 account/card digits match (strongest signal, e.g. 7648, 0020, 7622)
        val digits = LAST_FOUR_REGEX.findAll(accountHint).map { it.groupValues[1] }.toList()
        for (last4 in digits) {
            wallets.firstOrNull { it.name.contains(last4) }?.let { return it.id }
        }

        // 2. Bank / card brand keyword match
        val bankAliases = listOf(
            listOf("state bank", "sbi"),
            listOf("icici", "rupay"),
            listOf("axis"),
            listOf("hdfc"),
            listOf("indian overseas", "iob"),
            listOf("indian bank"),
            listOf("kotak"),
            listOf("canara"),
            listOf("federal"),
            listOf("idfc"),
            listOf("yes bank"),
            listOf("paytm"),
            listOf("pluxee", "sodexo", "meal card"),
            listOf("gift card", "wallet")
        )
        for (group in bankAliases) {
            if (group.any { hintLower.contains(it) }) {
                wallets.firstOrNull { w ->
                    val wn = w.name.lowercase(Locale.US)
                    group.any { wn.contains(it) }
                }?.let { return it.id }
            }
        }

        return null
    }

    private fun extractEntryReferences(entry: ParsedStatementEntry): Set<String> = buildSet {
        entry.referenceId?.trim()?.lowercase(Locale.US)?.replace(Regex("[^a-z0-9]"), "")
            ?.takeIf { it.length >= 6 && it.any(Char::isDigit) }?.let(::add)
        entry.secondaryRefId?.trim()?.lowercase(Locale.US)?.replace(Regex("[^a-z0-9]"), "")
            ?.takeIf { it.length >= 6 && it.any(Char::isDigit) }?.let(::add)
    }

    private fun extractTransactionReferences(tx: TransactionEntity): Set<String> = buildSet {
        val srcId = tx.sourceOrderId.orEmpty().trim()
        if (srcId.startsWith("stmt:ref:", ignoreCase = true)) {
            srcId.substringAfter("stmt:ref:").lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]"), "")
                .takeIf { it.length >= 6 && it.any(Char::isDigit) }?.let(::add)
        }
        if (tx.note.isNotBlank()) {
            EXPLICIT_REF_REGEX.findAll(tx.note).forEach { m ->
                val ref = m.groupValues[1].lowercase(Locale.US)
                if (ref.length >= 6 && ref.any(Char::isDigit)) add(ref)
            }
            REF_NUMBER_REGEX.findAll(tx.note).forEach { m ->
                add(m.value.lowercase(Locale.US))
            }
        }
    }

    /**
     * Matches an incoming entry against existing transactions on the SAME calendar day
     * whose amount is either exact or within ±₹10 ([NEAR_AMOUNT_TOLERANCE_PAISE]).
     * Never matches across different days or when both sides carry distinct bank/UPI refs.
     */
    private fun buildBatchFuzzyKey(entry: ParsedStatementEntry, zoneId: ZoneId): String {
        val day = Instant.ofEpochMilli(entry.dateMillis).atZone(zoneId).toLocalDate()
        return "${entry.amountPaise}|${entry.type}|$day"
    }

    private fun findSameDayMatch(
        entry: ParsedStatementEntry,
        sameDayTxs: List<TransactionEntity>
    ): TransactionEntity? {
        if (sameDayTxs.isEmpty()) return null
        val entryRefs = extractEntryReferences(entry)
        return sameDayTxs
            .asSequence()
            .filter { tx ->
                if (tx.type != entry.type) return@filter false
                val amountDiff = abs(tx.effectiveAmountPaise - entry.amountPaise)
                if (amountDiff > NEAR_AMOUNT_TOLERANCE_PAISE) return@filter false
                if (entryRefs.isNotEmpty()) {
                    val txRefs = extractTransactionReferences(tx)
                    if (txRefs.isNotEmpty() && entryRefs.none { it in txRefs }) {
                        return@filter false
                    }
                }
                true
            }
            .minWithOrNull(
                compareBy<TransactionEntity> { abs(it.effectiveAmountPaise - entry.amountPaise) }
                    .thenBy { abs(it.dateMillis - entry.dateMillis) }
            )
    }

    internal fun resolveCategoryId(
        entry: ParsedStatementEntry,
        categories: List<CategoryEntity>,
        associatedTitles: List<AssociatedTitleEntity>,
        detectedUpiId: String? = extractUpiId(entry.rawDetails, entry.title),
        existingUpiCategoryHistory: Map<Pair<String, Boolean>, Long> = emptyMap()
    ): Long {
        if (categories.isEmpty()) return 1L
        val isIncome = entry.type == TxType.INCOME
        val categoryById = categories.associateBy { it.id }
        val titleLower = entry.title.lowercase(Locale.US)
        val detailsLower = "${entry.title} ${entry.rawDetails}".lowercase(Locale.US)

        // 1. Learned UPI ID rules (explicit AssociatedTitle rules first, then recent transaction history)
        if (!detectedUpiId.isNullOrBlank()) {
            associatedTitles.lastOrNull { rule ->
                rule.title.trim().equals(detectedUpiId, ignoreCase = true) &&
                    categoryById[rule.categoryId]?.isIncome == isIncome
            }?.let { return it.categoryId }

            existingUpiCategoryHistory[detectedUpiId to isIncome]?.let { histCatId ->
                if (categoryById[histCatId]?.isIncome == isIncome) return histCatId
            }
        }

        // 2. User's AssociatedTitle auto-rules
        associatedTitles.lastOrNull { rule ->
            val key = rule.title.trim().lowercase(Locale.US)
            key.isNotEmpty() &&
                categoryById[rule.categoryId] != null &&
                if (rule.isExactMatch) titleLower == key else detailsLower.contains(key)
        }?.let { matched ->
            return matched.categoryId
        }

        // 3. Shared BackupAndCsvManager smart rules
        BackupAndCsvManager.suggestCategoryId(detailsLower, categories, isIncome)?.let { return it }

        // 4. Extended UPI / utility / telecom / reward heuristics
        val pool = categories.filter { it.isIncome == isIncome }.ifEmpty { categories }
        val extendedMatch = matchExtendedHeuristics(detailsLower, isIncome, pool)
        if (extendedMatch != null) return extendedMatch.id

        // 5. Fallback to an Other / Misc / General / Uncategorized category (never arbitrary alphabetical first like Accessories)
        val fallback = pool.firstOrNull {
            val n = it.name.trim()
            n.equals("Other", ignoreCase = true) ||
                n.equals("Others", ignoreCase = true) ||
                n.equals("Misc", ignoreCase = true) ||
                n.equals("Miscellaneous", ignoreCase = true) ||
                n.equals("Other Expense", ignoreCase = true) ||
                n.equals("Other Expenses", ignoreCase = true) ||
                n.equals("Other Income", ignoreCase = true) ||
                n.equals("General", ignoreCase = true) ||
                n.equals("Uncategorized", ignoreCase = true)
        } ?: pool.firstOrNull {
            val n = it.name.lowercase(Locale.US)
            it.parentCategoryId == null && ("other" in n || "misc" in n || "uncategor" in n)
        } ?: pool.firstOrNull { it.parentCategoryId == null } ?: pool.first()
        return fallback.id
    }

    private fun matchExtendedHeuristics(
        detailsLower: String,
        isIncome: Boolean,
        pool: List<CategoryEntity>
    ): CategoryEntity? {
        return if (isIncome) {
            when {
                detailsLower.contains("reward") || detailsLower.contains("cashback") ||
                    detailsLower.contains("npci bhim") ->
                    CategoryMatcher.findFirst(arrayOf("Cashback", "Rewards", "Other Income"), pool)
                detailsLower.contains("refund") ->
                    CategoryMatcher.findFirst(arrayOf("Refund", "Cashback", "Other Income"), pool)
                else -> null
            }
        } else {
            when {
                detailsLower.contains("power") || detailsLower.contains("tnpdcl") ||
                    detailsLower.contains("tneb") || detailsLower.contains("electricity") ||
                    detailsLower.contains("bescom") || detailsLower.contains("eb bill") ->
                    CategoryMatcher.findFirst(arrayOf("Electricity", "Utilities", "Bills"), pool)
                detailsLower.contains("recharge") || detailsLower.contains("prepaid") ||
                    detailsLower.contains("postpaid") || detailsLower.contains("airtel") ||
                    detailsLower.contains("jio") ->
                    CategoryMatcher.findFirst(arrayOf("Mobile", "Recharge", "Broadband", "Bills"), pool)
                detailsLower.contains("google play") || detailsLower.contains("hotstar") ||
                    detailsLower.contains("netflix") || detailsLower.contains("spotify") ||
                    detailsLower.contains("viralo") || detailsLower.contains("autopay") ->
                    CategoryMatcher.findFirst(arrayOf("Subscriptions", "Entertainment", "Bills"), pool)
                detailsLower.contains("meesho") || detailsLower.contains("myntra") ||
                    detailsLower.contains("amazon") || detailsLower.contains("flipkart") ->
                    CategoryMatcher.findFirst(arrayOf("Shopping", "Online Shopping"), pool)
                detailsLower.contains("mess") || detailsLower.contains("cafe") ||
                    detailsLower.contains("food") || detailsLower.contains("snacks") ||
                    detailsLower.contains("bakery") || detailsLower.contains("hotel") ||
                    detailsLower.contains("chai") || detailsLower.contains("tea") ||
                    detailsLower.contains("coffee") || detailsLower.contains("puff") ||
                    detailsLower.contains("bonda") || detailsLower.contains("vada") ||
                    detailsLower.contains("samosa") ->
                    CategoryMatcher.findFirst(arrayOf("Snacks", "Tea & Coffee", "Food", "Dining"), pool)
                detailsLower.contains("fuels") || detailsLower.contains("petrol") ||
                    detailsLower.contains("pump") || detailsLower.contains("indian oil") ||
                    detailsLower.contains("iocl") || detailsLower.contains("bharat petroleum") ||
                    detailsLower.contains("hpcl") || detailsLower.contains("bpcl") ||
                    detailsLower.contains("nayara") || detailsLower.contains("shell") ->
                    CategoryMatcher.findFirst(arrayOf("Fuel", "Petrol", "Vehicle & Fuel", "Transport"), pool)
                else -> null
            }
        }
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
