package com.sigmamath.solver.lens

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import com.sigmamath.solver.MainActivity
import com.sigmamath.solver.R
import com.sigmamath.solver.core.util.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * FloatingSmartLensService (Refactored Clean Architecture):
 * Slim Foreground Service delegating to specialized components:
 * 1. [OverlayWindowManager] - Window layout params, cutouts, Android 10+ gesture exclusion rects.
 * 2. [LensGestureController] - Touch handling, hover lens, edge docking, idle dimming.
 * 3. [OverlayStateCoordinator] - Overlay modes, deterministic offline math solving.
 * 4. [OverlayAudioBridge] - TTS audio tutor lifecycle and playback synchronization.
 */
class FloatingSmartLensService : Service(), LensGestureController.Callbacks {

    companion object {
        private const val TAG = "FloatingSmartLens"
        const val ACTION_START = "com.sigmamath.solver.lens.ACTION_START"
        const val ACTION_STOP = "com.sigmamath.solver.lens.ACTION_STOP"
        const val ACTION_TOGGLE_PAUSE = "com.sigmamath.solver.lens.ACTION_TOGGLE_PAUSE"
        private const val NOTIFICATION_ID = 2026
        private const val CHANNEL_ID = "sigmamath_smart_lens_channel"

        var isRunning: Boolean = false
            private set

        @Volatile
        var isHiddenBySensitiveApp: Boolean = false
            private set

        @Volatile
        var isPausedByUser: Boolean = false
            private set

        var activeInstance: FloatingSmartLensService? = null
            private set

        fun setOverlayHiddenBySensitiveApp(hidden: Boolean) {
            isHiddenBySensitiveApp = hidden
            activeInstance?.updateVisibilityForSensitiveApp(hidden)
        }

        fun onForegroundAppChanged(packageName: String) {
            activeInstance?.handleForegroundAppChanged(packageName)
        }

        fun refreshBubbleAppearanceIfRunning(resetPosition: Boolean = false) {
            activeInstance?.applySavedBubbleAppearance(resetPosition = resetPosition)
        }

        fun startService(context: Context): Boolean {
            return try {
                val intent = Intent(context, FloatingSmartLensService::class.java).apply {
                    action = ACTION_START
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                isRunning = true
                isPausedByUser = false
                SmartLensManager.updateLensActive(true)
                SmartLensTileService.requestTileSync(context)
                true
            } catch (e: Exception) {
                Logger.e("Failed to start service", e, TAG)
                false
            }
        }

        fun stopService(context: Context) {
            try {
                val intent = Intent(context, FloatingSmartLensService::class.java)
                val stopped = context.stopService(intent)
                if (!stopped || activeInstance == null) {
                    isRunning = false
                    isPausedByUser = false
                    SmartLensManager.updateLensActive(false)
                }
                SmartLensTileService.requestTileSync(context)
            } catch (e: Exception) {
                Logger.e("Failed to stop service", e, TAG)
            }
        }
    }

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    // 4 Clean Architecture Modules
    private lateinit var overlayWindowManager: OverlayWindowManager
    private lateinit var lensGestureController: LensGestureController
    private lateinit var stateCoordinator: OverlayStateCoordinator
    private lateinit var audioBridge: OverlayAudioBridge
    private lateinit var actionRouter: FloatingActionRouter

    // Views
    private var bubbleView: View? = null
    private var hubView: View? = null
    private var miniAnswerPillView: FloatingMiniAnswerPillView? = null
    private var isHubOpen = false
    private var isHubPinned = false
    private var overlayLifecycleOwner: OverlayLifecycleOwner? = null
    private var bubbleNormalContainer: FrameLayout? = null
    private var hoverLensView: HoverLensView? = null
    private var edgeDockHandleView: EdgeDockHandleView? = null
    private var areaSnipView: FloatingAreaSnipView? = null
    private var areaSnipParams: WindowManager.LayoutParams? = null
    private var dragHudTooltipView: FloatingDragHudTooltipView? = null
    private var isDragHudHiding = false
    private var lastHoverDetectedText: String? = null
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
    private var lastTargetAnchorX: Int = -1
    private var lastTargetAnchorY: Int = -1
    private var snipConfirmJob: Job? = null
    private var ocrRequestEpoch: Long = 0L
    private var miniPillRequestEpoch: Long = 0L
    private val autoStartVoiceSeq = mutableLongStateOf(0L)

    private fun invalidatePendingOcr() {
        ocrRequestEpoch++
        cancelHoverDwellOcr()
    }

    private fun cancelHoverDwellOcr() {
        hoverDwellOcrJob?.cancel()
        hoverDwellOcrJob = null
    }

    // Layer 2 Input Intelligence
    private val frameDiffEngine = InputIntelligenceManager.FrameDiffEngine()
    private val throttlingCoordinator = InputIntelligenceManager.ThrottlingCoordinator(500L)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        activeInstance = this

        overlayWindowManager = OverlayWindowManager(this)
        stateCoordinator = OverlayStateCoordinator(this, serviceScope)
        audioBridge = OverlayAudioBridge(this)
        lensGestureController = LensGestureController(this, overlayWindowManager, serviceScope, this)
        actionRouter = FloatingActionRouter(this, stateCoordinator, overlayWindowManager)

        createNotificationChannel()
        Logger.i("FloatingSmartLensService initialized with Clean Architecture Modules", TAG)
    }

    /**
     * Detaches ALL overlay windows cleanly from WindowManager (instead of merely View.GONE)
     * so protected apps (Banking, UPI, Govt/Shikshak, ChatGPT, System Permission/Installer dialogs)
     * never detect an obscuring TYPE_APPLICATION_OVERLAY window or block taps.
     */
    private fun detachAllOverlaysTemporarily() {
        invalidatePendingOcr()
        miniPillRequestEpoch++
        snipConfirmJob?.cancel()
        snipConfirmJob = null
        audioBridge.stop()
        stateCoordinator.cancelActiveSolve()
        lensGestureController.cancelPendingGestures(bubbleView)
        forceRemoveDragHudTooltip()
        removeAreaSnipView()
        forceRemoveMiniAnswerPill()
        if (isHubOpen || hubView != null) {
            closeHub()
        }
        bubbleView?.let { bv ->
            overlayWindowManager.removeViewSafe(bv)
        }
    }

    private fun reattachBubbleIfAllowed() {
        if (!isRunning || isHiddenBySensitiveApp || isPausedByUser) return
        val bv = bubbleView
        val params = overlayWindowManager.bubbleParams
        if (bv != null && params != null) {
            val normalPx = lensGestureController.getNormalSizePx()
            params.width = normalPx
            params.height = normalPx
            bv.layoutParams?.width = normalPx
            bv.layoutParams?.height = normalPx
            edgeDockHandleView?.visibility = View.GONE
            hoverLensView?.visibility = View.GONE
            bubbleNormalContainer?.visibility = View.VISIBLE
            if (!bv.isAttachedToWindow) {
                bv.visibility = View.VISIBLE
                bv.alpha = overlayWindowManager.getSavedBubbleOpacity()
                bv.scaleX = 1.0f
                bv.scaleY = 1.0f
                overlayWindowManager.clampInsideScreen(params, normalPx, normalPx)
                overlayWindowManager.addViewSafe(bv, params)
            } else {
                bv.visibility = View.VISIBLE
                overlayWindowManager.clampInsideScreen(params, normalPx, normalPx)
                overlayWindowManager.updateViewLayoutSafe(bv, params)
            }
            if (!isHubOpen && !lensGestureController.isDragging) {
                lensGestureController.startIdleTimer(bv, params, isOverlayOpen = false)
            }
        } else if (bv == null) {
            setupFloatingBubble()
        }
    }

    fun updateVisibilityForSensitiveApp(hidden: Boolean) {
        serviceScope.launch(Dispatchers.Main) {
            if (hidden) {
                detachAllOverlaysTemporarily()
            } else {
                reattachBubbleIfAllowed()
            }
        }
    }

    fun handleForegroundAppChanged(packageName: String) {
        serviceScope.launch(Dispatchers.Main) {
            if (!isRunning || isHiddenBySensitiveApp || isPausedByUser) return@launch
            // Dismiss transient capture/pill surfaces and unpinned focusable Hub when user switches apps
            removeAreaSnipView()
            forceRemoveMiniAnswerPill()
            forceRemoveDragHudTooltip()
            if (isHubOpen && !isHubPinned) {
                closeHub()
            }
            Logger.d("Foreground app switched to $packageName; dismissed transient overlays", TAG)
        }
    }

    private fun setPausedByUser(paused: Boolean) {
        isPausedByUser = paused
        if (paused) {
            detachAllOverlaysTemporarily()
        } else {
            reattachBubbleIfAllowed()
        }
        try {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.notify(NOTIFICATION_ID, buildNotification())
        } catch (_: Exception) {}
        SmartLensTileService.requestTileSync(this)
    }

    fun applySavedBubbleAppearance(resetPosition: Boolean = false) {
        serviceScope.launch(Dispatchers.Main) {
            val savedOpacity = overlayWindowManager.getSavedBubbleOpacity()
            val savedSizeDp = overlayWindowManager.getSavedBubbleSizeDp()
            val newPx = overlayWindowManager.dpToPx(savedSizeDp)
            lensGestureController.updateNormalSize(newPx)
            val p = overlayWindowManager.bubbleParams ?: return@launch
            if (lensGestureController.isDockedToEdge || lensGestureController.isHiddenForPill) {
                lensGestureController.restoreFullBubbleAppearance(bubbleView, p)
            }
            p.alpha = savedOpacity
            p.width = newPx
            p.height = newPx
            if (resetPosition) {
                p.x = overlayWindowManager.safeRestingLeftX()
                p.y = overlayWindowManager.screenHeight / 3
                overlayWindowManager.clampInsideScreen(p, newPx, newPx)
            } else {
                overlayWindowManager.clampInsideScreen(p, newPx, newPx)
            }
            bubbleView?.layoutParams?.width = newPx
            bubbleView?.layoutParams?.height = newPx
            overlayWindowManager.updateViewLayoutSafe(bubbleView, p)
            if (!isHubOpen && !isHiddenBySensitiveApp && !isPausedByUser) {
                lensGestureController.startIdleTimer(bubbleView, p, isOverlayOpen = false)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PAUSE -> {
                setPausedByUser(!isPausedByUser)
                return START_STICKY
            }
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    buildNotification(),
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, buildNotification())
            }
        } catch (e: Exception) {
            Logger.e("Error starting foreground service", e, TAG)
            startForeground(NOTIFICATION_ID, buildNotification())
        }

        isRunning = true
        isPausedByUser = false
        SmartLensManager.updateLensActive(true)
        SmartLensTileService.requestTileSync(this)

        if (bubbleView == null) {
            setupFloatingBubble()
        } else {
            reattachBubbleIfAllowed()
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (isRunning) {
            // Let Android manage the active foreground service without scheduling background AlarmManager restarts
            // (avoids ForegroundServiceStartNotAllowedException on Android 12+ / targetSdk 36).
            Logger.i("Task removed from recents while Floating Smart Lens foreground service is active", TAG)
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND) {
            frameDiffEngine.reset()
            Logger.i("Trimmed ephemeral vision buffers for memory level $level", TAG)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlayWindowManager.updateScreenDimensions()
        val p = overlayWindowManager.bubbleParams
        if (p != null) {
            if (lensGestureController.currentState == LensGestureController.BubbleVisualState.DOCKED_EDGE_ARROW) {
                val targetX = if (lensGestureController.dockedEdge == EdgeDockHandleView.DockEdge.LEFT) {
                    overlayWindowManager.dockHandleLeftX()
                } else {
                    overlayWindowManager.dockHandleRightX()
                }
                val minY = (overlayWindowManager.cutoutInsetTop + overlayWindowManager.dpToPx(8f)).coerceAtLeast(0)
                val maxY = (overlayWindowManager.screenHeight - overlayWindowManager.cutoutInsetBottom - p.height - overlayWindowManager.dpToPx(16f))
                    .coerceAtLeast(minY)
                p.x = targetX
                p.y = p.y.coerceIn(minY, maxY)
                overlayWindowManager.updateViewLayoutSafe(bubbleView, p)
            } else {
                overlayWindowManager.clampInsideScreen(p, p.width, p.height)
                overlayWindowManager.updateViewLayoutSafe(bubbleView, p)
            }
        }
        if (isHubOpen) {
            repositionHub()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        isPausedByUser = false
        if (activeInstance == this) {
            activeInstance = null
        }
        invalidatePendingOcr()
        snipConfirmJob?.cancel()
        snipConfirmJob = null
        lensGestureController.destroy(bubbleView)
        stateCoordinator.destroy()
        serviceScope.cancel()
        overlayLifecycleOwner?.destroy()
        overlayLifecycleOwner = null
        audioBridge.destroy()
        removeViews()
        SmartLensManager.updateLensActive(false)
        SmartLensTileService.requestTileSync(this)
        Logger.i("FloatingSmartLensService destroyed", TAG)
    }

    // ==========================================
    // BUBBLE SETUP & GESTURE CALLBACKS
    // ==========================================
    @SuppressLint("ClickableViewAccessibility")
    private fun setupFloatingBubble() {
        val savedSizeDp = overlayWindowManager.getSavedBubbleSizeDp()
        val savedOpacity = overlayWindowManager.getSavedBubbleOpacity()
        val sizePx = overlayWindowManager.dpToPx(savedSizeDp)
        lensGestureController.updateNormalSize(sizePx)

        val params = overlayWindowManager.createBubbleLayoutParams(sizePx).apply {
            alpha = savedOpacity
        }

        val bubbleFrame = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(sizePx, sizePx)
            contentDescription = SmartLensAccessibilityService.SIGMA_OVERLAY_IGNORE_TAG
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            if (isHiddenBySensitiveApp) {
                visibility = View.GONE
            }
        }

        val normalView = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            val shape = GradientDrawable().apply {
                this.shape = GradientDrawable.OVAL
                colors = intArrayOf(Color.parseColor("#6366F1"), Color.parseColor("#A855F7"), Color.parseColor("#EC4899"))
                orientation = GradientDrawable.Orientation.TL_BR
                setStroke(overlayWindowManager.dpToPx(2.5f), Color.WHITE)
            }
            background = shape
            elevation = overlayWindowManager.dpToPx(12f).toFloat()

            val iconView = TextView(context).apply {
                text = "Σ"
                textSize = 24f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }
            addView(
                iconView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER
                )
            )

            // Active offline lens indicator dot
            val badgeView = View(context).apply {
                val badgeShape = GradientDrawable().apply {
                    this.shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#10B981"))
                    setStroke(overlayWindowManager.dpToPx(1.2f), Color.WHITE)
                }
                background = badgeShape
            }
            val badgeSize = overlayWindowManager.dpToPx(11f)
            val badgeParams = FrameLayout.LayoutParams(badgeSize, badgeSize).apply {
                gravity = Gravity.TOP or Gravity.END
                setMargins(0, overlayWindowManager.dpToPx(2f), overlayWindowManager.dpToPx(2f), 0)
            }
            addView(badgeView, badgeParams)
        }
        bubbleNormalContainer = normalView

        val hoverLens = HoverLensView(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            visibility = View.GONE
        }
        hoverLensView = hoverLens

        val dockHandle = EdgeDockHandleView(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            visibility = View.GONE
        }
        edgeDockHandleView = dockHandle

        bubbleFrame.addView(normalView)
        bubbleFrame.addView(hoverLens)
        bubbleFrame.addView(dockHandle)

        lensGestureController.attachTouchListener(bubbleFrame, params)
        overlayWindowManager.attachPersistentGestureExclusion(bubbleFrame)

        bubbleView = bubbleFrame
        if (!isHiddenBySensitiveApp && !isPausedByUser) {
            overlayWindowManager.addViewSafe(bubbleFrame, params)
            lensGestureController.startIdleTimer(bubbleFrame, params, isOverlayOpen = false)
        }
    }

    override fun onBubbleClicked() {
        hideMiniAnswerPill()
        if (isHubOpen) {
            closeHub()
        } else {
            val p = overlayWindowManager.bubbleParams
            val scanX = p?.let { it.x + overlayWindowManager.dpToPx(28f) } ?: (overlayWindowManager.screenWidth / 2)
            val scanY = p?.let { it.y + overlayWindowManager.dpToPx(28f) } ?: (overlayWindowManager.screenHeight / 3)

            val acc = SmartLensAccessibilityService.instance
            val textNear = acc?.extractTextAtPosition(scanX, scanY)
                ?: lastHoverDetectedText

            val analysis = ContextAnalyzer.analyze(textNear)
            stateCoordinator.screenContext.value = analysis
            stateCoordinator.equation.value = if (analysis.isMath) analysis.rawText else ""
            stateCoordinator.solution.value = null
            stateCoordinator.isLoading.value = false

            openHub(FloatingOverlayMode.RADIAL_QUICK_MENU)
        }
    }

    override fun onBubbleLongPressed() {
        cancelHoverDwellOcr()
        hideMiniAnswerPill()
        forceRemoveDragHudTooltip()
        val isHi = stateCoordinator.getLanguage() == "hi"
        Toast.makeText(
            this,
            if (isHi) "Σ त्वरित स्क्रीन कैप्चर..." else "Σ Quick Screen Capture...",
            Toast.LENGTH_SHORT
        ).show()
        actionRouter.execute(FloatingAction.CAPTURE)
    }

    private fun showDragHudTooltip(x: Int, y: Int) {
        val isHi = stateCoordinator.getLanguage() == "hi"
        val existing = dragHudTooltipView
        isDragHudHiding = false
        if (existing == null) {
            val hud = FloatingDragHudTooltipView(this).apply { setLanguage(isHi) }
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

    private fun hideDragHudTooltip() {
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

    private fun forceRemoveDragHudTooltip() {
        isDragHudHiding = false
        dragHudTooltipView?.let { hud ->
            hud.cancelImmediate()
            overlayWindowManager.removeViewSafe(hud)
        }
        dragHudTooltipView = null
    }

    override fun onBubbleDragStarted() {
        cancelHoverDwellOcr()
        hideMiniAnswerPill(restoreBubble = false)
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
            val sol = com.sigmamath.solver.data.engine.SmartMathEngine.solveOrNull(
                norm,
                stateCoordinator.getLanguage()
            )
            if (sol != null &&
                !com.sigmamath.solver.data.engine.SmartMathEngine.isOfflineLimited(sol) &&
                com.sigmamath.solver.domain.usecase.SolveMathUseCase.isMathematicallyValid(sol, norm)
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
        if (!isRunning || isHiddenBySensitiveApp || isPausedByUser) return

        // Skip dwell OCR if reticle is simply resting near screen edge band
        val edgeBand = overlayWindowManager.dpToPx(48f)
        val isNearEdge = targetX <= overlayWindowManager.cutoutInsetLeft + edgeBand ||
            targetX >= overlayWindowManager.screenWidth - overlayWindowManager.cutoutInsetRight - edgeBand
        if (isNearEdge) {
            cancelHoverDwellOcr()
            return
        }

        val dwellSlopPx = overlayWindowManager.dpToPx(24f).toFloat()
        if (lastHoverFromOcr && lastHoverDetectedContext != null) {
            val distFromLocked = kotlin.math.hypot((targetX - lastHoverOcrX).toDouble(), (targetY - lastHoverOcrY).toDouble())
            if (distFromLocked <= dwellSlopPx) {
                overlayWindowManager.updateHudPosition(dragHudTooltipView, targetX.toInt(), targetY.toInt())
                return
            }
        }

        val movedSinceAnchor = dwellAnchorX < 0f ||
            kotlin.math.hypot((targetX - dwellAnchorX).toDouble(), (targetY - dwellAnchorY).toDouble()) > dwellSlopPx
        if (!movedSinceAnchor && hoverDwellOcrJob?.isActive == true) {
            return
        }

        dwellAnchorX = targetX
        dwellAnchorY = targetY
        cancelHoverDwellOcr()

        val myEpoch = ++ocrRequestEpoch
        hoverDwellOcrJob = serviceScope.launch(Dispatchers.Main) {
            kotlinx.coroutines.delay(520L)
            if (ocrRequestEpoch != myEpoch || !lensGestureController.isDragging || isHiddenBySensitiveApp || isPausedByUser || !isRunning) {
                return@launch
            }
            val now = android.os.SystemClock.elapsedRealtime()
            val remainingCooldown = 1200L - (now - lastDwellOcrTimestampMs)
            if (remainingCooldown > 0L) {
                kotlinx.coroutines.delay(remainingCooldown)
            }
            if (ocrRequestEpoch != myEpoch || !lensGestureController.isDragging || isHiddenBySensitiveApp || isPausedByUser || !isRunning) {
                return@launch
            }

            lastDwellOcrTimestampMs = android.os.SystemClock.elapsedRealtime()
            dragHudTooltipView?.showScanningOcrState()

            val screenW = overlayWindowManager.screenWidth
            val screenH = overlayWindowManager.screenHeight
            val isLandscape = screenW > screenH
            val boxW = if (isLandscape) overlayWindowManager.dpToPx(380f).coerceAtMost(screenW - 32) else overlayWindowManager.dpToPx(310f).coerceAtMost(screenW - 24)
            val boxH = if (isLandscape) overlayWindowManager.dpToPx(140f).coerceAtMost(screenH - 40) else overlayWindowManager.dpToPx(150f).coerceAtMost(screenH - 80)

            val prevBubbleVis = bubbleView?.visibility ?: View.VISIBLE
            val prevHudVis = dragHudTooltipView?.visibility ?: View.VISIBLE
            bubbleView?.visibility = View.INVISIBLE
            dragHudTooltipView?.visibility = View.INVISIBLE
            awaitCleanCompositorFrames(frameCount = 1)

            if (ocrRequestEpoch != myEpoch || !lensGestureController.isDragging || isHiddenBySensitiveApp || !isRunning) {
                if (!isHiddenBySensitiveApp) {
                    bubbleView?.visibility = prevBubbleVis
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
                        if (!isHiddenBySensitiveApp && isRunning) {
                            bubbleView?.visibility = View.VISIBLE
                            if (lensGestureController.isDragging) {
                                dragHudTooltipView?.visibility = View.VISIBLE
                            }
                        }
                    }
                },
                onResult = { ocrContext, croppedBitmap ->
                    try {
                        val previewAns = if (ocrContext != null && ocrContext.isMath) {
                            computeInstantPreviewAnswer(ocrContext.text)
                        } else {
                            null
                        }
                        serviceScope.launch(Dispatchers.Main) {
                            if (ocrRequestEpoch != myEpoch || !lensGestureController.isDragging || isHiddenBySensitiveApp || !isRunning) {
                                return@launch
                            }
                            if (ocrContext != null && ocrContext.text.isNotBlank()) {
                                lastHoverDetectedContext = ocrContext
                                lastHoverDetectedText = ocrContext.text
                                lastHoverFromOcr = true
                                lastHoverOcrX = targetX
                                lastHoverOcrY = targetY
                                updateDragHudContext(
                                    text = ocrContext.text,
                                    scope = ocrContext.scope,
                                    previewAnswer = previewAns,
                                    x = targetX.toInt(),
                                    y = targetY.toInt()
                                )
                                hoverLensView?.setLockState(
                                    if (ocrContext.isMath) HoverLensView.LensLockState.MATH_LOCKED
                                    else HoverLensView.LensLockState.TEXT_LOCKED
                                )
                            } else {
                                updateDragHudContext(null, null, null, targetX.toInt(), targetY.toInt())
                                hoverLensView?.setLockState(HoverLensView.LensLockState.SEARCHING)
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

    override fun onBubbleDragMoved(rawX: Float, rawY: Float) {
        // Always update HUD position smoothly at 60fps above the lifted magnifier reticle
        if (dragHudTooltipView != null && !isDragHudHiding) {
            overlayWindowManager.updateHudPosition(dragHudTooltipView, rawX.toInt(), rawY.toInt())
        }

        // Throttle Accessibility AST traversal (~55ms + 8px movement delta) to keep dragging butter-smooth
        val nowMs = android.os.SystemClock.elapsedRealtime()
        val movedDist = if (lastDragScanX < 0f) Double.MAX_VALUE
        else kotlin.math.hypot((rawX - lastDragScanX).toDouble(), (rawY - lastDragScanY).toDouble())
        if (nowMs - lastDragScanTimestampMs < 55L && movedDist < 12.0 && lastHoverDetectedContext != null) {
            return
        }
        lastDragScanTimestampMs = nowMs
        lastDragScanX = rawX
        lastDragScanY = rawY

        val acc = SmartLensAccessibilityService.instance
        val contextResult = acc?.scanContextNearPoint(rawX, rawY)

        if (contextResult != null && contextResult.text.isNotBlank()) {
            cancelHoverDwellOcr()
            lastHoverFromOcr = false
            lastHoverDetectedContext = contextResult
            lastHoverDetectedText = contextResult.text

            val previewAns = if (contextResult.isMath) {
                computeInstantPreviewAnswer(contextResult.text)
            } else {
                null
            }
            updateDragHudContext(
                text = contextResult.text,
                scope = contextResult.scope,
                previewAnswer = previewAns,
                x = rawX.toInt(),
                y = rawY.toInt()
            )
            hoverLensView?.setLockState(
                if (contextResult.isMath) HoverLensView.LensLockState.MATH_LOCKED
                else HoverLensView.LensLockState.TEXT_LOCKED
            )
        } else {
            val dwellSlopPx = overlayWindowManager.dpToPx(24f).toFloat()
            val keepLockedOcr = lastHoverFromOcr && lastHoverDetectedContext != null &&
                kotlin.math.hypot((rawX - lastHoverOcrX).toDouble(), (rawY - lastHoverOcrY).toDouble()) <= dwellSlopPx

            if (keepLockedOcr) {
                overlayWindowManager.updateHudPosition(dragHudTooltipView, rawX.toInt(), rawY.toInt())
            } else {
                lastHoverDetectedContext = null
                lastHoverDetectedText = null
                lastHoverFromOcr = false
                updateDragHudContext(null, null, null, rawX.toInt(), rawY.toInt())
                hoverLensView?.setLockState(HoverLensView.LensLockState.SEARCHING)
                scheduleHoverDwellOcrPreview(rawX, rawY)
            }
        }
    }

    /**
     * Updates the bubble's resting edge coordinates quietly (while hidden for Pill) so that when
     * the Pill closes, the bubble smoothly reappears at the nearest safe screen edge.
     */
    private fun prepareBubbleRestingEdgeForPillRestore(bubbleX: Int, bubbleY: Int) {
        val p = overlayWindowManager.bubbleParams ?: return
        val normalPx = lensGestureController.getNormalSizePx()
        val isLeft = (bubbleX + normalPx / 2) < overlayWindowManager.screenWidth / 2
        val targetX = if (overlayWindowManager.isEdgeSnapEnabled()) {
            if (isLeft) overlayWindowManager.safeRestingLeftX()
            else overlayWindowManager.safeRestingRightX(normalPx)
        } else {
            bubbleX
        }
        p.x = targetX
        p.y = bubbleY
        overlayWindowManager.clampInsideScreen(p, normalPx, normalPx)
        overlayWindowManager.saveBubblePosition(p.x, p.y)
    }

    override fun onBubbleDropped(dropX: Int, dropY: Int, bubbleX: Int, bubbleY: Int) {
        cancelHoverDwellOcr()
        hideDragHudTooltip()
        lastTargetAnchorX = dropX
        lastTargetAnchorY = dropY
        val detectedCtx = lastHoverDetectedContext
        lastHoverFromOcr = false

        if (detectedCtx != null && detectedCtx.text.isNotBlank()) {
            prepareBubbleRestingEdgeForPillRestore(bubbleX, bubbleY)
            if (detectedCtx.isMath) {
                val normalized = EquationNormalizer.normalize(detectedCtx.text).ifBlank { detectedCtx.text }
                presentMiniAnswer(normalized)
            } else {
                presentTextPreviewPill(detectedCtx.text, detectedCtx.scope)
            }
            return
        }

        val edgeBand = overlayWindowManager.dpToPx(64f)
        val isRestingEdgeDrop = bubbleX <= overlayWindowManager.safeRestingLeftX() + edgeBand ||
            bubbleX >= overlayWindowManager.screenWidth - overlayWindowManager.cutoutInsetRight - edgeBand
        if (isRestingEdgeDrop) {
            // User repositioned the bubble near the screen edge — snap cleanly & dock after 3s
            lensGestureController.snapBubbleToEdge(bubbleView, overlayWindowManager.bubbleParams, bubbleX, bubbleY)
        } else {
            handleDragAndAimDrop(dropX, dropY, bubbleX, bubbleY)
        }
    }

    override fun onTransformToHoverLens(isHover: Boolean, newSizePx: Int) {
        val p = overlayWindowManager.bubbleParams ?: return
        val frame = bubbleView as? FrameLayout ?: return

        p.width = newSizePx
        p.height = newSizePx
        frame.layoutParams.width = newSizePx
        frame.layoutParams.height = newSizePx

        edgeDockHandleView?.visibility = View.GONE
        if (isHover) {
            frame.visibility = View.VISIBLE
            frame.alpha = 1.0f
            bubbleNormalContainer?.visibility = View.GONE
            hoverLensView?.visibility = View.VISIBLE
            hoverLensView?.setLockState(HoverLensView.LensLockState.SEARCHING)
        } else {
            hoverLensView?.setLockState(HoverLensView.LensLockState.SEARCHING)
            hoverLensView?.visibility = View.GONE
            bubbleNormalContainer?.visibility = View.VISIBLE
        }

        overlayWindowManager.updateViewLayoutSafe(frame, p)
    }

    override fun onEdgeDockVisualChanged(
        isDocked: Boolean,
        edge: EdgeDockHandleView.DockEdge,
        newWidthPx: Int,
        newHeightPx: Int
    ) {
        edgeDockHandleView?.dockEdge = edge
        if (isDocked) {
            bubbleNormalContainer?.visibility = View.GONE
            hoverLensView?.visibility = View.GONE
            edgeDockHandleView?.visibility = View.VISIBLE
        } else {
            edgeDockHandleView?.visibility = View.GONE
            if (!lensGestureController.isDragging) {
                bubbleNormalContainer?.visibility = View.VISIBLE
            }
        }
    }

    private fun handleDragAndAimDrop(dropX: Int, dropY: Int, currentBubbleX: Int, currentBubbleY: Int) {
        val accessibility = SmartLensAccessibilityService.instance
        val isHi = stateCoordinator.getLanguage() == "hi"

        if (!throttlingCoordinator.canExecuteScan()) {
            lensGestureController.snapBubbleToEdge(bubbleView, overlayWindowManager.bubbleParams, currentBubbleX, currentBubbleY)
            return
        }

        val detectedCtx = accessibility?.scanContextNearPoint(dropX.toFloat(), dropY.toFloat())
        if (detectedCtx != null && detectedCtx.text.isNotBlank()) {
            prepareBubbleRestingEdgeForPillRestore(currentBubbleX, currentBubbleY)
            if (detectedCtx.isMath && InputIntelligenceManager.SensitiveClipboardFilter.isSafeMathExpression(detectedCtx.text)) {
                val normalized = EquationNormalizer.normalize(detectedCtx.text).ifBlank { detectedCtx.text }
                presentMiniAnswer(normalized)
            } else {
                presentTextPreviewPill(detectedCtx.text, detectedCtx.scope)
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
                        if (!isRunning || isHiddenBySensitiveApp) return@launch
                        if (ocrCtx != null && ocrCtx.text.isNotBlank()) {
                            prepareBubbleRestingEdgeForPillRestore(currentBubbleX, currentBubbleY)
                            if (ocrCtx.isMath) {
                                presentMiniAnswer(ocrCtx.text)
                            } else {
                                presentTextPreviewPill(ocrCtx.text, ocrCtx.scope)
                            }
                        } else {
                            Toast.makeText(
                                this@FloatingSmartLensService,
                                if (isHi) "कोई टेक्स्ट या गणितीय सवाल नहीं मिला" else "No text or math detected at target",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                } finally {
                    try {
                        if (croppedBitmap != null && !croppedBitmap.isRecycled) {
                            croppedBitmap.recycle()
                        }
                    } catch (_: Exception) {}
                }
            }
        } else {
            Toast.makeText(this@FloatingSmartLensService, if (isHi) "कृपया सेटिंग्स से एक्सेसिबिलिटी सेवा चालू करें" else "Please enable Accessibility Service in Settings", Toast.LENGTH_LONG).show()
        }

        lensGestureController.snapBubbleToEdge(bubbleView, overlayWindowManager.bubbleParams, currentBubbleX, currentBubbleY)
    }

    // ==========================================
    // FLOATING MINI ANSWER PILL ("छोटी स्क्रीन में उत्तर")
    // ==========================================
    private fun presentMiniAnswer(detectedMath: String) {
        if (isHiddenBySensitiveApp || !isRunning) return
        val isHi = stateCoordinator.getLanguage() == "hi"
        val normalized = EquationNormalizer.normalize(detectedMath)
        val cleanEq = if (normalized.isNotBlank()) normalized else detectedMath.trim()
        if (cleanEq.isBlank()) return

        val myPillEpoch = ++miniPillRequestEpoch
        stateCoordinator.syncMathEngineNow()

        // 1. Try instantaneous validated local on-device solve (< 5ms)
        val localSolution = try {
            val candidate = com.sigmamath.solver.data.engine.SmartMathEngine.solveOrNull(
                cleanEq,
                if (isHi) "hi" else "en"
            )
            if (candidate != null &&
                !com.sigmamath.solver.data.engine.SmartMathEngine.isOfflineLimited(candidate) &&
                com.sigmamath.solver.domain.usecase.SolveMathUseCase.isMathematicallyValid(candidate, cleanEq)
            ) {
                candidate
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }

        if (localSolution != null && localSolution.finalAnswer.isNotBlank()) {
            showMiniAnswerPill(cleanEq, localSolution.finalAnswer, isCalculating = false, isError = false)
            stateCoordinator.executeSolve(cleanEq) { sol ->
                if (miniPillRequestEpoch == myPillEpoch && !isHiddenBySensitiveApp && sol != null &&
                    !com.sigmamath.solver.data.engine.SmartMathEngine.isOfflineLimited(sol) &&
                    com.sigmamath.solver.domain.usecase.SolveMathUseCase.isMathematicallyValid(sol, cleanEq) &&
                    sol.finalAnswer.isNotBlank() && sol.finalAnswer != localSolution.finalAnswer
                ) {
                    miniAnswerPillView?.setSolution(cleanEq, sol.finalAnswer, isCalculating = false, isError = false)
                }
            }
        } else {
            showMiniAnswerPill(cleanEq, null, isCalculating = true, isError = false)
            stateCoordinator.executeSolve(cleanEq) { sol ->
                if (miniPillRequestEpoch != myPillEpoch || isHiddenBySensitiveApp) return@executeSolve
                val pill = miniAnswerPillView ?: return@executeSolve
                val isValid = sol != null &&
                    !com.sigmamath.solver.data.engine.SmartMathEngine.isOfflineLimited(sol) &&
                    com.sigmamath.solver.domain.usecase.SolveMathUseCase.isMathematicallyValid(sol, cleanEq) &&
                    sol.finalAnswer.isNotBlank()
                if (isValid && sol != null) {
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

    private fun presentTextPreviewPill(detectedText: String, scope: TextRecognitionScope) {
        if (isHiddenBySensitiveApp || !isRunning) return
        val cleanText = detectedText.trim()
        if (cleanText.isBlank()) return
        miniPillRequestEpoch++
        ensureMiniPillMounted()
        miniAnswerPillView?.setTextPreview(cleanText, scope)
    }

    private fun ensureMiniPillMounted() {
        if (isHiddenBySensitiveApp || !isRunning) return
        closeHub() // Ensure full window does not cover the screen
        // Immediately hide the floating bubble while the Answer / Text Pill is visible
        lensGestureController.hideBubbleForPill(bubbleView)

        val p = overlayWindowManager.bubbleParams ?: return
        val isLeftEdge = p.x < overlayWindowManager.screenWidth / 2
        val isHi = stateCoordinator.getLanguage() == "hi"

        if (miniAnswerPillView == null) {
            val pillParams = overlayWindowManager.createPillLayoutParams(p.x, p.y, isLeftEdge)

            val newPill = FloatingMiniAnswerPillView(
                context = this,
                isHindi = isHi,
                onOpenSteps = { activeProblem ->
                    val wasError = miniAnswerPillView?.isErrorState() == true
                    val wasTextMode = miniAnswerPillView?.isTextPreviewMode() == true
                    hideMiniAnswerPill(restoreBubble = false)
                    if (wasError || (wasTextMode && !EquationNormalizer.isLikelyMathExpression(activeProblem))) {
                        stateCoordinator.equation.value = activeProblem
                        stateCoordinator.solution.value = null
                        openHub(FloatingOverlayMode.QUICK_MENU)
                    } else {
                        openHub(FloatingOverlayMode.SOLUTION_DIALOG)
                        stateCoordinator.executeSolve(activeProblem)
                    }
                },
                onAutoFill = { ans ->
                    val filled = SmartLensAccessibilityService.instance?.autoFillAnswer(
                        answer = ans,
                        anchorX = lastTargetAnchorX,
                        anchorY = lastTargetAnchorY
                    ) ?: false
                    if (!filled) {
                        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                        clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("SigmaMath", ans))
                    }
                    Toast.makeText(
                        this@FloatingSmartLensService,
                        if (filled) (if (isHi) "सक्रिय उत्तर बॉक्स में स्वतः भरा गया! ($ans)" else "Auto-Filled: $ans")
                        else (if (isHi) "कोई सक्रिय बॉक्स नहीं मिला — उत्तर कॉपी किया गया: $ans" else "No active input focused — copied: $ans"),
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onExplain = { prob ->
                    hideMiniAnswerPill(restoreBubble = false)
                    openHub(FloatingOverlayMode.SOLUTION_DIALOG)
                    Toast.makeText(
                        this@FloatingSmartLensService,
                        if (isHi) "🔊 स्टेप-बाय-स्टेप समझा रहे हैं..." else "🔊 Explaining step-by-step...",
                        Toast.LENGTH_SHORT
                    ).show()
                    stateCoordinator.executeSolve(prob) { sol ->
                        if (sol != null && !com.sigmamath.solver.data.engine.SmartMathEngine.isOfflineLimited(sol)) {
                            audioBridge.getEngine().speakSolution(sol)
                        }
                    }
                },
                onCopyText = { text ->
                    stateCoordinator.copyToClipboard(text, "SigmaMath Text")
                    Toast.makeText(
                        this@FloatingSmartLensService,
                        if (isHi) "टेक्स्ट कॉपी किया गया" else "Text copied!",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onDismiss = {
                    hideMiniAnswerPill(restoreBubble = true)
                }
            )
            // Re-clamp Y once real multi-line height is measured so the bottom never clips
            newPill.addOnLayoutChangeListener { v, _, top, _, bottom, _, oldTop, _, oldBottom ->
                val measuredH = bottom - top
                val oldH = oldBottom - oldTop
                if (measuredH > 0 && measuredH != oldH) {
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
            miniAnswerPillView = newPill
            overlayWindowManager.addViewSafe(newPill, pillParams)
        } else {
            overlayWindowManager.updatePillPosition(miniAnswerPillView, p.x, p.y, isLeftEdge)
        }
    }

    private fun showMiniAnswerPill(
        problem: String,
        answer: String?,
        isCalculating: Boolean = false,
        isError: Boolean = false
    ) {
        if (isHiddenBySensitiveApp || !isRunning) return
        ensureMiniPillMounted()
        miniAnswerPillView?.setSolution(problem, answer, isCalculating, isError)
    }

    private fun hideMiniAnswerPill(restoreBubble: Boolean = true) {
        miniPillRequestEpoch++
        val hadPill = miniAnswerPillView != null
        if (hadPill) {
            val v = miniAnswerPillView
            miniAnswerPillView = null
            v?.animateExit {
                overlayWindowManager.removeViewSafe(v)
                if (restoreBubble && isRunning && !isHiddenBySensitiveApp && !isPausedByUser && !isHubOpen) {
                    lensGestureController.restoreBubbleAfterPill(
                        bubbleView = bubbleView,
                        params = overlayWindowManager.bubbleParams,
                        isHubOpen = isHubOpen
                    )
                }
            }
        } else if (restoreBubble && lensGestureController.isHiddenForPill && isRunning && !isHiddenBySensitiveApp && !isPausedByUser && !isHubOpen) {
            lensGestureController.restoreBubbleAfterPill(
                bubbleView = bubbleView,
                params = overlayWindowManager.bubbleParams,
                isHubOpen = isHubOpen
            )
        }
    }

    private fun forceRemoveMiniAnswerPill() {
        miniPillRequestEpoch++
        miniAnswerPillView?.let { v ->
            miniAnswerPillView = null
            v.cancelImmediate()
            overlayWindowManager.removeViewSafe(v)
        }
        if (lensGestureController.isHiddenForPill && isRunning && !isHiddenBySensitiveApp && !isPausedByUser && !isHubOpen) {
            lensGestureController.restoreBubbleAfterPill(
                bubbleView = bubbleView,
                params = overlayWindowManager.bubbleParams,
                isHubOpen = isHubOpen
            )
        }
    }

    // ==========================================
    // FLOATING HUB & JETPACK COMPOSE WORKSPACE
    // ==========================================
    fun openHub(mode: FloatingOverlayMode = FloatingOverlayMode.QUICK_MENU) {
        if (isHiddenBySensitiveApp) return
        hideMiniAnswerPill(restoreBubble = false)
        lensGestureController.cancelIdleTimer()
        stateCoordinator.refreshLanguageFromPreferences()
        stateCoordinator.overlayMode.value = mode
        if (hubView != null) {
            hubView?.visibility = View.VISIBLE
            overlayLifecycleOwner?.onShow()
            isHubOpen = true
            updateHubDimensions(mode)
            return
        }

        val (w, h) = overlayWindowManager.getDimensionsForMode(mode)
        val params = overlayWindowManager.createHubLayoutParams(w, h)
        hubView = createHubComposeView()
        val added = overlayWindowManager.addViewSafe(hubView!!, params)
        if (!added) {
            closeHub()
            return
        }
        isHubOpen = true

        stateCoordinator.loadRecentProblems()
    }

    internal fun updateHubDimensions(mode: FloatingOverlayMode) {
        val p = overlayWindowManager.hubParams ?: return
        val v = hubView ?: return
        val (w, h) = overlayWindowManager.getDimensionsForMode(mode)
        p.width = w
        p.height = h
        overlayWindowManager.updateViewLayoutSafe(v, p)
    }

    private fun repositionHub() {
        updateHubDimensions(stateCoordinator.overlayMode.value)
    }

    fun closeHub() {
        isHubPinned = false
        invalidatePendingOcr()
        audioBridge.stop()
        stateCoordinator.cancelActiveSolve()
        if (hubView != null) {
            overlayWindowManager.removeViewSafe(hubView)
            hubView = null
        }
        overlayLifecycleOwner?.destroy()
        overlayLifecycleOwner = null
        isHubOpen = false
        if (!isHiddenBySensitiveApp && !isPausedByUser && isRunning) {
            if (lensGestureController.isHiddenForPill) {
                lensGestureController.restoreBubbleAfterPill(
                    bubbleView = bubbleView,
                    params = overlayWindowManager.bubbleParams,
                    isHubOpen = false
                )
            } else {
                lensGestureController.startIdleTimer(bubbleView, overlayWindowManager.bubbleParams, isOverlayOpen = false)
            }
        }
    }

    private fun createHubComposeView(): View {
        val composeView = ComposeView(this).apply {
            contentDescription = SmartLensAccessibilityService.SIGMA_OVERLAY_IGNORE_TAG
        }
        val lifecycle = OverlayLifecycleOwner()
        lifecycle.attachToComposeView(composeView)
        overlayLifecycleOwner = lifecycle

        composeView.viewTreeObserver.addOnWindowFocusChangeListener { hasFocus ->
            if (hasFocus && isHubOpen && !isHiddenBySensitiveApp) {
                // On Android 10+ (API 29+), clipboard read requires window input focus.
                // Automatically inspect clipboard safely the instant the focusable Hub gains focus.
                composeView.postDelayed({
                    if (isHubOpen && composeView.hasWindowFocus()) {
                        stateCoordinator.refreshClipboardSuggestion()
                    }
                }, 60L)
            }
        }

        composeView.setContent {
            val mode by stateCoordinator.overlayMode
            val screenCtx by stateCoordinator.screenContext
            val solution by stateCoordinator.solution
            val equation by stateCoordinator.equation
            val isLoading by stateCoordinator.isLoading
            val errorMessage by stateCoordinator.errorMessage
            val recentList by stateCoordinator.recentProblems
            val isHindi by stateCoordinator.isHindiState
            val clipboardSuggestion by stateCoordinator.clipboardMathSuggestion
            val voiceTriggerSeq by autoStartVoiceSeq
            var pinnedState by remember { mutableStateOf(isHubPinned) }

            FloatingQuickMenuAndSolutionDialog(
                mode = mode,
                screenContext = screenCtx,
                currentEquation = equation,
                currentSolution = solution,
                isLoading = isLoading,
                audioTutorEngine = audioBridge.getEngine(),
                recentProblems = recentList,
                autoStartVoiceSeq = voiceTriggerSeq,
                isPinned = pinnedState,
                onPinToggle = {
                    val nextPinned = !pinnedState
                    pinnedState = nextPinned
                    isHubPinned = nextPinned
                    overlayWindowManager.hubParams?.let { p ->
                        if (nextPinned) {
                            // Release input focus + background dim so underlying apps keep Back & Keyboard control
                            p.flags = (p.flags and android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND.inv()) or
                                android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            p.dimAmount = 0f
                        } else {
                            p.flags = (p.flags and android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()) or
                                android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND
                            p.dimAmount = 0.25f
                        }
                        overlayWindowManager.updateViewLayoutSafe(hubView, p)
                    }
                },
                onSolveEquation = { eq ->
                    invalidatePendingOcr()
                    audioBridge.stop()
                    stateCoordinator.overlayMode.value = FloatingOverlayMode.SOLUTION_DIALOG
                    updateHubDimensions(FloatingOverlayMode.SOLUTION_DIALOG)
                    stateCoordinator.executeSolve(eq)
                },
                onActionSelected = { actionId, targetText ->
                    handleSigmaAction(actionId, targetText)
                },
                onScanScreen = { performScreenScan() },
                onAreaSnip = { startAreaSnip() },
                onClipboardSolve = { performClipboardSolve() },
                onLiveCamera = { openLiveCamera() },
                onOpenHistory = {
                    invalidatePendingOcr()
                    audioBridge.stop()
                    stateCoordinator.cancelActiveSolve()
                    stateCoordinator.overlayMode.value = FloatingOverlayMode.HISTORY_SHEET
                    updateHubDimensions(FloatingOverlayMode.HISTORY_SHEET)
                },
                onClose = { closeHub() },
                onModeChange = { newMode ->
                    invalidatePendingOcr()
                    if (newMode != FloatingOverlayMode.SOLUTION_DIALOG) {
                        audioBridge.stop()
                    }
                    stateCoordinator.cancelActiveSolve()
                    stateCoordinator.overlayMode.value = newMode
                    updateHubDimensions(newMode)
                },
                onBubbleOpacityChange = { alpha ->
                    overlayWindowManager.saveBubbleOpacity(alpha)
                    overlayWindowManager.bubbleParams?.alpha = alpha
                    overlayWindowManager.updateViewLayoutSafe(bubbleView, overlayWindowManager.bubbleParams)
                },
                onBubbleSizeChange = { sizeDp ->
                    overlayWindowManager.saveBubbleSizeDp(sizeDp)
                    val newPx = overlayWindowManager.dpToPx(sizeDp)
                    lensGestureController.updateNormalSize(newPx)
                    overlayWindowManager.bubbleParams?.let { p ->
                        p.width = newPx
                        p.height = newPx
                        bubbleView?.layoutParams?.width = newPx
                        bubbleView?.layoutParams?.height = newPx
                        overlayWindowManager.updateViewLayoutSafe(bubbleView, p)
                    }
                },
                onResetBubblePosition = {
                    overlayWindowManager.resetBubblePosition()
                    applySavedBubbleAppearance(resetPosition = true)
                    Toast.makeText(
                        this@FloatingSmartLensService,
                        if (isHindi) "बबल की स्थिति रीसेट कर दी गई" else "Bubble position reset to default",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onStopFloatingService = {
                    closeHub()
                    stopSelf()
                },
                isHindiOverride = isHindi,
                onLanguageToggle = {
                    stateCoordinator.setLanguage(if (isHindi) "en" else "hi")
                },
                initialBubbleOpacity = overlayWindowManager.getSavedBubbleOpacity(),
                initialBubbleSizeDp = overlayWindowManager.getSavedBubbleSizeDp(),
                clipboardMathSuggestion = clipboardSuggestion,
                onDismissClipboardSuggestion = { stateCoordinator.clipboardMathSuggestion.value = null }
            )
        }
        composeView.setOnTouchListener { _, event ->
            if (event.action == android.view.MotionEvent.ACTION_OUTSIDE && !isHubPinned) {
                closeHub()
                true
            } else {
                false
            }
        }

        return composeView
    }

    private fun handleSigmaAction(actionId: SigmaActionId, targetText: String) {
        val textToProcess = targetText.ifBlank { stateCoordinator.equation.value }.trim()
        val isHi = stateCoordinator.getLanguage() == "hi"

        when (actionId) {
            SigmaActionId.SOLVE_MATH -> {
                stateCoordinator.overlayMode.value = FloatingOverlayMode.SOLUTION_DIALOG
                updateHubDimensions(FloatingOverlayMode.SOLUTION_DIALOG)
                stateCoordinator.executeSolve(textToProcess)
            }
            SigmaActionId.GRAPH_2D -> {
                stateCoordinator.equation.value = textToProcess.ifBlank { "y = x^2 - 4" }
                stateCoordinator.overlayMode.value = FloatingOverlayMode.GRAPH_DIALOG
                updateHubDimensions(FloatingOverlayMode.GRAPH_DIALOG)
            }
            SigmaActionId.AUTO_FILL -> {
                val answer = stateCoordinator.solution.value?.finalAnswer ?: textToProcess
                val filled = SmartLensAccessibilityService.instance?.autoFillAnswer(
                    answer = answer,
                    anchorX = lastTargetAnchorX,
                    anchorY = lastTargetAnchorY
                ) ?: false
                if (!filled && answer.isNotBlank()) {
                    stateCoordinator.copyToClipboard(answer)
                }
                Toast.makeText(
                    this,
                    if (filled) (if (isHi) "सक्रिय उत्तर बॉक्स में स्वतः भरा गया!" else "Auto-Filled into active field!")
                    else (if (isHi) "कोई सक्रिय बॉक्स नहीं मिला — उत्तर क्लिपबोर्ड में कॉपी किया गया" else "No active input focused — answer copied to clipboard"),
                    Toast.LENGTH_SHORT
                ).show()
            }
            SigmaActionId.AREA_SNIP -> startAreaSnip()
            SigmaActionId.OCR_SCAN -> performScreenScan()
            SigmaActionId.VOICE_INPUT -> {
                stateCoordinator.overlayMode.value = FloatingOverlayMode.QUICK_MENU
                updateHubDimensions(FloatingOverlayMode.QUICK_MENU)
                autoStartVoiceSeq.longValue = autoStartVoiceSeq.longValue + 1L
            }
            SigmaActionId.COPY_TEXT -> {
                stateCoordinator.copyToClipboard(textToProcess)
                Toast.makeText(this, if (isHi) "टेक्स्ट कॉपी किया गया" else "Text copied!", Toast.LENGTH_SHORT).show()
            }
            SigmaActionId.OPEN_FULL_APP -> openFullApp()
        }
    }

    internal fun performScreenScan() {
        closeHub()
        if (isHiddenBySensitiveApp) return
        val myEpoch = ++ocrRequestEpoch
        val isHi = stateCoordinator.getLanguage() == "hi"
        val acc = SmartLensAccessibilityService.instance
        if (acc != null) {
            val detected = acc.extractMathEquationsFromScreen().firstOrNull()
            if (!detected.isNullOrBlank()) {
                openHub(FloatingOverlayMode.SOLUTION_DIALOG)
                stateCoordinator.executeSolve(detected)
                return
            }
            acc.extractMathWithOcrFullScreen { recognizedLines, bitmap ->
                try {
                    val bestMath = recognizedLines.firstOrNull { it.isNotBlank() && EquationNormalizer.isLikelyMathExpression(it) }
                        ?: SmartLensAccessibilityService.selectBestOcrMathCandidate(recognizedLines.joinToString("\n"))
                    serviceScope.launch(Dispatchers.Main) {
                        if (ocrRequestEpoch != myEpoch || isHiddenBySensitiveApp || !isRunning) return@launch
                        if (!bestMath.isNullOrBlank()) {
                            openHub(FloatingOverlayMode.SOLUTION_DIALOG)
                            stateCoordinator.executeSolve(EquationNormalizer.normalize(bestMath).ifBlank { bestMath })
                        } else {
                            Toast.makeText(
                                this@FloatingSmartLensService,
                                if (isHi) "स्क्रीन पर कोई गणित समीकरण नहीं मिला" else "No math detected on screen",
                                Toast.LENGTH_SHORT
                            ).show()
                            openHub(FloatingOverlayMode.QUICK_MENU)
                        }
                    }
                } finally {
                    try {
                        if (bitmap != null && !bitmap.isRecycled) bitmap.recycle()
                    } catch (_: Exception) {}
                }
            }
        } else {
            Toast.makeText(
                this,
                if (isHi) "स्क्रीन स्कैन के लिए सेटिंग्स में एक्सेसिबिलिटी सेवा चालू करें" else "Enable Accessibility Service in Settings to scan screen",
                Toast.LENGTH_LONG
            ).show()
            openHub(FloatingOverlayMode.QUICK_MENU)
        }
    }

    internal fun performClipboardSolve() {
        val isHi = stateCoordinator.getLanguage() == "hi"

        fun executeClipboardRead() {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            if (clipboard == null || !clipboard.hasPrimaryClip()) {
                Toast.makeText(
                    this,
                    if (isHi) "क्लिपबोर्ड खाली है या इसमें कोई गणित नहीं मिला" else "Clipboard is empty or contains no math",
                    Toast.LENGTH_SHORT
                ).show()
                return
            }

            val safeMath = InputIntelligenceManager.SensitiveClipboardFilter.sanitizeAndExtractMath(clipboard)
            if (!safeMath.isNullOrBlank()) {
                val normalized = EquationNormalizer.normalize(safeMath)
                stateCoordinator.clipboardMathSuggestion.value = null
                openHub(FloatingOverlayMode.SOLUTION_DIALOG)
                stateCoordinator.executeSolve(normalized)
                return
            }

            Toast.makeText(
                this,
                if (isHi) "गोपनीयता सुरक्षा हेतु क्लिपबोर्ड सामग्री फ़िल्टर की गई या कोई गणित नहीं मिला"
                else "Clipboard filtered for privacy or contains no math",
                Toast.LENGTH_SHORT
            ).show()
        }

        // Android 10+ (API 29+) requires an input-focused window to read ClipboardManager.
        // If our focusable Hub already holds window focus, read immediately; otherwise acquire
        // transient window focus first so clipboard access succeeds reliably across Android 10–16.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || hubView?.hasWindowFocus() == true) {
            executeClipboardRead()
            return
        }

        readClipboardWithWindowFocus {
            executeClipboardRead()
        }
    }

    /**
     * Acquires OS window input focus via a tiny transparent overlay window (or active Hub)
     * so Android 10+ (API 29+) grants reliable ClipboardManager access even when triggered
     * from the non-focusable floating bubble. Immediately detaches the helper window after reading.
     */
    private fun readClipboardWithWindowFocus(onFocusedRead: () -> Unit) {
        val activeHub = hubView
        if (activeHub != null && activeHub.isAttachedToWindow) {
            activeHub.requestFocus()
            var handled = false
            val listener = object : android.view.ViewTreeObserver.OnWindowFocusChangeListener {
                override fun onWindowFocusChanged(hasFocus: Boolean) {
                    if (hasFocus && !handled) {
                        handled = true
                        try { activeHub.viewTreeObserver.removeOnWindowFocusChangeListener(this) } catch (_: Exception) {}
                        activeHub.postDelayed(onFocusedRead, 50L)
                    }
                }
            }
            activeHub.viewTreeObserver.addOnWindowFocusChangeListener(listener)
            activeHub.postDelayed({
                if (!handled) {
                    handled = true
                    try { activeHub.viewTreeObserver.removeOnWindowFocusChangeListener(listener) } catch (_: Exception) {}
                    onFocusedRead()
                }
            }, 240L)
            return
        }

        // Bubble-triggered path while Hub is closed: mount a 1×1 transparent focusable proxy briefly
        val proxyView = View(this).apply {
            isFocusable = true
            isFocusableInTouchMode = true
        }
        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val proxyParams = WindowManager.LayoutParams(
            1, 1,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            alpha = 0f
        }

        val added = overlayWindowManager.addViewSafe(proxyView, proxyParams)
        if (!added) {
            onFocusedRead()
            return
        }

        var completed = false
        fun finishAndRead() {
            if (completed) return
            completed = true
            try {
                onFocusedRead()
            } finally {
                overlayWindowManager.removeViewSafe(proxyView)
            }
        }

        proxyView.viewTreeObserver.addOnWindowFocusChangeListener(object : android.view.ViewTreeObserver.OnWindowFocusChangeListener {
            override fun onWindowFocusChanged(hasFocus: Boolean) {
                if (hasFocus) {
                    try { proxyView.viewTreeObserver.removeOnWindowFocusChangeListener(this) } catch (_: Exception) {}
                    proxyView.postDelayed({ finishAndRead() }, 40L)
                }
            }
        })
        proxyView.requestFocus()
        proxyView.postDelayed({ finishAndRead() }, 260L)
    }

    private fun openLiveCamera() {
        closeHub()
        val intent = Intent(this, MainActivity::class.java).apply {
            putExtra("OPEN_SCANNER", true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
    }

    /**
     * Suspends until [frameCount] Choreographer VSYNC frames have completed so SurfaceFlinger
     * is guaranteed to have composited the hidden overlay state before screenshot capture.
     */
    private suspend fun awaitCleanCompositorFrames(frameCount: Int = 2) {
        repeat(frameCount.coerceAtLeast(1)) {
            kotlinx.coroutines.suspendCancellableCoroutine<Unit> { cont ->
                val callback = android.view.Choreographer.FrameCallback {
                    if (cont.isActive) cont.resumeWith(Result.success(Unit))
                }
                android.view.Choreographer.getInstance().postFrameCallback(callback)
                cont.invokeOnCancellation {
                    android.view.Choreographer.getInstance().removeFrameCallback(callback)
                }
            }
        }
        kotlinx.coroutines.delay(45L)
    }

    internal fun startAreaSnip() {
        closeHub()
        if (isHiddenBySensitiveApp || areaSnipView != null) return

        val acc = SmartLensAccessibilityService.instance
        val isHi = stateCoordinator.getLanguage() == "hi"

        if (acc == null) {
            Toast.makeText(
                this,
                if (isHi) "स्क्रीन स्निप के लिए कृपया सेटिंग्स से 'SigmaMath' एक्सेसिबिलिटी सेवा चालू करें"
                else "Please enable 'SigmaMath' Accessibility Service in Settings to snip screen equations",
                Toast.LENGTH_LONG
            ).show()
            try {
                val intent = Intent(this, com.sigmamath.solver.MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra("EXTRA_REQUEST_ACCESSIBILITY_DISCLOSURE", true)
                }
                startActivity(intent)
            } catch (_: Exception) {}
            openHub(FloatingOverlayMode.RADIAL_QUICK_MENU)
            return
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
        )
        areaSnipParams = snipParams

        areaSnipView = FloatingAreaSnipView(
            context = this,
            isHindi = isHi,
            onSnipConfirmed = { cropX, cropY, cropW, cropH ->
                val centerX = cropX + cropW / 2
                val centerY = cropY + cropH / 2
                lastTargetAnchorX = centerX
                lastTargetAnchorY = centerY
                val myEpoch = ++ocrRequestEpoch

                // Completely exclude all SigmaMath overlay surfaces from SurfaceFlinger before screenshot
                forceRemoveDragHudTooltip()
                forceRemoveMiniAnswerPill()
                bubbleView?.visibility = View.GONE
                areaSnipParams?.let { p ->
                    p.alpha = 0f
                    overlayWindowManager.updateViewLayoutSafe(areaSnipView, p)
                }
                areaSnipView?.visibility = View.GONE

                snipConfirmJob?.cancel()
                snipConfirmJob = serviceScope.launch(Dispatchers.Main) {
                    // Wait for 2 real VSYNC compositor frames so zero overlay tint/border bleeds into OCR
                    awaitCleanCompositorFrames(frameCount = 2)
                    if (ocrRequestEpoch != myEpoch || isHiddenBySensitiveApp || !isRunning || areaSnipView == null) {
                        if (!isHiddenBySensitiveApp) bubbleView?.visibility = View.VISIBLE
                        return@launch
                    }
                    handleAreaSnipCrop(centerX, centerY, cropW, cropH, myEpoch)
                }
            },
            onDismiss = {
                invalidatePendingOcr()
                removeAreaSnipView()
                if (!isHiddenBySensitiveApp) {
                    bubbleView?.visibility = View.VISIBLE
                    openHub(FloatingOverlayMode.RADIAL_QUICK_MENU)
                }
            }
        ).apply {
            contentDescription = SmartLensAccessibilityService.SIGMA_OVERLAY_IGNORE_TAG
        }

        overlayWindowManager.addViewSafe(areaSnipView!!, snipParams)
    }

    private fun removeAreaSnipView() {
        snipConfirmJob?.cancel()
        snipConfirmJob = null
        if (!isHiddenBySensitiveApp && (bubbleView?.visibility == View.INVISIBLE || bubbleView?.visibility == View.GONE)) {
            bubbleView?.visibility = View.VISIBLE
        }
        if (areaSnipView != null) {
            overlayWindowManager.removeViewSafe(areaSnipView)
            areaSnipView = null
        }
        areaSnipParams = null
    }

    private fun handleAreaSnipCrop(centerX: Int, centerY: Int, width: Int, height: Int, myEpoch: Long) {
        if (ocrRequestEpoch != myEpoch || isHiddenBySensitiveApp || !isRunning) {
            removeAreaSnipView()
            return
        }
        val acc = SmartLensAccessibilityService.instance
        val isHi = stateCoordinator.getLanguage() == "hi"

        if (acc != null) {
            // Check if text is immediately available from accessibility node at this position
            val nodeText = acc.extractTextAtPosition(centerX, centerY)

            acc.extractMathWithOcrAtPosition(
                screenX = centerX,
                screenY = centerY,
                boxWidthPx = width,
                boxHeightPx = height,
                onBitmapCaptured = {
                    serviceScope.launch(Dispatchers.Main) {
                        if (ocrRequestEpoch == myEpoch && !isHiddenBySensitiveApp && isRunning) {
                            bubbleView?.visibility = View.VISIBLE
                            areaSnipParams?.let { p ->
                                p.alpha = 1f
                                overlayWindowManager.updateViewLayoutSafe(areaSnipView, p)
                            }
                            areaSnipView?.enterProcessingState()
                        }
                    }
                },
                onResult = { detectedText, bitmap ->
                    try {
                        val targetText = when {
                            !detectedText.isNullOrBlank() -> EquationNormalizer.normalize(detectedText)
                            !nodeText.isNullOrBlank() -> EquationNormalizer.normalize(nodeText)
                            else -> null
                        }

                        serviceScope.launch(Dispatchers.Main) {
                            if (ocrRequestEpoch != myEpoch || isHiddenBySensitiveApp || !isRunning) {
                                return@launch
                            }
                            removeAreaSnipView()
                            if (!targetText.isNullOrBlank()) {
                                openHub(FloatingOverlayMode.SOLUTION_DIALOG)
                                stateCoordinator.executeSolve(targetText)
                            } else {
                                Toast.makeText(
                                    this@FloatingSmartLensService,
                                    if (isHi) "चयनित क्षेत्र में कोई सवाल नहीं मिला, कृपया पुनः प्रयास करें" else "No equation found in cropped area, please try again",
                                    Toast.LENGTH_SHORT
                                ).show()
                                openHub(FloatingOverlayMode.RADIAL_QUICK_MENU)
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
                this,
                if (isHi) "एक्सेसिबिलिटी सेवा सक्रिय नहीं है" else "Accessibility service is not active",
                Toast.LENGTH_SHORT
            ).show()
            openHub(FloatingOverlayMode.RADIAL_QUICK_MENU)
        }
    }

    private fun openFullApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
        closeHub()
    }

    private fun removeViews() {
        forceRemoveDragHudTooltip()
        removeAreaSnipView()
        forceRemoveMiniAnswerPill()
        if (bubbleView != null) {
            overlayWindowManager.removeViewSafe(bubbleView)
            bubbleView = null
        }
        closeHub()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "SigmaMath Smart Lens",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows floating math lens over all apps"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val isHi = stateCoordinator.getLanguage() == "hi"
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val pauseResumeIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, FloatingSmartLensService::class.java).apply { action = ACTION_TOGGLE_PAUSE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingSmartLensService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val title = if (isPausedByUser) {
            if (isHi) "SigmaMath स्मार्ट लेंस रुका हुआ है" else "SigmaMath Smart Lens Paused"
        } else {
            if (isHi) "SigmaMath स्मार्ट लेंस सक्रिय है" else "SigmaMath Smart Lens Active"
        }
        val body = if (isPausedByUser) {
            if (isHi) "सभी ऐप्स के लिए बबल हटाया गया है • फिर शुरू करने के लिए टैप करें"
            else "Overlay detached for other apps • Tap Resume anytime"
        } else {
            if (isHi) "बैंकिंग/सुरक्षित ऐप्स में स्वतः हटता है • 1-टैप में रोकें या बंद करें"
            else "Auto-detaches over protected apps • Tap Pause or Stop anytime"
        }
        val pauseActionLabel = if (isPausedByUser) {
            if (isHi) "फिर शुरू करें" else "Resume"
        } else {
            if (isHi) "रोकें (Pause)" else "Pause"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(body)
            .setSmallIcon(R.drawable.ic_stat_sigma_lens)
            .setContentIntent(openIntent)
            .addAction(0, pauseActionLabel, pauseResumeIntent)
            .addAction(0, if (isHi) "बंद करें" else "Stop", stopIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
}
