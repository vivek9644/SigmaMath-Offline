package com.sigmamath.solver.domain.usecase

import com.sigmamath.solver.core.util.Logger
import com.sigmamath.solver.core.util.Result
import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.data.engine.SymbolicMathHelper
import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.data.repository.MathRepository
import com.sigmamath.solver.domain.exception.ErrorHandler
import com.sigmamath.solver.domain.exception.MathSolverException
import com.sigmamath.solver.lens.EquationNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max

/**
 * Explicit mathematical validation outcome so callers never confuse structural sanity
 * checks with actual mathematical verification against the input expression.
 */
enum class MathValidationStatus {
    /** Answer was mathematically verified against the original expression/equation via safe AST evaluation. */
    VERIFIED,
    /** Solution passed structural checks, but correctness cannot be numerically proved (e.g. symbolic/word/matrix). */
    UNVERIFIED,
    /** Solution failed structural checks or numerically contradicted the original expression/equation. */
    INVALID
}

data class MathValidationResult(
    val status: MathValidationStatus,
    val reason: String
) {
    val isAccepted: Boolean get() = status != MathValidationStatus.INVALID
    val isVerified: Boolean get() = status == MathValidationStatus.VERIFIED
}

/**
 * Pure Offline Math Router & Domain Use Case.
 * Evaluates all math queries deterministically on-device via SmartMathEngine + Room cache (< 30ms).
 */
class SolveMathUseCase(
    private val repository: MathRepository
) {
    companion object {
        private const val TAG = "SolveMathUseCase"

        // Word-boundary error/malformed tokens — avoids false positives on normal words like "finance", "Anand", "banana".
        private val INVALID_MATH_TOKEN_REGEX = Regex(
            """(?i)(?:\bNaN\b|\bInfinity\b|\b-?Inf\b|\bUndefined\b|\bNull\b|\bError\b)|अपरिभाषित"""
        )
        private val PERCENT_OF_REGEX = Regex(
            """(?i)^\s*([+-]?\d+(?:\.\d+)?)\s*%\s*(?:of|का)\s*([+-]?\d+(?:\.\d+)?)\s*$"""
        )
        private val COMPLEX_OR_SPECIAL_ANSWER_REGEX = Regex(
            """(?i)(?:\b\d+(?:\.\d+)?\s*i\b|\bi\b|no real|no solution|infinite|all real|कोई वास्तविक|अनंत|कोई हल नहीं|±\s*\d*i)"""
        )
        private val KNOWN_CONSTANTS = setOf("pi", "π", "e", "phi", "φ")
        private val RESERVED_NON_VAR_WORDS = setOf(
            "sin", "cos", "tan", "csc", "sec", "cot",
            "asin", "acos", "atan", "sinh", "cosh", "tanh",
            "ln", "log", "log10", "log2", "exp", "sqrt", "cbrt", "abs",
            "det", "inv", "trace", "transpose", "rref", "lim", "sum", "product",
            "integrate", "int", "ncr", "npr", "mod", "deg", "rad"
        )

        /**
         * Returns true when [solution] is structurally valid and does not contradict [rawEquation].
         * Call [validateSolution] when you need to distinguish [MathValidationStatus.VERIFIED]
         * from [MathValidationStatus.UNVERIFIED].
         */
        fun isMathematicallyValid(solution: MathSolution, rawEquation: String = ""): Boolean {
            return validateSolution(solution, rawEquation).isAccepted
        }

        /**
         * Multi-tier mathematical validation using safe recursive-descent AST evaluation:
         * 1. Rejects offline-limited / error / blank / NaN / Infinity / Undefined outputs (answer & steps).
         * 2. Validates pure arithmetic, percentage, single-variable equations, and linear systems
         *    against [rawEquation] via [SymbolicMathHelper] without executing arbitrary code.
         * 3. Returns [MathValidationStatus.UNVERIFIED] explicitly when correctness cannot be established.
         */
        fun validateSolution(solution: MathSolution, rawEquation: String = ""): MathValidationResult {
            if (SmartMathEngine.isOfflineLimited(solution)) {
                return MathValidationResult(MathValidationStatus.INVALID, "Offline-limited fallback solution")
            }
            if (solution.category.equals(SmartMathEngine.OFFLINE_UNSOLVABLE_CATEGORY, ignoreCase = true)) {
                return MathValidationResult(MathValidationStatus.INVALID, "Unsolvable category")
            }

            val ans = solution.finalAnswer.trim()
            if (ans.isBlank()) {
                return MathValidationResult(MathValidationStatus.INVALID, "Blank final answer")
            }
            if (ans.contains("Cannot be solved offline", ignoreCase = true) ||
                ans.contains("ऑफ़लाइन में यह हल नहीं हो सकता", ignoreCase = true)
            ) {
                return MathValidationResult(MathValidationStatus.INVALID, "Unsolvable message in answer")
            }

            if (INVALID_MATH_TOKEN_REGEX.containsMatchIn(ans)) {
                return MathValidationResult(MathValidationStatus.INVALID, "Malformed/invalid token in final answer")
            }

            if (solution.steps.isEmpty() || solution.steps.all { it.expression.isBlank() }) {
                return MathValidationResult(MathValidationStatus.INVALID, "Missing non-empty solution steps")
            }

            if (solution.steps.any { step ->
                    INVALID_MATH_TOKEN_REGEX.containsMatchIn(step.expression) ||
                        INVALID_MATH_TOKEN_REGEX.containsMatchIn(step.explanation)
                }
            ) {
                return MathValidationResult(MathValidationStatus.INVALID, "Malformed/invalid token in solution steps")
            }

            val eqInput = rawEquation.trim().ifBlank { solution.problem.trim() }
            if (eqInput.isBlank()) {
                return MathValidationResult(MathValidationStatus.UNVERIFIED, "No source equation provided for verification")
            }

            val canonicalEq = EquationNormalizer.normalize(eqInput).trim().ifBlank { eqInput }

            // Skip numeric substitution for symbolic/calculus/matrix/inequality/word problem queries
            if (isNonNumericCheckableQuery(canonicalEq, solution.category)) {
                return MathValidationResult(MathValidationStatus.UNVERIFIED, "Symbolic or non-numeric problem type")
            }

            // Tier 2A: Percentage ("20% of 150")
            val pctMatch = PERCENT_OF_REGEX.matchEntire(canonicalEq)
            if (pctMatch != null) {
                val pct = pctMatch.groupValues[1].toDoubleOrNull()
                val base = pctMatch.groupValues[2].toDoubleOrNull()
                if (pct != null && base != null) {
                    val expected = (pct / 100.0) * base
                    val actual = parseAnswerNumericValue(ans)
                    return if (actual != null) {
                        if (isNumericallyClose(expected, actual)) {
                            MathValidationResult(MathValidationStatus.VERIFIED, "Percentage result verified ($actual ≈ $expected)")
                        } else {
                            MathValidationResult(MathValidationStatus.INVALID, "Percentage mismatch: expected $expected, got $actual")
                        }
                    } else {
                        MathValidationResult(MathValidationStatus.UNVERIFIED, "Could not parse numeric percentage answer")
                    }
                }
            }

            // Tier 2B: Multi-equation system (comma/semicolon/newline separated equations with '=')
            val systemParts = splitSystemEquations(canonicalEq)
            if (systemParts.size >= 2) {
                return verifyEquationSystem(systemParts, ans)
            }

            // Tier 2C: Single equation with '=' (e.g., "2x + 5 = 15", "x^2 - 5x + 6 = 0")
            val eqCount = canonicalEq.count { it == '=' }
            if (eqCount == 1 && !canonicalEq.contains("<") && !canonicalEq.contains(">") &&
                !canonicalEq.contains("≤") && !canonicalEq.contains("≥") && !canonicalEq.contains("≠")
            ) {
                return verifySingleEquation(canonicalEq, ans)
            }

            // Tier 2D: Pure arithmetic / constant expression (no free variables, no '=')
            if (eqCount == 0 && !canonicalEq.contains("<") && !canonicalEq.contains(">") &&
                !canonicalEq.contains("≤") && !canonicalEq.contains("≥") && !canonicalEq.contains("≠")
            ) {
                return verifyPureArithmetic(canonicalEq, ans)
            }

            return MathValidationResult(MathValidationStatus.UNVERIFIED, "Format not eligible for direct numeric verification")
        }

        private fun isNonNumericCheckableQuery(eq: String, category: String): Boolean {
            val lower = eq.lowercase()
            if (lower.startsWith("d/dx") || lower.startsWith("d²/dx²") || lower.startsWith("d^2/dx^2") ||
                lower.startsWith("∂/∂") || lower.startsWith("lim") || lower.startsWith("int") ||
                eq.startsWith("∫") || lower.startsWith("sum(") || lower.startsWith("product(") ||
                lower.startsWith("det(") || lower.startsWith("inv(") || lower.startsWith("trace(") ||
                lower.startsWith("transpose(") || lower.startsWith("rref(") ||
                lower.startsWith("f(x)") || lower.contains("derivative") || lower.contains("factor") ||
                lower.contains("expand") || lower.contains("simplify")
            ) {
                return true
            }
            if (eq.any { it in '\u0900'..'\u097F' } && !PERCENT_OF_REGEX.matches(eq)) {
                return true
            }
            val catLower = category.lowercase()
            if (catLower.contains("word") || catLower.contains("matrix") || catLower.contains("derivative") ||
                catLower.contains("integral") || catLower.contains("calculus") || catLower.contains("function") ||
                catLower.contains("inequalit") || catLower.contains("expansion") || catLower.contains("factor") ||
                catLower.contains("identity") || catLower.contains("combinatoric")
            ) {
                return true
            }
            return false
        }

        private fun verifyPureArithmetic(exprText: String, answerText: String): MathValidationResult {
            val expected = SymbolicMathHelper.evaluateArithmeticStrict(exprText)
                ?: return MathValidationResult(MathValidationStatus.UNVERIFIED, "Expression is not pure numeric arithmetic")

            val actual = parseAnswerNumericValue(answerText)
                ?: return MathValidationResult(MathValidationStatus.UNVERIFIED, "Answer format is not a single numeric value")

            return if (isNumericallyClose(expected, actual)) {
                MathValidationResult(MathValidationStatus.VERIFIED, "Arithmetic verified ($actual ≈ $expected)")
            } else {
                MathValidationResult(MathValidationStatus.INVALID, "Arithmetic mismatch: expected $expected, got $actual")
            }
        }

        private fun verifySingleEquation(equationText: String, answerText: String): MathValidationResult {
            if (COMPLEX_OR_SPECIAL_ANSWER_REGEX.containsMatchIn(answerText)) {
                return MathValidationResult(MathValidationStatus.UNVERIFIED, "Complex or special solution set")
            }

            val parts = equationText.split("=")
            if (parts.size != 2) {
                return MathValidationResult(MathValidationStatus.UNVERIFIED, "Could not split equation into LHS and RHS")
            }
            val lhs = SymbolicMathHelper.parseExpr(parts[0].trim())
                ?: return MathValidationResult(MathValidationStatus.UNVERIFIED, "Could not parse LHS AST")
            val rhs = SymbolicMathHelper.parseExpr(parts[1].trim())
                ?: return MathValidationResult(MathValidationStatus.UNVERIFIED, "Could not parse RHS AST")

            val vars = collectFreeVariables(lhs) + collectFreeVariables(rhs)
            if (vars.isEmpty()) {
                // Constant equality check (e.g. identity)
                return MathValidationResult(MathValidationStatus.UNVERIFIED, "Constant equality without free variable")
            }
            if (vars.size != 1) {
                return MathValidationResult(MathValidationStatus.UNVERIFIED, "Multiple variables in single equation")
            }

            val varName = vars.first()
            val roots = extractRootsForVariable(answerText, varName)
            if (roots.isEmpty()) {
                return MathValidationResult(MathValidationStatus.UNVERIFIED, "No real numeric root parsed for $varName")
            }

            val trigInDegrees = !SmartMathEngine.isRadiansDefault() &&
                !equationText.contains("pi", ignoreCase = true) && !equationText.contains("π")

            for (root in roots) {
                val lhsVal = SymbolicMathHelper.evalExpr(lhs, mapOf(varName to root), trigInDegrees = trigInDegrees)
                val rhsVal = SymbolicMathHelper.evalExpr(rhs, mapOf(varName to root), trigInDegrees = trigInDegrees)
                if (!lhsVal.isFinite() || !rhsVal.isFinite()) {
                    return MathValidationResult(MathValidationStatus.INVALID, "Root $varName=$root yields non-finite evaluation")
                }
                val scale = max(1.0, max(abs(lhsVal), abs(rhsVal)))
                val tol = max(1e-2, scale * 1e-2)
                if (abs(lhsVal - rhsVal) > tol) {
                    return MathValidationResult(
                        MathValidationStatus.INVALID,
                        "Equation residual failed for $varName=$root: LHS=$lhsVal != RHS=$rhsVal"
                    )
                }
            }

            return MathValidationResult(
                MathValidationStatus.VERIFIED,
                "Substituted ${roots.size} root(s) for $varName and verified LHS ≈ RHS"
            )
        }

        private fun splitSystemEquations(input: String): List<String> {
            val rawParts = input.split(Regex("""[,;\n]+""")).map { it.trim() }.filter { it.isNotBlank() }
            return if (rawParts.size >= 2 && rawParts.all { it.count { ch -> ch == '=' } == 1 }) {
                rawParts
            } else {
                emptyList()
            }
        }

        private fun verifyEquationSystem(equations: List<String>, answerText: String): MathValidationResult {
            if (COMPLEX_OR_SPECIAL_ANSWER_REGEX.containsMatchIn(answerText)) {
                return MathValidationResult(MathValidationStatus.UNVERIFIED, "Special system solution")
            }

            val assignments = extractVariableAssignments(answerText)
            if (assignments.isEmpty()) {
                return MathValidationResult(MathValidationStatus.UNVERIFIED, "Could not parse variable assignments for system")
            }

            for (eq in equations) {
                val parts = eq.split("=")
                if (parts.size != 2) return MathValidationResult(MathValidationStatus.UNVERIFIED, "Malformed system equation")
                val lhs = SymbolicMathHelper.parseExpr(parts[0].trim())
                    ?: return MathValidationResult(MathValidationStatus.UNVERIFIED, "Unparseable system LHS")
                val rhs = SymbolicMathHelper.parseExpr(parts[1].trim())
                    ?: return MathValidationResult(MathValidationStatus.UNVERIFIED, "Unparseable system RHS")

                val vars = collectFreeVariables(lhs) + collectFreeVariables(rhs)
                if (!vars.all { it in assignments }) {
                    return MathValidationResult(MathValidationStatus.UNVERIFIED, "Missing variable assignment in answer")
                }

                val lhsVal = SymbolicMathHelper.evalExpr(lhs, assignments)
                val rhsVal = SymbolicMathHelper.evalExpr(rhs, assignments)
                if (!lhsVal.isFinite() || !rhsVal.isFinite()) {
                    return MathValidationResult(MathValidationStatus.INVALID, "System evaluation produced non-finite value")
                }
                val scale = max(1.0, max(abs(lhsVal), abs(rhsVal)))
                val tol = max(1e-2, scale * 1e-2)
                if (abs(lhsVal - rhsVal) > tol) {
                    return MathValidationResult(
                        MathValidationStatus.INVALID,
                        "System equation '$eq' failed with $assignments: LHS=$lhsVal != RHS=$rhsVal"
                    )
                }
            }

            return MathValidationResult(MathValidationStatus.VERIFIED, "System of ${equations.size} equations verified")
        }

        private fun collectFreeVariables(expr: SymbolicMathHelper.Expr): Set<String> {
            val out = linkedSetOf<String>()
            fun walk(node: SymbolicMathHelper.Expr) {
                when (node) {
                    is SymbolicMathHelper.Expr.Num -> Unit
                    is SymbolicMathHelper.Expr.Var -> {
                        val lower = node.name.lowercase()
                        if (lower !in KNOWN_CONSTANTS && lower !in RESERVED_NON_VAR_WORDS) {
                            out.add(node.name)
                        }
                    }
                    is SymbolicMathHelper.Expr.Neg -> walk(node.inner)
                    is SymbolicMathHelper.Expr.Add -> { walk(node.left); walk(node.right) }
                    is SymbolicMathHelper.Expr.Sub -> { walk(node.left); walk(node.right) }
                    is SymbolicMathHelper.Expr.Mul -> { walk(node.left); walk(node.right) }
                    is SymbolicMathHelper.Expr.Div -> { walk(node.left); walk(node.right) }
                    is SymbolicMathHelper.Expr.Pow -> { walk(node.base); walk(node.exp) }
                    is SymbolicMathHelper.Expr.Call -> walk(node.arg)
                }
            }
            walk(expr)
            return out
        }

        private fun parseAnswerNumericValue(answerText: String): Double? {
            var candidate = answerText.trim()
                .replace("−", "-")
                .replace("–", "-")
                .replace("—", "-")
                .replace("×", "*")
                .replace("÷", "/")
                .replace("≈", "=")

            // If answer has parenthetical approximation like "5/6 (≈ 0.8333)" or "5/6 (= 0.8333)", take primary exact part first
            val beforeParen = candidate.substringBefore("(").trim()
            if (beforeParen.isNotBlank() && candidate.contains("(") && candidate.contains(")")) {
                val exactVal = tryEvalNumericCandidate(beforeParen)
                if (exactVal != null) return exactVal
            }

            // If answer has leading assignment like "Ans = 10" or "Result = 5/2", take the last RHS after '='
            if (candidate.contains("=")) {
                candidate = candidate.substringAfterLast("=").trim()
            }

            // Strip trailing degree/percent unit symbols only when purely numeric with unit
            if (candidate.endsWith("%")) {
                val stripped = candidate.removeSuffix("%").trim()
                tryEvalNumericCandidate(stripped)?.let { return it }
            }
            if (candidate.endsWith("°")) {
                val stripped = candidate.removeSuffix("°").trim()
                tryEvalNumericCandidate(stripped)?.let { return it }
            }

            return tryEvalNumericCandidate(candidate)
        }

        private fun tryEvalNumericCandidate(text: String): Double? {
            val cleaned = text.trim()
            if (cleaned.isBlank()) return null
            // Reject answers containing free letters (other than scientific notation e/E, pi, sqrt, etc.)
            cleaned.toDoubleOrNull()?.let { if (it.isFinite()) return it }
            val evaluated = SymbolicMathHelper.evaluateArithmeticStrict(cleaned)
            return if (evaluated != null && evaluated.isFinite()) evaluated else null
        }

        private fun extractRootsForVariable(answerText: String, varName: String): List<Double> {
            val normalized = answerText
                .replace("−", "-")
                .replace("–", "-")
                .replace("—", "-")
                .replace("≈", "=")
                .replace("₁", "")
                .replace("₂", "")
                .replace("₃", "")
                .replace(Regex("""\([^)]*≈[^)]*\)"""), "")
                .replace(Regex("""\([^)]*=[^)]*\)"""), "")

            val roots = mutableListOf<Double>()

            // Match forms like "x = 5", "x = 2, x = 3", "x = 2 or x = 3", "x = 1/2, -3"
            val parts = normalized.split(Regex("""(?i)[,;\n]|\bor\b|\band\b|या|और"""))
                .map { it.trim() }
                .filter { it.isNotBlank() }

            for (part in parts) {
                val rhs = if (part.contains("=")) {
                    val left = part.substringBefore("=").trim()
                    val right = part.substringAfter("=").trim()
                    // Ensure LHS refers to this variable (or is empty/label like "x1")
                    if (left.isNotBlank() && !left.equals(varName, ignoreCase = true) &&
                        !left.matches(Regex("""(?i)^${Regex.escape(varName)}\d*$"""))
                    ) {
                        continue
                    }
                    right
                } else {
                    part
                }

                // Handle "± 3" -> +3 and -3
                if (rhs.contains("±")) {
                    val magStr = rhs.substringAfter("±").trim()
                    val mag = tryEvalNumericCandidate(magStr)
                    if (mag != null) {
                        roots.add(mag)
                        roots.add(-mag)
                        continue
                    }
                }

                val value = tryEvalNumericCandidate(rhs)
                if (value != null) {
                    roots.add(value)
                }
            }
            return roots
        }

        private fun extractVariableAssignments(answerText: String): Map<String, Double> {
            val normalized = answerText
                .replace("−", "-")
                .replace("–", "-")
                .replace("—", "-")
                .replace("≈", "=")
                .replace(Regex("""\([^)]*≈[^)]*\)"""), "")

            val result = linkedMapOf<String, Double>()
            val assignRegex = Regex("""\b([a-zA-Z])\s*=\s*([^,;\n]+)""")
            for (match in assignRegex.findAll(normalized)) {
                val name = match.groupValues[1]
                val expr = match.groupValues[2].trim()
                val value = tryEvalNumericCandidate(expr) ?: continue
                result[name] = value
            }
            return result
        }

        private fun isNumericallyClose(expected: Double, actual: Double): Boolean {
            if (!expected.isFinite() || !actual.isFinite()) return false
            val tol = max(1e-3, max(abs(expected), abs(actual)) * 1e-2)
            return abs(expected - actual) <= tol
        }
    }

    suspend operator fun invoke(
        equation: String,
        language: String,
        forceRefresh: Boolean = false
    ): Result<MathSolution> = withContext(Dispatchers.IO) {
        val trimmed = equation.trim()
        if (trimmed.isBlank()) {
            return@withContext Result.Error(MathSolverException.ValidationException.EmptyEquationException())
        }

        val canonical = EquationNormalizer.normalize(trimmed).trim()
        val targetEq = canonical.ifBlank { trimmed }

        try {
            Logger.d("Offline Solver: Evaluating '$targetEq'", TAG)
            val solution = repository.solveAndSave(
                equation = targetEq,
                language = language,
                forceRefresh = forceRefresh
            )
            Result.Success(solution)
        } catch (e: Exception) {
            val solverException = ErrorHandler.handle(e)
            Result.Error(solverException)
        }
    }
}
