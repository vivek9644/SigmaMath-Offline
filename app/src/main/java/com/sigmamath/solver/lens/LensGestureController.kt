package com.sigmamath.solver.lens

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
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
 * hover-lens morphing, tracked edge-docking/snapping animations, idle dimming, and haptics.
 */
class LensGestureController(
    private val context: Context,
    private val windowManager: OverlayWindowManager,
    private val serviceScope: CoroutineScope,
    private val callbacks: Callbacks
) {

    enum class BubbleVisualState {
        IDLE_VISIBLE,
        EDGE_DOCKED,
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
        get() = currentState == BubbleVisualState.EDGE_DOCKED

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

    fun triggerHaptic(type: Int = 0) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator?.vibrate(
                    VibrationEffect.createPredefined(
                        if (type == 1) VibrationEffect.EFFECT_HEAVY_CLICK else VibrationEffect.EFFECT_TICK
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(
                        VibrationEffect.createOneShot(
                            if (type == 1) 40 else 20,
                            VibrationEffect.DEFAULT_AMPLITUDE
                        )
                    )
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(25)
                }
            }
        } catch (_: Exception) {}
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
                dockBubbleIntoEdgeTab(bubbleView, params)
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

        // Always stop any running dock/snap animator so it cannot overwrite p.x or alpha mid-touch.
        cancelActiveAnimations(v)

        val wasDockedOrOffEdge = currentState == BubbleVisualState.EDGE_DOCKED ||
            p.x < windowManager.cutoutInsetLeft ||
            p.x > (windowManager.screenWidth - windowManager.cutoutInsetRight - normalSizePx)

        if (wasDockedOrOffEdge) {
            val isLeft = (p.x + normalSizePx / 2) < windowManager.screenWidth / 2
            val restoreX = if (isLeft) {
                windowManager.cutoutInsetLeft + windowManager.dpToPx(8f)
            } else {
                (windowManager.screenWidth - windowManager.cutoutInsetRight - normalSizePx - windowManager.dpToPx(8f))
                    .coerceAtLeast(windowManager.cutoutInsetLeft)
            }
            p.x = restoreX
            windowManager.updateViewLayoutSafe(v, p)
        }

        if (v.alpha < 0.99f) {
            v.animate()
                .alpha(1.0f)
                .setDuration(150L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        } else {
            v.alpha = 1.0f
        }

        if (currentState == BubbleVisualState.EDGE_DOCKED || currentState == BubbleVisualState.SNAPPING_TO_EDGE) {
            currentState = BubbleVisualState.IDLE_VISIBLE
        }
    }

    private fun dockBubbleIntoEdgeTab(bubbleView: View?, params: WindowManager.LayoutParams?) {
        val p = params ?: return
        val v = bubbleView ?: return
        if (currentState != BubbleVisualState.IDLE_VISIBLE) return

        cancelActiveAnimations(v)
        currentState = BubbleVisualState.EDGE_DOCKED

        val isLeft = (p.x + normalSizePx / 2) < windowManager.screenWidth / 2
        val peekWidth = (normalSizePx * 0.42f).toInt().coerceAtLeast(windowManager.dpToPx(22f))
        val dockTargetX = if (isLeft) {
            windowManager.cutoutInsetLeft - (normalSizePx - peekWidth)
        } else {
            windowManager.screenWidth - windowManager.cutoutInsetRight - peekWidth
        }

        activePositionAnimator = ValueAnimator.ofInt(p.x, dockTargetX).apply {
            duration = 300L
            interpolator = DecelerateInterpolator()
            addUpdateListener { va ->
                if (currentState != BubbleVisualState.EDGE_DOCKED) {
                    va.cancel()
                    return@addUpdateListener
                }
                p.x = va.animatedValue as Int
                windowManager.updateViewLayoutSafe(v, p)
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (activePositionAnimator === animation) {
                        activePositionAnimator = null
                    }
                }
            })
            start()
        }
        v.animate().alpha(0.45f).setDuration(300L).start()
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
        currentState = BubbleVisualState.SNAPPING_TO_EDGE
        v.alpha = 1.0f

        val isLeft = (currentX + normalSizePx / 2) < windowManager.screenWidth / 2
        val targetX = if (isLeft) {
            windowManager.cutoutInsetLeft + windowManager.dpToPx(6f)
        } else {
            (windowManager.screenWidth - windowManager.cutoutInsetRight - normalSizePx - windowManager.dpToPx(6f))
                .coerceAtLeast(windowManager.cutoutInsetLeft)
        }
        val minY = (windowManager.cutoutInsetTop + windowManager.dpToPx(8f)).coerceAtLeast(0)
        val maxY = (windowManager.screenHeight - windowManager.cutoutInsetBottom - normalSizePx - windowManager.dpToPx(16f))
            .coerceAtLeast(minY)
        p.y = currentY.coerceIn(minY, maxY)

        var wasCancelled = false
        activePositionAnimator = ValueAnimator.ofInt(currentX, targetX).apply {
            duration = 260L
            interpolator = OvershootInterpolator(1.15f)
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
                    triggerHaptic(0)

                    longPressJob?.cancel()
                    longPressJob = serviceScope.launch {
                        delay(480L)
                        if (currentState == BubbleVisualState.TOUCH_ARMED) {
                            currentState = BubbleVisualState.LONG_PRESS_TRIGGERED
                            triggerHaptic(1)
                            callbacks.onBubbleLongPressed()
                        }
                    }
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    // Ignore movement once long-press capture has triggered or if touch is not armed.
                    if (currentState == BubbleVisualState.LONG_PRESS_TRIGGERED ||
                        currentState == BubbleVisualState.IDLE_VISIBLE ||
                        currentState == BubbleVisualState.EDGE_DOCKED ||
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
                        val minDragX = -lensSizePx / 4
                        val maxDragX = (windowManager.screenWidth - (lensSizePx * 3) / 4).coerceAtLeast(minDragX)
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
                            // Long press already launched CAPTURE; simply reset state cleanly.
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
