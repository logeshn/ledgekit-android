package com.ledgekit.app.data

/**
 * Duplicate and status classification for a parsed statement entry when compared
 * against existing transactions in LedgeKit.
 */
enum class StatementMatchStatus(val label: String) {
    NEW("Ready to add"),
    DUPLICATE_REFERENCE("Already in LedgeKit"),
    POSSIBLE_DUPLICATE("Possible duplicate"),
    SKIPPED_STATUS("Skipped")
}

/**
 * Normalized transaction record parsed from any payment app or bank export
 * (PDF, CSV, TSV, XLSX, HTML, or plain text).
 */
data class ParsedStatementEntry(
    val id: String,
    val title: String,
    val rawDetails: String,
    val amountPaise: Long,
    val type: String,
    val dateMillis: Long,
    val hasTimeComponent: Boolean = true,
    val referenceId: String? = null,
    val secondaryRefId: String? = null,
    val accountHint: String? = null,
    val toAccountHint: String? = null,
    val status: String = "SUCCESS",
    val isSuccessfulStatus: Boolean = true,
    val sourceApp: String = "Statement"
)

/**
 * Result of parsing raw statement text or spreadsheet rows.
 */
data class StatementParseResult(
    val sourceLabel: String,
    val entries: List<ParsedStatementEntry>,
    val warnings: List<String> = emptyList()
)

/**
 * One leg of a split statement transaction (e.g. splitting a single ₹200 UPI bill
 * into Lunch ₹140 + Coffee ₹60 with independent categories and `#tags`).
 */
data class StatementSplitPart(
    val title: String,
    val amountPaise: Long,
    val categoryId: Long,
    val note: String = ""
)

/**
 * UI-ready review item pairing a parsed entry with its duplicate check,
 * suggested wallet/category, detected UPI ID, and user selection state.
 */
data class ReviewableStatementItem(
    val entry: ParsedStatementEntry,
    val sourceOrderId: String,
    val matchStatus: StatementMatchStatus,
    val matchReason: String? = null,
    val selectedWalletId: Long,
    val selectedToWalletId: Long? = null,
    val selectedCategoryId: Long,
    val selectedType: String = entry.type,
    val editedTitle: String = entry.title,
    val editedNote: String = "",
    val upiId: String? = null,
    val matchedExistingTransaction: TransactionEntity? = null,
    val isSelected: Boolean = matchStatus == StatementMatchStatus.NEW && entry.isSuccessfulStatus
)
