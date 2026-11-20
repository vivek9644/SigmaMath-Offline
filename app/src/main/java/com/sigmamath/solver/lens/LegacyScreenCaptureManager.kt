package com.sigmamath.solver.lens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import com.sigmamath.solver.core.util.Logger
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Android 8, 9 & 10 (API 26–29) MediaProjection Screen Capture Fallback.
 *
 * On Android 11+ (API 30+), [SmartLensAccessibilityService] uses zero-permission
 * `AccessibilityService.takeScreenshot()`. On API 26–29 where that API does not exist,
 * this manager cleanly handles one-tap user consent via [ScreenCapturePermissionActivity],
 * captures a single clean ARGB_8888 frame via [ImageReader] + [VirtualDisplay],
 * and releases display resources immediately after capturing.
 */
object LegacyScreenCaptureManager {

    private const val TAG = "LegacyScreenCapture"
    private const val CAPTURE_TIMEOUT_MS = 1800L

    @Volatile
    private var activeProjection: MediaProjection? = null

    @Volatile
    private var pendingCallback: ((Bitmap?) -> Unit)? = null

    @Volatile
    private var pendingContext: Context? = null

    @Volatile
    private var permissionRequestInFlight: Boolean = false

    private val mainHandler = Handler(Looper.getMainLooper())

    private val captureThread: HandlerThread by lazy {
        HandlerThread("SigmaLegacyCaptureThread").apply { start() }
    }
    private val captureHandler: Handler by lazy { Handler(captureThread.looper) }

    fun hasActiveProjection(): Boolean = activeProjection != null

    /**
     * Releases any active MediaProjection session (e.g. when FloatingSmartLensService stops).
     */
    fun release() {
        permissionRequestInFlight = false
        pendingCallback = null
        pendingContext = null
        val proj = activeProjection
        activeProjection = null
        try {
            proj?.stop()
        } catch (e: Exception) {
            Logger.w("Error stopping MediaProjection: ${e.message}", TAG)
        }
    }

    /**
     * Captures a single full-screen Bitmap on API 26–29.
     * If MediaProjection consent is not yet granted, transparently launches
     * [ScreenCapturePermissionActivity] and invokes [onResult] once capture completes.
     */
    fun captureScreenBitmap(context: Context, onResult: (Bitmap?) -> Unit) {
        val appCtx = context.applicationContext
        val existing = activeProjection
        if (existing != null) {
            captureSingleFrame(appCtx, existing, onResult)
            return
        }

        if (permissionRequestInFlight) {
            // Replace stale callback so we never hang
            pendingCallback?.invoke(null)
            pendingCallback = onResult
            pendingContext = appCtx
            return
        }

        permissionRequestInFlight = true
        pendingCallback = onResult
        pendingContext = appCtx

        try {
            val intent = Intent(appCtx, ScreenCapturePermissionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            appCtx.startActivity(intent)
        } catch (e: Exception) {
            Logger.e("Failed to launch ScreenCapturePermissionActivity", e, TAG)
            permissionRequestInFlight = false
            pendingCallback = null
            pendingContext = null
            mainHandler.post { onResult(null) }
        }
    }

    /**
     * Invoked by [ScreenCapturePermissionActivity] once the user accepts or denies
     * the system MediaProjection screen capture dialog.
     */
    fun onPermissionResult(context: Context, resultCode: Int, data: Intent?) {
        permissionRequestInFlight = false
        val callback = pendingCallback
        val appCtx = pendingContext ?: context.applicationContext
        pendingCallback = null
        pendingContext = null

        if (resultCode != Activity.RESULT_OK || data == null) {
            Logger.i("User declined legacy MediaProjection capture consent", TAG)
            mainHandler.post { callback?.invoke(null) }
            return
        }

        // On Android 10 (API 29), ensure foreground service carries mediaProjection type before acquiring token.
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
            FloatingSmartLensService.activeInstance?.promoteToMediaProjectionForegroundForLegacyCapture()
        }

        try {
            val manager = appCtx.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
            val projection = manager?.getMediaProjection(resultCode, data)
            if (projection == null) {
                mainHandler.post { callback?.invoke(null) }
                return
            }

            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    if (activeProjection === projection) {
                        activeProjection = null
                    }
                }
            }, mainHandler)

            activeProjection = projection

            // Give the system permission dialog ~180ms to fully dismiss from the compositor before snapping
            mainHandler.postDelayed({
                if (callback != null) {
                    captureSingleFrame(appCtx, projection, callback)
                }
            }, 180L)
        } catch (e: Exception) {
            Logger.e("Failed to obtain MediaProjection from consent result", e, TAG)
            mainHandler.post { callback?.invoke(null) }
        }
    }

    @Suppress("DEPRECATION")
    private fun captureSingleFrame(
        context: Context,
        projection: MediaProjection,
        onResult: (Bitmap?) -> Unit
    ) {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        val dm = DisplayMetrics()
        wm?.defaultDisplay?.getRealMetrics(dm)

        val width = dm.widthPixels.coerceAtLeast(1)
        val height = dm.heightPixels.coerceAtLeast(1)
        val densityDpi = dm.densityDpi.coerceAtLeast(DisplayMetrics.DENSITY_DEFAULT)

        val delivered = AtomicBoolean(false)
        var imageReader: ImageReader? = null
        var virtualDisplay: VirtualDisplay? = null

        fun cleanup() {
            try { virtualDisplay?.release() } catch (_: Exception) {}
            try { imageReader?.setOnImageAvailableListener(null, null) } catch (_: Exception) {}
            try { imageReader?.close() } catch (_: Exception) {}
            virtualDisplay = null
            imageReader = null
        }

        fun deliver(bitmap: Bitmap?) {
            if (delivered.compareAndSet(false, true)) {
                cleanup()
                mainHandler.post { onResult(bitmap) }
            } else if (bitmap != null && !bitmap.isRecycled) {
                try { bitmap.recycle() } catch (_: Exception) {}
            }
        }

        try {
            val readerInstance = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            imageReader = readerInstance
            readerInstance.setOnImageAvailableListener({ reader ->
                if (delivered.get()) return@setOnImageAvailableListener
                val image = try {
                    reader.acquireLatestImage()
                } catch (_: Exception) {
                    null
                } ?: return@setOnImageAvailableListener

                try {
                    val planes = image.planes
                    if (planes.isEmpty()) {
                        deliver(null)
                        return@setOnImageAvailableListener
                    }
                    val buffer = planes[0].buffer
                    val pixelStride = planes[0].pixelStride
                    val rowStride = planes[0].rowStride
                    val rowPadding = rowStride - pixelStride * width
                    val paddedWidth = width + rowPadding / pixelStride.coerceAtLeast(1)

                    val paddedBitmap = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
                    paddedBitmap.copyPixelsFromBuffer(buffer)

                    val finalBitmap = if (paddedWidth != width) {
                        val cropped = Bitmap.createBitmap(paddedBitmap, 0, 0, width, height)
                        paddedBitmap.recycle()
                        cropped
                    } else {
                        paddedBitmap
                    }
                    deliver(finalBitmap)
                } catch (e: OutOfMemoryError) {
                    Logger.e("OOM during legacy MediaProjection bitmap copy", e, TAG)
                    deliver(null)
                } catch (e: Exception) {
                    Logger.e("Error copying ImageReader frame", e, TAG)
                    deliver(null)
                } finally {
                    try { image.close() } catch (_: Exception) {}
                }
            }, captureHandler)

            virtualDisplay = projection.createVirtualDisplay(
                "SigmaMathLegacyCapture",
                width,
                height,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                readerInstance.surface,
                null,
                captureHandler
            )

            // Safety timeout so capture callback never hangs indefinitely
            mainHandler.postDelayed({
                if (!delivered.get()) {
                    Logger.w("Legacy MediaProjection capture timed out", TAG)
                    deliver(null)
                }
            }, CAPTURE_TIMEOUT_MS)
        } catch (e: SecurityException) {
            Logger.e("MediaProjection SecurityException — clearing stale token", e, TAG)
            release()
            deliver(null)
        } catch (e: Exception) {
            Logger.e("Error creating VirtualDisplay for legacy capture", e, TAG)
            deliver(null)
        }
    }
}
