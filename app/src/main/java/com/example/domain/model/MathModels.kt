package com.example.domain.model

data class MathStep(
    val stepNumber: Int,
    val titleEn: String,
    val titleHi: String,
    val detailEn: String,
    val detailHi: String,
    val formulaEn: String? = null,
    val formulaHi: String? = null,
    val expression: String? = null
)

data class MathSolution(
    val equation: String,
    val category: String,
    val finalAnswer: String,
    val steps: List<MathStep>,
    val alternateSteps: List<MathStep> = emptyList(),
    val alternateMethodNameEn: String? = null,
    val alternateMethodNameHi: String? = null,
    val verificationProof: String? = null,
    val executionTimeMs: Long = 0L,
    val canGraph: Boolean = false,
    val graphExpression: String? = null,
    val roots: List<Double> = emptyList(),
    val isSuccess: Boolean = true,
    val errorMessage: String? = null
)

data class FormulaItem(
    val id: Long = 0,
    val titleEn: String,
    val titleHi: String,
    val category: String,
    val formula: String,
    val descriptionEn: String,
    val descriptionHi: String,
    val example: String
)
