package com.sigmamath.solver.lens

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Live Drag HUD Magnifier Tooltip for Smart Lens:
 * Floats directly above the moving hover lens during drag movements,
 * providing real-time visual feedback of the text detected under the cursor
 * with deterministic show/hide animation cancellation (zero ghost windows).
 */
class FloatingDragHudTooltipView(context: Context) : FrameLayout(context) {

    private enum class HudDisplayState {
        HIDDEN,
        SHOWING,
        VISIBLE,
        HIDING
    }

    private val density = resources.displayMetrics.density
    private fun dpToPx(dp: Float): Int = (dp * density + 0.5f).toInt()

    private val container: LinearLayout
    private val iconView: TextView
    private val scopeBadgeView: TextView
    private val previewText: TextView
    private val answerPreviewText: TextView

    private var currentText: String = ""
    private var currentAnswer: String = ""
    private var currentScope: TextRecognitionScope? = null
    private var isLocked: Boolean = false
    private var isHindi: Boolean = true
    private var displayState: HudDisplayState = HudDisplayState.HIDDEN
    private var animationGeneration: Long = 0L

    private fun searchingLabel(): String =
        if (isHindi) "सवाल पर आधा सेकंड रोकें या छोड़ें — तुरंत हल दिखेगा" else "Hold 0.5s or drop on a question to scan"

    private fun scanningOcrLabel(): String =
        if (isHindi) "स्कैन हो रहा है..." else "Scanning question..."

    private fun scopeLabel(scope: TextRecognitionScope): String = when (scope) {
        TextRecognitionScope.WORD -> if (isHindi) "शब्द" else "Word"
        TextRecognitionScope.SENTENCE -> if (isHindi) "वाक्य" else "Sentence"
        TextRecognitionScope.PARAGRAPH -> if (isHindi) "पैराग्राफ़" else "Paragraph"
        TextRecognitionScope.MATH -> if (isHindi) "Σ गणित" else "Σ Math"
    }

    init {
        contentDescription = SmartLensAccessibilityService.SIGMA_OVERLAY_IGNORE_TAG
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS

        container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpToPx(10f), dpToPx(7f), dpToPx(12f), dpToPx(7f))

            val shape = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Color.parseColor("#F00B1329"))
                cornerRadius = dpToPx(16f).toFloat()
                setStroke(dpToPx(1.5f), Color.parseColor("#00F2FF"))
            }
            background = shape
            elevation = dpToPx(8f).toFloat()
        }

        iconView = TextView(context).apply {
            text = "🔍"
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, 0, dpToPx(7f), 0)
        }
        container.addView(iconView)

        val textStack = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }

        scopeBadgeView = TextView(context).apply {
            text = ""
            textSize = 9.5f
            setTextColor(Color.parseColor("#E0E7FF"))
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dpToPx(6f), dpToPx(1f), dpToPx(6f), dpToPx(1f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Color.parseColor("#312E81"))
                cornerRadius = dpToPx(8f).toFloat()
            }
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dpToPx(2f)
            }
        }
        textStack.addView(scopeBadgeView)

        previewText = TextView(context).apply {
            text = searchingLabel()
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dpToPx(250f)
        }
        textStack.addView(previewText)

        answerPreviewText = TextView(context).apply {
            text = ""
            textSize = 11.5f
            setTextColor(Color.parseColor("#4ADE80"))
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dpToPx(250f)
            visibility = View.GONE
        }
        textStack.addView(answerPreviewText)

        container.addView(textStack)

        addView(
            container,
            LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT
            )
        )

        alpha = 0f
        scaleX = 0.8f
        scaleY = 0.8f
    }

    fun getDisplayedPreviewText(): String = previewText.text?.toString().orEmpty()

    fun getDisplayedAnswerPreview(): String =
        if (answerPreviewText.visibility == View.VISIBLE) answerPreviewText.text?.toString().orEmpty() else ""

    fun getDisplayedScopeLabel(): String =
        if (scopeBadgeView.visibility == View.VISIBLE) scopeBadgeView.text?.toString().orEmpty() else ""

    fun setLanguage(hindi: Boolean) {
        if (isHindi != hindi) {
            isHindi = hindi
            if (!isLocked) {
                previewText.text = searchingLabel()
            } else {
                currentScope?.let { scopeBadgeView.text = scopeLabel(it) }
            }
        }
    }

    fun show() {
        animate().cancel()
        val gen = ++animationGeneration
        displayState = HudDisplayState.SHOWING
        visibility = View.VISIBLE
        animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(180)
            .setInterpolator(OvershootInterpolator(1.15f))
            .withEndAction {
                if (animationGeneration == gen) {
                    displayState = HudDisplayState.VISIBLE
                }
            }
            .start()
    }

    fun hide(onEnd: (() -> Unit)? = null) {
        if (displayState == HudDisplayState.HIDDEN || displayState == HudDisplayState.HIDING) return
        animate().cancel()
        val gen = ++animationGeneration
        displayState = HudDisplayState.HIDING
        animate()
            .alpha(0f)
            .scaleX(0.8f)
            .scaleY(0.8f)
            .setDuration(140)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                if (animationGeneration == gen) {
                    displayState = HudDisplayState.HIDDEN
                    visibility = View.GONE
                    resetContent()
                    onEnd?.invoke()
                }
            }
            .start()
    }

    fun cancelImmediate() {
        animationGeneration++
        animate().cancel()
        displayState = HudDisplayState.HIDDEN
        alpha = 0f
        scaleX = 0.8f
        scaleY = 0.8f
        visibility = View.GONE
        resetContent()
    }

    private fun resetContent() {
        currentText = ""
        currentAnswer = ""
        currentScope = null
        isLocked = false
        iconView.text = "🔍"
        scopeBadgeView.text = ""
        scopeBadgeView.visibility = View.GONE
        previewText.maxLines = 1
        previewText.text = searchingLabel()
        previewText.setTextColor(Color.parseColor("#94A3B8"))
        answerPreviewText.text = ""
        answerPreviewText.visibility = View.GONE
        (container.background as? GradientDrawable)?.setStroke(dpToPx(1.5f), Color.parseColor("#00F2FF"))
    }

    fun showScanningOcrState() {
        iconView.text = "📷"
        scopeBadgeView.visibility = View.GONE
        previewText.maxLines = 1
        previewText.text = scanningOcrLabel()
        previewText.setTextColor(Color.parseColor("#38BDF8"))
        answerPreviewText.text = ""
        answerPreviewText.visibility = View.GONE
        (container.background as? GradientDrawable)?.setStroke(dpToPx(1.5f), Color.parseColor("#38BDF8"))
    }

    /**
     * Backward-compatible math preview entry point.
     */
    fun updateDetectedText(text: String?, previewAnswer: String? = null) {
        val scope = if (text.isNullOrBlank()) null else TextRecognitionScope.MATH
        updateDetectedContext(text, scope, previewAnswer)
    }

    /**
     * Context-aware live preview supporting Word, Sentence, Paragraph, and Math with optional instant answer.
     */
    fun updateDetectedContext(
        text: String?,
        scope: TextRecognitionScope?,
        previewAnswer: String? = null
    ) {
        val trimmed = text?.trim().orEmpty()
        val cleanAnswer = previewAnswer?.replace(Regex("[\r\n]+"), " ")?.trim().orEmpty()
        if (trimmed.isNotBlank()) {
            val effectiveScope = scope ?: TextRecognitionScope.MATH
            if (currentText != trimmed || currentAnswer != cleanAnswer || currentScope != effectiveScope || !isLocked) {
                currentText = trimmed
                currentAnswer = cleanAnswer
                currentScope = effectiveScope
                isLocked = true

                val isMath = effectiveScope == TextRecognitionScope.MATH
                iconView.text = if (isMath) "🎯" else "📖"
                scopeBadgeView.text = scopeLabel(effectiveScope)
                scopeBadgeView.visibility = View.VISIBLE

                val badgeBg = scopeBadgeView.background as? GradientDrawable
                if (isMath) {
                    badgeBg?.setColor(Color.parseColor("#065F46"))
                    scopeBadgeView.setTextColor(Color.parseColor("#A7F3D0"))
                } else {
                    badgeBg?.setColor(Color.parseColor("#312E81"))
                    scopeBadgeView.setTextColor(Color.parseColor("#E0E7FF"))
                }

                previewText.maxLines = when (effectiveScope) {
                    TextRecognitionScope.PARAGRAPH -> 3
                    TextRecognitionScope.SENTENCE -> 2
                    else -> 2
                }
                val displayText = if (isMath) {
                    EquationNormalizer.toReadableMath(trimmed).ifBlank { trimmed }
                } else {
                    trimmed
                }
                previewText.text = displayText
                previewText.setTextColor(Color.WHITE)

                if (isMath && cleanAnswer.isNotBlank()) {
                    val formattedAns = if (cleanAnswer.startsWith("=")) cleanAnswer else "= $cleanAnswer"
                    answerPreviewText.text = formattedAns
                    answerPreviewText.visibility = View.VISIBLE
                } else {
                    answerPreviewText.text = ""
                    answerPreviewText.visibility = View.GONE
                }

                val strokeColor = if (isMath) Color.parseColor("#22C55E") else Color.parseColor("#818CF8")
                (container.background as? GradientDrawable)?.setStroke(dpToPx(1.5f), strokeColor)
            }
        } else {
            if (isLocked || currentText.isNotBlank() || iconView.text == "📷") {
                resetContent()
            }
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animationGeneration++
        animate().cancel()
    }
}
