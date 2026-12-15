package com.ledgekit.app.data

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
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

    fun saveReceiptCopy(context: Context, sourceUri: Uri): File? = runCatching {
        val dir = File(context.filesDir, RECEIPTS_DIR).apply { mkdirs() }
        val suffix = UUID.randomUUID().toString().take(8)
        val fileName = "rcpt_${DateTimeFormatters.formatFileTimestamp(System.currentTimeMillis())}_$suffix.jpg"
        val dest = File(dir, fileName)
        try {
            val input = context.contentResolver.openInputStream(sourceUri) ?: return null
            input.use { stream ->
                FileOutputStream(dest).use { output ->
                    val buffer = ByteArray(8 * 1024)
                    var totalBytes = 0L
                    while (true) {
                        val read = stream.read(buffer)
                        if (read < 0) break
                        totalBytes += read
                        if (totalBytes > MAX_RECEIPT_BYTES) {
                            throw IllegalArgumentException("Receipt image exceeds 15 MB limit")
                        }
                        output.write(buffer, 0, read)
                    }
                }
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
