package com.sigmamath.solver

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.sigmamath.solver.core.audio.AudioTutorEngine
import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.lens.FloatingVoiceRecognizer
import com.sigmamath.solver.lens.Graph2DMode
import com.sigmamath.solver.lens.InkLayoutElement
import com.sigmamath.solver.lens.InkStrokeData
import com.sigmamath.solver.lens.MathDigitalInkHelper
import com.sigmamath.solver.lens.MathGraphEngineCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

/**
 * Unit tests verifying upgrades across:
 * 5. Unified 2D Graph Engine (Explicit y=f(x), Marching Squares implicit curves, Polar r(theta) curves)
 * 6. Digital Ink Scratchpad (multi-fraction 2D layout decomposition & offline geometric symbol classifier)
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
    // 6. Digital Ink Multi-Fraction & Offline Geometric Classifier Tests
    // -------------------------------------------------------------------------

    private fun stroke(vararg pts: Pair<Float, Float>): InkStrokeData {
        val offsets = pts.map { Offset(it.first, it.second) }
        val times = pts.indices.map { it * 15L }
        return InkStrokeData(offsets, times, Color.Cyan, 7f)
    }

    @Test
    fun digitalInk_decomposesMultipleFractionsSideBySideWithOperatorAndEquals() {
        // Layout on 800x400 canvas: (1/2) + (3/4) = 5
        val num1 = stroke(100f to 110f, 100f to 150f)             // "1"
        val bar1 = stroke(60f to 180f, 150f to 182f)              // fraction bar 1 (w=90)
        val den1 = stroke(95f to 210f, 115f to 250f)              // "2"

        val plusH = stroke(200f to 180f, 240f to 180f)            // "+" horiz
        val plusV = stroke(220f to 160f, 220f to 200f)            // "+" vert

        val num2 = stroke(320f to 110f, 340f to 150f)             // "3"
        val bar2 = stroke(280f to 180f, 370f to 181f)             // fraction bar 2 (w=90)
        val den2 = stroke(320f to 210f, 340f to 250f)             // "4"

        val eqTop = stroke(420f to 170f, 470f to 170f)            // "=" top bar (NOT a fraction bar!)
        val eqBot = stroke(420f to 192f, 470f to 192f)            // "=" bottom bar
        val rhs = stroke(520f to 155f, 540f to 205f)              // "5"

        val layout = MathDigitalInkHelper.decomposeMultiFractionLayout(
            strokes = listOf(num1, bar1, den1, plusH, plusV, num2, bar2, den2, eqTop, eqBot, rhs),
            canvasWidth = 800f,
            canvasHeight = 400f
        )

        val fractions = layout.filterIsInstance<InkLayoutElement.Fraction>()
        assertEquals("Should detect BOTH fraction bars (not just firstOrNull)", 2, fractions.size)
        assertEquals("Should order left-to-right: Fraction1, Inline(+), Fraction2, Inline(= 5)", 4, layout.size)
        assertTrue(layout[0] is InkLayoutElement.Fraction)
        assertTrue(layout[1] is InkLayoutElement.InlineCluster)
        assertTrue(layout[2] is InkLayoutElement.Fraction)
        assertTrue(layout[3] is InkLayoutElement.InlineCluster)

        // Verify middle inline cluster classifies directly as "+" offline!
        val midCluster = (layout[1] as InkLayoutElement.InlineCluster).strokes
        assertEquals("+", MathDigitalInkHelper.classifyOfflineMathCluster(midCluster))
    }

    @Test
    fun digitalInk_offlineGeometricClassifierRecognizesCoreMathSymbols() {
        val minus = listOf(stroke(100f to 150f, 160f to 152f))
        assertEquals("-", MathDigitalInkHelper.classifyOfflineMathCluster(minus))

        val equals = listOf(
            stroke(100f to 140f, 160f to 141f),
            stroke(100f to 162f, 160f to 163f)
        )
        assertEquals("=", MathDigitalInkHelper.classifyOfflineMathCluster(equals))

        val radical = listOf(
            stroke(
                100f to 160f,
                112f to 156f,
                124f to 205f,
                140f to 112f,
                175f to 112f,
                210f to 113f
            )
        )
        assertEquals("√", MathDigitalInkHelper.classifyOfflineMathCluster(radical))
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
