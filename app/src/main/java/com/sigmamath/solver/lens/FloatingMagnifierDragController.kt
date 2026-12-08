package com.sigmamath.solver.lens

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.Toast
import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.domain.usecase.SolveMathUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot

/**
 * Manages Hi Translate-style Magnifier drag interactions:
 * - FloatingDragHudTooltipView positioning & lifecycle
 * - 60fps throttled Accessibility context scanning
 * - 520ms Dwell-to-Preview cropped OCR for PDFs / images
 * - Drop resolution into Mini Answer Pill or Text Preview Pill
 */
internal class FloatingMagnifierDragController(
    private val context: Context,
    private val overlayWindowManager: OverlayWindowManager,
    private val stateCoordinator: OverlayStateCoordinator,
    private val shieldController: SensitiveAppShieldController,
    private val serviceScope: CoroutineScope,
    private val isActiveAllowed: () -> Boolean,
    private val isDraggingProvider: () -> Boolean,
    private val bubbleViewProvider: () -> View?,
    private val hoverLensViewProvider: () -> HoverLensView?,
    private val onPrepareBubbleRestingEdge: (Int, Int) -> Unit,
    private val onPresentMathPill: (String) -> Unit,
    private val onPresentTextPill: (String, TextRecognitionScope) -> Unit,
    private val onSnapBubbleToEdge: (Int, Int) -> Unit,
    private val onHideMiniPillForDrag: () -> Unit,
    private val nextOcrEpoch: () -> Long,
    private val currentOcrEpoch: () -> Long
) {
    private val frameDiffEngine = InputIntelligenceManager.FrameDiffEngine()
    private val throttlingCoordinator = InputIntelligenceManager.ThrottlingCoordinator(500L)

    private var dragHudTooltipView: FloatingDragHudTooltipView? = null
    private var isDragHudHiding = false
    var lastHoverDetectedText: String? = null
        private set
    private var lastHoverDetectedContext: ContextTextDetectionResult? = null
    private var lastHoverFromOcr: Boolean = false
    private var lastHoverOcrX: Float = -1f
    private var lastHoverOcrY: Float = -1f
    private var lastDragScanTimestampMs: Long = 0L
    private var lastDragScanX: Float = -1f
    private var lastDragScanY: Float = -1f
    private var dwellAnchorX: Float = -1f
    private var dwellAnchorY: Float = -1f
    private var lastDwellOcrTimestampMs: Long = 0L
    private var hoverDwellOcrJob: Job? = null

    fun cancelHoverDwellOcr() {
        hoverDwellOcrJob?.cancel()
        hoverDwellOcrJob = null
    }

    fun resetMemoryBuffers() {
        frameDiffEngine.reset()
    }

    fun showDragHudTooltip(x: Int, y: Int) {
        val isHi = stateCoordinator.getLanguage() == "hi"
        val existing = dragHudTooltipView
        isDragHudHiding = false
        if (existing == null) {
            val hud = FloatingDragHudTooltipView(context).apply { setLanguage(isHi) }
            dragHudTooltipView = hud
            val params = overlayWindowManager.createHudLayoutParams(x, y)
            overlayWindowManager.addViewSafe(hud, params)
            hud.show()
        } else {
            existing.setLanguage(isHi)
            if (!existing.isAttachedToWindow) {
                overlayWindowManager.addViewSafe(existing, overlayWindowManager.createHudLayoutParams(x, y))
            } else {
                overlayWindowManager.updateHudPosition(existing, x, y)
            }
            existing.show()
        }
    }

    private fun updateDragHudContext(
        text: String?,
        scope: TextRecognitionScope?,
        previewAnswer: String?,
        x: Int,
        y: Int
    ) {
        if (dragHudTooltipView == null || isDragHudHiding) {
            showDragHudTooltip(x, y)
        } else {
            overlayWindowManager.updateHudPosition(dragHudTooltipView, x, y)
        }
        dragHudTooltipView?.updateDetectedContext(text, scope, previewAnswer)
    }

    fun hideDragHudTooltip() {
        val hud = dragHudTooltipView ?: return
        if (isDragHudHiding) return
        isDragHudHiding = true
        hud.hide {
            if (isDragHudHiding && dragHudTooltipView === hud) {
                overlayWindowManager.removeViewSafe(hud)
                dragHudTooltipView = null
                isDragHudHiding = false
            }
        }
    }

    fun forceRemoveDragHudTooltip() {
        cancelHoverDwellOcr()
        isDragHudHiding = false
        dragHudTooltipView?.let { hud ->
            hud.cancelImmediate()
            overlayWindowManager.removeViewSafe(hud)
        }
        dragHudTooltipView = null
    }

    fun onDragStarted() {
        cancelHoverDwellOcr()
        onHideMiniPillForDrag()
        lastHoverDetectedText = null
        lastHoverDetectedContext = null
        lastHoverFromOcr = false
        lastHoverOcrX = -1f
        lastHoverOcrY = -1f
        lastDragScanTimestampMs = 0L
        lastDragScanX = -1f
        lastDragScanY = -1f
        dwellAnchorX = -1f
        dwellAnchorY = -1f
        val p = overlayWindowManager.bubbleParams
        if (p != null) {
            showDragHudTooltip(p.x + p.width / 2, p.y + p.height / 2)
        }
    }

    private fun computeInstantPreviewAnswer(candidate: String): String? {
        return try {
            stateCoordinator.syncMathEngineNow()
            val norm = EquationNormalizer.normalize(candidate).ifBlank { candidate }
            val sol = SmartMathEngine.solveOrNull(norm, stateCoordinator.getLanguage())
            if (sol != null &&
                !SmartMathEngine.isOfflineLimited(sol) &&
                SolveMathUseCase.isMathematicallyValid(sol, norm)
            ) {
                sol.finalAnswer.takeIf { it.isNotBlank() }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun scheduleHoverDwellOcrPreview(targetX: Float, targetY: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val acc = SmartLensAccessibilityService.instance ?: return
        if (!isActiveAllowed()) return

        val edgeBand = overlayWindowManager.dpToPx(48f)
        val isNearEdge = targetX <= overlayWindowManager.cutoutInsetLeft + edgeBand ||
            targetX >= overlayWindowManager.screenWidth - overlayWindowManager.cutoutInsetRight - edgeBand
        if (isNearEdge) {
            cancelHoverDwellOcr()
            return
        }

        val dwellSlopPx = overlayWindowManager.dpToPx(24f).toFloat()
        if (lastHoverFromOcr && lastHoverDetectedContext != null) {
            val distFromLocked = hypot((targetX - lastHoverOcrX).toDouble(), (targetY - lastHoverOcrY).toDouble())
            if (distFromLocked <= dwellSlopPx) {
                overlayWindowManager.updateHudPosition(dragHudTooltipView, targetX.toInt(), targetY.toInt())
                return
            }
        }

        val movedSinceAnchor = dwellAnchorX < 0f ||
            hypot((targetX - dwellAnchorX).toDouble(), (targetY - dwellAnchorY).toDouble()) > dwellSlopPx
        if (!movedSinceAnchor && hoverDwellOcrJob?.isActive == true) {
            return
        }

        dwellAnchorX = targetX
        dwellAnchorY = targetY
        cancelHoverDwellOcr()

        val myEpoch = nextOcrEpoch()
        hoverDwellOcrJob = serviceScope.launch(Dispatchers.Main) {
            delay(520L)
            if (currentOcrEpoch() != myEpoch || !isDraggingProvider() || !isActiveAllowed()) return@launch
            val now = SystemClock.elapsedRealtime()
            val remainingCooldown = 1200L - (now - lastDwellOcrTimestampMs)
            if (remainingCooldown > 0L) delay(remainingCooldown)
            if (currentOcrEpoch() != myEpoch || !isDraggingProvider() || !isActiveAllowed()) return@launch

            lastDwellOcrTimestampMs = SystemClock.elapsedRealtime()
            dragHudTooltipView?.showScanningOcrState()

            val screenW = overlayWindowManager.screenWidth
            val screenH = overlayWindowManager.screenHeight
            val isLandscape = screenW > screenH
            val boxW = if (isLandscape) overlayWindowManager.dpToPx(380f).coerceAtMost(screenW - 32) else overlayWindowManager.dpToPx(310f).coerceAtMost(screenW - 24)
            val boxH = if (isLandscape) overlayWindowManager.dpToPx(140f).coerceAtMost(screenH - 40) else overlayWindowManager.dpToPx(150f).coerceAtMost(screenH - 80)

            val bubble = bubbleViewProvider()
            val prevBubbleVis = bubble?.visibility ?: View.VISIBLE
            val prevHudVis = dragHudTooltipView?.visibility ?: View.VISIBLE
            bubble?.visibility = View.INVISIBLE
            dragHudTooltipView?.visibility = View.INVISIBLE
            shieldController.awaitCleanCompositorFrames(frameCount = 1)

            if (currentOcrEpoch() != myEpoch || !isDraggingProvider() || !isActiveAllowed()) {
                if (isActiveAllowed()) {
                    bubble?.visibility = prevBubbleVis
                    dragHudTooltipView?.visibility = prevHudVis
                }
                return@launch
            }

            acc.extractContextWithOcrAtPosition(
                screenX = targetX.toInt(),
                screenY = targetY.toInt(),
                boxWidthPx = boxW,
                boxHeightPx = boxH,
                onBitmapCaptured = {
                    serviceScope.launch(Dispatchers.Main) {
                        if (isActiveAllowed()) {
                            bubbleViewProvider()?.visibility = View.VISIBLE
                            if (isDraggingProvider()) dragHudTooltipView?.visibility = View.VISIBLE
                        }
                    }
                },
                onResult = { ocrContext, croppedBitmap ->
                    try {
                        val previewAns = if (ocrContext != null && ocrContext.isMath) {
                            computeInstantPreviewAnswer(ocrContext.text)
                        } else null
                        serviceScope.launch(Dispatchers.Main) {
                            if (currentOcrEpoch() != myEpoch || !isDraggingProvider() || !isActiveAllowed()) return@launch
                            if (ocrContext != null && ocrContext.text.isNotBlank()) {
                                lastHoverDetectedContext = ocrContext
                                lastHoverDetectedText = ocrContext.text
                                lastHoverFromOcr = true
                                lastHoverOcrX = targetX
                                lastHoverOcrY = targetY
                                updateDragHudContext(ocrContext.text, ocrContext.scope, previewAns, targetX.toInt(), targetY.toInt())
                                hoverLensViewProvider()?.setLockState(
                                    if (ocrContext.isMath) HoverLensView.LensLockState.MATH_LOCKED
                                    else HoverLensView.LensLockState.TEXT_LOCKED
                                )
                            } else {
                                updateDragHudContext(null, null, null, targetX.toInt(), targetY.toInt())
                                hoverLensViewProvider()?.setLockState(HoverLensView.LensLockState.SEARCHING)
                            }
                        }
                    } finally {
                        try {
                            if (croppedBitmap != null && !croppedBitmap.isRecycled) croppedBitmap.recycle()
                        } catch (_: Exception) {}
                    }
                }
            )
        }
    }

    fun onDragMoved(rawX: Float, rawY: Float) {
        if (dragHudTooltipView != null && !isDragHudHiding) {
            overlayWindowManager.updateHudPosition(dragHudTooltipView, rawX.toInt(), rawY.toInt())
        }

        val nowMs = SystemClock.elapsedRealtime()
        val movedDist = if (lastDragScanX < 0f) Double.MAX_VALUE
        else hypot((rawX - lastDragScanX).toDouble(), (rawY - lastDragScanY).toDouble())
        if (nowMs - lastDragScanTimestampMs < 55L && movedDist < 12.0 && lastHoverDetectedContext != null) {
            return
        }
        lastDragScanTimestampMs = nowMs
        lastDragScanX = rawX
        lastDragScanY = rawY

        val contextResult = SmartLensAccessibilityService.instance?.scanContextNearPoint(rawX, rawY)
        if (contextResult != null && contextResult.text.isNotBlank()) {
            cancelHoverDwellOcr()
            lastHoverFromOcr = false
            lastHoverDetectedContext = contextResult
            lastHoverDetectedText = contextResult.text
            val previewAns = if (contextResult.isMath) computeInstantPreviewAnswer(contextResult.text) else null
            updateDragHudContext(contextResult.text, contextResult.scope, previewAns, rawX.toInt(), rawY.toInt())
            hoverLensViewProvider()?.setLockState(
                if (contextResult.isMath) HoverLensView.LensLockState.MATH_LOCKED
                else HoverLensView.LensLockState.TEXT_LOCKED
            )
        } else {
            val dwellSlopPx = overlayWindowManager.dpToPx(24f).toFloat()
            val keepLockedOcr = lastHoverFromOcr && lastHoverDetectedContext != null &&
                hypot((rawX - lastHoverOcrX).toDouble(), (rawY - lastHoverOcrY).toDouble()) <= dwellSlopPx
            if (keepLockedOcr) {
                overlayWindowManager.updateHudPosition(dragHudTooltipView, rawX.toInt(), rawY.toInt())
            } else {
                lastHoverDetectedContext = null
                lastHoverDetectedText = null
                lastHoverFromOcr = false
                updateDragHudContext(null, null, null, rawX.toInt(), rawY.toInt())
                hoverLensViewProvider()?.setLockState(HoverLensView.LensLockState.SEARCHING)
                scheduleHoverDwellOcrPreview(rawX, rawY)
            }
        }
    }

    fun onDropped(dropX: Int, dropY: Int, bubbleX: Int, bubbleY: Int) {
        cancelHoverDwellOcr()
        hideDragHudTooltip()
        val detectedCtx = lastHoverDetectedContext
        lastHoverFromOcr = false

        if (detectedCtx != null && detectedCtx.text.isNotBlank()) {
            onPrepareBubbleRestingEdge(bubbleX, bubbleY)
            if (detectedCtx.isMath) {
                val normalized = EquationNormalizer.normalize(detectedCtx.text).ifBlank { detectedCtx.text }
                onPresentMathPill(normalized)
            } else {
                onPresentTextPill(detectedCtx.text, detectedCtx.scope)
            }
            return
        }

        val edgeBand = overlayWindowManager.dpToPx(64f)
        val isRestingEdgeDrop = bubbleX <= overlayWindowManager.safeRestingLeftX() + edgeBand ||
            bubbleX >= overlayWindowManager.screenWidth - overlayWindowManager.cutoutInsetRight - edgeBand
        if (isRestingEdgeDrop) {
            onSnapBubbleToEdge(bubbleX, bubbleY)
        } else {
            handleDropCapture(dropX, dropY, bubbleX, bubbleY)
        }
    }

    private fun handleDropCapture(dropX: Int, dropY: Int, currentBubbleX: Int, currentBubbleY: Int) {
        val accessibility = SmartLensAccessibilityService.instance
        val isHi = stateCoordinator.getLanguage() == "hi"
        if (!throttlingCoordinator.canExecuteScan()) {
            onSnapBubbleToEdge(currentBubbleX, currentBubbleY)
            return
        }

        val detectedCtx = accessibility?.scanContextNearPoint(dropX.toFloat(), dropY.toFloat())
        if (detectedCtx != null && detectedCtx.text.isNotBlank()) {
            onPrepareBubbleRestingEdge(currentBubbleX, currentBubbleY)
            if (detectedCtx.isMath && InputIntelligenceManager.SensitiveClipboardFilter.isSafeMathExpression(detectedCtx.text)) {
                val normalized = EquationNormalizer.normalize(detectedCtx.text).ifBlank { detectedCtx.text }
                onPresentMathPill(normalized)
            } else {
                onPresentTextPill(detectedCtx.text, detectedCtx.scope)
            }
            return
        }

        if (accessibility != null) {
            val screenW = overlayWindowManager.screenWidth
            val screenH = overlayWindowManager.screenHeight
            val isLandscape = screenW > screenH
            val boxWidth = if (isLandscape) overlayWindowManager.dpToPx(400f).coerceAtMost(screenW - 32) else overlayWindowManager.dpToPx(320f).coerceAtMost(screenW - 24)
            val boxHeight = if (isLandscape) overlayWindowManager.dpToPx(150f).coerceAtMost(screenH - 40) else overlayWindowManager.dpToPx(160f).coerceAtMost(screenH - 80)
            accessibility.extractContextWithOcrAtPosition(dropX, dropY, boxWidth, boxHeight) { ocrCtx, croppedBitmap ->
                try {
                    if (croppedBitmap != null && !frameDiffEngine.shouldTriggerOCR(croppedBitmap) && ocrCtx == null) {
                        return@extractContextWithOcrAtPosition
                    }
                    serviceScope.launch(Dispatchers.Main) {
                        if (!isActiveAllowed()) return@launch
                        if (ocrCtx != null && ocrCtx.text.isNotBlank()) {
                            onPrepareBubbleRestingEdge(currentBubbleX, currentBubbleY)
                            if (ocrCtx.isMath) onPresentMathPill(ocrCtx.text)
                            else onPresentTextPill(ocrCtx.text, ocrCtx.scope)
                        } else {
                            Toast.makeText(
                                context,
                                if (isHi) "कोई टेक्स्ट या गणितीय सवाल नहीं मिला" else "No text or math detected at target",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                } finally {
                    try {
                        if (croppedBitmap != null && !croppedBitmap.isRecycled) croppedBitmap.recycle()
                    } catch (_: Exception) {}
                }
            }
        } else {
            Toast.makeText(
                context,
                if (isHi) "कृपया सेटिंग्स से एक्सेसिबिलिटी सेवा चालू करें" else "Please enable Accessibility Service in Settings",
                Toast.LENGTH_LONG
            ).show()
        }

        onSnapBubbleToEdge(currentBubbleX, currentBubbleY)
    }
}
