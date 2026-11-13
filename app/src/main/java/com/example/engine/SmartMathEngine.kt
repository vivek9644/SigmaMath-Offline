package com.example.engine

import com.example.domain.model.MathSolution
import com.example.domain.model.MathStep
import com.example.engine.solvers.*

object SmartMathEngine {

    fun solve(rawInput: String): MathSolution {
        val startTime = System.currentTimeMillis()
        val trimmed = rawInput.trim()

        if (trimmed.isEmpty()) {
            return MathSolution(
                equation = "",
                category = "General",
                finalAnswer = "0",
                steps = emptyList(),
                isSuccess = true,
                executionTimeMs = System.currentTimeMillis() - startTime
            )
        }

        val normalized = trimmed
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace("²", "^2")
            .replace("³", "^3")

        val clean = normalized.replace(" ", "")
        val cleanLower = clean.lowercase()

        val solution: MathSolution = try {
            when {
                // 1. Matrix operations: det, inv, transpose, matrix add/sub/mul, or bracketed semicolon notation
                cleanLower.startsWith("det") ||
                        cleanLower.startsWith("inv") ||
                        cleanLower.startsWith("transpose") ||
                        cleanLower.contains("^-1") ||
                        cleanLower.contains("^t") ||
                        cleanLower.contains("]*[") ||
                        cleanLower.contains("]+[") ||
                        cleanLower.contains("]-[") ||
                        (cleanLower.startsWith("[") && cleanLower.contains(";")) ||
                        (cleanLower.startsWith("|[") && cleanLower.endsWith("]|")) -> {
                    MatrixSolver.solve(normalized)
                }

                // 2. Calculus: d/dx, diff, int, ∫, lim
                cleanLower.startsWith("d/dx") ||
                        cleanLower.startsWith("diff") ||
                        cleanLower.contains("'") ||
                        cleanLower.startsWith("int") ||
                        cleanLower.startsWith("∫") ||
                        cleanLower.contains("dx") ||
                        cleanLower.startsWith("lim") -> {
                    CalculusSolver.solve(normalized)
                }

                // 3. Statistics & Combinatorics: nPr, nCr, 5C2, 5P2, fact, !, mean, median, mode, stats, variance, sd
                cleanLower.contains("npr") ||
                        cleanLower.contains("ncr") ||
                        Regex("""\d+[cp]\d+""").containsMatchIn(cleanLower) ||
                        cleanLower.endsWith("!") ||
                        cleanLower.startsWith("fact(") ||
                        cleanLower.startsWith("mean(") ||
                        cleanLower.startsWith("median(") ||
                        cleanLower.startsWith("mode(") ||
                        cleanLower.startsWith("stats(") ||
                        cleanLower.startsWith("variance(") ||
                        cleanLower.startsWith("sd(") -> {
                    StatsSolver.solve(normalized)
                }

                // 4. Logarithms & Exponents: log, ln, log2, or exponential equation a^(...x...)=b
                cleanLower.startsWith("log") ||
                        cleanLower.startsWith("ln") ||
                        Regex("""(\d+(?:\.\d+)?|e)\^\(?[^)=]*x[^)=]*\)?=""").containsMatchIn(cleanLower) -> {
                    LogSolver.solve(normalized)
                }

                // 5. Trigonometry: sin, cos, tan, cot, sec, csc, or deg<->rad conversions
                cleanLower.contains("sin") ||
                        cleanLower.contains("cos") ||
                        cleanLower.contains("tan") ||
                        cleanLower.contains("cot") ||
                        cleanLower.contains("sec") ||
                        cleanLower.contains("csc") ||
                        cleanLower.contains("torad") ||
                        cleanLower.contains("todeg") ||
                        (cleanLower.contains("deg") && cleanLower.contains("rad")) -> {
                    TrigonometrySolver.solve(normalized)
                }

                // 6. Algebra: equations with '=' or algebraic variables x/y/z
                cleanLower.contains("=") ||
                        cleanLower.contains("x") ||
                        cleanLower.contains("y") ||
                        cleanLower.contains("z") -> {
                    AlgebraSolver.solve(normalized)
                }

                // 7. Arithmetic: BODMAS, mixed fractions, percentages, sqrt
                else -> {
                    ArithmeticSolver.solve(normalized)
                }
            }
        } catch (e: Exception) {
            MathSolution(
                equation = trimmed,
                category = "Syntax Error",
                finalAnswer = "Error",
                steps = listOf(
                    MathStep(
                        stepNumber = 1,
                        titleEn = "Syntax Evaluation Notice",
                        titleHi = "समीकरण पार्सिंग सूचना",
                        detailEn = "Could not evaluate expression: ${e.message ?: "Invalid syntax"}",
                        detailHi = "समीकरण को हल करने में त्रुटि: कृपया प्रारूप की जांच करें।"
                    )
                ),
                isSuccess = false,
                errorMessage = e.message
            )
        }

        val elapsed = System.currentTimeMillis() - startTime
        return solution.copy(equation = trimmed, executionTimeMs = elapsed)
    }
}
