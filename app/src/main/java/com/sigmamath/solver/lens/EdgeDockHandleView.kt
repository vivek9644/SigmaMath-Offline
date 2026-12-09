package com.sigmamath.solver.lens

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/**
 * Hi Translate-Style Edge Dock Arrow Handle:
 * - Renders a sleek, compact translucent glass tab (~24dp wide × 56dp tall) anchored flush to the
 *   nearest screen edge (LEFT or RIGHT) with an inward directional chevron (`›` or `‹`).
 * - Intentionally embedded inside a 48dp × 64dp touch-activation bounding frame so the invisible
 *   inward padding makes single-tap restore & direct-drag activation effortless without expanding
 *   into Android's system Back-Swipe exclusion budget.
 */
class EdgeDockHandleView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class DockEdge {
        LEFT,
        RIGHT
    }

    private val density = resources.displayMetrics.density
    private fun dp(value: Float): Float = value * density

    var dockEdge: DockEdge = DockEdge.LEFT
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val capsuleRect = RectF()
    private val capsulePath = Path()
    private val chevronPath = Path()
    private val accentBarRect = RectF()
    private val cornerR = dp(13f)
    private val edgeCornerR = dp(3f)
    private val leftRadii = floatArrayOf(
        edgeCornerR, edgeCornerR, // top-left (near screen edge)
        cornerR, cornerR,         // top-right (inward)
        cornerR, cornerR,         // bottom-right (inward)
        edgeCornerR, edgeCornerR  // bottom-left (near screen edge)
    )
    private val rightRadii = floatArrayOf(
        cornerR, cornerR,         // top-left (inward)
        edgeCornerR, edgeCornerR, // top-right (near screen edge)
        edgeCornerR, edgeCornerR, // bottom-right (near screen edge)
        cornerR, cornerR          // bottom-left (inward)
    )

    private val capsuleBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#E60F172A")
    }

    private val capsuleBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.4f)
        color = Color.parseColor("#B36366F1")
    }

    private val accentBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val chevronPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2.4f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.parseColor("#E0F2FE")
    }

    private val statusDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#10B981")
    }

    init {
        contentDescription = SmartLensAccessibilityService.SIGMA_OVERLAY_IGNORE_TAG
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (h > 0) {
            accentBarPaint.shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(
                    Color.parseColor("#6366F1"),
                    Color.parseColor("#00F2FF"),
                    Color.parseColor("#A855F7")
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // Compact visible tab tucked against the edge; remaining width is invisible inward touch area
        val tabW = dp(24f).coerceAtMost(w * 0.62f)
        val tabH = dp(54f).coerceAtMost(h - dp(4f))
        val top = (h - tabH) / 2f
        val bottom = top + tabH

        val radii: FloatArray
        val left: Float
        val right: Float

        if (dockEdge == DockEdge.LEFT) {
            left = dp(1f)
            right = left + tabW
            radii = leftRadii
        } else {
            right = w - dp(1f)
            left = right - tabW
            radii = rightRadii
        }

        capsuleRect.set(left, top, right, bottom)
        capsulePath.reset()
        capsulePath.addRoundRect(capsuleRect, radii, Path.Direction.CW)

        canvas.drawPath(capsulePath, capsuleBgPaint)
        canvas.drawPath(capsulePath, capsuleBorderPaint)

        // Subtle glowing accent strip along the outer docked side
        val stripW = dp(3f)
        val stripMarginY = dp(10f)
        if (dockEdge == DockEdge.LEFT) {
            accentBarRect.set(left + dp(1.5f), top + stripMarginY, left + dp(1.5f) + stripW, bottom - stripMarginY)
        } else {
            accentBarRect.set(right - dp(1.5f) - stripW, top + stripMarginY, right - dp(1.5f), bottom - stripMarginY)
        }
        canvas.drawRoundRect(accentBarRect, stripW / 2f, stripW / 2f, accentBarPaint)

        // Crisp inward directional chevron (`›` on left edge, `‹` on right edge)
        val cx = (left + right) / 2f + if (dockEdge == DockEdge.LEFT) dp(1.5f) else -dp(1.5f)
        val cy = (top + bottom) / 2f + dp(2f)
        val chevHalfW = dp(3.8f)
        val chevHalfH = dp(6.2f)

        chevronPath.reset()
        if (dockEdge == DockEdge.LEFT) {
            chevronPath.moveTo(cx - chevHalfW, cy - chevHalfH)
            chevronPath.lineTo(cx + chevHalfW, cy)
            chevronPath.lineTo(cx - chevHalfW, cy + chevHalfH)
        } else {
            chevronPath.moveTo(cx + chevHalfW, cy - chevHalfH)
            chevronPath.lineTo(cx - chevHalfW, cy)
            chevronPath.lineTo(cx + chevHalfW, cy + chevHalfH)
        }
        canvas.drawPath(chevronPath, chevronPaint)

        // Small active-lens emerald indicator dot at top of tab
        val dotY = top + dp(8f)
        canvas.drawCircle(cx, dotY, dp(2.3f), statusDotPaint)
    }
}
