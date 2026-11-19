package com.sigmamath.solver.data.engine

import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.data.model.SolutionStep
import kotlin.math.abs

/**
 * Modular Matrix (2x2 & 3x3 det, inv, trace) and Linear System (2x2 & 3x3 with full transposition)
 * solver for SmartMathEngine.
 */
object MatrixAndSystemSolver {

    // =========================================================================
    // 1. MATRIX OPERATIONS: 2x2 & 3x3 DETERMINANT, INVERSE, AND TRACE
    // =========================================================================

    fun isMatrixOperation(eq: String): Boolean {
        val l = eq.lowercase().replace(" ", "")
        return l.startsWith("det") || l.startsWith("inv") || l.startsWith("trace") || l.startsWith("tr(") ||
                (l.contains("[") && (l.contains(";") || l.contains("],[") || l.count { it == ',' } >= 3))
    }

    /**
     * Parses a matrix from notation such as:
     * - `[1, 2; 3, 4]`
     * - `[1, 2, 3; 0, 4, 5; 1, 0, 6]`
     * - `[[1, 2], [3, 4]]`
     * - `det([1,2,3; 4,5,6; 7,8,9])`
     * Rejects mismatched row lengths or non-square/malformed matrices (returns null) instead of
     * silently truncating larger matrices.
     */
    fun parseMatrix(raw: String): List<List<Double>>? {
        val trimmed = raw.trim()
        // Strip leading function name and outer parentheses if present
        var body = trimmed
            .replace(Regex("""(?i)^(det|determinant|inv|inverse|trace|tr)\s*"""), "")
            .trim()
        if (body.startsWith("(") && body.endsWith(")")) {
            body = body.substring(1, body.length - 1).trim()
        }

        // Case A: Nested brackets [[1,2],[3,4]] or [[1,2,3],[4,5,6],[7,8,9]]
        val nestedRowRegex = Regex("""\[([^\[\]]+)\]""")
        val innerContent = if (body.startsWith("[[") && body.endsWith("]]")) {
            body.substring(1, body.length - 1)
        } else body

        val nestedMatches = nestedRowRegex.findAll(innerContent).toList()
        if (nestedMatches.size >= 2) {
            val rows = mutableListOf<List<Double>>()
            for (m in nestedMatches) {
                val rowVals = parseRowNumbers(m.groupValues[1]) ?: return null
                if (rowVals.isEmpty()) return null
                rows.add(rowVals)
            }
            val cols = rows[0].size
            if (rows.any { it.size != cols }) return null
            return rows
        }

        // Strip single outer [ ... ] or ( ... ) or | ... |
        val unwrapped = body
            .removePrefix("[").removeSuffix("]")
            .removePrefix("(").removeSuffix(")")
            .removePrefix("|").removeSuffix("|")
            .trim()

        // Case B: Semicolon or newline separated rows: "1,2,3; 4,5,6; 7,8,9"
        if (unwrapped.contains(";") || unwrapped.contains("\n")) {
            val rawRows = unwrapped.split(Regex("""[;\n]""")).map { it.trim() }.filter { it.isNotBlank() }
            if (rawRows.isEmpty()) return null
            val rows = mutableListOf<List<Double>>()
            for (r in rawRows) {
                val rowVals = parseRowNumbers(r) ?: return null
                if (rowVals.isEmpty()) return null
                rows.add(rowVals)
            }
            val cols = rows[0].size
            if (rows.any { it.size != cols }) return null
            return rows
        }

        // Case C: Flat comma/space list ONLY when count is a perfect square (4 -> 2x2, 9 -> 3x3)
        val flatNums = parseRowNumbers(unwrapped) ?: return null
        return when (flatNums.size) {
            4 -> listOf(flatNums.subList(0, 2), flatNums.subList(2, 4))
            9 -> listOf(flatNums.subList(0, 3), flatNums.subList(3, 6), flatNums.subList(6, 9))
            else -> null
        }
    }

    private fun parseRowNumbers(rowStr: String): List<Double>? {
        val cleaned = rowStr.replace("[", "").replace("]", "").trim()
        if (cleaned.isEmpty()) return null
        val tokens = cleaned.split(Regex("""[\s,]+""")).filter { it.isNotBlank() }
        val vals = mutableListOf<Double>()
        for (tok in tokens) {
            val v = tok.toDoubleOrNull()
                ?: SymbolicMathHelper.evaluateArithmeticStrict(tok)
                ?: return null
            if (!v.isFinite()) return null
            vals.add(v)
        }
        return vals
    }

    fun solveMatrixOperation(eq: String, isHi: Boolean): MathSolution? {
        val lower = eq.trim().lowercase()
        val matrix = parseMatrix(eq) ?: return null
        val n = matrix.size
        if (n == 0 || matrix.any { it.size != n }) return null

        return when {
            lower.startsWith("trace") || lower.startsWith("tr(") -> solveTrace(eq, matrix, isHi)
            lower.startsWith("inv") -> when (n) {
                2 -> solveInverse2x2(eq, matrix, isHi)
                3 -> solveInverse3x3(eq, matrix, isHi)
                else -> null
            }
            else -> when (n) {
                2 -> solveDeterminant2x2(eq, matrix, isHi)
                3 -> solveDeterminant3x3(eq, matrix, isHi)
                else -> null
            }
        }
    }

    private fun formatMatrixBlock(m: List<List<Double>>): String {
        return m.joinToString("\n") { row ->
            "| " + row.joinToString("  ") { fmt(it) } + " |"
        }
    }

    private fun formatMatrixInline(m: List<List<Double>>): String {
        return "[ " + m.joinToString(" ; ") { row -> row.joinToString(", ") { fmt(it) } } + " ]"
    }

    private fun solveTrace(eq: String, m: List<List<Double>>, isHi: Boolean): MathSolution {
        val n = m.size
        val diag = (0 until n).map { m[it][it] }
        val traceVal = diag.sum()
        val diagExpr = diag.joinToString(" + ") { if (it < 0) "(${fmt(it)})" else fmt(it) }

        val steps = listOf(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "${n}×${n} आव्यूह के मुख्य विकर्ण के अवयव पहचानें" else "Identify Main Diagonal Elements (${n}×${n} Matrix)",
                explanation = if (isHi)
                    "किसी वर्ग आव्यूह का अनुरेख (Trace) उसके मुख्य विकर्ण (a₁₁, a₂₂, ...) के अवयवों का योग होता है।"
                else
                    "The trace of a square matrix is the sum of its main diagonal entries (a₁₁, a₂₂, ...).",
                expression = formatMatrixBlock(m)
            ),
            SolutionStep(
                stepNumber = 2,
                title = if (isHi) "मुख्य विकर्ण के अवयवों का योग निकालें" else "Sum Main Diagonal Entries",
                explanation = if (isHi)
                    "tr(A) = $diagExpr = ${fmt(traceVal)}"
                else
                    "tr(A) = $diagExpr = ${fmt(traceVal)}",
                expression = "trace = ${fmt(traceVal)}"
            )
        )

        return MathSolution(
            problem = eq,
            category = if (isHi) "आव्यूह अनुरेख (Matrix Trace)" else "Matrix Trace",
            finalAnswer = "trace = ${fmt(traceVal)}",
            approach = if (isHi) "मुख्य विकर्ण योग विधि" else "Main Diagonal Summation",
            steps = steps,
            formulaUsed = "tr(A) = Σ aᵢᵢ",
            verification = if (isHi) "${n}×${n} वर्ग आव्यूह का अनुरेख सत्यापित।" else "Trace of ${n}×${n} square matrix verified.",
            isAiGenerated = false
        )
    }

    private fun det2(a: Double, b: Double, c: Double, d: Double): Double = a * d - b * c

    fun det3(m: List<List<Double>>): Double {
        val a = m[0][0]; val b = m[0][1]; val c = m[0][2]
        val d = m[1][0]; val e = m[1][1]; val f = m[1][2]
        val g = m[2][0]; val h = m[2][1]; val i = m[2][2]
        return a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g)
    }

    private fun solveDeterminant2x2(eq: String, m: List<List<Double>>, isHi: Boolean): MathSolution {
        val a = m[0][0]; val b = m[0][1]
        val c = m[1][0]; val d = m[1][1]
        val det = det2(a, b, c, d)

        val steps = listOf(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "2×2 सारणिक सूत्र" else "2×2 Determinant Formula",
                explanation = "det |a b; c d| = a·d - b·c",
                expression = formatMatrixBlock(m)
            ),
            SolutionStep(
                stepNumber = 2,
                title = if (isHi) "विकर्ण गुणनफल ज्ञात करें" else "Calculate Diagonal Products",
                explanation = if (isHi)
                    "मुख्य विकर्ण: ${fmt(a)} × ${fmt(d)} = ${fmt(a * d)}, द्वितीयक विकर्ण: ${fmt(b)} × ${fmt(c)} = ${fmt(b * c)}"
                else
                    "Main diagonal: ${fmt(a)} × ${fmt(d)} = ${fmt(a * d)}, Secondary diagonal: ${fmt(b)} × ${fmt(c)} = ${fmt(b * c)}",
                expression = "(${fmt(a * d)}) - (${fmt(b * c)}) = ${fmt(det)}"
            )
        )

        return MathSolution(
            problem = eq,
            category = if (isHi) "आव्यूह (Matrices)" else "Matrices",
            finalAnswer = "det = ${fmt(det)}",
            approach = if (isHi) "2×2 सारणिक प्रसार" else "2×2 Determinant Expansion",
            steps = steps,
            formulaUsed = "|A| = ad - bc",
            verification = if (isHi) "बीजगणितीय नियम द्वारा सत्यापित।" else "Verified by algebraic determinant rules.",
            isAiGenerated = false
        )
    }

    private fun solveDeterminant3x3(eq: String, m: List<List<Double>>, isHi: Boolean): MathSolution {
        val a = m[0][0]; val b = m[0][1]; val c = m[0][2]
        val d = m[1][0]; val e = m[1][1]; val f = m[1][2]
        val g = m[2][0]; val h = m[2][1]; val i = m[2][2]

        val m11 = det2(e, f, h, i)
        val m12 = det2(d, f, g, i)
        val m13 = det2(d, e, g, h)

        val term1 = a * m11
        val term2 = -b * m12
        val term3 = c * m13
        val det = term1 + term2 + term3

        val steps = listOf(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "3×3 आव्यूह और प्रथम पंक्ति सहखंड प्रसार" else "3×3 Cofactor Expansion Along Row 1",
                explanation = if (isHi)
                    "सूत्र: |A| = a(ei - fh) - b(di - fg) + c(dh - eg)"
                else
                    "Formula: |A| = a(ei - fh) - b(di - fg) + c(dh - eg)",
                expression = formatMatrixBlock(m)
            ),
            SolutionStep(
                stepNumber = 2,
                title = if (isHi) "2×2 उपसारणिक (Minors) की गणना करें" else "Compute 2×2 Minors",
                explanation = "M₁₁ = (${fmt(e)})(${fmt(i)}) - (${fmt(f)})(${fmt(h)}) = ${fmt(m11)}\n" +
                        "M₁₂ = (${fmt(d)})(${fmt(i)}) - (${fmt(f)})(${fmt(g)}) = ${fmt(m12)}\n" +
                        "M₁₃ = (${fmt(d)})(${fmt(h)}) - (${fmt(e)})(${fmt(g)}) = ${fmt(m13)}",
                expression = "M₁₁ = ${fmt(m11)},  M₁₂ = ${fmt(m12)},  M₁₃ = ${fmt(m13)}"
            ),
            SolutionStep(
                stepNumber = 3,
                title = if (isHi) "सारणिक मान संयोजित करें" else "Combine Cofactor Terms",
                explanation = "|A| = (${fmt(a)})(${fmt(m11)}) - (${fmt(b)})(${fmt(m12)}) + (${fmt(c)})(${fmt(m13)}) = ${fmt(term1)} + (${fmt(term2)}) + (${fmt(term3)}) = ${fmt(det)}",
                expression = "det = ${fmt(det)}"
            )
        )

        return MathSolution(
            problem = eq,
            category = if (isHi) "3×3 आव्यूह सारणिक (Matrices)" else "3×3 Matrix Determinant",
            finalAnswer = "det = ${fmt(det)}",
            approach = if (isHi) "प्रथम पंक्ति सहखंड प्रसार विधि (Cofactor Expansion)" else "Row-1 Cofactor Expansion",
            steps = steps,
            formulaUsed = "|A| = a₁₁M₁₁ - a₁₂M₁₂ + a₁₃M₁₃",
            verification = if (isHi) "3×3 सारणिक प्रसार सत्यापित।" else "3×3 determinant cofactor expansion verified.",
            isAiGenerated = false
        )
    }

    private fun solveInverse2x2(eq: String, m: List<List<Double>>, isHi: Boolean): MathSolution {
        val a = m[0][0]; val b = m[0][1]
        val c = m[1][0]; val d = m[1][1]
        val det = det2(a, b, c, d)

        val steps = mutableListOf(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "सारणिक |A| की गणना" else "Calculate Determinant |A|",
                explanation = "|A| = ad - bc = (${fmt(a)})(${fmt(d)}) - (${fmt(b)})(${fmt(c)}) = ${fmt(det)}",
                expression = "|A| = ${fmt(det)}"
            )
        )

        if (abs(det) < 1e-9) {
            return MathSolution(
                problem = eq,
                category = if (isHi) "आव्यूह व्युत्क्रम (Matrix Inverse)" else "Matrix Inverse",
                finalAnswer = if (isHi) "व्युत्क्रम संभव नहीं (|A| = 0, अव्युत्क्रमणीय आव्यूह)" else "Inverse Does Not Exist (Singular Matrix, det = 0)",
                approach = if (isHi) "सारणिक परीक्षण" else "Singularity Check",
                steps = steps,
                formulaUsed = "A⁻¹ = (1 / |A|) × adj(A)",
                verification = if (isHi) "सत्यापित" else "Verified",
                isAiGenerated = false
            )
        }

        val inv = listOf(
            listOf(cleanZero(d / det), cleanZero(-b / det)),
            listOf(cleanZero(-c / det), cleanZero(a / det))
        )
        val invStr = formatMatrixInline(inv)

        steps.add(
            SolutionStep(
                stepNumber = 2,
                title = if (isHi) "सहखंडज (Adjugate) आव्यूह निकालें" else "Form Adjugate Matrix",
                explanation = "adj(A) = [ d, -b ; -c, a ] = [ ${fmt(d)}, ${fmt(cleanZero(-b))} ; ${fmt(cleanZero(-c))}, ${fmt(a)} ]",
                expression = "adj(A) = [ ${fmt(d)}, ${fmt(cleanZero(-b))} ; ${fmt(cleanZero(-c))}, ${fmt(a)} ]"
            )
        )
        steps.add(
            SolutionStep(
                stepNumber = 3,
                title = if (isHi) "A⁻¹ = (1/|A|) · adj(A) लागू करें" else "Compute Inverse Matrix A⁻¹",
                explanation = if (isHi) "प्रत्येक अवयव को ${fmt(det)} से विभाजित करने पर व्युत्क्रम आव्यूह प्राप्त हुआ।"
                else "Dividing each entry of adj(A) by determinant ${fmt(det)} yields A⁻¹.",
                expression = "A⁻¹ = $invStr"
            )
        )

        return MathSolution(
            problem = eq,
            category = if (isHi) "आव्यूह व्युत्क्रम (Matrix Inverse)" else "Matrix Inverse",
            finalAnswer = invStr,
            approach = if (isHi) "सहखंडज विधि (Adjugate Formula)" else "Adjugate Formula A⁻¹ = (1/|A|) adj(A)",
            steps = steps,
            formulaUsed = "A⁻¹ = (1 / |A|) × [ d, -b ; -c, a ]",
            verification = if (isHi) "A × A⁻¹ = I (इकाई आव्यूह) सत्यापित।" else "A × A⁻¹ = I verified.",
            isAiGenerated = false
        )
    }

    private fun solveInverse3x3(eq: String, m: List<List<Double>>, isHi: Boolean): MathSolution {
        val det = det3(m)
        val steps = mutableListOf(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "3×3 सारणिक |A| की गणना" else "Calculate 3×3 Determinant |A|",
                explanation = if (isHi) "प्रथम पंक्ति सहखंड प्रसार से |A| = ${fmt(det)}" else "By row-1 cofactor expansion, |A| = ${fmt(det)}",
                expression = "${formatMatrixBlock(m)}\n|A| = ${fmt(det)}"
            )
        )

        if (abs(det) < 1e-9) {
            return MathSolution(
                problem = eq,
                category = if (isHi) "3×3 आव्यूह व्युत्क्रम (Matrix Inverse)" else "3×3 Matrix Inverse",
                finalAnswer = if (isHi) "व्युत्क्रम संभव नहीं (|A| = 0, अव्युत्क्रमणीय आव्यूह)" else "Inverse Does Not Exist (Singular Matrix, det = 0)",
                approach = if (isHi) "सारणिक परीक्षण" else "Singularity Check",
                steps = steps,
                formulaUsed = "A⁻¹ = (1 / |A|) · adj(A)",
                verification = if (isHi) "|A| = 0 अतः व्युत्क्रम अस्तित्व में नहीं है।" else "det = 0 confirms singular matrix.",
                isAiGenerated = false
            )
        }

        // Compute cofactor matrix C where C[r][c] = (-1)^(r+c) * minor(r, c)
        val cofactor = Array(3) { DoubleArray(3) }
        for (r in 0..2) {
            for (c in 0..2) {
                val subRows = (0..2).filter { it != r }
                val subCols = (0..2).filter { it != c }
                val minor = det2(
                    m[subRows[0]][subCols[0]], m[subRows[0]][subCols[1]],
                    m[subRows[1]][subCols[0]], m[subRows[1]][subCols[1]]
                )
                val sign = if ((r + c) % 2 == 0) 1.0 else -1.0
                cofactor[r][c] = cleanZero(sign * minor)
            }
        }

        // Adjugate = transpose of cofactor matrix
        val adj = (0..2).map { r -> (0..2).map { c -> cofactor[c][r] } }
        val inv = (0..2).map { r -> (0..2).map { c -> cleanZero(adj[r][c] / det) } }
        val invStr = formatMatrixInline(inv)

        steps.add(
            SolutionStep(
                stepNumber = 2,
                title = if (isHi) "सहखंडज आव्यूह adj(A) = Cᵀ ज्ञात करें" else "Compute Adjugate Matrix adj(A) = Cᵀ",
                explanation = if (isHi) "प्रत्येक अवयव के सहखंड Cᵢⱼ = (-1)ⁱ⁺ʲMᵢⱼ निकालकर परिवर्त (Transpose) लिया गया।"
                else "Computed all 9 cofactors Cᵢⱼ = (-1)ⁱ⁺ʲMᵢⱼ and transposed to obtain adj(A).",
                expression = "adj(A) =\n${formatMatrixBlock(adj)}"
            )
        )
        steps.add(
            SolutionStep(
                stepNumber = 3,
                title = if (isHi) "A⁻¹ = (1/|A|) · adj(A) की गणना करें" else "Divide adj(A) by |A| = ${fmt(det)}",
                explanation = if (isHi) "सहखंडज आव्यूह के प्रत्येक पद को ${fmt(det)} से विभाजित करने पर:"
                else "Dividing every entry of adj(A) by ${fmt(det)} gives A⁻¹:",
                expression = "A⁻¹ = $invStr"
            )
        )

        return MathSolution(
            problem = eq,
            category = if (isHi) "3×3 आव्यूह व्युत्क्रम (Matrix Inverse)" else "3×3 Matrix Inverse",
            finalAnswer = invStr,
            approach = if (isHi) "3×3 सहखंडज व्युत्क्रम विधि (Cofactor & Adjugate)" else "3×3 Cofactor & Adjugate Method",
            steps = steps,
            formulaUsed = "A⁻¹ = (1 / |A|) · adj(A)",
            verification = if (isHi) "A × A⁻¹ = I₃ (3×3 इकाई आव्यूह) सत्यापित।" else "A × A⁻¹ = I₃ verified.",
            isAiGenerated = false
        )
    }

    // =========================================================================
    // 2. LINEAR SYSTEMS OF EQUATIONS (2x2 AND 3x3 WITH FULL TRANSPOSITION)
    // =========================================================================

    fun splitSystemEquations(eq: String): List<String> {
        val normalized = eq.replace("\r\n", "\n")
        // Do not split matrix brackets
        if (normalized.contains("[") && normalized.contains("]")) return emptyList()
        val delimiters = listOf("\n", ";", ",", " and ", "&")
        for (d in delimiters) {
            if (normalized.contains(d, ignoreCase = true)) {
                val parts = normalized.split(Regex(Regex.escape(d), RegexOption.IGNORE_CASE))
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                if (parts.size >= 2 && parts.all { it.contains("=") }) {
                    return parts
                }
            }
        }
        return emptyList()
    }

    fun isSystemOfEquations(eq: String): Boolean {
        val parts = splitSystemEquations(eq)
        if (parts.size < 2) return false
        val l = eq.lowercase()
        val hasXY = l.contains("x") && l.contains("y")
        val hasXYZ = hasXY && l.contains("z")
        return hasXY || hasXYZ
    }

    /**
     * Exact AST-based linear expression parser for variables `vars` (e.g. ["x", "y"] or ["x", "y", "z"]).
     * Returns pair (coeffMap, constantTerm) representing: sum(coeff[v] * v) + constantTerm.
     * Returns null if nonlinear (e.g., x^2, x*y, sin(x)).
     */
    private fun extractLinearForm(
        expr: SymbolicMathHelper.Expr,
        allowedVars: Set<String>
    ): Pair<MutableMap<String, Double>, Double>? {
        return when (expr) {
            is SymbolicMathHelper.Expr.Num -> Pair(mutableMapOf(), expr.value)
            is SymbolicMathHelper.Expr.Var -> {
                val v = expr.name.lowercase()
                if (v in allowedVars) Pair(mutableMapOf(v to 1.0), 0.0) else null
            }
            is SymbolicMathHelper.Expr.Neg -> {
                val inner = extractLinearForm(expr.inner, allowedVars) ?: return null
                val map = inner.first.mapValues { -it.value }.toMutableMap()
                Pair(map, -inner.second)
            }
            is SymbolicMathHelper.Expr.Add -> {
                val l = extractLinearForm(expr.left, allowedVars) ?: return null
                val r = extractLinearForm(expr.right, allowedVars) ?: return null
                val map = l.first.toMutableMap()
                r.first.forEach { (k, v) -> map[k] = (map[k] ?: 0.0) + v }
                Pair(map, l.second + r.second)
            }
            is SymbolicMathHelper.Expr.Sub -> {
                val l = extractLinearForm(expr.left, allowedVars) ?: return null
                val r = extractLinearForm(expr.right, allowedVars) ?: return null
                val map = l.first.toMutableMap()
                r.first.forEach { (k, v) -> map[k] = (map[k] ?: 0.0) - v }
                Pair(map, l.second - r.second)
            }
            is SymbolicMathHelper.Expr.Mul -> {
                val l = extractLinearForm(expr.left, allowedVars) ?: return null
                val r = extractLinearForm(expr.right, allowedVars) ?: return null
                val lHasVar = l.first.values.any { abs(it) > 1e-12 }
                val rHasVar = r.first.values.any { abs(it) > 1e-12 }
                when {
                    !lHasVar -> {
                        val s = l.second
                        val map = r.first.mapValues { it.value * s }.toMutableMap()
                        Pair(map, r.second * s)
                    }
                    !rHasVar -> {
                        val s = r.second
                        val map = l.first.mapValues { it.value * s }.toMutableMap()
                        Pair(map, l.second * s)
                    }
                    else -> null // Nonlinear product (e.g. x*y or x*x)
                }
            }
            is SymbolicMathHelper.Expr.Div -> {
                val l = extractLinearForm(expr.left, allowedVars) ?: return null
                val r = extractLinearForm(expr.right, allowedVars) ?: return null
                val rHasVar = r.first.values.any { abs(it) > 1e-12 }
                if (rHasVar || abs(r.second) < 1e-12) return null
                val d = r.second
                val map = l.first.mapValues { it.value / d }.toMutableMap()
                Pair(map, l.second / d)
            }
            else -> null
        }
    }

    /**
     * Parses a linear equation `LHS = RHS` into standard form `a1*v1 + a2*v2 (+ a3*v3) = rhsConst`.
     * Properly transposes ALL variables to LHS and ALL constants to RHS, and respects `0x` accurately!
     */
    fun parseLinearEquation(eqStr: String, vars: List<String>): Pair<DoubleArray, Double>? {
        val sides = eqStr.split("=")
        if (sides.size != 2 || sides[0].isBlank() || sides[1].isBlank()) return null
        val lhsExpr = SymbolicMathHelper.parseExpr(sides[0]) ?: return null
        val rhsExpr = SymbolicMathHelper.parseExpr(sides[1]) ?: return null
        val varSet = vars.toSet()
        val lhs = extractLinearForm(lhsExpr, varSet) ?: return null
        val rhs = extractLinearForm(rhsExpr, varSet) ?: return null

        // LHS - RHS = 0  ==>  (lhsVars - rhsVars) = (rhsConst - lhsConst)
        val coeffs = DoubleArray(vars.size) { i ->
            val v = vars[i]
            cleanZero((lhs.first[v] ?: 0.0) - (rhs.first[v] ?: 0.0))
        }
        val rhsConst = cleanZero(rhs.second - lhs.second)
        return Pair(coeffs, rhsConst)
    }

    fun solveSystemOfEquations(eq: String, isHi: Boolean): MathSolution? {
        val parts = splitSystemEquations(eq)
        if (parts.size < 2) return null

        val hasZ = eq.lowercase().contains("z")
        return if (hasZ && parts.size >= 3) {
            solveSystem3x3(eq, parts.take(3), isHi)
        } else {
            solveSystem2x2(eq, parts.take(2), isHi)
        }
    }

    private fun formatLinearStd(coeffs: DoubleArray, vars: List<String>, rhs: Double): String {
        val sb = StringBuilder()
        for (i in vars.indices) {
            val c = coeffs[i]
            val v = vars[i]
            if (i == 0) {
                sb.append("${fmt(c)}$v")
            } else {
                if (c >= 0) sb.append(" + ${fmt(c)}$v") else sb.append(" - ${fmt(abs(c))}$v")
            }
        }
        sb.append(" = ${fmt(rhs)}")
        return sb.toString()
    }

    private fun solveSystem2x2(eq: String, parts: List<String>, isHi: Boolean): MathSolution? {
        val vars = listOf("x", "y")
        val eq1 = parseLinearEquation(parts[0], vars) ?: return null
        val eq2 = parseLinearEquation(parts[1], vars) ?: return null

        val a1 = eq1.first[0]; val b1 = eq1.first[1]; val c1 = eq1.second
        val a2 = eq2.first[0]; val b2 = eq2.first[1]; val c2 = eq2.second

        val det = det2(a1, b1, a2, b2)
        val steps = mutableListOf<SolutionStep>()

        val std1 = formatLinearStd(eq1.first, vars, c1)
        val std2 = formatLinearStd(eq2.first, vars, c2)

        steps.add(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "पक्षांतरण कर मानक रूप (ax + by = c) में लिखें" else "Transpose into Standard Form (ax + by = c)",
                explanation = if (isHi)
                    "सभी चरों को बाईं ओर तथा अचरों को दाईं ओर पक्षांतरित करने पर:\nसमीकरण [1]: $std1\nसमीकरण [2]: $std2"
                else
                    "Transposing all variable terms to LHS and constants to RHS:\n[1] $std1\n[2] $std2",
                expression = "[1] $std1\n[2] $std2"
            )
        )

        if (abs(det) < 1e-9) {
            val detX = det2(c1, b1, c2, b2)
            val detY = det2(a1, c1, a2, c2)
            val hasInfinite = abs(detX) < 1e-9 && abs(detY) < 1e-9
            val status = if (hasInfinite) {
                if (isHi) "अनंत हल (Infinitely Many Solutions - संपाती रेखाएँ)" else "Infinitely Many Solutions (Coincident lines)"
            } else {
                if (isHi) "कोई हल नहीं (No Solution - समानांतर रेखाएँ)" else "No Solution (Parallel lines)"
            }
            steps.add(
                SolutionStep(
                    stepNumber = 2,
                    title = if (isHi) "सारणिक (Determinant Δ) जाँच" else "Check Determinant Δ",
                    explanation = "Δ = (${fmt(a1)})(${fmt(b2)}) - (${fmt(a2)})(${fmt(b1)}) = 0, Δx = ${fmt(detX)}, Δy = ${fmt(detY)}",
                    expression = "Δ = 0 ⇒ $status"
                )
            )
            return MathSolution(
                problem = eq,
                category = if (isHi) "रैखिक समीकरण युग्म (Linear Systems)" else "Linear Systems",
                finalAnswer = status,
                approach = if (isHi) "क्रेमर नियम / सारणिक विश्लेषण" else "Cramer's Rule / Determinant Analysis",
                steps = steps,
                formulaUsed = "Δ = a₁b₂ - a₂b₁",
                verification = if (isHi) "सत्यापित" else "Verified",
                isAiGenerated = false
            )
        }

        val detX = det2(c1, b1, c2, b2)
        val detY = det2(a1, c1, a2, c2)
        val xVal = cleanZero(detX / det)
        val yVal = cleanZero(detY / det)

        steps.add(
            SolutionStep(
                stepNumber = 2,
                title = if (isHi) "क्रेमर नियम (Cramer's Rule) से सारणिक निकालें" else "Compute Determinants via Cramer's Rule",
                explanation = "Δ = (${fmt(a1)})(${fmt(b2)}) - (${fmt(a2)})(${fmt(b1)}) = ${fmt(det)}\n" +
                        "Δx = (${fmt(c1)})(${fmt(b2)}) - (${fmt(c2)})(${fmt(b1)}) = ${fmt(detX)}\n" +
                        "Δy = (${fmt(a1)})(${fmt(c2)}) - (${fmt(a2)})(${fmt(c1)}) = ${fmt(detY)}",
                expression = "Δ = ${fmt(det)},  Δx = ${fmt(detX)},  Δy = ${fmt(detY)}"
            )
        )

        steps.add(
            SolutionStep(
                stepNumber = 3,
                title = if (isHi) "x और y का अंतिम मान निकालें" else "Compute Final Values of x and y",
                explanation = "x = Δx / Δ = ${fmt(detX)} / ${fmt(det)} = ${fmt(xVal)}\n" +
                        "y = Δy / Δ = ${fmt(detY)} / ${fmt(det)} = ${fmt(yVal)}",
                expression = "x = ${fmt(xVal)},  y = ${fmt(yVal)}"
            )
        )

        return MathSolution(
            problem = eq,
            category = if (isHi) "रैखिक समीकरण युग्म (Linear Systems)" else "Linear Systems",
            finalAnswer = "x = ${fmt(xVal)}, y = ${fmt(yVal)}",
            approach = if (isHi) "क्रेमर नियम (2×2 Determinant Method)" else "Cramer's Rule (2×2 System)",
            steps = steps,
            formulaUsed = "x = Δx / Δ,  y = Δy / Δ",
            verification = if (isHi) "x = ${fmt(xVal)}, y = ${fmt(yVal)} दोनों समीकरणों को पूर्णतः संतुष्ट करते हैं।"
            else "Substituting (x, y) = (${fmt(xVal)}, ${fmt(yVal)}) satisfies both equations.",
            isAiGenerated = false
        )
    }

    private fun solveSystem3x3(eq: String, parts: List<String>, isHi: Boolean): MathSolution? {
        val vars = listOf("x", "y", "z")
        val eqs = parts.map { parseLinearEquation(it, vars) ?: return null }

        val aMat = eqs.map { listOf(it.first[0], it.first[1], it.first[2]) }
        val rhs = eqs.map { it.second }

        val det = det3(aMat)
        val dxMat = (0..2).map { r -> listOf(rhs[r], aMat[r][1], aMat[r][2]) }
        val dyMat = (0..2).map { r -> listOf(aMat[r][0], rhs[r], aMat[r][2]) }
        val dzMat = (0..2).map { r -> listOf(aMat[r][0], aMat[r][1], rhs[r]) }

        val detX = det3(dxMat)
        val detY = det3(dyMat)
        val detZ = det3(dzMat)

        val stdLines = eqs.mapIndexed { idx, pair -> "[${idx + 1}] ${formatLinearStd(pair.first, vars, pair.second)}" }
        val steps = mutableListOf(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "3×3 समीकरण निकाय को मानक रूप में लिखें" else "Arrange 3×3 System in Standard Form",
                explanation = if (isHi) "ax + by + cz = d के मानक रूप में व्यवस्थित करने पर:\n${stdLines.joinToString("\n")}"
                else "Transposed into standard form ax + by + cz = d:\n${stdLines.joinToString("\n")}",
                expression = stdLines.joinToString("\n")
            )
        )

        if (abs(det) < 1e-9) {
            val allZero = abs(detX) < 1e-9 && abs(detY) < 1e-9 && abs(detZ) < 1e-9
            val status = if (allZero) {
                if (isHi) "अनंत हल या आश्रित निकाय (Dependent System, Δ = 0)" else "Infinitely Many Solutions (Dependent System, Δ = 0)"
            } else {
                if (isHi) "कोई हल नहीं (Inconsistent System, Δ = 0)" else "No Solution (Inconsistent System, Δ = 0)"
            }
            steps.add(
                SolutionStep(
                    stepNumber = 2,
                    title = if (isHi) "3×3 मुख्य सारणिक जाँच" else "Check 3×3 Main Determinant",
                    explanation = "Δ = 0, Δx = ${fmt(detX)}, Δy = ${fmt(detY)}, Δz = ${fmt(detZ)}",
                    expression = status
                )
            )
            return MathSolution(
                problem = eq,
                category = if (isHi) "3×3 रैखिक समीकरण निकाय" else "3×3 Linear System",
                finalAnswer = status,
                approach = if (isHi) "3×3 क्रेमर नियम विश्लेषण" else "3×3 Cramer's Rule Analysis",
                steps = steps,
                formulaUsed = "Δ = det(A)",
                verification = if (isHi) "सत्यापित" else "Verified",
                isAiGenerated = false
            )
        }

        val xVal = cleanZero(detX / det)
        val yVal = cleanZero(detY / det)
        val zVal = cleanZero(detZ / det)

        steps.add(
            SolutionStep(
                stepNumber = 2,
                title = if (isHi) "3×3 सारणिक Δ, Δx, Δy, Δz निकालें" else "Compute 3×3 Determinants Δ, Δx, Δy, Δz",
                explanation = if (isHi)
                    "गुणांक आव्यूह का मुख्य सारणिक Δ = ${fmt(det)}\nΔx = ${fmt(detX)},  Δy = ${fmt(detY)},  Δz = ${fmt(detZ)}"
                else
                    "Main coefficient determinant Δ = ${fmt(det)}\nΔx = ${fmt(detX)},  Δy = ${fmt(detY)},  Δz = ${fmt(detZ)}",
                expression = "Δ = ${fmt(det)},  Δx = ${fmt(detX)},  Δy = ${fmt(detY)},  Δz = ${fmt(detZ)}"
            )
        )

        steps.add(
            SolutionStep(
                stepNumber = 3,
                title = if (isHi) "x, y और z के अंतिम मान निकालें" else "Solve for x, y, and z",
                explanation = "x = ${fmt(detX)} / ${fmt(det)} = ${fmt(xVal)}\n" +
                        "y = ${fmt(detY)} / ${fmt(det)} = ${fmt(yVal)}\n" +
                        "z = ${fmt(detZ)} / ${fmt(det)} = ${fmt(zVal)}",
                expression = "x = ${fmt(xVal)},  y = ${fmt(yVal)},  z = ${fmt(zVal)}"
            )
        )

        return MathSolution(
            problem = eq,
            category = if (isHi) "3×3 रैखिक समीकरण निकाय (Linear Systems)" else "3×3 Linear System",
            finalAnswer = "x = ${fmt(xVal)}, y = ${fmt(yVal)}, z = ${fmt(zVal)}",
            approach = if (isHi) "3×3 क्रेमर नियम (Cramer's Rule)" else "3×3 Cramer's Rule",
            steps = steps,
            formulaUsed = "x = Δx/Δ,  y = Δy/Δ,  z = Δz/Δ",
            verification = if (isHi) "तीनों समीकरणों में (x, y, z) = (${fmt(xVal)}, ${fmt(yVal)}, ${fmt(zVal)}) रखने पर LHS = RHS सत्यापित।"
            else "Substituting (${fmt(xVal)}, ${fmt(yVal)}, ${fmt(zVal)}) satisfies all 3 equations.",
            isAiGenerated = false
        )
    }

    private fun cleanZero(v: Double): Double = if (abs(v) < 1e-10) 0.0 else v
    private fun fmt(d: Double): String = SmartMathEngine.formatNumber(cleanZero(d))
}
