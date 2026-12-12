package com.sigmamath.solver.lens

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/**
 * Compact Responsive Floating Mini-Answer Card ("छोटी स्क्रीन में उत्तर"):
 * - Uses a 2-row bounded card layout that ALWAYS fits cleanly within the phone's safe screen width
 *   with zero right/left edge clipping (even on narrow 320dp–360dp devices).
 * - Row 1: Badge + Problem preview + Bold Emerald Answer + Always-visible Close button (✖).
 * - Row 2: Equal-width action pills — [📋 Fill] | [Steps ➔] | [💡 Explain].
 * - Guaranteed cleanup on exit or cancellation so an invisible overlay window can never remain stuck.
 */
@SuppressLint("ViewConstructor")
class FloatingMiniAnswerPillView(
    context: Context,
    private val isHindi: Boolean = true,
    private val onOpenSteps: (problem: String) -> Unit,
    private val onCopyAnswer: (answer: String) -> Unit,
    private val onExplain: (problem: String) -> Unit = {},
    private val onCopyText: ((text: String) -> Unit)? = null,
    private val onEditEquation: ((problem: String) -> Unit)? = null,
    private val onDismiss: () -> Unit,
    private val morphFromPreview: Boolean = false
) : FrameLayout(context) {

    enum class PillVisualState {
        CALCULATING,
        RESULT_SHOWN,
        EXITING,
        DISMISSED
    }

    private val density = resources.displayMetrics.density
    private var currentAnswer: String = ""
    private var currentEquation: String = ""
    private var currentIsError: Boolean = false
    private var currentIsTextMode: Boolean = false
    private var visualState: PillVisualState = PillVisualState.CALCULATING
    private var suppressNextSolutionBounce: Boolean = morphFromPreview

    private lateinit var containerLayout: LinearLayout
    private lateinit var iconContainer: FrameLayout
    private lateinit var iconText: TextView
    private lateinit var spinner: ProgressBar
    private lateinit var textColumn: LinearLayout
    private lateinit var equationView: TextView
    private lateinit var answerView: TextView
    private lateinit var actionsRow: LinearLayout
    private lateinit var fillButton: TextView
    private lateinit var stepsButton: LinearLayout
    private lateinit var stepsLabelView: TextView
    private lateinit var explainButton: TextView
    private lateinit var editButton: TextView
    private lateinit var closeButton: TextView

    private val mainHandler = Handler(Looper.getMainLooper())
    private var autoDismissRunnable: Runnable? = null
    private var fillResetRunnable: Runnable? = null

    init {
        contentDescription = SmartLensAccessibilityService.SIGMA_OVERLAY_IGNORE_TAG
        setupView()
        if (!morphFromPreview) {
            animateEntrance()
        }
        resetAutoDismissTimer()
    }

    private fun dpToPx(dp: Float): Int = (dp * density + 0.5f).toInt()

    fun getCurrentEquation(): String = currentEquation

    fun isErrorState(): Boolean = currentIsError

    fun isTextPreviewMode(): Boolean = currentIsTextMode

    fun getIconBadgeText(): String = iconText.text?.toString().orEmpty()

    fun isFillButtonVisible(): Boolean = fillButton.visibility == View.VISIBLE

    fun isExplainButtonVisible(): Boolean = explainButton.visibility == View.VISIBLE

    private fun setupView() {
        // Vertical 2-row bounded card container — never overflows screen edges
        containerLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(12f), dpToPx(10f), dpToPx(12f), dpToPx(10f))

            val shape = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                colors = intArrayOf(Color.parseColor("#FA0F172A"), Color.parseColor("#FA1E1B4B"))
                orientation = GradientDrawable.Orientation.LEFT_RIGHT
                cornerRadius = dpToPx(20f).toFloat()
                setStroke(dpToPx(1.5f), Color.parseColor("#6366F1"))
            }
            background = shape
            elevation = dpToPx(10f).toFloat()
        }

        // ==========================================
        // ROW 1: Icon + Problem/Answer + Close (✖)
        // ==========================================
        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val iconSize = dpToPx(32f)
        iconContainer = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(iconSize, iconSize).apply {
                setMargins(0, 0, dpToPx(10f), 0)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                colors = intArrayOf(Color.parseColor("#4F46E5"), Color.parseColor("#7C3AED"))
                orientation = GradientDrawable.Orientation.TL_BR
            }

            iconText = TextView(context).apply {
                text = "Σ"
                textSize = 16f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
            addView(iconText)

            spinner = ProgressBar(context).apply {
                isIndeterminate = true
                visibility = View.GONE
                val pad = dpToPx(5f)
                setPadding(pad, pad, pad, pad)
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
            addView(spinner)
        }
        topRow.addView(iconContainer)

        textColumn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                setMargins(0, 0, dpToPx(8f), 0)
            }

            equationView = TextView(context).apply {
                text = ""
                textSize = 11f
                setTextColor(Color.parseColor("#94A3B8"))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            addView(equationView)

            answerView = TextView(context).apply {
                text = ""
                textSize = 14.5f
                setTextColor(Color.parseColor("#38BDF8"))
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }
            addView(answerView)
        }
        topRow.addView(textColumn)

        editButton = TextView(context).apply {
            text = "✎"
            textSize = 14f
            setTextColor(Color.parseColor("#A5B4FC"))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            contentDescription = if (isHindi) "समीकरण संपादित करें" else "Edit equation"
            visibility = if (onEditEquation != null) View.VISIBLE else View.GONE
            val sz = dpToPx(48f)
            layoutParams = LinearLayout.LayoutParams(sz, sz)
            val visualInset = dpToPx(8f)
            val circle = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#1E1B4B"))
                setStroke(dpToPx(1f), Color.parseColor("#6366F1"))
            }
            background = android.graphics.drawable.InsetDrawable(circle, visualInset)
            setOnClickListener {
                if (visualState != PillVisualState.EXITING && visualState != PillVisualState.DISMISSED) {
                    triggerPulseAnimation(this)
                    onEditEquation?.invoke(currentEquation)
                }
            }
        }
        topRow.addView(editButton)

        closeButton = TextView(context).apply {
            text = "✖"
            textSize = 13f
            setTextColor(Color.parseColor("#CBD5E1"))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            contentDescription = if (isHindi) "बंद करें" else "Close"
            val sz = dpToPx(48f)
            layoutParams = LinearLayout.LayoutParams(sz, sz)
            val visualInset = dpToPx(8f)
            val circle = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#1E293B"))
                setStroke(dpToPx(1f), Color.parseColor("#334155"))
            }
            background = android.graphics.drawable.InsetDrawable(circle, visualInset)
            setOnClickListener {
                onDismiss()
            }
        }
        topRow.addView(closeButton)
        containerLayout.addView(topRow)

        // ==========================================
        // ROW 2: Action Buttons (Always fit 100% inside card)
        // ==========================================
        actionsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, dpToPx(9f), 0, 0)
            }
        }

        // Action 1: "📋 कॉपी / Copy" (Safe 1-Tap Clipboard Copy, 48dp touch height)
        fillButton = TextView(context).apply {
            text = if (isHindi) "📋 कॉपी" else "📋 Copy"
            textSize = 11.5f
            setTextColor(Color.parseColor("#E0E7FF"))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            minHeight = dpToPx(48f)
            setPadding(dpToPx(8f), dpToPx(8f), dpToPx(8f), dpToPx(8f))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, dpToPx(6f), 0)
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#312E81"))
                cornerRadius = dpToPx(12f).toFloat()
                setStroke(dpToPx(1f), Color.parseColor("#4F46E5"))
            }
            setOnClickListener {
                if (visualState == PillVisualState.RESULT_SHOWN) {
                    resetAutoDismissTimer()
                    triggerPulseAnimation(this)
                    if (currentIsTextMode && currentEquation.isNotBlank()) {
                        (onCopyText ?: onCopyAnswer).invoke(currentEquation)
                        text = if (isHindi) "✓ कॉपी" else "✓ Copied"
                        setTextColor(Color.parseColor("#4ADE80"))
                    } else if (currentAnswer.isNotBlank()) {
                        (onCopyText ?: onCopyAnswer).invoke(currentAnswer)
                        text = if (isHindi) "✓ कॉपी" else "✓ Copied"
                        setTextColor(Color.parseColor("#4ADE80"))
                    } else {
                        return@setOnClickListener
                    }
                    cancelFillResetTimer()
                    val runnable = Runnable {
                        if (isAttachedToWindow && visualState != PillVisualState.DISMISSED) {
                            resetFillButtonAppearance()
                        }
                    }
                    fillResetRunnable = runnable
                    mainHandler.postDelayed(runnable, 2000L)
                }
            }
        }
        actionsRow.addView(fillButton)

        // Action 2: "स्टेप्स ➔ / Steps ➔" (48dp touch height)
        stepsButton = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            minimumHeight = dpToPx(48f)
            setPadding(dpToPx(8f), dpToPx(8f), dpToPx(8f), dpToPx(8f))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.1f).apply {
                setMargins(0, 0, dpToPx(6f), 0)
            }
            background = GradientDrawable().apply {
                colors = intArrayOf(Color.parseColor("#4F46E5"), Color.parseColor("#7C3AED"))
                orientation = GradientDrawable.Orientation.LEFT_RIGHT
                cornerRadius = dpToPx(12f).toFloat()
            }

            stepsLabelView = TextView(context).apply {
                text = if (isHindi) "स्टेप्स" else "Steps"
                textSize = 11.5f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
            }
            val arrowLabel = TextView(context).apply {
                text = " ➔"
                textSize = 10.5f
                setTextColor(Color.parseColor("#FDE047"))
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
            }
            addView(stepsLabelView)
            addView(arrowLabel)

            setOnClickListener {
                if (visualState != PillVisualState.EXITING && visualState != PillVisualState.DISMISSED) {
                    triggerPulseAnimation(this)
                    onOpenSteps(currentEquation)
                }
            }
        }
        actionsRow.addView(stepsButton)

        // Action 3: "💡 समझें / Explain" (48dp touch height)
        explainButton = TextView(context).apply {
            text = if (isHindi) "💡 समझें" else "💡 Explain"
            textSize = 11f
            setTextColor(Color.parseColor("#FDE047"))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            minHeight = dpToPx(48f)
            setPadding(dpToPx(8f), dpToPx(8f), dpToPx(8f), dpToPx(8f))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.1f)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1C1917"))
                cornerRadius = dpToPx(12f).toFloat()
                setStroke(dpToPx(1f), Color.parseColor("#EAB308"))
            }
            setOnClickListener {
                if (visualState != PillVisualState.EXITING && visualState != PillVisualState.DISMISSED) {
                    triggerPulseAnimation(this)
                    onExplain(currentEquation)
                }
            }
        }
        actionsRow.addView(explainButton)

        containerLayout.addView(actionsRow)

        // Tapping the main text area also opens full steps
        textColumn.setOnClickListener {
            if (visualState != PillVisualState.EXITING && visualState != PillVisualState.DISMISSED) {
                onOpenSteps(currentEquation)
            }
        }
        iconContainer.setOnClickListener {
            if (visualState != PillVisualState.EXITING && visualState != PillVisualState.DISMISSED) {
                onOpenSteps(currentEquation)
            }
        }

        addView(
            containerLayout,
            LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
            )
        )
    }

    private fun resetFillButtonAppearance() {
        fillButton.text = if (isHindi) "📋 कॉपी" else "📋 Copy"
        fillButton.setTextColor(Color.parseColor("#E0E7FF"))
    }

    /**
     * Displays recognized non-math context (Word, Sentence, or Paragraph) with Copy & Solve actions.
     */
    fun setTextPreview(
        detectedText: String,
        scope: TextRecognitionScope
    ) {
        if (visualState == PillVisualState.DISMISSED) return
        if (visualState == PillVisualState.EXITING) {
            animate().cancel()
            alpha = 1f
            scaleX = 1f
            scaleY = 1f
        }

        val cleanText = detectedText.replace(Regex("[\r\n]+"), " ").replace(Regex("\\s+"), " ").trim()
        currentEquation = cleanText
        currentAnswer = cleanText
        currentIsError = false
        currentIsTextMode = true
        visualState = PillVisualState.RESULT_SHOWN

        cancelFillResetTimer()
        resetFillButtonAppearance()
        resetAutoDismissTimer()

        spinner.visibility = View.GONE
        iconText.visibility = View.VISIBLE
        iconText.text = "Σ"

        val scopeHeader = when (scope) {
            TextRecognitionScope.WORD -> if (isHindi) "पहचाना गया शब्द" else "Detected Word"
            TextRecognitionScope.SENTENCE -> if (isHindi) "पहचाना गया वाक्य" else "Detected Sentence"
            TextRecognitionScope.PARAGRAPH -> if (isHindi) "पहचाना गया पैराग्राफ़" else "Detected Paragraph"
            TextRecognitionScope.MATH -> if (isHindi) "गणित टेक्स्ट" else "Detected Math"
        }
        equationView.text = scopeHeader
        answerView.maxLines = 3
        answerView.text = cleanText
        answerView.setTextColor(Color.parseColor("#F8FAFC"))

        fillButton.visibility = View.VISIBLE
        stepsLabelView.text = if (isHindi) "सॉल्वर में खोलें" else "Open Solver"
        explainButton.visibility = View.GONE
        editButton.visibility = if (onEditEquation != null && cleanText.isNotBlank()) View.VISIBLE else View.GONE

        val bg = containerLayout.background as? GradientDrawable
        bg?.setStroke(dpToPx(1.8f), Color.parseColor("#38BDF8"))
        triggerEntranceBounce()
    }

    /**
     * Updates the pill with the recognized problem and answer.
     */
    fun setSolution(
        problem: String,
        answer: String?,
        isCalculating: Boolean = false,
        isError: Boolean = false
    ) {
        if (visualState == PillVisualState.DISMISSED) return
        if (visualState == PillVisualState.EXITING) {
            animate().cancel()
            alpha = 1f
            scaleX = 1f
            scaleY = 1f
        }

        val cleanProblem = problem.replace(Regex("[\r\n]+"), " ").replace(Regex("\\s+"), " ").trim()
        val cleanAnswer = answer?.replace(Regex("[\r\n]+"), " ")?.replace(Regex("\\s+"), " ")?.trim()
        currentEquation = cleanProblem
        currentIsError = !isCalculating && isError
        currentIsTextMode = false
        currentAnswer = if (currentIsError) "" else cleanAnswer.orEmpty()
        visualState = if (isCalculating) PillVisualState.CALCULATING else PillVisualState.RESULT_SHOWN

        cancelFillResetTimer()
        resetFillButtonAppearance()
        resetAutoDismissTimer()
        answerView.maxLines = 2

        equationView.text = EquationNormalizer.toReadableMath(cleanProblem).ifBlank {
            if (isHindi) "गणित सवाल" else "Math Problem"
        }

        if (isCalculating) {
            spinner.visibility = View.VISIBLE
            iconText.visibility = View.GONE
            iconText.text = "Σ"
            stepsLabelView.text = if (isHindi) "स्टेप्स" else "Steps"
            answerView.text = if (isHindi) "हल हो रहा है..." else "Solving..."
            answerView.setTextColor(Color.parseColor("#94A3B8"))
            fillButton.visibility = View.GONE
            explainButton.visibility = View.GONE
            editButton.visibility = View.GONE
            val bg = containerLayout.background as? GradientDrawable
            bg?.setStroke(dpToPx(1.5f), Color.parseColor("#6366F1"))
        } else if (isError) {
            spinner.visibility = View.GONE
            iconText.visibility = View.VISIBLE
            iconText.text = "⚠"
            stepsLabelView.text = if (isHindi) "संपादित करें" else "Edit"
            answerView.text = cleanAnswer?.ifBlank { null }
                ?: if (isHindi) "ऑफ़लाइन हल नहीं मिला • संपादित करें" else "Couldn't solve • Tap Edit"
            answerView.setTextColor(Color.parseColor("#FBBF24"))
            fillButton.visibility = View.GONE
            explainButton.visibility = View.GONE
            editButton.visibility = if (onEditEquation != null && cleanProblem.isNotBlank()) View.VISIBLE else View.GONE

            val bg = containerLayout.background as? GradientDrawable
            bg?.setStroke(dpToPx(1.8f), Color.parseColor("#F59E0B"))
            triggerEntranceBounce()
        } else {
            spinner.visibility = View.GONE
            iconText.visibility = View.VISIBLE
            iconText.text = "Σ"
            stepsLabelView.text = if (isHindi) "स्टेप्स" else "Steps"
            val displayAnswer = if (!cleanAnswer.isNullOrBlank()) {
                if (cleanAnswer.startsWith("=") || cleanAnswer.startsWith("Ans:")) cleanAnswer else "= $cleanAnswer"
            } else {
                if (isHindi) "हल उपलब्ध" else "Solution Ready"
            }
            answerView.text = displayAnswer
            answerView.setTextColor(Color.parseColor("#4ADE80"))
            fillButton.visibility = if (!cleanAnswer.isNullOrBlank()) View.VISIBLE else View.GONE
            explainButton.visibility = View.VISIBLE
            editButton.visibility = if (onEditEquation != null && cleanProblem.isNotBlank()) View.VISIBLE else View.GONE

            val bg = containerLayout.background as? GradientDrawable
            bg?.setStroke(dpToPx(1.8f), Color.parseColor("#10B981"))
            triggerEntranceBounce()
        }
    }

    private fun triggerPulseAnimation(target: View) {
        val scaleX = ObjectAnimator.ofFloat(target, View.SCALE_X, 1f, 0.92f, 1f)
        val scaleY = ObjectAnimator.ofFloat(target, View.SCALE_Y, 1f, 0.92f, 1f)
        AnimatorSet().apply {
            playTogether(scaleX, scaleY)
            duration = 160
            start()
        }
    }

    private fun triggerEntranceBounce() {
        if (suppressNextSolutionBounce) {
            suppressNextSolutionBounce = false
            return
        }
        val scaleX = ObjectAnimator.ofFloat(this, View.SCALE_X, 0.96f, 1.03f, 1f)
        val scaleY = ObjectAnimator.ofFloat(this, View.SCALE_Y, 0.96f, 1.03f, 1f)
        AnimatorSet().apply {
            playTogether(scaleX, scaleY)
            duration = 220
            start()
        }
    }

    /**
     * Smoothly morphs the card in-place from the Preview HUD's dimensions into the interactive Answer Pill,
     * unfolding the action buttons and close badge without fading out or jumping to another location.
     */
    fun playMorphFromPreview(
        anchorWidthPx: Int,
        anchorHeightPx: Int,
        expandUpward: Boolean
    ) {
        viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (viewTreeObserver.isAlive) {
                    viewTreeObserver.removeOnPreDrawListener(this)
                }
                if (visualState == PillVisualState.EXITING || visualState == PillVisualState.DISMISSED) {
                    return true
                }
                val w = width.coerceAtLeast(1)
                val h = height.coerceAtLeast(1)
                val startScaleX = (anchorWidthPx.toFloat() / w.toFloat()).coerceIn(0.84f, 0.98f)
                val startScaleY = (anchorHeightPx.toFloat() / h.toFloat()).coerceIn(0.68f, 0.94f)

                pivotX = w / 2f
                pivotY = if (expandUpward) h.toFloat() else 0f
                alpha = 1f
                scaleX = startScaleX
                scaleY = startScaleY

                animate().cancel()
                animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(210L)
                    .setInterpolator(OvershootInterpolator(1.06f))
                    .start()

                actionsRow.animate().cancel()
                actionsRow.alpha = 0f
                actionsRow.translationY = dpToPx(if (expandUpward) 8f else -8f).toFloat()
                actionsRow.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(200L)
                    .setInterpolator(android.view.animation.DecelerateInterpolator())
                    .start()

                closeButton.animate().cancel()
                closeButton.alpha = 0f
                closeButton.scaleX = 0.72f
                closeButton.scaleY = 0.72f
                closeButton.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(180L)
                    .setInterpolator(OvershootInterpolator(1.1f))
                    .start()
                return true
            }
        })
    }

    private fun animateEntrance() {
        animate().cancel()
        alpha = 0f
        scaleX = 0.88f
        scaleY = 0.88f
        animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(220)
            .setInterpolator(OvershootInterpolator(1.1f))
            .start()
    }

    /**
     * Immediately stops all animations and timers so the caller can remove this view
     * synchronously without any risk of leaving an orphaned invisible window.
     */
    fun cancelImmediate() {
        visualState = PillVisualState.DISMISSED
        cancelAllTimers()
        animate().setListener(null).cancel()
        if (::actionsRow.isInitialized) actionsRow.animate().cancel()
        if (::closeButton.isInitialized) closeButton.animate().cancel()
    }

    fun animateExit(onComplete: () -> Unit) {
        if (visualState == PillVisualState.DISMISSED) {
            onComplete()
            return
        }
        if (visualState == PillVisualState.EXITING) {
            cancelImmediate()
            onComplete()
            return
        }
        visualState = PillVisualState.EXITING
        cancelAllTimers()
        animate().setListener(null).cancel()

        var finished = false
        fun finishOnce() {
            if (finished) return
            finished = true
            visualState = PillVisualState.DISMISSED
            onComplete()
        }

        animate()
            .alpha(0f)
            .scaleX(0.90f)
            .scaleY(0.90f)
            .setDuration(150)
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    finishOnce()
                }

                override fun onAnimationCancel(animation: Animator) {
                    finishOnce()
                }
            })
            .start()
    }

    private fun resetAutoDismissTimer() {
        cancelAutoDismissTimer()
        val runnable = Runnable {
            if (visualState != PillVisualState.EXITING && visualState != PillVisualState.DISMISSED) {
                onDismiss()
            }
        }
        autoDismissRunnable = runnable
        mainHandler.postDelayed(runnable, 14000L)
    }

    private fun cancelAutoDismissTimer() {
        autoDismissRunnable?.let { mainHandler.removeCallbacks(it) }
        autoDismissRunnable = null
    }

    private fun cancelFillResetTimer() {
        fillResetRunnable?.let { mainHandler.removeCallbacks(it) }
        fillResetRunnable = null
    }

    private fun cancelAllTimers() {
        cancelAutoDismissTimer()
        cancelFillResetTimer()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        visualState = PillVisualState.DISMISSED
        cancelAllTimers()
        animate().setListener(null).cancel()
    }
}
