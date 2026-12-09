package com.sigmamath.solver

import android.content.Context
import android.view.WindowManager
import androidx.test.core.app.ApplicationProvider
import com.sigmamath.solver.core.util.MathOcrProcessor
import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.data.engine.TrigLogCombinatoricsSolver
import com.sigmamath.solver.data.engine.WordProblemSolver
import com.sigmamath.solver.domain.usecase.SolveMathUseCase
import com.sigmamath.solver.lens.EquationNormalizer
import com.sigmamath.solver.lens.FloatingDragHudTooltipView
import com.sigmamath.solver.lens.FloatingMiniAnswerPillView
import com.sigmamath.solver.lens.OverlayWindowManager
import com.sigmamath.solver.lens.SmartLensAccessibilityService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ComprehensiveEngineAndLensAuditTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        SmartMathEngine.updateConfig(
            angleUnit = "DEG",
            decimalPrecision = 4,
            answerFormat = "AUTO"
        )
    }

    // =========================================================================
    // 1. ALL 18 DEMO PROBLEMS — MAIN APP vs BUBBLE PARITY
    // =========================================================================

    @Test
    fun all18DemoProblems_matchBetweenMainAppAndBubble_inHindiAndEnglish() {
        val demoProblems = listOf(
            // Tab 0: Algebra & Fractions (5)
            "x/2 + 3 = 5" to "en",
            "(x + 1)^2 = 4" to "en",
            "log2(x - 3) = 4" to "en",
            "(x + 1)(x + 2)(x + 3)" to "en",
            "1/2 + 1/3 + 1/4" to "en",
            // Tab 1: Calculus (5)
            "d/dx(x / (x + 1))" to "en",
            "∫ (x*e^x) dx" to "en",
            "∫ sin^2(x) dx" to "en",
            "∫ (2x/(x^2+1)) dx" to "en",
            "∫ ln(x) dx" to "en",
            // Tab 2: Matrices & 3x3 Systems (4)
            "det([1,2,3; 0,4,5; 1,0,6])" to "en",
            "trace([4, 2, 1; 0, 5, 3; 2, 1, 6])" to "en",
            "inv([1,2,3; 0,1,4; 5,6,0])" to "en",
            "x+y+z=6; 2x-y+z=3; x+2y-z=2" to "en",
            // Tab 3: Word Problems — Hindi (4)
            "शांत जल में नाव की चाल 10 km/h और धारा की चाल 2 km/h है। 24 किमी प्रतिकूल जाने में कितना समय लगेगा?" to "hi",
            "एक बेलन की त्रिज्या 7 सेमी और ऊँचाई 10 सेमी है, आयतन ज्ञात करें" to "hi",
            "एक थैले में 4 लाल और 6 नीली गेंदें हैं। लाल गेंद निकलने की प्रायिकता क्या होगी?" to "hi",
            "60 लीटर दूध और पानी के मिश्रण में अनुपात 2:1 है, कितना पानी मिलाएँ कि अनुपात 1:2 हो जाए?" to "hi",
            // Tab 3: Word Problems — English (4)
            "Boat speed in still water is 10 km/h and stream speed is 2 km/h. Find time for 24 km upstream." to "en",
            "Find volume of a cylinder with radius 7 and height 10" to "en",
            "A bag has 4 red and 6 blue balls. What is the probability of drawing a red ball?" to "en",
            "In a 60 liter milk and water mixture of ratio 2:1, how much water to add for ratio 1:2?" to "en"
        )

        demoProblems.forEach { (expr, lang) ->
            val mainSol = SmartMathEngine.solve(expr, lang)
            assertFalse("Main app should solve demo: $expr", SmartMathEngine.isOfflineLimited(mainSol))
            assertTrue("Main app answer must be valid for: $expr -> ${mainSol.finalAnswer}",
                SolveMathUseCase.isMathematicallyValid(mainSol, expr))

            // Bubble pipeline: normalize -> solve
            assertTrue("Bubble should recognize demo as math: $expr",
                EquationNormalizer.isLikelyMathExpression(expr))
            val normalizedForBubble = EquationNormalizer.normalize(expr).ifBlank { expr }
            val bubbleSol = SmartMathEngine.solve(normalizedForBubble, lang)

            assertFalse("Bubble should solve demo: $expr (norm: $normalizedForBubble)",
                SmartMathEngine.isOfflineLimited(bubbleSol))
            assertEquals(
                "Main App and Bubble answers must match for: $expr (norm: $normalizedForBubble)",
                mainSol.finalAnswer,
                bubbleSol.finalAnswer
            )
        }

        // Spot check exact critical matrix answers that previously broke due to comma stripping
        val detNorm = EquationNormalizer.normalize("det([1,2,3; 0,4,5; 1,0,6])")
        assertTrue(
            "Expected determinant 22, got: ${SmartMathEngine.solve(detNorm, "en").finalAnswer}",
            SmartMathEngine.solve(detNorm, "en").finalAnswer.contains("22")
        )

        val traceNorm = EquationNormalizer.normalize("trace([4, 2, 1; 0, 5, 3; 2, 1, 6])")
        assertTrue(
            "Expected trace 15, got: ${SmartMathEngine.solve(traceNorm, "en").finalAnswer}",
            SmartMathEngine.solve(traceNorm, "en").finalAnswer.contains("15")
        )
    }

    // =========================================================================
    // 2. LAYER 1: MATH ENGINE & NORMALIZER REGRESSIONS
    // =========================================================================

    @Test
    fun normalizerPreservesMatrixAndFunctionCommasWhileStrippingThousandsCommas() {
        assertEquals("det([1,2,3; 0,4,5; 1,0,6])", EquationNormalizer.normalize("det([1,2,3; 0,4,5; 1,0,6])"))
        assertEquals("nCr(5,2)", EquationNormalizer.normalize("nCr(5,2)"))
        assertEquals("integrate(x^2,0,2)", EquationNormalizer.normalize("integrate(x^2,0,2)"))
        assertEquals("sum(k,1,10)", EquationNormalizer.normalize("sum(k,1,10)"))
        assertEquals("1000 + 2500", EquationNormalizer.normalize("1,000 + 2,500"))

        assertEquals("10", SmartMathEngine.solve(EquationNormalizer.normalize("nCr(5,2)"), "en").finalAnswer)
        assertEquals("55", SmartMathEngine.solve(EquationNormalizer.normalize("sum(k,1,10)"), "en").finalAnswer)
    }

    @Test
    fun moduloVsPercentageAndHindiPercentageWorkCorrectly() {
        assertEquals("1", SmartMathEngine.solve("10 % 3", "en").finalAnswer)
        assertEquals("110", SmartMathEngine.solve("100 + 10%", "en").finalAnswer)
        assertTrue(
            "Expected 50% for 20% + 30%, got: ${SmartMathEngine.solve("20% + 30%", "en").finalAnswer}",
            SmartMathEngine.solve("20% + 30%", "en").finalAnswer.startsWith("50%")
        )
        assertEquals("100", SmartMathEngine.solve("500 का 20%", "hi").finalAnswer)
        assertEquals("100", SmartMathEngine.solve("20% of 500", "en").finalAnswer)
    }

    @Test
    fun quadraticInequalitiesCompoundInequalitiesAndComplexRootSign() {
        val quadIneq = SmartMathEngine.solve("x^2 - 4 < 0", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(quadIneq))
        assertEquals("-2 < x < 2", quadIneq.finalAnswer)

        val compIneq = SmartMathEngine.solve("2 < x + 1 < 5", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(compIneq))
        assertEquals("1 < x < 4", compIneq.finalAnswer)

        val negComplex = SmartMathEngine.solve("-x^2 - 1 = 0", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(negComplex))
        assertFalse("Complex root must not contain '± -': ${negComplex.finalAnswer}",
            negComplex.finalAnswer.contains("± -"))
    }

    @Test
    fun nonXAlgebraicSimplificationAndNonTrigWordsAndNotEqualGuard() {
        val simpY = SmartMathEngine.solve("3(y - 4) + 2(2y + 1)", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(simpY))
        assertEquals("7y - 10", simpY.finalAnswer)

        assertFalse(TrigLogCombinatoricsSolver.isCombinatorics("x != 4"))
        assertFalse(TrigLogCombinatoricsSolver.isTrigonometric("Find cost of 5 items"))
        assertFalse(TrigLogCombinatoricsSolver.isTrigonometric("distance in 5 seconds"))
        assertTrue(TrigLogCombinatoricsSolver.isTrigonometric("sin(30)"))
    }

    // =========================================================================
    // 3. LAYER 2: HINDI & ENGLISH WORD PROBLEM REGRESSIONS
    // =========================================================================

    @Test
    fun hindiPercentageOrderReverseMensurationDiscountAgeAndWork() {
        // Hindi "80 का कितना प्रतिशत 20 है?" -> 25%
        val pctSol = SmartMathEngine.solve("80 का कितना प्रतिशत 20 है?", "hi")
        assertFalse(SmartMathEngine.isOfflineLimited(pctSol))
        assertTrue("Expected 25% in '${pctSol.finalAnswer}'", pctSol.finalAnswer.contains("25%"))

        // Reverse Circle Area -> Radius (22/7 clean check: r = 7)
        val circleSol = SmartMathEngine.solve("एक वृत्त का क्षेत्रफल 154 वर्ग सेमी है, त्रिज्या ज्ञात करें", "hi")
        assertFalse(SmartMathEngine.isOfflineLimited(circleSol))
        assertTrue("Expected r = 7 in '${circleSol.finalAnswer}'", circleSol.finalAnswer.contains("7"))

        // Reverse Square Perimeter -> Side (a = 5)
        val squareSol = SmartMathEngine.solve("एक वर्ग का परिमाप 20 सेमी है, भुजा ज्ञात करें", "hi")
        assertFalse(SmartMathEngine.isOfflineLimited(squareSol))
        assertTrue("Expected 5 in '${squareSol.finalAnswer}'", squareSol.finalAnswer.contains("5"))

        // Reverse Cube Volume -> Side (a = 3, 'घन सेमी' must NOT pollute keyword/parsing)
        val cubeSol = SmartMathEngine.solve("एक घन का आयतन 27 घन सेमी है, भुजा ज्ञात करें", "hi")
        assertFalse(SmartMathEngine.isOfflineLimited(cubeSol))
        assertTrue("Expected 3 in '${cubeSol.finalAnswer}'", cubeSol.finalAnswer.contains("3"))

        // Reverse Discount: SP + D% -> MP
        val mpSol = SmartMathEngine.solve("20% छूट के बाद 800 में बेचा, अंकित मूल्य ज्ञात करें", "hi")
        assertFalse(SmartMathEngine.isOfflineLimited(mpSol))
        assertTrue("Expected 1000 in '${mpSol.finalAnswer}'", mpSol.finalAnswer.contains("1000"))

        // Future Age Ratio: ratio 3:4, 5 years later sum = 45 -> current sum 35 -> 15 & 20
        val ageSol = SmartMathEngine.solve(
            "A और B की वर्तमान आयु का अनुपात 3:4 है, 5 वर्ष बाद उनकी आयु का योग 45 होगा",
            "hi"
        )
        assertFalse(SmartMathEngine.isOfflineLimited(ageSol))
        assertTrue("Expected 15 and 20 in '${ageSol.finalAnswer}'",
            ageSol.finalAnswer.contains("15") && ageSol.finalAnswer.contains("20"))

        // Time & Work: 'can complete' must NOT trigger 3-worker 'c' branch
        val workSol = SmartMathEngine.solve("A can complete a work in 10 days, B in 15 days. Together?", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(workSol))
        assertTrue("Expected 6 in '${workSol.finalAnswer}'", workSol.finalAnswer.contains("6"))

        // Mixture with kg unit preserved (not misread as L from letter 'l')
        val mixSol = SmartMathEngine.solve(
            "In a 20 kg sugar and salt mixture of ratio 3:1, how much salt to add for ratio 1:1?",
            "en"
        )
        assertFalse(SmartMathEngine.isOfflineLimited(mixSol))
        assertTrue("Expected 10 kg in '${mixSol.finalAnswer}'",
            mixSol.finalAnswer.contains("10") && mixSol.finalAnswer.contains("kg"))

        // Dice with "समान" must NOT falsely trigger even-number ("सम") probability
        assertTrue(WordProblemSolver.looksLikeWordProblem("एक पासा फेंकने पर 3 से कम संख्या आने की प्रायिकता"))
    }

    // =========================================================================
    // 4. LAYER 3: DUAL-SCRIPT OCR MERGE & CANDIDATE SELECTION
    // =========================================================================

    @Test
    fun dualScriptOcrAndCandidateSelectorRejectHeadingsAndJoinWordProblems() {
        val merged = MathOcrProcessor.mergeDualScriptOcrLines(
            latinText = "Dvighat Vistar\n(x + 1)^2 = 4",
            devanagariText = "द्विघात विस्तार\n(ए+1)2 = 4"
        )
        assertTrue("Merged OCR must keep clean Latin equation: $merged", merged.contains("(x + 1)^2 = 4"))

        val selectedFromCard = SmartLensAccessibilityService.selectBestOcrMathCandidate(
            "3×3 सारणिक\ndet([1,2,3; 0,4,5; 1,0,6])"
        )
        assertEquals("det([1,2,3; 0,4,5; 1,0,6])", selectedFromCard)

        val selectedMultiLineWord = SmartLensAccessibilityService.selectBestOcrMathCandidate(
            "नाव और धारा\nशांत जल में नाव की चाल 10 km/h और धारा की चाल 2 km/h है।\n24 किमी प्रतिकूल जाने में कितना समय लगेगा?"
        )
        assertNotNull(selectedMultiLineWord)
        assertTrue(selectedMultiLineWord!!.contains("10") && selectedMultiLineWord.contains("24"))

        // Pure headings must NOT pass as math
        assertFalse(EquationNormalizer.isLikelyMathExpression("3×3 सारणिक"))
        assertFalse(EquationNormalizer.isLikelyMathExpression("द्विघात विस्तार"))
    }

    // =========================================================================
    // 5. LAYER 4: ROBOLECTRIC OVERLAY BOUNDS, PILL STATES & HUD PREVIEW
    // =========================================================================

    @Test
    fun overlayPillAndHudLayoutParamsAreBoundedAndApi36TouchSafe() {
        val manager = OverlayWindowManager(context)

        val pillParams = manager.createPillLayoutParams(bubbleX = 950, bubbleY = 1800, isLeftEdge = false)
        assertTrue("Pill width must be explicitly bounded (> 0)", pillParams.width > 0)
        assertEquals(
            "Pill must NOT use FLAG_LAYOUT_NO_LIMITS",
            0,
            pillParams.flags and WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        )
        assertTrue("Pill alpha must obey Android 12+ safe limit", pillParams.alpha <= OverlayWindowManager.SAFE_MAX_OVERLAY_ALPHA)
        assertTrue("Pill right edge must stay within screenWidth", pillParams.x + pillParams.width <= manager.screenWidth)

        val hudParams = manager.createHudLayoutParams(bubbleX = 500, bubbleY = 600)
        assertEquals(
            "HUD must NOT use FLAG_LAYOUT_NO_LIMITS",
            0,
            hudParams.flags and WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        )
        assertTrue("HUD alpha must obey Android 12+ safe limit", hudParams.alpha <= OverlayWindowManager.SAFE_MAX_OVERLAY_ALPHA)
        assertTrue("HUD should float above thumb when space permits", hudParams.y < 600)
    }

    @Test
    fun miniAnswerPillUsesSigmaBadgeAndHonestErrorState() {
        val pill = FloatingMiniAnswerPillView(
            context = context,
            isHindi = true,
            onOpenSteps = {},
            onCopyAnswer = {},
            onExplain = {},
            onDismiss = {}
        )
        assertEquals(SmartLensAccessibilityService.SIGMA_OVERLAY_IGNORE_TAG, pill.contentDescription)
        assertEquals("Σ", pill.getIconBadgeText())

        // Valid answer state
        pill.setSolution("x/2 + 3 = 5", "x = 4", isCalculating = false, isError = false)
        assertFalse(pill.isErrorState())
        assertEquals("Σ", pill.getIconBadgeText())
        assertTrue(pill.isFillButtonVisible())
        assertTrue(pill.isExplainButtonVisible())

        // Honest error state hides Auto-Fill and Explain
        pill.setSolution("unsolvable ??", "ऑफ़लाइन हल नहीं मिला • संपादित करें", isCalculating = false, isError = true)
        assertTrue(pill.isErrorState())
        assertEquals("⚠", pill.getIconBadgeText())
        assertFalse(pill.isFillButtonVisible())
        assertFalse(pill.isExplainButtonVisible())
    }

    @Test
    fun dragHudDisplaysLiveOfflineAnswerPreviewAndScanningOcrState() {
        val hud = FloatingDragHudTooltipView(context)
        assertEquals(SmartLensAccessibilityService.SIGMA_OVERLAY_IGNORE_TAG, hud.contentDescription)

        // Dwell scanning feedback state (student-friendly copy without technical OCR jargon)
        hud.showScanningOcrState()
        val scanText = hud.getDisplayedPreviewText()
        assertTrue(scanText.contains("स्कैन") || scanText.contains("Scanning", ignoreCase = true))
        assertFalse(scanText.contains("OCR"))
        assertEquals("", hud.getDisplayedAnswerPreview())

        hud.updateDetectedText("x/2 + 3 = 5", "x = 4")
        assertTrue(hud.getDisplayedPreviewText().contains("x"))
        assertEquals("= x = 4", hud.getDisplayedAnswerPreview())

        hud.updateDetectedText(null, null)
        assertEquals("", hud.getDisplayedAnswerPreview())
        val idleText = hud.getDisplayedPreviewText()
        assertTrue(idleText.contains("आधा सेकंड") || idleText.contains("0.5s"))
        assertFalse(idleText.contains("OCR"))
    }

    @Test
    fun normalizerDetectsMensurationProbabilityMixtureWithoutInterrogativesAndPreservesMatricesInExtractAll() {
        // Direct Hindi/English statements WITHOUT "ज्ञात", "क्या", "कितने", "?"
        assertTrue(EquationNormalizer.isLikelyMathExpression("एक बेलन की त्रिज्या 7 सेमी और ऊँचाई 10 सेमी है, आयतन बताओ"))
        assertTrue(EquationNormalizer.isLikelyMathExpression("एक वृत्त की त्रिज्या 7 सेमी है, क्षेत्रफल निकालो"))
        assertTrue(EquationNormalizer.isLikelyMathExpression("एक पासा फेंकने पर सम संख्या आने की प्रायिकता"))
        assertTrue(EquationNormalizer.isLikelyMathExpression("Probability of drawing a red card from a deck of cards"))
        assertTrue(EquationNormalizer.isLikelyMathExpression("60 लीटर दूध और पानी का मिश्रण 2:1 है"))
        assertTrue(EquationNormalizer.isLikelyMathExpression("A cylinder has radius 7 cm and height 10 cm, volume"))

        // extractAllMathExpressions must keep matrices, multi-arg functions, thousands commas, and 3x3 systems intact
        val extracted = EquationNormalizer.extractAllMathExpressions(
            "det([1,2,3; 0,4,5; 1,0,6])\n" +
                "nCr(5,2)\n" +
                "x+y+z=6; 2x-y+z=3; x+2y-z=2\n" +
                "1,000 + 2,500\n" +
                "2x + 3 = 7, x^2 - 4 = 0"
        )
        assertTrue("Expected matrix det intact in $extracted", extracted.contains("det([1,2,3; 0,4,5; 1,0,6])"))
        assertTrue("Expected nCr(5,2) intact in $extracted", extracted.contains("nCr(5,2)"))
        assertTrue("Expected 3x3 system intact in $extracted", extracted.contains("x+y+z=6; 2x-y+z=3; x+2y-z=2"))
        assertTrue("Expected thousands addition intact in $extracted", extracted.contains("1000 + 2500"))
        assertTrue("Expected top-level comma split expressions in $extracted", extracted.contains("2x + 3 = 7") && extracted.contains("x^2 - 4 = 0"))
    }

    @Test
    fun wordProblemSolverUsesBoundarySafeAgeCheckSoPercentageOrAverageRatioStillSolves() {
        // Contains "percentage" (substring "age") + ratio 2:3 + total 500 -> must NOT be blocked by age check
        val ratioSol = SmartMathEngine.solve("Divide 500 in the ratio 2:3 for percentage allocation", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(ratioSol))
        assertTrue("Expected 200 and 300 in '${ratioSol.finalAnswer}'",
            ratioSol.finalAnswer.contains("200") && ratioSol.finalAnswer.contains("300"))
    }
}
