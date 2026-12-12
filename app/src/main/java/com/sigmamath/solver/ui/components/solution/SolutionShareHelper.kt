package com.sigmamath.solver.ui.components.solution

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sigmamath.solver.core.util.SolutionPdfExporter
import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.ui.components.formatMathForPlainText
import kotlinx.coroutines.launch

/**
 * Formats a complete step-by-step [MathSolution] into clean plain text
 * suitable for clipboard copy, notes, or messaging apps.
 */
fun buildSolutionCopyText(solution: MathSolution, isHindi: Boolean): String {
    return buildString {
        append("📐 SigmaMath Offline - ").append(if (isHindi) "संपूर्ण गणित समाधान" else "Complete Math Solution").append("\n")
        append("━━━━━━━━━━━━━━━━━━━━━\n")
        append("❓ ").append(if (isHindi) "प्रश्न" else "Problem").append(": ").append(formatMathForPlainText(solution.problem)).append("\n")
        append("💡 ").append(if (isHindi) "विधि" else "Method").append(": ").append(formatMathForPlainText(solution.approach)).append("\n")
        if (!solution.formulaUsed.isNullOrBlank()) {
            append("🔬 ").append(if (isHindi) "सूत्र" else "Formula").append(": ").append(formatMathForPlainText(solution.formulaUsed)).append("\n")
        }
        append("━━━━━━━━━━━━━━━━━━━━━\n")
        append("📋 ").append(if (isHindi) "चरण-दर-चरण समाधान" else "Step-by-Step Solution").append(":\n\n")

        solution.steps.forEachIndexed { index, step ->
            append(index + 1).append(". ").append(formatMathForPlainText(step.title)).append("\n")
            val cleanExp = formatMathForPlainText(step.explanation)
            if (cleanExp.isNotBlank()) {
                append("   ").append(cleanExp).append("\n")
            }
            if (step.expression.isNotBlank() && step.expression != solution.problem) {
                append("   👉 ").append(formatMathForPlainText(step.expression)).append("\n")
            }
            append("\n")
        }

        append("━━━━━━━━━━━━━━━━━━━━━\n")
        append("✅ ").append(if (isHindi) "अंतिम उत्तर" else "Final Answer").append(": ").append(formatMathForPlainText(solution.finalAnswer)).append("\n")
        if (!solution.verification.isNullOrBlank()) {
            append("🎯 ").append(if (isHindi) "सत्यापन" else "Verification").append(": ").append(formatMathForPlainText(solution.verification)).append("\n")
        }
        if (!solution.proTip.isNullOrBlank()) {
            append("⚡ ").append(if (isHindi) "प्रो-टिप" else "Pro-Tip").append(": ").append(formatMathForPlainText(solution.proTip)).append("\n")
        }
        append("━━━━━━━━━━━━━━━━━━━━━\n")
        append("📱 SigmaMath Android App")
    }
}

fun copySolutionTextToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    val clip = ClipData.newPlainText("Math Solution", text)
    clipboard.setPrimaryClip(clip)
}

fun copyFullSolutionWithToast(context: Context, solution: MathSolution, isHindi: Boolean) {
    val textToCopy = buildSolutionCopyText(solution, isHindi)
    copySolutionTextToClipboard(context, textToCopy)
    Toast.makeText(
        context,
        if (isHindi) "संपूर्ण समाधान (प्रश्न, चरण व उत्तर) कॉपी किया गया!" else "Complete step-by-step solution copied!",
        Toast.LENGTH_SHORT
    ).show()
}

fun copyFinalAnswerWithToast(context: Context, solution: MathSolution, isHindi: Boolean) {
    val cleanAns = formatMathForPlainText(solution.finalAnswer)
    copySolutionTextToClipboard(context, cleanAns)
    Toast.makeText(
        context,
        if (isHindi) "अंतिम उत्तर ($cleanAns) कॉपी किया गया!" else "Final answer ($cleanAns) copied!",
        Toast.LENGTH_SHORT
    ).show()
}

@Composable
fun SolutionFooterActions(
    solution: MathSolution,
    isHindi: Boolean,
    showExportOptions: Boolean,
    onSolveAnother: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isExportingPdf by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (showExportOptions) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { copyFullSolutionWithToast(context, solution, isHindi) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_copy_full_solution_bottom"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isHindi) "कॉपी" else "Copy",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = {
                        if (!isExportingPdf) {
                            isExportingPdf = true
                            scope.launch {
                                try {
                                    SolutionPdfExporter.exportAndSharePdfAsync(context, solution, isHindi)
                                } finally {
                                    isExportingPdf = false
                                }
                            }
                        }
                    },
                    enabled = !isExportingPdf,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_share_pdf"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isExportingPdf) "..." else "PDF",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = { SolutionPdfExporter.shareAsTextCard(context, solution, isHindi) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_share_text_card"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isHindi) "शेयर" else "Share",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        Button(
            onClick = onSolveAnother,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("btn_solve_another"),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isHindi) "नया प्रश्न हल करें" else "Solve Another Problem",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
