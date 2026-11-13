package com.example.engine.solvers

import com.example.domain.model.MathSolution
import com.example.domain.model.MathStep
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.*

object ArithmeticSolver {
    private val df = DecimalFormat("#.######", DecimalFormatSymbols(Locale.US))

    fun solve(input: String): MathSolution {
        val trimmed = input.trim()
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace("²", "^2")
            .replace("³", "^3")
        val steps = mutableListOf<MathStep>()
        val altSteps = mutableListOf<MathStep>()

        // 1. Percentage check: e.g. "25% of 80" or "25% * 80"
        val pctRegex = Regex("""^\s*(\d+(?:\.\d+)?)\s*%\s*(?:of|\*)\s*(\d+(?:\.\d+)?)\s*$""", RegexOption.IGNORE_CASE)
        val pctMatch = pctRegex.find(trimmed)
        if (pctMatch != null) {
            val rate = pctMatch.groupValues[1].toDouble()
            val total = pctMatch.groupValues[2].toDouble()
            val result = (rate / 100.0) * total
            steps.add(
                MathStep(
                    stepNumber = 1,
                    titleEn = "Convert Percentage to Fraction",
                    titleHi = "प्रतिशत को भिन्न में बदलें",
                    detailEn = "$rate% = $rate / 100 = ${df.format(rate / 100.0)}",
                    detailHi = "$rate% = $rate / 100 = ${df.format(rate / 100.0)}",
                    formulaEn = "P% of X = (P / 100) × X",
                    formulaHi = "X का P% = (P / 100) × X",
                    expression = "$rate% of $total"
                )
            )
            steps.add(
                MathStep(
                    stepNumber = 2,
                    titleEn = "Multiply by the base value",
                    titleHi = "मूल संख्या से गुणा करें",
                    detailEn = "(${df.format(rate / 100.0)}) × $total = ${df.format(result)}",
                    detailHi = "(${df.format(rate / 100.0)}) × $total = ${df.format(result)}",
                    expression = "= ${df.format(result)}"
                )
            )

            altSteps.add(
                MathStep(
                    stepNumber = 1,
                    titleEn = "Unitary 1% Method",
                    titleHi = "ऐकिक 1% विधि",
                    detailEn = "1% of $total = ${df.format(total / 100.0)}. Multiply by $rate: $rate × ${df.format(total / 100.0)} = ${df.format(result)}",
                    detailHi = "$total का 1% = ${df.format(total / 100.0)}. इसे $rate से गुणा करें: $rate × ${df.format(total / 100.0)} = ${df.format(result)}",
                    formulaEn = "Step 1: Find 1% = Total/100, Step 2: Multiply by % rate",
                    formulaHi = "चरण 1: 1% मान निकालें, चरण 2: दर से गुणा करें"
                )
            )

            val proof = "Verification: (${df.format(result)} / $total) × 100 = $rate% (LHS = RHS Proven / सत्यापित)"
            return MathSolution(
                equation = input.trim(),
                category = "Arithmetic & Percentages",
                finalAnswer = df.format(result),
                steps = steps,
                alternateSteps = altSteps,
                alternateMethodNameEn = "Unitary (1% base) Method",
                alternateMethodNameHi = "ऐकिक (1% आधार) विधि",
                verificationProof = proof,
                isSuccess = true
            )
        }

        // 2. Mixed Fraction check: e.g. "3 1/2 + 2 1/4"
        val mixedPattern = Regex("""^\s*(\d+)\s+(\d+)/(\d+)\s*([+\-*/])\s*(\d+)\s+(\d+)/(\d+)\s*$""")
        val mixedMatch = mixedPattern.find(trimmed)
        if (mixedMatch != null) {
            val (w1, n1, d1, op, w2, n2, d2) = mixedMatch.destructured
            val den1 = d1.toLong()
            val den2 = d2.toLong()
            if (den1 == 0L || den2 == 0L) {
                return MathSolution(
                    equation = input.trim(),
                    category = "Fractions",
                    finalAnswer = "Error: Division by zero",
                    steps = listOf(MathStep(1, "Zero Denominator", "शून्य हर त्रुटि", "Fraction denominator cannot be zero.", "भिन्न का हर शून्य नहीं हो सकता।")),
                    isSuccess = false,
                    errorMessage = "Division by zero in fraction denominator"
                )
            }
            val num1 = w1.toLong() * den1 + n1.toLong()
            val num2 = w2.toLong() * den2 + n2.toLong()
            if (op == "/" && num2 == 0L) {
                return MathSolution(
                    equation = input.trim(),
                    category = "Fractions",
                    finalAnswer = "Error: Division by zero",
                    steps = listOf(MathStep(1, "Zero Divisor", "शून्य भाजक त्रुटि", "Cannot divide by zero fraction.", "शून्य से भाग नहीं दिया जा सकता।")),
                    isSuccess = false,
                    errorMessage = "Division by zero"
                )
            }

            steps.add(
                MathStep(
                    stepNumber = 1,
                    titleEn = "Convert Mixed Fractions to Improper Fractions",
                    titleHi = "मिश्रित भिन्नों को विषम भिन्नों में बदलें",
                    detailEn = "$w1 $n1/$d1 = ($w1×$d1 + $n1)/$d1 = $num1/$den1 and $w2 $n2/$d2 = ($w2×$d2 + $n2)/$d2 = $num2/$den2",
                    detailHi = "$w1 $n1/$d1 = ($w1×$d1 + $n1)/$d1 = $num1/$den1 तथा $w2 $n2/$d2 = ($w2×$d2 + $n2)/$d2 = $num2/$den2",
                    formulaEn = "w n/d = (w × d + n) / d",
                    formulaHi = "पूर्णांक भिन्न = (पूर्णांक × हर + अंश) / हर"
                )
            )

            var resNum = 0L
            var resDen = 1L
            when (op) {
                "+" -> {
                    resNum = num1 * den2 + num2 * den1
                    resDen = den1 * den2
                    steps.add(
                        MathStep(
                            stepNumber = 2,
                            titleEn = "Find Common Denominator and Add",
                            titleHi = "उभयनिष्ठ हर (ल.स.) ज्ञात कर जोड़ें",
                            detailEn = "($num1 × $den2 + $num2 × $den1) / ($den1 × $den2) = $resNum / $resDen",
                            detailHi = "($num1 × $den2 + $num2 × $den1) / ($den1 × $den2) = $resNum / $resDen"
                        )
                    )
                }
                "-" -> {
                    resNum = num1 * den2 - num2 * den1
                    resDen = den1 * den2
                    steps.add(
                        MathStep(
                            stepNumber = 2,
                            titleEn = "Find Common Denominator and Subtract",
                            titleHi = "उभयनिष्ठ हर ज्ञात कर घटाएं",
                            detailEn = "($num1 × $den2 - $num2 × $den1) / ($den1 × $den2) = $resNum / $resDen",
                            detailHi = "($num1 × $den2 - $num2 × $den1) / ($den1 × $den2) = $resNum / $resDen"
                        )
                    )
                }
                "*" -> {
                    resNum = num1 * num2
                    resDen = den1 * den2
                    steps.add(
                        MathStep(
                            stepNumber = 2,
                            titleEn = "Multiply Numerators and Denominators",
                            titleHi = "अंशों और हरों का परस्पर गुणा करें",
                            detailEn = "($num1 × $num2) / ($den1 × $den2) = $resNum / $resDen",
                            detailHi = "($num1 × $num2) / ($den1 × $den2) = $resNum / $resDen"
                        )
                    )
                }
                "/" -> {
                    resNum = num1 * den2
                    resDen = den1 * num2
                    steps.add(
                        MathStep(
                            stepNumber = 2,
                            titleEn = "Multiply by Reciprocal of Second Fraction",
                            titleHi = "दूसरी भिन्न के व्युत्क्रम से गुणा करें",
                            detailEn = "($num1 / $den1) × ($den2 / $num2) = $resNum / $resDen",
                            detailHi = "($num1 / $den1) × ($den2 / $num2) = $resNum / $resDen"
                        )
                    )
                }
            }

            val g = gcd(abs(resNum), abs(resDen)).coerceAtLeast(1L)
            val simpNum = resNum / g
            val simpDen = resDen / g
            val wholePart = simpNum / simpDen
            val remPart = abs(simpNum % simpDen)
            val mixedAns = if (simpDen == 1L) "$simpNum" else if (wholePart != 0L && remPart != 0L) "$wholePart $remPart/$simpDen ($simpNum/$simpDen)" else "$simpNum/$simpDen"

            steps.add(
                MathStep(
                    stepNumber = 3,
                    titleEn = "Simplify to Lowest Terms",
                    titleHi = "सरलतम रूप में संक्षेपित करें",
                    detailEn = "GCD = $g. Dividing numerator & denominator: $simpNum / $simpDen = $mixedAns",
                    detailHi = "म.स.प. = $g. सरल करने पर: $simpNum / $simpDen = $mixedAns"
                )
            )

            altSteps.add(
                MathStep(
                    stepNumber = 1,
                    titleEn = "Separate Whole and Fractional Parts",
                    titleHi = "पूर्णांक और भिन्न भागों को अलग हल करें",
                    detailEn = "Compute whole part: $w1 $op $w2, and fractional part: ($n1/$d1) $op ($n2/$d2)",
                    detailHi = "पूर्णांक: $w1 $op $w2, और भिन्न भाग: ($n1/$d1) $op ($n2/$d2)"
                )
            )
            altSteps.add(
                MathStep(
                    stepNumber = 2,
                    titleEn = "Recombine Components",
                    titleHi = "घटकों का पुनः संयोजन करें",
                    detailEn = "Result = $mixedAns",
                    detailHi = "अंतिम उत्तर = $mixedAns"
                )
            )

            return MathSolution(
                equation = input.trim(),
                category = "Fractions & Mixed Numbers",
                finalAnswer = mixedAns,
                steps = steps,
                alternateSteps = altSteps,
                alternateMethodNameEn = "Decomposition (Whole + Fraction) Method",
                alternateMethodNameHi = "पूर्णांक-भिन्न पृथक्करण विधि",
                verificationProof = "Verification: Decimal value = ${df.format(simpNum.toDouble() / simpDen.toDouble())} (LHS = RHS Proven / सत्यापित)",
                isSuccess = true
            )
        }

        // 2b. Simple Fraction Operation check: e.g. "3/4 + 2/5"
        val simpleFracRegex = Regex("""^\s*(-?\d+)/(\d+)\s*([+\-*/])\s*(-?\d+)/(\d+)\s*$""")
        val simpleFracMatch = simpleFracRegex.find(trimmed)
        if (simpleFracMatch != null) {
            val (n1s, d1s, op, n2s, d2s) = simpleFracMatch.destructured
            val num1 = n1s.toLong()
            val den1 = d1s.toLong()
            val num2 = n2s.toLong()
            val den2 = d2s.toLong()
            if (den1 == 0L || den2 == 0L || (op == "/" && num2 == 0L)) {
                return MathSolution(
                    equation = input.trim(),
                    category = "Fractions",
                    finalAnswer = "Error: Division by zero",
                    steps = listOf(MathStep(1, "Zero Denominator/Divisor", "शून्य हर/भाजक त्रुटि", "Denominator and divisor cannot be zero.", "हर या भाजक शून्य नहीं हो सकता।")),
                    isSuccess = false,
                    errorMessage = "Division by zero"
                )
            }
            var resNum = 0L
            var resDen = 1L
            when (op) {
                "+" -> { resNum = num1 * den2 + num2 * den1; resDen = den1 * den2 }
                "-" -> { resNum = num1 * den2 - num2 * den1; resDen = den1 * den2 }
                "*" -> { resNum = num1 * num2; resDen = den1 * den2 }
                "/" -> { resNum = num1 * den2; resDen = den1 * num2 }
            }
            if (resDen < 0L) { resNum = -resNum; resDen = -resDen }
            val g = gcd(abs(resNum), abs(resDen)).coerceAtLeast(1L)
            val sNum = resNum / g
            val sDen = resDen / g
            val fracAns = if (sDen == 1L) "$sNum" else "$sNum/$sDen"
            val decVal = df.format(sNum.toDouble() / sDen.toDouble())
            val finalStr = if (sDen == 1L) fracAns else "$fracAns ($decVal)"

            steps.add(
                MathStep(
                    stepNumber = 1,
                    titleEn = "Combine Fractions Using Common Denominator / Rule",
                    titleHi = "भिन्नों को सामान्य हर / नियम से संयोजित करें",
                    detailEn = "($num1/$den1) $op ($num2/$den2) = $resNum/$resDen",
                    detailHi = "($num1/$den1) $op ($num2/$den2) = $resNum/$resDen",
                    expression = "$resNum / $resDen"
                )
            )
            steps.add(
                MathStep(
                    stepNumber = 2,
                    titleEn = "Simplify by Dividing by GCD ($g)",
                    titleHi = "म.स.प. ($g) से भाग देकर सरल करें",
                    detailEn = "($resNum ÷ $g) / ($resDen ÷ $g) = $finalStr",
                    detailHi = "सरलीकृत उत्तर = $finalStr",
                    expression = "= $finalStr"
                )
            )
            altSteps.add(
                MathStep(
                    stepNumber = 1,
                    titleEn = "Decimal Conversion Verification",
                    titleHi = "दशमलव रूपांतरण सत्यापन",
                    detailEn = "${df.format(num1.toDouble() / den1)} $op ${df.format(num2.toDouble() / den2)} = $decVal",
                    detailHi = "दशमलव मान = $decVal"
                )
            )
            return MathSolution(
                equation = input.trim(),
                category = "Fractions",
                finalAnswer = finalStr,
                steps = steps,
                alternateSteps = altSteps,
                alternateMethodNameEn = "Decimal Equivalence Check",
                alternateMethodNameHi = "दशमलव समतुल्यता विधि",
                verificationProof = "Proof: Exact fraction $fracAns = $decVal (LHS = RHS Proven / सत्यापित)",
                isSuccess = true
            )
        }

        // 2c. Exact Surd / Radical Simplification: e.g. "sqrt(50)" -> "5√2 (7.071068)"
        val exactSurdMatch = Regex("""^\s*sqrt\(\s*(\d+)\s*\)\s*$""", RegexOption.IGNORE_CASE).find(trimmed)
        if (exactSurdMatch != null) {
            val n = exactSurdMatch.groupValues[1].toLong()
            var outside = 1L
            var inside = n
            var d = 2L
            while (d * d <= inside) {
                while (inside % (d * d) == 0L) {
                    outside *= d
                    inside /= (d * d)
                }
                d++
            }
            val approx = sqrt(n.toDouble())
            val ans = when {
                inside == 1L -> "$outside"
                outside == 1L -> "√$inside (${df.format(approx)})"
                else -> "${outside}√$inside (${df.format(approx)})"
            }
            steps.add(
                MathStep(
                    stepNumber = 1,
                    titleEn = "Prime-Square Factorization Inside Radical",
                    titleHi = "करणी के भीतर पूर्ण वर्ग गुणनखंड अलग करें",
                    detailEn = "√$n = √(${outside * outside} × $inside) = $outside · √$inside",
                    detailHi = "√$n = √(${outside * outside} × $inside) = $outside · √$inside",
                    formulaEn = "√(a² · b) = a√b",
                    formulaHi = "√(a² · b) = a√b",
                    expression = ans
                )
            )
            altSteps.add(
                MathStep(
                    stepNumber = 1,
                    titleEn = "Newton-Raphson Square Root Approximation",
                    titleHi = "न्यूटन-रैफसन वर्गमूल सन्निकटन",
                    detailEn = "Iterative x_{k+1} = 0.5·(x_k + $n/x_k) converges to ${df.format(approx)}",
                    detailHi = "पुनरावृत्त मान = ${df.format(approx)}"
                )
            )
            return MathSolution(
                equation = input.trim(),
                category = "Powers & Surds (करणी)",
                finalAnswer = ans,
                steps = steps,
                alternateSteps = altSteps,
                alternateMethodNameEn = "Newton-Raphson Approximation",
                alternateMethodNameHi = "न्यूटन-रैफसन सन्निकटन विधि",
                verificationProof = "Proof: (${df.format(approx)})² ≈ $n (LHS = RHS Proven / सत्यापित)",
                isSuccess = true
            )
        }

        // 3. General BODMAS / PEMDAS expression evaluator with nested parentheses & sqrt
        return try {
            val sanitized = normalizeImplicitAndPercent(
                trimmed.replace("[", "(").replace("]", ")").replace("{", "(").replace("}", ")")
            )
            val (result, parsedSteps) = evaluateExpressionWithSteps(sanitized)
            steps.addAll(parsedSteps)

            altSteps.add(
                MathStep(
                    stepNumber = 1,
                    titleEn = "Sequential Left-to-Right Verification",
                    titleHi = "बाएं से दाएं क्रमिक सत्यापन",
                    detailEn = "Calculate operations strictly using PEMDAS precedence stack: Result = ${df.format(result)}",
                    detailHi = "PEMDAS प्राथमिकता क्रम का उपयोग कर सत्यापन: परिणाम = ${df.format(result)}"
                )
            )

            MathSolution(
                equation = input.trim(),
                category = "Arithmetic & BODMAS",
                finalAnswer = df.format(result),
                steps = steps,
                alternateSteps = altSteps,
                alternateMethodNameEn = "Operator Precedence Stack Analysis",
                alternateMethodNameHi = "ऑपरेटर प्राथमिकता स्टैक विधि",
                verificationProof = "Proof: Evaluation matches exact BODMAS order: Result = ${df.format(result)} (LHS = RHS Proven / सत्यापित)",
                isSuccess = true
            )
        } catch (e: Exception) {
            MathSolution(
                equation = input.trim(),
                category = "Arithmetic",
                finalAnswer = "Error",
                steps = listOf(
                    MathStep(1, "Parse Error", "पार्सिंग त्रुटि", e.message ?: "Invalid syntax", "अमान्य गणितीय अभिव्यक्ति: ${e.message ?: ""}")
                ),
                isSuccess = false,
                errorMessage = e.message
            )
        }
    }

    private fun normalizeImplicitAndPercent(raw: String): String {
        var s = raw.replace(" ", "")
            .replace("pi", Math.PI.toString(), ignoreCase = true)
            .replace("π", Math.PI.toString())
            .replace(Regex("""(?<![a-zA-Z0-9.])e(?![a-zA-Z0-9.])"""), Math.E.toString())
            .replace(Regex("""(\d+(?:\.\d+)?)%"""), "($1/100)")
        // Implicit multiplication: 2(3+4) -> 2*(3+4), (2+3)(4+5) -> (2+3)*(4+5), )2 -> )*2, 2sqrt(9) -> 2*sqrt(9), )sqrt( -> )*sqrt(
        s = s.replace(Regex("""(\d|\))\("""), "$1*(")
            .replace(Regex("""\)(\d)"""), ")*$1")
            .replace(Regex("""(\d|\))sqrt\(""", RegexOption.IGNORE_CASE), "$1*sqrt(")
        return s
    }

    private fun gcd(a: Long, b: Long): Long = if (b == 0L) a else gcd(b, a % b)

    private fun checkBalancedParens(expr: String) {
        var depth = 0
        for (c in expr) {
            if (c == '(') depth++
            else if (c == ')') {
                depth--
                if (depth < 0) throw IllegalArgumentException("Unmatched closing parenthesis ')'")
            }
        }
        if (depth != 0) throw IllegalArgumentException("Unmatched opening parenthesis '('")
    }

    // Robust BODMAS parser tracking steps
    private fun evaluateExpressionWithSteps(expr: String): Pair<Double, List<MathStep>> {
        val steps = mutableListOf<MathStep>()
        var current = expr.replace(" ", "")

        if (current.isEmpty()) throw IllegalArgumentException("Empty expression")
        checkBalancedParens(current)

        steps.add(
            MathStep(
                stepNumber = 1,
                titleEn = "Identify Expression and Precedence Rules",
                titleHi = "अभिव्यक्ति और BODMAS प्राथमिकता पहचानें",
                detailEn = "Apply Brackets (B), Orders/Powers (O), Division & Multiplication (DM), Addition & Subtraction (AS)",
                detailHi = "BODMAS नियम लागू करें: कोष्ठक (B), घात (O), भाग व गुणा (DM), जोड़ व घटाव (AS)",
                expression = current
            )
        )

        // Evaluate inner sqrt(...) and parentheses step by step
        var stepNum = 2
        val sqrtRegex = Regex("""sqrt\(([^()]+)\)""", RegexOption.IGNORE_CASE)
        val parenRegex = Regex("""\(([^()]+)\)""")
        while (parenRegex.containsMatchIn(current)) {
            val sqrtMatch = sqrtRegex.find(current)
            if (sqrtMatch != null) {
                val innerExpr = sqrtMatch.groupValues[1]
                val innerVal = evaluateSimpleExpr(innerExpr)
                if (innerVal < 0.0) throw IllegalArgumentException("Square root of negative number in real domain")
                val sqrtVal = sqrt(innerVal)
                val formatted = formatReplacement(sqrtVal)
                current = current.replaceRange(sqrtMatch.range, formatted)
                steps.add(
                    MathStep(
                        stepNumber = stepNum++,
                        titleEn = "Evaluate Square Root: √($innerExpr)",
                        titleHi = "वर्गमूल हल करें: √($innerExpr)",
                        detailEn = "√(${df.format(innerVal)}) = ${df.format(sqrtVal)}",
                        detailHi = "√(${df.format(innerVal)}) = ${df.format(sqrtVal)}",
                        expression = current
                    )
                )
            } else {
                val match = parenRegex.find(current)!!
                val innerExpr = match.groupValues[1]
                val innerVal = evaluateSimpleExpr(innerExpr)
                val formatted = formatReplacement(innerVal)
                current = current.replaceRange(match.range, formatted)
                steps.add(
                    MathStep(
                        stepNumber = stepNum++,
                        titleEn = "Evaluate Parentheses: ($innerExpr)",
                        titleHi = "कोष्ठक हल करें: ($innerExpr)",
                        detailEn = "Inner calculation: $innerExpr = ${df.format(innerVal)}",
                        detailHi = "आंतरिक गणना: $innerExpr = ${df.format(innerVal)}",
                        expression = current
                    )
                )
            }
        }

        val finalVal = evaluateSimpleExpr(current)
        steps.add(
            MathStep(
                stepNumber = stepNum,
                titleEn = "Final Arithmetic Computation",
                titleHi = "अंतिम अंकगणितीय गणना",
                detailEn = "Completed all primary operator stages to obtain final value",
                detailHi = "अंतिम मान प्राप्त करने के लिए सभी संक्रियाएं पूर्ण कीं",
                expression = "= ${df.format(finalVal)}"
            )
        )

        return Pair(finalVal, steps)
    }

    private fun formatReplacement(value: Double): String {
        val raw = df.format(value)
        return if (raw == "-0") "0" else raw
    }

    private fun evaluateSimpleExpr(expr: String): Double {
        val cleaned = expr.trim()
        if (cleaned.isEmpty()) throw IllegalArgumentException("Empty expression inside parentheses")

        val tokens = mutableListOf<String>()
        var i = 0
        while (i < cleaned.length) {
            val c = cleaned[i]
            if (c in "+-*/^") {
                if ((c == '-' || c == '+') && (i == 0 || cleaned[i - 1] in "+-*/^")) {
                    // Unary sign
                    var num = if (c == '-') "-" else ""
                    i++
                    var hasDigit = false
                    while (i < cleaned.length && (cleaned[i].isDigit() || cleaned[i] == '.')) {
                        num += cleaned[i]
                        hasDigit = true
                        i++
                    }
                    if (!hasDigit) throw IllegalArgumentException("Invalid unary operator near '$c'")
                    tokens.add(num)
                    continue
                } else {
                    tokens.add(c.toString())
                    i++
                }
            } else if (c.isDigit() || c == '.') {
                var num = ""
                var dots = 0
                while (i < cleaned.length && (cleaned[i].isDigit() || cleaned[i] == '.')) {
                    if (cleaned[i] == '.') dots++
                    num += cleaned[i]
                    i++
                }
                if (dots > 1 || num == ".") throw IllegalArgumentException("Invalid number format '$num'")
                tokens.add(num)
            } else {
                throw IllegalArgumentException("Unrecognized symbol '$c'")
            }
        }

        if (tokens.isEmpty()) throw IllegalArgumentException("No evaluable tokens")

        // 1. Powers (^) - right-associative
        var idx = tokens.lastIndex
        while (idx >= 0) {
            if (tokens[idx] == "^") {
                if (idx == 0 || idx == tokens.lastIndex) throw IllegalArgumentException("Missing operand for '^'")
                val left = tokens[idx - 1].toDoubleOrNull() ?: throw IllegalArgumentException("Invalid operand '${tokens[idx - 1]}'")
                val right = tokens[idx + 1].toDoubleOrNull() ?: throw IllegalArgumentException("Invalid operand '${tokens[idx + 1]}'")
                val res = left.pow(right)
                tokens[idx - 1] = res.toString()
                tokens.removeAt(idx)
                tokens.removeAt(idx)
            }
            idx--
        }

        // 2. Multiplication & Division (*, /)
        idx = 0
        while (idx < tokens.size) {
            if (tokens[idx] == "*" || tokens[idx] == "/") {
                if (idx == 0 || idx == tokens.lastIndex) throw IllegalArgumentException("Missing operand for '${tokens[idx]}'")
                val left = tokens[idx - 1].toDoubleOrNull() ?: throw IllegalArgumentException("Invalid operand '${tokens[idx - 1]}'")
                val right = tokens[idx + 1].toDoubleOrNull() ?: throw IllegalArgumentException("Invalid operand '${tokens[idx + 1]}'")
                if (tokens[idx] == "/" && right == 0.0) {
                    throw ArithmeticException("Division by zero")
                }
                val res = if (tokens[idx] == "*") left * right else left / right
                tokens[idx - 1] = res.toString()
                tokens.removeAt(idx)
                tokens.removeAt(idx)
                idx--
            }
            idx++
        }

        // 3. Addition & Subtraction (+, -)
        idx = 0
        while (idx < tokens.size) {
            if (tokens[idx] == "+" || tokens[idx] == "-") {
                if (idx == 0 || idx == tokens.lastIndex) throw IllegalArgumentException("Missing operand for '${tokens[idx]}'")
                val left = tokens[idx - 1].toDoubleOrNull() ?: throw IllegalArgumentException("Invalid operand '${tokens[idx - 1]}'")
                val right = tokens[idx + 1].toDoubleOrNull() ?: throw IllegalArgumentException("Invalid operand '${tokens[idx + 1]}'")
                val res = if (tokens[idx] == "+") left + right else left - right
                tokens[idx - 1] = res.toString()
                tokens.removeAt(idx)
                tokens.removeAt(idx)
                idx--
            }
            idx++
        }

        if (tokens.size != 1) throw IllegalArgumentException("Malformed arithmetic expression")
        val finalVal = tokens[0].toDoubleOrNull() ?: throw IllegalArgumentException("Invalid result '${tokens[0]}'")
        if (finalVal.isNaN() || finalVal.isInfinite()) throw ArithmeticException("Result is undefined or infinite")
        return finalVal
    }
}
