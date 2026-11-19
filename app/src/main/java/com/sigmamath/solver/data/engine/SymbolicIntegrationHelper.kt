package com.sigmamath.solver.data.engine

import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.data.model.SolutionStep
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Upgraded Offline Symbolic Indefinite Integration Helper:
 * 1. Standard rules: polynomials, 1/x, e^x, a^x, sin, cos, tan, cot, sec^2, csc^2, sec*tan, csc*cot, 1/(1+x^2), 1/sqrt(1-x^2)
 * 2. Linear u-Substitution: sin(ax+b), cos(ax+b), sec^2(ax+b), csc^2(ax+b), tan(ax+b), e^(ax+b), (ax+b)^n, 1/(ax+b)
 * 3. Nonlinear u-Substitution: k*f'(x)/f(x), k*g'(x)*e^(g(x)), k*g'(x)*sin(g(x)), k*g'(x)*cos(g(x)), sin(x)*cos(x), ln(x)/x
 * 4. Integration by Parts (LIATE): ln(x), x^n*ln(x), x*e^(ax), x^2*e^(ax), x*sin(ax), x*cos(ax), e^(ax)*sin(bx), e^(ax)*cos(bx)
 * 5. Trigonometric Powers: sin^2(ax), cos^2(ax), tan^2(x), cot^2(x), sin^3(x), cos^3(x)
 */
object SymbolicIntegrationHelper {

    private data class IntegratedPiece(
        val antiderivative: String,
        val methodHi: String,
        val methodEn: String,
        val formula: String,
        val detailSteps: List<Pair<String, String>> // (explanation, expression)
    )

    fun solveIndefiniteIntegral(eq: String, isHi: Boolean): MathSolution? {
        val rawBody = eq
            .replace(Regex("""(?i)^integrate\b|^int\b"""), "")
            .replace("∫", "")
            .replace(Regex("""(?i)\bdx\s*$"""), "")
            .trim()
        val inside = stripOuterParens(rawBody)
        if (inside.isBlank()) return null

        // First try integrating the entire expression as a single advanced pattern
        // (e.g., 2x/(x^2+1), x*e^x, sin(3x+1), sin^2(x), ln(x), (2x+1)^3)
        val wholePiece = integrateSingleTerm(inside, isHi)
        if (wholePiece != null) {
            val steps = mutableListOf<SolutionStep>()
            steps.add(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "समाकलन तकनीक पहचानें: ${wholePiece.methodHi}" else "Identify Integration Method: ${wholePiece.methodEn}",
                    explanation = if (isHi) "सूत्र: ${wholePiece.formula}" else "Formula: ${wholePiece.formula}",
                    expression = "∫ ($inside) dx"
                )
            )
            wholePiece.detailSteps.forEach { (expl, exprStr) ->
                steps.add(
                    SolutionStep(
                        stepNumber = steps.size + 1,
                        title = if (isHi) "चरण ${steps.size}" else "Step ${steps.size}",
                        explanation = expl,
                        expression = exprStr
                    )
                )
            }
            val finalAns = "${wholePiece.antiderivative} + C"
            steps.add(
                SolutionStep(
                    stepNumber = steps.size + 1,
                    title = if (isHi) "समाकलन अचर (+ C) जोड़ें" else "Add Constant of Integration (+ C)",
                    explanation = if (isHi) "अनिश्चित समाकलन में स्वेच्छ अचर C जोड़ा जाता है।" else "Append arbitrary constant C for the indefinite integral.",
                    expression = "= $finalAns"
                )
            )
            return MathSolution(
                problem = eq,
                category = if (isHi) "कलन (Calculus)" else "Calculus",
                finalAnswer = finalAns,
                approach = if (isHi) wholePiece.methodHi else wholePiece.methodEn,
                steps = steps,
                formulaUsed = wholePiece.formula,
                verification = if (isHi) "परिणाम का अवकलन d/dx करने पर मूल फलन ($inside) प्राप्त होता है।" else "Differentiating the result yields the original integrand ($inside).",
                graphData = SymbolicMathHelper.buildGraphDataIfSingleVar(inside),
                isAiGenerated = false
            )
        }

        // Otherwise split into top-level additive terms and integrate term-by-term
        val terms = splitTopLevelTerms(inside)
        if (terms.size < 2) return null

        val steps = mutableListOf<SolutionStep>()
        steps.add(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "रैखिकता नियम (Sum/Difference Rule)" else "Apply Linearity (Term-by-Term Integration)",
                explanation = if (isHi) "योग/अंतर के प्रत्येक पद का पृथक समाकलन करें: ∫[f(x) ± g(x)]dx = ∫f(x)dx ± ∫g(x)dx"
                else "Integrate each additive term independently: ∫[f(x) ± g(x)]dx = ∫f(x)dx ± ∫g(x)dx",
                expression = terms.joinToString(" + ") { "∫($it)dx" }.replace("+ ∫(-", "- ∫(")
            )
        )

        val pieces = mutableListOf<String>()
        for (rawTerm in terms) {
            val t = rawTerm.trim()
            val piece = integrateSingleTerm(t, isHi) ?: return null
            pieces.add(piece.antiderivative)
            steps.add(
                SolutionStep(
                    stepNumber = steps.size + 1,
                    title = if (isHi) "पद '$t' का समाकलन (${piece.methodHi})" else "Integrate '$t' (${piece.methodEn})",
                    explanation = piece.detailSteps.firstOrNull()?.first ?: piece.formula,
                    expression = "∫ ($t) dx = ${piece.antiderivative}"
                )
            )
        }

        val combined = pieces.joinToString(" + ").replace("+ -", "- ") + " + C"
        return MathSolution(
            problem = eq,
            category = if (isHi) "कलन (Calculus)" else "Calculus",
            finalAnswer = combined,
            approach = if (isHi) "अनिश्चित समाकलन (पद-दर-पद)" else "Term-by-Term Indefinite Integration",
            steps = steps,
            formulaUsed = "∫ [f(x) ± g(x)] dx = ∫ f(x) dx ± ∫ g(x) dx",
            verification = if (isHi) "परिणाम का अवकलन करने पर मूल फलन प्राप्त होता है।" else "Differentiating the antiderivative recovers the original integrand.",
            graphData = SymbolicMathHelper.buildGraphDataIfSingleVar(inside),
            isAiGenerated = false
        )
    }

    private fun integrateSingleTerm(rawTerm: String, isHi: Boolean): IntegratedPiece? {
        val norm = SymbolicMathHelper.normalizeInput(rawTerm).replace(" ", "")
        if (norm.isBlank()) return null

        // Check if entire term is pure constant (no x)
        if (!norm.contains("x", ignoreCase = true)) {
            val num = SymbolicMathHelper.evaluateArithmeticStrict(norm) ?: return null
            return IntegratedPiece(
                antiderivative = formatCoefBody(num, "x"),
                methodHi = "अचर समाकलन नियम",
                methodEn = "Constant Integration Rule",
                formula = "∫ k dx = k·x + C",
                detailSteps = listOf(
                    (if (isHi) "अचर ${fmt(num)} का समाकलन ${fmt(num)}x होता है।" else "Integral of constant ${fmt(num)} is ${fmt(num)}x.") to formatCoefBody(num, "x")
                )
            )
        }

        // Pull leading scalar multiplier if cleanly separable (e.g., -3*sin^2(x), 4*x*e^x)
        val (outerCoef, coreStr) = extractLeadingScalar(norm)

        // 1. TRIGONOMETRIC POWERS (sin^2, cos^2, tan^2, cot^2, csc^2, sec^2, sin^3, cos^3)
        tryTrigPowers(coreStr, outerCoef, isHi)?.let { return it }

        // 2. INTEGRATION BY PARTS (LIATE: ln(x), x^n*ln(x), x*e^(ax), x^2*e^(ax), x*sin(ax), x*cos(ax), e^(ax)*sin/cos(bx))
        tryIntegrationByParts(coreStr, outerCoef, isHi)?.let { return it }

        // 3. NONLINEAR U-SUBSTITUTION (f'(x)/f(x), g'(x)*e^g(x), g'(x)*sin/cos(g(x)), sin(x)*cos(x), ln(x)/x)
        tryNonlinearSubstitution(norm, isHi)?.let { return it }

        // 4. LINEAR U-SUBSTITUTION (sin(ax+b), cos(ax+b), sec^2(ax+b), csc^2(ax+b), tan(ax+b), cot(ax+b), e^(ax+b), (ax+b)^n, 1/(ax+b))
        tryLinearSubstitution(coreStr, outerCoef, isHi)?.let { return it }

        // 5. STANDARD ELEMENTARY FORMS (x^n, 1/x, a^x, sqrt(x), 1/(1+x^2), 1/sqrt(1-x^2), sec*tan, csc*cot)
        tryStandardElementary(coreStr, outerCoef, isHi)?.let { return it }

        return null
    }

    // =========================================================================
    // TECHNIQUE 1: TRIGONOMETRIC POWERS
    // =========================================================================
    private fun tryTrigPowers(core: String, coef: Double, isHi: Boolean): IntegratedPiece? {
        // normalizeInput converts sin^2(x) -> (sin(x))^2
        val trigPowRegex = Regex("""^\((sin|cos|tan|cot|sec|csc)\(([^()]+)\)\)\^(\d+)$""", RegexOption.IGNORE_CASE)
        val m = trigPowRegex.matchEntire(core) ?: return null
        val fn = m.groupValues[1].lowercase()
        val argStr = m.groupValues[2]
        val power = m.groupValues[3].toIntOrNull() ?: return null

        val lin = parseLinearArg(argStr) ?: return null
        val a = lin.first
        val b = lin.second
        if (abs(a) < 1e-12) return null

        val uText = formatLinear(a, b)
        val twoUText = formatLinear(2.0 * a, 2.0 * b)

        when {
            fn == "sec" && power == 2 -> {
                val k = coef / a
                val ans = formatCoefBody(k, "tan($uText)")
                return IntegratedPiece(
                    antiderivative = ans,
                    methodHi = if (a == 1.0 && b == 0.0) "मानक त्रिकोणमितीय समाकलन" else "रैखिक प्रतिस्थापन (u-Substitution)",
                    methodEn = if (a == 1.0 && b == 0.0) "Standard Trig Integral" else "Linear u-Substitution",
                    formula = "∫ sec²(u) du = tan(u) + C",
                    detailSteps = listOf(
                        (if (isHi) "u = $uText ⇒ du = ${fmt(a)} dx" else "Let u = $uText ⇒ du = ${fmt(a)} dx") to ans
                    )
                )
            }
            fn == "csc" && power == 2 -> {
                val k = -coef / a
                val ans = formatCoefBody(k, "cot($uText)")
                return IntegratedPiece(
                    antiderivative = ans,
                    methodHi = if (a == 1.0 && b == 0.0) "मानक त्रिकोणमितीय समाकलन" else "रैखिक प्रतिस्थापन (u-Substitution)",
                    methodEn = if (a == 1.0 && b == 0.0) "Standard Trig Integral" else "Linear u-Substitution",
                    formula = "∫ csc²(u) du = -cot(u) + C",
                    detailSteps = listOf(
                        (if (isHi) "u = $uText ⇒ du = ${fmt(a)} dx" else "Let u = $uText ⇒ du = ${fmt(a)} dx") to ans
                    )
                )
            }
            fn == "sin" && power == 2 -> {
                val c1 = coef / 2.0
                val c2 = -coef / (4.0 * a)
                val ans = combineTerms(formatCoefBody(c1, "x"), formatCoefBody(c2, "sin($twoUText)"))
                return IntegratedPiece(
                    antiderivative = ans,
                    methodHi = "त्रिकोणमितीय घात-न्यूनीकरण सर्वसमिका",
                    methodEn = "Trigonometric Power-Reduction Identity",
                    formula = "sin²(θ) = (1 - cos(2θ)) / 2",
                    detailSteps = listOf(
                        (if (isHi) "सर्वसमिका sin²($uText) = (1 - cos($twoUText)) / 2 रखें।"
                        else "Rewrite using sin²($uText) = (1 - cos($twoUText)) / 2.") to "∫ ${formatCoefBody(coef / 2.0, "(1 - cos($twoUText))")} dx",
                        (if (isHi) "प्रत्येक पद का समाकलन करें: ∫1 dx = x तथा ∫cos($twoUText) dx = sin($twoUText)/${fmt(2 * a)}"
                        else "Integrate term by term: ∫1 dx = x and ∫cos($twoUText) dx = sin($twoUText)/${fmt(2 * a)}") to ans
                    )
                )
            }
            fn == "cos" && power == 2 -> {
                val c1 = coef / 2.0
                val c2 = coef / (4.0 * a)
                val ans = combineTerms(formatCoefBody(c1, "x"), formatCoefBody(c2, "sin($twoUText)"))
                return IntegratedPiece(
                    antiderivative = ans,
                    methodHi = "त्रिकोणमितीय घात-न्यूनीकरण सर्वसमिका",
                    methodEn = "Trigonometric Power-Reduction Identity",
                    formula = "cos²(θ) = (1 + cos(2θ)) / 2",
                    detailSteps = listOf(
                        (if (isHi) "सर्वसमिका cos²($uText) = (1 + cos($twoUText)) / 2 रखें।"
                        else "Rewrite using cos²($uText) = (1 + cos($twoUText)) / 2.") to "∫ ${formatCoefBody(coef / 2.0, "(1 + cos($twoUText))")} dx",
                        (if (isHi) "दोनों पदों का समाकलन करें।" else "Integrate both terms.") to ans
                    )
                )
            }
            fn == "tan" && power == 2 -> {
                val c1 = coef / a
                val c2 = -coef
                val ans = combineTerms(formatCoefBody(c1, "tan($uText)"), formatCoefBody(c2, "x"))
                return IntegratedPiece(
                    antiderivative = ans,
                    methodHi = "पाइथागोरस त्रिकोणमितीय सर्वसमिका",
                    methodEn = "Pythagorean Trig Identity",
                    formula = "tan²(θ) = sec²(θ) - 1",
                    detailSteps = listOf(
                        (if (isHi) "tan²($uText) = sec²($uText) - 1 रखें।" else "Substitute tan²($uText) = sec²($uText) - 1.") to "∫ (sec²($uText) - 1) dx",
                        (if (isHi) "∫sec²($uText)dx = ${formatCoefBody(1.0 / a, "tan($uText)")} और ∫1 dx = x" else "Integrate sec²($uText) and 1.") to ans
                    )
                )
            }
            fn == "cot" && power == 2 -> {
                val c1 = -coef / a
                val c2 = -coef
                val ans = combineTerms(formatCoefBody(c1, "cot($uText)"), formatCoefBody(c2, "x"))
                return IntegratedPiece(
                    antiderivative = ans,
                    methodHi = "पाइथागोरस त्रिकोणमितीय सर्वसमिका",
                    methodEn = "Pythagorean Trig Identity",
                    formula = "cot²(θ) = csc²(θ) - 1",
                    detailSteps = listOf(
                        (if (isHi) "cot²($uText) = csc²($uText) - 1 रखें।" else "Substitute cot²($uText) = csc²($uText) - 1.") to "∫ (csc²($uText) - 1) dx",
                        (if (isHi) "प्रत्येक पद का समाकलन करें।" else "Integrate term by term.") to ans
                    )
                )
            }
            fn == "sin" && power == 3 -> {
                val c1 = -coef / a
                val c2 = coef / (3.0 * a)
                val ans = combineTerms(formatCoefBody(c1, "cos($uText)"), formatCoefBody(c2, "cos³($uText)"))
                return IntegratedPiece(
                    antiderivative = ans,
                    methodHi = "त्रिकोणमितीय प्रतिस्थापन (sin³ Identity)",
                    methodEn = "Trig Substitution (sin³ Reduction)",
                    formula = "sin³(θ) = (1 - cos²(θ))·sin(θ)",
                    detailSteps = listOf(
                        (if (isHi) "sin³($uText) = (1 - cos²($uText))·sin($uText) लिखें और t = cos($uText) मानें।"
                        else "Rewrite sin³($uText) = (1 - cos²($uText))·sin($uText) and substitute t = cos($uText).") to "dt = -${fmt(a)}sin($uText) dx",
                        (if (isHi) "∫-(1 - t²) dt = -t + t³/3 में t = cos($uText) वापस रखें।"
                        else "Integrate -(1 - t²) to get -t + t³/3 and back-substitute t = cos($uText).") to ans
                    )
                )
            }
            fn == "cos" && power == 3 -> {
                val c1 = coef / a
                val c2 = -coef / (3.0 * a)
                val ans = combineTerms(formatCoefBody(c1, "sin($uText)"), formatCoefBody(c2, "sin³($uText)"))
                return IntegratedPiece(
                    antiderivative = ans,
                    methodHi = "त्रिकोणमितीय प्रतिस्थापन (cos³ Identity)",
                    methodEn = "Trig Substitution (cos³ Reduction)",
                    formula = "cos³(θ) = (1 - sin²(θ))·cos(θ)",
                    detailSteps = listOf(
                        (if (isHi) "cos³($uText) = (1 - sin²($uText))·cos($uText) लिखें और t = sin($uText) मानें।"
                        else "Rewrite cos³($uText) = (1 - sin²($uText))·cos($uText) and substitute t = sin($uText).") to "dt = ${fmt(a)}cos($uText) dx",
                        (if (isHi) "∫(1 - t²) dt = t - t³/3 में t = sin($uText) वापस रखें।"
                        else "Integrate (1 - t²) to get t - t³/3 and back-substitute t = sin($uText).") to ans
                    )
                )
            }
        }
        return null
    }

    // =========================================================================
    // TECHNIQUE 2: INTEGRATION BY PARTS (LIATE)
    // =========================================================================
    private fun tryIntegrationByParts(core: String, coef: Double, isHi: Boolean): IntegratedPiece? {
        // Pattern A: ln(x)
        if (core.equals("ln(x)", ignoreCase = true) || core.equals("lnx", ignoreCase = true)) {
            val ans = combineTerms(formatCoefBody(coef, "x·ln(x)"), formatCoefBody(-coef, "x"))
            return IntegratedPiece(
                antiderivative = ans,
                methodHi = "खंडशः समाकलन (Integration by Parts - LIATE)",
                methodEn = "Integration by Parts (LIATE Rule)",
                formula = "∫ u dv = u·v - ∫ v du",
                detailSteps = listOf(
                    (if (isHi) "u = ln(x) ⇒ du = (1/x)dx, तथा dv = 1 dx ⇒ v = x" else "Choose u = ln(x) ⇒ du = (1/x)dx, dv = dx ⇒ v = x") to "∫ ln(x) dx = x·ln(x) - ∫ x·(1/x) dx",
                    (if (isHi) "सरल करने पर: x·ln(x) - ∫ 1 dx = x·ln(x) - x" else "Simplify: x·ln(x) - ∫ 1 dx = x·ln(x) - x") to ans
                )
            )
        }

        // Pattern B: x^n * ln(x) or ln(x) * x^n (n >= 1)
        val xLnMatch = Regex("""^(?:x(?:\^(\d+))?\*?ln\(x\)|ln\(x\)\*?x(?:\^(\d+))?)$""", RegexOption.IGNORE_CASE).matchEntire(core)
        if (xLnMatch != null) {
            val n = (xLnMatch.groupValues[1].ifEmpty { xLnMatch.groupValues[2] }.toIntOrNull() ?: 1)
            val np1 = n + 1
            val c1 = coef / np1
            val c2 = -coef / (np1 * np1)
            val xPow = if (np1 == 2) "x²" else "x^$np1"
            val ans = combineTerms(formatCoefBody(c1, "$xPow·ln(x)"), formatCoefBody(c2, xPow))
            return IntegratedPiece(
                antiderivative = ans,
                methodHi = "खंडशः समाकलन (Integration by Parts - LIATE)",
                methodEn = "Integration by Parts (LIATE Rule)",
                formula = "∫ u dv = u·v - ∫ v du",
                detailSteps = listOf(
                    (if (isHi) "LIATE नियम से u = ln(x) ⇒ du = (1/x)dx, तथा dv = x^$n dx ⇒ v = $xPow/$np1"
                    else "By LIATE, u = ln(x) ⇒ du = (1/x)dx, and dv = x^$n dx ⇒ v = $xPow/$np1") to "uv - ∫v du = ($xPow/$np1)·ln(x) - (1/$np1)∫x^$n dx",
                    (if (isHi) "अंतिम समाकलन सरल करने पर:" else "Evaluate remaining integral:") to ans
                )
            )
        }

        // Pattern C: x * e^(ax) or x^2 * e^(ax)
        val xExpMatch = Regex("""^(?:x(?:\^([12]))?\*?e\^\(?([+-]?\d*(?:\.\d+)?)?x\)?|e\^\(?([+-]?\d*(?:\.\d+)?)?x\)?\*?x(?:\^([12]))?)$""", RegexOption.IGNORE_CASE).matchEntire(core)
        if (xExpMatch != null) {
            val n = (xExpMatch.groupValues[1].ifEmpty { xExpMatch.groupValues[4] }.toIntOrNull() ?: 1)
            val aStr = xExpMatch.groupValues[2].ifEmpty { xExpMatch.groupValues[3] }
            val a = parseOptionalScalar(aStr) ?: return null
            if (abs(a) < 1e-12) return null
            val expTerm = if (a == 1.0) "e^x" else "e^(${fmt(a)}x)"

            return if (n == 1) {
                val c1 = coef / a
                val c2 = -coef / (a * a)
                val ans = combineTerms(formatCoefBody(c1, "x·$expTerm"), formatCoefBody(c2, expTerm))
                IntegratedPiece(
                    antiderivative = ans,
                    methodHi = "खंडशः समाकलन (Integration by Parts - LIATE)",
                    methodEn = "Integration by Parts (LIATE Rule)",
                    formula = "∫ u dv = u·v - ∫ v du",
                    detailSteps = listOf(
                        (if (isHi) "LIATE से u = x ⇒ du = dx, तथा dv = $expTerm dx ⇒ v = ${formatCoefBody(1.0 / a, expTerm)}"
                        else "By LIATE, u = x ⇒ du = dx, and dv = $expTerm dx ⇒ v = ${formatCoefBody(1.0 / a, expTerm)}") to "uv - ∫v du",
                        (if (isHi) "मान रखकर सरल करने पर:" else "Substitute and integrate remaining exponential:") to ans
                    )
                )
            } else {
                val c1 = coef / a
                val c2 = -2.0 * coef / (a * a)
                val c3 = 2.0 * coef / (a * a * a)
                val ans = combineTerms(
                    combineTerms(formatCoefBody(c1, "x²·$expTerm"), formatCoefBody(c2, "x·$expTerm")),
                    formatCoefBody(c3, expTerm)
                )
                IntegratedPiece(
                    antiderivative = ans,
                    methodHi = "द्वि-चरणीय खंडशः समाकलन (Tabular IBP)",
                    methodEn = "Repeated Integration by Parts (Tabular)",
                    formula = "∫ x²e^(ax) dx = (x²/a - 2x/a² + 2/a³)e^(ax) + C",
                    detailSteps = listOf(
                        (if (isHi) "दो बार खंडशः समाकलन (अवकलन: x² → 2x → 2 → 0, समाकलन: $expTerm)"
                        else "Apply Integration by Parts twice (Tabular: differentiate x² → 2x → 2 → 0, integrate $expTerm)") to ans
                    )
                )
            }
        }

        // Pattern D: x * sin(ax) or x * cos(ax)
        val xTrigMatch = Regex("""^(?:x\*?(sin|cos)\(([+-]?\d*(?:\.\d+)?)?x\)|(sin|cos)\(([+-]?\d*(?:\.\d+)?)?x\)\*?x)$""", RegexOption.IGNORE_CASE).matchEntire(core)
        if (xTrigMatch != null) {
            val fn = xTrigMatch.groupValues[1].ifEmpty { xTrigMatch.groupValues[3] }.lowercase()
            val aStr = xTrigMatch.groupValues[2].ifEmpty { xTrigMatch.groupValues[4] }
            val a = parseOptionalScalar(aStr) ?: return null
            if (abs(a) < 1e-12) return null
            val argText = if (a == 1.0) "x" else "${fmt(a)}x"

            return if (fn == "sin") {
                val c1 = -coef / a
                val c2 = coef / (a * a)
                val ans = combineTerms(formatCoefBody(c1, "x·cos($argText)"), formatCoefBody(c2, "sin($argText)"))
                IntegratedPiece(
                    antiderivative = ans,
                    methodHi = "खंडशः समाकलन (Integration by Parts - LIATE)",
                    methodEn = "Integration by Parts (LIATE Rule)",
                    formula = "∫ u dv = u·v - ∫ v du",
                    detailSteps = listOf(
                        (if (isHi) "u = x ⇒ du = dx; dv = sin($argText)dx ⇒ v = ${formatCoefBody(-1.0 / a, "cos($argText)")}"
                        else "Let u = x ⇒ du = dx; dv = sin($argText)dx ⇒ v = ${formatCoefBody(-1.0 / a, "cos($argText)")}") to "uv - ∫v du",
                        (if (isHi) "मान रखकर सरल करने पर:" else "Evaluate remaining cosine integral:") to ans
                    )
                )
            } else {
                val c1 = coef / a
                val c2 = coef / (a * a)
                val ans = combineTerms(formatCoefBody(c1, "x·sin($argText)"), formatCoefBody(c2, "cos($argText)"))
                IntegratedPiece(
                    antiderivative = ans,
                    methodHi = "खंडशः समाकलन (Integration by Parts - LIATE)",
                    methodEn = "Integration by Parts (LIATE Rule)",
                    formula = "∫ u dv = u·v - ∫ v du",
                    detailSteps = listOf(
                        (if (isHi) "u = x ⇒ du = dx; dv = cos($argText)dx ⇒ v = ${formatCoefBody(1.0 / a, "sin($argText)")}"
                        else "Let u = x ⇒ du = dx; dv = cos($argText)dx ⇒ v = ${formatCoefBody(1.0 / a, "sin($argText)")}") to "uv - ∫v du",
                        (if (isHi) "मान रखकर सरल करने पर:" else "Evaluate remaining sine integral:") to ans
                    )
                )
            }
        }

        // Pattern E: Cyclic IBP: e^(ax)*sin(bx) or e^(ax)*cos(bx)
        val expTrigMatch = Regex("""^e\^\(?([+-]?\d*(?:\.\d+)?)?x\)?\*?(sin|cos)\(([+-]?\d*(?:\.\d+)?)?x\)$""", RegexOption.IGNORE_CASE).matchEntire(core)
        if (expTrigMatch != null) {
            val a = parseOptionalScalar(expTrigMatch.groupValues[1]) ?: return null
            val fn = expTrigMatch.groupValues[2].lowercase()
            val b = parseOptionalScalar(expTrigMatch.groupValues[3]) ?: return null
            val denom = a * a + b * b
            if (denom < 1e-12) return null
            val expTerm = if (a == 1.0) "e^x" else "e^(${fmt(a)}x)"
            val arg = if (b == 1.0) "x" else "${fmt(b)}x"
            val inner = if (fn == "sin") {
                combineTerms(formatCoefBody(a, "sin($arg)"), formatCoefBody(-b, "cos($arg)"))
            } else {
                combineTerms(formatCoefBody(a, "cos($arg)"), formatCoefBody(b, "sin($arg)"))
            }
            val factor = coef / denom
            val ans = "${formatCoefBody(factor, expTerm)}·($inner)"
            return IntegratedPiece(
                antiderivative = ans,
                methodHi = "चक्रीय खंडशः समाकलन (Cyclic IBP)",
                methodEn = "Cyclic Integration by Parts",
                formula = if (fn == "sin") "∫ e^(ax)sin(bx) dx = e^(ax)(a·sin(bx) - b·cos(bx)) / (a² + b²) + C"
                else "∫ e^(ax)cos(bx) dx = e^(ax)(a·cos(bx) + b·sin(bx)) / (a² + b²) + C",
                detailSteps = listOf(
                    (if (isHi) "a = ${fmt(a)}, b = ${fmt(b)} के लिए चक्रीय खंडशः समाकलन सूत्र लागू करें (a² + b² = ${fmt(denom)})।"
                    else "Apply cyclic IBP identity with a = ${fmt(a)}, b = ${fmt(b)} (a² + b² = ${fmt(denom)}).") to ans
                )
            )
        }

        return null
    }

    // =========================================================================
    // TECHNIQUE 3: NONLINEAR U-SUBSTITUTION
    // =========================================================================
    private fun tryNonlinearSubstitution(norm: String, isHi: Boolean): IntegratedPiece? {
        val expr = SymbolicMathHelper.parseExpr(norm) ?: return null

        // Pattern 3a: Quotient k * f'(x) / f(x)  (e.g., 2x/(x^2+1), x/(x^2+4), cos(x)/sin(x), sin(x)/cos(x))
        if (expr is SymbolicMathHelper.Expr.Div) {
            val uExpr = expr.right
            val duExpr = SymbolicMathHelper.simplify(SymbolicMathHelper.differentiateExpr(uExpr, "x"))
            val ratio = constantRatio(expr.left, duExpr)
            if (ratio != null && abs(ratio) > 1e-11) {
                val uPretty = SymbolicMathHelper.formatExpr(uExpr)
                val duPretty = SymbolicMathHelper.formatExpr(duExpr)
                val ans = formatCoefBody(ratio, "ln|$uPretty|")
                return IntegratedPiece(
                    antiderivative = ans,
                    methodHi = "प्रतिस्थापन विधि (u-Substitution: ∫ f'(x)/f(x) dx)",
                    methodEn = "u-Substitution (Logarithmic Derivative Form)",
                    formula = "∫ (f'(x) / f(x)) dx = ln|f(x)| + C",
                    detailSteps = listOf(
                        (if (isHi) "u = $uPretty मानें ⇒ du = ($duPretty) dx" else "Let u = $uPretty ⇒ du = ($duPretty) dx") to "∫ ${formatCoefBody(ratio, "(1/u)")} du",
                        (if (isHi) "समाकलन करने व u का मान वापस रखने पर:" else "Integrate and substitute back u = $uPretty:") to ans
                    )
                )
            }

            // Pattern 3b: ln(x)/x  -> u = ln(x), du = (1/x)dx
            if (expr.left is SymbolicMathHelper.Expr.Call && expr.left.func == "ln" &&
                expr.left.arg is SymbolicMathHelper.Expr.Var && expr.right is SymbolicMathHelper.Expr.Var
            ) {
                return IntegratedPiece(
                    antiderivative = "(1/2)(ln(x))²",
                    methodHi = "प्रतिस्थापन विधि (u-Substitution)",
                    methodEn = "u-Substitution",
                    formula = "∫ u du = u²/2 + C",
                    detailSteps = listOf(
                        (if (isHi) "u = ln(x) मानें ⇒ du = (1/x) dx" else "Let u = ln(x) ⇒ du = (1/x) dx") to "∫ u du = u²/2 = (1/2)(ln(x))²"
                    )
                )
            }
        }

        // Pattern 3c: Product k * g'(x) * F(g(x))
        if (expr is SymbolicMathHelper.Expr.Mul) {
            val candidates = listOf(expr.left to expr.right, expr.right to expr.left)
            for ((outerPart, derivPart) in candidates) {
                // Case: e^(g(x)) * k*g'(x)
                if (outerPart is SymbolicMathHelper.Expr.Pow &&
                    outerPart.base is SymbolicMathHelper.Expr.Var &&
                    outerPart.base.name == "e"
                ) {
                    val g = outerPart.exp
                    val dg = SymbolicMathHelper.simplify(SymbolicMathHelper.differentiateExpr(g, "x"))
                    val ratio = constantRatio(derivPart, dg)
                    if (ratio != null) {
                        val gStr = SymbolicMathHelper.formatExpr(g)
                        val dgStr = SymbolicMathHelper.formatExpr(dg)
                        val ans = formatCoefBody(ratio, "e^($gStr)")
                        return IntegratedPiece(
                            antiderivative = ans,
                            methodHi = "प्रतिस्थापन विधि (u-Substitution)",
                            methodEn = "u-Substitution",
                            formula = "∫ e^u du = e^u + C",
                            detailSteps = listOf(
                                (if (isHi) "u = $gStr मानें ⇒ du = ($dgStr) dx" else "Let u = $gStr ⇒ du = ($dgStr) dx") to "∫ ${formatCoefBody(ratio, "e^u")} du",
                                (if (isHi) "u का मान वापस रखने पर:" else "Integrate and back-substitute u = $gStr:") to ans
                            )
                        )
                    }
                }

                // Case: sin(g(x)) or cos(g(x)) * k*g'(x)
                if (outerPart is SymbolicMathHelper.Expr.Call && outerPart.func in setOf("sin", "cos")) {
                    val g = outerPart.arg
                    val dg = SymbolicMathHelper.simplify(SymbolicMathHelper.differentiateExpr(g, "x"))
                    val ratio = constantRatio(derivPart, dg)
                    if (ratio != null) {
                        val gStr = SymbolicMathHelper.formatExpr(g)
                        val dgStr = SymbolicMathHelper.formatExpr(dg)
                        val ans = if (outerPart.func == "sin") {
                            formatCoefBody(-ratio, "cos($gStr)")
                        } else {
                            formatCoefBody(ratio, "sin($gStr)")
                        }
                        return IntegratedPiece(
                            antiderivative = ans,
                            methodHi = "प्रतिस्थापन विधि (u-Substitution)",
                            methodEn = "u-Substitution",
                            formula = if (outerPart.func == "sin") "∫ sin(u) du = -cos(u) + C" else "∫ cos(u) du = sin(u) + C",
                            detailSteps = listOf(
                                (if (isHi) "u = $gStr मानें ⇒ du = ($dgStr) dx" else "Let u = $gStr ⇒ du = ($dgStr) dx") to "∫ ${formatCoefBody(ratio, "${outerPart.func}(u)")} du",
                                (if (isHi) "समाकलन के बाद u वापस रखने पर:" else "Back-substitute u = $gStr:") to ans
                            )
                        )
                    }
                }

                // Case: (g(x))^n * k*g'(x) (also handles sin(x)*cos(x)!)
                val (gBase, nVal) = when {
                    outerPart is SymbolicMathHelper.Expr.Pow && outerPart.exp is SymbolicMathHelper.Expr.Num ->
                        outerPart.base to outerPart.exp.value
                    outerPart is SymbolicMathHelper.Expr.Call && outerPart.func == "sin" &&
                            derivPart is SymbolicMathHelper.Expr.Call && derivPart.func == "cos" ->
                        outerPart to 1.0
                    else -> null to Double.NaN
                }
                if (gBase != null && nVal.isFinite() && abs(nVal + 1.0) > 1e-9) {
                    val dg = SymbolicMathHelper.simplify(SymbolicMathHelper.differentiateExpr(gBase, "x"))
                    val ratio = constantRatio(derivPart, dg)
                    if (ratio != null) {
                        val gStr = SymbolicMathHelper.formatExpr(gBase)
                        val dgStr = SymbolicMathHelper.formatExpr(dg)
                        val newPow = nVal + 1.0
                        val newCoef = ratio / newPow
                        val baseFormatted = if (gBase is SymbolicMathHelper.Expr.Call) "($gStr)" else "($gStr)"
                        val powSuffix = if (newPow == 2.0) "²" else if (newPow == 3.0) "³" else "^${fmt(newPow)}"
                        val ans = formatCoefBody(newCoef, "$baseFormatted$powSuffix")
                        return IntegratedPiece(
                            antiderivative = ans,
                            methodHi = "प्रतिस्थापन विधि (u-Substitution)",
                            methodEn = "u-Substitution",
                            formula = "∫ uⁿ du = uⁿ⁺¹ / (n + 1) + C",
                            detailSteps = listOf(
                                (if (isHi) "u = $gStr मानें ⇒ du = ($dgStr) dx" else "Let u = $gStr ⇒ du = ($dgStr) dx") to "∫ ${formatCoefBody(ratio, "u^${fmt(nVal)}")} du",
                                (if (isHi) "घात नियम लागू कर u वापस रखने पर:" else "Apply power rule and substitute u = $gStr:") to ans
                            )
                        )
                    }
                }
            }
        }

        return null
    }

    // =========================================================================
    // TECHNIQUE 4: LINEAR U-SUBSTITUTION (f(ax + b))
    // =========================================================================
    private fun tryLinearSubstitution(core: String, coef: Double, isHi: Boolean): IntegratedPiece? {
        // sin(ax+b), cos(ax+b), tan(ax+b), cot(ax+b)
        val callMatch = Regex("""^(sin|cos|tan|cot)\(([^()]+)\)$""", RegexOption.IGNORE_CASE).matchEntire(core)
        if (callMatch != null) {
            val fn = callMatch.groupValues[1].lowercase()
            val lin = parseLinearArg(callMatch.groupValues[2]) ?: return null
            val a = lin.first; val b = lin.second
            if (abs(a) < 1e-12) return null
            val uStr = formatLinear(a, b)
            val isSimpleX = abs(a - 1.0) < 1e-9 && abs(b) < 1e-9

            val (ans, formula) = when (fn) {
                "sin" -> formatCoefBody(-coef / a, "cos($uStr)") to "∫ sin(u) du = -cos(u) + C"
                "cos" -> formatCoefBody(coef / a, "sin($uStr)") to "∫ cos(u) du = sin(u) + C"
                "tan" -> formatCoefBody(-coef / a, "ln|cos($uStr)|") to "∫ tan(u) du = -ln|cos(u)| + C"
                "cot" -> formatCoefBody(coef / a, "ln|sin($uStr)|") to "∫ cot(u) du = ln|sin(u)| + C"
                else -> return null
            }

            return IntegratedPiece(
                antiderivative = ans,
                methodHi = if (isSimpleX) "मानक त्रिकोणमितीय समाकलन" else "रैखिक प्रतिस्थापन (u-Substitution)",
                methodEn = if (isSimpleX) "Standard Trigonometric Integral" else "Linear u-Substitution",
                formula = formula,
                detailSteps = if (isSimpleX) {
                    listOf((if (isHi) "मानक सूत्र $formula लागू करें।" else "Apply standard rule $formula.") to ans)
                } else {
                    listOf(
                        (if (isHi) "u = $uStr मानें ⇒ du = ${fmt(a)} dx ⇒ dx = du / ${fmt(a)}"
                        else "Let u = $uStr ⇒ du = ${fmt(a)} dx ⇒ dx = du / ${fmt(a)}") to "∫ ${formatCoefBody(coef / a, "$fn(u)")} du",
                        (if (isHi) "समाकलन के बाद u = $uStr वापस रखें।" else "Integrate and back-substitute u = $uStr.") to ans
                    )
                }
            )
        }

        // e^(ax+b)
        val expMatch = Regex("""^e\^\(?([^()]+)\)?$""", RegexOption.IGNORE_CASE).matchEntire(core)
        if (expMatch != null) {
            val lin = parseLinearArg(expMatch.groupValues[1]) ?: return null
            val a = lin.first; val b = lin.second
            if (abs(a) < 1e-12) return null
            val uStr = formatLinear(a, b)
            val isSimpleX = abs(a - 1.0) < 1e-9 && abs(b) < 1e-9
            val expPretty = if (isSimpleX) "e^x" else "e^($uStr)"
            val ans = formatCoefBody(coef / a, expPretty)
            return IntegratedPiece(
                antiderivative = ans,
                methodHi = if (isSimpleX) "घातांकीय समाकलन नियम" else "रैखिक प्रतिस्थापन (u-Substitution)",
                methodEn = if (isSimpleX) "Exponential Integration Rule" else "Linear u-Substitution",
                formula = "∫ e^u du = e^u + C",
                detailSteps = if (isSimpleX) {
                    listOf((if (isHi) "∫ e^x dx = e^x + C" else "∫ e^x dx = e^x + C") to ans)
                } else {
                    listOf(
                        (if (isHi) "u = $uStr ⇒ du = ${fmt(a)} dx" else "Let u = $uStr ⇒ du = ${fmt(a)} dx") to ans
                    )
                }
            )
        }

        // (ax+b)^n
        val powMatch = Regex("""^\(([^()]+)\)\^\(?([+-]?\d+(?:\.\d+)?)\)?$""").matchEntire(core)
        if (powMatch != null) {
            val lin = parseLinearArg(powMatch.groupValues[1]) ?: return null
            val n = powMatch.groupValues[2].toDoubleOrNull() ?: return null
            val a = lin.first; val b = lin.second
            if (abs(a) < 1e-12) return null
            val uStr = formatLinear(a, b)
            if (abs(n + 1.0) < 1e-9) {
                val ans = formatCoefBody(coef / a, "ln|$uStr|")
                return IntegratedPiece(
                    antiderivative = ans,
                    methodHi = "रैखिक प्रतिस्थापन (u-Substitution)",
                    methodEn = "Linear u-Substitution",
                    formula = "∫ (1/u) du = ln|u| + C",
                    detailSteps = listOf(
                        (if (isHi) "u = $uStr ⇒ du = ${fmt(a)} dx" else "Let u = $uStr ⇒ du = ${fmt(a)} dx") to ans
                    )
                )
            }
            val newPow = n + 1.0
            val newCoef = coef / (a * newPow)
            val powStr = if (newPow == 2.0) "²" else if (newPow == 3.0) "³" else "^${fmt(newPow)}"
            val ans = formatCoefBody(newCoef, "($uStr)$powStr")
            return IntegratedPiece(
                antiderivative = ans,
                methodHi = "रैखिक प्रतिस्थापन (u-Substitution)",
                methodEn = "Linear u-Substitution",
                formula = "∫ (ax+b)ⁿ dx = (ax+b)ⁿ⁺¹ / [a(n+1)] + C",
                detailSteps = listOf(
                    (if (isHi) "u = $uStr मानें ⇒ du = ${fmt(a)} dx ⇒ ∫ u^${fmt(n)} (du/${fmt(a)})"
                    else "Let u = $uStr ⇒ du = ${fmt(a)} dx ⇒ ∫ u^${fmt(n)} (du/${fmt(a)})") to ans
                )
            )
        }

        // k / (ax + b)
        val recipMatch = Regex("""^(\d+(?:\.\d+)?)/\(?([^()]+)\)?$""").matchEntire(core)
        if (recipMatch != null) {
            val num = recipMatch.groupValues[1].toDoubleOrNull() ?: return null
            val lin = parseLinearArg(recipMatch.groupValues[2]) ?: return null
            val a = lin.first; val b = lin.second
            if (abs(a) < 1e-12) return null
            val uStr = formatLinear(a, b)
            val totalCoef = (coef * num) / a
            val ans = formatCoefBody(totalCoef, "ln|$uStr|")
            return IntegratedPiece(
                antiderivative = ans,
                methodHi = if (abs(a - 1.0) < 1e-9 && abs(b) < 1e-9) "लघुगणकीय समाकलन नियम" else "रैखिक प्रतिस्थापन (u-Substitution)",
                methodEn = if (abs(a - 1.0) < 1e-9 && abs(b) < 1e-9) "Logarithmic Integration Rule" else "Linear u-Substitution",
                formula = "∫ 1/(ax+b) dx = (1/a)ln|ax+b| + C",
                detailSteps = listOf(
                    (if (isHi) "u = $uStr ⇒ du = ${fmt(a)} dx" else "Let u = $uStr ⇒ du = ${fmt(a)} dx") to ans
                )
            )
        }

        return null
    }

    // =========================================================================
    // TECHNIQUE 5: STANDARD ELEMENTARY FORMS
    // =========================================================================
    private fun tryStandardElementary(core: String, coef: Double, isHi: Boolean): IntegratedPiece? {
        // 1 / (1 + x^2) or 1 / (x^2 + 1) -> atan(x)
        val atanRegex = Regex("""^1/\((?:1\+x\^2|x\^2\+1)\)$""", RegexOption.IGNORE_CASE)
        if (atanRegex.matches(core)) {
            val ans = formatCoefBody(coef, "atan(x)")
            return IntegratedPiece(
                antiderivative = ans,
                methodHi = "प्रतिलोम त्रिकोणमितीय समाकलन",
                methodEn = "Inverse Trigonometric Integral",
                formula = "∫ 1/(1 + x²) dx = atan(x) + C",
                detailSteps = listOf((if (isHi) "मानक प्रतिलोम स्पर्शज्या सूत्र लागू करें।" else "Apply standard arctangent integral.") to ans)
            )
        }

        // 1 / sqrt(1 - x^2) -> asin(x)
        if (core.equals("1/sqrt(1-x^2)", ignoreCase = true)) {
            val ans = formatCoefBody(coef, "asin(x)")
            return IntegratedPiece(
                antiderivative = ans,
                methodHi = "प्रतिलोम त्रिकोणमितीय समाकलन",
                methodEn = "Inverse Trigonometric Integral",
                formula = "∫ 1/√(1 - x²) dx = asin(x) + C",
                detailSteps = listOf((if (isHi) "मानक प्रतिलोम ज्या सूत्र लागू करें।" else "Apply standard arcsine integral.") to ans)
            )
        }

        // sec(x)*tan(x) -> sec(x), csc(x)*cot(x) -> -csc(x)
        if (core.equals("sec(x)*tan(x)", ignoreCase = true) || core.equals("tan(x)*sec(x)", ignoreCase = true)) {
            val ans = formatCoefBody(coef, "sec(x)")
            return IntegratedPiece(ans, "मानक त्रिकोणमितीय समाकलन", "Standard Trig Integral", "∫ sec(x)tan(x) dx = sec(x) + C", listOf("∫ sec(x)tan(x) dx = sec(x)" to ans))
        }
        if (core.equals("csc(x)*cot(x)", ignoreCase = true) || core.equals("cot(x)*csc(x)", ignoreCase = true)) {
            val ans = formatCoefBody(-coef, "csc(x)")
            return IntegratedPiece(ans, "मानक त्रिकोणमितीय समाकलन", "Standard Trig Integral", "∫ csc(x)cot(x) dx = -csc(x) + C", listOf("∫ csc(x)cot(x) dx = -csc(x)" to ans))
        }

        // a^x -> a^x / ln(a)
        val axMatch = Regex("""^(\d+(?:\.\d+)?)\^x$""", RegexOption.IGNORE_CASE).matchEntire(core)
        if (axMatch != null) {
            val baseStr = axMatch.groupValues[1]
            val ans = formatCoefBody(coef, "$baseStr^x / ln($baseStr)")
            return IntegratedPiece(
                antiderivative = ans,
                methodHi = "घातांकीय समाकलन नियम (a^x)",
                methodEn = "General Exponential Integral (a^x)",
                formula = "∫ aˣ dx = aˣ / ln(a) + C",
                detailSteps = listOf((if (isHi) "a = $baseStr के लिए मानक सूत्र लागू करें।" else "Apply ∫ a^x dx = a^x / ln(a) with a = $baseStr.") to ans)
            )
        }

        // sqrt(x) -> (2/3)x^(3/2)
        if (core.equals("sqrt(x)", ignoreCase = true)) {
            val ans = formatCoefBody(coef * (2.0 / 3.0), "x^(3/2)")
            return IntegratedPiece(
                antiderivative = ans,
                methodHi = "घात नियम (Power Rule)",
                methodEn = "Power Rule",
                formula = "∫ √x dx = ∫ x^(1/2) dx = (2/3)x^(3/2) + C",
                detailSteps = listOf("√x = x^(1/2) ⇒ (2/3)x^(3/2)" to ans)
            )
        }

        // x or x^n
        if (core.equals("x", ignoreCase = true)) {
            val newCoef = coef / 2.0
            val ans = if (abs(coef - 1.0) < 1e-9) "(1/2)x²"
            else if (abs(coef + 1.0) < 1e-9) "-(1/2)x²"
            else formatCoefBody(newCoef, "x²")
            return IntegratedPiece(ans, "घात नियम (Power Rule)", "Power Rule", "∫ xⁿ dx = xⁿ⁺¹/(n+1) + C", listOf("∫ x dx = x²/2" to ans))
        }

        val powX = Regex("""^x\^\(?([+-]?\d+(?:\.\d+)?)\)?$""", RegexOption.IGNORE_CASE).matchEntire(core)
        if (powX != null) {
            val n = powX.groupValues[1].toDoubleOrNull() ?: return null
            if (abs(n + 1.0) < 1e-9) {
                val ans = formatCoefBody(coef, "ln|x|")
                return IntegratedPiece(ans, "लघुगणकीय नियम", "Logarithmic Rule", "∫ x⁻¹ dx = ln|x| + C", listOf("n = -1 ⇒ ln|x|" to ans))
            }
            val newPow = n + 1.0
            val newCoef = coef / newPow
            val powPart = when (newPow) {
                1.0 -> "x"
                2.0 -> "x²"
                3.0 -> "x³"
                else -> "x^${fmt(newPow)}"
            }
            val ans = formatCoefBody(newCoef, powPart)
            return IntegratedPiece(
                antiderivative = ans,
                methodHi = "घात नियम (Power Rule)",
                methodEn = "Power Rule",
                formula = "∫ xⁿ dx = xⁿ⁺¹ / (n + 1) + C",
                detailSteps = listOf(
                    (if (isHi) "घात नियम: ${fmt(coef)} · x^(${fmt(n)}+1) / (${fmt(n)}+1) = $ans"
                    else "Power rule: ${fmt(coef)} · x^(${fmt(n)}+1) / (${fmt(n)}+1) = $ans") to ans
                )
            )
        }

        return null
    }

    // =========================================================================
    // HELPERS
    // =========================================================================

    private fun extractLeadingScalar(s: String): Pair<Double, String> {
        if (s.startsWith("-")) {
            val rest = s.substring(1)
            val (c, core) = extractLeadingScalar(rest)
            return Pair(-c, core)
        }
        if (s.startsWith("+")) {
            return extractLeadingScalar(s.substring(1))
        }
        // Match leading number followed by '*' or a letter or '(' — but NOT if followed by '^' (e.g. 2^x) or '/' (e.g. 1/x)
        val m = Regex("""^(\d+(?:\.\d+)?)\*?([a-zA-Z(].*)$""").matchEntire(s)
        if (m != null) {
            val num = m.groupValues[1].toDoubleOrNull()
            val rest = m.groupValues[2]
            if (num != null && rest.isNotEmpty() && !rest.startsWith("^") && !rest.startsWith("/")) {
                return Pair(num, rest)
            }
        }
        return Pair(1.0, s)
    }

    private fun parseLinearArg(argStr: String): Pair<Double, Double>? {
        val poly = PolynomialAndEquationHelper.parsePolySide(argStr, "x") ?: return null
        if (poly.degree() != 1) return null
        return Pair(poly.coeff(1), poly.coeff(0))
    }

    private fun formatLinear(a: Double, b: Double): String {
        val aPart = when {
            abs(a - 1.0) < 1e-9 -> "x"
            abs(a + 1.0) < 1e-9 -> "-x"
            else -> "${fmt(a)}x"
        }
        return when {
            abs(b) < 1e-9 -> aPart
            b > 0 -> "$aPart + ${fmt(b)}"
            else -> "$aPart - ${fmt(abs(b))}"
        }
    }

    /**
     * Checks whether `numExpr / denExpr` is a constant k across multiple sample x values.
     */
    private fun constantRatio(numExpr: SymbolicMathHelper.Expr, denExpr: SymbolicMathHelper.Expr): Double? {
        val samples = listOf(0.37, 0.73, 1.29, 1.83, 2.41)
        val ratios = mutableListOf<Double>()
        for (x in samples) {
            val nv = SymbolicMathHelper.evalExpr(numExpr, mapOf("x" to x), trigInDegrees = false)
            val dv = SymbolicMathHelper.evalExpr(denExpr, mapOf("x" to x), trigInDegrees = false)
            if (!nv.isFinite() || !dv.isFinite() || abs(dv) < 1e-9) continue
            ratios.add(nv / dv)
        }
        if (ratios.size < 3) return null
        val first = ratios.first()
        if (ratios.all { abs(it - first) < 1e-6 }) {
            return if (abs(first) < 1e-10) 0.0 else first
        }
        return null
    }

    private fun parseOptionalScalar(s: String): Double? {
        val t = s.trim()
        return when {
            t.isEmpty() || t == "+" -> 1.0
            t == "-" -> -1.0
            else -> t.toDoubleOrNull()
        }
    }

    private fun formatCoefBody(coef: Double, body: String): String {
        if (abs(coef) < 1e-10) return "0"
        if (abs(coef - 1.0) < 1e-9) return body
        if (abs(coef + 1.0) < 1e-9) return "-$body"
        // Render clean simple fractions like 1/2, 1/3, 1/4, 2/3 nicely
        val fracStr = toCleanFractionString(coef)
        return if (fracStr != null) "($fracStr)$body" else "${fmt(coef)}$body"
    }

    private fun toCleanFractionString(v: Double): String? {
        val nearestInt = v.roundToLong()
        if (abs(v - nearestInt) < 1e-7) return null
        for (den in 2..16) {
            val num = (v * den).roundToLong()
            if (abs(v - num.toDouble() / den) < 1e-7) {
                return "$num/$den"
            }
        }
        return null
    }

    private fun combineTerms(t1: String, t2: String): String {
        if (t1 == "0") return t2
        if (t2 == "0") return t1
        return if (t2.startsWith("-")) "$t1 - ${t2.removePrefix("-")}" else "$t1 + $t2"
    }

    private fun stripOuterParens(s: String): String {
        var res = s.trim()
        while (res.startsWith("(") && res.endsWith(")")) {
            var depth = 0
            var wrapsAll = true
            for (i in res.indices) {
                when (res[i]) {
                    '(' -> depth++
                    ')' -> depth--
                }
                if (depth == 0 && i < res.length - 1) {
                    wrapsAll = false
                    break
                }
            }
            if (wrapsAll) res = res.substring(1, res.length - 1).trim() else break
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
                '(' -> { depth++; current.append(ch) }
                ')' -> { depth = (depth - 1).coerceAtLeast(0); current.append(ch) }
                '+' -> {
                    if (depth == 0 && current.isNotEmpty() && current.last() != '^') {
                        terms.add(current.toString())
                        current.clear()
                    } else current.append(ch)
                }
                '-' -> {
                    if (depth == 0 && current.isNotEmpty() && current.last() != '^') {
                        terms.add(current.toString())
                        current.clear()
                        current.append('-')
                    } else current.append(ch)
                }
                else -> current.append(ch)
            }
        }
        if (current.isNotEmpty()) terms.add(current.toString())
        return terms.filter { it.isNotBlank() }
    }

    private fun fmt(d: Double): String = SmartMathEngine.formatNumber(d)
}
