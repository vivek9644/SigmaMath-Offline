package com.sigmamath.solver.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sigmamath.solver.data.model.MathGraphData
import com.sigmamath.solver.lens.Compiled2DGraph
import com.sigmamath.solver.lens.Graph2DMode
import com.sigmamath.solver.lens.MathGraphEngineCore
import com.sigmamath.solver.ui.theme.CyberPurple
import com.sigmamath.solver.ui.theme.GraphIntersectionGold
import com.sigmamath.solver.ui.theme.GraphIntersectionLabel
import com.sigmamath.solver.ui.theme.GraphIntersectionPillBg
import com.sigmamath.solver.ui.theme.GraphTangentGold
import com.sigmamath.solver.ui.theme.OverlayEmerald
import com.sigmamath.solver.ui.theme.OverlaySky
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

internal data class InspectedGraphPoint(
    val mathX: Float,
    val mathY: Float,
    val label: String,
    val isRoot: Boolean,
    val polarR: Float? = null,
    val polarThetaDeg: Float? = null
)

/**
 * Pure reusable Interactive 2D Mathematical Graph Canvas shared across the main app and Floating Bubble.
 * Renders:
 * - Explicit `y = f(x)`, Implicit `F(x, y) = 0`, and Polar `r(θ)` curves
 * - Optional 2nd comparison curve `y = g(x)` with automatic intersection markers
 * - Optional definite integral shaded region `∫_a^b f(x) dx`
 * - Roots, Y-Intercept, Tangent line `dy/dx`, and Tap-to-Inspect crosshair
 */
@Composable
internal fun SigmaGraphCanvas(
    compiled2D: Compiled2DGraph,
    secondCompiled2D: Compiled2DGraph?,
    intersections: List<Pair<Double, Double>>,
    polarSamples: List<Pair<Double, Double>?>,
    graphData: MathGraphData?,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    showTangentLine: Boolean,
    tangentX0: Float,
    showIntegralArea: Boolean,
    integralA: Float,
    integralB: Float,
    inspectedInfo: InspectedGraphPoint?,
    gridLineColor: Color,
    axisLineColor: Color,
    gridLabelColor: Color,
    curve2DColor: Color,
    secondCurveColor: Color,
    integralFillColor: Color,
    primaryTextColor: Color,
    onCanvasSizeChanged: (IntSize) -> Unit,
    onTransform: (zoom: Float, pan: Offset) -> Unit,
    onTapPoint: (Offset) -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    var localCanvasSize by remember { mutableStateOf(IntSize.Zero) }

    val implicitSegments = remember(compiled2D, localCanvasSize, scale, offsetX, offsetY) {
        if (compiled2D.mode != Graph2DMode.IMPLICIT_FXY_ZERO ||
            localCanvasSize.width <= 4 ||
            localCanvasSize.height <= 4 ||
            scale <= 0f
        ) {
            emptyList()
        } else {
            val w = localCanvasSize.width.toFloat()
            val h = localCanvasSize.height.toFloat()
            val originX = w / 2f + offsetX
            val originY = h / 2f + offsetY
            MathGraphEngineCore.extractImplicitSegments(
                compiled = compiled2D,
                minX = (-originX / scale).toDouble(),
                maxX = ((w - originX) / scale).toDouble(),
                minY = (-(h - originY) / scale).toDouble(),
                maxY = (originY / scale).toDouble(),
                gridCols = 56,
                gridRows = 56
            )
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { newSize ->
                localCanvasSize = newSize
                onCanvasSizeChanged(newSize)
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    onTransform(zoom, pan)
                }
            }
            .pointerInput(compiled2D, scale, offsetX, offsetY) {
                detectTapGestures { tapOffset ->
                    onTapPoint(tapOffset)
                }
            }
    ) {
        val w = size.width
        val h = size.height
        if (w <= 4f || h <= 4f) return@Canvas

        val originX = w / 2f + offsetX
        val originY = h / 2f + offsetY
        fun toScreenX(mx: Double): Float = (originX + mx * scale).toFloat()
        fun toScreenY(my: Double): Float = (originY - my * scale).toFloat()

        val minMathX = (-originX / scale).toDouble()
        val maxMathX = ((w - originX) / scale).toDouble()
        val minMathY = (-(h - originY) / scale).toDouble()
        val maxMathY = (originY / scale).toDouble()

        // 1. Grid lines (adaptive step so labels never overlap)
        val rawStep = (70f / scale).coerceAtLeast(0.25f)
        val gridStep = when {
            rawStep <= 0.5f -> 0.5
            rawStep <= 1.0f -> 1.0
            rawStep <= 2.0f -> 2.0
            rawStep <= 5.0f -> 5.0
            rawStep <= 10.0f -> 10.0
            else -> 20.0
        }

        if (compiled2D.mode == Graph2DMode.POLAR_R_THETA) {
            val maxR = max(abs(minMathX), max(abs(maxMathX), max(abs(minMathY), abs(maxMathY))))
            var r = gridStep
            while (r <= maxR + gridStep) {
                drawCircle(
                    color = gridLineColor,
                    radius = (r * scale).toFloat(),
                    center = Offset(originX, originY),
                    style = Stroke(width = 1.dp.toPx())
                )
                r += gridStep
            }
        }

        val startGX = floor(minMathX / gridStep) * gridStep
        var gx = startGX
        while (gx <= maxMathX) {
            val sx = toScreenX(gx)
            drawLine(gridLineColor, Offset(sx, 0f), Offset(sx, h), strokeWidth = 1f)
            if (abs(gx) > 1e-6) {
                val label = if (gx == floor(gx)) gx.toInt().toString() else String.format(Locale.US, "%.1f", gx)
                val layout = textMeasurer.measure(label, style = TextStyle(color = gridLabelColor, fontSize = 9.sp))
                val ly = (originY + 4f).coerceIn(4f, h - layout.size.height - 4f)
                if (sx in 6f..(w - layout.size.width - 6f)) {
                    drawText(layout, topLeft = Offset(sx + 2f, ly))
                }
            }
            gx += gridStep
        }

        val startGY = floor(minMathY / gridStep) * gridStep
        var gy = startGY
        while (gy <= maxMathY) {
            val sy = toScreenY(gy)
            drawLine(gridLineColor, Offset(0f, sy), Offset(w, sy), strokeWidth = 1f)
            if (abs(gy) > 1e-6) {
                val label = if (gy == floor(gy)) gy.toInt().toString() else String.format(Locale.US, "%.1f", gy)
                val layout = textMeasurer.measure(label, style = TextStyle(color = gridLabelColor, fontSize = 9.sp))
                val lx = (originX + 4f).coerceIn(4f, w - layout.size.width - 4f)
                if (sy in 6f..(h - layout.size.height - 6f)) {
                    drawText(layout, topLeft = Offset(lx, sy - layout.size.height - 1f))
                }
            }
            gy += gridStep
        }

        // 2. X and Y Axes
        if (originY in 0f..h) {
            drawLine(axisLineColor, Offset(0f, originY), Offset(w, originY), strokeWidth = 1.6.dp.toPx())
        }
        if (originX in 0f..w) {
            drawLine(axisLineColor, Offset(originX, 0f), Offset(originX, h), strokeWidth = 1.6.dp.toPx())
        }

        // 3. Definite Integral Area Shading ∫_a^b f(x) dx
        if (showIntegralArea && compiled2D.mode == Graph2DMode.EXPLICIT_Y_FX) {
            val a = min(integralA, integralB).toDouble()
            val b = max(integralA, integralB).toDouble()
            if (b - a > 1e-4) {
                val steps = 120
                val dx = (b - a) / steps
                val areaPath = Path()
                var started = false
                for (i in 0..steps) {
                    val mx = a + i * dx
                    val my = MathGraphEngineCore.evaluateExplicit(compiled2D, mx)
                    if (my.isNaN() || my.isInfinite() || abs(my) > 1e4) continue
                    val sx = toScreenX(mx)
                    val sy = toScreenY(my).coerceIn(-h, h * 2f)
                    if (!started) {
                        areaPath.moveTo(sx, originY.coerceIn(0f, h))
                        areaPath.lineTo(sx, sy)
                        started = true
                    } else {
                        areaPath.lineTo(sx, sy)
                    }
                }
                if (started) {
                    areaPath.lineTo(toScreenX(b), originY.coerceIn(0f, h))
                    areaPath.close()
                    drawPath(areaPath, color = integralFillColor)
                    // Dashed vertical limit lines at x = a and x = b
                    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    val ax = toScreenX(a)
                    val bx = toScreenX(b)
                    val ay = MathGraphEngineCore.evaluateExplicit(compiled2D, a)
                    val by = MathGraphEngineCore.evaluateExplicit(compiled2D, b)
                    if (ay.isFinite()) {
                        drawLine(curve2DColor.copy(alpha = 0.75f), Offset(ax, originY), Offset(ax, toScreenY(ay)), strokeWidth = 1.5.dp.toPx(), pathEffect = dash)
                    }
                    if (by.isFinite()) {
                        drawLine(curve2DColor.copy(alpha = 0.75f), Offset(bx, originY), Offset(bx, toScreenY(by)), strokeWidth = 1.5.dp.toPx(), pathEffect = dash)
                    }
                }
            }
        }

        // Helper to draw an explicit curve with asymptote break detection
        fun drawExplicitCurve(compiled: Compiled2DGraph, color: Color, strokeDp: Float) {
            val path = Path()
            var hasPoint = false
            var prevY = 0.0
            val pxStep = 2.5f
            var px = 0f
            while (px <= w) {
                val mx = ((px - originX) / scale).toDouble()
                val my = MathGraphEngineCore.evaluateExplicit(compiled, mx)
                val valid = my.isFinite() && abs(my) < 1e4
                if (valid) {
                    val sy = toScreenY(my)
                    val hugeJump = hasPoint && abs(my - prevY) > (h / scale) * 1.4
                    if (!hasPoint || hugeJump) {
                        path.moveTo(px, sy)
                    } else {
                        path.lineTo(px, sy)
                    }
                    prevY = my
                    hasPoint = true
                } else {
                    hasPoint = false
                }
                px += pxStep
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = strokeDp.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // 4. Primary Curve
        when (compiled2D.mode) {
            Graph2DMode.EXPLICIT_Y_FX -> drawExplicitCurve(compiled2D, curve2DColor, 2.5f)
            Graph2DMode.IMPLICIT_FXY_ZERO -> {
                for (seg in implicitSegments) {
                    drawLine(
                        color = curve2DColor,
                        start = Offset(toScreenX(seg.x1.toDouble()), toScreenY(seg.y1.toDouble())),
                        end = Offset(toScreenX(seg.x2.toDouble()), toScreenY(seg.y2.toDouble())),
                        strokeWidth = 2.4.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
            Graph2DMode.POLAR_R_THETA -> {
                val path = Path()
                var started = false
                for (pt in polarSamples) {
                    if (pt == null) {
                        started = false
                        continue
                    }
                    val sx = toScreenX(pt.first)
                    val sy = toScreenY(pt.second)
                    if (!started) {
                        path.moveTo(sx, sy)
                        started = true
                    } else {
                        path.lineTo(sx, sy)
                    }
                }
                drawPath(path, color = curve2DColor, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
            }
            Graph2DMode.INVALID -> Unit
        }

        // 5. Optional 2nd Curve g(x) + High-Contrast Intersection Markers
        if (secondCompiled2D != null && secondCompiled2D.mode == Graph2DMode.EXPLICIT_Y_FX) {
            drawExplicitCurve(secondCompiled2D, secondCurveColor, 2.2f)
            intersections.forEach { (ix, iy) ->
                val sx = toScreenX(ix)
                val sy = toScreenY(iy)
                if (sx in 0f..w && sy in 0f..h) {
                    drawCircle(GraphIntersectionGold, radius = 5.5.dp.toPx(), center = Offset(sx, sy))
                    drawCircle(Color.Black, radius = 2.2.dp.toPx(), center = Offset(sx, sy))
                    val coord = String.format(Locale.US, "(%.2f, %.2f)", ix, iy)
                    val layout = textMeasurer.measure(
                        coord,
                        style = TextStyle(color = GraphIntersectionLabel, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                    )
                    val padH = 4.dp.toPx()
                    val padV = 2.dp.toPx()
                    val pillW = layout.size.width + padH * 2f
                    val pillH = layout.size.height + padV * 2f
                    val tx = (sx + 6f).coerceIn(4f, (w - pillW - 4f).coerceAtLeast(4f))
                    val ty = (sy - pillH - 4f).coerceIn(4f, (h - pillH - 4f).coerceAtLeast(4f))
                    drawRoundRect(
                        color = GraphIntersectionPillBg,
                        topLeft = Offset(tx, ty),
                        size = Size(pillW, pillH),
                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                    )
                    drawText(layout, topLeft = Offset(tx + padH, ty + padV))
                }
            }
        }

        // 6. Highlighted Solution Roots, Vertex & Y-Intercept from MathGraphData
        graphData?.roots?.forEach { rootX ->
            val sx = toScreenX(rootX)
            val sy = toScreenY(0.0)
            if (sx in 0f..w && sy in 0f..h) {
                drawCircle(OverlayEmerald, radius = 4.5.dp.toPx(), center = Offset(sx, sy))
            }
        }
        graphData?.vertex?.let { (vx, vy) ->
            val sx = toScreenX(vx)
            val sy = toScreenY(vy)
            if (sx in 0f..w && sy in 0f..h) {
                drawCircle(CyberPurple, radius = 5.dp.toPx(), center = Offset(sx, sy))
            }
        }
        graphData?.yIntercept?.let { yi ->
            val sx = toScreenX(0.0)
            val sy = toScreenY(yi)
            if (sx in 0f..w && sy in 0f..h) {
                drawCircle(OverlaySky, radius = 4.5.dp.toPx(), center = Offset(sx, sy))
            }
        }

        // 7. Tangent Line dy/dx at x = tangentX0
        if (showTangentLine && compiled2D.mode == Graph2DMode.EXPLICIT_Y_FX) {
            val x0 = tangentX0.toDouble()
            val y0 = MathGraphEngineCore.evaluateExplicit(compiled2D, x0)
            if (y0.isFinite()) {
                val eps = 1e-4
                val yPlus = MathGraphEngineCore.evaluateExplicit(compiled2D, x0 + eps)
                val yMinus = MathGraphEngineCore.evaluateExplicit(compiled2D, x0 - eps)
                val slope = (yPlus - yMinus) / (2.0 * eps)
                if (slope.isFinite()) {
                    val xA = minMathX
                    val yA = y0 + slope * (xA - x0)
                    val xB = maxMathX
                    val yB = y0 + slope * (xB - x0)
                    drawLine(
                        color = GraphTangentGold,
                        start = Offset(toScreenX(xA), toScreenY(yA)),
                        end = Offset(toScreenX(xB), toScreenY(yB)),
                        strokeWidth = 1.8.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    )
                    drawCircle(GraphTangentGold, radius = 5.dp.toPx(), center = Offset(toScreenX(x0), toScreenY(y0)))
                }
            }
        }

        // 8. Inspected Tap Crosshair
        inspectedInfo?.let { info ->
            val sx = toScreenX(info.mathX.toDouble())
            val sy = toScreenY(info.mathY.toDouble())
            if (sx in -20f..(w + 20f) && sy in -20f..(h + 20f)) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                drawLine(primaryTextColor.copy(alpha = 0.4f), Offset(sx, 0f), Offset(sx, h), strokeWidth = 1f, pathEffect = dash)
                drawLine(primaryTextColor.copy(alpha = 0.4f), Offset(0f, sy), Offset(w, sy), strokeWidth = 1f, pathEffect = dash)
                drawCircle(
                    color = if (info.isRoot) OverlayEmerald else OverlaySky,
                    radius = 5.5.dp.toPx(),
                    center = Offset(sx, sy)
                )
            }
        }
    }
}
