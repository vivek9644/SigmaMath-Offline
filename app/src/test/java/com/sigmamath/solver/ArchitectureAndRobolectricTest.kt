package com.sigmamath.solver

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sigmamath.solver.data.local.AppDatabase
import com.sigmamath.solver.data.local.ProblemEntity
import com.sigmamath.solver.data.model.ErrorType
import com.sigmamath.solver.data.model.SolverUiState
import com.sigmamath.solver.di.DefaultAppContainer
import com.sigmamath.solver.lens.OverlayWindowManager
import com.sigmamath.solver.ui.viewmodel.MathViewModel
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

        val initialHistory = dao.getAllProblems().first()
        assertTrue("Initial history should be empty", initialHistory.isEmpty())

        val problem = ProblemEntity(
            equation = "3x + 9 = 27",
            category = "Linear Equations",
            finalAnswer = "x = 6",
            approach = "Subtract 9 from both sides and divide by 3",
            stepsRaw = "[]"
        )
        val id = dao.insertProblem(problem)
        assertTrue("Inserted id should be > 0", id > 0)

        val updatedHistory = dao.getAllProblems().first()
        assertEquals(1, updatedHistory.size)
        assertEquals("3x + 9 = 27", updatedHistory[0].equation)
    }

    @Test
    fun testSolverUiStateErrorHandling() {
        val errorState = SolverUiState.Error(
            message = "Calculation timeout",
            messageHi = "गणना में अधिक समय लगा",
            errorCode = "TIMEOUT",
            isRetryable = true,
            errorType = ErrorType.TIMEOUT
        )

        assertEquals("Calculation timeout", errorState.message)
        assertEquals(ErrorType.TIMEOUT, errorState.errorType)
        assertTrue(errorState.isRetryable)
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
        val rawLog = "User test@example.com triggered local math solver"
        val cleanLog = com.sigmamath.solver.core.util.Logger.sanitize(rawLog)
        assertFalse("Email must be redacted", cleanLog.contains("test@example.com"))
        assertTrue("Redacted placeholder should be present", cleanLog.contains("[EMAIL_REDACTED]"))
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

        val cached = dao.findLatestByEquationAndConfig("2x + 10 = 20", entity.engineConfig)
        assertNotNull("Problem should be retrievable by equation and config", cached)
        assertEquals("x = 5", cached?.finalAnswer)

        val cachedInsensitive = dao.findLatestByEquationAndConfig("  2X + 10 = 20  ", entity.engineConfig)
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

        prefsManager.setLanguage("hi")
        prefsManager.setSolutionLanguage("hi")
        prefsManager.setThemeMode("dark")

        assertEquals("hi", prefsManager.language.value)
        assertEquals("hi", prefsManager.getPreferences().solutionLanguage)
        assertEquals("dark", prefsManager.getPreferences().themeMode)
    }

    @Test
    fun testPureOfflineRepositorySolveAndFavorite() = runBlocking {
        val dao = appContainer.problemDao
        dao.clearAll()

        val solution = appContainer.mathRepository.solveAndSave("2*5", "en")
        assertEquals("10", solution.finalAnswer)

        val history = dao.getAllProblems().first()
        assertEquals(1, history.size)

        appContainer.toggleFavoriteUseCase(history[0].id, history[0].isFavorite)
        val favorites = dao.getAllProblems().first().filter { it.isFavorite }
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

    @Test
    fun testViewModelUserPreferencesReflectsExternalOverlayLanguageChange() {
        val prefsManager = appContainer.preferencesManager
        prefsManager.setLanguage("hi")

        val vm = MathViewModel(
            application = context.applicationContext as android.app.Application,
            repository = appContainer.mathRepository,
            preferencesManager = prefsManager,
            solveMathUseCase = appContainer.solveMathUseCase,
            getHistoryUseCase = appContainer.getHistoryUseCase,
            toggleFavoriteUseCase = appContainer.toggleFavoriteUseCase
        )
        assertEquals("hi", vm.userPreferences.value.appLanguage)

        // Simulate Floating Bubble updating language via PreferencesManager directly
        prefsManager.setLanguage("en")
        assertEquals("en", vm.userPreferences.value.appLanguage)
        assertEquals("en", vm.language.value)

        // Subsequent unrelated ViewModel setting update must NOT overwrite the overlay's language
        vm.setThemeMode("dark")
        assertEquals("en", vm.userPreferences.value.appLanguage)
        assertEquals("dark", vm.userPreferences.value.themeMode)
    }

    @Test
    fun testClearAllLocalDataAlsoClearsRevisionProgress() = runBlocking {
        val tracker = com.sigmamath.solver.data.local.RevisionProgressTracker
        tracker.recordFlashcardMastered(context, formulaId = "geom_1", todayEpochDay = 20510L)
        tracker.recordQuizAnswer(context, category = "Geometry", isCorrect = true, todayEpochDay = 20510L)

        val before = tracker.refresh(context, todayEpochDay = 20510L)
        assertTrue(before.totalMasteredCards >= 1)
        assertTrue(before.totalQuizAttempted >= 1)

        appContainer.mathRepository.clearAllLocalData(context)

        val after = tracker.refresh(context, todayEpochDay = 20510L)
        assertEquals(0, after.totalMasteredCards)
        assertEquals(0, after.totalQuizAttempted)
        assertEquals(0, after.totalQuizCorrect)
        assertEquals(0, after.dailyStreak)
    }

    @Test
    fun testDatabaseMigrationsAndBubbleOpacityRange() {
        assertTrue(
            "AppDatabase.ALL_MIGRATIONS must include MIGRATION_7_8",
            AppDatabase.ALL_MIGRATIONS.contains(AppDatabase.MIGRATION_7_8)
        )
        assertEquals(0.45f, OverlayWindowManager.MIN_BUBBLE_OPACITY, 0.0001f)
        val manager = OverlayWindowManager(context)
        manager.saveBubbleOpacity(0.10f)
        assertEquals(OverlayWindowManager.MIN_BUBBLE_OPACITY, manager.getSavedBubbleOpacity(), 0.0001f)
    }

    @Test
    fun testAdvancedMathModeAndFloatingHubThemePersistence() {
        val prefsManager = com.sigmamath.solver.data.local.PreferencesManager(context)
        assertFalse(prefsManager.getPreferences().isAdvancedMathMode)
        assertEquals("follow_app", prefsManager.getPreferences().floatingHubTheme)

        prefsManager.setAdvancedMathMode(true)
        prefsManager.setFloatingHubTheme("always_dark")

        val reloaded = com.sigmamath.solver.data.local.PreferencesManager(context).getPreferences()
        assertTrue(reloaded.isAdvancedMathMode)
        assertEquals("always_dark", reloaded.floatingHubTheme)

        // Reset cleanly
        prefsManager.setAdvancedMathMode(false)
        prefsManager.setFloatingHubTheme("follow_app")
    }
}
