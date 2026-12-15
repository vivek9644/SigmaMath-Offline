package com.sigmamath.solver

import android.app.Application
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sigmamath.solver.core.audio.AudioTutorEngine
import com.sigmamath.solver.data.local.AppDatabase
import com.sigmamath.solver.data.local.PreferencesManager
import com.sigmamath.solver.data.model.SolverUiState
import com.sigmamath.solver.data.repository.MathRepository
import com.sigmamath.solver.lens.EquationNormalizer
import com.sigmamath.solver.lens.FloatingVoiceRecognizer
import com.sigmamath.solver.ui.viewmodel.MathViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase2P1AuditFixesTest {

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private lateinit var repository: MathRepository
    private lateinit var prefs: PreferencesManager
    private lateinit var viewModel: MathViewModel

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = MathRepository(db.problemDao(), db.formulaDao(), db)
        prefs = PreferencesManager(app)
        prefs.setLanguage("en")
        prefs.setSolutionLanguage("auto")
        viewModel = MathViewModel(app, repository, prefs)
    }

    @After
    fun tearDown() {
        db.close()
    }

    // =========================================================================
    // 1. AudioTutorEngine: minus signs, pi, theta, degrees without breaking hyphens
    // =========================================================================

    @Test
    fun audioTutor_pronouncesUnaryMinusUnicodeMinusPiThetaDegreesAndPreservesHyphens() {
        val enNeg = AudioTutorEngine.formatSpeechText("x = -5", isHi = false)
        assertTrue("Expected 'minus 5' in '$enNeg'", enNeg.contains("minus 5"))

        val enTight = AudioTutorEngine.formatSpeechText("x-3 = 0", isHi = false)
        assertTrue("Expected 'minus 3' in '$enTight'", enTight.contains("minus 3"))

        val hiUnicode = AudioTutorEngine.formatSpeechText("x − 4 = 0, sin(30°), π + θ", isHi = true)
        assertTrue("Expected Hindi minus in '$hiUnicode'", hiUnicode.contains("माइनस"))
        assertTrue("Expected Hindi degree in '$hiUnicode'", hiUnicode.contains("डिग्री"))
        assertTrue("Expected Hindi pi in '$hiUnicode'", hiUnicode.contains("पाई"))
        assertTrue("Expected Hindi theta in '$hiUnicode'", hiUnicode.contains("थीटा"))

        val prose = AudioTutorEngine.formatSpeechText("step-by-step method", isHi = false)
        assertTrue("Hyphenated prose must not become 'minus': '$prose'", prose.contains("step-by-step"))
        assertFalse("Hyphenated prose must not contain 'minus': '$prose'", prose.contains("minus"))
    }

    // =========================================================================
    // 2. FloatingVoiceRecognizer: spoken trig, log, factorial, and pi
    // =========================================================================

    @Test
    fun voiceNormalizer_convertsSpokenTrigLogFactorialAndPi() {
        assertEquals("sin(30) + cos(60)", FloatingVoiceRecognizer.normalizeVoiceMathInput("sine of thirty plus cosine of sixty"))
        assertEquals("tan(45)", FloatingVoiceRecognizer.normalizeVoiceMathInput("टैन 45"))
        assertEquals("log(100)", FloatingVoiceRecognizer.normalizeVoiceMathInput("log of one hundred"))
        assertEquals("ln(x)", FloatingVoiceRecognizer.normalizeVoiceMathInput("natural log of x"))
        assertEquals("5!", FloatingVoiceRecognizer.normalizeVoiceMathInput("five factorial"))
        assertEquals("2 * pi", FloatingVoiceRecognizer.normalizeVoiceMathInput("दो गुणा पाई"))
        // Plain prose "apple pie" must not turn into "apple pi"
        assertEquals("apple pie", FloatingVoiceRecognizer.normalizeVoiceMathInput("apple pie"))
    }

    // =========================================================================
    // 3. EquationNormalizer: word-boundary LaTeX + comma-separated linear systems
    // =========================================================================

    @Test
    fun equationNormalizer_toCleanLatexRespectsWordBoundaries() {
        val latex = EquationNormalizer.toCleanLatex("2*pi + sqrt(9)")
        assertTrue("Expected \\pi in '$latex'", latex.contains("\\pi"))
        assertTrue("Expected \\sqrt in '$latex'", latex.contains("\\sqrt"))

        val wordSafe = EquationNormalizer.toCleanLatex("rapid info infinity")
        assertTrue("Word 'rapid' must not be corrupted: '$wordSafe'", wordSafe.contains("rapid"))
        assertTrue("Word 'info' must not be corrupted: '$wordSafe'", wordSafe.contains("info"))
        assertTrue("Standalone 'infinity' should map to \\infty: '$wordSafe'", wordSafe.contains("\\infty"))
        assertFalse("Must not produce broken '\\inftyinity': '$wordSafe'", wordSafe.contains("\\inftyinity"))
    }

    @Test
    fun equationNormalizer_preservesCommaSeparatedLinearSystems() {
        val extracted = EquationNormalizer.extractAllMathExpressions("2x + y = 5, x - y = 1")
        assertEquals("Comma-separated linear system must stay intact as 1 expression", 1, extracted.size)
        assertTrue("Expected both equations in single system: ${extracted.first()}", extracted.first().count { it == '=' } == 2)
    }

    // =========================================================================
    // 4. MathViewModel: live re-solve on language switch
    // =========================================================================

    @Test
    fun viewModel_refreshesSolvedEquationWhenLanguageChanges() = runBlocking {
        viewModel.solveMath("2x + 5 = 15")
        val enSolved = awaitSolvedState(viewModel)
        assertEquals("en", enSolved.solution.detectLanguage())

        viewModel.setLanguage("hi")
        val hiSolved = awaitSolvedState(viewModel, expectedLang = "hi")
        assertEquals("hi", hiSolved.solution.detectLanguage())

        viewModel.setSolutionLanguage("en")
        val backToEn = awaitSolvedState(viewModel, expectedLang = "en")
        assertEquals("en", backToEn.solution.detectLanguage())
    }

    private suspend fun awaitSolvedState(
        vm: MathViewModel,
        expectedLang: String? = null
    ): SolverUiState.Solved {
        repeat(80) {
            shadowOf(Looper.getMainLooper()).idle()
            val state = vm.uiState.value
            if (state is SolverUiState.Solved &&
                (expectedLang == null || state.solution.detectLanguage() == expectedLang)
            ) {
                return state
            }
            delay(40L)
        }
        shadowOf(Looper.getMainLooper()).idle()
        val finalState = vm.uiState.value
        assertTrue("Expected Solved state (lang=$expectedLang), got $finalState", finalState is SolverUiState.Solved)
        return finalState as SolverUiState.Solved
    }
}
