package com.sigmamath.solver

import com.sigmamath.solver.core.audio.AudioTutorEngine
import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.lens.FloatingVoiceRecognizer
import com.sigmamath.solver.lens.Graph2DMode
import com.sigmamath.solver.lens.MathGraphEngineCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

/**
 * Unit tests verifying upgrades across:
 * 5. Unified 2D Graph Engine (Explicit y=f(x), Marching Squares implicit curves, Polar r(theta) curves)
 * 7. Voice Input & Audio Tutor (English/Hindi number-word normalizer & word-level TTS Pause/Resume)
 */
class GraphInkVoiceAudioUpgradeTest {

    // -------------------------------------------------------------------------
    // 5. Unified 2D Graph Engine Tests
    // -------------------------------------------------------------------------

    @Test
    fun graph2D_explicitAstFormulasEvaluateAccurately() {
        val quad = MathGraphEngineCore.compile2DGraph("y = x^2 - 4")
        assertEquals(Graph2DMode.EXPLICIT_Y_FX, quad.mode)
        assertEquals(0.0, MathGraphEngineCore.evaluateExplicit(quad, 2.0), 1e-6)
        assertEquals(-4.0, MathGraphEngineCore.evaluateExplicit(quad, 0.0), 1e-6)

        val trig = MathGraphEngineCore.compile2DGraph("sin(x) + cos(x)")
        assertEquals(Graph2DMode.EXPLICIT_Y_FX, trig.mode)
        assertEquals(1.0, MathGraphEngineCore.evaluateExplicit(trig, PI / 2.0), 1e-6)
        assertEquals(1.0, MathGraphEngineCore.evaluateExplicit(trig, 0.0), 1e-6)
    }

    @Test
    fun graph2D_invalidExpressionReportsInvalidModeInsteadOfSilentFallback() {
        val compiled = MathGraphEngineCore.compile2DGraph("@@@invalid+++")
        assertEquals(Graph2DMode.INVALID, compiled.mode)
        assertTrue(MathGraphEngineCore.evaluateExplicit(compiled, 1.0).isNaN())
    }

    @Test
    fun graph2D_implicitCircleAndEllipseProduceAccurateMarchingSquaresContours() {
        val circle = MathGraphEngineCore.compile2DGraph("x^2 + y^2 = 25")
        assertEquals(Graph2DMode.IMPLICIT_FXY_ZERO, circle.mode)

        val circleSegments = MathGraphEngineCore.extractImplicitSegments(
            compiled = circle,
            minX = -6.0, maxX = 6.0, minY = -6.0, maxY = 6.0,
            gridCols = 48, gridRows = 48
        )
        assertTrue("Circle x^2 + y^2 = 25 should generate contour segments", circleSegments.size >= 40)
        // Every contour vertex must lie tightly on x^2 + y^2 = 25
        for (seg in circleSegments) {
            val rSq1 = seg.x1 * seg.x1 + seg.y1 * seg.y1
            val rSq2 = seg.x2 * seg.x2 + seg.y2 * seg.y2
            assertTrue("Expected x1^2+y1^2 ≈ 25, got $rSq1", abs(rSq1 - 25f) < 0.7f)
            assertTrue("Expected x2^2+y2^2 ≈ 25, got $rSq2", abs(rSq2 - 25f) < 0.7f)
        }

        val ellipse = MathGraphEngineCore.compile2DGraph("x^2/9 + y^2/4 = 1")
        assertEquals(Graph2DMode.IMPLICIT_FXY_ZERO, ellipse.mode)
        val ellipseSegments = MathGraphEngineCore.extractImplicitSegments(
            compiled = ellipse,
            minX = -4.0, maxX = 4.0, minY = -4.0, maxY = 4.0,
            gridCols = 48, gridRows = 48
        )
        assertTrue("Ellipse should generate contour segments", ellipseSegments.size >= 30)
        for (seg in ellipseSegments) {
            val val1 = (seg.x1 * seg.x1) / 9f + (seg.y1 * seg.y1) / 4f
            assertTrue("Expected ellipse value ≈ 1, got $val1", abs(val1 - 1f) < 0.12f)
        }
    }

    @Test
    fun graph2D_polarCardioidSamplesExpectedKeyPoints() {
        val polar = MathGraphEngineCore.compile2DGraph("r = 2 + 2*cos(theta)")
        assertEquals(Graph2DMode.POLAR_R_THETA, polar.mode)

        val points = MathGraphEngineCore.samplePolarPoints(polar, steps = 360)
        assertEquals(361, points.size)
        // theta = 0 -> r = 4 -> (4, 0)
        val p0 = points[0]!!
        assertEquals(4.0, p0.first, 1e-4)
        assertEquals(0.0, p0.second, 1e-4)
        // theta = pi/2 (index 90) -> r = 2 -> (0, 2)
        val p90 = points[90]!!
        assertEquals(0.0, p90.first, 1e-4)
        assertEquals(2.0, p90.second, 1e-4)
        // theta = pi (index 180) -> r = 0 -> (0, 0)
        val p180 = points[180]!!
        assertEquals(0.0, p180.first, 1e-4)
        assertEquals(0.0, p180.second, 1e-4)
    }

    @Test
    fun graph2D_findsIntersectionsBetweenTwoCurves() {
        val f = MathGraphEngineCore.compile2DGraph("x^2 - 4")
        val g = MathGraphEngineCore.compile2DGraph("x + 2")
        val intersections = MathGraphEngineCore.findIntersections(f, g, minX = -5.0, maxX = 5.0)

        assertEquals("Expected 2 intersections for x^2-4 = x+2", 2, intersections.size)
        assertEquals(-2.0, intersections[0].first, 1e-3)
        assertEquals(0.0, intersections[0].second, 1e-3)
        assertEquals(3.0, intersections[1].first, 1e-3)
        assertEquals(5.0, intersections[1].second, 1e-3)
    }

    @Test
    fun graph2D_computesDefiniteIntegralAccurately() {
        val square = MathGraphEngineCore.compile2DGraph("x^2")
        val areaSquare = MathGraphEngineCore.computeDefiniteIntegral(square, 0.0, 2.0)
        assertEquals(8.0 / 3.0, areaSquare, 1e-4)

        val sine = MathGraphEngineCore.compile2DGraph("sin(x)")
        val areaSine = MathGraphEngineCore.computeDefiniteIntegral(sine, 0.0, PI)
        assertEquals(2.0, areaSine, 1e-4)
    }

    // -------------------------------------------------------------------------
    // 7. Voice Input Number-Word Normalizer & Word-Level Audio Tutor Tests
    // -------------------------------------------------------------------------

    @Test
    fun voiceNormalizer_convertsEnglishNumberWordsAndSolvesCleanly() {
        val eq = FloatingVoiceRecognizer.normalizeVoiceMathInput("two x plus five equals fifteen")
        assertEquals("2 x + 5 = 15", eq)
        val sol = SmartMathEngine.solve(eq, "en")
        assertTrue("Expected x = 5, got ${sol.finalAnswer}", sol.finalAnswer.contains("5"))

        assertEquals("25 + 32", FloatingVoiceRecognizer.normalizeVoiceMathInput("twenty five plus thirty two"))
        assertEquals("144 / 12", FloatingVoiceRecognizer.normalizeVoiceMathInput("one hundred forty four divided by twelve"))
        assertEquals("3.5 * 2", FloatingVoiceRecognizer.normalizeVoiceMathInput("three point five times two"))
    }

    @Test
    fun voiceNormalizer_convertsHindiNumberWordsAndVariablesAndSolvesCleanly() {
        val eqHi = FloatingVoiceRecognizer.normalizeVoiceMathInput("दो एक्स प्लस पांच बराबर पंद्रह")
        assertEquals("2 x + 5 = 15", eqHi)
        val sol = SmartMathEngine.solve(eqHi, "hi")
        assertTrue("Expected x = 5, got ${sol.finalAnswer}", sol.finalAnswer.contains("5"))

        assertEquals("250 - 50", FloatingVoiceRecognizer.normalizeVoiceMathInput("दो सौ पचास माइनस पचास"))
        assertEquals("3.5 * 2", FloatingVoiceRecognizer.normalizeVoiceMathInput("तीन दशमलव पांच गुणा दो"))
        assertEquals("x ^2 - 9 = 0", FloatingVoiceRecognizer.normalizeVoiceMathInput("एक्स स्क्वायर माइनस नौ बराबर शून्य"))
    }

    @Test
    fun audioTutor_wordLevelPauseAndResumeContinuesFromExactWordAcrossMultipleCycles() {
        val sentence = "Step 1: Add five to both sides of the equation to isolate x."

        // Pause 1: onRangeStart reported char 12 ("five") during first playback (baseOffset = 0)
        val (offset1, slice1) = AudioTutorEngine.computeResumeSlice(
            fullText = sentence,
            spokenBaseOffset = 0,
            relativeRangeStart = 12
        )
        assertEquals("five to both sides of the equation to isolate x.", slice1)

        // Pause 2: mid-word position inside "equation" during resumed playback (offset1 + 25 lands inside "equation")
        val eqIndexInSlice = slice1.indexOf("equation") + 3 // mid-word inside "equation"
        val (offset2, slice2) = AudioTutorEngine.computeResumeSlice(
            fullText = sentence,
            spokenBaseOffset = offset1,
            relativeRangeStart = eqIndexInSlice
        )
        assertTrue(offset2 > offset1)
        assertEquals("equation to isolate x.", slice2)

        // Fallback elapsed-time estimator progresses smoothly with rate
        val estChars = AudioTutorEngine.estimateCharOffsetByElapsedMs(sentence, elapsedMs = 2000L, speechRate = 1.0f)
        assertTrue("Expected positive character progress after 2s, got $estChars", estChars in 20..35)
    }
}
