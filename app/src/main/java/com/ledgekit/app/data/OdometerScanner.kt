package com.ledgekit.app.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.util.Locale
import kotlin.math.abs

enum class SpeedometerMode(val label: String) {
    AUTO("Auto"),
    ANALOG("Analog (Drop Last)"),
    DIGITAL("Digital (Full km)")
}

data class OdometerCandidate(
    val rawToken: String,
    val label: String, // "ODO", "Analog Odo", "KM", "Trip", "Number"
    val fullKm: Long,
    val droppedLastDigitKm: Long?,
    val hadDecimalTenth: Boolean,
    val defaultDropLastDigit: Boolean,
    val score: Int
) {
    fun resolvedKm(mode: SpeedometerMode, manualDropOverride: Boolean? = null): Long {
        val shouldDrop = manualDropOverride ?: when (mode) {
            SpeedometerMode.AUTO -> defaultDropLastDigit
            SpeedometerMode.ANALOG -> !hadDecimalTenth && droppedLastDigitKm != null
            SpeedometerMode.DIGITAL -> false
        }
        return if (shouldDrop && droppedLastDigitKm != null && droppedLastDigitKm > 0L) {
            droppedLastDigitKm
        } else {
            fullKm
        }
    }
}

data class OdometerScanResult(
    val candidates: List<OdometerCandidate>,
    val detectedAnalogDial: Boolean,
    val rawText: String,
    val error: String? = null
)

object OdometerParser {
    private val CLOCK_REGEX = Regex("""\b\d{1,2}\s*:\s*\d{2}(?:\s*(?:am|pm))?\b""", RegexOption.IGNORE_CASE)
    private val SPEED_REGEX = Regex("""\b\d{1,3}\s*(?:km/?h|kmph|mph)\b""", RegexOption.IGNORE_CASE)
    private val EFFICIENCY_REGEX = Regex("""\b\d{1,3}(?:\.\d+)?\s*(?:km/?l|kmpl|mpg)\b""", RegexOption.IGNORE_CASE)
    private val VOLT_TEMP_REGEX = Regex("""\b\d{1,3}(?:\.\d+)?\s*(?:v|volts?|°c|°f|rpm)\b""", RegexOption.IGNORE_CASE)
    private val TRIP_LABEL_REGEX = Regex("""\b(?:trip\s*[ab12]?|trp\s*[ab12]?)\b""", RegexOption.IGNORE_CASE)
    private val ODO_LABEL_REGEX = Regex("""\b(?:odo|odometer|total|tot)\b""", RegexOption.IGNORE_CASE)
    private val KM_LABEL_REGEX = Regex("""\b(?:km|kms|kilometers?)\b""", RegexOption.IGNORE_CASE)
    private val DIAL_TICKS = setOf(0L, 10L, 20L, 30L, 40L, 50L, 60L, 70L, 80L, 90L, 100L, 120L, 140L, 160L, 180L, 200L, 220L, 240L)

    // Matches 3-8 digit sequences (including spaces inside drum digits like "0 4 5 2 3 8" or decimals like "14523.4")
    private val NUMBER_TOKEN_REGEX = Regex("""(?<![A-Za-z0-9:])([0-9OoIl|SsBb]{1}(?:[\s,]?[0-9OoIl|SsBb]){2,7}(?:\.[0-9OoIl|])?)(?![A-Za-z0-9:])""")

    private fun normalizeOcrDigits(token: String): String {
        val sb = StringBuilder()
        var digitCount = 0
        for (ch in token) {
            when (ch) {
                in '0'..'9' -> { sb.append(ch); digitCount++ }
                '.' -> sb.append('.')
                'O', 'o' -> sb.append('0')
                'I', 'l', '|' -> sb.append('1')
                'S', 's' -> sb.append('5')
                'B' -> sb.append('8')
                ' ', ',' -> Unit
                else -> return ""
            }
        }
        val cleaned = sb.toString()
        // Require at least 2 true digits so pure words like "SOIL" or "BOSS" are never misread as numbers
        return if (digitCount >= 2 && cleaned.count { it == '.' } <= 1) cleaned else ""
    }

    fun parse(rawLines: List<String>, previousOdoKm: Double? = null): OdometerScanResult {
        val fullText = rawLines.joinToString("\n")
        if (rawLines.isEmpty()) {
            return OdometerScanResult(emptyList(), false, fullText)
        }

        // Detect analog speedometer dial ticks (e.g. 20, 40, 60, 80, 100, 120 around the dial)
        val isolatedNumbers = rawLines.flatMap { line ->
            Regex("""\b\d{1,3}\b""").findAll(line).mapNotNull { it.value.toLongOrNull() }.toList()
        }
        val dialTickHits = isolatedNumbers.count { it in DIAL_TICKS && it >= 20L }
        val hasAnalogDial = dialTickHits >= 3
        val hasGlobalOdoLabel = ODO_LABEL_REGEX.containsMatchIn(fullText)

        val candidates = mutableListOf<OdometerCandidate>()
        val seenKeys = mutableSetOf<String>()

        for ((idx, rawLine) in rawLines.withIndex()) {
            val line = rawLine.trim()
            if (line.isBlank()) continue

            // Strip non-odometer patterns from this line before scanning numbers
            val cleanedLine = line
                .let { CLOCK_REGEX.replace(it, " ") }
                .let { SPEED_REGEX.replace(it, " ") }
                .let { EFFICIENCY_REGEX.replace(it, " ") }
                .let { VOLT_TEMP_REGEX.replace(it, " ") }

            val prevLine = rawLines.getOrNull(idx - 1).orEmpty()
            val nextLine = rawLines.getOrNull(idx + 1).orEmpty()
            val contextWindow = "$prevLine $line $nextLine"

            val lineHasOdo = ODO_LABEL_REGEX.containsMatchIn(line) || ODO_LABEL_REGEX.containsMatchIn(contextWindow)
            val lineHasTrip = TRIP_LABEL_REGEX.containsMatchIn(line)
            val lineHasKm = KM_LABEL_REGEX.containsMatchIn(line) || KM_LABEL_REGEX.containsMatchIn(contextWindow)

            for (match in NUMBER_TOKEN_REGEX.findAll(cleanedLine)) {
                val rawTok = match.groupValues[1].trim()
                val normalized = normalizeOcrDigits(rawTok)
                if (normalized.isBlank()) continue

                val hadDecimal = normalized.contains(".")
                val wholeStr = normalized.substringBefore(".")
                if (wholeStr.length < 2 || wholeStr.length > 7) continue

                val fullVal = wholeStr.toLongOrNull() ?: continue
                if (fullVal <= 0L) continue

                // Skip isolated speedometer dial ticks (e.g. "100", "120", "140", "160", "180", "200")
                if (!hadDecimal && fullVal in DIAL_TICKS && !lineHasOdo && !lineHasKm) continue
                // Skip obvious calendar years if not explicitly labeled ODO
                if (!hadDecimal && fullVal in 2020L..2035L && !lineHasOdo && !lineHasKm) continue

                val droppedVal = if (!hadDecimal && wholeStr.length >= 4) {
                    wholeStr.dropLast(1).toLongOrNull()?.takeIf { it > 0L }
                } else {
                    null
                }

                // Decide whether this reading likely has a trailing 1/10th km digit (white/red analog drum)
                val hasLeadingZero = wholeStr.startsWith("0") && wholeStr.length >= 5
                val isSixDigitDrum = wholeStr.length >= 6 && !hadDecimal
                val looksLikeAnalogDrum = !hadDecimal && (
                    hasLeadingZero ||
                        (hasAnalogDial && wholeStr.length >= 5 && !lineHasOdo) ||
                        (isSixDigitDrum && !hasGlobalOdoLabel)
                    )

                // Previous odometer proximity check: if dropping last digit lands cleanly above previousOdoKm
                // while fullVal is ~10x higher, auto-drop the trailing 1/10th digit!
                val prevHintDrop = if (previousOdoKm != null && previousOdoKm >= 100.0 && droppedVal != null) {
                    val prevL = previousOdoKm.toLong()
                    val fullDelta = fullVal - prevL
                    val dropDelta = droppedVal - prevL
                    dropDelta in 0L..5000L && (fullDelta > 15000L || fullVal > prevL * 5L)
                } else {
                    false
                }

                val prevHintKeep = if (previousOdoKm != null && previousOdoKm >= 100.0 && droppedVal != null) {
                    val prevL = previousOdoKm.toLong()
                    val fullDelta = fullVal - prevL
                    fullDelta in 0L..5000L && droppedVal < prevL
                } else {
                    false
                }

                val defaultDrop = when {
                    hadDecimal -> false // Decimal tenth already stripped!
                    prevHintDrop -> true
                    prevHintKeep -> false
                    looksLikeAnalogDrum -> true
                    else -> false
                }

                // Score candidate quality
                var score = 0
                if (lineHasOdo) score += 60
                if (lineHasKm) score += 25
                if (lineHasTrip) score -= 45
                if (wholeStr.length in 4..6) score += 20
                if (hasLeadingZero) score += 18
                if (hadDecimal && lineHasOdo) score += 15
                if (previousOdoKm != null && previousOdoKm >= 100.0) {
                    val resolved = if (defaultDrop && droppedVal != null) droppedVal else fullVal
                    val diff = resolved - previousOdoKm.toLong()
                    if (diff in 0L..5000L) score += 45
                    else if (abs(diff) <= 10000L) score += 10
                }

                val label = when {
                    lineHasOdo -> "ODO"
                    lineHasTrip -> "Trip"
                    looksLikeAnalogDrum -> "Analog Odo"
                    lineHasKm -> "KM"
                    else -> "Reading"
                }

                val key = "$wholeStr|$hadDecimal|$label"
                if (seenKeys.add(key)) {
                    candidates.add(
                        OdometerCandidate(
                            rawToken = normalized,
                            label = label,
                            fullKm = fullVal,
                            droppedLastDigitKm = droppedVal,
                            hadDecimalTenth = hadDecimal,
                            defaultDropLastDigit = defaultDrop,
                            score = score
                        )
                    )
                }
            }
        }

        val sorted = candidates.sortedWith(
            compareByDescending<OdometerCandidate> { it.score }
                .thenByDescending { it.fullKm.toString().length }
        )
        return OdometerScanResult(
            candidates = sorted,
            detectedAnalogDial = hasAnalogDial,
            rawText = fullText
        )
    }

    /**
     * Pure error-to-user-message mapper for unbundled Play Services ML Kit OCR failures.
     */
    fun mapOcrErrorMessage(error: Throwable?): String =
        mapOcrErrorMessage(error?.javaClass?.name, error?.message)

    fun mapOcrErrorMessage(errorClassName: String?, rawMessage: String?): String {
        val cls = errorClassName.orEmpty().lowercase(Locale.US)
        val msg = rawMessage.orEmpty().lowercase(Locale.US)
        return when {
            "downloading" in msg || "optional module" in msg || "waiting for" in msg || "module" in msg && "download" in msg ->
                "Text recognition model is still downloading. Try again in a moment or enter the odometer manually."
            "play services" in msg || "service_missing" in msg || "service_disabled" in msg ||
                "service_invalid" in msg || "api_not_connected" in msg || "googleplayservices" in cls ->
                "Text recognition requires Google Play services on this device. Enter the odometer manually."
            "mlkitexception" in cls || "mlkit" in cls || "unavailable" in msg ->
                "Text recognition isn't available on this device yet. Enter the odometer manually."
            else ->
                "Text recognition isn't available on this device yet. Enter the odometer manually."
        }
    }
}

object OdometerScanner {
    fun createTempCaptureUri(context: Context): Uri {
        val dir = File(context.cacheDir, "odometer_scans").apply { mkdirs() }
        val file = File(dir, "odo_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun scanImageUri(
        context: Context,
        uri: Uri,
        previousOdoKm: Double? = null,
        onResult: (OdometerScanResult) -> Unit
    ) {
        val image = try {
            InputImage.fromFilePath(context, uri)
        } catch (t: Throwable) {
            onResult(OdometerScanResult(emptyList(), false, "", "Could not read the selected image. Enter the odometer manually."))
            return
        }

        val recognizer = try {
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        } catch (t: Throwable) {
            onResult(OdometerScanResult(emptyList(), false, "", OdometerParser.mapOcrErrorMessage(t)))
            return
        }

        try {
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    try {
                        val lines = mutableListOf<String>()
                        for (block in visionText.textBlocks) {
                            for (line in block.lines) {
                                val txt = line.text.trim()
                                if (txt.isNotBlank()) lines.add(txt)
                            }
                        }
                        val parsed = OdometerParser.parse(lines, previousOdoKm)
                        onResult(parsed)
                    } catch (t: Throwable) {
                        onResult(OdometerScanResult(emptyList(), false, "", OdometerParser.mapOcrErrorMessage(t)))
                    } finally {
                        runCatching { recognizer.close() }
                    }
                }
                .addOnFailureListener { err ->
                    onResult(OdometerScanResult(emptyList(), false, "", OdometerParser.mapOcrErrorMessage(err)))
                    runCatching { recognizer.close() }
                }
        } catch (t: Throwable) {
            runCatching { recognizer.close() }
            onResult(OdometerScanResult(emptyList(), false, "", OdometerParser.mapOcrErrorMessage(t)))
        }
    }
}
