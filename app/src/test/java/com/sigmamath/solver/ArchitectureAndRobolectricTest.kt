package com.sigmamath.solver

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sigmamath.solver.data.local.ProblemEntity
import com.sigmamath.solver.data.model.ErrorType
import com.sigmamath.solver.data.model.MathUiState
import com.sigmamath.solver.di.DefaultAppContainer
import com.sigmamath.solver.domain.exception.ErrorHandler
import com.sigmamath.solver.domain.exception.MathSolverException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArchitectureAndRobolectricTest {

    private lateinit var context: Context
    private lateinit var appContainer: DefaultAppContainer

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        appContainer = DefaultAppContainer(context)
    }

    @Test
    fun testAppContainerSingletonInjection() {
        val db1 = appContainer.database
        val db2 = appContainer.database
        assertSame("AppDatabase must be a singleton in DI container", db1, db2)

        val repo1 = appContainer.mathRepository
        val repo2 = appContainer.mathRepository
        assertSame("MathRepository must be a singleton in DI container", repo1, repo2)

        assertNotNull(appContainer.formulaRepository)
        assertNotNull(appContainer.solveMathUseCase)
        assertNotNull(appContainer.getHistoryUseCase)
        assertNotNull(appContainer.toggleFavoriteUseCase)
    }

    @Test
    fun testRealtimeCachingWithRoomFlow() = runBlocking {
        val dao = appContainer.problemDao
        dao.clearAll()

        val initialHistory = dao.getAllHistoryFlow().first()
        assertTrue("Initial history should be empty", initialHistory.isEmpty())

        val problem = ProblemEntity(
            equation = "3x + 9 = 27",
            category = "Linear Equations",
            finalAnswer = "x = 6",
            approach = "Subtract 9 from both sides and divide by 3",
            stepsRaw = "[]",
            syncStatus = "LOCAL_COMPLETED"
        )
        val id = dao.insertProblem(problem)
        assertTrue("Inserted id should be > 0", id > 0)

        val updatedHistory = dao.getAllHistoryFlow().first()
        assertEquals(1, updatedHistory.size)
        assertEquals("3x + 9 = 27", updatedHistory[0].equation)
        assertEquals("LOCAL_COMPLETED", updatedHistory[0].syncStatus)
        assertFalse(updatedHistory[0].isAiGenerated)
    }

    @Test
    fun testMathUiStateErrorHandling() {
        val errorState = MathUiState.Error(
            message = "Calculation timeout",
            errorType = ErrorType.TIMEOUT,
            retryable = true,
            errorCode = "TIMEOUT"
        )

        assertEquals("Calculation timeout", errorState.message)
        assertEquals(ErrorType.TIMEOUT, errorState.errorType)
        assertTrue(errorState.retryable)
        assertEquals("TIMEOUT", errorState.errorCode)
    }

    @Test
    fun testConsentAndThemePreferencesPersistence() {
        val prefs = appContainer.preferencesManager
        prefs.setTermsAndPrivacyAccepted(true)
        prefs.setThemeMode("light")

        assertTrue("Consent acceptance should persist", prefs.getPreferences().hasAcceptedTermsAndPrivacy)
        assertEquals("light", prefs.getPreferences().themeMode)

        // Invalid theme mode falls back safely to "system"
        prefs.setThemeMode("invalid_mode")
        assertEquals("system", prefs.getPreferences().themeMode)
    }

    @Test
    fun testLoggerSanitization() {
        val rawLog = "User test@example.com used key AIzaSyD9x8c7V6b5N4m3L2k1J0h9G8f7E6d5C4b with Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9"
        val cleanLog = com.sigmamath.solver.core.util.Logger.sanitize(rawLog)
        assertFalse("API key must be redacted", cleanLog.contains("AIzaSyD9x8c7V6b5N4m3L2k1J0h9G8f7E6d5C4b"))
        assertFalse("Email must be redacted", cleanLog.contains("test@example.com"))
        assertTrue("Redacted placeholder should be present", cleanLog.contains("[EMAIL_REDACTED]"))
        assertTrue("Redacted API key placeholder should be present", cleanLog.contains("AIzaSy...[REDACTED]"))
    }

    @Test
    fun testUnsupportedExpressionLocalizedMessage() {
        val ex = MathSolverException.ComputationException.UnsupportedExpressionException()
        val hiMsg = ErrorHandler.getLocalizedMessage(ex, isHindi = true)
        val enMsg = ErrorHandler.getLocalizedMessage(ex, isHindi = false)
        assertTrue("Hindi message should mention ऑफ़लाइन", hiMsg.contains("ऑफ़लाइन"))
        assertTrue("English message should mention offline symbolic engine", enMsg.contains("offline symbolic engine"))
    }

    @Test
    fun testRoomDbCacheHitReturnsCachedSolution() = runBlocking {
        val dao = appContainer.database.problemDao()
        val entity = ProblemEntity(
            equation = "2x + 10 = 20",
            category = "Linear Equations",
            finalAnswer = "x = 5",
            approach = "Subtract 10, divide by 2",
            stepsRaw = "[]",
            language = "hi"
        )
        dao.insertProblem(entity)

        val cached = dao.findLatestByEquation("2x + 10 = 20")
        assertNotNull("Problem should be retrievable by equation", cached)
        assertEquals("x = 5", cached?.finalAnswer)

        val cachedInsensitive = dao.findLatestByEquation("  2X + 10 = 20  ")
        assertNotNull("Lookup must be case-insensitive and whitespace-trimmed", cachedInsensitive)
    }

    @Test
    fun testImageOptimizationUtilEnhancesLowLightAndDetectsNoise() {
        val bitmap = android.graphics.Bitmap.createBitmap(120, 80, android.graphics.Bitmap.Config.ARGB_8888)
        val enhanced = com.sigmamath.solver.core.util.ImageOptimizationUtil.enhanceLowLightAndNotebook(bitmap)
        assertNotNull(enhanced)
        assertEquals(120, enhanced.width)
        assertEquals(80, enhanced.height)

        assertTrue(com.sigmamath.solver.core.util.ImageOptimizationUtil.isLikelyGarbledOcr("a b c d e"))
        assertFalse(com.sigmamath.solver.core.util.ImageOptimizationUtil.isLikelyGarbledOcr("2x + 5 = 15"))
    }

    @Test
    fun testOfflinePreferencesPersistence() {
        val prefsManager = com.sigmamath.solver.data.local.PreferencesManager(context)
        assertTrue("Offline mode must always remain enabled", prefsManager.getPreferences().isOfflineMode)

        prefsManager.setLanguage("hi")
        prefsManager.setSolutionLanguage("hi")
        prefsManager.setThemeMode("dark")

        assertEquals("hi", prefsManager.language.value)
        assertEquals("hi", prefsManager.getPreferences().solutionLanguage)
        assertEquals("dark", prefsManager.getPreferences().themeMode)
        assertTrue(prefsManager.getPreferences().isOfflineMode)
    }

    @Test
    fun testPureOfflineRepositorySolveAndFavorite() = runBlocking {
        val dao = appContainer.problemDao
        dao.clearAll()

        val solution = appContainer.mathRepository.solveAndSave("2*5", "en")
        assertEquals("10", solution.finalAnswer)
        assertFalse("Offline solution must not be marked AI-generated", solution.isAiGenerated)

        val history = dao.getAllHistoryFlow().first()
        assertEquals(1, history.size)
        assertEquals("LOCAL_COMPLETED", history[0].syncStatus)

        appContainer.toggleFavoriteUseCase(history[0].id, history[0].isFavorite)
        val favorites = dao.getFavoriteProblems().first()
        assertEquals(1, favorites.size)
    }

    @Test
    fun testRevisionProgressTrackerDeduplicatesFlashcardsAndIsolatesWeakChapters() {
        val tracker = com.sigmamath.solver.data.local.RevisionProgressTracker
        // Record a missed quiz answer in Algebra -> Algebra should show up as a weak chapter
        tracker.recordQuizAnswer(context, category = "Algebra", isCorrect = false, todayEpochDay = 20500L)
        // Repeatedly tap "Got It" on the same Algebra flashcard 3 times + 1 Calculus card
        tracker.recordFlashcardMastered(context, formulaId = "alg_1", todayEpochDay = 20500L)
        tracker.recordFlashcardMastered(context, formulaId = "alg_1", todayEpochDay = 20500L)
        tracker.recordFlashcardMastered(context, formulaId = "alg_1", todayEpochDay = 20500L)
        tracker.recordFlashcardMastered(context, formulaId = "calc_1", todayEpochDay = 20500L)

        val summary = tracker.refresh(context, todayEpochDay = 20500L)
        assertEquals("Duplicate taps on same card must not inflate count", 2, summary.totalMasteredCards)
        assertEquals(1, summary.totalQuizAttempted)
        assertEquals(0, summary.totalQuizCorrect)
        assertTrue(
            "Flashcard taps must not dilute Quiz weak-chapter accuracy",
            summary.weakCategories.any { it.category == "Algebra" && it.accuracyPercent == 0 }
        )
    }
}
