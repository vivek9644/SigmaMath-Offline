package com.sigmamath.solver.ui.components

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.sigmamath.solver.core.util.Logger
import com.sigmamath.solver.ui.viewmodel.MathViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MAX_BACKUP_BYTES = 5 * 1024 * 1024 // 5 MB safety limit

data class BackupExportActions(
    val isBusy: Boolean,
    val exportJson: () -> Unit,
    val exportCsv: () -> Unit,
    val importJson: () -> Unit
)

/**
 * Zero-permission Storage Access Framework (SAF) Backup, CSV Export & JSON Restore controller.
 * Complies with Google Play storage policies (no READ/WRITE_EXTERNAL_STORAGE required).
 */
@Composable
fun rememberBackupExportActions(
    viewModel: MathViewModel,
    isHindi: Boolean
): BackupExportActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isBusy by remember { mutableStateOf(false) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isBusy = true
        scope.launch {
            try {
                val jsonPayload = viewModel.exportHistoryToJson()
                writeTextToUri(context, uri, jsonPayload)
                Toast.makeText(
                    context,
                    if (isHindi) "JSON बैकअप सफलतापूर्वक सहेजा गया!" else "JSON backup saved successfully!",
                    Toast.LENGTH_LONG
                ).show()
            } catch (e: Exception) {
                Logger.e("JSON backup export failed", e, "BackupExportHelper")
                Toast.makeText(
                    context,
                    if (isHindi) "बैकअप सहेजने में समस्या आई। कृपया पुनः प्रयास करें।"
                    else "Could not save JSON backup. Please try again.",
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                isBusy = false
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isBusy = true
        scope.launch {
            try {
                val csvPayload = viewModel.exportHistoryToCsv()
                writeTextToUri(context, uri, csvPayload)
                Toast.makeText(
                    context,
                    if (isHindi) "CSV स्प्रेडशीट सफलतापूर्वक एक्सपोर्ट हुई!" else "CSV spreadsheet exported successfully!",
                    Toast.LENGTH_LONG
                ).show()
            } catch (e: Exception) {
                Logger.e("CSV export failed", e, "BackupExportHelper")
                Toast.makeText(
                    context,
                    if (isHindi) "CSV एक्सपोर्ट करने में समस्या आई। कृपया पुनः प्रयास करें।"
                    else "Could not export CSV file. Please try again.",
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                isBusy = false
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isBusy = true
        scope.launch {
            try {
                val rawText = readTextFromUri(context, uri)
                val result = viewModel.importHistoryFromJson(rawText)
                val msg = if (isHindi) {
                    buildString {
                        append("रिस्टोर सफल: ${result.importedProblems} प्रश्न")
                        if (result.importedFormulas > 0) append(", ${result.importedFormulas} कस्टम सूत्र")
                        if (result.importedBookmarks > 0) append(", ${result.importedBookmarks} बुकमार्क")
                        if (result.skippedDuplicates > 0) append(" (${result.skippedDuplicates} डुप्लीकेट छोड़े गए)")
                    }
                } else {
                    buildString {
                        append("Restored: ${result.importedProblems} problems")
                        if (result.importedFormulas > 0) append(", ${result.importedFormulas} custom formulas")
                        if (result.importedBookmarks > 0) append(", ${result.importedBookmarks} bookmarks")
                        if (result.skippedDuplicates > 0) append(" (${result.skippedDuplicates} duplicates skipped)")
                    }
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Logger.e("JSON backup import failed", e, "BackupExportHelper")
                val isOversized = e.message?.contains("5 MB", ignoreCase = true) == true
                Toast.makeText(
                    context,
                    when {
                        isOversized && isHindi -> "बैकअप फ़ाइल 5 MB से बड़ी है। कृपया छोटी फ़ाइल चुनें।"
                        isOversized -> "Backup file exceeds 5 MB limit. Please select a smaller file."
                        isHindi -> "अमान्य बैकअप फ़ाइल! कृपया सही SigmaMath JSON चुनें।"
                        else -> "Invalid backup file! Please select a valid SigmaMath JSON backup."
                    },
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                isBusy = false
            }
        }
    }

    val timestamp = {
        SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
    }

    return remember(isBusy, isHindi) {
        BackupExportActions(
            isBusy = isBusy,
            exportJson = {
                if (!isBusy) exportJsonLauncher.launch("SigmaMath_Backup_${timestamp()}.json")
            },
            exportCsv = {
                if (!isBusy) exportCsvLauncher.launch("SigmaMath_History_${timestamp()}.csv")
            },
            importJson = {
                if (!isBusy) importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            }
        )
    }
}

private suspend fun writeTextToUri(context: Context, uri: Uri, content: String) =
    withContext(Dispatchers.IO) {
        val stream = context.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("Unable to open selected document for writing")
        stream.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
            out.flush()
        }
    }

private suspend fun readTextFromUri(context: Context, uri: Uri): String =
    withContext(Dispatchers.IO) {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to read selected document")
        stream.use { input ->
            val buffer = ByteArray(8192)
            val output = ByteArrayOutputStream()
            var totalBytes = 0
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                totalBytes += read
                if (totalBytes > MAX_BACKUP_BYTES) {
                    throw IllegalArgumentException("Backup file exceeds maximum 5 MB size limit.")
                }
                output.write(buffer, 0, read)
            }
            output.toString(Charsets.UTF_8.name())
        }
    }

