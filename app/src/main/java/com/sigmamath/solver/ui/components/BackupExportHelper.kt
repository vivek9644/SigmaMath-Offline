package com.sigmamath.solver.ui.components

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
                Toast.makeText(
                    context,
                    if (isHindi) "अमान्य बैकअप फ़ाइल! कृपया सही SigmaMath JSON चुनें।"
                    else "Invalid backup file! Please select a valid SigmaMath JSON backup.",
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

/**
 * Clean Material 3 dialog presenting JSON Backup, CSV Export, and JSON Restore options.
 */
@Composable
fun BackupExportDialog(
    isHindi: Boolean,
    isBusy: Boolean,
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit,
    onImportJson: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.SaveAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isHindi) "बैकअप और एक्सपोर्ट" else "Backup & Export",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isHindi)
                        "अपना संपूर्ण गणित इतिहास, कस्टम सूत्र और बुकमार्क ऑफ़लाइन फ़ाइल के रूप में सहेजें या किसी भी समय वापस रिस्टोर करें।"
                    else
                        "Save your complete math history, custom formulas, and bookmarks to an offline file or restore them anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                BackupOptionTile(
                    icon = Icons.Default.CloudDownload,
                    title = if (isHindi) "JSON बैकअप सहेजें (पूर्ण डेटा)" else "Save JSON Backup (Full Data)",
                    subtitle = if (isHindi) "सभी हल, चरण, कस्टम सूत्र और बुकमार्क" else "All solutions, steps, custom formulas & bookmarks",
                    enabled = !isBusy,
                    testTag = "dialog_export_json_btn",
                    onClick = {
                        onDismiss()
                        onExportJson()
                    }
                )

                BackupOptionTile(
                    icon = Icons.Default.TableChart,
                    title = if (isHindi) "CSV स्प्रेडशीट एक्सपोर्ट करें" else "Export CSV Spreadsheet",
                    subtitle = if (isHindi) "Excel / Google Sheets (हिंदी UTF-8 सपोर्ट)" else "Excel / Google Sheets compatible table",
                    enabled = !isBusy,
                    testTag = "dialog_export_csv_btn",
                    onClick = {
                        onDismiss()
                        onExportCsv()
                    }
                )

                BackupOptionTile(
                    icon = Icons.Default.Restore,
                    title = if (isHindi) "JSON बैकअप से रिस्टोर करें" else "Restore from JSON Backup",
                    subtitle = if (isHindi) "बिना डुप्लीकेट बनाए सुरक्षित रूप से डेटा जोड़ें" else "Safely merge backup without creating duplicates",
                    enabled = !isBusy,
                    testTag = "dialog_import_json_btn",
                    onClick = {
                        onDismiss()
                        onImportJson()
                    }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) {
                Text(if (isHindi) "बंद करें" else "Close")
            }
        }
    )
}

@Composable
private fun BackupOptionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
