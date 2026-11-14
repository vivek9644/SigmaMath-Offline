package com.sigmamath.solver.lens

import android.animation.ObjectAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Hi-Translate & Circle-to-Search Style Live Drag HUD Magnifier Tooltip:
 * Floats directly above the moving hover lens during drag movements,
 * providing real-time visual feedback of the text detected under the cursor.
 */
class FloatingDragHudTooltipView(context: Context) : FrameLayout(context) {

    private val density = resources.displayMetrics.density
    private fun dpToPx(dp: Float): Int = (dp * density + 0.5f).toInt()

    private val container: LinearLayout
    private val iconView: TextView
    private val previewText: TextView

    private var currentText: String = ""
    private var isLocked: Boolean = false

    init {
        container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpToPx(10f), dpToPx(6f), dpToPx(12f), dpToPx(6f))

            val shape = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Color.parseColor("#EE0B1329"))
                cornerRadius = dpToPx(16f).toFloat()
                setStroke(dpToPx(1.5f), Color.parseColor("#00F2FF"))
            }
            background = shape
            elevation = dpToPx(8f).toFloat()
        }

        iconView = TextView(context).apply {
            text = "🔍"
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, 0, dpToPx(6f), 0)
        }
        container.addView(iconView)

        previewText = TextView(context).apply {
            text = "लक्ष्य खोज रहे हैं..."
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dpToPx(240f)
        }
        container.addView(previewText)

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

    fun show() {
        visibility = View.VISIBLE
        animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(180)
            .setInterpolator(OvershootInterpolator(1.2f))
            .start()
    }

    fun hide(onEnd: (() -> Unit)? = null) {
        animate()
            .alpha(0f)
            .scaleX(0.8f)
            .scaleY(0.8f)
            .setDuration(140)
            .withEndAction {
                visibility = View.GONE
                onEnd?.invoke()
            }
            .start()
    }

    fun updateDetectedText(text: String?) {
        val trimmed = text?.trim().orEmpty()
        if (trimmed.isNotBlank()) {
            if (currentText != trimmed || !isLocked) {
                currentText = trimmed
                isLocked = true
                iconView.text = "🎯"
                previewText.text = trimmed
                previewText.setTextColor(Color.WHITE)

                val shape = container.background as? GradientDrawable
                shape?.setStroke(dpToPx(1.5f), Color.parseColor("#22C55E")) // Emerald Green
            }
        } else {
            if (isLocked || currentText.isNotBlank()) {
                currentText = ""
                isLocked = false
                iconView.text = "🔍"
                previewText.text = "लक्ष्य खोज रहे हैं..."
                previewText.setTextColor(Color.parseColor("#94A3B8"))

                val shape = container.background as? GradientDrawable
                shape?.setStroke(dpToPx(1.5f), Color.parseColor("#00F2FF")) // Cyan
            }
        }
    }
}
