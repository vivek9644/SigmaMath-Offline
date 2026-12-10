package com.sigmamath.solver

import android.content.Context
import android.graphics.Rect
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.sigmamath.solver.lens.ContextAwareTextDetector
import com.sigmamath.solver.lens.EquationNormalizer
import com.sigmamath.solver.lens.FloatingDragHudTooltipView
import com.sigmamath.solver.lens.SmartLensAccessibilityService
import com.sigmamath.solver.lens.SmartLensMathExtractor
import com.sigmamath.solver.lens.TextBoundingBlock
import com.sigmamath.solver.lens.TextRecognitionScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Targeted regression suite for Floating Bubble math isolation, live HUD preview visibility,
 * and smart embedded-math extraction/solving across real-world multi-line screen layouts.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FloatingBubbleMathDetectionTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun singleMultiLineTextView_isolatesExactTargetedMathLineInsteadOfAllScreenLines() {
        val multiLineWorksheet = listOf(
            TextBoundingBlock(
                text = "Q1. 2x + 5 = 15\nQ2. 3x - 4 = 11\nQ3. x^2 - 9 = 0",
                bounds = Rect(40, 200, 960, 500),
                depth = 5,
                className = "android.widget.TextView"
            )
        )

        // Aim at Line 1 (y = 240)
        val line1 = ContextAwareTextDetector.detectContextAtPoint(260, 240, multiLineWorksheet)
        assertNotNull(line1)
        assertEquals(TextRecognitionScope.MATH, line1!!.scope)
        assertEquals("2x + 5 = 15", line1.text)
        assertFalse("Must not capture Q2 or Q3", line1.text.contains("3x"))
        val sol1 = SmartLensMathExtractor.extractBestSolvable(line1.text, "en")
        assertNotNull(sol1)
        assertTrue("Expected x = 5, got ${sol1!!.finalAnswer}", sol1.finalAnswer.contains("5"))

        // Aim at Line 2 (y = 350)
        val line2 = ContextAwareTextDetector.detectContextAtPoint(260, 350, multiLineWorksheet)
        assertNotNull(line2)
        assertEquals(TextRecognitionScope.MATH, line2!!.scope)
        assertEquals("3x - 4 = 11", line2.text)
        val sol2 = SmartLensMathExtractor.extractBestSolvable(line2.text, "en")
        assertNotNull(sol2)
        assertTrue("Expected x = 5, got ${sol2!!.finalAnswer}", sol2.finalAnswer.contains("5"))

        // Aim at Line 3 (y = 460)
        val line3 = ContextAwareTextDetector.detectContextAtPoint(260, 460, multiLineWorksheet)
        assertNotNull(line3)
        assertEquals(TextRecognitionScope.MATH, line3!!.scope)
        assertEquals("x^2 - 9 = 0", line3.text)
        val sol3 = SmartLensMathExtractor.extractBestSolvable(line3.text, "en")
        assertNotNull(sol3)
        assertTrue("Expected roots 3 and -3, got ${sol3!!.finalAnswer}", sol3.finalAnswer.contains("3"))
    }

    @Test
    fun giantComposeOrWebViewWrapperNode_isDroppedInFavorOfTightLeafMathLine() {
        val blocks = listOf(
            // Giant full-screen android.view.View wrapper concatenating all screen lines
            TextBoundingBlock(
                text = "Algebra Chapter 4\nQ1. 2x + 5 = 15\nQ2. 4x - 8 = 12\nFooter Hint",
                bounds = Rect(0, 100, 1080, 1800),
                depth = 2,
                className = "android.view.View"
            ),
            TextBoundingBlock(
                text = "Algebra Chapter 4",
                bounds = Rect(60, 150, 700, 210),
                depth = 6,
                className = "android.widget.TextView"
            ),
            TextBoundingBlock(
                text = "Q1. 2x + 5 = 15",
                bounds = Rect(60, 250, 620, 310),
                depth = 6,
                className = "android.widget.TextView"
            ),
            TextBoundingBlock(
                text = "Q2. 4x - 8 = 12",
                bounds = Rect(60, 330, 620, 390),
                depth = 6,
                className = "android.widget.TextView"
            )
        )

        val result = ContextAwareTextDetector.detectContextAtPoint(200, 360, blocks)
        assertNotNull(result)
        assertEquals(TextRecognitionScope.MATH, result!!.scope)
        assertEquals("4x - 8 = 12", result.text)
        assertFalse("Must not include wrapper text", result.text.contains("Algebra Chapter"))
        assertFalse("Must not include Q1", result.text.contains("2x"))
    }

    @Test
    fun separateNumberedWorksheetLines_doNotMergeAndSolveCleanly() {
        val blocks = listOf(
            TextBoundingBlock("Algebra Practice", Rect(60, 180, 700, 224), depth = 6, className = "android.widget.TextView"),
            TextBoundingBlock("1) Solve 2x + 5 = 15 for x", Rect(60, 234, 760, 278), depth = 6, className = "android.widget.TextView"),
            TextBoundingBlock("2) Solve 3x - 7 = 14 for x", Rect(60, 288, 760, 332), depth = 6, className = "android.widget.TextView"),
            TextBoundingBlock("3) Find 25 × 4 + 10", Rect(60, 342, 760, 386), depth = 6, className = "android.widget.TextView")
        )

        val q1 = ContextAwareTextDetector.detectContextAtPoint(240, 255, blocks)
        assertNotNull(q1)
        assertEquals(TextRecognitionScope.MATH, q1!!.scope)
        assertEquals("2x + 5 = 15", q1.text)
        val ans1 = SmartLensMathExtractor.extractBestSolvable(q1.text, "en")
        assertNotNull(ans1)
        assertTrue(ans1!!.finalAnswer.contains("5"))

        val q3 = ContextAwareTextDetector.detectContextAtPoint(240, 360, blocks)
        assertNotNull(q3)
        assertEquals(TextRecognitionScope.MATH, q3!!.scope)
        assertEquals("25 * 4 + 10", q3.text)
        val ans3 = SmartLensMathExtractor.extractBestSolvable(q3.text, "en")
        assertNotNull(ans3)
        assertTrue("Expected 110, got ${ans3!!.finalAnswer}", ans3.finalAnswer.contains("110"))
    }

    @Test
    fun noisyEmbeddedHindiAndEnglishMath_extractsAndSolvesWhileRejectingPlainProse() {
        val hindiLine = "यदि 3x - 7 = 14 है तो x का मान ज्ञात करें"
        val hindiMatch = SmartLensMathExtractor.extractBestSolvable(hindiLine, "hi")
        assertNotNull("Must extract and solve Hindi embedded equation", hindiMatch)
        assertEquals("3x - 7 = 14", hindiMatch!!.expression)
        assertTrue("Expected x = 7, got ${hindiMatch.finalAnswer}", hindiMatch.finalAnswer.contains("7"))

        val cbseLine = "Q4. (25 + 15) × 4 = ? (CBSE 2024)"
        val cbseMatch = SmartLensMathExtractor.extractBestSolvable(cbseLine, "en")
        assertNotNull("Must strip trailing exam tag and solve", cbseMatch)
        assertTrue("Expected 160, got ${cbseMatch!!.finalAnswer}", cbseMatch.finalAnswer.contains("160"))

        // Plain prose & dates must NOT falsely trigger math solver
        assertNull(EquationNormalizer.extractCleanMathFromLine("Chapter 4 introduces photosynthesis."))
        assertNull(SmartLensMathExtractor.extractBestSolvable("Photosynthesis converts light energy into fuel.", "en"))
        assertNull(SmartLensMathExtractor.extractBestSolvable("Meeting on 12/05/2026 at 10:30 AM", "en"))
    }

    @Test
    fun ocrCandidateSelector_extractsCleanSolvableMathClosestToCenter() {
        val noisyOcr = """
            Algebra Test
            1) 2x + 5 = 15 (CBSE)
            2) Solve 3x - 7 = 14 for x
            3) 5x = 25
        """.trimIndent()

        val selected = SmartLensAccessibilityService.selectBestOcrMathCandidate(noisyOcr)
        assertNotNull(selected)
        assertEquals("3x - 7 = 14", selected)
        val match = SmartLensMathExtractor.extractBestSolvable(selected!!, "en")
        assertNotNull(match)
        assertTrue(match!!.finalAnswer.contains("7"))
    }

    @Test
    fun liveDragHud_restoresVisibilityAfterOcrHideAndDisplaysEquationAndInstantAnswer() {
        val hud = FloatingDragHudTooltipView(context).apply { setLanguage(true) }
        hud.show()
        assertEquals(View.VISIBLE, hud.visibility)

        // Simulate Dwell-OCR temporarily hiding HUD before screenshot capture
        hud.visibility = View.INVISIBLE

        // Live context update arrives -> HUD must restore visibility and render clean math + green answer
        hud.updateDetectedContext("2x + 5 = 15", TextRecognitionScope.MATH, "x = 5")
        assertEquals("HUD must become VISIBLE again on live context update", View.VISIBLE, hud.visibility)
        assertEquals("Σ गणित", hud.getDisplayedScopeLabel())
        assertTrue(hud.getDisplayedPreviewText().contains("2x + 5 = 15"))
        assertTrue(hud.getDisplayedAnswerPreview().contains("x = 5"))

        hud.cancelImmediate()
    }

    @Test
    fun multiLineHindiWordProblem_remainsIntactAndSolvesAccurately() {
        val wordProblemBlocks = listOf(
            TextBoundingBlock(
                text = "राम किसी काम को 10 दिन में पूरा करता है",
                bounds = Rect(60, 220, 880, 268),
                depth = 6,
                className = "android.widget.TextView"
            ),
            TextBoundingBlock(
                text = "और श्याम उसी काम को 15 दिन में करता है।",
                bounds = Rect(60, 276, 880, 324),
                depth = 6,
                className = "android.widget.TextView"
            ),
            TextBoundingBlock(
                text = "दोनों मिलकर उस काम को कितने दिन में पूरा करेंगे?",
                bounds = Rect(60, 332, 880, 380),
                depth = 6,
                className = "android.widget.TextView"
            )
        )

        val detected = ContextAwareTextDetector.detectContextAtPoint(300, 290, wordProblemBlocks)
        assertNotNull(detected)
        assertEquals(TextRecognitionScope.MATH, detected!!.scope)
        assertEquals(3, detected.lineCount)
        val match = SmartLensMathExtractor.extractBestSolvable(detected.text, "hi")
        assertNotNull("Merged 3-line Hindi work-time word problem must solve", match)
        assertTrue("Expected 6 days, got ${match!!.finalAnswer}", match.finalAnswer.contains("6"))
    }

    @Test
    fun videoCase_chromeQuizMcqBulletNeverTurnsIntoMultiplyAndSolvesBodmasTo19() {
        // Exact Chrome AI Overview quiz layout from user's screen recording
        val chromeBlocks = listOf(
            TextBoundingBlock("1. Arithmetic (Order of Operations)", Rect(50, 340, 820, 388), depth = 6, className = "android.widget.TextView"),
            TextBoundingBlock("What is the value of 12 + 24 ÷ 4 × 2 - 5?", Rect(50, 398, 920, 446), depth = 6, className = "android.widget.TextView"),
            TextBoundingBlock("• A) 19", Rect(80, 466, 260, 512), depth = 6, className = "android.widget.TextView"),
            TextBoundingBlock("• B) 13", Rect(80, 526, 260, 572), depth = 6, className = "android.widget.TextView"),
            TextBoundingBlock("• C) 10", Rect(80, 586, 260, 632), depth = 6, className = "android.widget.TextView"),
            TextBoundingBlock("• D) 21", Rect(80, 646, 260, 692), depth = 6, className = "android.widget.TextView")
        )

        val detected = ContextAwareTextDetector.detectContextAtPoint(440, 420, chromeBlocks)
        assertNotNull(detected)
        assertEquals(TextRecognitionScope.MATH, detected!!.scope)
        assertEquals("12 + 24 / 4 * 2 - 5", detected.text)
        assertFalse("Must NEVER bleed MCQ option A) 19", detected.text.contains("A)"))
        assertFalse("Must NEVER contain stray '?'", detected.text.contains("?"))

        val solved = SmartLensMathExtractor.extractBestSolvable(detected.text, "en")
        assertNotNull(solved)
        assertEquals("19", solved!!.finalAnswer)

        // Even if glued in a single string or OCR crop with "• A) 19" or "* A) 19", must strip MCQ & solve to 19
        val gluedRaw = "What is the value of 12 + 24 ÷ 4 × 2 - 5? • A) 19 • B) 13"
        assertEquals("12 + 24 / 4 * 2 - 5", EquationNormalizer.normalize(gluedRaw))
        val gluedSolved = SmartLensMathExtractor.extractBestSolvable(gluedRaw, "en")
        assertNotNull(gluedSolved)
        assertEquals("19", gluedSolved!!.finalAnswer)

        val ocrBlock = """
            1. Arithmetic (Order of Operations)
            What is the value of 12 + 24 ÷ 4 × 2 - 5?
            • A) 19
            • B) 13
        """.trimIndent()
        val ocrCandidate = SmartLensAccessibilityService.selectBestOcrMathCandidate(ocrBlock)
        assertEquals("12 + 24 / 4 * 2 - 5", ocrCandidate)

        // Even pre-corrupted string from previous bug ("12 + 24 / 4 * 2 - 5? * A) 19") recovers cleanly to 19!
        val corruptedSolved = SmartLensMathExtractor.extractBestSolvable("12 + 24 / 4 * 2 - 5? * A) 19", "en")
        assertNotNull(corruptedSolved)
        assertEquals("19", corruptedSolved!!.finalAnswer)
    }

    @Test
    fun videoCase_question2WordProblemDoesNotMergeMcqOptions() {
        val q2Blocks = listOf(
            TextBoundingBlock("2. Percentages", Rect(50, 720, 420, 764), depth = 6, className = "android.widget.TextView"),
            TextBoundingBlock("A jacket originally costs ₹2,500. It goes on sale for 20% off, and then", Rect(50, 774, 980, 818), depth = 6, className = "android.widget.TextView"),
            TextBoundingBlock("10% off the sale price. What is the final price?", Rect(50, 826, 860, 870), depth = 6, className = "android.widget.TextView"),
            TextBoundingBlock("• A) ₹1,750", Rect(80, 886, 300, 930), depth = 6, className = "android.widget.TextView"),
            TextBoundingBlock("• B) ₹1,800", Rect(80, 944, 300, 988), depth = 6, className = "android.widget.TextView")
        )

        val detected = ContextAwareTextDetector.detectContextAtPoint(300, 800, q2Blocks)
        assertNotNull(detected)
        assertTrue(detected!!.text.contains("2,500"))
        assertTrue(detected.text.contains("final price?"))
        assertFalse("Must NOT merge MCQ option A) ₹1,750", detected.text.contains("1,750"))
        assertFalse("Must NOT merge MCQ option B) ₹1,800", detected.text.contains("1,800"))
    }

    @Test
    fun videoCase_hudUsesExplicitWidthSoFullBodmasEquationNeverCollapses() {
        val owm = com.sigmamath.solver.lens.OverlayWindowManager(context)
        val lp = owm.createHudLayoutParams(540, 600, isFlippedBelow = false)
        assertTrue(
            "HUD LayoutParams must use explicit positive width (not WRAP_CONTENT) to avoid TextView width collapse",
            lp.width >= owm.dpToPx(200f)
        )

        val hud = FloatingDragHudTooltipView(context).apply { setLanguage(false) }
        hud.show()
        hud.updateDetectedContext("12 + 24 / 4 * 2 - 5", TextRecognitionScope.MATH, "19")
        assertTrue(hud.getDisplayedPreviewText().contains("12 + 24 / 4 × 2 - 5"))
        assertEquals("= 19", hud.getDisplayedAnswerPreview())
        hud.cancelImmediate()
    }
}
