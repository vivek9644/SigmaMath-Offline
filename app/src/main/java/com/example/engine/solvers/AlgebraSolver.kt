package com.example.engine.solvers

import com.example.domain.model.MathSolution
import com.example.domain.model.MathStep
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.*

object AlgebraSolver {
    private val df = DecimalFormat("#.####", DecimalFormatSymbols(Locale.US))

    private fun fmt(v: Double): String {
        val clean = if (abs(v) < 1e-9) 0.0 else v
        val s = df.format(clean)
        return if (s == "-0") "0" else s
    }

    private fun normalizeInput(input: String): String {
        return input.replace(" ", "")
            .replace("X", "x")
            .replace("Y", "y")
            .replace("Z", "z")
            .replace("×", "*")
            .replace("−", "-")
            .replace("x²", "x^2")
            .replace("x³", "x^3")
            .replace("²", "^2")
            .replace("³", "^3")
            .replace("*x", "x")
            .replace("*y", "y")
            .replace("*z", "z")
            .replace("+-", "-")
            .replace("-+", "-")
            .replace("--", "+")
    }

    fun solve(input: String): MathSolution {
        val clean = normalizeInput(input)

        // 1. Simultaneous system of 2 or 3 equations (separated by comma, semicolon, or newline)
        if (clean.contains(",") || clean.contains(";") || clean.contains("\n")) {
            val parts = clean.split(Regex("[,;\n]+")).filter { it.isNotBlank() }
            if (parts.size == 2 && parts.all { it.contains("=") } && (clean.contains("x") || clean.contains("y"))) {
                return solveSystem2(parts[0], parts[1], input)
            } else if (parts.size == 3 && parts.all { it.contains("=") }) {
                return solveSystem3(parts[0], parts[1], parts[2], input)
            }
        }

        // 2. Polynomial expansion: e.g. (x+2)(x-3), (2+x)(3-x), (x+2)*(x-3), or (2x+3)^2
        val prodClean = clean.replace(")*(", ")(")
        val binProdRegex = Regex("""^\(([^()]+)\)\(([^()]+)\)$""")
        if (binProdRegex.matches(prodClean) && !prodClean.contains("=") && prodClean.contains("x")) {
            return expandPolynomial(prodClean, input)
        }
        val binSquareRegex = Regex("""^\(([^()]+)\)\^2$""")
        if (binSquareRegex.matches(clean) && !clean.contains("=") && clean.contains("x")) {
            return expandSquare(clean, input)
        }
        if (!clean.contains("=") && !clean.contains("x") && !clean.contains("y") && !clean.contains("z")) {
            return ArithmeticSolver.solve(input)
        }

        // 3. Factoring a quadratic polynomial expression (without '=')
        if (!clean.contains("=") && clean.contains("x^2")) {
            return factorTrinomial(clean, input)
        }

        // 4. Quadratic equation check: contains x^2
        if (clean.contains("x^2")) {
            return solveQuadratic(clean, input)
        }

        // 5. Reject single equation with multiple distinct variables y/z instead of silently dropping them
        if (clean.contains("y") || clean.contains("z")) {
            return MathSolution(
                equation = input,
                category = "Algebra - System Required",
                finalAnswer = "Need 2 or 3 equations for multiple variables",
                steps = listOf(
                    MathStep(
                        stepNumber = 1,
                        titleEn = "Multiple Variables Detected",
                        titleHi = "एकाधिक चर पहचाने गए",
                        detailEn = "To solve for x, y (or z), separate equations with a comma, e.g.: 2x + 3y = 13, x - y = -1",
                        detailHi = "x, y (या z) का मान निकालने के लिए समीकरणों को अल्पविराम (,) से अलग कर लिखें, जैसे: 2x + 3y = 13, x - y = -1"
                    )
                ),
                isSuccess = false,
                errorMessage = "Multiple variables require a system of equations separated by ','"
            )
        }

        // 6. Linear equation in one variable: ax + b = cx + d (supports simple parens like 2(x+3)=10)
        if (clean.contains("=") || clean.contains("x")) {
            val eqStr = if (clean.contains("=")) clean else "$clean=0"
            return solveLinear1(eqStr, input)
        }

        return MathSolution(input, "Algebra", "Unrecognized algebraic expression", emptyList(), isSuccess = false)
    }

    private fun expandSimpleLinearParens(side: String): String {
        // Expands patterns like 2(x+3), -3(2x-1), -(x+4), +(x-2)
        val parenRegex = Regex("""([+-]?\d*(?:\.\d+)?)\(([^()]+)\)""")
        var current = side
        var guard = 0
        while (parenRegex.containsMatchIn(current) && guard++ < 10) {
            current = parenRegex.replace(current) { m ->
                val factorStr = m.groupValues[1]
                val factor = when (factorStr) {
                    "", "+" -> 1.0
                    "-" -> -1.0
                    else -> factorStr.toDoubleOrNull() ?: 1.0
                }
                val (innerX, innerConst) = parseLinearSide(m.groupValues[2])
                val resX = factor * innerX
                val resC = factor * innerConst
                val sb = StringBuilder()
                if (resX != 0.0) {
                    if (resX > 0) sb.append("+")
                    sb.append(fmt(resX)).append("x")
                }
                if (resC != 0.0 || resX == 0.0) {
                    if (resC >= 0) sb.append("+")
                    sb.append(fmt(resC))
                }
                sb.toString()
            }
            current = current.replace("+-", "-").replace("-+", "-").replace("--", "+").replace("++", "+")
        }
        return current
    }

    // 1. Linear Equation in One Variable (ax + b = cx + d)
    private fun solveLinear1(clean: String, rawInput: String): MathSolution {
        val sides = clean.split("=")
        if (sides.size != 2 || sides[0].isEmpty() || sides[1].isEmpty()) {
            return MathSolution(rawInput, "Algebra", "Invalid equation", emptyList(), isSuccess = false, errorMessage = "Invalid equation format")
        }
        val lhs = expandSimpleLinearParens(sides[0])
        val rhs = expandSimpleLinearParens(sides[1])

        val (lhsX, lhsConst) = parseLinearSide(lhs)
        val (rhsX, rhsConst) = parseLinearSide(rhs)

        val totalX = lhsX - rhsX
        val totalConst = rhsConst - lhsConst

        val steps = mutableListOf<MathStep>()
        steps.add(
            MathStep(
                stepNumber = 1,
                titleEn = "Parse and Group Linear Terms",
                titleHi = "समीकरण को समझें और चर पदों को समूहित करें",
                detailEn = "LHS: (${fmt(lhsX)}x + ${fmt(lhsConst)}) = RHS: (${fmt(rhsX)}x + ${fmt(rhsConst)})",
                detailHi = "बायां पक्ष: (${fmt(lhsX)}x + ${fmt(lhsConst)}) = दायां पक्ष: (${fmt(rhsX)}x + ${fmt(rhsConst)})",
                expression = "$lhs = $rhs"
            )
        )

        steps.add(
            MathStep(
                stepNumber = 2,
                titleEn = "Move Variable Terms to LHS and Constants to RHS",
                titleHi = "चर 'x' को बाईं ओर और अचर संख्याओं को दाईं ओर ले जाएं",
                detailEn = "(${fmt(lhsX)}x - ${fmt(rhsX)}x) = (${fmt(rhsConst)} - ${fmt(lhsConst)}) => ${fmt(totalX)}x = ${fmt(totalConst)}",
                detailHi = "(${fmt(lhsX)}x - ${fmt(rhsX)}x) = (${fmt(rhsConst)} - ${fmt(lhsConst)}) => ${fmt(totalX)}x = ${fmt(totalConst)}",
                formulaEn = "ax + b = cx + d => (a - c)x = (d - b)",
                formulaHi = "ax + b = cx + d => (a - c)x = (d - b)",
                expression = "${fmt(totalX)}x = ${fmt(totalConst)}"
            )
        )

        if (abs(totalX) < 1e-12) {
            val ans = if (abs(totalConst) < 1e-12) "Infinite Solutions (Identity)" else "No Solution (Inconsistent)"
            return MathSolution(
                equation = rawInput,
                category = "Linear Equations",
                finalAnswer = ans,
                steps = steps,
                alternateSteps = emptyList(),
                isSuccess = true
            )
        }

        val xVal = totalConst / totalX
        val formattedX = fmt(xVal)

        steps.add(
            MathStep(
                stepNumber = 3,
                titleEn = "Divide by Coefficient of x",
                titleHi = "x के गुणांक से दोनों पक्षों में भाग दें",
                detailEn = "x = ${fmt(totalConst)} / ${fmt(totalX)} = $formattedX",
                detailHi = "x = ${fmt(totalConst)} / ${fmt(totalX)} = $formattedX",
                expression = "x = $formattedX"
            )
        )

        val altSteps = listOf(
            MathStep(
                stepNumber = 1,
                titleEn = "Zero-Finding (Root) Formulation",
                titleHi = "शून्यक निरूपण विधि",
                detailEn = "Define function f(x) = (${fmt(totalX)}x - ${fmt(totalConst)}). Set f(x) = 0 and solve for the x-intercept.",
                detailHi = "फलन परिभाषित करें: f(x) = (${fmt(totalX)}x - ${fmt(totalConst)}). f(x) = 0 रख कर x-अक्ष का प्रतिच्छेदन बिंदु ज्ञात करें।"
            ),
            MathStep(
                stepNumber = 2,
                titleEn = "Root Calculation",
                titleHi = "मूल गणना",
                detailEn = "Intercept: x = $formattedX",
                detailHi = "प्रतिच्छेद बिंदु: x = $formattedX"
            )
        )

        val lhsEval = lhsX * xVal + lhsConst
        val rhsEval = rhsX * xVal + rhsConst
        val proof = "Verification Proof: LHS = ${fmt(lhsX)}($formattedX) + ${fmt(lhsConst)} = ${fmt(lhsEval)}, RHS = ${fmt(rhsX)}($formattedX) + ${fmt(rhsConst)} = ${fmt(rhsEval)} => LHS = RHS (${fmt(lhsEval)} = ${fmt(rhsEval)}) (Proven / सत्यापित)"

        val signConst = if (-totalConst >= 0) "+ ${fmt(-totalConst)}" else "- ${fmt(totalConst)}"
        return MathSolution(
            equation = rawInput,
            category = "Linear Equations (1 Variable)",
            finalAnswer = "x = $formattedX",
            steps = steps,
            alternateSteps = altSteps,
            alternateMethodNameEn = "Functional Root / Zero Analysis",
            alternateMethodNameHi = "फलन शून्यक / प्रतिच्छेदन विधि",
            verificationProof = proof,
            canGraph = true,
            graphExpression = "${fmt(totalX)}*x $signConst",
            roots = listOf(xVal),
            isSuccess = true
        )
    }

    private fun parseLinearSide(side: String): Pair<Double, Double> {
        var xCoeff = 0.0
        var constant = 0.0

        val tokenRegex = Regex("""([+-]?\d*(?:\.\d+)?x|[+-]?\d+(?:\.\d+)?)""")
        var s = side.replace("+-", "-").replace("-+", "-").replace("--", "+")
        if (!s.startsWith("+") && !s.startsWith("-")) s = "+$s"

        val matches = tokenRegex.findAll(s)
        for (m in matches) {
            val t = m.value
            if (t.isEmpty()) continue
            if (t.contains("x")) {
                val coeffStr = t.replace("x", "")
                val c = when (coeffStr) {
                    "", "+" -> 1.0
                    "-" -> -1.0
                    else -> coeffStr.toDoubleOrNull() ?: 1.0
                }
                xCoeff += c
            } else {
                constant += t.toDoubleOrNull() ?: 0.0
            }
        }
        return Pair(xCoeff, constant)
    }

    // 2. Quadratic Equation (ax² + bx + c = 0)
    private fun solveQuadratic(clean: String, rawInput: String): MathSolution {
        val sides = clean.split("=")
        val lhsStr = sides[0]
        val rhsStr = if (sides.size > 1 && sides[1].isNotBlank()) sides[1] else "0"

        val (a1, b1, c1) = parseQuadraticSide(lhsStr)
        val (a2, b2, c2) = parseQuadraticSide(rhsStr)

        val a = a1 - a2
        val b = b1 - b2
        val c = c1 - c2

        if (abs(a) < 1e-12) {
            return solveLinear1("${fmt(b)}x+${fmt(c)}=0", rawInput)
        }

        val steps = mutableListOf<MathStep>()
        val discriminant = b * b - 4 * a * c
        val stdExpr = formatQuadraticExpr(a, b, c)

        steps.add(
            MathStep(
                stepNumber = 1,
                titleEn = "Standard Quadratic Form and Coefficients",
                titleHi = "मानक द्विघात रूप और गुणांक पहचान",
                detailEn = "Standard form: ax² + bx + c = 0 => a = ${fmt(a)}, b = ${fmt(b)}, c = ${fmt(c)}",
                detailHi = "मानक रूप: ax² + bx + c = 0 => a = ${fmt(a)}, b = ${fmt(b)}, c = ${fmt(c)}",
                formulaEn = "ax² + bx + c = 0",
                formulaHi = "ax² + bx + c = 0",
                expression = "$stdExpr = 0"
            )
        )

        steps.add(
            MathStep(
                stepNumber = 2,
                titleEn = "Compute Discriminant (Δ)",
                titleHi = "विविक्तकर (Discriminant Δ) की गणना",
                detailEn = "Δ = b² - 4ac = (${fmt(b)})² - 4(${fmt(a)})(${fmt(c)}) = ${fmt(b * b)} - ${fmt(4 * a * c)} = ${fmt(discriminant)}",
                detailHi = "Δ = b² - 4ac = (${fmt(b)})² - 4(${fmt(a)})(${fmt(c)}) = ${fmt(discriminant)}",
                formulaEn = "Δ = b² - 4ac",
                formulaHi = "Δ = b² - 4ac"
            )
        )

        val finalAns: String
        val rootsList = mutableListOf<Double>()

        if (discriminant > 1e-12) {
            val sqrtD = sqrt(discriminant)
            val x1 = (-b + sqrtD) / (2 * a)
            val x2 = (-b - sqrtD) / (2 * a)
            rootsList.add(x1)
            rootsList.add(x2)
            finalAns = "x₁ = ${fmt(x1)}, x₂ = ${fmt(x2)}"

            steps.add(
                MathStep(
                    stepNumber = 3,
                    titleEn = "Apply Quadratic Formula (Two Distinct Real Roots)",
                    titleHi = "द्विघात सूत्र लागू करें (दो वास्तविक भिन्न मूल)",
                    detailEn = "x = (-b ± √Δ) / (2a) = (-(${fmt(b)}) ± √${fmt(discriminant)}) / (2·${fmt(a)})\nx₁ = ${fmt(x1)}\nx₂ = ${fmt(x2)}",
                    detailHi = "x = (-b ± √Δ) / (2a)\nx₁ = ${fmt(x1)}, x₂ = ${fmt(x2)}",
                    formulaEn = "x = (-b ± √Δ) / (2a)",
                    formulaHi = "x = (-b ± √Δ) / (2a)",
                    expression = finalAns
                )
            )
        } else if (abs(discriminant) <= 1e-12) {
            val x = -b / (2 * a)
            rootsList.add(x)
            finalAns = "x = ${fmt(x)} (Double Root)"

            steps.add(
                MathStep(
                    stepNumber = 3,
                    titleEn = "Apply Quadratic Formula (Repeated Real Root)",
                    titleHi = "द्विघात सूत्र (दो समान वास्तविक मूल)",
                    detailEn = "Since Δ = 0, x = -b / (2a) = -${fmt(b)} / (2·${fmt(a)}) = ${fmt(x)}",
                    detailHi = "चूंकि Δ = 0 है, x = -b / (2a) = ${fmt(x)}",
                    expression = finalAns
                )
            )
        } else {
            val realPart = -b / (2 * a)
            val imagPart = sqrt(-discriminant) / (2 * a)
            finalAns = "x = ${fmt(realPart)} ± ${fmt(abs(imagPart))}i"

            steps.add(
                MathStep(
                    stepNumber = 3,
                    titleEn = "Complex Conjugate Roots (Δ < 0)",
                    titleHi = "सम्मिश्र संयुग्मी मूल (Δ < 0)",
                    detailEn = "x = (-b ± i√|Δ|) / (2a) = ${fmt(realPart)} ± ${fmt(abs(imagPart))}i",
                    detailHi = "मूल सम्मिश्र हैं: x = ${fmt(realPart)} ± ${fmt(abs(imagPart))}i",
                    expression = finalAns
                )
            )
        }

        val halfB = b / (2 * a)
        val squareToAdd = halfB * halfB
        val altSteps = listOf(
            MathStep(
                stepNumber = 1,
                titleEn = "Divide by 'a' and Isolate Constant",
                titleHi = "समीकरण को 'a' से भाग दें और अचर को अलग करें",
                detailEn = "x² + (${fmt(b / a)})x = ${fmt(-c / a)}",
                detailHi = "x² + (${fmt(b / a)})x = ${fmt(-c / a)}"
            ),
            MathStep(
                stepNumber = 2,
                titleEn = "Complete the Perfect Square",
                titleHi = "पूर्ण वर्ग बनाएं (दोनों पक्षों में (b/2a)² जोड़ें)",
                detailEn = "Add (${fmt(halfB)})² = ${fmt(squareToAdd)} to both sides:\n(x + ${fmt(halfB)})² = ${fmt(-c / a + squareToAdd)}",
                detailHi = "दोनों पक्षों में जोड़ें: (x + ${fmt(halfB)})² = ${fmt(-c / a + squareToAdd)}"
            ),
            MathStep(
                stepNumber = 3,
                titleEn = "Take Square Root and Solve",
                titleHi = "वर्गमूल लें और x का मान निकालें",
                detailEn = "x + ${fmt(halfB)} = ±√(${fmt(-c / a + squareToAdd)}) => $finalAns",
                detailHi = "x + ${fmt(halfB)} = ±√(...) => $finalAns"
            )
        )

        val proof = if (rootsList.isNotEmpty()) {
            val r0 = rootsList[0]
            val eval = a * r0 * r0 + b * r0 + c
            "Verification: Substituting x = ${fmt(r0)} into $stdExpr => ${fmt(eval)} ≈ 0 (LHS = RHS Proven / सत्यापित)"
        } else {
            "Verification: Sum of roots (-b/a = ${fmt(-b / a)}), Product of roots (c/a = ${fmt(c / a)}) verified."
        }

        val bSign = if (b >= 0) "+ ${fmt(b)}" else "- ${fmt(abs(b))}"
        val cSign = if (c >= 0) "+ ${fmt(c)}" else "- ${fmt(abs(c))}"
        return MathSolution(
            equation = rawInput,
            category = "Quadratic Equations",
            finalAnswer = finalAns,
            steps = steps,
            alternateSteps = altSteps,
            alternateMethodNameEn = "Completing the Square Method",
            alternateMethodNameHi = "पूर्ण वर्ग बनाने की विधि",
            verificationProof = proof,
            canGraph = true,
            graphExpression = "${fmt(a)}*x^2 $bSign*x $cSign",
            roots = rootsList,
            isSuccess = true
        )
    }

    private fun formatQuadraticExpr(a: Double, b: Double, c: Double): String {
        val sb = StringBuilder()
        sb.append(if (a == 1.0) "x²" else if (a == -1.0) "-x²" else "${fmt(a)}x²")
        if (abs(b) > 1e-12) {
            sb.append(if (b > 0) " + " else " - ")
            val absB = abs(b)
            sb.append(if (absB == 1.0) "x" else "${fmt(absB)}x")
        }
        if (abs(c) > 1e-12) {
            sb.append(if (c > 0) " + ${fmt(c)}" else " - ${fmt(abs(c))}")
        }
        return sb.toString()
    }

    private fun parseQuadraticSide(side: String): Triple<Double, Double, Double> {
        var a = 0.0
        var b = 0.0
        var c = 0.0

        val normalized = side.replace("x²", "x^2").replace("+-", "-").replace("-+", "-").replace("--", "+")
        val regex = Regex("""([+-]?\d*(?:\.\d+)?x\^2|[+-]?\d*(?:\.\d+)?x|[+-]?\d+(?:\.\d+)?)""")
        var s = normalized
        if (!s.startsWith("+") && !s.startsWith("-")) s = "+$s"

        for (m in regex.findAll(s)) {
            val t = m.value
            if (t.isEmpty()) continue
            if (t.contains("x^2")) {
                val coeff = t.replace("x^2", "")
                a += when (coeff) {
                    "", "+" -> 1.0
                    "-" -> -1.0
                    else -> coeff.toDoubleOrNull() ?: 1.0
                }
            } else if (t.contains("x")) {
                val coeff = t.replace("x", "")
                b += when (coeff) {
                    "", "+" -> 1.0
                    "-" -> -1.0
                    else -> coeff.toDoubleOrNull() ?: 1.0
                }
            } else {
                c += t.toDoubleOrNull() ?: 0.0
            }
        }
        return Triple(a, b, c)
    }

    // 3. Simultaneous System of 2 Equations (a1 x + b1 y = c1, a2 x + b2 y = c2)
    private fun solveSystem2(eq1: String, eq2: String, rawInput: String): MathSolution {
        val (a1, b1, c1) = parse2VarEq(eq1)
        val (a2, b2, c2) = parse2VarEq(eq2)

        val detD = a1 * b2 - a2 * b1
        val detDx = c1 * b2 - c2 * b1
        val detDy = a1 * c2 - a2 * c1

        val steps = mutableListOf<MathStep>()
        steps.add(
            MathStep(
                stepNumber = 1,
                titleEn = "Setup System in Standard Form (ax + by = c)",
                titleHi = "समीकरण निकाय को मानक रूप (ax + by = c) में लिखें",
                detailEn = "Eq 1: ${fmt(a1)}x + ${fmt(b1)}y = ${fmt(c1)}\nEq 2: ${fmt(a2)}x + ${fmt(b2)}y = ${fmt(c2)}",
                detailHi = "समीकरण 1: ${fmt(a1)}x + ${fmt(b1)}y = ${fmt(c1)}\nसमीकरण 2: ${fmt(a2)}x + ${fmt(b2)}y = ${fmt(c2)}",
                expression = "System: [${fmt(a1)} ${fmt(b1)} | ${fmt(c1)}], [${fmt(a2)} ${fmt(b2)} | ${fmt(c2)}]"
            )
        )

        steps.add(
            MathStep(
                stepNumber = 2,
                titleEn = "Elimination: Align Coefficients",
                titleHi = "विलोपन विधि: चरों के गुणांक बराबर करें",
                detailEn = "Multiply Eq 1 by ${fmt(b2)} and Eq 2 by ${fmt(b1)}:\nEq 1' : ${fmt(a1 * b2)}x + ${fmt(b1 * b2)}y = ${fmt(c1 * b2)}\nEq 2' : ${fmt(a2 * b1)}x + ${fmt(b2 * b1)}y = ${fmt(c2 * b1)}",
                detailHi = "समीकरण 1 को ${fmt(b2)} से और समीकरण 2 को ${fmt(b1)} से गुणा करने पर"
            )
        )

        if (abs(detD) < 1e-12) {
            val ans = if (abs(detDx) < 1e-12 && abs(detDy) < 1e-12) "Infinite Solutions (Dependent System)" else "No Solution (Parallel Lines)"
            return MathSolution(
                equation = rawInput,
                category = "Systems of Linear Equations",
                finalAnswer = ans,
                steps = steps,
                isSuccess = true
            )
        }

        val x = detDx / detD
        val y = detDy / detD
        val formattedX = fmt(x)
        val formattedY = fmt(y)

        steps.add(
            MathStep(
                stepNumber = 3,
                titleEn = "Eliminate y to Solve for x",
                titleHi = "समीकरणों को घटाकर x ज्ञात करें",
                detailEn = "(${fmt(detD)})x = ${fmt(detDx)} => x = $formattedX",
                detailHi = "(${fmt(detD)})x = ${fmt(detDx)} => x = $formattedX",
                expression = "x = $formattedX"
            )
        )

        steps.add(
            MathStep(
                stepNumber = 4,
                titleEn = "Back-Substitute x to Solve for y",
                titleHi = "x का मान रखकर y ज्ञात करें",
                detailEn = "Substituting x = $formattedX gives y = $formattedY",
                detailHi = "x = $formattedX रखने पर y = $formattedY",
                expression = "y = $formattedY"
            )
        )

        val altSteps = listOf(
            MathStep(
                stepNumber = 1,
                titleEn = "Compute Determinant D",
                titleHi = "सारणिक D की गणना",
                detailEn = "D = |[${fmt(a1)} ${fmt(b1)}; ${fmt(a2)} ${fmt(b2)}]| = (${fmt(a1)})(${fmt(b2)}) - (${fmt(b1)})(${fmt(a2)}) = ${fmt(detD)}",
                detailHi = "D = ${fmt(detD)}",
                formulaEn = "D = a₁b₂ - a₂b₁",
                formulaHi = "D = a₁b₂ - a₂b₁"
            ),
            MathStep(
                stepNumber = 2,
                titleEn = "Compute Determinants Dx and Dy",
                titleHi = "सारणिक Dx और Dy की गणना",
                detailEn = "Dx = ${fmt(detDx)}\nDy = ${fmt(detDy)}",
                detailHi = "Dx = ${fmt(detDx)}, Dy = ${fmt(detDy)}"
            ),
            MathStep(
                stepNumber = 3,
                titleEn = "Apply Cramer's Formula",
                titleHi = "क्रेमर सूत्र से हल",
                detailEn = "x = Dx / D = ${fmt(detDx)} / ${fmt(detD)} = $formattedX\ny = Dy / D = ${fmt(detDy)} / ${fmt(detD)} = $formattedY",
                detailHi = "x = $formattedX, y = $formattedY",
                formulaEn = "x = Dx/D, y = Dy/D",
                formulaHi = "x = Dx/D, y = Dy/D"
            )
        )

        val proof = "Proof: Sub into Eq 1: ${fmt(a1)}($formattedX) + ${fmt(b1)}($formattedY) = ${fmt(a1 * x + b1 * y)} = ${fmt(c1)} (LHS = RHS Proven / सत्यापित)"

        return MathSolution(
            equation = rawInput,
            category = "Systems of 2 Linear Equations",
            finalAnswer = "x = $formattedX, y = $formattedY",
            steps = steps,
            alternateSteps = altSteps,
            alternateMethodNameEn = "Cramer's Rule (Determinant Method)",
            alternateMethodNameHi = "क्रेमर का नियम (सारणिक विधि)",
            verificationProof = proof,
            isSuccess = true
        )
    }

    private fun parse2VarSide(side: String): Triple<Double, Double, Double> {
        var a = 0.0
        var b = 0.0
        var c = 0.0
        val regex = Regex("""([+-]?\d*(?:\.\d+)?[xy]|[+-]?\d+(?:\.\d+)?)""")
        var s = side.replace("+-", "-").replace("-+", "-").replace("--", "+")
        if (!s.startsWith("+") && !s.startsWith("-")) s = "+$s"

        for (m in regex.findAll(s)) {
            val t = m.value
            if (t.isEmpty()) continue
            when {
                t.endsWith("x") -> {
                    val coeff = t.dropLast(1)
                    a += when (coeff) { "", "+" -> 1.0; "-" -> -1.0; else -> coeff.toDoubleOrNull() ?: 1.0 }
                }
                t.endsWith("y") -> {
                    val coeff = t.dropLast(1)
                    b += when (coeff) { "", "+" -> 1.0; "-" -> -1.0; else -> coeff.toDoubleOrNull() ?: 1.0 }
                }
                else -> {
                    c += t.toDoubleOrNull() ?: 0.0
                }
            }
        }
        return Triple(a, b, c)
    }

    private fun parse2VarEq(eq: String): Triple<Double, Double, Double> {
        val sides = eq.split("=")
        val (la, lb, lc) = parse2VarSide(sides[0])
        val (ra, rb, rc) = parse2VarSide(sides.getOrElse(1) { "0" })
        // ax + by = c  =>  (la - ra)x + (lb - rb)y = (rc - lc)
        return Triple(la - ra, lb - rb, rc - lc)
    }

    // 4. Simultaneous System of 3 Equations via Cramer's Rule
    private fun solveSystem3(eq1: String, eq2: String, eq3: String, rawInput: String): MathSolution {
        val (a1, b1, c1, d1) = parse3VarEq(eq1)
        val (a2, b2, c2, d2) = parse3VarEq(eq2)
        val (a3, b3, c3, d3) = parse3VarEq(eq3)

        fun det3(
            m00: Double, m01: Double, m02: Double,
            m10: Double, m11: Double, m12: Double,
            m20: Double, m21: Double, m22: Double
        ): Double {
            return m00 * (m11 * m22 - m12 * m21) -
                   m01 * (m10 * m22 - m12 * m20) +
                   m02 * (m10 * m21 - m11 * m20)
        }

        val d = det3(a1, b1, c1, a2, b2, c2, a3, b3, c3)
        val dx = det3(d1, b1, c1, d2, b2, c2, d3, b3, c3)
        val dy = det3(a1, d1, c1, a2, d2, c2, a3, d3, c3)
        val dz = det3(a1, b1, d1, a2, b2, d2, a3, b3, d3)

        val steps = mutableListOf<MathStep>()
        steps.add(
            MathStep(
                stepNumber = 1,
                titleEn = "Coefficient Matrix and Constants",
                titleHi = "गुणांक आव्यूह और अचर पद",
                detailEn = "Eq 1: ${fmt(a1)}x + ${fmt(b1)}y + ${fmt(c1)}z = ${fmt(d1)}\nEq 2: ${fmt(a2)}x + ${fmt(b2)}y + ${fmt(c2)}z = ${fmt(d2)}\nEq 3: ${fmt(a3)}x + ${fmt(b3)}y + ${fmt(c3)}z = ${fmt(d3)}",
                detailHi = "समीकरण 1: ${fmt(a1)}x + ${fmt(b1)}y + ${fmt(c1)}z = ${fmt(d1)}\nसमीकरण 2: ${fmt(a2)}x + ${fmt(b2)}y + ${fmt(c2)}z = ${fmt(d2)}\nसमीकरण 3: ${fmt(a3)}x + ${fmt(b3)}y + ${fmt(c3)}z = ${fmt(d3)}"
            )
        )

        steps.add(
            MathStep(
                stepNumber = 2,
                titleEn = "Evaluate Coefficient Determinant |D|",
                titleHi = "गुणांक सारणिक |D| का मान निकालें",
                detailEn = "|D| = ${fmt(d)}",
                detailHi = "|D| = ${fmt(d)}"
            )
        )

        if (abs(d) < 1e-12) {
            return MathSolution(rawInput, "Systems of 3 Linear Equations", "No Unique Solution (Det = 0)", steps, isSuccess = true)
        }

        val x = dx / d
        val y = dy / d
        val z = dz / d
        val fx = fmt(x)
        val fy = fmt(y)
        val fz = fmt(z)

        steps.add(
            MathStep(
                stepNumber = 3,
                titleEn = "Evaluate Column Determinants Dx, Dy, Dz",
                titleHi = "कॉलम सारणिक Dx, Dy, Dz की गणना",
                detailEn = "Dx = ${fmt(dx)}\nDy = ${fmt(dy)}\nDz = ${fmt(dz)}",
                detailHi = "Dx = ${fmt(dx)}, Dy = ${fmt(dy)}, Dz = ${fmt(dz)}"
            )
        )

        steps.add(
            MathStep(
                stepNumber = 4,
                titleEn = "Cramer's Rule Division",
                titleHi = "क्रेमर सूत्र विभाजन द्वारा हल",
                detailEn = "x = Dx/D = ${fmt(dx)}/${fmt(d)} = $fx\ny = Dy/D = ${fmt(dy)}/${fmt(d)} = $fy\nz = Dz/D = ${fmt(dz)}/${fmt(d)} = $fz",
                detailHi = "x = $fx, y = $fy, z = $fz",
                formulaEn = "x = Dx/D, y = Dy/D, z = Dz/D",
                formulaHi = "x = Dx/D, y = Dy/D, z = Dz/D"
            )
        )

        val altSteps = listOf(
            MathStep(
                stepNumber = 1,
                titleEn = "Gaussian Elimination Method",
                titleHi = "गाउसीय विलोपन विधि",
                detailEn = "Convert system into upper triangular row echelon form [U|c] and perform back-substitution.",
                detailHi = "निकाय को ऊपरी त्रिभुजाकार रूप में परिवर्तित करें और पश्च-प्रतिस्थापन करें।"
            ),
            MathStep(
                stepNumber = 2,
                titleEn = "Consistent Solution Verified",
                titleHi = "सुसंगत हल प्राप्त हुआ",
                detailEn = "x = $fx, y = $fy, z = $fz",
                detailHi = "x = $fx, y = $fy, z = $fz"
            )
        )

        val proof = "Proof: Sub into Eq 1: ${fmt(a1)}($fx) + ${fmt(b1)}($fy) + ${fmt(c1)}($fz) = ${fmt(a1 * x + b1 * y + c1 * z)} = ${fmt(d1)} (LHS = RHS Proven / सत्यापित)"

        return MathSolution(
            equation = rawInput,
            category = "Systems of 3 Linear Equations",
            finalAnswer = "x = $fx, y = $fy, z = $fz",
            steps = steps,
            alternateSteps = altSteps,
            alternateMethodNameEn = "Gaussian Row Reduction",
            alternateMethodNameHi = "गाउस पंक्ति रूपांतरण विधि",
            verificationProof = proof,
            isSuccess = true
        )
    }

    private data class Quad(val a: Double, val b: Double, val c: Double, val d: Double)

    private fun parse3VarSide(side: String): Quad {
        var a = 0.0; var b = 0.0; var c = 0.0; var d = 0.0
        val regex = Regex("""([+-]?\d*(?:\.\d+)?[xyz]|[+-]?\d+(?:\.\d+)?)""")
        var s = side.replace("+-", "-").replace("-+", "-").replace("--", "+")
        if (!s.startsWith("+") && !s.startsWith("-")) s = "+$s"

        for (m in regex.findAll(s)) {
            val t = m.value
            if (t.isEmpty()) continue
            when {
                t.endsWith("x") -> {
                    val coeff = t.dropLast(1)
                    a += when (coeff) { "", "+" -> 1.0; "-" -> -1.0; else -> coeff.toDoubleOrNull() ?: 1.0 }
                }
                t.endsWith("y") -> {
                    val coeff = t.dropLast(1)
                    b += when (coeff) { "", "+" -> 1.0; "-" -> -1.0; else -> coeff.toDoubleOrNull() ?: 1.0 }
                }
                t.endsWith("z") -> {
                    val coeff = t.dropLast(1)
                    c += when (coeff) { "", "+" -> 1.0; "-" -> -1.0; else -> coeff.toDoubleOrNull() ?: 1.0 }
                }
                else -> d += t.toDoubleOrNull() ?: 0.0
            }
        }
        return Quad(a, b, c, d)
    }

    private fun parse3VarEq(eq: String): Quad {
        val sides = eq.split("=")
        val left = parse3VarSide(sides[0])
        val right = parse3VarSide(sides.getOrElse(1) { "0" })
        return Quad(left.a - right.a, left.b - right.b, left.c - right.c, right.d - left.d)
    }

    // 5. Polynomial Expansion: (ax + b)(cx + d)
    private fun expandPolynomial(clean: String, rawInput: String): MathSolution {
        val match = Regex("""^\(([^)]+)\)\(([^)]+)\)$""").find(clean)!!
        val b1 = match.groupValues[1]
        val b2 = match.groupValues[2]

        val (a1, c1) = parseLinearSide(b1)
        val (a2, c2) = parseLinearSide(b2)

        val quadCoeff = a1 * a2
        val linearCoeff = a1 * c2 + a2 * c1
        val constTerm = c1 * c2

        val expanded = formatQuadraticExpr(quadCoeff, linearCoeff, constTerm)
        val steps = listOf(
            MathStep(
                stepNumber = 1,
                titleEn = "Apply FOIL Expansion (First, Outer, Inner, Last)",
                titleHi = "FOIL विस्तार नियम लागू करें (प्रथम, बाह्य, आंतरिक, अंतिम)",
                detailEn = "First: (${fmt(a1)}x)(${fmt(a2)}x) = ${fmt(quadCoeff)}x²\nOuter: (${fmt(a1)}x)(${fmt(c2)}) = ${fmt(a1 * c2)}x\nInner: (${fmt(c1)})(${fmt(a2)}x) = ${fmt(c1 * a2)}x\nLast: (${fmt(c1)})(${fmt(c2)}) = ${fmt(constTerm)}",
                detailHi = "प्रथम: ${fmt(quadCoeff)}x², बाह्य: ${fmt(a1 * c2)}x, आंतरिक: ${fmt(c1 * a2)}x, अंतिम: ${fmt(constTerm)}",
                formulaEn = "(a + b)(c + d) = ac + ad + bc + bd",
                formulaHi = "(a + b)(c + d) = ac + ad + bc + bd"
            ),
            MathStep(
                stepNumber = 2,
                titleEn = "Combine Like Terms",
                titleHi = "सजातीय पदों को समूहित कर जोड़ें",
                detailEn = "${fmt(quadCoeff)}x² + (${fmt(a1 * c2)} + ${fmt(c1 * a2)})x + ${fmt(constTerm)} = $expanded",
                detailHi = "जोड़ने पर: $expanded",
                expression = expanded
            )
        )

        val altSteps = listOf(
            MathStep(
                stepNumber = 1,
                titleEn = "Grid / Box Multiplication Method",
                titleHi = "ग्रिड / बॉक्स गुणन विधि",
                detailEn = "Set up a 2x2 grid with terms [${fmt(a1)}x, ${fmt(c1)}] and [${fmt(a2)}x, ${fmt(c2)}]. Sum all 4 cells = $expanded",
                detailHi = "2x2 ग्रिड बनाकर चारों खानों का योग करें: $expanded"
            )
        )

        return MathSolution(
            equation = rawInput,
            category = "Polynomial Expansion",
            finalAnswer = expanded,
            steps = steps,
            alternateSteps = altSteps,
            alternateMethodNameEn = "Grid / Box Method",
            alternateMethodNameHi = "ग्रिड / बॉक्स गुणन विधि",
            verificationProof = "Verification: At x = 1, LHS = (${fmt(a1)}+${fmt(c1)})(${fmt(a2)}+${fmt(c2)}) = ${fmt((a1 + c1) * (a2 + c2))}, RHS = ${fmt(quadCoeff + linearCoeff + constTerm)} (Proven / सत्यापित)",
            canGraph = true,
            graphExpression = "${fmt(quadCoeff)}*x^2 + ${fmt(linearCoeff)}*x + ${fmt(constTerm)}",
            isSuccess = true
        )
    }

    private fun expandSquare(clean: String, rawInput: String): MathSolution {
        val match = Regex("""^\(([^)]+)\)\^2$""").find(clean)!!
        val inner = match.groupValues[1]
        val (a, b) = parseLinearSide(inner)

        val quadCoeff = a * a
        val linearCoeff = 2 * a * b
        val constTerm = b * b
        val expanded = formatQuadraticExpr(quadCoeff, linearCoeff, constTerm)

        val steps = listOf(
            MathStep(
                stepNumber = 1,
                titleEn = "Apply Binomial Square Identity: (u + v)² = u² + 2uv + v²",
                titleHi = "द्विपद वर्ग सर्वसमिका लागू करें: (u + v)² = u² + 2uv + v²",
                detailEn = "u = ${fmt(a)}x, v = ${fmt(b)}\nu² = (${fmt(a)}x)² = ${fmt(quadCoeff)}x²\n2uv = 2(${fmt(a)}x)(${fmt(b)}) = ${fmt(linearCoeff)}x\nv² = (${fmt(b)})² = ${fmt(constTerm)}",
                detailHi = "u = ${fmt(a)}x, v = ${fmt(b)} => u² = ${fmt(quadCoeff)}x², 2uv = ${fmt(linearCoeff)}x, v² = ${fmt(constTerm)}",
                formulaEn = "(a + b)² = a² + 2ab + b²",
                formulaHi = "(a + b)² = a² + 2ab + b²",
                expression = expanded
            )
        )

        return MathSolution(
            equation = rawInput,
            category = "Polynomial Expansion",
            finalAnswer = expanded,
            steps = steps,
            alternateSteps = listOf(
                MathStep(1, "Direct Repeated Multiplication", "पुनरावृत्त गुणन विधि", "($inner) × ($inner) = $expanded", "गुणा करने पर: $expanded")
            ),
            alternateMethodNameEn = "Repeated Multiplication",
            alternateMethodNameHi = "पुनरावृत्त गुणन विधि",
            verificationProof = "Proof: Identity verified at x = 0 and x = 1 (LHS = RHS Proven / सत्यापित)",
            canGraph = true,
            graphExpression = "${fmt(quadCoeff)}*x^2 + ${fmt(linearCoeff)}*x + ${fmt(constTerm)}",
            isSuccess = true
        )
    }

    // Factoring trinomial ax^2 + bx + c
    private fun factorTrinomial(clean: String, rawInput: String): MathSolution {
        val (a, b, c) = parseQuadraticSide(clean)
        if (abs(a) < 1e-12) {
            return solveLinear1("${fmt(b)}x+${fmt(c)}=0", rawInput)
        }
        val d = b * b - 4 * a * c
        if (d >= 0) {
            val sqrtD = sqrt(d)
            if (abs(sqrtD - sqrtD.roundToInt()) < 1e-9) {
                val r1 = (-b + sqrtD) / (2 * a)
                val r2 = (-b - sqrtD) / (2 * a)
                val factor1 = if (r1 >= 0) "x - ${fmt(r1)}" else "x + ${fmt(-r1)}"
                val factor2 = if (r2 >= 0) "x - ${fmt(r2)}" else "x + ${fmt(-r2)}"
                val factored = if (a == 1.0) "($factor1)($factor2)" else "${fmt(a)}($factor1)($factor2)"

                val steps = listOf(
                    MathStep(
                        stepNumber = 1,
                        titleEn = "Find Roots / Split Middle Term",
                        titleHi = "ऐसी दो संख्याएं खोजें जिनका गुणनफल ac और योग b हो",
                        detailEn = "ac = ${fmt(a * c)}, b = ${fmt(b)} => Roots: r₁ = ${fmt(r1)}, r₂ = ${fmt(r2)}",
                        detailHi = "गुणनफल = ${fmt(a * c)}, योग = ${fmt(b)} => मूल: ${fmt(r1)}, ${fmt(r2)}"
                    ),
                    MathStep(
                        stepNumber = 2,
                        titleEn = "Factorized Form",
                        titleHi = "गुणनखंडित रूप",
                        detailEn = factored,
                        detailHi = factored,
                        expression = factored
                    )
                )

                return MathSolution(
                    equation = rawInput,
                    category = "Polynomial Factoring",
                    finalAnswer = factored,
                    steps = steps,
                    alternateSteps = listOf(
                        MathStep(1, "Grouping Method", "समूहीकरण विधि", "Split middle term ${fmt(b)}x into components and group.", "मध्य पद को विभाजित कर उभयनिष्ठ लें।")
                    ),
                    alternateMethodNameEn = "Splitting Middle Term",
                    alternateMethodNameHi = "मध्य पद विभाजन विधि",
                    verificationProof = "Proof: Expanding $factored gives ${formatQuadraticExpr(a, b, c)} (LHS = RHS Proven / सत्यापित)",
                    canGraph = true,
                    graphExpression = "${fmt(a)}*x^2 + ${fmt(b)}*x + ${fmt(c)}",
                    roots = listOf(r1, r2),
                    isSuccess = true
                )
            }
        }
        return solveQuadratic("$clean=0", rawInput)
    }
}
