package com.sigmamath.solver.lens

import android.content.Context
import android.view.View
import android.widget.Toast
import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.domain.usecase.SolveMathUseCase

/**
 * Coordinates the Floating Mini-Answer & Text Preview Pill:
 * - Instant local on-device solve (< 5ms) with async fallback
 * - Safe 1-Tap Clipboard Copy (strictly zero ACTION_SET_TEXT)
 * - Automatic hiding & restoration of the Floating Bubble
 */
internal class FloatingMiniPillPresenter(
    private val context: Context,
    private val overlayWindowManager: OverlayWindowManager,
    private val lensGestureController: LensGestureController,
    private val stateCoordinator: OverlayStateCoordinator,
    private val audioBridge: OverlayAudioBridge,
    private val isActiveAllowed: () -> Boolean,
    private val isHubOpenProvider: () -> Boolean,
    private val bubbleViewProvider: () -> View?,
    private val onCloseHub: () -> Unit,
    private val onOpenHubMode: (FloatingOverlayMode) -> Unit
) {
    private var miniAnswerPillView: FloatingMiniAnswerPillView? = null
    private var activeMorphAnchor: OverlayWindowManager.PillMorphAnchor? = null
    private var miniPillRequestEpoch: Long = 0L

    fun presentMathAnswer(
        detectedMath: String,
        morphAnchor: OverlayWindowManager.PillMorphAnchor? = null,
        onMorphMounted: (() -> Unit)? = null
    ) {
        if (!isActiveAllowed()) {
            onMorphMounted?.invoke()
            return
        }
        val isHi = stateCoordinator.getLanguage() == "hi"
        val lang = if (isHi) "hi" else "en"
        val myPillEpoch = ++miniPillRequestEpoch
        stateCoordinator.syncMathEngineNow()

        // First try SmartLensMathExtractor to isolate & verify solvable math even from noisy strings
        val verifiedMatch = SmartLensMathExtractor.extractBestSolvable(detectedMath, lang)
        val cleanEq = verifiedMatch?.expression
            ?: EquationNormalizer.extractCleanMathFromLine(detectedMath)
            ?: EquationNormalizer.normalize(detectedMath).ifBlank { detectedMath.trim() }
        if (cleanEq.isBlank()) {
            onMorphMounted?.invoke()
            return
        }

        val instantAnswer = verifiedMatch?.finalAnswer ?: try {
            val candidate = SmartMathEngine.solveOrNull(cleanEq, lang)
            if (candidate != null &&
                !SmartMathEngine.isOfflineLimited(candidate) &&
                SolveMathUseCase.isMathematicallyValid(candidate, cleanEq)
            ) candidate.finalAnswer.takeIf { it.isNotBlank() } else null
        } catch (_: Exception) {
            null
        }

        if (!instantAnswer.isNullOrBlank()) {
            showMiniAnswerPill(
                problem = cleanEq,
                answer = instantAnswer,
                isCalculating = false,
                isError = false,
                morphAnchor = morphAnchor,
                onMorphMounted = onMorphMounted
            )
            stateCoordinator.executeSolve(cleanEq) { sol ->
                if (miniPillRequestEpoch == myPillEpoch && isActiveAllowed() && sol != null &&
                    !SmartMathEngine.isOfflineLimited(sol) &&
                    SolveMathUseCase.isMathematicallyValid(sol, cleanEq) &&
                    sol.finalAnswer.isNotBlank() && sol.finalAnswer != instantAnswer
                ) {
                    miniAnswerPillView?.setSolution(cleanEq, sol.finalAnswer, isCalculating = false, isError = false)
                }
            }
        } else {
            showMiniAnswerPill(
                problem = cleanEq,
                answer = null,
                isCalculating = true,
                isError = false,
                morphAnchor = morphAnchor,
                onMorphMounted = onMorphMounted
            )
            stateCoordinator.executeSolve(cleanEq) { sol ->
                if (miniPillRequestEpoch != myPillEpoch || !isActiveAllowed()) return@executeSolve
                val pill = miniAnswerPillView ?: return@executeSolve
                if (sol != null &&
                    !SmartMathEngine.isOfflineLimited(sol) &&
                    SolveMathUseCase.isMathematicallyValid(sol, cleanEq) &&
                    sol.finalAnswer.isNotBlank()
                ) {
                    pill.setSolution(cleanEq, sol.finalAnswer, isCalculating = false, isError = false)
                } else {
                    pill.setSolution(
                        cleanEq,
                        if (isHi) "ऑफ़लाइन हल नहीं मिला • संपादित करें" else "Couldn't solve • Tap Edit",
                        isCalculating = false,
                        isError = true
                    )
                }
            }
        }
    }

    fun presentTextPreview(
        detectedText: String,
        scope: TextRecognitionScope,
        morphAnchor: OverlayWindowManager.PillMorphAnchor? = null,
        onMorphMounted: (() -> Unit)? = null
    ) {
        if (!isActiveAllowed()) {
            onMorphMounted?.invoke()
            return
        }
        val cleanText = detectedText.trim()
        if (cleanText.isBlank()) {
            onMorphMounted?.invoke()
            return
        }
        miniPillRequestEpoch++
        ensureMiniPillMounted(morphAnchor, onMorphMounted)
        miniAnswerPillView?.setTextPreview(cleanText, scope)
    }

    private fun showMiniAnswerPill(
        problem: String,
        answer: String?,
        isCalculating: Boolean = false,
        isError: Boolean = false,
        morphAnchor: OverlayWindowManager.PillMorphAnchor? = null,
        onMorphMounted: (() -> Unit)? = null
    ) {
        if (!isActiveAllowed()) {
            onMorphMounted?.invoke()
            return
        }
        ensureMiniPillMounted(morphAnchor, onMorphMounted)
        miniAnswerPillView?.setSolution(problem, answer, isCalculating, isError)
    }

    private fun ensureMiniPillMounted(
        morphAnchor: OverlayWindowManager.PillMorphAnchor? = null,
        onMorphMounted: (() -> Unit)? = null
    ) {
        if (!isActiveAllowed()) {
            onMorphMounted?.invoke()
            return
        }
        onCloseHub()
        lensGestureController.hideBubbleForPill(bubbleViewProvider())

        activeMorphAnchor = morphAnchor
        val p = overlayWindowManager.bubbleParams
        if (morphAnchor == null && p == null) {
            onMorphMounted?.invoke()
            return
        }
        val isLeftEdge = (p?.x ?: 0) < overlayWindowManager.screenWidth / 2
        val isHi = stateCoordinator.getLanguage() == "hi"

        if (miniAnswerPillView == null) {
            val pillParams = if (morphAnchor != null) {
                overlayWindowManager.createPillLayoutParamsForAnchor(morphAnchor)
            } else {
                overlayWindowManager.createPillLayoutParams(p!!.x, p.y, isLeftEdge)
            }
            val newPill = FloatingMiniAnswerPillView(
                context = context,
                isHindi = isHi,
                onOpenSteps = { activeProblem ->
                    val wasError = miniAnswerPillView?.isErrorState() == true
                    val wasTextMode = miniAnswerPillView?.isTextPreviewMode() == true
                    hide(restoreBubble = false)
                    if (wasError || (wasTextMode && !EquationNormalizer.isLikelyMathExpression(activeProblem))) {
                        stateCoordinator.equation.value = activeProblem
                        stateCoordinator.solution.value = null
                        onOpenHubMode(FloatingOverlayMode.QUICK_MENU)
                    } else {
                        onOpenHubMode(FloatingOverlayMode.SOLUTION_DIALOG)
                        stateCoordinator.executeSolve(activeProblem)
                    }
                },
                onCopyAnswer = { ans ->
                    stateCoordinator.copyToClipboard(ans, "SigmaMath Answer")
                    Toast.makeText(
                        context,
                        if (isHi) "✓ उत्तर कॉपी किया गया: $ans" else "✓ Answer copied: $ans",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onExplain = { prob ->
                    hide(restoreBubble = false)
                    onOpenHubMode(FloatingOverlayMode.SOLUTION_DIALOG)
                    Toast.makeText(
                        context,
                        if (isHi) "🔊 स्टेप-बाय-स्टेप समझा रहे हैं..." else "🔊 Explaining step-by-step...",
                        Toast.LENGTH_SHORT
                    ).show()
                    stateCoordinator.executeSolve(prob) { sol ->
                        if (isActiveAllowed() && isHubOpenProvider() && sol != null && !SmartMathEngine.isOfflineLimited(sol)) {
                            audioBridge.getEngine().speakSolution(sol)
                        }
                    }
                },
                onCopyText = { text ->
                    stateCoordinator.copyToClipboard(text, "SigmaMath")
                    Toast.makeText(
                        context,
                        if (isHi) "✓ कॉपी किया गया" else "✓ Copied to clipboard",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onEditEquation = { prob ->
                    hide(restoreBubble = false)
                    stateCoordinator.equation.value = prob
                    stateCoordinator.solution.value = null
                    onOpenHubMode(FloatingOverlayMode.QUICK_MENU)
                },
                onDismiss = {
                    hide(restoreBubble = true)
                },
                morphFromPreview = morphAnchor != null
            )
            newPill.addOnLayoutChangeListener { v, _, top, _, bottom, _, oldTop, _, oldBottom ->
                val measuredH = bottom - top
                val oldH = oldBottom - oldTop
                if (measuredH > 0 && measuredH != oldH) {
                    val anchor = activeMorphAnchor
                    if (anchor != null) {
                        overlayWindowManager.updatePillPositionForAnchor(v, anchor)
                    } else {
                        val bp = overlayWindowManager.bubbleParams ?: return@addOnLayoutChangeListener
                        val currentLeft = bp.x < overlayWindowManager.screenWidth / 2
                        val pp = overlayWindowManager.pillParams ?: return@addOnLayoutChangeListener
                        val maxAllowedY = (overlayWindowManager.screenHeight - overlayWindowManager.cutoutInsetBottom - measuredH - overlayWindowManager.dpToPx(12f))
                            .coerceAtLeast(overlayWindowManager.cutoutInsetTop + overlayWindowManager.dpToPx(8f))
                        if (pp.y > maxAllowedY) {
                            overlayWindowManager.updatePillPosition(v, bp.x, bp.y, currentLeft)
                        }
                    }
                }
            }
            miniAnswerPillView = newPill
            overlayWindowManager.addViewSafe(newPill, pillParams)
            // Immediately remove the preview HUD on the exact same frame so there is zero blank flash
            onMorphMounted?.invoke()
            if (morphAnchor != null) {
                newPill.playMorphFromPreview(
                    anchorWidthPx = morphAnchor.hudWidth,
                    anchorHeightPx = morphAnchor.hudHeight,
                    expandUpward = !morphAnchor.isFlippedBelow
                )
            }
        } else {
            if (morphAnchor != null) {
                overlayWindowManager.updatePillPositionForAnchor(miniAnswerPillView, morphAnchor)
            } else if (p != null) {
                overlayWindowManager.updatePillPosition(miniAnswerPillView, p.x, p.y, isLeftEdge)
            }
            onMorphMounted?.invoke()
        }
    }

    fun repositionIfVisible() {
        val pill = miniAnswerPillView ?: return
        val anchor = activeMorphAnchor
        if (anchor != null) {
            overlayWindowManager.updatePillPositionForAnchor(pill, anchor)
            return
        }
        val p = overlayWindowManager.bubbleParams ?: return
        val isLeftEdge = p.x < overlayWindowManager.screenWidth / 2
        overlayWindowManager.updatePillPosition(pill, p.x, p.y, isLeftEdge)
    }

    fun hide(restoreBubble: Boolean = true) {
        val hideEpoch = ++miniPillRequestEpoch
        activeMorphAnchor = null
        val existing = miniAnswerPillView
        if (existing != null) {
            miniAnswerPillView = null
            existing.animateExit {
                overlayWindowManager.removeViewSafe(existing)
                if (restoreBubble &&
                    miniPillRequestEpoch == hideEpoch &&
                    miniAnswerPillView == null &&
                    isActiveAllowed() &&
                    !isHubOpenProvider()
                ) {
                    lensGestureController.restoreBubbleAfterPill(
                        bubbleView = bubbleViewProvider(),
                        params = overlayWindowManager.bubbleParams,
                        isHubOpen = isHubOpenProvider()
                    )
                }
            }
        } else if (restoreBubble && lensGestureController.isHiddenForPill && isActiveAllowed() && !isHubOpenProvider()) {
            lensGestureController.restoreBubbleAfterPill(
                bubbleView = bubbleViewProvider(),
                params = overlayWindowManager.bubbleParams,
                isHubOpen = isHubOpenProvider()
            )
        }
    }

    fun forceRemove() {
        miniPillRequestEpoch++
        activeMorphAnchor = null
        miniAnswerPillView?.let { v ->
            miniAnswerPillView = null
            v.cancelImmediate()
            overlayWindowManager.removeViewSafe(v)
        }
        if (lensGestureController.isHiddenForPill && isActiveAllowed() && !isHubOpenProvider()) {
            lensGestureController.restoreBubbleAfterPill(
                bubbleView = bubbleViewProvider(),
                params = overlayWindowManager.bubbleParams,
                isHubOpen = isHubOpenProvider()
            )
        }
    }
}
