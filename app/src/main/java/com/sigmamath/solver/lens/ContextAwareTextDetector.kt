package com.sigmamath.solver.lens

import android.graphics.Rect
import com.sigmamath.solver.data.engine.WordProblemSolver
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Granularity detected by [ContextAwareTextDetector] under the Smart Magnifier reticle.
 */
enum class TextRecognitionScope {
    WORD,
    SENTENCE,
    PARAGRAPH,
    MATH
}

/**
 * Pure screen-space text node representation collected from AccessibilityService or OCR blocks.
 */
data class TextBoundingBlock(
    val text: String,
    val bounds: Rect,
    val depth: Int = 0,
    val className: String = "",
    val containerGroupId: Int = 0
)

/**
 * Context-aware recognition result preserving spatial geometry and reading order.
 */
data class ContextTextDetectionResult(
    val text: String,
    val scope: TextRecognitionScope,
    val isMath: Boolean,
    val targetX: Int,
    val targetY: Int,
    val bounds: Rect,
    val lineCount: Int = 1
)

/**
 * Pure, geometry-driven Context-Aware Text Detector (Hi Translate-style):
 * - Works on screen-space [TextBoundingBlock]s in < 3ms with zero allocations of Android framework IPC.
 * - Filters out giant container nodes when tighter leaf children exist.
 * - Clusters horizontal fragments on the same baseline in strict left-to-right reading order.
 * - Detects sentence boundaries (English `. ? !` & Hindi `। ॥`) and paragraph vertical-gap boundaries.
 * - Classifies cleanly into [TextRecognitionScope.WORD], [TextRecognitionScope.SENTENCE],
 *   [TextRecognitionScope.PARAGRAPH], or [TextRecognitionScope.MATH] while preserving full
 *   compatibility with [EquationNormalizer] and [WordProblemSolver].
 */
object ContextAwareTextDetector {

    private val SENTENCE_TERMINATOR_REGEX = Regex("""[.?!।॥]+(?:\s+|$)""")
    private val WORD_TOKEN_REGEX = Regex("""[\p{L}\p{N}\u0900-\u0963\u0966-\u097F]+(?:['’-][\p{L}\p{N}\u0900-\u0963\u0966-\u097F]+)*""")
    private val STANDALONE_EQUATION_REGEX = Regex(
        """^\s*(?:[a-zA-Z0-9\s\+\-\*\/×÷\^√π()\[\]{}.,=<>≤≥≈%]+|(?i)(?:det|inv|trace|transpose|sin|cos|tan|log|ln|lim|sum|nCr|nPr)\s*\(.*\))\s*$"""
    )
    private val QUESTION_START_MARKER_REGEX = Regex(
        """^\s*(?:q\.?\s*\d{1,3}|question\s*\d{1,3}|ex(?:ercise)?\.?\s*\d{1,3}|प्रश्न\s*\d{1,3}|प्र\.?\s*\d{1,3}|\d{1,3}\s*[\.\)]|\([0-9a-zA-Z]{1,3}\)|[a-zA-Z]\))\s+""",
        RegexOption.IGNORE_CASE
    )
    private val PROMPT_HEADER_ONLY_REGEX = Regex(
        """^\s*(?:q\.?\s*\d{1,3}|question\s*\d{1,3}|प्रश्न\s*\d{1,3}|solve(?:\s+for\s+[a-zA-Z])?|find(?:\s+the\s+value\s+of)?|evaluate|calculate|simplify|हल\s*करें|मान\s*ज्ञात\s*करें)\s*[:.\-]?\s*$""",
        RegexOption.IGNORE_CASE
    )

    private data class ClusteredLine(
        val blocks: List<TextBoundingBlock>,
        val text: String,
        val bounds: Rect
    )

    /**
     * Detects the most contextually appropriate Word, Sentence, Paragraph, or Math expression
     * centered around the lifted magnifier reticle coordinates ([x], [y]).
     */
    fun detectContextAtPoint(
        x: Int,
        y: Int,
        blocks: List<TextBoundingBlock>,
        maxSearchRadiusPx: Double = 320.0
    ): ContextTextDetectionResult? {
        val validBlocks = filterLeafPreferredBlocks(blocks)
        if (validBlocks.isEmpty()) return null

        val anchor = selectAnchorBlock(x, y, validBlocks, maxSearchRadiusPx) ?: return null
        val anchorText = normalizeWhitespace(anchor.text)
        if (anchorText.isBlank()) return null

        // If the single anchor block contains multiple lines (\n or \n\s*\n), isolate the exact
        // targeted sub-paragraph or targeted math/question line under reticle y instead of dumping the whole screen.
        if (anchor.text.contains('\n')) {
            val multiLineResult = isolateFromMultiLineAnchor(anchor.text, anchor.bounds, y)
            if (multiLineResult != null) {
                return multiLineResult
            }
        }

        // Cluster nearby spatially compatible blocks into visual reading lines
        val lines = clusterIntoLines(validBlocks)
        val anchorLineIndex = lines.indexOfFirst { line ->
            line.blocks.any { it === anchor }
        }.takeIf { it >= 0 } ?: return buildClassificationResult(
            text = anchorText,
            bounds = Rect(anchor.bounds),
            clusteredLineCount = anchor.text.lines().count { it.isNotBlank() }.coerceAtLeast(1)
        )

        val anchorLine = lines[anchorLineIndex]

        // 1. Standalone symbolic math line (e.g., "2x + 5 = 15" or "Q2. 4x - 8 = 12" in a list of equations):
        // Keep exact targeted equation cleanly stripped of numbering rather than merging adjacent list equations.
        if (isStandaloneSymbolicEquation(anchorLine.text)) {
            val cleanEq = EquationNormalizer.extractCleanMathFromLine(anchorLine.text)
                ?: EquationNormalizer.normalize(anchorLine.text).ifBlank { anchorLine.text }
            return ContextTextDetectionResult(
                text = cleanEq,
                scope = TextRecognitionScope.MATH,
                isMath = true,
                targetX = anchorLine.bounds.centerX(),
                targetY = anchorLine.bounds.centerY(),
                bounds = Rect(anchorLine.bounds),
                lineCount = 1
            )
        }

        // 2. Expand vertically to adjacent paragraph lines obeying line-spacing, column, & question boundaries
        val paragraphLines = expandParagraphLines(lines, anchorLineIndex)
        val mergedParagraphText = joinLinesSmartly(paragraphLines)
        val mergedBounds = unionRects(paragraphLines.map { it.bounds })

        // 3. Check if merged multi-line block is a solvable Math Word Problem (without multiple independent equations)
        val independentMathLinesCount = paragraphLines.count { hasIndependentMathExpression(it.text) }
        val normalizedMerged = EquationNormalizer.normalize(mergedParagraphText).ifBlank { mergedParagraphText }
        val isMultiLineWordProblem = paragraphLines.size >= 2 &&
            independentMathLinesCount <= 1 &&
            (WordProblemSolver.canSolve(normalizedMerged) ||
                (WordProblemSolver.looksLikeWordProblem(normalizedMerged) && independentMathLinesCount == 0))
        if (isMultiLineWordProblem) {
            return ContextTextDetectionResult(
                text = mergedParagraphText,
                scope = TextRecognitionScope.MATH,
                isMath = true,
                targetX = mergedBounds.centerX(),
                targetY = mergedBounds.centerY(),
                bounds = mergedBounds,
                lineCount = paragraphLines.size
            )
        }

        // 4. Smart Math Line Isolation: if the anchor line itself contains a clean math expression
        // (e.g., "Q1. Solve 2x + 5 = 15 for x" or "यदि 3x - 7 = 14 है तो x का मान"),
        // isolate THAT clean math expression instead of merging surrounding worksheet headings/lines!
        val anchorCleanMath = EquationNormalizer.extractCleanMathFromLine(anchorLine.text)
        if (!anchorCleanMath.isNullOrBlank()) {
            return ContextTextDetectionResult(
                text = anchorCleanMath,
                scope = TextRecognitionScope.MATH,
                isMath = true,
                targetX = anchorLine.bounds.centerX(),
                targetY = anchorLine.bounds.centerY(),
                bounds = Rect(anchorLine.bounds),
                lineCount = 1
            )
        }

        // 5. If anchor line itself is a single-line math expression / word problem, keep it focused
        if (EquationNormalizer.isLikelyMathExpression(anchorLine.text) && paragraphLines.size == 1) {
            return ContextTextDetectionResult(
                text = anchorLine.text,
                scope = TextRecognitionScope.MATH,
                isMath = true,
                targetX = anchorLine.bounds.centerX(),
                targetY = anchorLine.bounds.centerY(),
                bounds = Rect(anchorLine.bounds),
                lineCount = 1
            )
        }

        val totalVisualLines = max(
            paragraphLines.size,
            mergedParagraphText.lines().count { it.isNotBlank() }
        ).coerceAtLeast(1)

        return buildClassificationResult(
            text = mergedParagraphText,
            bounds = mergedBounds,
            clusteredLineCount = totalVisualLines
        )
    }

    /**
     * Classifies a clean, reading-order text string into WORD, SENTENCE, PARAGRAPH, or MATH.
     */
    fun classifyScope(text: String, visualLineCount: Int = 1): TextRecognitionScope {
        val cleaned = normalizeWhitespace(text)
        if (cleaned.isBlank()) return TextRecognitionScope.WORD

        if (EquationNormalizer.isLikelyMathExpression(cleaned) ||
            WordProblemSolver.looksLikeWordProblem(cleaned)
        ) {
            return TextRecognitionScope.MATH
        }

        val words = WORD_TOKEN_REGEX.findAll(cleaned).toList()
        if (words.size <= 1 && !cleaned.contains(' ') && visualLineCount <= 1) {
            return TextRecognitionScope.WORD
        }

        val sentenceCount = countSentences(cleaned)
        val hasMultipleLines = visualLineCount >= 2 || text.lines().count { it.isNotBlank() } >= 2

        return when {
            sentenceCount >= 2 -> TextRecognitionScope.PARAGRAPH
            hasMultipleLines && words.size >= 12 -> TextRecognitionScope.PARAGRAPH
            visualLineCount >= 3 && words.size >= 8 -> TextRecognitionScope.PARAGRAPH
            else -> TextRecognitionScope.SENTENCE
        }
    }

    private fun buildClassificationResult(
        text: String,
        bounds: Rect,
        clusteredLineCount: Int
    ): ContextTextDetectionResult {
        val cleaned = normalizeWhitespace(text)
        val scope = classifyScope(text, clusteredLineCount)
        val isMath = scope == TextRecognitionScope.MATH
        return ContextTextDetectionResult(
            text = cleaned,
            scope = scope,
            isMath = isMath,
            targetX = bounds.centerX(),
            targetY = bounds.centerY(),
            bounds = bounds,
            lineCount = clusteredLineCount.coerceAtLeast(1)
        )
    }

    private fun filterLeafPreferredBlocks(rawBlocks: List<TextBoundingBlock>): List<TextBoundingBlock> {
        val cleaned = rawBlocks.filter { b ->
            b.text.isNotBlank() && b.bounds.width() > 0 && b.bounds.height() > 0
        }
        if (cleaned.size <= 1) return cleaned

        // Drop coarse container wrappers (ViewGroup, Layout, WebView, ScrollView, CardView,
        // Compose semantics android.view.View, or any parent strictly enclosing multiple tighter leaf blocks)
        return cleaned.filter { candidate ->
            val candArea = candidate.bounds.width().toLong() * candidate.bounds.height().toLong()
            val isKnownContainer = candidate.className.contains("ViewGroup", ignoreCase = true) ||
                candidate.className.contains("Layout", ignoreCase = true) ||
                candidate.className.contains("WebView", ignoreCase = true) ||
                candidate.className.contains("ScrollView", ignoreCase = true) ||
                candidate.className.contains("RecyclerView", ignoreCase = true) ||
                candidate.className.contains("ListView", ignoreCase = true) ||
                candidate.className.contains("CardView", ignoreCase = true) ||
                candidate.className.contains("ViewPager", ignoreCase = true) ||
                candidate.className.equals("android.view.View", ignoreCase = true)

            val strictlyTighterChildren = cleaned.count { other ->
                if (other === candidate) return@count false
                val otherArea = other.bounds.width().toLong() * other.bounds.height().toLong()
                candidate.bounds.contains(other.bounds) && otherArea < candArea
            }

            when {
                isKnownContainer && strictlyTighterChildren >= 1 -> false
                strictlyTighterChildren >= 2 -> {
                    val significantlySmaller = cleaned.count { other ->
                        if (other === candidate) return@count false
                        val otherArea = other.bounds.width().toLong() * other.bounds.height().toLong()
                        candidate.bounds.contains(other.bounds) && otherArea <= (candArea * 7L) / 10L
                    }
                    significantlySmaller < 2
                }
                else -> true
            }
        }
    }

    private fun selectAnchorBlock(
        x: Int,
        y: Int,
        blocks: List<TextBoundingBlock>,
        maxSearchRadiusPx: Double
    ): TextBoundingBlock? {
        var bestBlock: TextBoundingBlock? = null
        var bestScore = Double.NEGATIVE_INFINITY

        for (block in blocks) {
            val bounds = block.bounds
            val inBounds = bounds.contains(x, y)
            val dist = if (inBounds) 0.0 else distanceToRect(x, y, bounds)
            if (!inBounds && dist > maxSearchRadiusPx) continue

            val containmentScore = if (inBounds) 120.0 else (50.0 - dist * 0.16).coerceAtLeast(0.0)
            val area = (bounds.width().toLong() * bounds.height().toLong()).coerceAtLeast(50L)
            val areaTightness = 55.0 / kotlin.math.log10(area.toDouble() + 10.0)
            val depthBonus = (block.depth * 1.5).coerceAtMost(24.0)

            val classBonus = when {
                block.className.contains("TextView", ignoreCase = true) ||
                    block.className.contains("EditText", ignoreCase = true) -> 20.0
                block.className.contains("Math", ignoreCase = true) ||
                    block.className.contains("Formula", ignoreCase = true) -> 28.0
                block.className.contains("ViewGroup", ignoreCase = true) ||
                    block.className.contains("Layout", ignoreCase = true) -> -25.0
                else -> 0.0
            }

            // Slight affinity for math expressions when equidistant, without starving normal text
            val mathAffinity = if (EquationNormalizer.isLikelyMathExpression(block.text)) 14.0 else 0.0

            val score = containmentScore + areaTightness + depthBonus + classBonus + mathAffinity
            if (score > bestScore) {
                bestScore = score
                bestBlock = block
            }
        }
        return bestBlock
    }

    private fun clusterIntoLines(blocks: List<TextBoundingBlock>): List<ClusteredLine> {
        val sortedByY = blocks.sortedWith(compareBy<TextBoundingBlock> { it.bounds.top }.thenBy { it.bounds.left })
        val lineGroups = mutableListOf<MutableList<TextBoundingBlock>>()

        for (block in sortedByY) {
            var matchedGroup: MutableList<TextBoundingBlock>? = null
            for (group in lineGroups) {
                val rep = group.last()
                if (areCompatibleContainers(rep.containerGroupId, block.containerGroupId) &&
                    areOnSameVisualLine(rep.bounds, block.bounds)
                ) {
                    matchedGroup = group
                    break
                }
            }
            if (matchedGroup != null) {
                matchedGroup.add(block)
            } else {
                lineGroups.add(mutableListOf(block))
            }
        }

        val result = mutableListOf<ClusteredLine>()
        for (group in lineGroups) {
            val ordered = group.sortedBy { it.bounds.left }
            // Split horizontally if two columns are separated by a huge horizontal gap
            val subChunks = mutableListOf<MutableList<TextBoundingBlock>>()
            for (item in ordered) {
                val current = subChunks.lastOrNull()
                if (current == null) {
                    subChunks.add(mutableListOf(item))
                } else {
                    val prev = current.last()
                    val avgH = ((prev.bounds.height() + item.bounds.height()) / 2f).coerceAtLeast(24f)
                    val horizontalGap = item.bounds.left - prev.bounds.right
                    val maxSameLineGap = max(avgH * 3.2f, 130f)
                    if (horizontalGap <= maxSameLineGap) {
                        current.add(item)
                    } else {
                        subChunks.add(mutableListOf(item))
                    }
                }
            }

            for (chunk in subChunks) {
                val deduped = deduplicateOverlappingFragments(chunk)
                val lineText = deduped.joinToString(" ") { normalizeWhitespace(it.text) }.trim()
                if (lineText.isNotBlank()) {
                    result.add(ClusteredLine(deduped, lineText, unionRects(deduped.map { it.bounds })))
                }
            }
        }

        return result.sortedWith(compareBy<ClusteredLine> { it.bounds.top }.thenBy { it.bounds.left })
    }

    private fun expandParagraphLines(
        lines: List<ClusteredLine>,
        anchorIdx: Int
    ): List<ClusteredLine> {
        var start = anchorIdx
        var end = anchorIdx

        // Expand upward
        while (start > 0) {
            val upper = lines[start - 1]
            val lower = lines[start]
            if (canMergeParagraphLines(upper, lower)) {
                start--
            } else {
                break
            }
        }

        // Expand downward
        while (end < lines.lastIndex) {
            val upper = lines[end]
            val lower = lines[end + 1]
            if (canMergeParagraphLines(upper, lower)) {
                end++
            } else {
                break
            }
        }

        return lines.subList(start, end + 1)
    }

    private fun areCompatibleContainers(aGroup: Int, bGroup: Int): Boolean {
        return aGroup == 0 || bGroup == 0 || aGroup == bGroup
    }

    private fun canMergeParagraphLines(upper: ClusteredLine, lower: ClusteredLine): Boolean {
        // Keep distinct RecyclerView/ListView items (e.g., consecutive WhatsApp/Telegram chat bubbles) separate
        val upperGroup = upper.blocks.firstOrNull { it.containerGroupId != 0 }?.containerGroupId ?: 0
        val lowerGroup = lower.blocks.firstOrNull { it.containerGroupId != 0 }?.containerGroupId ?: 0
        if (!areCompatibleContainers(upperGroup, lowerGroup)) {
            return false
        }

        // Never merge MCQ option lines (e.g., "• A) 19", "(B) ₹1,800") into a math question
        if (EquationNormalizer.isMcqOptionLine(lower.text) || EquationNormalizer.isMcqOptionLine(upper.text)) {
            return false
        }

        // Never merge lines below a completed math question ending with '?'
        if (upper.text.trim().endsWith("?") &&
            (hasIndependentMathExpression(upper.text) || EquationNormalizer.isLikelyMathExpression(upper.text))
        ) {
            return false
        }

        // Never merge separate standalone symbolic equations or independent worksheet math lines
        if (isStandaloneSymbolicEquation(upper.text) || isStandaloneSymbolicEquation(lower.text)) {
            return false
        }
        if (startsWithQuestionMarker(lower.text)) {
            return false
        }
        val upperHasMath = hasIndependentMathExpression(upper.text)
        val lowerHasMath = hasIndependentMathExpression(lower.text)
        if ((upperHasMath && lowerHasMath) || (startsWithQuestionMarker(upper.text) && upperHasMath)) {
            return false
        }

        val upperH = upper.bounds.height().coerceAtLeast(16)
        val lowerH = lower.bounds.height().coerceAtLeast(16)
        val minH = min(upperH, lowerH).toFloat()
        val maxH = max(upperH, lowerH).toFloat()

        // Distinct font sizes (e.g., heading above body text) should not merge
        if (maxH / minH > 1.55f) return false

        val avgH = (upperH + lowerH) / 2f
        val gapY = lower.bounds.top - upper.bounds.bottom
        val maxParagraphGap = max(avgH * 0.85f, 18f)
        if (gapY > maxParagraphGap || gapY < -avgH * 0.35f) return false

        // Horizontal alignment / column overlap check
        val horizontalOverlap = min(upper.bounds.right, lower.bounds.right) - max(upper.bounds.left, lower.bounds.left)
        val leftDiff = abs(upper.bounds.left - lower.bounds.left)
        val minWidth = min(upper.bounds.width(), lower.bounds.width()).coerceAtLeast(1)

        val overlapsColumn = horizontalOverlap >= minWidth * 0.30f
        val alignedLeft = leftDiff <= max(avgH * 2.5f, 72f)
        return overlapsColumn || alignedLeft
    }

    private fun areOnSameVisualLine(a: Rect, b: Rect): Boolean {
        val overlapY = min(a.bottom, b.bottom) - max(a.top, b.top)
        val minH = min(a.height(), b.height()).coerceAtLeast(1)
        val centerDiffY = abs(a.centerY() - b.centerY())
        return overlapY >= minH * 0.45f || centerDiffY <= minH * 0.50f
    }

    private fun deduplicateOverlappingFragments(items: List<TextBoundingBlock>): List<TextBoundingBlock> {
        val kept = mutableListOf<TextBoundingBlock>()
        for (item in items) {
            val cleanText = normalizeWhitespace(item.text)
            val isDuplicate = kept.any { existing ->
                val existText = normalizeWhitespace(existing.text)
                val overlaps = Rect.intersects(existing.bounds, item.bounds)
                overlaps && (existText.equals(cleanText, ignoreCase = true) || existText.contains(cleanText))
            }
            if (!isDuplicate) {
                kept.add(item)
            }
        }
        return kept
    }

    private fun joinLinesSmartly(lines: List<ClusteredLine>): String {
        if (lines.isEmpty()) return ""
        val sb = StringBuilder()
        for ((idx, line) in lines.withIndex()) {
            val part = normalizeWhitespace(line.text)
            if (part.isBlank()) continue
            if (sb.isNotEmpty()) {
                // De-hyphenate wrapped English words like "photo-\nsynthesis"
                if (sb.endsWith("-") && !sb.endsWith(" -") && part.firstOrNull()?.isLowerCase() == true) {
                    sb.deleteCharAt(sb.length - 1)
                } else {
                    sb.append(' ')
                }
            }
            sb.append(part)
            if (idx < lines.lastIndex && sb.length > 900) break
        }
        return sb.toString().trim()
    }

    /**
     * Isolates the targeted sub-paragraph or specific targeted line inside a multi-line node
     * (e.g., a WebView, Notes editor, WhatsApp message, or worksheet TextView containing `\n`).
     */
    private fun isolateFromMultiLineAnchor(
        rawText: String,
        bounds: Rect,
        y: Int
    ): ContextTextDetectionResult? {
        // 1. If there are blank-line-separated paragraphs, pick the paragraph slice under reticle y first
        if (rawText.contains(Regex("""\n\s*\n"""))) {
            val (focusedSection, sectionBounds) = selectSubParagraphWithBounds(rawText, bounds, y)
            if (focusedSection.isNotBlank()) {
                // If that chosen paragraph itself contains multiple single-newline math/question lines, drill down!
                if (focusedSection.contains('\n')) {
                    val targetedLineResult = isolateSingleNewlineTarget(focusedSection, sectionBounds, y)
                    if (targetedLineResult != null) return targetedLineResult
                }
                val cleanMath = EquationNormalizer.extractCleanMathFromLine(focusedSection)
                if (!cleanMath.isNullOrBlank() && focusedSection.lines().count { it.isNotBlank() } <= 1) {
                    return ContextTextDetectionResult(
                        text = cleanMath,
                        scope = TextRecognitionScope.MATH,
                        isMath = true,
                        targetX = sectionBounds.centerX(),
                        targetY = sectionBounds.centerY(),
                        bounds = sectionBounds,
                        lineCount = 1
                    )
                }
                return buildClassificationResult(
                    text = focusedSection,
                    bounds = sectionBounds,
                    clusteredLineCount = focusedSection.lines().count { it.isNotBlank() }.coerceAtLeast(1)
                )
            }
        }

        // 2. Single-newline multi-line block: isolate targeted math / numbered line cleanly
        return isolateSingleNewlineTarget(rawText, bounds, y)
    }

    private fun isolateSingleNewlineTarget(
        rawText: String,
        bounds: Rect,
        y: Int
    ): ContextTextDetectionResult? {
        val rawLines = rawText.lines()
        val nonBlankIndices = rawLines.indices.filter { rawLines[it].isNotBlank() }
        if (nonBlankIndices.size < 2) return null

        // Count how many distinct numbered/math/MCQ lines exist inside this single TextView
        val nonBlankLines = nonBlankIndices.map { rawLines[it].trim() }
        val nonMcqLines = nonBlankLines.filterNot { EquationNormalizer.isMcqOptionLine(it) }
        val numberedLinesCount = nonMcqLines.count { startsWithQuestionMarker(it) }
        val mathLinesCount = nonMcqLines.count { hasIndependentMathExpression(it) }

        // If the entire block (excluding any MCQ option lines) is a single coherent word problem
        // without multiple numbered questions or multiple equations, preserve it cleanly without MCQ noise!
        if (numberedLinesCount <= 1 && mathLinesCount <= 1 && nonMcqLines.isNotEmpty()) {
            val joinedNonMcq = nonMcqLines.joinToString(" ")
            val normAll = EquationNormalizer.normalize(joinedNonMcq)
            if (WordProblemSolver.canSolve(normAll)) {
                return ContextTextDetectionResult(
                    text = normalizeWhitespace(joinedNonMcq),
                    scope = TextRecognitionScope.MATH,
                    isMath = true,
                    targetX = bounds.centerX(),
                    targetY = bounds.centerY(),
                    bounds = Rect(bounds),
                    lineCount = nonMcqLines.size
                )
            }
        }

        // Map reticle Y to the exact visual line index inside bounds
        val relY = ((y - bounds.top).toFloat() / bounds.height().coerceAtLeast(1).toFloat())
            .coerceIn(0f, 0.999f)
        val visualIdx = (relY * rawLines.size).toInt().coerceIn(0, rawLines.lastIndex)
        val pickedIdx = if (rawLines[visualIdx].isNotBlank()) {
            visualIdx
        } else {
            nonBlankIndices.minByOrNull { abs(it - visualIdx) } ?: return null
        }

        val lineHeight = (bounds.height().toFloat() / rawLines.size.coerceAtLeast(1)).coerceAtLeast(1f)
        fun sliceBoundsFor(idx: Int): Rect {
            val top = (bounds.top + idx * lineHeight).toInt().coerceIn(bounds.top, bounds.bottom)
            val bottom = (bounds.top + (idx + 1) * lineHeight).toInt().coerceIn(top + 1, bounds.bottom.coerceAtLeast(top + 1))
            return Rect(bounds.left, top, bounds.right, bottom)
        }

        val targetLine = rawLines[pickedIdx].trim()
        val targetSlice = sliceBoundsFor(pickedIdx)

        // A. Direct math line (either standalone equation or line with embedded equation like "Q2. Solve 3x - 4 = 11")
        val targetCleanMath = EquationNormalizer.extractCleanMathFromLine(targetLine)
        if (!targetCleanMath.isNullOrBlank()) {
            return ContextTextDetectionResult(
                text = targetCleanMath,
                scope = TextRecognitionScope.MATH,
                isMath = true,
                targetX = targetSlice.centerX(),
                targetY = targetSlice.centerY(),
                bounds = targetSlice,
                lineCount = 1
            )
        }

        // B. Prompt header right above an equation (e.g., "Solve for x:" -> next line "2x + 5 = 15")
        if (PROMPT_HEADER_ONLY_REGEX.matches(targetLine)) {
            val nextNonBlankIdx = nonBlankIndices.firstOrNull { it > pickedIdx && it <= pickedIdx + 2 }
            if (nextNonBlankIdx != null) {
                val nextLine = rawLines[nextNonBlankIdx].trim()
                val nextCleanMath = EquationNormalizer.extractCleanMathFromLine(nextLine)
                if (!nextCleanMath.isNullOrBlank()) {
                    val nextSlice = sliceBoundsFor(nextNonBlankIdx)
                    return ContextTextDetectionResult(
                        text = nextCleanMath,
                        scope = TextRecognitionScope.MATH,
                        isMath = true,
                        targetX = nextSlice.centerX(),
                        targetY = nextSlice.centerY(),
                        bounds = nextSlice,
                        lineCount = 1
                    )
                }
            }
        }

        // C. Single-line word problem inside a multi-question list (e.g., "Q1. ...\nQ2. ...")
        if (numberedLinesCount >= 2 || mathLinesCount >= 1) {
            if (EquationNormalizer.isLikelyMathExpression(targetLine)) {
                return ContextTextDetectionResult(
                    text = targetLine,
                    scope = TextRecognitionScope.MATH,
                    isMath = true,
                    targetX = targetSlice.centerX(),
                    targetY = targetSlice.centerY(),
                    bounds = targetSlice,
                    lineCount = 1
                )
            }
            // Even for a non-math numbered list item, isolate the targeted item rather than dumping the whole list
            if (numberedLinesCount >= 2) {
                return buildClassificationResult(
                    text = targetLine,
                    bounds = targetSlice,
                    clusteredLineCount = 1
                )
            }
        }

        return null
    }

    private fun selectSubParagraphWithBounds(rawText: String, bounds: Rect, y: Int): Pair<String, Rect> {
        val sections = rawText.split(Regex("""\n\s*\n+"""))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (sections.size <= 1) return rawText.trim() to Rect(bounds)

        val relY = ((y - bounds.top).toFloat() / bounds.height().coerceAtLeast(1).toFloat())
            .coerceIn(0f, 0.999f)
        val totalWeights = sections.sumOf { it.length.coerceAtLeast(12) }.toFloat()
        var running = 0f
        for (sec in sections) {
            val weight = sec.length.coerceAtLeast(12) / totalWeights
            val next = running + weight
            if (relY <= next) {
                val top = (bounds.top + running * bounds.height()).toInt().coerceIn(bounds.top, bounds.bottom)
                val bottom = (bounds.top + next * bounds.height()).toInt().coerceIn(top + 1, bounds.bottom.coerceAtLeast(top + 1))
                return sec to Rect(bounds.left, top, bounds.right, bottom)
            }
            running = next
        }
        return sections.last() to Rect(bounds)
    }

    private fun startsWithQuestionMarker(text: String): Boolean {
        return QUESTION_START_MARKER_REGEX.containsMatchIn(text)
    }

    private fun hasIndependentMathExpression(text: String): Boolean {
        return isStandaloneSymbolicEquation(text) ||
            EquationNormalizer.extractCleanMathFromLine(text) != null
    }

    private fun isStandaloneSymbolicEquation(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return false
        val hasEqualsOrOp = trimmed.any { it in "=+×÷^√∫" } ||
            Regex("""(?i)\b(det|inv|trace|transpose|sin|cos|tan|log|ln|lim|sum|nCr|nPr)\s*\(""").containsMatchIn(trimmed)
        if (!hasEqualsOrOp) return false
        val hasDevanagariProse = trimmed.count { it in '\u0900'..'\u097F' } >= 4
        if (hasDevanagariProse) return false
        val wordCount = Regex("""[a-zA-Z]{3,}""").findAll(trimmed).count { match ->
            match.value.lowercase() !in setOf("sin", "cos", "tan", "log", "det", "inv", "lim", "sum", "sqrt", "ncr", "npr", "trace", "transpose", "mod", "abs")
        }
        return wordCount == 0 && STANDALONE_EQUATION_REGEX.matches(trimmed) && EquationNormalizer.isLikelyMathExpression(trimmed)
    }

    private fun countSentences(text: String): Int {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return 0
        val matches = SENTENCE_TERMINATOR_REGEX.findAll(trimmed).toList()
        if (matches.isEmpty()) return 1
        // Count non-empty trailing segment after last terminator as an extra sentence if substantive
        val lastEnd = matches.last().range.last + 1
        val hasTrailingSentence = lastEnd < trimmed.length &&
            trimmed.substring(lastEnd).trim().length >= 3
        return matches.size + if (hasTrailingSentence) 1 else 0
    }

    private fun distanceToRect(x: Int, y: Int, rect: Rect): Double {
        val dx = when {
            x < rect.left -> (rect.left - x).toDouble()
            x > rect.right -> (x - rect.right).toDouble()
            else -> 0.0
        }
        val dy = when {
            y < rect.top -> (rect.top - y).toDouble()
            y > rect.bottom -> (y - rect.bottom).toDouble()
            else -> 0.0
        }
        return hypot(dx, dy)
    }

    private fun unionRects(rects: List<Rect>): Rect {
        if (rects.isEmpty()) return Rect()
        val out = Rect(rects.first())
        for (i in 1 until rects.size) {
            out.union(rects[i])
        }
        return out
    }

    private fun normalizeWhitespace(input: String): String {
        return input.replace(Regex("""[ \t\r\n]+"""), " ").trim()
    }
}
