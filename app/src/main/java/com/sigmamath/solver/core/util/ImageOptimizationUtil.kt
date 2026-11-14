package com.sigmamath.solver.core.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.net.Uri

/**
 * High-performance image optimization utility for on-device mathematical ML Kit OCR.
 * Handles low-light conditions, notebook paper contrast, and perspective shadows.
 */
object ImageOptimizationUtil {

    /**
     * Memory-safe bitmap decoding from Uri for 108MP/200MP camera gallery photos.
     * Prevents OutOfMemoryError by checking dimensions first and applying inSampleSize downsampling.
     */
    fun decodeSampledBitmapFromUri(context: Context, uri: Uri, reqWidth: Int = 1080, reqHeight: Int = 1920): Bitmap? {
        return try {
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }

            options.inSampleSize = calculateInSampleSize(options, reqWidth, reqHeight)
            options.inJustDecodeBounds = false
            options.inPreferredConfig = Bitmap.Config.ARGB_8888

            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }
        } catch (e: Exception) {
            Logger.e("Error decoding sampled bitmap from uri", e, "ImageOptimizationUtil")
            null
        }
    }

    /**
     * Memory-safe bitmap decoding from raw byte array.
     */
    fun decodeSampledBitmapFromByteArray(bytes: ByteArray, reqWidth: Int = 1080, reqHeight: Int = 1920): Bitmap? {
        return try {
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            options.inSampleSize = calculateInSampleSize(options, reqWidth, reqHeight)
            options.inJustDecodeBounds = false
            options.inPreferredConfig = Bitmap.Config.ARGB_8888
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        } catch (e: Exception) {
            Logger.e("Error decoding sampled bitmap from byte array", e, "ImageOptimizationUtil")
            null
        }
    }

    private fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
        val height = options.outHeight
        val width = options.outWidth
        var inSampleSize = 1

        if (height > reqHeight || width > reqWidth) {
            val halfHeight: Int = height / 2
            val halfWidth: Int = width / 2

            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    /**
     * Adaptive document and notebook enhancer:
     * - Normalizes low-light paper backgrounds
     * - Enhances fine pencil & ink strokes for high-accuracy on-device ML Kit OCR
     */
    fun enhanceLowLightAndNotebook(src: Bitmap): Bitmap {
        return try {
            val dest = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(dest)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            // Grayscale + Adaptive Luminance Equalization
            val cm = ColorMatrix()
            cm.setSaturation(0f)

            // High contrast & ink sharpening: 1.35x contrast + brightness boost (+15)
            // This turns gray notebook paper white and makes pencil/pen equations pitch black
            val contrast = 1.35f
            val brightness = 15f
            val translate = ((-0.5f * contrast + 0.5f) * 255f) + brightness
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
            canvas.drawBitmap(src, 0f, 0f, paint)
            dest
        } catch (e: Exception) {
            Logger.w("Fallback to raw bitmap without filter: ${e.message}", "ImageOptimizationUtil")
            src
        }
    }

    /**
     * Detects if raw OCR text is garbled or low-confidence noise.
     */
    fun isLikelyGarbledOcr(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.length < 2) return true
        val alphaNumericCount = trimmed.count { it.isLetterOrDigit() || it in "+-*/=^√π∫%" }
        val ratio = alphaNumericCount.toFloat() / trimmed.length.coerceAtLeast(1)
        if (ratio < 0.45f) return true

        val tokens = trimmed.split(Regex("""\s+""")).filter { it.isNotBlank() }
        if (tokens.size >= 3 && tokens.count { it.length <= 1 } > tokens.size * 0.7) {
            return true
        }

        return false
    }
}

