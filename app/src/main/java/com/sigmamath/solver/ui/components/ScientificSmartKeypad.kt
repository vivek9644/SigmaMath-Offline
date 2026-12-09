package com.sigmamath.solver.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val KeypadBtnHeight = 44.dp
private val KeypadSpacing = 4.dp

/**
 * Dynamic Scientific Smart Keypad:
 * - 5 Tabs: Basic, Algebra, Calculus, Trigonometry, Constants.
 * - Every button & long-press sub-symbol inserts syntax 100% supported by SmartMathEngine.
 */
@Composable
fun ScientificSmartKeypad(
    modifier: Modifier = Modifier,
    onKeyPress: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSolve: () -> Unit,
    isHindi: Boolean = true,
    angleUnit: String = "DEG",
    onToggleAngleUnit: (() -> Unit)? = null,
    onReplaceAndSolve: ((String) -> Unit)? = null
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showMatrixBuilder by remember { mutableStateOf(false) }
    var showFractionBuilder by remember { mutableStateOf(false) }

    val tabTitles = if (isHindi) {
        listOf("अंक", "बीजगणित", "कलन", "त्रिकोणमिति", "स्थिरांक")
    } else {
        listOf("123", "Algebra", "Calculus", "Trig", "Constants")
    }

    var activeSubSymbols by remember { mutableStateOf<List<String>?>(null) }
    var activeSubSymbolKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedTab) {
        activeSubSymbols = null
        activeSubSymbolKey = null
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
            )
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .padding(bottom = 6.dp)
    ) {
        // 1. 5-Tab Navigation Row + Live DEG / RAD Angle Unit Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.primary,
                edgePadding = 4.dp,
                divider = {},
                modifier = Modifier.weight(1f)
            ) {
                tabTitles.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = {
                            selectedTab = index
                            activeSubSymbols = null
                            activeSubSymbolKey = null
                        },
                        text = {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        },
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("keypad_tab_$index")
                    )
                }
            }

            if (onToggleAngleUnit != null) {
                val isRad = angleUnit.equals("RAD", ignoreCase = true)
                Surface(
                    onClick = onToggleAngleUnit,
                    shape = RoundedCornerShape(10.dp),
                    color = if (isRad) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f)
                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    border = BorderStroke(
                        1.dp,
                        if (isRad) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.65f)
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .height(32.dp)
                        .testTag("keypad_angle_unit_toggle")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    ) {
                        Text(
                            text = if (isRad) "RAD" else "DEG",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isRad) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // 1.5 Visual Builders Strip (1-tap Fraction □/□ & Matrix 2×2 / 3×3 popups)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                onClick = { showFractionBuilder = true },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .testTag("keypad_open_fraction_builder")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    Text(
                        text = "□/□",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isHindi) "भिन्न टेम्पलेट" else "Fraction Builder",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                onClick = { showMatrixBuilder = true },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .testTag("keypad_open_matrix_builder")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.GridOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (isHindi) "आव्यूह 2×2 / 3×3" else "Matrix 2×2 / 3×3",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Sub-symbol mini popup bar if active
        if (activeSubSymbols != null) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${activeSubSymbolKey ?: ""}:",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    activeSubSymbols?.forEach { sub ->
                        FilledTonalButton(
                            onClick = {
                                onKeyPress(sub)
                                activeSubSymbols = null
                                activeSubSymbolKey = null
                            },
                            shape = RoundedCornerShape(6.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text(sub.trim(), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = {
                            activeSubSymbols = null
                            activeSubSymbolKey = null
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = if (isHindi) "बंद करें" else "Close",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 2. Tab Content Grid
        when (selectedTab) {
            0 -> TabBasic(onKeyPress, onBackspace, onClear, onSolve, isHindi) { key, subs ->
                activeSubSymbolKey = key
                activeSubSymbols = subs
            }
            1 -> TabAlgebra(onKeyPress, onBackspace, onClear) { key, subs ->
                activeSubSymbolKey = key
                activeSubSymbols = subs
            }
            2 -> TabCalculus(onKeyPress, onBackspace, onClear) { key, subs ->
                activeSubSymbolKey = key
                activeSubSymbols = subs
            }
            3 -> TabTrigonometry(onKeyPress, onBackspace, onClear) { key, subs ->
                activeSubSymbolKey = key
                activeSubSymbols = subs
            }
            4 -> TabGreekAndConstants(
                onKeyPress = onKeyPress,
                onBackspace = onBackspace,
                onClear = onClear,
                onOpenMatrixBuilder = { showMatrixBuilder = true }
            ) { key, subs ->
                activeSubSymbolKey = key
                activeSubSymbols = subs
            }
        }
    }

    if (showMatrixBuilder) {
        VisualMatrixBuilderDialog(
            isHindi = isHindi,
            onDismiss = { showMatrixBuilder = false },
            onInsert = { expr ->
                showMatrixBuilder = false
                onKeyPress(expr)
            },
            onInsertAndSolve = { expr ->
                showMatrixBuilder = false
                if (onReplaceAndSolve != null) {
                    onReplaceAndSolve(expr)
                } else {
                    onClear()
                    onKeyPress(expr)
                    onSolve()
                }
            }
        )
    }

    if (showFractionBuilder) {
        VisualFractionBuilderDialog(
            isHindi = isHindi,
            onDismiss = { showFractionBuilder = false },
            onInsert = { expr ->
                showFractionBuilder = false
                onKeyPress(expr)
            },
            onInsertAndSolve = { expr ->
                showFractionBuilder = false
                if (onReplaceAndSolve != null) {
                    onReplaceAndSolve(expr)
                } else {
                    onClear()
                    onKeyPress(expr)
                    onSolve()
                }
            }
        )
    }
}

// ==========================================
// 1. BASIC NUMERIC PAD
// ==========================================
@Composable
private fun TabBasic(
    onKeyPress: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSolve: () -> Unit,
    isHindi: Boolean,
    onShowSub: (String, List<String>) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(KeypadSpacing)) {
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("7", Modifier.weight(1f), onClick = { onKeyPress("7") })
            SmartKey("8", Modifier.weight(1f), onClick = { onKeyPress("8") })
            SmartKey("9", Modifier.weight(1f), onClick = { onKeyPress("9") })
            SmartKey(
                "÷",
                Modifier.weight(1f),
                isOperator = true,
                subSymbols = listOf("/", "%", " mod "),
                onClick = { onKeyPress("/") },
                onLongClick = { onShowSub("÷", listOf("/", "%", " mod ")) }
            )
            SmartKey("C", Modifier.weight(1f), isDestructive = true, onClick = onClear)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("4", Modifier.weight(1f), onClick = { onKeyPress("4") })
            SmartKey("5", Modifier.weight(1f), onClick = { onKeyPress("5") })
            SmartKey("6", Modifier.weight(1f), onClick = { onKeyPress("6") })
            SmartKey(
                "×",
                Modifier.weight(1f),
                isOperator = true,
                subSymbols = listOf("*", "·"),
                onClick = { onKeyPress("*") },
                onLongClick = { onShowSub("×", listOf("*", "·")) }
            )
            SmartKey("⌫", Modifier.weight(1f), isAction = true, onClick = onBackspace)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("1", Modifier.weight(1f), onClick = { onKeyPress("1") })
            SmartKey("2", Modifier.weight(1f), onClick = { onKeyPress("2") })
            SmartKey("3", Modifier.weight(1f), onClick = { onKeyPress("3") })
            SmartKey(
                "-",
                Modifier.weight(1f),
                isOperator = true,
                subSymbols = listOf("-", "^-1", "abs("),
                onClick = { onKeyPress("-") },
                onLongClick = { onShowSub("-", listOf("-", "^-1", "abs(")) }
            )
            SmartKey(
                "( )",
                Modifier.weight(1f),
                isFunction = true,
                subSymbols = listOf("(", ")", "[", "]"),
                onClick = { onKeyPress("(") },
                onLongClick = { onShowSub("( )", listOf("(", ")", "[", "]")) }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("0", Modifier.weight(1f), onClick = { onKeyPress("0") })
            SmartKey(".", Modifier.weight(1f), onClick = { onKeyPress(".") })
            SmartKey(
                "=",
                Modifier.weight(1f),
                isOperator = true,
                subSymbols = listOf(" = ", " < ", " > ", " ≤ ", " ≥ ", " ≠ "),
                onClick = { onKeyPress(" = ") },
                onLongClick = { onShowSub("=", listOf(" = ", " < ", " > ", " ≤ ", " ≥ ", " ≠ ")) }
            )
            SmartKey(
                "+",
                Modifier.weight(1f),
                isOperator = true,
                subSymbols = listOf("+", "^2", "sqrt("),
                onClick = { onKeyPress("+") },
                onLongClick = { onShowSub("+", listOf("+", "^2", "sqrt(")) }
            )
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(KeypadBtnHeight)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
                    .testTag("key_solve_action"),
                color = MaterialTheme.colorScheme.primary,
                onClick = onSolve
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = if (isHindi) "हल" else "Solve",
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

// ==========================================
// 2. ALGEBRA PAD
// ==========================================
@Composable
private fun TabAlgebra(
    onKeyPress: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onShowSub: (String, List<String>) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(KeypadSpacing)) {
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("x", Modifier.weight(1f), subSymbols = listOf("x^2", "x^3", "x^", "sqrt(x)"), onClick = { onKeyPress("x") }, onLongClick = { onShowSub("x", listOf("x^2", "x^3", "x^", "sqrt(x)")) })
            SmartKey("y", Modifier.weight(1f), subSymbols = listOf("y^2", "y^3", "y^"), onClick = { onKeyPress("y") }, onLongClick = { onShowSub("y", listOf("y^2", "y^3", "y^")) })
            SmartKey("z", Modifier.weight(1f), subSymbols = listOf("z^2", "z^3"), onClick = { onKeyPress("z") }, onLongClick = { onShowSub("z", listOf("z^2", "z^3")) })
            SmartKey("C", Modifier.weight(1f), isDestructive = true, onClick = onClear)
            SmartKey("⌫", Modifier.weight(1f), isAction = true, onClick = onBackspace)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("(", Modifier.weight(1f), onClick = { onKeyPress("(") })
            SmartKey(")", Modifier.weight(1f), onClick = { onKeyPress(")") })
            SmartKey("!", Modifier.weight(1f), isOperator = true, onClick = { onKeyPress("!") })
            SmartKey("x²", Modifier.weight(1f), isFunction = true, subSymbols = listOf("^2", "^3", "^4"), onClick = { onKeyPress("^2") }, onLongClick = { onShowSub("^n", listOf("^2", "^3", "^4")) })
            SmartKey("xⁿ", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("^") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("√", Modifier.weight(1f), isFunction = true, subSymbols = listOf("sqrt(", "cbrt("), onClick = { onKeyPress("sqrt(") }, onLongClick = { onShowSub("√", listOf("sqrt(", "cbrt(")) })
            SmartKey("|x|", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("abs(") })
            SmartKey("log", Modifier.weight(1f), isFunction = true, subSymbols = listOf("log(", "log10(", "log2("), onClick = { onKeyPress("log(") }, onLongClick = { onShowSub("log", listOf("log(", "log10(", "log2(")) })
            SmartKey("ln", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("ln(") })
            SmartKey("eˣ", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("exp(") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("= 0", Modifier.weight(1f), onClick = { onKeyPress(" = 0") })
            SmartKey("f(x)=", Modifier.weight(1.2f), isFunction = true, onClick = { onKeyPress("f(x) = ") })
            SmartKey("(x+2)³", Modifier.weight(1.3f), onClick = { onKeyPress("(x + 2)^3") })
            SmartKey("2x+5=15", Modifier.weight(1.5f), onClick = { onKeyPress("2x + 5 = 15") })
        }
    }
}

// ==========================================
// 3. CALCULUS PAD
// ==========================================
@Composable
private fun TabCalculus(
    onKeyPress: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onShowSub: (String, List<String>) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(KeypadSpacing)) {
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("d/dx", Modifier.weight(1f), isFunction = true, subSymbols = listOf("d/dx(", "d²/dx²(", "∂/∂x("), onClick = { onKeyPress("d/dx(") }, onLongClick = { onShowSub("d/dx", listOf("d/dx(", "d²/dx²(", "∂/∂x(")) })
            SmartKey("∫ dx", Modifier.weight(1f), isFunction = true, subSymbols = listOf("integrate ", "∫_0^2 (x^2) dx"), onClick = { onKeyPress("integrate ") }, onLongClick = { onShowSub("∫", listOf("integrate ", "∫_0^2 (x^2) dx")) })
            SmartKey("lim", Modifier.weight(1f), isFunction = true, subSymbols = listOf("lim x->0 (", "lim x->infinity ("), onClick = { onKeyPress("lim x->0 (") }, onLongClick = { onShowSub("lim", listOf("lim x->0 (", "lim x->infinity (")) })
            SmartKey("C", Modifier.weight(1f), isDestructive = true, onClick = onClear)
            SmartKey("⌫", Modifier.weight(1f), isAction = true, onClick = onBackspace)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("Σ", Modifier.weight(1f), isFunction = true, subSymbols = listOf("sum(", "sum(k, k, 1, 5)"), onClick = { onKeyPress("sum(k, k, 1, 5)") }, onLongClick = { onShowSub("Σ", listOf("sum(", "sum(k, k, 1, 5)")) })
            SmartKey("Π", Modifier.weight(1f), isFunction = true, subSymbols = listOf("product(", "product(k, k, 1, 5)"), onClick = { onKeyPress("product(k, k, 1, 5)") }, onLongClick = { onShowSub("Π", listOf("product(", "product(k, k, 1, 5)")) })
            SmartKey("dx", Modifier.weight(1f), onClick = { onKeyPress(" dx") })
            SmartKey(")", Modifier.weight(1f), onClick = { onKeyPress(")") })
            SmartKey("∞", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("infinity") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("d/dx(x·sinx)", Modifier.weight(1.7f), onClick = { onKeyPress("d/dx(x * sin(x))") })
            SmartKey("∫₀² x²dx", Modifier.weight(1.4f), onClick = { onKeyPress("∫_0^2 (x^2) dx") })
            SmartKey("lim sinx/x", Modifier.weight(1.6f), onClick = { onKeyPress("lim x->0 (sin(x)/x)") })
        }
    }
}

// ==========================================
// 4. TRIGONOMETRY PAD
// ==========================================
@Composable
private fun TabTrigonometry(
    onKeyPress: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onShowSub: (String, List<String>) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(KeypadSpacing)) {
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("sin", Modifier.weight(1f), isFunction = true, subSymbols = listOf("sin(", "asin(", "sinh("), onClick = { onKeyPress("sin(") }, onLongClick = { onShowSub("sin", listOf("sin(", "asin(", "sinh(")) })
            SmartKey("cos", Modifier.weight(1f), isFunction = true, subSymbols = listOf("cos(", "acos(", "cosh("), onClick = { onKeyPress("cos(") }, onLongClick = { onShowSub("cos", listOf("cos(", "acos(", "cosh(")) })
            SmartKey("tan", Modifier.weight(1f), isFunction = true, subSymbols = listOf("tan(", "atan(", "tanh("), onClick = { onKeyPress("tan(") }, onLongClick = { onShowSub("tan", listOf("tan(", "atan(", "tanh(")) })
            SmartKey("C", Modifier.weight(1f), isDestructive = true, onClick = onClear)
            SmartKey("⌫", Modifier.weight(1f), isAction = true, onClick = onBackspace)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("csc", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("csc(") })
            SmartKey("sec", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("sec(") })
            SmartKey("cot", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("cot(") })
            SmartKey("sin⁻¹", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("asin(") })
            SmartKey("cos⁻¹", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("acos(") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("tan⁻¹", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("atan(") })
            SmartKey(")", Modifier.weight(1f), onClick = { onKeyPress(")") })
            SmartKey("π", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("pi") })
            SmartKey("deg", Modifier.weight(1f), onClick = { onKeyPress("°") })
            SmartKey("rad", Modifier.weight(1f), onClick = { onKeyPress(" rad") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("sin²45+cos²45", Modifier.weight(1f), onClick = { onKeyPress("sin(45)^2 + cos(45)^2") })
            SmartKey("sin²x+cos²x=1", Modifier.weight(1f), onClick = { onKeyPress("sin(x)^2 + cos(x)^2 = 1") })
        }
    }
}

// ==========================================
// 5. CONSTANTS & ADVANCED OPS PAD
// ==========================================
@Composable
private fun TabGreekAndConstants(
    onKeyPress: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onOpenMatrixBuilder: () -> Unit,
    onShowSub: (String, List<String>) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(KeypadSpacing)) {
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("π", Modifier.weight(1f), isFunction = true, subSymbols = listOf("pi", "2*pi", "pi/2", "pi/3"), onClick = { onKeyPress("pi") }, onLongClick = { onShowSub("π", listOf("pi", "2*pi", "pi/2", "pi/3")) })
            SmartKey("e", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("e") })
            SmartKey("φ", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("phi") })
            SmartKey("C", Modifier.weight(1f), isDestructive = true, onClick = onClear)
            SmartKey("⌫", Modifier.weight(1f), isAction = true, onClick = onBackspace)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("log₂", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("log2(") })
            SmartKey("log₁₀", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("log10(") })
            SmartKey("∛x", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("cbrt(") })
            SmartKey("mod", Modifier.weight(1f), isOperator = true, onClick = { onKeyPress(" mod ") })
            SmartKey("θ", Modifier.weight(1f), onClick = { onKeyPress("theta") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("∞", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("infinity") })
            SmartKey("√2", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("sqrt(2)") })
            SmartKey("√3", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("sqrt(3)") })
            SmartKey("det()", Modifier.weight(1f), isFunction = true, onClick = onOpenMatrixBuilder)
            SmartKey("nCr", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("nCr(5, 2)") })
        }
    }
}

// ==========================================
// INDIVIDUAL SMART KEY COMPONENT
// ==========================================
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SmartKey(
    text: String,
    modifier: Modifier = Modifier,
    isOperator: Boolean = false,
    isFunction: Boolean = false,
    isAction: Boolean = false,
    isDestructive: Boolean = false,
    subSymbols: List<String>? = null,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val bgColor = when {
        isDestructive -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f)
        isAction -> MaterialTheme.colorScheme.secondaryContainer
        isOperator -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
        isFunction -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    }

    val contentColor = when {
        isDestructive -> MaterialTheme.colorScheme.onErrorContainer
        isAction -> MaterialTheme.colorScheme.onSecondaryContainer
        isOperator -> MaterialTheme.colorScheme.onPrimaryContainer
        isFunction -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
        modifier = modifier
            .height(KeypadBtnHeight)
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = { onLongClick?.invoke() }
            )
            .testTag("key_$text")
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 2.dp)) {
            Text(
                text = text,
                fontSize = if (text.length > 7) 10.sp else if (text.length > 4) 11.sp else if (text.length > 2) 12.sp else 15.sp,
                fontWeight = if (isOperator || isAction || isDestructive) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subSymbols != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(3.dp)
                        .size(4.dp)
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                )
            }
        }
    }
}
