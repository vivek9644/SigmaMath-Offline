package com.sigmamath.solver.lens

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/**
 * Modern Compact Floating Mini-Answer Pill ("छोटी स्क्रीन में उत्तर")
 * As seen in screen capture / optical translation tools:
 * 1. Appears directly adjacent to the snapped floating bubble upon lens drop/capture.
 * 2. Displays the recognized problem snippet and the computed answer (e.g. "64") prominently.
 * 3. Includes 1-Tap "📋 भरें / AutoFill" to insert the answer directly into the active field (e.g. captcha/WhatsApp).
 * 4. Tapping anywhere on the pill (or "👁️ स्टेप्स") smoothly expands the full floating window with step-by-step breakdown.
 * 5. Includes dismiss button (✖) and auto-dim timer.
 */
@SuppressLint("ViewConstructor")
class FloatingMiniAnswerPillView(
    context: Context,
    private val isHindi: Boolean = true,
    private val onOpenSteps: (problem: String) -> Unit,
    private val onAutoFill: (answer: String) -> Unit,
    private val onExplain: (problem: String) -> Unit = {},
    private val onDismiss: () -> Unit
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
    private var visualState: PillVisualState = PillVisualState.CALCULATING

    private lateinit var containerLayout: LinearLayout
    private lateinit var iconContainer: FrameLayout
    private lateinit var iconText: TextView
    private lateinit var spinner: ProgressBar
    private lateinit var textColumn: LinearLayout
    private lateinit var equationView: TextView
    private lateinit var answerView: TextView
    private lateinit var fillButton: TextView
    private lateinit var stepsButton: LinearLayout
    private lateinit var closeButton: TextView

    private val mainHandler = Handler(Looper.getMainLooper())
    private var autoDismissRunnable: Runnable? = null
    private var fillResetRunnable: Runnable? = null

    init {
        setupView()
        animateEntrance()
        resetAutoDismissTimer()
    }

    private fun dpToPx(dp: Float): Int = (dp * density + 0.5f).toInt()

    fun getCurrentEquation(): String = currentEquation

    private fun setupView() {
        // Main horizontal capsule container
        containerLayout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpToPx(10f), dpToPx(8f), dpToPx(10f), dpToPx(8f))

            // Dark glassmorphism background with glowing cyan/indigo border
            val shape = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                colors = intArrayOf(Color.parseColor("#FA0F172A"), Color.parseColor("#FA1E1B4B"))
                orientation = GradientDrawable.Orientation.LEFT_RIGHT
                cornerRadius = dpToPx(24f).toFloat()
                setStroke(dpToPx(1.5f), Color.parseColor("#6366F1"))
            }
            background = shape
            elevation = dpToPx(10f).toFloat()
        }

        // 1. Left Icon Container (Badge)
        val iconSize = dpToPx(32f)
        iconContainer = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(iconSize, iconSize).apply {
                setMargins(0, 0, dpToPx(8f), 0)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                colors = intArrayOf(Color.parseColor("#4F46E5"), Color.parseColor("#7C3AED"))
                orientation = GradientDrawable.Orientation.TL_BR
            }

            iconText = TextView(context).apply {
                text = "⚡"
                textSize = 14f
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            }
            addView(iconText)

            spinner = ProgressBar(context).apply {
                isIndeterminate = true
                visibility = View.GONE
                val pad = dpToPx(5f)
                setPadding(pad, pad, pad, pad)
                layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            }
            addView(spinner)
        }
        containerLayout.addView(iconContainer)

        // 2. Middle Text Column (Problem preview + Bold Final Answer)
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

            // Top preview label (e.g. "7 लोग 10 दिन में काम...")
            equationView = TextView(context).apply {
                text = ""
                textSize = 10f
                setTextColor(Color.parseColor("#94A3B8"))
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
            }
            addView(equationView)

            // Main bold answer (e.g. "= 64" or solution preview)
            answerView = TextView(context).apply {
                text = ""
                textSize = 14f
                setTextColor(Color.parseColor("#38BDF8"))
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
            }
            addView(answerView)
        }
        containerLayout.addView(textColumn)

        // 3. Quick Action Button 1: "📋 भरें / Fill" (AutoFill directly into active input)
        fillButton = TextView(context).apply {
            text = if (isHindi) "📋 भरें" else "📋 Fill"
            textSize = 11f
            setTextColor(Color.parseColor("#E0E7FF"))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dpToPx(8f), dpToPx(6f), dpToPx(8f), dpToPx(6f))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, 0, dpToPx(6f), 0)
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#312E81"))
                cornerRadius = dpToPx(12f).toFloat()
                setStroke(dpToPx(1f), Color.parseColor("#4F46E5"))
            }
            setOnClickListener {
                if (visualState == PillVisualState.RESULT_SHOWN && currentAnswer.isNotBlank()) {
                    resetAutoDismissTimer()
                    triggerPulseAnimation(this)
                    onAutoFill(currentAnswer)
                    text = if (isHindi) "✓ भरा" else "✓ Done"
                    setTextColor(Color.parseColor("#4ADE80"))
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
        containerLayout.addView(fillButton)

        // 4. Quick Action Button 2: "👁️ स्टेप्स / Steps" (Expands into full floating window)
        stepsButton = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpToPx(8f), dpToPx(6f), dpToPx(8f), dpToPx(6f))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, 0, dpToPx(6f), 0)
            }
            background = GradientDrawable().apply {
                colors = intArrayOf(Color.parseColor("#4F46E5"), Color.parseColor("#7C3AED"))
                orientation = GradientDrawable.Orientation.LEFT_RIGHT
                cornerRadius = dpToPx(12f).toFloat()
            }

            val stepsLabel = TextView(context).apply {
                text = if (isHindi) "स्टेप्स" else "Steps"
                textSize = 11f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
            }
            val arrowLabel = TextView(context).apply {
                text = " ➔"
                textSize = 10f
                setTextColor(Color.parseColor("#FDE047"))
                typeface = Typeface.DEFAULT_BOLD
            }
            addView(stepsLabel)
            addView(arrowLabel)

            setOnClickListener {
                if (visualState != PillVisualState.EXITING && visualState != PillVisualState.DISMISSED) {
                    triggerPulseAnimation(this)
                    onOpenSteps(currentEquation)
                }
            }
        }
        containerLayout.addView(stepsButton)

        // 4b. Action Button: "💡 समझें / Explain"
        val explainButton = TextView(context).apply {
            text = if (isHindi) "💡 समझें" else "💡 Explain"
            textSize = 10f
            setTextColor(Color.parseColor("#FDE047"))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dpToPx(7f), dpToPx(6f), dpToPx(7f), dpToPx(6f))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, 0, dpToPx(5f), 0)
            }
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
        containerLayout.addView(explainButton)

        // 5. Close Button (✖)
        closeButton = TextView(context).apply {
            text = "✖"
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            val sz = dpToPx(24f)
            layoutParams = LinearLayout.LayoutParams(sz, sz)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#1E293B"))
            }
            setOnClickListener {
                onDismiss()
            }
        }
        containerLayout.addView(closeButton)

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
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT
            )
        )
    }

    private fun resetFillButtonAppearance() {
        fillButton.text = if (isHindi) "📋 भरें" else "📋 Fill"
        fillButton.setTextColor(Color.parseColor("#E0E7FF"))
    }

    /**
     * Updates the pill with the recognized problem and answer.
     */
    fun setSolution(problem: String, answer: String?, isCalculating: Boolean = false) {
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
        currentAnswer = cleanAnswer.orEmpty()
        visualState = if (isCalculating) PillVisualState.CALCULATING else PillVisualState.RESULT_SHOWN

        cancelFillResetTimer()
        resetFillButtonAppearance()
        resetAutoDismissTimer()

        equationView.text = cleanProblem.ifBlank { if (isHindi) "गणित सवाल" else "Math Problem" }

        if (isCalculating) {
            spinner.visibility = View.VISIBLE
            iconText.visibility = View.GONE
            answerView.text = if (isHindi) "हल हो रहा है..." else "Solving..."
            answerView.setTextColor(Color.parseColor("#94A3B8"))
            fillButton.visibility = View.GONE
            val bg = containerLayout.background as? GradientDrawable
            bg?.setStroke(dpToPx(1.5f), Color.parseColor("#6366F1"))
        } else {
            spinner.visibility = View.GONE
            iconText.visibility = View.VISIBLE
            val displayAnswer = if (!cleanAnswer.isNullOrBlank()) {
                if (cleanAnswer.startsWith("=") || cleanAnswer.startsWith("Ans:")) cleanAnswer else "= $cleanAnswer"
            } else {
                if (isHindi) "हल उपलब्ध" else "Solution Ready"
            }
            answerView.text = displayAnswer
            answerView.setTextColor(Color.parseColor("#4ADE80")) // Glowing Emerald Green
            fillButton.visibility = if (!cleanAnswer.isNullOrBlank()) View.VISIBLE else View.GONE

            // Glow border animation to signal solution is ready!
            val bg = containerLayout.background as? GradientDrawable
            bg?.setStroke(dpToPx(1.8f), Color.parseColor("#10B981"))
            triggerEntranceBounce()
        }
    }

    private fun triggerPulseAnimation(target: View) {
        val scaleX = ObjectAnimator.ofFloat(target, View.SCALE_X, 1f, 0.9f, 1f)
        val scaleY = ObjectAnimator.ofFloat(target, View.SCALE_Y, 1f, 0.9f, 1f)
        AnimatorSet().apply {
            playTogether(scaleX, scaleY)
            duration = 180
            start()
        }
    }

    private fun triggerEntranceBounce() {
        val scaleX = ObjectAnimator.ofFloat(this, View.SCALE_X, 0.95f, 1.04f, 1f)
        val scaleY = ObjectAnimator.ofFloat(this, View.SCALE_Y, 0.95f, 1.04f, 1f)
        AnimatorSet().apply {
            playTogether(scaleX, scaleY)
            duration = 240
            start()
        }
    }

    private fun animateEntrance() {
        animate().cancel()
        alpha = 0f
        scaleX = 0.82f
        scaleY = 0.82f
        animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(260)
            .setInterpolator(OvershootInterpolator(1.2f))
            .start()
    }

    fun animateExit(onComplete: () -> Unit) {
        if (visualState == PillVisualState.EXITING || visualState == PillVisualState.DISMISSED) return
        visualState = PillVisualState.EXITING
        cancelAllTimers()
        animate().cancel()
        animate()
            .alpha(0f)
            .scaleX(0.85f)
            .scaleY(0.85f)
            .setDuration(180)
            .withEndAction {
                visualState = PillVisualState.DISMISSED
                onComplete()
            }
            .start()
    }

    private fun resetAutoDismissTimer() {
        cancelAutoDismissTimer()
        val runnable = Runnable {
            // After 14 seconds without interaction, gently fade out
            animateExit {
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
        animate().cancel()
    }
}
