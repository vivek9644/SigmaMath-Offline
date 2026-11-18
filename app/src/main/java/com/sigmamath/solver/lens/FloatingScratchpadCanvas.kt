package com.sigmamath.solver.lens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.sigmamath.solver.ui.components.MathScratchpadBoard

/**
 * Floating Digital Scratchpad (Rough Canvas):
 * Delegates to the shared ML Kit Digital Ink [MathScratchpadBoard] so handwriting strokes,
 * fraction bars, and superscripts work accurately across both the Floating Mini-OS and main app.
 */
@Composable
fun FloatingScratchpadCanvas(
    onSolveEquation: (String) -> Unit,
    isHindi: Boolean = false,
    modifier: Modifier = Modifier
) {
    MathScratchpadBoard(
        onSolveEquation = onSolveEquation,
        isHindi = isHindi,
        darkSurfaceStyle = true,
        modifier = modifier
    )
}
