package com.sigmamath.solver

import com.sigmamath.solver.core.audio.AudioTutorEngine
import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.data.engine.SymbolicMathHelper
import com.sigmamath.solver.data.local.CategoryMastery
import com.sigmamath.solver.data.local.RevisionProgressSummary
import com.sigmamath.solver.data.repository.FormulaRepository
import com.sigmamath.solver.lens.FloatingVoiceRecognizer
import com.sigmamath.solver.lens.InputIntelligenceManager
import com.sigmamath.solver.lens.SmartLensAccessibilityService
import com.sigmamath.solver.ui.components.UnitCategory
import com.sigmamath.solver.ui.components.UnitConversionEngine
import com.sigmamath.solver.widget.DailyFormulaWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditUpgradesTest {

    @Test
    fun unitConversionEngine_convertsAnglesAccurately() {
        val units = UnitConversionEngine.unitsFor(UnitCategory.ANGLE)
        val deg = units.first { it.id == "deg" }
        val rad = units.first { it.id == "rad" }

        val radians = UnitConversionEngine.convert(UnitCategory.ANGLE, 180.0, deg, rad)
        assertEquals(Math.PI, radians, 1e-6)

        val degrees = UnitConversionEngine.convert(UnitCategory.ANGLE, Math.PI / 2.0, rad, deg)
        assertEquals(90.0, degrees, 1e-6)
    }

    @Test
    fun unitConversionEngine_convertsTemperaturesAccurately() {
        val units = UnitConversionEngine.unitsFor(UnitCategory.TEMPERATURE)
        val c = units.first { it.id == "c" }
        val f = units.first { it.id == "f" }
        val k = units.first { it.id == "k" }

        assertEquals(32.0, UnitConversionEngine.convert(UnitCategory.TEMPERATURE, 0.0, c, f), 1e-6)
        assertEquals(100.0, UnitConversionEngine.convert(UnitCategory.TEMPERATURE, 212.0, f, c), 1e-6)
        assertEquals(273.15, UnitConversionEngine.convert(UnitCategory.TEMPERATURE, 0.0, c, k), 1e-6)
        assertEquals(25.0, UnitConversionEngine.convert(UnitCategory.TEMPERATURE, 298.15, k, c), 1e-6)
    }

    @Test
    fun unitConversionEngine_convertsLengthAreaMassSpeed() {
        val lengths = UnitConversionEngine.unitsFor(UnitCategory.LENGTH)
        assertEquals(
            1000.0,
            UnitConversionEngine.convert(
                UnitCategory.LENGTH,
                1.0,
                lengths.first { it.id == "km" },
                lengths.first { it.id == "m" }
            ),
            1e-6
        )

        val areas = UnitConversionEngine.unitsFor(UnitCategory.AREA)
        assertEquals(
            10_000.0,
            UnitConversionEngine.convert(
                UnitCategory.AREA,
                1.0,
                areas.first { it.id == "ha" },
                areas.first { it.id == "m2" }
            ),
            1e-6
        )

        val speeds = UnitConversionEngine.unitsFor(UnitCategory.SPEED)
        assertEquals(
            10.0,
            UnitConversionEngine.convert(
                UnitCategory.SPEED,
                36.0,
                speeds.first { it.id == "kmh" },
                speeds.first { it.id == "mps" }
            ),
            1e-6
        )

        assertEquals("0", UnitConversionEngine.formatConverted(-0.0))
        assertEquals("—", UnitConversionEngine.formatConverted(Double.NaN))
        assertTrue(UnitConversionEngine.examConstants.size >= 10)
    }

    @Test
    fun revisionProgressSummary_ranksWeakCategoriesLowestAccuracyFirst() {
        val summary = RevisionProgressSummary(
            dailyStreak = 4,
            totalMasteredCards = 12,
            totalQuizCorrect = 7,
            totalQuizAttempted = 10,
            categoryStats = listOf(
                CategoryMastery(category = "Algebra", correct = 9, attempted = 10),        // 90% (strong - excluded)
                CategoryMastery(category = "Calculus", correct = 2, attempted = 5),        // 40% (weakest)
                CategoryMastery(category = "Trigonometry", correct = 3, attempted = 5),    // 60%
                CategoryMastery(category = "Geometry", correct = 4, attempted = 5),        // 80%
                CategoryMastery(category = "Probability", correct = 1, attempted = 2)      // 50%
            )
        )

        assertEquals(70, summary.overallQuizAccuracy)
        val weak = summary.weakCategories
        assertEquals(3, weak.size)
        assertEquals("Calculus", weak[0].category)
        assertEquals("Probability", weak[1].category)
        assertEquals("Trigonometry", weak[2].category)
    }

    @Test
    fun dailyFormulaWidget_rotatesDeterministicallyAndSafely() {
        val total = FormulaRepository.formulas.size
        assertTrue(total > 5)

        val f1 = DailyFormulaWidgetProvider.pickDailyFormula(epochDay = 20000L, offset = 0)
        val f2 = DailyFormulaWidgetProvider.pickDailyFormula(epochDay = 20000L, offset = 1)
        val fWrap = DailyFormulaWidgetProvider.pickDailyFormula(epochDay = 20000L, offset = total)
        val fNegative = DailyFormulaWidgetProvider.pickDailyFormula(epochDay = -5L, offset = -17)

        assertNotEquals(f1.id, f2.id)
        assertEquals(f1.id, fWrap.id)
        assertTrue(fNegative.formula.isNotBlank())
    }

    @Test
    fun symbolicMathHelper_parsesScientificNotationWithoutBreakingEulerE() {
        val planckProduct = SymbolicMathHelper.evaluateArithmeticStrict("6.626e-34 * 1e34")
        assertNotNull(planckProduct)
        assertEquals(6.626, planckProduct!!, 1e-6)

        val avogadroRatio = SymbolicMathHelper.evaluateArithmeticStrict("6.022e23 / 1e23")
        assertNotNull(avogadroRatio)
        assertEquals(6.022, avogadroRatio!!, 1e-6)

        val upperExp = SymbolicMathHelper.evaluateArithmeticStrict("1.5E+2 + 50")
        assertNotNull(upperExp)
        assertEquals(200.0, upperExp!!, 1e-6)

        val eulerDouble = SymbolicMathHelper.evaluateArithmeticStrict("2e")
        assertNotNull(eulerDouble)
        assertEquals(2.0 * Math.E, eulerDouble!!, 1e-6)

        val eulerSquared = SymbolicMathHelper.evaluateArithmeticStrict("e^2")
        assertNotNull(eulerSquared)
        assertEquals(Math.E * Math.E, eulerSquared!!, 1e-6)

        val engineResult = SmartMathEngine.solveOrNull("6.626e-34 * 1e34", language = "en")
        assertNotNull(engineResult)
        assertTrue(engineResult!!.finalAnswer.contains("6.626"))

        // Standalone exam constants and tiny unit conversions must not collapse to 0 or misparse Euler e
        val planckStandalone = SmartMathEngine.solveOrNull("6.626e-34", language = "en")
        assertNotNull(planckStandalone)
        assertEquals("6.626e-34", planckStandalone!!.finalAnswer)

        val avogadroStandalone = SmartMathEngine.solveOrNull("6.022e23", language = "en")
        assertNotNull(avogadroStandalone)
        assertEquals("6.022e23", avogadroStandalone!!.finalAnswer)

        val microUnit = SmartMathEngine.solveOrNull("1.000000e-06", language = "en")
        assertNotNull(microUnit)
        assertEquals("1e-6", microUnit!!.finalAnswer)

        // Division by tiny physical constants (e/m ratio) must work without hitting zero-divisor threshold
        val chargeToMass = SymbolicMathHelper.evaluateArithmeticStrict("1.602e-19 / 9.109e-31")
        assertNotNull(chargeToMass)
        assertEquals(1.7587e11, chargeToMass!!, 1e8)
    }

    @Test
    fun revisionProgressTracker_deduplicatesMasteredFlashcardIds() {
        var mastered = emptySet<String>()
        mastered = com.sigmamath.solver.data.local.RevisionProgressTracker.mergeMasteredFormulaId(mastered, "alg_1")
        mastered = com.sigmamath.solver.data.local.RevisionProgressTracker.mergeMasteredFormulaId(mastered, "alg_1")
        mastered = com.sigmamath.solver.data.local.RevisionProgressTracker.mergeMasteredFormulaId(mastered, "  alg_1 ")
        mastered = com.sigmamath.solver.data.local.RevisionProgressTracker.mergeMasteredFormulaId(mastered, "calc_2")
        mastered = com.sigmamath.solver.data.local.RevisionProgressTracker.mergeMasteredFormulaId(mastered, "   ")
        assertEquals(setOf("alg_1", "calc_2"), mastered)
    }

    @Test
    fun sensitiveAppManager_protectsChatGptBankingSystemDialogsAndAllowsStudyApps() {
        val shield = InputIntelligenceManager.SensitiveAppManager
        assertTrue(shield.isSensitivePackage("com.openai.chatgpt"))
        assertTrue(shield.isSensitivePackage("com.android.permissioncontroller"))
        assertTrue(shield.isSensitivePackage("com.google.android.packageinstaller"))
        assertTrue(shield.isSensitivePackage("com.msf.kbank.mobile"))
        assertTrue(shield.isSensitivePackage("com.digilocker.android"))
        assertTrue(shield.isSensitivePackage("com.sbi.lotusintouch"))

        assertTrue(shield.isTransientSystemPackage("com.android.systemui"))
        assertTrue(shield.isTransientSystemPackage("com.google.android.inputmethod.latin"))
        assertFalse(shield.isTransientSystemPackage("com.openai.chatgpt"))

        assertFalse(shield.isSensitivePackage("com.mp.hamareshikshak"))
        assertFalse(shield.isSensitivePackage("com.pariksha.prep"))
        assertFalse(shield.isSensitivePackage("com.google.android.youtube"))
        assertFalse(shield.isSensitivePackage("com.android.chrome"))
        assertFalse(shield.isSensitivePackage("com.sigmamath.solver"))
    }

    @Test
    fun floatingVoiceRecognizer_normalizesHindiDevanagariMathKeywordsWithUnicodeBoundaries() {
        val sqrtExpr = FloatingVoiceRecognizer.normalizeVoiceMathInput("वर्गमूल 16")
        assertTrue("Expected sqrt(16), got: $sqrtExpr", sqrtExpr.contains("sqrt(16)"))

        val powerExpr = FloatingVoiceRecognizer.normalizeVoiceMathInput("2 की घात 3")
        assertTrue("Expected 2 ^ 3 or 2^3, got: $powerExpr", powerExpr.replace(" ", "") == "2^3")

        val percentOf = FloatingVoiceRecognizer.normalizeVoiceMathInput("50 प्रतिशत का 20")
        assertTrue("Expected percentage expression, got: $percentOf", percentOf.contains("%") && percentOf.contains("*"))
    }

    @Test
    fun audioTutorEngine_speaksLatexFractionsClearlyInHindiAndEnglish() {
        val hiSpeech = AudioTutorEngine.formatSpeechText("\\frac{3}{4} + x", isHi = true)
        assertTrue("Expected Hindi fraction speech, got: $hiSpeech", hiSpeech.contains("3 बटा 4"))

        val enSpeech = AudioTutorEngine.formatSpeechText("\\frac{3}{4} + x", isHi = false)
        assertTrue("Expected English fraction speech, got: $enSpeech", enSpeech.contains("3 over 4"))
    }

    @Test
    fun screenScanCandidateRanker_rejectsNoiseAndRanksRealMathEquations() {
        assertTrue(SmartLensAccessibilityService.isTrivialScreenNoise("20% off"))
        assertTrue(SmartLensAccessibilityService.isTrivialScreenNoise("1/5"))
        assertTrue(SmartLensAccessibilityService.isTrivialScreenNoise("2024 - 2025"))
        assertFalse(SmartLensAccessibilityService.isTrivialScreenNoise("2x + 5 = 15"))

        val ranked = SmartLensAccessibilityService.collectRankedScreenScanCandidates(
            listOf(
                "20% off",
                "1/5",
                "2024 - 2025",
                "2x + 5 = 15",
                "3^2 + 4^2"
            )
        )
        assertTrue("Expected solvable equation 2x + 5 = 15 in $ranked", ranked.any { it.replace(" ", "") == "2x+5=15" })
        assertTrue("Expected 3^2 + 4^2 in $ranked", ranked.any { it.replace(" ", "") == "3^2+4^2" })
        assertFalse("Noise 20% off should be excluded from $ranked", ranked.any { it.contains("off", ignoreCase = true) })
        assertFalse("Pagination 1/5 should be excluded from $ranked", ranked.any { it.trim() == "1/5" })
    }

    @Test
    fun scientificSmartKeypad_smartParenthesisOpensAndClosesContextually() {
        assertEquals("(", com.sigmamath.solver.ui.components.smartParenthesisFor(""))
        assertEquals("(", com.sigmamath.solver.ui.components.smartParenthesisFor("2 + "))
        assertEquals(")", com.sigmamath.solver.ui.components.smartParenthesisFor("(2 + 3"))
        assertEquals(")", com.sigmamath.solver.ui.components.smartParenthesisFor("sin(x"))
        assertEquals("(", com.sigmamath.solver.ui.components.smartParenthesisFor("sin("))
        assertEquals("(", com.sigmamath.solver.ui.components.smartParenthesisFor("(2 + 3)"))
        assertEquals("(", com.sigmamath.solver.ui.components.smartParenthesisFor("(x + 1) * ("))
        assertEquals(")", com.sigmamath.solver.ui.components.smartParenthesisFor("(x + 1) * (x - 2"))
    }
}
