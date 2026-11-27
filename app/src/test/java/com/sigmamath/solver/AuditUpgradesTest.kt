package com.sigmamath.solver

import com.sigmamath.solver.data.local.CategoryMastery
import com.sigmamath.solver.data.local.RevisionProgressSummary
import com.sigmamath.solver.data.repository.FormulaRepository
import com.sigmamath.solver.ui.components.UnitCategory
import com.sigmamath.solver.ui.components.UnitConversionEngine
import com.sigmamath.solver.widget.DailyFormulaWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
    fun sensitiveAppManager_shieldsChatGptAndGovtTeacherAppsWithoutFalsePositives() {
        val mgr = com.sigmamath.solver.lens.InputIntelligenceManager.SensitiveAppManager
        assertTrue(mgr.isSensitivePackage("com.openai.chatgpt"))
        assertTrue(mgr.isSensitivePackage("in.gov.mp.hamareshikshak"))
        assertTrue(mgr.isSensitivePackage("com.eshikshakosh.bihar"))
        assertTrue(mgr.isSensitivePackage("in.gov.diksha.app"))
        assertTrue(mgr.isSensitivePackage("com.phonepe.app"))

        // Regular learning apps must remain enabled for Smart Lens
        assertTrue(!mgr.isSensitivePackage("com.google.android.youtube"))
        assertTrue(!mgr.isSensitivePackage("com.whatsapp"))
        assertTrue(!mgr.isSensitivePackage("com.android.chrome"))

        // Keyboards & SystemUI are transient and must not drop an active shield
        assertTrue(mgr.isTransientSystemPackage("com.android.systemui"))
        assertTrue(mgr.isTransientSystemPackage("com.google.android.inputmethod.latin"))
        assertTrue(!mgr.isTransientSystemPackage("com.google.android.youtube"))
    }
}
