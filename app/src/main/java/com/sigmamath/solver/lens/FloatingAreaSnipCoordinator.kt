package com.sigmamath.solver.lens

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import com.sigmamath.solver.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Coordinates the fullscreen Floating Area Snip cropper, VSYNC-synchronized overlay hiding,
 * and on-device cropped OCR solve dispatch.
 */
internal class FloatingAreaSnipCoordinator(
    private val context: Context,
    private val overlayWindowManager: OverlayWindowManager,
    private val stateCoordinator: OverlayStateCoordinator,
    private val shieldController: SensitiveAppShieldController,
    private val serviceScope: CoroutineScope,
    private val isActiveAllowed: () -> Boolean,
    private val bubbleViewProvider: () -> View?,
    private val onCloseHub: () -> Unit,
    private val onHideTransientOverlays: () -> Unit,
    private val onOpenHubMode: (FloatingOverlayMode) -> Unit,
    private val nextOcrEpoch: () -> Long,
    private val currentOcrEpoch: () -> Long,
    private val onInvalidateOcr: () -> Unit,
    private val isBubbleHiddenForPill: () -> Boolean = { false }
) {
    private var areaSnipView: FloatingAreaSnipView? = null
    private var areaSnipParams: WindowManager.LayoutParams? = null
    private var snipConfirmJob: Job? = null

    fun startAreaSnip() {
        onCloseHub()
        if (!isActiveAllowed() || areaSnipView != null) return

        val acc = SmartLensAccessibilityService.instance
        val isHi = stateCoordinator.getLanguage() == "hi"
        if (acc == null) {
            Toast.makeText(
                context,
                if (isHi) "स्क्रीन स्निप के लिए कृपया सेटिंग्स से 'SigmaMath' एक्सेसिबिलिटी सेवा चालू करें"
                else "Please enable 'SigmaMath' Accessibility Service in Settings to snip screen equations",
                Toast.LENGTH_LONG
            ).show()
            try {
                val intent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra("EXTRA_REQUEST_ACCESSIBILITY_DISCLOSURE", true)
                }
                context.startActivity(intent)
            } catch (_: Exception) {}
            onOpenHubMode(FloatingOverlayMode.RADIAL_QUICK_MENU)
            return
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Toast.makeText(
                context,
                if (isHi) "Android 8–10 पर बॉक्स के केंद्र का टेक्स्ट स्कैन होगा"
                else "On Android 8–10, area snip scans text at the box center",
                Toast.LENGTH_SHORT
            ).show()
        }

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val snipParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        areaSnipParams = snipParams

        areaSnipView = FloatingAreaSnipView(
            context = context,
            isHindi = isHi,
            onSnipConfirmed = { cropX, cropY, cropW, cropH ->
                val centerX = cropX + cropW / 2
                val centerY = cropY + cropH / 2
                val myEpoch = nextOcrEpoch()

                onHideTransientOverlays()
                bubbleViewProvider()?.visibility = View.GONE
                areaSnipParams?.let { p ->
                    p.alpha = 0f
                    overlayWindowManager.updateViewLayoutSafe(areaSnipView, p)
                }
                areaSnipView?.visibility = View.GONE

                snipConfirmJob?.cancel()
                snipConfirmJob = serviceScope.launch(Dispatchers.Main) {
                    shieldController.awaitCleanCompositorFrames(frameCount = 2)
                    if (currentOcrEpoch() != myEpoch || !isActiveAllowed() || areaSnipView == null) {
                        if (isActiveAllowed()) bubbleViewProvider()?.visibility = View.VISIBLE
                        return@launch
                    }
                    handleAreaSnipCrop(centerX, centerY, cropW, cropH, myEpoch)
                }
            },
            onDismiss = {
                onInvalidateOcr()
                removeAreaSnipView()
                if (isActiveAllowed()) {
                    bubbleViewProvider()?.visibility = View.VISIBLE
                    onOpenHubMode(FloatingOverlayMode.RADIAL_QUICK_MENU)
                }
            }
        ).apply {
            contentDescription = SmartLensAccessibilityService.SIGMA_OVERLAY_IGNORE_TAG
        }

        val viewToAdd = areaSnipView ?: return
        if (!overlayWindowManager.addViewSafe(viewToAdd, snipParams)) {
            areaSnipView = null
            areaSnipParams = null
            if (isActiveAllowed()) {
                bubbleViewProvider()?.visibility = View.VISIBLE
                onOpenHubMode(FloatingOverlayMode.RADIAL_QUICK_MENU)
            }
        }
    }

    fun removeAreaSnipView() {
        snipConfirmJob?.cancel()
        snipConfirmJob = null
        val bubble = bubbleViewProvider()
        if (isActiveAllowed() &&
            !isBubbleHiddenForPill() &&
            (bubble?.visibility == View.INVISIBLE || bubble?.visibility == View.GONE)
        ) {
            bubble.visibility = View.VISIBLE
        }
        if (areaSnipView != null) {
            overlayWindowManager.removeViewSafe(areaSnipView)
            areaSnipView = null
        }
        areaSnipParams = null
    }

    private suspend fun handleAreaSnipCrop(centerX: Int, centerY: Int, width: Int, height: Int, myEpoch: Long) {
        if (currentOcrEpoch() != myEpoch || !isActiveAllowed()) {
            removeAreaSnipView()
            return
        }
        val acc = SmartLensAccessibilityService.instance
        val isHi = stateCoordinator.getLanguage() == "hi"

        if (acc != null) {
            val nodeText = withContext(Dispatchers.Default) {
                acc.extractTextAtPosition(centerX, centerY)
            }
            if (currentOcrEpoch() != myEpoch || !isActiveAllowed()) {
                removeAreaSnipView()
                return
            }
            acc.extractMathWithOcrAtPositionDetailed(
                screenX = centerX,
                screenY = centerY,
                boxWidthPx = width,
                boxHeightPx = height,
                onBitmapCaptured = {
                    serviceScope.launch(Dispatchers.Main) {
                        if (currentOcrEpoch() == myEpoch && isActiveAllowed()) {
                            areaSnipParams?.let { p ->
                                p.alpha = 1f
                                overlayWindowManager.updateViewLayoutSafe(areaSnipView, p)
                            }
                            areaSnipView?.enterProcessingState()
                        }
                    }
                },
                onResult = { detectedText, rawOcrText, bitmap ->
                    try {
                        val targetText = when {
                            !detectedText.isNullOrBlank() -> EquationNormalizer.normalize(detectedText).ifBlank { detectedText.trim() }
                            !nodeText.isNullOrBlank() -> EquationNormalizer.normalize(nodeText).ifBlank { nodeText.trim() }
                            else -> null
                        }
                        val editableRawFallback = rawOcrText
                            ?.lines()
                            ?.map { it.trim() }
                            ?.filter { it.isNotBlank() }
                            ?.joinToString(" ")
                            ?.take(160)
                            ?.trim()
                            ?.takeIf { it.length >= 2 }

                        serviceScope.launch(Dispatchers.Main) {
                            if (currentOcrEpoch() != myEpoch || !isActiveAllowed()) return@launch
                            removeAreaSnipView()
                            if (!targetText.isNullOrBlank()) {
                                stateCoordinator.screenScanCandidates.value = emptyList()
                                onOpenHubMode(FloatingOverlayMode.SOLUTION_DIALOG)
                                stateCoordinator.executeSolve(targetText)
                            } else if (!editableRawFallback.isNullOrBlank()) {
                                val normalizedRaw = EquationNormalizer.normalize(editableRawFallback).ifBlank { editableRawFallback }
                                stateCoordinator.screenScanCandidates.value = emptyList()
                                stateCoordinator.equation.value = normalizedRaw
                                stateCoordinator.solution.value = null
                                stateCoordinator.isLoading.value = false
                                Toast.makeText(
                                    context,
                                    if (isHi) "टेक्स्ट मिला — संपादित कर 'हल करें' दबाएं" else "Text captured — edit & tap Solve",
                                    Toast.LENGTH_SHORT
                                ).show()
                                onOpenHubMode(FloatingOverlayMode.QUICK_MENU)
                            } else {
                                Toast.makeText(
                                    context,
                                    if (isHi) "चयनित क्षेत्र में कोई सवाल नहीं मिला, कृपया पुनः प्रयास करें" else "No equation found in cropped area, please try again",
                                    Toast.LENGTH_SHORT
                                ).show()
                                onOpenHubMode(FloatingOverlayMode.RADIAL_QUICK_MENU)
                            }
                        }
                    } finally {
                        try {
                            if (bitmap != null && !bitmap.isRecycled) bitmap.recycle()
                        } catch (_: Exception) {}
                    }
                }
            )
        } else {
            removeAreaSnipView()
            Toast.makeText(
                context,
                if (isHi) "एक्सेसिबिलिटी सेवा सक्रिय नहीं है" else "Accessibility service is not active",
                Toast.LENGTH_SHORT
            ).show()
            onOpenHubMode(FloatingOverlayMode.RADIAL_QUICK_MENU)
        }
    }
}
