package com.sigmamath.solver.lens

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import androidx.core.animation.doOnEnd
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * LensGestureController: Handles touch events, dragging, magnifying lens mode transformation,
 * edge docking animations, idle dimming, and precision haptic feedback.
 */
class LensGestureController(
    private val context: Context,
    private val windowManager: OverlayWindowManager,
    private val serviceScope: CoroutineScope,
    private val callbacks: Callbacks
) {

    interface Callbacks {
        fun onBubbleClicked()
        fun onBubbleLongPressed()
        fun onBubbleDragStarted()
        fun onBubbleDragMoved(rawX: Float, rawY: Float)
        fun onBubbleDropped(dropX: Int, dropY: Int, bubbleX: Int, bubbleY: Int)
        fun onTransformToHoverLens(isHover: Boolean, newSizePx: Int)
    }

    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    var isDragging = false
        private set
    var isDockedToEdge = false
        private set

    private var idleJob: Job? = null
    private var longPressJob: Job? = null
    private var isLongPressed = false
    private var normalSizePx = windowManager.dpToPx(56f)
    private var lensSizePx = windowManager.dpToPx(72f)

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
                    vibrator?.vibrate(VibrationEffect.createOneShot(if (type == 1) 40 else 20, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(25)
                }
            }
        } catch (_: Exception) {}
    }

    fun startIdleTimer(bubbleView: View?, params: WindowManager.LayoutParams?, isOverlayOpen: Boolean) {
        cancelIdleTimer()
        idleJob = serviceScope.launch {
            delay(3500)
            if (!isOverlayOpen && !isDragging) {
                dockBubbleIntoEdgeTab(bubbleView, params)
            }
        }
    }

    fun cancelIdleTimer() {
        idleJob?.cancel()
        idleJob = null
    }

    fun restoreFullBubbleAppearance(bubbleView: View?, params: WindowManager.LayoutParams?) {
        if (!isDockedToEdge) return
        isDockedToEdge = false
        val p = params ?: return
        val v = bubbleView ?: return

        val isLeft = p.x < windowManager.screenWidth / 2
        val restoreX = if (isLeft) {
            windowManager.cutoutInsetLeft + windowManager.dpToPx(8f)
        } else {
            windowManager.screenWidth - windowManager.cutoutInsetRight - windowManager.dpToPx(66f)
        }

        p.x = restoreX
        windowManager.updateViewLayoutSafe(v, p)
        v.animate().alpha(1.0f).setDuration(200).start()
    }

    private fun dockBubbleIntoEdgeTab(bubbleView: View?, params: WindowManager.LayoutParams?) {
        val p = params ?: return
        val v = bubbleView ?: return
        isDockedToEdge = true

        val isLeft = p.x < windowManager.screenWidth / 2
        val dockTargetX = if (isLeft) {
            windowManager.cutoutInsetLeft - windowManager.dpToPx(34f)
        } else {
            windowManager.screenWidth - windowManager.cutoutInsetRight - windowManager.dpToPx(24f)
        }

        val animator = ValueAnimator.ofInt(p.x, dockTargetX).apply {
            duration = 300
            interpolator = DecelerateInterpolator()
            addUpdateListener { va ->
                p.x = va.animatedValue as Int
                windowManager.updateViewLayoutSafe(v, p)
            }
        }
        animator.start()
        v.animate().alpha(0.45f).setDuration(300).start()
    }

    fun snapBubbleToEdge(
        bubbleView: View?,
        params: WindowManager.LayoutParams?,
        currentX: Int,
        currentY: Int,
        onSnapEnd: (() -> Unit)? = null
    ) {
        val isLeft = currentX < windowManager.screenWidth / 2
        val targetX = if (isLeft) {
            windowManager.cutoutInsetLeft + windowManager.dpToPx(6f)
        } else {
            windowManager.screenWidth - windowManager.cutoutInsetRight - windowManager.dpToPx(64f)
        }
        val p = params ?: return
        val v = bubbleView ?: return

        val animator = ValueAnimator.ofInt(currentX, targetX).apply {
            duration = 260
            interpolator = OvershootInterpolator(1.2f)
            addUpdateListener { va ->
                p.x = va.animatedValue as Int
                windowManager.updateViewLayoutSafe(v, p)
            }
            doOnEnd {
                windowManager.saveBubblePosition(targetX, p.y)
                onSnapEnd?.invoke()
            }
        }
        animator.start()
        startIdleTimer(bubbleView, params, isOverlayOpen = false)
    }

    @SuppressLint("ClickableViewAccessibility")
    fun attachTouchListener(bubbleView: View, params: WindowManager.LayoutParams) {
        bubbleView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    cancelIdleTimer()
                    restoreFullBubbleAppearance(bubbleView, params)
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    isLongPressed = false
                    triggerHaptic(0)

                    longPressJob?.cancel()
                    longPressJob = serviceScope.launch {
                        delay(480)
                        if (!isDragging) {
                            isLongPressed = true
                            triggerHaptic(1)
                            callbacks.onBubbleLongPressed()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()

                    if (abs(dx) > 12 || abs(dy) > 12) {
                        longPressJob?.cancel()
                        longPressJob = null
                        if (!isDragging) {
                            isDragging = true
                            callbacks.onBubbleDragStarted()
                            callbacks.onTransformToHoverLens(true, lensSizePx)
                        }
                    }

                    params.x = initialX + dx
                    params.y = initialY + dy
                    windowManager.updateViewLayoutSafe(bubbleView, params)

                    if (isDragging) {
                        callbacks.onBubbleDragMoved(event.rawX, event.rawY)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    longPressJob?.cancel()
                    longPressJob = null
                    callbacks.onTransformToHoverLens(false, normalSizePx)

                    if (!isDragging) {
                        if (!isLongPressed) {
                            callbacks.onBubbleClicked()
                        }
                    } else {
                        val dropX = event.rawX.toInt()
                        val dropY = event.rawY.toInt()
                        callbacks.onBubbleDropped(dropX, dropY, params.x, params.y)
                    }
                    windowManager.saveBubblePosition(params.x, params.y)
                    isDragging = false
                    isLongPressed = false
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    longPressJob?.cancel()
                    longPressJob = null
                    callbacks.onTransformToHoverLens(false, normalSizePx)
                    isDragging = false
                    isLongPressed = false
                    true
                }
                else -> false
            }
        }
    }
}
