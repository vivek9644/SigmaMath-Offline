package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import kotlin.math.*

@Composable
fun GraphCanvas(
    expression: String,
    roots: List<Double> = emptyList(),
    modifier: Modifier = Modifier
) {
    var scale by remember { mutableFloatStateOf(40f) } // pixels per unit
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    val textMeasurer = rememberTextMeasurer()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(280.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(DarkBackground)
            .testTag("interactive_graph_canvas")
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(15f, 150f)
                    panOffset += pan
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height
            if (width <= 0f || height <= 0f) return@Canvas

            val centerX = width / 2f + panOffset.x
            val centerY = height / 2f + panOffset.y

            val axisLabelStyle = TextStyle(color = TextMuted, fontSize = 9.sp)
            val rootLabelStyle = TextStyle(color = NeonRose, fontSize = 10.sp)

            // 1. Draw Grid Lines
            val gridStep = scale
            val leftSteps = (centerX / gridStep).toInt() + 1
            val rightSteps = ((width - centerX) / gridStep).toInt() + 1
            val topSteps = (centerY / gridStep).toInt() + 1
            val bottomSteps = ((height - centerY) / gridStep).toInt() + 1

            // Vertical grid lines
            for (i in -leftSteps..rightSteps) {
                val x = centerX + i * gridStep
                if (x < 0f || x > width) continue
                val isAxis = abs(x - centerX) < 1f
                drawLine(
                    color = if (isAxis) NeonCyan else Color(0x2264748B),
                    start = Offset(x, 0f),
                    end = Offset(x, height),
                    strokeWidth = if (isAxis) 2f else 1f
                )
                if (i != 0 && abs(i) % 2 == 0) {
                    val layout = textMeasurer.measure("$i", style = axisLabelStyle)
                    val labelX = x - layout.size.width / 2f
                    val labelY = (centerY + 4f).coerceIn(4f, (height - layout.size.height - 4f).coerceAtLeast(4f))
                    if (labelX >= 2f && labelX + layout.size.width <= width - 2f) {
                        drawText(
                            textLayoutResult = layout,
                            topLeft = Offset(labelX, labelY)
                        )
                    }
                }
            }

            // Horizontal grid lines
            for (j in -bottomSteps..topSteps) {
                val y = centerY - j * gridStep
                if (y < 0f || y > height) continue
                val isAxis = abs(y - centerY) < 1f
                drawLine(
                    color = if (isAxis) NeonCyan else Color(0x2264748B),
                    start = Offset(0f, y),
                    end = Offset(width, y),
                    strokeWidth = if (isAxis) 2f else 1f
                )
                if (j != 0 && abs(j) % 2 == 0) {
                    val layout = textMeasurer.measure("$j", style = axisLabelStyle)
                    val labelX = (centerX + 6f).coerceIn(4f, (width - layout.size.width - 4f).coerceAtLeast(4f))
                    val labelY = y - layout.size.height / 2f
                    if (labelY >= 2f && labelY + layout.size.height <= height - 2f) {
                        drawText(
                            textLayoutResult = layout,
                            topLeft = Offset(labelX, labelY)
                        )
                    }
                }
            }

            // 2. Plot Curve y = f(x)
            val curvePath = Path()
            var isFirst = true

            val sampleStep = 3f // every 3 pixels
            var px = 0f
            while (px <= width) {
                val mathX = (px - centerX) / scale
                val mathY = evaluateExpression(expression, mathX.toDouble())

                if (!mathY.isNaN() && !mathY.isInfinite()) {
                    val py = centerY - (mathY.toFloat() * scale)
                    if (py in -height..height * 2) {
                        if (isFirst) {
                            curvePath.moveTo(px, py)
                            isFirst = false
                        } else {
                            curvePath.lineTo(px, py)
                        }
                    } else {
                        isFirst = true
                    }
                } else {
                    isFirst = true
                }
                px += sampleStep
            }

            drawPath(
                path = curvePath,
                color = NeonCyan,
                style = Stroke(width = 3.5f)
            )

            // 3. Mark Roots / Intercepts
            roots.forEach { root ->
                val rx = centerX + (root.toFloat() * scale)
                val ry = centerY
                if (rx in 0f..width && ry in 0f..height) {
                    drawCircle(
                        color = NeonRose,
                        radius = 6.dp.toPx(),
                        center = Offset(rx, ry)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 2.5.dp.toPx(),
                        center = Offset(rx, ry)
                    )
                    val rootText = "(${String.format(java.util.Locale.US, "%.2f", root)}, 0)"
                    val layout = textMeasurer.measure(rootText, style = rootLabelStyle)
                    val maxX = (width - layout.size.width - 4f).coerceAtLeast(4f)
                    val maxY = (height - layout.size.height - 4f).coerceAtLeast(4f)
                    val labelX = (rx - layout.size.width / 2f).coerceIn(4f, maxX)
                    val labelY = (ry - layout.size.height - 10.dp.toPx()).coerceIn(4f, maxY)
                    drawText(
                        textLayoutResult = layout,
                        topLeft = Offset(labelX, labelY)
                    )
                }
            }
        }

        // Reset button
        IconButton(
            onClick = {
                scale = 40f
                panOffset = Offset.Zero
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .size(36.dp)
                .background(DarkSurfaceVariant.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
                .testTag("graph_reset_button")
        ) {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = "Reset Graph View",
                tint = NeonCyan,
                modifier = Modifier.size(20.dp)
            )
        }

        // Formula badge
        Surface(
            color = DarkSurface.copy(alpha = 0.85f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
        ) {
            Text(
                text = "f(x) = $expression",
                color = NeonCyan,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

// Deterministic mathematical function evaluator for accurate 2D graph plotting
private fun evaluateExpression(exprRaw: String, x: Double): Double {
    return try {
        val expr = exprRaw.lowercase()
            .replace(" ", "")
            .replace("x²", "x^2")
            .replace("x³", "x^3")
            .replace("²", "^2")
            .replace("³", "^3")
            .replace("pi", Math.PI.toString())
            .replace("π", Math.PI.toString())
            .replace("+-", "-")
            .replace("-+", "-")
            .replace("--", "+")

        if (expr.isEmpty()) return 0.0

        object {
            var pos = -1
            var ch = 0

            fun nextChar() {
                ch = if (++pos < expr.length) expr[pos].code else -1
            }

            fun eat(charToEat: Int): Boolean {
                if (ch == charToEat) {
                    nextChar()
                    return true
                }
                return false
            }

            fun parse(): Double {
                nextChar()
                return parseExpression()
            }

            fun parseExpression(): Double {
                var v = parseTerm()
                while (true) {
                    v = when {
                        eat('+'.code) -> v + parseTerm()
                        eat('-'.code) -> v - parseTerm()
                        else -> return v
                    }
                }
            }

            fun parseTerm(): Double {
                var v = parseUnary()
                while (true) {
                    v = when {
                        eat('*'.code) -> v * parseUnary()
                        eat('/'.code) -> v / parseUnary()
                        ch == '('.code || ch == 'x'.code || (ch in 'a'.code..'z'.code) -> v * parseUnary()
                        else -> return v
                    }
                }
            }

            fun parseUnary(): Double {
                if (eat('+'.code)) return parseUnary()
                if (eat('-'.code)) return -parseUnary()
                return parsePower()
            }

            fun parsePower(): Double {
                val base = parseFactor()
                if (eat('^'.code)) {
                    return base.pow(parseUnary())
                }
                return base
            }

            fun parseFactor(): Double {
                val startPos = pos
                if (eat('('.code)) {
                    val v = parseExpression()
                    eat(')'.code)
                    return v
                }
                if ((ch in '0'.code..'9'.code) || ch == '.'.code) {
                    while ((ch in '0'.code..'9'.code) || ch == '.'.code) nextChar()
                    return expr.substring(startPos, pos).toDoubleOrNull() ?: Double.NaN
                }
                if (ch in 'a'.code..'z'.code) {
                    while (ch in 'a'.code..'z'.code) nextChar()
                    return when (expr.substring(startPos, pos)) {
                        "x" -> x
                        "e" -> Math.E
                        "sin" -> sin(parseFactor())
                        "cos" -> cos(parseFactor())
                        "tan" -> tan(parseFactor())
                        "ln" -> ln(parseFactor())
                        "log" -> log10(parseFactor())
                        "sqrt" -> sqrt(parseFactor())
                        "exp" -> exp(parseFactor())
                        "abs" -> abs(parseFactor())
                        else -> Double.NaN
                    }
                }
                return Double.NaN
            }
        }.parse()
    } catch (_: Exception) {
        Double.NaN
    }
}
