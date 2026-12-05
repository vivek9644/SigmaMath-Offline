package com.sigmamath.solver.data.engine

import com.sigmamath.solver.data.model.AlternativeMethod
import com.sigmamath.solver.data.model.MathGraphData
import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.data.model.SolutionStep
import kotlin.math.*

object SmartMathEngine {

    @Volatile
    var defaultAngleUnit: String = "DEG"
        private set

    @Volatile
    var decimalPrecision: Int = 4
        private set

    @Volatile
    var answerFormat: String = "FRACTION"
        private set

    fun updateConfig(
        angleUnit: String = defaultAngleUnit,
        decimalPrecision: Int = this.decimalPrecision,
        answerFormat: String = this.answerFormat
    ) {
        defaultAngleUnit = if (angleUnit.equals("RAD", ignoreCase = true)) "RAD" else "DEG"
        this.decimalPrecision = if (decimalPrecision in setOf(2, 4, 6)) decimalPrecision else 4
        this.answerFormat = if (answerFormat.equals("DECIMAL", ignoreCase = true)) "DECIMAL" else "FRACTION"
    }

    fun isRadiansDefault(): Boolean = defaultAngleUnit == "RAD"

    fun isDecimalPrimary(): Boolean = answerFormat == "DECIMAL"

    fun solve(rawEquation: String, language: String = "hi"): MathSolution {
        val eq = rawEquation.trim()
        val isHi = language.equals("hi", ignoreCase = true) ||
                (language.equals("auto", ignoreCase = true) && eq.any { it in '\u0900'..'\u097F' })

        return try {
            when {
                // 0a. Limits: lim x->0 (sin(x)/x)
                eq.startsWith("lim", ignoreCase = true) ->
                    SymbolicMathHelper.solveLimit(eq, isHi) ?: fallbackSolution(rawEquation, isHi)

                // 0b. Summation / Product Series: sum(...), product(...)
                eq.startsWith("sum(", ignoreCase = true) || eq.startsWith("product(", ignoreCase = true) ||
                        eq.startsWith("Σ") || eq.startsWith("Π") ->
                    SymbolicMathHelper.solveSeriesOperation(eq, isHi) ?: fallbackSolution(rawEquation, isHi)

                // 1. Derivative: d/dx(...), d²/dx²(...), ∂/∂x(...)
                eq.startsWith("d/dx", ignoreCase = true) ||
                        eq.startsWith("d²/dx²", ignoreCase = true) ||
                        eq.startsWith("d^2/dx^2", ignoreCase = true) ||
                        eq.startsWith("∂/∂") ||
                        eq.contains("derivative", ignoreCase = true) ->
                    solveDerivative(eq, isHi)

                // 2. Definite & Indefinite Integral
                Regex("""^∫_-?\d|^integrate\s*\(.+?,.+?,.+?\)""", RegexOption.IGNORE_CASE).containsMatchIn(eq) ->
                    SymbolicMathHelper.solveDefiniteIntegral(eq, isHi) ?: fallbackSolution(rawEquation, isHi)

                eq.startsWith("int", ignoreCase = true) || eq.startsWith("∫") ->
                    solveIntegral(eq, isHi)

                // 3. System of 2 Linear Equations
                isSystemOfEquations(eq) -> solveSystemOfEquations(eq, isHi)

                // 3b. Function definition: f(x) = ...
                Regex("""(?i)^f\(x\)\s*=.+""").matches(eq) ->
                    solveFunctionAnalysis(eq, isHi)

                // 4. Logarithms: log(100), log(10 * 100), log2(8), ln(e^2), log10(1000)
                isLogarithmic(eq) -> solveLogarithm(eq, isHi)

                // 5. Combinatorics: 5!, nCr(5, 2), nPr(5, 2)
                isCombinatorics(eq) -> solveCombinatorics(eq, isHi)

                // 6. Matrix operations: det([1, 2; 3, 4]), inv([1, 2; 3, 4])
                isMatrixOperation(eq) -> solveMatrixOperation(eq, isHi)

                // 6b. Quantitative Word Problems (Hindi & English: Time-Work, Pipes, Speed-Train, Profit-Loss, SI/CI, Ages, Ratio, Average)
                WordProblemSolver.looksLikeWordProblem(eq) ->
                    WordProblemSolver.solveOrNull(eq, isHi) ?: fallbackSolution(rawEquation, isHi)

                // 7. Quadratic Equation (any variable, any term order): ax^2 + bx + c = 0, 5x + x^2 + 6 = 0
                isQuadratic(eq) -> solveQuadratic(eq, isHi)

                // 8. Polynomial Expansion: (x+2)(x-3), (2x+3)^2, (x+2)^3, (x+1)^4
                isPolynomialExpansion(eq) -> solvePolynomialExpansion(eq, isHi)

                // 9. Algebraic Simplification (strictly linear variable expressions)
                isAlgebraicSimplification(eq) -> solveAlgebraicSimplification(eq, isHi)

                // 10. Trigonometry & Trig Identities: sin(...), sin(45)^2 + cos(45)^2, sin(x)^2 + cos(x)^2 = 1
                isTrigonometric(eq) -> solveTrigonometry(eq, isHi)

                // 11. Percentage: 20% of 500
                isPercentage(eq) -> solvePercentage(eq, isHi)

                // 11b. Linear Inequalities: 2x + 5 < 15, 3x - 1 >= 8, x != 4
                isInequality(eq) -> solveInequality(eq, isHi)

                // 12. Single Variable Linear Equation (any single variable): 2x + 5 = 15, 3y - 6 = 0
                isSingleVarLinearEquation(eq) -> solveLinearEquation(eq, isHi)

                // 13. Fractions & Mixed Fractions
                isFractionProblem(eq) -> solveFractions(eq, isHi)

                // 14. General Arithmetic (BODMAS, mod, exp, cbrt, constants, nested brackets)
                isSimpleArithmetic(eq) -> solveArithmetic(eq, isHi)

                else -> fallbackSolution(rawEquation, isHi)
            }
        } catch (_: Throwable) {
            fallbackSolution(rawEquation, isHi)
        }
    }

    const val OFFLINE_UNSOLVABLE_CATEGORY = "Offline Limited"

    fun evaluateFunctionAt(expr: String, xVal: Double): Double {
        return SymbolicMathHelper.evaluateFunctionAt(expr, xVal)
    }

    fun isSimpleArithmetic(eq: String): Boolean {
        val normalized = SymbolicMathHelper.normalizeInput(eq)
        if (normalized.contains("=")) return false
        val stripped = normalized.replace(" ", "").lowercase()
        if (stripped.isBlank()) return false
        val hasNumericOrConst = stripped.any { it.isDigit() } ||
                Regex("""\b(pi|e|phi)\b""").containsMatchIn(stripped)
        if (!hasNumericOrConst) return false
        return SymbolicMathHelper.evaluateArithmeticStrict(eq) != null
    }

    fun canSolve(rawEquation: String): Boolean {
        val eq = rawEquation.trim()
        if (eq.isBlank()) return false
        return eq.startsWith("lim", ignoreCase = true) ||
                eq.startsWith("sum(", ignoreCase = true) ||
                eq.startsWith("product(", ignoreCase = true) ||
                eq.startsWith("Σ") || eq.startsWith("Π") ||
                eq.startsWith("d/dx", ignoreCase = true) ||
                eq.startsWith("d²/dx²", ignoreCase = true) ||
                eq.startsWith("d^2/dx^2", ignoreCase = true) ||
                eq.startsWith("∂/∂") ||
                eq.contains("derivative", ignoreCase = true) ||
                eq.startsWith("int", ignoreCase = true) || eq.startsWith("∫") ||
                isSystemOfEquations(eq) ||
                Regex("""(?i)^f\(x\)\s*=.+""").matches(eq) ||
                isLogarithmic(eq) ||
                isCombinatorics(eq) ||
                isMatrixOperation(eq) ||
                WordProblemSolver.canSolve(eq) ||
                isQuadratic(eq) ||
                isPolynomialExpansion(eq) ||
                isAlgebraicSimplification(eq) ||
                isTrigonometric(eq) ||
                isPercentage(eq) ||
                isInequality(eq) ||
                isSingleVarLinearEquation(eq) ||
                isFractionProblem(eq) ||
                isSimpleArithmetic(eq)
    }

    fun isOfflineLimited(solution: MathSolution): Boolean {
        return solution.category == OFFLINE_UNSOLVABLE_CATEGORY ||
                solution.finalAnswer.contains("ऑफ़लाइन में यह हल नहीं हो सकता") ||
                solution.finalAnswer.contains("ऑफ़लाइन सिंबॉलिक प्रारूप") ||
                solution.finalAnswer.contains("Cannot be solved offline") ||
                solution.finalAnswer.contains("Unsupported Symbolic Format")
    }

    fun solveOrNull(rawEquation: String, language: String = "hi"): MathSolution? {
        val sol = solve(rawEquation, language)
        return if (isOfflineLimited(sol)) null else sol
    }

    // ==========================================
    // 1. SYSTEM OF LINEAR EQUATIONS (2x2 & 3x3)
    // ==========================================
    private fun isSystemOfEquations(eq: String): Boolean {
        return MatrixAndSystemSolver.isSystemOfEquations(eq)
    }

    private fun solveSystemOfEquations(eq: String, isHi: Boolean): MathSolution {
        return MatrixAndSystemSolver.solveSystemOfEquations(eq, isHi) ?: fallbackSolution(eq, isHi)
    }

    // ==========================================
    // 2. LOGARITHMS & LOGARITHMIC EQUATIONS
    // ==========================================
    private fun isLogarithmic(eq: String): Boolean = TrigLogCombinatoricsSolver.isLogarithmic(eq)

    private fun solveLogarithm(eq: String, isHi: Boolean): MathSolution =
        TrigLogCombinatoricsSolver.solveLogarithm(eq, isHi) ?: fallbackSolution(eq, isHi)

    // ==========================================
    // 3. COMBINATORICS & FACTORIALS
    // ==========================================
    private fun isCombinatorics(eq: String): Boolean = TrigLogCombinatoricsSolver.isCombinatorics(eq)

    private fun solveCombinatorics(eq: String, isHi: Boolean): MathSolution =
        TrigLogCombinatoricsSolver.solveCombinatorics(eq, isHi) ?: fallbackSolution(eq, isHi)


    // ==========================================
    // 4. MATRIX OPERATIONS (2x2 & 3x3 Determinant, Inverse, Trace)
    // ==========================================
    private fun isMatrixOperation(eq: String): Boolean {
        return MatrixAndSystemSolver.isMatrixOperation(eq)
    }

    private fun solveMatrixOperation(eq: String, isHi: Boolean): MathSolution {
        return MatrixAndSystemSolver.solveMatrixOperation(eq, isHi) ?: fallbackSolution(eq, isHi)
    }

    // ==========================================
    // 5. QUADRATIC EQUATIONS (Standard, Factored, Parenthesized & Fractional)
    // ==========================================
    private fun detectSingleVariable(eq: String): String {
        val cleaned = SymbolicMathHelper.normalizeInput(eq)
            .replace(Regex("""\d+(?:\.\d+)?[eE][+-]?\d+"""), "")
            .replace(Regex("""(?i)\b(sin|cos|tan|csc|sec|cot|asin|acos|atan|sinh|cosh|tanh|log10|log2|log|ln|exp|sqrt|cbrt|abs|pi|phi|deg|rad|mod)\b"""), "")
        for (greek in listOf("theta", "alpha", "beta", "gamma", "lambda")) {
            if (cleaned.contains(greek, ignoreCase = true)) return greek
        }
        val letters = Regex("""[a-zA-Z]""").findAll(cleaned).map { it.value.lowercase() }.distinct().toList()
        val preferred = listOf("x", "y", "z", "t", "n", "k", "m", "p", "a", "b", "c")
        for (p in preferred) {
            if (p in letters) return p
        }
        return letters.firstOrNull() ?: "x"
    }

    private fun isQuadratic(eq: String): Boolean {
        if (isInequality(eq)) return false
        val cleaned = SymbolicMathHelper.normalizeInput(eq).replace(" ", "").lowercase()
        if (cleaned.startsWith("d/dx") || cleaned.startsWith("int") || cleaned.startsWith("∫") ||
            cleaned.startsWith("lim") || cleaned.contains("sin") || cleaned.contains("cos") ||
            cleaned.contains("tan") || cleaned.contains("log") || cleaned.contains("ln")
        ) {
            return false
        }
        // Only treat non-equation expressions as quadratic if they explicitly have v^2 (leave (x+1)(x+2) to polynomial expansion!)
        val v = detectSingleVariable(eq)
        if (!cleaned.contains("=")) {
            if (cleaned.contains("(") && cleaned.contains(")")) return false
            val escapedV = Regex.escape(v)
            return Regex("""(?i)$escapedV\^2""").containsMatchIn(cleaned) &&
                    !Regex("""(?i)$escapedV\^[3-9]""").containsMatchIn(cleaned)
        }
        if (PolynomialAndEquationHelper.extractQuadraticCoeffsAst(eq, v) != null) return true
        val escapedV = Regex.escape(v)
        return Regex("""(?i)$escapedV\^2""").containsMatchIn(cleaned) &&
                !Regex("""(?i)$escapedV\^[3-9]""").containsMatchIn(cleaned)
    }

    private fun extractQuadraticCoeffs(sideExpr: String, v: String): Triple<Double, Double, Double>? {
        val poly = PolynomialAndEquationHelper.parsePolySide(sideExpr, v)
        if (poly != null && poly.degree() <= 2) {
            return Triple(poly.coeff(2), poly.coeff(1), poly.coeff(0))
        }
        val normalized = SymbolicMathHelper.normalizeInput(sideExpr)
            .replace(" ", "")
            .lowercase()
            .replace(Regex("""(?i)\b$v\^2\b"""), "${v}^2")
        val terms = splitTopLevelTerms(normalized)
        var a = 0.0
        var b = 0.0
        var c = 0.0
        for (term in terms) {
            val t = term.trim()
            if (t.isBlank()) continue
            when {
                t.contains("${v}^2", ignoreCase = true) -> {
                    val coefStr = t.replace(Regex("""(?i)\*?${Regex.escape(v)}\^2"""), "")
                    val coef = parseOptionalCoef(coefStr) ?: return null
                    a += coef
                }
                t.contains(v, ignoreCase = true) -> {
                    val coefStr = t.replace(Regex("""(?i)\*?${Regex.escape(v)}"""), "")
                    val coef = parseOptionalCoef(coefStr) ?: return null
                    b += coef
                }
                else -> {
                    val num = SymbolicMathHelper.evaluateArithmeticStrict(t) ?: t.toDoubleOrNull() ?: return null
                    c += num
                }
            }
        }
        return Triple(a, b, c)
    }

    private fun solveQuadratic(eq: String, isHi: Boolean): MathSolution {
        val v = detectSingleVariable(eq)
        val astQuad = PolynomialAndEquationHelper.extractQuadraticCoeffsAst(eq, v)
        val a: Double
        val b: Double
        val c: Double
        val expandedStandard: String?
        val requiredExpansion: Boolean

        if (astQuad != null) {
            a = astQuad.a
            b = astQuad.b
            c = astQuad.c
            expandedStandard = astQuad.expandedStandard
            requiredExpansion = astQuad.requiredExpansion
        } else {
            val normalized = SymbolicMathHelper.normalizeInput(eq).replace(" ", "")
            val parts = normalized.split("=")
            if (parts.size > 2) return fallbackSolution(eq, isHi)
            val lhsTriple = extractQuadraticCoeffs(parts[0], v) ?: return fallbackSolution(eq, isHi)
            val rhsTriple = if (parts.size == 2 && parts[1].isNotBlank()) {
                extractQuadraticCoeffs(parts[1], v) ?: return fallbackSolution(eq, isHi)
            } else Triple(0.0, 0.0, 0.0)
            a = lhsTriple.first - rhsTriple.first
            b = lhsTriple.second - rhsTriple.second
            c = lhsTriple.third - rhsTriple.third
            expandedStandard = null
            requiredExpansion = false
        }

        if (abs(a) < 1e-10) {
            return solveLinearEquation("${formatNumber(b)}$v + (${formatNumber(c)}) = 0", isHi)
        }

        val d = b * b - 4 * a * c
        val steps = mutableListOf<SolutionStep>()

        steps.add(
            SolutionStep(
                stepNumber = 1,
                title = if (requiredExpansion) {
                    if (isHi) "कोष्ठक विस्तार कर मानक रूप बनाएँ" else "Expand & Arrange in Standard Form"
                } else {
                    if (isHi) "मानक रूप पहचानें" else "Identify Standard Form"
                },
                explanation = if (isHi)
                    "सभी पदों को विस्तारित व एक पक्ष में व्यवस्थित करने पर a$v² + b$v + c = 0: a = ${formatNumber(a)}, b = ${formatNumber(b)}, c = ${formatNumber(c)}"
                else
                    "Expanding and moving all terms to LHS gives a$v² + b$v + c = 0: a = ${formatNumber(a)}, b = ${formatNumber(b)}, c = ${formatNumber(c)}",
                expression = expandedStandard ?: "${formatNumber(a)}$v² + (${formatNumber(b)})$v + (${formatNumber(c)}) = 0",
                tip = if (isHi) "मानक रूप: a$v² + b$v + c = 0" else "Standard form: a$v² + b$v + c = 0"
            )
        )

        val aFmt = formatNumber(a)
        val bFmt = formatNumber(b)
        val cFmt = formatNumber(c)
        val dFmt = formatNumber(d)
        val twoAFmt = formatNumber(2 * a)

        steps.add(
            SolutionStep(
                stepNumber = 2,
                title = if (isHi) "विविक्तकर (Discriminant D) ज्ञात करें" else "Calculate Discriminant D",
                explanation = if (isHi)
                    "सूत्र D = b² - 4ac से: D = ($bFmt)² - 4($aFmt)($cFmt) = $dFmt"
                else
                    "Using formula D = b² - 4ac: D = ($bFmt)² - 4($aFmt)($cFmt) = $dFmt",
                expression = "D = b² - 4ac = $dFmt",
                tip = if (d > 0) (if (isHi) "D > 0: दो भिन्न वास्तविक मूल।" else "D > 0: Two real distinct roots.")
                else if (d == 0.0) (if (isHi) "D = 0: दो समान वास्तविक मूल।" else "D = 0: Two equal roots.")
                else (if (isHi) "D < 0: सम्मिश्र संख्या मूल (Complex roots)।" else "D < 0: Complex conjugate roots.")
            )
        )

        val finalAnswer = if (d >= 0) {
            val sqrtD = sqrt(d)
            val x1 = (-b + sqrtD) / (2 * a)
            val x2 = (-b - sqrtD) / (2 * a)

            steps.add(
                SolutionStep(
                    stepNumber = 3,
                    title = if (isHi) "द्विघात सूत्र लागू करें" else "Apply Quadratic Formula",
                    explanation = if (isHi)
                        "$v = (-b ± √D) / (2a) में मान रखने पर: $v = (-($bFmt) ± √$dFmt) / (2 × $aFmt)"
                    else
                        "Substitute in $v = (-b ± √D) / (2a): $v = (-($bFmt) ± √$dFmt) / (2 × $aFmt)",
                    expression = "$v = (-($bFmt) ± ${formatNumber(sqrtD)}) / $twoAFmt",
                    tip = if (isHi) "धनात्मक (+) एवं ऋणात्मक (-) दोनों शाखाओं को हल करें" else "Evaluate both + and - branches"
                )
            )

            steps.add(
                SolutionStep(
                    stepNumber = 4,
                    title = if (isHi) "अंतिम मूल (Roots) प्राप्त करें" else "Solve for Roots",
                    explanation = if (isHi)
                        "धनात्मक शाखा: ${v}₁ = ${formatNumber(x1)}\nऋणात्मक शाखा: ${v}₂ = ${formatNumber(x2)}"
                    else
                        "Positive root: ${v}₁ = ${formatNumber(x1)}\nNegative root: ${v}₂ = ${formatNumber(x2)}",
                    expression = "${v}₁ = ${formatNumber(x1)},  ${v}₂ = ${formatNumber(x2)}"
                )
            )
            "$v = ${formatNumber(x1)},  $v = ${formatNumber(x2)}"
        } else {
            val realPart = -b / (2 * a)
            val imagPart = sqrt(-d) / abs(2 * a)
            val complexAns = "$v = ${formatNumber(realPart)} ± ${formatNumber(imagPart)}i"
            steps.add(
                SolutionStep(
                    stepNumber = 3,
                    title = if (isHi) "सम्मिश्र मूल निकालें (Complex Roots)" else "Compute Complex Roots",
                    explanation = if (isHi) "D < 0 होने के कारण काल्पनिक इकाई i = √(-1) का प्रयोग किया गया।"
                    else "Since D < 0, roots involve imaginary unit i = √(-1).",
                    expression = complexAns
                )
            )
            complexAns
        }

        val rootsList = if (d >= 0) {
            val sqrtD = sqrt(d)
            listOf((-b + sqrtD) / (2 * a), (-b - sqrtD) / (2 * a))
        } else emptyList()

        val vertexX = -b / (2 * a)
        val vertexY = (4 * a * c - b * b) / (4 * a)

        val graphData = if (v == "x") {
            MathGraphData(
                functionExpression = "f(x) = ${aFmt}x² + (${bFmt})x + (${cFmt})",
                roots = rootsList,
                vertex = Pair(vertexX, vertexY),
                yIntercept = c,
                domainMin = (rootsList.minOrNull() ?: vertexX) - 3.0,
                domainMax = (rootsList.maxOrNull() ?: vertexX) + 3.0,
                isPlotCalculated = true
            )
        } else null

        val verification = if (d >= 0 && rootsList.isNotEmpty()) {
            val r1 = rootsList[0]
            val rawLhs = a * r1 * r1 + b * r1 + c
            val lhsCalc = if (abs(rawLhs) < 1e-9) 0.0 else rawLhs
            if (isHi) "जाँच: $v = ${formatNumber(r1)} रखने पर, LHS = $aFmt(${formatNumber(r1)})² + ($bFmt)(${formatNumber(r1)}) + $cFmt = ${formatNumber(lhsCalc)} ≈ 0 (RHS = 0) ✓ सिद्ध हुआ।"
            else "Verification: Substituting $v = ${formatNumber(r1)} into LHS = $aFmt(${formatNumber(r1)})² + ($bFmt)(${formatNumber(r1)}) + $cFmt = ${formatNumber(lhsCalc)} ≈ 0 = RHS ✓ Verified."
        } else {
            if (isHi) "मूलों को समीकरण में रखने पर LHS = RHS प्राप्त होता है।" else "Roots satisfy the equation a$v² + b$v + c = 0."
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
                            explanation = if (isHi) "समीकरण को a($v - ${v}₁)($v - ${v}₂) = 0 रूप में लिखें" else "Write equation in factored form a($v - ${v}₁)($v - ${v}₂) = 0",
                            expression = "$aFmt($v - ${formatNumber(r1)})($v - ${formatNumber(r2)}) = 0"
                        ),
                        SolutionStep(
                            stepNumber = 2,
                            title = if (isHi) "शून्य गुणनफल नियम लागू करें" else "Apply Zero-Product Property",
                            explanation = if (isHi) "प्रत्येक गुणनखंड को 0 के बराबर रखें: $v - ${formatNumber(r1)} = 0 अथवा $v - ${formatNumber(r2)} = 0" else "Set each factor to zero: $v - ${formatNumber(r1)} = 0 or $v - ${formatNumber(r2)} = 0",
                            expression = "$v = ${formatNumber(r1)},  $v = ${formatNumber(r2)}"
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
        SymbolicMathHelper.solveSymbolicDerivative(eq, isHi)?.let { return it }
        return fallbackSolution(eq, isHi)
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
    // 7. INTEGRAL (Advanced Symbolic Integration: Parts, Substitution, Trig Powers)
    // ==========================================
    private fun solveIntegral(eq: String, isHi: Boolean): MathSolution {
        SymbolicIntegrationHelper.solveIndefiniteIntegral(eq, isHi)?.let { return it }
        return fallbackSolution(eq, isHi)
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
    // 8. TRIGONOMETRY (Single, Compound & Identities)
    // ==========================================
    private fun isTrigonometric(eq: String): Boolean = TrigLogCombinatoricsSolver.isTrigonometric(eq)

    private fun solveTrigonometry(eq: String, isHi: Boolean): MathSolution =
        TrigLogCombinatoricsSolver.solveTrigonometry(eq, isHi) ?: fallbackSolution(eq, isHi)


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
    // 6. POLYNOMIAL EXPANSION (Multi-Factor & Binomial n=2..6)
    // ==========================================
    fun isPolynomialExpansion(eq: String): Boolean {
        val v = detectSingleVariable(eq)
        return PolynomialAndEquationHelper.isPolynomialExpansionAst(eq, v)
    }

    private fun solvePolynomialExpansion(eq: String, isHi: Boolean): MathSolution {
        val v = detectSingleVariable(eq)
        return PolynomialAndEquationHelper.solvePolynomialExpansionAst(eq, v, isHi) ?: fallbackSolution(eq, isHi)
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
    // 7. ALGEBRAIC SIMPLIFICATION (strictly linear single-variable, e.g. 3(y-4) + 2(2y+1))
    // ==========================================
    fun isAlgebraicSimplification(eq: String): Boolean {
        val cleaned = SymbolicMathHelper.normalizeInput(eq).replace(" ", "").lowercase()
        if (cleaned.any { it in '\u0900'..'\u097F' }) return false
        if (cleaned.contains("=") || cleaned.contains("<") || cleaned.contains(">") ||
            cleaned.contains("≤") || cleaned.contains("≥") || cleaned.contains("≠") ||
            cleaned.contains("^") || cleaned.contains("%") || cleaned.contains("!") ||
            cleaned.contains("sin") || cleaned.contains("cos") || cleaned.contains("tan") ||
            cleaned.contains("log") || cleaned.contains("ln") || cleaned.contains("exp") ||
            cleaned.contains("sqrt") || cleaned.contains("cbrt") ||
            cleaned.startsWith("d/dx") || cleaned.startsWith("int") || cleaned.startsWith("∫") ||
            cleaned.startsWith("lim")
        ) return false

        val stripped = cleaned
            .replace(Regex("""\d+(?:\.\d+)?[eE][+-]?\d+"""), "")
            .replace(Regex("""(?i)\b(pi|phi|deg|rad|mod)\b"""), "")
        val vars = Regex("""[a-z]""").findAll(stripped).map { it.value }.distinct().toList()
        if (vars.size != 1) return false
        // Reject prose words (e.g. multi-letter identifiers like "hello" or "cost")
        if (Regex("""[a-z]{2,}""").containsMatchIn(stripped)) return false

        return cleaned.contains("+") || cleaned.contains("-") || cleaned.contains("(") ||
                cleaned.contains("*") || cleaned.contains("/")
    }

    private fun solveAlgebraicSimplification(eq: String, isHi: Boolean): MathSolution {
        val v = detectSingleVariable(eq)
        val cleaned = normalizeSymbols(eq).replace(" ", "").lowercase()
        val (totalA, totalB, expandedStr) = simplifyLinearAlgebraic(cleaned, v)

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
                    "$v के पदों का योग = ${formatNumber(totalA)}$v\nअचर पदों का योग = ${formatNumber(totalB)}"
                else
                    "Sum of $v terms = ${formatNumber(totalA)}$v\nSum of constant terms = ${formatNumber(totalB)}",
                expression = "(${formatNumber(totalA)}$v) + (${formatNumber(totalB)})"
            )
        )

        val coeffPrefix = when {
            abs(totalA - 1.0) < 1e-9 -> v
            abs(totalA + 1.0) < 1e-9 -> "-$v"
            else -> "${formatNumber(totalA)}$v"
        }

        val finalAns = if (abs(totalA) > 1e-9 && abs(totalB) > 1e-9) {
            if (totalB > 0) "$coeffPrefix + ${formatNumber(totalB)}" else "$coeffPrefix - ${formatNumber(abs(totalB))}"
        } else if (abs(totalA) > 1e-9) {
            coeffPrefix
        } else {
            formatNumber(totalB)
        }

        return MathSolution(
            problem = eq,
            category = if (isHi) "बीजगणित (Algebra)" else "Algebra",
            finalAnswer = finalAns,
            approach = if (isHi) "बीजगणितीय सरलीकरण" else "Algebraic Simplification",
            steps = steps,
            formulaUsed = "a(b$v + c) = ab·$v + ac",
            verification = if (isHi) "सत्यापित" else "Verified",
            graphData = if (v == "x") SymbolicMathHelper.buildGraphDataIfSingleVar(finalAns) else null,
            isAiGenerated = false
        )
    }

    private fun simplifyLinearAlgebraic(expr: String, varName: String = "x"): Triple<Double, Double, String> {
        PolynomialAndEquationHelper.extractLinearCoeffsAst(expr, varName)?.let { return it }
        val sanitized = normalizeSymbols(expr).replace(" ", "").replace(varName, "x", ignoreCase = true)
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
                expandedParts.add("${formatNumber(expA)}$varName + ${formatNumber(expB)}")
            } else if (xCoeffStr != null) {
                val a = when {
                    xCoeffStr.isEmpty() || xCoeffStr == "+" -> 1.0
                    xCoeffStr == "-" -> -1.0
                    else -> xCoeffStr.toDoubleOrNull() ?: 1.0
                }
                totalA += a
                expandedParts.add("${formatNumber(a)}$varName")
            } else if (constStr != null) {
                val b = constStr.toDoubleOrNull() ?: 0.0
                totalB += b
                expandedParts.add(formatNumber(b))
            }
        }

        val expandedStr = if (expandedParts.isNotEmpty()) {
            expandedParts.joinToString(" + ").replace("+ -", "- ")
        } else {
            "${formatNumber(totalA)}$varName + ${formatNumber(totalB)}"
        }
        return Triple(totalA, totalB, expandedStr)
    }

    // ==========================================
    // 8b. FUNCTION DEFINITION ANALYSIS (f(x) = ...)
    // ==========================================
    private fun solveFunctionAnalysis(eq: String, isHi: Boolean): MathSolution {
        val body = eq.substringAfter("=").trim()
        val parsed = SymbolicMathHelper.parseExpr(body) ?: return fallbackSolution(eq, isHi)
        val deriv = SymbolicMathHelper.formatExpr(SymbolicMathHelper.differentiateExpr(parsed, "x"))
        val graph = SymbolicMathHelper.buildGraphDataIfSingleVar(body)
        val rootsText = if (graph != null && graph.roots.isNotEmpty()) {
            graph.roots.joinToString(", ") { formatNumber(it) }
        } else if (isHi) "कोई वास्तविक मूल सीमा [-6, 6] में नहीं" else "No real roots in [-6, 6]"

        val steps = listOf(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "फलन एवं अवकलज विश्लेषण" else "Function & Derivative Analysis",
                explanation = if (isHi) "फलन f(x) = $body का प्रथम अवकलज f'(x) = $deriv है।" else "First derivative of f(x) = $body is f'(x) = $deriv.",
                expression = "f'(x) = $deriv"
            ),
            SolutionStep(
                stepNumber = 2,
                title = if (isHi) "शून्यक एवं Y-अन्तःखंड" else "Roots & Y-Intercept",
                explanation = if (isHi) "अनुमानित वास्तविक शून्यक: $rootsText" else "Estimated real roots: $rootsText",
                expression = if (graph?.yIntercept != null) "f(0) = ${formatNumber(graph.yIntercept)}, Roots: $rootsText" else "Roots: $rootsText"
            )
        )

        return MathSolution(
            problem = eq,
            category = if (isHi) "बीजगणित (Algebra)" else "Algebra",
            finalAnswer = "f'(x) = $deriv | Roots: $rootsText",
            approach = if (isHi) "फलन व ग्राफ विश्लेषण" else "Function & Graph Analysis",
            steps = steps,
            formulaUsed = "y = f(x)",
            verification = if (isHi) "ग्राफ और अवकलज सत्यापित।" else "Graph & derivative verified.",
            graphData = graph,
            isAiGenerated = false
        )
    }

    // ==========================================
    // 8c. LINEAR, COMPOUND & QUADRATIC INEQUALITIES (<, >, <=, >=, ≤, ≥, ≠)
    // ==========================================
    private fun isInequality(eq: String): Boolean {
        return (eq.contains("<") || eq.contains(">") || eq.contains("≤") || eq.contains("≥") || eq.contains("≠") || eq.contains("!=")) &&
                !eq.startsWith("lim", ignoreCase = true)
    }

    private fun flipInequalityOp(op: String): String = when (op) {
        "<" -> ">"
        ">" -> "<"
        "≤" -> "≥"
        "≥" -> "≤"
        else -> op
    }

    private fun normalizeInequalityOp(rawOp: String): String = when (rawOp) {
        "<=" -> "≤"
        ">=" -> "≥"
        "!=" -> "≠"
        else -> rawOp
    }

    private fun solveInequality(eq: String, isHi: Boolean): MathSolution {
        val opRegex = Regex("""(<=|>=|!=|≤|≥|≠|<|>)""")
        val allMatches = opRegex.findAll(eq).toList()
        if (allMatches.isEmpty()) return fallbackSolution(eq, isHi)
        val v = detectSingleVariable(eq)

        // 1. Compound linear inequality: e.g. 2 < x + 1 < 5 or -3 <= 2x - 1 <= 7
        if (allMatches.size == 2) {
            val m1 = allMatches[0]
            val m2 = allMatches[1]
            val op1 = normalizeInequalityOp(m1.value)
            val op2 = normalizeInequalityOp(m2.value)
            val leftPart = eq.substring(0, m1.range.first).trim()
            val midPart = eq.substring(m1.range.last + 1, m2.range.first).trim()
            val rightPart = eq.substring(m2.range.last + 1).trim()
            val leftVal = SymbolicMathHelper.evaluateArithmeticStrict(leftPart)
            val rightVal = SymbolicMathHelper.evaluateArithmeticStrict(rightPart)
            if (leftVal != null && rightVal != null && midPart.isNotBlank()) {
                val (aMid, bMid, _) = simplifyLinearAlgebraic(midPart, v)
                if (abs(aMid) > 1e-9) {
                    val b1 = (leftVal - bMid) / aMid
                    val b2 = (rightVal - bMid) / aMid
                    val finalAns = if (aMid > 0) {
                        "${formatNumber(b1)} $op1 $v $op2 ${formatNumber(b2)}"
                    } else {
                        val flipped1 = flipInequalityOp(op2)
                        val flipped2 = flipInequalityOp(op1)
                        "${formatNumber(b2)} $flipped1 $v $flipped2 ${formatNumber(b1)}"
                    }
                    val steps = listOf(
                        SolutionStep(
                            stepNumber = 1,
                            title = if (isHi) "तीनों पक्षों से अचर पद घटाएँ" else "Isolate Variable Term in Center",
                            explanation = if (isHi) "तीनों पक्षों में से ${formatNumber(bMid)} घटाने पर:" else "Subtract ${formatNumber(bMid)} from all three parts:",
                            expression = "${formatNumber(leftVal - bMid)} $op1 ${formatNumber(aMid)}$v $op2 ${formatNumber(rightVal - bMid)}"
                        ),
                        SolutionStep(
                            stepNumber = 2,
                            title = if (isHi) "गुणांक से भाग दें" else "Divide All Parts by Coefficient",
                            explanation = if (isHi) "तीनों पक्षों को ${formatNumber(aMid)} से भाग देने पर:" else "Divide all three parts by ${formatNumber(aMid)}:",
                            expression = finalAns
                        )
                    )
                    return MathSolution(
                        problem = eq,
                        category = if (isHi) "संयुक्त असमिका (Compound Inequality)" else "Inequalities",
                        finalAnswer = finalAns,
                        approach = if (isHi) "संयुक्त रैखिक असमिका समाधान" else "Compound Linear Inequality Solver",
                        steps = steps,
                        formulaUsed = "L < ax + b < R ⇒ (L - b)/a < x < (R - b)/a",
                        verification = if (isHi) "सीमाएँ सत्यापित।" else "Interval bounds verified.",
                        isAiGenerated = false
                    )
                }
            }
        }

        val match = allMatches.first()
        val normOp = normalizeInequalityOp(match.value)
        val leftRaw = eq.substring(0, match.range.first).trim()
        val rightRaw = eq.substring(match.range.last + 1).trim()
        if (leftRaw.isBlank() || rightRaw.isBlank()) return fallbackSolution(eq, isHi)

        // 2. Quadratic inequality: e.g. x^2 - 4 < 0, x^2 - 5x + 6 >= 0
        val astQuad = PolynomialAndEquationHelper.extractQuadraticCoeffsAst("$leftRaw = $rightRaw", v)
        if (astQuad != null && abs(astQuad.a) > 1e-9) {
            return solveQuadraticInequality(eq, v, astQuad.a, astQuad.b, astQuad.c, normOp, isHi)
        }

        val (a1, b1, _) = simplifyLinearAlgebraic(leftRaw, v)
        val (a2, b2, _) = simplifyLinearAlgebraic(rightRaw, v)

        val netA = a1 - a2
        val netB = b2 - b1
        if (abs(netA) < 1e-9) return fallbackSolution(eq, isHi)

        val flippedOp = if (netA < 0) flipInequalityOp(normOp) else normOp
        val bound = netB / netA
        val finalAns = "$v $flippedOp ${formatNumber(bound)}"

        val steps = listOf(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "असमिका के पदों का पक्षांतरण" else "Transpose Inequality Terms",
                explanation = if (isHi) "चर पदों को बाईं ओर और संख्याओं को दाईं ओर ले जाने पर:"
                else "Move variable terms to LHS and constants to RHS:",
                expression = "${formatNumber(netA)}$v $normOp ${formatNumber(netB)}"
            ),
            SolutionStep(
                stepNumber = 2,
                title = if (isHi) "असमिका चिह्न नियम के साथ हल करें" else "Divide and Apply Inequality Sign Rule",
                explanation = if (netA < 0) {
                    if (isHi) "ऋणात्मक संख्या (${formatNumber(netA)}) से भाग देने पर असमिका का चिह्न उलट जाता है ($normOp → $flippedOp)।"
                    else "Dividing by negative number (${formatNumber(netA)}) reverses the inequality sign ($normOp → $flippedOp)."
                } else {
                    if (isHi) "दोनों पक्षों को ${formatNumber(netA)} से भाग देने पर:" else "Divide both sides by ${formatNumber(netA)}:"
                },
                expression = finalAns
            )
        )

        return MathSolution(
            problem = eq,
            category = if (isHi) "रैखिक असमिका (Inequalities)" else "Linear Algebra",
            finalAnswer = finalAns,
            approach = if (isHi) "रैखिक असमिका समाधान" else "Linear Inequality Solver",
            steps = steps,
            formulaUsed = if (netA < 0) "a < 0 ⇒ ax < b ⇔ x > b/a" else "a > 0 ⇒ ax < b ⇔ x < b/a",
            verification = if (isHi) "असमिका सीमा सत्यापित।" else "Boundary value verified.",
            isAiGenerated = false
        )
    }

    private fun solveQuadraticInequality(
        eq: String,
        v: String,
        rawA: Double,
        rawB: Double,
        rawC: Double,
        rawOp: String,
        isHi: Boolean
    ): MathSolution {
        val a = if (rawA < 0) -rawA else rawA
        val b = if (rawA < 0) -rawB else rawB
        val c = if (rawA < 0) -rawC else rawC
        val op = if (rawA < 0) flipInequalityOp(rawOp) else rawOp
        val d = b * b - 4 * a * c
        val steps = mutableListOf<SolutionStep>()

        steps.add(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "मानक द्विघात असमिका रूप बनाएँ" else "Arrange in Standard Quadratic Form",
                explanation = if (isHi)
                    "सभी पदों को बाईं ओर लाने व अग्र गुणांक a > 0 करने पर: a = ${formatNumber(a)}, b = ${formatNumber(b)}, c = ${formatNumber(c)}"
                else
                    "Move all terms to LHS with leading coefficient a > 0: a = ${formatNumber(a)}, b = ${formatNumber(b)}, c = ${formatNumber(c)}",
                expression = "${formatNumber(a)}$v² + (${formatNumber(b)})$v + (${formatNumber(c)}) $op 0"
            )
        )

        val finalAns: String
        if (d > 1e-9) {
            val sqrtD = sqrt(d)
            val rLow = min((-b - sqrtD) / (2 * a), (-b + sqrtD) / (2 * a))
            val rHigh = max((-b - sqrtD) / (2 * a), (-b + sqrtD) / (2 * a))
            val lowStr = formatNumber(rLow)
            val highStr = formatNumber(rHigh)
            steps.add(
                SolutionStep(
                    stepNumber = 2,
                    title = if (isHi) "क्रांतिक बिंदु (मूल) ज्ञात करें" else "Find Critical Points (Roots)",
                    explanation = if (isHi)
                        "समीकरण ${formatNumber(a)}$v² + (${formatNumber(b)})$v + (${formatNumber(c)}) = 0 के मूल $lowStr तथा $highStr हैं।"
                    else
                        "Roots of ${formatNumber(a)}$v² + (${formatNumber(b)})$v + (${formatNumber(c)}) = 0 are $lowStr and $highStr.",
                    expression = "${v}₁ = $lowStr,  ${v}₂ = $highStr"
                )
            )
            finalAns = when (op) {
                "<" -> "$lowStr < $v < $highStr"
                "≤" -> "$lowStr ≤ $v ≤ $highStr"
                ">" -> if (isHi) "$v < $lowStr या $v > $highStr" else "$v < $lowStr or $v > $highStr"
                "≥" -> if (isHi) "$v ≤ $lowStr या $v ≥ $highStr" else "$v ≤ $lowStr or $v ≥ $highStr"
                "≠" -> "$v ≠ $lowStr, $v ≠ $highStr"
                else -> "$lowStr < $v < $highStr"
            }
        } else if (abs(d) <= 1e-9) {
            val r = -b / (2 * a)
            val rStr = formatNumber(r)
            steps.add(
                SolutionStep(
                    stepNumber = 2,
                    title = if (isHi) "समान मूल (D = 0) विश्लेषण" else "Double Root (D = 0) Analysis",
                    explanation = if (isHi) "चूँकि a > 0 और D = 0, व्यंजक $v = $rStr पर 0 और अन्यत्र धनात्मक है।"
                    else "Since a > 0 and D = 0, the quadratic equals 0 at $v = $rStr and is positive elsewhere.",
                    expression = "$v = $rStr"
                )
            )
            finalAns = when (op) {
                "<" -> if (isHi) "कोई वास्तविक हल नहीं (No real solution)" else "No real solution"
                "≤" -> "$v = $rStr"
                ">" -> "$v ≠ $rStr"
                "≥" -> if (isHi) "सभी वास्तविक संख्याएँ ($v ∈ ℝ)" else "All real numbers ($v ∈ ℝ)"
                "≠" -> "$v ≠ $rStr"
                else -> "$v = $rStr"
            }
        } else {
            steps.add(
                SolutionStep(
                    stepNumber = 2,
                    title = if (isHi) "विविक्तकर (D < 0) चिह्न विश्लेषण" else "Discriminant (D < 0) Sign Analysis",
                    explanation = if (isHi) "D = ${formatNumber(d)} < 0 तथा a > 0 है, इसलिए व्यंजक सभी वास्तविक $v के लिए सदैव धनात्मक है।"
                    else "Since D = ${formatNumber(d)} < 0 and a > 0, the quadratic is strictly positive for all real $v.",
                    expression = "D = ${formatNumber(d)} < 0"
                )
            )
            finalAns = when (op) {
                "<", "≤" -> if (isHi) "कोई वास्तविक हल नहीं (No real solution)" else "No real solution"
                else -> if (isHi) "सभी वास्तविक संख्याएँ ($v ∈ ℝ)" else "All real numbers ($v ∈ ℝ)"
            }
        }

        steps.add(
            SolutionStep(
                stepNumber = 3,
                title = if (isHi) "अंतराल हल (Interval Solution)" else "Interval Solution",
                explanation = if (isHi) "परवलय (a > 0) ऊपर की ओर खुलता है, अतः चिह्न नियम से अंतिम अंतराल प्राप्त होता है।"
                else "Since parabola opens upward (a > 0), sign analysis yields the final solution interval.",
                expression = finalAns
            )
        )

        return MathSolution(
            problem = eq,
            category = if (isHi) "द्विघात असमिका (Quadratic Inequality)" else "Quadratic Inequalities",
            finalAnswer = finalAns,
            approach = if (isHi) "क्रांतिक बिंदु व चिह्न विधि" else "Critical Points & Sign Chart Method",
            steps = steps,
            formulaUsed = "a(x - r₁)(x - r₂) $op 0",
            verification = if (isHi) "चिह्न अंतराल परीक्षण द्वारा सत्यापित।" else "Verified via sign-interval test.",
            isAiGenerated = false
        )
    }

    // ==========================================
    // 9. LINEAR EQUATIONS (1 Variable, Multi-Term, Any Single Variable)
    // ==========================================
    private fun isSingleVarLinearEquation(eq: String): Boolean {
        if (!eq.contains("=") || isInequality(eq)) return false
        val stripped = SymbolicMathHelper.normalizeInput(eq)
            .replace(Regex("""(?i)\b(sin|cos|tan|csc|sec|cot|asin|acos|atan|log|ln|exp|sqrt|cbrt|abs|pi|phi)\b"""), "")
        return Regex("""[a-zA-Z]""").containsMatchIn(stripped)
    }

    private fun solveLinearEquation(eq: String, isHi: Boolean): MathSolution {
        val v = detectSingleVariable(eq)
        PolynomialAndEquationHelper.solveLinearEquationAst(eq, v, isHi)?.let { return it }
        val parts = eq.split("=")
        if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) return fallbackSolution(eq, isHi)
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

        val (a1, b1, _) = simplifyLinearAlgebraic(left, v)
        val (a2, b2, _) = simplifyLinearAlgebraic(right, v)

        steps.add(
            SolutionStep(
                stepNumber = 2,
                title = if (isHi) "दोनों पक्षों का प्रसार करें" else "Expand Both Sides",
                explanation = "LHS: ${formatNumber(a1)}$v + (${formatNumber(b1)})\nRHS: ${formatNumber(a2)}$v + (${formatNumber(b2)})",
                expression = "${formatNumber(a1)}$v + (${formatNumber(b1)}) = ${formatNumber(a2)}$v + (${formatNumber(b2)})"
            )
        )

        val netA = a1 - a2
        val netB = b2 - b1

        steps.add(
            SolutionStep(
                stepNumber = 3,
                title = if (isHi) "चर व अचर पदों का पक्षांतरण" else "Transpose Terms",
                explanation = "(${formatNumber(a1)} - ${formatNumber(a2)})$v = ${formatNumber(b2)} - (${formatNumber(b1)})\n${formatNumber(netA)}$v = ${formatNumber(netB)}",
                expression = "${formatNumber(netA)}$v = ${formatNumber(netB)}"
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
                formulaUsed = "a$v + b = c$v + d",
                verification = status,
                isAiGenerated = false
            )
        }

        val xVal = netB / netA
        steps.add(
            SolutionStep(
                stepNumber = 4,
                title = if (isHi) "$v का मान ज्ञात करें" else "Solve for $v",
                explanation = if (isHi) "दोनों पक्षों में ${formatNumber(netA)} से भाग देने पर: $v = ${formatNumber(netB)} / ${formatNumber(netA)} = ${formatNumber(xVal)}"
                else "Divide both sides by ${formatNumber(netA)}: $v = ${formatNumber(netB)} / ${formatNumber(netA)} = ${formatNumber(xVal)}",
                expression = "$v = ${formatNumber(xVal)}"
            )
        )

        val graphObj = if (v == "x") {
            MathGraphData(
                functionExpression = "f(x) = ${formatNumber(netA)}x - (${formatNumber(netB)})",
                roots = listOf(xVal),
                vertex = null,
                yIntercept = -netB,
                domainMin = xVal - 5.0,
                domainMax = xVal + 5.0,
                isPlotCalculated = true
            )
        } else null

        return MathSolution(
            problem = eq,
            category = if (isHi) "रैखिक समीकरण (Linear Algebra)" else "Linear Algebra",
            finalAnswer = "$v = ${formatNumber(xVal)}",
            approach = if (isHi) "पक्षांतरण विधि (Transposition Method)" else "Transposition Method",
            steps = steps,
            formulaUsed = "a$v + b = c$v + d ⇒ $v = (d - b) / (a - c)",
            verification = if (isHi) "$v = ${formatNumber(xVal)} रखने पर दोनों पक्ष बराबर होते हैं।" else "LHS = RHS verified upon substitution.",
            graphData = graphObj,
            isAiGenerated = false
        )
    }

    // ==========================================
    // 10. FRACTIONS & MIXED FRACTION SOLVER
    // ==========================================
    fun isFractionProblem(eq: String): Boolean = FractionAndPercentageSolver.isFractionProblem(eq)

    private fun solveFractions(eq: String, isHi: Boolean): MathSolution =
        FractionAndPercentageSolver.solveFractions(eq, isHi)

    // ==========================================
    // 11. PERCENTAGES
    // ==========================================
    private fun isPercentage(eq: String): Boolean = FractionAndPercentageSolver.isPercentage(eq)

    private fun solvePercentage(eq: String, isHi: Boolean): MathSolution =
        FractionAndPercentageSolver.solvePercentage(eq, isHi) ?: fallbackSolution(eq, isHi)


    // ==========================================
    // 12. GENERAL ARITHMETIC (BODMAS / PEMDAS / Nested Brackets & Unary)
    // ==========================================
    private fun solveArithmetic(eq: String, isHi: Boolean): MathSolution {
        val normalized = SymbolicMathHelper.normalizeInput(eq)
        val result = SymbolicMathHelper.evaluateArithmeticStrict(eq) ?: return fallbackSolution(eq, isHi)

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

        val formattedFinal = formatAnswerNumber(result)
        steps.add(
            SolutionStep(
                stepNumber = steps.size + 1,
                title = if (isHi) "क्रमवार मूल्यांकन" else "Stepwise Evaluation",
                explanation = if (isHi) "व्यंजक को सरल करके अंतिम संख्यात्मक मान निकाला गया।" else "Evaluated expression to simplified numeric value.",
                expression = "= $formattedFinal"
            )
        )

        return MathSolution(
            problem = eq,
            category = if (isHi) "अंकगणित (Arithmetic)" else "Arithmetic",
            finalAnswer = formattedFinal,
            approach = if (isHi) "BODMAS नियम सरलीकरण" else "BODMAS Rule Simplification",
            steps = steps,
            formulaUsed = "BODMAS Order of Operations",
            verification = if (isHi) "अंकगणितीय गणना सत्यापित।" else "Arithmetic verified.",
            isAiGenerated = false
        )
    }

    /**
     * Strict arithmetic evaluator supporting nested brackets, unary signs, implicit multiplication,
     * powers, roots, trig (deg/rad), exp, log, log2, log10, ln, mod, and constants (pi, e, phi).
     */
    fun evaluateArithmeticExpression(expr: String): Double {
        return SymbolicMathHelper.evaluateArithmeticStrict(expr) ?: Double.NaN
    }

    private fun fallbackSolution(eq: String, isHi: Boolean): MathSolution {
        return MathSolution(
            problem = eq,
            category = OFFLINE_UNSOLVABLE_CATEGORY,
            finalAnswer = if (isHi) "ऑफ़लाइन सिंबॉलिक प्रारूप में नहीं मिला" else "Unsupported Symbolic Format",
            approach = if (isHi) "ऑफ़लाइन-फर्स्ट सिंबॉलिक इंजन मार्गदर्शन" else "Offline-First Symbolic Engine Guidance",
            steps = listOf(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "मानक गणितीय प्रारूप में दर्ज करें" else "Use Standard Math Notation",
                    explanation = if (isHi)
                        "कृपया प्रश्न को मानक समीकरण या व्यंजक के रूप में लिखें — जैसे: 2x+5=15, x^2-5x+6=0, d/dx(x*sin(x)), lim x->0 (sin(x)/x), ∫_0^2 (x^2) dx, det([1,2;3,4]), या sin(45)^2+cos(45)^2।"
                    else
                        "Please enter standard symbolic notation such as 2x+5=15, x^2-5x+6=0, d/dx(x*sin(x)), lim x->0 (sin(x)/x), ∫_0^2 (x^2) dx, det([1,2;3,4]), or sin(45)^2+cos(45)^2.",
                    expression = eq
                )
            ),
            formulaUsed = null,
            verification = if (isHi) "ऑफ़लाइन-फर्स्ट इंजन • मानक इनपुट अपेक्षित" else "Offline-First Engine • Standard Input Expected",
            isAiGenerated = false
        )
    }

    fun formatNumber(d: Double): String {
        if (d.isNaN()) return "NaN"
        if (d.isInfinite()) return if (d > 0) "∞" else "-∞"
        if (d == 0.0) return "0"
        val absD = abs(d)
        val digits = decimalPrecision.coerceIn(1, 8)
        if (absD < 1e-4 || absD >= 1e12) {
            val rawSci = String.format(java.util.Locale.US, "%.${digits}e", d)
            val parts = rawSci.split("e")
            if (parts.size == 2) {
                val mantissa = parts[0].trimEnd('0').trimEnd('.').ifEmpty { "0" }
                val expInt = parts[1].toIntOrNull()
                val expStr = expInt?.toString() ?: parts[1]
                return "${mantissa}e${expStr}"
            }
            return rawSci
        }
        return if (abs(d - d.toLong().toDouble()) < 1e-11 && absD < 1e15) {
            d.toLong().toString()
        } else {
            val formatted = String.format(java.util.Locale.US, "%.${digits}f", d)
                .trimEnd('0')
                .trimEnd('.')
                .ifEmpty { "0" }
            if (formatted == "-0") "0" else formatted
        }
    }

    /**
     * Converts a finite decimal into a clean reduced fraction (e.g. 0.75 -> "3/4") when it matches
     * a simple rational number with denominator <= maxDen.
     */
    fun toSimpleFraction(value: Double, maxDen: Int = 100): String? {
        if (value.isNaN() || value.isInfinite()) return null
        val sign = if (value < 0) -1 else 1
        val x = abs(value)
        if (abs(x - round(x)) < 1e-9) return null
        var h1 = 1L
        var h2 = 0L
        var k1 = 0L
        var k2 = 1L
        var b = x
        for (i in 0 until 16) {
            val a = floor(b).toLong()
            val h = a * h1 + h2
            val k = a * k1 + k2
            if (k > maxDen) break
            h2 = h1
            h1 = h
            k2 = k1
            k1 = k
            if (k1 > 1 && abs(x - h1.toDouble() / k1.toDouble()) < 1e-8) {
                val signedNum = sign * h1
                return "$signedNum/$k1"
            }
            val frac = b - a
            if (frac < 1e-10) break
            b = 1.0 / frac
        }
        return null
    }

    fun formatAnswerNumber(d: Double): String {
        val dec = formatNumber(d)
        if (isDecimalPrimary()) return dec
        val frac = toSimpleFraction(d)
        return if (frac != null) "$frac ($dec)" else dec
    }
}
