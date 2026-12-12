package com.sigmamath.solver.lens

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot

/**
 * Manages Hi Translate-style Magnifier drag interactions:
 * - FloatingDragHudTooltipView positioning & lifecycle
 * - Background-offloaded Accessibility context scanning & live math preview (zero UI jank)
 * - 520ms Dwell-to-Preview cropped OCR for PDFs / images
 * - Clean Drop-OCR (hides bubble before capture + epoch-guarded callbacks)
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
    private val onPresentMathPill: (String, OverlayWindowManager.PillMorphAnchor?, () -> Unit) -> Unit,
    private val onPresentTextPill: (String, TextRecognitionScope, OverlayWindowManager.PillMorphAnchor?, () -> Unit) -> Unit,
    private val onSnapBubbleToEdge: (Int, Int) -> Unit,
    private val onHideMiniPillForDrag: () -> Unit,
    private val nextOcrEpoch: () -> Long,
    private val currentOcrEpoch: () -> Long,
    private val isMagnifierFlippedBelowProvider: () -> Boolean = { false }
) {
    private val throttlingCoordinator = InputIntelligenceManager.ThrottlingCoordinator(500L)

    private var dragHudTooltipView: FloatingDragHudTooltipView? = null
    private var isDragHudHiding = false
    var lastHoverDetectedText: String? = null
        private set
    private var lastHoverDetectedContext: ContextTextDetectionResult? = null
    private var lastHoverFromOcr: Boolean = false
    private var lastHoverOcrX: Float = -1f
    private var lastHoverOcrY: Float = -1f
    private var lastDragScanX: Float = -1f
    private var lastDragScanY: Float = -1f
    @Volatile
    private var pendingScanX: Float = -1f
    @Volatile
    private var pendingScanY: Float = -1f
    @Volatile
    private var hasPendingScan: Boolean = false
    private var isTemporarilyHiddenForOcr: Boolean = false
    private var dwellAnchorX: Float = -1f
    private var dwellAnchorY: Float = -1f
    private var lastDwellOcrTimestampMs: Long = 0L
    private var hoverDwellOcrJob: Job? = null
    private var dragScanJob: Job? = null
    private var dropCaptureJob: Job? = null

    fun cancelHoverDwellOcr() {
        hoverDwellOcrJob?.cancel()
        hoverDwellOcrJob = null
        dragScanJob?.cancel()
        dragScanJob = null
        dropCaptureJob?.cancel()
        dropCaptureJob = null
        hasPendingScan = false
        isTemporarilyHiddenForOcr = false
    }

    fun resetMemoryBuffers() {
        lastHoverDetectedText = null
        lastHoverDetectedContext = null
        lastHoverFromOcr = false
    }

    fun showDragHudTooltip(x: Int, y: Int) {
        val isHi = stateCoordinator.getLanguage() == "hi"
        val isFlippedBelow = isMagnifierFlippedBelowProvider()
        val existing = dragHudTooltipView
        isDragHudHiding = false
        if (existing == null) {
            val hud = FloatingDragHudTooltipView(context).apply { setLanguage(isHi) }
            dragHudTooltipView = hud
            val params = overlayWindowManager.createHudLayoutParams(x, y, isFlippedBelow)
            overlayWindowManager.addViewSafe(hud, params)
            hud.show()
        } else {
            existing.setLanguage(isHi)
            if (!existing.isAttachedToWindow) {
                overlayWindowManager.addViewSafe(
                    existing,
                    overlayWindowManager.createHudLayoutParams(x, y, isFlippedBelow)
                )
            } else {
                overlayWindowManager.updateHudPosition(existing, x, y, isFlippedBelow)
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
        val isFlippedBelow = isMagnifierFlippedBelowProvider()
        if (dragHudTooltipView == null || isDragHudHiding) {
            showDragHudTooltip(x, y)
        } else {
            val hud = dragHudTooltipView
            if (hud != null) {
                if (!isTemporarilyHiddenForOcr && hud.visibility != View.VISIBLE) {
                    hud.visibility = View.VISIBLE
                }
                overlayWindowManager.updateHudPosition(hud, x, y, isFlippedBelow)
            }
        }
        val activeHud = dragHudTooltipView ?: return
        activeHud.updateDetectedContext(text, scope, previewAnswer)
        // Re-sync HUD bounds after WRAP_CONTENT text/answer expansion so it never clips or overlaps the lens
        activeHud.post {
            if (!isDragHudHiding && dragHudTooltipView === activeHud && isDraggingProvider()) {
                overlayWindowManager.updateHudPosition(
                    activeHud,
                    x,
                    y,
                    isMagnifierFlippedBelowProvider()
                )
            }
        }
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

    /**
     * Captures the exact screen-space geometry of the active Preview HUD (or computes its
     * exact target rect above the drop point) so the Answer Pill morphs seamlessly in-place.
     */
    private fun captureCurrentHudAnchor(
        fallbackAimX: Int,
        fallbackAimY: Int
    ): OverlayWindowManager.PillMorphAnchor {
        val isFlipped = isMagnifierFlippedBelowProvider()
        val hud = dragHudTooltipView
        val hp = overlayWindowManager.hudParams
        if (hud != null && hp != null && hud.isAttachedToWindow) {
            val w = hud.width.takeIf { it > 0 } ?: hp.width.takeIf { it > 0 } ?: overlayWindowManager.dpToPx(284f)
            val h = hud.height.takeIf { it > 0 } ?: overlayWindowManager.dpToPx(84f)
            return OverlayWindowManager.PillMorphAnchor(
                hudX = hp.x,
                hudY = hp.y,
                hudWidth = w,
                hudHeight = h,
                isFlippedBelow = isFlipped
            )
        }
        val computed = overlayWindowManager.createHudLayoutParams(fallbackAimX, fallbackAimY, isFlipped)
        return OverlayWindowManager.PillMorphAnchor(
            hudX = computed.x,
            hudY = computed.y,
            hudWidth = computed.width.takeIf { it > 0 } ?: overlayWindowManager.dpToPx(284f),
            hudHeight = overlayWindowManager.dpToPx(84f),
            isFlippedBelow = isFlipped
        )
    }

    /**
     * Synchronously removes the Preview HUD on the exact same frame the morphed Answer Pill mounts
     * so there is zero blank frame or double-overlay overlap.
     */
    private fun removeDragHudImmediatelyForMorph() {
        isDragHudHiding = false
        dragHudTooltipView?.let { hud ->
            hud.cancelImmediate()
            overlayWindowManager.removeViewSafe(hud)
        }
        dragHudTooltipView = null
    }

    fun onDragStarted() {
        cancelHoverDwellOcr()
        nextOcrEpoch()
        onHideMiniPillForDrag()
        lastHoverDetectedText = null
        lastHoverDetectedContext = null
        lastHoverFromOcr = false
        lastHoverOcrX = -1f
        lastHoverOcrY = -1f
        lastDragScanX = -1f
        lastDragScanY = -1f
        pendingScanX = -1f
        pendingScanY = -1f
        hasPendingScan = false
        dwellAnchorX = -1f
        dwellAnchorY = -1f
        val p = overlayWindowManager.bubbleParams
        if (p != null) {
            val startX = p.x + p.width / 2
            val startY = p.y + p.height / 2
            showDragHudTooltip(startX, startY)
            // Kick off an immediate scan at the initial aim point so preview appears without delay
            enqueueConflatedDragScan(startX.toFloat(), startY.toFloat())
        }
    }

    private fun enrichContextAndPreviewAnswer(
        rawContext: ContextTextDetectionResult
    ): Pair<ContextTextDetectionResult, String?> {
        stateCoordinator.syncMathEngineNow()
        val lang = stateCoordinator.getLanguage()
        return SmartLensMathExtractor.enrichDetectedContext(rawContext, lang)
    }

    private fun scheduleHoverDwellOcrPreview(targetX: Float, targetY: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val acc = SmartLensAccessibilityService.instance ?: return
        if (!isActiveAllowed()) return

        val edgeBand = overlayWindowManager.dpToPx(48f)
        val isNearEdge = targetX <= overlayWindowManager.cutoutInsetLeft + edgeBand ||
            targetX >= overlayWindowManager.screenWidth - overlayWindowManager.cutoutInsetRight - edgeBand
        if (isNearEdge) {
            hoverDwellOcrJob?.cancel()
            hoverDwellOcrJob = null
            return
        }

        val dwellSlopPx = overlayWindowManager.dpToPx(24f).toFloat()
        if (lastHoverFromOcr && lastHoverDetectedContext != null) {
            val distFromLocked = hypot((targetX - lastHoverOcrX).toDouble(), (targetY - lastHoverOcrY).toDouble())
            if (distFromLocked <= dwellSlopPx) {
                overlayWindowManager.updateHudPosition(
                    dragHudTooltipView,
                    targetX.toInt(),
                    targetY.toInt(),
                    isMagnifierFlippedBelowProvider()
                )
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
        hoverDwellOcrJob?.cancel()

        val myEpoch = nextOcrEpoch()
        hoverDwellOcrJob = serviceScope.launch(Dispatchers.Main) {
            delay(460L)
            if (currentOcrEpoch() != myEpoch || !isDraggingProvider() || !isActiveAllowed()) return@launch
            val now = SystemClock.elapsedRealtime()
            val remainingCooldown = 1100L - (now - lastDwellOcrTimestampMs)
            if (remainingCooldown > 0L) delay(remainingCooldown)
            if (currentOcrEpoch() != myEpoch || !isDraggingProvider() || !isActiveAllowed()) return@launch

            lastDwellOcrTimestampMs = SystemClock.elapsedRealtime()
            dragHudTooltipView?.showScanningOcrState()

            // Focused crop window (~105dp tall) to isolate the targeted math line instead of 5-6 screen lines
            val screenW = overlayWindowManager.screenWidth
            val screenH = overlayWindowManager.screenHeight
            val isLandscape = screenW > screenH
            val boxW = if (isLandscape) overlayWindowManager.dpToPx(360f).coerceAtMost(screenW - 32) else overlayWindowManager.dpToPx(310f).coerceAtMost(screenW - 24)
            val boxH = if (isLandscape) overlayWindowManager.dpToPx(100f).coerceAtMost(screenH - 40) else overlayWindowManager.dpToPx(108f).coerceAtMost(screenH - 80)

            val bubble = bubbleViewProvider()
            val prevBubbleVis = bubble?.visibility ?: View.VISIBLE
            val prevHudVis = dragHudTooltipView?.visibility ?: View.VISIBLE
            isTemporarilyHiddenForOcr = true
            bubble?.visibility = View.INVISIBLE
            dragHudTooltipView?.visibility = View.INVISIBLE
            shieldController.awaitCleanCompositorFrames(frameCount = 1)

            if (currentOcrEpoch() != myEpoch || !isDraggingProvider() || !isActiveAllowed()) {
                isTemporarilyHiddenForOcr = false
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
                        isTemporarilyHiddenForOcr = false
                        if (isActiveAllowed()) {
                            bubbleViewProvider()?.visibility = View.VISIBLE
                            if (isDraggingProvider()) dragHudTooltipView?.visibility = View.VISIBLE
                        }
                    }
                },
                onResult = { ocrContext, croppedBitmap ->
                    try {
                        val safeOcrContext = ocrContext?.takeIf {
                            it.text.isNotBlank() &&
                                !InputIntelligenceManager.SensitiveClipboardFilter.isSensitiveContent(it.text)
                        }
                        val enriched = safeOcrContext?.let { enrichContextAndPreviewAnswer(it) }
                        val finalCtx = enriched?.first
                        val previewAns = enriched?.second
                        serviceScope.launch(Dispatchers.Main) {
                            isTemporarilyHiddenForOcr = false
                            if (currentOcrEpoch() != myEpoch || !isDraggingProvider() || !isActiveAllowed()) return@launch
                            if (finalCtx != null) {
                                lastHoverDetectedContext = finalCtx
                                lastHoverDetectedText = finalCtx.text
                                lastHoverFromOcr = true
                                lastHoverOcrX = targetX
                                lastHoverOcrY = targetY
                                updateDragHudContext(finalCtx.text, finalCtx.scope, previewAns, targetX.toInt(), targetY.toInt())
                                hoverLensViewProvider()?.setLockState(
                                    if (finalCtx.isMath) HoverLensView.LensLockState.MATH_LOCKED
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
        val isFlippedBelow = isMagnifierFlippedBelowProvider()
        if (dragHudTooltipView != null && !isDragHudHiding) {
            if (!isTemporarilyHiddenForOcr && dragHudTooltipView?.visibility != View.VISIBLE) {
                dragHudTooltipView?.visibility = View.VISIBLE
            }
            overlayWindowManager.updateHudPosition(dragHudTooltipView, rawX.toInt(), rawY.toInt(), isFlippedBelow)
        }

        // Conflate move coordinates into the active non-cancelling scanner so continuous dragging
        // never starves Accessibility IPC scans (fixing invisible / frozen live previews on real devices).
        enqueueConflatedDragScan(rawX, rawY)
    }

    private fun enqueueConflatedDragScan(rawX: Float, rawY: Float) {
        pendingScanX = rawX
        pendingScanY = rawY
        hasPendingScan = true

        if (dragScanJob?.isActive == true) {
            return
        }

        dragScanJob = serviceScope.launch(Dispatchers.Default) {
            while (hasPendingScan && isDraggingProvider() && isActiveAllowed()) {
                val scanX = pendingScanX
                val scanY = pendingScanY
                hasPendingScan = false

                val movedDist = if (lastDragScanX < 0f) Double.MAX_VALUE
                else hypot((scanX - lastDragScanX).toDouble(), (scanY - lastDragScanY).toDouble())

                if (movedDist < 6.0 && lastHoverDetectedContext != null) {
                    delay(35L)
                    continue
                }

                lastDragScanX = scanX
                lastDragScanY = scanY

                val accessibility = SmartLensAccessibilityService.instance
                val rawContextResult = try {
                    accessibility?.scanContextNearPoint(scanX, scanY)
                } catch (_: Exception) {
                    null
                }
                val safeContext = rawContextResult?.takeIf {
                    it.text.isNotBlank() &&
                        !InputIntelligenceManager.SensitiveClipboardFilter.isSensitiveContent(it.text)
                }
                val enriched = safeContext?.let { enrichContextAndPreviewAnswer(it) }
                val contextResult = enriched?.first
                val previewAns = enriched?.second

                withContext(Dispatchers.Main) {
                    if (!isDraggingProvider() || !isActiveAllowed()) return@withContext
                    val displayX = if (pendingScanX >= 0f) pendingScanX.toInt() else scanX.toInt()
                    val displayY = if (pendingScanY >= 0f) pendingScanY.toInt() else scanY.toInt()
                    if (contextResult != null) {
                        hoverDwellOcrJob?.cancel()
                        hoverDwellOcrJob = null
                        lastHoverFromOcr = false
                        lastHoverDetectedContext = contextResult
                        lastHoverDetectedText = contextResult.text
                        updateDragHudContext(contextResult.text, contextResult.scope, previewAns, displayX, displayY)
                        hoverLensViewProvider()?.setLockState(
                            if (contextResult.isMath) HoverLensView.LensLockState.MATH_LOCKED
                            else HoverLensView.LensLockState.TEXT_LOCKED
                        )
                    } else {
                        val dwellSlopPx = overlayWindowManager.dpToPx(24f).toFloat()
                        val keepLockedOcr = lastHoverFromOcr && lastHoverDetectedContext != null &&
                            hypot((scanX - lastHoverOcrX).toDouble(), (scanY - lastHoverOcrY).toDouble()) <= dwellSlopPx
                        if (keepLockedOcr) {
                            overlayWindowManager.updateHudPosition(
                                dragHudTooltipView,
                                displayX,
                                displayY,
                                isMagnifierFlippedBelowProvider()
                            )
                        } else {
                            lastHoverDetectedContext = null
                            lastHoverDetectedText = null
                            lastHoverFromOcr = false
                            updateDragHudContext(null, null, null, displayX, displayY)
                            hoverLensViewProvider()?.setLockState(HoverLensView.LensLockState.SEARCHING)
                            if (rawContextResult == null) {
                                scheduleHoverDwellOcrPreview(scanX, scanY)
                            }
                        }
                    }
                }

                // Short cadence pause so the next queued coordinate is processed smoothly at ~20Hz without CPU thrashing
                if (hasPendingScan) {
                    delay(45L)
                }
            }
        }
    }

    fun onDropped(dropX: Int, dropY: Int, bubbleX: Int, bubbleY: Int) {
        cancelHoverDwellOcr()
        val hudAnchor = captureCurrentHudAnchor(dropX, dropY)
        val cachedCtx = lastHoverDetectedContext
        lastHoverFromOcr = false

        if (cachedCtx != null && cachedCtx.text.isNotBlank()) {
            if (InputIntelligenceManager.SensitiveClipboardFilter.isSensitiveContent(cachedCtx.text)) {
                hideDragHudTooltip()
                onSnapBubbleToEdge(bubbleX, bubbleY)
                return
            }
            val (detectedCtx, _) = enrichContextAndPreviewAnswer(cachedCtx)
            onPrepareBubbleRestingEdge(bubbleX, bubbleY)
            if (detectedCtx.isMath && InputIntelligenceManager.SensitiveClipboardFilter.isSafeMathExpression(detectedCtx.text)) {
                val normalized = EquationNormalizer.normalize(detectedCtx.text).ifBlank { detectedCtx.text }
                onPresentMathPill(normalized, hudAnchor) { removeDragHudImmediatelyForMorph() }
            } else {
                onPresentTextPill(detectedCtx.text, detectedCtx.scope, hudAnchor) { removeDragHudImmediatelyForMorph() }
            }
            return
        }

        val edgeBand = overlayWindowManager.dpToPx(64f)
        val isRestingEdgeDrop = bubbleX <= overlayWindowManager.safeRestingLeftX() + edgeBand ||
            bubbleX >= overlayWindowManager.screenWidth - overlayWindowManager.cutoutInsetRight - edgeBand
        if (isRestingEdgeDrop) {
            hideDragHudTooltip()
            onSnapBubbleToEdge(bubbleX, bubbleY)
        } else {
            handleDropCapture(dropX, dropY, bubbleX, bubbleY, hudAnchor)
        }
    }

    private fun handleDropCapture(
        dropX: Int,
        dropY: Int,
        currentBubbleX: Int,
        currentBubbleY: Int,
        hudAnchor: OverlayWindowManager.PillMorphAnchor
    ) {
        val accessibility = SmartLensAccessibilityService.instance
        val isHi = stateCoordinator.getLanguage() == "hi"
        if (!throttlingCoordinator.canExecuteScan()) {
            hideDragHudTooltip()
            onSnapBubbleToEdge(currentBubbleX, currentBubbleY)
            return
        }

        if (accessibility == null) {
            hideDragHudTooltip()
            Toast.makeText(
                context,
                if (isHi) "कृपया सेटिंग्स से एक्सेसिबिलिटी सेवा चालू करें" else "Please enable Accessibility Service in Settings",
                Toast.LENGTH_LONG
            ).show()
            onSnapBubbleToEdge(currentBubbleX, currentBubbleY)
            return
        }

        val myEpoch = nextOcrEpoch()
        dropCaptureJob?.cancel()
        dropCaptureJob = serviceScope.launch(Dispatchers.Main) {
            // 1. Check Accessibility text nodes off the Main Thread first + enrich with smart math extractor
            val enrichedAcc = withContext(Dispatchers.Default) {
                val raw = accessibility.scanContextNearPoint(dropX.toFloat(), dropY.toFloat())
                raw?.takeIf {
                    it.text.isNotBlank() &&
                        !InputIntelligenceManager.SensitiveClipboardFilter.isSensitiveContent(it.text)
                }?.let { enrichContextAndPreviewAnswer(it).first }
            }
            if (currentOcrEpoch() != myEpoch || !isActiveAllowed()) {
                hideDragHudTooltip()
                return@launch
            }

            if (enrichedAcc != null) {
                onPrepareBubbleRestingEdge(currentBubbleX, currentBubbleY)
                if (enrichedAcc.isMath && InputIntelligenceManager.SensitiveClipboardFilter.isSafeMathExpression(enrichedAcc.text)) {
                    val normalized = EquationNormalizer.normalize(enrichedAcc.text).ifBlank { enrichedAcc.text }
                    onPresentMathPill(normalized, hudAnchor) { removeDragHudImmediatelyForMorph() }
                } else {
                    onPresentTextPill(enrichedAcc.text, enrichedAcc.scope, hudAnchor) { removeDragHudImmediatelyForMorph() }
                }
                return@launch
            }

            // 2. Fallback to focused cropped OCR: hide bubble & HUD for 1 clean compositor frame BEFORE capture
            val screenW = overlayWindowManager.screenWidth
            val screenH = overlayWindowManager.screenHeight
            val isLandscape = screenW > screenH
            val boxWidth = if (isLandscape) overlayWindowManager.dpToPx(380f).coerceAtMost(screenW - 32) else overlayWindowManager.dpToPx(320f).coerceAtMost(screenW - 24)
            val boxHeight = if (isLandscape) overlayWindowManager.dpToPx(105f).coerceAtMost(screenH - 40) else overlayWindowManager.dpToPx(112f).coerceAtMost(screenH - 80)

            val bubble = bubbleViewProvider()
            isTemporarilyHiddenForOcr = true
            bubble?.visibility = View.INVISIBLE
            dragHudTooltipView?.visibility = View.INVISIBLE
            shieldController.awaitCleanCompositorFrames(frameCount = 1)

            if (currentOcrEpoch() != myEpoch || !isActiveAllowed()) {
                isTemporarilyHiddenForOcr = false
                hideDragHudTooltip()
                if (isActiveAllowed()) {
                    bubble?.visibility = View.VISIBLE
                    onSnapBubbleToEdge(currentBubbleX, currentBubbleY)
                }
                return@launch
            }

            accessibility.extractContextWithOcrAtPosition(
                screenX = dropX,
                screenY = dropY,
                boxWidthPx = boxWidth,
                boxHeightPx = boxHeight,
                onBitmapCaptured = {
                    serviceScope.launch(Dispatchers.Main) {
                        isTemporarilyHiddenForOcr = false
                        if (isActiveAllowed() && currentOcrEpoch() == myEpoch) {
                            dragHudTooltipView?.apply {
                                showScanningOcrState()
                                visibility = View.VISIBLE
                            }
                            bubbleViewProvider()?.visibility = View.VISIBLE
                            onSnapBubbleToEdge(currentBubbleX, currentBubbleY)
                        }
                    }
                },
                onResult = { ocrCtx, croppedBitmap ->
                    try {
                        val safeOcr = ocrCtx?.takeIf {
                            it.text.isNotBlank() &&
                                !InputIntelligenceManager.SensitiveClipboardFilter.isSensitiveContent(it.text)
                        }?.let { enrichContextAndPreviewAnswer(it).first }
                        serviceScope.launch(Dispatchers.Main) {
                            isTemporarilyHiddenForOcr = false
                            if (currentOcrEpoch() != myEpoch || !isActiveAllowed()) {
                                hideDragHudTooltip()
                                return@launch
                            }
                            if (safeOcr != null) {
                                onPrepareBubbleRestingEdge(currentBubbleX, currentBubbleY)
                                if (safeOcr.isMath && InputIntelligenceManager.SensitiveClipboardFilter.isSafeMathExpression(safeOcr.text)) {
                                    onPresentMathPill(safeOcr.text, hudAnchor) { removeDragHudImmediatelyForMorph() }
                                } else {
                                    onPresentTextPill(safeOcr.text, safeOcr.scope, hudAnchor) { removeDragHudImmediatelyForMorph() }
                                }
                            } else {
                                hideDragHudTooltip()
                                bubbleViewProvider()?.visibility = View.VISIBLE
                                onSnapBubbleToEdge(currentBubbleX, currentBubbleY)
                                if (ocrCtx == null || ocrCtx.text.isBlank()) {
                                    Toast.makeText(
                                        context,
                                        if (isHi) "कोई टेक्स्ट या गणितीय सवाल नहीं मिला" else "No text or math detected at target",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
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
}
