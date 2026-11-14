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

        return when {
            // 1. Quadratic Equation
            orig.contains("x^2") || orig.contains("x²") || category.contains("Algebra", ignoreCase = true) || category.contains("द्विघात", ignoreCase = true) -> {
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

            // 2. Systems of Linear Equations
            orig.contains(",") || orig.contains(";") || orig.contains("and") || category.contains("Linear Systems", ignoreCase = true) -> {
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

            // 3. Derivatives / Calculus
            orig.contains("d/dx") || orig.contains("derivative") || category.contains("Calculus", ignoreCase = true) -> {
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
            orig.contains("int") || orig.contains("∫") || category.contains("समाकलन", ignoreCase = true) -> {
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

            // 5. Trigonometry
            orig.contains("sin") || orig.contains("cos") || orig.contains("tan") || orig.contains("sec") -> {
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

            // 6. Logarithms
            orig.contains("log") || orig.contains("ln") -> {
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

            // 7. Matrix Determinants
            orig.contains("det") || orig.contains("[") || orig.contains("matrix") -> {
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

            // Default Arithmetic & Percentage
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
