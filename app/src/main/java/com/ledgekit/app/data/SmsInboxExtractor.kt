package com.ledgekit.app.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Supported lookback windows for scanning historical SMS inbox messages
 * and filtering loaded statements/SMS entries inside the Extract section.
 */
enum class SmsTimeRange(
    val shortLabel: String,
    val displayLabel: String,
    val daysBack: Long?
) {
    ONE_MONTH("1M", "Last 1 Month", 30L),
    THREE_MONTHS("3M", "Last 3 Months", 90L),
    SIX_MONTHS("6M", "Last 6 Months", 180L),
    ONE_YEAR("1Y", "Last 1 Year", 365L),
    ALL_TIME("All", "All Time", null);

    fun cutoffMillis(nowMillis: Long = System.currentTimeMillis()): Long? {
        val days = daysBack ?: return null
        return nowMillis - days * MILLIS_PER_DAY
    }

    companion object {
        private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L
    }
}

/**
 * Result of scanning the device SMS inbox on-device.
 */
data class SmsScanResult(
    val range: SmsTimeRange,
    val totalMessagesScanned: Int,
    val entries: List<ParsedStatementEntry>,
    val skippedNonTransactional: Int
)

/**
 * On-device historical SMS inbox extractor for bank, card, meal-wallet (Pluxee/Sodexo),
 * and UPI transaction alerts. Never uploads SMS or auto-adds transactions into Room;
 * results feed directly into Statement Import's review-before-add pipeline.
 */
object SmsInboxExtractor {

    private val APP_CLASSIFIERS: List<Pair<String, List<String>>> = listOf(
        "Pluxee" to listOf("pluxee", "sodexo", "zeta", "meal card"),
        "ICICI" to listOf("icici", "imobile", "icicib"),
        "SBI" to listOf("sbi", "sbiinb", "sbicrd", "sbiupi", "yono", "state bank"),
        "HDFC" to listOf("hdfc", "hdfcbk"),
        "Axis" to listOf("axis", "axisbk"),
        "Kotak" to listOf("kotak", "kbank"),
        "Indian Bank" to listOf("indian bank", "indbnk", "indianbk"),
        "IOB" to listOf("iob", "iobchn", "indian overseas"),
        "Canara" to listOf("canara", "cnrb"),
        "Federal" to listOf("federal", "fedbnk"),
        "IDFC" to listOf("idfc", "idfcfb"),
        "Yes Bank" to listOf("yes bank", "yesbnk"),
        "Google Pay" to listOf("google pay", "gpay", "tez"),
        "PhonePe" to listOf("phonepe"),
        "Paytm" to listOf("paytm"),
        "Amazon Pay" to listOf("amazon pay", "apay", "amazon"),
        "CRED" to listOf("cred"),
        "BHIM" to listOf("bhim")
    )

    private val DATE_TIME_NUMERIC_REGEX = Regex(
        """\b(\d{2})[-/](\d{2})[-/](\d{2,4})\s+(\d{1,2}):(\d{2})(?::(\d{2}))?\b"""
    )
    private val DATE_NUMERIC_REGEX = Regex(
        """\b(\d{2})[-/](\d{2})[-/](\d{2,4})\b"""
    )
    private val DATE_ALPHA_REGEX = Regex(
        """\b(\d{1,2})[-\s]([A-Za-z]{3})[-\s](\d{2,4})\b"""
    )
    private val ALPHA_DATE_FORMATTERS = listOf(
        DateTimeFormatter.ofPattern("d-MMM-yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("d-MMM-yy", Locale.ENGLISH)
    )

    fun hasReadSmsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Classifies a transaction SMS sender ID / body / existing sourceApp label into
     * a canonical app/bank bucket used for filter chips (e.g. "ICICI", "Pluxee", "SBI").
     */
    fun classifySourceApp(sender: String, body: String): String {
        val senderLower = sender.lowercase(Locale.US)
        val bodyLower = body.lowercase(Locale.US)
        for ((label, keywords) in APP_CLASSIFIERS) {
            if (keywords.any { it in senderLower }) return label
        }
        for ((label, keywords) in APP_CLASSIFIERS) {
            if (keywords.any { it in bodyLower }) return label
        }
        val cleanSender = sender
            .replace(Regex("""^[A-Za-z]{2}-"""), "")
            .replace(Regex("""-[A-Za-z]$"""), "")
            .trim()
        return cleanSender.takeIf { it.length in 2..14 }?.uppercase(Locale.US) ?: "Bank SMS"
    }

    /**
     * Normalizes an item's sourceApp label into a clean filter chip label
     * (strips "Live • " prefix and maps known bank/app keywords).
     */
    fun normalizeFilterChipApp(entry: ParsedStatementEntry): String {
        val stripped = entry.sourceApp
            .removePrefix("Live • ")
            .removePrefix("SMS • ")
            .trim()
        val combined = "$stripped ${entry.accountHint.orEmpty()}"
        return classifySourceApp(stripped, combined)
    }

    /**
     * Attempts to parse the actual transaction date/time embedded inside an SMS body
     * (e.g., "on 31-10-2026 14:10:38" or "on 14-Dec-26"), falling back to [fallbackMillis].
     */
    fun parseSmsDateMillis(
        body: String,
        fallbackMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<Long, Boolean> {
        DATE_TIME_NUMERIC_REGEX.find(body)?.let { m ->
            val day = m.groupValues[1].toIntOrNull()
            val month = m.groupValues[2].toIntOrNull()
            val rawYear = m.groupValues[3].toIntOrNull()
            val hour = m.groupValues[4].toIntOrNull()
            val minute = m.groupValues[5].toIntOrNull()
            val second = m.groupValues[6].toIntOrNull() ?: 0
            if (day != null && month != null && rawYear != null && hour != null && minute != null) {
                val year = if (rawYear < 100) 2000 + rawYear else rawYear
                val parsed = runCatching {
                    LocalDateTime.of(
                        LocalDate.of(year, month, day),
                        LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59), second.coerceIn(0, 59))
                    ).atZone(zoneId).toInstant().toEpochMilli()
                }.getOrNull()
                if (parsed != null) return parsed to true
            }
        }

        val receivedLocalDate = Instant.ofEpochMilli(fallbackMillis).atZone(zoneId).toLocalDate()

        DATE_ALPHA_REGEX.find(body)?.let { m ->
            val norm = "${m.groupValues[1]}-${m.groupValues[2].lowercase(Locale.ENGLISH).replaceFirstChar { it.uppercase() }}-${m.groupValues[3]}"
            for (fmt in ALPHA_DATE_FORMATTERS) {
                val date = runCatching { LocalDate.parse(norm, fmt) }.getOrNull()
                if (date != null) {
                    if (date == receivedLocalDate) {
                        return fallbackMillis to true
                    }
                    val millis = date.atTime(12, 0).atZone(zoneId).toInstant().toEpochMilli()
                    return millis to false
                }
            }
        }

        DATE_NUMERIC_REGEX.find(body)?.let { m ->
            val day = m.groupValues[1].toIntOrNull()
            val month = m.groupValues[2].toIntOrNull()
            val rawYear = m.groupValues[3].toIntOrNull()
            if (day != null && month != null && rawYear != null) {
                val year = if (rawYear < 100) 2000 + rawYear else rawYear
                val date = runCatching { LocalDate.of(year, month, day) }.getOrNull()
                if (date != null) {
                    if (date == receivedLocalDate) {
                        return fallbackMillis to true
                    }
                    val millis = date.atTime(12, 0).atZone(zoneId).toInstant().toEpochMilli()
                    return millis to false
                }
            }
        }

        return fallbackMillis to true
    }

    /**
     * Pure-JVM converter for a single SMS row. Useful for unit tests and inbox cursor reading.
     */
    fun parseSmsMessage(
        id: String,
        sender: String,
        body: String,
        receivedMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ParsedStatementEntry? {
        val parsed = UpiNotificationCaptureStore.parseNotificationPayload(
            packageName = "com.google.android.apps.messaging",
            title = sender,
            body = body,
            timestampMillis = receivedMillis
        ) ?: return null

        val (txDateMillis, hasTime) = parseSmsDateMillis(body, receivedMillis, zoneId)
        val appLabel = classifySourceApp(sender, body)
        return ParsedStatementEntry(
            id = "sms_$id",
            title = parsed.merchant,
            rawDetails = body.trim().take(280),
            amountPaise = parsed.amountPaise,
            type = parsed.txType,
            dateMillis = txDateMillis,
            hasTimeComponent = hasTime,
            referenceId = parsed.referenceId.takeIf { it.isNotBlank() },
            accountHint = parsed.accountHint.ifBlank { appLabel },
            sourceApp = "SMS • $appLabel"
        )
    }

    /**
     * Reads SMS inbox messages on-device within [range] and returns parsed transaction entries.
     * Caller should verify [hasReadSmsPermission] first.
     */
    fun readSmsEntries(
        context: Context,
        range: SmsTimeRange,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): SmsScanResult {
        if (!hasReadSmsPermission(context)) {
            return SmsScanResult(range, 0, emptyList(), 0)
        }
        val cutoff = range.cutoffMillis(nowMillis)
        val selection = if (cutoff != null) "${Telephony.Sms.DATE} >= ?" else null
        val selectionArgs = if (cutoff != null) arrayOf(cutoff.toString()) else null
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE
        )

        val entries = ArrayList<ParsedStatementEntry>()
        var totalScanned = 0
        var skipped = 0

        val cursor = runCatching {
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${Telephony.Sms.DATE} DESC"
            )
        }.getOrNull()

        cursor?.use { c ->
            val idIdx = c.getColumnIndex(Telephony.Sms._ID)
            val addrIdx = c.getColumnIndex(Telephony.Sms.ADDRESS)
            val bodyIdx = c.getColumnIndex(Telephony.Sms.BODY)
            val dateIdx = c.getColumnIndex(Telephony.Sms.DATE)

            while (c.moveToNext()) {
                totalScanned++
                val id = if (idIdx >= 0) c.getString(idIdx).orEmpty() else totalScanned.toString()
                val sender = if (addrIdx >= 0) c.getString(addrIdx).orEmpty() else ""
                val body = if (bodyIdx >= 0) c.getString(bodyIdx).orEmpty() else ""
                val dateMs = if (dateIdx >= 0) c.getLong(dateIdx) else nowMillis

                if (body.isBlank()) {
                    skipped++
                    continue
                }
                val entry = parseSmsMessage(id, sender, body, dateMs, zoneId)
                if (entry != null) {
                    entries.add(entry)
                } else {
                    skipped++
                }
            }
        }

        return SmsScanResult(
            range = range,
            totalMessagesScanned = totalScanned,
            entries = entries,
            skippedNonTransactional = skipped
        )
    }
}
