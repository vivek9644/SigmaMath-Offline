package com.sigmamath.solver.core.util

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.math.abs

data class OcrLiveNormalizedBox(
    val id: String,
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

/**
 * Dual-Script On-Device OCR & 2D Geometric Math Post-Processor.
 *
 * Combines ML Kit Latin + Devanagari recognizers and reconstructs 2D spatial layout:
 * - Raised superscript exponents (`x2` -> `x^2`, `(x+1)3` -> `(x+1)^3`)
 * - Vertical stacked fractions divided by a horizontal rule (`(numerator)/(denominator)`)
 * - Hindi Devanagari word problems seamlessly alongside English equations
 */
class MathOcrProcessor {

    @Volatile
    private var isClosed = false
    private var latinClient: TextRecognizer? = null
    private var devanagariClient: TextRecognizer? = null

    fun getLatinClient(): TextRecognizer? = synchronized(this) {
        if (isClosed) return null
        if (latinClient == null) {
            latinClient = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        }
        latinClient
    }

    fun getDevanagariClient(): TextRecognizer? = synchronized(this) {
        if (isClosed) return null
        if (devanagariClient == null) {
            devanagariClient = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
        }
        devanagariClient
    }

    fun close() {
        synchronized(this) {
            isClosed = true
            try { latinClient?.close() } catch (_: Exception) {}
            try { devanagariClient?.close() } catch (_: Exception) {}
            latinClient = null
            devanagariClient = null
        }
    }

    /**
     * Runs dual-script OCR synchronously (call from background/IO executor) with automatic
     * 2D geometric math reconstruction and low-light / notebook contrast retry.
     */
    fun recognizeBitmap(
        bitmap: Bitmap,
        forceHighContrastFallback: Boolean = true,
        preferDevanagariIfPresent: Boolean = true
    ): String {
        val primaryText = runDualRecognizerOnBitmap(bitmap, preferDevanagariIfPresent)
        if (!forceHighContrastFallback || (primaryText.isNotBlank() && !ImageOptimizationUtil.isLikelyGarbledOcr(primaryText))) {
            return primaryText
        }

        var enhanced: Bitmap? = null
        return try {
            enhanced = ImageOptimizationUtil.enhanceLowLightAndNotebook(bitmap)
            val retryText = runDualRecognizerOnBitmap(enhanced, preferDevanagariIfPresent)
            val best = when {
                retryText.isNotBlank() && !ImageOptimizationUtil.isLikelyGarbledOcr(retryText) -> retryText
                primaryText.isNotBlank() && !ImageOptimizationUtil.isLikelyGarbledOcr(primaryText) -> primaryText
                else -> ""
            }
            best
        } finally {
            try {
                if (enhanced != null && enhanced !== bitmap && !enhanced.isRecycled) {
                    enhanced.recycle()
                }
            } catch (_: Exception) {}
        }
    }

    private fun runDualRecognizerOnBitmap(
        bitmap: Bitmap,
        preferDevanagariIfPresent: Boolean
    ): String {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        val latinTextObj = getLatinClient()?.let { client ->
            try {
                Tasks.await(client.process(inputImage))
            } catch (_: Exception) {
                null
            }
        }
        val latinReconstructed = latinTextObj?.let { reconstructMathText(it) }?.trim().orEmpty()

        val devTextObj = if (preferDevanagariIfPresent) {
            getDevanagariClient()?.let { client ->
                try {
                    Tasks.await(client.process(inputImage))
                } catch (_: Exception) {
                    null
                }
            }
        } else null
        val devReconstructed = devTextObj?.let { reconstructMathText(it) }?.trim().orEmpty()

        return selectBestDualOcrResult(latinReconstructed, devReconstructed)
    }

    data class BoxedSnippet(
        val text: String,
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int
    ) {
        val width: Int get() = (right - left).coerceAtLeast(0)
        val height: Int get() = (bottom - top).coerceAtLeast(0)
        val centerX: Int get() = (left + right) / 2
        val centerY: Int get() = (top + bottom) / 2
    }

    companion object {

        fun selectBestDualOcrResult(latinText: String, devanagariText: String): String {
            if (devanagariText.isBlank()) return latinText
            if (latinText.isBlank()) return devanagariText

            val devCharCount = devanagariText.count { it in '\u0900'..'\u097F' }
            val latinHasPureSymbolicMath = latinText.any { it in "+-*=/^√∫" } &&
                    latinText.count { it.isLetter() } <= 8 &&
                    devCharCount == 0

            return when {
                devCharCount >= 3 -> devanagariText
                latinHasPureSymbolicMath -> latinText
                devanagariText.length > latinText.length + 4 && devCharCount > 0 -> devanagariText
                else -> latinText
            }
        }

        /**
         * Reconstructs 2D spatial mathematics from ML Kit [Text] structure:
         * 1. Element-level superscript detection within each line (`x2` -> `x^2`)
         * 2. Vertical fraction bar detection across horizontally aligned lines (`(num)/(den)`)
         */
        fun reconstructMathText(visionText: Text): String {
            if (visionText.textBlocks.isEmpty()) return visionText.text.trim()

            data class LineNode(
                val text: String,
                val box: Rect
            )

            val allLines = mutableListOf<LineNode>()
            for (block in visionText.textBlocks) {
                for (line in block.lines) {
                    val reconstructedLine = reconstructLineSuperscripts(line)
                    val box = line.boundingBox
                    if (reconstructedLine.isNotBlank() && box != null) {
                        allLines.add(LineNode(reconstructedLine, box))
                    } else if (reconstructedLine.isNotBlank()) {
                        allLines.add(LineNode(reconstructedLine, Rect()))
                    }
                }
            }

            if (allLines.isEmpty()) return visionText.text.trim()
            if (allLines.size == 1) return allLines.first().text

            // Sort top-to-bottom, left-to-right
            val sorted = allLines.sortedWith(compareBy<LineNode> { it.box.top }.thenBy { it.box.left })
            val consumed = BooleanArray(sorted.size)
            val outputLines = mutableListOf<String>()

            val fractionRuleRegex = Regex("""^[\-_—–=]{1,10}$""")

            for (i in sorted.indices) {
                if (consumed[i]) continue
                val current = sorted[i]

                // Pattern A: Explicit numerator -> horizontal fraction bar -> denominator stack
                if (i + 2 < sorted.size && !consumed[i + 1] && !consumed[i + 2]) {
                    val mid = sorted[i + 1]
                    val bot = sorted[i + 2]
                    val isMidRule = fractionRuleRegex.matches(mid.text.trim()) && mid.box.height() <= current.box.height() * 0.75f
                    if (isMidRule && areVerticallyAlignedFraction(current.box, bot.box)) {
                        consumed[i] = true
                        consumed[i + 1] = true
                        consumed[i + 2] = true
                        outputLines.add("(${current.text.trim()})/(${bot.text.trim()})")
                        continue
                    }
                }

                // Pattern B: Short numerator stacked directly above short denominator (fraction line was too thin for OCR)
                if (i + 1 < sorted.size && !consumed[i + 1]) {
                    val next = sorted[i + 1]
                    val verticalGap = next.box.top - current.box.bottom
                    val bothShortMath = current.text.length <= 14 && next.text.length <= 14 &&
                            !current.text.contains("=") && !next.text.contains("=") &&
                            current.text.any { it.isDigit() || it in "xyzabcn" } &&
                            next.text.any { it.isDigit() || it in "xyzabcn" } &&
                            !current.text.any { it in '\u0900'..'\u097F' } &&
                            !next.text.any { it in '\u0900'..'\u097F' }

                    if (bothShortMath &&
                        verticalGap in (-current.box.height() / 4)..(current.box.height().coerceAtLeast(12) * 2) &&
                        areVerticallyAlignedFraction(current.box, next.box)
                    ) {
                        consumed[i] = true
                        consumed[i + 1] = true
                        outputLines.add("(${current.text.trim()})/(${next.text.trim()})")
                        continue
                    }
                }

                consumed[i] = true
                outputLines.add(current.text.trim())
            }

            return outputLines.joinToString("\n").trim()
        }

        private fun areVerticallyAlignedFraction(topBox: Rect, bottomBox: Rect): Boolean {
            if (topBox.isEmpty || bottomBox.isEmpty) return false
            return areVerticallyAlignedCoords(topBox.left, topBox.right, bottomBox.left, bottomBox.right)
        }

        private fun areVerticallyAlignedCoords(
            topLeft: Int,
            topRight: Int,
            botLeft: Int,
            botRight: Int
        ): Boolean {
            val topW = topRight - topLeft
            val botW = botRight - botLeft
            if (topW <= 0 || botW <= 0) return false
            val overlapLeft = maxOf(topLeft, botLeft)
            val overlapRight = minOf(topRight, botRight)
            if (overlapRight > overlapLeft) return true
            val topCenterX = (topLeft + topRight) / 2
            val botCenterX = (botLeft + botRight) / 2
            val maxW = maxOf(topW, botW).coerceAtLeast(20)
            return abs(topCenterX - botCenterX) <= maxW * 0.65f
        }

        private fun reconstructLineSuperscripts(line: Text.Line): String {
            val elements = line.elements
            if (elements.size < 2) return line.text.trim()

            val sb = StringBuilder()
            var prevBox: Rect? = null
            var prevText = ""

            for (elem in elements) {
                val t = elem.text.trim()
                val box = elem.boundingBox
                if (t.isBlank()) continue

                if (prevBox != null && box != null && prevBox.height() > 10 && box.height() > 4) {
                    val canBeBase = prevText.lastOrNull()?.let { it.isLetterOrDigit() || it == ')' || it == ']' } == true
                    val isExponentToken = Regex("""^[0-9xyzntmXYZ\-\+]{1,3}$""").matches(t)
                    val horizontalGap = box.left - prevBox.right
                    val isSmallerHeight = box.height() < prevBox.height() * 0.80f
                    val isElevatedCenter = box.centerY() < prevBox.top + prevBox.height() * 0.42f

                    if (canBeBase && isExponentToken && isSmallerHeight && isElevatedCenter &&
                        horizontalGap in (-prevBox.width() / 2)..(prevBox.height() * 1.4f).toInt()
                    ) {
                        val wrapped = if (t.length > 1) "($t)" else t
                        sb.append("^").append(wrapped)
                        prevBox = box
                        prevText = t
                        continue
                    }
                }

                if (sb.isNotEmpty()) sb.append(" ")
                sb.append(t)
                prevBox = box
                prevText = t
            }
            return sb.toString().trim().ifBlank { line.text.trim() }
        }

        fun reconstructSnippets(snippets: List<BoxedSnippet>): String {
            if (snippets.isEmpty()) return ""
            val fractionRuleRegex = Regex("""^[\-_—–=]{1,10}$""")

            // Cluster snippets into horizontal visual rows ordered top-to-bottom.
            // Raised superscripts overlap vertically with their base character while sitting to its right
            // without horizontal overlap, so row clustering prevents superscript `top < base.top` from reversing order.
            data class VisualRow(
                val items: MutableList<BoxedSnippet>,
                var minTop: Int,
                var maxBottom: Int
            )

            val byTop = snippets.sortedWith(compareBy<BoxedSnippet> { it.top }.thenBy { it.left })
            val rows = mutableListOf<VisualRow>()

            for (s in byTop) {
                val targetRow = rows.firstOrNull { row ->
                    val vertOverlap = minOf(row.maxBottom, s.bottom) - maxOf(row.minTop, s.top)
                    val sameBand = vertOverlap > 0
                    val noHorizontalCollision = row.items.none { existing ->
                        val horizOverlap = minOf(existing.right, s.right) - maxOf(existing.left, s.left)
                        val minW = minOf(existing.width, s.width).coerceAtLeast(1)
                        horizOverlap > minW * 0.25f
                    }
                    sameBand && noHorizontalCollision
                }

                if (targetRow != null) {
                    targetRow.items.add(s)
                    targetRow.minTop = minOf(targetRow.minTop, s.top)
                    targetRow.maxBottom = maxOf(targetRow.maxBottom, s.bottom)
                } else {
                    rows.add(VisualRow(mutableListOf(s), s.top, s.bottom))
                }
            }

            // Within each row, sort left-to-right and resolve inline superscripts (`x`, `2` -> `x^2`)
            val rowNodes = rows.sortedBy { it.minTop }.map { row ->
                val rowItems = row.items.sortedBy { it.left }
                val sb = StringBuilder()
                var i = 0
                while (i < rowItems.size) {
                    val cur = rowItems[i]
                    if (i + 1 < rowItems.size) {
                        val next = rowItems[i + 1]
                        val isHorizClose = next.left >= cur.right - 6 && next.left - cur.right <= cur.height.coerceAtLeast(10)
                        val isSmallAndHigh = next.height < cur.height * 0.80f &&
                                next.centerY < cur.top + cur.height * 0.42f &&
                                Regex("""^[0-9xyzntm+\-]{1,3}$""").matches(next.text.trim())
                        if (isHorizClose && isSmallAndHigh) {
                            if (sb.isNotEmpty()) sb.append(" ")
                            val exp = next.text.trim()
                            val wrapped = if (exp.length > 1) "($exp)" else exp
                            sb.append("${cur.text.trim()}^$wrapped")
                            i += 2
                            continue
                        }
                    }
                    if (sb.isNotEmpty()) sb.append(" ")
                    sb.append(cur.text.trim())
                    i++
                }
                BoxedSnippet(
                    text = sb.toString().trim(),
                    left = rowItems.minOf { it.left },
                    top = row.minTop,
                    right = rowItems.maxOf { it.right },
                    bottom = row.maxBottom
                )
            }

            // Reconstruct vertical fractions across stacked rows
            val consumed = BooleanArray(rowNodes.size)
            val lines = mutableListOf<String>()
            for (i in rowNodes.indices) {
                if (consumed[i]) continue
                val cur = rowNodes[i]
                if (i + 2 < rowNodes.size && !consumed[i + 1] && !consumed[i + 2]) {
                    val mid = rowNodes[i + 1]
                    val bot = rowNodes[i + 2]
                    if (fractionRuleRegex.matches(mid.text.trim()) &&
                        areVerticallyAlignedCoords(cur.left, cur.right, bot.left, bot.right)
                    ) {
                        consumed[i] = true
                        consumed[i + 1] = true
                        consumed[i + 2] = true
                        lines.add("(${cur.text.trim()})/(${bot.text.trim()})")
                        continue
                    }
                }
                consumed[i] = true
                lines.add(cur.text.trim())
            }
            return lines.joinToString(" ").trim()
        }

        /**
         * Maps ML Kit VisionText bounding boxes accurately onto PreviewView dimensions
         * using PreviewView.ScaleType.FILL_CENTER geometry and upright rotation awareness.
         */
        fun mapVisionBlocksToViewNormalized(
            visionText: Text,
            inputWidth: Int,
            inputHeight: Int,
            rotationDegrees: Int,
            viewWidth: Int,
            viewHeight: Int
        ): List<OcrLiveNormalizedBox> {
            if (inputWidth <= 0 || inputHeight <= 0 || viewWidth <= 0 || viewHeight <= 0) return emptyList()

            val uprightW = if (rotationDegrees == 90 || rotationDegrees == 270) inputHeight.toFloat() else inputWidth.toFloat()
            val uprightH = if (rotationDegrees == 90 || rotationDegrees == 270) inputWidth.toFloat() else inputHeight.toFloat()

            val viewW = viewWidth.toFloat()
            val viewH = viewHeight.toFloat()

            val scale = maxOf(viewW / uprightW, viewH / uprightH)
            val offsetX = (viewW - uprightW * scale) / 2f
            val offsetY = (viewH - uprightH * scale) / 2f

            val boxes = mutableListOf<OcrLiveNormalizedBox>()
            for (block in visionText.textBlocks) {
                val rect = block.boundingBox ?: continue
                val reconstructed = block.lines.joinToString(" ") { reconstructLineSuperscripts(it) }.trim()
                val rawText = reconstructed.ifBlank { block.text.trim() }
                if (rawText.isBlank()) continue

                val left = ((rect.left * scale + offsetX) / viewW).coerceIn(0f, 1f)
                val top = ((rect.top * scale + offsetY) / viewH).coerceIn(0f, 1f)
                val right = ((rect.right * scale + offsetX) / viewW).coerceIn(0f, 1f)
                val bottom = ((rect.bottom * scale + offsetY) / viewH).coerceIn(0f, 1f)

                if (right - left > 0.02f && bottom - top > 0.015f) {
                    boxes.add(
                        OcrLiveNormalizedBox(
                            id = "${rect.left}_${rect.top}_${rawText.hashCode()}",
                            text = rawText,
                            left = left,
                            top = top,
                            right = right,
                            bottom = bottom
                        )
                    )
                }
            }
            return boxes
        }
    }
}
