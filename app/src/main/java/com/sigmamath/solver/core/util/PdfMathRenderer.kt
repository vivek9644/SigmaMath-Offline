package com.sigmamath.solver.core.util

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin 2D Mathematical AST and Canvas Vector Typesetter for PDF Export.
 *
 * Parses algebraic/calculus expressions into structured 2D math nodes (stacked fractions,
 * tall integrals with limits, bracketed matrices, vector square roots with vinculum overbar,
 * and raised superscripts / lowered subscripts) and renders them crisply onto Android PDF Canvas.
 */
sealed class PdfMathNode {
    data class TextNode(val text: String) : PdfMathNode()
    data class FractionNode(val numerator: PdfMathNode, val denominator: PdfMathNode) : PdfMathNode()
    data class SqrtNode(val inner: PdfMathNode) : PdfMathNode()
    data class IntegralNode(
        val lower: PdfMathNode?,
        val upper: PdfMathNode?,
        val body: PdfMathNode
    ) : PdfMathNode()
    data class MatrixNode(val rows: List<List<PdfMathNode>>) : PdfMathNode()
    data class ScriptNode(
        val base: PdfMathNode,
        val superscript: PdfMathNode? = null,
        val subscript: PdfMathNode? = null
    ) : PdfMathNode()
    data class RowNode(val children: List<PdfMathNode>) : PdfMathNode()
}

data class PdfMathBox(
    val width: Float,
    val ascent: Float,   // Distance above baseline (positive)
    val descent: Float   // Distance below baseline (positive)
) {
    val totalHeight: Float get() = ascent + descent
}

object PdfMathRenderer {

    /**
     * Returns true when an expression benefits from 2D vector math typesetting
     * (fractions, integrals, matrices, square roots, superscripts/subscripts)
     * AND is not a long prose sentence.
     */
    fun shouldRenderAs2DMath(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isBlank() || trimmed.length > 140 || trimmed.contains('\n')) return false
        val wordCount = trimmed.split(Regex("""\s+""")).count { tok ->
            tok.length >= 4 && tok.all { it.isLetter() || it in '\u0900'..'\u097F' }
        }
        if (wordCount >= 5) return false
        return trimmed.contains("/") ||
                trimmed.contains("\\frac") ||
                trimmed.contains("∫") ||
                trimmed.contains("√") ||
                trimmed.contains("sqrt(", ignoreCase = true) ||
                trimmed.contains("^") ||
                trimmed.contains("_") ||
                Regex("""\[[^\[\]]*;[^\[\]]*\]""").containsMatchIn(trimmed)
    }

    /**
     * Parses a raw math string into a 2D [PdfMathNode] tree.
     * Pure JVM-safe function (no Android framework dependencies).
     */
    fun parsePdfMathExpression(raw: String): PdfMathNode {
        val cleaned = preprocessInput(raw)
        val nodes = parseSequence(cleaned, 0, cleaned.length)
        return when (nodes.size) {
            0 -> PdfMathNode.TextNode("")
            1 -> nodes[0]
            else -> PdfMathNode.RowNode(nodes)
        }
    }

    private fun preprocessInput(raw: String): String {
        return raw.trim()
            .replace("×", "·")
            .replace("²", "^2")
            .replace("³", "^3")
            .replace("⁻¹", "^(-1)")
            .replace("₁", "_1")
            .replace("₂", "_2")
            .replace("₃", "_3")
            .replace(Regex("""\\cdot\b"""), "·")
            .replace(Regex("""\\times\b"""), "×")
            .replace(Regex("""\\pm\b"""), "±")
            .replace(Regex("""\\pi\b"""), "π")
            .replace(Regex("""\\theta\b"""), "θ")
            .replace(Regex("""\\infty\b"""), "∞")
            .replace(Regex("""\\int\b"""), "∫")
            .replace(Regex("""\\sqrt\b"""), "sqrt")
    }

    private fun parseSequence(s: String, start: Int, end: Int): List<PdfMathNode> {
        val rawNodes = mutableListOf<PdfMathNode>()
        var i = start

        while (i < end) {
            // 1. LaTeX \frac{num}{den}
            if (s.startsWith("\\frac", i)) {
                val p1 = skipSpaces(s, i + 5, end)
                val numGroup = readBraceGroup(s, p1, end)
                if (numGroup != null) {
                    val p2 = skipSpaces(s, numGroup.second, end)
                    val denGroup = readBraceGroup(s, p2, end)
                    if (denGroup != null) {
                        rawNodes.add(
                            PdfMathNode.FractionNode(
                                parsePdfMathExpression(numGroup.first),
                                parsePdfMathExpression(denGroup.first)
                            )
                        )
                        i = denGroup.second
                        continue
                    }
                }
            }

            // 2. Integral: ∫_a^b body or ∫ body
            if (s[i] == '∫') {
                var pos = i + 1
                var lower: PdfMathNode? = null
                var upper: PdfMathNode? = null
                repeat(2) {
                    pos = skipSpaces(s, pos, end)
                    if (pos < end && s[pos] == '_') {
                        val grp = readScriptAtom(s, pos + 1, end)
                        lower = parsePdfMathExpression(grp.first)
                        pos = grp.second
                    } else if (pos < end && s[pos] == '^') {
                        val grp = readScriptAtom(s, pos + 1, end)
                        upper = parsePdfMathExpression(grp.first)
                        pos = grp.second
                    }
                }
                val rest = s.substring(pos, end).trim()
                val body = if (rest.isNotBlank()) parsePdfMathExpression(rest) else PdfMathNode.TextNode("")
                rawNodes.add(PdfMathNode.IntegralNode(lower, upper, body))
                return collapseBinaryFractions(rawNodes)
            }

            // 3. Matrix: [a, b; c, d]
            if (s[i] == '[') {
                val closeIdx = findMatchingDelimiter(s, i, end, '[', ']')
                if (closeIdx > i) {
                    val inner = s.substring(i + 1, closeIdx)
                    if (inner.contains(";")) {
                        val rows = inner.split(";").mapNotNull { rowStr ->
                            val cells = rowStr.split(",").map { cell ->
                                parsePdfMathExpression(cell.trim())
                            }
                            if (cells.isEmpty()) null else cells
                        }
                        if (rows.isNotEmpty()) {
                            rawNodes.add(PdfMathNode.MatrixNode(rows))
                            i = closeIdx + 1
                            continue
                        }
                    }
                }
            }

            // 4. Square root: sqrt(...) or √(...) or √token
            if (s.startsWith("sqrt", i, ignoreCase = true) && i + 4 < end && s[i + 4] == '(') {
                val closeIdx = findMatchingDelimiter(s, i + 4, end, '(', ')')
                if (closeIdx > i + 4) {
                    val inner = s.substring(i + 5, closeIdx)
                    rawNodes.add(PdfMathNode.SqrtNode(parsePdfMathExpression(inner)))
                    i = closeIdx + 1
                    continue
                }
            }
            if (s[i] == '√') {
                val next = skipSpaces(s, i + 1, end)
                if (next < end && s[next] == '(') {
                    val closeIdx = findMatchingDelimiter(s, next, end, '(', ')')
                    if (closeIdx > next) {
                        val inner = s.substring(next + 1, closeIdx)
                        rawNodes.add(PdfMathNode.SqrtNode(parsePdfMathExpression(inner)))
                        i = closeIdx + 1
                        continue
                    }
                } else if (next < end) {
                    val atom = readSimpleAtom(s, next, end)
                    if (atom.first.isNotEmpty()) {
                        rawNodes.add(PdfMathNode.SqrtNode(parsePdfMathExpression(atom.first)))
                        i = atom.second
                        continue
                    }
                }
            }

            // 5. Parenthesized group (kept intact for fraction collapsing like (a+b)/(c+d))
            if (s[i] == '(') {
                val closeIdx = findMatchingDelimiter(s, i, end, '(', ')')
                if (closeIdx > i) {
                    val innerStr = s.substring(i + 1, closeIdx)
                    val innerNode = parsePdfMathExpression(innerStr)
                    // Check if immediately followed by ^ or _ or /
                    val afterPos = skipSpaces(s, closeIdx + 1, end)
                    val isPartOfFraction = (afterPos < end && s[afterPos] == '/') ||
                            (rawNodes.lastOrNull() is PdfMathNode.TextNode && (rawNodes.last() as PdfMathNode.TextNode).text == "/")
                    val groupNode = if (isPartOfFraction) {
                        innerNode
                    } else {
                        PdfMathNode.RowNode(
                            listOf(
                                PdfMathNode.TextNode("("),
                                innerNode,
                                PdfMathNode.TextNode(")")
                            )
                        )
                    }
                    rawNodes.add(groupNode)
                    i = closeIdx + 1
                    continue
                }
            }

            // 6. Superscript ^ or Subscript _ attached to previous node
            if ((s[i] == '^' || s[i] == '_') && rawNodes.isNotEmpty()) {
                val isSup = s[i] == '^'
                val atom = readScriptAtom(s, i + 1, end)
                if (atom.first.isNotEmpty()) {
                    val scriptNode = parsePdfMathExpression(atom.first)
                    val prev = rawNodes.removeAt(rawNodes.lastIndex)
                    val attached = when (prev) {
                        is PdfMathNode.ScriptNode -> if (isSup) prev.copy(superscript = scriptNode) else prev.copy(subscript = scriptNode)
                        else -> if (isSup) PdfMathNode.ScriptNode(prev, superscript = scriptNode) else PdfMathNode.ScriptNode(prev, subscript = scriptNode)
                    }
                    rawNodes.add(attached)
                    i = atom.second
                    continue
                }
            }

            // 7. Standalone slash token (candidate for 2D fraction collapse)
            if (s[i] == '/') {
                rawNodes.add(PdfMathNode.TextNode("/"))
                i++
                continue
            }

            // 8. Whitespace separator
            if (s[i].isWhitespace()) {
                var j = i
                while (j < end && s[j].isWhitespace()) j++
                rawNodes.add(PdfMathNode.TextNode(" "))
                i = j
                continue
            }

            // 9. Operators (+, -, =, <, >, ≤, ≥, ±, ,, ;)
            if (s[i] in charArrayOf('+', '-', '=', '<', '>', '≤', '≥', '±', '∓', ',', ';', '·', '×', ':')) {
                rawNodes.add(PdfMathNode.TextNode(s[i].toString()))
                i++
                continue
            }

            // 10. Regular alphanumeric / symbol token (stops before ^, _, /, (, [, √, ∫, operators, space)
            val startTok = i
            while (i < end &&
                !s[i].isWhitespace() &&
                s[i] !in charArrayOf('^', '_', '/', '(', ')', '[', ']', '{', '}', '√', '∫', '+', '-', '=', '<', '>', '≤', '≥', '±', '∓', ',', ';', '·', '×', ':') &&
                !s.startsWith("\\frac", i) &&
                !s.startsWith("sqrt(", i, ignoreCase = true)
            ) {
                i++
            }
            if (i > startTok) {
                rawNodes.add(PdfMathNode.TextNode(s.substring(startTok, i)))
            } else {
                rawNodes.add(PdfMathNode.TextNode(s[i].toString()))
                i++
            }
        }

        return collapseBinaryFractions(rawNodes)
    }

    /**
     * Converts `num / den` sequences (ignoring optional spaces around `/`) into stacked [PdfMathNode.FractionNode],
     * while preserving `d/dx` as a clean fraction too!
     */
    private fun collapseBinaryFractions(nodes: List<PdfMathNode>): List<PdfMathNode> {
        val out = mutableListOf<PdfMathNode>()
        var idx = 0
        while (idx < nodes.size) {
            val cur = nodes[idx]
            if (cur is PdfMathNode.TextNode && cur.text == "/") {
                // Pop trailing whitespace before '/'
                var hadSpaceBefore = false
                while (out.isNotEmpty() && out.last() is PdfMathNode.TextNode && (out.last() as PdfMathNode.TextNode).text.isBlank()) {
                    out.removeAt(out.lastIndex)
                    hadSpaceBefore = true
                }
                var nextIdx = idx + 1
                while (nextIdx < nodes.size && nodes[nextIdx] is PdfMathNode.TextNode && (nodes[nextIdx] as PdfMathNode.TextNode).text.isBlank()) {
                    nextIdx++
                }
                if (out.isNotEmpty() && nextIdx < nodes.size) {
                    val num = out.removeAt(out.lastIndex)
                    val den = nodes[nextIdx]
                    if (isValidFractionOperand(num) && isValidFractionOperand(den)) {
                        out.add(PdfMathNode.FractionNode(num, den))
                        idx = nextIdx + 1
                        continue
                    } else {
                        out.add(num)
                        if (hadSpaceBefore) out.add(PdfMathNode.TextNode(" "))
                    }
                }
            }
            out.add(cur)
            idx++
        }
        return out
    }

    private fun isValidFractionOperand(node: PdfMathNode): Boolean {
        if (node is PdfMathNode.TextNode) {
            val t = node.text.trim()
            if (t.isEmpty() || t in setOf("+", "-", "=", "<", ">", ",", ";", ":", "±", "·", "×")) return false
        }
        return true
    }

    private fun skipSpaces(s: String, start: Int, end: Int): Int {
        var p = start
        while (p < end && s[p].isWhitespace()) p++
        return p
    }

    private fun readBraceGroup(s: String, start: Int, end: Int): Pair<String, Int>? {
        if (start >= end || s[start] != '{') return null
        val close = findMatchingDelimiter(s, start, end, '{', '}')
        return if (close > start) s.substring(start + 1, close) to (close + 1) else null
    }

    private fun readScriptAtom(s: String, start: Int, end: Int): Pair<String, Int> {
        if (start >= end) return "" to start
        return when (s[start]) {
            '(' -> {
                val close = findMatchingDelimiter(s, start, end, '(', ')')
                if (close > start) s.substring(start + 1, close) to (close + 1) else "" to start
            }
            '{' -> {
                val close = findMatchingDelimiter(s, start, end, '{', '}')
                if (close > start) s.substring(start + 1, close) to (close + 1) else "" to start
            }
            else -> readSimpleAtom(s, start, end)
        }
    }

    private fun readSimpleAtom(s: String, start: Int, end: Int): Pair<String, Int> {
        var i = start
        if (i < end && s[i] == '-') i++
        while (i < end && (s[i].isLetterOrDigit() || s[i] == '.' || s[i] == 'π' || s[i] == '∞')) {
            i++
        }
        return s.substring(start, i) to i
    }

    private fun findMatchingDelimiter(s: String, openIdx: Int, end: Int, open: Char, close: Char): Int {
        var depth = 0
        for (i in openIdx until end) {
            when (s[i]) {
                open -> depth++
                close -> {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return -1
    }

    // =========================================================================
    // 2D MEASUREMENT & VECTOR CANVAS DRAWING
    // =========================================================================

    private fun scaledPaint(base: Paint, scale: Float): Paint = Paint(base).apply {
        textSize = (base.textSize * scale).coerceAtLeast(6.5f)
    }

    fun measure(node: PdfMathNode, paint: Paint): PdfMathBox {
        val fm = paint.fontMetrics
        val baseAscent = -fm.ascent
        val baseDescent = fm.descent
        val ts = paint.textSize

        return when (node) {
            is PdfMathNode.TextNode -> {
                val w = paint.measureText(node.text)
                PdfMathBox(w, baseAscent, baseDescent)
            }
            is PdfMathNode.RowNode -> {
                var w = 0f
                var maxA = baseAscent
                var maxD = baseDescent
                node.children.forEach { child ->
                    val b = measure(child, paint)
                    w += b.width
                    maxA = max(maxA, b.ascent)
                    maxD = max(maxD, b.descent)
                }
                PdfMathBox(w, maxA, maxD)
            }
            is PdfMathNode.FractionNode -> {
                val childPaint = scaledPaint(paint, 0.84f)
                val numBox = measure(node.numerator, childPaint)
                val denBox = measure(node.denominator, childPaint)
                val padX = ts * 0.25f
                val gap = ts * 0.18f
                val axisOffset = ts * 0.30f // Fraction bar sits slightly above text baseline
                val w = max(numBox.width, denBox.width) + padX * 2f
                val ascent = axisOffset + gap + numBox.totalHeight
                val descent = max(baseDescent, denBox.totalHeight + gap - axisOffset)
                PdfMathBox(w, ascent, descent)
            }
            is PdfMathNode.SqrtNode -> {
                val innerBox = measure(node.inner, paint)
                val hookW = ts * 0.72f
                val topPad = ts * 0.22f
                val rightPad = ts * 0.16f
                PdfMathBox(
                    width = hookW + innerBox.width + rightPad,
                    ascent = innerBox.ascent + topPad,
                    descent = innerBox.descent
                )
            }
            is PdfMathNode.IntegralNode -> {
                val symW = ts * 0.85f
                val limitPaint = scaledPaint(paint, 0.68f)
                val lowerBox = node.lower?.let { measure(it, limitPaint) }
                val upperBox = node.upper?.let { measure(it, limitPaint) }
                val bodyBox = measure(node.body, paint)
                val limitsW = max(lowerBox?.width ?: 0f, upperBox?.width ?: 0f)
                val totalSymW = symW + (if (limitsW > 0f) limitsW + ts * 0.18f else ts * 0.14f)
                val symAsc = ts * 1.15f + (upperBox?.totalHeight ?: 0f) * 0.35f
                val symDesc = ts * 0.55f + (lowerBox?.totalHeight ?: 0f) * 0.35f
                PdfMathBox(
                    width = totalSymW + bodyBox.width,
                    ascent = max(symAsc, bodyBox.ascent),
                    descent = max(symDesc, bodyBox.descent)
                )
            }
            is PdfMathNode.MatrixNode -> {
                val cellPaint = scaledPaint(paint, 0.86f)
                val colCount = node.rows.maxOfOrNull { it.size } ?: 0
                if (colCount == 0) return PdfMathBox(0f, baseAscent, baseDescent)
                val colWidths = FloatArray(colCount)
                val rowHeights = FloatArray(node.rows.size)
                node.rows.forEachIndexed { r, row ->
                    var maxH = cellPaint.textSize * 1.1f
                    row.forEachIndexed { c, cell ->
                        val b = measure(cell, cellPaint)
                        colWidths[c] = max(colWidths[c], b.width)
                        maxH = max(maxH, b.totalHeight)
                    }
                    rowHeights[r] = maxH
                }
                val colGap = ts * 0.75f
                val rowGap = ts * 0.30f
                val bracketW = ts * 0.45f
                val innerW = colWidths.sum() + colGap * max(0, colCount - 1)
                val totalH = rowHeights.sum() + rowGap * max(0, node.rows.size - 1) + ts * 0.3f
                val mid = ts * 0.30f
                PdfMathBox(
                    width = innerW + bracketW * 2f + ts * 0.3f,
                    ascent = totalH / 2f + mid,
                    descent = max(baseDescent, totalH / 2f - mid)
                )
            }
            is PdfMathNode.ScriptNode -> {
                val baseBox = measure(node.base, paint)
                val scriptPaint = scaledPaint(paint, 0.70f)
                val supBox = node.superscript?.let { measure(it, scriptPaint) }
                val subBox = node.subscript?.let { measure(it, scriptPaint) }
                val scriptW = max(supBox?.width ?: 0f, subBox?.width ?: 0f)
                val supAsc = if (supBox != null) baseBox.ascent + supBox.ascent * 0.55f else baseBox.ascent
                val subDesc = if (subBox != null) max(baseBox.descent, subBox.descent + ts * 0.25f) else baseBox.descent
                PdfMathBox(
                    width = baseBox.width + scriptW + ts * 0.06f,
                    ascent = supAsc,
                    descent = subDesc
                )
            }
        }
    }

    /**
     * Measures and draws [rawExpression] as 2D vector math starting at (x, topY) within [maxWidth].
     * Automatically scales down gently if slightly wider than [maxWidth].
     * @return Total vertical height consumed (px).
     */
    fun drawExpressionInBox(
        canvas: Canvas,
        rawExpression: String,
        x: Float,
        topY: Float,
        maxWidth: Float,
        basePaint: Paint
    ): Float {
        val node = parsePdfMathExpression(rawExpression)
        val rawBox = measure(node, basePaint)
        val scale = if (rawBox.width > maxWidth && rawBox.width > 0f) {
            (maxWidth / rawBox.width).coerceIn(0.68f, 1.0f)
        } else 1.0f
        val effectivePaint = if (scale < 0.99f) scaledPaint(basePaint, scale) else basePaint
        val box = if (scale < 0.99f) measure(node, effectivePaint) else rawBox
        val baselineY = topY + box.ascent
        drawNode(canvas, node, x, baselineY, effectivePaint)
        return box.totalHeight
    }

    /**
     * Pre-measures the rendered height of [rawExpression] within [maxWidth] so PDF pagination
     * can call `ensureSpace(...)` accurately before drawing.
     */
    fun measureExpressionHeight(rawExpression: String, maxWidth: Float, basePaint: Paint): Float {
        val node = parsePdfMathExpression(rawExpression)
        val rawBox = measure(node, basePaint)
        val scale = if (rawBox.width > maxWidth && rawBox.width > 0f) {
            (maxWidth / rawBox.width).coerceIn(0.68f, 1.0f)
        } else 1.0f
        val effectivePaint = if (scale < 0.99f) scaledPaint(basePaint, scale) else basePaint
        return measure(node, effectivePaint).totalHeight
    }

    fun drawNode(canvas: Canvas, node: PdfMathNode, x: Float, baselineY: Float, paint: Paint) {
        val ts = paint.textSize
        when (node) {
            is PdfMathNode.TextNode -> {
                if (node.text.isNotEmpty()) {
                    canvas.drawText(node.text, x, baselineY, paint)
                }
            }
            is PdfMathNode.RowNode -> {
                var curX = x
                node.children.forEach { child ->
                    val b = measure(child, paint)
                    drawNode(canvas, child, curX, baselineY, paint)
                    curX += b.width
                }
            }
            is PdfMathNode.FractionNode -> {
                val childPaint = scaledPaint(paint, 0.84f)
                val numBox = measure(node.numerator, childPaint)
                val denBox = measure(node.denominator, childPaint)
                val fullBox = measure(node, paint)
                val padX = ts * 0.25f
                val gap = ts * 0.18f
                val barY = baselineY - ts * 0.30f

                // Numerator centered above bar
                val numX = x + (fullBox.width - numBox.width) / 2f
                val numBaseline = barY - gap - numBox.descent
                drawNode(canvas, node.numerator, numX, numBaseline, childPaint)

                // Horizontal vinculum bar
                val linePaint = Paint(paint).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(0.9f, ts * 0.08f)
                }
                canvas.drawLine(x + padX * 0.35f, barY, x + fullBox.width - padX * 0.35f, barY, linePaint)

                // Denominator centered below bar
                val denX = x + (fullBox.width - denBox.width) / 2f
                val denBaseline = barY + gap + denBox.ascent
                drawNode(canvas, node.denominator, denX, denBaseline, childPaint)
            }
            is PdfMathNode.SqrtNode -> {
                val innerBox = measure(node.inner, paint)
                val hookW = ts * 0.72f
                val topY = baselineY - innerBox.ascent - ts * 0.16f
                val bottomY = baselineY + innerBox.descent * 0.65f
                val midY = baselineY - innerBox.ascent * 0.35f

                val strokePaint = Paint(paint).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(1.0f, ts * 0.085f)
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                val radicalPath = Path().apply {
                    moveTo(x + ts * 0.06f, midY)
                    lineTo(x + hookW * 0.32f, midY - ts * 0.08f)
                    lineTo(x + hookW * 0.56f, bottomY)
                    lineTo(x + hookW * 0.94f, topY)
                    lineTo(x + hookW + innerBox.width + ts * 0.10f, topY)
                }
                canvas.drawPath(radicalPath, strokePaint)
                drawNode(canvas, node.inner, x + hookW, baselineY, paint)
            }
            is PdfMathNode.IntegralNode -> {
                val symW = ts * 0.85f
                val limitPaint = scaledPaint(paint, 0.68f)
                val lowerBox = node.lower?.let { measure(it, limitPaint) }
                val upperBox = node.upper?.let { measure(it, limitPaint) }
                val limitsW = max(lowerBox?.width ?: 0f, upperBox?.width ?: 0f)

                val intPaint = Paint(paint).apply {
                    textSize = ts * 1.65f
                }
                canvas.drawText("∫", x, baselineY + ts * 0.22f, intPaint)

                if (node.upper != null && upperBox != null) {
                    drawNode(canvas, node.upper, x + symW * 0.82f, baselineY - ts * 0.78f, limitPaint)
                }
                if (node.lower != null && lowerBox != null) {
                    drawNode(canvas, node.lower, x + symW * 0.72f, baselineY + ts * 0.58f, limitPaint)
                }
                val bodyX = x + symW + (if (limitsW > 0f) limitsW + ts * 0.18f else ts * 0.14f)
                drawNode(canvas, node.body, bodyX, baselineY, paint)
            }
            is PdfMathNode.MatrixNode -> {
                val cellPaint = scaledPaint(paint, 0.86f)
                val colCount = node.rows.maxOfOrNull { it.size } ?: return
                val colWidths = FloatArray(colCount)
                val rowAscents = FloatArray(node.rows.size)
                val rowDescents = FloatArray(node.rows.size)
                node.rows.forEachIndexed { r, row ->
                    var maxA = cellPaint.textSize * 0.8f
                    var maxD = cellPaint.textSize * 0.25f
                    row.forEachIndexed { c, cell ->
                        val b = measure(cell, cellPaint)
                        colWidths[c] = max(colWidths[c], b.width)
                        maxA = max(maxA, b.ascent)
                        maxD = max(maxD, b.descent)
                    }
                    rowAscents[r] = maxA
                    rowDescents[r] = maxD
                }
                val colGap = ts * 0.75f
                val rowGap = ts * 0.30f
                val bracketW = ts * 0.45f
                val innerW = colWidths.sum() + colGap * max(0, colCount - 1)
                val totalH = (0 until node.rows.size).sumOf { (rowAscents[it] + rowDescents[it]).toDouble() }.toFloat() +
                        rowGap * max(0, node.rows.size - 1) + ts * 0.3f

                val midY = baselineY - ts * 0.30f
                val topY = midY - totalH / 2f
                val bottomY = midY + totalH / 2f
                val rightX = x + bracketW * 2f + innerW + ts * 0.3f

                val bracketPaint = Paint(paint).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(1.1f, ts * 0.09f)
                }
                val tick = bracketW * 0.65f
                // Left square bracket [
                canvas.drawLine(x + tick, topY, x + 2f, topY, bracketPaint)
                canvas.drawLine(x + 2f, topY, x + 2f, bottomY, bracketPaint)
                canvas.drawLine(x + 2f, bottomY, x + tick, bottomY, bracketPaint)
                // Right square bracket ]
                canvas.drawLine(rightX - tick, topY, rightX - 2f, topY, bracketPaint)
                canvas.drawLine(rightX - 2f, topY, rightX - 2f, bottomY, bracketPaint)
                canvas.drawLine(rightX - 2f, bottomY, rightX - tick, bottomY, bracketPaint)

                // Draw aligned matrix cells
                var curY = topY + ts * 0.15f
                node.rows.forEachIndexed { r, row ->
                    val rowBaseY = curY + rowAscents[r]
                    var curX = x + bracketW + ts * 0.15f
                    row.forEachIndexed { c, cell ->
                        val b = measure(cell, cellPaint)
                        val centeredX = curX + (colWidths[c] - b.width) / 2f
                        drawNode(canvas, cell, centeredX, rowBaseY, cellPaint)
                        curX += colWidths[c] + colGap
                    }
                    curY += rowAscents[r] + rowDescents[r] + rowGap
                }
            }
            is PdfMathNode.ScriptNode -> {
                val baseBox = measure(node.base, paint)
                drawNode(canvas, node.base, x, baselineY, paint)
                val scriptPaint = scaledPaint(paint, 0.70f)
                val scriptX = x + baseBox.width + ts * 0.04f
                node.superscript?.let { sup ->
                    val supBaseline = baselineY - baseBox.ascent * 0.58f
                    drawNode(canvas, sup, scriptX, supBaseline, scriptPaint)
                }
                node.subscript?.let { sub ->
                    val subBaseline = baselineY + ts * 0.25f
                    drawNode(canvas, sub, scriptX, subBaseline, scriptPaint)
                }
            }
        }
    }
}
