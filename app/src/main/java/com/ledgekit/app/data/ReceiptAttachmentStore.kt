package com.ledgekit.app.data

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.ledgekit.app.security.LedgeKitKeystoreManager
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Local receipt photo attachment & ML Kit OCR scanner.
 * Stores copied receipt images under app-private filesDir/receipts/ (zero extra
 * permissions, zero Room schema migration) and links them via receipt filename tags.
 */
object ReceiptAttachmentStore {
    private const val RECEIPTS_DIR = "receipts"
    private const val MAX_RECEIPT_BYTES = 15L * 1024L * 1024L
    internal const val DEFAULT_ORPHAN_GRACE_MILLIS = 15L * 60L * 1000L

    private val RECEIPT_TAG_REGEX = Regex("""\[receipt:([^\]]+)\]""")

    fun saveReceiptCopy(context: Context, sourceUri: Uri): File? = runCatching {
        val dir = File(context.filesDir, RECEIPTS_DIR).apply { mkdirs() }
        val suffix = UUID.randomUUID().toString().take(8)
        val fileName = "rcpt_${DateTimeFormatters.formatFileTimestamp(System.currentTimeMillis())}_$suffix.enc"
        val dest = File(dir, fileName)
        try {
            val input = context.contentResolver.openInputStream(sourceUri) ?: return null
            val plainBytes = input.use { stream ->
                val baos = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var totalBytes = 0L
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    totalBytes += read
                    if (totalBytes > MAX_RECEIPT_BYTES) {
                        throw IllegalArgumentException("Receipt image exceeds 15 MB limit")
                    }
                    baos.write(buffer, 0, read)
                }
                baos.toByteArray()
            }
            val encrypted = LedgeKitKeystoreManager.encryptReceiptBytes(plainBytes)
            FileOutputStream(dest).use { output ->
                output.write(encrypted)
                output.flush()
                output.fd.sync()
            }
            dest
        } catch (t: Throwable) {
            runCatching { dest.delete() }
            throw t
        }
    }.getOrNull()

    fun getReceiptFile(context: Context, fileName: String): File? {
        val clean = File(fileName).name
        if (clean.isBlank()) return null
        val f = File(File(context.filesDir, RECEIPTS_DIR), clean)
        return f.takeIf { it.exists() }
    }

    fun readReceiptBytes(context: Context, fileName: String): ByteArray? = runCatching {
        val file = getReceiptFile(context, fileName) ?: return null
        LedgeKitKeystoreManager.decryptReceiptBytesIfEncrypted(file.readBytes())
    }.getOrNull()

    fun extractReceiptFileNames(note: String): List<String> {
        if (note.isBlank() || !note.contains("[receipt:")) return emptyList()
        return RECEIPT_TAG_REGEX.findAll(note)
            .mapNotNull { File(it.groupValues[1].trim()).name.takeIf { n -> n.isNotBlank() } }
            .toList()
    }

    fun pruneOrphanReceipts(
        context: Context,
        activeNotes: Collection<String>,
        minAgeMillis: Long = DEFAULT_ORPHAN_GRACE_MILLIS,
        nowMillis: Long = System.currentTimeMillis()
    ): Int {
        val dir = File(context.filesDir, RECEIPTS_DIR)
        return pruneOrphanReceiptsInDir(dir, activeNotes, minAgeMillis, nowMillis)
    }

    internal fun pruneOrphanReceiptsInDir(
        dir: File,
        activeNotes: Collection<String>,
        minAgeMillis: Long = DEFAULT_ORPHAN_GRACE_MILLIS,
        nowMillis: Long = System.currentTimeMillis()
    ): Int {
        if (!dir.exists() || !dir.isDirectory) return 0
        val referenced = HashSet<String>()
        for (note in activeNotes) {
            referenced.addAll(extractReceiptFileNames(note))
        }
        var deleted = 0
        dir.listFiles()?.forEach { f ->
            if (f.isFile && f.name !in referenced) {
                val ageMillis = nowMillis - f.lastModified()
                if (ageMillis >= minAgeMillis && runCatching { f.delete() }.getOrDefault(false)) {
                    deleted++
                }
            }
        }
        return deleted
    }

    fun scanReceiptUri(
        context: Context,
        uri: Uri,
        onResult: (Result<ParsedReceipt>) -> Unit
    ) {
        val image = runCatching { InputImage.fromFilePath(context, uri) }.getOrElse {
            onResult(Result.failure(it))
            return
        }
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                recognizer.close()
                onResult(Result.success(ReceiptParser.parse(visionText.text)))
            }
            .addOnFailureListener { err ->
                recognizer.close()
                onResult(Result.failure(err))
            }
            .addOnCanceledListener {
                recognizer.close()
                onResult(Result.failure(IllegalStateException("Receipt scan canceled")))
            }
    }
}
