package com.sigmamath.solver.domain.usecase

import com.sigmamath.solver.core.util.Logger
import com.sigmamath.solver.core.util.Result
import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.data.repository.MathRepository
import com.sigmamath.solver.domain.exception.ErrorHandler
import com.sigmamath.solver.domain.exception.MathSolverException
import com.sigmamath.solver.lens.EquationNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Pure Offline Math Router & Domain Use Case.
 * Evaluates all math queries deterministically on-device via SmartMathEngine + Room cache (< 30ms).
 */
class SolveMathUseCase(
    private val repository: MathRepository
) {
    companion object {
        private const val TAG = "SolveMathUseCase"

        /**
         * Rigorous multi-tier mathematical result validation
         */
        fun isMathematicallyValid(solution: MathSolution, @Suppress("UNUSED_PARAMETER") rawEquation: String = ""): Boolean {
            if (SmartMathEngine.isOfflineLimited(solution)) return false
            if (solution.category.equals(SmartMathEngine.OFFLINE_UNSOLVABLE_CATEGORY, ignoreCase = true)) return false

            val ans = solution.finalAnswer.trim()
            if (ans.isBlank()) return false
            if (ans.contains("Cannot be solved offline", ignoreCase = true) ||
                ans.contains("ऑफ़लाइन में यह हल नहीं हो सकता", ignoreCase = true)) return false

            if (ans.contains("NaN", ignoreCase = true)) return false
            if (ans.contains("Infinity", ignoreCase = true)) return false
            if (ans.contains("Undefined", ignoreCase = true) || ans.contains("अपरिभाषित", ignoreCase = true)) return false

            if (solution.steps.isEmpty()) return false
            if (solution.steps.all { it.expression.isBlank() }) return false

            return true
        }
    }

    suspend operator fun invoke(
        equation: String,
        language: String,
        forceRefresh: Boolean = false
    ): Result<MathSolution> = withContext(Dispatchers.IO) {
        val trimmed = equation.trim()
        if (trimmed.isBlank()) {
            return@withContext Result.Error(MathSolverException.ValidationException.EmptyEquationException())
        }

        val canonical = EquationNormalizer.normalize(trimmed).trim()
        val targetEq = canonical.ifBlank { trimmed }

        try {
            Logger.d("Offline Solver: Evaluating '$targetEq'", TAG)
            val solution = repository.solveAndSave(
                equation = targetEq,
                language = language,
                forceRefresh = forceRefresh
            )
            Result.Success(solution)
        } catch (e: Exception) {
            val solverException = ErrorHandler.handle(e)
            Result.Error(solverException)
        }
    }
}
