package com.sigmamath.solver

import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.lens.ContextAnalyzer
import com.sigmamath.solver.lens.EquationNormalizer
import com.sigmamath.solver.lens.InputIntelligenceManager
import com.sigmamath.solver.lens.formatFloatingSymbolInsert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingSolvingEngineTest {

    @Test
    fun equationNormalizer_preservesMatrixSyntaxAndNormalizesUnicodeMath() {
        val matrixInput = "det([1, 2; 3, 4])"
        val normalizedMatrix = EquationNormalizer.normalize(matrixInput)
        assertEquals("det([1, 2; 3, 4])", normalizedMatrix)

        val matrixSol = SmartMathEngine.solve(normalizedMatrix, "en")
        assertFalse(SmartMathEngine.isOfflineLimited(matrixSol))
        assertTrue(matrixSol.finalAnswer.contains("-2"))

        // Hindi digits + Unicode operators + Example prefix
        val hindiEq = EquationNormalizer.normalize("Ex: २x + ५ = १५")
        assertEquals("2x + 5 = 15", hindiEq)
        val linearSol = SmartMathEngine.solve(hindiEq, "hi")
        assertFalse(SmartMathEngine.isOfflineLimited(linearSol))
        assertTrue(linearSol.finalAnswer.contains("5"))

        // LaTeX fraction regex order & readable Unicode formatting
        val latex = EquationNormalizer.toCleanLatex("1/2 + 3*4")
        assertTrue(latex.contains("\\frac{1}{2}"))
        assertTrue(latex.contains("\\times"))

        val readable = EquationNormalizer.toReadableMath("2*x^2 + sqrt(16)")
        assertTrue(readable.contains("×"))
        assertTrue(readable.contains("²"))
        assertTrue(readable.contains("√("))
        assertFalse(readable.contains("\\"))
    }

    @Test
    fun mathFilters_rejectPlainUiProseAndAcceptRealMath() {
        val filter = InputIntelligenceManager.SensitiveClipboardFilter
        // Plain UI sentences with hyphens, slashes, or substring words ('tan' in 'Instant', 'sin' in 'Single', 'log' in 'Login', 'solve' in 'Solver') must NOT be misclassified as math
        assertFalse(filter.isSafeMathExpression("Smart Lens automatically hides on banking apps"))
        assertFalse(filter.isSafeMathExpression("Offline-First Math Solver"))
        assertFalse(filter.isSafeMathExpression("Instant Screen Snip"))
        assertFalse(filter.isSafeMathExpression("Single tap to open login dialog"))
        assertFalse(filter.isSafeMathExpression("PDFs/web pages"))
        assertFalse(filter.isSafeMathExpression("Step-by-Step Breakdown"))

        // Real math expressions MUST pass
        assertTrue(filter.isSafeMathExpression("2x + 5 = 15"))
        assertTrue(filter.isSafeMathExpression("x^2 - 5x + 6 = 0"))
        assertTrue(filter.isSafeMathExpression("det([1,2;3,4])"))
        assertTrue(filter.isSafeMathExpression("12 × 8 + 4"))

        // ContextAnalyzer must not misclassify SigmaMath UI headings containing "Solver"
        val uiCtx = ContextAnalyzer.analyze("Offline-First Math Solver")
        assertFalse(uiCtx.isMath)

        val mathCtx = ContextAnalyzer.analyze("२x + ५ = १५")
        assertTrue(mathCtx.isMath)

        // Fallback solution must always be detected by isOfflineLimited
        val unsolvable = SmartMathEngine.solve("Smart Lens automatically hides", "hi")
        assertTrue(SmartMathEngine.isOfflineLimited(unsolvable))
    }

    @Test
    fun floatingSymbolInsert_producesComputableSyntax() {
        assertEquals("sqrt(", formatFloatingSymbolInsert("√"))
        assertEquals("^2", formatFloatingSymbolInsert("²"))
        assertEquals("sin(", formatFloatingSymbolInsert("sin"))
        assertEquals("d/dx(", formatFloatingSymbolInsert("d/dx"))
        assertEquals("int(", formatFloatingSymbolInsert("∫"))
        assertEquals("*", formatFloatingSymbolInsert("×"))
        assertEquals("/", formatFloatingSymbolInsert("÷"))
    }
}
