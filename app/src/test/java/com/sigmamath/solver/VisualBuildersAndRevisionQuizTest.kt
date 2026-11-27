package com.sigmamath.solver

import com.sigmamath.solver.data.engine.FractionAndPercentageSolver
import com.sigmamath.solver.data.engine.MatrixAndSystemSolver
import com.sigmamath.solver.data.repository.FormulaRepository
import com.sigmamath.solver.ui.components.FormulaRevisionEngine
import com.sigmamath.solver.ui.components.MatrixOperation
import com.sigmamath.solver.ui.components.VisualMathFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class VisualBuildersAndRevisionQuizTest {

    @Test
    fun visualMatrixBuilder_2x2_and_3x3_are_solved_by_MatrixAndSystemSolver() {
        val det2x2 = VisualMathFormatter.formatMatrixExpression(
            operation = MatrixOperation.DETERMINANT,
            cells = listOf(listOf("4", "7"), listOf("2", "6"))
        )
        assertEquals("det([4, 7; 2, 6])", det2x2)
        val solDet2 = MatrixAndSystemSolver.solveMatrixOperation(det2x2!!, isHi = false)
        assertNotNull(solDet2)
        assertTrue(solDet2!!.finalAnswer.contains("10"))

        val inv2x2 = VisualMathFormatter.formatMatrixExpression(
            operation = MatrixOperation.INVERSE,
            cells = listOf(listOf("4", "7"), listOf("2", "6"))
        )
        assertEquals("inv([4, 7; 2, 6])", inv2x2)
        assertNotNull(MatrixAndSystemSolver.solveMatrixOperation(inv2x2!!, isHi = true))

        val trace3x3 = VisualMathFormatter.formatMatrixExpression(
            operation = MatrixOperation.TRACE,
            cells = listOf(
                listOf("2", "1", "0"),
                listOf("0", "5", "-1"),
                listOf("3", "0", "4")
            )
        )
        assertEquals("trace([2, 1, 0; 0, 5, -1; 3, 0, 4])", trace3x3)
        val solTrace = MatrixAndSystemSolver.solveMatrixOperation(trace3x3!!, isHi = false)
        assertNotNull(solTrace)
        assertTrue(solTrace!!.finalAnswer.contains("11"))
    }

    @Test
    fun visualMatrixBuilder_rejects_malformed_cells_and_defaults_blanks_to_zero() {
        val withBlanks = VisualMathFormatter.formatMatrixExpression(
            operation = MatrixOperation.DETERMINANT,
            cells = listOf(listOf("3", ""), listOf("", "5"))
        )
        assertEquals("det([3, 0; 0, 5])", withBlanks)

        val invalid = VisualMathFormatter.formatMatrixExpression(
            operation = MatrixOperation.DETERMINANT,
            cells = listOf(listOf("3", "abc"), listOf("1", "2"))
        )
        assertNull(invalid)
    }

    @Test
    fun visualFractionBuilder_simple_mixed_algebraic_and_zero_guard() {
        assertNull(VisualMathFormatter.formatFractionExpression(false, "", "3", "0"))
        assertNull(VisualMathFormatter.formatFractionExpression(false, "", "3", "0.0"))

        val f1 = VisualMathFormatter.formatFractionExpression(false, "", "3", "4")
        val f2 = VisualMathFormatter.formatFractionExpression(false, "", "5", "6")
        assertEquals("3/4", f1)
        val combined = VisualMathFormatter.combineFractions(f1!!, "+", f2)
        assertEquals("3/4 + 5/6", combined)
        assertTrue(FractionAndPercentageSolver.isFractionProblem(combined))
        val solved = FractionAndPercentageSolver.solveFractions(combined, isHi = false)
        assertTrue(solved.finalAnswer.contains("19/12") || solved.finalAnswer.contains("1 7/12"))

        val mixed1 = VisualMathFormatter.formatFractionExpression(true, "2", "1", "3")
        val mixed2 = VisualMathFormatter.formatFractionExpression(true, "1", "1", "2")
        assertEquals("2 1/3", mixed1)
        val combinedMixed = VisualMathFormatter.combineFractions(mixed1!!, "×", mixed2)
        assertEquals("2 1/3 * 1 1/2", combinedMixed)
        assertTrue(FractionAndPercentageSolver.isFractionProblem(combinedMixed))

        val algebraic = VisualMathFormatter.formatFractionExpression(false, "", "x + 1", "x - 2")
        assertEquals("(x + 1)/(x - 2)", algebraic)
    }

    @Test
    fun formulaRevisionEngine_generates_valid_questions_even_for_single_bookmark_deck() {
        val all = FormulaRepository.formulas
        val singleBookmarkDeck = listOf(all.first())

        val questions = FormulaRevisionEngine.buildQuizQuestions(
            deck = singleBookmarkDeck,
            allFormulas = all,
            maxQuestions = 8,
            random = Random(42)
        )
        assertEquals(1, questions.size)
        val q = questions.first()
        assertEquals(4, q.options.size)
        assertEquals(q.targetFormula.id, q.options[q.correctIndex].id)
        assertEquals(4, q.options.map { it.formula }.distinct().size)
        // Distractors should prioritize the same category (Algebra)
        assertTrue(q.options.all { it.category == q.targetFormula.category })
    }

    @Test
    fun formulaRevisionEngine_calculates_mastery_percent_and_bilingual_tiers() {
        assertEquals(0, FormulaRevisionEngine.calculateMasteryPercent(0, 0))
        assertEquals(100, FormulaRevisionEngine.calculateMasteryPercent(8, 8))
        assertEquals(75, FormulaRevisionEngine.calculateMasteryPercent(6, 8))

        val (hiTitle, _) = FormulaRevisionEngine.getResultTier(95, isHindi = true)
        val (enTitle, _) = FormulaRevisionEngine.getResultTier(95, isHindi = false)
        assertTrue(hiTitle.isNotBlank())
        assertTrue(enTitle.contains("Exam Ready"))
    }
}
