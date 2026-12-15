package com.sigmamath.solver.data.engine

import kotlin.random.Random

data class PracticeProblem(
    val problemText: String,
    val hint: String,
    val difficulty: String = "Medium"
)

object PracticeProblemGenerator {

    /**
     * Generates a similar mathematical practice problem based on the original problem and category.
     */
    fun generateSimilar(originalProblem: String, category: String, isHindi: Boolean): PracticeProblem {
        val orig = originalProblem.lowercase()

        val cat = category.lowercase()
        val hasMatrixSyntax = orig.contains("det") || orig.contains("inv(") || orig.contains("trace(") ||
            orig.contains("transpose") || orig.contains("rref") ||
            (orig.contains("[") && orig.contains(";")) ||
            orig.contains("matrix") || cat.contains("matri") || cat.contains("आव्यूह")
        val hasCombinatoricsSyntax = Regex("""\b(ncr|npr)\b|\d+!""").containsMatchIn(orig) ||
            cat.contains("combinat") || cat.contains("क्रमचय")
        val hasDerivativeSyntax = orig.contains("d/dx") || orig.contains("d²/dx²") ||
            orig.contains("d^2/dx^2") || orig.contains("∂/∂") ||
            orig.contains("derivative") || cat.contains("derivative") || cat.contains("अवकलन")
        val hasIntegralSyntax = orig.contains("∫") || orig.contains("integrate") ||
            Regex("""\bint\b""").containsMatchIn(orig) ||
            cat.contains("integral") || cat.contains("समाकलन")
        val hasLogSyntax = Regex("""\b(log\d*|ln)\b""").containsMatchIn(orig) ||
            cat.contains("log") || cat.contains("लघुगणक")
        val hasTrigSyntax = Regex("""\b(sin|cos|tan|sec|csc|cot|asin|acos|atan)\b""").containsMatchIn(orig) ||
            cat.contains("trig") || cat.contains("त्रिकोणमिति")
        val equalsCount = orig.count { it == '=' }
        val isTrueLinearSystem = cat.contains("linear system") || cat.contains("युग्म") ||
            (equalsCount >= 2 && (orig.contains(",") || orig.contains(";") || orig.contains(" and ") || orig.contains("\n")))

        return when {
            // 1. Matrix Operations (must precede comma-separated system check)
            hasMatrixSyntax -> {
                val a = Random.nextInt(1, 7)
                val b = Random.nextInt(1, 7)
                val c = Random.nextInt(1, 7)
                val d = Random.nextInt(1, 7)
                val eq = "det([$a, $b; $c, $d])"
                PracticeProblem(
                    problemText = eq,
                    hint = if (isHindi) "संकेत: सारणिक का मान ad - bc होता है।"
                    else "Hint: Compute determinant via ad - bc.",
                    difficulty = "Linear Algebra"
                )
            }

            // 2. Combinatorics (nCr, nPr, factorial — must precede comma check)
            hasCombinatoricsSyntax -> {
                val n = Random.nextInt(5, 9)
                val r = Random.nextInt(2, minOf(4, n))
                val eq = if (orig.contains("npr")) "nPr($n, $r)" else "nCr($n, $r)"
                PracticeProblem(
                    problemText = eq,
                    hint = if (isHindi) "संकेत: nCr = n! / (r!(n - r)!) या nPr = n! / (n - r)! सूत्र लागू करें।"
                    else "Hint: Apply nCr = n! / (r!(n - r)!) or nPr = n! / (n - r)!.",
                    difficulty = "Combinatorics"
                )
            }

            // 3. Derivatives / Calculus
            hasDerivativeSyntax -> {
                val a = Random.nextInt(2, 6)
                val n = Random.nextInt(3, 6)
                val b = Random.nextInt(2, 8)
                val eq = "d/dx (${a}x^$n - ${b}x^2 + ${Random.nextInt(1, 9)}x - ${Random.nextInt(1, 10)})"
                PracticeProblem(
                    problemText = eq,
                    hint = if (isHindi) "संकेत: प्रत्येक पद पर अवकलन घात नियम d/dx [xⁿ] = n·xⁿ⁻¹ लागू करें।"
                    else "Hint: Apply the power rule d/dx [xⁿ] = n·xⁿ⁻¹ to each term.",
                    difficulty = "Calculus"
                )
            }

            // 4. Integrals
            hasIntegralSyntax || cat.contains("calculus") || cat.contains("कलन") -> {
                val a = Random.nextInt(2, 6)
                val b = Random.nextInt(2, 6)
                val eq = "int (${a}x^3 + ${b}x + ${Random.nextInt(1, 9)}) dx"
                PracticeProblem(
                    problemText = eq,
                    hint = if (isHindi) "संकेत: समाकलन घात नियम ∫ xⁿ dx = (xⁿ⁺¹) / (n + 1) + C का प्रयोग करें।"
                    else "Hint: Apply integration power rule ∫ xⁿ dx = (xⁿ⁺¹) / (n + 1) + C.",
                    difficulty = "Calculus"
                )
            }

            // 5. Logarithms (checked BEFORE generic '=' so log(x) = 2 stays in Logarithms!)
            hasLogSyntax -> {
                if (orig.contains("=")) {
                    val rhs = Random.nextInt(2, 5)
                    val eq = "log(x) = $rhs"
                    PracticeProblem(
                        problemText = eq,
                        hint = if (isHindi) "संकेत: log₁₀(x) = k का अर्थ x = 10ᵏ होता है।"
                        else "Hint: Rewrite log₁₀(x) = k in exponential form as x = 10ᵏ.",
                        difficulty = "Logarithms"
                    )
                } else {
                    val bases = listOf(2, 10)
                    val base = bases.random()
                    val power = Random.nextInt(2, 5)
                    val num = Math.pow(base.toDouble(), power.toDouble()).toInt()
                    val eq = "log$base($num)"
                    PracticeProblem(
                        problemText = eq,
                        hint = if (isHindi) "संकेत: log_b(b^k) = k नियम का प्रयोग करें।"
                        else "Hint: Use property log_b(b^k) = k.",
                        difficulty = "Easy"
                    )
                }
            }

            // 6. Trigonometry (checked BEFORE generic '=' so trig identities stay in Trigonometry!)
            hasTrigSyntax -> {
                val angles = listOf(30, 45, 60)
                val funcs = listOf("sin", "cos", "tan")
                val f1 = funcs.random()
                val a1 = angles.random()
                val f2 = funcs.random()
                val a2 = angles.random()
                val eq = "$f1($a1°) + $f2($a2°)"
                PracticeProblem(
                    problemText = eq,
                    hint = if (isHindi) "संकेत: मानक त्रिकोणमितीय सारणी से $f1($a1°) और $f2($a2°) के मान रखें।"
                    else "Hint: Substitute exact ratios from standard trigonometric table.",
                    difficulty = "Trig"
                )
            }

            // 7. Systems of Linear Equations (strictly requires system category or >= 2 equations)
            isTrueLinearSystem -> {
                val x = Random.nextInt(1, 6)
                val y = Random.nextInt(1, 6)
                val a1 = Random.nextInt(1, 4)
                val b1 = Random.nextInt(1, 4)
                val c1 = a1 * x + b1 * y
                val a2 = Random.nextInt(1, 4)
                val b2 = Random.nextInt(-3, 0)
                val c2 = a2 * x + b2 * y
                val b2Str = if (b2 == -1) "- y" else "- ${-b2}y"
                val eq = "${a1}x + ${b1}y = $c1, ${a2}x $b2Str = $c2"
                PracticeProblem(
                    problemText = eq,
                    hint = if (isHindi) "संकेत: क्रेमर नियम (Cramer's Rule) या विलोपन विधि (Elimination Method) का उपयोग करें।"
                    else "Hint: Use Cramer's Rule Δx/Δ or elimination method.",
                    difficulty = "Medium"
                )
            }

            // 8. Quadratic Equations
            orig.contains("x^2") || orig.contains("x²") || cat.contains("quadratic") || cat.contains("द्विघात") -> {
                val r1 = Random.nextInt(1, 6)
                val r2 = Random.nextInt(r1 + 1, 8)
                val b = -(r1 + r2)
                val c = r1 * r2
                val signB = if (b >= 0) "+ $b" else "- ${-b}"
                val signC = if (c >= 0) "+ $c" else "- ${-c}"
                val eq = "x² $signB x $signC = 0"
                PracticeProblem(
                    problemText = eq,
                    hint = if (isHindi) "संकेत: द्विघात सूत्र x = (-b ± √(b² - 4ac)) / 2a का प्रयोग करें।"
                    else "Hint: Use the quadratic formula x = (-b ± √(b² - 4ac)) / 2a.",
                    difficulty = "Standard"
                )
            }

            // 9. Percentages
            orig.contains("%") || orig.contains("percent") || orig.contains("प्रतिशत") -> {
                val pct = listOf(10, 15, 20, 25, 30, 40, 50, 75).random()
                val baseVal = Random.nextInt(2, 16) * 40
                val eq = "$pct% of $baseVal"
                PracticeProblem(
                    problemText = eq,
                    hint = if (isHindi) "संकेत: $pct% = $pct / 100 को $baseVal से गुणा करें।"
                    else "Hint: Multiply ($pct / 100) × $baseVal.",
                    difficulty = "Arithmetic"
                )
            }

            // 10. Fractions
            cat.contains("fraction") || cat.contains("भिन्न") || (orig.contains("/") && !orig.contains("=") && !orig.contains("d/dx")) -> {
                val d1 = listOf(2, 3, 4, 5, 6).random()
                val d2 = listOf(2, 3, 4, 5, 6).random()
                val n1 = Random.nextInt(1, d1 + 3)
                val n2 = Random.nextInt(1, d2 + 3)
                val eq = "$n1/$d1 + $n2/$d2"
                PracticeProblem(
                    problemText = eq,
                    hint = if (isHindi) "संकेत: हर ($d1 और $d2) का लघुत्तम समापवर्त्य (LCM) लेकर जोड़ें।"
                    else "Hint: Find a common denominator for $d1 and $d2, then add numerators.",
                    difficulty = "Arithmetic"
                )
            }

            // 11. Square Roots
            orig.contains("sqrt") || orig.contains("√") -> {
                val rootAns = Random.nextInt(4, 21)
                val sq = rootAns * rootAns
                val eq = "sqrt($sq)"
                PracticeProblem(
                    problemText = eq,
                    hint = if (isHindi) "संकेत: वह संख्या खोजें जिसका वर्ग $sq हो।"
                    else "Hint: Find the positive integer whose square is $sq.",
                    difficulty = "Arithmetic"
                )
            }

            // 12. Linear Equations (e.g., ax + b = c)
            orig.contains("=") || cat.contains("linear") || cat.contains("रैखिक") || cat.contains("algebra") || cat.contains("बीजगणित") -> {
                val xAns = Random.nextInt(2, 12)
                val coeff = Random.nextInt(2, 8)
                val offset = Random.nextInt(3, 18)
                val rhs = coeff * xAns + offset
                val eq = "${coeff}x + $offset = $rhs"
                PracticeProblem(
                    problemText = eq,
                    hint = if (isHindi) "संकेत: पहले दाएँ पक्ष से $offset घटाएँ, फिर x निकालने के लिए $coeff से भाग दें।"
                    else "Hint: Subtract $offset from both sides first, then divide by $coeff.",
                    difficulty = "Standard"
                )
            }

            // Default Arithmetic
            else -> {
                val n1 = Random.nextInt(12, 50)
                val n2 = Random.nextInt(3, 15)
                val n3 = Random.nextInt(10, 100)
                val eq = "$n1 * $n2 + $n3"
                PracticeProblem(
                    problemText = eq,
                    hint = if (isHindi) "संकेत: BODMAS नियम अनुसार पहले गुणा करें, फिर जोड़ें।"
                    else "Hint: Follow BODMAS order of operations.",
                    difficulty = "Arithmetic"
                )
            }
        }
    }
}
