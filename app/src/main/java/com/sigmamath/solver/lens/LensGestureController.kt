package com.sigmamath.solver.lens

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * LensGestureController: Explicit Finite State Machine (FSM) handling touch events,
 * hover-lens morphing, gesture-safe edge snapping / free-float placement, and subtle idle dimming.
 *
 * Anti-Edge-Back Design:
 * - Never pushes the bubble half-off-screen into Android's edge Back-Swipe strip.
 * - Idle state dims opacity + subtly scales down while remaining 100% inside gesture-safe bounds.
 * - Supports both Safe Edge Snap and Free-Float mode (stays wherever the user drops it).
 */
class LensGestureController(
    private val context: Context,
    private val windowManager: OverlayWindowManager,
    private val serviceScope: CoroutineScope,
    private val callbacks: Callbacks
) {

    enum class BubbleVisualState {
        IDLE_VISIBLE,
        IDLE_DIMMED,
        TOUCH_ARMED,
        DRAGGING_HOVER_LENS,
        LONG_PRESS_TRIGGERED,
        SNAPPING_TO_EDGE
    }

    interface Callbacks {
        fun onBubbleClicked()
        fun onBubbleLongPressed()
        fun onBubbleDragStarted()
        fun onBubbleDragMoved(rawX: Float, rawY: Float)
        fun onBubbleDropped(dropX: Int, dropY: Int, bubbleX: Int, bubbleY: Int)
        fun onTransformToHoverLens(isHover: Boolean, newSizePx: Int)
    }

    var currentState: BubbleVisualState = BubbleVisualState.IDLE_VISIBLE
        private set

    val isDragging: Boolean
        get() = currentState == BubbleVisualState.DRAGGING_HOVER_LENS

    val isDockedToEdge: Boolean
        get() = currentState == BubbleVisualState.IDLE_DIMMED

    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f

    private var idleJob: Job? = null
    private var longPressJob: Job? = null
    private var activePositionAnimator: ValueAnimator? = null

    private var normalSizePx = windowManager.dpToPx(56f)
    private val lensSizePx = windowManager.dpToPx(72f)
    private val touchSlopPx = ViewConfiguration.get(context).scaledTouchSlop.coerceAtLeast(windowManager.dpToPx(6f))

    fun updateNormalSize(sizePx: Int) {
        normalSizePx = sizePx.coerceAtLeast(windowManager.dpToPx(36f))
    }

    private fun cancelActiveAnimations(bubbleView: View?) {
        activePositionAnimator?.cancel()
        activePositionAnimator = null
        bubbleView?.animate()?.cancel()
    }

    fun startIdleTimer(bubbleView: View?, params: WindowManager.LayoutParams?, isOverlayOpen: Boolean) {
        cancelIdleTimer()
        if (isOverlayOpen) return
        idleJob = serviceScope.launch {
            delay(3500L)
            if (!isOverlayOpen && currentState == BubbleVisualState.IDLE_VISIBLE) {
                dimIdleBubbleSafely(bubbleView, params)
            }
        }
    }

    fun cancelIdleTimer() {
        idleJob?.cancel()
        idleJob = null
    }

    fun cancelPendingGestures(bubbleView: View?) {
        cancelIdleTimer()
        longPressJob?.cancel()
        longPressJob = null
        cancelActiveAnimations(bubbleView)
        if (currentState == BubbleVisualState.DRAGGING_HOVER_LENS) {
            callbacks.onTransformToHoverLens(false, normalSizePx)
        }
        currentState = BubbleVisualState.IDLE_VISIBLE
    }

    fun destroy(bubbleView: View?) {
        cancelPendingGestures(bubbleView)
    }

    fun restoreFullBubbleAppearance(bubbleView: View?, params: WindowManager.LayoutParams?) {
        val v = bubbleView ?: return
        val p = params ?: return

        cancelActiveAnimations(v)

        // Ensure bubble is always clamped inside gesture-safe screen margins
        val beforeX = p.x
        val beforeY = p.y
        windowManager.clampInsideScreen(p, normalSizePx, normalSizePx)
        if (p.x != beforeX || p.y != beforeY) {
            windowManager.updateViewLayoutSafe(v, p)
        }

        if (v.alpha < 0.99f || v.scaleX < 0.99f || v.scaleY < 0.99f) {
            v.animate()
                .alpha(1.0f)
                .scaleX(1.0f)
                .scaleY(1.0f)
                .setDuration(140L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        } else {
            v.alpha = 1.0f
            v.scaleX = 1.0f
            v.scaleY = 1.0f
        }

        if (currentState == BubbleVisualState.IDLE_DIMMED || currentState == BubbleVisualState.SNAPPING_TO_EDGE) {
            currentState = BubbleVisualState.IDLE_VISIBLE
        }
    }

    /**
     * Gentle idle dimming that stays 100% inside gesture-safe bounds (never slides off-screen
     * into Android's Back-Swipe trigger strip).
     */
    private fun dimIdleBubbleSafely(bubbleView: View?, params: WindowManager.LayoutParams?) {
        val v = bubbleView ?: return
        val p = params ?: return
        if (currentState != BubbleVisualState.IDLE_VISIBLE) return

        cancelActiveAnimations(v)
        currentState = BubbleVisualState.IDLE_DIMMED

        windowManager.clampInsideScreen(p, normalSizePx, normalSizePx)
        windowManager.updateViewLayoutSafe(v, p)

        v.animate()
            .alpha(0.58f)
            .scaleX(0.90f)
            .scaleY(0.90f)
            .setDuration(260L)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    fun snapBubbleToEdge(
        bubbleView: View?,
        params: WindowManager.LayoutParams?,
        currentX: Int,
        currentY: Int,
        onSnapEnd: (() -> Unit)? = null
    ) {
        val p = params ?: return
        val v = bubbleView ?: return

        cancelActiveAnimations(v)
        v.alpha = 1.0f
        v.scaleX = 1.0f
        v.scaleY = 1.0f

        val minX = windowManager.safeRestingLeftX()
        val maxX = windowManager.safeRestingRightX(normalSizePx).coerceAtLeast(minX)
        val minY = (windowManager.cutoutInsetTop + windowManager.dpToPx(8f)).coerceAtLeast(0)
        val maxY = (windowManager.screenHeight - windowManager.cutoutInsetBottom - normalSizePx - windowManager.dpToPx(16f))
            .coerceAtLeast(minY)
        p.y = currentY.coerceIn(minY, maxY)

        // Free-Float Mode: keep the bubble right where the user dropped it (clamped inside safe bounds)
        if (!windowManager.isEdgeSnapEnabled()) {
            p.x = currentX.coerceIn(minX, maxX)
            currentState = BubbleVisualState.IDLE_VISIBLE
            windowManager.updateViewLayoutSafe(v, p)
            windowManager.saveBubblePosition(p.x, p.y)
            onSnapEnd?.invoke()
            startIdleTimer(v, p, isOverlayOpen = false)
            return
        }

        // Safe Edge-Snap Mode: snap smoothly to gesture-safe left or right resting margin
        currentState = BubbleVisualState.SNAPPING_TO_EDGE
        val isLeft = (currentX + normalSizePx / 2) < windowManager.screenWidth / 2
        val targetX = if (isLeft) minX else maxX

        var wasCancelled = false
        activePositionAnimator = ValueAnimator.ofInt(currentX, targetX).apply {
            duration = 250L
            interpolator = OvershootInterpolator(1.05f)
            addUpdateListener { va ->
                if (currentState != BubbleVisualState.SNAPPING_TO_EDGE) {
                    wasCancelled = true
                    va.cancel()
                    return@addUpdateListener
                }
                p.x = va.animatedValue as Int
                windowManager.updateViewLayoutSafe(v, p)
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: Animator) {
                    wasCancelled = true
                    if (activePositionAnimator === animation) {
                        activePositionAnimator = null
                    }
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (activePositionAnimator === animation) {
                        activePositionAnimator = null
                    }
                    if (!wasCancelled && currentState == BubbleVisualState.SNAPPING_TO_EDGE) {
                        currentState = BubbleVisualState.IDLE_VISIBLE
                        windowManager.saveBubblePosition(targetX, p.y)
                        onSnapEnd?.invoke()
                        startIdleTimer(v, p, isOverlayOpen = false)
                    }
                }
            })
            start()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    fun attachTouchListener(bubbleView: View, params: WindowManager.LayoutParams) {
        bubbleView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    cancelIdleTimer()
                    restoreFullBubbleAppearance(bubbleView, params)
                    currentState = BubbleVisualState.TOUCH_ARMED

                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY

                    longPressJob?.cancel()
                    longPressJob = serviceScope.launch {
                        delay(480L)
                        if (currentState == BubbleVisualState.TOUCH_ARMED) {
                            currentState = BubbleVisualState.LONG_PRESS_TRIGGERED
                            callbacks.onBubbleLongPressed()
                        }
                    }
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (currentState == BubbleVisualState.LONG_PRESS_TRIGGERED ||
                        currentState == BubbleVisualState.IDLE_VISIBLE ||
                        currentState == BubbleVisualState.IDLE_DIMMED ||
                        currentState == BubbleVisualState.SNAPPING_TO_EDGE
                    ) {
                        return@setOnTouchListener true
                    }

                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()

                    if (currentState == BubbleVisualState.TOUCH_ARMED) {
                        if (abs(dx) <= touchSlopPx && abs(dy) <= touchSlopPx) {
                            return@setOnTouchListener true
                        }
                        longPressJob?.cancel()
                        longPressJob = null
                        currentState = BubbleVisualState.DRAGGING_HOVER_LENS
                        callbacks.onBubbleDragStarted()
                        callbacks.onTransformToHoverLens(true, lensSizePx)
                    }

                    if (currentState == BubbleVisualState.DRAGGING_HOVER_LENS) {
                        val minDragX = 0
                        val maxDragX = (windowManager.screenWidth - lensSizePx).coerceAtLeast(0)
                        val minDragY = windowManager.cutoutInsetTop
                        val maxDragY = (windowManager.screenHeight - windowManager.cutoutInsetBottom - lensSizePx / 2)
                            .coerceAtLeast(minDragY)

                        params.x = (initialX + dx).coerceIn(minDragX, maxDragX)
                        params.y = (initialY + dy).coerceIn(minDragY, maxDragY)
                        windowManager.updateViewLayoutSafe(bubbleView, params)
                        callbacks.onBubbleDragMoved(event.rawX, event.rawY)
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    longPressJob?.cancel()
                    longPressJob = null

                    when (currentState) {
                        BubbleVisualState.DRAGGING_HOVER_LENS -> {
                            currentState = BubbleVisualState.IDLE_VISIBLE
                            callbacks.onTransformToHoverLens(false, normalSizePx)
                            val dropX = event.rawX.toInt()
                            val dropY = event.rawY.toInt()
                            callbacks.onBubbleDropped(dropX, dropY, params.x, params.y)
                            windowManager.saveBubblePosition(params.x, params.y)
                        }
                        BubbleVisualState.TOUCH_ARMED -> {
                            currentState = BubbleVisualState.IDLE_VISIBLE
                            callbacks.onBubbleClicked()
                        }
                        BubbleVisualState.LONG_PRESS_TRIGGERED -> {
                            currentState = BubbleVisualState.IDLE_VISIBLE
                        }
                        else -> {
                            currentState = BubbleVisualState.IDLE_VISIBLE
                        }
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    longPressJob?.cancel()
                    longPressJob = null
                    if (currentState == BubbleVisualState.DRAGGING_HOVER_LENS) {
                        callbacks.onTransformToHoverLens(false, normalSizePx)
                    }
                    currentState = BubbleVisualState.IDLE_VISIBLE
                    startIdleTimer(bubbleView, params, isOverlayOpen = false)
                    true
                }

                else -> false
            }
        }
    }
}
