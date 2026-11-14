package com.sigmamath.solver.lens

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

/**
 * Modern Floating Magnifying Glass Hover Lens:
 * - Transparent optical center allowing screen text visibility
 * - 45° angled magnifying handle
 * - Continuous breathing radar pulse animation
 * - Target locked dynamic color morph (Cyan #00F2FF -> Emerald Green #22C55E)
 * - Precision reticle with crosshairs
 */
class HoverLensView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private var isTargetLocked = false
    private var pulseOffset = 0f
    private var pulseAnimator: ValueAnimator? = null

    // 1. Outer Glow Paint
    private val lensGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f * density
        color = Color.parseColor("#3300F2FF")
    }

    // 2. Outer Glass Rim
    private val lensRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.8f * density
        color = Color.parseColor("#00F2FF")
    }

    // 3. Reticle and Crosshair Ticks
    private val reticlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
        color = Color.parseColor("#B300F2FF")
    }

    // 4. Center Target Dot
    private val centerPipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#00F2FF")
    }

    // 5. Magnifying Handle
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 4.5f * density
        color = Color.parseColor("#00F2FF")
    }

    init {
        // Breathing pulse animation
        pulseAnimator = ValueAnimator.ofFloat(0f, 3.5f * density, 0f).apply {
            duration = 1500
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener {
                pulseOffset = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    /**
     * Color morph when lens locks on detected mathematical text.
     */
    fun setTargetLocked(locked: Boolean) {
        if (isTargetLocked != locked) {
            isTargetLocked = locked
            val newColor = if (locked) Color.parseColor("#22C55E") else Color.parseColor("#00F2FF")
            val glowColor = if (locked) Color.parseColor("#6622C55E") else Color.parseColor("#3300F2FF")

            lensRimPaint.color = newColor
            lensGlowPaint.color = glowColor
            centerPipPaint.color = newColor
            reticlePaint.color = newColor
            handlePaint.color = newColor
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return

        val cx = w * 0.44f
        val cy = h * 0.44f
        val radius = w * 0.31f

        // 1. Outer glowing ring with breathing pulse
        canvas.drawCircle(cx, cy, radius + 2f * density + pulseOffset, lensGlowPaint)

        // 2. Outer glass rim
        canvas.drawCircle(cx, cy, radius, lensRimPaint)

        // 3. Center reticle & crosshair ticks
        val reticleR = radius * 0.40f
        canvas.drawCircle(cx, cy, reticleR, reticlePaint)
        canvas.drawCircle(cx, cy, 2.2f * density, centerPipPaint)

        val tickLen = 3.5f * density
        canvas.drawLine(cx, cy - reticleR - tickLen, cx, cy - reticleR + tickLen, reticlePaint) // Top
        canvas.drawLine(cx, cy + reticleR - tickLen, cx, cy + reticleR + tickLen, reticlePaint) // Bottom
        canvas.drawLine(cx - reticleR - tickLen, cy, cx - reticleR + tickLen, cy, reticlePaint) // Left
        canvas.drawLine(cx + reticleR - tickLen, cy, cx + reticleR + tickLen, cy, reticlePaint) // Right

        // 4. Magnifying glass handle at 45 degree angle
        val cos45 = 0.7071f
        val sin45 = 0.7071f
        val startX = cx + radius * cos45
        val startY = cy + radius * sin45
        val endX = cx + (radius + 15f * density) * cos45
        val endY = cy + (radius + 15f * density) * sin45

        canvas.drawLine(startX, startY, endX, endY, handlePaint)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        pulseAnimator?.cancel()
    }
}
