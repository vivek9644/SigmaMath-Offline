package com.sigmamath.solver.lens

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator

/**
 * Modern Floating Magnifying Glass Hover Lens:
 * - Transparent optical center allowing screen text visibility
 * - 45° angled magnifying handle
 * - Visibility-aware breathing radar pulse animation (zero idle overhead when GONE)
 * - Smooth animated target-locked color morph (Cyan #00F2FF <-> Emerald Green #22C55E)
 * - Precision reticle with crosshairs
 */
class HoverLensView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class LensLockState {
        SEARCHING,
        TEXT_LOCKED,
        MATH_LOCKED
    }

    private val density = resources.displayMetrics.density
    private var lockState: LensLockState = LensLockState.SEARCHING
    private var pulseOffset = 0f
    private var pulseAnimator: ValueAnimator? = null
    private var colorAnimator: ValueAnimator? = null

    private val cyanPrimary = Color.parseColor("#00F2FF")
    private val cyanGlow = Color.parseColor("#3300F2FF")
    private val cyanReticle = Color.parseColor("#B300F2FF")

    private val textPrimary = Color.parseColor("#818CF8")
    private val textGlow = Color.parseColor("#55818CF8")
    private val textReticle = Color.parseColor("#CC818CF8")

    private val greenPrimary = Color.parseColor("#22C55E")
    private val greenGlow = Color.parseColor("#6622C55E")
    private val greenReticle = Color.parseColor("#D922C55E")

    private var currentPrimaryColor = cyanPrimary
    private var currentGlowColor = cyanGlow
    private var currentReticleColor = cyanReticle

    // 1. Outer Glow Paint
    private val lensGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f * density
        color = currentGlowColor
    }

    // 2. Outer Glass Rim
    private val lensRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.8f * density
        color = currentPrimaryColor
    }

    // 3. Reticle and Crosshair Ticks
    private val reticlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
        color = currentReticleColor
    }

    // 4. Center Target Dot
    private val centerPipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = currentPrimaryColor
    }

    // 5. Magnifying Handle
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 4.5f * density
        color = currentPrimaryColor
    }

    private fun startPulseIfActive() {
        if (!isAttachedToWindow || visibility != VISIBLE) return
        if (pulseAnimator?.isRunning == true) return
        pulseAnimator?.cancel()
        pulseAnimator = ValueAnimator.ofFloat(0f, 3.5f * density, 0f).apply {
            duration = 1400L
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                pulseOffset = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun stopPulse() {
        pulseAnimator?.cancel()
        pulseAnimator = null
        pulseOffset = 0f
    }

    fun getLockState(): LensLockState = lockState

    /**
     * Backward-compatible boolean lock toggle (maps true -> MATH_LOCKED, false -> SEARCHING).
     */
    fun setTargetLocked(locked: Boolean) {
        setLockState(if (locked) LensLockState.MATH_LOCKED else LensLockState.SEARCHING)
    }

    /**
     * Smooth color morph across SEARCHING (Cyan), TEXT_LOCKED (Indigo), and MATH_LOCKED (Emerald).
     */
    fun setLockState(newState: LensLockState) {
        if (lockState == newState) return
        lockState = newState

        val startPrimary = currentPrimaryColor
        val endPrimary = when (newState) {
            LensLockState.SEARCHING -> cyanPrimary
            LensLockState.TEXT_LOCKED -> textPrimary
            LensLockState.MATH_LOCKED -> greenPrimary
        }
        val startGlow = currentGlowColor
        val endGlow = when (newState) {
            LensLockState.SEARCHING -> cyanGlow
            LensLockState.TEXT_LOCKED -> textGlow
            LensLockState.MATH_LOCKED -> greenGlow
        }
        val startReticle = currentReticleColor
        val endReticle = when (newState) {
            LensLockState.SEARCHING -> cyanReticle
            LensLockState.TEXT_LOCKED -> textReticle
            LensLockState.MATH_LOCKED -> greenReticle
        }

        colorAnimator?.cancel()
        val evaluator = ArgbEvaluator()
        colorAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 160L
            addUpdateListener { va ->
                val f = va.animatedValue as Float
                currentPrimaryColor = evaluator.evaluate(f, startPrimary, endPrimary) as Int
                currentGlowColor = evaluator.evaluate(f, startGlow, endGlow) as Int
                currentReticleColor = evaluator.evaluate(f, startReticle, endReticle) as Int

                lensRimPaint.color = currentPrimaryColor
                centerPipPaint.color = currentPrimaryColor
                handlePaint.color = currentPrimaryColor
                lensGlowPaint.color = currentGlowColor
                reticlePaint.color = currentReticleColor
                invalidate()
            }
            start()
        }
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (changedView === this) {
            if (visibility == VISIBLE) {
                startPulseIfActive()
            } else {
                stopPulse()
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startPulseIfActive()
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
        canvas.drawLine(cx, cy - reticleR - tickLen, cx, cy - reticleR + tickLen, reticlePaint)
        canvas.drawLine(cx, cy + reticleR - tickLen, cx, cy + reticleR + tickLen, reticlePaint)
        canvas.drawLine(cx - reticleR - tickLen, cy, cx - reticleR + tickLen, cy, reticlePaint)
        canvas.drawLine(cx + reticleR - tickLen, cy, cx + reticleR + tickLen, cy, reticlePaint)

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
        stopPulse()
        colorAnimator?.cancel()
        colorAnimator = null
    }
}
