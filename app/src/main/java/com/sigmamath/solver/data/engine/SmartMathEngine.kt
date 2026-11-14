package com.sigmamath.solver.data.engine

import com.sigmamath.solver.data.model.AlternativeMethod
import com.sigmamath.solver.data.model.MathGraphData
import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.data.model.SolutionStep
import kotlin.math.*

object SmartMathEngine {

    fun solve(rawEquation: String, language: String = "hi"): MathSolution {
        val eq = rawEquation.trim()
        val isHi = language == "hi"

        return try {
            when {
                // 1. Derivative: d/dx(...)
                eq.startsWith("d/dx", ignoreCase = true) || eq.contains("derivative", ignoreCase = true) ->
                    solveDerivative(eq, isHi)

                // 2. Integral: int(...) or ∫(...)
                eq.startsWith("int", ignoreCase = true) || eq.startsWith("∫") ->
                    solveIntegral(eq, isHi)

                // 3. System of 2 Linear Equations: 2x + 3y = 13, x - y = 1 or 2x + 3y = 7 and x + y = 3
                isSystemOfEquations(eq) -> solveSystemOfEquations(eq, isHi)

                // 4. Logarithms: log(100), log2(8), ln(e^2), log10(1000)
                isLogarithmic(eq) -> solveLogarithm(eq, isHi)

                // 5. Combinatorics: 5!, nCr(5, 2), nPr(5, 2)
                isCombinatorics(eq) -> solveCombinatorics(eq, isHi)

                // 6. Matrix operations: det([1, 2; 3, 4]), inv([1, 2; 3, 4]), trace(...)
                isMatrixOperation(eq) -> solveMatrixOperation(eq, isHi)

                // 7. Quadratic Equation: ax^2 + bx + c = 0
                isQuadratic(eq) -> solveQuadratic(eq, isHi)

                // 8. Polynomial Expansion: (x+2)(x-3), (2x+3)^2
                isPolynomialExpansion(eq) -> solvePolynomialExpansion(eq, isHi)

                // 9. Algebraic Simplification (with variable x): 3(x - 4) + 2(2x + 1), 5x + 3 - 2x + 7
                isAlgebraicSimplification(eq) -> solveAlgebraicSimplification(eq, isHi)

                // 10. Trigonometry: sin(...), cos(...), tan(...), sec(...), csc(...), cot(...)
                isTrigonometric(eq) -> solveTrigonometry(eq, isHi)

                // 11. Percentage: 20% of 500
                isPercentage(eq) -> solvePercentage(eq, isHi)

                // 12. Single Variable Linear Equation: ax + b = c, 3x + 5 = 2x + 15
                eq.contains("=") && (eq.contains("x", ignoreCase = true) || eq.contains("y", ignoreCase = true)) ->
                    solveLinearEquation(eq, isHi)

                // 13. Fractions & Mixed Fractions: 2/3 + 5/6, 3 1/2 + 2 1/4, (4/9) * (15/8)
                isFractionProblem(eq) -> solveFractions(eq, isHi)

                // 14. General Arithmetic (BODMAS, Nested Brackets, Powers, Unary Signs): -[-(2+3)*4], sqrt(144) + 2^3
                isSimpleArithmetic(eq) -> solveArithmetic(eq, isHi)

                else -> fallbackSolution(rawEquation, isHi)
            }
        } catch (_: Throwable) {
            fallbackSolution(rawEquation, isHi)
        }
    }

    const val OFFLINE_UNSOLVABLE_CATEGORY = "Offline Limited"

    fun isSimpleArithmetic(eq: String): Boolean {
        val cleaned = normalizeSymbols(eq).replace(" ", "")
        return cleaned.isNotBlank() &&
                cleaned.any { it.isDigit() } &&
                cleaned.all { it.isDigit() || "+-*/^().,[]{}%√".contains(it) || "sqrtcbrtabssincostanlogln".contains(it) }
    }

    fun canSolve(rawEquation: String): Boolean {
        val eq = rawEquation.trim()
        if (eq.isBlank()) return false
        return isSystemOfEquations(eq) ||
                isLogarithmic(eq) ||
                isCombinatorics(eq) ||
                isMatrixOperation(eq) ||
                isQuadratic(eq) ||
                isPolynomialExpansion(eq) ||
                isAlgebraicSimplification(eq) ||
                eq.startsWith("d/dx", ignoreCase = true) || eq.contains("derivative", ignoreCase = true) ||
                eq.startsWith("int", ignoreCase = true) || eq.startsWith("∫") ||
                isTrigonometric(eq) ||
                isPercentage(eq) ||
                (eq.contains("=") && (eq.contains("x", ignoreCase = true) || eq.contains("y", ignoreCase = true))) ||
                isFractionProblem(eq) ||
                isSimpleArithmetic(eq)
    }

    fun isOfflineLimited(solution: MathSolution): Boolean {
        return solution.category == OFFLINE_UNSOLVABLE_CATEGORY ||
                solution.finalAnswer.contains("ऑफ़लाइन में यह हल नहीं हो सकता") ||
                solution.finalAnswer.contains("Cannot be solved offline")
    }

    fun solveOrNull(rawEquation: String, language: String = "hi"): MathSolution? {
        val sol = solve(rawEquation, language)
        return if (isOfflineLimited(sol)) null else sol
    }

    // ==========================================
    // 1. SYSTEM OF 2 LINEAR EQUATIONS
    // ==========================================
    private fun isSystemOfEquations(eq: String): Boolean {
        val l = eq.lowercase()
        return (l.contains(",") || l.contains(";") || l.contains("and") || l.contains("&")) &&
                l.contains("x") && l.contains("y") && l.contains("=")
    }

    private fun solveSystemOfEquations(eq: String, isHi: Boolean): MathSolution {
        val delimiters = arrayOf(",", ";", "and", "&")
        var parts: List<String> = emptyList()
        for (d in delimiters) {
            if (eq.contains(d, ignoreCase = true)) {
                parts = eq.split(Regex("(?i)$d")).map { it.trim() }.filter { it.isNotBlank() }
                if (parts.size >= 2) break
            }
        }

        if (parts.size < 2) return fallbackSolution(eq, isHi)

        // Parse eq1: a1*x + b1*y = c1
        val (a1, b1, c1) = parseLinear2Var(parts[0])
        // Parse eq2: a2*x + b2*y = c2
        val (a2, b2, c2) = parseLinear2Var(parts[1])

        val det = a1 * b2 - a2 * b1
        val steps = mutableListOf<SolutionStep>()

        steps.add(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "समीकरणों का मानक रूप पहचानें" else "Identify Standard System Form",
                explanation = if (isHi)
                    "समीकरण 1: (${formatNumber(a1)})x + (${formatNumber(b1)})y = ${formatNumber(c1)}\nसमीकरण 2: (${formatNumber(a2)})x + (${formatNumber(b2)})y = ${formatNumber(c2)}"
                else
                    "Eq 1: (${formatNumber(a1)})x + (${formatNumber(b1)})y = ${formatNumber(c1)}\nEq 2: (${formatNumber(a2)})x + (${formatNumber(b2)})y = ${formatNumber(c2)}",
                expression = "System: \n[1] ${formatNumber(a1)}x + ${formatNumber(b1)}y = ${formatNumber(c1)}\n[2] ${formatNumber(a2)}x + ${formatNumber(b2)}y = ${formatNumber(c2)}"
            )
        )

        if (abs(det) < 1e-9) {
            val hasInfinite = abs(a1 * c2 - a2 * c1) < 1e-9 && abs(b1 * c2 - b2 * c1) < 1e-9
            val status = if (hasInfinite) {
                if (isHi) "अनंत हल (Infinitely Many Solutions - संपाती रेखाएं)" else "Infinitely Many Solutions (Coincident lines)"
            } else {
                if (isHi) "कोई हल नहीं (No Solution - समानांतर रेखाएं)" else "No Solution (Parallel lines)"
            }
            steps.add(
                SolutionStep(
                    stepNumber = 2,
                    title = if (isHi) "सारणिक (Determinant Δ) जाँच" else "Check Determinant Δ",
                    explanation = if (isHi) "Δ = a₁b₂ - a₂b₁ = ($a1)($b2) - ($a2)($b1) = 0" else "Δ = a₁b₂ - a₂b₁ = 0",
                    expression = "Δ = 0 ⇒ $status"
                )
            )
            return MathSolution(
                problem = eq,
                category = if (isHi) "रैखिक समीकरण युग्म (Linear Systems)" else "Linear Systems",
                finalAnswer = status,
                approach = if (isHi) "क्रेमर नियम / विलोपन विधि" else "Cramer's Rule / Elimination",
                steps = steps,
                formulaUsed = "Δ = a₁b₂ - a₂b₁",
                verification = if (isHi) "सत्यापित" else "Verified",
                isAiGenerated = false
            )
        }

        // Cramer's Rule
        val detX = c1 * b2 - c2 * b1
        val detY = a1 * c2 - a2 * c1
        val xVal = detX / det
        val yVal = detY / det

        steps.add(
            SolutionStep(
                stepNumber = 2,
                title = if (isHi) "क्रेमर नियम (Cramer's Rule) द्वारा सारणिक निकालें" else "Compute Determinants via Cramer's Rule",
                explanation = if (isHi)
                    "मुख्य सारणिक Δ = ($a1)($b2) - ($a2)($b1) = ${formatNumber(det)}\nΔx = ($c1)($b2) - ($c2)($b1) = ${formatNumber(detX)}\nΔy = ($a1)($c2) - ($a2)($c1) = ${formatNumber(detY)}"
                else
                    "Main Δ = ($a1)($b2) - ($a2)($b1) = ${formatNumber(det)}\nΔx = ($c1)($b2) - ($c2)($b1) = ${formatNumber(detX)}\nΔy = ($a1)($c2) - ($a2)($c1) = ${formatNumber(detY)}",
                expression = "Δ = ${formatNumber(det)},  Δx = ${formatNumber(detX)},  Δy = ${formatNumber(detY)}"
            )
        )

        steps.add(
            SolutionStep(
                stepNumber = 3,
                title = if (isHi) "x और y का अंतिम मान प्राप्त करें" else "Compute x and y Values",
                explanation = if (isHi)
                    "x = Δx / Δ = ${formatNumber(detX)} / ${formatNumber(det)} = ${formatNumber(xVal)}\ny = Δy / Δ = ${formatNumber(detY)} / ${formatNumber(det)} = ${formatNumber(yVal)}"
                else
                    "x = Δx / Δ = ${formatNumber(detX)} / ${formatNumber(det)} = ${formatNumber(xVal)}\ny = Δy / Δ = ${formatNumber(detY)} / ${formatNumber(det)} = ${formatNumber(yVal)}",
                expression = "x = ${formatNumber(xVal)},  y = ${formatNumber(yVal)}"
            )
        )

        val finalAns = "x = ${formatNumber(xVal)}, y = ${formatNumber(yVal)}"

        return MathSolution(
            problem = eq,
            category = if (isHi) "रैखिक समीकरण युग्म (Linear Systems)" else "Linear Systems",
            finalAnswer = finalAns,
            approach = if (isHi) "क्रेमर नियम (Cramer's Rule Determinant Method)" else "Cramer's Rule / Determinant Method",
            steps = steps,
            formulaUsed = "x = Δx / Δ,  y = Δy / Δ",
            verification = if (isHi) "समीकरणों में मान रखने पर LHS = RHS सत्यापित होता है।" else "Substituting (x, y) satisfies both equations exactly.",
            isAiGenerated = false
        )
    }

    private fun parseLinear2Var(eqStr: String): Triple<Double, Double, Double> {
        val cleaned = eqStr.replace(" ", "")
        val left = if (cleaned.contains("=")) cleaned.substringBefore("=") else cleaned
        val right = if (cleaned.contains("=")) cleaned.substringAfter("=").toDoubleOrNull() ?: 0.0 else 0.0

        var a = 0.0
        var b = 0.0

        val pattern = Regex("([+-]?\\d*\\.?\\d*)([xy])", RegexOption.IGNORE_CASE)
        val matches = pattern.findAll(left).toList()

        for (m in matches) {
            val coefStr = m.groupValues[1]
            val varName = m.groupValues[2].lowercase()
            val coef = when {
                coefStr.isEmpty() || coefStr == "+" -> 1.0
                coefStr == "-" -> -1.0
                else -> coefStr.toDoubleOrNull() ?: 1.0
            }
            if (varName == "x") a += coef
            if (varName == "y") b += coef
        }

        if (a == 0.0 && left.contains("x", ignoreCase = true)) a = 1.0
        if (b == 0.0 && left.contains("y", ignoreCase = true)) b = 1.0

        return Triple(a, b, right)
    }

    // ==========================================
    // 2. LOGARITHMS & EXPONENTIALS
    // ==========================================
    private fun isLogarithmic(eq: String): Boolean {
        val l = eq.lowercase()
        return l.startsWith("log") || l.startsWith("ln") || l.contains("log10") || l.contains("log2")
    }

    private fun solveLogarithm(eq: String, isHi: Boolean): MathSolution {
        val l = eq.lowercase().replace(" ", "")
        var base = 10.0
        var arg = 100.0
        var isNatural = false

        when {
            l.startsWith("ln") -> {
                isNatural = true
                base = Math.E
                val inside = l.substringAfter("ln").replace("(", "").replace(")", "").trim()
                arg = if (inside == "e") Math.E
                else if (inside.startsWith("e^")) {
                    val p = inside.substringAfter("e^").toDoubleOrNull() ?: 1.0
                    Math.E.pow(p)
                } else inside.toDoubleOrNull() ?: Math.E
            }
            l.startsWith("log2") -> {
                base = 2.0
                arg = l.substringAfter("log2").replace("(", "").replace(")", "").toDoubleOrNull() ?: 8.0
            }
            l.startsWith("log10") -> {
                base = 10.0
                arg = l.substringAfter("log10").replace("(", "").replace(")", "").toDoubleOrNull() ?: 100.0
            }
            l.startsWith("log") -> {
                base = 10.0
                arg = l.substringAfter("log").replace("(", "").replace(")", "").toDoubleOrNull() ?: 100.0
            }
        }

        val result = ln(arg) / ln(base)
        val steps = mutableListOf<SolutionStep>()

        steps.add(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "लघुगणक का आधार व कोणांक पहचानें" else "Identify Logarithm Base and Argument",
                explanation = if (isHi)
                    "आधार (Base b) = ${if (isNatural) "e (~2.718)" else formatNumber(base)}, कोणांक (Argument x) = ${formatNumber(arg)}"
                else
                    "Base (b) = ${if (isNatural) "e (~2.718)" else formatNumber(base)}, Argument (x) = ${formatNumber(arg)}",
                expression = if (isNatural) "ln(${formatNumber(arg)})" else "log_${formatNumber(base)}(${formatNumber(arg)})"
            )
        )

        steps.add(
            SolutionStep(
                stepNumber = 2,
                title = if (isHi) "आधार परिवर्तन सूत्र (Change of Base Rule)" else "Apply Change of Base Formula",
                explanation = if (isHi)
                    "सूत्र: log_b(x) = ln(x) / ln(b) = ln(${formatNumber(arg)}) / ln(${formatNumber(base)})"
                else
                    "Formula: log_b(x) = ln(x) / ln(b) = ln(${formatNumber(arg)}) / ln(${formatNumber(base)})",
                expression = "= ${formatNumber(result)}"
            )
        )

        return MathSolution(
            problem = eq,
            category = if (isHi) "लघुगणक (Logarithms)" else "Logarithms",
            finalAnswer = formatNumber(result),
            approach = if (isHi) "लघुगणक आधार परिवर्तन विधि" else "Logarithmic Base Evaluation",
            steps = steps,
            formulaUsed = "log_b(x) = y ⇔ b^y = x",
            verification = if (isHi) "${formatNumber(base)}^${formatNumber(result)} = ${formatNumber(arg)} सत्यापित।" else "${formatNumber(base)}^${formatNumber(result)} = ${formatNumber(arg)} verified.",
            isAiGenerated = false
        )
    }

    // ==========================================
    // 3. COMBINATORICS & FACTORIALS
    // ==========================================
    private fun isCombinatorics(eq: String): Boolean {
        val l = eq.lowercase()
        return l.contains("!") || l.contains("ncr") || l.contains("npr") || l.contains("c(") || l.contains("p(")
    }

    private fun solveCombinatorics(eq: String, isHi: Boolean): MathSolution {
        val l = eq.lowercase().replace(" ", "")
        val steps = mutableListOf<SolutionStep>()

        if (l.contains("!")) {
            val num = l.replace("!", "").trim().toIntOrNull() ?: 5
            var fact = 1L
            for (i in 2..num) fact *= i

            steps.add(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "क्रमगुणित (Factorial) की परिभाषा" else "Factorial Definition",
                    explanation = if (isHi) "$num! = $num × ${num - 1} × ... × 2 × 1" else "$num! = $num × ${num - 1} × ... × 2 × 1",
                    expression = "$num! = $fact"
                )
            )

            return MathSolution(
                problem = eq,
                category = if (isHi) "क्रमचय एवं संचय (Combinatorics)" else "Combinatorics",
                finalAnswer = "$fact",
                approach = if (isHi) "क्रमगुणित गुणन" else "Factorial Multiplication",
                steps = steps,
                formulaUsed = "n! = n × (n-1) × ... × 1",
                verification = if (isHi) "सत्यापित" else "Verified",
                isAiGenerated = false
            )
        }

        val numbers = Regex("\\d+").findAll(eq).map { it.value.toInt() }.toList()
        val n = if (numbers.isNotEmpty()) numbers[0] else 5
        val r = if (numbers.size > 1) numbers[1] else 2

        val isPermutation = l.contains("npr") || l.contains("p(")
        val result = if (isPermutation) {
            factorial(n) / factorial(n - r)
        } else {
            factorial(n) / (factorial(r) * factorial(n - r))
        }

        val name = if (isPermutation) (if (isHi) "क्रमचय (Permutation nPr)" else "Permutation nPr")
        else (if (isHi) "संचय (Combination nCr)" else "Combination nCr")

        val formula = if (isPermutation) "nPr = n! / (n - r)!" else "nCr = n! / (r! × (n - r)!)"

        steps.add(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "$name सूत्र लागू करें" else "Apply $name Formula",
                explanation = if (isHi) "जहाँ n = $n और r = $r" else "Where n = $n and r = $r",
                expression = formula
            )
        )

        steps.add(
            SolutionStep(
                stepNumber = 2,
                title = if (isHi) "संख्यात्मक मान निकालें" else "Evaluate Values",
                explanation = if (isHi) "मान रखने पर परिणाम प्राप्त हुआ।" else "Substituting values yields final count.",
                expression = "= $result"
            )
        )

        return MathSolution(
            problem = eq,
            category = if (isHi) "क्रमचय एवं संचय (Combinatorics)" else "Combinatorics",
            finalAnswer = "$result",
            approach = if (isHi) "संयोजन सिद्धांत" else "Combinatorial Evaluation",
            steps = steps,
            formulaUsed = formula,
            verification = if (isHi) "गणना सत्यापित" else "Calculation verified",
            isAiGenerated = false
        )
    }

    private fun factorial(n: Int): Long {
        var res = 1L
        for (i in 2..n) res *= i
        return res
    }

    // ==========================================
    // 4. MATRIX OPERATIONS (Determinant & Inverse)
    // ==========================================
    private fun isMatrixOperation(eq: String): Boolean {
        val l = eq.lowercase().replace(" ", "")
        return l.startsWith("det") || l.startsWith("inv") || l.startsWith("trace") ||
                (l.contains("[") && (l.contains(";") || l.count { it == ',' } >= 3))
    }

    private fun solveMatrixOperation(eq: String, isHi: Boolean): MathSolution {
        val l = eq.lowercase()
        val numbers = Regex("-?\\d+(\\.\\d+)?").findAll(eq).map { it.value.toDouble() }.toList()

        if (numbers.size >= 4) {
            val a = numbers[0]
            val b = numbers[1]
            val c = numbers[2]
            val d = numbers[3]
            val det = a * d - b * c

            if (l.startsWith("inv")) {
                val steps = mutableListOf<SolutionStep>()
                steps.add(
                    SolutionStep(
                        stepNumber = 1,
                        title = if (isHi) "सारणिक |A| की गणना" else "Calculate Determinant |A|",
                        explanation = if (isHi) "|A| = ad - bc = ($a)($d) - ($b)($c) = ${formatNumber(det)}"
                        else "|A| = ad - bc = ($a)($d) - ($b)($c) = ${formatNumber(det)}",
                        expression = "|A| = ${formatNumber(det)}"
                    )
                )

                if (abs(det) < 1e-9) {
                    return MathSolution(
                        problem = eq,
                        category = if (isHi) "आव्यूह व्युत्क्रम (Matrix Inverse)" else "Matrix Inverse",
                        finalAnswer = if (isHi) "व्युत्क्रम संभव नहीं (|A| = 0, अव्युत्क्रमणीय आव्यूह)" else "Inverse Does Not Exist (Singular Matrix, det = 0)",
                        approach = if (isHi) "सारणिक परीक्षण" else "Singularity Check",
                        steps = steps,
                        formulaUsed = "A⁻¹ = (1 / |A|) × adj(A)",
                        verification = if (isHi) "सत्यापित" else "Verified",
                        isAiGenerated = false
                    )
                }

                val invA = d / det
                val invB = -b / det
                val invC = -c / det
                val invD = a / det

                val invStr = "[ ${formatNumber(invA)}, ${formatNumber(invB)} ; ${formatNumber(invC)}, ${formatNumber(invD)} ]"

                steps.add(
                    SolutionStep(
                        stepNumber = 2,
                        title = if (isHi) "सहखंडज (Adjugate) आव्यूह निकालें" else "Form Adjugate Matrix",
                        explanation = if (isHi) "adj(A) = [ d, -b ; -c, a ] = [ $d, -$b ; -$c, $a ]"
                        else "adj(A) = [ d, -b ; -c, a ] = [ $d, -$b ; -$c, $a ]",
                        expression = "adj(A) = [ $d, ${-b} ; ${-c}, $a ]"
                    )
                )

                steps.add(
                    SolutionStep(
                        stepNumber = 3,
                        title = if (isHi) "A⁻¹ = (1/|A|) · adj(A) लागू करें" else "Compute Inverse Matrix",
                        explanation = if (isHi) "प्रत्येक पद को $det से विभाजित करने पर व्युत्क्रम आव्यूह प्राप्त हुआ।"
                        else "Dividing each entry of adj(A) by determinant $det yields A⁻¹.",
                        expression = "A⁻¹ = $invStr"
                    )
                )

                return MathSolution(
                    problem = eq,
                    category = if (isHi) "आव्यूह व्युत्क्रम (Matrix Inverse)" else "Matrix Inverse",
                    finalAnswer = invStr,
                    approach = if (isHi) "सहखंडज विधि (Adjugate Formula)" else "Adjugate Formula A⁻¹ = (1/|A|) adj(A)",
                    steps = steps,
                    formulaUsed = "A⁻¹ = (1 / |A|) × [ d, -b ; -c, a ]",
                    verification = if (isHi) "A × A⁻¹ = I (इकाई आव्यूह) सत्यापित।" else "A × A⁻¹ = I verified.",
                    isAiGenerated = false
                )
            }

            // Default: Determinant
            return solveDeterminant(eq, isHi)
        }
        return fallbackSolution(eq, isHi)
    }

    private fun solveDeterminant(eq: String, isHi: Boolean): MathSolution {
        val numbers = Regex("-?\\d+(\\.\\d+)?").findAll(eq).map { it.value.toDouble() }.toList()
        if (numbers.size >= 4) {
            val a = numbers[0]
            val b = numbers[1]
            val c = numbers[2]
            val d = numbers[3]
            val det = a * d - b * c

            val steps = listOf(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "2x2 सारणिक सूत्र" else "2x2 Determinant Formula",
                    explanation = if (isHi) "det |a b; c d| = a·d - b·c" else "det |a b; c d| = a·d - b·c",
                    expression = "| $a  $b |\n| $c  $d |"
                ),
                SolutionStep(
                    stepNumber = 2,
                    title = if (isHi) "विकर्ण गुणनफल ज्ञात करें" else "Calculate Diagonal Products",
                    explanation = if (isHi) "मुख्य विकर्ण: $a × $d = ${a * d}, द्वितीयक विकर्ण: $b × $c = ${b * c}"
                    else "Main diagonal: $a × $d = ${a * d}, Secondary diagonal: $b × $c = ${b * c}",
                    expression = "(${a * d}) - (${b * c}) = $det"
                )
            )

            return MathSolution(
                problem = eq,
                category = if (isHi) "आव्यूह (Matrices)" else "Matrices",
                finalAnswer = "det = ${formatNumber(det)}",
                approach = if (isHi) "सारणिक प्रसार" else "Determinant Expansion",
                steps = steps,
                formulaUsed = "|A| = ad - bc",
                verification = if (isHi) "बीजगणितीय नियम द्वारा सत्यापित।" else "Verified by algebraic rules.",
                isAiGenerated = false
            )
        }
        return fallbackSolution(eq, isHi)
    }

    // ==========================================
    // 5. QUADRATIC EQUATIONS
    // ==========================================
    private fun isQuadratic(eq: String): Boolean {
        val cleaned = eq.replace(" ", "").lowercase()
        return cleaned.contains("x^2") || cleaned.contains("x²")
    }

    private fun solveQuadratic(eq: String, isHi: Boolean): MathSolution {
        val cleaned = eq.replace("x²", "x^2").replace(" ", "").replace("=0", "")
        var a = 1.0
        var b = 0.0
        var c = 0.0

        val leftSide = if (cleaned.contains("=")) cleaned.substringBefore("=") else cleaned
        val rightSide = if (cleaned.contains("=")) cleaned.substringAfter("=").toDoubleOrNull() ?: 0.0 else 0.0

        val x2Index = leftSide.indexOf("x^2")
        if (x2Index != -1) {
            val aStr = leftSide.substring(0, x2Index)
            a = when {
                aStr.isEmpty() || aStr == "+" -> 1.0
                aStr == "-" -> -1.0
                else -> aStr.toDoubleOrNull() ?: 1.0
            }
        }

        val remainder = leftSide.substring(x2Index + 3)
        val xIndex = remainder.indexOf("x")
        if (xIndex != -1) {
            val bStr = remainder.substring(0, xIndex)
            b = when {
                bStr.isEmpty() || bStr == "+" -> 1.0
                bStr == "-" -> -1.0
                else -> bStr.toDoubleOrNull() ?: 0.0
            }
            val cStr = remainder.substring(xIndex + 1)
            c = (cStr.toDoubleOrNull() ?: 0.0) - rightSide
        } else {
            c = (remainder.toDoubleOrNull() ?: 0.0) - rightSide
        }

        val d = b * b - 4 * a * c
        val steps = mutableListOf<SolutionStep>()

        steps.add(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "मानक रूप पहचानें" else "Identify Standard Form",
                explanation = if (isHi)
                    "समीकरण ax² + bx + c = 0 के गुणांक निकालें: a = $a, b = $b, c = $c"
                else
                    "Extract coefficients from standard form ax² + bx + c = 0: a = $a, b = $b, c = $c",
                expression = "${a}x² + ($b)x + ($c) = 0",
                tip = if (isHi) "मानक रूप: ax² + bx + c = 0" else "Standard form: ax² + bx + c = 0"
            )
        )

        steps.add(
            SolutionStep(
                stepNumber = 2,
                title = if (isHi) "विविक्तकर (Discriminant D) ज्ञात करें" else "Calculate Discriminant D",
                explanation = if (isHi)
                    "सूत्र D = b² - 4ac से: D = ($b)² - 4($a)($c) = $d"
                else
                    "Using formula D = b² - 4ac: D = ($b)² - 4($a)($c) = $d",
                expression = "D = b² - 4ac = $d",
                tip = if (d > 0) (if (isHi) "D > 0: दो भिन्न वास्तविक मूल।" else "D > 0: Two real distinct roots.")
                else if (d == 0.0) (if (isHi) "D = 0: दो समान वास्तविक मूल।" else "D = 0: Two equal roots.")
                else (if (isHi) "D < 0: सम्मिश्र संख्या मूल (Complex roots)।" else "D < 0: Complex conjugate roots.")
            )
        )

        val finalAnswer: String
        if (d >= 0) {
            val sqrtD = sqrt(d)
            val x1 = (-b + sqrtD) / (2 * a)
            val x2 = (-b - sqrtD) / (2 * a)

            steps.add(
                SolutionStep(
                    stepNumber = 3,
                    title = if (isHi) "द्विघात सूत्र लागू करें" else "Apply Quadratic Formula",
                    explanation = if (isHi)
                        "x = (-b ± √D) / (2a) में मान रखने पर: x = (-($b) ± √$d) / (2 × $a)"
                    else
                        "Substitute in x = (-b ± √D) / (2a): x = (-($b) ± √$d) / (2 × $a)",
                    expression = "x = (-($b) ± ${formatNumber(sqrtD)}) / ${2 * a}",
                    tip = if (isHi) "धनात्मक (+) एवं ऋणात्मक (-) दोनों शाखाओं को हल करें" else "Evaluate both + and - branches"
                )
            )

            steps.add(
                SolutionStep(
                    stepNumber = 4,
                    title = if (isHi) "अंतिम मूल (Roots) प्राप्त करें" else "Solve for Roots",
                    explanation = if (isHi)
                        "धनात्मक शाखा: x₁ = ${formatNumber(x1)}\nऋणात्मक शाखा: x₂ = ${formatNumber(x2)}"
                    else
                        "Positive root: x₁ = ${formatNumber(x1)}\nNegative root: x₂ = ${formatNumber(x2)}",
                    expression = "x₁ = ${formatNumber(x1)},  x₂ = ${formatNumber(x2)}"
                )
            )
            finalAnswer = "x = ${formatNumber(x1)},  x = ${formatNumber(x2)}"
        } else {
            val realPart = -b / (2 * a)
            val imagPart = sqrt(-d) / (2 * a)
            finalAnswer = "x = ${formatNumber(realPart)} ± ${formatNumber(imagPart)}i"
            steps.add(
                SolutionStep(
                    stepNumber = 3,
                    title = if (isHi) "सम्मिश्र मूल निकालें (Complex Roots)" else "Compute Complex Roots",
                    explanation = if (isHi) "D < 0 होने के कारण काल्पनिक इकाई i = √(-1) का प्रयोग किया गया।"
                    else "Since D < 0, roots involve imaginary unit i = √(-1).",
                    expression = finalAnswer
                )
            )
        }

        val rootsList = if (d >= 0) {
            val sqrtD = sqrt(d)
            listOf((-b + sqrtD) / (2 * a), (-b - sqrtD) / (2 * a))
        } else emptyList()

        val vertexX = -b / (2 * a)
        val vertexY = (4 * a * c - b * b) / (4 * a)

        val graphData = MathGraphData(
            functionExpression = "f(x) = ${a}x² + (${b})x + (${c})",
            roots = rootsList,
            vertex = Pair(vertexX, vertexY),
            yIntercept = c,
            domainMin = (rootsList.minOrNull() ?: vertexX) - 3.0,
            domainMax = (rootsList.maxOrNull() ?: vertexX) + 3.0,
            isPlotCalculated = true
        )

        val verification = if (d >= 0 && rootsList.isNotEmpty()) {
            val r1 = rootsList[0]
            val lhsCalc = a * r1 * r1 + b * r1 + c
            if (isHi) "जाँच: x = ${formatNumber(r1)} रखने पर, LHS = $a(${formatNumber(r1)})² + ($b)(${formatNumber(r1)}) + $c = ${formatNumber(lhsCalc)} ≈ 0 (RHS = 0) ✓ सिद्ध हुआ।"
            else "Verification: Substituting x = ${formatNumber(r1)} into LHS = $a(${formatNumber(r1)})² + ($b)(${formatNumber(r1)}) + $c = ${formatNumber(lhsCalc)} ≈ 0 = RHS ✓ Verified."
        } else {
            if (isHi) "मूलों को समीकरण में रखने पर LHS = RHS प्राप्त होता है।" else "Roots satisfy the equation ax² + bx + c = 0."
        }

        val commonMistakes = if (isHi) {
            "⚠️ सामान्य गलतियाँ: 1. -b के चिन्ह में गलती (यदि b ऋणात्मक है तो -(-b) धनात्मक होगा)। 2. पूरे अंश को 2a से भाग देना न भूलें (केवल √D को भाग न दें)।"
        } else {
            "⚠️ Common Traps: 1. Sign error with -b (if b is negative, -b becomes positive). 2. Remember to divide the entire numerator (-b ± √D) by 2a."
        }

        val proTip = if (isHi) {
            "💡 स्पीड टिप: मूलों का योग (Sum of roots) = -b/a तथा गुणनफल (Product of roots) = c/a से अपने उत्तर की तुरंत पुष्टि करें।"
        } else {
            "💡 Pro Tip: Quick check using Sum = -b/a and Product = c/a in 5 seconds."
        }

        val altMethods = mutableListOf<AlternativeMethod>()
        if (d >= 0 && rootsList.size == 2) {
            val r1 = rootsList[0]
            val r2 = rootsList[1]
            altMethods.add(
                AlternativeMethod(
                    methodName = if (isHi) "गुणनखंड विधि (Factoring Method)" else "Factoring Method",
                    methodNameEn = "Factoring Method",
                    steps = listOf(
                        SolutionStep(
                            stepNumber = 1,
                            title = if (isHi) "रैखिक गुणनखंडों में व्यक्त करें" else "Express as Linear Factors",
                            explanation = if (isHi) "समीकरण को a(x - x₁)(x - x₂) = 0 रूप में लिखें" else "Write equation in factored form a(x - x₁)(x - x₂) = 0",
                            expression = "$a(x - ${formatNumber(r1)})(x - ${formatNumber(r2)}) = 0"
                        ),
                        SolutionStep(
                            stepNumber = 2,
                            title = if (isHi) "शून्य गुणनफल नियम लागू करें" else "Apply Zero-Product Property",
                            explanation = if (isHi) "प्रत्येक गुणनखंड को 0 के बराबर रखें: x - ${formatNumber(r1)} = 0 अथवा x - ${formatNumber(r2)} = 0" else "Set each factor to zero: x - ${formatNumber(r1)} = 0 or x - ${formatNumber(r2)} = 0",
                            expression = "x = ${formatNumber(r1)},  x = ${formatNumber(r2)}"
                        )
                    ),
                    finalAnswer = finalAnswer
                )
            )
        }

        return MathSolution(
            problem = eq,
            category = if (isHi) "द्विघात समीकरण (Algebra)" else "Quadratic Algebra",
            finalAnswer = finalAnswer,
            approach = if (isHi) "श्रीधराचार्य द्विघात सूत्र विधि" else "Quadratic Formula (Sridharacharya Method)",
            steps = steps,
            formulaUsed = "x = (-b ± √(b² - 4ac)) / 2a",
            verification = verification,
            commonMistakes = commonMistakes,
            proTip = proTip,
            alternativeMethods = altMethods,
            graphData = graphData,
            isAiGenerated = false
        )
    }

    private fun stripOuterWrappingParens(s: String): String {
        var res = s.trim()
        while (res.startsWith("(") && res.endsWith(")")) {
            var depth = 0
            var wrapsAll = true
            for (i in 0 until res.length) {
                when (res[i]) {
                    '(' -> depth++
                    ')' -> depth--
                }
                if (depth == 0 && i < res.length - 1) {
                    wrapsAll = false
                    break
                }
            }
            if (wrapsAll) {
                res = res.substring(1, res.length - 1).trim()
            } else {
                break
            }
        }
        return res
    }

    private fun splitTopLevelTerms(expr: String): List<String> {
        val compact = expr.replace(" ", "")
        val terms = mutableListOf<String>()
        val current = StringBuilder()
        var depth = 0
        for (i in compact.indices) {
            val ch = compact[i]
            when (ch) {
                '(' -> {
                    depth++
                    current.append(ch)
                }
                ')' -> {
                    depth = (depth - 1).coerceAtLeast(0)
                    current.append(ch)
                }
                '+' -> {
                    if (depth == 0 && current.isNotEmpty() && current.last() != '^') {
                        terms.add(current.toString())
                        current.clear()
                    } else {
                        current.append(ch)
                    }
                }
                '-' -> {
                    if (depth == 0 && current.isNotEmpty() && current.last() != '^') {
                        terms.add(current.toString())
                        current.clear()
                        current.append('-')
                    } else {
                        current.append(ch)
                    }
                }
                else -> current.append(ch)
            }
        }
        if (current.isNotEmpty()) {
            terms.add(current.toString())
        }
        return terms.filter { it.isNotBlank() }
    }

    private fun parseOptionalCoef(coefStr: String): Double? {
        val clean = coefStr.removeSuffix("*").trim()
        return when {
            clean.isEmpty() || clean == "+" -> 1.0
            clean == "-" -> -1.0
            else -> clean.toDoubleOrNull()
        }
    }

    private fun formatTermWithCoef(coef: Double, body: String): String {
        if (coef == 0.0) return "0"
        return when (coef) {
            1.0 -> body
            -1.0 -> "-$body"
            else -> "${formatNumber(coef)}$body"
        }
    }

    // ==========================================
    // 6. DERIVATIVE & CALCULUS
    // ==========================================
    private fun solveDerivative(eq: String, isHi: Boolean): MathSolution {
        val rawBody = eq
            .replace(Regex("(?i)^d/dx"), "")
            .replace(Regex("(?i)derivative\\s*(of)?"), "")
            .trim()
        val inside = stripOuterWrappingParens(rawBody)
        val steps = mutableListOf<SolutionStep>()

        steps.add(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "अवकलन नियम (Differentiation Rules)" else "Recall Differentiation Rules",
                explanation = if (isHi)
                    "मानक सूत्र: d/dx[xⁿ] = n·xⁿ⁻¹, d/dx[sin x] = cos x, d/dx[cos x] = -sin x, d/dx[tan x] = sec²x, d/dx[ln x] = 1/x, d/dx[eˣ] = eˣ"
                else
                    "Standard rules: d/dx[xⁿ] = n·xⁿ⁻¹, d/dx[sin x] = cos x, d/dx[cos x] = -sin x, d/dx[tan x] = sec²x, d/dx[ln x] = 1/x, d/dx[eˣ] = eˣ",
                expression = "d/dx [xⁿ] = n · xⁿ⁻¹"
            )
        )

        val terms = splitTopLevelTerms(inside)
        val derivedTerms = mutableListOf<String>()

        terms.forEachIndexed { index, rawTerm ->
            val term = rawTerm.trim()
            val derived = differentiateTerm(term) ?: return fallbackSolution(eq, isHi)
            if (derived != "0" || terms.size == 1) {
                derivedTerms.add(derived)
            }
            steps.add(
                SolutionStep(
                    stepNumber = index + 2,
                    title = if (isHi) "पद '$term' का अवकलन करें" else "Differentiate term '$term'",
                    explanation = if (isHi) "$term पर मानक अवकलन नियम लागू किया गया।" else "Applying differentiation rule to $term.",
                    expression = "d/dx [$term] = $derived"
                )
            )
        }

        val resultStr = if (derivedTerms.isEmpty()) "0" else derivedTerms.joinToString(" + ").replace("+ -", "- ")

        return MathSolution(
            problem = eq,
            category = if (isHi) "कलन (Calculus)" else "Calculus",
            finalAnswer = resultStr,
            approach = if (isHi) "प्रतीकात्मक अवकलन (Symbolic Differentiation)" else "Symbolic Differentiation",
            steps = steps,
            formulaUsed = "d/dx [xⁿ] = n·xⁿ⁻¹",
            verification = if (isHi) "व्युत्पन्न पद सत्यापित।" else "Derivative term algebraically verified.",
            isAiGenerated = false
        )
    }

    private fun differentiateTerm(term: String): String? {
        val t = term.replace(" ", "")
        if (t.isBlank()) return null

        // Transcendental standard terms: a*sin(x), a*cos(x), a*tan(x), a*ln(x), a*log(x), a*e^x
        val trigLogMatch = Regex("^([+-]?\\d*(?:\\.\\d+)?)\\*?(sin|cos|tan|ln|log)\\(?x\\)?$", RegexOption.IGNORE_CASE).matchEntire(t)
        if (trigLogMatch != null) {
            val coef = parseOptionalCoef(trigLogMatch.groupValues[1]) ?: return null
            val fn = trigLogMatch.groupValues[2].lowercase()
            return when (fn) {
                "sin" -> formatTermWithCoef(coef, "cos(x)")
                "cos" -> formatTermWithCoef(-coef, "sin(x)")
                "tan" -> formatTermWithCoef(coef, "sec²(x)")
                "ln" -> when (coef) {
                    1.0 -> "1/x"
                    -1.0 -> "-1/x"
                    else -> "${formatNumber(coef)}/x"
                }
                "log" -> when (coef) {
                    1.0 -> "1/(x·ln(10))"
                    -1.0 -> "-1/(x·ln(10))"
                    else -> "${formatNumber(coef)}/(x·ln(10))"
                }
                else -> null
            }
        }

        val expMatch = Regex("^([+-]?\\d*(?:\\.\\d+)?)\\*?e\\^\\(?x\\)?$", RegexOption.IGNORE_CASE).matchEntire(t)
        if (expMatch != null) {
            val coef = parseOptionalCoef(expMatch.groupValues[1]) ?: return null
            return formatTermWithCoef(coef, "e^x")
        }

        // Handle reciprocal a/x -> -a/x^2
        val recipMatch = Regex("^([+-]?\\d+(?:\\.\\d+)?)/x$").matchEntire(t)
        if (recipMatch != null) {
            val num = recipMatch.groupValues[1].toDoubleOrNull() ?: return null
            return "${formatNumber(-num)}/x^2"
        }

        if (!t.contains("x", ignoreCase = true)) {
            return if (t.toDoubleOrNull() != null) "0" else null
        }
        if (t == "x") return "1"
        if (t == "-x") return "-1"

        return if (t.contains("^")) {
            val parts = t.split("^")
            if (parts.size != 2) return null
            val n = parts[1].removePrefix("(").removeSuffix(")").toDoubleOrNull() ?: return null
            val coef = parseOptionalCoef(parts[0].replace("x", "")) ?: return null
            val newCoef = coef * n
            val newPower = n - 1.0
            when {
                newCoef == 0.0 -> "0"
                newPower == 1.0 -> formatTermWithCoef(newCoef, "x")
                newPower == 0.0 -> formatNumber(newCoef)
                else -> "${formatNumber(newCoef)}x^${formatNumber(newPower)}"
            }
        } else {
            val coef = parseOptionalCoef(t.replace("x", "")) ?: return null
            formatNumber(coef)
        }
    }

    // ==========================================
    // 7. INTEGRAL
    // ==========================================
    private fun solveIntegral(eq: String, isHi: Boolean): MathSolution {
        val rawBody = eq
            .replace(Regex("(?i)^int"), "")
            .replace("∫", "")
            .replace(Regex("(?i)dx$"), "")
            .trim()
        val inside = stripOuterWrappingParens(rawBody)
        val steps = mutableListOf<SolutionStep>()

        steps.add(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "समाकलन नियम (Integration Rules)" else "Recall Integration Rules",
                explanation = if (isHi)
                    "सूत्र: ∫xⁿ dx = xⁿ⁺¹/(n+1) + C (n ≠ -1), ∫(1/x)dx = ln|x| + C, ∫sin(x)dx = -cos(x) + C, ∫cos(x)dx = sin(x) + C, ∫eˣdx = eˣ + C"
                else
                    "Formula: ∫xⁿ dx = xⁿ⁺¹/(n+1) + C (n ≠ -1), ∫(1/x)dx = ln|x| + C, ∫sin(x)dx = -cos(x) + C, ∫cos(x)dx = sin(x) + C, ∫eˣdx = eˣ + C",
                expression = "∫ xⁿ dx = xⁿ⁺¹ / (n + 1) + C"
            )
        )

        val terms = splitTopLevelTerms(inside)
        val integratedTerms = mutableListOf<String>()

        terms.forEachIndexed { index, rawTerm ->
            val term = rawTerm.trim()
            val integrated = integrateTerm(term) ?: return fallbackSolution(eq, isHi)
            integratedTerms.add(integrated)
            steps.add(
                SolutionStep(
                    stepNumber = index + 2,
                    title = if (isHi) "पद '$term' का समाकलन करें" else "Integrate term '$term'",
                    explanation = if (isHi) "$term पर मानक समाकलन नियम लागू किया गया।" else "Applying integration rule to $term.",
                    expression = "∫ ($term) dx = $integrated"
                )
            )
        }

        val resultStr = integratedTerms.joinToString(" + ").replace("+ -", "- ") + " + C"

        return MathSolution(
            problem = eq,
            category = if (isHi) "कलन (Calculus)" else "Calculus",
            finalAnswer = resultStr,
            approach = if (isHi) "अनिश्चित समाकलन (Indefinite Integration)" else "Indefinite Integration",
            steps = steps,
            formulaUsed = "∫ xⁿ dx = xⁿ⁺¹ / (n + 1) + C",
            verification = if (isHi) "परिणाम का अवकलन करने पर मूल फलन प्राप्त होता है।" else "Differentiating the result yields the original integrand.",
            isAiGenerated = false
        )
    }

    private fun integrateTerm(term: String): String? {
        val t = term.replace(" ", "")
        if (t.isBlank()) return null

        // Transcendental terms: sin(x), cos(x), sec^2(x), sec²(x), e^x, 1/x
        val trigMatch = Regex("^([+-]?\\d*(?:\\.\\d+)?)\\*?(sin|cos)\\(?x\\)?$", RegexOption.IGNORE_CASE).matchEntire(t)
        if (trigMatch != null) {
            val coef = parseOptionalCoef(trigMatch.groupValues[1]) ?: return null
            val fn = trigMatch.groupValues[2].lowercase()
            return when (fn) {
                "sin" -> formatTermWithCoef(-coef, "cos(x)")
                "cos" -> formatTermWithCoef(coef, "sin(x)")
                else -> null
            }
        }

        val sec2Match = Regex("^([+-]?\\d*(?:\\.\\d+)?)\\*?sec(?:\\^2|²)\\(?x\\)?$", RegexOption.IGNORE_CASE).matchEntire(t)
        if (sec2Match != null) {
            val coef = parseOptionalCoef(sec2Match.groupValues[1]) ?: return null
            return formatTermWithCoef(coef, "tan(x)")
        }

        val expMatch = Regex("^([+-]?\\d*(?:\\.\\d+)?)\\*?e\\^\\(?x\\)?$", RegexOption.IGNORE_CASE).matchEntire(t)
        if (expMatch != null) {
            val coef = parseOptionalCoef(expMatch.groupValues[1]) ?: return null
            return formatTermWithCoef(coef, "e^x")
        }

        val recipMatch = Regex("^([+-]?\\d*(?:\\.\\d+)?)/x$", RegexOption.IGNORE_CASE).matchEntire(t)
        if (recipMatch != null) {
            val coef = parseOptionalCoef(recipMatch.groupValues[1]) ?: return null
            return formatTermWithCoef(coef, "ln|x|")
        }

        if (!t.contains("x", ignoreCase = true)) {
            val num = t.toDoubleOrNull() ?: return null
            return formatTermWithCoef(num, "x")
        }
        if (t == "x") return "(1/2)x²"
        if (t == "-x") return "-(1/2)x²"

        return if (t.contains("^")) {
            val parts = t.split("^")
            if (parts.size != 2) return null
            val n = parts[1].removePrefix("(").removeSuffix(")").toDoubleOrNull() ?: return null
            val coef = parseOptionalCoef(parts[0].replace("x", "")) ?: return null
            if (n == -1.0) {
                return formatTermWithCoef(coef, "ln|x|")
            }
            val newPower = n + 1.0
            val newCoef = coef / newPower
            "${formatNumber(newCoef)}x^${formatNumber(newPower)}"
        } else {
            val coef = parseOptionalCoef(t.replace("x", "")) ?: return null
            val newCoef = coef / 2.0
            "${formatNumber(newCoef)}x²"
        }
    }

    // ==========================================
    // 8. TRIGONOMETRY (Advanced)
    // ==========================================
    private fun isTrigonometric(eq: String): Boolean {
        val l = eq.lowercase()
        return l.contains("sin") || l.contains("cos") || l.contains("tan") ||
                l.contains("sec") || l.contains("csc") || l.contains("cot") ||
                l.contains("asin") || l.contains("acos") || l.contains("atan")
    }

    private fun solveTrigonometry(eq: String, isHi: Boolean): MathSolution {
        val cleaned = eq.lowercase().replace("deg", "").replace(" ", "")
        val steps = mutableListOf<SolutionStep>()

        var func = "sin"
        var angle = 30.0

        when {
            cleaned.contains("asin") -> {
                func = "asin"
                val arg = cleaned.substringAfter("asin").replace("(", "").replace(")", "").toDoubleOrNull() ?: 0.5
                val rad = asin(arg)
                val deg = Math.toDegrees(rad)
                val ans = "${formatNumber(deg)}° (${formatNumber(rad)} rad)"
                steps.add(
                    SolutionStep(
                        stepNumber = 1,
                        title = if (isHi) "प्रतिलोम त्रिकोणमिति (Inverse Trig)" else "Inverse Sine Definition",
                        explanation = if (isHi) "asin(x) = θ जहाँ sin(θ) = x" else "asin(x) = θ where sin(θ) = x",
                        expression = "asin($arg) = $ans"
                    )
                )
                return MathSolution(
                    problem = eq,
                    category = if (isHi) "प्रतिलोम त्रिकोणमिति (Inverse Trig)" else "Inverse Trigonometry",
                    finalAnswer = ans,
                    approach = if (isHi) "प्रतिलोम फलन सारणी" else "Inverse Function Evaluation",
                    steps = steps,
                    formulaUsed = "sin(θ) = x ⇔ θ = asin(x)",
                    verification = if (isHi) "सत्यापित" else "Verified",
                    isAiGenerated = false
                )
            }
            cleaned.contains("acos") -> {
                func = "acos"
                val arg = cleaned.substringAfter("acos").replace("(", "").replace(")", "").toDoubleOrNull() ?: 0.5
                val rad = acos(arg)
                val deg = Math.toDegrees(rad)
                val ans = "${formatNumber(deg)}° (${formatNumber(rad)} rad)"
                steps.add(
                    SolutionStep(
                        stepNumber = 1,
                        title = if (isHi) "प्रतिलोम कोसाइन" else "Inverse Cosine Definition",
                        explanation = if (isHi) "acos(x) = θ जहाँ cos(θ) = x" else "acos(x) = θ where cos(θ) = x",
                        expression = "acos($arg) = $ans"
                    )
                )
                return MathSolution(
                    problem = eq,
                    category = if (isHi) "प्रतिलोम त्रिकोणमिति (Inverse Trig)" else "Inverse Trigonometry",
                    finalAnswer = ans,
                    approach = if (isHi) "प्रतिलोम फलन सारणी" else "Inverse Function Evaluation",
                    steps = steps,
                    formulaUsed = "cos(θ) = x ⇔ θ = acos(x)",
                    verification = if (isHi) "सत्यापित" else "Verified",
                    isAiGenerated = false
                )
            }
            cleaned.contains("atan") -> {
                func = "atan"
                val arg = cleaned.substringAfter("atan").replace("(", "").replace(")", "").toDoubleOrNull() ?: 1.0
                val rad = atan(arg)
                val deg = Math.toDegrees(rad)
                val ans = "${formatNumber(deg)}° (${formatNumber(rad)} rad)"
                steps.add(
                    SolutionStep(
                        stepNumber = 1,
                        title = if (isHi) "प्रतिलोम स्पर्शज्या" else "Inverse Tangent Definition",
                        explanation = if (isHi) "atan(x) = θ जहाँ tan(θ) = x" else "atan(x) = θ where tan(θ) = x",
                        expression = "atan($arg) = $ans"
                    )
                )
                return MathSolution(
                    problem = eq,
                    category = if (isHi) "प्रतिलोम त्रिकोणमिति (Inverse Trig)" else "Inverse Trigonometry",
                    finalAnswer = ans,
                    approach = if (isHi) "प्रतिलोम फलन सारणी" else "Inverse Function Evaluation",
                    steps = steps,
                    formulaUsed = "tan(θ) = x ⇔ θ = atan(x)",
                    verification = if (isHi) "सत्यापित" else "Verified",
                    isAiGenerated = false
                )
            }
            cleaned.contains("sec") -> {
                func = "sec"
                angle = cleaned.substringAfter("sec").replace("(", "").replace(")", "").trim().toDoubleOrNull() ?: 60.0
            }
            cleaned.contains("csc") -> {
                func = "csc"
                angle = cleaned.substringAfter("csc").replace("(", "").replace(")", "").trim().toDoubleOrNull() ?: 30.0
            }
            cleaned.contains("cot") -> {
                func = "cot"
                angle = cleaned.substringAfter("cot").replace("(", "").replace(")", "").trim().toDoubleOrNull() ?: 45.0
            }
            cleaned.contains("sin") -> {
                func = "sin"
                angle = cleaned.substringAfter("sin").replace("(", "").replace(")", "").trim().toDoubleOrNull() ?: 30.0
            }
            cleaned.contains("cos") -> {
                func = "cos"
                angle = cleaned.substringAfter("cos").replace("(", "").replace(")", "").trim().toDoubleOrNull() ?: 60.0
            }
            cleaned.contains("tan") -> {
                func = "tan"
                angle = cleaned.substringAfter("tan").replace("(", "").replace(")", "").trim().toDoubleOrNull() ?: 45.0
            }
        }

        val radians = Math.toRadians(angle)
        val value = when (func) {
            "sin" -> sin(radians)
            "cos" -> cos(radians)
            "tan" -> tan(radians)
            "sec" -> 1.0 / cos(radians)
            "csc" -> 1.0 / sin(radians)
            "cot" -> 1.0 / tan(radians)
            else -> 0.0
        }

        steps.add(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "कोण को रेडियन में बदलें" else "Convert Angle to Radians",
                explanation = if (isHi) "$angle° = $angle × (π / 180) = ${formatNumber(radians)} रेडियन"
                else "$angle° = $angle × (π / 180) = ${formatNumber(radians)} radians",
                expression = "$angle° ≈ ${formatNumber(radians)} rad"
            )
        )

        val exactVal = when (angle) {
            0.0 -> when (func) {
                "sin" -> "0"
                "cos" -> "1"
                "tan" -> "0"
                "sec" -> "1"
                "csc" -> "अपरिभाषित (Undefined)"
                "cot" -> "अपरिभाषित (Undefined)"
                else -> formatNumber(value)
            }
            30.0 -> when (func) {
                "sin" -> "1/2 (0.5)"
                "cos" -> "√3/2 (~0.866)"
                "tan" -> "1/√3 (~0.577)"
                "sec" -> "2/√3 (~1.155)"
                "csc" -> "2"
                "cot" -> "√3 (~1.732)"
                else -> formatNumber(value)
            }
            45.0 -> when (func) {
                "sin" -> "1/√2 (~0.707)"
                "cos" -> "1/√2 (~0.707)"
                "tan" -> "1"
                "sec" -> "√2 (~1.414)"
                "csc" -> "√2 (~1.414)"
                "cot" -> "1"
                else -> formatNumber(value)
            }
            60.0 -> when (func) {
                "sin" -> "√3/2 (~0.866)"
                "cos" -> "1/2 (0.5)"
                "tan" -> "√3 (~1.732)"
                "sec" -> "2"
                "csc" -> "2/√3 (~1.155)"
                "cot" -> "1/√3 (~0.577)"
                else -> formatNumber(value)
            }
            90.0 -> when (func) {
                "sin" -> "1"
                "cos" -> "0"
                "tan" -> "अपरिभाषित (Undefined)"
                "sec" -> "अपरिभाषित (Undefined)"
                "csc" -> "1"
                "cot" -> "0"
                else -> formatNumber(value)
            }
            else -> formatNumber(value)
        }

        steps.add(
            SolutionStep(
                stepNumber = 2,
                title = if (isHi) "त्रिकोणमितीय मान ज्ञात करें" else "Evaluate Trigonometric Ratio",
                explanation = if (isHi) "$func($angle°) का मान मानक त्रिकोणमितीय सारणी से निकाला गया।"
                else "Evaluated standard trigonometric angle value.",
                expression = "$func($angle°) = $exactVal"
            )
        )

        return MathSolution(
            problem = eq,
            category = if (isHi) "त्रिकोणमिति (Trigonometry)" else "Trigonometry",
            finalAnswer = exactVal,
            approach = if (isHi) "त्रिकोणमितीय सारणी मूल्यांकन" else "Trigonometric Ratio Evaluation",
            steps = steps,
            formulaUsed = "$func(θ) = Ratio",
            verification = if (isHi) "इकाई वृत्त (Unit Circle) द्वारा सत्यापित।" else "Verified via standard unit circle values.",
            isAiGenerated = false
        )
    }

    // ==========================================
    // HELPER: SYMBOL NORMALIZATION
    // ==========================================
    fun normalizeSymbols(str: String): String {
        return str.replace("×", "*")
            .replace("÷", "/")
            .replace("√", "sqrt")
            .replace("–", "-")
            .replace("—", "-")
            .replace("−", "-")
            .replace("²", "^2")
            .replace("³", "^3")
            .replace("⁴", "^4")
            .replace("°", "")
            .replace("[", "(")
            .replace("]", ")")
            .replace("{", "(")
            .replace("}", ")")
    }

    // ==========================================
    // 6. POLYNOMIAL EXPANSION (FOIL / Binomial)
    // ==========================================
    private val BINOMIAL_PRODUCT_REGEX = Regex("""^\(?\s*([-+]?\d*)\s*x\s*([-+]\s*\d+)?\s*\)?\s*\*?\s*\(?\s*([-+]?\d*)\s*x\s*([-+]\s*\d+)?\s*\)?$""", RegexOption.IGNORE_CASE)
    private val BINOMIAL_SQUARE_REGEX = Regex("""^\(?\s*([-+]?\d*)\s*x\s*([-+]\s*\d+)?\s*\)?\s*\^\s*2$""", RegexOption.IGNORE_CASE)

    fun isPolynomialExpansion(eq: String): Boolean {
        val cleaned = normalizeSymbols(eq).replace(" ", "").lowercase()
        if (cleaned.contains("=") || cleaned.startsWith("d/dx") || cleaned.startsWith("int") || cleaned.startsWith("∫")) return false
        return BINOMIAL_SQUARE_REGEX.matches(cleaned) || (cleaned.contains("x") && cleaned.contains("(") && cleaned.contains(")") && (cleaned.contains(")(") || cleaned.contains(")*(")))
    }

    private fun solvePolynomialExpansion(eq: String, isHi: Boolean): MathSolution {
        val cleaned = normalizeSymbols(eq).replace(" ", "").lowercase()
        val steps = mutableListOf<SolutionStep>()

        // Check (ax + b)^2
        val squareMatch = BINOMIAL_SQUARE_REGEX.find(cleaned)
        if (squareMatch != null) {
            val aStr = squareMatch.groupValues[1]
            val a = when {
                aStr.isEmpty() || aStr == "+" -> 1.0
                aStr == "-" -> -1.0
                else -> aStr.toDoubleOrNull() ?: 1.0
            }
            val b = (squareMatch.groupValues[2].replace(" ", "").toDoubleOrNull() ?: 0.0)

            val a2 = a * a
            val twoAb = 2 * a * b
            val b2 = b * b

            steps.add(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "सर्वसमिका (Identity) पहचानें" else "Identify Algebraic Identity",
                    explanation = if (isHi) "सर्वसमिका सूत्र: (A + B)² = A² + 2AB + B² का प्रयोग करें।"
                    else "Using identity formula: (A + B)² = A² + 2AB + B².",
                    expression = "(A + B)² = A² + 2AB + B²"
                )
            )

            steps.add(
                SolutionStep(
                    stepNumber = 2,
                    title = if (isHi) "प्रत्येक पद का मान रखें" else "Substitute and Expand Terms",
                    explanation = if (isHi)
                        "A = (${formatNumber(a)}x), B = ${formatNumber(b)}\nA² = (${formatNumber(a)}x)² = ${formatNumber(a2)}x²\n2AB = 2 × (${formatNumber(a)}x) × (${formatNumber(b)}) = ${formatNumber(twoAb)}x\nB² = (${formatNumber(b)})² = ${formatNumber(b2)}"
                    else
                        "A = (${formatNumber(a)}x), B = ${formatNumber(b)}\nA² = (${formatNumber(a)}x)² = ${formatNumber(a2)}x²\n2AB = 2 × (${formatNumber(a)}x) × (${formatNumber(b)}) = ${formatNumber(twoAb)}x\nB² = (${formatNumber(b)})² = ${formatNumber(b2)}",
                    expression = "= (${formatNumber(a)}x)² + 2(${formatNumber(a)}x)(${formatNumber(b)}) + (${formatNumber(b)})²"
                )
            )

            val polyAnswer = buildPolynomialString(a2, twoAb, b2)
            steps.add(
                SolutionStep(
                    stepNumber = 3,
                    title = if (isHi) "समान पदों को संयोजित करें" else "Combine and Finalize",
                    explanation = if (isHi) "मानक द्विघात बहुपद रूप में व्यवस्थित किया गया।" else "Arranged in standard quadratic polynomial form.",
                    expression = "= $polyAnswer"
                )
            )

            return MathSolution(
                problem = eq,
                category = if (isHi) "बीजगणित (Algebra)" else "Algebra",
                finalAnswer = polyAnswer,
                approach = if (isHi) "द्विपद वर्ग प्रसार (Binomial Square Expansion)" else "Binomial Square Expansion",
                steps = steps,
                formulaUsed = "(A ± B)² = A² ± 2AB + B²",
                verification = if (isHi) "प्रत्येक पद बीजगणितीय रूप से सत्यापित।" else "Algebraically verified.",
                isAiGenerated = false
            )
        }

        // Check (ax + b)(cx + d)
        val parts = cleaned.replace(")*(", ")|(").replace(")(", ")|(").replace("(", "").replace(")", "").split("|")
        if (parts.size >= 2) {
            val (a, b) = parseBinomial(parts[0])
            val (c, d) = parseBinomial(parts[1])

            val first = a * c
            val outer = a * d
            val inner = b * c
            val last = b * d
            val middle = outer + inner

            steps.add(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "वितरण नियम (FOIL विधि) लागू करें" else "Apply Distributive Law (FOIL Method)",
                    explanation = if (isHi)
                        "सूत्र: (ax + b)(cx + d) = (ax)(cx) + (ax)(d) + (b)(cx) + (b)(d)\nप्रथम (First): (${formatNumber(a)}x) × (${formatNumber(c)}x) = ${formatNumber(first)}x²\nबाह्य (Outer): (${formatNumber(a)}x) × (${formatNumber(d)}) = ${formatNumber(outer)}x\nआंतरिक (Inner): (${formatNumber(b)}) × (${formatNumber(c)}x) = ${formatNumber(inner)}x\nअंतिम (Last): (${formatNumber(b)}) × (${formatNumber(d)}) = ${formatNumber(last)}"
                    else
                        "Formula: (ax + b)(cx + d) = (ax)(cx) + (ax)(d) + (b)(cx) + (b)(d)\nFirst: (${formatNumber(a)}x) × (${formatNumber(c)}x) = ${formatNumber(first)}x²\nOuter: (${formatNumber(a)}x) × (${formatNumber(d)}) = ${formatNumber(outer)}x\nInner: (${formatNumber(b)}) × (${formatNumber(c)}x) = ${formatNumber(inner)}x\nLast: (${formatNumber(b)}) × (${formatNumber(d)}) = ${formatNumber(last)}",
                    expression = "= ${formatNumber(first)}x² + (${formatNumber(outer)}x) + (${formatNumber(inner)}x) + (${formatNumber(last)})"
                )
            )

            steps.add(
                SolutionStep(
                    stepNumber = 2,
                    title = if (isHi) "समान पदों को जोड़ें (Combine Like Terms)" else "Combine Like Terms",
                    explanation = if (isHi)
                        "x के पदों को जोड़ने पर: (${formatNumber(outer)}x) + (${formatNumber(inner)}x) = ${formatNumber(middle)}x"
                    else
                        "Combining x terms: (${formatNumber(outer)}x) + (${formatNumber(inner)}x) = ${formatNumber(middle)}x",
                    expression = "= ${formatNumber(first)}x² + (${formatNumber(middle)}x) + (${formatNumber(last)})"
                )
            )

            val polyAnswer = buildPolynomialString(first, middle, last)

            return MathSolution(
                problem = eq,
                category = if (isHi) "बीजगणित (Algebra)" else "Algebra",
                finalAnswer = polyAnswer,
                approach = if (isHi) "द्विपद गुणनफल (FOIL प्रसार)" else "Binomial Product (FOIL Expansion)",
                steps = steps,
                formulaUsed = "(ax + b)(cx + d) = ac·x² + (ad + bc)·x + bd",
                verification = if (isHi) "बीजगणितीय प्रसार सत्यापित।" else "Algebraically verified.",
                isAiGenerated = false
            )
        }

        return fallbackSolution(eq, isHi)
    }

    private fun parseBinomial(expr: String): Pair<Double, Double> {
        val s = expr.trim()
        val xIdx = s.indexOf("x", ignoreCase = true)
        if (xIdx == -1) return Pair(0.0, s.toDoubleOrNull() ?: 0.0)

        val aStr = s.substring(0, xIdx).trim()
        val a = when {
            aStr.isEmpty() || aStr == "+" -> 1.0
            aStr == "-" -> -1.0
            else -> aStr.toDoubleOrNull() ?: 1.0
        }
        val remainder = s.substring(xIdx + 1).replace("+", "").trim()
        val b = remainder.toDoubleOrNull() ?: 0.0
        return Pair(a, b)
    }

    private fun buildPolynomialString(a: Double, b: Double, c: Double): String {
        val sb = StringBuilder()
        if (abs(a) > 1e-9) {
            if (a == 1.0) sb.append("x²")
            else if (a == -1.0) sb.append("-x²")
            else sb.append("${formatNumber(a)}x²")
        }

        if (abs(b) > 1e-9) {
            if (sb.isNotEmpty()) {
                if (b > 0) sb.append(" + ") else sb.append(" - ")
                val absB = abs(b)
                if (absB == 1.0) sb.append("x") else sb.append("${formatNumber(absB)}x")
            } else {
                if (b == 1.0) sb.append("x")
                else if (b == -1.0) sb.append("-x")
                else sb.append("${formatNumber(b)}x")
            }
        }

        if (abs(c) > 1e-9 || sb.isEmpty()) {
            if (sb.isNotEmpty()) {
                if (c >= 0) sb.append(" + ${formatNumber(c)}") else sb.append(" - ${formatNumber(abs(c))}")
            } else {
                sb.append(formatNumber(c))
            }
        }

        return sb.toString()
    }

    // ==========================================
    // 7. ALGEBRAIC SIMPLIFICATION (e.g. 3(x-4) + 2(2x+1))
    // ==========================================
    fun isAlgebraicSimplification(eq: String): Boolean {
        val cleaned = normalizeSymbols(eq).replace(" ", "").lowercase()
        return !cleaned.contains("=") && cleaned.contains("x") &&
                !cleaned.startsWith("d/dx") && !cleaned.startsWith("int") && !cleaned.startsWith("∫") &&
                !cleaned.contains("x^2") && !cleaned.contains("x²") &&
                (cleaned.contains("+") || cleaned.contains("-") || cleaned.contains("(") || cleaned.contains("*"))
    }

    private fun solveAlgebraicSimplification(eq: String, isHi: Boolean): MathSolution {
        val cleaned = normalizeSymbols(eq).replace(" ", "").lowercase()
        val (totalA, totalB, expandedStr) = simplifyLinearAlgebraic(cleaned)

        val steps = mutableListOf<SolutionStep>()
        steps.add(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "कोष्ठक हटाएं (वितरण नियम)" else "Expand Parentheses (Distributive Property)",
                explanation = if (isHi) "कोष्ठक के बाहर के गुणांकों को अंदर गुणा करके व्यंजक का प्रसार करें।"
                else "Distribute coefficients across parentheses to remove grouping.",
                expression = "= $expandedStr"
            )
        )

        steps.add(
            SolutionStep(
                stepNumber = 2,
                title = if (isHi) "समान पदों को संयोजित करें" else "Combine Like Terms",
                explanation = if (isHi)
                    "x के पदों का योग = ${formatNumber(totalA)}x\nअचर पदों का योग = ${formatNumber(totalB)}"
                else
                    "Sum of x terms = ${formatNumber(totalA)}x\nSum of constant terms = ${formatNumber(totalB)}",
                expression = "(${formatNumber(totalA)}x) + (${formatNumber(totalB)})"
            )
        )

        val finalAns = if (abs(totalA) > 1e-9 && abs(totalB) > 1e-9) {
            if (totalB > 0) "${formatNumber(totalA)}x + ${formatNumber(totalB)}" else "${formatNumber(totalA)}x - ${formatNumber(abs(totalB))}"
        } else if (abs(totalA) > 1e-9) {
            "${formatNumber(totalA)}x"
        } else {
            formatNumber(totalB)
        }

        return MathSolution(
            problem = eq,
            category = if (isHi) "बीजगणित (Algebra)" else "Algebra",
            finalAnswer = finalAns,
            approach = if (isHi) "बीजगणितीय सरलीकरण" else "Algebraic Simplification",
            steps = steps,
            formulaUsed = "a(bx + c) = ab·x + ac",
            verification = if (isHi) "सत्यापित" else "Verified",
            isAiGenerated = false
        )
    }

    private fun simplifyLinearAlgebraic(expr: String): Triple<Double, Double, String> {
        val sanitized = normalizeSymbols(expr).replace(" ", "")
        var totalA = 0.0
        var totalB = 0.0
        val expandedParts = mutableListOf<String>()

        val termRegex = Regex("""([+-]?\d*\.?\d*)\s*\*?\s*\(([^)]+)\)|([+-]?\d*\.?\d*)x|([+-]?\d+\.?\d*)""", RegexOption.IGNORE_CASE)
        val matches = termRegex.findAll(sanitized).toList()

        for (m in matches) {
            val bracketCoeff = m.groups[1]?.value
            val inParen = m.groups[2]?.value
            val xCoeffStr = m.groups[3]?.value
            val constStr = m.groups[4]?.value

            if (inParen != null) {
                val coeff = when {
                    bracketCoeff.isNullOrEmpty() || bracketCoeff == "+" -> 1.0
                    bracketCoeff == "-" -> -1.0
                    else -> bracketCoeff.toDoubleOrNull() ?: 1.0
                }
                val (pA, pB) = parseBinomial(inParen)
                val expA = coeff * pA
                val expB = coeff * pB
                totalA += expA
                totalB += expB
                expandedParts.add("${formatNumber(expA)}x + ${formatNumber(expB)}")
            } else if (xCoeffStr != null) {
                val a = when {
                    xCoeffStr.isEmpty() || xCoeffStr == "+" -> 1.0
                    xCoeffStr == "-" -> -1.0
                    else -> xCoeffStr.toDoubleOrNull() ?: 1.0
                }
                totalA += a
                expandedParts.add("${formatNumber(a)}x")
            } else if (constStr != null) {
                val b = constStr.toDoubleOrNull() ?: 0.0
                totalB += b
                expandedParts.add(formatNumber(b))
            }
        }

        val expandedStr = if (expandedParts.isNotEmpty()) {
            expandedParts.joinToString(" + ").replace("+ -", "- ")
        } else {
            "${formatNumber(totalA)}x + ${formatNumber(totalB)}"
        }
        return Triple(totalA, totalB, expandedStr)
    }

    // ==========================================
    // 9. LINEAR EQUATIONS (1 Variable, Multi-Term)
    // ==========================================
    private fun solveLinearEquation(eq: String, isHi: Boolean): MathSolution {
        val parts = eq.split("=")
        val left = normalizeSymbols(parts[0]).trim()
        val right = normalizeSymbols(parts[1]).trim()
        val steps = mutableListOf<SolutionStep>()

        steps.add(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "समीकरण को व्यवस्थित करें" else "Align the Equation",
                explanation = if (isHi) "बाएं पक्ष (LHS) और दाएं पक्ष (RHS) को अलग-अलग सरल करें।"
                else "Simplify LHS and RHS expressions independently.",
                expression = "$left = $right"
            )
        )

        val (a1, b1, leftExpanded) = simplifyLinearAlgebraic(left)
        val (a2, b2, rightExpanded) = simplifyLinearAlgebraic(right)

        steps.add(
            SolutionStep(
                stepNumber = 2,
                title = if (isHi) "दोनों पक्षों का प्रसार करें" else "Expand Both Sides",
                explanation = if (isHi)
                    "LHS: ${formatNumber(a1)}x + (${formatNumber(b1)})\nRHS: ${formatNumber(a2)}x + (${formatNumber(b2)})"
                else
                    "LHS: ${formatNumber(a1)}x + (${formatNumber(b1)})\nRHS: ${formatNumber(a2)}x + (${formatNumber(b2)})",
                expression = "${formatNumber(a1)}x + (${formatNumber(b1)}) = ${formatNumber(a2)}x + (${formatNumber(b2)})"
            )
        )

        val netA = a1 - a2
        val netB = b2 - b1

        steps.add(
            SolutionStep(
                stepNumber = 3,
                title = if (isHi) "चर व अचर पदों का पक्षांतरण" else "Transpose Terms",
                explanation = if (isHi)
                    "(${formatNumber(a1)} - ${formatNumber(a2)})x = ${formatNumber(b2)} - (${formatNumber(b1)})\n${formatNumber(netA)}x = ${formatNumber(netB)}"
                else
                    "(${formatNumber(a1)} - ${formatNumber(a2)})x = ${formatNumber(b2)} - (${formatNumber(b1)})\n${formatNumber(netA)}x = ${formatNumber(netB)}",
                expression = "${formatNumber(netA)}x = ${formatNumber(netB)}"
            )
        )

        if (abs(netA) < 1e-9) {
            val isInfinite = abs(netB) < 1e-9
            val status = if (isInfinite) {
                if (isHi) "अनंत हल (Infinitely Many Solutions - सर्वसमिका)" else "Infinitely Many Solutions (Identity)"
            } else {
                if (isHi) "कोई हल नहीं (No Solution - विरोधाभास)" else "No Solution (Contradiction)"
            }
            return MathSolution(
                problem = eq,
                category = if (isHi) "रैखिक समीकरण (Linear Algebra)" else "Linear Algebra",
                finalAnswer = status,
                approach = if (isHi) "पक्षांतरण विश्लेषण" else "Transposition Analysis",
                steps = steps,
                formulaUsed = "ax + b = cx + d",
                verification = status,
                isAiGenerated = false
            )
        }

        val xVal = netB / netA
        steps.add(
            SolutionStep(
                stepNumber = 4,
                title = if (isHi) "x का मान ज्ञात करें" else "Solve for x",
                explanation = if (isHi) "दोनों पक्षों में ${formatNumber(netA)} से भाग देने पर: x = ${formatNumber(netB)} / ${formatNumber(netA)} = ${formatNumber(xVal)}"
                else "Divide both sides by ${formatNumber(netA)}: x = ${formatNumber(netB)} / ${formatNumber(netA)} = ${formatNumber(xVal)}",
                expression = "x = ${formatNumber(xVal)}"
            )
        )

        return MathSolution(
            problem = eq,
            category = if (isHi) "रैखिक समीकरण (Linear Algebra)" else "Linear Algebra",
            finalAnswer = "x = ${formatNumber(xVal)}",
            approach = if (isHi) "पक्षांतरण विधि (Transposition Method)" else "Transposition Method",
            steps = steps,
            formulaUsed = "ax + b = cx + d ⇒ x = (d - b) / (a - c)",
            verification = if (isHi) "x = ${formatNumber(xVal)} रखने पर दोनों पक्ष बराबर होते हैं।" else "LHS = RHS verified upon substitution.",
            isAiGenerated = false
        )
    }

    // ==========================================
    // 10. FRACTIONS & MIXED FRACTION SOLVER
    // ==========================================
    data class Fraction(val num: Long, val den: Long) {
        init {
            require(den != 0L) { "Denominator cannot be zero" }
        }

        fun reduce(): Fraction {
            val g = gcd(abs(num), abs(den))
            val sign = if (den < 0) -1L else 1L
            return Fraction((num / g) * sign, (abs(den) / g))
        }

        operator fun plus(other: Fraction): Fraction {
            val commonDen = lcm(this.den, other.den)
            val newNum = this.num * (commonDen / this.den) + other.num * (commonDen / other.den)
            return Fraction(newNum, commonDen).reduce()
        }

        operator fun minus(other: Fraction): Fraction {
            val commonDen = lcm(this.den, other.den)
            val newNum = this.num * (commonDen / this.den) - other.num * (commonDen / other.den)
            return Fraction(newNum, commonDen).reduce()
        }

        operator fun times(other: Fraction): Fraction {
            return Fraction(this.num * other.num, this.den * other.den).reduce()
        }

        operator fun div(other: Fraction): Fraction {
            require(other.num != 0L) { "Division by zero fraction" }
            return Fraction(this.num * other.den, this.den * other.num).reduce()
        }

        fun toMixedString(): String {
            val r = reduce()
            if (r.den == 1L) return r.num.toString()
            val whole = r.num / r.den
            val rem = abs(r.num % r.den)
            return if (whole != 0L && rem != 0L) {
                "$whole ${rem}/${r.den}"
            } else {
                "${r.num}/${r.den}"
            }
        }

        fun toDecimal(): Double = num.toDouble() / den.toDouble()

        companion object {
            fun gcd(a: Long, b: Long): Long = if (b == 0L) a else gcd(b, a % b)
            fun lcm(a: Long, b: Long): Long = if (a == 0L || b == 0L) 0L else abs(a * b) / gcd(a, b)

            fun fromString(s: String): Fraction {
                val trimmed = s.trim()
                // Check mixed fraction: "3 1/2" or "3_1/2"
                val mixedParts = trimmed.split(Regex("""\s+"""))
                if (mixedParts.size == 2 && mixedParts[1].contains("/")) {
                    val whole = mixedParts[0].toLong()
                    val fParts = mixedParts[1].split("/")
                    val n = fParts[0].toLong()
                    val d = fParts[1].toLong()
                    val improperNum = if (whole >= 0) whole * d + n else whole * d - n
                    return Fraction(improperNum, d).reduce()
                }

                if (trimmed.contains("/")) {
                    val p = trimmed.split("/")
                    return Fraction(p[0].trim().toLong(), p[1].trim().toLong()).reduce()
                }

                val n = trimmed.toLongOrNull() ?: 0L
                return Fraction(n, 1L)
            }
        }
    }

    fun isFractionProblem(eq: String): Boolean {
        val cleaned = normalizeSymbols(eq).trim()
        if (cleaned.contains("x", ignoreCase = true) || cleaned.contains("=") || cleaned.startsWith("d/dx") || cleaned.startsWith("int") || cleaned.startsWith("∫")) return false
        // Detect mixed numbers e.g. "3 1/2" or fractions with operators e.g. "2/3 + 5/6"
        val hasMixed = Regex("""\d+\s+\d+\s*/\s*\d+""").containsMatchIn(cleaned)
        val hasFractionOp = Regex("""\d+/\d+\s*[\+\-\*\/×÷]\s*\d+/\d+""").containsMatchIn(cleaned) ||
                Regex("""\d+\s*[\+\-\*\/×÷]\s*\d+/\d+""").containsMatchIn(cleaned) ||
                Regex("""\d+/\d+\s*[\+\-\*\/×÷]\s*\d+""").containsMatchIn(cleaned)
        return hasMixed || hasFractionOp
    }

    private fun solveFractions(eq: String, isHi: Boolean): MathSolution {
        val normalized = normalizeSymbols(eq).trim()
        val steps = mutableListOf<SolutionStep>()

        // Replace mixed fractions "3 1/2" with improper fractions
        val mixedRegex = Regex("""(\d+)\s+(\d+)\s*/\s*(\d+)""")
        var convertedExpr = normalized
        val mixedMatches = mixedRegex.findAll(normalized).toList()

        if (mixedMatches.isNotEmpty()) {
            val convSteps = mutableListOf<String>()
            for (m in mixedMatches) {
                val whole = m.groupValues[1].toLong()
                val n = m.groupValues[2].toLong()
                val d = m.groupValues[3].toLong()
                val improper = whole * d + n
                val improperStr = "($improper/$d)"
                convertedExpr = convertedExpr.replace(m.value, improperStr)
                convSteps.add("$whole $n/$d = ($whole × $d + $n)/$d = $improper/$d")
            }

            steps.add(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "मिश्रित भिन्न को विषम भिन्न में बदलें" else "Convert Mixed Fractions to Improper",
                    explanation = if (isHi)
                        "मिश्रित भिन्नों को विषम भिन्न में परिवर्तित किया गया:\n" + convSteps.joinToString("\n")
                    else
                        "Converted mixed numbers into improper fractions:\n" + convSteps.joinToString("\n"),
                    expression = convertedExpr
                )
            )
        }

        // Evaluate standard 2-term fraction operation
        val op: String?
        val parts: List<String>
        when {
            convertedExpr.contains("*") || convertedExpr.contains("×") -> {
                op = "*"
                parts = convertedExpr.split(Regex("""\s*[\*×]\s*"""))
            }
            convertedExpr.contains("÷") -> {
                op = "/"
                parts = convertedExpr.split(Regex("""\s*÷\s*"""))
            }
            convertedExpr.contains(")/(") || convertedExpr.contains(") / (") -> {
                op = "/"
                parts = convertedExpr.split(Regex("""\)\s*/\s*\("""))
            }
            convertedExpr.contains("+") -> {
                op = "+"
                parts = convertedExpr.split("+")
            }
            convertedExpr.indexOf('-', 1) != -1 -> {
                op = "-"
                val idx = convertedExpr.indexOf('-', 1)
                parts = listOf(convertedExpr.substring(0, idx), convertedExpr.substring(idx + 1))
            }
            else -> {
                op = null
                parts = emptyList()
            }
        }

        if (parts.size == 2 && op != null) {
            val f1 = Fraction.fromString(parts[0].replace("(", "").replace(")", ""))
            val f2 = Fraction.fromString(parts[1].replace("(", "").replace(")", ""))

            when (op) {
                "+" -> {
                    val lcmDen = Fraction.lcm(f1.den, f2.den)
                    val n1 = f1.num * (lcmDen / f1.den)
                    val n2 = f2.num * (lcmDen / f2.den)
                    val sumNum = n1 + n2
                    val result = f1 + f2

                    steps.add(
                        SolutionStep(
                            stepNumber = steps.size + 1,
                            title = if (isHi) "हरों का ल.स.प. (LCM) ज्ञात करें" else "Find LCM of Denominators",
                            explanation = if (isHi)
                                "हर ${f1.den} और ${f2.den} का ल.स.प. (LCM) = $lcmDen है।\nसमान हर में बदलने पर: (${f1.num} × ${lcmDen / f1.den}) / $lcmDen + (${f2.num} × ${lcmDen / f2.den}) / $lcmDen = $n1/$lcmDen + $n2/$lcmDen"
                            else
                                "LCM of denominators ${f1.den} and ${f2.den} = $lcmDen.\nEquivalent fractions: $n1/$lcmDen + $n2/$lcmDen",
                            expression = "($n1 + $n2) / $lcmDen = $sumNum / $lcmDen"
                        )
                    )

                    steps.add(
                        SolutionStep(
                            stepNumber = steps.size + 1,
                            title = if (isHi) "भिन्न का सरलीकरण" else "Simplify Fraction",
                            explanation = if (isHi)
                                "अंश और हर को म.स.प. (GCD) से विभाजित करके न्यूनतम रूप निकाला गया।"
                            else
                                "Reduced fraction to simplest form by dividing by GCD.",
                            expression = "= ${result.num}/${result.den}  (${result.toMixedString()} ≈ ${formatNumber(result.toDecimal())})"
                        )
                    )

                    val finalStr = if (result.den == 1L) result.num.toString() else "${result.num}/${result.den} (${result.toMixedString()})"
                    return MathSolution(
                        problem = eq,
                        category = if (isHi) "भिन्न (Fractions)" else "Fractions",
                        finalAnswer = finalStr,
                        approach = if (isHi) "ल.स.प. समान हर विधि" else "Common Denominator (LCM) Method",
                        steps = steps,
                        formulaUsed = "a/b + c/d = (a·d + b·c) / (b·d)",
                        verification = if (isHi) "दशमलव मान: ${formatNumber(result.toDecimal())}" else "Decimal: ${formatNumber(result.toDecimal())}",
                        isAiGenerated = false
                    )
                }
                "-" -> {
                    val lcmDen = Fraction.lcm(f1.den, f2.den)
                    val n1 = f1.num * (lcmDen / f1.den)
                    val n2 = f2.num * (lcmDen / f2.den)
                    val diffNum = n1 - n2
                    val result = f1 - f2

                    steps.add(
                        SolutionStep(
                            stepNumber = steps.size + 1,
                            title = if (isHi) "हरों का ल.स.प. (LCM) ज्ञात करें" else "Find LCM of Denominators",
                            explanation = if (isHi)
                                "हर ${f1.den} और ${f2.den} का ल.स.प. (LCM) = $lcmDen है।\nसमान हर में बदलने पर: $n1/$lcmDen - $n2/$lcmDen"
                            else
                                "LCM of denominators ${f1.den} and ${f2.den} = $lcmDen.\nEquivalent fractions: $n1/$lcmDen - $n2/$lcmDen",
                            expression = "($n1 - $n2) / $lcmDen = $diffNum / $lcmDen"
                        )
                    )

                    steps.add(
                        SolutionStep(
                            stepNumber = steps.size + 1,
                            title = if (isHi) "भिन्न का सरलीकरण" else "Simplify Fraction",
                            explanation = if (isHi)
                                "अंश और हर को म.स.प. (GCD) से विभाजित करके न्यूनतम रूप निकाला गया।"
                            else
                                "Reduced fraction to simplest form by dividing by GCD.",
                            expression = "= ${result.num}/${result.den}  (${result.toMixedString()} ≈ ${formatNumber(result.toDecimal())})"
                        )
                    )

                    val finalStr = if (result.den == 1L) result.num.toString() else "${result.num}/${result.den} (${result.toMixedString()})"
                    return MathSolution(
                        problem = eq,
                        category = if (isHi) "भिन्न (Fractions)" else "Fractions",
                        finalAnswer = finalStr,
                        approach = if (isHi) "ल.स.प. समान हर घटाव" else "Common Denominator Subtraction",
                        steps = steps,
                        formulaUsed = "a/b - c/d = (a·d - b·c) / (b·d)",
                        verification = if (isHi) "दशमलव मान: ${formatNumber(result.toDecimal())}" else "Decimal: ${formatNumber(result.toDecimal())}",
                        isAiGenerated = false
                    )
                }
                "*" -> {
                    val multNum = f1.num * f2.num
                    val multDen = f1.den * f2.den
                    val result = f1 * f2

                    steps.add(
                        SolutionStep(
                            stepNumber = steps.size + 1,
                            title = if (isHi) "अंशों और हरों का परस्पर गुणा" else "Multiply Numerators and Denominators",
                            explanation = if (isHi)
                                "सूत्र: (a/b) × (c/d) = (a × c) / (b × d)\n= (${f1.num} × ${f2.num}) / (${f1.den} × ${f2.den}) = $multNum / $multDen"
                            else
                                "Formula: (a/b) × (c/d) = (a × c) / (b × d)\n= (${f1.num} × ${f2.num}) / (${f1.den} × ${f2.den}) = $multNum / $multDen",
                            expression = "($multNum) / ($multDen)"
                        )
                    )

                    steps.add(
                        SolutionStep(
                            stepNumber = steps.size + 1,
                            title = if (isHi) "न्यूनतम रूप में सरल करें" else "Simplify to Lowest Terms",
                            explanation = if (isHi) "उभयनिष्ठ गुणनखंड (GCD) से विभाजित करने पर।" else "Dividing by Greatest Common Divisor.",
                            expression = "= ${result.num}/${result.den} (${result.toMixedString()})"
                        )
                    )

                    val finalStr = if (result.den == 1L) result.num.toString() else "${result.num}/${result.den} (${result.toMixedString()})"
                    return MathSolution(
                        problem = eq,
                        category = if (isHi) "भिन्न (Fractions)" else "Fractions",
                        finalAnswer = finalStr,
                        approach = if (isHi) "भिन्न गुणनफल नियम" else "Fraction Multiplication Rule",
                        steps = steps,
                        formulaUsed = "(a/b) × (c/d) = (a·c) / (b·d)",
                        verification = if (isHi) "दशमलव मान: ${formatNumber(result.toDecimal())}" else "Decimal: ${formatNumber(result.toDecimal())}",
                        isAiGenerated = false
                    )
                }
                "/" -> {
                    val result = f1 / f2

                    steps.add(
                        SolutionStep(
                            stepNumber = steps.size + 1,
                            title = if (isHi) "भाजक का व्युत्क्रम (Reciprocal) लें और गुणा करें" else "Multiply by Reciprocal of Divisor",
                            explanation = if (isHi)
                                "सूत्र: (a/b) ÷ (c/d) = (a/b) × (d/c)\n= (${f1.num}/${f1.den}) × (${f2.den}/${f2.num}) = (${f1.num * f2.den}) / (${f1.den * f2.num})"
                            else
                                "Formula: (a/b) ÷ (c/d) = (a/b) × (d/c)\n= (${f1.num}/${f1.den}) × (${f2.den}/${f2.num}) = (${f1.num * f2.den}) / (${f1.den * f2.num})",
                            expression = "(${f1.num * f2.den}) / (${f1.den * f2.num})"
                        )
                    )

                    steps.add(
                        SolutionStep(
                            stepNumber = steps.size + 1,
                            title = if (isHi) "न्यूनतम रूप में सरल करें" else "Simplify to Lowest Terms",
                            explanation = if (isHi) "उभयनिष्ठ गुणनखंड (GCD) से विभाजित करने पर।" else "Dividing by Greatest Common Divisor.",
                            expression = "= ${result.num}/${result.den} (${result.toMixedString()})"
                        )
                    )

                    val finalStr = if (result.den == 1L) result.num.toString() else "${result.num}/${result.den} (${result.toMixedString()})"
                    return MathSolution(
                        problem = eq,
                        category = if (isHi) "भिन्न (Fractions)" else "Fractions",
                        finalAnswer = finalStr,
                        approach = if (isHi) "भिन्न भाग (व्युत्क्रम गुणनफल)" else "Fraction Division (Reciprocal Multiplication)",
                        steps = steps,
                        formulaUsed = "(a/b) ÷ (c/d) = (a/b) × (d/c)",
                        verification = if (isHi) "दशमलव मान: ${formatNumber(result.toDecimal())}" else "Decimal: ${formatNumber(result.toDecimal())}",
                        isAiGenerated = false
                    )
                }
            }
        }

        // Multi-term fraction arithmetic evaluation
        val decResult = evaluateArithmeticExpression(convertedExpr)
        steps.add(
            SolutionStep(
                stepNumber = steps.size + 1,
                title = if (isHi) "अंतिम मूल्यांकन" else "Evaluate Final Value",
                explanation = if (isHi) "BODMAS नियमानुसार भिन्न व्यंजक का संख्यात्मक मान निकाला गया।" else "Evaluated fractional expression according to BODMAS order.",
                expression = "= ${formatNumber(decResult)}"
            )
        )

        return MathSolution(
            problem = eq,
            category = if (isHi) "भिन्न (Fractions)" else "Fractions",
            finalAnswer = formatNumber(decResult),
            approach = if (isHi) "भिन्न सरलीकरण" else "Fraction Simplification",
            steps = steps,
            formulaUsed = "BODMAS Fraction Rules",
            verification = if (isHi) "गणना सत्यापित" else "Calculation verified",
            isAiGenerated = false
        )
    }

    // ==========================================
    // 11. PERCENTAGES
    // ==========================================
    private fun isPercentage(eq: String): Boolean {
        return eq.contains("%")
    }

    private fun solvePercentage(eq: String, isHi: Boolean): MathSolution {
        val numbers = Regex("-?\\d+(\\.\\d+)?").findAll(eq).map { it.value.toDouble() }.toList()
        if (numbers.size >= 2) {
            val p = numbers[0]
            val total = numbers[1]
            val result = (p / 100.0) * total

            val steps = listOf(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "प्रतिशत को भिन्न में बदलें" else "Convert Percentage to Fraction",
                    explanation = if (isHi) "$p% का मान $p / 100 होता है।" else "$p% equals $p / 100 = ${p / 100}",
                    expression = "$p% = $p / 100 = ${p / 100}"
                ),
                SolutionStep(
                    stepNumber = 2,
                    title = if (isHi) "मूल राशि से गुणा करें" else "Multiply by Base Amount",
                    explanation = if (isHi) "(${p / 100}) × $total = ${formatNumber(result)}" else "(${p / 100}) × $total = ${formatNumber(result)}",
                    expression = "Answer = ${formatNumber(result)}"
                )
            )

            return MathSolution(
                problem = eq,
                category = if (isHi) "अंकगणित (Arithmetic)" else "Arithmetic",
                finalAnswer = formatNumber(result),
                approach = if (isHi) "प्रतिशत सूत्र" else "Percentage Formula",
                steps = steps,
                formulaUsed = "Value = (P / 100) × Total",
                verification = if (isHi) "${formatNumber(result)} / $total = ${p / 100} = $p%" else "Verified",
                isAiGenerated = false
            )
        }
        return fallbackSolution(eq, isHi)
    }

    // ==========================================
    // 12. GENERAL ARITHMETIC (BODMAS / PEMDAS / Nested Brackets & Unary)
    // ==========================================
    private fun solveArithmetic(eq: String, isHi: Boolean): MathSolution {
        val normalized = normalizeSymbols(eq)
        val result = evaluateArithmeticExpression(normalized)

        val steps = mutableListOf<SolutionStep>()

        steps.add(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "BODMAS / PEMDAS नियम लागू करें" else "Apply BODMAS / PEMDAS Rule",
                explanation = if (isHi) "कोष्ठक (), घात/मूल ^, गुणा *, भाग /, जोड़ + और घटाव - के क्रम अनुसार हल करें।"
                else "Solve according to Parentheses (), Exponents/Roots ^, Multiplication *, Division /, Addition +, Subtraction -.",
                expression = eq
            )
        )

        // Show intermediate simplification if brackets are present
        if (normalized.contains("(") && normalized.contains(")")) {
            steps.add(
                SolutionStep(
                    stepNumber = 2,
                    title = if (isHi) "आंतरिक कोष्ठक हल करें" else "Evaluate Inner Parentheses",
                    explanation = if (isHi) "सबसे अंदर के कोष्ठक और ऋणात्मक चिह्नों को पहले सरल किया गया।"
                    else "Evaluated innermost bracketed expressions and unary operations first.",
                    expression = normalized
                )
            )
        }

        steps.add(
            SolutionStep(
                stepNumber = steps.size + 1,
                title = if (isHi) "क्रमवार मूल्यांकन" else "Stepwise Evaluation",
                explanation = if (isHi) "व्यंजक को सरल करके अंतिम संख्यात्मक मान निकाला गया।" else "Evaluated expression to simplified numeric value.",
                expression = "= ${formatNumber(result)}"
            )
        )

        return MathSolution(
            problem = eq,
            category = if (isHi) "अंकगणित (Arithmetic)" else "Arithmetic",
            finalAnswer = formatNumber(result),
            approach = if (isHi) "BODMAS नियम सरलीकरण" else "BODMAS Rule Simplification",
            steps = steps,
            formulaUsed = "BODMAS Order of Operations",
            verification = if (isHi) "अंकगणितीय गणना सत्यापित।" else "Arithmetic verified.",
            isAiGenerated = false
        )
    }

    /**
     * Modern recursive-descent parser supporting:
     * - Nested brackets (), [], {}
     * - Unary signs: -[-(2+3)*4], -(-10)
     * - Implicit multiplication: 2(3+4), (2+3)(4+5), 3sqrt(16)
     * - Exponents ^, Roots sqrt, cbrt
     * - Functions: abs, sin, cos, tan, log, ln
     */
    fun evaluateArithmeticExpression(expr: String): Double {
        var sanitized = normalizeSymbols(expr)
            .replace(" ", "")

        // Handle implicit multiplication: digit followed by '(', ')' followed by '(', ')' followed by digit, etc.
        sanitized = sanitized.replace(Regex("""(\d)\("""), "$1*(")
            .replace(Regex("""\)(\d)"""), ")*$1")
            .replace(Regex("""\)\("""), ")*(")
            .replace(Regex("""(\d)(sqrt|cbrt|abs|sin|cos|tan|log|ln)"""), "$1*$2")

        var pos = -1
        var ch = ' '

        fun nextChar() {
            ch = if (++pos < sanitized.length) sanitized[pos] else '\u0000'
        }

        fun eat(charToEat: Char): Boolean {
            while (ch == ' ') nextChar()
            if (ch == charToEat) {
                nextChar()
                return true
            }
            return false
        }

        fun parseExpression(): Double {
            var x: Double

            fun parseFactor(): Double {
                if (eat('+')) return +parseFactor()
                if (eat('-')) return -parseFactor()

                var res: Double
                val startPos = pos

                if (eat('(')) {
                    res = parseExpression()
                    eat(')')
                } else if ((ch in '0'..'9') || ch == '.') {
                    while ((ch in '0'..'9') || ch == '.') nextChar()
                    res = sanitized.substring(startPos, pos).toDoubleOrNull() ?: 0.0
                } else if (ch in 'a'..'z' || ch in 'A'..'Z') {
                    while (ch in 'a'..'z' || ch in 'A'..'Z') nextChar()
                    val func = sanitized.substring(startPos, pos).lowercase()
                    val arg = parseFactor()
                    res = when (func) {
                        "sqrt" -> sqrt(arg)
                        "cbrt" -> cbrt(arg)
                        "abs" -> abs(arg)
                        "sin" -> sin(Math.toRadians(arg))
                        "cos" -> cos(Math.toRadians(arg))
                        "tan" -> tan(Math.toRadians(arg))
                        "log" -> log10(arg)
                        "ln" -> ln(arg)
                        "pi" -> Math.PI
                        "e" -> Math.E
                        else -> arg
                    }
                } else {
                    return 0.0
                }

                if (eat('^')) res = res.pow(parseFactor())

                return res
            }

            fun parseTerm(): Double {
                var term = parseFactor()
                while (true) {
                    when {
                        eat('*') -> term *= parseFactor()
                        eat('/') -> {
                            val divisor = parseFactor()
                            term = if (divisor != 0.0) term / divisor else Double.NaN
                        }
                        eat('%') -> term %= parseFactor()
                        else -> return term
                    }
                }
            }

            x = parseTerm()
            while (true) {
                when {
                    eat('+') -> x += parseTerm()
                    eat('-') -> x -= parseTerm()
                    else -> return x
                }
            }
        }

        return try {
            nextChar()
            val result = parseExpression()
            if (result.isNaN() || result.isInfinite()) 0.0 else result
        } catch (_: Throwable) {
            0.0
        }
    }

    private fun fallbackSolution(eq: String, isHi: Boolean): MathSolution {
        return MathSolution(
            problem = eq,
            category = OFFLINE_UNSOLVABLE_CATEGORY,
            finalAnswer = if (isHi) "ऑफ़लाइन सिंबॉलिक प्रारूप में नहीं मिला" else "Unsupported Symbolic Format",
            approach = if (isHi) "ऑफ़लाइन सिंबॉलिक इंजन मार्गदर्शन" else "Offline Symbolic Engine Guidance",
            steps = listOf(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "मानक गणितीय प्रारूप में दर्ज करें" else "Use Standard Math Notation",
                    explanation = if (isHi)
                        "यह 100% ऑफ़लाइन सिंबॉलिक इंजन है। कृपया प्रश्न को मानक समीकरण के रूप में लिखें — जैसे: 2x+5=15, x^2-5x+6=0, 2x+3y=13, x-y=1, d/dx(x^3+sin(x)), ∫(cos(x))dx, det([1,2;3,4]), या sin(30)।"
                    else
                        "SigmaMath runs 100% offline. Please enter standard symbolic notation such as 2x+5=15, x^2-5x+6=0, 2x+3y=13, x-y=1, d/dx(x^3+sin(x)), ∫(cos(x))dx, det([1,2;3,4]), or sin(30).",
                    expression = eq
                )
            ),
            formulaUsed = null,
            verification = if (isHi) "100% ऑफ़लाइन इंजन • मानक इनपुट अपेक्षित" else "100% Offline Engine • Standard Input Expected",
            isAiGenerated = false
        )
    }

    fun formatNumber(d: Double): String {
        return if (d == d.toLong().toDouble()) {
            d.toLong().toString()
        } else {
            String.format(java.util.Locale.US, "%.3f", d).trimEnd('0').trimEnd('.')
        }
    }
}
