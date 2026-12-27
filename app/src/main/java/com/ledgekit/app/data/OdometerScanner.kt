package com.ledgekit.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.content.FileProvider
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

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
    private val VOLT_TEMP_REGEX = Regex("""\b\d{1,3}(?:\.\d+)?\s*(?:v|volts?|°c|°f|rpm|x1000?)\b""", RegexOption.IGNORE_CASE)
    private val TRIP_LABEL_REGEX = Regex("""\b(?:trip\s*[ab12]?|trp\s*[ab12]?)\b""", RegexOption.IGNORE_CASE)
    private val ODO_LABEL_REGEX = Regex("""\b(?:odo|odometer|total|tot)\b""", RegexOption.IGNORE_CASE)
    private val KM_LABEL_REGEX = Regex("""\b(?:km|kms|kilometers?)\b""", RegexOption.IGNORE_CASE)
    private val DIAL_TICKS = setOf(0L, 10L, 20L, 30L, 40L, 50L, 60L, 70L, 80L, 90L, 100L, 120L, 140L, 160L, 180L, 200L, 220L, 240L)

    // Matches 3-8 digit sequences (including spaces inside mechanical drum digits like "7 4 1 5 7 9" or decimals like "14523.4")
    private val NUMBER_TOKEN_REGEX = Regex(
        """(?<![A-Za-z0-9:])([0-9OoDdQqIl|!iZzSsGTBgq]{1}(?:[\s,]?[0-9OoDdQqIl|!iZzSsGTBgq]){2,7}(?:\.[0-9OoDdIl|])?)(?![A-Za-z0-9:])"""
    )

    internal fun normalizeOcrDigits(token: String): String {
        val sb = StringBuilder()
        var trueDigitCount = 0
        var totalDigitChars = 0
        for (ch in token) {
            when (ch) {
                in '0'..'9' -> { sb.append(ch); trueDigitCount++; totalDigitChars++ }
                '.' -> sb.append('.')
                'O', 'o', 'D', 'Q' -> { sb.append('0'); totalDigitChars++ }
                'I', 'l', '|', '!', 'i' -> { sb.append('1'); totalDigitChars++ }
                'Z', 'z' -> { sb.append('2'); totalDigitChars++ }
                'S', 's' -> { sb.append('5'); totalDigitChars++ }
                'G' -> { sb.append('6'); totalDigitChars++ }
                'T' -> { sb.append('7'); totalDigitChars++ }
                'B' -> { sb.append('8'); totalDigitChars++ }
                'g', 'q' -> { sb.append('9'); totalDigitChars++ }
                ' ', ',' -> Unit
                else -> return ""
            }
        }
        val cleaned = sb.toString()
        // Require at least 2 genuine digits and at least half of characters to be true digits
        // so words like "TOTAL", "POWER", "SOIL", or "BOSS" are never misread as numbers.
        return if (trueDigitCount >= 2 && trueDigitCount * 2 >= totalDigitChars && cleaned.count { it == '.' } <= 1) {
            cleaned
        } else {
            ""
        }
    }

    /**
     * Merges OCR results across multiple preprocessed image passes (full frame, glare-suppressed
     * center crop, inverted polarity, rotated/deskewed retries) using consensus voting.
     */
    fun parseMultiPass(
        passLinesList: List<List<String>>,
        previousOdoKm: Double? = null
    ): OdometerScanResult {
        val nonEmptyPasses = passLinesList.filter { it.isNotEmpty() }
        if (nonEmptyPasses.isEmpty()) {
            return OdometerScanResult(emptyList(), false, "")
        }

        val perPassResults = nonEmptyPasses.map { parse(it, previousOdoKm) }
        val anyAnalogDial = perPassResults.any { it.detectedAnalogDial }

        // Group candidates by their resolved AUTO km so readings confirmed by 2+ passes rise to the top
        data class MergedBucket(
            var best: OdometerCandidate,
            var passHits: Int
        )

        val buckets = linkedMapOf<Long, MergedBucket>()
        for (res in perPassResults) {
            val seenInThisPass = mutableSetOf<Long>()
            for (cand in res.candidates) {
                val resolved = cand.resolvedKm(SpeedometerMode.AUTO)
                if (resolved <= 0L) continue
                val existing = buckets[resolved]
                if (existing == null) {
                    buckets[resolved] = MergedBucket(cand, 1)
                    seenInThisPass.add(resolved)
                } else {
                    if (seenInThisPass.add(resolved)) {
                        existing.passHits += 1
                    }
                    if (cand.score > existing.best.score) {
                        existing.best = cand
                    }
                }
            }
        }

        val mergedCandidates = buckets.values
            .map { bucket ->
                val consensusBonus = (bucket.passHits - 1) * 28
                bucket.best.copy(score = bucket.best.score + consensusBonus)
            }
            .sortedWith(
                compareByDescending<OdometerCandidate> { it.score }
                    .thenByDescending { it.resolvedKm(SpeedometerMode.AUTO).toString().length }
            )

        val combinedRaw = nonEmptyPasses.first().joinToString("\n")
        return OdometerScanResult(
            candidates = mergedCandidates,
            detectedAnalogDial = anyAnalogDial,
            rawText = combinedRaw
        )
    }

    fun parse(rawLines: List<String>, previousOdoKm: Double? = null): OdometerScanResult {
        val fullText = rawLines.joinToString("\n")
        if (rawLines.isEmpty()) {
            return OdometerScanResult(emptyList(), false, fullText)
        }

        // Detect analog speedometer dial ticks (e.g. 20, 40, 60, 80, 100, 120, 140, 160 around the dial)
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

            // Strip label words (ODO/TOTAL/TRIP/KM) after reading line context so letters like 'O'/'D'/'T'
            // cannot glue onto adjacent digits across whitespace (e.g. "ODO 14523" -> "00014523").
            val tokenScanLine = cleanedLine
                .let { ODO_LABEL_REGEX.replace(it, " ") }
                .let { TRIP_LABEL_REGEX.replace(it, " ") }
                .let { KM_LABEL_REGEX.replace(it, " ") }

            for (match in NUMBER_TOKEN_REGEX.findAll(tokenScanLine)) {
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

                // Indian motorcycle/car analog drums use 5 whole-km wheels + 1 white/red tenths wheel = 6 digits
                // (e.g. 74157.9 -> "741579", 01380.5 -> "013805", 24982.5 -> "249825").
                // When OCR misses the white tenths wheel and reads only the 5 dark wheels (e.g. "74119", "01380"),
                // keep all 5 digits unless previousOdoKm proves a 10x scale factor.
                val hasSixDigitLeadingZero = wholeStr.startsWith("0") && wholeStr.length >= 6
                val isSixDigitDrum = wholeStr.length >= 6 && !hadDecimal
                val looksLikeAnalogDrum = !hadDecimal && (
                    hasSixDigitLeadingZero ||
                        (isSixDigitDrum && (!hasGlobalOdoLabel || hasAnalogDial))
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
                    hadDecimal -> false // Decimal tenth already stripped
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
                if (wholeStr.length in 5..6) score += 28
                else if (wholeStr.length == 4) score += 16
                if (wholeStr.startsWith("0") && wholeStr.length >= 5) score += 18
                if (hadDecimal && lineHasOdo) score += 15
                if (previousOdoKm != null && previousOdoKm >= 100.0) {
                    val resolved = if (defaultDrop && droppedVal != null) droppedVal else fullVal
                    val diff = resolved - previousOdoKm.toLong()
                    if (diff in 0L..5000L) score += 50
                    else if (abs(diff) <= 10000L) score += 12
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
                .thenByDescending { it.resolvedKm(SpeedometerMode.AUTO).toString().length }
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
    private val scanExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private const val MAX_DECODE_DIM = 1600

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
        val appCtx = context.applicationContext
        scanExecutor.execute {
            var baseBitmap: Bitmap? = null
            var recognizer: TextRecognizer? = null
            try {
                baseBitmap = decodeAndNormalizeBitmap(appCtx, uri)
                if (baseBitmap == null) {
                    postResult(
                        onResult,
                        OdometerScanResult(
                            emptyList(),
                            false,
                            "",
                            "Could not read the selected image. Enter the odometer manually."
                        )
                    )
                    return@execute
                }

                recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                val passLines = mutableListOf<List<String>>()

                // Pass 1: Full EXIF-normalized frame (also detects dial ticks 20..160)
                passLines.add(recognizeLinesWithRowStitching(recognizer, baseBitmap))

                // Pass 2: Center 65% crop with glare-suppressed local contrast enhancement
                val centerCrop = cropCenter(baseBitmap, 0.68f, 0.68f)
                try {
                    val glareEnhanced = enhanceOdometerContrast(centerCrop, invert = false)
                    try {
                        passLines.add(recognizeLinesWithRowStitching(recognizer, glareEnhanced))
                    } finally {
                        glareEnhanced.recycle()
                    }

                    // Pass 3: Inverted-polarity center crop (boosts white-on-black vs black-on-white tenths drum)
                    val inverted = enhanceOdometerContrast(centerCrop, invert = true)
                    try {
                        passLines.add(recognizeLinesWithRowStitching(recognizer, inverted))
                    } finally {
                        inverted.recycle()
                    }

                    // Check if Passes 1-3 already yielded a strong 4-6 digit odometer candidate
                    val preliminary = OdometerParser.parseMultiPass(passLines, previousOdoKm)
                    val hasStrongMatch = preliminary.candidates.any { c ->
                        c.score >= 38 && c.resolvedKm(SpeedometerMode.AUTO) >= 100L
                    }

                    if (!hasStrongMatch) {
                        // Pass 4: Orientation retries for sideways photos (90° CW, 270° CCW) and mild tilt (±12°)
                        for (angle in floatArrayOf(90f, 270f, 12f, -12f)) {
                            val rotated = rotateBitmap(centerCrop, angle)
                            try {
                                val enhancedRot = enhanceOdometerContrast(rotated, invert = false)
                                try {
                                    val lines = recognizeLinesWithRowStitching(recognizer, enhancedRot)
                                    if (lines.isNotEmpty()) {
                                        passLines.add(lines)
                                    }
                                } finally {
                                    enhancedRot.recycle()
                                }
                            } finally {
                                rotated.recycle()
                            }
                        }
                    }
                } finally {
                    centerCrop.recycle()
                }

                val finalResult = OdometerParser.parseMultiPass(passLines, previousOdoKm)
                postResult(onResult, finalResult)
            } catch (t: Throwable) {
                postResult(
                    onResult,
                    OdometerScanResult(emptyList(), false, "", OdometerParser.mapOcrErrorMessage(t))
                )
            } finally {
                runCatching { baseBitmap?.recycle() }
                runCatching { recognizer?.close() }
                deleteTempCaptureIfOwned(appCtx, uri)
            }
        }
    }

    private fun deleteTempCaptureIfOwned(context: Context, uri: Uri) {
        val lastSeg = uri.lastPathSegment ?: return
        if (!lastSeg.startsWith("odo_") || !lastSeg.endsWith(".jpg")) return
        runCatching {
            val file = File(File(context.cacheDir, "odometer_scans"), File(lastSeg).name)
            if (file.exists() && file.isFile) {
                file.delete()
            }
        }
    }

    private fun postResult(onResult: (OdometerScanResult) -> Unit, result: OdometerScanResult) {
        mainHandler.post { onResult(result) }
    }

    private fun recognizeLinesWithRowStitching(recognizer: TextRecognizer, bitmap: Bitmap): List<String> {
        val visionText = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)))
        return extractAndStitchLines(visionText)
    }

    /**
     * Extracts ML Kit text lines AND stitches horizontally aligned digit elements on the same row
     * so mechanical drum dividers (e.g. "7 4 1" + "5 7" + "9") recombine into a continuous token.
     */
    private fun extractAndStitchLines(visionText: Text): List<String> {
        val rawLines = mutableListOf<String>()
        data class BoxToken(val text: String, val rect: Rect)

        val digitBoxes = mutableListOf<BoxToken>()
        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                val txt = line.text.trim()
                if (txt.isNotBlank()) rawLines.add(txt)
                for (el in line.elements) {
                    val elText = el.text.trim()
                    val box = el.boundingBox ?: continue
                    if (elText.isNotBlank() && elText.any { it.isDigit() || it in "OoIl|SsB" }) {
                        digitBoxes.add(BoxToken(elText, box))
                    }
                }
            }
        }

        if (digitBoxes.size >= 2) {
            val sorted = digitBoxes.sortedBy { it.rect.left }
            val used = BooleanArray(sorted.size)
            for (i in sorted.indices) {
                if (used[i]) continue
                val row = mutableListOf(sorted[i])
                used[i] = true
                var last = sorted[i]
                for (j in i + 1 until sorted.size) {
                    if (used[j]) continue
                    val cand = sorted[j]
                    val avgH = (last.rect.height() + cand.rect.height()) / 2.0
                    if (avgH <= 0.0) continue
                    val heightRatio = max(last.rect.height(), cand.rect.height()).toDouble() /
                        max(1, min(last.rect.height(), cand.rect.height())).toDouble()
                    val centerYDiff = abs(last.rect.centerY() - cand.rect.centerY())
                    val xGap = cand.rect.left - last.rect.right
                    if (heightRatio <= 2.2 && centerYDiff <= avgH * 0.65 && xGap in (-avgH * 0.4).toInt()..(avgH * 1.9).toInt()) {
                        row.add(cand)
                        used[j] = true
                        last = cand
                    }
                }
                if (row.size >= 2) {
                    val stitched = row.joinToString("") { it.text }
                    if (stitched.length in 4..8 && stitched !in rawLines) {
                        rawLines.add(stitched)
                    }
                }
            }
        }
        return rawLines
    }

    private fun decodeAndNormalizeBitmap(context: Context, uri: Uri): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val origW = boundsOpts.outWidth
        val origH = boundsOpts.outHeight
        if (origW <= 0 || origH <= 0) return null

        var sampleSize = 1
        while (max(origW / sampleSize, origH / sampleSize) > MAX_DECODE_DIM) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val exifRotation = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                when (ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (_: Throwable) {
            0f
        }

        if (exifRotation == 0f) return decoded
        val rotated = rotateBitmap(decoded, exifRotation)
        decoded.recycle()
        return rotated
    }

    private fun cropCenter(src: Bitmap, widthFrac: Float, heightFrac: Float): Bitmap {
        val cw = (src.width * widthFrac).roundToInt().coerceIn(1, src.width)
        val ch = (src.height * heightFrac).roundToInt().coerceIn(1, src.height)
        val left = ((src.width - cw) / 2).coerceAtLeast(0)
        val top = ((src.height - ch) / 2).coerceAtLeast(0)
        return Bitmap.createBitmap(src, left, top, cw, ch)
    }

    private fun rotateBitmap(src: Bitmap, degrees: Float): Bitmap {
        val m = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    /**
     * Converts to grayscale, applies percentile contrast stretching + highlight roll-off
     * (mitigating specular sun glare on glass speedometer domes), and optionally inverts polarity.
     */
    private fun enhanceOdometerContrast(src: Bitmap, invert: Boolean): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        val hist = IntArray(256)
        val lum = IntArray(pixels.size)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            val y = ((r * 77 + g * 150 + b * 29) shr 8).coerceIn(0, 255)
            lum[i] = y
            hist[y]++
        }

        // Compute 3rd and 97th percentile bounds to ignore specular sun-glare spikes
        val total = pixels.size
        val lowTarget = (total * 0.03).toInt()
        val highTarget = (total * 0.97).toInt()
        var acc = 0
        var pLow = 0
        var pHigh = 255
        for (v in 0..255) {
            acc += hist[v]
            if (acc >= lowTarget) { pLow = v; break }
        }
        acc = 0
        for (v in 0..255) {
            acc += hist[v]
            if (acc >= highTarget) { pHigh = v; break }
        }
        val span = max(16, pHigh - pLow)

        // Precompute 256-entry tone-mapping LUT (stretch + mild S-curve gamma)
        val lut = IntArray(256)
        for (v in 0..255) {
            val norm = ((v - pLow).toDouble() / span.toDouble()).coerceIn(0.0, 1.0)
            val curved = if (norm < 0.5) {
                0.5 * (2.0 * norm).pow(1.25)
            } else {
                1.0 - 0.5 * (2.0 * (1.0 - norm)).pow(1.25)
            }
            val mapped = (curved * 255.0).roundToInt().coerceIn(0, 255)
            lut[v] = if (invert) 255 - mapped else mapped
        }

        for (i in pixels.indices) {
            val v = lut[lum[i]]
            pixels[i] = Color.rgb(v, v, v)
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)

        // Subtle sharpen/contrast boost via ColorMatrix
        val sharpened = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sharpened)
        val contrast = 1.25f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        val cm = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(out, 0f, 0f, paint)
        out.recycle()
        return sharpened
    }
}
