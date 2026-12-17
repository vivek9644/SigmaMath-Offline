package com.sigmamath.solver.lens

import android.content.Context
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
 * System Edge-Gesture Insets, Edge-Snap vs Free-Float preference, and reliable
 * Android 10+ System Gesture Exclusion Rects attached after layout.
 */
class OverlayWindowManager(private val context: Context) {

    companion object {
        private const val TAG = "OverlayWindowManager"
        private const val PREFS_NAME = "sigma_overlay_prefs"
        private const val KEY_LAST_BUBBLE_X = "last_bubble_x"
        private const val KEY_LAST_BUBBLE_Y = "last_bubble_y"
        private const val KEY_BUBBLE_OPACITY = "bubble_opacity"
        private const val KEY_BUBBLE_SIZE_DP = "bubble_size_dp"
        private const val KEY_EDGE_SNAP_ENABLED = "bubble_edge_snap_enabled"

        /** Minimum visible opacity for the floating bubble across all settings sliders. */
        const val MIN_BUBBLE_OPACITY = 0.45f

        /** Android 12+ untrusted-touch filter blocks touches beneath overlays above 0.8f opacity. */
        const val SAFE_MAX_OVERLAY_ALPHA = 0.8f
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

    var systemGestureInsetLeft: Int = 0
        private set
    var systemGestureInsetRight: Int = 0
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
            val maxAlpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) SAFE_MAX_OVERLAY_ALPHA else 1.0f
            overlayPrefs.edit().putFloat(KEY_BUBBLE_OPACITY, alpha.coerceIn(MIN_BUBBLE_OPACITY, maxAlpha)).apply()
        } catch (_: Exception) {}
    }

    fun getSavedBubbleOpacity(): Float {
        val maxAlpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) SAFE_MAX_OVERLAY_ALPHA else 1.0f
        return try {
            overlayPrefs.getFloat(KEY_BUBBLE_OPACITY, maxAlpha).coerceIn(MIN_BUBBLE_OPACITY, maxAlpha)
        } catch (_: Exception) {
            maxAlpha
        }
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

    fun saveEdgeSnapEnabled(enabled: Boolean) {
        try {
            overlayPrefs.edit().putBoolean(KEY_EDGE_SNAP_ENABLED, enabled).apply()
        } catch (_: Exception) {}
    }

    fun isEdgeSnapEnabled(): Boolean {
        return try {
            overlayPrefs.getBoolean(KEY_EDGE_SNAP_ENABLED, true)
        } catch (_: Exception) {
            true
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
            val cutout = insets.displayCutout
            val systemBars = insets.getInsetsIgnoringVisibility(
                android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout()
            )
            val gestureInsets = insets.getInsetsIgnoringVisibility(
                android.view.WindowInsets.Type.systemGestures()
            )

            cutoutInsetLeft = (cutout?.safeInsetLeft ?: 0).coerceAtLeast(systemBars.left)
            cutoutInsetTop = (cutout?.safeInsetTop ?: 0).coerceAtLeast(systemBars.top)
            cutoutInsetRight = (cutout?.safeInsetRight ?: 0).coerceAtLeast(systemBars.right)
            cutoutInsetBottom = (cutout?.safeInsetBottom ?: 0).coerceAtLeast(systemBars.bottom)

            systemGestureInsetLeft = gestureInsets.left.coerceAtLeast(dpToPx(20f))
            systemGestureInsetRight = gestureInsets.right.coerceAtLeast(dpToPx(20f))
            return
        }

        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        val display = windowManager.defaultDisplay
        @Suppress("DEPRECATION")
        display?.getRealMetrics(dm)
        if (dm.widthPixels <= 0 || dm.heightPixels <= 0) {
            @Suppress("DEPRECATION")
            display?.getMetrics(dm)
        }
        screenWidth = dm.widthPixels.takeIf { it > 0 } ?: 1080
        screenHeight = dm.heightPixels.takeIf { it > 0 } ?: 1920
        cutoutInsetLeft = dpToPx(8f)
        cutoutInsetTop = dpToPx(24f)
        cutoutInsetRight = dpToPx(8f)
        cutoutInsetBottom = dpToPx(24f)
        val fallbackGesture = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) dpToPx(24f) else dpToPx(8f)
        systemGestureInsetLeft = fallbackGesture
        systemGestureInsetRight = fallbackGesture
    }

    /**
     * Result of dynamic finger-above magnifier placement.
     * [windowX]/[windowY] position the overlay window; [aimCenterX]/[aimCenterY] give the exact
     * optical reticle center in screen coordinates for text recognition & drop capture.
     */
    data class MagnifierPosition(
        val windowX: Int,
        val windowY: Int,
        val aimCenterX: Int,
        val aimCenterY: Int,
        val isFlippedBelow: Boolean
    )

    /**
     * Computes Hi Translate-style dynamic Magnifier coordinates lifted above the user's finger
     * so the finger never obscures the text being scanned, with automatic boundary clamping
     * and clean flip-below near the top status bar / display cutout.
     */
    fun computeMagnifierPosition(
        fingerRawX: Float,
        fingerRawY: Float,
        lensSizePx: Int = dpToPx(72f)
    ): MagnifierPosition {
        val reticleOffsetPx = (lensSizePx * 0.44f).toInt()
        val verticalLiftPx = dpToPx(72f)
        val minClearanceAboveFingerPx = dpToPx(34f)

        val minWinX = cutoutInsetLeft
        val maxWinX = (screenWidth - cutoutInsetRight - lensSizePx).coerceAtLeast(minWinX)
        val minWinY = cutoutInsetTop + dpToPx(4f)
        val maxWinY = (screenHeight - cutoutInsetBottom - lensSizePx).coerceAtLeast(minWinY)

        val clampedWinX = (fingerRawX.toInt() - reticleOffsetPx).coerceIn(minWinX, maxWinX)
        val idealAimY = fingerRawY.toInt() - verticalLiftPx
        val idealWinY = idealAimY - reticleOffsetPx

        val clampedAboveWinY = idealWinY.coerceIn(minWinY, maxWinY)
        val aboveAimY = clampedAboveWinY + reticleOffsetPx
        val fingerTooCloseToTop = (fingerRawY.toInt() - aboveAimY) < minClearanceAboveFingerPx

        val finalWinY: Int
        val flippedBelow: Boolean
        if (fingerTooCloseToTop) {
            // Finger is right up against the top status bar / cutout: flip cleanly below finger
            finalWinY = (fingerRawY.toInt() + dpToPx(24f)).coerceIn(minWinY, maxWinY)
            flippedBelow = true
        } else {
            finalWinY = clampedAboveWinY
            flippedBelow = false
        }

        return MagnifierPosition(
            windowX = clampedWinX,
            windowY = finalWinY,
            aimCenterX = clampedWinX + reticleOffsetPx,
            aimCenterY = finalWinY + reticleOffsetPx,
            isFlippedBelow = flippedBelow
        )
    }

    /**
     * Docked Edge Arrow Handle touch-box width (48dp: 24dp visible tab + 24dp invisible inward hit area).
     */
    fun dockHandleTouchWidthPx(): Int = dpToPx(48f)

    /**
     * Docked Edge Arrow Handle height (60dp: compact height leaving almost the entire edge free for Android Back gesture).
     */
    fun dockHandleHeightPx(): Int = dpToPx(60f)

    /**
     * Docked X coordinate for LEFT edge (tucked flush inside display cutout, arrow facing inward).
     */
    fun dockHandleLeftX(): Int = cutoutInsetLeft

    /**
     * Docked X coordinate for RIGHT edge (tucked flush inside display cutout, arrow facing inward).
     */
    fun dockHandleRightX(): Int =
        (screenWidth - cutoutInsetRight - dockHandleTouchWidthPx()).coerceAtLeast(cutoutInsetLeft)

    /**
     * Gesture-safe resting left X coordinate so the bubble sits comfortably clear of
     * Android's edge Back-Swipe trigger strip without hiding off-screen.
     */
    fun safeRestingLeftX(): Int {
        val gestureSafe = (systemGestureInsetLeft * 0.72f).toInt().coerceAtLeast(dpToPx(14f))
        return maxOf(cutoutInsetLeft + dpToPx(12f), gestureSafe)
    }

    /**
     * Gesture-safe resting right X coordinate.
     */
    fun safeRestingRightX(viewWidthPx: Int = dpToPx(56f)): Int {
        val gestureSafe = (systemGestureInsetRight * 0.72f).toInt().coerceAtLeast(dpToPx(14f))
        val rightMargin = maxOf(cutoutInsetRight + dpToPx(12f), gestureSafe)
        return (screenWidth - rightMargin - viewWidthPx).coerceAtLeast(safeRestingLeftX())
    }

    fun createBubbleLayoutParams(sizePx: Int): WindowManager.LayoutParams {
        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val savedPos = getSavedBubblePosition()
        val defaultX = safeRestingLeftX()
        val defaultY = screenHeight / 3

        val initialX = savedPos?.first ?: defaultX
        val initialY = savedPos?.second ?: defaultY

        return WindowManager.LayoutParams(
            sizePx,
            sizePx,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
            clampInsideScreen(this, sizePx, sizePx)
        }.also { bubbleParams = it }
    }

    fun createPillLayoutParams(bubbleX: Int, bubbleY: Int, isLeftEdge: Boolean): WindowManager.LayoutParams {
        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val safeMargin = dpToPx(12f)
        val maxAvailableWidth = (screenWidth - cutoutInsetLeft - cutoutInsetRight - safeMargin * 2)
            .coerceAtLeast(dpToPx(220f))
        val pillWidth = dpToPx(340f).coerceAtMost(maxAvailableWidth)
        val estimatedPillHeight = dpToPx(136f)

        val minX = cutoutInsetLeft + safeMargin
        val maxX = (screenWidth - cutoutInsetRight - pillWidth - safeMargin).coerceAtLeast(minX)
        val minY = cutoutInsetTop + dpToPx(8f)
        val maxY = (screenHeight - cutoutInsetBottom - estimatedPillHeight - dpToPx(12f)).coerceAtLeast(minY)

        val preferredX = if (isLeftEdge) {
            bubbleX + dpToPx(58f) + dpToPx(4f)
        } else {
            bubbleX - pillWidth - dpToPx(4f)
        }
        val targetX = preferredX.coerceIn(minX, maxX)
        val targetY = (bubbleY + dpToPx(2f)).coerceIn(minY, maxY)

        return WindowManager.LayoutParams(
            pillWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = targetX
            y = targetY
            alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) SAFE_MAX_OVERLAY_ALPHA else 1.0f
        }.also { pillParams = it }
    }

    fun updatePillPosition(pillView: View?, bubbleX: Int, bubbleY: Int, isLeftEdge: Boolean) {
        val p = pillParams ?: return
        val v = pillView ?: return
        val safeMargin = dpToPx(12f)
        val maxAvailableWidth = (screenWidth - cutoutInsetLeft - cutoutInsetRight - safeMargin * 2)
            .coerceAtLeast(dpToPx(220f))
        val pillWidth = p.width.takeIf { it > 0 }
            ?: v.width.takeIf { it > 0 }
            ?: dpToPx(340f).coerceAtMost(maxAvailableWidth)
        val pillHeight = v.height.takeIf { it > 0 } ?: dpToPx(136f)

        val minX = cutoutInsetLeft + safeMargin
        val maxX = (screenWidth - cutoutInsetRight - pillWidth - safeMargin).coerceAtLeast(minX)
        val minY = cutoutInsetTop + dpToPx(8f)
        val maxY = (screenHeight - cutoutInsetBottom - pillHeight - dpToPx(12f)).coerceAtLeast(minY)

        val preferredX = if (isLeftEdge) {
            bubbleX + dpToPx(58f) + dpToPx(4f)
        } else {
            bubbleX - pillWidth - dpToPx(4f)
        }

        p.x = preferredX.coerceIn(minX, maxX)
        p.y = (bubbleY + dpToPx(2f)).coerceIn(minY, maxY)
        updateViewLayoutSafe(v, p)
    }

    /**
     * Exact screen-space geometry of the live Preview HUD captured on release,
     * allowing the interactive Answer Pill to morph seamlessly IN-PLACE where the preview stood.
     */
    data class PillMorphAnchor(
        val hudX: Int,
        val hudY: Int,
        val hudWidth: Int,
        val hudHeight: Int,
        val isFlippedBelow: Boolean
    ) {
        val centerX: Int get() = hudX + hudWidth / 2
        val bottomY: Int get() = hudY + hudHeight
    }

    fun computeAnchoredPillBounds(
        anchor: PillMorphAnchor,
        measuredHeightPx: Int? = null
    ): Triple<Int, Int, Int> {
        val safeMargin = dpToPx(12f)
        val maxAvailableWidth = (screenWidth - cutoutInsetLeft - cutoutInsetRight - safeMargin * 2)
            .coerceAtLeast(dpToPx(220f))
        val pillWidth = dpToPx(324f).coerceAtMost(maxAvailableWidth)
        val pillHeight = measuredHeightPx?.takeIf { it > 0 } ?: dpToPx(128f)

        val minX = cutoutInsetLeft + safeMargin
        val maxX = (screenWidth - cutoutInsetRight - pillWidth - safeMargin).coerceAtLeast(minX)
        val minY = cutoutInsetTop + dpToPx(8f)
        val maxY = (screenHeight - cutoutInsetBottom - pillHeight - dpToPx(12f)).coerceAtLeast(minY)

        // Expand symmetrically from the preview HUD's horizontal center
        val targetX = (anchor.centerX - pillWidth / 2).coerceIn(minX, maxX)
        // When preview was above the question (!isFlippedBelow), anchor the bottom edge to anchor.bottomY
        // so the morphed pill grows slightly upward and NEVER moves down over the question/input box.
        // When preview was flipped below near the top bar, anchor the top edge to anchor.hudY.
        val preferredY = if (anchor.isFlippedBelow) {
            anchor.hudY
        } else {
            anchor.bottomY - pillHeight
        }
        val targetY = preferredY.coerceIn(minY, maxY)
        return Triple(targetX, targetY, pillWidth)
    }

    fun createPillLayoutParamsForAnchor(anchor: PillMorphAnchor): WindowManager.LayoutParams {
        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val (targetX, targetY, pillWidth) = computeAnchoredPillBounds(anchor)

        return WindowManager.LayoutParams(
            pillWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = targetX
            y = targetY
            alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) SAFE_MAX_OVERLAY_ALPHA else 1.0f
        }.also { pillParams = it }
    }

    fun updatePillPositionForAnchor(pillView: View?, anchor: PillMorphAnchor) {
        val p = pillParams ?: return
        val v = pillView ?: return
        val measuredH = v.height.takeIf { it > 0 }
        val (targetX, targetY, pillWidth) = computeAnchoredPillBounds(anchor, measuredH)
        p.width = pillWidth
        p.x = targetX
        p.y = targetY
        updateViewLayoutSafe(v, p)
    }

    fun createHudLayoutParams(
        bubbleX: Int,
        bubbleY: Int,
        isFlippedBelow: Boolean = false
    ): WindowManager.LayoutParams {
        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val maxHudW = (screenWidth - cutoutInsetLeft - cutoutInsetRight - dpToPx(16f)).coerceAtLeast(dpToPx(200f))
        val hudW = dpToPx(284f).coerceAtMost(maxHudW)
        val estimatedHudH = dpToPx(84f)
        val minX = cutoutInsetLeft + dpToPx(8f)
        val maxX = (screenWidth - cutoutInsetRight - hudW - dpToPx(8f)).coerceAtLeast(minX)
        val hudX = (bubbleX - hudW / 2).coerceIn(minX, maxX)

        val minY = cutoutInsetTop + dpToPx(6f)
        val maxY = (screenHeight - cutoutInsetBottom - estimatedHudH - dpToPx(8f)).coerceAtLeast(minY)
        val aboveMagnifierY = bubbleY - dpToPx(44f) - estimatedHudH
        val preferredY = if (isFlippedBelow || aboveMagnifierY < minY) {
            bubbleY + dpToPx(54f)
        } else {
            aboveMagnifierY
        }
        val hudY = preferredY.coerceIn(minY, maxY)

        return WindowManager.LayoutParams(
            hudW,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = hudX
            y = hudY
            alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) SAFE_MAX_OVERLAY_ALPHA else 1.0f
        }.also { hudParams = it }
    }

    fun updateHudPosition(
        hudView: View?,
        bubbleX: Int,
        bubbleY: Int,
        isFlippedBelow: Boolean = false
    ) {
        val p = hudParams ?: return
        val v = hudView ?: return
        val maxHudW = (screenWidth - cutoutInsetLeft - cutoutInsetRight - dpToPx(16f)).coerceAtLeast(dpToPx(200f))
        val hudW = (p.width.takeIf { it > 0 } ?: v.width.takeIf { it > 0 } ?: dpToPx(284f)).coerceAtMost(maxHudW)
        val hudH = v.height.takeIf { it > 0 } ?: dpToPx(84f)

        val minX = cutoutInsetLeft + dpToPx(8f)
        val maxX = (screenWidth - cutoutInsetRight - hudW - dpToPx(8f)).coerceAtLeast(minX)
        val minY = cutoutInsetTop + dpToPx(6f)
        val maxY = (screenHeight - cutoutInsetBottom - hudH - dpToPx(8f)).coerceAtLeast(minY)
        val aboveMagnifierY = bubbleY - dpToPx(44f) - hudH
        val preferredY = if (isFlippedBelow || aboveMagnifierY < minY) {
            bubbleY + dpToPx(54f)
        } else {
            aboveMagnifierY
        }

        p.x = (bubbleX - hudW / 2).coerceIn(minX, maxX)
        p.y = preferredY.coerceIn(minY, maxY)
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
            dimAmount = 0.25f
            flags = flags or WindowManager.LayoutParams.FLAG_DIM_BEHIND
        }.also { hubParams = it }
    }

    fun getDimensionsForMode(mode: FloatingOverlayMode): Pair<Int, Int> {
        return when (mode) {
            FloatingOverlayMode.RADIAL_QUICK_MENU -> {
                val w = dpToPx(340f).coerceAtMost((screenWidth * 0.94f).toInt())
                val h = dpToPx(370f)
                Pair(w, h)
            }
            FloatingOverlayMode.QUICK_MENU -> {
                val w = (screenWidth * 0.92f).toInt().coerceAtMost(dpToPx(400f))
                val h = (screenHeight * 0.64f).toInt().coerceIn(dpToPx(440f), dpToPx(540f))
                Pair(w, h)
            }
            FloatingOverlayMode.SOLUTION_DIALOG -> {
                val w = (screenWidth * 0.92f).toInt().coerceAtMost(dpToPx(420f))
                val h = (screenHeight * 0.65f).toInt().coerceIn(dpToPx(380f), dpToPx(580f))
                Pair(w, h)
            }
            FloatingOverlayMode.GRAPH_DIALOG -> {
                val w = (screenWidth * 0.92f).toInt().coerceAtMost(dpToPx(420f))
                val h = (screenHeight * 0.56f).toInt().coerceIn(dpToPx(340f), dpToPx(480f))
                Pair(w, h)
            }
        }
    }

    /**
     * Pure helper computing a strictly bounded gesture exclusion Rect well within Android's
     * 200dp per-edge budget so system Back-Swipe gestures stay completely usable across the screen.
     */
    fun computeBoundedExclusionRect(viewWidth: Int, viewHeight: Int): Rect {
        val maxVerticalPx = dpToPx(190f)
        val rectH = viewHeight.coerceIn(0, maxVerticalPx)
        val rectW = viewWidth.coerceAtLeast(0)
        return Rect(0, 0, rectW, rectH)
    }

    /**
     * Android 10+ (API 29+) System Gesture Exclusion:
     * Prevents OS Edge-Back swipe from firing directly on top of the compact bubble / edge arrow
     * while respecting Android's 200dp vertical exclusion budget cleanly.
     */
    fun updateGestureExclusion(view: View?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && view != null) {
            if (view.isAttachedToWindow && view.width > 0 && view.height > 0) {
                try {
                    val exclusionZone = computeBoundedExclusionRect(view.width, view.height)
                    view.systemGestureExclusionRects = listOf(exclusionZone)
                } catch (e: Exception) {
                    Logger.e("Failed to set gesture exclusion", e, TAG)
                }
            }
        }
    }

    /**
     * Attaches a layout listener so systemGestureExclusionRects is guaranteed to be
     * applied AFTER the first measure/layout pass (when width/height > 0) and on every resize.
     */
    fun attachPersistentGestureExclusion(view: View) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        view.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            updateGestureExclusion(v)
        }
        view.post { updateGestureExclusion(view) }
    }

    fun addViewSafe(view: View, params: WindowManager.LayoutParams): Boolean {
        return try {
            if (!view.isAttachedToWindow) {
                windowManager.addView(view, params)
                view.post { updateGestureExclusion(view) }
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

    fun clampInsideScreen(
        params: WindowManager.LayoutParams,
        viewWidthPx: Int = dpToPx(56f),
        viewHeightPx: Int = dpToPx(56f)
    ) {
        val minX = safeRestingLeftX()
        val maxX = safeRestingRightX(viewWidthPx).coerceAtLeast(minX)
        val minY = (cutoutInsetTop + dpToPx(8f)).coerceAtLeast(0)
        val maxY = (screenHeight - cutoutInsetBottom - viewHeightPx - dpToPx(16f)).coerceAtLeast(minY)

        params.x = params.x.coerceIn(minX, maxX)
        params.y = params.y.coerceIn(minY, maxY)
    }
}
