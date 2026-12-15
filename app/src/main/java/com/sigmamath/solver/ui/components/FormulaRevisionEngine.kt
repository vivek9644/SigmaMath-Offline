package com.sigmamath.solver.ui.components

import com.sigmamath.solver.data.model.MathFormula
import kotlin.math.roundToInt
import kotlin.random.Random

enum class QuizQuestionType {
    /** Shows the formula's title; student picks the matching math expression. */
    FORMULA_FROM_TITLE,
    /** Shows the math expression; student picks the matching formula title. */
    TITLE_FROM_FORMULA
}

data class FormulaQuizQuestion(
    val targetFormula: MathFormula,
    val type: QuizQuestionType,
    val options: List<MathFormula>,
    val correctIndex: Int
)

/**
 * Pure offline revision & active-recall quiz generator for Board, SSC, and JEE formula prep.
 */
object FormulaRevisionEngine {

    /**
     * Generates up to [maxQuestions] multiple-choice questions from [deck].
     * Distractors are prioritized from the same math category first (for realistic exam challenge)
     * and gracefully supplemented from [allFormulas] when a filtered deck has fewer than 4 items.
     */
    fun buildQuizQuestions(
        deck: List<MathFormula>,
        allFormulas: List<MathFormula>,
        maxQuestions: Int = 8,
        random: Random = Random.Default
    ): List<FormulaQuizQuestion> {
        if (deck.isEmpty() || maxQuestions <= 0) return emptyList()

        val uniquePool = (deck + allFormulas).distinctBy { it.id }
        val shuffledTargets = deck.distinctBy { it.id }.shuffled(random).take(maxQuestions)

        return shuffledTargets.mapIndexed { idx, target ->
            val questionType = if (idx % 2 == 0) {
                QuizQuestionType.FORMULA_FROM_TITLE
            } else {
                QuizQuestionType.TITLE_FROM_FORMULA
            }

            val sameCategoryDistractors = uniquePool
                .filter { it.id != target.id && it.category.equals(target.category, ignoreCase = true) }
                .shuffled(random)

            val otherDistractors = uniquePool
                .filter { it.id != target.id && !it.category.equals(target.category, ignoreCase = true) }
                .shuffled(random)

            val targetExpr = target.formula.trim()
            val targetTitleEn = target.title.trim().lowercase()
            val targetTitleHi = target.titleHi.trim().lowercase()

            val seenExprs = mutableSetOf(targetExpr)
            val seenTitlesEn = mutableSetOf(targetTitleEn)
            val seenTitlesHi = mutableSetOf<String>().apply {
                if (targetTitleHi.isNotEmpty()) add(targetTitleHi)
            }

            val distractors = mutableListOf<MathFormula>()
            for (candidate in (sameCategoryDistractors + otherDistractors)) {
                if (distractors.size >= 3) break
                val expr = candidate.formula.trim()
                val titleEn = candidate.title.trim().lowercase()
                val titleHi = candidate.titleHi.trim().lowercase()

                if (expr in seenExprs || titleEn in seenTitlesEn) continue
                if (titleHi.isNotEmpty() && titleHi in seenTitlesHi) continue

                distractors.add(candidate)
                seenExprs.add(expr)
                seenTitlesEn.add(titleEn)
                if (titleHi.isNotEmpty()) seenTitlesHi.add(titleHi)
            }

            val options = (listOf(target) + distractors).shuffled(random)
            val correctIndex = options.indexOfFirst { it.id == target.id }.coerceAtLeast(0)

            FormulaQuizQuestion(
                targetFormula = target,
                type = questionType,
                options = options,
                correctIndex = correctIndex
            )
        }
    }

    fun calculateMasteryPercent(correct: Int, total: Int): Int {
        if (total <= 0) return 0
        return ((correct.toFloat() / total.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
    }

    fun getResultTier(percent: Int, isHindi: Boolean): Pair<String, String> {
        return when {
            percent >= 90 -> if (isHindi) {
                "शानदार पकड़! परीक्षा के लिए तैयार" to "आपकी सूत्र स्मृति बोर्ड, SSC और JEE स्तर पर बेहद मज़बूत है।"
            } else {
                "Outstanding! Exam Ready" to "Your formula recall is sharp and ready for Board, SSC & JEE exams."
            }
            percent >= 70 -> if (isHindi) {
                "बहुत बढ़िया प्रदर्शन!" to "ज़्यादातर सूत्र आपको याद हैं—छूटे हुए सूत्रों को बुकमार्क कर दोहराएँ।"
            } else {
                "Great Job!" to "You know most formulas well — bookmark missed ones for quick review."
            }
            percent >= 45 -> if (isHindi) {
                "अच्छी शुरुआत, थोड़ा और अभ्यास करें" to "फ़्लैशकार्ड मोड में 2 मिनट रिवीज़न करने से स्कोर तेज़ी से बढ़ेगा।"
            } else {
                "Good Progress — Keep Practicing" to "A quick 2-minute Flashcard session will lock these formulas in."
            }
            else -> if (isHindi) {
                "अभ्यास जारी रखें!" to "पहले फ़्लैशकार्ड से सूत्र दोहराएँ, फिर दोबारा मिनी क्विज़ खेलें।"
            } else {
                "Keep Going!" to "Review the cards in Flashcard mode first, then retry this Mini Quiz."
            }
        }
    }
}
