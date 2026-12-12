package com.sigmamath.solver.lens

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/**
 * Interactive Full-Screen Area Snip Viewfinder (Explicit State Machine):
 * 1. UNINITIALIZED -> SELECTING_REGION -> CAPTURING_CLEAN_FRAME -> PROCESSING_OCR -> DISMISSED.
 * 2. Semi-transparent dimmed overlay with clear crop hole & 4 corner resize handles.
 * 3. Hides overlay cleanly during the screenshot frame (CAPTURING_CLEAN_FRAME) so capture is unobstructed.
 * 4. Shows interactive loadingOverlay with live Cancel button while ML Kit OCR runs (PROCESSING_OCR).
 */
@SuppressLint("ViewConstructor")
class FloatingAreaSnipView(
    context: Context,
    private val isHindi: Boolean = true,
    private val onSnipConfirmed: (cropX: Int, cropY: Int, cropWidth: Int, cropHeight: Int) -> Unit,
    private val onDismiss: () -> Unit
) : FrameLayout(context) {

    enum class SnipViewfinderState {
        UNINITIALIZED,
        SELECTING_REGION,
        CAPTURING_CLEAN_FRAME,
        PROCESSING_OCR,
        DISMISSED
    }

    var viewfinderState: SnipViewfinderState = SnipViewfinderState.UNINITIALIZED
        private set

    private val cropRect = RectF()
    private var topSystemInsetPx: Int = 0
    private var bottomSystemInsetPx: Int = 0

    private lateinit var canvasView: SnipCanvasView
    private lateinit var topBarView: LinearLayout
    private lateinit var bottomBarScrollView: HorizontalScrollView
    private lateinit var bottomBarView: LinearLayout
    private lateinit var loadingOverlay: LinearLayout

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        requestFocus()
        topSystemInsetPx = dpToPx(28f)
        bottomSystemInsetPx = dpToPx(36f)

        setupViews()
        setupWindowInsets()
    }

    private fun dpToPx(dp: Float): Int {
        return (dp * context.resources.displayMetrics.density + 0.5f).toInt()
    }

    private fun setupWindowInsets() {
        setOnApplyWindowInsetsListener { _, insets ->
            val topInset: Int
            val bottomInset: Int
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val sys = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                )
                topInset = sys.top
                bottomInset = sys.bottom
            } else {
                @Suppress("DEPRECATION")
                topInset = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottomInset = insets.systemWindowInsetBottom
            }
            topSystemInsetPx = topInset.coerceAtLeast(dpToPx(12f))
            bottomSystemInsetPx = bottomInset.coerceAtLeast(dpToPx(16f))

            (topBarView.layoutParams as? LayoutParams)?.let { lp ->
                lp.topMargin = topSystemInsetPx + dpToPx(8f)
                topBarView.layoutParams = lp
            }
            (bottomBarScrollView.layoutParams as? LayoutParams)?.let { lp ->
                lp.bottomMargin = bottomSystemInsetPx + dpToPx(12f)
                bottomBarScrollView.layoutParams = lp
            }
            canvasView.invalidate()
            insets
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        requestApplyInsets()
    }

    private fun setupViews() {
        // 1. Drawing Canvas for Dim Overlay & Crop Box
        canvasView = SnipCanvasView(context)
        addView(canvasView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // 2. Top Header Bar
        topBarView = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpToPx(14f), dpToPx(8f), dpToPx(10f), dpToPx(8f))

            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EE0F172A"))
                cornerRadius = dpToPx(16f).toFloat()
                setStroke(dpToPx(1f), Color.parseColor("#6366F1"))
            }

            val iconText = TextView(context).apply {
                text = "📷"
                textSize = 18f
                setPadding(0, 0, dpToPx(8f), 0)
            }
            addView(iconText)

            val textColumn = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)

                val titleView = TextView(context).apply {
                    text = if (isHindi) "OCR स्निप टूल" else "Area Snip & OCR"
                    setTextColor(Color.WHITE)
                    textSize = 13f
                    typeface = Typeface.DEFAULT_BOLD
                }
                val subView = TextView(context).apply {
                    text = if (isHindi) "बॉक्स को सवाल पर रखें और 'हल करें' दबाएं" else "Drag box over equation & tap Solve"
                    setTextColor(Color.parseColor("#94A3B8"))
                    textSize = 10f
                }
                addView(titleView)
                addView(subView)
            }
            addView(textColumn)

            // Close button (✖) with 48dp minimum touch target
            val closeBtn = TextView(context).apply {
                text = "✖"
                textSize = 15f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                contentDescription = if (isHindi) "बंद करें" else "Close"
                val btnSize = dpToPx(48f)
                layoutParams = LinearLayout.LayoutParams(btnSize, btnSize)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#DC2626"))
                }
                setOnClickListener { cancelSnip() }
            }
            addView(closeBtn)
        }

        val topParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            setMargins(dpToPx(14f), topSystemInsetPx + dpToPx(8f), dpToPx(14f), 0)
        }
        addView(topBarView, topParams)

        // 3. Bottom Action Controls Bar wrapped in HorizontalScrollView to prevent clipping on narrow 360dp Hindi screens
        bottomBarView = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpToPx(8f), dpToPx(8f), dpToPx(8f), dpToPx(8f))

            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F50F172A"))
                cornerRadius = dpToPx(20f).toFloat()
                setStroke(dpToPx(1.2f), Color.parseColor("#6366F1"))
            }

            // Cancel Button
            val cancelBtn = TextView(context).apply {
                text = if (isHindi) "✖ रद्द" else "✖ Cancel"
                textSize = 12f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                minHeight = dpToPx(48f)
                minWidth = dpToPx(48f)
                setPadding(dpToPx(12f), dpToPx(10f), dpToPx(12f), dpToPx(10f))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#334155"))
                    cornerRadius = dpToPx(12f).toFloat()
                }
                setOnClickListener { cancelSnip() }
            }
            addView(cancelBtn)

            val spacer0 = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(dpToPx(6f), 1)
            }
            addView(spacer0)

            // Reset Box Button
            val resetBtn = TextView(context).apply {
                text = if (isHindi) "↺ रीसेट" else "↺ Reset"
                textSize = 12f
                setTextColor(Color.parseColor("#CBD5E1"))
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                minHeight = dpToPx(48f)
                minWidth = dpToPx(48f)
                setPadding(dpToPx(10f), dpToPx(10f), dpToPx(10f), dpToPx(10f))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#1E293B"))
                    cornerRadius = dpToPx(12f).toFloat()
                    setStroke(dpToPx(1f), Color.parseColor("#475569"))
                }
                setOnClickListener { canvasView.resetBoxToCenter() }
            }
            addView(resetBtn)

            val spacer1 = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(dpToPx(6f), 1)
            }
            addView(spacer1)

            // Full Screen Snip Button
            val fullScreenBtn = TextView(context).apply {
                text = if (isHindi) "📱 पूरी स्क्रीन" else "📱 Full"
                textSize = 12f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                minHeight = dpToPx(48f)
                minWidth = dpToPx(48f)
                setPadding(dpToPx(12f), dpToPx(10f), dpToPx(12f), dpToPx(10f))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#1E1B4B"))
                    cornerRadius = dpToPx(12f).toFloat()
                    setStroke(dpToPx(1f), Color.parseColor("#818CF8"))
                }
                setOnClickListener {
                    snipFullScreen()
                }
            }
            addView(fullScreenBtn)

            val spacer2 = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(dpToPx(6f), 1)
            }
            addView(spacer2)

            // Solve / Confirm Button
            val solveBtn = TextView(context).apply {
                text = if (isHindi) "Σ हल करें" else "Σ Solve"
                textSize = 12.5f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                minHeight = dpToPx(48f)
                minWidth = dpToPx(48f)
                setPadding(dpToPx(16f), dpToPx(10f), dpToPx(16f), dpToPx(10f))
                background = GradientDrawable().apply {
                    colors = intArrayOf(Color.parseColor("#4F46E5"), Color.parseColor("#7C3AED"), Color.parseColor("#EC4899"))
                    orientation = GradientDrawable.Orientation.LEFT_RIGHT
                    cornerRadius = dpToPx(14f).toFloat()
                }
                setOnClickListener { confirmSnip() }
            }
            addView(solveBtn)
        }

        bottomBarScrollView = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            addView(bottomBarView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        }

        val bottomParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            setMargins(dpToPx(10f), 0, dpToPx(10f), bottomSystemInsetPx + dpToPx(12f))
        }
        addView(bottomBarScrollView, bottomParams)

        // 4. Loading Overlay (shown right after clean screenshot capture while OCR runs)
        loadingOverlay = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            setBackgroundColor(Color.parseColor("#CC000000"))

            val spinner = ProgressBar(context).apply {
                isIndeterminate = true
            }
            addView(spinner)

            val loadingText = TextView(context).apply {
                text = if (isHindi) "गणितीय प्रश्न पहचाना जा रहा है..." else "Scanning math problem..."
                setTextColor(Color.WHITE)
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, dpToPx(12f), 0, dpToPx(16f))
            }
            addView(loadingText)

            val cancelLoadingBtn = TextView(context).apply {
                text = if (isHindi) "✖ रद्द करें" else "✖ Cancel"
                setTextColor(Color.WHITE)
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                minHeight = dpToPx(48f)
                minWidth = dpToPx(96f)
                setPadding(dpToPx(20f), dpToPx(12f), dpToPx(20f), dpToPx(12f))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#334155"))
                    cornerRadius = dpToPx(12f).toFloat()
                    setStroke(dpToPx(1f), Color.parseColor("#64748B"))
                }
                setOnClickListener { cancelSnip() }
            }
            addView(cancelLoadingBtn)
        }
        addView(loadingOverlay, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) {
                cancelSnip()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    /**
     * Phase 1 after confirmation: completely remove overlay from SurfaceFlinger composition
     * (`alpha = 0f`, `View.GONE`) so Accessibility `takeScreenshot` / `MediaProjection`
     * captures a 100% clean, tint-free, border-free frame of the underlying screen.
     */
    fun enterCapturingState() {
        if (viewfinderState == SnipViewfinderState.DISMISSED) return
        viewfinderState = SnipViewfinderState.CAPTURING_CLEAN_FRAME
        canvasView.resetTouchState()
        canvasView.visibility = View.GONE
        topBarView.visibility = View.GONE
        bottomBarScrollView.visibility = View.GONE
        loadingOverlay.visibility = View.GONE
        alpha = 0f
        visibility = View.GONE
        invalidate()
    }

    /**
     * Phase 2 after screenshot completes: restore visibility and display loading spinner + Cancel button
     * while ML Kit Dual-Script OCR processes the cropped bitmap.
     */
    fun enterProcessingState() {
        if (viewfinderState == SnipViewfinderState.DISMISSED) return
        viewfinderState = SnipViewfinderState.PROCESSING_OCR
        alpha = 1f
        visibility = View.VISIBLE
        canvasView.visibility = View.VISIBLE
        topBarView.visibility = View.GONE
        bottomBarScrollView.visibility = View.GONE
        loadingOverlay.visibility = View.VISIBLE
        invalidate()
    }

    private fun snipFullScreen() {
        if (viewfinderState != SnipViewfinderState.SELECTING_REGION) return
        // Read screen position & dimensions BEFORE enterCapturingState() sets View.GONE
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        val viewW = width.coerceAtLeast(1)
        val viewH = height.coerceAtLeast(1)

        enterCapturingState()

        onSnipConfirmed(
            loc[0].coerceAtLeast(0),
            loc[1].coerceAtLeast(0),
            viewW,
            viewH
        )
    }

    fun confirmSnip() {
        if (viewfinderState != SnipViewfinderState.SELECTING_REGION) return
        // Read screen position & dimensions BEFORE enterCapturingState() sets View.GONE
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        val viewW = width.coerceAtLeast(1)
        val viewH = height.coerceAtLeast(1)
        val cropLeft = (loc[0] + cropRect.left.toInt()).coerceAtLeast(0)
        val cropTop = (loc[1] + cropRect.top.toInt()).coerceAtLeast(0)
        val cropW = cropRect.width().toInt().coerceIn(1, viewW)
        val cropH = cropRect.height().toInt().coerceIn(1, viewH)

        enterCapturingState()

        onSnipConfirmed(cropLeft, cropTop, cropW, cropH)
    }

    fun cancelSnip() {
        if (viewfinderState == SnipViewfinderState.DISMISSED) return
        viewfinderState = SnipViewfinderState.DISMISSED
        canvasView.resetTouchState()
        loadingOverlay.visibility = View.GONE
        onDismiss()
    }

    /**
     * Inner Canvas View handling drawing the translucent dark overlay,
     * the transparent cutout, glowing borders, and interactive touch handles.
     */
    @SuppressLint("ClickableViewAccessibility")
    inner class SnipCanvasView(context: Context) : View(context) {

        private val dimPaint = Paint().apply {
            color = Color.parseColor("#A6000000") // 65% dark dim
            style = Paint.Style.FILL
        }
        private val transparentPaint = Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        private val borderPaint = Paint().apply {
            color = Color.parseColor("#818CF8")
            style = Paint.Style.STROKE
            strokeWidth = dpToPx(2.5f).toFloat()
            isAntiAlias = true
        }
        private val handlePaint = Paint().apply {
            color = Color.parseColor("#EC4899")
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        private val handleBorderPaint = Paint().apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = dpToPx(2f).toFloat()
            isAntiAlias = true
        }

        private val gridPaint = Paint().apply {
            color = Color.parseColor("#55FFFFFF")
            style = Paint.Style.STROKE
            strokeWidth = dpToPx(1f).toFloat()
            isAntiAlias = true
        }
        private val bracketPaint = Paint().apply {
            color = Color.parseColor("#38BDF8")
            style = Paint.Style.STROKE
            strokeWidth = dpToPx(4f).toFloat()
            strokeCap = Paint.Cap.ROUND
            isAntiAlias = true
        }
        private val badgeBgPaint = Paint().apply {
            color = Color.parseColor("#DD0F172A")
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        private val badgeTextPaint = Paint().apply {
            color = Color.parseColor("#38BDF8")
            textSize = dpToPx(11f).toFloat()
            typeface = Typeface.DEFAULT_BOLD
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
        }

        private var activeTouchMode = TouchMode.NONE
        private var activePointerId = MotionEvent.INVALID_POINTER_ID
        private var lastTouchX = 0f
        private var lastTouchY = 0f
        private val handleRadius = dpToPx(20f).toFloat()
        private val minBoxWidth = dpToPx(100f).toFloat()
        private val minBoxHeight = dpToPx(60f).toFloat()

        init {
            setWillNotDraw(false)
            setLayerType(LAYER_TYPE_HARDWARE, null)
        }

        fun resetTouchState() {
            activeTouchMode = TouchMode.NONE
            activePointerId = MotionEvent.INVALID_POINTER_ID
        }

        fun resetBoxToCenter() {
            if (width <= 0 || height <= 0) return
            val boxW = (width * 0.85f).coerceAtMost(dpToPx(380f).toFloat())
            val boxH = (height * 0.28f).coerceIn(dpToPx(160f).toFloat(), dpToPx(320f).toFloat())
            val left = (width - boxW) / 2f
            val top = (height - boxH) / 2.5f
            cropRect.set(left, top, left + boxW, top + boxH)
            invalidate()
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            if (viewfinderState == SnipViewfinderState.UNINITIALIZED && w > 0 && h > 0) {
                viewfinderState = SnipViewfinderState.SELECTING_REGION
                val boxW = (w * 0.85f).coerceAtMost(dpToPx(380f).toFloat())
                val boxH = (h * 0.28f).coerceIn(dpToPx(160f).toFloat(), dpToPx(320f).toFloat())
                val left = (w - boxW) / 2f
                val top = (h - boxH) / 2.5f
                cropRect.set(left, top, left + boxW, top + boxH)
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (viewfinderState == SnipViewfinderState.UNINITIALIZED ||
                viewfinderState == SnipViewfinderState.CAPTURING_CLEAN_FRAME ||
                viewfinderState == SnipViewfinderState.DISMISSED
            ) {
                return
            }

            // 1. Dim the whole screen
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dimPaint)

            // 2. Cut out clear transparent viewport
            canvas.drawRect(cropRect, transparentPaint)

            // 3. Subtle rule-of-thirds alignment grid while dragging/resizing
            if (activeTouchMode != TouchMode.NONE) {
                val thirdW = cropRect.width() / 3f
                val thirdH = cropRect.height() / 3f
                canvas.drawLine(cropRect.left + thirdW, cropRect.top, cropRect.left + thirdW, cropRect.bottom, gridPaint)
                canvas.drawLine(cropRect.left + thirdW * 2f, cropRect.top, cropRect.left + thirdW * 2f, cropRect.bottom, gridPaint)
                canvas.drawLine(cropRect.left, cropRect.top + thirdH, cropRect.right, cropRect.top + thirdH, gridPaint)
                canvas.drawLine(cropRect.left, cropRect.top + thirdH * 2f, cropRect.right, cropRect.top + thirdH * 2f, gridPaint)
            }

            // 4. Draw crisp bounding border + precision corner L-brackets
            canvas.drawRect(cropRect, borderPaint)
            val bLen = dpToPx(18f).toFloat().coerceAtMost(minOf(cropRect.width(), cropRect.height()) * 0.35f)
            canvas.drawLine(cropRect.left, cropRect.top, cropRect.left + bLen, cropRect.top, bracketPaint)
            canvas.drawLine(cropRect.left, cropRect.top, cropRect.left, cropRect.top + bLen, bracketPaint)
            canvas.drawLine(cropRect.right, cropRect.top, cropRect.right - bLen, cropRect.top, bracketPaint)
            canvas.drawLine(cropRect.right, cropRect.top, cropRect.right, cropRect.top + bLen, bracketPaint)
            canvas.drawLine(cropRect.left, cropRect.bottom, cropRect.left + bLen, cropRect.bottom, bracketPaint)
            canvas.drawLine(cropRect.left, cropRect.bottom, cropRect.left, cropRect.bottom - bLen, bracketPaint)
            canvas.drawLine(cropRect.right, cropRect.bottom, cropRect.right - bLen, cropRect.bottom, bracketPaint)
            canvas.drawLine(cropRect.right, cropRect.bottom, cropRect.right, cropRect.bottom - bLen, bracketPaint)

            // 5. Draw 4 corner resize handles
            val corners = listOf(
                Pair(cropRect.left, cropRect.top),
                Pair(cropRect.right, cropRect.top),
                Pair(cropRect.left, cropRect.bottom),
                Pair(cropRect.right, cropRect.bottom)
            )
            corners.forEach { (cx, cy) ->
                canvas.drawCircle(cx, cy, handleRadius * 0.52f, handlePaint)
                canvas.drawCircle(cx, cy, handleRadius * 0.52f, handleBorderPaint)
            }

            // 6. Live crop size pill badge above (or below when near top) the cutout
            val sizeLabel = "${cropRect.width().toInt()} × ${cropRect.height().toInt()}"
            val pillW = dpToPx(86f).toFloat()
            val pillH = dpToPx(22f).toFloat()
            val pillCx = cropRect.centerX().coerceIn(pillW / 2f + dpToPx(8f), width - pillW / 2f - dpToPx(8f))
            val aboveTop = cropRect.top - pillH - dpToPx(8f)
            val pillTop = if (aboveTop >= topSystemInsetPx + dpToPx(4f)) {
                aboveTop
            } else {
                (cropRect.bottom + dpToPx(8f)).coerceAtMost(height - pillH - dpToPx(8f))
            }
            val badgeRect = RectF(pillCx - pillW / 2f, pillTop, pillCx + pillW / 2f, pillTop + pillH)
            canvas.drawRoundRect(badgeRect, dpToPx(11f).toFloat(), dpToPx(11f).toFloat(), badgeBgPaint)
            canvas.drawText(sizeLabel, badgeRect.centerX(), badgeRect.centerY() + dpToPx(4f), badgeTextPaint)
        }

        private fun minCropTop(): Float = (topSystemInsetPx * 0.25f).coerceAtLeast(0f)
        private fun maxCropBottom(maxH: Float): Float = (maxH - bottomSystemInsetPx * 0.25f).coerceAtMost(maxH)

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (viewfinderState != SnipViewfinderState.SELECTING_REGION) return false

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    activePointerId = event.getPointerId(0)
                    val x = event.getX(0)
                    val y = event.getY(0)
                    lastTouchX = x
                    lastTouchY = y

                    activeTouchMode = when {
                        isNear(x, y, cropRect.right, cropRect.bottom) -> TouchMode.RESIZE_BR
                        isNear(x, y, cropRect.left, cropRect.bottom) -> TouchMode.RESIZE_BL
                        isNear(x, y, cropRect.right, cropRect.top) -> TouchMode.RESIZE_TR
                        isNear(x, y, cropRect.left, cropRect.top) -> TouchMode.RESIZE_TL
                        cropRect.contains(x, y) -> TouchMode.DRAG_BOX
                        else -> {
                            val w = cropRect.width()
                            val h = cropRect.height()
                            val minTop = minCropTop()
                            val maxTop = (maxCropBottom(height.toFloat()) - h).coerceAtLeast(minTop)
                            val newLeft = (x - w / 2f).coerceIn(0f, (width.toFloat() - w).coerceAtLeast(0f))
                            val newTop = (y - h / 2f).coerceIn(minTop, maxTop)
                            cropRect.set(newLeft, newTop, newLeft + w, newTop + h)
                            invalidate()
                            TouchMode.DRAG_BOX
                        }
                    }
                    return true
                }

                MotionEvent.ACTION_POINTER_DOWN -> {
                    // Ignore secondary touches so 2 fingers do not distort crop box
                    return true
                }

                MotionEvent.ACTION_MOVE -> {
                    val pointerIndex = event.findPointerIndex(activePointerId)
                    if (pointerIndex == -1) return false

                    val x = event.getX(pointerIndex)
                    val y = event.getY(pointerIndex)

                    val dx = x - lastTouchX
                    val dy = y - lastTouchY

                    val maxW = width.toFloat()
                    val maxH = height.toFloat()
                    val minTop = minCropTop()
                    val maxBottom = maxCropBottom(maxH)

                    when (activeTouchMode) {
                        TouchMode.DRAG_BOX -> {
                            val w = cropRect.width()
                            val h = cropRect.height()

                            val newLeft = (cropRect.left + dx).coerceIn(0f, (maxW - w).coerceAtLeast(0f))
                            val newTop = (cropRect.top + dy).coerceIn(minTop, (maxBottom - h).coerceAtLeast(minTop))
                            cropRect.set(newLeft, newTop, newLeft + w, newTop + h)
                        }
                        TouchMode.RESIZE_BR -> {
                            cropRect.right = (cropRect.right + dx).coerceIn(cropRect.left + minBoxWidth, maxW)
                            cropRect.bottom = (cropRect.bottom + dy).coerceIn(cropRect.top + minBoxHeight, maxBottom)
                        }
                        TouchMode.RESIZE_BL -> {
                            cropRect.left = (cropRect.left + dx).coerceIn(0f, cropRect.right - minBoxWidth)
                            cropRect.bottom = (cropRect.bottom + dy).coerceIn(cropRect.top + minBoxHeight, maxBottom)
                        }
                        TouchMode.RESIZE_TR -> {
                            cropRect.right = (cropRect.right + dx).coerceIn(cropRect.left + minBoxWidth, maxW)
                            cropRect.top = (cropRect.top + dy).coerceIn(minTop, cropRect.bottom - minBoxHeight)
                        }
                        TouchMode.RESIZE_TL -> {
                            cropRect.left = (cropRect.left + dx).coerceIn(0f, cropRect.right - minBoxWidth)
                            cropRect.top = (cropRect.top + dy).coerceIn(minTop, cropRect.bottom - minBoxHeight)
                        }
                        TouchMode.NONE -> {}
                    }

                    lastTouchX = x
                    lastTouchY = y
                    invalidate()
                    return true
                }

                MotionEvent.ACTION_POINTER_UP -> {
                    val pointerIndex = event.actionIndex
                    val pointerId = event.getPointerId(pointerIndex)
                    if (pointerId == activePointerId) {
                        val newPointerIndex = if (pointerIndex == 0) 1 else 0
                        if (newPointerIndex < event.pointerCount) {
                            activePointerId = event.getPointerId(newPointerIndex)
                            lastTouchX = event.getX(newPointerIndex)
                            lastTouchY = event.getY(newPointerIndex)
                        }
                    }
                    return true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    resetTouchState()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        private fun isNear(x1: Float, y1: Float, x2: Float, y2: Float): Boolean {
            val dist = Math.hypot((x1 - x2).toDouble(), (y1 - y2).toDouble())
            return dist <= handleRadius * 1.5f
        }
    }

    private enum class TouchMode {
        NONE, DRAG_BOX, RESIZE_BR, RESIZE_BL, RESIZE_TR, RESIZE_TL
    }
}
