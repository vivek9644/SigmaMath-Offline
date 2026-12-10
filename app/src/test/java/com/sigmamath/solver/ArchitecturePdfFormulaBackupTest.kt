package com.sigmamath.solver

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sigmamath.solver.core.util.HistoryBackupManager
import com.sigmamath.solver.core.util.PdfMathNode
import com.sigmamath.solver.core.util.PdfMathRenderer
import com.sigmamath.solver.data.local.AppDatabase
import com.sigmamath.solver.data.local.CustomFormulaEntity
import com.sigmamath.solver.data.local.ProblemEntity
import com.sigmamath.solver.data.repository.FormulaRepository
import com.sigmamath.solver.data.repository.MathRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArchitecturePdfFormulaBackupTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: MathRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = MathRepository(
            problemDao = db.problemDao(),
            formulaDao = db.formulaDao()
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    // -------------------------------------------------------------------------
    // 1. Expanded Bilingual Formula Directory Tests
    // -------------------------------------------------------------------------

    @Test
    fun formulaRepository_containsAtLeast60BilingualFormulasAcrossAll10Domains() {
        val all = FormulaRepository.formulas
        assertTrue("Expected >= 60 built-in formulas, got ${all.size}", all.size >= 60)

        // All IDs unique
        assertEquals(all.size, all.map { it.id }.toSet().size)

        // All 10 built-in math categories covered (Custom is reserved for user-added formulas)
        val presentCategories = all.map { it.category }.toSet()
        FormulaRepository.editableCategories.forEach { expectedCat ->
            if (expectedCat != "Custom") {
                assertTrue("Missing formula category: $expectedCat", presentCategories.contains(expectedCat))
            }
            val hiLabel = FormulaRepository.localizedCategory(expectedCat, isHindi = true)
            assertTrue("Hindi label missing for $expectedCat", hiLabel.isNotBlank() && hiLabel != expectedCat)
        }

        // Every formula has bilingual title, description, formula, and example
        all.forEach { f ->
            assertTrue("Blank title for ${f.id}", f.title.isNotBlank())
            assertTrue("Blank Hindi title for ${f.id}", f.titleHi.isNotBlank())
            assertTrue("Blank formula for ${f.id}", f.formula.isNotBlank())
            assertTrue("Blank description for ${f.id}", f.description.isNotBlank())
            assertTrue("Blank Hindi description for ${f.id}", f.descriptionHi.isNotBlank())
            assertTrue("Blank example for ${f.id}", f.example.isNotBlank())
            assertFalse("Built-in formula should not be marked custom: ${f.id}", f.isCustom)
        }
    }

    // -------------------------------------------------------------------------
    // 2. 2D Vector Math Typesetter AST & Prose Guard Tests
    // -------------------------------------------------------------------------

    private fun containsNode(node: PdfMathNode, predicate: (PdfMathNode) -> Boolean): Boolean {
        if (predicate(node)) return true
        return when (node) {
            is PdfMathNode.TextNode -> false
            is PdfMathNode.FractionNode ->
                containsNode(node.numerator, predicate) || containsNode(node.denominator, predicate)
            is PdfMathNode.SqrtNode -> containsNode(node.inner, predicate)
            is PdfMathNode.IntegralNode ->
                (node.lower != null && containsNode(node.lower, predicate)) ||
                        (node.upper != null && containsNode(node.upper, predicate)) ||
                        containsNode(node.body, predicate)
            is PdfMathNode.MatrixNode -> node.rows.flatten().any { containsNode(it, predicate) }
            is PdfMathNode.ScriptNode ->
                containsNode(node.base, predicate) ||
                        (node.superscript != null && containsNode(node.superscript, predicate)) ||
                        (node.subscript != null && containsNode(node.subscript, predicate))
            is PdfMathNode.RowNode -> node.children.any { containsNode(it, predicate) }
        }
    }

    @Test
    fun pdfMathRenderer_parsesFractionsIntegralsMatricesSqrtAndScripts() {
        val fracAst = PdfMathRenderer.parsePdfMathExpression("(a + b)/(c + d)")
        assertTrue("Expected FractionNode for (a + b)/(c + d)", containsNode(fracAst) { it is PdfMathNode.FractionNode })

        val latexFracAst = PdfMathRenderer.parsePdfMathExpression("\\frac{x + 1}{2}")
        assertTrue("Expected FractionNode for \\frac", containsNode(latexFracAst) { it is PdfMathNode.FractionNode })

        val integralAst = PdfMathRenderer.parsePdfMathExpression("∫_0^2 x^2 dx")
        assertTrue("Expected IntegralNode", containsNode(integralAst) { it is PdfMathNode.IntegralNode && it.lower != null && it.upper != null })

        val matrixAst = PdfMathRenderer.parsePdfMathExpression("det([1, 2; 3, 4])")
        assertTrue("Expected MatrixNode with 2x2 rows", containsNode(matrixAst) { it is PdfMathNode.MatrixNode && it.rows.size == 2 && it.rows[0].size == 2 })

        val sqrtAst = PdfMathRenderer.parsePdfMathExpression("x = (-b ± sqrt(b^2 - 4ac)) / (2a)")
        assertTrue("Expected SqrtNode", containsNode(sqrtAst) { it is PdfMathNode.SqrtNode })
        assertTrue("Expected FractionNode in quadratic formula", containsNode(sqrtAst) { it is PdfMathNode.FractionNode })

        val scriptAst = PdfMathRenderer.parsePdfMathExpression("x^2 + a_1")
        assertTrue("Expected ScriptNode", containsNode(scriptAst) { it is PdfMathNode.ScriptNode })
    }

    @Test
    fun pdfMathRenderer_shouldRenderAs2DMath_guardsAgainstProseSentences() {
        assertTrue(PdfMathRenderer.shouldRenderAs2DMath("x^2 + 3x - 4 = 0"))
        assertTrue(PdfMathRenderer.shouldRenderAs2DMath("∫_0^1 x^2 dx"))
        assertTrue(PdfMathRenderer.shouldRenderAs2DMath("(a+b)/(c+d)"))
        assertFalse(
            PdfMathRenderer.shouldRenderAs2DMath(
                "यदि राम 10 दिनों में एक काम पूरा करता है और श्याम 15 दिनों में वही काम पूरा करता है तो दोनों मिलकर कितने दिन लेंगे?"
            )
        )
        assertFalse(
            PdfMathRenderer.shouldRenderAs2DMath(
                "A train travels at sixty kilometers per hour and crosses a platform in twenty seconds."
            )
        )
    }

    // -------------------------------------------------------------------------
    // 3. Lossless JSON Backup/Restore & UTF-8 BOM CSV Export Tests
    // -------------------------------------------------------------------------

    @Test
    fun historyBackupManager_jsonRoundTripAndCsvRfc4180Escaping() {
        val sampleProblems = listOf(
            ProblemEntity(
                id = 1,
                equation = "x^2 - 5x + 6 = 0",
                category = "बीजगणित (Algebra)",
                finalAnswer = "x = 2, 3",
                approach = "द्विघात सूत्र \"श्रीधराचार्य\", विधि",
                stepsRaw = "1||गुणनखंड||समीकरण को गुणनखंडित करें||(x-2)(x-3)=0",
                formulaUsed = "x = (-b ± √(b² - 4ac)) / 2a",
                timestamp = 1700000000000L,
                isFavorite = true,
                language = "hi"
            )
        )
        val sampleCustomFormulas = listOf(
            CustomFormulaEntity(
                id = "custom_101",
                title = "Kinematic Law",
                titleHi = "गति का समीकरण",
                category = "Algebra",
                formula = "v^2 = u^2 + 2as",
                description = "Constant acceleration",
                descriptionHi = "समान त्वरण",
                example = "v^2 = 0 + 2*9.8*10",
                createdAt = 1700000000000L
            )
        )
        val sampleBookmarks = listOf("alg_1", "calc_2", "custom_101")

        val json = HistoryBackupManager.exportToJson(
            problems = sampleProblems,
            customFormulas = sampleCustomFormulas,
            bookmarkedFormulaIds = sampleBookmarks
        )
        val parsed = HistoryBackupManager.parseBackupJson(json)
        assertEquals(1, parsed.problems.size)
        assertEquals("x^2 - 5x + 6 = 0", parsed.problems[0].equation)
        assertEquals("बीजगणित (Algebra)", parsed.problems[0].category)
        assertTrue(parsed.problems[0].isFavorite)
        assertEquals(1, parsed.customFormulas.size)
        assertEquals("गति का समीकरण", parsed.customFormulas[0].titleHi)
        assertEquals(3, parsed.bookmarkedFormulaIds.size)

        // CSV should begin with UTF-8 BOM and properly escape embedded quotes and commas
        val csv = HistoryBackupManager.exportToCsv(sampleProblems)
        assertTrue("CSV must start with UTF-8 BOM for Hindi Excel compatibility", csv.startsWith("\uFEFF"))
        assertTrue("CSV must quote fields with commas", csv.contains("\"x = 2, 3\""))
        assertTrue("CSV must double-escape quotes per RFC-4180", csv.contains("\"द्विघात सूत्र \"\"श्रीधराचार्य\"\", विधि\""))

        // Malformed JSON must fail cleanly
        try {
            HistoryBackupManager.parseBackupJson("{ not valid json")
            fail("Expected IllegalArgumentException for malformed JSON")
        } catch (_: IllegalArgumentException) {
            // Expected
        }
    }

    // -------------------------------------------------------------------------
    // 4. Room v7 Custom Formulas, Bookmarks & Duplicate-Safe Import Tests
    // -------------------------------------------------------------------------

    @Test
    fun roomV7_persistsCustomFormulasBookmarksAndDeduplicatesBackupImport() = runBlocking {
        // Persist custom formula & bookmark in Room v7
        repository.addCustomFormula(
            title = "Hero Formula",
            titleHi = "हीरोन का कस्टम सूत्र",
            category = "Geometry",
            formula = "Area = sqrt(s(s-a)(s-b)(s-c))",
            description = "Triangle area",
            example = "sqrt(6*(6-3)*(6-4)*(6-5))"
        )

        val storedCustom = repository.customFormulas.first()
        assertEquals(1, storedCustom.size)
        val createdId = storedCustom[0].id
        assertTrue(storedCustom[0].isCustom)

        repository.setFormulaBookmarked("alg_1", true)
        repository.setFormulaBookmarked(createdId, true)

        val storedBookmarks = repository.bookmarkedFormulaIds.first()
        assertTrue(storedBookmarks.contains("alg_1"))
        assertTrue(storedBookmarks.contains(createdId))

        // Delete custom formula should also remove it
        repository.deleteCustomFormula(createdId)
        assertTrue(repository.customFormulas.first().isEmpty())

        // Seed one problem, export JSON, re-import twice -> second import must skip duplicates!
        db.problemDao().insertProblem(
            ProblemEntity(
                equation = "2x + 5 = 15",
                category = "Algebra",
                finalAnswer = "x = 5",
                approach = "Linear Isolation",
                stepsRaw = "1||Subtract 5||2x = 10||x = 5",
                timestamp = 1710000000000L,
                isFavorite = true,
                language = "en"
            )
        )
        val exportedJson = repository.exportHistoryToJson()
        assertNotNull(exportedJson)

        // Importing into same DB should skip the already-present problem
        val dupImport = repository.importHistoryFromJson(exportedJson)
        assertEquals(0, dupImport.importedProblems)
        assertEquals(1, dupImport.skippedDuplicates)

        // Default clearHistory protects favorites; includeFavorites = true wipes everything before restore
        repository.clearHistory()
        assertEquals(1, db.problemDao().getAllProblemsSnapshot().size)

        repository.clearHistory(includeFavorites = true)
        assertEquals(0, db.problemDao().getAllProblemsSnapshot().size)

        val restored = repository.importHistoryFromJson(exportedJson)
        assertEquals(1, restored.importedProblems)
        assertEquals(0, restored.skippedDuplicates)
        assertEquals(1, db.problemDao().getAllProblemsSnapshot().size)
    }

    @Test
    fun appDatabase_declaresExplicitMigrationFrom6To7() {
        assertTrue(
            "AppDatabase must register explicit MIGRATION_6_7",
            AppDatabase.ALL_MIGRATIONS.any { it.startVersion == 6 && it.endVersion == 7 }
        )
    }

    // -------------------------------------------------------------------------
    // 5. Security Audit Verification Tests (5.1, 5.6, 12.3)
    // -------------------------------------------------------------------------

    @Test
    fun historyBackupManager_neutralizesCsvFormulaInjection() {
        val maliciousProblems = listOf(
            ProblemEntity(
                equation = "=2+2",
                category = "+SUM(A1:A2)",
                finalAnswer = "-5+3",
                approach = "@HYPERLINK(\"http://example.com\",\"click\")",
                stepsRaw = "[]",
                formulaUsed = "\t=CMD|' /C calc'!A0",
                timestamp = 1710000000000L
            )
        )
        val csv = HistoryBackupManager.exportToCsv(maliciousProblems)
        val dataRow = csv.lines().drop(1).first { it.isNotBlank() }

        // Every formula-triggering cell must be prefixed with a single quote so Excel/Sheets treats it as plain text
        assertTrue("Leading '=' must be neutralized", dataRow.contains("'=2+2"))
        assertTrue("Leading '+' must be neutralized", dataRow.contains("'+SUM(A1:A2)"))
        assertTrue("Leading '-' must be neutralized", dataRow.contains("'-5+3"))
        assertTrue("Leading '@' must be neutralized", dataRow.contains("'@HYPERLINK"))
        assertTrue("Leading tab+formula must be neutralized", dataRow.contains("'\t=CMD"))
    }

    @Test
    fun historyBackupManager_rejectsOversizedJsonPayloadAndTruncatesHugeFields() {
        val hugePayload = "{" + " ".repeat(HistoryBackupManager.MAX_BACKUP_CHARS + 10) + "}"
        try {
            HistoryBackupManager.parseBackupJson(hugePayload)
            fail("Expected IllegalArgumentException for oversized backup JSON")
        } catch (_: IllegalArgumentException) {
            // Expected bounded rejection
        }

        val longEquation = "x".repeat(HistoryBackupManager.MAX_FIELD_LEN + 500)
        val json = """
            {
              "schemaVersion": 1,
              "problems": [
                { "equation": "$longEquation", "category": "Algebra", "finalAnswer": "1" }
              ],
              "customFormulas": [],
              "bookmarkedFormulaIds": []
            }
        """.trimIndent()
        val parsed = HistoryBackupManager.parseBackupJson(json)
        assertEquals(1, parsed.problems.size)
        assertEquals(HistoryBackupManager.MAX_FIELD_LEN, parsed.problems[0].equation.length)
    }

    @Test
    fun clearAllLocalData_deletesProblemsCustomFormulasBookmarksAndCachedPdfs() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // Seed Room DB tables
        db.problemDao().insertProblem(
            ProblemEntity(
                equation = "x + 2 = 5",
                category = "Algebra",
                finalAnswer = "x = 3",
                approach = "Subtract 2",
                stepsRaw = "[]"
            )
        )
        repository.addCustomFormula(
            title = "Test Law",
            titleHi = "परीक्षण सूत्र",
            category = "Algebra",
            formula = "a = b + c",
            description = "Desc",
            example = "1 = 0 + 1"
        )
        repository.setFormulaBookmarked("alg_1", true)

        // Seed cached PDF file in cacheDir/solutions
        val pdfDir = java.io.File(context.cacheDir, "solutions").apply { mkdirs() }
        val dummyPdf = java.io.File(pdfDir, "SigmaMath_Solution_test.pdf").apply {
            writeText("%PDF-1.4 dummy")
        }
        assertTrue("Dummy cached PDF should exist before clear", dummyPdf.exists())

        // Execute complete local data erasure
        repository.clearAllLocalData(context)

        assertTrue("Solved history must be empty", db.problemDao().getAllProblemsSnapshot().isEmpty())
        assertTrue("Custom formulas must be empty", repository.customFormulas.first().isEmpty())
        assertTrue("Formula bookmarks must be empty", repository.bookmarkedFormulaIds.first().isEmpty())
        assertFalse("Cached PDF must be deleted", dummyPdf.exists())
    }

    @Test
    fun errorHandler_sanitizesUnknownExceptionMessages() {
        val internalFailure = RuntimeException("SQLiteCantOpenDatabaseException at /data/user/0/com.sigmamath.solver/databases/secret.db")
        val mapped = com.sigmamath.solver.domain.exception.ErrorHandler.handle(internalFailure)
        val enMessage = com.sigmamath.solver.domain.exception.ErrorHandler.getLocalizedMessage(mapped, isHindi = false)
        val hiMessage = com.sigmamath.solver.domain.exception.ErrorHandler.getLocalizedMessage(mapped, isHindi = true)

        assertFalse("English error must not leak internal file path", enMessage.contains("/data/user/0"))
        assertFalse("English error must not leak internal exception class", enMessage.contains("SQLiteCantOpenDatabaseException"))
        assertFalse("Hindi error must not leak internal file path", hiMessage.contains("/data/user/0"))
        assertTrue("Hindi error must remain user-friendly", hiMessage.isNotBlank())
    }
}
