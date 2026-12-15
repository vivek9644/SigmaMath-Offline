package com.sigmamath.solver

import android.app.Service
import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.BaselineShift
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sigmamath.solver.data.engine.FractionAndPercentageSolver
import com.sigmamath.solver.data.engine.PracticeProblemGenerator
import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.data.local.AppDatabase
import com.sigmamath.solver.data.repository.MathRepository
import com.sigmamath.solver.lens.FloatingSmartLensService
import com.sigmamath.solver.ui.components.parseMathToAnnotatedString
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase1P0AuditFixesTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: MathRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = MathRepository(db.problemDao(), db.formulaDao(), db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    // =========================================================================
    // 1. MathRenderer fixes: word boundaries, superscripts, unary minus
    // =========================================================================

    @Test
    fun mathRenderer_doesNotHighlightMathKeywordsInsideEnglishWords() {
        val base = Color.Black
        val accent = Color.Blue
        val words = listOf("linear", "only", "point", "logarithm", "cosine", "tangent")
        for (word in words) {
            val annotated = parseMathToAnnotatedString(word, base, accent)
            assertEquals("Plain word '$word' should stay intact", word, annotated.text)
            val accentSpans = annotated.spanStyles.filter { it.item.color == accent }
            assertTrue(
                "Word '$word' must not receive math keyword accent spans, got $accentSpans",
                accentSpans.isEmpty()
            )
        }
    }

    @Test
    fun mathRenderer_highlightsStandaloneFunctionsAndGreekSymbols() {
        val base = Color.Black
        val accent = Color.Blue
        val annotated = parseMathToAnnotatedString("log(10) + ln(2) + sin(pi)", base, accent)
        assertTrue("Expected π symbol in rendered text: ${annotated.text}", annotated.text.contains("π"))
        val accentTexts = annotated.spanStyles
            .filter { it.item.color == accent }
            .map { annotated.text.substring(it.start, it.end).trim() }
        assertTrue("log should be highlighted: $accentTexts", accentTexts.contains("log"))
        assertTrue("ln should be highlighted: $accentTexts", accentTexts.contains("ln"))
        assertTrue("sin should be highlighted: $accentTexts", accentTexts.contains("sin"))
        val spiral = parseMathToAnnotatedString("spiral", base, accent)
        assertEquals("Word 'spiral' must not substitute pi -> π", "spiral", spiral.text)
    }

    @Test
    fun mathRenderer_rendersMultiDigitAndNegativeSuperscriptsWithoutDoubleShift() {
        val annotated = parseMathToAnnotatedString("x^12 + x^-2", Color.Black, Color.Blue)
        val superSpans = annotated.spanStyles
            .filter { it.item.baselineShift == BaselineShift.Superscript }
            .map { annotated.text.substring(it.start, it.end) }
        assertTrue("Expected '12' as single superscript span: $superSpans", superSpans.contains("12"))
        assertTrue("Expected '-2' as single superscript span: $superSpans", superSpans.contains("-2"))

        val unicodeSq = parseMathToAnnotatedString("x² + 1", Color.Black, Color.Blue)
        val doubleShifted = unicodeSq.spanStyles.filter { it.item.baselineShift == BaselineShift.Superscript }
        assertTrue("Already-Unicode ² must not be double-shifted", doubleShifted.isEmpty())
    }

    @Test
    fun mathRenderer_preservesUnaryMinusAndScientificNotation() {
        val negNum = parseMathToAnnotatedString("-5", Color.Black, Color.Blue).text
        assertEquals("−5", negNum)

        val parenNeg = parseMathToAnnotatedString("(-3)", Color.Black, Color.Blue).text
        assertEquals("(−3)", parenNeg)

        val sci = parseMathToAnnotatedString("1e-5", Color.Black, Color.Blue).text
        assertEquals("1e-5", sci)

        val binary = parseMathToAnnotatedString("x-5", Color.Black, Color.Blue).text
        assertEquals("x − 5", binary)
    }

    // =========================================================================
    // 2. PracticeProblemGenerator topic routing fixes
    // =========================================================================

    @Test
    fun practiceGenerator_routesMatrixCombinatoricsLogAndTrigBeforeSystemsOrLinear() {
        val matrix = PracticeProblemGenerator.generateSimilar("det([1, 2; 3, 4])", "Matrices", false)
        assertTrue("Expected matrix practice, got: ${matrix.problemText}", matrix.problemText.contains("det("))

        val comb = PracticeProblemGenerator.generateSimilar("nCr(5, 2)", "Combinatorics", false)
        assertTrue("Expected combinatorics practice, got: ${comb.problemText}", comb.problemText.startsWith("nCr("))

        val logEq = PracticeProblemGenerator.generateSimilar("log(x) = 2", "Logarithms", false)
        assertTrue("Expected logarithm practice, got: ${logEq.problemText}", logEq.problemText.contains("log"))

        val trigEq = PracticeProblemGenerator.generateSimilar("sin(x)^2 + cos(x)^2 = 1", "Trigonometry", false)
        assertTrue(
            "Expected trigonometry practice, got: ${trigEq.problemText}",
            Regex("""sin|cos|tan""").containsMatchIn(trigEq.problemText)
        )

        val sys = PracticeProblemGenerator.generateSimilar("2x + y = 5, x - y = 1", "Linear System", false)
        assertTrue("Expected two equations separated by comma: ${sys.problemText}", sys.problemText.count { it == '=' } == 2)
        assertTrue("Expected x and y variables in system: ${sys.problemText}", sys.problemText.contains("x") && sys.problemText.contains("y"))
    }

    // =========================================================================
    // 3. FractionAndPercentageSolver: LCM overflow & zero-denominator safety
    // =========================================================================

    @Test
    fun fractionLcm_handlesLargeValuesWithoutLongOverflow() {
        val lcm = FractionAndPercentageSolver.Fraction.lcm(3_000_000_000L, 6_000_000_000L)
        assertEquals(6_000_000_000L, lcm)
    }

    @Test
    fun fractionSolver_guardsZeroDenominatorAndNeverReturnsNaN() {
        val sol1 = FractionAndPercentageSolver.solveFractions("1/0 + 1/2", isHi = false)
        assertEquals(SmartMathEngine.OFFLINE_UNSOLVABLE_CATEGORY, sol1.category)
        assertFalse("Answer must not be NaN", sol1.finalAnswer.contains("NaN", ignoreCase = true))

        val sol2 = FractionAndPercentageSolver.solveFractions("2 1/0 + 1/3", isHi = true)
        assertEquals(SmartMathEngine.OFFLINE_UNSOLVABLE_CATEGORY, sol2.category)
        assertFalse("Answer must not be NaN", sol2.finalAnswer.contains("NaN", ignoreCase = true))
    }

    // =========================================================================
    // 4. MathRepository & ProblemDao: language-scoped cache + deduplication
    // =========================================================================

    @Test
    fun repository_cachesByLanguageAndDeduplicatesPreservingFavorite() = runBlocking {
        val hiFirst = repository.solveAndSave("2x + 5 = 15", "hi")
        val enFirst = repository.solveAndSave("2x + 5 = 15", "en")
        assertEquals("hi", hiFirst.detectLanguage())
        assertEquals("en", enFirst.detectLanguage())

        // Language-specific DAO lookup must still find the Hindi entry even though English was saved later
        val configKey = SmartMathEngine.currentConfigKey()
        val cachedHi = db.problemDao().findLatestByEquationLangAndConfig("2x + 5 = 15", "hi", configKey)
        val cachedEn = db.problemDao().findLatestByEquationLangAndConfig("2x + 5 = 15", "en", configKey)
        assertNotNull("Hindi cached row must remain retrievable", cachedHi)
        assertNotNull("English cached row must remain retrievable", cachedEn)
        assertEquals("hi", cachedHi?.language)
        assertEquals("en", cachedEn?.language)

        // Switching back to Hindi must hit the Hindi Room cache (language == "hi")
        val hiCacheHit = repository.solveAndSave("2x + 5 = 15", "hi")
        assertEquals("hi", hiCacheHit.language)
        assertEquals("hi", hiCacheHit.detectLanguage())

        // Mark English row as favorite, then re-solve with forceRefresh and compact spacing
        val enRow = requireNotNull(cachedEn)
        repository.toggleFavorite(enRow.id, currentStatus = false)

        repository.solveAndSave("2x + 5 = 15", "en", forceRefresh = true)
        repository.solveAndSave("2x+5=15", "en", forceRefresh = true)

        val allRows = db.problemDao().getAllProblemsSnapshot()
        val enRows = allRows.filter { it.language == "en" }
        val hiRows = allRows.filter { it.language == "hi" }
        assertEquals("Repeated English solves must update in place without duplicates", 1, enRows.size)
        assertEquals("Hindi entry must remain intact", 1, hiRows.size)
        assertTrue("Favorite flag must be preserved across refreshes", enRows.first().isFavorite)
    }

    // =========================================================================
    // 5. FloatingSmartLensService: START_NOT_STICKY & null-intent safety
    // =========================================================================

    @Test
    fun floatingSmartLensService_usesStartNotStickyAndHandlesNullIntentSafely() {
        val controller = Robolectric.buildService(FloatingSmartLensService::class.java).create()
        val service = controller.get()

        val nullResult = service.onStartCommand(null, 0, 1)
        assertEquals(Service.START_NOT_STICKY, nullResult)
        assertFalse("Null restart intent must clear isRunning", FloatingSmartLensService.isRunning)

        val pauseIntent = Intent(context, FloatingSmartLensService::class.java).apply {
            action = FloatingSmartLensService.ACTION_TOGGLE_PAUSE
        }
        val pauseResult = service.onStartCommand(pauseIntent, 0, 2)
        assertEquals(Service.START_NOT_STICKY, pauseResult)

        controller.destroy()
    }
}
