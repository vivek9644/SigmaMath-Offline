package com.example

import com.example.engine.SmartMathEngine
import org.junit.Assert.*
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun testArithmeticAndBODMAS() {
        val sol = SmartMathEngine.solve("-(2 + 3) * 4")
        assertTrue(sol.isSuccess)
        assertEquals("-20", sol.finalAnswer)
        assertTrue(sol.steps.isNotEmpty())
        assertTrue("Execution should be fast under 30ms", sol.executionTimeMs < 30)
    }

    @Test
    fun testArithmeticSqrtAndDivByZero() {
        val solSqrt = SmartMathEngine.solve("sqrt(144) + 3")
        assertTrue(solSqrt.isSuccess)
        assertEquals("15", solSqrt.finalAnswer)

        val solDivZero = SmartMathEngine.solve("10 / 0")
        assertFalse(solDivZero.isSuccess)
    }

    @Test
    fun testPercentage() {
        val sol = SmartMathEngine.solve("25% of 80")
        assertTrue(sol.isSuccess)
        assertEquals("20", sol.finalAnswer)
        assertNotNull(sol.verificationProof)
    }

    @Test
    fun testMixedFraction() {
        val sol = SmartMathEngine.solve("3 1/2 + 2 1/4")
        assertTrue(sol.isSuccess)
        assertTrue(sol.finalAnswer.contains("5 3/4") || sol.finalAnswer.contains("23/4"))
    }

    @Test
    fun testLinearEquationAndParens() {
        val sol = SmartMathEngine.solve("3x + 5 = 2x + 15")
        assertTrue(sol.isSuccess)
        assertEquals("x = 10", sol.finalAnswer)
        assertTrue(sol.verificationProof?.contains("Proven") == true)
        assertTrue(sol.canGraph)

        val solParens = SmartMathEngine.solve("2(x + 3) = 10")
        assertTrue(solParens.isSuccess)
        assertEquals("x = 2", solParens.finalAnswer)
    }

    @Test
    fun testQuadraticEquationAndFactoring() {
        val sol = SmartMathEngine.solve("x^2 - 5x + 6 = 0")
        assertTrue(sol.isSuccess)
        assertTrue(sol.finalAnswer.contains("2") && sol.finalAnswer.contains("3"))
        assertEquals(2, sol.roots.size)
        assertTrue(sol.alternateSteps.isNotEmpty())

        val solDefault = SmartMathEngine.solve("2x^2 + 5x - 12 = 0")
        assertTrue(solDefault.isSuccess)
        assertTrue(solDefault.finalAnswer.contains("1.5") && solDefault.finalAnswer.contains("-4"))

        val solFactor = SmartMathEngine.solve("x^2 + 5x + 6")
        assertTrue(solFactor.isSuccess)
        assertTrue(solFactor.finalAnswer.contains("x + 2") && solFactor.finalAnswer.contains("x + 3"))
    }

    @Test
    fun testSimultaneousEquations2VarAndConstants() {
        val sol = SmartMathEngine.solve("2x + 3y = 13, x - y = -1")
        assertTrue(sol.isSuccess)
        assertEquals("x = 2, y = 3", sol.finalAnswer)
        assertEquals("Cramer's Rule (Determinant Method)", sol.alternateMethodNameEn)

        val solLhsConst = SmartMathEngine.solve("2x + y - 5 = 0, x - y - 1 = 0")
        assertTrue(solLhsConst.isSuccess)
        assertEquals("x = 2, y = 1", solLhsConst.finalAnswer)

        val solPartialVars = SmartMathEngine.solve("x + y = 5, 2x = 6")
        assertTrue(solPartialVars.isSuccess)
        assertEquals("x = 3, y = 2", solPartialVars.finalAnswer)
    }

    @Test
    fun testPolynomialExpansion() {
        val sol = SmartMathEngine.solve("(x + 2)(x - 3)")
        assertTrue(sol.isSuccess)
        assertTrue(sol.finalAnswer.contains("x²") || sol.finalAnswer.contains("x^2"))

        val solSq = SmartMathEngine.solve("(2x + 3)²")
        assertTrue(solSq.isSuccess)
        assertTrue(solSq.finalAnswer.contains("4x²") && solSq.finalAnswer.contains("12x"))
    }

    @Test
    fun testDerivativeCalculusAndRules() {
        val sol = SmartMathEngine.solve("d/dx(3x^3 - 5x + 2)")
        assertTrue(sol.isSuccess)
        assertTrue(sol.finalAnswer.contains("9x²") || sol.finalAnswer.contains("9x^2"))
        assertTrue(sol.finalAnswer.contains("5"))

        val solProd = SmartMathEngine.solve("d/dx(x * sin(x))")
        assertTrue(solProd.isSuccess)
        assertTrue(solProd.finalAnswer.contains("sin(x)") && solProd.finalAnswer.contains("cos(x)"))

        val solQuot = SmartMathEngine.solve("d/dx(sin(x)/x)")
        assertTrue(solQuot.isSuccess)
        assertTrue(solQuot.finalAnswer.contains("cos(x)") && solQuot.finalAnswer.contains("sin(x)"))

        val solChain = SmartMathEngine.solve("d/dx(sin(x^2))")
        assertTrue(solChain.isSuccess)
        assertTrue(solChain.finalAnswer.contains("2x") && solChain.finalAnswer.contains("cos(x^2)"))
    }

    @Test
    fun testIntegralAndLimitsCalculus() {
        val sol = SmartMathEngine.solve("∫ (3x^2 + 2x) dx")
        assertTrue(sol.isSuccess)
        assertTrue(sol.finalAnswer.contains("x^3") || sol.finalAnswer.contains("x³"))
        assertTrue(sol.finalAnswer.contains("+ C"))

        val solLim0 = SmartMathEngine.solve("lim x->0 sin(x)/x")
        assertTrue(solLim0.isSuccess)
        assertEquals("1", solLim0.finalAnswer)

        val solLimHole = SmartMathEngine.solve("lim x->2 (x^2 - 4)/(x - 2)")
        assertTrue(solLimHole.isSuccess)
        assertEquals("4", solLimHole.finalAnswer)

        val solLimDirect = SmartMathEngine.solve("lim x->3 (x^2 + 1)")
        assertTrue(solLimDirect.isSuccess)
        assertEquals("10", solLimDirect.finalAnswer)
    }

    @Test
    fun testTrigonometryAndConversions() {
        val solId = SmartMathEngine.solve("sin^2(x) + cos^2(x)")
        assertTrue(solId.isSuccess)
        assertEquals("1", solId.finalAnswer)

        val solAngle = SmartMathEngine.solve("Sin(30 deg)")
        assertTrue(solAngle.isSuccess)
        assertTrue(solAngle.finalAnswer.contains("1/2") || solAngle.finalAnswer.contains("0.5"))

        val solPi = SmartMathEngine.solve("cos(2pi/3)")
        assertTrue(solPi.isSuccess)
        assertTrue(solPi.finalAnswer.contains("-1/2") || solPi.finalAnswer.contains("-0.5"))

        val solDegToRad = SmartMathEngine.solve("180 deg to rad")
        assertTrue(solDegToRad.isSuccess)
        assertTrue(solDegToRad.finalAnswer.contains("3.14159"))

        val solRadToDeg = SmartMathEngine.solve("pi/3 rad to deg")
        assertTrue(solRadToDeg.isSuccess)
        assertEquals("60°", solRadToDeg.finalAnswer)
    }

    @Test
    fun testMatricesAllOperations() {
        val solDet = SmartMathEngine.solve("Det([2 3; 1 4])")
        assertTrue(solDet.isSuccess)
        assertEquals("5", solDet.finalAnswer)

        val solInv2 = SmartMathEngine.solve("inv([2 1; 3 4])")
        assertTrue(solInv2.isSuccess)
        assertTrue(solInv2.finalAnswer.contains(";"))

        val solInv3 = SmartMathEngine.solve("inv([1 2 3; 0 1 4; 5 6 0])")
        assertTrue(solInv3.isSuccess)
        assertTrue(solInv3.finalAnswer.contains("-24") && solInv3.finalAnswer.contains("18"))

        val solAdd = SmartMathEngine.solve("[1 2; 3 4] + [5 6; 7 8]")
        assertTrue(solAdd.isSuccess)
        assertEquals("[6 8; 10 12]", solAdd.finalAnswer)

        val solSub = SmartMathEngine.solve("[5 6; 7 8] - [1 2; 3 4]")
        assertTrue(solSub.isSuccess)
        assertEquals("[4 4; 4 4]", solSub.finalAnswer)
    }

    @Test
    fun testCombinatoricsAndLargeFactorial() {
        val solFact = SmartMathEngine.solve("5!")
        assertEquals("120", solFact.finalAnswer)

        val solZeroFact = SmartMathEngine.solve("0!")
        assertEquals("1", solZeroFact.finalAnswer)
        assertFalse(solZeroFact.verificationProof?.contains("-1!") == true)

        val solLargeFact = SmartMathEngine.solve("25!")
        assertTrue(solLargeFact.isSuccess)
        assertEquals("15511210043330985984000000", solLargeFact.finalAnswer)

        val solNcr = SmartMathEngine.solve("nCr(5, 2)")
        assertEquals("10", solNcr.finalAnswer)

        val solShortNcr = SmartMathEngine.solve("5C2")
        assertTrue(solShortNcr.isSuccess)
        assertEquals("10", solShortNcr.finalAnswer)

        val solShortNpr = SmartMathEngine.solve("5P2")
        assertTrue(solShortNpr.isSuccess)
        assertEquals("20", solShortNpr.finalAnswer)
    }

    @Test
    fun testLogarithmsAndExponentials() {
        val solLog = SmartMathEngine.solve("log(100)")
        assertEquals("2", solLog.finalAnswer)

        val solLog2 = SmartMathEngine.solve("log2(64)")
        assertEquals("6", solLog2.finalAnswer)

        val solExp = SmartMathEngine.solve("2^(2x) = 32")
        assertTrue(solExp.isSuccess)
        assertEquals("x = 2.5", solExp.finalAnswer)

        val solExp2 = SmartMathEngine.solve("3^(x+1) = 27")
        assertTrue(solExp2.isSuccess)
        assertEquals("x = 2", solExp2.finalAnswer)

        val solInvalidLog = SmartMathEngine.solve("log(-5)")
        assertFalse(solInvalidLog.isSuccess)
    }

    @Test
    fun testSimpleFractionAndSurdSimplification() {
        val solFrac = SmartMathEngine.solve("3/4 + 2/5")
        assertTrue(solFrac.isSuccess)
        assertEquals("23/20 (1.15)", solFrac.finalAnswer)
        assertTrue(solFrac.verificationProof?.contains("23/20") == true)

        val solFracDivZero = SmartMathEngine.solve("1/2 / 0/3")
        assertFalse(solFracDivZero.isSuccess)

        val solSurd = SmartMathEngine.solve("sqrt(50)")
        assertTrue(solSurd.isSuccess)
        assertTrue(solSurd.finalAnswer.contains("5√2"))

        val solPerfectSurd = SmartMathEngine.solve("sqrt(16)")
        assertTrue(solPerfectSurd.isSuccess)
        assertEquals("4", solPerfectSurd.finalAnswer)
    }

    @Test
    fun testIntegrationByPartsAndExpSubstitution() {
        val solXeX = SmartMathEngine.solve("int(x*e^x dx)")
        assertTrue(solXeX.isSuccess)
        assertEquals("e^x(x - 1) + C", solXeX.finalAnswer)

        val solLnX = SmartMathEngine.solve("int(ln(x) dx)")
        assertTrue(solLnX.isSuccess)
        assertEquals("x·ln(x) - x + C", solLnX.finalAnswer)

        val solXSin = SmartMathEngine.solve("int(x*sin(x) dx)")
        assertTrue(solXSin.isSuccess)
        assertEquals("sin(x) - x·cos(x) + C", solXSin.finalAnswer)

        val solXCos = SmartMathEngine.solve("int(x*cos(x) dx)")
        assertTrue(solXCos.isSuccess)
        assertEquals("x·sin(x) + cos(x) + C", solXCos.finalAnswer)

        val solExpSub = SmartMathEngine.solve("int(e^(2x) dx)")
        assertTrue(solExpSub.isSuccess)
        assertEquals("(1/2)e^(2x) + C", solExpSub.finalAnswer)
    }

    @Test
    fun testFormulaSeedDataIntegrity() {
        val formulas = com.example.data.FormulaSeedData.getInitialFormulas()
        assertEquals(62, formulas.size)
        val categories = formulas.map { it.category }.toSet()
        assertEquals(
            setOf("Algebra", "Trigonometry", "Calculus", "Matrices", "Statistics", "Geometry", "Logarithms", "Coordinate"),
            categories
        )
        assertEquals(formulas.size, formulas.map { it.titleEn }.toSet().size)
        assertTrue(formulas.all { it.titleEn.isNotBlank() && it.titleHi.isNotBlank() && it.formula.isNotBlank() })
    }

    @Test
    fun testRegressionImplicitMultPercentAndRightAssociativePower() {
        val solImpl1 = SmartMathEngine.solve("2(3+4)")
        assertTrue(solImpl1.isSuccess)
        assertEquals("14", solImpl1.finalAnswer)

        val solImpl2 = SmartMathEngine.solve("(2+3)(4+5)")
        assertTrue(solImpl2.isSuccess)
        assertEquals("45", solImpl2.finalAnswer)

        val solPct1 = SmartMathEngine.solve("50%")
        assertTrue(solPct1.isSuccess)
        assertEquals("0.5", solPct1.finalAnswer)

        val solPct2 = SmartMathEngine.solve("200 * 15%")
        assertTrue(solPct2.isSuccess)
        assertEquals("30", solPct2.finalAnswer)

        val solPow = SmartMathEngine.solve("2^3^2")
        assertTrue(solPow.isSuccess)
        assertEquals("512", solPow.finalAnswer)
    }

    @Test
    fun testRegressionCalculusSumMultipleSignedExpAndUnaryLimit() {
        val solSumDeriv = SmartMathEngine.solve("d/dx(x^2 + sin(x))")
        assertTrue(solSumDeriv.isSuccess)
        assertTrue("Expected 2x + cos(x) in ${solSumDeriv.finalAnswer}",
            solSumDeriv.finalAnswer.contains("2x") && solSumDeriv.finalAnswer.contains("cos(x)"))

        val solConstMult = SmartMathEngine.solve("d/dx(2*sin(x))")
        assertTrue(solConstMult.isSuccess)
        assertTrue(solConstMult.finalAnswer.contains("2") && solConstMult.finalAnswer.contains("cos(x)"))

        val solSumInt = SmartMathEngine.solve("int((3x^2 + cos(x)) dx)")
        assertTrue(solSumInt.isSuccess)
        assertTrue(solSumInt.finalAnswer.contains("x") && solSumInt.finalAnswer.contains("sin(x)") && solSumInt.finalAnswer.contains("+ C"))

        val solNegExpInt = SmartMathEngine.solve("int(e^(-2x) dx)")
        assertTrue(solNegExpInt.isSuccess)
        assertTrue(solNegExpInt.finalAnswer.contains("-1/2") && solNegExpInt.finalAnswer.contains("e^(-2x)"))

        val solUnaryLim = SmartMathEngine.solve("lim x->2 (-x^2 + 4)/(x - 2)")
        assertTrue(solUnaryLim.isSuccess)
        assertEquals("-4", solUnaryLim.finalAnswer)
    }

    @Test
    fun testRegressionStatsTrigAlgebraAndLogarithms() {
        val solStats = SmartMathEngine.solve("stats(10 20 30)")
        assertTrue(solStats.isSuccess)
        assertTrue(solStats.finalAnswer.contains("Mean: 20"))

        val solCompoundTrig = SmartMathEngine.solve("sin(30 deg) + cos(60 deg)")
        assertTrue(solCompoundTrig.isSuccess)
        assertEquals("1", solCompoundTrig.finalAnswer)

        val solBinom = SmartMathEngine.solve("(2 + x)(3 - x)")
        assertTrue(solBinom.isSuccess)
        assertTrue(solBinom.finalAnswer.contains("6") && (solBinom.finalAnswer.contains("x²") || solBinom.finalAnswer.contains("x^2")))

        val solSingleMultiVar = SmartMathEngine.solve("2x + 3y = 5")
        assertFalse("Single equation with x and y should not silently drop y", solSingleMultiVar.isSuccess)

        val solLogExpr = SmartMathEngine.solve("log(10 * 100)")
        assertTrue(solLogExpr.isSuccess)
        assertEquals("3", solLogExpr.finalAnswer)
    }
}
