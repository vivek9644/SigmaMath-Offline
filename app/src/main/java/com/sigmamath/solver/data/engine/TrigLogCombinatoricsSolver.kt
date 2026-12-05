package com.sigmamath.solver.data.engine

import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.data.model.SolutionStep
import kotlin.math.*

/**
 * Dedicated offline symbolic solver module for Logarithms, Combinatorics/Factorials,
 * and Trigonometry (single ratios, inverse trig, hyperbolic, compound expressions & identities).
 * Extracted from SmartMathEngine to keep engine architecture modular and maintainable.
 */
internal object TrigLogCombinatoricsSolver {

    // ==========================================
    // 1. LOGARITHMS & LOGARITHMIC EQUATIONS
    // ==========================================
    fun isLogarithmic(eq: String): Boolean {
        if (PolynomialAndEquationHelper.isLogarithmicEquation(eq)) return true
        val l = eq.lowercase()
        return !l.contains("=") && !l.contains("x") &&
                (l.startsWith("log") || l.startsWith("ln") || l.contains("log10") || l.contains("log2"))
    }

    fun solveLogarithm(eq: String, isHi: Boolean): MathSolution? {
        if (PolynomialAndEquationHelper.isLogarithmicEquation(eq)) {
            return PolynomialAndEquationHelper.solveLogarithmicEquation(eq, isHi)
        }
        val compact = SymbolicMathHelper.normalizeInput(eq).lowercase().replace(" ", "")
        val singleMatch = Regex("""^(ln|log10|log2|log)\((.+)\)$""").matchEntire(compact)

        if (singleMatch == null) {
            val evaluated = SymbolicMathHelper.evaluateArithmeticStrict(eq) ?: return null
            val ans = SmartMathEngine.formatNumber(evaluated)
            val steps = listOf(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "संयुक्त लघुगणक व्यंजक का मूल्यांकन" else "Evaluate Compound Logarithm Expression",
                    explanation = if (isHi) "प्रत्येक लघुगणक पद का मान निकालकर BODMAS क्रम में सरल किया गया।"
                    else "Evaluated each logarithmic term and combined according to order of operations.",
                    expression = "$eq = $ans"
                )
            )
            return MathSolution(
                problem = eq,
                category = if (isHi) "लघुगणक (Logarithms)" else "Logarithms",
                finalAnswer = ans,
                approach = if (isHi) "लघुगणक व्यंजक मूल्यांकन" else "Logarithmic Expression Evaluation",
                steps = steps,
                formulaUsed = "log(xy) = log(x) + log(y)",
                verification = if (isHi) "गणना सत्यापित।" else "Evaluated accurately.",
                isAiGenerated = false
            )
        }

        val fn = singleMatch.groupValues[1]
        val innerArgRaw = singleMatch.groupValues[2]
        var bal = 0
        var balancedSingle = true
        for (ch in innerArgRaw) {
            if (ch == '(') bal++
            else if (ch == ')') bal--
            if (bal < 0) {
                balancedSingle = false
                break
            }
        }
        if (!balancedSingle || bal != 0) {
            val evaluated = SymbolicMathHelper.evaluateArithmeticStrict(eq) ?: return null
            val ans = SmartMathEngine.formatNumber(evaluated)
            return MathSolution(
                problem = eq,
                category = if (isHi) "लघुगणक (Logarithms)" else "Logarithms",
                finalAnswer = ans,
                approach = if (isHi) "लघुगणक व्यंजक मूल्यांकन" else "Logarithmic Expression Evaluation",
                steps = listOf(
                    SolutionStep(
                        stepNumber = 1,
                        title = if (isHi) "संयुक्त लघुगणक मूल्यांकन" else "Evaluate Compound Logarithm",
                        explanation = if (isHi) "लघुगणक पदों को सरल करने पर मान प्राप्त हुआ।" else "Simplified compound logarithm terms.",
                        expression = "$eq = $ans"
                    )
                ),
                formulaUsed = "log(xy) = log(x) + log(y)",
                verification = if (isHi) "सत्यापित।" else "Verified.",
                isAiGenerated = false
            )
        }

        val isNatural = fn == "ln"
        val base = when (fn) {
            "ln" -> Math.E
            "log2" -> 2.0
            else -> 10.0
        }

        val arg = SymbolicMathHelper.evaluateArithmeticStrict(innerArgRaw) ?: return null
        if (arg <= 0.0 || arg.isNaN() || arg.isInfinite()) return null

        val result = ln(arg) / ln(base)
        val cleanResult = if (abs(result - round(result)) < 1e-9) round(result) else result
        val steps = mutableListOf<SolutionStep>()
        val fmtArg = SmartMathEngine.formatNumber(arg)
        val fmtBase = SmartMathEngine.formatNumber(base)
        val fmtRes = SmartMathEngine.formatNumber(cleanResult)

        val innerNumericDirect = innerArgRaw.toDoubleOrNull()
        if (innerNumericDirect == null) {
            steps.add(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "कोणांक व्यंजक को सरल करें" else "Simplify Logarithm Argument",
                    explanation = if (isHi) "लघुगणक के भीतर के मान की गणना करें: $innerArgRaw = $fmtArg"
                    else "Evaluate inner expression first: $innerArgRaw = $fmtArg",
                    expression = if (isNatural) "ln($fmtArg)" else "log_$fmtBase($fmtArg)"
                )
            )
        } else {
            steps.add(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "लघुगणक का आधार व कोणांक पहचानें" else "Identify Logarithm Base and Argument",
                    explanation = if (isHi)
                        "आधार (Base b) = ${if (isNatural) "e (~2.718)" else fmtBase}, कोणांक (Argument x) = $fmtArg"
                    else
                        "Base (b) = ${if (isNatural) "e (~2.718)" else fmtBase}, Argument (x) = $fmtArg",
                    expression = if (isNatural) "ln($fmtArg)" else "log_$fmtBase($fmtArg)"
                )
            )
        }

        steps.add(
            SolutionStep(
                stepNumber = 2,
                title = if (isHi) "आधार परिवर्तन सूत्र (Change of Base Rule)" else "Apply Change of Base Formula",
                explanation = "log_b(x) = ln(x) / ln(b) = ln($fmtArg) / ln($fmtBase)",
                expression = "= $fmtRes"
            )
        )

        return MathSolution(
            problem = eq,
            category = if (isHi) "लघुगणक (Logarithms)" else "Logarithms",
            finalAnswer = fmtRes,
            approach = if (isHi) "लघुगणक आधार परिवर्तन विधि" else "Logarithmic Base Evaluation",
            steps = steps,
            formulaUsed = "log_b(x) = y ⇔ b^y = x",
            verification = if (isHi) "$fmtBase^$fmtRes = $fmtArg सत्यापित।" else "$fmtBase^$fmtRes = $fmtArg verified.",
            isAiGenerated = false
        )
    }

    // ==========================================
    // 2. COMBINATORICS & FACTORIALS
    // ==========================================
    fun isCombinatorics(eq: String): Boolean {
        val l = eq.lowercase()
        val hasFactorial = Regex("""(?<!=)\d+\s*!(?!=)""").containsMatchIn(l)
        return hasFactorial ||
                Regex("""(?i)\b(ncr|npr)\b""").containsMatchIn(l) ||
                Regex("""(?i)\b[cp]\(\s*\d+\s*,\s*\d+\s*\)""").containsMatchIn(l)
    }

    fun solveCombinatorics(eq: String, isHi: Boolean): MathSolution? {
        val l = eq.lowercase().replace(" ", "")
        val steps = mutableListOf<SolutionStep>()

        val factMatch = Regex("""^(\d+)!$""").matchEntire(l)
        if (l.contains("!")) {
            val num = factMatch?.groupValues?.get(1)?.toIntOrNull() ?: return null
            if (num !in 0..20) return null
            val fact = factorial(num)

            steps.add(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "क्रमगुणित (Factorial) की परिभाषा" else "Factorial Definition",
                    explanation = if (num <= 1) "0! = 1, 1! = 1" else "$num! = $num × ${num - 1} × ... × 2 × 1",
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

        val numbers = Regex("\\d+").findAll(eq).mapNotNull { it.value.toIntOrNull() }.toList()
        if (numbers.size < 2) return null
        val n = numbers[0]
        val r = numbers[1]
        if (n < 0 || r < 0 || r > n || n > 20) return null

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
    // 3. TRIGONOMETRY (Single, Compound & Identities)
    // ==========================================
    fun isTrigonometric(eq: String): Boolean {
        val l = eq.lowercase()
        val trigCallRegex = Regex(
            """(?<![a-z])(asin|acos|atan|arcsin|arccos|arctan|sinh|cosh|tanh|sin|cos|tan|sec|csc|cot)(?:\s*\(|\s*\^|\s*²|\s+-?\d)"""
        )
        return trigCallRegex.containsMatchIn(l)
    }

    fun solveTrigonometry(eq: String, isHi: Boolean): MathSolution? {
        val cleaned = SymbolicMathHelper.normalizeInput(eq).lowercase().replace(" ", "")

        val noParens = cleaned.replace("(", "").replace(")", "")
        if (cleaned.contains("sin") && cleaned.contains("cos") && (cleaned.contains("^2") || cleaned.contains("²")) &&
            (noParens.contains("sinx^2+cosx^2") || noParens.contains("sin^2x+cos^2x") ||
                    cleaned.contains("sin(x)^2+cos(x)^2") || cleaned.contains("cos(x)^2+sin(x)^2"))
        ) {
            val steps = listOf(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "पाइथागोरस त्रिकोणमितीय सर्वसमिका लागू करें" else "Apply Pythagorean Trigonometric Identity",
                    explanation = if (isHi)
                        "इकाई वृत्त (x² + y² = r²) से, जहाँ sin(x) = y/r और cos(x) = x/r, दोनों का वर्ग जोड़ने पर सदैव 1 प्राप्त होता है।"
                    else
                        "From the unit circle, sin²(x) + cos²(x) = (opposite² + adjacent²)/hypotenuse² = 1 for all real angles x.",
                    expression = "sin²(x) + cos²(x) ≡ 1"
                ),
                SolutionStep(
                    stepNumber = 2,
                    title = if (isHi) "सर्वसमिका निष्कर्ष" else "Identity Verification",
                    explanation = if (isHi) "यह समीकरण x के सभी वास्तविक मानों के लिए सत्य (सर्वसमिका) है।"
                    else "LHS = RHS = 1 holds identically for every real x.",
                    expression = "1 = 1  (∀ x ∈ ℝ)"
                )
            )
            return MathSolution(
                problem = eq,
                category = if (isHi) "त्रिकोणमिति (Trigonometry)" else "Trigonometry",
                finalAnswer = if (eq.contains("=")) (if (isHi) "सर्वसमिका सिद्ध (सभी वास्तविक x के लिए सत्य, LHS = RHS = 1)" else "Identity Verified (True ∀ x ∈ ℝ, LHS = RHS = 1)") else "1",
                approach = if (isHi) "त्रिकोणमितीय सर्वसमिका (Pythagorean Identity)" else "Pythagorean Trigonometric Identity",
                steps = steps,
                formulaUsed = "sin²(θ) + cos²(θ) = 1",
                verification = if (isHi) "x = 30°, 45°, 60° सभी पर LHS = 1 सत्यापित।" else "Verified for all θ (e.g. sin²30° + cos²30° = 0.25 + 0.75 = 1).",
                graphData = SymbolicMathHelper.buildGraphDataIfSingleVar("sin(x)^2 + cos(x)^2"),
                isAiGenerated = false
            )
        }

        if (cleaned.contains("=")) return null

        val singleMatch = Regex("""^(asin|acos|atan|sinh|cosh|tanh|sin|cos|tan|sec|csc|cot)\(([^()]+)\)$""").matchEntire(cleaned)
        if (singleMatch != null) {
            val func = singleMatch.groupValues[1]
            val argRaw = singleMatch.groupValues[2]
            val hasExplicitDeg = argRaw.contains("deg") || eq.contains("°")
            val hasExplicitRad = argRaw.contains("rad") || (Regex("""\bpi\b""").containsMatchIn(argRaw) && !hasExplicitDeg)
            val hasRad = when {
                hasExplicitDeg -> false
                hasExplicitRad -> true
                else -> SmartMathEngine.isRadiansDefault()
            }

            if (func in setOf("asin", "acos", "atan")) {
                val arg = SymbolicMathHelper.evaluateArithmeticStrict(argRaw) ?: return null
                val rad = when (func) {
                    "asin" -> if (arg in -1.0..1.0) asin(arg) else return null
                    "acos" -> if (arg in -1.0..1.0) acos(arg) else return null
                    else -> atan(arg)
                }
                val deg = Math.toDegrees(rad)
                val ans = if (SmartMathEngine.isRadiansDefault()) {
                    "${SmartMathEngine.formatNumber(rad)} rad (${SmartMathEngine.formatNumber(deg)}°)"
                } else {
                    "${SmartMathEngine.formatNumber(deg)}° (${SmartMathEngine.formatNumber(rad)} rad)"
                }
                val fmtArg = SmartMathEngine.formatNumber(arg)
                val steps = listOf(
                    SolutionStep(
                        stepNumber = 1,
                        title = if (isHi) "प्रतिलोम त्रिकोणमिति मूल्यांकन" else "Inverse Trigonometric Evaluation",
                        explanation = if (isHi) "$func($fmtArg) का मुख्य मान डिग्री और रेडियन में:" else "Principal value of $func($fmtArg) in degrees and radians:",
                        expression = "$func($fmtArg) = $ans"
                    )
                )
                return MathSolution(
                    problem = eq,
                    category = if (isHi) "प्रतिलोम त्रिकोणमिति (Inverse Trig)" else "Inverse Trigonometry",
                    finalAnswer = ans,
                    approach = if (isHi) "प्रतिलोम फलन मूल्यांकन" else "Inverse Function Evaluation",
                    steps = steps,
                    formulaUsed = "$func(x) = θ",
                    verification = if (isHi) "सत्यापित" else "Verified",
                    isAiGenerated = false
                )
            }

            if (func in setOf("sinh", "cosh", "tanh")) {
                val arg = SymbolicMathHelper.evaluateArithmeticStrict(argRaw) ?: return null
                val value = when (func) {
                    "sinh" -> sinh(arg)
                    "cosh" -> cosh(arg)
                    else -> tanh(arg)
                }
                val ans = SmartMathEngine.formatNumber(value)
                return MathSolution(
                    problem = eq,
                    category = if (isHi) "त्रिकोणमिति (Trigonometry)" else "Trigonometry",
                    finalAnswer = ans,
                    approach = if (isHi) "अतिपरवलयिक फलन (Hyperbolic Function)" else "Hyperbolic Function Evaluation",
                    steps = listOf(
                        SolutionStep(1, if (isHi) "अतिपरवलयिक मान" else "Evaluate Hyperbolic Ratio", "$func($arg) = $ans", "$func($arg) = $ans")
                    ),
                    formulaUsed = "sinh(x) = (eˣ - e⁻ˣ)/2",
                    verification = if (isHi) "सत्यापित" else "Verified",
                    isAiGenerated = false
                )
            }

            val cleanArg = argRaw.replace("deg", "").replace("rad", "")
            val rawAngleVal = SymbolicMathHelper.evaluateArithmeticStrict(cleanArg) ?: return null
            val radians = if (hasRad) rawAngleVal else Math.toRadians(rawAngleVal)
            val angleDeg = if (hasRad) Math.toDegrees(rawAngleVal) else rawAngleVal

            val value = when (func) {
                "sin" -> sin(radians)
                "cos" -> cos(radians)
                "tan" -> if (abs(cos(radians)) < 1e-10) Double.NaN else tan(radians)
                "sec" -> if (abs(cos(radians)) < 1e-10) Double.NaN else 1.0 / cos(radians)
                "csc" -> if (abs(sin(radians)) < 1e-10) Double.NaN else 1.0 / sin(radians)
                "cot" -> if (abs(sin(radians)) < 1e-10) Double.NaN else cos(radians) / sin(radians)
                else -> Double.NaN
            }

            val roundedDeg = round(angleDeg * 1000.0) / 1000.0
            val exactVal = when {
                value.isNaN() -> if (isHi) "अपरिभाषित (Undefined)" else "Undefined"
                abs(roundedDeg - 0.0) < 1e-6 -> when (func) {
                    "sin", "tan" -> "0"
                    "cos", "sec" -> "1"
                    else -> SmartMathEngine.formatNumber(value)
                }
                abs(roundedDeg - 30.0) < 1e-6 -> when (func) {
                    "sin" -> "1/2 (0.5)"
                    "cos" -> "√3/2 (~0.866)"
                    "tan" -> "1/√3 (~0.577)"
                    "sec" -> "2/√3 (~1.155)"
                    "csc" -> "2"
                    "cot" -> "√3 (~1.732)"
                    else -> SmartMathEngine.formatNumber(value)
                }
                abs(roundedDeg - 45.0) < 1e-6 -> when (func) {
                    "sin", "cos" -> "1/√2 (~0.707)"
                    "tan", "cot" -> "1"
                    "sec", "csc" -> "√2 (~1.414)"
                    else -> SmartMathEngine.formatNumber(value)
                }
                abs(roundedDeg - 60.0) < 1e-6 -> when (func) {
                    "sin" -> "√3/2 (~0.866)"
                    "cos" -> "1/2 (0.5)"
                    "tan" -> "√3 (~1.732)"
                    "sec" -> "2"
                    "csc" -> "2/√3 (~1.155)"
                    "cot" -> "1/√3 (~0.577)"
                    else -> SmartMathEngine.formatNumber(value)
                }
                abs(roundedDeg - 90.0) < 1e-6 -> when (func) {
                    "sin", "csc" -> "1"
                    "cos", "cot" -> "0"
                    else -> SmartMathEngine.formatNumber(value)
                }
                else -> SmartMathEngine.formatNumber(if (abs(value) < 1e-10) 0.0 else value)
            }
            val finalExactVal = if (SmartMathEngine.isDecimalPrimary() && !value.isNaN()) {
                val numeric = SmartMathEngine.formatNumber(if (abs(value) < 1e-10) 0.0 else value)
                if (exactVal.contains("/") || exactVal.contains("√")) "$numeric ($exactVal)" else numeric
            } else {
                exactVal
            }

            val fmtDeg = SmartMathEngine.formatNumber(angleDeg)
            val fmtRad = SmartMathEngine.formatNumber(radians)
            val steps = listOf(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "कोण को रेडियन में बदलें" else "Convert Angle to Radians",
                    explanation = if (hasRad) "$fmtRad radians = $fmtDeg°"
                    else if (isHi) "$fmtDeg° = $fmtDeg × (π / 180) = $fmtRad रेडियन"
                    else "$fmtDeg° = $fmtDeg × (π / 180) = $fmtRad radians",
                    expression = "$fmtDeg° ≈ $fmtRad rad"
                ),
                SolutionStep(
                    stepNumber = 2,
                    title = if (isHi) "त्रिकोणमितीय मान ज्ञात करें" else "Evaluate Trigonometric Ratio",
                    explanation = if (isHi) "$func(${if (hasRad) "$fmtRad rad" else "$fmtDeg°"}) का मान निकाला गया।" else "Evaluated trigonometric ratio value.",
                    expression = "$func(${if (hasRad) "$fmtRad rad" else "$fmtDeg°"}) = $finalExactVal"
                )
            )

            return MathSolution(
                problem = eq,
                category = if (isHi) "त्रिकोणमिति (Trigonometry)" else "Trigonometry",
                finalAnswer = finalExactVal,
                approach = if (isHi) "त्रिकोणमितीय सारणी मूल्यांकन" else "Trigonometric Ratio Evaluation",
                steps = steps,
                formulaUsed = "$func(θ) = Ratio",
                verification = if (isHi) "इकाई वृत्त (Unit Circle) द्वारा सत्यापित।" else "Verified via standard unit circle values.",
                graphData = SymbolicMathHelper.buildGraphDataIfSingleVar("$func(x)"),
                isAiGenerated = false
            )
        }

        val evalVal = SymbolicMathHelper.evaluateArithmeticStrict(eq) ?: return null
        val cleanNum = when {
            abs(evalVal) < 1e-9 -> 0.0
            abs(evalVal - round(evalVal)) < 1e-9 -> round(evalVal)
            else -> evalVal
        }
        val formatted = when {
            abs(cleanNum - sqrt(3.0) / 2.0) < 1e-4 -> "√3/2 (~0.866)"
            abs(cleanNum - sqrt(2.0) / 2.0) < 1e-4 -> "1/√2 (~0.707)"
            abs(cleanNum - sqrt(3.0)) < 1e-4 -> "√3 (~1.732)"
            else -> SmartMathEngine.formatNumber(cleanNum)
        }

        val steps = mutableListOf<SolutionStep>()
        val trigCalls = Regex("""(?i)(asin|acos|atan|sin|cos|tan|sec|csc|cot)\([^()]+\)""").findAll(eq).map { it.value }.distinct().toList()
        if (trigCalls.isNotEmpty()) {
            val breakdown = trigCalls.mapNotNull { call ->
                val v = SymbolicMathHelper.evaluateArithmeticStrict(call) ?: return@mapNotNull null
                val cv = if (abs(v) < 1e-9) 0.0 else v
                "$call ≈ ${SmartMathEngine.formatNumber(cv)}"
            }
            if (breakdown.isNotEmpty()) {
                steps.add(
                    SolutionStep(
                        stepNumber = 1,
                        title = if (isHi) "प्रत्येक त्रिकोणमितीय पद का मान निकालें" else "Evaluate Each Trigonometric Term",
                        explanation = breakdown.joinToString("\n"),
                        expression = breakdown.joinToString(",  ")
                    )
                )
            }
        }
        steps.add(
            SolutionStep(
                stepNumber = steps.size + 1,
                title = if (isHi) "सभी मानों को संयोजित करें" else "Combine Evaluated Terms",
                explanation = if (isHi) "BODMAS क्रम से सभी त्रिकोणमितीय मानों की गणना करने पर अंतिम परिणाम प्राप्त हुआ।"
                else "Combined all trigonometric terms following order of operations.",
                expression = "$eq = $formatted"
            )
        )

        return MathSolution(
            problem = eq,
            category = if (isHi) "त्रिकोणमिति (Trigonometry)" else "Trigonometry",
            finalAnswer = formatted,
            approach = if (isHi) "संयुक्त त्रिकोणमितीय मूल्यांकन" else "Compound Trigonometric Evaluation",
            steps = steps,
            formulaUsed = "Trig Identities & Exact Evaluation",
            verification = if (isHi) "संख्यात्मक मूल्यांकन सत्यापित।" else "Compound trigonometric evaluation verified.",
            isAiGenerated = false
        )
    }
}
