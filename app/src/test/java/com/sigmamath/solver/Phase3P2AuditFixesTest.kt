package com.sigmamath.solver

import android.content.Context
import android.content.Intent
import com.sigmamath.solver.core.util.HistoryBackupManager
import com.sigmamath.solver.data.model.MathFormula
import com.sigmamath.solver.ui.components.FormulaRevisionEngine
import com.sigmamath.solver.widget.DailyFormulaWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration
import kotlin.random.Random

/**
 * Regression suite for Phase 3 (P2) audit fixes:
 * 1. HistoryBackupManager CSV formula-injection hardening (leading newline/tab/CR) & JSON field sanitization.
 * 2. FormulaRevisionEngine negative maxQuestions guard & duplicate title/formula distractor prevention.
 * 3. DailyFormulaWidgetProvider first-click throttle resilience (elapsedRealtime < 200ms) & burst throttling.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class Phase3P2AuditFixesTest {

    @Test
    fun escapeCsvField_neutralizesLeadingNewlineTabAndCarriageReturnFormulas() {
        val newlineFormula = HistoryBackupManager.escapeCsvField("\n=CMD|' /C calc'!A0")
        assertTrue(newlineFormula.startsWith("\"'"))

        val tabFormula = HistoryBackupManager.escapeCsvField("\t+1+1")
        assertTrue(tabFormula.startsWith("'"))

        val crFormula = HistoryBackupManager.escapeCsvField("\r@SUM(1,2)")
        assertTrue(crFormula.startsWith("\"'"))

        val spaceMinusFormula = HistoryBackupManager.escapeCsvField("   -2+3")
        assertTrue(spaceMinusFormula.startsWith("'"))

        val safeNormal = HistoryBackupManager.escapeCsvField("2x + 5 = 15")
        assertEquals("2x + 5 = 15", safeNormal)
    }

    @Test
    fun parseBackupJson_sanitizesMalformedJsonFieldsTimestampsAndLanguageCodes() {
        val corruptedBackup = """
            {
              "schemaVersion": 2,
              "exportedAt": -50,
              "problems": [
                {
                  "equation": "x + 2 = 5",
                  "finalAnswer": "x = 3",
                  "stepsRaw": "not a json array",
                  "alternativeMethodsRaw": "bad-alt-methods",
                  "graphDataRaw": "not-an-object",
                  "timestamp": -100,
                  "language": "HI-IN",
                  "category": "",
                  "difficulty": ""
                },
                {
                  "equation": "2x = 8",
                  "finalAnswer": "x = 4",
                  "stepsRaw": "[{\"stepNumber\":1}]",
                  "timestamp": 0,
                  "language": "en_US"
                },
                {
                  "equation": "3x = 9",
                  "finalAnswer": "x = 3",
                  "language": ""
                }
              ],
              "customFormulas": [
                {
                  "id": "c1",
                  "title": "My Rule",
                  "formula": "a + b = c",
                  "createdAt": -999
                }
              ]
            }
        """.trimIndent()

        val parsed = HistoryBackupManager.parseBackupJson(corruptedBackup)

        assertTrue(parsed.exportedAt > 0L)
        assertEquals(3, parsed.problems.size)

        val p0 = parsed.problems[0]
        assertEquals("[]", p0.stepsRaw)
        assertNull(p0.alternativeMethodsRaw)
        assertNull(p0.graphDataRaw)
        assertTrue(p0.timestamp > 0L)
        assertEquals("hi", p0.language)
        assertEquals("General", p0.category)
        assertEquals("MEDIUM", p0.difficulty)

        val p1 = parsed.problems[1]
        assertEquals("[{\"stepNumber\":1}]", p1.stepsRaw)
        assertTrue(p1.timestamp > 0L)
        assertEquals("en", p1.language)

        val p2 = parsed.problems[2]
        assertEquals("hi", p2.language)

        assertEquals(1, parsed.customFormulas.size)
        assertTrue(parsed.customFormulas[0].createdAt > 0L)
    }

    @Test
    fun formulaRevisionEngine_handlesNonPositiveMaxQuestionsAndDeduplicatesTitlesAndFormulas() {
        val f1 = MathFormula(
            id = "f1",
            title = "Area of Circle",
            titleHi = "वृत्त का क्षेत्रफल",
            category = "Geometry",
            formula = "A = pi * r^2",
            description = "Circle area",
            descriptionHi = "वृत्त का क्षेत्रफल",
            example = "pi * 5^2"
        )
        val fDuplicateTitle = MathFormula(
            id = "f2",
            title = "area of circle",
            titleHi = "वृत्त क्षेत्रफल (वैकल्पिक)",
            category = "Geometry",
            formula = "A = (pi * d^2) / 4",
            description = "Circle area via diameter",
            descriptionHi = "व्यास से क्षेत्रफल",
            example = "(pi * 10^2) / 4"
        )
        val fDuplicateHiTitle = MathFormula(
            id = "f3",
            title = "Circle Area Formula",
            titleHi = "वृत्त का क्षेत्रफल",
            category = "Geometry",
            formula = "A = 3.14 * r^2",
            description = "Approx",
            descriptionHi = "लगभग",
            example = "3.14 * 5^2"
        )
        val fDistinct1 = MathFormula(
            id = "f4",
            title = "Circumference",
            titleHi = "परिधि",
            category = "Geometry",
            formula = "C = 2 * pi * r",
            description = "Circle circumference",
            descriptionHi = "परिधि",
            example = "2 * pi * 5"
        )
        val fDistinct2 = MathFormula(
            id = "f5",
            title = "Area of Triangle",
            titleHi = "त्रिभुज का क्षेत्रफल",
            category = "Geometry",
            formula = "A = (1/2) * b * h",
            description = "Triangle area",
            descriptionHi = "त्रिभुज",
            example = "0.5 * 4 * 6"
        )

        assertTrue(
            FormulaRevisionEngine.buildQuizQuestions(listOf(f1), listOf(f1), maxQuestions = 0).isEmpty()
        )
        assertTrue(
            FormulaRevisionEngine.buildQuizQuestions(listOf(f1), listOf(f1), maxQuestions = -3).isEmpty()
        )

        val questions = FormulaRevisionEngine.buildQuizQuestions(
            deck = listOf(f1),
            allFormulas = listOf(f1, fDuplicateTitle, fDuplicateHiTitle, fDistinct1, fDistinct2),
            maxQuestions = 5,
            random = Random(42)
        )
        assertEquals(1, questions.size)
        val opts = questions.first().options
        assertEquals(3, opts.size)
        assertEquals(opts.size, opts.map { it.title.trim().lowercase() }.toSet().size)
        assertEquals(opts.size, opts.map { it.titleHi.trim().lowercase() }.toSet().size)
        assertEquals(opts.size, opts.map { it.formula.trim() }.toSet().size)
    }

    @Test
    fun widgetNextClick_worksOnFreshClockAndThrottlesRapidBurst() {
        val context = RuntimeEnvironment.getApplication()
        val widgetPrefs = context.getSharedPreferences("sigmamath_daily_formula_widget", Context.MODE_PRIVATE)
        widgetPrefs.edit().clear().commit()

        val token = DailyFormulaWidgetProvider.getOrCreateWidgetToken(context)
        val receiver = DailyFormulaWidgetProvider()
        val validIntent = Intent(DailyFormulaWidgetProvider.ACTION_NEXT_FORMULA).apply {
            putExtra(DailyFormulaWidgetProvider.EXTRA_WIDGET_TOKEN, token)
        }

        // First click should succeed even at low elapsedRealtime (< 200ms)
        receiver.onReceive(context, validIntent)
        val offsetAfterFirst = widgetPrefs.getInt("formula_offset", 0)
        assertEquals(1, offsetAfterFirst)

        // Immediate second click within 200ms should be throttled
        receiver.onReceive(context, validIntent)
        assertEquals(1, widgetPrefs.getInt("formula_offset", 0))

        // After 250ms, next click should advance again
        ShadowSystemClock.advanceBy(Duration.ofMillis(250))
        receiver.onReceive(context, validIntent)
        assertEquals(2, widgetPrefs.getInt("formula_offset", 0))
    }
}
