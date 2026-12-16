package com.sigmamath.solver.core.util

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

data class OcrLiveNormalizedBox(
    val id: String,
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val isHindiScript: Boolean = false
)

data class ReticleCropBounds(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int
)

/**
 * Dual-Script On-Device OCR & 2D Geometric Math Post-Processor.
 *
 * Combines ML Kit Latin + Devanagari recognizers and reconstructs 2D spatial layout:
 * - Raised superscript exponents (`x2` -> `x^2`, `(x+1)3` -> `(x+1)^3`)
 * - Vertical stacked fractions divided by a horizontal rule (`(numerator)/(denominator)`)
 * - Hindi Devanagari word problems seamlessly alongside English equations
 * - Bounded per-task timeouts, cooperative cancellation, and task-completion-bound leases
 *   so native JNI recognizers are never closed while an in-flight ML Kit task is still running.
 */
class MathOcrProcessor(
    private val taskTimeoutMs: Long = DEFAULT_OCR_TASK_TIMEOUT_MS,
    internal val onClientsClosedForTest: (() -> Unit)? = null
) {

    @Volatile
    private var isClosed = false
    private var activeCalls = 0
    private var latinClient: TextRecognizer? = null
    private var devanagariClient: TextRecognizer? = null

    fun isProcessorClosed(): Boolean = isClosed

    internal fun activeLeaseCountForTest(): Int = synchronized(this) { activeCalls }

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

    /**
     * Acquires an active-use lease before invoking ML Kit recognition on a background thread.
     * Prevents [close] from tearing down native JNI recognizers mid-inference.
     */
    fun acquireLease(): Boolean = synchronized(this) {
        if (isClosed) return false
        activeCalls++
        true
    }

    fun releaseLease() = synchronized(this) {
        if (activeCalls > 0) activeCalls--
        if (isClosed && activeCalls == 0) {
            closeClientsLocked()
        }
    }

    fun close() {
        synchronized(this) {
            if (isClosed && activeCalls == 0 && latinClient == null && devanagariClient == null) {
                return
            }
            isClosed = true
            if (activeCalls == 0) {
                closeClientsLocked()
            }
        }
    }

    private fun closeClientsLocked() {
        try { latinClient?.close() } catch (_: Exception) {}
        try { devanagariClient?.close() } catch (_: Exception) {}
        latinClient = null
        devanagariClient = null
        try { onClientsClosedForTest?.invoke() } catch (_: Exception) {}
    }

    private fun isCancelledOrClosed(): Boolean = isClosed || Thread.currentThread().isInterrupted

    /**
     * Awaits a GMS/ML Kit [Task] with a bounded timeout while tying lease release to actual task
     * completion (`addOnCompleteListener`). Because `Tasks.await(task, timeout, unit)` does not
     * cancel the underlying native ML Kit inference on timeout, deferring lease release until
     * task completion prevents closing native recognizers while an in-flight call is still running.
     */
    internal fun <T> awaitTaskWithLease(
        taskProvider: () -> Task<T>,
        timeoutMs: Long = taskTimeoutMs
    ): T? {
        if (isCancelledOrClosed()) return null
        if (!acquireLease()) return null

        val released = AtomicBoolean(false)
        fun releaseOnce() {
            if (released.compareAndSet(false, true)) {
                releaseLease()
            }
        }

        val task = try {
            taskProvider()
        } catch (e: Exception) {
            Logger.w("OCR task creation failed: ${e.message}", "MathOcrProcessor")
            releaseOnce()
            return null
        }

        try {
            task.addOnCompleteListener(java.util.concurrent.Executor { runnable -> runnable.run() }) { releaseOnce() }
        } catch (e: Exception) {
            Logger.w("Failed to attach completion listener: ${e.message}", "MathOcrProcessor")
            releaseOnce()
            return null
        }

        return try {
            Tasks.await(task, timeoutMs.coerceAtLeast(1L), TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            Logger.w("OCR task timed out after ${timeoutMs}ms (deferring client cleanup until task completes)", "MathOcrProcessor")
            null
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            Logger.d("OCR task interrupted during await", "MathOcrProcessor")
            null
        } catch (e: Exception) {
            Logger.w("OCR task execution failed: ${e.message}", "MathOcrProcessor")
            null
        }
    }

    /**
     * Runs dual-script OCR synchronously (call from background/IO executor) with automatic
     * 2D geometric math reconstruction, bounded per-task timeouts, cooperative cancellation,
     * and low-light / notebook contrast retry.
     */
    fun recognizeBitmap(
        bitmap: Bitmap,
        forceHighContrastFallback: Boolean = true,
        preferDevanagariIfPresent: Boolean = true
    ): String {
        if (isCancelledOrClosed()) return ""
        val primaryText = runDualRecognizerOnBitmap(bitmap, preferDevanagariIfPresent)
        if (isCancelledOrClosed()) return ""
        if (!forceHighContrastFallback || (primaryText.isNotBlank() && !ImageOptimizationUtil.isLikelyGarbledOcr(primaryText))) {
            return primaryText
        }

        var enhanced: Bitmap? = null
        return try {
            if (isCancelledOrClosed()) return ""
            enhanced = ImageOptimizationUtil.enhanceLowLightAndNotebook(bitmap)
            val retryText = runDualRecognizerOnBitmap(enhanced, preferDevanagariIfPresent)
            if (isCancelledOrClosed()) return ""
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
        if (isCancelledOrClosed()) return ""
        val inputImage = try {
            InputImage.fromBitmap(bitmap, 0)
        } catch (_: Exception) {
            return ""
        }

        val latinTextObj = getLatinClient()?.let { client ->
            awaitTaskWithLease({ client.process(inputImage) })
        }
        val latinReconstructed = latinTextObj?.let { reconstructMathText(it, sourceBitmap = bitmap) }?.trim().orEmpty()

        if (isCancelledOrClosed()) return latinReconstructed

        val devTextObj = if (preferDevanagariIfPresent) {
            getDevanagariClient()?.let { client ->
                awaitTaskWithLease({ client.process(inputImage) })
            }
        } else null
        val devReconstructed = devTextObj?.let { reconstructMathText(it, sourceBitmap = bitmap) }?.trim().orEmpty()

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

        const val DEFAULT_OCR_TASK_TIMEOUT_MS = 6_000L

        fun selectBestDualOcrResult(latinText: String, devanagariText: String): String {
            return mergeDualScriptOcrLines(latinText, devanagariText)
        }

        /**
         * Line-aware dual-script OCR merger:
         * - Preserves genuine Hindi Devanagari lines (titles, Hindi word problems).
         * - Preserves clean Latin 2D-reconstructed symbolic equations (`(x + 1)^2 = 4`, `det([1,2,3;...])`,
         *   `d/dx(...)`, `∫ ...`) even when a Hindi heading appears in the same cropped region.
         */
        fun mergeDualScriptOcrLines(latinText: String, devanagariText: String): String {
            if (devanagariText.isBlank()) return latinText
            if (latinText.isBlank()) return devanagariText

            val devCharTotal = devanagariText.count { it in '\u0900'..'\u097F' }
            if (devCharTotal < 2) {
                return latinText
            }

            val latinLines = latinText.lines().map { it.trim() }.filter { it.isNotBlank() }
            val devLines = devanagariText.lines().map { it.trim() }.filter { it.isNotBlank() }
            if (latinLines.isEmpty()) return devanagariText
            if (devLines.isEmpty()) return latinText

            fun isPureSymbolicLatinLine(line: String): Boolean {
                if (line.any { it in '\u0900'..'\u097F' }) return false
                val hasMathOp = line.any { it in "=^√∫/" } ||
                        Regex("""(?i)\b(det|inv|trace|transpose|rref|sin|cos|tan|log\d*|ln|lim|d/dx|sum|product|nCr|nPr)\b""").containsMatchIn(line) ||
                        (line.any { it in "+-*()" } && line.any { it.isDigit() })
                return hasMathOp
            }

            // Equal line count: merge cleanly line-by-line
            if (latinLines.size == devLines.size) {
                val merged = latinLines.indices.map { i ->
                    val lat = latinLines[i]
                    val dev = devLines[i]
                    val devCount = dev.count { it in '\u0900'..'\u097F' }
                    when {
                        devCount >= 2 -> dev
                        isPureSymbolicLatinLine(lat) || devCount == 0 -> lat
                        else -> dev
                    }
                }
                return merged.joinToString("\n").trim()
            }

            // Unequal line count: preserve genuine Hindi lines, substitute clean Latin symbolic lines for non-Hindi lines
            val remainingSymbolicLatin = latinLines.filter { isPureSymbolicLatinLine(it) }.toMutableList()
            val output = mutableListOf<String>()
            for (devLine in devLines) {
                val devCount = devLine.count { it in '\u0900'..'\u097F' }
                if (devCount >= 2) {
                    output.add(devLine)
                } else {
                    val devDigits = devLine.filter { it.isDigit() }
                    val bestMatchIdx = remainingSymbolicLatin.indexOfFirst { lat ->
                        val latDigits = lat.filter { it.isDigit() }
                        devDigits.isNotEmpty() && latDigits == devDigits
                    }.takeIf { it >= 0 } ?: if (remainingSymbolicLatin.isNotEmpty()) 0 else -1

                    if (bestMatchIdx >= 0) {
                        output.add(remainingSymbolicLatin.removeAt(bestMatchIdx))
                    } else {
                        output.add(devLine)
                    }
                }
            }
            for (leftover in remainingSymbolicLatin) {
                if (output.none { it.equals(leftover, ignoreCase = true) }) {
                    output.add(leftover)
                }
            }
            return output.joinToString("\n").trim()
        }

        /**
         * Reconstructs 2D spatial mathematics from ML Kit [Text] structure:
         * 1. Element-level superscript detection within each line (`x2` -> `x^2`)
         * 2. Vertical fraction bar detection across horizontally aligned lines (`(num)/(den)`):
         *    - Pattern A: Explicit OCR-recognized horizontal bar line (`-`, `—`, `–`) between numerator & denominator.
         *    - Pattern B: Thin bar missed by OCR is ONLY merged when pixel-level evidence in [sourceBitmap]
         *      confirms an actual horizontal ink stroke in the gap between the two aligned math lines,
         *      eliminating false-positive division of stacked independent expressions or multiple-choice items.
         */
        fun reconstructMathText(visionText: Text, sourceBitmap: Bitmap? = null): String {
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
            val listMarkerRegex = Regex("""^\s*(?:\(?\d{1,2}\)?|\(?[a-dA-D]\)|[Qq]\.?\s*\d*)[\.\):\-]?\s+.*""")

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

                // Pattern B: Thin horizontal fraction bar missed by ML Kit OCR — STRICTLY verified via pixel scan
                if (sourceBitmap != null && i + 1 < sorted.size && !consumed[i + 1]) {
                    val next = sorted[i + 1]
                    val verticalGap = next.box.top - current.box.bottom
                    val curText = current.text.trim()
                    val nextText = next.text.trim()
                    val bothShortMath = curText.length <= 16 && nextText.length <= 16 &&
                            !curText.contains("=") && !nextText.contains("=") &&
                            !listMarkerRegex.matches(curText) && !listMarkerRegex.matches(nextText) &&
                            curText.any { it.isDigit() || it in "xyzabcn" } &&
                            nextText.any { it.isDigit() || it in "xyzabcn" } &&
                            !curText.any { it in '\u0900'..'\u097F' } &&
                            !nextText.any { it in '\u0900'..'\u097F' }

                    val maxAllowedGap = (maxOf(current.box.height(), next.box.height()).coerceAtLeast(12) * 1.45f).toInt()
                    if (bothShortMath &&
                        verticalGap in 2..maxAllowedGap &&
                        areVerticallyAlignedFraction(current.box, next.box) &&
                        hasHorizontalFractionBarInBitmap(sourceBitmap, current.box, next.box)
                    ) {
                        consumed[i] = true
                        consumed[i + 1] = true
                        outputLines.add("($curText)/($nextText)")
                        continue
                    }
                }

                consumed[i] = true
                outputLines.add(current.text.trim())
            }

            return outputLines.joinToString("\n").trim()
        }

        /**
         * Inspects the actual pixel strip between [topBox] and [bottomBox] in [bitmap] to confirm
         * whether a genuine horizontal fraction bar stroke exists (preventing false positives when
         * two unrelated expressions happen to be stacked vertically without a bar).
         */
        fun hasHorizontalFractionBarInBitmap(bitmap: Bitmap, topBox: Rect, bottomBox: Rect): Boolean {
            if (bitmap.isRecycled || bitmap.width < 12 || bitmap.height < 12) return false
            val stripTop = (topBox.bottom + 1).coerceIn(0, bitmap.height - 1)
            val stripBottom = (bottomBox.top - 1).coerceIn(0, bitmap.height - 1)
            val stripHeight = stripBottom - stripTop + 1
            if (stripHeight < 2 || stripHeight > 120) return false

            val left = minOf(topBox.left, bottomBox.left).coerceIn(0, bitmap.width - 1)
            val right = maxOf(topBox.right, bottomBox.right).coerceIn(0, bitmap.width - 1)
            val stripWidth = right - left + 1
            if (stripWidth < 10) return false

            return try {
                val pixels = IntArray(stripWidth * stripHeight)
                bitmap.getPixels(pixels, 0, stripWidth, left, stripTop, stripWidth, stripHeight)
                val luma = IntArray(pixels.size) { idx ->
                    val c = pixels[idx]
                    val r = (c shr 16) and 0xFF
                    val g = (c shr 8) and 0xFF
                    val b = c and 0xFF
                    (r * 299 + g * 587 + b * 114) / 1000
                }
                hasHorizontalRuleInLumaGrid(luma, stripWidth, stripHeight)
            } catch (_: Exception) {
                false
            }
        }

        /**
         * Pure JVM-testable horizontal stroke detector on a grayscale luma grid `[0..255]`.
         * Detects a continuous horizontal bar (dark ink on light paper OR light ink on dark board)
         * spanning at least 55% of the strip width while occupying a thin vertical profile.
         */
        fun hasHorizontalRuleInLumaGrid(luma: IntArray, width: Int, height: Int): Boolean {
            if (width < 10 || height < 2 || luma.size < width * height) return false

            // Estimate local background luminance using top/bottom border rows (or overall median-like mean)
            var bgSum = 0L
            var bgCount = 0
            for (x in 0 until width) {
                bgSum += luma[x]
                bgSum += luma[(height - 1) * width + x]
                bgCount += 2
            }
            val bgLuma = (bgSum / bgCount.coerceAtLeast(1)).toInt()
            val contrastThreshold = 38

            var maxRunRatio = 0f
            var barRowCount = 0
            for (y in 0 until height) {
                var currentRun = 0
                var bestRowRun = 0
                var allowedGap = 0
                val rowOffset = y * width
                for (x in 0 until width) {
                    val isInk = abs(luma[rowOffset + x] - bgLuma) >= contrastThreshold
                    if (isInk) {
                        currentRun++
                        allowedGap = 0
                        if (currentRun > bestRowRun) bestRowRun = currentRun
                    } else if (currentRun > 0 && allowedGap < 2) {
                        // Tolerate 1-2px anti-aliasing/noise gap along a thin drawn bar
                        allowedGap++
                        currentRun++
                    } else {
                        currentRun = 0
                        allowedGap = 0
                    }
                }
                val runRatio = bestRowRun.toFloat() / width.toFloat()
                if (runRatio > maxRunRatio) maxRunRatio = runRatio
                if (runRatio >= 0.55f) barRowCount++
            }

            // A true fraction bar has a long horizontal run (>= 55% width) and stays reasonably thin (not a solid filled box)
            return maxRunRatio >= 0.55f && barRowCount in 1..maxOf(3, (height * 0.65f).toInt())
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
                    val isSmallerHeight = box.height() < prevBox.height() * 0.85f
                    val isElevatedCenter = box.centerY() < prevBox.top + prevBox.height() * 0.48f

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
                    val isDevanagari = rawText.count { it in '\u0900'..'\u097F' } >= 2
                    boxes.add(
                        OcrLiveNormalizedBox(
                            id = "${rect.left}_${rect.top}_${rawText.hashCode()}",
                            text = rawText,
                            left = left,
                            top = top,
                            right = right,
                            bottom = bottom,
                            isHindiScript = isDevanagari
                        )
                    )
                }
            }
            return boxes
        }

        /**
         * Intelligently merges live Latin and Devanagari ML Kit viewfinder boxes:
         * - Whenever a Devanagari box contains genuine Hindi script (`>= 2` Devanagari chars)
         *   and overlaps a Latin box (IoU >= 0.30 or center containment), the Hindi box wins
         *   instead of garbled Latin transliteration.
         * - Pure symbolic math equations (`+ - * = ^ / √ ∫`) detected by Latin are preserved.
         * - Non-overlapping boxes from both scripts are retained seamlessly.
         */
        fun mergeLiveDualBoxes(
            latinBoxes: List<OcrLiveNormalizedBox>,
            devanagariBoxes: List<OcrLiveNormalizedBox>
        ): List<OcrLiveNormalizedBox> {
            if (devanagariBoxes.isEmpty()) return latinBoxes
            if (latinBoxes.isEmpty()) return devanagariBoxes

            val merged = mutableListOf<OcrLiveNormalizedBox>()
            val usedLatinIndices = mutableSetOf<Int>()

            // 1. Prioritize high-confidence Devanagari boxes (Hindi word problems / mixed Hindi-math)
            for (dev in devanagariBoxes) {
                val devChars = dev.text.count { it in '\u0900'..'\u097F' }
                val overlappingIndices = latinBoxes.indices.filter { idx ->
                    boxesOverlapSignificantly(dev, latinBoxes[idx])
                }

                if (devChars >= 2) {
                    merged.add(dev.copy(isHindiScript = true))
                    usedLatinIndices.addAll(overlappingIndices)
                } else if (overlappingIndices.isEmpty()) {
                    // Devanagari recognizer found a box Latin missed completely
                    merged.add(dev)
                }
            }

            // 2. Keep all non-overridden Latin boxes (symbolic math, English equations, digits)
            for ((idx, lat) in latinBoxes.withIndex()) {
                if (idx !in usedLatinIndices) {
                    merged.add(lat)
                }
            }

            return merged.sortedWith(compareBy<OcrLiveNormalizedBox> { it.top }.thenBy { it.left })
        }

        private fun boxesOverlapSignificantly(a: OcrLiveNormalizedBox, b: OcrLiveNormalizedBox): Boolean {
            val interLeft = maxOf(a.left, b.left)
            val interTop = maxOf(a.top, b.top)
            val interRight = minOf(a.right, b.right)
            val interBottom = minOf(a.bottom, b.bottom)
            if (interRight <= interLeft || interBottom <= interTop) return false

            val interArea = (interRight - interLeft) * (interBottom - interTop)
            val areaA = ((a.right - a.left) * (a.bottom - a.top)).coerceAtLeast(1e-6f)
            val areaB = ((b.right - b.left) * (b.bottom - b.top)).coerceAtLeast(1e-6f)
            val unionArea = areaA + areaB - interArea
            val iou = interArea / unionArea.coerceAtLeast(1e-6f)
            val containment = interArea / minOf(areaA, areaB).coerceAtLeast(1e-6f)
            return iou >= 0.25f || containment >= 0.55f
        }

        /**
         * Exact inverse projection of [androidx.camera.view.PreviewView.ScaleType.FILL_CENTER]:
         * Maps a normalized viewfinder reticle rectangle `[0..1]` from PreviewView space
         * accurately onto pixel crop coordinates of the upright captured camera [bitmapWidth]×[bitmapHeight],
         * ensuring zero aspect-ratio alignment drift on 20:9 phones, 16:9 devices, or 4:3 tablets.
         */
        fun mapViewNormalizedRectToBitmapCrop(
            bitmapWidth: Int,
            bitmapHeight: Int,
            viewWidth: Int,
            viewHeight: Int,
            viewRectLeft: Float,
            viewRectTop: Float,
            viewRectRight: Float,
            viewRectBottom: Float,
            safetyMarginFraction: Float = 0.02f
        ): ReticleCropBounds {
            if (bitmapWidth <= 0 || bitmapHeight <= 0) {
                return ReticleCropBounds(0, 0, 1, 1)
            }
            val safeLeft = viewRectLeft.coerceIn(0f, 1f)
            val safeTop = viewRectTop.coerceIn(0f, 1f)
            val safeRight = viewRectRight.coerceIn(safeLeft, 1f)
            val safeBottom = viewRectBottom.coerceIn(safeTop, 1f)

            if (viewWidth <= 0 || viewHeight <= 0) {
                val l = (bitmapWidth * safeLeft).toInt().coerceIn(0, bitmapWidth - 1)
                val t = (bitmapHeight * safeTop).toInt().coerceIn(0, bitmapHeight - 1)
                val r = (bitmapWidth * safeRight).toInt().coerceIn(l + 1, bitmapWidth)
                val b = (bitmapHeight * safeBottom).toInt().coerceIn(t + 1, bitmapHeight)
                return ReticleCropBounds(l, t, r - l, b - t)
            }

            val bmpW = bitmapWidth.toFloat()
            val bmpH = bitmapHeight.toFloat()
            val vW = viewWidth.toFloat()
            val vH = viewHeight.toFloat()

            // Forward FILL_CENTER transform: vx = bx * scale + offsetX, vy = by * scale + offsetY
            val scale = maxOf(vW / bmpW, vH / bmpH)
            val offsetX = (vW - bmpW * scale) / 2f
            val offsetY = (vH - bmpH * scale) / 2f

            // Exact inverse: bx = (vx - offsetX) / scale
            val rawLeft = ((safeLeft * vW) - offsetX) / scale
            val rawTop = ((safeTop * vH) - offsetY) / scale
            val rawRight = ((safeRight * vW) - offsetX) / scale
            val rawBottom = ((safeBottom * vH) - offsetY) / scale

            val padX = (rawRight - rawLeft) * safetyMarginFraction
            val padY = (rawBottom - rawTop) * safetyMarginFraction

            val cropLeft = (rawLeft - padX).toInt().coerceIn(0, (bitmapWidth - 1).coerceAtLeast(0))
            val cropTop = (rawTop - padY).toInt().coerceIn(0, (bitmapHeight - 1).coerceAtLeast(0))
            val cropRight = (rawRight + padX).toInt().coerceIn((cropLeft + 1).coerceAtMost(bitmapWidth), bitmapWidth)
            val cropBottom = (rawBottom + padY).toInt().coerceIn((cropTop + 1).coerceAtMost(bitmapHeight), bitmapHeight)

            return ReticleCropBounds(
                left = cropLeft,
                top = cropTop,
                width = (cropRight - cropLeft).coerceAtLeast(1),
                height = (cropBottom - cropTop).coerceAtLeast(1)
            )
        }
    }
}
