package com.sigmamath.solver.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sigmamath.solver.data.model.MathGraphData
import kotlin.math.max
import kotlin.math.min

@Composable
fun MathGraphCard(
    graphData: MathGraphData,
    isHindi: Boolean = true,
    modifier: Modifier = Modifier
) {
    var isExpanded by remember { mutableStateOf(true) }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .testTag("math_graph_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isExpanded = !isExpanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.AutoGraph,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (isHindi) "📊 2D फलन ग्राफ़ (Function Graph)" else "📊 2D Function Graph",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = graphData.functionExpression.ifBlank { "f(x) Plot" },
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                IconButton(onClick = { isExpanded = !isExpanded }) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = "Toggle Graph",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Canvas Graph View
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    ) {
                        InteractiveGraphCanvas(graphData = graphData)
                    }

                    // Key Points Info Pills (Roots, Vertex, Y-Intercept)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (graphData.roots.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                    Text(
                                        text = if (isHindi) "मूल (Roots)" else "Roots",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = graphData.roots.joinToString(", ") { String.format("%.2f", it) },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        if (graphData.vertex != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                    Text(
                                        text = if (isHindi) "शीर्ष (Vertex)" else "Vertex",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "(${String.format("%.2f", graphData.vertex.first)}, ${String.format("%.2f", graphData.vertex.second)})",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        if (graphData.yIntercept != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                    Text(
                                        text = if (isHindi) "Y-अन्तःखंड" else "Y-Intercept",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.tertiary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "(0, ${String.format("%.2f", graphData.yIntercept)})",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InteractiveGraphCanvas(
    graphData: MathGraphData,
    modifier: Modifier = Modifier
) {
    val curveColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    val axisColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
    val rootColor = Color(0xFF10B981)
    val vertexColor = Color(0xFFF59E0B)

    Canvas(modifier = modifier.fillMaxSize()) {
        val width = size.width
        val height = size.height

        if (width <= 0 || height <= 0) return@Canvas

        val originX = width / 2f
        val originY = height / 2f

        val xRange = max(4.0, max(kotlin.math.abs(graphData.domainMin), kotlin.math.abs(graphData.domainMax)) + 1.0)
        val yRange = 8.0

        val scaleX = (width / 2f) / xRange.toFloat()
        val scaleY = (height / 2f) / yRange.toFloat()

        // 1. Draw Grid Lines
        val stepX = if (xRange > 10) 2 else 1
        val startX = -xRange.toInt()
        val endX = xRange.toInt()
        for (gx in startX..endX step stepX) {
            val px = originX + gx * scaleX
            drawLine(
                color = gridColor,
                start = Offset(px, 0f),
                end = Offset(px, height),
                strokeWidth = 1f
            )
        }

        val stepY = 2
        val startY = -yRange.toInt()
        val endY = yRange.toInt()
        for (gy in startY..endY step stepY) {
            val py = originY - gy * scaleY
            drawLine(
                color = gridColor,
                start = Offset(0f, py),
                end = Offset(width, py),
                strokeWidth = 1f
            )
        }

        // 2. Draw Main Axes (X and Y)
        drawLine(
            color = axisColor,
            start = Offset(0f, originY),
            end = Offset(width, originY),
            strokeWidth = 1.8f
        )
        drawLine(
            color = axisColor,
            start = Offset(originX, 0f),
            end = Offset(originX, height),
            strokeWidth = 1.8f
        )

        // 3. Compute and Draw Function Curve with Multi-type Support (Polynomial, Linear, Trig, etc.)
        fun evaluateFunction(x: Double): Double {
            val expr = graphData.functionExpression.lowercase().replace(" ", "").replace("f(x)=", "").replace("y=", "")
            val roots = graphData.roots
            val vertex = graphData.vertex
            val yInt = graphData.yIntercept

            // Check if trigonometric
            if (expr.contains("sin")) {
                val factor = if (expr.contains("2sin")) 2.0 else 1.0
                return factor * kotlin.math.sin(x)
            }
            if (expr.contains("cos")) {
                val factor = if (expr.contains("2cos")) 2.0 else 1.0
                return factor * kotlin.math.cos(x)
            }
            if (expr.contains("tan")) {
                return kotlin.math.tan(x).coerceIn(-10.0, 10.0)
            }

            // Check for cubic
            if (expr.contains("x^3") || expr.contains("x³")) {
                return 0.2 * (x * x * x) - x
            }

            // Quadratic with roots or vertex
            if (roots.size == 2) {
                val r1 = roots[0]
                val r2 = roots[1]
                val mid = (r1 + r2) / 2.0
                val vertexY = vertex?.second ?: -1.0
                val a = if (kotlin.math.abs(mid - r1) > 0.001) vertexY / ((mid - r1) * (mid - r2)) else 1.0
                return a * (x - r1) * (x - r2)
            } else if (roots.size == 1) {
                val r1 = roots[0]
                val vertexY = vertex?.second ?: 0.0
                return (x - r1) * (x - r1) + vertexY
            } else if (vertex != null) {
                val vx = vertex.first
                val vy = vertex.second
                return 0.5 * (x - vx) * (x - vx) + vy
            } else if (yInt != null) {
                // Linear equation y = mx + c
                val m = if (roots.isNotEmpty()) -yInt / roots[0] else 1.0
                return m * x + yInt
            } else {
                // Standard default linear or parabola
                return if (expr.contains("x^2") || expr.contains("x²")) x * x - 4 else x
            }
        }

        val path = Path()
        val numSamples = 140
        var firstPoint = true

        for (i in 0..numSamples) {
            val ratio = i.toFloat() / numSamples.toFloat()
            val screenX = ratio * width
            val mathX = (screenX - originX) / scaleX
            val mathY = evaluateFunction(mathX.toDouble())
            val screenY = originY - (mathY.toFloat() * scaleY)

            val clampedY = screenY.coerceIn(-100f, height + 100f)
            if (firstPoint) {
                path.moveTo(screenX, clampedY)
                firstPoint = false
            } else {
                path.lineTo(screenX, clampedY)
            }
        }

        drawPath(
            path = path,
            color = curveColor,
            style = Stroke(width = 3.5f, cap = StrokeCap.Round)
        )

        // 4. Plot Roots (Green Dots with Outer Ring)
        graphData.roots.forEach { r ->
            val rx = originX + r.toFloat() * scaleX
            val ry = originY
            if (rx in 0f..width) {
                drawCircle(color = Color.White, radius = 7f, center = Offset(rx, ry))
                drawCircle(color = rootColor, radius = 5f, center = Offset(rx, ry))
            }
        }

        // 5. Plot Vertex (Amber Dot with Outer Ring)
        graphData.vertex?.let { (vx, vy) ->
            val px = originX + vx.toFloat() * scaleX
            val py = originY - vy.toFloat() * scaleY
            if (px in 0f..width && py in 0f..height) {
                drawCircle(color = Color.White, radius = 7f, center = Offset(px, py))
                drawCircle(color = vertexColor, radius = 5f, center = Offset(px, py))
            }
        }

        // 6. Plot Y-Intercept (Cyan Dot with Outer Ring)
        graphData.yIntercept?.let { yVal ->
            val px = originX
            val py = originY - yVal.toFloat() * scaleY
            if (py in 0f..height) {
                drawCircle(color = Color.White, radius = 6f, center = Offset(px, py))
                drawCircle(color = Color(0xFF06B6D4), radius = 4f, center = Offset(px, py))
            }
        }
    }
}
