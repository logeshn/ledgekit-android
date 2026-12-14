package com.ledgekit.app.data

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.io.FileOutputStream

/**
 * Local receipt photo attachment & ML Kit OCR scanner.
 * Stores copied receipt images under app-private filesDir/receipts/ (zero extra
 * permissions, zero Room schema migration) and links them via receipt filename tags.
 */
object ReceiptAttachmentStore {
    private const val RECEIPTS_DIR = "receipts"

    fun saveReceiptCopy(context: Context, sourceUri: Uri): File? = runCatching {
        val dir = File(context.filesDir, RECEIPTS_DIR).apply { mkdirs() }
        val fileName = "rcpt_${DateTimeFormatters.formatFileTimestamp(System.currentTimeMillis())}.jpg"
        val dest = File(dir, fileName)
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
            FileOutputStream(dest).use { output ->
                input.copyTo(output)
            }
        } ?: return null
        dest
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
    }
}
