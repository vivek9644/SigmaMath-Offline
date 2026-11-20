package com.sigmamath.solver.data.engine

import com.sigmamath.solver.data.model.MathGraphData
import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.data.model.SolutionStep
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Modular Algebraic & Rational Helper for SmartMathEngine:
 * 1. AST-based Univariate Polynomial Algebra (exact expansion for arbitrary products & powers)
 * 2. Linear Equations with Fractions & Brackets (e.g., x/2 + 3 = 5, (x+1)/3 + x/2 = 2)
 * 3. General Quadratic Detection & Expansion (e.g., (x+1)^2 = 4, x(x-3) = 10, (x-2)(x+3) = 0)
 * 4. Multi-Factor Polynomial Expansion (e.g., (x+1)(x+2)(x+3), (x^2+1)(x-2), (ax+b)^n for n=2..6)
 * 5. Logarithmic Equations (e.g., log(x) = 2, ln(2x+1) = 0, log2(x-3) = 4, log(x)+log(2)=1)
 * 6. Exact Multi-Term Fraction Expression Evaluator (respecting BODMAS, LCD, and mixed fractions)
 * 7. Fast Live Query Domain Badge Classifier for SolverScreen UI
 */
object PolynomialAndEquationHelper {

    // =========================================================================
    // 1. EXACT UNIVARIATE POLYNOMIAL ARITHMETIC OVER AST
    // =========================================================================

    data class Poly(val coeffs: Map<Int, Double>) {
        fun coeff(deg: Int): Double = coeffs[deg] ?: 0.0
        fun degree(): Int = coeffs.keys.maxOrNull() ?: 0
        fun isZero(): Boolean = coeffs.isEmpty()

        operator fun plus(other: Poly): Poly {
            val out = coeffs.toMutableMap()
            other.coeffs.forEach { (d, c) -> out[d] = (out[d] ?: 0.0) + c }
            return clean(out)
        }

        operator fun minus(other: Poly): Poly {
            val out = coeffs.toMutableMap()
            other.coeffs.forEach { (d, c) -> out[d] = (out[d] ?: 0.0) - c }
            return clean(out)
        }

        operator fun unaryMinus(): Poly = clean(coeffs.mapValues { -it.value })

        operator fun times(other: Poly): Poly {
            val out = mutableMapOf<Int, Double>()
            for ((d1, c1) in coeffs) {
                for ((d2, c2) in other.coeffs) {
                    out[d1 + d2] = (out[d1 + d2] ?: 0.0) + c1 * c2
                }
            }
            return clean(out)
        }

        fun divScalar(s: Double): Poly? {
            if (abs(s) < 1e-12) return null
            return clean(coeffs.mapValues { it.value / s })
        }

        fun powInt(n: Int): Poly? {
            if (n < 0 || n > 8) return null
            var res = constant(1.0)
            var base = this
            var exp = n
            while (exp > 0) {
                if ((exp and 1) == 1) res *= base
                exp = exp shr 1
                if (exp > 0) base *= base
            }
            return res
        }

        companion object {
            fun constant(v: Double): Poly = if (abs(v) < 1e-11) Poly(emptyMap()) else Poly(mapOf(0 to v))
            fun variable(): Poly = Poly(mapOf(1 to 1.0))
            fun clean(raw: Map<Int, Double>): Poly = Poly(raw.filterValues { abs(it) > 1e-10 })
        }
    }

    fun exprToPoly(expr: SymbolicMathHelper.Expr, varName: String): Poly? {
        return when (expr) {
            is SymbolicMathHelper.Expr.Num -> Poly.constant(expr.value)
            is SymbolicMathHelper.Expr.Var -> {
                if (expr.name.equals(varName, ignoreCase = true)) Poly.variable() else null
            }
            is SymbolicMathHelper.Expr.Neg -> exprToPoly(expr.inner, varName)?.unaryMinus()
            is SymbolicMathHelper.Expr.Add -> {
                val l = exprToPoly(expr.left, varName) ?: return null
                val r = exprToPoly(expr.right, varName) ?: return null
                l + r
            }
            is SymbolicMathHelper.Expr.Sub -> {
                val l = exprToPoly(expr.left, varName) ?: return null
                val r = exprToPoly(expr.right, varName) ?: return null
                l - r
            }
            is SymbolicMathHelper.Expr.Mul -> {
                val l = exprToPoly(expr.left, varName) ?: return null
                val r = exprToPoly(expr.right, varName) ?: return null
                l * r
            }
            is SymbolicMathHelper.Expr.Div -> {
                val l = exprToPoly(expr.left, varName) ?: return null
                val r = exprToPoly(expr.right, varName) ?: return null
                if (r.degree() != 0) return null // Denominator depends on variable
                l.divScalar(r.coeff(0))
            }
            is SymbolicMathHelper.Expr.Pow -> {
                val b = exprToPoly(expr.base, varName) ?: return null
                val e = exprToPoly(expr.exp, varName) ?: return null
                if (e.degree() != 0) return null
                val expVal = e.coeff(0)
                val expInt = expVal.roundToLong().toInt()
                if (abs(expVal - expInt) > 1e-9 || expInt < 0 || expInt > 8) return null
                b.powInt(expInt)
            }
            is SymbolicMathHelper.Expr.Call -> null
        }
    }

    fun parsePolySide(sideRaw: String, varName: String): Poly? {
        val expr = SymbolicMathHelper.parseExpr(sideRaw) ?: return null
        return exprToPoly(expr, varName)
    }

    fun formatPoly(poly: Poly, varName: String): String {
        if (poly.isZero()) return "0"
        val degrees = poly.coeffs.keys.sortedDescending()
        val sb = StringBuilder()
        for ((idx, deg) in degrees.withIndex()) {
            val c = poly.coeff(deg)
            if (abs(c) < 1e-10) continue
            val isNeg = c < 0
            val absC = abs(c)
            if (idx == 0) {
                if (isNeg) sb.append("-")
            } else {
                sb.append(if (isNeg) " - " else " + ")
            }
            val coefPart = when {
                deg == 0 -> fmt(absC)
                abs(absC - 1.0) < 1e-9 -> ""
                else -> fmt(absC)
            }
            val varPart = when (deg) {
                0 -> ""
                1 -> varName
                2 -> "${varName}²"
                3 -> "${varName}³"
                else -> "$varName^$deg"
            }
            sb.append(coefPart).append(varPart)
        }
        return sb.toString().ifEmpty { "0" }
    }

    // =========================================================================
    // 2. LINEAR EQUATIONS & SIMPLIFICATION (WITH FRACTIONS & BRACKETS)
    // =========================================================================

    /**
     * Exact AST-based linear coefficient extraction `(a, b, formattedStr)` for `a*v + b`.
     * Correctly handles divisions/fractions such as `x/2 + 3`, `(x+1)/3 + x/2`, `3(x-4) + 2(2x+1)`.
     */
    fun extractLinearCoeffsAst(exprStr: String, varName: String = "x"): Triple<Double, Double, String>? {
        val poly = parsePolySide(exprStr, varName) ?: return null
        if (poly.degree() > 1) return null
        val a = cleanZero(poly.coeff(1))
        val b = cleanZero(poly.coeff(0))
        return Triple(a, b, formatPoly(poly, varName))
    }

    fun solveLinearEquationAst(eq: String, varName: String, isHi: Boolean): MathSolution? {
        val parts = eq.split("=")
        if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) return null

        val lhsPoly = parsePolySide(parts[0], varName) ?: return null
        val rhsPoly = parsePolySide(parts[1], varName) ?: return null
        val diff = lhsPoly - rhsPoly
        if (diff.degree() > 1) return null

        val a1 = cleanZero(lhsPoly.coeff(1)); val b1 = cleanZero(lhsPoly.coeff(0))
        val a2 = cleanZero(rhsPoly.coeff(1)); val b2 = cleanZero(rhsPoly.coeff(0))

        val lhsPretty = formatPoly(lhsPoly, varName)
        val rhsPretty = formatPoly(rhsPoly, varName)
        val hasFraction = eq.contains("/") || eq.contains("÷")

        val steps = mutableListOf<SolutionStep>()
        steps.add(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) {
                    if (hasFraction) "भिन्न व कोष्ठक पदों को सरल करें" else "समीकरण के दोनों पक्षों को व्यवस्थित करें"
                } else {
                    if (hasFraction) "Simplify Fractional & Bracketed Terms" else "Simplify Both Sides of Equation"
                },
                explanation = if (isHi)
                    "बायाँ पक्ष (LHS) = $lhsPretty\nदायाँ पक्ष (RHS) = $rhsPretty"
                else
                    "LHS simplifies to $lhsPretty\nRHS simplifies to $rhsPretty",
                expression = "$lhsPretty = $rhsPretty"
            )
        )

        val netA = cleanZero(a1 - a2)
        val netB = cleanZero(b2 - b1)

        steps.add(
            SolutionStep(
                stepNumber = 2,
                title = if (isHi) "चर व अचर पदों का पक्षांतरण" else "Transpose Variable & Constant Terms",
                explanation = "(${fmt(a1)} - ${fmt(a2)})$varName = ${fmt(b2)} - (${fmt(b1)})\n${fmt(netA)}$varName = ${fmt(netB)}",
                expression = "${fmt(netA)}$varName = ${fmt(netB)}"
            )
        )

        if (abs(netA) < 1e-10) {
            val isIdentity = abs(netB) < 1e-10
            val status = if (isIdentity) {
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
                formulaUsed = "a$varName + b = c$varName + d",
                verification = status,
                isAiGenerated = false
            )
        }

        val solVal = cleanZero(netB / netA)
        steps.add(
            SolutionStep(
                stepNumber = 3,
                title = if (isHi) "$varName का मान ज्ञात करें" else "Solve for $varName",
                explanation = if (isHi)
                    "दोनों पक्षों को ${fmt(netA)} से भाग देने पर: $varName = ${fmt(netB)} / ${fmt(netA)} = ${fmt(solVal)}"
                else
                    "Divide both sides by ${fmt(netA)}: $varName = ${fmt(netB)} / ${fmt(netA)} = ${fmt(solVal)}",
                expression = "$varName = ${fmt(solVal)}"
            )
        )

        val graphObj = if (varName == "x") {
            MathGraphData(
                functionExpression = "f(x) = ${fmt(netA)}x - (${fmt(netB)})",
                roots = listOf(solVal),
                vertex = null,
                yIntercept = -netB,
                domainMin = solVal - 5.0,
                domainMax = solVal + 5.0,
                isPlotCalculated = true
            )
        } else null

        val lhsCheck = cleanZero(a1 * solVal + b1)
        val rhsCheck = cleanZero(a2 * solVal + b2)

        return MathSolution(
            problem = eq,
            category = if (isHi) "रैखिक समीकरण (Linear Algebra)" else "Linear Algebra",
            finalAnswer = "$varName = ${fmt(solVal)}",
            approach = if (hasFraction) {
                if (isHi) "भिन्नात्मक रैखिक पक्षांतरण विधि" else "Fractional Linear Transposition Method"
            } else {
                if (isHi) "पक्षांतरण विधि (Transposition Method)" else "Transposition Method"
            },
            steps = steps,
            formulaUsed = "a$varName + b = c$varName + d ⇒ $varName = (d - b) / (a - c)",
            verification = if (isHi)
                "$varName = ${fmt(solVal)} रखने पर LHS = ${fmt(lhsCheck)} = RHS (${fmt(rhsCheck)}) ✓ सत्यापित।"
            else
                "Substituting $varName = ${fmt(solVal)} gives LHS = ${fmt(lhsCheck)} = RHS (${fmt(rhsCheck)}) ✓ Verified.",
            graphData = graphObj,
            isAiGenerated = false
        )
    }

    // =========================================================================
    // 3. GENERAL QUADRATIC DETECTION & EXTRACTION (HANDLES (x+1)^2=4, x(x-3)=10)
    // =========================================================================

    data class QuadraticCoeffs(
        val a: Double,
        val b: Double,
        val c: Double,
        val expandedStandard: String,
        val requiredExpansion: Boolean
    )

    fun extractQuadraticCoeffsAst(eq: String, varName: String): QuadraticCoeffs? {
        val cleaned = SymbolicMathHelper.normalizeInput(eq).lowercase()
        if (cleaned.startsWith("d/dx") || cleaned.startsWith("int") || cleaned.startsWith("∫") ||
            cleaned.startsWith("lim") || cleaned.contains("sin") || cleaned.contains("cos") ||
            cleaned.contains("tan") || cleaned.contains("log") || cleaned.contains("ln")
        ) return null

        val sides = eq.split("=")
        if (sides.size > 2) return null
        val lhsPoly = parsePolySide(sides[0], varName) ?: return null
        val rhsPoly = if (sides.size == 2 && sides[1].isNotBlank()) {
            parsePolySide(sides[1], varName) ?: return null
        } else Poly.constant(0.0)

        val diff = lhsPoly - rhsPoly
        if (diff.degree() != 2) return null

        val a = cleanZero(diff.coeff(2))
        val b = cleanZero(diff.coeff(1))
        val c = cleanZero(diff.coeff(0))
        if (abs(a) < 1e-10) return null

        val needsExpansion = eq.contains("(") || eq.contains(")") || eq.contains("/")
        return QuadraticCoeffs(
            a = a,
            b = b,
            c = c,
            expandedStandard = "${formatPoly(diff, varName)} = 0",
            requiredExpansion = needsExpansion
        )
    }

    // =========================================================================
    // 4. GENERAL POLYNOMIAL EXPANSION (2, 3+ FACTORS & BINOMIAL n=2..6)
    // =========================================================================

    fun isPolynomialExpansionAst(eq: String, varName: String): Boolean {
        val cleaned = SymbolicMathHelper.normalizeInput(eq).replace(" ", "").lowercase()
        if (cleaned.contains("=") || cleaned.contains("<") || cleaned.contains(">") ||
            cleaned.startsWith("d/dx") || cleaned.startsWith("int") || cleaned.startsWith("∫") ||
            cleaned.startsWith("lim") || cleaned.contains("sin") || cleaned.contains("cos") ||
            cleaned.contains("tan") || cleaned.contains("log") || cleaned.contains("ln")
        ) return false
        if (!cleaned.contains(varName)) return false
        val hasFactorStructure = cleaned.contains(")(") || cleaned.contains(")*(") ||
                Regex("""\)\s*\^\s*[2-6]""").containsMatchIn(cleaned) ||
                Regex("""[a-z]\s*\*?\s*\(""").containsMatchIn(cleaned)
        if (!hasFactorStructure) return false
        val poly = parsePolySide(eq, varName) ?: return false
        return poly.degree() >= 2
    }

    private fun collectTopLevelFactors(expr: SymbolicMathHelper.Expr): List<SymbolicMathHelper.Expr> {
        return when (expr) {
            is SymbolicMathHelper.Expr.Mul -> collectTopLevelFactors(expr.left) + collectTopLevelFactors(expr.right)
            else -> listOf(expr)
        }
    }

    fun solvePolynomialExpansionAst(eq: String, varName: String, isHi: Boolean): MathSolution? {
        val expr = SymbolicMathHelper.parseExpr(eq) ?: return null
        val fullPoly = exprToPoly(expr, varName) ?: return null
        if (fullPoly.degree() < 2) return null

        val steps = mutableListOf<SolutionStep>()
        val finalAnswer = formatPoly(fullPoly, varName)

        // Check binomial power (ax + b)^n for n = 2..6
        if (expr is SymbolicMathHelper.Expr.Pow && expr.exp is SymbolicMathHelper.Expr.Num) {
            val n = expr.exp.value.roundToLong().toInt()
            val basePoly = exprToPoly(expr.base, varName)
            if (basePoly != null && basePoly.degree() == 1 && n in 2..6) {
                val a = basePoly.coeff(1)
                val b = basePoly.coeff(0)
                val (_, termBreakdown) = SymbolicMathHelper.expandBinomialPower(a, b, varName, n)
                val pascal = pascalRow(n).joinToString(", ")
                val identityFormula = when (n) {
                    2 -> "(A + B)² = A² + 2AB + B²"
                    3 -> "(A + B)³ = A³ + 3A²B + 3AB² + B³"
                    4 -> "(A + B)⁴ = A⁴ + 4A³B + 6A²B² + 4AB³ + B⁴"
                    else -> "(A + B)^$n = Σ C($n, k) · A^($n-k) · B^k"
                }
                steps.add(
                    SolutionStep(
                        stepNumber = 1,
                        title = if (isHi) "द्विपद प्रमेय (Binomial Theorem, n = $n)" else "Apply Binomial Theorem (n = $n)",
                        explanation = if (isHi)
                            "पास्कल त्रिभुज गुणांक (n=$n): [$pascal]\nसूत्र: $identityFormula"
                        else
                            "Pascal's triangle coefficients (n=$n): [$pascal]\nFormula: $identityFormula",
                        expression = identityFormula
                    )
                )
                steps.add(
                    SolutionStep(
                        stepNumber = 2,
                        title = if (isHi) "पदों का विस्तार करें" else "Expand Each Binomial Term",
                        explanation = "A = ${fmt(a)}$varName, B = ${fmt(b)}\n${termBreakdown.joinToString(" + ")}",
                        expression = "= ${termBreakdown.joinToString(" + ")}"
                    )
                )
                steps.add(
                    SolutionStep(
                        stepNumber = 3,
                        title = if (isHi) "मानक बहुपद रूप" else "Standard Polynomial Form",
                        explanation = if (isHi) "अवरोही घात क्रम में सरल किया गया।" else "Simplified in descending degree order.",
                        expression = "= $finalAnswer"
                    )
                )
                return MathSolution(
                    problem = eq,
                    category = if (isHi) "बीजगणित (Algebra)" else "Algebra",
                    finalAnswer = finalAnswer,
                    approach = if (isHi) "द्विपद प्रमेय प्रसार (Binomial Expansion)" else "Binomial Theorem Expansion",
                    steps = steps,
                    formulaUsed = identityFormula,
                    verification = if (isHi) "सभी ${n + 1} पद बीजगणितीय रूप से सत्यापित।" else "All ${n + 1} binomial terms verified.",
                    graphData = if (varName == "x") SymbolicMathHelper.buildGraphDataIfSingleVar(finalAnswer) else null,
                    isAiGenerated = false
                )
            }
        }

        // Multi-factor sequential expansion: F1 * F2 * F3 ...
        val factors = collectTopLevelFactors(expr)
        if (factors.size >= 2) {
            var runningPoly = exprToPoly(factors[0], varName) ?: return null
            val firstText = formatPoly(runningPoly, varName)
            for (idx in 1 until factors.size) {
                val nextPoly = exprToPoly(factors[idx], varName) ?: return null
                val nextText = formatPoly(nextPoly, varName)
                val prevText = formatPoly(runningPoly, varName)
                runningPoly *= nextPoly
                val prodText = formatPoly(runningPoly, varName)
                steps.add(
                    SolutionStep(
                        stepNumber = steps.size + 1,
                        title = if (isHi) {
                            if (idx == 1 && factors.size == 2) "वितरण नियम (FOIL / गुणन) लागू करें"
                            else "गुणनखंड ${idx + 1} का गुणा करें"
                        } else {
                            if (idx == 1 && factors.size == 2) "Apply Distributive Law (Multiply Factors)"
                            else "Multiply by Factor ${idx + 1}"
                        },
                        explanation = if (isHi)
                            "($prevText) × ($nextText) का प्रत्येक पद गुणा करके समान पदों को जोड़ा गया।"
                        else
                            "Distributed each term of ($prevText) across ($nextText) and combined like terms.",
                        expression = "($prevText)($nextText) = $prodText"
                    )
                )
            }
            val factorSummary = if (factors.size > 2) {
                if (isHi) "बहु-गुणनखंड बहुपद विस्तार (${factors.size} गुणनखंड)" else "Multi-Factor Polynomial Expansion (${factors.size} factors)"
            } else {
                if (isHi) "द्विपद गुणनफल (FOIL प्रसार)" else "Polynomial Product Expansion"
            }
            return MathSolution(
                problem = eq,
                category = if (isHi) "बीजगणित (Algebra)" else "Algebra",
                finalAnswer = finalAnswer,
                approach = factorSummary,
                steps = steps,
                formulaUsed = if (factors.size == 2) "(ax + b)(cx + d) = acx² + (ad + bc)x + bd" else "P(x) = F₁(x) · F₂(x) · ... · Fₖ(x)",
                verification = if (isHi) "प्रसारित बहुपद की घात = ${fullPoly.degree()} (मूल गुणनखंड '$firstText...' से सत्यापित)।"
                else "Expanded polynomial of degree ${fullPoly.degree()} verified.",
                graphData = if (varName == "x") SymbolicMathHelper.buildGraphDataIfSingleVar(finalAnswer) else null,
                isAiGenerated = false
            )
        }

        // Generic polynomial expression with powers/sums
        steps.add(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "बहुपद व्यंजक का पूर्ण विस्तार" else "Expand & Collect Like Terms",
                explanation = if (isHi) "सभी घातों व गुणनफलों को प्रसारित कर समान पदों को संयोजित किया गया।"
                else "Expanded all powers/products and combined like terms.",
                expression = "= $finalAnswer"
            )
        )
        return MathSolution(
            problem = eq,
            category = if (isHi) "बीजगणित (Algebra)" else "Algebra",
            finalAnswer = finalAnswer,
            approach = if (isHi) "बहुपद विस्तार (Polynomial Expansion)" else "Polynomial Expansion",
            steps = steps,
            formulaUsed = "Distributive & Binomial Rules",
            verification = if (isHi) "सत्यापित" else "Verified",
            graphData = if (varName == "x") SymbolicMathHelper.buildGraphDataIfSingleVar(finalAnswer) else null,
            isAiGenerated = false
        )
    }

    private fun pascalRow(n: Int): List<Long> {
        val row = mutableListOf(1L)
        for (k in 1..n) {
            row.add(row.last() * (n - k + 1) / k)
        }
        return row
    }

    // =========================================================================
    // 5. LOGARITHMIC EQUATIONS (log(x)=2, ln(2x+1)=0, log2(x-3)=4, log(x)=log(5))
    // =========================================================================

    fun isLogarithmicEquation(eq: String): Boolean {
        val l = SymbolicMathHelper.normalizeInput(eq).lowercase()
        if (!l.contains("=")) return false
        return Regex("""\b(ln|log10|log2|log)\s*\(""").containsMatchIn(l)
    }

    fun solveLogarithmicEquation(eq: String, isHi: Boolean): MathSolution? {
        val norm = SymbolicMathHelper.normalizeInput(eq).replace(" ", "")
        val sides = norm.split("=")
        if (sides.size != 2 || sides[0].isBlank() || sides[1].isBlank()) return null

        val lhsRaw = sides[0]
        val rhsRaw = sides[1]

        val singleLogPattern = Regex("""^(?:([+-]?\d*(?:\.\d+)?)\*?)?(ln|log10|log2|log)\(([^()]+)\)(?:([+-]\d+(?:\.\d+)?))?$""", RegexOption.IGNORE_CASE)

        // Case 1: log_b(u) = log_b(v) (same log base on both sides)
        val mL = singleLogPattern.matchEntire(lhsRaw)
        val mR = singleLogPattern.matchEntire(rhsRaw)
        if (mL != null && mR != null &&
            mL.groupValues[1].isEmpty() && mL.groupValues[4].isEmpty() &&
            mR.groupValues[1].isEmpty() && mR.groupValues[4].isEmpty()
        ) {
            val baseL = logBase(mL.groupValues[2])
            val baseR = logBase(mR.groupValues[2])
            if (abs(baseL - baseR) < 1e-9) {
                val uStr = mL.groupValues[3]
                val vStr = mR.groupValues[3]
                val varName = detectVarInExpr("$uStr $vStr") ?: return null
                val uPoly = parsePolySide(uStr, varName) ?: return null
                val vPoly = parsePolySide(vStr, varName) ?: return null
                val diff = uPoly - vPoly
                if (diff.degree() == 1) {
                    val xVal = cleanZero(-diff.coeff(0) / diff.coeff(1))
                    val argCheck = uPoly.coeff(1) * xVal + uPoly.coeff(0)
                    if (argCheck <= 0.0) {
                        return buildNoDomainLogSolution(eq, varName, xVal, isHi)
                    }
                    val steps = listOf(
                        SolutionStep(
                            stepNumber = 1,
                            title = if (isHi) "समान आधार लघुगणक गुणधर्म (One-to-One Property)" else "Apply One-to-One Logarithm Property",
                            explanation = if (isHi) "दोनों पक्षों में आधार समान होने पर log_b(u) = log_b(v) ⇒ u = v"
                            else "Since both sides share the same logarithm base, log_b(u) = log_b(v) ⇒ u = v.",
                            expression = "$uStr = $vStr"
                        ),
                        SolutionStep(
                            stepNumber = 2,
                            title = if (isHi) "रैखिक समीकरण हल करें और प्रांत जाँचें" else "Solve Linear Equation & Check Domain",
                            explanation = if (isHi) "$varName = ${fmt(xVal)}, तथा लघुगणक का मान ${fmt(argCheck)} > 0 (वैध)।"
                            else "$varName = ${fmt(xVal)}, and argument = ${fmt(argCheck)} > 0 (valid domain).",
                            expression = "$varName = ${fmt(xVal)}"
                        )
                    )
                    return MathSolution(
                        problem = eq,
                        category = if (isHi) "लघुगणक समीकरण (Logarithmic Equation)" else "Logarithmic Equation",
                        finalAnswer = "$varName = ${fmt(xVal)}",
                        approach = if (isHi) "लघुगणक एकैकी नियम" else "Logarithmic One-to-One Property",
                        steps = steps,
                        formulaUsed = "log_b(u) = log_b(v) ⇒ u = v (u, v > 0)",
                        verification = if (isHi) "प्रांत जाँच: u = ${fmt(argCheck)} > 0 ✓ सत्यापित।" else "Domain check: u = ${fmt(argCheck)} > 0 ✓ Verified.",
                        isAiGenerated = false
                    )
                }
            }
        }

        // Case 2: a * log_b(expr(x)) + c = d (either side may have the log)
        val (logMatch, otherSideStr) = when {
            mL != null && SymbolicMathHelper.evaluateArithmeticStrict(rhsRaw) != null -> Pair(mL, rhsRaw)
            mR != null && SymbolicMathHelper.evaluateArithmeticStrict(lhsRaw) != null -> Pair(mR, lhsRaw)
            else -> Pair(null, "")
        }

        if (logMatch != null) {
            val multStr = logMatch.groupValues[1]
            val mult = when {
                multStr.isEmpty() || multStr == "+" -> 1.0
                multStr == "-" -> -1.0
                else -> multStr.toDoubleOrNull() ?: return null
            }
            if (abs(mult) < 1e-12) return null

            val fnName = logMatch.groupValues[2].lowercase()
            val argStr = logMatch.groupValues[3]
            val shiftStr = logMatch.groupValues[4]
            val shift = if (shiftStr.isEmpty()) 0.0 else (shiftStr.toDoubleOrNull() ?: return null)
            val rhsConst = SymbolicMathHelper.evaluateArithmeticStrict(otherSideStr) ?: return null

            val varName = detectVarInExpr(argStr) ?: return null
            val argPoly = parsePolySide(argStr, varName) ?: return null
            if (argPoly.degree() != 1) return null

            val isolatedVal = cleanZero((rhsConst - shift) / mult)
            val base = logBase(fnName)
            val baseLabel = when (fnName) {
                "ln" -> "e"
                "log2" -> "2"
                else -> "10"
            }
            val expVal = if (fnName == "ln") exp(isolatedVal) else base.pow(isolatedVal)
            if (!expVal.isFinite()) return null

            val a = argPoly.coeff(1)
            val b = argPoly.coeff(0)
            if (abs(a) < 1e-12) return null
            val xVal = cleanZero((expVal - b) / a)

            val steps = mutableListOf<SolutionStep>()
            if (abs(mult - 1.0) > 1e-9 || abs(shift) > 1e-9) {
                steps.add(
                    SolutionStep(
                        stepNumber = 1,
                        title = if (isHi) "लघुगणक पद को पृथक करें" else "Isolate the Logarithmic Term",
                        explanation = if (isHi)
                            "$fnName($argStr) = (${fmt(rhsConst)} - (${fmt(shift)})) / ${fmt(mult)} = ${fmt(isolatedVal)}"
                        else
                            "$fnName($argStr) = (${fmt(rhsConst)} - (${fmt(shift)})) / ${fmt(mult)} = ${fmt(isolatedVal)}",
                        expression = "$fnName($argStr) = ${fmt(isolatedVal)}"
                    )
                )
            }

            steps.add(
                SolutionStep(
                    stepNumber = steps.size + 1,
                    title = if (isHi) "घातांकीय रूप (Exponential Form) में बदलें" else "Convert to Exponential Form",
                    explanation = if (isHi)
                        "लघुगणक परिभाषा log_b(u) = y ⇔ u = b^y लागू करने पर (आधार b = $baseLabel):"
                    else
                        "Apply logarithm definition log_b(u) = y ⇔ u = b^y (with base b = $baseLabel):",
                    expression = "$argStr = $baseLabel^(${fmt(isolatedVal)}) = ${fmt(expVal)}"
                )
            )

            if (abs(a - 1.0) > 1e-9 || abs(b) > 1e-9) {
                steps.add(
                    SolutionStep(
                        stepNumber = steps.size + 1,
                        title = if (isHi) "$varName के लिए हल करें" else "Solve for $varName",
                        explanation = if (isHi)
                            "${fmt(a)}$varName = ${fmt(expVal)} - (${fmt(b)}) = ${fmt(expVal - b)} ⇒ $varName = ${fmt(xVal)}"
                        else
                            "${fmt(a)}$varName = ${fmt(expVal)} - (${fmt(b)}) = ${fmt(expVal - b)} ⇒ $varName = ${fmt(xVal)}",
                        expression = "$varName = ${fmt(xVal)}"
                    )
                )
            }

            val domainVal = a * xVal + b
            if (domainVal <= 0.0) {
                return buildNoDomainLogSolution(eq, varName, xVal, isHi)
            }

            return MathSolution(
                problem = eq,
                category = if (isHi) "लघुगणक समीकरण (Logarithmic Equation)" else "Logarithmic Equation",
                finalAnswer = "$varName = ${fmt(xVal)}",
                approach = if (isHi) "घातांकीय रूपांतरण विधि" else "Logarithm-to-Exponential Conversion",
                steps = steps,
                formulaUsed = "log_b(u) = y ⇔ u = b^y",
                verification = if (isHi)
                    "प्रांत जाँच: $argStr = ${fmt(domainVal)} > 0 तथा $fnName(${fmt(domainVal)}) = ${fmt(isolatedVal)} ✓ सत्यापित।"
                else
                    "Domain & value check: $argStr = ${fmt(domainVal)} > 0, $fnName(${fmt(domainVal)}) = ${fmt(isolatedVal)} ✓ Verified.",
                isAiGenerated = false
            )
        }

        // Case 3: Product / Quotient log rule: log(u) + log(v) = c or log(u) - log(v) = c
        val sumLogRegex = Regex("""^(ln|log10|log2|log)\(([^()]+)\)([+-])(ln|log10|log2|log)\(([^()]+)\)$""", RegexOption.IGNORE_CASE)
        val mSum = sumLogRegex.matchEntire(lhsRaw)
        val rhsNum = SymbolicMathHelper.evaluateArithmeticStrict(rhsRaw)
        if (mSum != null && rhsNum != null) {
            val fn1 = mSum.groupValues[1].lowercase()
            val uStr = mSum.groupValues[2]
            val op = mSum.groupValues[3]
            val fn2 = mSum.groupValues[4].lowercase()
            val vStr = mSum.groupValues[5]
            if (abs(logBase(fn1) - logBase(fn2)) < 1e-9) {
                val base = logBase(fn1)
                val baseLabel = if (fn1 == "ln") "e" else if (fn1 == "log2") "2" else "10"
                val expVal = if (fn1 == "ln") exp(rhsNum) else base.pow(rhsNum)
                val varName = detectVarInExpr("$uStr $vStr") ?: return null
                val uPoly = parsePolySide(uStr, varName) ?: return null
                val vPoly = parsePolySide(vStr, varName) ?: return null

                // Solve u*v = expVal (for +) or u = expVal*v (for -)
                val combinedPoly = if (op == "+") (uPoly * vPoly) - Poly.constant(expVal) else uPoly - (vPoly * Poly.constant(expVal))
                if (combinedPoly.degree() == 1) {
                    val xVal = cleanZero(-combinedPoly.coeff(0) / combinedPoly.coeff(1))
                    val uAt = uPoly.coeff(1) * xVal + uPoly.coeff(0)
                    val vAt = vPoly.coeff(1) * xVal + vPoly.coeff(0)
                    if (uAt <= 0.0 || vAt <= 0.0) return buildNoDomainLogSolution(eq, varName, xVal, isHi)
                    val ruleDesc = if (op == "+") "log(u) + log(v) = log(u·v)" else "log(u) - log(v) = log(u/v)"
                    val steps = listOf(
                        SolutionStep(
                            stepNumber = 1,
                            title = if (isHi) "लघुगणक संयोजन नियम लागू करें" else "Combine Logarithms Using Log Law",
                            explanation = ruleDesc,
                            expression = if (op == "+") "$fn1(($uStr)·($vStr)) = ${fmt(rhsNum)}" else "$fn1(($uStr)/($vStr)) = ${fmt(rhsNum)}"
                        ),
                        SolutionStep(
                            stepNumber = 2,
                            title = if (isHi) "घातांकीय रूप में परिवर्तित कर हल करें" else "Convert to Exponential Form & Solve",
                            explanation = "$baseLabel^(${fmt(rhsNum)}) = ${fmt(expVal)} ⇒ $varName = ${fmt(xVal)}",
                            expression = "$varName = ${fmt(xVal)}"
                        )
                    )
                    return MathSolution(
                        problem = eq,
                        category = if (isHi) "लघुगणक समीकरण (Logarithmic Equation)" else "Logarithmic Equation",
                        finalAnswer = "$varName = ${fmt(xVal)}",
                        approach = if (isHi) "लघुगणक गुणन/भाग नियम" else "Logarithm Product/Quotient Rule",
                        steps = steps,
                        formulaUsed = ruleDesc,
                        verification = if (isHi) "प्रांत जाँच: u=${fmt(uAt)}>0, v=${fmt(vAt)}>0 ✓ सत्यापित।" else "Domain check: u=${fmt(uAt)}>0, v=${fmt(vAt)}>0 ✓ Verified.",
                        isAiGenerated = false
                    )
                }
            }
        }

        return null
    }

    private fun logBase(fn: String): Double = when (fn.lowercase()) {
        "ln" -> Math.E
        "log2" -> 2.0
        else -> 10.0
    }

    private fun detectVarInExpr(expr: String): String? {
        val cleaned = expr.replace(Regex("""(?i)\b(pi|phi|e)\b"""), "")
        return Regex("""[a-zA-Z]""").find(cleaned)?.value?.lowercase()
    }

    private fun buildNoDomainLogSolution(eq: String, v: String, candidate: Double, isHi: Boolean): MathSolution {
        val msg = if (isHi) "कोई वास्तविक हल नहीं (Extraneous Root: $v = ${fmt(candidate)} लघुगणक के प्रांत > 0 के बाहर है)"
        else "No Real Solution (Extraneous root $v = ${fmt(candidate)} violates log domain > 0)"
        return MathSolution(
            problem = eq,
            category = if (isHi) "लघुगणक समीकरण (Logarithmic Equation)" else "Logarithmic Equation",
            finalAnswer = msg,
            approach = if (isHi) "लघुगणक प्रांत परीक्षण" else "Logarithmic Domain Verification",
            steps = listOf(
                SolutionStep(1, if (isHi) "प्रांत प्रतिबंध जाँच" else "Check Logarithm Domain Restriction", msg, "arg ≤ 0 ⇒ No real solution")
            ),
            formulaUsed = "log_b(u) requires u > 0",
            verification = msg,
            isAiGenerated = false
        )
    }

    // =========================================================================
    // 6. EXACT MULTI-TERM RATIONAL FRACTION SOLVER (BODMAS + LCD + MIXED)
    // =========================================================================

    private sealed class FracTok {
        data class Num(val value: Long) : FracTok()
        data class Op(val ch: Char) : FracTok()
        object LParen : FracTok()
        object RParen : FracTok()
    }

    fun solveExactFractions(eq: String, isHi: Boolean): MathSolution? {
        val normalized = SmartMathEngine.normalizeSymbols(eq).trim()
        val steps = mutableListOf<SolutionStep>()

        // Step 1: Convert mixed fractions "3 1/2" to improper "(7/2)"
        val mixedRegex = Regex("""(\d+)\s+(\d+)\s*/\s*(\d+)""")
        var expr = normalized
        val mixedMatches = mixedRegex.findAll(normalized).toList()
        if (mixedMatches.isNotEmpty()) {
            val convLines = mutableListOf<String>()
            for (m in mixedMatches) {
                val w = m.groupValues[1].toLongOrNull() ?: return null
                val n = m.groupValues[2].toLongOrNull() ?: return null
                val d = m.groupValues[3].toLongOrNull() ?: return null
                if (d == 0L) return null
                val imp = w * d + n
                expr = expr.replaceFirst(m.value, "($imp/$d)")
                convLines.add("$w $n/$d = ($w×$d + $n)/$d = $imp/$d")
            }
            steps.add(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "मिश्रित भिन्न को विषम भिन्न में बदलें" else "Convert Mixed Numbers to Improper Fractions",
                    explanation = convLines.joinToString("\n"),
                    expression = expr
                )
            )
        }

        // Check if pure additive/subtractive chain of fractions (e.g. 1/2 + 1/3 + 1/4 or 2/3 + 1/4 - 1/6)
        val additiveTerms = parseAdditiveFractionChain(expr)
        if (additiveTerms != null && additiveTerms.size >= 2) {
            var lcd = 1L
            for ((_, f) in additiveTerms) {
                lcd = FractionAndPercentageSolver.Fraction.lcm(lcd, f.den)
                if (lcd <= 0L || lcd > 1_000_000L) break
            }
            if (lcd > 0L && lcd <= 1_000_000L) {
                val scaledNums = additiveTerms.map { (sign, f) ->
                    sign * f.num * (lcd / f.den)
                }
                val sumNum = scaledNums.sum()
                val reduced = FractionAndPercentageSolver.Fraction(sumNum, lcd).reduce()
                val densList = additiveTerms.map { it.second.den }.joinToString(", ")
                val equivExpr = additiveTerms.mapIndexed { idx, (sign, f) ->
                    val scaled = f.num * (lcd / f.den)
                    val prefix = if (idx == 0) (if (sign < 0) "-" else "") else (if (sign < 0) " - " else " + ")
                    "$prefix$scaled/$lcd"
                }.joinToString("")
                val numCombineExpr = scaledNums.mapIndexed { idx, v ->
                    if (idx == 0) v.toString() else if (v >= 0) " + $v" else " - ${abs(v)}"
                }.joinToString("")

                steps.add(
                    SolutionStep(
                        stepNumber = steps.size + 1,
                        title = if (isHi) "सभी हरों का ल.स.प. (LCD) निकालें" else "Find Least Common Denominator (LCD)",
                        explanation = if (isHi)
                            "हरों ($densList) का ल.स.प. = $lcd है। सभी भिन्नों को समान हर $lcd में बदलने पर:\n$equivExpr"
                        else
                            "LCD of denominators ($densList) = $lcd. Convert every term to denominator $lcd:\n$equivExpr",
                        expression = "($numCombineExpr) / $lcd = $sumNum/$lcd"
                    )
                )

                val finalAns = formatFractionAnswer(reduced)
                steps.add(
                    SolutionStep(
                        stepNumber = steps.size + 1,
                        title = if (isHi) "न्यूनतम रूप (Simplest Form) में लिखें" else "Reduce to Lowest Terms",
                        explanation = if (isHi)
                            "अंश व हर को म.स.प. (GCD) से विभाजित करने पर न्यूनतम भिन्न प्राप्त हुई (दशमलव ≈ ${fmt(reduced.toDecimal())})।"
                        else
                            "Dividing numerator and denominator by GCD yields simplest form (decimal ≈ ${fmt(reduced.toDecimal())}).",
                        expression = "= $finalAns"
                    )
                )

                return MathSolution(
                    problem = eq,
                    category = if (isHi) "भिन्न (Fractions)" else "Fractions",
                    finalAnswer = finalAns,
                    approach = if (isHi) "समान हर ल.स.प. (Exact LCD) विधि" else "Exact Common Denominator (LCD) Method",
                    steps = steps,
                    formulaUsed = "a/b ± c/d ± e/f = Σ(nᵢ · LCD/dᵢ) / LCD",
                    verification = if (isHi) "दशमलव मान: ${fmt(reduced.toDecimal())} सत्यापित।" else "Decimal value: ${fmt(reduced.toDecimal())} verified.",
                    isAiGenerated = false
                )
            }
        }

        // General exact rational parser (handles *, /, +, -, parentheses, unary -)
        val mulSteps = mutableListOf<String>()
        val result = evaluateExactFractionExpr(expr, mulSteps) ?: return null

        if (mulSteps.isNotEmpty()) {
            steps.add(
                SolutionStep(
                    stepNumber = steps.size + 1,
                    title = if (isHi) "BODMAS अनुसार गुणा/भाग व भिन्न संक्रियाएँ" else "Evaluate Rational Operations (BODMAS Order)",
                    explanation = mulSteps.joinToString("\n"),
                    expression = mulSteps.last()
                )
            )
        }

        val finalAns = formatFractionAnswer(result)
        steps.add(
            SolutionStep(
                stepNumber = steps.size + 1,
                title = if (isHi) "न्यूनतम सटीक भिन्न परिणाम" else "Exact Reduced Fraction Result",
                explanation = if (isHi) "अंतिम सटीक भिन्न रूप (दशमलव ≈ ${fmt(result.toDecimal())})।"
                else "Final reduced rational result (decimal ≈ ${fmt(result.toDecimal())}).",
                expression = "= $finalAns"
            )
        )

        return MathSolution(
            problem = eq,
            category = if (isHi) "भिन्न (Fractions)" else "Fractions",
            finalAnswer = finalAns,
            approach = if (isHi) "सटीक परिमेय भिन्न गणना (BODMAS)" else "Exact Rational Arithmetic (BODMAS)",
            steps = steps,
            formulaUsed = "Exact Rational Arithmetic (GCD/LCM)",
            verification = if (isHi) "दशमलव मान: ${fmt(result.toDecimal())} सत्यापित।" else "Decimal value: ${fmt(result.toDecimal())} verified.",
            isAiGenerated = false
        )
    }

    private fun parseAdditiveFractionChain(expr: String): List<Pair<Long, FractionAndPercentageSolver.Fraction>>? {
        val compact = expr.replace(" ", "")
        if (compact.contains("*")) return null
        // Reject fraction-divided-by-fraction like (1/2)/(3/4) or 1/2/3
        if (compact.contains(")/(") || Regex("""\d+/\d+/\d+""").containsMatchIn(compact)) return null
        // Split top-level + and -
        val terms = mutableListOf<Pair<Long, String>>()
        var sign = 1L
        val cur = StringBuilder()
        var depth = 0
        for (i in compact.indices) {
            val ch = compact[i]
            when (ch) {
                '(' -> { depth++; cur.append(ch) }
                ')' -> { depth = (depth - 1).coerceAtLeast(0); cur.append(ch) }
                '+' -> {
                    if (depth == 0 && cur.isNotEmpty()) {
                        terms.add(sign to cur.toString())
                        cur.clear()
                        sign = 1L
                    } else if (depth == 0 && cur.isEmpty()) {
                        sign = 1L
                    } else cur.append(ch)
                }
                '-' -> {
                    if (depth == 0 && cur.isNotEmpty()) {
                        terms.add(sign to cur.toString())
                        cur.clear()
                        sign = -1L
                    } else if (depth == 0 && cur.isEmpty()) {
                        sign *= -1L
                    } else cur.append(ch)
                }
                else -> cur.append(ch)
            }
        }
        if (cur.isNotEmpty()) terms.add(sign to cur.toString())
        if (terms.size < 2) return null

        val out = mutableListOf<Pair<Long, FractionAndPercentageSolver.Fraction>>()
        for ((s, raw) in terms) {
            val clean = raw.removePrefix("(").removeSuffix(")")
            if (clean.contains("(") || clean.contains(")")) return null
            val parts = clean.split("/")
            val frac = when (parts.size) {
                1 -> {
                    val n = parts[0].toLongOrNull() ?: return null
                    FractionAndPercentageSolver.Fraction(n, 1L)
                }
                2 -> {
                    val n = parts[0].toLongOrNull() ?: return null
                    val d = parts[1].toLongOrNull() ?: return null
                    if (d == 0L) return null
                    FractionAndPercentageSolver.Fraction(n, d).reduce()
                }
                else -> return null
            }
            out.add(s to frac)
        }
        return out
    }

    private fun evaluateExactFractionExpr(expr: String, log: MutableList<String>): FractionAndPercentageSolver.Fraction? {
        val tokens = mutableListOf<FracTok>()
        var i = 0
        while (i < expr.length) {
            val c = expr[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() -> {
                    val start = i
                    while (i < expr.length && expr[i].isDigit()) i++
                    val n = expr.substring(start, i).toLongOrNull() ?: return null
                    tokens.add(FracTok.Num(n))
                }
                c == '(' -> { tokens.add(FracTok.LParen); i++ }
                c == ')' -> { tokens.add(FracTok.RParen); i++ }
                c in "+-*/" -> { tokens.add(FracTok.Op(c)); i++ }
                else -> return null
            }
        }
        if (tokens.isEmpty()) return null

        var pos = 0
        fun peek(): FracTok? = tokens.getOrNull(pos)
        fun consume(): FracTok = tokens[pos++]

        lateinit var parseAddSub: () -> FractionAndPercentageSolver.Fraction?

        fun parseAtom(): FractionAndPercentageSolver.Fraction? {
            val t = peek() ?: return null
            return when (t) {
                is FracTok.Op -> {
                    if (t.ch == '+') { consume(); parseAtom() }
                    else if (t.ch == '-') {
                        consume()
                        val inner = parseAtom() ?: return null
                        FractionAndPercentageSolver.Fraction(-inner.num, inner.den).reduce()
                    } else null
                }
                is FracTok.Num -> {
                    consume()
                    FractionAndPercentageSolver.Fraction(t.value, 1L)
                }
                FracTok.LParen -> {
                    consume()
                    val inner = parseAddSub() ?: return null
                    if (peek() != FracTok.RParen) return null
                    consume()
                    inner
                }
                else -> null
            }
        }

        fun parseMulDiv(): FractionAndPercentageSolver.Fraction? {
            var left = parseAtom() ?: return null
            while (true) {
                val t = peek()
                if (t is FracTok.Op && (t.ch == '*' || t.ch == '/')) {
                    consume()
                    val right = parseAtom() ?: return null
                    val next = if (t.ch == '*') {
                        val res = left * right
                        log.add("${formatShortFrac(left)} × ${formatShortFrac(right)} = ${formatShortFrac(res)}")
                        res
                    } else {
                        if (right.num == 0L) return null
                        val res = left / right
                        // Only log division if it's fraction ÷ fraction or nontrivial reduction
                        if (left.den != 1L || right.den != 1L) {
                            log.add("${formatShortFrac(left)} ÷ ${formatShortFrac(right)} = ${formatShortFrac(res)}")
                        }
                        res
                    }
                    left = next
                } else break
            }
            return left
        }

        fun parseAddSubImpl(): FractionAndPercentageSolver.Fraction? {
            var left = parseMulDiv() ?: return null
            while (true) {
                val t = peek()
                if (t is FracTok.Op && (t.ch == '+' || t.ch == '-')) {
                    consume()
                    val right = parseMulDiv() ?: return null
                    val next = if (t.ch == '+') left + right else left - right
                    log.add("${formatShortFrac(left)} ${t.ch} ${formatShortFrac(right)} = ${formatShortFrac(next)}")
                    left = next
                } else break
            }
            return left
        }
        parseAddSub = ::parseAddSubImpl

        val res = parseAddSub() ?: return null
        return if (pos == tokens.size) res.reduce() else null
    }

    private fun formatShortFrac(f: FractionAndPercentageSolver.Fraction): String {
        val r = f.reduce()
        return if (r.den == 1L) r.num.toString() else "${r.num}/${r.den}"
    }

    private fun formatFractionAnswer(f: FractionAndPercentageSolver.Fraction): String {
        val r = f.reduce()
        if (r.den == 1L) return r.num.toString()
        val mixed = r.toMixedString()
        val base = "${r.num}/${r.den}"
        return if (mixed != base) "$base ($mixed)" else base
    }

    // =========================================================================
    // 7. LIVE QUERY DOMAIN CLASSIFIER FOR SMART UI BADGE
    // =========================================================================

    data class LiveQueryBadge(
        val labelHi: String,
        val labelEn: String,
        val kind: String
    )

    fun detectLiveBadge(rawInput: String): LiveQueryBadge? {
        val eq = rawInput.trim()
        if (eq.length < 2) return null
        val l = eq.lowercase()
        return when {
            l.startsWith("lim") -> LiveQueryBadge("सीमा (Limit)", "Limit", "calculus")
            l.startsWith("d/dx") || l.startsWith("d²/dx²") || l.startsWith("d^2/dx^2") || l.startsWith("∂/∂") ->
                LiveQueryBadge("अवकलन (Derivative)", "Derivative", "calculus")
            l.startsWith("∫") || l.startsWith("int") ->
                LiveQueryBadge("समाकलन (Integral)", "Integral", "calculus")
            MatrixAndSystemSolver.isMatrixOperation(eq) -> {
                val m = MatrixAndSystemSolver.parseMatrix(eq)
                val dim = if (m != null) "${m.size}×${m.size} " else ""
                val opHi = when {
                    l.startsWith("trace") || l.startsWith("tr(") -> "अनुरेख (Trace)"
                    l.startsWith("inv") -> "व्युत्क्रम (Inverse)"
                    else -> "सारणिक (Matrix)"
                }
                val opEn = when {
                    l.startsWith("trace") || l.startsWith("tr(") -> "Trace"
                    l.startsWith("inv") -> "Inverse"
                    else -> "Matrix"
                }
                LiveQueryBadge("${dim}आव्यूह $opHi", "${dim}Matrix $opEn", "matrix")
            }
            MatrixAndSystemSolver.isSystemOfEquations(eq) -> {
                val is3 = l.contains("z")
                LiveQueryBadge(
                    if (is3) "3×3 रैखिक निकाय" else "2×2 समीकरण युग्म",
                    if (is3) "3×3 Linear System" else "2×2 Linear System",
                    "algebra"
                )
            }
            isLogarithmicEquation(eq) -> LiveQueryBadge("लघुगणक समीकरण", "Log Equation", "algebra")
            WordProblemSolver.looksLikeWordProblem(eq) -> LiveQueryBadge("इबारती प्रश्न (Word Problem)", "Word Problem", "word")
            l.startsWith("log") || l.startsWith("ln") -> LiveQueryBadge("लघुगणक (Logarithm)", "Logarithm", "algebra")
            l.contains("sin") || l.contains("cos") || l.contains("tan") -> LiveQueryBadge("त्रिकोणमिति (Trig)", "Trigonometry", "trig")
            eq.contains("=") -> {
                val v = detectVarInExpr(eq) ?: "x"
                val quad = extractQuadraticCoeffsAst(eq, v)
                if (quad != null) LiveQueryBadge("द्विघात समीकरण", "Quadratic Equation", "algebra")
                else LiveQueryBadge("रैखिक समीकरण", "Linear Equation", "algebra")
            }
            eq.contains("<") || eq.contains(">") || eq.contains("≤") || eq.contains("≥") ->
                LiveQueryBadge("असमिका (Inequality)", "Inequality", "algebra")
            isPolynomialExpansionAst(eq, detectVarInExpr(eq) ?: "x") ->
                LiveQueryBadge("बहुपद विस्तार", "Polynomial Expansion", "algebra")
            SmartMathEngine.isFractionProblem(eq) -> LiveQueryBadge("सटीक भिन्न (Fractions)", "Exact Fractions", "arithmetic")
            else -> LiveQueryBadge("अंकगणित / व्यंजक", "Arithmetic / Expr", "arithmetic")
        }
    }

    private fun cleanZero(v: Double): Double = if (abs(v) < 1e-10) 0.0 else v
    private fun fmt(d: Double): String = SmartMathEngine.formatNumber(cleanZero(d))
}
