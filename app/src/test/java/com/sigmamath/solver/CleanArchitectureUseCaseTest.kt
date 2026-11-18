package com.sigmamath.solver

import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.domain.exception.MathSolverException
import com.sigmamath.solver.domain.usecase.SolveMathUseCase
import com.sigmamath.solver.lens.EquationNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CleanArchitectureUseCaseTest {

    @Test
    fun testQuadraticSolvingInSmartMathEngine() {
        val solution = SmartMathEngine.solve("x^2 - 5x + 6 = 0", "en")
        assertNotNull(solution)
        assertTrue(solution.finalAnswer.contains("3") && solution.finalAnswer.contains("2"))
        assertTrue(solution.steps.isNotEmpty())
        assertFalse(solution.isAiGenerated)
    }

    @Test
    fun testEmptyEquationExceptionHandling() {
        val ex = MathSolverException.ValidationException.EmptyEquationException()
        assertEquals("EMPTY_EQUATION", ex.code)
    }

    @Test
    fun testImageTooLargeExceptionHandling() {
        val ex = MathSolverException.ValidationException.ImageTooLargeException()
        assertEquals("IMAGE_TOO_LARGE", ex.code)
    }

    @Test
    fun testOfflineEngineValidationAcrossCategories() {
        // 1. Simple arithmetic 2*5
        val solArithmetic = SmartMathEngine.solve("2*5", "en")
        assertTrue("2*5 should be recognized by engine", SmartMathEngine.canSolve("2*5"))
        assertTrue("2*5 should pass mathematical validation", SolveMathUseCase.isMathematicallyValid(solArithmetic, "2*5"))
        assertEquals("10", solArithmetic.finalAnswer)

        // 2. Linear equation 2x + 5 = 15
        val solLinear = SmartMathEngine.solve("2x + 5 = 15", "en")
        assertTrue("2x + 5 = 15 should pass mathematical validation", SolveMathUseCase.isMathematicallyValid(solLinear, "2x + 5 = 15"))

        // 3. Transcendental calculus must now be solved cleanly 100% offline
        val transcendentalDerivative = "d/dx(sin(x))"
        val solTranscendental = SmartMathEngine.solve(transcendentalDerivative, "en")
        assertTrue(
            "Transcendental derivative d/dx(sin(x)) should be solved offline and pass validation",
            SolveMathUseCase.isMathematicallyValid(solTranscendental, transcendentalDerivative)
        )
        assertTrue(solTranscendental.finalAnswer.contains("cos(x)"))

        val transcendentalIntegral = "∫(cos(x))dx"
        val solIntegral = SmartMathEngine.solve(transcendentalIntegral, "en")
        assertTrue(
            "Transcendental integral ∫(cos(x))dx should be solved offline and pass validation",
            SolveMathUseCase.isMathematicallyValid(solIntegral, transcendentalIntegral)
        )
        assertTrue(solIntegral.finalAnswer.contains("sin(x)"))
    }

    @Test
    fun testOfflineEndToEndScenariosAndSafeFallback() {
        // A. Multi-term linear equation: 3x + 5 = 2x + 15
        val multiLinear = "3x + 5 = 2x + 15"
        assertTrue(SmartMathEngine.canSolve(multiLinear))
        val solMultiLinear = SmartMathEngine.solve(multiLinear, "en")
        assertTrue(SolveMathUseCase.isMathematicallyValid(solMultiLinear, multiLinear))
        assertTrue(solMultiLinear.finalAnswer.contains("10"))

        // B. Hindi Time & Work word problem now solves cleanly offline (15/8 days)
        val wordProblem = "A किसी काम को 5 दिन में करता है और B उस काम को 3 दिन में करता है तो दोनों कितने दिन में करेंगे?"
        val solWordProblem = SmartMathEngine.solve(wordProblem, "hi")
        assertTrue(
            "Hindi Time & Work word problem should now be solved accurately offline",
            SolveMathUseCase.isMathematicallyValid(solWordProblem, wordProblem)
        )
        assertTrue(solWordProblem.finalAnswer.contains("15/8"))

        // B2. Unparseable non-math prose returns safe offline guidance without asking for Internet or AI
        val nonMathProse = "आज मौसम बहुत अच्छा है"
        val solNonMath = SmartMathEngine.solve(nonMathProse, "hi")
        assertFalse(
            "Non-math prose should return offline-limited guidance",
            SolveMathUseCase.isMathematicallyValid(solNonMath, nonMathProse)
        )
        assertFalse("Fallback must not ask for Internet", solNonMath.approach.contains("Internet", ignoreCase = true))
        assertFalse("Fallback must not mention Gemini", solNonMath.approach.contains("Gemini", ignoreCase = true))

        // C. Indic numeral canonical normalization & solve: २ × ५
        val indicInput = "२ × ५"
        val canonical = EquationNormalizer.normalize(indicInput)
        assertEquals("2 * 5", canonical)
        assertTrue(SmartMathEngine.canSolve(canonical))
        val solIndic = SmartMathEngine.solve(canonical, "hi")
        assertTrue(SolveMathUseCase.isMathematicallyValid(solIndic, canonical))
        assertEquals("10", solIndic.finalAnswer)
    }
}
