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

        // If the single anchor block contains blank-line-separated paragraphs, isolate the targeted paragraph
        if (anchor.text.contains(Regex("""\n\s*\n"""))) {
            val focusedSection = selectSubParagraphByVerticalRatio(anchor.text, anchor.bounds, y)
            if (focusedSection.isNotBlank()) {
                return buildClassificationResult(
                    text = focusedSection,
                    bounds = Rect(anchor.bounds),
                    clusteredLineCount = focusedSection.lines().count { it.isNotBlank() }.coerceAtLeast(1)
                )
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

        // 1. Standalone symbolic math line (e.g., "2x + 5 = 15" in a list of equations):
        // Keep exact targeted equation rather than merging adjacent list equations.
        if (isStandaloneSymbolicEquation(anchorLine.text)) {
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

        // 2. Expand vertically to adjacent paragraph lines obeying line-spacing & column boundaries
        val paragraphLines = expandParagraphLines(lines, anchorLineIndex)
        val mergedParagraphText = joinLinesSmartly(paragraphLines)
        val mergedBounds = unionRects(paragraphLines.map { it.bounds })

        // 3. Check if merged multi-line block is a solvable Math Word Problem
        val normalizedMerged = EquationNormalizer.normalize(mergedParagraphText).ifBlank { mergedParagraphText }
        val isMultiLineWordProblem = paragraphLines.size >= 2 && (
            WordProblemSolver.looksLikeWordProblem(normalizedMerged) ||
                WordProblemSolver.canSolve(normalizedMerged)
            )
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

        // 4. If anchor line itself is a clean math expression (and paragraph expansion wasn't a word problem),
        // prefer the targeted math line cleanly.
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

        // Drop coarse ViewGroup container wrappers that enclose tighter child text blocks
        return cleaned.filter { candidate ->
            val isContainer = candidate.className.contains("ViewGroup", ignoreCase = true) ||
                candidate.className.contains("Layout", ignoreCase = true)
            if (!isContainer) {
                true
            } else {
                val enclosesTighterChild = cleaned.any { other ->
                    other !== candidate &&
                        candidate.bounds.contains(other.bounds) &&
                        other.bounds.width().toLong() * other.bounds.height().toLong() <
                        candidate.bounds.width().toLong() * candidate.bounds.height().toLong()
                }
                !enclosesTighterChild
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

        // Never merge separate standalone symbolic equations (like a numbered math exercise list)
        if (isStandaloneSymbolicEquation(upper.text) || isStandaloneSymbolicEquation(lower.text)) {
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

    private fun selectSubParagraphByVerticalRatio(rawText: String, bounds: Rect, y: Int): String {
        val sections = rawText.split(Regex("""\n\s*\n+"""))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (sections.size <= 1) return rawText.trim()

        val relY = ((y - bounds.top).toFloat() / bounds.height().coerceAtLeast(1).toFloat())
            .coerceIn(0f, 0.999f)
        val totalWeights = sections.sumOf { it.length.coerceAtLeast(12) }.toFloat()
        var running = 0f
        for (sec in sections) {
            val next = running + (sec.length.coerceAtLeast(12) / totalWeights)
            if (relY <= next) return sec
            running = next
        }
        return sections.last()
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
