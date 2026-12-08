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

        // WordProblemSolver should solve structured Hindi Time & Work problems accurately on-device
        val workSol = SmartMathEngine.solve(hindiText, "hi")
        assertTrue(
            "Hindi Time & Work word problem should solve accurately (expected 15/8)",
            !SmartMathEngine.isOfflineLimited(workSol) && workSol.finalAnswer.contains("15/8")
        )

        // Truly non-math narrative text should still fall back cleanly
        val nonMath = SmartMathEngine.solve("आज मौसम बहुत सुहावना है और हवा चल रही है", "hi")
        assertTrue(
            "Unparsed narrative sentence should trigger offline guidance fallback",
            SmartMathEngine.isOfflineLimited(nonMath)
        )
        assertTrue(nonMath.approach.contains("ऑफ़लाइन"))
    }

    @Test
    fun testCriticalBugFixesLogTrigBinomialQuadraticCalculus() {
        // 1. Logarithm compound argument
        val logSol = SmartMathEngine.solve("log(10 * 100)", "en")
        assertEquals("3", logSol.finalAnswer)

        // 2. Trigonometry identities & compound trig
        val trigPythNum = SmartMathEngine.solve("sin(45)^2 + cos(45)^2", "en")
        assertEquals("1", trigPythNum.finalAnswer)

        val trigDouble = SmartMathEngine.solve("2 * sin(30) * cos(30)", "en")
        assertTrue(
            "Expected √3/2 (~0.866), got ${trigDouble.finalAnswer}",
            trigDouble.finalAnswer.contains("√3/2") || trigDouble.finalAnswer.contains("0.866")
        )

        val trigIdentity = SmartMathEngine.solve("sin(x)^2 + cos(x)^2 = 1", "en")
        assertTrue(trigIdentity.finalAnswer.contains("1"))

        // 3. Binomial cube expansion
        val cubeSol = SmartMathEngine.solve("(x + 2)^3", "en")
        assertTrue(cubeSol.finalAnswer.contains("x³"))
        assertTrue(cubeSol.finalAnswer.contains("6x²"))
        assertTrue(cubeSol.finalAnswer.contains("12x"))
        assertTrue(cubeSol.finalAnswer.contains("+ 8"))

        // 4. Symbolic derivatives (Product Rule, Chain Rule, 2nd Order)
        val prodDeriv = SmartMathEngine.solve("d/dx(x * sin(x))", "en")
        assertTrue(prodDeriv.finalAnswer.contains("cos(x)") && prodDeriv.finalAnswer.contains("sin(x)"))

        val chainDeriv = SmartMathEngine.solve("d/dx((2x + 1)^4)", "en")
        assertTrue(chainDeriv.finalAnswer.contains("8") && chainDeriv.finalAnswer.contains("2x + 1"))

        val secondDeriv = SmartMathEngine.solve("d²/dx²(x^3)", "en")
        assertTrue(secondDeriv.finalAnswer.contains("6x"))

        // 5. Limits, Series, Definite & Indefinite Integrals
        val limSol = SmartMathEngine.solve("lim x->0 (sin(x)/x)", "en")
        assertEquals("1", limSol.finalAnswer)

        val sumSol = SmartMathEngine.solve("sum(k, k, 1, 4)", "en")
        assertEquals("10", sumSol.finalAnswer)

        val prodSol = SmartMathEngine.solve("product(k, k, 1, 4)", "en")
        assertEquals("24", prodSol.finalAnswer)

        val defIntSol = SmartMathEngine.solve("∫_0^2 (3x^2) dx", "en")
        assertEquals("8", defIntSol.finalAnswer)

        val indefIntSol = SmartMathEngine.solve("integrate 2x dx", "en")
        assertTrue(indefIntSol.finalAnswer.contains("x²") && indefIntSol.finalAnswer.contains("+ C"))

        // 6. Reordered Quadratic & Inequality & Single non-x var
        val reorderedQuad = SmartMathEngine.solve("5x + x^2 + 6 = 0", "en")
        assertTrue(reorderedQuad.finalAnswer.contains("-2") && reorderedQuad.finalAnswer.contains("-3"))

        val ineqSol = SmartMathEngine.solve("2x + 5 < 15", "en")
        assertTrue(ineqSol.finalAnswer.contains("x < 5"))

        val yVarSol = SmartMathEngine.solve("3y - 6 = 0", "en")
        assertTrue(yVarSol.finalAnswer.contains("y = 2"))

        // 7. Strict rejection of malformed inputs (no silent defaults)
        val badLog = SmartMathEngine.solve("log(abc)", "en")
        assertTrue("Malformed log(abc) must fail cleanly instead of silent default", SmartMathEngine.isOfflineLimited(badLog))
    }

    @Test
    fun testSharedGraphEvaluatorAndAudioSpeechSafety() {
        val ySin = SmartMathEngine.evaluateFunctionAt("f(x) = 2*sin(x) + 1", 0.0)
        assertEquals(1.0, ySin, 1e-6)

        val speech = com.sigmamath.solver.core.audio.AudioTutorEngine.formatSpeechText(
            "Find the y-intercept at this point in the interval using determinant and BODMAS / PEMDAS or LHS / RHS.",
            isHi = false
        )
        assertTrue("Must not corrupt 'intercept'", speech.contains("intercept"))
        assertTrue("Must not corrupt 'point'", speech.contains("point"))
        assertTrue("Must not corrupt 'interval'", speech.contains("interval"))
        assertTrue("Must not corrupt 'determinant'", speech.contains("determinant"))
        assertTrue("Must preserve prose terms", speech.contains("BODMAS") && speech.contains("PEMDAS"))
    }

    @Test
    fun testWordProblemSolverComprehensiveDomains() {
        // 1. Pipes & Cisterns (one fills in 10h, one empties in 15h -> fills in 30h)
        val pipeSol = SmartMathEngine.solve("A pipe can fill a tank in 10 hours and another pipe can empty it in 15 hours", "en")
        assertTrue(!SmartMathEngine.isOfflineLimited(pipeSol))
        assertTrue(pipeSol.finalAnswer.contains("30"))

        // 2. Speed unit conversion (72 km/h -> 20 m/s)
        val speedConv = SmartMathEngine.solve("72 km/h को m/s में बदलें", "hi")
        assertTrue(!SmartMathEngine.isOfflineLimited(speedConv))
        assertTrue(speedConv.finalAnswer.contains("20"))

        // 3. Profit & Loss % (CP = 400, SP = 500 -> 25% profit)
        val plSol = SmartMathEngine.solve("यदि क्रय मूल्य 400 रुपये और विक्रय मूल्य 500 रुपये है तो लाभ प्रतिशत ज्ञात करें", "hi")
        assertTrue(!SmartMathEngine.isOfflineLimited(plSol))
        assertTrue(plSol.finalAnswer.contains("25%"))

        // 4. Simple Interest (P = 2000, R = 5%, T = 3 years -> SI = 300)
        val siSol = SmartMathEngine.solve("Find simple interest on principal 2000 at rate 5% for 3 years", "en")
        assertTrue(!SmartMathEngine.isOfflineLimited(siSol))
        assertTrue(siSol.finalAnswer.contains("300"))

        // 5. Average Speed (60 km/h and 40 km/h -> 48 km/h)
        val avgSpeed = SmartMathEngine.solve("Find average speed for two equal distances at 60 km/h and 40 km/h", "en")
        assertTrue(!SmartMathEngine.isOfflineLimited(avgSpeed))
        assertTrue(avgSpeed.finalAnswer.contains("48"))

        // 6. Age Sum & Difference (Sum = 50, Diff = 10 -> 30, 20)
        val ageSol = SmartMathEngine.solve("Sum of ages is 50 and difference is 10", "en")
        assertTrue(!SmartMathEngine.isOfflineLimited(ageSol))
        assertTrue(ageSol.finalAnswer.contains("30") && ageSol.finalAnswer.contains("20"))

        // 7. Percentage increase (200 increased by 15% -> 230)
        val pctInc = SmartMathEngine.solve("200 में 15% वृद्धि करने पर नया मान क्या होगा", "hi")
        assertTrue(!SmartMathEngine.isOfflineLimited(pctInc))
        assertTrue(pctInc.finalAnswer.contains("230"))
    }

    @Test
    fun testOcr2DMathReconstructionAndHistoryCategories() {
        // Vertical stacked fraction reconstruction
        val fractionSnippets = listOf(
            com.sigmamath.solver.core.util.MathOcrProcessor.BoxedSnippet("2x + 1", 100, 20, 220, 60),
            com.sigmamath.solver.core.util.MathOcrProcessor.BoxedSnippet("----", 95, 65, 225, 73),
            com.sigmamath.solver.core.util.MathOcrProcessor.BoxedSnippet("3", 145, 80, 175, 118)
        )
        assertEquals("(2x + 1)/(3)", com.sigmamath.solver.core.util.MathOcrProcessor.reconstructSnippets(fractionSnippets))

        // Raised superscript reconstruction
        val supSnippets = listOf(
            com.sigmamath.solver.core.util.MathOcrProcessor.BoxedSnippet("x", 40, 40, 70, 90),
            com.sigmamath.solver.core.util.MathOcrProcessor.BoxedSnippet("2", 72, 32, 92, 60)
        )
        assertEquals("x^2", com.sigmamath.solver.core.util.MathOcrProcessor.reconstructSnippets(supSnippets))

        // History category filtering across expanded chips (Hindi & English)
        assertTrue(com.sigmamath.solver.ui.viewmodel.MathViewModel.matchesHistoryCategory("आव्यूह (Matrices)", "Matrices"))
        assertTrue(com.sigmamath.solver.ui.viewmodel.MathViewModel.matchesHistoryCategory("इबारती प्रश्न (Word Problems)", "Word Problems"))
        assertTrue(com.sigmamath.solver.ui.viewmodel.MathViewModel.matchesHistoryCategory("लघुगणक (Logarithms)", "Logarithms"))
        assertTrue(com.sigmamath.solver.ui.viewmodel.MathViewModel.matchesHistoryCategory("क्रमचय और संचय (Combinatorics)", "Combinatorics"))
        assertTrue(com.sigmamath.solver.ui.viewmodel.MathViewModel.matchesHistoryCategory("भिन्न (Fractions)", "Fractions"))
        assertTrue(com.sigmamath.solver.ui.viewmodel.MathViewModel.matchesHistoryCategory("रैखिक समीकरण युग्म (Linear System)", "Linear Systems"))
    }

    @Test
    fun test2DGraphEvaluatorAndAlternativeMethodSync() {
        // 1. Unified 2D Explicit / Implicit / Polar compilation & evaluation
        val quadCompiled = com.sigmamath.solver.lens.MathGraphEngineCore.compile2DGraph("x^2 - 4")
        assertEquals(com.sigmamath.solver.lens.Graph2DMode.EXPLICIT_Y_FX, quadCompiled.mode)
        assertEquals(0.0, com.sigmamath.solver.lens.MathGraphEngineCore.evaluateExplicit(quadCompiled, 2.0), 1e-6)

        val circleCompiled = com.sigmamath.solver.lens.MathGraphEngineCore.compile2DGraph("x^2 + y^2 = 25")
        assertEquals(com.sigmamath.solver.lens.Graph2DMode.IMPLICIT_FXY_ZERO, circleCompiled.mode)
        assertEquals(0.0, com.sigmamath.solver.lens.MathGraphEngineCore.evaluateImplicit(circleCompiled, 3.0, 4.0), 1e-6)

        val polarCompiled = com.sigmamath.solver.lens.MathGraphEngineCore.compile2DGraph("r = 2 + 2*cos(theta)")
        assertEquals(com.sigmamath.solver.lens.Graph2DMode.POLAR_R_THETA, polarCompiled.mode)
        assertEquals(4.0, com.sigmamath.solver.lens.MathGraphEngineCore.evaluatePolarRadius(polarCompiled, 0.0), 1e-6)

        // 2. Quadratic alternative method (Method-2) carries distinct approach & steps for Audio/PDF/Copy sync
        val quad = SmartMathEngine.solve("x^2 - 5x + 6 = 0", "en")
        assertTrue("Quadratic should expose an alternative method", quad.alternativeMethods.isNotEmpty())
        val alt = quad.alternativeMethods.first()
        val method2Solution = quad.copy(steps = alt.steps, approach = alt.methodNameEn.ifBlank { alt.methodName })
        assertTrue(method2Solution.approach != quad.approach)
        assertTrue(method2Solution.steps.isNotEmpty())
    }
}

