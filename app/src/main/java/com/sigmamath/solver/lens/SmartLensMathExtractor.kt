package com.sigmamath.solver.lens

import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.data.engine.WordProblemSolver
import com.sigmamath.solver.domain.usecase.SolveMathUseCase

/**
 * Solver-verified math extractor for Smart Lens (Live Drag HUD, Drop Capture, OCR & Mini Answer Pill).
 * Bridges [EquationNormalizer] candidate extraction with [SmartMathEngine] validation so that
 * noisy lines like `"Q1. Solve 2x + 5 = 15 for x"` or `"यदि 3x - 7 = 14 है तो x का मान ज्ञात करें"`
 * reliably produce a clean equation AND an instant verified answer without false positives on prose.
 */
object SmartLensMathExtractor {

    data class SolvableMathMatch(
        val expression: String,
        val finalAnswer: String
    )

    private val PURE_NUMBER_ONLY_REGEX = Regex("""^[-+]?\d+(?:\.\d+)?$""")

    /**
     * Attempts to extract and verify the best solvable math expression (or word problem) from [rawText].
     * Returns `null` if no mathematically valid, offline-solvable candidate exists.
     */
    fun extractBestSolvable(rawText: String, lang: String = "en"): SolvableMathMatch? {
        val cleanedRaw = EquationNormalizer.stripTrailingMcqOptions(rawText.trim())
        if (cleanedRaw.length < 2) return null
        if (InputIntelligenceManager.SensitiveClipboardFilter.isSensitiveContent(cleanedRaw)) return null

        val candidates = LinkedHashSet<String>()

        val normalizedFull = EquationNormalizer.normalize(cleanedRaw)
        val cleanSpans = EquationNormalizer.extractCandidateMathSpans(cleanedRaw).take(6)

        // 1. Prefer crisp symbolic equations/expressions (strips "यदि ... है तो x का मान", "for x", "(CBSE 2024)", "• A) 19")
        cleanSpans.forEach { candidates.add(it) }

        // 2. Include full normalized text for word problems (e.g., Time & Work, Mensuration, Probability)
        //    or direct math expressions that weren't covered by symbolic spans
        val looksLikeWordProblem = WordProblemSolver.looksLikeWordProblem(normalizedFull) ||
            WordProblemSolver.canSolve(normalizedFull)
        if (normalizedFull.isNotBlank() &&
            (looksLikeWordProblem || EquationNormalizer.isLikelyMathExpression(normalizedFull))
        ) {
            candidates.add(normalizedFull)
        }

        // 3. Evaluate up to 6 distinct candidates against SmartMathEngine with strict validity check
        var checked = 0
        for (candidate in candidates) {
            if (checked >= 6) break
            val clean = candidate.trim()
            if (clean.length < 2 || PURE_NUMBER_ONLY_REGEX.matches(clean)) continue
            if (!InputIntelligenceManager.SensitiveClipboardFilter.isSafeMathExpression(clean)) continue
            // Reject corrupted mid-string question marks or unbalanced parentheses (e.g., "12 + 24 / 4 * 2 - 5? * A) 19")
            val isWordProb = WordProblemSolver.looksLikeWordProblem(clean) || WordProblemSolver.canSolve(clean)
            if (!isWordProb && (clean.contains('?') || !hasBalancedParentheses(clean))) continue
            checked++

            val sol = try {
                SmartMathEngine.solveOrNull(clean, lang)
            } catch (_: Exception) {
                null
            }

            if (sol != null &&
                !SmartMathEngine.isOfflineLimited(sol) &&
                sol.finalAnswer.isNotBlank() &&
                SolveMathUseCase.isMathematicallyValid(sol, clean)
            ) {
                return SolvableMathMatch(
                    expression = clean,
                    finalAnswer = sol.finalAnswer.trim()
                )
            }
        }
        return null
    }

    private fun hasBalancedParentheses(expr: String): Boolean {
        var depth = 0
        for (ch in expr) {
            when (ch) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth < 0) return false
                }
            }
        }
        return depth == 0
    }

    /**
     * Enriches a [ContextTextDetectionResult] with solver-verified math extraction:
     * - If a clean solvable equation/word-problem is found inside the detected text, upgrades
     *   the context to [TextRecognitionScope.MATH] with the clean isolated expression AND instant answer.
     * - Preserves pure non-math Word/Sentence/Paragraph results untouched.
     */
    fun enrichDetectedContext(
        detected: ContextTextDetectionResult,
        lang: String = "en"
    ): Pair<ContextTextDetectionResult, String?> {
        val match = extractBestSolvable(detected.text, lang)
        return if (match != null) {
            val upgraded = detected.copy(
                text = match.expression,
                scope = TextRecognitionScope.MATH,
                isMath = true
            )
            upgraded to match.finalAnswer
        } else {
            detected to null
        }
    }
}
