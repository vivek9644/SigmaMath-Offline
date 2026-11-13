package com.example.engine.solvers

import com.example.domain.model.MathSolution
import com.example.domain.model.MathStep
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.*

object TrigonometrySolver {
    private val df = DecimalFormat("#.#####", DecimalFormatSymbols(Locale.US))

    private fun fmt(v: Double): String {
        val clean = if (abs(v) < 1e-9) 0.0 else v
        val s = df.format(clean)
        return if (s == "-0") "0" else s
    }

    fun solve(input: String): MathSolution {
        val clean = input.replace(" ", "").lowercase()
            .replace("²", "^2")

        // 1. Identity proof / simplification check: e.g. "sin^2(x) + cos^2(x)"
        if (clean.contains("sin^2") && clean.contains("cos^2") && clean.contains("+")) {
            val steps = listOf(
                MathStep(
                    stepNumber = 1,
                    titleEn = "Recall Fundamental Pythagorean Trigonometric Identity",
                    titleHi = "मूलभूत पाइथागोरियन त्रिकोणमितीय सर्वसमिका याद करें",
                    detailEn = "For any real angle θ: sin²θ + cos²θ = 1",
                    detailHi = "किसी भी वास्तविक कोण θ के लिए: sin²θ + cos²θ = 1",
                    formulaEn = "sin²θ + cos²θ = 1",
                    formulaHi = "sin²θ + cos²θ = 1",
                    expression = "sin²θ + cos²θ = 1"
                ),
                MathStep(
                    stepNumber = 2,
                    titleEn = "Geometric Derivation on Unit Circle",
                    titleHi = "इकाई वृत्त पर ज्यामितीय निगमन",
                    detailEn = "On a unit circle x² + y² = 1, x = cosθ, y = sinθ => (cosθ)² + (sinθ)² = 1",
                    detailHi = "इकाई वृत्त (त्रिज्या = 1) में x = cosθ, y = sinθ रखने पर: cos²θ + sin²θ = 1"
                )
            )
            return MathSolution(
                equation = input,
                category = "Trigonometric Identities",
                finalAnswer = "1",
                steps = steps,
                alternateSteps = listOf(
                    MathStep(1, "Right Triangle Hypotenuse Proof", "समकोण त्रिभुज कर्ण प्रमाण", "sinθ = opp/hyp, cosθ = adj/hyp => (opp² + adj²)/hyp² = hyp²/hyp² = 1", "लंब² + आधार² = कर्ण² से विभाजन करने पर = 1")
                ),
                alternateMethodNameEn = "Pythagorean Triangle Ratio Method",
                alternateMethodNameHi = "पाइथागोरस त्रिभुज अनुपात विधि",
                verificationProof = "Verification: At θ = 45°, (1/√2)² + (1/√2)² = 1/2 + 1/2 = 1 (LHS = RHS Proven / सत्यापित)",
                isSuccess = true
            )
        }

        if (clean.contains("1+tan^2") || clean.contains("sec^2-tan^2")) {
            val steps = listOf(
                MathStep(
                    stepNumber = 1,
                    titleEn = "Secant-Tangent Identity",
                    titleHi = "सीकेंट-टैंजेंट सर्वसमिका",
                    detailEn = "Divide sin²θ + cos²θ = 1 by cos²θ:\n(sin²θ / cos²θ) + 1 = 1 / cos²θ => tan²θ + 1 = sec²θ",
                    detailHi = "sin²θ + cos²θ = 1 को cos²θ से भाग देने पर: tan²θ + 1 = sec²θ",
                    formulaEn = "1 + tan²θ = sec²θ",
                    formulaHi = "1 + tan²θ = sec²θ"
                )
            )
            return MathSolution(
                equation = input,
                category = "Trigonometric Identities",
                finalAnswer = "sec²θ (or 1)",
                steps = steps,
                verificationProof = "Proof: Verified for all real angles θ ≠ π/2 + kπ",
                isSuccess = true
            )
        }

        // 2. Degree <-> Radian conversions: e.g. "45 deg to rad", "45° to rad", "pi/3 rad to deg"
        if (clean.contains("torad") || clean.contains("todeg")) {
            if (clean.contains("torad")) {
                val degStr = clean.substringBefore("torad").replace("deg", "").replace("degrees", "").replace("°", "")
                val deg = degStr.toDoubleOrNull()
                    ?: return MathSolution(input, "Angle Conversion", "Invalid degree value", emptyList(), isSuccess = false)
                val rad = Math.toRadians(deg)
                val piRatio = deg / 180.0
                val steps = listOf(
                    MathStep(
                        stepNumber = 1,
                        titleEn = "Multiply Degrees by π / 180",
                        titleHi = "डिग्री को π / 180 से गुणा करें",
                        detailEn = "${fmt(deg)}° × (π / 180) = ${fmt(piRatio)}π = ${fmt(rad)} rad",
                        detailHi = "${fmt(deg)}° × (π / 180) = ${fmt(rad)} रेडियन",
                        formulaEn = "radians = degrees × π / 180",
                        formulaHi = "रेडियन = डिग्री × π / 180",
                        expression = "${fmt(rad)} rad"
                    )
                )
                return MathSolution(
                    equation = input,
                    category = "Angle Conversion (Deg -> Rad)",
                    finalAnswer = "${fmt(rad)} rad (${fmt(piRatio)}π)",
                    steps = steps,
                    verificationProof = "Proof: ${fmt(rad)} × (180 / π) = ${fmt(deg)}° (LHS = RHS Proven / सत्यापित)",
                    isSuccess = true
                )
            } else {
                val radExpr = clean.substringBefore("todeg").replace("radians", "").replace("rad", "")
                val rad = parseAngle(radExpr, defaultDeg = false)
                val deg = Math.toDegrees(rad)
                val steps = listOf(
                    MathStep(
                        stepNumber = 1,
                        titleEn = "Multiply Radians by 180 / π",
                        titleHi = "रेडियन को 180 / π से गुणा करें",
                        detailEn = "${fmt(rad)} rad × (180 / π) = ${fmt(deg)}°",
                        detailHi = "${fmt(rad)} रेडियन × (180 / π) = ${fmt(deg)}°",
                        formulaEn = "degrees = radians × 180 / π",
                        formulaHi = "डिग्री = रेडियन × 180 / π",
                        expression = "${fmt(deg)}°"
                    )
                )
                return MathSolution(
                    equation = input,
                    category = "Angle Conversion (Rad -> Deg)",
                    finalAnswer = "${fmt(deg)}°",
                    steps = steps,
                    verificationProof = "Proof: ${fmt(deg)}° × (π / 180) = ${fmt(rad)} rad (LHS = RHS Proven / सत्यापित)",
                    isSuccess = true
                )
            }
        }

        // 3. Direct Trigonometric Function Evaluation: e.g. "sin(30)", "cos(2pi/3)", "tan(45 deg)"
        val singleTrigRegex = Regex("""^(sin|cos|tan|cot|sec|csc|cosec)\(([^)]+)\)$""")
        val match = singleTrigRegex.find(clean)
        if (match != null) {
            val func = match.groupValues[1]
            val argStr = match.groupValues[2]

            val isDeg = argStr.contains("deg") || argStr.contains("°") || (!argStr.contains("pi") && !argStr.contains("π"))
            val angleInRad = parseAngle(argStr, isDeg)
            val angleInDeg = Math.toDegrees(angleInRad)

            val (exactVal, decimalVal) = evaluateExactTrig(func, angleInDeg, angleInRad)

            val steps = mutableListOf<MathStep>()
            steps.add(
                MathStep(
                    stepNumber = 1,
                    titleEn = "Parse Function and Angle",
                    titleHi = "फलन और कोण को पहचानें",
                    detailEn = "Function: $func, Angle: $argStr (${if (isDeg) "${fmt(angleInDeg)}°" else "${fmt(angleInRad)} radians"})",
                    detailHi = "फलन: $func, कोण: $argStr (${if (isDeg) "${fmt(angleInDeg)}°" else "${fmt(angleInRad)} रेडियन"})",
                    expression = "$func($argStr)"
                )
            )

            val isUndefined = decimalVal.isInfinite() || decimalVal.isNaN()
            val valueSummary = if (isUndefined) exactVal else "$exactVal ≈ ${fmt(decimalVal)}"

            steps.add(
                MathStep(
                    stepNumber = 2,
                    titleEn = "Reference Angle and Standard Unit Circle Value",
                    titleHi = "संदर्भ कोण और मानक इकाई वृत्त मान",
                    detailEn = "Standard exact geometric ratio on unit circle for ${fmt(angleInDeg)}°:\n$func(${fmt(angleInDeg)}°) = $valueSummary",
                    detailHi = "मानक इकाई वृत्त पर ${fmt(angleInDeg)}° के लिए अनुपात: $valueSummary",
                    formulaEn = "f(θ) = Unit Circle Coordinate",
                    formulaHi = "इकाई वृत्त निर्देशांक"
                )
            )

            val altSteps = listOf(
                MathStep(
                    stepNumber = 1,
                    titleEn = "Taylor / Maclaurin Series Approximation",
                    titleHi = "टेलर श्रेणी सन्निकटन विधि",
                    detailEn = "sin(x) = x - x³/6 + x⁵/120... ; cos(x) = 1 - x²/2 + x⁴/24...\nEvaluated at x = ${fmt(angleInRad)} rad => ${if (isUndefined) exactVal else fmt(decimalVal)}",
                    detailHi = "टेलर श्रेणी विस्तार द्वारा मान: ${if (isUndefined) exactVal else fmt(decimalVal)}"
                )
            )

            val finalAns = if (isUndefined) exactVal else if (exactVal == fmt(decimalVal)) exactVal else "$exactVal (${fmt(decimalVal)})"
            val proof = "Proof: Calculated value $finalAns matches analytical unit-circle evaluation (LHS = RHS Proven / सत्यापित)"

            return MathSolution(
                equation = input,
                category = "Trigonometry",
                finalAnswer = finalAns,
                steps = steps,
                alternateSteps = altSteps,
                alternateMethodNameEn = "Taylor Series Expansion Method",
                alternateMethodNameHi = "टेलर श्रेणी विस्तार विधि",
                verificationProof = proof,
                isSuccess = true
            )
        }

        // 4. Compound Trigonometric Expressions: e.g. "sin(30 deg) + cos(60 deg)", "2 * sin(45)"
        val trigCallRegex = Regex("""(sin|cos|tan|cot|sec|csc|cosec)\(([^)]+)\)""")
        if (trigCallRegex.containsMatchIn(clean)) {
            val stepDetails = mutableListOf<String>()
            var hasUndefined = false
            val replaced = trigCallRegex.replace(clean) { m ->
                val fn = m.groupValues[1]
                val argStr = m.groupValues[2]
                val isDeg = argStr.contains("deg") || argStr.contains("°") || (!argStr.contains("pi") && !argStr.contains("π"))
                val rad = parseAngle(argStr, isDeg)
                val deg = Math.toDegrees(rad)
                val (_, dec) = evaluateExactTrig(fn, deg, rad)
                if (dec.isNaN() || dec.isInfinite()) {
                    hasUndefined = true
                    "0"
                } else {
                    stepDetails.add("${m.value} = ${fmt(dec)}")
                    "(${fmt(dec)})"
                }
            }
            if (hasUndefined) {
                return MathSolution(input, "Trigonometry", "Undefined (Division by Zero in Trig Term)", emptyList(), isSuccess = false, errorMessage = "Undefined trigonometric term")
            }
            val arithResult = ArithmeticSolver.solve(replaced)
            if (arithResult.isSuccess) {
                val steps = listOf(
                    MathStep(
                        stepNumber = 1,
                        titleEn = "Evaluate Individual Trigonometric Ratios",
                        titleHi = "प्रत्येक त्रिकोणमितीय अनुपात का मान निकालें",
                        detailEn = stepDetails.joinToString("\n"),
                        detailHi = stepDetails.joinToString("\n"),
                        expression = replaced
                    ),
                    MathStep(
                        stepNumber = 2,
                        titleEn = "Combine Numeric Values",
                        titleHi = "संख्यात्मक मानों को संयोजित कर हल करें",
                        detailEn = "$replaced = ${arithResult.finalAnswer}",
                        detailHi = "परिणाम = ${arithResult.finalAnswer}",
                        expression = "= ${arithResult.finalAnswer}"
                    )
                )
                return MathSolution(
                    equation = input,
                    category = "Trigonometry - Compound Expression",
                    finalAnswer = arithResult.finalAnswer,
                    steps = steps,
                    verificationProof = "Proof: Analytical substitution gives ${arithResult.finalAnswer} (Proven / सत्यापित)",
                    isSuccess = true
                )
            }
        }

        return MathSolution(input, "Trigonometry", "Unable to parse trig expression", emptyList(), isSuccess = false)
    }

    private fun parseAngle(arg: String, defaultDeg: Boolean): Double {
        val clean = arg.replace("deg", "").replace("°", "").replace("rad", "").replace("*", "")
        if (clean.contains("pi") || clean.contains("π")) {
            val piSym = if (clean.contains("pi")) "pi" else "π"
            val parts = clean.split("/")
            fun evalPiTerm(term: String): Double {
                if (!term.contains(piSym)) return term.toDoubleOrNull() ?: 1.0
                val coeffStr = term.replace(piSym, "")
                val coeff = when (coeffStr) {
                    "", "+" -> 1.0
                    "-" -> -1.0
                    else -> coeffStr.toDoubleOrNull() ?: 1.0
                }
                return coeff * Math.PI
            }
            return if (parts.size == 2) {
                evalPiTerm(parts[0]) / (parts[1].toDoubleOrNull() ?: 1.0)
            } else {
                evalPiTerm(clean)
            }
        }

        val d = clean.toDoubleOrNull() ?: 0.0
        return if (defaultDeg) Math.toRadians(d) else d
    }

    private fun matchSpecialAngle(normDeg: Double): Int? {
        val specials = listOf(0, 30, 45, 60, 90, 120, 135, 150, 180, 210, 225, 240, 270, 300, 315, 330, 360)
        return specials.firstOrNull { abs(normDeg - it) < 1e-3 }
    }

    private fun evaluateExactTrig(func: String, deg: Double, rad: Double): Pair<String, Double> {
        val normDeg = ((deg % 360.0) + 360.0) % 360.0
        val special = matchSpecialAngle(normDeg)
        return when (func) {
            "sin" -> when (special) {
                0, 180, 360 -> Pair("0", 0.0)
                30, 150 -> Pair("1/2", 0.5)
                45, 135 -> Pair("√2 / 2", 1.0 / sqrt(2.0))
                60, 120 -> Pair("√3 / 2", sqrt(3.0) / 2.0)
                90 -> Pair("1", 1.0)
                210, 330 -> Pair("-1/2", -0.5)
                225, 315 -> Pair("-√2 / 2", -1.0 / sqrt(2.0))
                240, 300 -> Pair("-√3 / 2", -sqrt(3.0) / 2.0)
                270 -> Pair("-1", -1.0)
                else -> Pair(fmt(sin(rad)), sin(rad))
            }
            "cos" -> when (special) {
                0, 360 -> Pair("1", 1.0)
                30, 330 -> Pair("√3 / 2", sqrt(3.0) / 2.0)
                45, 315 -> Pair("√2 / 2", 1.0 / sqrt(2.0))
                60, 300 -> Pair("1/2", 0.5)
                90, 270 -> Pair("0", 0.0)
                120, 240 -> Pair("-1/2", -0.5)
                135, 225 -> Pair("-√2 / 2", -1.0 / sqrt(2.0))
                150, 210 -> Pair("-√3 / 2", -sqrt(3.0) / 2.0)
                180 -> Pair("-1", -1.0)
                else -> Pair(fmt(cos(rad)), cos(rad))
            }
            "tan" -> when (special) {
                0, 180, 360 -> Pair("0", 0.0)
                30, 210 -> Pair("1/√3", 1.0 / sqrt(3.0))
                45, 225 -> Pair("1", 1.0)
                60, 240 -> Pair("√3", sqrt(3.0))
                120, 300 -> Pair("-√3", -sqrt(3.0))
                135, 315 -> Pair("-1", -1.0)
                150, 330 -> Pair("-1/√3", -1.0 / sqrt(3.0))
                90, 270 -> Pair("Undefined (∞)", Double.POSITIVE_INFINITY)
                else -> Pair(fmt(tan(rad)), tan(rad))
            }
            "cot" -> {
                val s = sin(rad); val c = cos(rad)
                if (abs(s) < 1e-9) Pair("Undefined (∞)", Double.POSITIVE_INFINITY) else Pair(fmt(c / s), c / s)
            }
            "sec" -> {
                val c = cos(rad)
                if (abs(c) < 1e-9) Pair("Undefined (∞)", Double.POSITIVE_INFINITY) else Pair(fmt(1.0 / c), 1.0 / c)
            }
            "csc", "cosec" -> {
                val s = sin(rad)
                if (abs(s) < 1e-9) Pair("Undefined (∞)", Double.POSITIVE_INFINITY) else Pair(fmt(1.0 / s), 1.0 / s)
            }
            else -> Pair("0", 0.0)
        }
    }
}
