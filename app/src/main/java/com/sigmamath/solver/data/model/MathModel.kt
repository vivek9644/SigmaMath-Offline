package com.sigmamath.solver.data.model

data class AlternativeMethod(
    val methodName: String,
    val methodNameEn: String = "",
    val steps: List<SolutionStep> = emptyList(),
    val finalAnswer: String = ""
)

data class MathGraphData(
    val functionExpression: String,
    val roots: List<Double> = emptyList(),
    val vertex: Pair<Double, Double>? = null,
    val yIntercept: Double? = null,
    val domainMin: Double = -6.0,
    val domainMax: Double = 6.0,
    val isPlotCalculated: Boolean = true
)

data class SolutionStep(
    val stepNumber: Int,
    val title: String,
    val explanation: String,
    val expression: String,
    val tip: String? = null,
    val ruleApplied: String? = null,
    val subSteps: List<String> = emptyList()
)

data class MathSolution(
    val problem: String,
    val category: String,
    val finalAnswer: String,
    val approach: String,
    val steps: List<SolutionStep>,
    val coreConcept: String? = null,
    val formulaUsed: String? = null,
    val verification: String? = null,
    val commonMistakes: String? = null,
    val proTip: String? = null,
    val alternativeMethods: List<AlternativeMethod> = emptyList(),
    val graphData: MathGraphData? = null,
    val isAiGenerated: Boolean = false,
    val language: String = "auto"
) {
    /**
     * Automatically detects whether this solution was formulated in Hindi (Devanagari) or English.
     * Guarantees Text-to-Speech always speaks in the exact language of the answer.
     */
    fun detectLanguage(): String {
        val sampleText = buildString {
            append(approach).append(" ")
            append(finalAnswer).append(" ")
            steps.forEach { step ->
                append(step.title).append(" ")
                append(step.explanation).append(" ")
            }
        }
        return if (sampleText.any { it in '\u0900'..'\u097F' }) "hi" else "en"
    }
}

data class MathFormula(
    val id: String,
    val title: String,
    val titleHi: String,
    val category: String,
    val formula: String,
    val description: String,
    val descriptionHi: String,
    val example: String,
    val isCustom: Boolean = false
)

enum class ErrorType {
    INVALID_INPUT,
    DATABASE,
    TIMEOUT,
    UNKNOWN
}

sealed class MathUiState {
    object Idle : MathUiState()
    object Loading : MathUiState()
    data class Success(val solution: MathSolution) : MathUiState()
    data class Error(
        val message: String,
        val errorType: ErrorType,
        val retryable: Boolean = false,
        val errorCode: String? = null
    ) : MathUiState()
}

sealed class SolverUiState {
    object Idle : SolverUiState()
    data class Solving(
        val statusMessage: String? = null,
        val statusMessageHi: String? = null
    ) : SolverUiState()
    data class Solved(val solution: MathSolution) : SolverUiState()
    data class Error(
        val message: String,
        val messageHi: String,
        val errorCode: String = "ERROR",
        val isRetryable: Boolean = false,
        val errorType: ErrorType = ErrorType.UNKNOWN,
        val failedEquation: String? = null
    ) : SolverUiState()
}

