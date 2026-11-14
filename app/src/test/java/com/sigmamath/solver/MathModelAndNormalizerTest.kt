package com.sigmamath.solver

import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.data.model.SolutionStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MathModelAndNormalizerTest {

    @Test
    fun testMathSolutionStructure() {
        val solution = MathSolution(
            problem = "x^2 - 9 = 0",
            category = "Algebra",
            finalAnswer = "x = ±3",
            approach = "Quadratic factoring",
            steps = listOf(
                SolutionStep(1, "Factor difference of squares", "Apply formula", "(x-3)(x+3) = 0"),
                SolutionStep(2, "Solve for x", "Zero product property", "x = 3, -3")
            ),
            formulaUsed = "a^2 - b^2 = (a-b)(a+b)",
            verification = "Substitution check",
            isAiGenerated = false
        )

        assertEquals("x^2 - 9 = 0", solution.problem)
        assertEquals("x = ±3", solution.finalAnswer)
        assertEquals(2, solution.steps.size)
        org.junit.Assert.assertFalse(solution.isAiGenerated)
    }

    @Test
    fun testVoiceNormalizerExponentOrdering() {
        val input = "x squared plus y squared"
        val normalized = com.sigmamath.solver.lens.FloatingVoiceRecognizer.normalizeVoiceMathInput(input)
        assertEquals("x ^2 + y ^2", normalized)
        assertTrue(!normalized.contains("^2d"))

        val inputCubed = "x cubed minus 8"
        val normalizedCubed = com.sigmamath.solver.lens.FloatingVoiceRecognizer.normalizeVoiceMathInput(inputCubed)
        assertEquals("x ^3 - 8", normalizedCubed)
        assertTrue(!normalizedCubed.contains("^3d"))
    }

    @Test
    fun testVoiceNormalizerRootsAndPhrases() {
        val inputSqrt = "square root of 16"
        val normalizedSqrt = com.sigmamath.solver.lens.FloatingVoiceRecognizer.normalizeVoiceMathInput(inputSqrt)
        assertEquals("sqrt 16", normalizedSqrt)

        val inputPercent = "25 percent of 400"
        val normalizedPercent = com.sigmamath.solver.lens.FloatingVoiceRecognizer.normalizeVoiceMathInput(inputPercent)
        assertEquals("25 % * 400", normalizedPercent)
    }

    @Test
    fun testVoiceNormalizerHindiPreservesSubstrings() {
        // Words like "विकास" or "समीकरण" must NOT have substrings replaced into "*"
        val inputVikas = "विकास"
        val normalizedVikas = com.sigmamath.solver.lens.FloatingVoiceRecognizer.normalizeVoiceMathInput(inputVikas)
        assertEquals("विकास", normalizedVikas)

        val inputHindiMath = "50 का 20"
        val normalizedHindiMath = com.sigmamath.solver.lens.FloatingVoiceRecognizer.normalizeVoiceMathInput(inputHindiMath)
        assertEquals("50 * 20", normalizedHindiMath)
    }

    @Test
    fun testCanonicalEquationNormalizationForRoomCache() {
        val normUnicodeMul = com.sigmamath.solver.lens.EquationNormalizer.normalize("2 × 5")
        assertEquals("2 * 5", normUnicodeMul)

        val normIndicMul = com.sigmamath.solver.lens.EquationNormalizer.normalize("२ × ५")
        assertEquals("2 * 5", normIndicMul)

        val normPrefix = com.sigmamath.solver.lens.EquationNormalizer.normalize("What is the value of: 25 + 35")
        assertEquals("25 + 35", normPrefix)

        val normHindiPrefix = com.sigmamath.solver.lens.EquationNormalizer.normalize("मान ज्ञात कीजिए: 125 ÷ 5")
        assertEquals("125 / 5", normHindiPrefix)

        // Verify compact representation matches
        assertEquals("2*5", normUnicodeMul.replace(" ", ""))
        assertEquals("2*5", normIndicMul.replace(" ", ""))
    }

    @Test
    fun testMarkdownMathParserStripsRawSyntaxAndPreservesContent() {
        val textColor = androidx.compose.ui.graphics.Color.White
        val accentColor = androidx.compose.ui.graphics.Color.Cyan

        // 1. Bold with math delimiter: **$2x + 7 = 21$**
        val mathLine = "methods to solve **$2x + 7 = 21$**."
        val parsedMath = com.sigmamath.solver.ui.components.parseInlineMarkdownMath(mathLine, textColor, accentColor)
        val textStr = parsedMath.text
        assertTrue("Must not contain raw **", !textStr.contains("**"))
        assertTrue("Must not contain raw $", !textStr.contains("$"))
        assertEquals("methods to solve 2x + 7 = 21.", textStr)

        // 2. Italics: *landscape*
        val italicLine = "truly understand the *landscape* of algebra."
        val parsedItalic = com.sigmamath.solver.ui.components.parseInlineMarkdownMath(italicLine, textColor, accentColor)
        assertTrue("Must not contain raw *", !parsedItalic.text.contains("*"))
        assertEquals("truly understand the landscape of algebra.", parsedItalic.text)

        // 3. Nested markdown: *While ... **isolation**.*
        val nestedLine = "*While the original prompt asks to simplify, standard algebra usually focuses on **isolation**.*"
        val parsedNested = com.sigmamath.solver.ui.components.parseInlineMarkdownMath(nestedLine, textColor, accentColor)
        assertTrue("Must not contain raw * in nested markdown", !parsedNested.text.contains("*"))
        assertEquals("While the original prompt asks to simplify, standard algebra usually focuses on isolation.", parsedNested.text)

        // 4. Hindi Devanagari with markdown and math: **विधि 1:** $2x = 14$
        val hindiLine = "**विधि 1:** दोनों पक्षों से 7 घटाएं ताकि $2x = 14$ मिले"
        val parsedHindi = com.sigmamath.solver.ui.components.parseInlineMarkdownMath(hindiLine, textColor, accentColor)
        assertTrue("Must not contain ** in Hindi line", !parsedHindi.text.contains("**"))
        assertTrue("Must not contain $ in Hindi line", !parsedHindi.text.contains("$"))
        assertEquals("विधि 1: दोनों पक्षों से 7 घटाएं ताकि 2x = 14 मिले", parsedHindi.text)
    }
}
