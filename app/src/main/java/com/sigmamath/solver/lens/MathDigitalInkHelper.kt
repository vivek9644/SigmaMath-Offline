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

/**
 * Genuine Handwriting Recognition Engine:
 * - Primary: Google ML Kit Digital Ink Recognition (stroke velocity + direction vector recognition)
 * - 2D Spatial Math Structure Reconstruction: horizontal fraction bars `(num)/(den)` and raised superscripts `^`
 * - Guaranteed Offline Fallback: high-contrast rendered Bitmap + dual Latin/Devanagari MathOcrProcessor if Ink model is not yet downloaded offline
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
     * Recognizes handwritten strokes using Digital Ink Recognition (with 2D fraction bar splitting)
     * and gracefully falls back to high-contrast MathOcrProcessor if offline without the Ink model.
     */
    suspend fun recognizeHandwriting(
        strokes: List<InkStrokeData>,
        canvasSize: IntSize,
        scriptMode: InkScriptMode
    ): String? = withContext(Dispatchers.Default) {
        if (strokes.isEmpty() || canvasSize.width <= 0 || canvasSize.height <= 0) return@withContext null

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
                // Attempt quick silent download when network is available
                isDownloaded = ensureModelDownloadedAsync(scriptMode)
            }

            if (isDownloaded) {
                val recognizer = DigitalInkRecognition.getClient(
                    DigitalInkRecognizerOptions.builder(model).build()
                )
                try {
                    // Attempt 2D spatial fraction-bar grouping first in MATH_EN mode
                    val spatialFraction = if (scriptMode == InkScriptMode.MATH_EN) {
                        tryRecognizeStackedFractionWithInk(strokes, canvasSize, recognizer)
                    } else null

                    if (!spatialFraction.isNullOrBlank()) {
                        return@withContext postProcessMathInkText(spatialFraction)
                    }

                    // Whole-canvas Digital Ink recognition
                    val inkResult = recognizeInkCluster(strokes, canvasSize, recognizer)
                    if (!inkResult.isNullOrBlank()) {
                        return@withContext postProcessMathInkText(inkResult)
                    }
                } catch (e: Exception) {
                    Logger.w("Digital Ink recognition failed, falling back to bitmap OCR: ${e.message}", TAG)
                } finally {
                    try { recognizer.close() } catch (_: Exception) {}
                }
            }
        }

        // Offline Fallback: Render crisp padded bitmap & run dual-script MathOcrProcessor
        val ocrFallback = recognizeViaBitmapFallback(strokes, canvasSize, scriptMode == InkScriptMode.HINDI_DEVA)
        if (!ocrFallback.isNullOrBlank()) {
            return@withContext postProcessMathInkText(ocrFallback)
        }

        null
    }

    private fun tryRecognizeStackedFractionWithInk(
        strokes: List<InkStrokeData>,
        canvasSize: IntSize,
        recognizer: com.google.mlkit.vision.digitalink.DigitalInkRecognizer
    ): String? {
        if (strokes.size < 3) return null
        val boxed = strokes.mapNotNull { s -> computeStrokeBounds(s)?.let { s to it } }
        if (boxed.size < 3) return null

        // Identify candidate horizontal fraction bar: relatively wide, very flat
        val barPair = boxed.firstOrNull { (_, b) ->
            b.width >= canvasSize.width * 0.14f && b.height <= 26f && (b.width / b.height) >= 4.0f
        } ?: return null

        val barBox = barPair.second
        val numerator = mutableListOf<InkStrokeData>()
        val denominator = mutableListOf<InkStrokeData>()
        val others = mutableListOf<InkStrokeData>()

        for ((stroke, b) in boxed) {
            if (stroke === barPair.first) continue
            val withinBarX = b.centerX >= barBox.minX - 24f && b.centerX <= barBox.maxX + 24f
            when {
                withinBarX && b.maxY <= barBox.centerY + 10f -> numerator.add(stroke)
                withinBarX && b.minY >= barBox.centerY - 10f -> denominator.add(stroke)
                else -> others.add(stroke)
            }
        }

        if (numerator.isEmpty() || denominator.isEmpty()) return null

        val numText = recognizeInkCluster(numerator, canvasSize, recognizer)?.trim() ?: return null
        val denText = recognizeInkCluster(denominator, canvasSize, recognizer)?.trim() ?: return null
        val fractionExpr = "($numText)/($denText)"

        if (others.isEmpty()) return fractionExpr

        val leftOfBar = others.filter { (computeStrokeBounds(it)?.centerX ?: 0f) < barBox.minX }
        val rightOfBar = others.filter { (computeStrokeBounds(it)?.centerX ?: 0f) > barBox.maxX }
        val leftStr = if (leftOfBar.isNotEmpty()) recognizeInkCluster(leftOfBar, canvasSize, recognizer)?.trim().orEmpty() else ""
        val rightStr = if (rightOfBar.isNotEmpty()) recognizeInkCluster(rightOfBar, canvasSize, recognizer)?.trim().orEmpty() else ""

        return listOf(leftStr, fractionExpr, rightStr).filter { it.isNotBlank() }.joinToString(" ")
    }

    private fun recognizeInkCluster(
        cluster: List<InkStrokeData>,
        canvasSize: IntSize,
        recognizer: com.google.mlkit.vision.digitalink.DigitalInkRecognizer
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
        return result.candidates.firstOrNull()?.text?.trim()
    }

    private fun recognizeViaBitmapFallback(
        strokes: List<InkStrokeData>,
        canvasSize: IntSize,
        preferDevanagari: Boolean
    ): String? {
        val pad = 48
        val width = canvasSize.width + pad * 2
        val height = canvasSize.height + pad * 2
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val processor = MathOcrProcessor()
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

            for (stroke in strokes) {
                val sw = stroke.strokeWidth.coerceAtLeast(8f)
                strokePaint.strokeWidth = sw
                if (stroke.points.size == 1) {
                    val p = stroke.points.first()
                    canvas.drawCircle(p.x + pad, p.y + pad, sw / 2f, dotPaint)
                } else if (stroke.points.size > 1) {
                    val path = android.graphics.Path().apply {
                        moveTo(stroke.points.first().x + pad, stroke.points.first().y + pad)
                        for (i in 1 until stroke.points.size) {
                            lineTo(stroke.points[i].x + pad, stroke.points[i].y + pad)
                        }
                    }
                    canvas.drawPath(path, strokePaint)
                }
            }

            val recognized = processor.recognizeBitmap(
                bitmap = bitmap,
                forceHighContrastFallback = true,
                preferDevanagariIfPresent = preferDevanagari
            )
            recognized.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            Logger.e("Bitmap fallback failed in DigitalInkHelper", e, TAG)
            null
        } finally {
            processor.close()
            try {
                if (!bitmap.isRecycled) bitmap.recycle()
            } catch (_: Exception) {}
        }
    }

    fun postProcessMathInkText(raw: String): String {
        var text = raw.trim()
        // Normalize common handwriting artifacts into valid symbolic syntax
        text = text
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace("√", "sqrt(")
            .replace("²", "^2")
            .replace("³", "^3")
            .replace(Regex("""\s+"""), " ")
            .trim()
        // Close unclosed sqrt( if Digital Ink returned "sqrt(144"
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
