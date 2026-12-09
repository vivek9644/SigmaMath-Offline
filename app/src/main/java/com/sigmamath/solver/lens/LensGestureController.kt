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
 * LensGestureController: Unified Finite State Machine (FSM) driving:
 * 1. Normal Floating Bubble Single Tap (Popup Hub) & Long Press (Quick Capture).
 * 2. Hi Translate-Style Finger-Above Smart Magnifier Mode during Drag.
 * 3. Pill-Coordinated Bubble Auto-Hide ([BubbleVisualState.HIDDEN_FOR_PILL]) and instant Restore on Pill Close.
 * 4. Smart Edge Docking ([BubbleVisualState.DOCKED_EDGE_ARROW]):
 *    - Snaps to nearest screen edge in active visible state, then docks into a compact
 *      Edge Arrow Handle after 3 seconds of inactivity.
 *    - Single Tap on Edge Arrow Handle smoothly restores the active `"Σ"` bubble.
 *    - Direct Drag from Edge Arrow Handle seamlessly launches Smart Magnifier Mode.
 *    - Keeps Android Back-Swipe gestures unblocked via compact bounded gesture exclusion.
 */
class LensGestureController(
    private val context: Context,
    private val windowManager: OverlayWindowManager,
    private val serviceScope: CoroutineScope,
    private val callbacks: Callbacks
) {

    companion object {
        const val AUTO_DOCK_IDLE_DELAY_MS = 3000L
        const val LONG_PRESS_TIMEOUT_MS = 480L
    }

    enum class BubbleVisualState {
        IDLE_VISIBLE,
        IDLE_DIMMED,
        DOCKED_EDGE_ARROW,
        HIDDEN_FOR_PILL,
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
        fun onEdgeDockVisualChanged(
            isDocked: Boolean,
            edge: EdgeDockHandleView.DockEdge,
            newWidthPx: Int,
            newHeightPx: Int
        ) {}
        fun onBubbleRestoredFromDock() {}
    }

    var currentState: BubbleVisualState = BubbleVisualState.IDLE_VISIBLE
        private set

    var dockedEdge: EdgeDockHandleView.DockEdge = EdgeDockHandleView.DockEdge.LEFT
        private set

    val isDragging: Boolean
        get() = currentState == BubbleVisualState.DRAGGING_HOVER_LENS

    val isDockedToEdge: Boolean
        get() = currentState == BubbleVisualState.DOCKED_EDGE_ARROW ||
            currentState == BubbleVisualState.IDLE_DIMMED

    val isHiddenForPill: Boolean
        get() = currentState == BubbleVisualState.HIDDEN_FOR_PILL

    val isMagnifierFlippedBelow: Boolean
        get() = lastMagnifierPos?.isFlippedBelow == true

    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var touchStartedFromDock = false
    private var lastMagnifierPos: OverlayWindowManager.MagnifierPosition? = null

    private var idleJob: Job? = null
    private var longPressJob: Job? = null
    private var activePositionAnimator: ValueAnimator? = null

    private var normalSizePx = windowManager.dpToPx(56f)
    private val lensSizePx = windowManager.dpToPx(72f)
    private val touchSlopPx = ViewConfiguration.get(context).scaledTouchSlop.coerceAtLeast(windowManager.dpToPx(6f))

    fun getLensSizePx(): Int = lensSizePx

    fun getNormalSizePx(): Int = normalSizePx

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
        if (isOverlayOpen || currentState == BubbleVisualState.HIDDEN_FOR_PILL) return
        idleJob = serviceScope.launch {
            delay(AUTO_DOCK_IDLE_DELAY_MS)
            if (!isOverlayOpen && currentState == BubbleVisualState.IDLE_VISIBLE) {
                if (windowManager.isEdgeSnapEnabled()) {
                    dockBubbleToEdgeArrow(bubbleView, params)
                } else {
                    dimIdleBubbleSafely(bubbleView, params)
                }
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
        touchStartedFromDock = false
        lastMagnifierPos = null
        if (currentState == BubbleVisualState.DRAGGING_HOVER_LENS) {
            callbacks.onTransformToHoverLens(false, normalSizePx)
        }
        if (currentState == BubbleVisualState.DOCKED_EDGE_ARROW) {
            callbacks.onEdgeDockVisualChanged(false, dockedEdge, normalSizePx, normalSizePx)
        }
        currentState = BubbleVisualState.IDLE_VISIBLE
    }

    fun destroy(bubbleView: View?) {
        cancelPendingGestures(bubbleView)
    }

    /**
     * Immediately hides the floating bubble when an Answer Pill or Copy/Solve Text Card opens
     * so the screen remains clean and unobstructed.
     */
    fun hideBubbleForPill(bubbleView: View?) {
        cancelIdleTimer()
        longPressJob?.cancel()
        longPressJob = null
        cancelActiveAnimations(bubbleView)
        touchStartedFromDock = false
        if (currentState == BubbleVisualState.DRAGGING_HOVER_LENS) {
            callbacks.onTransformToHoverLens(false, normalSizePx)
        }
        if (currentState == BubbleVisualState.DOCKED_EDGE_ARROW) {
            callbacks.onEdgeDockVisualChanged(false, dockedEdge, normalSizePx, normalSizePx)
        }
        currentState = BubbleVisualState.HIDDEN_FOR_PILL
        bubbleView?.visibility = View.GONE
    }

    /**
     * Restores the floating bubble into its active visible state at the nearest safe edge
     * immediately after the Answer/Text Pill closes, then schedules the 3-second auto-dock timer.
     */
    fun restoreBubbleAfterPill(
        bubbleView: View?,
        params: WindowManager.LayoutParams?,
        isHubOpen: Boolean = false
    ) {
        val v = bubbleView ?: return
        val p = params ?: return
        if (currentState != BubbleVisualState.HIDDEN_FOR_PILL && v.visibility == View.VISIBLE) {
            return
        }

        cancelActiveAnimations(v)
        p.width = normalSizePx
        p.height = normalSizePx
        v.layoutParams?.width = normalSizePx
        v.layoutParams?.height = normalSizePx
        callbacks.onEdgeDockVisualChanged(false, dockedEdge, normalSizePx, normalSizePx)

        val isLeft = (p.x + normalSizePx / 2) < windowManager.screenWidth / 2
        dockedEdge = if (isLeft) EdgeDockHandleView.DockEdge.LEFT else EdgeDockHandleView.DockEdge.RIGHT
        if (windowManager.isEdgeSnapEnabled()) {
            p.x = if (isLeft) windowManager.safeRestingLeftX() else windowManager.safeRestingRightX(normalSizePx)
        }
        windowManager.clampInsideScreen(p, normalSizePx, normalSizePx)
        windowManager.updateViewLayoutSafe(v, p)

        v.visibility = View.VISIBLE
        v.alpha = 0.25f
        v.scaleX = 0.85f
        v.scaleY = 0.85f
        v.animate()
            .alpha(1.0f)
            .scaleX(1.0f)
            .scaleY(1.0f)
            .setDuration(180L)
            .setInterpolator(OvershootInterpolator(1.08f))
            .start()

        currentState = BubbleVisualState.IDLE_VISIBLE
        if (!isHubOpen) {
            startIdleTimer(v, p, isOverlayOpen = false)
        }
    }

    /**
     * Tucks the bubble neatly into the nearest screen edge as a compact Edge Arrow Handle.
     */
    fun dockBubbleToEdgeArrow(bubbleView: View?, params: WindowManager.LayoutParams?) {
        val v = bubbleView ?: return
        val p = params ?: return
        if (currentState != BubbleVisualState.IDLE_VISIBLE &&
            currentState != BubbleVisualState.SNAPPING_TO_EDGE
        ) {
            return
        }

        cancelActiveAnimations(v)
        val isLeft = (p.x + normalSizePx / 2) < windowManager.screenWidth / 2
        dockedEdge = if (isLeft) EdgeDockHandleView.DockEdge.LEFT else EdgeDockHandleView.DockEdge.RIGHT

        val dockW = windowManager.dockHandleTouchWidthPx()
        val dockH = windowManager.dockHandleHeightPx()
        val targetX = if (isLeft) windowManager.dockHandleLeftX() else windowManager.dockHandleRightX()
        val minY = (windowManager.cutoutInsetTop + windowManager.dpToPx(8f)).coerceAtLeast(0)
        val maxY = (windowManager.screenHeight - windowManager.cutoutInsetBottom - dockH - windowManager.dpToPx(16f))
            .coerceAtLeast(minY)

        currentState = BubbleVisualState.DOCKED_EDGE_ARROW
        p.width = dockW
        p.height = dockH
        p.x = targetX
        p.y = p.y.coerceIn(minY, maxY)
        v.layoutParams?.width = dockW
        v.layoutParams?.height = dockH
        callbacks.onEdgeDockVisualChanged(true, dockedEdge, dockW, dockH)
        windowManager.updateViewLayoutSafe(v, p)

        v.alpha = 0.88f
        v.scaleX = 1.0f
        v.scaleY = 1.0f
    }

    /**
     * Restores the active `"Σ"` floating bubble from its docked Edge Arrow Handle (or dimmed state).
     */
    fun restoreFullBubbleAppearance(bubbleView: View?, params: WindowManager.LayoutParams?) {
        val v = bubbleView ?: return
        val p = params ?: return

        val wasDocked = currentState == BubbleVisualState.DOCKED_EDGE_ARROW
        cancelActiveAnimations(v)

        if (wasDocked) {
            p.width = normalSizePx
            p.height = normalSizePx
            v.layoutParams?.width = normalSizePx
            v.layoutParams?.height = normalSizePx
            p.x = if (dockedEdge == EdgeDockHandleView.DockEdge.LEFT) {
                windowManager.safeRestingLeftX()
            } else {
                windowManager.safeRestingRightX(normalSizePx)
            }
            callbacks.onEdgeDockVisualChanged(false, dockedEdge, normalSizePx, normalSizePx)
        }

        // Ensure bubble is always clamped inside gesture-safe screen margins
        val beforeX = p.x
        val beforeY = p.y
        windowManager.clampInsideScreen(p, normalSizePx, normalSizePx)
        if (wasDocked || p.x != beforeX || p.y != beforeY) {
            windowManager.updateViewLayoutSafe(v, p)
        }

        v.visibility = View.VISIBLE
        if (v.alpha < 0.99f || v.scaleX < 0.99f || v.scaleY < 0.99f || wasDocked) {
            v.animate()
                .alpha(1.0f)
                .scaleX(1.0f)
                .scaleY(1.0f)
                .setDuration(150L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        } else {
            v.alpha = 1.0f
            v.scaleX = 1.0f
            v.scaleY = 1.0f
        }

        if (currentState == BubbleVisualState.IDLE_DIMMED ||
            currentState == BubbleVisualState.DOCKED_EDGE_ARROW ||
            currentState == BubbleVisualState.SNAPPING_TO_EDGE ||
            currentState == BubbleVisualState.HIDDEN_FOR_PILL
        ) {
            currentState = BubbleVisualState.IDLE_VISIBLE
            if (wasDocked) {
                callbacks.onBubbleRestoredFromDock()
            }
        }
    }

    /**
     * Gentle idle dimming used only when the user explicitly selects Free-Float mode (Edge Snap off).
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
        startAutoDockTimer: Boolean = true,
        onSnapEnd: (() -> Unit)? = null
    ) {
        val p = params ?: return
        val v = bubbleView ?: return

        cancelActiveAnimations(v)
        p.width = normalSizePx
        p.height = normalSizePx
        v.layoutParams?.width = normalSizePx
        v.layoutParams?.height = normalSizePx
        callbacks.onEdgeDockVisualChanged(false, dockedEdge, normalSizePx, normalSizePx)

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
            if (startAutoDockTimer && currentState == BubbleVisualState.IDLE_VISIBLE) {
                startIdleTimer(v, p, isOverlayOpen = false)
            }
            return
        }

        // Safe Edge-Snap Mode: snap smoothly to nearest gesture-safe edge, then auto-dock after 3s
        currentState = BubbleVisualState.SNAPPING_TO_EDGE
        val isLeft = (currentX + normalSizePx / 2) < windowManager.screenWidth / 2
        dockedEdge = if (isLeft) EdgeDockHandleView.DockEdge.LEFT else EdgeDockHandleView.DockEdge.RIGHT
        val targetX = if (isLeft) minX else maxX

        var wasCancelled = false
        activePositionAnimator = ValueAnimator.ofInt(currentX, targetX).apply {
            duration = 240L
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
                        if (startAutoDockTimer && currentState == BubbleVisualState.IDLE_VISIBLE) {
                            startIdleTimer(v, p, isOverlayOpen = false)
                        }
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
                    val wasDockedArrow = currentState == BubbleVisualState.DOCKED_EDGE_ARROW
                    touchStartedFromDock = wasDockedArrow
                    if (!wasDockedArrow) {
                        restoreFullBubbleAppearance(bubbleView, params)
                    } else {
                        cancelActiveAnimations(bubbleView)
                    }
                    currentState = BubbleVisualState.TOUCH_ARMED

                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    lastMagnifierPos = null

                    longPressJob?.cancel()
                    if (!wasDockedArrow) {
                        longPressJob = serviceScope.launch {
                            delay(LONG_PRESS_TIMEOUT_MS)
                            if (currentState == BubbleVisualState.TOUCH_ARMED) {
                                currentState = BubbleVisualState.LONG_PRESS_TRIGGERED
                                callbacks.onBubbleLongPressed()
                            }
                        }
                    }
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (currentState == BubbleVisualState.LONG_PRESS_TRIGGERED ||
                        currentState == BubbleVisualState.IDLE_VISIBLE ||
                        currentState == BubbleVisualState.IDLE_DIMMED ||
                        currentState == BubbleVisualState.DOCKED_EDGE_ARROW ||
                        currentState == BubbleVisualState.HIDDEN_FOR_PILL ||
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
                        if (touchStartedFromDock) {
                            // Seamless Direct-Drag from Edge Arrow Handle -> straight into Smart Magnifier!
                            callbacks.onEdgeDockVisualChanged(false, dockedEdge, lensSizePx, lensSizePx)
                            touchStartedFromDock = false
                        }
                        currentState = BubbleVisualState.DRAGGING_HOVER_LENS
                        callbacks.onBubbleDragStarted()
                        callbacks.onTransformToHoverLens(true, lensSizePx)
                    }

                    if (currentState == BubbleVisualState.DRAGGING_HOVER_LENS) {
                        val magPos = windowManager.computeMagnifierPosition(
                            fingerRawX = event.rawX,
                            fingerRawY = event.rawY,
                            lensSizePx = lensSizePx
                        )
                        lastMagnifierPos = magPos
                        params.x = magPos.windowX
                        params.y = magPos.windowY
                        windowManager.updateViewLayoutSafe(bubbleView, params)
                        callbacks.onBubbleDragMoved(
                            magPos.aimCenterX.toFloat(),
                            magPos.aimCenterY.toFloat()
                        )
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    longPressJob?.cancel()
                    longPressJob = null

                    when (currentState) {
                        BubbleVisualState.DRAGGING_HOVER_LENS -> {
                            currentState = BubbleVisualState.IDLE_VISIBLE
                            val finalMag = lastMagnifierPos ?: windowManager.computeMagnifierPosition(
                                fingerRawX = event.rawX,
                                fingerRawY = event.rawY,
                                lensSizePx = lensSizePx
                            )
                            lastMagnifierPos = null
                            // Place bubble smoothly near release coordinates before snap/dock
                            val releaseBubbleX = (event.rawX.toInt() - normalSizePx / 2)
                                .coerceIn(0, (windowManager.screenWidth - normalSizePx).coerceAtLeast(0))
                            val releaseBubbleY = (event.rawY.toInt() - normalSizePx / 2)
                                .coerceIn(
                                    windowManager.cutoutInsetTop,
                                    (windowManager.screenHeight - windowManager.cutoutInsetBottom - normalSizePx)
                                        .coerceAtLeast(windowManager.cutoutInsetTop)
                                )
                            params.x = releaseBubbleX
                            params.y = releaseBubbleY
                            callbacks.onTransformToHoverLens(false, normalSizePx)
                            callbacks.onBubbleDropped(
                                dropX = finalMag.aimCenterX,
                                dropY = finalMag.aimCenterY,
                                bubbleX = releaseBubbleX,
                                bubbleY = releaseBubbleY
                            )
                        }
                        BubbleVisualState.TOUCH_ARMED -> {
                            if (touchStartedFromDock) {
                                // Single Tap on Docked Edge Arrow Handle -> restore full active bubble!
                                touchStartedFromDock = false
                                currentState = BubbleVisualState.DOCKED_EDGE_ARROW
                                restoreFullBubbleAppearance(bubbleView, params)
                                startIdleTimer(bubbleView, params, isOverlayOpen = false)
                            } else {
                                currentState = BubbleVisualState.IDLE_VISIBLE
                                callbacks.onBubbleClicked()
                            }
                        }
                        BubbleVisualState.LONG_PRESS_TRIGGERED -> {
                            currentState = BubbleVisualState.IDLE_VISIBLE
                            startIdleTimer(bubbleView, params, isOverlayOpen = false)
                        }
                        else -> {
                            touchStartedFromDock = false
                            currentState = BubbleVisualState.IDLE_VISIBLE
                        }
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    longPressJob?.cancel()
                    longPressJob = null
                    lastMagnifierPos = null
                    if (currentState == BubbleVisualState.DRAGGING_HOVER_LENS) {
                        callbacks.onTransformToHoverLens(false, normalSizePx)
                    }
                    if (touchStartedFromDock) {
                        touchStartedFromDock = false
                        currentState = BubbleVisualState.IDLE_VISIBLE
                        dockBubbleToEdgeArrow(bubbleView, params)
                    } else {
                        currentState = BubbleVisualState.IDLE_VISIBLE
                        startIdleTimer(bubbleView, params, isOverlayOpen = false)
                    }
                    true
                }

                else -> false
            }
        }
    }
}
