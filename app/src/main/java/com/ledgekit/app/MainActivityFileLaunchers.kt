package com.ledgekit.app

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import com.ledgekit.app.viewmodel.FinanceViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

internal data class MainActivityFileLaunchers(
    val cashewSql: ManagedActivityResultLauncher<Array<String>, Uri?>,
    val exportSql: ManagedActivityResultLauncher<String, Uri?>,
    val exportCsv: ManagedActivityResultLauncher<String, Uri?>,
    val exportVaultCsv: ManagedActivityResultLauncher<String, Uri?>,
    val exportVaultJson: ManagedActivityResultLauncher<String, Uri?>,
    val exportLocalJson: ManagedActivityResultLauncher<String, Uri?>,
    val importLocalJson: ManagedActivityResultLauncher<Array<String>, Uri?>,
    val importCsv: ManagedActivityResultLauncher<Array<String>, Uri?>
)

@Composable
internal fun rememberMainActivityFileLaunchers(
    context: Context,
    vm: FinanceViewModel,
    scope: CoroutineScope,
    getPendingVaultCsv: () -> String,
    getPendingVaultJson: () -> String,
    onResultCompleted: () -> Unit
): MainActivityFileLaunchers {
    val cashewSqlLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        onResultCompleted()
        if (uri != null) {
            Toast.makeText(context, "Importing Cashew database...", Toast.LENGTH_SHORT).show()
            vm.importCashewSql(uri) { res ->
                res.onSuccess { s ->
                    val budgetNote = if (s.partialCategoryBudgets > 0) {
                        " (${s.partialCategoryBudgets} multi-category budget(s) set to All Categories)"
                    } else ""
                    Toast.makeText(
                        context,
                        "Imported ${s.transactions} txns, ${s.categories} categories, ${s.wallets} wallets!$budgetNote",
                        Toast.LENGTH_LONG
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(context, "Import failed: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val exportSqlLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/x-sqlite3")
    ) { uri ->
        onResultCompleted()
        if (uri != null) {
            vm.exportCashewSqlBytes { res ->
                res.onSuccess { bytes ->
                    scope.launch(Dispatchers.IO) {
                        val writeRes = runCatching {
                            context.contentResolver.openOutputStream(uri)?.use { out -> out.write(bytes) }
                                ?: error("Unable to open output stream")
                        }
                        withContext(Dispatchers.Main) {
                            writeRes.onSuccess {
                                Toast.makeText(context, "Exported Cashew-compatible .sql file!", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                Toast.makeText(context, "Export failed: ${err.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }.onFailure { err ->
                    Toast.makeText(context, "Export failed: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        onResultCompleted()
        if (uri != null) {
            vm.buildExportCsv { res ->
                res.onSuccess { csvPayload ->
                    scope.launch(Dispatchers.IO) {
                        val writeRes = runCatching {
                            context.contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(csvPayload.toByteArray(Charsets.UTF_8))
                            } ?: error("Unable to open output stream")
                        }
                        withContext(Dispatchers.Main) {
                            writeRes.onSuccess {
                                Toast.makeText(context, "Exported CSV", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                Toast.makeText(context, "CSV export failed: ${err.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }.onFailure { err ->
                    Toast.makeText(context, "CSV export failed: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val exportVaultCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        onResultCompleted()
        val payload = getPendingVaultCsv()
        if (uri != null && payload.isNotBlank()) {
            scope.launch(Dispatchers.IO) {
                val writeRes = runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open output stream")
                }
                withContext(Dispatchers.Main) {
                    writeRes.onSuccess {
                        Toast.makeText(context, "Saved OrderVault CSV!", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(context, "Save failed: ${err.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    val exportVaultJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        onResultCompleted()
        val payload = getPendingVaultJson()
        if (uri != null && payload.isNotBlank()) {
            scope.launch(Dispatchers.IO) {
                val writeRes = runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open output stream")
                }
                withContext(Dispatchers.Main) {
                    writeRes.onSuccess {
                        Toast.makeText(context, "Saved OrderVault JSON!", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(context, "Save failed: ${err.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    val exportLocalJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        onResultCompleted()
        if (uri != null) {
            vm.exportDriveJson { res ->
                res.onSuccess { jsonPayload ->
                    scope.launch(Dispatchers.IO) {
                        val writeRes = runCatching {
                            context.contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(jsonPayload.toByteArray(Charsets.UTF_8))
                            } ?: error("Unable to open output stream")
                        }
                        withContext(Dispatchers.Main) {
                            writeRes.onSuccess {
                                Toast.makeText(context, "Exported LedgeKit JSON backup!", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                Toast.makeText(context, "Backup export failed: ${err.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }.onFailure { err ->
                    Toast.makeText(context, "Backup export failed: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val importLocalJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        onResultCompleted()
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val readRes = runCatching { readUriTextBounded(context, uri) }
                withContext(Dispatchers.Main) {
                    readRes.onSuccess { jsonText ->
                        vm.restoreDriveJson(jsonText) { res ->
                            res.onSuccess { count ->
                                Toast.makeText(context, "Restored $count transactions from JSON backup!", Toast.LENGTH_LONG).show()
                            }.onFailure { err ->
                                Toast.makeText(context, "Restore failed: ${err.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    }.onFailure { err ->
                        Toast.makeText(context, "Could not read file: ${err.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    val importCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        onResultCompleted()
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val readRes = runCatching { readUriTextBounded(context, uri) }
                withContext(Dispatchers.Main) {
                    readRes.onSuccess { text ->
                        vm.importCsv(text) { res ->
                            res.onSuccess { count ->
                                Toast.makeText(context, "Imported $count transactions", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                Toast.makeText(context, "CSV import failed: ${err.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    }.onFailure { err ->
                        Toast.makeText(context, "Could not read CSV: ${err.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    return MainActivityFileLaunchers(
        cashewSql = cashewSqlLauncher,
        exportSql = exportSqlLauncher,
        exportCsv = exportCsvLauncher,
        exportVaultCsv = exportVaultCsvLauncher,
        exportVaultJson = exportVaultJsonLauncher,
        exportLocalJson = exportLocalJsonLauncher,
        importLocalJson = importLocalJsonLauncher,
        importCsv = importCsvLauncher
    )
}

internal fun readUriTextBounded(
    context: Context,
    uri: Uri,
    maxBytes: Long = 25L * 1024L * 1024L
): String {
    val input = context.contentResolver.openInputStream(uri)
        ?: throw IllegalArgumentException("Unable to read selected file")
    return input.use { stream ->
        val buffer = ByteArray(16 * 1024)
        val out = ByteArrayOutputStream()
        var total = 0L
        while (true) {
            val n = stream.read(buffer)
            if (n < 0) break
            total += n
            if (total > maxBytes) {
                throw IllegalArgumentException(
                    "File exceeds maximum supported size (${maxBytes / (1024 * 1024)} MB)."
                )
            }
            out.write(buffer, 0, n)
        }
        out.toString(Charsets.UTF_8.name())
    }
}
