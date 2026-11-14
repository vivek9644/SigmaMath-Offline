package com.sigmamath.solver.data.model

data class FormulaCategory(
    val id: String,
    val titleHi: String,
    val titleEn: String,
    val iconType: String,
    val formulaCount: Int,
    val descriptionHi: String,
    val descriptionEn: String
)

data class FormulaVariable(
    val symbol: String,
    val nameHi: String,
    val nameEn: String,
    val defaultVal: String = "1",
    val hint: String = ""
)

data class FormulaItem(
    val id: String,
    val categoryId: String,
    val nameHi: String,
    val nameEn: String,
    val formula: String,
    val explanationHi: String,
    val explanationEn: String,
    val example: String,
    var isStarred: Boolean = false,
    val variables: List<FormulaVariable> = emptyList(),
    val calculationType: String? = null, // e.g. "pythagoras", "quadratic", "circle_area", "cylinder_vol", "compound_interest", "sphere_vol", "kinetic_energy", "ohm_law"
    val isCustom: Boolean = false,
    val customNote: String = ""
)

data class FormulaQuizQuestion(
    val id: String,
    val formulaId: String,
    val questionHi: String,
    val questionEn: String,
    val formulaDisplay: String,
    val optionsHi: List<String>,
    val optionsEn: List<String>,
    val correctIndex: Int,
    val explanationHi: String,
    val explanationEn: String
)

data class OfflineMathPackage(
    val id: String,
    val nameHi: String,
    val nameEn: String,
    val sizeMb: Double,
    val descriptionHi: String,
    val descriptionEn: String,
    val isInstalled: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 1.0f,
    val categoryTags: List<String> = emptyList()
)

data class DailyFormula(
    val titleHi: String,
    val titleEn: String,
    val formula: String,
    val explanationHi: String,
    val explanationEn: String,
    val application: String
)
