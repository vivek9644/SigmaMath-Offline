package com.sigmamath.solver

import com.sigmamath.solver.data.engine.SmartMathEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HybridEngineTest {

    @Test
    fun testZeroLatencyLinearSolving() {
        val start = System.currentTimeMillis()
        val solution = SmartMathEngine.solve("2x + 5 = 15", "en")
        val elapsed = System.currentTimeMillis() - start

        assertNotNull("Linear equation should be solved locally", solution)
        assertTrue("Solving must be zero-latency (<250ms)", elapsed < 250)
        assertTrue(solution.finalAnswer.contains("5"))
    }

    @Test
    fun testZeroLatencyQuadratic() {
        val solution = SmartMathEngine.solve("x^2 - 5x + 6 = 0", "en")
        assertNotNull(solution)
        assertTrue(solution.finalAnswer.contains("3") && solution.finalAnswer.contains("2"))
    }

    @Test
    fun testZeroLatencyCompositeTrigSolving() {
        val start = System.currentTimeMillis()
        val solution = SmartMathEngine.solve("sin(30) + cos(60)", "en")
        val elapsed = System.currentTimeMillis() - start

        assertNotNull("Compound trig expression should be solved locally", solution)
        assertTrue("Evaluation must take <250ms", elapsed < 250)
        assertTrue(solution.finalAnswer.contains("1"))
    }

    @Test
    fun testZeroLatencyMatrixDeterminant() {
        val solution = SmartMathEngine.solve("det([3, 2; 1, 4])", "en")
        assertNotNull("Matrix determinant should be solved locally", solution)
        assertTrue(solution.finalAnswer.contains("10"))
    }

    @Test
    fun testZeroLatencyCalculusDerivative() {
        val solution = SmartMathEngine.solve("d/dx(x^3 + 2x - 5)", "en")
        assertNotNull("Elementary derivative should be solved locally", solution)
        assertTrue(solution.finalAnswer.contains("3x^2") || solution.finalAnswer.contains("3x²"))
    }

    @Test
    fun testTranscendentalCalculusOffline() {
        val dSin = SmartMathEngine.solve("d/dx(sin(x))", "en")
        assertTrue(dSin.finalAnswer.contains("cos(x)"))

        val dCombo = SmartMathEngine.solve("d/dx(3cos(x) + 2e^x)", "en")
        assertTrue(dCombo.finalAnswer.contains("-3sin(x)") && dCombo.finalAnswer.contains("2e^x"))

        val iCos = SmartMathEngine.solve("∫(cos(x))dx", "en")
        assertTrue(iCos.finalAnswer.contains("sin(x)") && iCos.finalAnswer.contains("+ C"))

        val iInv = SmartMathEngine.solve("∫(1/x)dx", "en")
        assertTrue(iInv.finalAnswer.contains("ln|x|") && iInv.finalAnswer.contains("+ C"))
    }

    @Test
    fun testFractionsAndMixedFractions() {
        // Simple fraction addition
        val solAdd = SmartMathEngine.solve("2/3 + 5/6", "en")
        assertNotNull(solAdd)
        assertTrue(solAdd.finalAnswer.contains("3/2") || solAdd.finalAnswer.contains("1.5"))

        // Mixed fraction addition
        val solMixed = SmartMathEngine.solve("3 1/2 + 2 1/4", "en")
        assertNotNull(solMixed)
        assertTrue(solMixed.finalAnswer.contains("23/4") || solMixed.finalAnswer.contains("5.75"))

        // Fraction multiplication
        val solMult = SmartMathEngine.solve("4/9 * 15/8", "en")
        assertNotNull(solMult)
        assertTrue(solMult.finalAnswer.contains("5/6"))
    }

    @Test
    fun testNestedBracketsAndUnaryOperators() {
        // Nested brackets & unary minus: -[-(2+3)*4]
        val sol1 = SmartMathEngine.solve("-[-(2+3)*4]", "en")
        assertNotNull(sol1)
        assertEquals("20", sol1.finalAnswer)

        // Nested curly & square brackets: 3 * {4 + [2 * (5 - 3)]}
        val sol2 = SmartMathEngine.solve("3 * {4 + [2 * (5 - 3)]}", "en")
        assertNotNull(sol2)
        assertEquals("24", sol2.finalAnswer)

        // Negative with parentheses: -6 + 4 * (-3) - (-10)
        val sol3 = SmartMathEngine.solve("-6 + 4 * (-3) - (-10)", "en")
        assertNotNull(sol3)
        assertEquals("-8", sol3.finalAnswer)
    }

    @Test
    fun testPolynomialExpansionAndAlgebraicSimplification() {
        // (x + 2)(x - 3)
        val solPoly = SmartMathEngine.solve("(x + 2)(x - 3)", "en")
        assertNotNull(solPoly)
        assertTrue(solPoly.finalAnswer.contains("x²") || solPoly.finalAnswer.contains("x^2"))
        assertTrue(solPoly.finalAnswer.contains("- 6"))

        // (2x + 3)^2
        val solSquare = SmartMathEngine.solve("(2x + 3)^2", "en")
        assertNotNull(solSquare)
        assertTrue(solSquare.finalAnswer.contains("4x²") && solSquare.finalAnswer.contains("12x") && solSquare.finalAnswer.contains("9"))

        // Algebraic simplification: 3(x - 4) + 2(2x + 1)
        val solSimp = SmartMathEngine.solve("3(x - 4) + 2(2x + 1)", "en")
        assertNotNull(solSimp)
        assertTrue(solSimp.finalAnswer.contains("7x") && solSimp.finalAnswer.contains("10"))

        // Multi-term linear equation: 3x + 5 = 2x + 15
        val solEq = SmartMathEngine.solve("3x + 5 = 2x + 15", "en")
        assertNotNull(solEq)
        assertTrue(solEq.finalAnswer.contains("10"))
    }

    @Test
    fun testHindiDevanagariWordProblemRendering() {
        val hindiText = "A किसी काम को 5 दिन में करता है और B उस काम को 3 दिन में करता है तो दोनों उस काम को कितने दिन में करेंगे"
        val parsed = com.sigmamath.solver.ui.components.parseMathToAnnotatedString(
            input = hindiText,
            baseColor = androidx.compose.ui.graphics.Color.Black,
            accentColor = androidx.compose.ui.graphics.Color.Blue
        )
        // Ensure text is preserved completely without broken characters
        assertEquals(hindiText, parsed.text)

        // Offline guidance check for narrative word problems (without Internet/AI prompt)
        val offlineSol = SmartMathEngine.solve(hindiText, "hi")
        assertTrue(
            "Unparsed narrative word problem should trigger offline guidance fallback",
            SmartMathEngine.isOfflineLimited(offlineSol)
        )
        assertTrue(offlineSol.approach.contains("ऑफ़लाइन"))
    }
}
