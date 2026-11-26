package com.sigmamath.solver.lens

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntSize
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.Ink
import com.google.mlkit.vision.digitalink.RecognitionContext
import com.google.mlkit.vision.digitalink.WritingArea
import com.sigmamath.solver.core.util.Logger
import com.sigmamath.solver.core.util.MathOcrProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class InkStrokeData(
    val points: List<Offset>,
    val timestamps: List<Long>,
    val color: Color,
    val strokeWidth: Float
)

data class StrokeBounds(
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float
) {
    val width: Float get() = (maxX - minX).coerceAtLeast(1f)
    val height: Float get() = (maxY - minY).coerceAtLeast(1f)
    val centerX: Float get() = (minX + maxX) / 2f
    val centerY: Float get() = (minY + maxY) / 2f
}

enum class InkScriptMode {
    MATH_EN,
    HINDI_DEVA
}

enum class InkModelStatus {
    CHECKING,
    READY,
    DOWNLOADING,
    OFFLINE_FALLBACK
}

data class InkRecognitionResult(
    val text: String,
    val usedOfflineFallback: Boolean,
    val fractionCount: Int
)

/**
 * Spatial 2D layout tokens produced by [MathDigitalInkHelper.decomposeMultiFractionLayout].
 */
sealed class InkLayoutElement {
    abstract val minX: Float
    abstract val maxX: Float

    data class Fraction(
        val bar: InkStrokeData,
        val numerator: List<InkStrokeData>,
        val denominator: List<InkStrokeData>,
        override val minX: Float,
        override val maxX: Float
    ) : InkLayoutElement()

    data class InlineCluster(
        val strokes: List<InkStrokeData>,
        override val minX: Float,
        override val maxX: Float
    ) : InkLayoutElement()
}

/**
 * Genuine Handwriting Recognition Engine:
 * - Primary: Google ML Kit Digital Ink Recognition (stroke velocity + direction vector recognition)
 * - Multi-Fraction 2D Spatial Layout Engine: supports 1, 2, or N stacked fractions side-by-side
 *   (e.g., `1/2 + 3/4 = 5/4`, `(x+1)/2 + (x-1)/3 = 5`) while distinguishing `=` and `-` from fraction bars!
 * - Smart Offline Engine (zero internet required on first install): combines multi-fraction spatial
 *   decomposition + geometric math symbol stroke classification (`+`, `-`, `=`, `√`, `∫`) + 2× supersampled
 *   Bezier-smoothed bitmap rendering into dual-script `MathOcrProcessor`.
 */
object MathDigitalInkHelper {

    private const val TAG = "MathDigitalInk"

    fun computeStrokeBounds(stroke: InkStrokeData): StrokeBounds? {
        if (stroke.points.isEmpty()) return null
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (p in stroke.points) {
            if (p.x < minX) minX = p.x
            if (p.y < minY) minY = p.y
            if (p.x > maxX) maxX = p.x
            if (p.y > maxY) maxY = p.y
        }
        return StrokeBounds(minX, minY, maxX, maxY)
    }

    fun isModelDownloaded(scriptMode: InkScriptMode): Boolean {
        val tag = if (scriptMode == InkScriptMode.HINDI_DEVA) "hi-Deva" else "en-US"
        return try {
            val id = DigitalInkRecognitionModelIdentifier.fromLanguageTag(tag) ?: return false
            val model = DigitalInkRecognitionModel.builder(id).build()
            Tasks.await(RemoteModelManager.getInstance().isModelDownloaded(model))
        } catch (_: Exception) {
            false
        }
    }

    suspend fun ensureModelDownloadedAsync(scriptMode: InkScriptMode): Boolean = withContext(Dispatchers.IO) {
        val tag = if (scriptMode == InkScriptMode.HINDI_DEVA) "hi-Deva" else "en-US"
        try {
            val id = DigitalInkRecognitionModelIdentifier.fromLanguageTag(tag) ?: return@withContext false
            val model = DigitalInkRecognitionModel.builder(id).build()
            val manager = RemoteModelManager.getInstance()
            val already = Tasks.await(manager.isModelDownloaded(model))
            if (already) return@withContext true
            Tasks.await(manager.download(model, DownloadConditions.Builder().build()))
            true
        } catch (e: Exception) {
            Logger.w("Digital ink model download deferred/failed ($tag): ${e.message}", TAG)
            false
        }
    }

    /**
     * Backward-compatible convenience entry point returning recognized equation string.
     */
    suspend fun recognizeHandwriting(
        strokes: List<InkStrokeData>,
        canvasSize: IntSize,
        scriptMode: InkScriptMode
    ): String? = recognizeHandwritingDetailed(strokes, canvasSize, scriptMode)?.text

    /**
     * Full handwriting recognition with metadata on whether offline smart fallback was used
     * and how many 2D stacked fractions were decomposed.
     */
    suspend fun recognizeHandwritingDetailed(
        strokes: List<InkStrokeData>,
        canvasSize: IntSize,
        scriptMode: InkScriptMode
    ): InkRecognitionResult? = withContext(Dispatchers.Default) {
        if (strokes.isEmpty() || canvasSize.width <= 0 || canvasSize.height <= 0) return@withContext null

        val layoutElements = if (scriptMode == InkScriptMode.MATH_EN) {
            decomposeMultiFractionLayout(strokes, canvasSize.width.toFloat(), canvasSize.height.toFloat())
        } else {
            emptyList()
        }
        val fractionCount = layoutElements.count { it is InkLayoutElement.Fraction }

        val languageTag = if (scriptMode == InkScriptMode.HINDI_DEVA) "hi-Deva" else "en-US"
        val identifier = try {
            DigitalInkRecognitionModelIdentifier.fromLanguageTag(languageTag)
                ?: DigitalInkRecognitionModelIdentifier.fromLanguageTag("en-US")
        } catch (_: Exception) {
            null
        }

        if (identifier != null) {
            val model = DigitalInkRecognitionModel.builder(identifier).build()
            val manager = RemoteModelManager.getInstance()
            var isDownloaded = try {
                Tasks.await(manager.isModelDownloaded(model))
            } catch (_: Exception) {
                false
            }

            if (!isDownloaded) {
                isDownloaded = ensureModelDownloadedAsync(scriptMode)
            }

            if (isDownloaded) {
                val recognizer = DigitalInkRecognition.getClient(
                    DigitalInkRecognizerOptions.builder(model).build()
                )
                try {
                    if (fractionCount > 0) {
                        val assembled = recognizeMultiFractionElements(layoutElements) { cluster ->
                            recognizeInkCluster(cluster, canvasSize, recognizer, isMathMode = scriptMode == InkScriptMode.MATH_EN)
                                ?: classifyOfflineMathCluster(cluster)
                        }
                        if (!assembled.isNullOrBlank()) {
                            return@withContext InkRecognitionResult(
                                text = postProcessMathInkText(assembled, isMathMode = scriptMode == InkScriptMode.MATH_EN),
                                usedOfflineFallback = false,
                                fractionCount = fractionCount
                            )
                        }
                    }

                    val inkResult = recognizeInkCluster(strokes, canvasSize, recognizer, isMathMode = scriptMode == InkScriptMode.MATH_EN)
                    if (!inkResult.isNullOrBlank()) {
                        return@withContext InkRecognitionResult(
                            text = postProcessMathInkText(inkResult, isMathMode = scriptMode == InkScriptMode.MATH_EN),
                            usedOfflineFallback = false,
                            fractionCount = 0
                        )
                    }
                } catch (e: Exception) {
                    Logger.w("Digital Ink recognition failed, switching to Offline Smart Engine: ${e.message}", TAG)
                } finally {
                    try { recognizer.close() } catch (_: Exception) {}
                }
            }
        }

        // Smart Offline Fallback: Multi-Fraction Layout + Geometric Math Symbol Classifier + 2x Supersampled Bitmap OCR
        val offlineText = recognizeViaSmartOfflineEngine(
            strokes = strokes,
            layoutElements = layoutElements,
            canvasSize = canvasSize,
            preferDevanagari = (scriptMode == InkScriptMode.HINDI_DEVA)
        )
        if (!offlineText.isNullOrBlank()) {
            return@withContext InkRecognitionResult(
                text = postProcessMathInkText(offlineText, isMathMode = scriptMode == InkScriptMode.MATH_EN),
                usedOfflineFallback = true,
                fractionCount = fractionCount
            )
        }

        null
    }

    /**
     * Pure JVM-testable Multi-Fraction 2D Layout Engine:
     * Identifies ALL genuine horizontal fraction bars on the canvas (supporting 1, 2, or N fractions
     * like `1/2 + 3/4` or `(x+1)/2 + (x-1)/3 = 5`), rejects equals-sign (`=`) parallel pairs and minus
     * dashes, assigns numerator/denominator strokes to their matching bar, and clusters all remaining
     * inline operators/terms left-to-right!
     */
    fun decomposeMultiFractionLayout(
        strokes: List<InkStrokeData>,
        canvasWidth: Float,
        canvasHeight: Float
    ): List<InkLayoutElement> {
        if (strokes.size < 3 || canvasWidth <= 0f || canvasHeight <= 0f) return emptyList()

        data class IndexedStroke(val index: Int, val stroke: InkStrokeData, val bounds: StrokeBounds)

        val boxed = strokes.mapIndexedNotNull { idx, s ->
            computeStrokeBounds(s)?.let { IndexedStroke(idx, s, it) }
        }
        if (boxed.size < 3) return emptyList()

        val minBarWidth = (canvasWidth * 0.06f).coerceAtLeast(32f)
        val maxBarHeight = (canvasHeight * 0.08f).coerceIn(20f, 36f)

        // Step 1: Find all flat horizontal stroke candidates
        val horizontalCandidates = boxed.filter { item ->
            val b = item.bounds
            b.width >= minBarWidth && b.height <= maxBarHeight && (b.width / b.height) >= 3.2f
        }.sortedByDescending { it.bounds.width }

        if (horizontalCandidates.isEmpty()) return emptyList()

        // Step 2: Detect `=` pairs (two similar-width horizontal strokes stacked closely with nothing between)
        val equalsPairIndices = mutableSetOf<Int>()
        for (i in horizontalCandidates.indices) {
            for (j in i + 1 until horizontalCandidates.size) {
                val a = horizontalCandidates[i]
                val b = horizontalCandidates[j]
                val xOverlap = min(a.bounds.maxX, b.bounds.maxX) - max(a.bounds.minX, b.bounds.minX)
                val minW = min(a.bounds.width, b.bounds.width)
                val maxW = max(a.bounds.width, b.bounds.width)
                val vDist = abs(a.bounds.centerY - b.bounds.centerY)
                val similarWidth = minW / maxW >= 0.60f
                val closeVertically = vDist in 4f..max(42f, maxW * 0.65f)

                if (xOverlap > minW * 0.55f && similarWidth && closeVertically) {
                    // Check if there are any strokes directly above the top bar AND below the bottom bar
                    val topY = min(a.bounds.minY, b.bounds.minY)
                    val botY = max(a.bounds.maxY, b.bounds.maxY)
                    val spanMinX = min(a.bounds.minX, b.bounds.minX) - 16f
                    val spanMaxX = max(a.bounds.maxX, b.bounds.maxX) + 16f
                    val hasAbove = boxed.any { s ->
                        s.index != a.index && s.index != b.index &&
                            s.bounds.centerX in spanMinX..spanMaxX &&
                            s.bounds.maxY <= topY + 6f
                    }
                    val hasBelow = boxed.any { s ->
                        s.index != a.index && s.index != b.index &&
                            s.bounds.centerX in spanMinX..spanMaxX &&
                            s.bounds.minY >= botY - 6f
                    }
                    if (!hasAbove && !hasBelow) {
                        equalsPairIndices.add(a.index)
                        equalsPairIndices.add(b.index)
                    }
                }
            }
        }

        // Step 3: Validate true fraction bars (must have strokes both above AND below within horizontal span)
        data class CandidateFractionBar(
            val barItem: IndexedStroke,
            val numItems: MutableList<IndexedStroke> = mutableListOf(),
            val denItems: MutableList<IndexedStroke> = mutableListOf()
        )

        val validBars = mutableListOf<CandidateFractionBar>()
        val usedAsBar = mutableSetOf<Int>()

        for (cand in horizontalCandidates) {
            if (cand.index in equalsPairIndices || cand.index in usedAsBar) continue
            val b = cand.bounds
            // Avoid accepting a bar that overlaps horizontally with an already accepted wider bar at nearly the same Y
            val overlapsExistingBar = validBars.any { existing ->
                val eb = existing.barItem.bounds
                val xOv = min(b.maxX, eb.maxX) - max(b.minX, eb.minX)
                xOv > min(b.width, eb.width) * 0.45f && abs(b.centerY - eb.centerY) < 60f
            }
            if (overlapsExistingBar) continue

            val padX = (b.width * 0.16f).coerceIn(10f, 26f)
            val spanMinX = b.minX - padX
            val spanMaxX = b.maxX + padX

            val hasNum = boxed.any { s ->
                s.index != cand.index && s.index !in usedAsBar &&
                    s.bounds.centerX in spanMinX..spanMaxX &&
                    s.bounds.maxY <= b.centerY + 10f &&
                    (b.centerY - s.bounds.centerY) > 8f
            }
            val hasDen = boxed.any { s ->
                s.index != cand.index && s.index !in usedAsBar &&
                    s.bounds.centerX in spanMinX..spanMaxX &&
                    s.bounds.minY >= b.centerY - 10f &&
                    (s.bounds.centerY - b.centerY) > 8f
            }

            if (hasNum && hasDen) {
                validBars.add(CandidateFractionBar(cand))
                usedAsBar.add(cand.index)
            }
        }

        if (validBars.isEmpty()) return emptyList()

        // Sort bars left-to-right
        validBars.sortBy { it.barItem.bounds.minX }

        // Step 4: Assign every non-bar stroke either to its nearest enclosing fraction bar (num/den) or to inline strokes
        val inlineStrokes = mutableListOf<IndexedStroke>()
        for (item in boxed) {
            if (item.index in usedAsBar) continue
            val sb = item.bounds

            // Find the best fraction bar whose X span covers this stroke
            val matchingBar = validBars
                .filter { fb ->
                    val bb = fb.barItem.bounds
                    val padX = (bb.width * 0.15f).coerceIn(10f, 24f)
                    sb.centerX in (bb.minX - padX)..(bb.maxX + padX)
                }
                .minByOrNull { fb ->
                    val bb = fb.barItem.bounds
                    abs(sb.centerX - bb.centerX) + abs(sb.centerY - bb.centerY) * 0.5f
                }

            if (matchingBar != null) {
                val bb = matchingBar.barItem.bounds
                when {
                    sb.maxY <= bb.centerY + 12f && sb.centerY < bb.centerY -> matchingBar.numItems.add(item)
                    sb.minY >= bb.centerY - 12f && sb.centerY > bb.centerY -> matchingBar.denItems.add(item)
                    else -> inlineStrokes.add(item)
                }
            } else {
                inlineStrokes.add(item)
            }
        }

        val confirmedFractions = validBars.filter { it.numItems.isNotEmpty() && it.denItems.isNotEmpty() }
        if (confirmedFractions.isEmpty()) return emptyList()

        // Any strokes from rejected bars return to inline pool
        validBars.filter { it.numItems.isEmpty() || it.denItems.isEmpty() }.forEach { dropped ->
            inlineStrokes.add(dropped.barItem)
            inlineStrokes.addAll(dropped.numItems)
            inlineStrokes.addAll(dropped.denItems)
        }

        // Step 5: Partition inline strokes into horizontal clusters separated by fraction bar X-intervals
        val elements = mutableListOf<InkLayoutElement>()
        val fractionRanges = confirmedFractions.map { fb ->
            val allInFrac = listOf(fb.barItem) + fb.numItems + fb.denItems
            val minX = allInFrac.minOf { it.bounds.minX }
            val maxX = allInFrac.maxOf { it.bounds.maxX }
            elements.add(
                InkLayoutElement.Fraction(
                    bar = fb.barItem.stroke,
                    numerator = fb.numItems.sortedBy { it.bounds.minX }.map { it.stroke },
                    denominator = fb.denItems.sortedBy { it.bounds.minX }.map { it.stroke },
                    minX = minX,
                    maxX = maxX
                )
            )
            minX to maxX
        }.sortedBy { it.first }

        // Group inline strokes by which gap slot they occupy relative to fraction bars
        val slotBuckets = mutableMapOf<Int, MutableList<IndexedStroke>>()
        for (item in inlineStrokes) {
            val cx = item.bounds.centerX
            var slot = 0
            for ((_, fracMaxX) in fractionRanges) {
                if (cx > fracMaxX) slot++ else break
            }
            slotBuckets.getOrPut(slot) { mutableListOf() }.add(item)
        }

        for ((_, bucket) in slotBuckets) {
            val sortedBucket = bucket.sortedBy { it.bounds.minX }
            if (sortedBucket.isEmpty()) continue
            elements.add(
                InkLayoutElement.InlineCluster(
                    strokes = sortedBucket.map { it.stroke },
                    minX = sortedBucket.minOf { it.bounds.minX },
                    maxX = sortedBucket.maxOf { it.bounds.maxX }
                )
            )
        }

        return elements.sortedBy { it.minX }
    }

    /**
     * Pure JVM-testable geometric classifier for isolated handwritten math operators (`+`, `-`, `=`, `√`, `∫`).
     * Greatly improves offline recognition when ML Kit Digital Ink models are not yet downloaded!
     */
    fun classifyOfflineMathCluster(cluster: List<InkStrokeData>): String? {
        if (cluster.isEmpty()) return null
        val boxed = cluster.mapNotNull { s -> computeStrokeBounds(s)?.let { s to it } }
        if (boxed.isEmpty()) return null

        // Single-stroke geometric symbols
        if (boxed.size == 1) {
            val (stroke, b) = boxed[0]
            val aspect = b.width / b.height
            // Horizontal minus sign
            if (aspect >= 3.2f && b.width >= 14f && b.height <= 24f) {
                return "-"
            }
            // Tall S-curve integral `∫` or narrow slash `/`
            if (b.height >= 45f && b.height / b.width >= 2.2f && stroke.points.size >= 5) {
                val first = stroke.points.first()
                val last = stroke.points.last()
                val mid = stroke.points[stroke.points.size / 2]
                val dxTotal = last.x - first.x
                val dyTotal = last.y - first.y
                // Integral curves hook right at top and left at bottom with gentle S inflection
                val topQuarter = stroke.points[stroke.points.size / 4]
                val botQuarter = stroke.points[(stroke.points.size * 3) / 4]
                val isHooked = (first.x > topQuarter.x - 4f && botQuarter.x > last.x - 4f &&
                    abs(first.y - last.y) > b.height * 0.7f && abs(mid.x - b.centerX) < b.width * 0.45f)
                if (isHooked && abs(dxTotal) < b.width * 0.95f && abs(dyTotal) > b.height * 0.65f) {
                    // Check actual curvature deviation from a straight diagonal line
                    val expectedMidX = (first.x + last.x) / 2f
                    val devTop = abs(topQuarter.x - (first.x * 0.75f + last.x * 0.25f))
                    val devBot = abs(botQuarter.x - (first.x * 0.25f + last.x * 0.75f))
                    if (devTop > b.width * 0.12f || devBot > b.width * 0.12f || abs(mid.x - expectedMidX) > 3f) {
                        return "∫"
                    }
                }
            }
            // Check radical hook `√`: starts left-mid, dips sharply down to bottom, rises steeply to top, extends right horizontally
            if (stroke.points.size >= 6 && b.width >= 24f && b.height >= 24f) {
                val pts = stroke.points
                val lowestIdx = pts.indices.maxByOrNull { pts[it].y } ?: 0
                val highestIdx = pts.indices.minByOrNull { pts[it].y } ?: 0
                val first = pts.first()
                val last = pts.last()
                val lowest = pts[lowestIdx]
                val highest = pts[highestIdx]
                val startsLeftMid = first.x < b.minX + b.width * 0.28f && first.y > b.minY + b.height * 0.30f
                val dipsThenRises = lowestIdx in 1 until highestIdx
                val hasTopRoof = last.x > b.minX + b.width * 0.75f && last.y < b.minY + b.height * 0.35f &&
                    highest.y < b.minY + b.height * 0.25f && lowest.y > b.maxY - b.height * 0.20f
                if (startsLeftMid && dipsThenRises && hasTopRoof) {
                    return "√"
                }
            }
            return null
        }

        // Two-stroke geometric symbols: `=` and `+`
        if (boxed.size == 2) {
            val b1 = boxed[0].second
            val b2 = boxed[1].second
            val a1 = b1.width / b1.height
            val a2 = b2.width / b2.height

            // Equals sign `=`: two flat horizontal strokes stacked vertically
            if (a1 >= 2.5f && a2 >= 2.5f && b1.width >= 14f && b2.width >= 14f) {
                val xOverlap = min(b1.maxX, b2.maxX) - max(b1.minX, b2.minX)
                val vGap = abs(b1.centerY - b2.centerY)
                if (xOverlap > min(b1.width, b2.width) * 0.45f && vGap in 4f..max(44f, max(b1.width, b2.width) * 0.9f)) {
                    return "="
                }
            }

            // Plus sign `+`: one horizontal stroke + one vertical stroke intersecting near their centers
            val horiz = if (a1 >= 2.2f && a2 <= 0.55f) b1 else if (a2 >= 2.2f && a1 <= 0.55f) b2 else null
            val vert = if (horiz === b1) b2 else if (horiz === b2) b1 else null
            if (horiz != null && vert != null) {
                val cxNear = abs(horiz.centerX - vert.centerX) <= horiz.width * 0.35f
                val cyNear = abs(horiz.centerY - vert.centerY) <= vert.height * 0.35f
                if (cxNear && cyNear) {
                    return "+"
                }
            }
        }

        return null
    }

    private fun recognizeMultiFractionElements(
        elements: List<InkLayoutElement>,
        recognizeCluster: (List<InkStrokeData>) -> String?
    ): String? {
        val parts = mutableListOf<String>()
        for (el in elements) {
            when (el) {
                is InkLayoutElement.Fraction -> {
                    val num = recognizeCluster(el.numerator)?.trim().orEmpty()
                    val den = recognizeCluster(el.denominator)?.trim().orEmpty()
                    if (num.isBlank() || den.isBlank()) return null
                    parts.add("($num)/($den)")
                }
                is InkLayoutElement.InlineCluster -> {
                    val text = recognizeCluster(el.strokes)?.trim().orEmpty()
                    if (text.isNotBlank()) parts.add(text)
                }
            }
        }
        return parts.joinToString(" ").trim().takeIf { it.isNotBlank() }
    }

    private fun recognizeInkCluster(
        cluster: List<InkStrokeData>,
        canvasSize: IntSize,
        recognizer: com.google.mlkit.vision.digitalink.DigitalInkRecognizer,
        isMathMode: Boolean = true
    ): String? {
        if (cluster.isEmpty()) return null
        val inkBuilder = Ink.builder()
        for (stroke in cluster) {
            if (stroke.points.isEmpty()) continue
            val strokeBuilder = Ink.Stroke.builder()
            for (i in stroke.points.indices) {
                val pt = stroke.points[i]
                val ts = stroke.timestamps.getOrElse(i) { System.currentTimeMillis() + i * 12L }
                strokeBuilder.addPoint(Ink.Point.create(pt.x, pt.y, ts))
            }
            inkBuilder.addStroke(strokeBuilder.build())
        }

        val context = RecognitionContext.builder()
            .setWritingArea(WritingArea(canvasSize.width.toFloat(), canvasSize.height.toFloat()))
            .setPreContext("")
            .build()

        val result = Tasks.await(recognizer.recognize(inkBuilder.build(), context))
        val candidates = result.candidates.mapNotNull { it.text.trim().takeIf { t -> t.isNotBlank() } }
        if (candidates.isEmpty()) return null
        return if (isMathMode) selectBestMathCandidate(candidates) else candidates.first()
    }

    /**
     * Scores ML Kit Digital Ink candidates to favor valid mathematical syntax (digits, operators,
     * variables x/y/z, balanced parentheses) over English prose words like "Zx + S = IS".
     */
    fun selectBestMathCandidate(candidates: List<String>): String {
        if (candidates.size <= 1) return candidates.firstOrNull().orEmpty()
        val mathFuncRegex = Regex("""\b(sin|cos|tan|cot|sec|csc|log|ln|sqrt|lim|det|pi)\b""", RegexOption.IGNORE_CASE)
        var best = candidates.first()
        var bestScore = Double.NEGATIVE_INFINITY

        candidates.take(8).forEachIndexed { idx, raw ->
            val cleaned = postProcessMathInkText(raw, isMathMode = true)
            // Slight preference for higher-ranked ML Kit candidates
            var score = (8 - idx) * 0.85
            val strippedFuncs = mathFuncRegex.replace(cleaned, "")
            for (ch in strippedFuncs) {
                when {
                    ch.isDigit() -> score += 2.2
                    ch in "+-*/=^()√∫÷×%" -> score += 2.6
                    ch in "xyzXYZabcn" -> score += 1.2
                    ch == ' ' || ch == '.' -> score += 0.2
                    ch.isLetter() -> score -= 1.8
                    else -> score -= 2.2
                }
            }
            if (cleaned.count { it == '(' } == cleaned.count { it == ')' }) score += 1.0 else score -= 1.5
            if (cleaned.contains("=")) score += 1.2
            if (score > bestScore) {
                bestScore = score
                best = raw
            }
        }
        return best
    }

    /**
     * Enhanced Offline Handwriting Engine:
     * Uses multi-fraction spatial splitting + geometric symbol classification + 2× supersampled
     * Bezier-smoothed cropped cluster rendering so offline users get crisp recognition immediately
     * even before downloading ML Kit's 15–20 MB Digital Ink language pack.
     */
    private fun recognizeViaSmartOfflineEngine(
        strokes: List<InkStrokeData>,
        layoutElements: List<InkLayoutElement>,
        canvasSize: IntSize,
        preferDevanagari: Boolean
    ): String? {
        val processor = MathOcrProcessor()
        return try {
            val hasFractions = layoutElements.any { it is InkLayoutElement.Fraction }
            if (hasFractions && !preferDevanagari) {
                val multiFrac = recognizeMultiFractionElements(layoutElements) { cluster ->
                    classifyOfflineMathCluster(cluster)
                        ?: renderClusterToOcr(cluster, processor, preferDevanagari = false)
                }
                if (!multiFrac.isNullOrBlank()) return multiFrac
            }

            // Try direct geometric match if single symbol cluster
            if (!preferDevanagari) {
                classifyOfflineMathCluster(strokes)?.let { return it }
            }

            renderClusterToOcr(strokes, processor, preferDevanagari)
        } catch (e: Exception) {
            Logger.e("Smart offline ink engine failed", e, TAG)
            null
        } finally {
            processor.close()
        }
    }

    private fun renderClusterToOcr(
        cluster: List<InkStrokeData>,
        processor: MathOcrProcessor,
        preferDevanagari: Boolean
    ): String? {
        if (cluster.isEmpty()) return null
        val boundsList = cluster.mapNotNull { computeStrokeBounds(it) }
        if (boundsList.isEmpty()) return null

        val minX = boundsList.minOf { it.minX }
        val minY = boundsList.minOf { it.minY }
        val maxX = boundsList.maxOf { it.maxX }
        val maxY = boundsList.maxOf { it.maxY }

        val contentW = (maxX - minX).coerceAtLeast(24f)
        val contentH = (maxY - minY).coerceAtLeast(24f)
        // Supersample small clusters up to 2.0x (capped at 1400px) so thin handwritten strokes stay sharp
        val scale = (if (max(contentW, contentH) < 350f) 2.0f else 1.4f)
            .coerceAtMost(1400f / max(contentW, contentH))
        val pad = 64
        val bmpW = (contentW * scale + pad * 2).toInt().coerceIn(128, 1600)
        val bmpH = (contentH * scale + pad * 2).toInt().coerceIn(128, 1600)

        val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        return try {
            val canvas = AndroidCanvas(bitmap)
            canvas.drawColor(android.graphics.Color.WHITE)

            val strokePaint = AndroidPaint().apply {
                color = android.graphics.Color.BLACK
                isAntiAlias = true
                style = AndroidPaint.Style.STROKE
                strokeCap = AndroidPaint.Cap.ROUND
                strokeJoin = AndroidPaint.Join.ROUND
            }
            val dotPaint = AndroidPaint().apply {
                color = android.graphics.Color.BLACK
                isAntiAlias = true
                style = AndroidPaint.Style.FILL
            }

            for (stroke in cluster) {
                val sw = (stroke.strokeWidth * scale).coerceIn(7f, 18f)
                strokePaint.strokeWidth = sw
                if (stroke.points.size == 1) {
                    val p = stroke.points.first()
                    canvas.drawCircle((p.x - minX) * scale + pad, (p.y - minY) * scale + pad, sw / 2f, dotPaint)
                } else if (stroke.points.size > 1) {
                    val path = android.graphics.Path()
                    val first = stroke.points.first()
                    var prevX = (first.x - minX) * scale + pad
                    var prevY = (first.y - minY) * scale + pad
                    path.moveTo(prevX, prevY)
                    for (i in 1 until stroke.points.size) {
                        val cur = stroke.points[i]
                        val cx = (cur.x - minX) * scale + pad
                        val cy = (cur.y - minY) * scale + pad
                        // Quadratic Bezier smoothing eliminates jagged finger-sampling corners
                        path.quadTo(prevX, prevY, (prevX + cx) / 2f, (prevY + cy) / 2f)
                        prevX = cx
                        prevY = cy
                    }
                    path.lineTo(prevX, prevY)
                    canvas.drawPath(path, strokePaint)
                }
            }

            val recognized = processor.recognizeBitmap(
                bitmap = bitmap,
                forceHighContrastFallback = true,
                preferDevanagariIfPresent = preferDevanagari
            )
            recognized.takeIf { it.isNotBlank() }
        } finally {
            try {
                if (!bitmap.isRecycled) bitmap.recycle()
            } catch (_: Exception) {}
        }
    }

    fun postProcessMathInkText(raw: String, isMathMode: Boolean = true): String {
        var text = raw.trim()
        text = text
            .replace("×", "*")
            .replace("·", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace("–", "-")
            .replace("—", "-")
            .replace("√", "sqrt(")
            .replace("²", "^2")
            .replace("³", "^3")
            .replace(Regex("""\s+"""), " ")
            .trim()

        val hasDevanagari = text.any { it in '\u0900'..'\u097F' }
        if (isMathMode && !hasDevanagari) {
            // Strip stray trailing punctuation often emitted by text models
            text = text.trimEnd(',', ';', ':')
            // Fix handwritten `t` between numbers/variables -> `+` (e.g., `2x t 5` -> `2x + 5`)
            text = text.replace(Regex("""(?<=[\dxyz\)])\s+t\s+(?=[\dxyz\(])"""), " + ")
            // Fix `I` or `l` or `|` adjacent to digits or operators -> `1` (avoids touching `log`/`ln`/`lim`/`sin`)
            text = text.replace(Regex("""(?<=[\d+\-*/=^(\s]|^)[Il|](?=[\d+\-*/=^)\s]|$)"""), "1")
            // Fix uppercase `O` adjacent to digits or operators -> `0`
            text = text.replace(Regex("""(?<=[\d+\-*/=^(\s]|^)O(?=[\d+\-*/=^)\s]|$)"""), "0")
            // Fix uppercase `S` directly inside numeric context -> `5` (e.g. `2x + S = 15`)
            text = text.replace(Regex("""(?<=[\d+\-*/=^(\s]|^)S(?=[\d+\-*/=^)\s]|$)"""), "5")
            // Normalize uppercase `X` / `Y` in algebraic terms (`2X + 3 = 7` -> `2x + 3 = 7`)
            text = text.replace(Regex("""(?<=[\d+\-*/=^(\s]|^)X(?=[\d+\-*/=^)\s]|$)"""), "x")
            text = text.replace(Regex("""(?<=[\d+\-*/=^(\s]|^)Y(?=[\d+\-*/=^)\s]|$)"""), "y")
            // Clean repeated whitespace
            text = text.replace(Regex("""\s+"""), " ").trim()
        }

        if (text.contains("sqrt(")) {
            val openCount = text.count { it == '(' }
            val closeCount = text.count { it == ')' }
            if (openCount > closeCount) {
                text += ")".repeat(openCount - closeCount)
            }
        }
        return text
    }
}
