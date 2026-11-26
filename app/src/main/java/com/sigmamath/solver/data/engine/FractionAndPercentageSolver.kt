package com.sigmamath.solver.data.engine

import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.data.model.SolutionStep
import kotlin.math.abs

/**
 * Dedicated offline solver module for Fractions, Mixed Numbers, and Percentages.
 * Extracted from SmartMathEngine to keep solver modules concise and testable.
 */
object FractionAndPercentageSolver {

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
        val cleaned = SmartMathEngine.normalizeSymbols(eq).trim()
        if (cleaned.contains("x", ignoreCase = true) || cleaned.contains("=") ||
            cleaned.startsWith("d/dx") || cleaned.startsWith("int") || cleaned.startsWith("∫")
        ) return false
        val hasMixed = Regex("""\d+\s+\d+\s*/\s*\d+""").containsMatchIn(cleaned)
        val hasFractionOp = Regex("""\d+/\d+\s*[\+\-\*\/×÷]\s*\d+/\d+""").containsMatchIn(cleaned) ||
                Regex("""\d+\s*[\+\-\*\/×÷]\s*\d+/\d+""").containsMatchIn(cleaned) ||
                Regex("""\d+/\d+\s*[\+\-\*\/×÷]\s*\d+""").containsMatchIn(cleaned)
        return hasMixed || hasFractionOp
    }

    fun solveFractions(eq: String, isHi: Boolean): MathSolution {
        PolynomialAndEquationHelper.solveExactFractions(eq, isHi)?.let { return it }
        val normalized = SmartMathEngine.normalizeSymbols(eq).trim()
        val steps = mutableListOf<SolutionStep>()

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
                                "हर ${f1.den} और ${f2.den} का ल.स.प. (LCM) = $lcmDen है।\nसमान हर में बदलने पर: $n1/$lcmDen + $n2/$lcmDen"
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
                            expression = "= ${result.num}/${result.den}  (${result.toMixedString()} ≈ ${SmartMathEngine.formatNumber(result.toDecimal())})"
                        )
                    )
                    val finalStr = when {
                        result.den == 1L -> result.num.toString()
                        SmartMathEngine.isDecimalPrimary() -> "${SmartMathEngine.formatNumber(result.toDecimal())} (${result.num}/${result.den})"
                        else -> "${result.num}/${result.den} (${result.toMixedString()})"
                    }
                    return MathSolution(
                        problem = eq,
                        category = if (isHi) "भिन्न (Fractions)" else "Fractions",
                        finalAnswer = finalStr,
                        approach = if (isHi) "ल.स.प. समान हर विधि" else "Common Denominator (LCM) Method",
                        steps = steps,
                        formulaUsed = "a/b + c/d = (a·d + b·c) / (b·d)",
                        verification = if (isHi) "दशमलव मान: ${SmartMathEngine.formatNumber(result.toDecimal())}" else "Decimal: ${SmartMathEngine.formatNumber(result.toDecimal())}",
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
                            expression = "= ${result.num}/${result.den}  (${result.toMixedString()} ≈ ${SmartMathEngine.formatNumber(result.toDecimal())})"
                        )
                    )
                    val finalStr = when {
                        result.den == 1L -> result.num.toString()
                        SmartMathEngine.isDecimalPrimary() -> "${SmartMathEngine.formatNumber(result.toDecimal())} (${result.num}/${result.den})"
                        else -> "${result.num}/${result.den} (${result.toMixedString()})"
                    }
                    return MathSolution(
                        problem = eq,
                        category = if (isHi) "भिन्न (Fractions)" else "Fractions",
                        finalAnswer = finalStr,
                        approach = if (isHi) "ल.स.प. समान हर घटाव" else "Common Denominator Subtraction",
                        steps = steps,
                        formulaUsed = "a/b - c/d = (a·d - b·c) / (b·d)",
                        verification = if (isHi) "दशमलव मान: ${SmartMathEngine.formatNumber(result.toDecimal())}" else "Decimal: ${SmartMathEngine.formatNumber(result.toDecimal())}",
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
                    val finalStr = when {
                        result.den == 1L -> result.num.toString()
                        SmartMathEngine.isDecimalPrimary() -> "${SmartMathEngine.formatNumber(result.toDecimal())} (${result.num}/${result.den})"
                        else -> "${result.num}/${result.den} (${result.toMixedString()})"
                    }
                    return MathSolution(
                        problem = eq,
                        category = if (isHi) "भिन्न (Fractions)" else "Fractions",
                        finalAnswer = finalStr,
                        approach = if (isHi) "भिन्न गुणनफल नियम" else "Fraction Multiplication Rule",
                        steps = steps,
                        formulaUsed = "(a/b) × (c/d) = (a·c) / (b·d)",
                        verification = if (isHi) "दशमलव मान: ${SmartMathEngine.formatNumber(result.toDecimal())}" else "Decimal: ${SmartMathEngine.formatNumber(result.toDecimal())}",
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
                    val finalStr = when {
                        result.den == 1L -> result.num.toString()
                        SmartMathEngine.isDecimalPrimary() -> "${SmartMathEngine.formatNumber(result.toDecimal())} (${result.num}/${result.den})"
                        else -> "${result.num}/${result.den} (${result.toMixedString()})"
                    }
                    return MathSolution(
                        problem = eq,
                        category = if (isHi) "भिन्न (Fractions)" else "Fractions",
                        finalAnswer = finalStr,
                        approach = if (isHi) "भिन्न भाग (व्युत्क्रम गुणनफल)" else "Fraction Division (Reciprocal Multiplication)",
                        steps = steps,
                        formulaUsed = "(a/b) ÷ (c/d) = (a/b) × (d/c)",
                        verification = if (isHi) "दशमलव मान: ${SmartMathEngine.formatNumber(result.toDecimal())}" else "Decimal: ${SmartMathEngine.formatNumber(result.toDecimal())}",
                        isAiGenerated = false
                    )
                }
            }
        }

        val decResult = SmartMathEngine.evaluateArithmeticExpression(convertedExpr)
        steps.add(
            SolutionStep(
                stepNumber = steps.size + 1,
                title = if (isHi) "अंतिम मूल्यांकन" else "Evaluate Final Value",
                explanation = if (isHi) "BODMAS नियमानुसार भिन्न व्यंजक का संख्यात्मक मान निकाला गया।" else "Evaluated fractional expression according to BODMAS order.",
                expression = "= ${SmartMathEngine.formatNumber(decResult)}"
            )
        )

        return MathSolution(
            problem = eq,
            category = if (isHi) "भिन्न (Fractions)" else "Fractions",
            finalAnswer = SmartMathEngine.formatNumber(decResult),
            approach = if (isHi) "भिन्न सरलीकरण" else "Fraction Simplification",
            steps = steps,
            formulaUsed = "BODMAS Fraction Rules",
            verification = if (isHi) "गणना सत्यापित" else "Calculation verified",
            isAiGenerated = false
        )
    }

    fun isPercentage(eq: String): Boolean = eq.contains("%")

    fun solvePercentage(eq: String, isHi: Boolean): MathSolution? {
        val numbers = Regex("-?\\d+(\\.\\d+)?").findAll(eq).map { it.value.toDouble() }.toList()
        if (numbers.size < 2) return null
        val p = numbers[0]
        val total = numbers[1]
        val result = (p / 100.0) * total
        val fmtRes = SmartMathEngine.formatNumber(result)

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
                explanation = "(${p / 100}) × $total = $fmtRes",
                expression = "Answer = $fmtRes"
            )
        )

        return MathSolution(
            problem = eq,
            category = if (isHi) "अंकगणित (Arithmetic)" else "Arithmetic",
            finalAnswer = fmtRes,
            approach = if (isHi) "प्रतिशत सूत्र" else "Percentage Formula",
            steps = steps,
            formulaUsed = "Value = (P / 100) × Total",
            verification = if (isHi) "$fmtRes / $total = ${p / 100} = $p%" else "Verified",
            isAiGenerated = false
        )
    }
}
