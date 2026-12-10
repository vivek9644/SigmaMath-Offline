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
    private val badgeRow: LinearLayout
    private val scopeBadgeView: TextView
    private val statusHintView: TextView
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
        if (isHindi) "सवाल पर आधा सेकंड रोकें या छोड़ें — तुरंत हल दिखेगा" else "Hold 0.5s or drop on math — live answer"

    private fun scanningOcrLabel(): String =
        if (isHindi) "सवाल स्कैन हो रहा है..." else "Scanning question..."

    private fun instantSolvedHint(): String =
        if (isHindi) "तुरंत हल ✓ • छोड़ें" else "Solved ✓ • Release"

    private fun dropToSolveHint(): String =
        if (isHindi) "छोड़ें — हल देखें" else "Release to solve"

    private fun dropToPreviewHint(): String =
        if (isHindi) "छोड़ें — कॉपी/हल" else "Release to view"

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
            setPadding(dpToPx(11f), dpToPx(8f), dpToPx(12f), dpToPx(8f))

            val shape = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Color.parseColor("#F50B1329"))
                cornerRadius = dpToPx(16f).toFloat()
                setStroke(dpToPx(1.5f), Color.parseColor("#00F2FF"))
            }
            background = shape
            elevation = dpToPx(10f).toFloat()
        }

        iconView = TextView(context).apply {
            text = "🔍"
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(0, 0, dpToPx(8f), 0)
        }
        container.addView(iconView)

        val textStack = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            )
        }

        badgeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dpToPx(3f)
            }
        }

        scopeBadgeView = TextView(context).apply {
            text = ""
            textSize = 9.5f
            setTextColor(Color.parseColor("#E0E7FF"))
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dpToPx(6f), dpToPx(1.5f), dpToPx(6f), dpToPx(1.5f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Color.parseColor("#312E81"))
                cornerRadius = dpToPx(8f).toFloat()
            }
            visibility = View.GONE
        }
        badgeRow.addView(scopeBadgeView)

        statusHintView = TextView(context).apply {
            text = ""
            textSize = 9.5f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(dpToPx(6f), 0, 0, 0)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            visibility = View.GONE
        }
        badgeRow.addView(statusHintView)
        textStack.addView(badgeRow)

        previewText = TextView(context).apply {
            text = searchingLabel()
            textSize = 12.5f
            setTextColor(Color.parseColor("#CBD5E1"))
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        textStack.addView(previewText)

        answerPreviewText = TextView(context).apply {
            text = ""
            textSize = 12.5f
            setTextColor(Color.parseColor("#86EFAC"))
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dpToPx(8f), dpToPx(3f), dpToPx(8f), dpToPx(3f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Color.parseColor("#14532D"))
                cornerRadius = dpToPx(8f).toFloat()
                setStroke(dpToPx(1f), Color.parseColor("#22C55E"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dpToPx(4f)
            }
            visibility = View.GONE
        }
        textStack.addView(answerPreviewText)

        container.addView(textStack)

        addView(
            container,
            LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
            )
        )

        alpha = 0f
        scaleX = 0.88f
        scaleY = 0.88f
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
                currentScope?.let { scope ->
                    scopeBadgeView.text = scopeLabel(scope)
                    statusHintView.text = when {
                        scope == TextRecognitionScope.MATH && currentAnswer.isNotBlank() -> instantSolvedHint()
                        scope == TextRecognitionScope.MATH -> dropToSolveHint()
                        else -> dropToPreviewHint()
                    }
                }
            }
        }
    }

    fun show() {
        animate().cancel()
        val gen = ++animationGeneration
        displayState = HudDisplayState.SHOWING
        visibility = View.VISIBLE
        if (alpha < 0.05f) {
            scaleX = 0.88f
            scaleY = 0.88f
        }
        animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(150)
            .setInterpolator(OvershootInterpolator(1.08f))
            .withEndAction {
                if (animationGeneration == gen) {
                    alpha = 1f
                    scaleX = 1f
                    scaleY = 1f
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
            .scaleX(0.88f)
            .scaleY(0.88f)
            .setDuration(130)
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
        scaleX = 0.88f
        scaleY = 0.88f
        visibility = View.GONE
        resetContent()
    }

    private fun resetContent() {
        currentText = ""
        currentAnswer = ""
        currentScope = null
        isLocked = false
        iconView.text = "🔍"
        badgeRow.visibility = View.GONE
        scopeBadgeView.text = ""
        scopeBadgeView.visibility = View.GONE
        statusHintView.text = ""
        statusHintView.visibility = View.GONE
        previewText.maxLines = 2
        previewText.text = searchingLabel()
        previewText.setTextColor(Color.parseColor("#CBD5E1"))
        answerPreviewText.text = ""
        answerPreviewText.visibility = View.GONE
        (container.background as? GradientDrawable)?.setStroke(dpToPx(1.5f), Color.parseColor("#00F2FF"))
    }

    fun showScanningOcrState() {
        if (displayState == HudDisplayState.SHOWING || displayState == HudDisplayState.VISIBLE) {
            visibility = View.VISIBLE
        }
        iconView.text = "📷"
        badgeRow.visibility = View.GONE
        scopeBadgeView.visibility = View.GONE
        statusHintView.visibility = View.GONE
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
        // Ensure active HUD never gets stuck invisible or faded after an OCR hide/show transition
        if (displayState == HudDisplayState.SHOWING || displayState == HudDisplayState.VISIBLE) {
            if (visibility != View.VISIBLE) {
                visibility = View.VISIBLE
            }
            if (displayState == HudDisplayState.VISIBLE && alpha < 0.99f) {
                alpha = 1f
                scaleX = 1f
                scaleY = 1f
            }
        }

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
                badgeRow.visibility = View.VISIBLE
                scopeBadgeView.text = scopeLabel(effectiveScope)
                scopeBadgeView.visibility = View.VISIBLE

                statusHintView.text = when {
                    isMath && cleanAnswer.isNotBlank() -> instantSolvedHint()
                    isMath -> dropToSolveHint()
                    else -> dropToPreviewHint()
                }
                statusHintView.setTextColor(
                    if (isMath && cleanAnswer.isNotBlank()) Color.parseColor("#4ADE80")
                    else Color.parseColor("#94A3B8")
                )
                statusHintView.visibility = View.VISIBLE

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
