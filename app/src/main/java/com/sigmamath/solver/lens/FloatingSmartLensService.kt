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
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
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
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Modular Foreground Service for SigmaMath Floating Smart Lens:
 * Coordinates specialized controllers:
 * - [OverlayWindowManager] (window geometry, cutouts, gesture exclusions)
 * - [LensGestureController] (bubble drag, magnifier mode, 3s edge docking)
 * - [FloatingMagnifierDragController] (live drag HUD, 520ms Dwell-OCR, drop resolution)
 * - [FloatingMiniPillPresenter] (instant mini answer / text preview pill with 1-Tap Copy)
 * - [FloatingAreaSnipCoordinator] (area snip crop overlay + OCR)
 * - [SensitiveAppShieldController] (protected app auto-detach + VSYNC frame sync)
 */
class FloatingSmartLensService : Service(), LensGestureController.Callbacks {

    companion object {
        private const val TAG = "FloatingSmartLens"
        const val ACTION_START = "com.sigmamath.solver.lens.ACTION_START"
        const val ACTION_STOP = "com.sigmamath.solver.lens.ACTION_STOP"
        const val ACTION_TOGGLE_PAUSE = "com.sigmamath.solver.lens.ACTION_TOGGLE_PAUSE"
        private const val NOTIFICATION_ID = 2026
        private const val CHANNEL_ID = "sigmamath_smart_lens_channel"

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        var isHiddenBySensitiveApp: Boolean = false
            private set

        @Volatile
        var isPausedByUser: Boolean = false
            private set

        @Volatile
        var isHiddenInOwnApp: Boolean = false
            private set

        @Volatile
        var activeInstance: FloatingSmartLensService? = null
            private set

        fun setOverlayHiddenBySensitiveApp(hidden: Boolean) {
            isHiddenBySensitiveApp = hidden
            activeInstance?.refreshOverlayVisibility()
        }

        fun setOverlayHiddenInOwnApp(hidden: Boolean) {
            isHiddenInOwnApp = hidden
            activeInstance?.refreshOverlayVisibility()
        }

        fun onForegroundAppChanged(packageName: String) {
            activeInstance?.handleForegroundAppChanged(packageName)
        }

        fun refreshBubbleAppearanceIfRunning(resetPosition: Boolean = false) {
            activeInstance?.applySavedBubbleAppearance(resetPosition = resetPosition)
        }

        fun startService(context: Context): Boolean {
            if (!SmartLensManager.isOverlayPermissionGranted(context)) {
                isRunning = false
                isPausedByUser = false
                SmartLensManager.updateLensActive(false)
                return false
            }
            return try {
                val intent = Intent(context, FloatingSmartLensService::class.java).apply { action = ACTION_START }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent)
                else context.startService(intent)
                true
            } catch (e: Exception) {
                Logger.e("Failed to start service", e, TAG)
                isRunning = false
                isPausedByUser = false
                SmartLensManager.updateLensActive(false)
                SmartLensTileService.requestTileSync(context)
                false
            }
        }

        fun stopService(context: Context) {
            try {
                val stopped = context.stopService(Intent(context, FloatingSmartLensService::class.java))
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
    private val shieldController = SensitiveAppShieldController()

    private lateinit var overlayWindowManager: OverlayWindowManager
    private lateinit var lensGestureController: LensGestureController
    private lateinit var stateCoordinator: OverlayStateCoordinator
    private lateinit var audioBridge: OverlayAudioBridge
    private lateinit var dragController: FloatingMagnifierDragController
    private lateinit var miniPillPresenter: FloatingMiniPillPresenter
    private lateinit var areaSnipCoordinator: FloatingAreaSnipCoordinator

    private var bubbleView: View? = null
    private var hubView: View? = null
    private var isHubOpen = false
    private var isHubPinned = false
    private var overlayLifecycleOwner: OverlayLifecycleOwner? = null
    private var bubbleNormalContainer: FrameLayout? = null
    private var hoverLensView: HoverLensView? = null
    private var edgeDockHandleView: EdgeDockHandleView? = null
    private var ocrRequestEpoch: Long = 0L
    private val useHubSystemKeyboard = mutableStateOf(false)

    private fun isOverlayAllowed(): Boolean =
        shieldController.isOverlayAllowed(isRunning, isHiddenBySensitiveApp, isPausedByUser, isHiddenInOwnApp)

    private fun invalidatePendingOcr() {
        ocrRequestEpoch++
        dragController.cancelHoverDwellOcr()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        activeInstance = this

        overlayWindowManager = OverlayWindowManager(this)
        stateCoordinator = OverlayStateCoordinator(this, serviceScope)
        audioBridge = OverlayAudioBridge(this)
        lensGestureController = LensGestureController(this, overlayWindowManager, serviceScope, this)

        miniPillPresenter = FloatingMiniPillPresenter(
            context = this,
            overlayWindowManager = overlayWindowManager,
            lensGestureController = lensGestureController,
            stateCoordinator = stateCoordinator,
            audioBridge = audioBridge,
            isActiveAllowed = { isOverlayAllowed() },
            isHubOpenProvider = { isHubOpen },
            bubbleViewProvider = { bubbleView },
            onCloseHub = { closeHub() },
            onOpenHubMode = { mode -> openHub(mode) }
        )

        dragController = FloatingMagnifierDragController(
            context = this,
            overlayWindowManager = overlayWindowManager,
            stateCoordinator = stateCoordinator,
            shieldController = shieldController,
            serviceScope = serviceScope,
            isActiveAllowed = { isOverlayAllowed() },
            isDraggingProvider = { lensGestureController.isDragging },
            bubbleViewProvider = { bubbleView },
            hoverLensViewProvider = { hoverLensView },
            onPrepareBubbleRestingEdge = { bx, by -> prepareBubbleRestingEdgeForPillRestore(bx, by) },
            onPresentMathPill = { eq, anchor, onMorphMounted ->
                miniPillPresenter.presentMathAnswer(eq, morphAnchor = anchor, onMorphMounted = onMorphMounted)
            },
            onPresentTextPill = { txt, scope, anchor, onMorphMounted ->
                miniPillPresenter.presentTextPreview(txt, scope, morphAnchor = anchor, onMorphMounted = onMorphMounted)
            },
            onSnapBubbleToEdge = { bx, by ->
                lensGestureController.snapBubbleToEdge(bubbleView, overlayWindowManager.bubbleParams, bx, by)
            },
            onHideMiniPillForDrag = { miniPillPresenter.hide(restoreBubble = false) },
            nextOcrEpoch = { ++ocrRequestEpoch },
            currentOcrEpoch = { ocrRequestEpoch },
            isMagnifierFlippedBelowProvider = { lensGestureController.isMagnifierFlippedBelow }
        )

        areaSnipCoordinator = FloatingAreaSnipCoordinator(
            context = this,
            overlayWindowManager = overlayWindowManager,
            stateCoordinator = stateCoordinator,
            shieldController = shieldController,
            serviceScope = serviceScope,
            isActiveAllowed = { isOverlayAllowed() },
            bubbleViewProvider = { bubbleView },
            onCloseHub = { closeHub() },
            onHideTransientOverlays = {
                dragController.forceRemoveDragHudTooltip()
                miniPillPresenter.forceRemove()
            },
            onOpenHubMode = { mode -> openHub(mode) },
            nextOcrEpoch = { ++ocrRequestEpoch },
            currentOcrEpoch = { ocrRequestEpoch },
            onInvalidateOcr = { invalidatePendingOcr() },
            isBubbleHiddenForPill = { lensGestureController.isHiddenForPill }
        )

        createNotificationChannel()
        Logger.i("FloatingSmartLensService initialized cleanly", TAG)
    }

    private fun detachAllOverlaysTemporarily() {
        invalidatePendingOcr()
        audioBridge.stop()
        stateCoordinator.cancelActiveSolve()
        lensGestureController.cancelPendingGestures(bubbleView)
        dragController.forceRemoveDragHudTooltip()
        areaSnipCoordinator.removeAreaSnipView()
        miniPillPresenter.forceRemove()
        if (isHubOpen || hubView != null) closeHub()
        bubbleView?.let { overlayWindowManager.removeViewSafe(it) }
    }

    private fun reattachBubbleIfAllowed() {
        if (!isOverlayAllowed()) return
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

    fun refreshOverlayVisibility() {
        serviceScope.launch(Dispatchers.Main) {
            if (isOverlayAllowed()) reattachBubbleIfAllowed() else detachAllOverlaysTemporarily()
        }
    }

    fun updateVisibilityForSensitiveApp(hidden: Boolean) {
        isHiddenBySensitiveApp = hidden
        refreshOverlayVisibility()
    }

    fun handleForegroundAppChanged(packageName: String) {
        serviceScope.launch(Dispatchers.Main) {
            if (!isOverlayAllowed()) return@launch
            areaSnipCoordinator.removeAreaSnipView()
            miniPillPresenter.forceRemove()
            dragController.forceRemoveDragHudTooltip()
            if (isHubOpen && !isHubPinned) closeHub()
            Logger.d("Foreground app switched to $packageName; dismissed transient overlays", TAG)
        }
    }

    private fun setPausedByUser(paused: Boolean) {
        isPausedByUser = paused
        if (paused) detachAllOverlaysTemporarily() else reattachBubbleIfAllowed()
        try {
            getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, buildNotification())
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
            }
            overlayWindowManager.clampInsideScreen(p, newPx, newPx)
            bubbleView?.layoutParams?.width = newPx
            bubbleView?.layoutParams?.height = newPx
            overlayWindowManager.updateViewLayoutSafe(bubbleView, p)
            if (!isHubOpen && isOverlayAllowed()) {
                lensGestureController.startIdleTimer(bubbleView, p, isOverlayOpen = false)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            Logger.w("FloatingSmartLensService restarted with null intent; stopping cleanly", TAG)
            isRunning = false
            isPausedByUser = false
            SmartLensManager.updateLensActive(false)
            stopSelf()
            return START_NOT_STICKY
        }

        when (intent.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PAUSE -> {
                setPausedByUser(!isPausedByUser)
                return START_NOT_STICKY
            }
        }

        if (!SmartLensManager.isOverlayPermissionGranted(this)) {
            Logger.w("Overlay permission revoked; stopping FloatingSmartLensService cleanly", TAG)
            isRunning = false
            isPausedByUser = false
            SmartLensManager.updateLensActive(false)
            SmartLensTileService.requestTileSync(this)
            stopSelf()
            return START_NOT_STICKY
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
            Logger.e("Error starting foreground service; stopping cleanly", e, TAG)
            isRunning = false
            isPausedByUser = false
            SmartLensManager.updateLensActive(false)
            SmartLensTileService.requestTileSync(this)
            stopSelf()
            return START_NOT_STICKY
        }

        isRunning = true
        isPausedByUser = false
        SmartLensManager.updateLensActive(true)
        SmartLensTileService.requestTileSync(this)

        if (bubbleView == null) setupFloatingBubble() else reattachBubbleIfAllowed()
        return START_NOT_STICKY
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND) dragController.resetMemoryBuffers()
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
            } else {
                overlayWindowManager.clampInsideScreen(p, p.width, p.height)
            }
            overlayWindowManager.updateViewLayoutSafe(bubbleView, p)
        }
        if (isHubOpen) updateHubDimensions(stateCoordinator.overlayMode.value)
        miniPillPresenter.repositionIfVisible()
        if (!lensGestureController.isDragging) {
            dragController.forceRemoveDragHudTooltip()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        isPausedByUser = false
        if (activeInstance == this) activeInstance = null
        invalidatePendingOcr()
        lensGestureController.destroy(bubbleView)
        stateCoordinator.destroy()
        serviceScope.cancel()
        overlayLifecycleOwner?.destroy()
        overlayLifecycleOwner = null
        audioBridge.destroy()
        dragController.forceRemoveDragHudTooltip()
        areaSnipCoordinator.removeAreaSnipView()
        miniPillPresenter.forceRemove()
        bubbleView?.let {
            overlayWindowManager.removeViewSafe(it)
            bubbleView = null
        }
        closeHub()
        SmartLensManager.updateLensActive(false)
        SmartLensTileService.requestTileSync(this)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupFloatingBubble() {
        val savedSizeDp = overlayWindowManager.getSavedBubbleSizeDp()
        val savedOpacity = overlayWindowManager.getSavedBubbleOpacity()
        val sizePx = overlayWindowManager.dpToPx(savedSizeDp)
        lensGestureController.updateNormalSize(sizePx)

        val params = overlayWindowManager.createBubbleLayoutParams(sizePx).apply { alpha = savedOpacity }
        val bubbleFrame = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(sizePx, sizePx)
            contentDescription = SmartLensAccessibilityService.SIGMA_OVERLAY_IGNORE_TAG
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            if (!isOverlayAllowed()) visibility = View.GONE
        }

        val normalView = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                colors = intArrayOf(Color.parseColor("#6366F1"), Color.parseColor("#A855F7"), Color.parseColor("#EC4899"))
                orientation = GradientDrawable.Orientation.TL_BR
                setStroke(overlayWindowManager.dpToPx(2.5f), Color.WHITE)
            }
            elevation = overlayWindowManager.dpToPx(12f).toFloat()

            addView(
                TextView(context).apply {
                    text = "Σ"
                    textSize = 24f
                    setTextColor(Color.WHITE)
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                },
                FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER)
            )
            val badgeSize = overlayWindowManager.dpToPx(11f)
            addView(
                View(context).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Color.parseColor("#10B981"))
                        setStroke(overlayWindowManager.dpToPx(1.2f), Color.WHITE)
                    }
                },
                FrameLayout.LayoutParams(badgeSize, badgeSize).apply {
                    gravity = Gravity.TOP or Gravity.END
                    setMargins(0, overlayWindowManager.dpToPx(2f), overlayWindowManager.dpToPx(2f), 0)
                }
            )
        }
        bubbleNormalContainer = normalView

        hoverLensView = HoverLensView(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            visibility = View.GONE
        }
        edgeDockHandleView = EdgeDockHandleView(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            visibility = View.GONE
        }

        bubbleFrame.addView(normalView)
        bubbleFrame.addView(hoverLensView)
        bubbleFrame.addView(edgeDockHandleView)
        lensGestureController.attachTouchListener(bubbleFrame, params)
        overlayWindowManager.attachPersistentGestureExclusion(bubbleFrame)

        bubbleView = bubbleFrame
        if (isOverlayAllowed()) {
            overlayWindowManager.addViewSafe(bubbleFrame, params)
            lensGestureController.startIdleTimer(bubbleFrame, params, isOverlayOpen = false)
        }
    }

    private fun prepareBubbleRestingEdgeForPillRestore(bubbleX: Int, bubbleY: Int) {
        val p = overlayWindowManager.bubbleParams ?: return
        val normalPx = lensGestureController.getNormalSizePx()
        val isLeft = (bubbleX + normalPx / 2) < overlayWindowManager.screenWidth / 2
        p.x = if (overlayWindowManager.isEdgeSnapEnabled()) {
            if (isLeft) overlayWindowManager.safeRestingLeftX() else overlayWindowManager.safeRestingRightX(normalPx)
        } else bubbleX
        p.y = bubbleY
        overlayWindowManager.clampInsideScreen(p, normalPx, normalPx)
        overlayWindowManager.saveBubblePosition(p.x, p.y)
    }

    // LensGestureController.Callbacks
    override fun onBubbleClicked() {
        miniPillPresenter.hide(restoreBubble = false)
        if (isHubOpen) {
            closeHub()
        } else {
            val p = overlayWindowManager.bubbleParams
            val screenW = overlayWindowManager.screenWidth.coerceAtLeast(1)
            val bubbleSize = lensGestureController.getNormalSizePx().coerceAtLeast(1)
            val scanX = p?.let { it.x + bubbleSize / 2 } ?: (screenW / 2)
            val scanY = p?.let { it.y + bubbleSize / 2 } ?: (overlayWindowManager.screenHeight / 3)
            val isParkedAtScreenEdge = scanX < (screenW * 0.18f) || scanX > (screenW * 0.82f)
            val fallbackHoverText = dragController.lastHoverDetectedText
            serviceScope.launch(Dispatchers.Default) {
                val textNear = if (isParkedAtScreenEdge) {
                    fallbackHoverText
                } else {
                    SmartLensAccessibilityService.instance?.extractTextAtPosition(scanX, scanY)
                        ?: fallbackHoverText
                }
                val analysis = ContextAnalyzer.analyze(textNear)
                withContext(Dispatchers.Main) {
                    if (!isOverlayAllowed()) return@withContext
                    stateCoordinator.screenContext.value = analysis
                    stateCoordinator.equation.value = if (analysis.isMath) analysis.rawText else ""
                    stateCoordinator.solution.value = null
                    stateCoordinator.isLoading.value = false
                    openHub(FloatingOverlayMode.RADIAL_QUICK_MENU)
                }
            }
        }
    }

    override fun onBubbleLongPressed() {
        dragController.forceRemoveDragHudTooltip()
        miniPillPresenter.hide(restoreBubble = false)
        val isHi = stateCoordinator.getLanguage() == "hi"
        Toast.makeText(this, if (isHi) "Σ त्वरित स्क्रीन कैप्चर..." else "Σ Quick Screen Capture...", Toast.LENGTH_SHORT).show()
        areaSnipCoordinator.startAreaSnip()
    }

    override fun onBubbleDragStarted() = dragController.onDragStarted()
    override fun onBubbleDragMoved(rawX: Float, rawY: Float) = dragController.onDragMoved(rawX, rawY)
    override fun onBubbleDropped(dropX: Int, dropY: Int, bubbleX: Int, bubbleY: Int) =
        dragController.onDropped(dropX, dropY, bubbleX, bubbleY)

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

    override fun onEdgeDockVisualChanged(isDocked: Boolean, edge: EdgeDockHandleView.DockEdge, newWidthPx: Int, newHeightPx: Int) {
        edgeDockHandleView?.dockEdge = edge
        if (isDocked) {
            bubbleNormalContainer?.visibility = View.GONE
            hoverLensView?.visibility = View.GONE
            edgeDockHandleView?.visibility = View.VISIBLE
        } else {
            edgeDockHandleView?.visibility = View.GONE
            if (!lensGestureController.isDragging) bubbleNormalContainer?.visibility = View.VISIBLE
        }
    }

    fun openHub(mode: FloatingOverlayMode = FloatingOverlayMode.QUICK_MENU) {
        if (!isOverlayAllowed()) return
        miniPillPresenter.hide(restoreBubble = false)
        lensGestureController.cancelIdleTimer()
        stateCoordinator.refreshLanguageFromPreferences()
        if (mode != FloatingOverlayMode.QUICK_MENU) {
            useHubSystemKeyboard.value = false
        }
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
        applyHubFocusabilityFlags(params, mode)
        hubView = createHubComposeView()
        if (!overlayWindowManager.addViewSafe(hubView!!, params)) {
            closeHub()
            return
        }
        isHubOpen = true
    }

    internal fun updateHubDimensions(mode: FloatingOverlayMode) {
        val p = overlayWindowManager.hubParams ?: return
        val v = hubView ?: return
        if (mode != FloatingOverlayMode.QUICK_MENU) {
            useHubSystemKeyboard.value = false
        }
        val (w, h) = overlayWindowManager.getDimensionsForMode(mode)
        p.width = w
        p.height = h
        applyHubFocusabilityFlags(p, mode)
        overlayWindowManager.updateViewLayoutSafe(v, p)
    }

    private fun applyHubFocusabilityFlags(
        p: android.view.WindowManager.LayoutParams,
        mode: FloatingOverlayMode
    ) {
        // QUICK_MENU suppresses Android IME keyboard (FLAG_NOT_FOCUSABLE) unless user explicitly toggled Phone Keyboard.
        // Pinned windows also stay non-focusable unless Phone Keyboard is explicitly active so scrolling behind works.
        val allowKeyboardFocus = mode == FloatingOverlayMode.QUICK_MENU && useHubSystemKeyboard.value
        val shouldBeNotFocusable = if (mode == FloatingOverlayMode.QUICK_MENU) {
            !allowKeyboardFocus
        } else {
            isHubPinned
        }

        if (shouldBeNotFocusable) {
            p.flags = p.flags or android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        } else {
            p.flags = p.flags and android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
            p.softInputMode = android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        }

        if (isHubPinned) {
            p.flags = p.flags and android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND.inv()
            p.dimAmount = 0f
        } else {
            p.flags = p.flags or android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND
            p.dimAmount = 0.25f
        }
    }

    fun closeHub() {
        isHubPinned = false
        useHubSystemKeyboard.value = false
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
        if (isOverlayAllowed()) {
            if (lensGestureController.isHiddenForPill) {
                lensGestureController.restoreBubbleAfterPill(bubbleView, overlayWindowManager.bubbleParams, isHubOpen = false)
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
                composeView.postDelayed({
                    if (isHubOpen && composeView.hasWindowFocus()) stateCoordinator.refreshClipboardSuggestion()
                }, 60L)
            }
        }

        composeView.setContent {
            val mode by stateCoordinator.overlayMode
            val screenCtx by stateCoordinator.screenContext
            val solution by stateCoordinator.solution
            val equation by stateCoordinator.equation
            val isLoading by stateCoordinator.isLoading
            val isHindi by stateCoordinator.isHindiState
            val clipboardSuggestion by stateCoordinator.clipboardMathSuggestion
            val scanCandidates by stateCoordinator.screenScanCandidates
            val sysKeyboardEnabled by useHubSystemKeyboard
            var pinnedState by remember { mutableStateOf(isHubPinned) }

            FloatingQuickMenuAndSolutionDialog(
                mode = mode,
                screenContext = screenCtx,
                currentEquation = equation,
                currentSolution = solution,
                isLoading = isLoading,
                audioTutorEngine = audioBridge.getEngine(),
                useSystemKeyboard = sysKeyboardEnabled,
                onUseSystemKeyboardChange = { enabled ->
                    useHubSystemKeyboard.value = enabled
                    overlayWindowManager.hubParams?.let { p ->
                        applyHubFocusabilityFlags(p, stateCoordinator.overlayMode.value)
                        overlayWindowManager.updateViewLayoutSafe(hubView, p)
                    }
                },
                isPinned = pinnedState,
                onPinToggle = {
                    val nextPinned = !pinnedState
                    pinnedState = nextPinned
                    isHubPinned = nextPinned
                    overlayWindowManager.hubParams?.let { p ->
                        applyHubFocusabilityFlags(p, stateCoordinator.overlayMode.value)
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
                onActionSelected = { actionId, targetText -> handleSigmaAction(actionId, targetText) },
                onScanScreen = { performScreenScan() },
                onAreaSnip = { areaSnipCoordinator.startAreaSnip() },
                onClose = { closeHub() },
                onModeChange = { newMode ->
                    invalidatePendingOcr()
                    if (newMode != FloatingOverlayMode.SOLUTION_DIALOG) audioBridge.stop()
                    stateCoordinator.cancelActiveSolve()
                    stateCoordinator.overlayMode.value = newMode
                    updateHubDimensions(newMode)
                },
                onEditEquation = { eq ->
                    invalidatePendingOcr()
                    audioBridge.stop()
                    stateCoordinator.cancelActiveSolve()
                    stateCoordinator.equation.value = eq
                    stateCoordinator.solution.value = null
                    stateCoordinator.overlayMode.value = FloatingOverlayMode.QUICK_MENU
                    updateHubDimensions(FloatingOverlayMode.QUICK_MENU)
                },
                onStopFloatingService = {
                    closeHub()
                    stopSelf()
                },
                isHindiOverride = isHindi,
                clipboardMathSuggestion = clipboardSuggestion,
                onDismissClipboardSuggestion = { stateCoordinator.clipboardMathSuggestion.value = null },
                screenScanCandidates = scanCandidates,
                onSelectScreenScanCandidate = { selectedEq ->
                    invalidatePendingOcr()
                    audioBridge.stop()
                    stateCoordinator.overlayMode.value = FloatingOverlayMode.SOLUTION_DIALOG
                    updateHubDimensions(FloatingOverlayMode.SOLUTION_DIALOG)
                    stateCoordinator.executeSolve(selectedEq)
                },
                onDismissScreenScanCandidates = { stateCoordinator.screenScanCandidates.value = emptyList() }
            )
        }
        composeView.setOnTouchListener { _, event ->
            if (event.action == android.view.MotionEvent.ACTION_OUTSIDE && !isHubPinned) {
                closeHub()
                true
            } else false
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
                stateCoordinator.equation.value = textToProcess.ifBlank { "x^2 - 4" }
                stateCoordinator.overlayMode.value = FloatingOverlayMode.GRAPH_DIALOG
                updateHubDimensions(FloatingOverlayMode.GRAPH_DIALOG)
            }
            SigmaActionId.AREA_SNIP -> areaSnipCoordinator.startAreaSnip()
            SigmaActionId.OCR_SCAN -> performScreenScan()
            SigmaActionId.VOICE_INPUT -> {
                closeHub()
                startActivity(Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(MainActivity.EXTRA_OPEN_VOICE_INPUT, true)
                })
            }
            SigmaActionId.COPY_TEXT -> {
                val toCopy = stateCoordinator.solution.value?.finalAnswer?.ifBlank { textToProcess } ?: textToProcess
                stateCoordinator.copyToClipboard(toCopy)
                Toast.makeText(this, if (isHi) "✓ कॉपी किया गया" else "✓ Copied!", Toast.LENGTH_SHORT).show()
            }
            SigmaActionId.OPEN_FULL_APP -> {
                closeHub()
                startActivity(Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                })
            }
        }
    }

    internal fun performScreenScan() {
        closeHub()
        if (!isOverlayAllowed()) return
        val myEpoch = ++ocrRequestEpoch
        val isHi = stateCoordinator.getLanguage() == "hi"
        val acc = SmartLensAccessibilityService.instance
        if (acc != null) {
            dragController.forceRemoveDragHudTooltip()
            miniPillPresenter.hide(restoreBubble = false)
            Toast.makeText(
                this,
                if (isHi) "🔍 स्क्रीन स्कैन हो रही है..." else "🔍 Scanning screen...",
                Toast.LENGTH_SHORT
            ).show()

            val prevBubbleVisibility = bubbleView?.visibility ?: View.VISIBLE
            bubbleView?.visibility = View.GONE
            val scanFinished = java.util.concurrent.atomic.AtomicBoolean(false)

            fun restoreBubbleOnce() {
                if (scanFinished.compareAndSet(false, true)) {
                    if (isOverlayAllowed() && !lensGestureController.isHiddenForPill) {
                        bubbleView?.visibility = if (prevBubbleVisibility == View.GONE) View.VISIBLE else prevBubbleVisibility
                    }
                }
            }

            // 5-second watchdog guarantees the floating bubble can NEVER stay stuck hidden if screenshot callback stalls
            val watchdogJob = serviceScope.launch(Dispatchers.Main) {
                kotlinx.coroutines.delay(5000L)
                if (!scanFinished.get()) {
                    restoreBubbleOnce()
                    if (ocrRequestEpoch == myEpoch && isOverlayAllowed()) {
                        Toast.makeText(
                            this@FloatingSmartLensService,
                            if (isHi) "स्क्रीन स्कैन समय-सीमा समाप्त — कृपया पुनः प्रयास करें"
                            else "Screen scan timed out — please try again",
                            Toast.LENGTH_SHORT
                        ).show()
                        openHub(FloatingOverlayMode.QUICK_MENU)
                    }
                }
            }

            fun presentScanResults(candidates: List<String>) {
                watchdogJob.cancel()
                restoreBubbleOnce()
                if (ocrRequestEpoch != myEpoch || !isOverlayAllowed()) return
                if (candidates.isNotEmpty()) {
                    stateCoordinator.screenScanCandidates.value = if (candidates.size >= 2) candidates else emptyList()
                    val best = candidates.first()
                    openHub(FloatingOverlayMode.SOLUTION_DIALOG)
                    stateCoordinator.executeSolve(EquationNormalizer.normalize(best).ifBlank { best })
                } else {
                    stateCoordinator.screenScanCandidates.value = emptyList()
                    Toast.makeText(
                        this@FloatingSmartLensService,
                        if (isHi) "स्क्रीन पर कोई गणित समीकरण नहीं मिला" else "No math detected on screen",
                        Toast.LENGTH_SHORT
                    ).show()
                    openHub(FloatingOverlayMode.QUICK_MENU)
                }
            }

            serviceScope.launch(Dispatchers.Main) {
                try {
                    shieldController.awaitCleanCompositorFrames(frameCount = 2)
                    if (ocrRequestEpoch != myEpoch || !isOverlayAllowed()) {
                        watchdogJob.cancel()
                        restoreBubbleOnce()
                        return@launch
                    }

                    val accRawCandidates = withContext(Dispatchers.Default) {
                        acc.extractMathEquationsFromScreen()
                    }
                    if (ocrRequestEpoch != myEpoch || !isOverlayAllowed()) {
                        watchdogJob.cancel()
                        restoreBubbleOnce()
                        return@launch
                    }

                    // Filter out UI noise ("20% off", "1/5", "2024-2025") and verify real solvable equations
                    val strongAccCandidates = withContext(Dispatchers.Default) {
                        SmartLensAccessibilityService.collectRankedScreenScanCandidates(accRawCandidates)
                    }

                    if (strongAccCandidates.isNotEmpty()) {
                        presentScanResults(strongAccCandidates)
                        return@launch
                    }

                    // No strong Accessibility equation found -> run full-screen high-contrast OCR
                    acc.extractMathWithOcrFullScreen { recognizedLines, bitmap ->
                        try {
                            val combinedSource = recognizedLines + accRawCandidates
                            val rankedOcr = SmartLensAccessibilityService.collectRankedScreenScanCandidates(combinedSource)
                            val fallbackCandidate = rankedOcr.ifEmpty {
                                val fallbackBest = SmartLensAccessibilityService.selectBestOcrMathCandidate(
                                    recognizedLines.joinToString("\n")
                                )
                                if (!fallbackBest.isNullOrBlank() &&
                                    !SmartLensAccessibilityService.isTrivialScreenNoise(fallbackBest)
                                ) {
                                    listOf(fallbackBest)
                                } else {
                                    emptyList()
                                }
                            }
                            serviceScope.launch(Dispatchers.Main) {
                                presentScanResults(fallbackCandidate)
                            }
                        } finally {
                            try { if (bitmap != null && !bitmap.isRecycled) bitmap.recycle() } catch (_: Exception) {}
                        }
                    }
                } catch (e: Exception) {
                    Logger.e("Error during performScreenScan", e, TAG)
                    watchdogJob.cancel()
                    restoreBubbleOnce()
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

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "SigmaMath Smart Lens", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows floating math lens over all apps"
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val isHi = stateCoordinator.getLanguage() == "hi"
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val pauseResumeIntent = PendingIntent.getService(
            this, 2, Intent(this, FloatingSmartLensService::class.java).apply { action = ACTION_TOGGLE_PAUSE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this, 1, Intent(this, FloatingSmartLensService::class.java).apply { action = ACTION_STOP },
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
