package com.sigmamath.solver

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.sigmamath.solver.core.util.HistoryBackupManager
import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.data.local.AppDatabase
import com.sigmamath.solver.data.local.ProblemEntity
import com.sigmamath.solver.widget.DailyFormulaWidgetProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regression test suite verifying the core audit bug fixes and security hardening:
 * 1. Engine config key isolation (prevents Room/Hub cache poisoning across DEG/RAD, precision, format).
 * 2. HistoryBackupManager engineConfig persistence & legacy JSON backward compatibility.
 * 3. Room AppDatabase MIGRATION_8_9 presence in ALL_MIGRATIONS.
 * 4. DailyFormulaWidgetProvider lightweight preference lookup & install-scoped action token guard.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuditBugFixRegressionTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        SmartMathEngine.updateConfig(
            angleUnit = "DEG",
            decimalPrecision = 4,
            answerFormat = "FRACTION"
        )
    }

    @After
    fun tearDown() {
        SmartMathEngine.updateConfig(
            angleUnit = "DEG",
            decimalPrecision = 4,
            answerFormat = "FRACTION"
        )
    }

    @Test
    fun smartMathEngine_configKeyTracksAnglePrecisionAndFormatAndDistinguishesSin30() {
        SmartMathEngine.updateConfig(angleUnit = "DEG", decimalPrecision = 4, answerFormat = "FRACTION")
        val degKey = SmartMathEngine.currentConfigKey()
        val degSolution = SmartMathEngine.solve("sin(30)", "en")

        SmartMathEngine.updateConfig(angleUnit = "RAD", decimalPrecision = 4, answerFormat = "FRACTION")
        val radKey = SmartMathEngine.currentConfigKey()
        val radSolution = SmartMathEngine.solve("sin(30)", "en")

        SmartMathEngine.updateConfig(angleUnit = "DEG", decimalPrecision = 2, answerFormat = "DECIMAL")
        val dec2Key = SmartMathEngine.currentConfigKey()

        assertNotEquals("DEG and RAD must produce distinct cache config keys", degKey, radKey)
        assertNotEquals("Precision/format changes must produce distinct cache config keys", degKey, dec2Key)
        assertEquals("DEG|4|FRACTION", degKey)
        assertEquals("RAD|4|FRACTION", radKey)
        assertEquals("DEG|2|DECIMAL", dec2Key)
        assertNotEquals("sin(30) in DEG and RAD must produce different answers", degSolution.finalAnswer, radSolution.finalAnswer)
        assertTrue(
            "Expected DEG sin(30) to equal 0.5 or 1/2, got ${degSolution.finalAnswer}",
            degSolution.finalAnswer.contains("0.5") || degSolution.finalAnswer.contains("1/2")
        )
    }

    @Test
    fun historyBackupManager_roundTripsEngineConfigAndDefaultsLegacyJson() {
        val radEntity = ProblemEntity(
            equation = "sin(30)",
            category = "Trigonometry",
            finalAnswer = "-0.9880",
            approach = "Radian evaluation",
            stepsRaw = "[]",
            timestamp = 1_700_000_000_000L,
            isFavorite = true,
            language = "en",
            engineConfig = "RAD|4|DECIMAL"
        )

        val json = HistoryBackupManager.exportToJson(listOf(radEntity))
        val parsed = HistoryBackupManager.parseBackupJson(json)

        assertEquals(1, parsed.problems.size)
        assertEquals("RAD|4|DECIMAL", parsed.problems.first().engineConfig)

        val legacyJson = """
            {
              "app": "SigmaMath",
              "schemaVersion": 1,
              "exportedAt": 1700000000000,
              "problems": [
                {
                  "equation": "2x + 4 = 10",
                  "category": "Algebra",
                  "finalAnswer": "x = 3",
                  "approach": "Linear equation",
                  "stepsRaw": "[]",
                  "timestamp": 1700000000000
                }
              ]
            }
        """.trimIndent()
        val parsedLegacy = HistoryBackupManager.parseBackupJson(legacyJson)
        assertEquals(1, parsedLegacy.problems.size)
        assertEquals("DEG|4|FRACTION", parsedLegacy.problems.first().engineConfig)
    }

    @Test
    fun appDatabase_includesMigration8To9() {
        val migration = AppDatabase.ALL_MIGRATIONS.firstOrNull {
            it.startVersion == 8 && it.endVersion == 9
        }
        assertTrue("MIGRATION_8_9 must be registered in AppDatabase.ALL_MIGRATIONS", migration != null)
    }

    @Test
    fun dailyFormulaWidget_readsAppLanguageDirectlyAndGuardsNextActionWithToken() {
        val appPrefs = context.getSharedPreferences("sigmamath_prefs", Context.MODE_PRIVATE)
        appPrefs.edit().clear().putString("app_language", "hi").commit()
        assertTrue(DailyFormulaWidgetProvider.resolveWidgetLanguageIsHindi(context))

        appPrefs.edit().clear().putString("app_language", "en").commit()
        assertFalse(DailyFormulaWidgetProvider.resolveWidgetLanguageIsHindi(context))

        appPrefs.edit().clear().putString("pref_language", "hi").commit()
        assertTrue(DailyFormulaWidgetProvider.resolveWidgetLanguageIsHindi(context))

        val token1 = DailyFormulaWidgetProvider.getOrCreateWidgetToken(context)
        val token2 = DailyFormulaWidgetProvider.getOrCreateWidgetToken(context)
        assertTrue(token1.isNotBlank())
        assertEquals("Widget token must remain stable across reads", token1, token2)

        // Forged broadcast without valid token must NOT mutate formula_offset
        val widgetPrefs = context.getSharedPreferences("sigmamath_daily_formula_widget", Context.MODE_PRIVATE)
        widgetPrefs.edit().putInt("formula_offset", 0).commit()

        val receiver = DailyFormulaWidgetProvider()
        val forgedIntent = Intent(DailyFormulaWidgetProvider.ACTION_NEXT_FORMULA).apply {
            putExtra(DailyFormulaWidgetProvider.EXTRA_WIDGET_TOKEN, "forged-token")
        }
        receiver.onReceive(context, forgedIntent)
        assertEquals(0, widgetPrefs.getInt("formula_offset", 0))
    }
}
