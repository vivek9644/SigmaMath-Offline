package com.example.overlay

import android.animation.ValueAnimator
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeMute
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.MainActivity
import com.example.SigmaMathApp
import com.example.domain.model.MathSolution
import com.example.engine.SmartMathEngine
import com.example.ui.components.MathKeypad
import com.example.ui.theme.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

enum class BubbleMode {
    BUBBLE,
    QUICK_MENU,
    CROSSHAIR,
    SOLVER_CARD
}

private class OverlayLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val viewModelStore = ViewModelStore()

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    fun onCreate() {
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        viewModelStore.clear()
    }
}

class FloatingLensService : Service() {

    private lateinit var windowManager: WindowManager
    private var overlayView: ComposeView? = null
    private var trashView: ComposeView? = null
    private var params: WindowManager.LayoutParams? = null
    private var trashParams: WindowManager.LayoutParams? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var trashLifecycleOwner: OverlayLifecycleOwner? = null
    private var edgeSnapAnimator: ValueAnimator? = null

    private var currentMode by mutableStateOf(BubbleMode.BUBBLE)
    private var isDockedRight by mutableStateOf(true)
    private var isDraggingBubble by mutableStateOf(false)
    private var isNearTrashZone by mutableStateOf(false)
    private var externalExpression by mutableStateOf<String?>(null)
    private var isHindiGlobal by mutableStateOf(false)
    private var ttsSpeechRate by mutableStateOf(1.0f)

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var screenWidth = 1080
    private var screenHeight = 1920
    private var edgeMarginPx = 16
    private var isInitialCreate = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isInitialCreate = true
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dm = resources.displayMetrics
        screenWidth = dm.widthPixels
        screenHeight = dm.heightPixels
        edgeMarginPx = (8 * dm.density).roundToInt()

        val prefsManager = (application as? SigmaMathApp)?.preferencesManager
        if (prefsManager != null) {
            serviceScope.launch {
                prefsManager.prefsFlow.collect { prefs ->
                    isHindiGlobal = prefs.isHindi
                    ttsSpeechRate = prefs.ttsSpeechRate
                }
            }
        }

        createTrashZoneOverlay()
        createFloatingOverlay()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (isInitialCreate) {
            isInitialCreate = false
            return START_STICKY
        }
        // Bring bubble to attention if re-tapped while already active
        if (overlayView != null && currentMode == BubbleMode.BUBBLE) {
            currentMode = BubbleMode.QUICK_MENU
            applyWindowParamsForMode(BubbleMode.QUICK_MENU)
        }
        return START_STICKY
    }

    private fun overlayLayoutType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    private fun createTrashZoneOverlay() {
        val tParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayLayoutType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = (48 * resources.displayMetrics.density).roundToInt()
        }
        trashParams = tParams

        val tOwner = OverlayLifecycleOwner().also {
            it.onCreate()
            trashLifecycleOwner = it
        }

        val tView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(tOwner)
            setViewTreeSavedStateRegistryOwner(tOwner)
            setViewTreeViewModelStoreOwner(tOwner)
            setContent {
                SigmaMathTheme {
                    AnimatedVisibility(visible = isDraggingBubble) {
                        FloatingTrashTarget(
                            isHighlighted = isNearTrashZone,
                            isHindi = isHindiGlobal
                        )
                    }
                }
            }
        }
        trashView = tView
        windowManager.addView(tView, tParams)
    }

    private fun createFloatingOverlay() {
        val density = resources.displayMetrics.density
        val initialBubbleSize = (64 * density).roundToInt()

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayLayoutType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screenWidth - initialBubbleSize - edgeMarginPx
            y = (screenHeight * 0.34f).roundToInt()
        }

        val owner = OverlayLifecycleOwner().also {
            it.onCreate()
            lifecycleOwner = it
        }

        val audioTutor = (application as? SigmaMathApp)?.audioTutor

        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setContent {
                SigmaMathTheme {
                    val isSpeaking by (audioTutor?.isSpeaking?.collectAsState() ?: remember { mutableStateOf(false) })

                    when (currentMode) {
                        BubbleMode.BUBBLE -> {
                            FloatingBubbleOrb(
                                isDockedRight = isDockedRight,
                                isDragging = isDraggingBubble,
                                onTap = {
                                    switchMode(BubbleMode.QUICK_MENU)
                                },
                                onDragStart = {
                                    edgeSnapAnimator?.cancel()
                                    isDraggingBubble = true
                                },
                                onDrag = { dx, dy ->
                                    dragWindowBy(dx, dy, checkTrash = true)
                                },
                                onDragEnd = {
                                    val shouldClose = isNearTrashZone
                                    isDraggingBubble = false
                                    isNearTrashZone = false
                                    if (shouldClose) {
                                        triggerHapticTick()
                                        stopSelf()
                                    } else {
                                        snapBubbleToNearestEdge()
                                    }
                                }
                            )
                        }

                        BubbleMode.QUICK_MENU -> {
                            FloatingQuickMenu(
                                isDockedRight = isDockedRight,
                                isHindi = isHindiGlobal,
                                clipboardMathPreview = peekClipboardMath(),
                                onCollapse = { switchMode(BubbleMode.BUBBLE) },
                                onPasteAndSolve = {
                                    val clip = readClipboardText()
                                    if (clip.isNotEmpty()) {
                                        externalExpression = clip
                                        switchMode(BubbleMode.SOLVER_CARD)
                                    } else {
                                        Toast.makeText(
                                            this@FloatingLensService,
                                            if (isHindiGlobal) "क्लिपबोर्ड खाली है" else "Clipboard is empty",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                onOpenCrosshair = { switchMode(BubbleMode.CROSSHAIR) },
                                onOpenSolver = {
                                    externalExpression = null
                                    switchMode(BubbleMode.SOLVER_CARD)
                                },
                                onOpenCameraOcr = {
                                    openMainApp(openCameraOcr = true)
                                    switchMode(BubbleMode.BUBBLE)
                                },
                                onCloseService = { stopSelf() },
                                onDrag = { dx, dy -> dragWindowBy(dx, dy, checkTrash = false) }
                            )
                        }

                        BubbleMode.CROSSHAIR -> {
                            FloatingCrosshairLens(
                                isHindi = isHindiGlobal,
                                onDrag = { dx, dy -> dragWindowBy(dx, dy, checkTrash = false) },
                                onSolveClipboard = {
                                    val clip = readClipboardText()
                                    if (clip.isNotEmpty()) {
                                        externalExpression = clip
                                        switchMode(BubbleMode.SOLVER_CARD)
                                    } else {
                                        Toast.makeText(
                                            this@FloatingLensService,
                                            if (isHindiGlobal) "क्लिपबोर्ड में कोई समीकरण नहीं मिला" else "Copy an equation first, or tap Camera Scan",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                onOpenCameraOcr = {
                                    openMainApp(openCameraOcr = true)
                                    switchMode(BubbleMode.BUBBLE)
                                },
                                onOpenSolver = {
                                    externalExpression = null
                                    switchMode(BubbleMode.SOLVER_CARD)
                                },
                                onBackToBubble = { switchMode(BubbleMode.BUBBLE) }
                            )
                        }

                        BubbleMode.SOLVER_CARD -> {
                            FloatingOverlayContent(
                                initialExpression = externalExpression ?: "",
                                initialIsHindi = isHindiGlobal,
                                isSpeaking = isSpeaking,
                                onLanguageChanged = { hindi ->
                                    isHindiGlobal = hindi
                                    val prefsManager = (application as? SigmaMathApp)?.preferencesManager
                                    if (prefsManager != null) {
                                        serviceScope.launch {
                                            prefsManager.setIsHindi(hindi)
                                        }
                                    }
                                },
                                onSpeak = { sol, hi ->
                                    if (audioTutor != null) {
                                        if (audioTutor.isSpeaking.value) {
                                            audioTutor.stop()
                                        } else {
                                            audioTutor.speakSolution(sol, hi, ttsSpeechRate)
                                        }
                                    }
                                },
                                onMinimizeToBubble = {
                                    audioTutor?.stop()
                                    switchMode(BubbleMode.BUBBLE)
                                },
                                onClose = {
                                    audioTutor?.stop()
                                    stopSelf()
                                },
                                onDrag = { dx, dy -> dragWindowBy(dx, dy, checkTrash = false) },
                                onResize = { dw, dh -> resizeSolverCard(dw, dh) },
                                onPinchScale = { zoom -> pinchResizeSolverCard(zoom) },
                                onOpenMainApp = { eq ->
                                    openMainApp(equation = eq)
                                    switchMode(BubbleMode.BUBBLE)
                                }
                            )
                        }
                    }
                }
            }
        }

        overlayView = composeView
        windowManager.addView(composeView, params)
    }

    private fun switchMode(newMode: BubbleMode) {
        currentMode = newMode
        applyWindowParamsForMode(newMode)
    }

    private fun applyWindowParamsForMode(mode: BubbleMode) {
        val view = overlayView ?: return
        val p = params ?: return
        if (!view.isAttachedToWindow) return

        val density = resources.displayMetrics.density
        when (mode) {
            BubbleMode.BUBBLE -> {
                p.width = WindowManager.LayoutParams.WRAP_CONTENT
                p.height = WindowManager.LayoutParams.WRAP_CONTENT
                p.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                val estWidth = view.width.takeIf { it > 0 } ?: (64 * density).roundToInt()
                p.x = if (isDockedRight) {
                    (screenWidth - estWidth - edgeMarginPx).coerceAtLeast(0)
                } else {
                    edgeMarginPx
                }
            }

            BubbleMode.QUICK_MENU -> {
                p.width = WindowManager.LayoutParams.WRAP_CONTENT
                p.height = WindowManager.LayoutParams.WRAP_CONTENT
                p.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                val menuWidthEst = (280 * density).roundToInt()
                if (isDockedRight) {
                    p.x = (screenWidth - menuWidthEst - edgeMarginPx).coerceAtLeast(edgeMarginPx)
                } else {
                    p.x = edgeMarginPx
                }
                p.y = p.y.coerceIn(edgeMarginPx, (screenHeight - (180 * density).roundToInt()).coerceAtLeast(edgeMarginPx))
            }

            BubbleMode.CROSSHAIR -> {
                p.width = WindowManager.LayoutParams.WRAP_CONTENT
                p.height = WindowManager.LayoutParams.WRAP_CONTENT
                p.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                val lensWidthEst = (230 * density).roundToInt()
                p.x = ((screenWidth - lensWidthEst) / 2).coerceAtLeast(0)
                p.y = (screenHeight * 0.32f).roundToInt()
            }

            BubbleMode.SOLVER_CARD -> {
                val minW = (280 * density).roundToInt()
                val maxW = (420 * density).roundToInt().coerceAtMost(screenWidth)
                val cardWidth = (screenWidth * 0.92f).toInt().coerceIn(minW.coerceAtMost(maxW), maxW)
                p.width = cardWidth
                p.height = WindowManager.LayoutParams.WRAP_CONTENT
                p.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                p.x = ((screenWidth - cardWidth) / 2).coerceAtLeast(0)
                p.y = (screenHeight * 0.14f).roundToInt()
            }
        }
        windowManager.updateViewLayout(view, p)
    }

    private fun dragWindowBy(dx: Float, dy: Float, checkTrash: Boolean) {
        val view = overlayView ?: return
        val p = params ?: return
        if (!view.isAttachedToWindow) return

        val viewW = if (p.width > 0) p.width else view.width.takeIf { it > 0 } ?: 160
        val viewH = if (p.height > 0) p.height else view.height.takeIf { it > 0 } ?: 160
        val maxX = (screenWidth - viewW).coerceAtLeast(0)
        val maxY = (screenHeight - viewH.coerceAtMost(180)).coerceAtLeast(0)

        p.x = (p.x + dx.roundToInt()).coerceIn(0, maxX)
        p.y = (p.y + dy.roundToInt()).coerceIn(0, maxY)
        windowManager.updateViewLayout(view, p)

        if (checkTrash) {
            val bubbleCenterX = p.x + viewW / 2f
            val bubbleCenterY = p.y + viewH / 2f
            val trashCenterX = screenWidth / 2f
            val trashCenterY = screenHeight - (96f * resources.displayMetrics.density)
            val distX = abs(bubbleCenterX - trashCenterX)
            val distY = abs(bubbleCenterY - trashCenterY)
            val nearNow = distX < 130f * resources.displayMetrics.density && distY < 110f * resources.displayMetrics.density
            if (nearNow && !isNearTrashZone) {
                triggerHapticTick()
            }
            isNearTrashZone = nearNow
        }
    }

    private fun snapBubbleToNearestEdge() {
        val view = overlayView ?: return
        val p = params ?: return
        if (!view.isAttachedToWindow) return

        val viewW = view.width.takeIf { it > 0 } ?: (64 * resources.displayMetrics.density).roundToInt()
        val centerX = p.x + viewW / 2
        val snapRight = centerX >= screenWidth / 2
        isDockedRight = snapRight

        val startX = p.x
        val targetX = if (snapRight) {
            (screenWidth - viewW - edgeMarginPx).coerceAtLeast(0)
        } else {
            edgeMarginPx
        }

        edgeSnapAnimator?.cancel()
        edgeSnapAnimator = ValueAnimator.ofInt(startX, targetX).apply {
            duration = 220L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val v = overlayView ?: return@addUpdateListener
                if (v.isAttachedToWindow && currentMode == BubbleMode.BUBBLE) {
                    p.x = anim.animatedValue as Int
                    windowManager.updateViewLayout(v, p)
                }
            }
            start()
        }
    }

    private fun resizeSolverCard(dw: Float, dh: Float) {
        val view = overlayView ?: return
        val p = params ?: return
        if (!view.isAttachedToWindow) return

        val density = resources.displayMetrics.density
        val minW = (260 * density).roundToInt().coerceAtMost(screenWidth)
        val minH = (200 * density).roundToInt()
        val maxH = (screenHeight * 0.85f).toInt().coerceAtLeast(minH)

        val currentW = if (p.width > 0) p.width else view.width.takeIf { it > 0 } ?: (340 * density).roundToInt()
        val newWidth = (currentW + dw.roundToInt()).coerceIn(minW, screenWidth)
        val currentHeight = if (p.height > 0) p.height else view.height.takeIf { it > 0 } ?: (420 * density).roundToInt()
        val newHeight = if (dh != 0f) {
            (currentHeight + dh.roundToInt()).coerceIn(minH, maxH)
        } else {
            WindowManager.LayoutParams.WRAP_CONTENT
        }
        p.width = newWidth
        p.height = newHeight
        windowManager.updateViewLayout(view, p)
    }

    private fun pinchResizeSolverCard(zoom: Float) {
        val view = overlayView ?: return
        val p = params ?: return
        if (!view.isAttachedToWindow || abs(zoom - 1f) <= 0.005f) return

        val density = resources.displayMetrics.density
        val minW = (260 * density).roundToInt().coerceAtMost(screenWidth)
        val minH = (200 * density).roundToInt()
        val maxH = (screenHeight * 0.85f).toInt().coerceAtLeast(minH)

        val currentW = if (p.width > 0) p.width else view.width.takeIf { it > 0 } ?: (340 * density).roundToInt()
        p.width = (currentW * zoom).roundToInt().coerceIn(minW, screenWidth)
        if (p.height > 0) {
            p.height = (p.height * zoom).roundToInt().coerceIn(minH, maxH)
        }
        windowManager.updateViewLayout(view, p)
    }

    private fun readClipboardText(): String {
        return try {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()?.trim().orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    private fun peekClipboardMath(): String? {
        val text = readClipboardText()
        if (text.isEmpty() || text.length > 64) return null
        val looksLikeMath = text.any { it.isDigit() || it in setOf('+', '-', '*', '/', '=', '^', '∫') }
        return if (looksLikeMath) text else null
    }

    private fun openMainApp(equation: String? = null, openCameraOcr: Boolean = false) {
        val intent = Intent(this@FloatingLensService, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (!equation.isNullOrBlank()) {
                putExtra(MainActivity.EXTRA_EQUATION, equation)
            }
            if (openCameraOcr) {
                putExtra(MainActivity.EXTRA_OPEN_CAMERA_OCR, true)
            }
        }
        startActivity(intent)
    }

    private fun triggerHapticTick() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(25L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v?.vibrate(VibrationEffect.createOneShot(25L, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    v?.vibrate(25L)
                }
            }
        } catch (_: Exception) {
            // Safe no-op on devices without vibrator
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
        edgeSnapAnimator?.cancel()
        overlayView?.let { view ->
            if (view.isAttachedToWindow) {
                windowManager.removeView(view)
            }
            overlayView = null
        }
        trashView?.let { view ->
            if (view.isAttachedToWindow) {
                windowManager.removeView(view)
            }
            trashView = null
        }
        lifecycleOwner?.onDestroy()
        lifecycleOwner = null
        trashLifecycleOwner?.onDestroy()
        trashLifecycleOwner = null
    }
}

@Composable
fun FloatingBubbleOrb(
    isDockedRight: Boolean,
    isDragging: Boolean,
    onTap: () -> Unit,
    onDragStart: () -> Unit,
    onDrag: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isIdleDimmed by remember { mutableStateOf(false) }

    LaunchedEffect(isDragging) {
        if (isDragging) {
            isIdleDimmed = false
        } else {
            isIdleDimmed = false
            delay(2800L)
            isIdleDimmed = true
        }
    }

    val orbAlpha by animateFloatAsState(
        targetValue = if (isIdleDimmed && !isDragging) 0.76f else 1f,
        animationSpec = tween(300),
        label = "orbAlpha"
    )
    val orbScale by animateFloatAsState(
        targetValue = if (isDragging) 1.08f else 1f,
        animationSpec = tween(160),
        label = "orbScale"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    Box(
        modifier = modifier
            .size(64.dp)
            .alpha(orbAlpha)
            .scale(orbScale)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        isIdleDimmed = false
                        onTap()
                    }
                )
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { onDragStart() },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDrag(dragAmount.x, dragAmount.y)
                    }
                )
            }
            .testTag("floating_bubble_orb"),
        contentAlignment = Alignment.Center
    ) {
        // Outer soft neon glow ring
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(CircleShape)
                .border(
                    width = 2.dp,
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            NeonCyan.copy(alpha = pulseAlpha),
                            ElectricIndigo.copy(alpha = 0.8f),
                            NeonEmerald.copy(alpha = pulseAlpha),
                            NeonCyan.copy(alpha = pulseAlpha)
                        )
                    ),
                    shape = CircleShape
                )
        )

        // Core obsidian floating sphere
        Box(
            modifier = Modifier
                .size(52.dp)
                .shadow(10.dp, CircleShape, ambientColor = NeonCyan, spotColor = NeonCyan)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF1E293B), DarkBackground)
                    )
                )
                .border(1.5.dp, NeonCyan, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Σ",
                color = NeonCyan,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold
            )

            // Offline status dot
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(7.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(NeonEmerald)
                    .border(1.dp, DarkBackground, CircleShape)
            )
        }

        // Subtle dock indicator tab on screen-facing edge
        Box(
            modifier = Modifier
                .align(if (isDockedRight) Alignment.CenterEnd else Alignment.CenterStart)
                .width(3.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(NeonCyan.copy(alpha = 0.85f))
        )
    }
}

@Composable
fun FloatingTrashTarget(
    isHighlighted: Boolean,
    isHindi: Boolean
) {
    val scale by animateFloatAsState(
        targetValue = if (isHighlighted) 1.12f else 1f,
        animationSpec = tween(150),
        label = "trashScale"
    )
    Surface(
        color = if (isHighlighted) NeonRose else DarkSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(28.dp),
        modifier = Modifier
            .scale(scale)
            .border(1.5.dp, if (isHighlighted) Color.White else NeonRose, RoundedCornerShape(28.dp))
            .testTag("floating_trash_target")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = "Drop to close",
                tint = if (isHighlighted) DarkBackground else NeonRose,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isHindi) "बंद करने के लिए यहाँ छोड़ें" else "Drop here to close",
                color = if (isHighlighted) DarkBackground else TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun FloatingQuickMenu(
    isDockedRight: Boolean,
    isHindi: Boolean,
    clipboardMathPreview: String?,
    onCollapse: () -> Unit,
    onPasteAndSolve: () -> Unit,
    onOpenCrosshair: () -> Unit,
    onOpenSolver: () -> Unit,
    onOpenCameraOcr: () -> Unit,
    onCloseService: () -> Unit,
    onDrag: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = DarkSurface.copy(alpha = 0.97f),
        shape = RoundedCornerShape(28.dp),
        modifier = modifier
            .border(
                width = 1.5.dp,
                brush = Brush.horizontalGradient(listOf(NeonCyan, ElectricIndigo)),
                shape = RoundedCornerShape(28.dp)
            )
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
            .testTag("floating_quick_menu")
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val actionButtons: @Composable () -> Unit = {
                    QuickOrbAction(
                        icon = Icons.Default.Calculate,
                        label = if (isHindi) "हल" else "Solve",
                        tint = NeonCyan,
                        onClick = onOpenSolver,
                        testTag = "quick_menu_solve"
                    )
                    QuickOrbAction(
                        icon = Icons.Default.ContentPaste,
                        label = if (isHindi) "पेस्ट" else "Paste",
                        tint = NeonEmerald,
                        badge = clipboardMathPreview != null,
                        onClick = onPasteAndSolve,
                        testTag = "quick_menu_paste"
                    )
                    QuickOrbAction(
                        icon = Icons.Default.GpsFixed,
                        label = if (isHindi) "लेंस" else "Lens",
                        tint = ElectricIndigo,
                        onClick = onOpenCrosshair,
                        testTag = "quick_menu_lens"
                    )
                    QuickOrbAction(
                        icon = Icons.Default.CameraAlt,
                        label = if (isHindi) "कैमरा" else "Scan",
                        tint = NeonAmber,
                        onClick = onOpenCameraOcr,
                        testTag = "quick_menu_camera"
                    )
                    QuickOrbAction(
                        icon = Icons.Default.Close,
                        label = if (isHindi) "बंद" else "Off",
                        tint = NeonRose,
                        onClick = onCloseService,
                        testTag = "quick_menu_close"
                    )
                }

                val orbToggle: @Composable () -> Unit = {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(DarkBackground)
                            .border(1.5.dp, NeonCyan, CircleShape)
                            .clickable(onClick = onCollapse)
                            .testTag("quick_menu_collapse"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Σ",
                            color = NeonCyan,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                if (isDockedRight) {
                    actionButtons()
                    orbToggle()
                } else {
                    orbToggle()
                    actionButtons()
                }
            }

            if (clipboardMathPreview != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = DarkBackground,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onPasteAndSolve)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "⚡",
                            fontSize = 11.sp
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isHindi) "क्लिपबोर्ड: $clipboardMathPreview" else "Solve copied: $clipboardMathPreview",
                            color = NeonEmerald,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 220.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickOrbAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    badge: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag(testTag)
    ) {
        Box {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(DarkBackground)
                    .border(1.dp, tint.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (badge) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(NeonEmerald)
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = TextSecondary,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun FloatingCrosshairLens(
    isHindi: Boolean,
    onDrag: (Float, Float) -> Unit,
    onSolveClipboard: () -> Unit,
    onOpenCameraOcr: () -> Unit,
    onOpenSolver: () -> Unit,
    onBackToBubble: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
            .testTag("floating_crosshair_lens")
    ) {
        // Hi-Translate Style Scanning Crosshair Reticle
        Box(
            modifier = Modifier.size(76.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f - 4f
                val c = Offset(size.width / 2f, size.height / 2f)
                drawCircle(
                    color = NeonCyan,
                    radius = r,
                    center = c,
                    style = Stroke(width = 4f)
                )
                drawCircle(
                    color = ElectricIndigo.copy(alpha = 0.45f),
                    radius = r - 10f,
                    center = c,
                    style = Stroke(width = 2f)
                )
                // Crosshair ticks
                drawLine(NeonCyan, Offset(c.x - r - 6f, c.y), Offset(c.x - r + 10f, c.y), strokeWidth = 4f)
                drawLine(NeonCyan, Offset(c.x + r - 10f, c.y), Offset(c.x + r + 6f, c.y), strokeWidth = 4f)
                drawLine(NeonCyan, Offset(c.x, c.y - r - 6f), Offset(c.x, c.y - r + 10f), strokeWidth = 4f)
                drawLine(NeonCyan, Offset(c.x, c.y + r - 10f), Offset(c.x, c.y + r + 6f), strokeWidth = 4f)
            }

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(DarkBackground.copy(alpha = 0.9f))
                    .border(1.dp, NeonCyan, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Σ",
                    color = NeonCyan,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Smart Target Action Pill attached under the crosshair
        Surface(
            color = DarkSurface.copy(alpha = 0.96f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.border(1.2.dp, NeonCyan, RoundedCornerShape(16.dp))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (isHindi) "गणित लेंस • ड्रैग करें और चुनें" else "Smart Lens • Drag & Pick Action",
                    color = NeonCyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LensActionChip(
                        icon = Icons.Default.ContentPaste,
                        label = if (isHindi) "पेस्ट" else "Paste",
                        tint = NeonEmerald,
                        onClick = onSolveClipboard
                    )
                    LensActionChip(
                        icon = Icons.Default.CameraAlt,
                        label = if (isHindi) "स्कैन" else "Scan",
                        tint = NeonAmber,
                        onClick = onOpenCameraOcr
                    )
                    LensActionChip(
                        icon = Icons.Default.Keyboard,
                        label = if (isHindi) "लिखें" else "Type",
                        tint = NeonCyan,
                        onClick = onOpenSolver
                    )
                    LensActionChip(
                        icon = Icons.Default.CloseFullscreen,
                        label = "Σ",
                        tint = TextSecondary,
                        onClick = onBackToBubble
                    )
                }
            }
        }
    }
}

@Composable
private fun LensActionChip(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        color = DarkBackground,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .border(1.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(13.dp))
            Spacer(modifier = Modifier.width(3.dp))
            Text(text = label, color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun FloatingOverlayContent(
    onClose: () -> Unit,
    onDrag: (Float, Float) -> Unit,
    onResize: (Float, Float) -> Unit,
    onPinchScale: (Float) -> Unit,
    onOpenMainApp: (String) -> Unit,
    initialExpression: String = "",
    initialIsHindi: Boolean = false,
    isSpeaking: Boolean = false,
    onLanguageChanged: (Boolean) -> Unit = {},
    onSpeak: (MathSolution, Boolean) -> Unit = { _, _ -> },
    onMinimizeToBubble: () -> Unit = {}
) {
    var isCompact by remember { mutableStateOf(false) }
    var showAllSteps by remember { mutableStateOf(false) }
    var expression by remember(initialExpression) { mutableStateOf(initialExpression) }
    var solution by remember(initialExpression) {
        mutableStateOf(
            if (initialExpression.isNotBlank()) SmartMathEngine.solve(initialExpression) else null
        )
    }
    var isHindi by remember(initialIsHindi) { mutableStateOf(initialIsHindi) }

    val context = LocalContext.current
    val quickSamples = listOf("3x + 15 = 45", "2x^2 + 5x - 12 = 0", "d/dx(x^3)", "sin(30 deg)")

    Surface(
        color = DarkSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .border(1.8.dp, NeonCyan, RoundedCornerShape(18.dp))
            .pointerInput(Unit) {
                detectTransformGestures { _, _, zoom, _ ->
                    if (zoom != 1f) {
                        onPinchScale(zoom)
                    }
                }
            }
            .testTag("floating_lens_overlay")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
        ) {
            // Drag Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DarkBackground)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onDrag(dragAmount.x, dragAmount.y)
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(NeonCyan.copy(alpha = 0.85f))
                        .align(Alignment.TopCenter)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color(0x2600E5FF),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = if (isHindi) "Σ स्मार्ट फ्लोटिंग सॉल्वर" else "Σ Smart Floating Solver",
                            color = NeonCyan,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (isHindi) "हिन्दी" else "EN",
                            color = NeonCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    isHindi = !isHindi
                                    onLanguageChanged(isHindi)
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )

                        Spacer(modifier = Modifier.width(2.dp))

                        // Minimize back to Bubble orb
                        IconButton(
                            onClick = onMinimizeToBubble,
                            modifier = Modifier
                                .size(28.dp)
                                .testTag("floating_minimize_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.BubbleChart,
                                contentDescription = "Minimize to Bubble",
                                tint = ElectricIndigo,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        // Compact / Expand toggle
                        IconButton(
                            onClick = { isCompact = !isCompact },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = if (isCompact) Icons.Default.OpenInFull else Icons.Default.CloseFullscreen,
                                contentDescription = "Toggle Compact",
                                tint = TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        // Close service
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close Lens",
                                tint = NeonRose,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Body Content
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .padding(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    // Equation & Result Card
                    Surface(
                        color = DarkBackground,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = expression.ifEmpty {
                                        if (isHindi) "नीचे लिखें या पेस्ट करें..." else "Type below or paste math..."
                                    },
                                    color = if (expression.isEmpty()) TextMuted else TextPrimary,
                                    fontSize = 14.sp,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.weight(1f)
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (solution != null) {
                                        IconButton(
                                            onClick = { solution?.let { onSpeak(it, isHindi) } },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isSpeaking) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeMute,
                                                contentDescription = "Audio Tutor",
                                                tint = if (isSpeaking) NeonEmerald else NeonCyan,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }

                                    // 1-Tap Copy Answer OR Paste Clipboard button
                                    Button(
                                        onClick = {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            val activeSol = solution
                                            if (activeSol != null && activeSol.isSuccess) {
                                                val clip = ClipData.newPlainText("SigmaMath Answer", activeSol.finalAnswer)
                                                clipboard.setPrimaryClip(clip)
                                                Toast.makeText(
                                                    context,
                                                    if (isHindi) "उत्तर कॉपी किया गया!" else "Copied to clipboard!",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            } else {
                                                val pasted = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                                                if (pasted.isNotEmpty()) {
                                                    expression = pasted
                                                    solution = SmartMathEngine.solve(pasted)
                                                } else {
                                                    Toast.makeText(
                                                        context,
                                                        if (isHindi) "क्लिपबोर्ड खाली है" else "Clipboard is empty",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = DarkBackground),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier
                                            .height(30.dp)
                                            .testTag("floating_autofill_button")
                                    ) {
                                        Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(13.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (solution?.isSuccess == true) {
                                                if (isHindi) "कॉपी" else "1-Tap Fill"
                                            } else {
                                                if (isHindi) "पेस्ट" else "Paste"
                                            },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            val activeSol = solution
                            if (activeSol != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "= ${activeSol.finalAnswer}",
                                    color = if (activeSol.isSuccess) NeonEmerald else NeonRose,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                activeSol.verificationProof?.let { proof ->
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "✓ $proof",
                                        color = NeonEmerald.copy(alpha = 0.85f),
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    quickSamples.forEach { sample ->
                                        Surface(
                                            color = DarkSurface,
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    expression = sample
                                                    solution = SmartMathEngine.solve(sample)
                                                }
                                        ) {
                                            Text(
                                                text = sample,
                                                color = NeonCyan,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = !isCompact) {
                        Column {
                            val activeSol = solution
                            if (activeSol != null && activeSol.steps.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showAllSteps = !showAllSteps },
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val firstStep = activeSol.steps.first()
                                    Text(
                                        text = "Step 1: ${if (isHindi) firstStep.titleHi else firstStep.titleEn}",
                                        color = NeonCyan,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (showAllSteps) {
                                            if (isHindi) "कम ▲" else "Hide ▲"
                                        } else {
                                            if (isHindi) "${activeSol.steps.size} चरण ▼" else "${activeSol.steps.size} Steps ▼"
                                        },
                                        color = ElectricIndigo,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                if (showAllSteps) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    activeSol.steps.forEach { step ->
                                        Text(
                                            text = "${step.stepNumber}. ${if (isHindi) step.titleHi else step.titleEn}: ${if (isHindi) step.detailHi else step.detailEn}",
                                            color = TextSecondary,
                                            fontSize = 10.sp,
                                            lineHeight = 14.sp,
                                            modifier = Modifier.padding(vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            MathKeypad(
                                onKeyPress = { k ->
                                    expression += k
                                    solution = if (expression.isNotBlank()) SmartMathEngine.solve(expression) else null
                                },
                                onBackspace = {
                                    if (expression.isNotEmpty()) {
                                        expression = expression.dropLast(1)
                                        solution = if (expression.isNotBlank()) SmartMathEngine.solve(expression) else null
                                    }
                                },
                                onClear = {
                                    expression = ""
                                    solution = null
                                },
                                onSolve = {
                                    if (expression.isNotBlank()) {
                                        solution = SmartMathEngine.solve(expression)
                                    }
                                }
                            )
                        }
                    }
                }

                // Bottom bar with Open Full App & Resize Grip Handle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { onOpenMainApp(expression) },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = if (isHindi) "पूर्ण ऐप में खोलें" else "Open Full App",
                            color = NeonCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .pointerInput(Unit) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    onResize(dragAmount.x, dragAmount.y)
                                }
                            }
                            .testTag("floating_resize_grip"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.OpenInFull,
                            contentDescription = "Resize Grip",
                            tint = NeonCyan,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
