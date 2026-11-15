package com.sigmamath.solver.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.sigmamath.solver.core.util.AppHaptics

private val KeypadBtnHeight = 40.dp
private val KeypadSpacing = 4.dp

/**
 * Dynamic Scientific Smart Keypad:
 * - 5 Tabs: Basic, Algebra, Calculus, Trigonometry, Greek/Constants.
 * - Long-press sub-symbol popup support (e.g., hold 'x' -> [x², x³, xⁿ, √x]).
 * - Precision haptics (Tick on tap, Click on long-press popup selection).
 */
@Composable
fun ScientificSmartKeypad(
    modifier: Modifier = Modifier,
    onKeyPress: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSolve: () -> Unit,
    isHindi: Boolean = true
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }

    val tabTitles = if (isHindi) {
        listOf("अंक", "बीजगणित", "कलन", "त्रिकोणमिति", "स्थिरांक")
    } else {
        listOf("123", "Algebra", "Calculus", "Trig", "Greek")
    }

    // Sub-symbol popup state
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
        // 1. 5-Tab Navigation Row
        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.primary,
            edgePadding = 4.dp,
            divider = {},
            modifier = Modifier.padding(bottom = 4.dp)
        ) {
            tabTitles.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = {
                        AppHaptics.tick(context)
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
                        .height(34.dp)
                        .testTag("keypad_tab_$index")
                )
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
                                AppHaptics.click(context)
                                onKeyPress(sub)
                                activeSubSymbols = null
                                activeSubSymbolKey = null
                            },
                            shape = RoundedCornerShape(6.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text(sub, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = {
                            activeSubSymbols = null
                            activeSubSymbolKey = null
                        },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        // 2. Tab Content Grid
        when (selectedTab) {
            0 -> TabBasic(onKeyPress, onBackspace, onClear, onSolve, onShowSub = { key, subs ->
                activeSubSymbolKey = key
                activeSubSymbols = subs
            })
            1 -> TabAlgebra(onKeyPress, onBackspace, onClear, onShowSub = { key, subs ->
                activeSubSymbolKey = key
                activeSubSymbols = subs
            })
            2 -> TabCalculus(onKeyPress, onBackspace, onClear, onShowSub = { key, subs ->
                activeSubSymbolKey = key
                activeSubSymbols = subs
            })
            3 -> TabTrigonometry(onKeyPress, onBackspace, onClear, onShowSub = { key, subs ->
                activeSubSymbolKey = key
                activeSubSymbols = subs
            })
            4 -> TabGreekAndConstants(onKeyPress, onBackspace, onClear, onShowSub = { key, subs ->
                activeSubSymbolKey = key
                activeSubSymbols = subs
            })
        }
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
                subSymbols = listOf("/", "%", "mod"),
                onClick = { onKeyPress("/") },
                onLongClick = { onShowSub("÷", listOf("/", "%", "mod")) }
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
                subSymbols = listOf("*", "·", "×"),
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
                subSymbols = listOf("-", "±"),
                onClick = { onKeyPress("-") },
                onLongClick = { onShowSub("-", listOf("-", "±")) }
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
                subSymbols = listOf("=", "≠", "≈", "<", ">", "≤", "≥"),
                onClick = { onKeyPress(" = ") },
                onLongClick = { onShowSub("=", listOf("=", "≠", "≈", "≤", "≥")) }
            )
            SmartKey(
                "+",
                Modifier.weight(1f),
                isOperator = true,
                subSymbols = listOf("+", "±"),
                onClick = { onKeyPress("+") },
                onLongClick = { onShowSub("+", listOf("+", "±")) }
            )
            // Hero Solve Button
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(KeypadBtnHeight)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp)),
                color = MaterialTheme.colorScheme.primary,
                onClick = onSolve
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("हल", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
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
            SmartKey("x", Modifier.weight(1f), subSymbols = listOf("x²", "x³", "xⁿ", "√x"), onClick = { onKeyPress("x") }, onLongClick = { onShowSub("x", listOf("x²", "x³", "xⁿ", "√x")) })
            SmartKey("y", Modifier.weight(1f), subSymbols = listOf("y²", "y³", "yⁿ"), onClick = { onKeyPress("y") }, onLongClick = { onShowSub("y", listOf("y²", "y³", "yⁿ")) })
            SmartKey("z", Modifier.weight(1f), onClick = { onKeyPress("z") })
            SmartKey("C", Modifier.weight(1f), isDestructive = true, onClick = onClear)
            SmartKey("⌫", Modifier.weight(1f), isAction = true, onClick = onBackspace)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("a", Modifier.weight(1f), onClick = { onKeyPress("a") })
            SmartKey("b", Modifier.weight(1f), onClick = { onKeyPress("b") })
            SmartKey("c", Modifier.weight(1f), onClick = { onKeyPress("c") })
            SmartKey("x²", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("^2") })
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
            SmartKey("x = 0", Modifier.weight(1.5f), onClick = { onKeyPress(" = 0") })
            SmartKey("f(x)", Modifier.weight(1.5f), onClick = { onKeyPress("f(x)") })
            SmartKey("2x + 5 = 15", Modifier.weight(2f), onClick = { onKeyPress("2x + 5 = 15") })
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
            SmartKey("d/dx", Modifier.weight(1f), isFunction = true, subSymbols = listOf("d/dx", "d²/dx²", "∂/∂x"), onClick = { onKeyPress("d/dx (") }, onLongClick = { onShowSub("d/dx", listOf("d/dx (", "d²/dx² (", "∂/∂x (")) })
            SmartKey("∫ dx", Modifier.weight(1f), isFunction = true, subSymbols = listOf("integrate ", "∫_a^b"), onClick = { onKeyPress("integrate ") }, onLongClick = { onShowSub("∫", listOf("integrate ", "∫_a^b")) })
            SmartKey("lim", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("lim x->0 (") })
            SmartKey("C", Modifier.weight(1f), isDestructive = true, onClick = onClear)
            SmartKey("⌫", Modifier.weight(1f), isAction = true, onClick = onBackspace)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("Σ", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("sum(") })
            SmartKey("Π", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("product(") })
            SmartKey("dx", Modifier.weight(1f), onClick = { onKeyPress("dx") })
            SmartKey("dy", Modifier.weight(1f), onClick = { onKeyPress("dy") })
            SmartKey("∞", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("infinity") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("d/dx(x²)", Modifier.weight(1.5f), onClick = { onKeyPress("d/dx(x^2)") })
            SmartKey("∫(2x)dx", Modifier.weight(1.5f), onClick = { onKeyPress("integrate 2x dx") })
            SmartKey("lim(sin x)/x", Modifier.weight(2f), onClick = { onKeyPress("lim x->0 (sin(x)/x)") })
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
            SmartKey("θ", Modifier.weight(1f), onClick = { onKeyPress("theta") })
            SmartKey("π", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("pi") })
            SmartKey("deg", Modifier.weight(1f), onClick = { onKeyPress("°") })
            SmartKey("rad", Modifier.weight(1f), onClick = { onKeyPress("rad") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("sin²x + cos²x", Modifier.weight(1f), onClick = { onKeyPress("sin(x)^2 + cos(x)^2 = 1") })
        }
    }
}

// ==========================================
// 5. GREEK & CONSTANTS PAD
// ==========================================
@Composable
private fun TabGreekAndConstants(
    onKeyPress: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onShowSub: (String, List<String>) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(KeypadSpacing)) {
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("π", Modifier.weight(1f), isFunction = true, subSymbols = listOf("pi", "2*pi", "pi/2"), onClick = { onKeyPress("pi") }, onLongClick = { onShowSub("π", listOf("pi", "2*pi", "pi/2")) })
            SmartKey("e", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("e") })
            SmartKey("θ", Modifier.weight(1f), onClick = { onKeyPress("theta") })
            SmartKey("C", Modifier.weight(1f), isDestructive = true, onClick = onClear)
            SmartKey("⌫", Modifier.weight(1f), isAction = true, onClick = onBackspace)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("α", Modifier.weight(1f), onClick = { onKeyPress("alpha") })
            SmartKey("β", Modifier.weight(1f), onClick = { onKeyPress("beta") })
            SmartKey("γ", Modifier.weight(1f), onClick = { onKeyPress("gamma") })
            SmartKey("Δ", Modifier.weight(1f), onClick = { onKeyPress("Delta") })
            SmartKey("λ", Modifier.weight(1f), onClick = { onKeyPress("lambda") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KeypadSpacing), modifier = Modifier.fillMaxWidth()) {
            SmartKey("∞", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("infinity") })
            SmartKey("√2", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("sqrt(2)") })
            SmartKey("√3", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("sqrt(3)") })
            SmartKey("i", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("i") })
            SmartKey("φ", Modifier.weight(1f), isFunction = true, onClick = { onKeyPress("phi") })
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
    val context = LocalContext.current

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
                onClick = {
                    AppHaptics.tick(context)
                    onClick()
                },
                onLongClick = {
                    if (onLongClick != null) {
                        AppHaptics.click(context)
                        onLongClick()
                    }
                }
            )
            .testTag("key_$text")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = text,
                fontSize = if (text.length > 5) 10.sp else if (text.length > 2) 12.sp else 15.sp,
                fontWeight = if (isOperator || isAction || isDestructive) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                textAlign = TextAlign.Center
            )
            // Tiny sub-symbol dot indicator if available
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
