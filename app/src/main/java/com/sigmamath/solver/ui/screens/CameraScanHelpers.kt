package com.sigmamath.solver.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Paint
import androidx.camera.core.ImageProxy
import androidx.compose.ui.unit.IntSize
import com.sigmamath.solver.R
import com.sigmamath.solver.core.util.ImageOptimizationUtil
import com.sigmamath.solver.core.util.Logger
import com.sigmamath.solver.core.util.MathOcrProcessor
import java.util.concurrent.Executors

enum class ScanFilterOption(val titleRes: Int) {
    AUTO(R.string.camera_filter_auto),
    BLACK_WHITE(R.string.camera_filter_bw),
    ORIGINAL(R.string.camera_filter_original)
}

enum class CameraScanScope {
    RETICLE_CROP,
    WORD_PROBLEM_CROP,
    FULL_FRAME
}

enum class OcrScriptMode {
    AUTO_DUAL,
    HINDI_DEVANAGARI,
    ENGLISH_MATH
}

data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

data class DetectedLiveBox(
    val id: String,
    val text: String,
    val normalizedBox: NormalizedRect,
    val isHindiScript: Boolean = false
)

/**
 * Single source of truth for viewfinder reticle normalized coordinates `[0..1]` in PreviewView space.
 * Both the Canvas reticle overlay AND [cropReticleRegion] consume this exact rectangle so there is
 * zero alignment drift across 20:9 phones, 16:9 phones, foldables, or 4:3 tablets.
 */
internal fun reticleNormalizedRectFor(scope: CameraScanScope): NormalizedRect {
    return when (scope) {
        CameraScanScope.RETICLE_CROP -> NormalizedRect(
            left = 0.07f,
            top = 0.27f,
            right = 0.93f,
            bottom = 0.49f
        )
        CameraScanScope.WORD_PROBLEM_CROP -> NormalizedRect(
            left = 0.06f,
            top = 0.20f,
            right = 0.94f,
            bottom = 0.56f
        )
        CameraScanScope.FULL_FRAME -> NormalizedRect(0f, 0f, 1f, 1f)
    }
}

class SafeCameraExecutor : java.util.concurrent.Executor {
    @Volatile
    private var isDisposed = false
    private var executorService = Executors.newSingleThreadExecutor()

    fun getExecutor(): java.util.concurrent.ExecutorService {
        synchronized(this) {
            if (executorService.isShutdown || executorService.isTerminated) {
                executorService = Executors.newSingleThreadExecutor()
                isDisposed = false
            }
            return executorService
        }
    }

    override fun execute(command: Runnable) {
        synchronized(this) {
            if (!isDisposed) {
                try {
                    getExecutor().execute(command)
                } catch (_: java.util.concurrent.RejectedExecutionException) {
                    // Suppress during unbinding/teardown
                }
            }
        }
    }

    fun shutdown() {
        synchronized(this) {
            isDisposed = true
            try {
                executorService.shutdown()
            } catch (_: Exception) {}
        }
    }
}

sealed class CameraScanState {
    object LiveScanning : CameraScanState()
    data class Processing(val message: String) : CameraScanState()
}

/**
 * Converts ImageProxy (JPEG or YUV/RGBA) to an upright, memory-capped Bitmap
 * with full OutOfMemoryError and OEM buffer-format protection.
 */
internal fun imageProxyToBitmap(imageProxy: ImageProxy): Bitmap? {
    return try {
        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        val decoded: Bitmap? = if (imageProxy.format == ImageFormat.JPEG && imageProxy.planes.isNotEmpty()) {
            val buffer = imageProxy.planes[0].buffer
            buffer.rewind()
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            ImageOptimizationUtil.decodeSampledBitmapFromByteArray(
                bytes = bytes,
                reqWidth = 1080,
                reqHeight = 1920
            )
        } else {
            val raw = imageProxy.toBitmap()
            val maxDim = maxOf(raw.width, raw.height)
            if (maxDim > 1600) {
                val scale = 1600f / maxDim.toFloat()
                val scaled = Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).toInt().coerceAtLeast(1),
                    (raw.height * scale).toInt().coerceAtLeast(1),
                    true
                )
                if (scaled !== raw && !raw.isRecycled) raw.recycle()
                scaled
            } else {
                raw
            }
        }
        val rawBitmap = decoded ?: return null
        if (rotationDegrees % 360 == 0) {
            return rawBitmap
        }
        val matrix = Matrix().apply {
            postRotate(rotationDegrees.toFloat())
        }
        val rotated = Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
        if (rotated !== rawBitmap && !rawBitmap.isRecycled) {
            rawBitmap.recycle()
        }
        rotated
    } catch (e: OutOfMemoryError) {
        Logger.e("Out of memory during bitmap conversion", e, "ImageCapture")
        null
    } catch (t: Throwable) {
        Logger.e("Bitmap conversion failed", t, "ImageCapture")
        null
    } finally {
        try { imageProxy.close() } catch (_: Exception) {}
    }
}

/**
 * Applies ImageFilter selection (Auto Low-Light & Notebook Enhance, Black & White contrast, Original).
 */
internal fun applyScanFilter(bitmap: Bitmap, filter: ScanFilterOption): Bitmap {
    return when (filter) {
        ScanFilterOption.ORIGINAL -> bitmap
        ScanFilterOption.BLACK_WHITE -> {
            try {
                val bwBitmap = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bwBitmap)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                val cm = ColorMatrix().apply {
                    setSaturation(0f)
                }
                val contrast = 1.5f
                val translate = ((-0.5f * contrast + 0.5f) * 255f) + 20f
                val contrastMatrix = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast, 0f, 0f, translate,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                cm.postConcat(contrastMatrix)
                paint.colorFilter = ColorMatrixColorFilter(cm)
                canvas.drawBitmap(bitmap, 0f, 0f, paint)
                bwBitmap
            } catch (_: Exception) {
                bitmap
            }
        }
        ScanFilterOption.AUTO -> {
            ImageOptimizationUtil.enhanceLowLightAndNotebook(bitmap)
        }
    }
}

/**
 * Crops the upright camera bitmap using the exact inverse projection of
 * [androidx.camera.view.PreviewView.ScaleType.FILL_CENTER], guaranteeing WYSIWYG alignment between
 * the viewfinder reticle and cropped pixels on every screen aspect ratio.
 */
internal fun cropReticleRegion(
    bitmap: Bitmap,
    viewSize: IntSize,
    reticleNorm: NormalizedRect
): Bitmap {
    return try {
        val bounds = MathOcrProcessor.mapViewNormalizedRectToBitmapCrop(
            bitmapWidth = bitmap.width,
            bitmapHeight = bitmap.height,
            viewWidth = viewSize.width,
            viewHeight = viewSize.height,
            viewRectLeft = reticleNorm.left,
            viewRectTop = reticleNorm.top,
            viewRectRight = reticleNorm.right,
            viewRectBottom = reticleNorm.bottom,
            safetyMarginFraction = 0.025f
        )
        Bitmap.createBitmap(bitmap, bounds.left, bounds.top, bounds.width, bounds.height)
    } catch (_: Exception) {
        bitmap
    }
}

internal fun runFilteredOfflineOcr(
    bitmap: Bitmap,
    filter: ScanFilterOption,
    ocrProcessor: MathOcrProcessor,
    preferDevanagari: Boolean,
    forceHighContrastFallback: Boolean
): String {
    var filtered: Bitmap? = null
    return try {
        filtered = applyScanFilter(bitmap, filter)
        ocrProcessor.recognizeBitmap(
            bitmap = filtered,
            forceHighContrastFallback = forceHighContrastFallback,
            preferDevanagariIfPresent = preferDevanagari
        )
    } finally {
        try {
            if (filtered != null && filtered !== bitmap && !filtered.isRecycled) {
                filtered.recycle()
            }
        } catch (_: Exception) {}
    }
}
