package com.example.engine.solvers

import com.example.domain.model.MathSolution
import com.example.domain.model.MathStep
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.*

object LogSolver {
    private val df = DecimalFormat("#.#####", DecimalFormatSymbols(Locale.US))

    fun solve(input: String): MathSolution {
        val clean = input.replace(" ", "").lowercase()

        // 1. Exponential equation: e.g. "2^x = 32", "2^(2x) = 32", "3^(x+1) = 27", "e^(2x) = 10"
        val expEqRegex = Regex("""^(\d+(?:\.\d+)?|e)\^\(?([^)=]+)\)?\s*=\s*(-?\d+(?:\.\d+)?)$""")
        val expMatch = expEqRegex.find(clean)
        if (expMatch != null) {
            val baseStr = expMatch.groupValues[1]
            val powerStr = expMatch.groupValues[2]
            val rhsVal = expMatch.groupValues[3].toDoubleOrNull()
                ?: return MathSolution(input, "Exponential Equations", "Invalid RHS value", emptyList(), isSuccess = false)

            val base = if (baseStr == "e") Math.E else baseStr.toDouble()
            if (base <= 0.0 || base == 1.0) {
                return MathSolution(input, "Exponential Equations", "Error: Base must be > 0 and ≠ 1", emptyList(), isSuccess = false, errorMessage = "Invalid exponential base")
            }
            if (rhsVal <= 0.0) {
                return MathSolution(input, "Exponential Equations", "No Real Solution (RHS ≤ 0)", listOf(
                    MathStep(1, "Range Check", "परिसर जांच", "For positive real base $baseStr, $baseStr^(...) is always > 0, so it cannot equal $rhsVal.", "धनात्मक आधार के लिए चरघातांकी मान हमेशा धनात्मक होता है।")
                ), isSuccess = false, errorMessage = "Exponential RHS must be positive")
            }

            // Solve linear exponent: a*x + b = ln(rhsVal) / ln(base)
            val (a, b) = parseLinearExponent(powerStr)
            if (a == 0.0) {
                return MathSolution(input, "Exponential Equations", "Invalid exponent expression", emptyList(), isSuccess = false)
            }
            val ratio = ln(rhsVal) / ln(base)
            val xVal = (ratio - b) / a
            val exponentEval = a * xVal + b

            val steps = listOf(
                MathStep(
                    stepNumber = 1,
                    titleEn = "Take Natural Logarithm (ln) of Both Sides",
                    titleHi = "दोनों पक्षों का प्राकृतिक लघुगणक (ln) लें",
                    detailEn = "ln($baseStr^($powerStr)) = ln($rhsVal)",
                    detailHi = "ln($baseStr^($powerStr)) = ln($rhsVal)",
                    formulaEn = "ln(aᵇ) = b · ln(a)",
                    formulaHi = "ln(aᵇ) = b · ln(a)"
                ),
                MathStep(
                    stepNumber = 2,
                    titleEn = "Apply Power Law to Isolate Exponent",
                    titleHi = "घात नियम से घातांक को अलग करें",
                    detailEn = "($powerStr) · ln($baseStr) = ln($rhsVal) => $powerStr = ${df.format(ln(rhsVal))} / ${df.format(ln(base))} = ${df.format(ratio)}",
                    detailHi = "($powerStr) = ${df.format(ratio)}"
                ),
                MathStep(
                    stepNumber = 3,
                    titleEn = "Solve Linear Equation for x",
                    titleHi = "x का मान ज्ञात करें",
                    detailEn = if (a == 1.0 && b == 0.0) {
                        "x = ${df.format(xVal)}"
                    } else {
                        "${df.format(a)}x + (${df.format(b)}) = ${df.format(ratio)} => x = (${df.format(ratio)} - ${df.format(b)}) / ${df.format(a)} = ${df.format(xVal)}"
                    },
                    detailHi = "x = ${df.format(xVal)}",
                    expression = "x = ${df.format(xVal)}"
                )
            )

            return MathSolution(
                equation = input,
                category = "Exponential Equations",
                finalAnswer = "x = ${df.format(xVal)}",
                steps = steps,
                alternateSteps = listOf(
                    MathStep(1, "Change of Base Direct Logarithm", "सीधा आधार परिवर्तन विधि", "$powerStr = log_{$baseStr}($rhsVal) = ${df.format(ratio)} => x = ${df.format(xVal)}", "$powerStr = log_{$baseStr}($rhsVal) => x = ${df.format(xVal)}")
                ),
                alternateMethodNameEn = "Direct Base Logarithm",
                alternateMethodNameHi = "प्रत्यक्ष आधार लघुगणक विधि",
                verificationProof = "Proof: $baseStr^(${df.format(exponentEval)}) = ${df.format(base.pow(exponentEval))} ≈ $rhsVal (LHS = RHS Proven / सत्यापित)",
                isSuccess = true
            )
        }

        // 2. Binary Log: log2(x)
        if (clean.startsWith("log2(") && clean.endsWith(")")) {
            val inner = clean.substringAfter("log2(").substringBeforeLast(")")
            val arg = parseNumericArg(inner)
                ?: return MathSolution(input, "Logarithms - Base 2", "Invalid argument '$inner'", emptyList(), isSuccess = false)
            if (arg <= 0.0) {
                return MathSolution(input, "Logarithms - Base 2", "Undefined (argument ≤ 0)", listOf(
                    MathStep(1, "Domain Error", "प्रांत त्रुटि", "Logarithm is only defined for positive real numbers (x > 0).", "लघुगणक केवल धनात्मक वास्तविक संख्याओं (x > 0) के लिए परिभाषित है।")
                ), isSuccess = false, errorMessage = "Logarithm argument must be positive")
            }
            val res = ln(arg) / ln(2.0)
            val steps = listOf(
                MathStep(
                    stepNumber = 1,
                    titleEn = "Binary Logarithm (Base 2)",
                    titleHi = "द्वि-आधारी लघुगणक (आधार 2)",
                    detailEn = "Find power y such that 2ʸ = ${df.format(arg)}",
                    detailHi = "ऐसी घात y ज्ञात करें कि 2ʸ = ${df.format(arg)} हो",
                    formulaEn = "log₂(x) = ln(x) / ln(2)",
                    formulaHi = "log₂(x) = ln(x) / ln(2)"
                ),
                MathStep(
                    stepNumber = 2,
                    titleEn = "Change of Base Evaluation",
                    titleHi = "आधार परिवर्तन द्वारा मूल्यांकन",
                    detailEn = "log₂($inner) = ln(${df.format(arg)}) / ln(2) = ${df.format(ln(arg))} / ${df.format(ln(2.0))} = ${df.format(res)}",
                    detailHi = "मान = ${df.format(res)}",
                    expression = "= ${df.format(res)}"
                )
            )
            return MathSolution(
                equation = input,
                category = "Logarithms - Base 2",
                finalAnswer = df.format(res),
                steps = steps,
                verificationProof = "Proof: 2^(${df.format(res)}) = ${df.format(arg)} (Proven / सत्यापित)",
                isSuccess = true
            )
        }

        // 3. Natural Log: ln(x)
        if (clean.startsWith("ln(") && clean.endsWith(")")) {
            val inner = clean.substringAfter("ln(").substringBeforeLast(")")
            val arg = parseNumericArg(inner)
                ?: return MathSolution(input, "Logarithms - Natural (ln)", "Invalid argument '$inner'", emptyList(), isSuccess = false)
            if (arg <= 0.0) {
                return MathSolution(input, "Logarithms - Natural (ln)", "Undefined (argument ≤ 0)", listOf(
                    MathStep(1, "Domain Error", "प्रांत त्रुटि", "Natural logarithm ln(x) requires x > 0.", "प्राकृतिक लघुगणक ln(x) के लिए x > 0 आवश्यक है।")
                ), isSuccess = false, errorMessage = "Logarithm argument must be positive")
            }
            val res = ln(arg)
            val steps = listOf(
                MathStep(
                    stepNumber = 1,
                    titleEn = "Natural Logarithm (Base e ≈ 2.71828)",
                    titleHi = "प्राकृतिक लघुगणक (आधार e)",
                    detailEn = "ln(x) represents logₑ(x). Power y such that eʸ = $inner",
                    detailHi = "eʸ = $inner के लिए घात y ज्ञात करें",
                    formulaEn = "ln(eʸ) = y",
                    formulaHi = "ln(eʸ) = y"
                ),
                MathStep(
                    stepNumber = 2,
                    titleEn = "Evaluate Value",
                    titleHi = "मान की गणना",
                    detailEn = "ln($inner) = ${df.format(res)}",
                    detailHi = "ln($inner) = ${df.format(res)}",
                    expression = "= ${df.format(res)}"
                )
            )
            return MathSolution(
                equation = input,
                category = "Logarithms - Natural (ln)",
                finalAnswer = df.format(res),
                steps = steps,
                verificationProof = "Proof: e^(${df.format(res)}) = $inner (Proven / सत्यापित)",
                isSuccess = true
            )
        }

        // 4. Common Log: log(x) (Base 10)
        if (clean.startsWith("log(") && clean.endsWith(")")) {
            val inner = clean.substringAfter("log(").substringBeforeLast(")")
            val arg = parseNumericArg(inner)
                ?: return MathSolution(input, "Logarithms - Base 10", "Invalid argument '$inner'", emptyList(), isSuccess = false)
            if (arg <= 0.0) {
                return MathSolution(input, "Logarithms - Base 10", "Undefined (argument ≤ 0)", listOf(
                    MathStep(1, "Domain Error", "प्रांत त्रुटि", "Common logarithm log₁₀(x) requires x > 0.", "सामान्य लघुगणक log₁₀(x) के लिए x > 0 आवश्यक है।")
                ), isSuccess = false, errorMessage = "Logarithm argument must be positive")
            }
            val res = log10(arg)
            val steps = listOf(
                MathStep(
                    stepNumber = 1,
                    titleEn = "Common Logarithm (Base 10)",
                    titleHi = "सामान्य लघुगणक (आधार 10)",
                    detailEn = "Find power y such that 10ʸ = ${df.format(arg)}",
                    detailHi = "10ʸ = ${df.format(arg)} के लिए घात y ज्ञात करें",
                    formulaEn = "log₁₀(x) = y <=> 10ʸ = x",
                    formulaHi = "log₁₀(x) = y <=> 10ʸ = x"
                ),
                MathStep(
                    stepNumber = 2,
                    titleEn = "Compute Value",
                    titleHi = "मान की गणना",
                    detailEn = "log₁₀($inner) = ${df.format(res)}",
                    detailHi = "log₁₀($inner) = ${df.format(res)}",
                    expression = "= ${df.format(res)}"
                )
            )
            return MathSolution(
                equation = input,
                category = "Logarithms - Base 10",
                finalAnswer = df.format(res),
                steps = steps,
                verificationProof = "Proof: 10^(${df.format(res)}) = ${df.format(arg)} (Proven / सत्यापित)",
                isSuccess = true
            )
        }

        return MathSolution(input, "Logarithms", "Unrecognized log format", emptyList(), isSuccess = false)
    }

    private fun parseLinearExponent(powerStr: String): Pair<Double, Double> {
        var s = powerStr.replace("*", "")
        if (!s.startsWith("+") && !s.startsWith("-")) s = "+$s"
        val regex = Regex("""([+-]?\d*(?:\.\d+)?x|[+-]?\d+(?:\.\d+)?)""")
        var a = 0.0
        var b = 0.0
        for (m in regex.findAll(s)) {
            val t = m.value
            if (t.isEmpty()) continue
            if (t.contains("x")) {
                val cStr = t.replace("x", "")
                a += when (cStr) {
                    "", "+" -> 1.0
                    "-" -> -1.0
                    else -> cStr.toDoubleOrNull() ?: 1.0
                }
            } else {
                b += t.toDoubleOrNull() ?: 0.0
            }
        }
        return Pair(a, b)
    }

    private fun parseNumericArg(inner: String): Double? {
        if (inner == "e") return Math.E
        if (inner == "pi" || inner == "π") return Math.PI
        if (inner.contains("^")) {
            val parts = inner.split("^")
            if (parts.size == 2) {
                val base = if (parts[0] == "e") Math.E else parts[0].toDoubleOrNull()
                val exp = parts[1].toDoubleOrNull()
                if (base != null && exp != null) return base.pow(exp)
            }
        }
        inner.toDoubleOrNull()?.let { return it }
        val arith = ArithmeticSolver.solve(inner)
        return if (arith.isSuccess) arith.finalAnswer.toDoubleOrNull() else null
    }
}
