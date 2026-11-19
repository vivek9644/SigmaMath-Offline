package com.sigmamath.solver

import com.sigmamath.solver.data.engine.PolynomialAndEquationHelper
import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.data.engine.WordProblemSolver
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive verification suite covering all Offline Math Engine bug fixes,
 * Advanced Calculus upgrades, 3x3 Matrix/System solvers, Exact Multi-Term Fractions,
 * Semantic Word Problem fixes, and new Word Problem domains (Hindi & English).
 */
class AdvancedEngineUpgradeTest {

    // =========================================================================
    // 1. LINEAR EQUATIONS WITH FRACTIONS / DIVISION
    // =========================================================================
    @Test
    fun linearEquationsWithFractions_solveAccurately() {
        val sol1 = SmartMathEngine.solve("x/2 + 3 = 5", "en")
        assertFalse("Should not be offline limited", SmartMathEngine.isOfflineLimited(sol1))
        assertTrue("Expected x = 4, got: ${sol1.finalAnswer}", sol1.finalAnswer.contains("x = 4"))

        val sol2 = SmartMathEngine.solve("(x + 1)/3 = 2", "hi")
        assertTrue("Expected x = 5, got: ${sol2.finalAnswer}", sol2.finalAnswer.contains("x = 5"))

        val sol3 = SmartMathEngine.solve("(2x - 1)/4 + x/2 = 3", "en")
        // (2x - 1)/4 + 2x/4 = 3 => 4x - 1 = 12 => x = 3.25
        assertTrue("Expected x = 3.25, got: ${sol3.finalAnswer}", sol3.finalAnswer.contains("3.25"))
    }

    // =========================================================================
    // 2. LINEAR SYSTEMS (TRANSPOSITION, 0x FIX, AND 3x3 SYSTEMS)
    // =========================================================================
    @Test
    fun systemOf2Equations_handlesFullTranspositionAndZeroCoeff() {
        // 2x + y - 5 = 0  => 2x + y = 5
        // x = 2y + 3      => x - 2y = 3  ==> x = 13/5 = 2.6, y = -0.2
        val sol1 = SmartMathEngine.solve("2x + y - 5 = 0, x = 2y + 3", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(sol1))
        assertTrue("Expected x = 2.6, got: ${sol1.finalAnswer}", sol1.finalAnswer.contains("2.6"))
        assertTrue("Expected y = -0.2, got: ${sol1.finalAnswer}", sol1.finalAnswer.contains("-0.2"))

        // 0x + 2y = 6, x + y = 5  ==> y = 3, x = 2 (tests 0x does NOT silently become 1x!)
        val sol2 = SmartMathEngine.solve("0x + 2y = 6, x + y = 5", "hi")
        assertFalse(SmartMathEngine.isOfflineLimited(sol2))
        assertTrue("Expected x = 2, got: ${sol2.finalAnswer}", sol2.finalAnswer.contains("x = 2"))
        assertTrue("Expected y = 3, got: ${sol2.finalAnswer}", sol2.finalAnswer.contains("y = 3"))
    }

    @Test
    fun systemOf3Equations_solves3x3ViaCramer() {
        // x + y + z = 6; 2x - y + z = 3; x + 2y - z = 2  ==> x = 1, y = 2, z = 3
        val sol = SmartMathEngine.solve("x + y + z = 6; 2x - y + z = 3; x + 2y - z = 2", "hi")
        assertFalse(SmartMathEngine.isOfflineLimited(sol))
        assertTrue("Expected x = 1, got: ${sol.finalAnswer}", sol.finalAnswer.contains("x = 1"))
        assertTrue("Expected y = 2, got: ${sol.finalAnswer}", sol.finalAnswer.contains("y = 2"))
        assertTrue("Expected z = 3, got: ${sol.finalAnswer}", sol.finalAnswer.contains("z = 3"))
    }

    // =========================================================================
    // 3. MATRIX OPERATIONS (3x3 DET, 3x3 INV, 2x2 & 3x3 TRACE, MALFORMED REJECT)
    // =========================================================================
    @Test
    fun matrixOperations_3x3DetInvAndTraceWorkCorrectly() {
        // det([1,2,3; 0,4,5; 1,0,6]) = 1(24-0) - 2(0-5) + 3(0-4) = 24 + 10 - 12 = 22
        val det3 = SmartMathEngine.solve("det([1, 2, 3; 0, 4, 5; 1, 0, 6])", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(det3))
        assertTrue("Expected det = 22, got: ${det3.finalAnswer}", det3.finalAnswer.contains("22"))

        // trace([4, 2; 1, 3]) = 4 + 3 = 7 (must NOT fall through to det = 10!)
        val trace2 = SmartMathEngine.solve("trace([4, 2; 1, 3])", "hi")
        assertFalse(SmartMathEngine.isOfflineLimited(trace2))
        assertTrue("Expected trace = 7, got: ${trace2.finalAnswer}", trace2.finalAnswer.contains("trace = 7"))

        // trace 3x3: 4 + 5 + 6 = 15
        val trace3 = SmartMathEngine.solve("trace([4, 2, 1; 0, 5, 3; 2, 1, 6])", "en")
        assertTrue("Expected trace = 15, got: ${trace3.finalAnswer}", trace3.finalAnswer.contains("trace = 15"))

        // 3x3 Inverse of [1,2,3; 0,1,4; 5,6,0] (det = 1) -> [-24, 18, 5; 20, -15, -4; -5, 4, 1]
        val inv3 = SmartMathEngine.solve("inv([1, 2, 3; 0, 1, 4; 5, 6, 0])", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(inv3))
        assertTrue("Expected -24 in inverse, got: ${inv3.finalAnswer}", inv3.finalAnswer.contains("-24"))
        assertTrue("Expected 18 in inverse, got: ${inv3.finalAnswer}", inv3.finalAnswer.contains("18"))

        // Malformed non-square 2x3 matrix must be cleanly rejected, NOT truncated to 2x2
        val badMat = SmartMathEngine.solve("det([1, 2, 3; 4, 5, 6])", "en")
        assertTrue("Non-square matrix must not return a fake 2x2 det", SmartMathEngine.isOfflineLimited(badMat))
    }

    // =========================================================================
    // 4. UNEXPANDED / FACTORED QUADRATIC EQUATIONS
    // =========================================================================
    @Test
    fun quadraticEquations_expandBracketsAndFactors() {
        // (x + 1)^2 = 4  => x = 1, x = -3
        val q1 = SmartMathEngine.solve("(x + 1)^2 = 4", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(q1))
        assertTrue("Expected x = 1 and x = -3, got: ${q1.finalAnswer}", q1.finalAnswer.contains("1") && q1.finalAnswer.contains("-3"))

        // x(x - 3) = 10 => x^2 - 3x - 10 = 0 => x = 5, x = -2
        val q2 = SmartMathEngine.solve("x(x - 3) = 10", "hi")
        assertFalse(SmartMathEngine.isOfflineLimited(q2))
        assertTrue("Expected 5 and -2, got: ${q2.finalAnswer}", q2.finalAnswer.contains("5") && q2.finalAnswer.contains("-2"))

        // (x - 2)(x + 3) = 0 => x = 2, x = -3
        val q3 = SmartMathEngine.solve("(x - 2)(x + 3) = 0", "en")
        assertTrue("Expected 2 and -3, got: ${q3.finalAnswer}", q3.finalAnswer.contains("2") && q3.finalAnswer.contains("-3"))
    }

    // =========================================================================
    // 5. MULTI-FACTOR POLYNOMIAL EXPANSION & BINOMIAL UP TO n=6
    // =========================================================================
    @Test
    fun polynomialExpansion_supports3FactorsAndHigherPowers() {
        // (x + 1)(x + 2)(x + 3) = x³ + 6x² + 11x + 6
        val p1 = SmartMathEngine.solve("(x + 1)(x + 2)(x + 3)", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(p1))
        assertTrue("Expected x³ + 6x² + 11x + 6, got: ${p1.finalAnswer}",
            p1.finalAnswer.contains("x³") && p1.finalAnswer.contains("6x²") && p1.finalAnswer.contains("11x") && p1.finalAnswer.contains("6"))

        // (x + 1)^5 = x^5 + 5x^4 + 10x³ + 10x² + 5x + 1
        val p2 = SmartMathEngine.solve("(x + 1)^5", "hi")
        assertFalse(SmartMathEngine.isOfflineLimited(p2))
        assertTrue("Expected x^5 and 10x³, got: ${p2.finalAnswer}", p2.finalAnswer.contains("x^5") && p2.finalAnswer.contains("10x³"))
    }

    // =========================================================================
    // 6. LOGARITHMIC EQUATIONS
    // =========================================================================
    @Test
    fun logarithmicEquations_solveAndVerifyDomain() {
        val l1 = SmartMathEngine.solve("log(x) = 2", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(l1))
        assertTrue("Expected x = 100, got: ${l1.finalAnswer}", l1.finalAnswer.contains("x = 100"))

        val l2 = SmartMathEngine.solve("ln(2x + 1) = 0", "hi")
        assertFalse(SmartMathEngine.isOfflineLimited(l2))
        assertTrue("Expected x = 0, got: ${l2.finalAnswer}", l2.finalAnswer.contains("x = 0"))

        val l3 = SmartMathEngine.solve("log2(x - 3) = 4", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(l3))
        assertTrue("Expected x = 19, got: ${l3.finalAnswer}", l3.finalAnswer.contains("x = 19"))
    }

    // =========================================================================
    // 7. EXACT MULTI-TERM FRACTIONS
    // =========================================================================
    @Test
    fun exactMultiTermFractions_returnReducedFractionsWithLcd() {
        // 1/2 + 1/3 + 1/4 = 13/12 (1 1/12)
        val f1 = SmartMathEngine.solve("1/2 + 1/3 + 1/4", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(f1))
        assertTrue("Expected 13/12, got: ${f1.finalAnswer}", f1.finalAnswer.contains("13/12"))

        // 2/3 + 1/4 - 1/6 = 9/12 = 3/4
        val f2 = SmartMathEngine.solve("2/3 + 1/4 - 1/6", "hi")
        assertTrue("Expected 3/4, got: ${f2.finalAnswer}", f2.finalAnswer.contains("3/4"))

        // 1/2 + 2/3 * 3/4 = 1/2 + 1/2 = 1 (BODMAS precedence!)
        val f3 = SmartMathEngine.solve("1/2 + 2/3 * 3/4", "en")
        assertTrue("Expected 1, got: ${f3.finalAnswer}", f3.finalAnswer.trim() == "1")
    }

    // =========================================================================
    // 8. CALCULUS: QUOTIENT RULE & ADVANCED SYMBOLIC INTEGRATION
    // =========================================================================
    @Test
    fun calculus_quotientRuleAndAdvancedIntegration() {
        // Quotient rule step breakdown
        val deriv = SmartMathEngine.solve("d/dx(x / (x + 1))", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(deriv))
        assertTrue("Should show Quotient Rule formula, got: ${deriv.formulaUsed}", deriv.formulaUsed?.contains("u/v") == true)
        assertTrue("Should include explicit Quotient Rule step", deriv.steps.any { it.title.contains("Quotient", ignoreCase = true) })

        // Integration by Parts: ∫ x*e^x dx = x·e^x - e^x + C
        val ibp1 = SmartMathEngine.solve("∫ (x*e^x) dx", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(ibp1))
        assertTrue("Expected x·e^x - e^x + C, got: ${ibp1.finalAnswer}", ibp1.finalAnswer.contains("x·e^x") && ibp1.finalAnswer.contains("e^x"))

        // Integration by Parts: ∫ ln(x) dx = x·ln(x) - x + C
        val ibp2 = SmartMathEngine.solve("∫ ln(x) dx", "hi")
        assertFalse(SmartMathEngine.isOfflineLimited(ibp2))
        assertTrue("Expected x·ln(x) - x + C, got: ${ibp2.finalAnswer}", ibp2.finalAnswer.contains("x·ln(x)") && ibp2.finalAnswer.contains("- x"))

        // Linear u-Substitution: ∫ sin(3x + 1) dx = -(1/3)cos(3x + 1) + C
        val sub1 = SmartMathEngine.solve("∫ sin(3x + 1) dx", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(sub1))
        assertTrue("Expected cos(3x + 1) with -1/3, got: ${sub1.finalAnswer}", sub1.finalAnswer.contains("cos(3x + 1)") && sub1.finalAnswer.contains("1/3"))

        // Nonlinear u-Substitution: ∫ 2x/(x^2 + 1) dx = ln|x² + 1| + C
        val sub2 = SmartMathEngine.solve("∫ (2x/(x^2 + 1)) dx", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(sub2))
        assertTrue("Expected ln|x² + 1|, got: ${sub2.finalAnswer}", sub2.finalAnswer.contains("ln|"))

        // Trig Power: ∫ sin^2(x) dx = (1/2)x - (1/4)sin(2x) + C
        val trig1 = SmartMathEngine.solve("∫ sin^2(x) dx", "hi")
        assertFalse(SmartMathEngine.isOfflineLimited(trig1))
        assertTrue("Expected (1/2)x and sin(2x), got: ${trig1.finalAnswer}", trig1.finalAnswer.contains("1/2") && trig1.finalAnswer.contains("sin(2x)"))

        // Trig Power: ∫ cos^2(x) dx = (1/2)x + (1/4)sin(2x) + C
        val trig2 = SmartMathEngine.solve("∫ cos^2(x) dx", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(trig2))
        assertTrue("Expected + (1/4)sin(2x), got: ${trig2.finalAnswer}", trig2.finalAnswer.contains("sin(2x)"))
    }

    // =========================================================================
    // 9. WORD PROBLEM SOLVER: ORDER-INDEPENDENT SEMANTICS & 4 NEW DOMAINS
    // =========================================================================
    @Test
    fun wordProblems_reorderedSentenceSemanticsWorkAccurately() {
        // Reordered Hindi Simple Interest: Time before Rate before Principal
        val si = WordProblemSolver.solveOrNull("3 वर्ष के लिए 5% दर से 2000 रुपये का साधारण ब्याज ज्ञात करें", isHi = true)
        assertNotNull("Should solve reordered SI", si)
        // SI = 2000 * 5 * 3 / 100 = 300
        assertTrue("Expected SI = ₹300, got: ${si!!.finalAnswer}", si.finalAnswer.contains("300"))

        // Reordered Profit & Loss: SP mentioned before CP!
        val pl = WordProblemSolver.solveOrNull("एक वस्तु 600 रुपये में बेची गई जिसका क्रय मूल्य 500 रुपये था, लाभ प्रतिशत बताओ", isHi = true)
        assertNotNull("Should solve reordered Profit/Loss", pl)
        // Profit = 100 / 500 = 20%
        assertTrue("Expected लाभ = 20%, got: ${pl!!.finalAnswer}", pl.finalAnswer.contains("लाभ") && pl.finalAnswer.contains("20%"))

        // Reordered Age Sum & Difference: Difference before Sum
        val age = WordProblemSolver.solveOrNull("दो मित्रों की आयु का अंतर 8 वर्ष और योग 40 वर्ष है", isHi = true)
        assertNotNull("Should solve reordered Age problem", age)
        assertTrue("Expected 24 & 16, got: ${age!!.finalAnswer}", age.finalAnswer.contains("24") && age.finalAnswer.contains("16"))
    }

    @Test
    fun wordProblems_newDomainsMensurationBoatProbabilityMixture() {
        // 1. Mensuration (Circle & Cylinder)
        val circle = SmartMathEngine.solve("Find the area of a circle with radius 7", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(circle))
        assertTrue("Expected ~153.938, got: ${circle.finalAnswer}", circle.finalAnswer.contains("153.93"))

        val cyl = SmartMathEngine.solve("एक बेलन की त्रिज्या 7 सेमी और ऊँचाई 10 सेमी है, आयतन ज्ञात करें", "hi")
        assertFalse(SmartMathEngine.isOfflineLimited(cyl))
        assertTrue("Expected ~1539.38, got: ${cyl.finalAnswer}", cyl.finalAnswer.contains("1539.3"))

        // 2. Boat & Stream
        val boat1 = SmartMathEngine.solve("शांत जल में नाव की चाल 10 km/h और धारा की चाल 2 km/h है। 24 किमी प्रतिकूल जाने में कितना समय लगेगा?", "hi")
        assertFalse(SmartMathEngine.isOfflineLimited(boat1))
        // Upstream = 10 - 2 = 8 km/h => 24 / 8 = 3 hours
        assertTrue("Expected 3 घंटे, got: ${boat1.finalAnswer}", boat1.finalAnswer.contains("3"))

        val boat2 = SmartMathEngine.solve("Downstream speed of a boat is 16 km/h and upstream speed is 10 km/h. Find boat and stream speed.", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(boat2))
        assertTrue("Expected Boat = 13, Stream = 3, got: ${boat2.finalAnswer}", boat2.finalAnswer.contains("13") && boat2.finalAnswer.contains("3"))

        // 3. Probability (Balls, Dice, Cards)
        val probBalls = SmartMathEngine.solve("A bag has 4 red and 6 blue balls. What is the probability of drawing a red ball?", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(probBalls))
        assertTrue("Expected 2/5, got: ${probBalls.finalAnswer}", probBalls.finalAnswer.contains("2/5"))

        val probDice = SmartMathEngine.solve("दो पासे फेंकने पर योग 7 आने की प्रायिकता क्या होगी?", "hi")
        assertFalse(SmartMathEngine.isOfflineLimited(probDice))
        assertTrue("Expected 1/6, got: ${probDice.finalAnswer}", probDice.finalAnswer.contains("1/6"))

        val probCards = SmartMathEngine.solve("52 ताश के पत्तों में से एक इक्का निकालने की प्रायिकता", "hi")
        assertFalse(SmartMathEngine.isOfflineLimited(probCards))
        assertTrue("Expected 1/13, got: ${probCards.finalAnswer}", probCards.finalAnswer.contains("1/13"))

        // 4. Mixture & Alligation
        val mix1 = SmartMathEngine.solve("60 लीटर दूध और पानी के मिश्रण में अनुपात 2:1 है, कितना पानी मिलाएँ कि अनुपात 1:2 हो जाए?", "hi")
        assertFalse(SmartMathEngine.isOfflineLimited(mix1))
        // Milk = 40, Water = 20. For 1:2 => Water needs to be 80 => add 60 liters!
        assertTrue("Expected 60 लीटर, got: ${mix1.finalAnswer}", mix1.finalAnswer.contains("60"))

        val allig = SmartMathEngine.solve("In what ratio must rice at 40 and 60 be mixed to get a mixture worth 48?", "en")
        assertFalse(SmartMathEngine.isOfflineLimited(allig))
        // (60 - 48) : (48 - 40) = 12 : 8 = 3 : 2
        assertTrue("Expected 3 : 2, got: ${allig.finalAnswer}", allig.finalAnswer.contains("3 : 2"))
    }

    @Test
    fun liveQueryDomainBadge_detectsUpgradedDomains() {
        val b1 = PolynomialAndEquationHelper.detectLiveBadge("det([1,2,3;0,4,5;1,0,6])")
        assertNotNull(b1)
        assertTrue(b1!!.labelEn.contains("3×3"))

        val b2 = PolynomialAndEquationHelper.detectLiveBadge("log2(x - 3) = 4")
        assertNotNull(b2)
        assertTrue(b2!!.labelEn.contains("Log Equation"))
    }
}
