package com.ledgekit.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipInputStream

sealed class StatementExtractionResult {
    data class Success(
        val text: String,
        val fileName: String,
        val usedOcrFallback: Boolean = false
    ) : StatementExtractionResult()

    data class PasswordRequired(
        val fileName: String,
        val wrongPassword: Boolean = false
    ) : StatementExtractionResult()

    data class Failure(val message: String) : StatementExtractionResult()
}

/**
 * Extracts readable text or tabular rows from any payment app or bank statement file:
 * - PDF (native PDFBox-Android extraction with optional password + ML Kit OCR fallback for scans)
 * - XLSX (lightweight pure-Kotlin ZIP + XML worksheet reader)
 * - HTML (table-preserving tag stripper)
 * - CSV / TSV / TXT (bounded UTF-8 reader)
 */
object StatementFileExtractor {

    private const val MAX_FILE_BYTES = 25L * 1024L * 1024L
    private const val MAX_OCR_PAGES = 12
    private const val MIN_NATIVE_PDF_CHARS = 40
    private val pdfBoxInitialized = AtomicBoolean(false)

    fun extractFromUri(
        context: Context,
        uri: Uri,
        password: String? = null
    ): StatementExtractionResult {
        val fileName = resolveDisplayName(context, uri) ?: "statement"
        val bytes = try {
            readBytesBounded(context, uri, MAX_FILE_BYTES)
        } catch (e: Exception) {
            return StatementExtractionResult.Failure(e.message ?: "Unable to read selected file.")
        }
        if (bytes.isEmpty()) {
            return StatementExtractionResult.Failure("Selected file is empty.")
        }

        val lowerName = fileName.lowercase(Locale.US)
        val isPdf = lowerName.endsWith(".pdf") || hasMagic(bytes, "%PDF".toByteArray(Charsets.US_ASCII))
        val isXlsx = lowerName.endsWith(".xlsx") ||
            (hasMagic(bytes, byteArrayOf(0x50, 0x4B, 0x03, 0x04)) && lowerName.endsWith(".xls").not())

        return when {
            isPdf -> extractPdf(context, bytes, fileName, password)
            isXlsx -> extractXlsx(bytes, fileName)
            lowerName.endsWith(".html") || lowerName.endsWith(".htm") || looksLikeHtml(bytes) -> {
                val raw = bytes.toString(Charsets.UTF_8)
                StatementExtractionResult.Success(stripHtmlToTabularText(raw), fileName)
            }
            else -> {
                StatementExtractionResult.Success(bytes.toString(Charsets.UTF_8), fileName)
            }
        }
    }

    private fun extractPdf(
        context: Context,
        bytes: ByteArray,
        fileName: String,
        password: String?
    ): StatementExtractionResult {
        if (pdfBoxInitialized.compareAndSet(false, true)) {
            PDFBoxResourceLoader.init(context.applicationContext)
        }
        val nativeText = try {
            val doc = if (password.isNullOrEmpty()) {
                PDDocument.load(bytes)
            } else {
                PDDocument.load(bytes, password)
            }
            doc.use { pd ->
                val stripper = PDFTextStripper().apply {
                    sortByPosition = true
                }
                stripper.getText(pd)
            }
        } catch (_: InvalidPasswordException) {
            return StatementExtractionResult.PasswordRequired(
                fileName = fileName,
                wrongPassword = !password.isNullOrEmpty()
            )
        } catch (e: Exception) {
            AppLogger.warn("PDFBox extraction failed for $fileName: ${e.message}", tag = "StatementImport")
            ""
        }

        val nonWsCount = nativeText.count { !it.isWhitespace() }
        if (nonWsCount >= MIN_NATIVE_PDF_CHARS) {
            return StatementExtractionResult.Success(nativeText, fileName, usedOcrFallback = false)
        }

        // Scanned/image-only PDF fallback using Android PdfRenderer + unbundled ML Kit OCR
        val ocrText = runCatching { extractPdfViaOcr(context, bytes) }
            .onFailure { err ->
                AppLogger.warn("PDF OCR fallback failed for $fileName: ${err.message}", tag = "StatementImport")
            }
            .getOrDefault("")
        if (ocrText.isNotBlank()) {
            return StatementExtractionResult.Success(ocrText, fileName, usedOcrFallback = true)
        }

        return if (nativeText.isNotBlank()) {
            StatementExtractionResult.Success(nativeText, fileName, usedOcrFallback = false)
        } else {
            StatementExtractionResult.Failure("Could not extract text from PDF. If it is password-protected or image-only, try exporting as CSV or unlocking the PDF.")
        }
    }

    private fun extractPdfViaOcr(context: Context, bytes: ByteArray): String {
        val tempFile = File.createTempFile("ledgekit_stmt_", ".pdf", context.cacheDir)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            tempFile.writeBytes(bytes)
            val pfd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val sb = StringBuilder()
            pfd.use { fd ->
                PdfRenderer(fd).use { renderer ->
                    val pageCount = minOf(renderer.pageCount, MAX_OCR_PAGES)
                    for (pageIdx in 0 until pageCount) {
                        renderer.openPage(pageIdx).use { page ->
                            val scale = 2
                            val width = (page.width * scale).coerceIn(600, 2200)
                            val height = (page.height * scale).coerceIn(800, 3000)
                            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                            try {
                                Canvas(bmp).drawColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                val result = Tasks.await(
                                    recognizer.process(InputImage.fromBitmap(bmp, 0)),
                                    15L,
                                    TimeUnit.SECONDS
                                )
                                if (result.text.isNotBlank()) {
                                    sb.append(result.text).append('\n')
                                }
                            } finally {
                                bmp.recycle()
                            }
                        }
                    }
                }
            }
            return sb.toString()
        } finally {
            runCatching { recognizer.close() }
            runCatching { tempFile.delete() }
        }
    }

    internal fun extractXlsx(bytes: ByteArray, fileName: String): StatementExtractionResult {
        return try {
            val csv = parseXlsxBytesToCsv(bytes)
            if (csv.isBlank()) {
                StatementExtractionResult.Failure("No tabular rows found in Excel file.")
            } else {
                StatementExtractionResult.Success(csv, fileName)
            }
        } catch (e: Exception) {
            StatementExtractionResult.Failure("Could not read Excel (.xlsx) file: ${e.message}")
        }
    }

    /**
     * Pure-JVM lightweight XLSX reader (reads xl/sharedStrings.xml and the first worksheet XML).
     */
    internal fun parseXlsxBytesToCsv(bytes: ByteArray): String {
        var sharedStringsXml: String? = null
        var sheetXml: String? = null

        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name.lowercase(Locale.US)
                if (name == "xl/sharedstrings.xml") {
                    sharedStringsXml = zis.readBytes().toString(Charsets.UTF_8)
                } else if (sheetXml == null && name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml")) {
                    sheetXml = zis.readBytes().toString(Charsets.UTF_8)
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val worksheet = sheetXml ?: return ""
        val sharedStrings = sharedStringsXml?.let { parseSharedStringsXml(it) }.orEmpty()
        return parseWorksheetXmlToCsv(worksheet, sharedStrings)
    }

    internal fun parseSharedStringsXml(xml: String): List<String> {
        val result = mutableListOf<String>()
        val siRegex = Regex("""<si\b[^>]*>(.*?)</si>""", setOf(RegexOption.DOT_MATCHES_ALL))
        val tRegex = Regex("""<t\b[^>]*>(.*?)</t>""", setOf(RegexOption.DOT_MATCHES_ALL))
        for (siMatch in siRegex.findAll(xml)) {
            val body = siMatch.groupValues[1]
            val joined = tRegex.findAll(body).joinToString("") { unescapeXml(it.groupValues[1]) }
            result.add(joined)
        }
        return result
    }

    internal fun parseWorksheetXmlToCsv(xml: String, sharedStrings: List<String>): String {
        val rowRegex = Regex("""<row\b[^>]*>(.*?)</row>""", setOf(RegexOption.DOT_MATCHES_ALL))
        val cellRegex = Regex("""<c\b([^>]*)>(.*?)</c>""", setOf(RegexOption.DOT_MATCHES_ALL))
        val typeAttrRegex = Regex("t=\"([^\"]+)\"")
        val refAttrRegex = Regex("r=\"([A-Z]+)\\d+\"")
        val vRegex = Regex("""<v\b[^>]*>(.*?)</v>""", setOf(RegexOption.DOT_MATCHES_ALL))
        val isTextRegex = Regex("""<t\b[^>]*>(.*?)</t>""", setOf(RegexOption.DOT_MATCHES_ALL))

        val outLines = mutableListOf<String>()
        for (rowMatch in rowRegex.findAll(xml)) {
            val cellsByCol = sortedMapOf<Int, String>()
            var fallbackCol = 0
            for (cellMatch in cellRegex.findAll(rowMatch.groupValues[1])) {
                val attrs = cellMatch.groupValues[1]
                val body = cellMatch.groupValues[2]
                val colIdx = refAttrRegex.find(attrs)?.groupValues?.getOrNull(1)
                    ?.let { excelColumnToIndex(it) } ?: fallbackCol
                fallbackCol = colIdx + 1

                val cellType = typeAttrRegex.find(attrs)?.groupValues?.getOrNull(1).orEmpty()
                val rawValue = when (cellType) {
                    "s" -> {
                        val idx = vRegex.find(body)?.groupValues?.getOrNull(1)?.trim()?.toIntOrNull()
                        if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
                    }
                    "inlineStr" -> {
                        isTextRegex.findAll(body).joinToString("") { unescapeXml(it.groupValues[1]) }
                    }
                    else -> {
                        unescapeXml(vRegex.find(body)?.groupValues?.getOrNull(1).orEmpty())
                    }
                }
                cellsByCol[colIdx] = rawValue
            }
            if (cellsByCol.isNotEmpty()) {
                val maxCol = cellsByCol.lastKey()
                val rowValues = (0..maxCol).map { idx -> csvEscape(cellsByCol[idx].orEmpty()) }
                outLines.add(rowValues.joinToString(","))
            }
        }
        return outLines.joinToString("\n")
    }

    internal fun stripHtmlToTabularText(html: String): String {
        val noScripts = html
            .replace(Regex("""<script\b[^>]*>.*?</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("""<style\b[^>]*>.*?</style>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
        val withBreaks = noScripts
            .replace(Regex("""</(?:tr|p|div|li|h[1-6])>|<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""</(?:td|th)>""", RegexOption.IGNORE_CASE), "\t")
            .replace(Regex("""<[^>]+>"""), "")
        return unescapeXml(withBreaks)
            .replace("&nbsp;", " ")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    private fun excelColumnToIndex(colRef: String): Int {
        var idx = 0
        for (ch in colRef) {
            idx = idx * 26 + (ch - 'A' + 1)
        }
        return (idx - 1).coerceAtLeast(0)
    }

    private fun csvEscape(value: String): String {
        val clean = value.replace("\r\n", " ").replace('\n', ' ').trim()
        return if (clean.contains(',') || clean.contains('"')) {
            val escaped = clean.replace("\"", "\"\"")
            "\"$escaped\""
        } else {
            clean
        }
    }

    private fun unescapeXml(raw: String): String {
        return raw
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
    }

    private fun looksLikeHtml(bytes: ByteArray): Boolean {
        val head = bytes.copyOfRange(0, minOf(bytes.size, 256))
            .toString(Charsets.UTF_8)
            .trimStart()
            .lowercase(Locale.US)
        return head.startsWith("<!doctype html") || head.startsWith("<html") || head.contains("<table")
    }

    private fun hasMagic(bytes: ByteArray, magic: ByteArray): Boolean {
        if (bytes.size < magic.size) return false
        for (i in magic.indices) {
            if (bytes[i] != magic[i]) return false
        }
        return true
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment
    }

    private fun readBytesBounded(context: Context, uri: Uri, maxBytes: Long): ByteArray {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("Unable to open selected file.")
        return input.use { stream ->
            val buf = ByteArray(16 * 1024)
            val out = ByteArrayOutputStream()
            var total = 0L
            while (true) {
                val n = stream.read(buf)
                if (n < 0) break
                total += n
                if (total > maxBytes) {
                    throw IllegalArgumentException("File exceeds ${maxBytes / (1024 * 1024)} MB limit.")
                }
                out.write(buf, 0, n)
            }
            out.toByteArray()
        }
    }
}
