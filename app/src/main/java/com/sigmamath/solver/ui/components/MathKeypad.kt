package com.sigmamath.solver.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * MathKeypad: Delegates to modern [ScientificSmartKeypad] with 5-tab dynamic gesture layout,
 * long-press sub-symbol popups, and precision haptics.
 */
@Composable
fun MathKeypad(
    modifier: Modifier = Modifier,
    onKeyPress: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSolve: () -> Unit,
    isHindi: Boolean = true
) {
    ScientificSmartKeypad(
        modifier = modifier,
        onKeyPress = onKeyPress,
        onBackspace = onBackspace,
        onClear = onClear,
        onSolve = onSolve,
        isHindi = isHindi
    )
}
