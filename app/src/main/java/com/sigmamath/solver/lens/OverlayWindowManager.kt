package com.sigmamath.solver.lens

import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.sigmamath.solver.core.util.Logger

/**
 * OverlayWindowManager: Manages Floating Overlay Windows, LayoutParams, Cutout Insets,
 * Screen Dimensions, Orientation Changes, and Android 10+ System Gesture Exclusion Rects.
 */
class OverlayWindowManager(private val context: Context) {

    companion object {
        private const val TAG = "OverlayWindowManager"
        private const val PREFS_NAME = "sigma_overlay_prefs"
        private const val KEY_LAST_BUBBLE_X = "last_bubble_x"
        private const val KEY_LAST_BUBBLE_Y = "last_bubble_y"
        private const val KEY_BUBBLE_OPACITY = "bubble_opacity"
        private const val KEY_BUBBLE_SIZE_DP = "bubble_size_dp"
        // Android 12+ (API 31+) blocks touches on protected apps when an overlay window
        // has alpha > 0.80f (Settings.Global.MAXIMUM_OBSCURING_OPACITY_FOR_TOUCH).
        const val SAFE_MAX_OVERLAY_ALPHA = 0.78f
    }

    private val windowManager: WindowManager =
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val overlayPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var screenWidth: Int = 1080
        private set
    var screenHeight: Int = 1920
        private set

    var cutoutInsetLeft: Int = 0
        private set
    var cutoutInsetTop: Int = 0
        private set
    var cutoutInsetRight: Int = 0
        private set
    var cutoutInsetBottom: Int = 0
        private set

    var bubbleParams: WindowManager.LayoutParams? = null
        private set
    var hubParams: WindowManager.LayoutParams? = null
        private set
    var pillParams: WindowManager.LayoutParams? = null
        private set
    var hudParams: WindowManager.LayoutParams? = null
        private set

    init {
        updateScreenDimensions()
    }

    fun saveBubblePosition(x: Int, y: Int) {
        try {
            overlayPrefs.edit()
                .putInt(KEY_LAST_BUBBLE_X, x)
                .putInt(KEY_LAST_BUBBLE_Y, y)
                .apply()
        } catch (_: Exception) {}
    }

    fun getSavedBubblePosition(): Pair<Int, Int>? {
        return try {
            val x = overlayPrefs.getInt(KEY_LAST_BUBBLE_X, -1)
            val y = overlayPrefs.getInt(KEY_LAST_BUBBLE_Y, -1)
            if (x >= 0 && y >= 0) Pair(x, y) else null
        } catch (_: Exception) {
            null
        }
    }

    fun resetBubblePosition() {
        try {
            overlayPrefs.edit()
                .remove(KEY_LAST_BUBBLE_X)
                .remove(KEY_LAST_BUBBLE_Y)
                .apply()
        } catch (_: Exception) {}
    }

    fun saveBubbleOpacity(alpha: Float) {
        try {
            overlayPrefs.edit().putFloat(KEY_BUBBLE_OPACITY, sanitizeOverlayAlpha(alpha)).apply()
        } catch (_: Exception) {}
    }

    fun getSavedBubbleOpacity(): Float {
        return try {
            sanitizeOverlayAlpha(overlayPrefs.getFloat(KEY_BUBBLE_OPACITY, SAFE_MAX_OVERLAY_ALPHA))
        } catch (_: Exception) {
            SAFE_MAX_OVERLAY_ALPHA
        }
    }

    fun sanitizeOverlayAlpha(alpha: Float): Float {
        val maxAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) SAFE_MAX_OVERLAY_ALPHA else 1.0f
        return alpha.coerceIn(0.3f, maxAllowed)
    }

    fun saveBubbleSizeDp(sizeDp: Float) {
        try {
            overlayPrefs.edit().putFloat(KEY_BUBBLE_SIZE_DP, sizeDp.coerceIn(40f, 80f)).apply()
        } catch (_: Exception) {}
    }

    fun getSavedBubbleSizeDp(): Float {
        return try {
            overlayPrefs.getFloat(KEY_BUBBLE_SIZE_DP, 56f).coerceIn(40f, 80f)
        } catch (_: Exception) {
            56f
        }
    }

    fun dpToPx(dp: Float): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp,
            context.resources.displayMetrics
        ).toInt()
    }

    fun updateScreenDimensions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val bounds = metrics.bounds
            screenWidth = bounds.width()
            screenHeight = bounds.height()

            val insets = metrics.windowInsets
            val cutout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) insets.displayCutout else null
            val systemBars = insets.getInsetsIgnoringVisibility(
                android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout()
            )

            cutoutInsetLeft = (cutout?.safeInsetLeft ?: 0).coerceAtLeast(systemBars.left)
            cutoutInsetTop = (cutout?.safeInsetTop ?: 0).coerceAtLeast(systemBars.top)
            cutoutInsetRight = (cutout?.safeInsetRight ?: 0).coerceAtLeast(systemBars.right)
            cutoutInsetBottom = (cutout?.safeInsetBottom ?: 0).coerceAtLeast(systemBars.bottom)
            return
        }

        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay?.getMetrics(dm)
        screenWidth = dm.widthPixels
        screenHeight = dm.heightPixels
        cutoutInsetLeft = dpToPx(8f)
        cutoutInsetTop = dpToPx(24f)
        cutoutInsetRight = dpToPx(8f)
        cutoutInsetBottom = dpToPx(24f)
    }

    fun createBubbleLayoutParams(sizePx: Int): WindowManager.LayoutParams {
        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val savedPos = getSavedBubblePosition()
        val defaultX = dpToPx(8f)
        val defaultY = screenHeight / 3

        val initialX = savedPos?.first ?: defaultX
        val initialY = savedPos?.second ?: defaultY

        return WindowManager.LayoutParams(
            sizePx,
            sizePx,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
            alpha = getSavedBubbleOpacity()
            clampInsideScreen(this, sizePx, sizePx)
        }.also { bubbleParams = it }
    }

    /**
     * Pure testable geometry calculation for the Mini-Answer Pill so it is always
     * horizontally bounded inside the safe screen width (never clipped off-screen)
     * and placed cleanly below or above the floating bubble without overlapping it.
     */
    fun computeSafePillFrame(
        bubbleY: Int,
        bubbleHeightPx: Int,
        estimatedPillHeightPx: Int
    ): Triple<Int, Int, Int> {
        val horizontalMargin = dpToPx(10f)
        val availableWidth = (screenWidth - cutoutInsetLeft - cutoutInsetRight - horizontalMargin * 2)
            .coerceAtLeast(dpToPx(220f))
        val pillWidth = availableWidth.coerceAtMost(dpToPx(380f))
        val targetX = cutoutInsetLeft + horizontalMargin + ((availableWidth - pillWidth) / 2).coerceAtLeast(0)

        val gap = dpToPx(10f)
        val minY = (cutoutInsetTop + dpToPx(8f)).coerceAtLeast(0)
        val maxY = (screenHeight - cutoutInsetBottom - estimatedPillHeightPx - dpToPx(12f)).coerceAtLeast(minY)

        val belowY = bubbleY + bubbleHeightPx + gap
        val aboveY = bubbleY - estimatedPillHeightPx - gap
        val targetY = when {
            belowY <= maxY -> belowY
            aboveY >= minY -> aboveY
            else -> belowY.coerceIn(minY, maxY)
        }
        return Triple(targetX, targetY, pillWidth)
    }

    fun createPillLayoutParams(bubbleX: Int, bubbleY: Int, isLeftEdge: Boolean): WindowManager.LayoutParams {
        updateScreenDimensions()
        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val bubbleH = bubbleParams?.height?.takeIf { it > 0 } ?: dpToPx(56f)
        val estimatedPillHeight = dpToPx(112f)
        val (targetX, targetY, pillWidth) = computeSafePillFrame(bubbleY, bubbleH, estimatedPillHeight)

        return WindowManager.LayoutParams(
            pillWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = targetX
            y = targetY
        }.also { pillParams = it }
    }

    fun updatePillPosition(pillView: View?, bubbleX: Int, bubbleY: Int, isLeftEdge: Boolean) {
        updateScreenDimensions()
        val p = pillParams ?: return
        val v = pillView ?: return
        val bubbleH = bubbleParams?.height?.takeIf { it > 0 } ?: dpToPx(56f)
        val pillHeight = v.height.takeIf { it > 0 } ?: dpToPx(112f)
        val (targetX, targetY, pillWidth) = computeSafePillFrame(bubbleY, bubbleH, pillHeight)

        p.width = pillWidth
        p.x = targetX
        p.y = targetY
        updateViewLayoutSafe(v, p)
    }

    fun createHudLayoutParams(bubbleX: Int, bubbleY: Int): WindowManager.LayoutParams {
        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val maxHudX = (screenWidth - cutoutInsetRight - dpToPx(240f)).coerceAtLeast(cutoutInsetLeft)
        val hudY = (bubbleY - dpToPx(55f)).coerceAtLeast(cutoutInsetTop)
        val hudX = (bubbleX - dpToPx(50f)).coerceIn(cutoutInsetLeft, maxHudX)

        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = hudX
            y = hudY
        }.also { hudParams = it }
    }

    fun updateHudPosition(hudView: View?, bubbleX: Int, bubbleY: Int) {
        val p = hudParams ?: return
        val v = hudView ?: return
        val maxHudX = (screenWidth - cutoutInsetRight - dpToPx(240f)).coerceAtLeast(cutoutInsetLeft)
        p.x = (bubbleX - dpToPx(40f)).coerceIn(cutoutInsetLeft, maxHudX)
        p.y = (bubbleY - dpToPx(55f)).coerceAtLeast(cutoutInsetTop)
        updateViewLayoutSafe(v, p)
    }

    fun createHubLayoutParams(width: Int, height: Int): WindowManager.LayoutParams {
        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        return WindowManager.LayoutParams(
            width,
            height,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            dimAmount = 0.22f
            flags = flags or WindowManager.LayoutParams.FLAG_DIM_BEHIND
        }.also { hubParams = it }
    }

    fun getDimensionsForMode(mode: FloatingOverlayMode): Pair<Int, Int> {
        return when (mode) {
            FloatingOverlayMode.RADIAL_QUICK_MENU -> {
                val w = dpToPx(340f).coerceAtMost((screenWidth * 0.94f).toInt())
                val h = dpToPx(430f)
                Pair(w, h)
            }
            FloatingOverlayMode.QUICK_MENU -> {
                val w = (screenWidth * 0.90f).toInt().coerceAtMost(dpToPx(380f))
                val h = dpToPx(360f)
                Pair(w, h)
            }
            FloatingOverlayMode.HANDWRITING_CANVAS -> {
                val w = (screenWidth * 0.94f).toInt().coerceAtMost(dpToPx(420f))
                val h = (screenHeight * 0.65f).toInt().coerceIn(dpToPx(380f), dpToPx(560f))
                Pair(w, h)
            }
            FloatingOverlayMode.FORMULAS_SHEET -> {
                val w = (screenWidth * 0.94f).toInt().coerceAtMost(dpToPx(420f))
                val h = (screenHeight * 0.65f).toInt().coerceIn(dpToPx(380f), dpToPx(560f))
                Pair(w, h)
            }
            FloatingOverlayMode.HISTORY_SHEET -> {
                val w = (screenWidth * 0.94f).toInt().coerceAtMost(dpToPx(420f))
                val h = (screenHeight * 0.65f).toInt().coerceIn(dpToPx(380f), dpToPx(560f))
                Pair(w, h)
            }
            FloatingOverlayMode.FLOATING_SETTINGS -> {
                val w = dpToPx(330f).coerceAtMost((screenWidth * 0.92f).toInt())
                val h = dpToPx(390f)
                Pair(w, h)
            }
            FloatingOverlayMode.MORE_TOOLS -> {
                val w = dpToPx(340f).coerceAtMost((screenWidth * 0.94f).toInt())
                val h = dpToPx(410f)
                Pair(w, h)
            }
            FloatingOverlayMode.SOLUTION_DIALOG -> {
                val w = (screenWidth * 0.92f).toInt().coerceAtMost(dpToPx(420f))
                val h = (screenHeight * 0.65f).toInt().coerceIn(dpToPx(360f), dpToPx(560f))
                Pair(w, h)
            }
            FloatingOverlayMode.GRAPH_DIALOG -> {
                val w = (screenWidth * 0.92f).toInt().coerceAtMost(dpToPx(420f))
                val h = (screenHeight * 0.60f).toInt().coerceIn(dpToPx(340f), dpToPx(520f))
                Pair(w, h)
            }
        }
    }

    /**
     * Android 10+ (API 29+) System Gesture Exclusion:
     * Prevents back navigation gestures from firing when the floating bubble is at screen edge.
     */
    fun updateGestureExclusion(view: View?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && view != null) {
            if (view.isAttachedToWindow && view.width > 0 && view.height > 0) {
                try {
                    val exclusionZone = Rect(0, 0, view.width, view.height)
                    view.systemGestureExclusionRects = listOf(exclusionZone)
                } catch (e: Exception) {
                    Logger.e("Failed to set gesture exclusion", e, TAG)
                }
            }
        }
    }

    fun addViewSafe(view: View, params: WindowManager.LayoutParams): Boolean {
        return try {
            if (!view.isAttachedToWindow) {
                windowManager.addView(view, params)
                updateGestureExclusion(view)
                true
            } else false
        } catch (e: Exception) {
            Logger.e("Failed to add view to WindowManager", e, TAG)
            false
        }
    }

    fun updateViewLayoutSafe(view: View?, params: WindowManager.LayoutParams?): Boolean {
        if (view == null || params == null) return false
        return try {
            if (view.isAttachedToWindow) {
                windowManager.updateViewLayout(view, params)
                updateGestureExclusion(view)
                true
            } else false
        } catch (e: Exception) {
            Logger.e("Failed to update view layout in WindowManager", e, TAG)
            false
        }
    }

    fun removeViewSafe(view: View?): Boolean {
        if (view == null) return false
        return try {
            if (view.isAttachedToWindow) {
                windowManager.removeView(view)
                true
            } else false
        } catch (e: Exception) {
            Logger.e("Failed to remove view from WindowManager", e, TAG)
            false
        }
    }

    fun clampInsideScreen(params: WindowManager.LayoutParams, viewWidthPx: Int = dpToPx(56f), viewHeightPx: Int = dpToPx(56f)) {
        val minX = cutoutInsetLeft
        val maxX = (screenWidth - cutoutInsetRight - viewWidthPx).coerceAtLeast(minX)
        val minY = (cutoutInsetTop + dpToPx(8f)).coerceAtLeast(0)
        val maxY = (screenHeight - cutoutInsetBottom - viewHeightPx - dpToPx(16f)).coerceAtLeast(minY)

        params.x = params.x.coerceIn(minX, maxX)
        params.y = params.y.coerceIn(minY, maxY)
    }
}
