package com.sigmamath.solver.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

enum class MatrixOperation(val fnPrefix: String, val labelEn: String, val labelHi: String) {
    DETERMINANT("det", "Determinant (det)", "सारणिक (det)"),
    INVERSE("inv", "Inverse (inv)", "व्युत्क्रम (inv)"),
    TRACE("trace", "Trace (tr)", "अनुरेख (trace)")
}

/**
 * Pure formatting and validation helpers for Visual Matrix & Fraction Builders.
 * Outputs 100% SmartMathEngine / MatrixAndSystemSolver / FractionAndPercentageSolver compatible syntax.
 */
object VisualMathFormatter {

    private val simpleTokenRegex = Regex("""^-?[a-zA-Z0-9.]+$""")
    private val numericCellRegex = Regex("""^-?\d+(\.\d+)?(/\d+)?$""")

    fun isValidMatrixCell(raw: String): Boolean {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return false
        return numericCellRegex.matches(cleaned)
    }

    /**
     * Builds matrix notation such as `det([1, 2; 3, 4])` or `inv([1, 2, 3; 0, 1, 4; 5, 6, 0])`.
     * Blank cells default to "0" when [defaultBlankToZero] is true; returns null if any populated cell is malformed.
     */
    fun formatMatrixExpression(
        operation: MatrixOperation,
        cells: List<List<String>>,
        defaultBlankToZero: Boolean = true
    ): String? {
        if (cells.isEmpty()) return null
        val size = cells.size
        if (cells.any { it.size != size }) return null

        val normalizedRows = mutableListOf<String>()
        for (row in cells) {
            val formattedCols = mutableListOf<String>()
            for (cell in row) {
                val trimmed = cell.trim().ifEmpty { if (defaultBlankToZero) "0" else return null }
                if (!isValidMatrixCell(trimmed)) return null
                formattedCols.add(trimmed)
            }
            normalizedRows.add(formattedCols.joinToString(", "))
        }
        return "${operation.fnPrefix}([${normalizedRows.joinToString("; ")}])"
    }

    /**
     * Builds exact fraction syntax:
     * - Mixed fraction: `2 1/3` (parsed directly by FractionAndPercentageSolver)
     * - Simple fraction: `3/4` when both parts are single tokens, else `(x+1)/(x-2)`
     * Returns null when numerator/denominator is blank or denominator evaluates to zero.
     */
    fun formatFractionExpression(
        isMixed: Boolean,
        whole: String,
        numerator: String,
        denominator: String
    ): String? {
        val num = numerator.trim()
        val den = denominator.trim()
        if (num.isEmpty() || den.isEmpty()) return null
        if (isZeroLiteral(den)) return null

        if (isMixed) {
            val w = whole.trim()
            if (w.isEmpty()) return formatSimpleFraction(num, den)
            return "$w $num/$den"
        }
        return formatSimpleFraction(num, den)
    }

    private fun formatSimpleFraction(num: String, den: String): String {
        val safeNum = if (simpleTokenRegex.matches(num)) num else "($num)"
        val safeDen = if (simpleTokenRegex.matches(den)) den else "($den)"
        return "$safeNum/$safeDen"
    }

    fun isZeroLiteral(value: String): Boolean {
        val trimmed = value.trim()
        val asDouble = trimmed.toDoubleOrNull()
        return asDouble != null && asDouble == 0.0
    }

    fun combineFractions(firstExpr: String, operator: String?, secondExpr: String?): String {
        if (operator.isNullOrBlank() || secondExpr.isNullOrBlank()) return firstExpr
        val engineOp = when (operator) {
            "×" -> "*"
            "÷" -> "÷"
            "−" -> "-"
            else -> operator
        }
        return "$firstExpr $engineOp $secondExpr"
    }
}

// =========================================================================
// 1. VISUAL MATRIX BUILDER POPUP (2x2 & 3x3)
// =========================================================================
@Composable
fun VisualMatrixBuilderDialog(
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onInsert: (String) -> Unit,
    onInsertAndSolve: (String) -> Unit
) {
    var matrixSize by remember { mutableIntStateOf(2) }
    var selectedOp by remember { mutableStateOf(MatrixOperation.DETERMINANT) }
    var gridCells by remember {
        mutableStateOf(
            listOf(
                listOf("1", "2", "0"),
                listOf("3", "4", "0"),
                listOf("0", "0", "1")
            )
        )
    }

    val activeSlice = remember(gridCells, matrixSize) {
        gridCells.take(matrixSize).map { it.take(matrixSize) }
    }

    val builtExpression = remember(selectedOp, activeSlice) {
        VisualMathFormatter.formatMatrixExpression(selectedOp, activeSlice, defaultBlankToZero = true)
    }

    fun updateCell(r: Int, c: Int, value: String) {
        val sanitized = value.filter { it.isDigit() || it == '-' || it == '.' || it == '/' }.take(8)
        gridCells = gridCells.mapIndexed { rowIdx, row ->
            if (rowIdx == r) {
                row.mapIndexed { colIdx, old -> if (colIdx == c) sanitized else old }
            } else row
        }
    }

    fun applySample() {
        gridCells = if (matrixSize == 2) {
            listOf(
                listOf("4", "7", "0"),
                listOf("2", "6", "0"),
                listOf("0", "0", "1")
            )
        } else {
            listOf(
                listOf("1", "2", "3"),
                listOf("0", "1", "4"),
                listOf("5", "6", "0")
            )
        }
    }

    fun applyIdentity() {
        gridCells = listOf(
            listOf("1", "0", "0"),
            listOf("0", "1", "0"),
            listOf("0", "0", "1")
        )
    }

    fun clearAllCells() {
        gridCells = List(3) { List(3) { "" } }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth(0.93f)
                .widthIn(max = 460.dp)
                .testTag("visual_matrix_builder_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Icon(
                                imageVector = Icons.Default.GridOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (isHindi) "विज़ुअल आव्यूह बिल्डर" else "Visual Matrix Builder",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isHindi) "बिना ब्रैकेट गलती के मान भरें" else "Fill cells directly — no bracket errors",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("matrix_builder_close")
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = if (isHindi) "बंद करें" else "Close"
                        )
                    }
                }

                // Size Selector (2x2 vs 3x3)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(2, 3).forEach { size ->
                        val selected = matrixSize == size
                        FilterChip(
                            selected = selected,
                            onClick = { matrixSize = size },
                            label = {
                                Text(
                                    text = "${size}×${size}",
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("matrix_size_${size}x${size}")
                        )
                    }
                }

                // Operation Selector (det / inv / trace)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MatrixOperation.entries.forEach { op ->
                        val selected = selectedOp == op
                        FilterChip(
                            selected = selected,
                            onClick = { selectedOp = op },
                            label = {
                                Text(
                                    text = if (isHindi) op.labelHi else op.labelEn,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("matrix_op_${op.fnPrefix}")
                        )
                    }
                }

                // Bracketed Matrix Cell Grid (with real Canvas mathematical square brackets)
                val bracketColor = MaterialTheme.colorScheme.primary
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .drawBehind {
                            val strokeW = 3.dp.toPx()
                            val capLen = 10.dp.toPx()
                            // Left square bracket [
                            drawLine(bracketColor, Offset(0f, 0f), Offset(0f, size.height), strokeW, StrokeCap.Round)
                            drawLine(bracketColor, Offset(0f, 0f), Offset(capLen, 0f), strokeW, StrokeCap.Round)
                            drawLine(bracketColor, Offset(0f, size.height), Offset(capLen, size.height), strokeW, StrokeCap.Round)
                            // Right square bracket ]
                            drawLine(bracketColor, Offset(size.width, 0f), Offset(size.width, size.height), strokeW, StrokeCap.Round)
                            drawLine(bracketColor, Offset(size.width, 0f), Offset(size.width - capLen, 0f), strokeW, StrokeCap.Round)
                            drawLine(bracketColor, Offset(size.width, size.height), Offset(size.width - capLen, size.height), strokeW, StrokeCap.Round)
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        for (r in 0 until matrixSize) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                for (c in 0 until matrixSize) {
                                    val cellVal = gridCells[r][c]
                                    val isInvalid = cellVal.isNotBlank() && !VisualMathFormatter.isValidMatrixCell(cellVal)
                                    MatrixCellInput(
                                        value = cellVal,
                                        placeholder = "0",
                                        isError = isInvalid,
                                        onValueChange = { updateCell(r, c, it) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("matrix_cell_${r}_${c}")
                                    )
                                }
                            }
                        }
                    }
                }

                // Quick Preset Chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssistChip(
                        onClick = { applySample() },
                        label = { Text(if (isHindi) "उदाहरण" else "Sample", fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Default.AutoAwesome, null, Modifier.size(14.dp)) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("matrix_preset_sample")
                    )
                    AssistChip(
                        onClick = { applyIdentity() },
                        label = { Text(if (isHindi) "तत्समक I" else "Identity I", fontSize = 11.sp) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("matrix_preset_identity")
                    )
                    AssistChip(
                        onClick = { clearAllCells() },
                        label = { Text(if (isHindi) "साफ़ करें" else "Clear", fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Backspace, null, Modifier.size(14.dp)) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("matrix_preset_clear")
                    )
                }

                // Live Formatted Preview
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(
                        1.dp,
                        if (builtExpression != null) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                        else MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = if (isHindi) "लाइव समीकरण प्रीव्यू" else "Live Expression Preview",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = builtExpression ?: if (isHindi) "कृपया मान्य संख्या या भिन्न भरें (जैसे -2, 1.5, 1/2)"
                            else "Enter valid numbers or fractions (e.g., -2, 1.5, 1/2)",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (builtExpression != null) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("matrix_preview_text")
                        )
                    }
                }

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { builtExpression?.let { onInsert(it) } },
                        enabled = builtExpression != null,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("matrix_insert_btn")
                    ) {
                        Text(
                            text = if (isHindi) "इनपुट में जोड़ें" else "Insert",
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Button(
                        onClick = { builtExpression?.let { onInsertAndSolve(it) } },
                        enabled = builtExpression != null,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .heightIn(min = 48.dp)
                            .testTag("matrix_solve_btn")
                    ) {
                        Icon(Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isHindi) "तुरंत हल करें" else "Solve Now",
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MatrixCellInput(
    value: String,
    placeholder: String,
    isError: Boolean,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = when {
        isError -> MaterialTheme.colorScheme.error
        value.isNotBlank() -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.5.dp, borderColor, RoundedCornerShape(10.dp))
            .padding(horizontal = 6.dp)
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = TextStyle(
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                fontFamily = FontFamily.Monospace
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// =========================================================================
// 2. VISUAL FRACTION BUILDER POPUP (□ / □ and Mixed □ □ / □)
// =========================================================================
@Composable
fun VisualFractionBuilderDialog(
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onInsert: (String) -> Unit,
    onInsertAndSolve: (String) -> Unit
) {
    var isMixed by remember { mutableStateOf(false) }
    var whole1 by remember { mutableStateOf("") }
    var num1 by remember { mutableStateOf("") }
    var den1 by remember { mutableStateOf("") }

    var includeSecond by remember { mutableStateOf(false) }
    var operator by remember { mutableStateOf("+") }
    var whole2 by remember { mutableStateOf("") }
    var num2 by remember { mutableStateOf("") }
    var den2 by remember { mutableStateOf("") }

    val den1IsZero = remember(den1) { VisualMathFormatter.isZeroLiteral(den1) }
    val den2IsZero = remember(den2, includeSecond) { includeSecond && VisualMathFormatter.isZeroLiteral(den2) }

    val firstExpr = remember(isMixed, whole1, num1, den1) {
        VisualMathFormatter.formatFractionExpression(isMixed, whole1, num1, den1)
    }
    val secondExpr = remember(includeSecond, isMixed, whole2, num2, den2) {
        if (!includeSecond) null
        else VisualMathFormatter.formatFractionExpression(isMixed, whole2, num2, den2)
    }

    val combinedExpr = remember(firstExpr, includeSecond, operator, secondExpr) {
        when {
            firstExpr == null -> null
            includeSecond && secondExpr == null -> null
            includeSecond -> VisualMathFormatter.combineFractions(firstExpr, operator, secondExpr)
            else -> firstExpr
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth(0.93f)
                .widthIn(max = 460.dp)
                .testTag("visual_fraction_builder_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "a/b",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (isHindi) "विज़ुअल भिन्न टेम्पलेट" else "Visual Fraction Builder",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = if (isHindi) "अंश व हर को सीधे बॉक्स में भरें" else "Fill numerator & denominator visually",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("fraction_builder_close")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = if (isHindi) "बंद करें" else "Close")
                    }
                }

                // Mode Switch: Simple (□/□) vs Mixed (□ □/□)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !isMixed,
                        onClick = { isMixed = false },
                        label = {
                            Text(
                                text = if (isHindi) "साधारण (□ / □)" else "Simple (□ / □)",
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("fraction_mode_simple")
                    )
                    FilterChip(
                        selected = isMixed,
                        onClick = { isMixed = true },
                        label = {
                            Text(
                                text = if (isHindi) "मिश्रित (□ □/□)" else "Mixed (□ □/□)",
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("fraction_mode_mixed")
                    )
                }

                // Visual Fraction 1 Box
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        VisualFractionTemplateRow(
                            isMixed = isMixed,
                            isHindi = isHindi,
                            whole = whole1,
                            numerator = num1,
                            denominator = den1,
                            denError = den1IsZero,
                            tagPrefix = "frac1",
                            onWholeChange = { whole1 = it.filter { ch -> ch.isDigit() || ch == '-' }.take(6) },
                            onNumeratorChange = { num1 = it.take(20) },
                            onDenominatorChange = { den1 = it.take(20) }
                        )

                        AnimatedVisibility(visible = includeSecond) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(top = 12.dp)
                            ) {
                                // Operator Selector Row
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(bottom = 12.dp)
                                ) {
                                    listOf("+", "−", "×", "÷").forEach { op ->
                                        val selected = operator == op
                                        FilledTonalButton(
                                            onClick = { operator = op },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.filledTonalButtonColors(
                                                containerColor = if (selected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surface,
                                                contentColor = if (selected) MaterialTheme.colorScheme.onPrimary
                                                else MaterialTheme.colorScheme.onSurface
                                            ),
                                            contentPadding = PaddingValues(0.dp),
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("frac_op_$op")
                                        ) {
                                            Text(op, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                        }
                                    }
                                }

                                VisualFractionTemplateRow(
                                    isMixed = isMixed,
                                    isHindi = isHindi,
                                    whole = whole2,
                                    numerator = num2,
                                    denominator = den2,
                                    denError = den2IsZero,
                                    tagPrefix = "frac2",
                                    onWholeChange = { whole2 = it.filter { ch -> ch.isDigit() || ch == '-' }.take(6) },
                                    onNumeratorChange = { num2 = it.take(20) },
                                    onDenominatorChange = { den2 = it.take(20) }
                                )
                            }
                        }
                    }
                }

                // Toggle 2nd Fraction + Quick Sample
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = includeSecond,
                        onClick = { includeSecond = !includeSecond },
                        leadingIcon = {
                            Icon(
                                imageVector = if (includeSecond) Icons.Default.Remove else Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = if (includeSecond) {
                                    if (isHindi) "दूसरी भिन्न हटाएँ" else "Remove 2nd Fraction"
                                } else {
                                    if (isHindi) "+ दूसरी भिन्न जोड़ें" else "+ Add 2nd Fraction"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("fraction_toggle_second")
                    )

                    AssistChip(
                        onClick = {
                            if (isMixed) {
                                whole1 = "2"; num1 = "1"; den1 = "3"
                                if (includeSecond) {
                                    whole2 = "1"; num2 = "3"; den2 = "4"
                                }
                            } else {
                                num1 = "3"; den1 = "4"
                                if (includeSecond) {
                                    num2 = "5"; den2 = "6"
                                }
                            }
                        },
                        label = { Text(if (isHindi) "उदाहरण" else "Sample", fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Default.AutoAwesome, null, Modifier.size(14.dp)) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("fraction_preset_sample")
                    )
                }

                // Zero denominator warning
                if (den1IsZero || den2IsZero) {
                    Text(
                        text = if (isHindi) "हर (Denominator) शून्य (0) नहीं हो सकता।" else "Denominator cannot be zero (0).",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("fraction_zero_den_error")
                    )
                }

                // Live Preview Card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = if (isHindi) "लाइव प्रीव्यू" else "Live Preview",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        if (combinedExpr != null) {
                            PrettyMathText(
                                expression = combinedExpr,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                textColor = MaterialTheme.colorScheme.onSurface
                            )
                        } else {
                            Text(
                                text = if (isHindi) "अंश और हर भरें (उदा. 3 और 4 या x+1 और x-2)"
                                else "Fill numerator & denominator (e.g., 3 & 4 or x+1 & x-2)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { combinedExpr?.let { onInsert(it) } },
                        enabled = combinedExpr != null,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("fraction_insert_btn")
                    ) {
                        Text(
                            text = if (isHindi) "इनपुट में जोड़ें" else "Insert",
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Button(
                        onClick = { combinedExpr?.let { onInsertAndSolve(it) } },
                        enabled = combinedExpr != null,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .heightIn(min = 48.dp)
                            .testTag("fraction_solve_btn")
                    ) {
                        Icon(Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isHindi) "तुरंत हल करें" else "Solve Now",
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VisualFractionTemplateRow(
    isMixed: Boolean,
    isHindi: Boolean,
    whole: String,
    numerator: String,
    denominator: String,
    denError: Boolean,
    tagPrefix: String,
    onWholeChange: (String) -> Unit,
    onNumeratorChange: (String) -> Unit,
    onDenominatorChange: (String) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (isMixed) {
            MatrixCellInput(
                value = whole,
                placeholder = if (isHindi) "पूर्ण" else "Whole",
                isError = false,
                onValueChange = onWholeChange,
                modifier = Modifier
                    .width(72.dp)
                    .testTag("${tagPrefix}_whole")
            )
            Spacer(Modifier.width(10.dp))
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.widthIn(min = 150.dp, max = 210.dp)
        ) {
            MatrixCellInput(
                value = numerator,
                placeholder = if (isHindi) "अंश (Numerator)" else "Numerator",
                isError = false,
                onValueChange = onNumeratorChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${tagPrefix}_num")
            )

            // Crisp horizontal vinculum fraction bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 7.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )

            MatrixCellInput(
                value = denominator,
                placeholder = if (isHindi) "हर (Denominator)" else "Denominator",
                isError = denError,
                onValueChange = onDenominatorChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${tagPrefix}_den")
            )
        }
    }
}
