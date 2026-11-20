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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.data.model.MathGraphData
import com.sigmamath.solver.lens.FloatingGraphEngine
import com.sigmamath.solver.lens.evaluate3DSurface
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

@Composable
fun MathGraphCard(
    graphData: MathGraphData,
    isHindi: Boolean = true,
    modifier: Modifier = Modifier
) {
    var isExpanded by remember { mutableStateOf(true) }
    var is3DMode by remember(graphData.functionExpression) { mutableStateOf(false) }
    var showFullGraphExplorer by remember { mutableStateOf(false) }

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
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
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
                            text = if (isHindi) "📊 इंटरैक्टिव 2D/3D ग्राफ़" else "📊 Interactive 2D/3D Graph",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = graphData.functionExpression.ifBlank { "f(x) Plot" },
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showFullGraphExplorer = true },
                        modifier = Modifier.testTag("btn_expand_graph_explorer")
                    ) {
                        Icon(
                            imageVector = Icons.Default.OpenInFull,
                            contentDescription = if (isHindi) "फुल 2D/3D ग्राफ़ खोलें" else "Open Full 2D/3D Graph",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = { isExpanded = !isExpanded }) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = "Toggle Graph",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                InteractiveGraphSection(
                    graphData = graphData,
                    isHindi = isHindi,
                    is3DMode = is3DMode,
                    onModeChange = { is3DMode = it }
                )
            }
        }
    }

    if (showFullGraphExplorer) {
        Dialog(
            onDismissRequest = { showFullGraphExplorer = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .fillMaxHeight(0.78f)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.AutoGraph,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isHindi) "इंटरैक्टिव 2D/3D ग्राफ़ एक्सप्लोरर" else "Interactive 2D/3D Graph Explorer",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(
                            onClick = { showFullGraphExplorer = false },
                            modifier = Modifier.testTag("btn_close_graph_explorer")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = if (isHindi) "बंद करें" else "Close")
                        }
                    }
                    HorizontalDivider()
                    FloatingGraphEngine(
                        initialFunction = graphData.functionExpression.ifBlank { "x^2 - 4" },
                        isHindi = isHindi,
                        initial3DMode = is3DMode,
                        darkSurfaceStyle = false,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun InteractiveGraphSection(
    graphData: MathGraphData,
    isHindi: Boolean,
    is3DMode: Boolean,
    onModeChange: (Boolean) -> Unit
) {
    val expr = graphData.functionExpression.ifBlank { "x" }
    val baseHalfSpan = remember(graphData) {
        max(4.0, max(abs(graphData.domainMin), abs(graphData.domainMax)) + 1.0)
    }
    var zoomScale by remember(expr) { mutableFloatStateOf(1f) }
    var panX by remember(expr) { mutableFloatStateOf(0f) }
    var panY by remember(expr) { mutableFloatStateOf(0f) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var tappedX by remember(expr) { mutableStateOf<Double?>(null) }
    var showTangent by remember(expr) { mutableStateOf(false) }
    var tangentX0 by remember(expr) { mutableFloatStateOf(1f) }

    // 3D Surface state
    var surface3DExpr by remember(expr) { mutableStateOf(expr) }
    var pitch3D by remember(expr) { mutableFloatStateOf(35f) }
    var yaw3D by remember(expr) { mutableFloatStateOf(45f) }
    var scale3D by remember(expr) { mutableFloatStateOf(46f) }

    // Estimate a clean initial Y span from actual evaluated samples so trig & large quadratics both look well-proportioned
    val autoYHalfSpan = remember(expr, baseHalfSpan) {
        val sampleVals = mutableListOf<Double>()
        val n = 60
        for (i in 0..n) {
            val x = -baseHalfSpan + (2.0 * baseHalfSpan * i) / n
            val y = SmartMathEngine.evaluateFunctionAt(expr, x)
            if (!y.isNaN() && !y.isInfinite() && abs(y) < 1e4) {
                sampleVals.add(abs(y))
            }
        }
        graphData.vertex?.second?.let { if (!it.isNaN()) sampleVals.add(abs(it)) }
        graphData.yIntercept?.let { if (!it.isNaN()) sampleVals.add(abs(it)) }
        val sorted = sampleVals.sorted()
        val p85 = if (sorted.isNotEmpty()) sorted[(sorted.size * 0.85).toInt().coerceAtMost(sorted.lastIndex)] else 6.0
        max(2.0, min(60.0, p85 * 1.35))
    }

    val tappedY = remember(tappedX, expr) {
        tappedX?.let { SmartMathEngine.evaluateFunctionAt(expr, it) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Mode Switcher (2D Plot vs 3D Surface) + Zoom/Reset/dy/dx controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = !is3DMode,
                    onClick = { onModeChange(false) },
                    label = { Text(if (isHindi) "2D ग्राफ़" else "2D Plot", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                    modifier = Modifier
                        .height(30.dp)
                        .testTag("graph_card_mode_2d")
                )
                FilterChip(
                    selected = is3DMode,
                    onClick = { onModeChange(true) },
                    label = { Text(if (isHindi) "3D सतह" else "3D Surface", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                    modifier = Modifier
                        .height(30.dp)
                        .testTag("graph_card_mode_3d")
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!is3DMode) {
                    FilterChip(
                        selected = showTangent,
                        onClick = { showTangent = !showTangent },
                        label = { Text("dy/dx", fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                        modifier = Modifier.height(28.dp)
                    )
                }
                IconButton(
                    onClick = {
                        if (is3DMode) scale3D = (scale3D * 1.25f).coerceIn(18f, 130f)
                        else zoomScale = (zoomScale * 1.3f).coerceIn(0.25f, 6f)
                    },
                    modifier = Modifier
                        .size(28.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Zoom In", modifier = Modifier.size(16.dp))
                }
                IconButton(
                    onClick = {
                        if (is3DMode) scale3D = (scale3D / 1.25f).coerceIn(18f, 130f)
                        else zoomScale = (zoomScale / 1.3f).coerceIn(0.25f, 6f)
                    },
                    modifier = Modifier
                        .size(28.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "Zoom Out", modifier = Modifier.size(16.dp))
                }
                IconButton(
                    onClick = {
                        if (is3DMode) {
                            pitch3D = 35f
                            yaw3D = 45f
                            scale3D = 46f
                        } else {
                            zoomScale = 1f
                            panX = 0f
                            panY = 0f
                            tappedX = null
                        }
                    },
                    modifier = Modifier
                        .size(28.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))
                ) {
                    Icon(Icons.Default.CenterFocusStrong, contentDescription = "Reset View", modifier = Modifier.size(15.dp))
                }
            }
        }

        // 3D Surface Preset Strip when in 3D mode
        AnimatedVisibility(visible = is3DMode) {
            val presets3D = remember(expr) {
                listOf(
                    expr to (if (isHindi) "वर्तमान सूत्र 3D" else "Current 3D"),
                    "sin(r)/r" to "sin(r)/r",
                    "x*y" to "x·y",
                    "sin(x) + cos(y)" to "sin(x)+cos(y)",
                    "x^2 + 2*y" to "x² + 2y",
                    "x^2 + y^2" to "x² + y²",
                    "x^2 - y^2" to "x² − y²",
                    "cos(x)*sin(y)" to "cos(x)sin(y)"
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                presets3D.forEach { (formula, label) ->
                    FilterChip(
                        selected = surface3DExpr == formula,
                        onClick = { surface3DExpr = formula },
                        label = { Text(label, fontSize = 10.sp, fontWeight = FontWeight.Medium) },
                        modifier = Modifier.height(28.dp)
                    )
                }
            }
        }

        // Tangent Slope bar (2D explicit mode only)
        val compiled2DCard = remember(expr) { com.sigmamath.solver.lens.MathGraphEngineCore.compile2DGraph(expr) }
        AnimatedVisibility(visible = !is3DMode && showTangent && compiled2DCard.mode == com.sigmamath.solver.lens.Graph2DMode.EXPLICIT_Y_FX) {
            val xVal = tangentX0.toDouble()
            val y0 = com.sigmamath.solver.lens.MathGraphEngineCore.evaluateExplicit(compiled2DCard, xVal)
            val h = 1e-3
            val slope = (com.sigmamath.solver.lens.MathGraphEngineCore.evaluateExplicit(compiled2DCard, xVal + h) -
                com.sigmamath.solver.lens.MathGraphEngineCore.evaluateExplicit(compiled2DCard, xVal - h)) / (2.0 * h)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = if (y0.isNaN()) "x₀ = %.2f".format(Locale.US, xVal)
                            else "x₀ = %.2f, y₀ = %.2f".format(Locale.US, xVal, y0),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (slope.isNaN() || slope.isInfinite()) "m = ${if (isHindi) "अपरिभाषित" else "Undefined"}"
                            else "m (dy/dx) = %.2f".format(Locale.US, slope),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    Slider(
                        value = tangentX0,
                        onValueChange = { tangentX0 = it },
                        valueRange = (-baseHalfSpan.toFloat())..(baseHalfSpan.toFloat()),
                        modifier = Modifier.height(28.dp)
                    )
                }
            }
        }

        // Interactive 2D / 3D Graph Box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(248.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                .onSizeChanged { canvasSize = it }
        ) {
            if (!is3DMode) {
                InteractiveGraphCanvas(
                    graphData = graphData,
                    baseHalfSpan = baseHalfSpan,
                    autoYHalfSpan = autoYHalfSpan,
                    zoomScale = zoomScale,
                    panX = panX,
                    panY = panY,
                    tappedX = tappedX,
                    showTangent = showTangent,
                    tangentX0 = tangentX0.toDouble(),
                    onTransform = { zoom, pan ->
                        zoomScale = (zoomScale * zoom).coerceIn(0.25f, 6f)
                        panX += pan.x
                        panY += pan.y
                    },
                    onTapAt = { tapOffset ->
                        if (canvasSize.width > 0) {
                            val originX = canvasSize.width / 2f + panX
                            val xRange = (baseHalfSpan / zoomScale)
                            val scaleX = (canvasSize.width / 2f) / xRange.toFloat()
                            tappedX = ((tapOffset.x - originX) / scaleX).toDouble()
                        }
                    }
                )

                // Coordinates Tooltip overlay when user taps on graph
                if (compiled2DCard.mode == com.sigmamath.solver.lens.Graph2DMode.EXPLICIT_Y_FX &&
                    tappedX != null && tappedY != null && !tappedY.isNaN() && !tappedY.isInfinite()
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "(%.2f, %.2f)".format(Locale.US, tappedX!!, tappedY),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            } else {
                val compiled3DSurface = remember(surface3DExpr) {
                    com.sigmamath.solver.lens.MathGraphEngineCore.compile3DSurface(surface3DExpr)
                }
                val lowColor = Color(0xFF0EA5E9)
                val midColor = MaterialTheme.colorScheme.tertiary
                val highColor = Color(0xFFF59E0B)
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(surface3DExpr) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale3D = (scale3D * zoom).coerceIn(18f, 130f)
                                yaw3D = (yaw3D + pan.x * 0.45f) % 360f
                                pitch3D = (pitch3D - pan.y * 0.45f).coerceIn(-80f, 80f)
                            }
                        }
                ) {
                    val centerX = size.width / 2f
                    val centerY = size.height / 2f
                    val radYaw = Math.toRadians(yaw3D.toDouble())
                    val radPitch = Math.toRadians(pitch3D.toDouble())
                    val cosY = cos(radYaw).toFloat()
                    val sinY = sin(radYaw).toFloat()
                    val cosP = cos(radPitch).toFloat()
                    val sinP = sin(radPitch).toFloat()

                    fun project(x: Float, y: Float, z: Float): Offset {
                        val rotX = x * cosY - y * sinY
                        val rotY = x * sinY + y * cosY
                        return Offset(
                            centerX + (rotX * scale3D * 0.42f),
                            centerY + (rotY * sinP - z * cosP) * scale3D * 0.42f
                        )
                    }

                    // 3D Reference Axes
                    val oPt = project(0f, 0f, 0f)
                    drawLine(Color(0x88EF4444), oPt, project(4.3f, 0f, 0f), strokeWidth = 1.5f)
                    drawLine(Color(0x8822C55E), oPt, project(0f, 4.3f, 0f), strokeWidth = 1.5f)
                    drawLine(Color(0x883B82F6), oPt, project(0f, 0f, 3.0f), strokeWidth = 1.5f)

                    if (!compiled3DSurface.isValid) return@Canvas

                    val steps = 18
                    val range = 4.0f
                    val stepSize = (range * 2f) / steps
                    val gridN = steps + 1
                    val zGrid = FloatArray(gridN * gridN) { Float.NaN }
                    var minZ = Float.POSITIVE_INFINITY
                    var maxZ = Float.NEGATIVE_INFINITY

                    for (i in 0..steps) {
                        val u = -range + i * stepSize
                        for (j in 0..steps) {
                            val v = -range + j * stepSize
                            val z = com.sigmamath.solver.lens.MathGraphEngineCore.evaluate3DCompiled(
                                compiled3DSurface, u.toDouble(), v.toDouble(), exact = false
                            )
                            if (!z.isNaN() && !z.isInfinite()) {
                                val zf = z.toFloat()
                                zGrid[i * gridN + j] = zf
                                if (zf < minZ) minZ = zf
                                if (zf > maxZ) maxZ = zf
                            }
                        }
                    }

                    if (!minZ.isFinite() || !maxZ.isFinite()) return@Canvas
                    val zSpan = (maxZ - minZ).coerceAtLeast(1e-3f)
                    val maxAbsZ = max(abs(minZ), abs(maxZ)).coerceAtLeast(1f)
                    val zVisualScale = if (maxAbsZ > 3.5f) 3.1f / maxAbsZ else 1.0f

                    fun elevColor(zVal: Float): Color {
                        val t = ((zVal - minZ) / zSpan).coerceIn(0f, 1f)
                        return if (t < 0.5f) {
                            androidx.compose.ui.graphics.lerp(lowColor, midColor, t * 2f)
                        } else {
                            androidx.compose.ui.graphics.lerp(midColor, highColor, (t - 0.5f) * 2f)
                        }
                    }

                    for (i in 0..steps) {
                        val u = -range + i * stepSize
                        for (j in 0 until steps) {
                            val z1 = zGrid[i * gridN + j]
                            val z2 = zGrid[i * gridN + (j + 1)]
                            if (z1.isNaN() || z2.isNaN()) continue
                            val v1 = -range + j * stepSize
                            val v2 = -range + (j + 1) * stepSize
                            drawLine(
                                color = elevColor((z1 + z2) * 0.5f).copy(alpha = 0.72f),
                                start = project(u, v1, z1 * zVisualScale),
                                end = project(u, v2, z2 * zVisualScale),
                                strokeWidth = 1.3f
                            )
                        }
                    }

                    for (j in 0..steps) {
                        val v = -range + j * stepSize
                        for (i in 0 until steps) {
                            val z1 = zGrid[i * gridN + j]
                            val z2 = zGrid[(i + 1) * gridN + j]
                            if (z1.isNaN() || z2.isNaN()) continue
                            val u1 = -range + i * stepSize
                            val u2 = -range + (i + 1) * stepSize
                            drawLine(
                                color = elevColor((z1 + z2) * 0.5f).copy(alpha = 0.88f),
                                start = project(u1, v, z1 * zVisualScale),
                                end = project(u2, v, z2 * zVisualScale),
                                strokeWidth = 1.4f
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = if (isHindi) "3D घुमाने हेतु ड्रैग करें • पिच ${pitch3D.toInt()}° यॉ ${yaw3D.toInt()}°"
                        else "Drag to rotate 3D • Pitch ${pitch3D.toInt()}° Yaw ${yaw3D.toInt()}°",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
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
                            text = graphData.roots.joinToString(", ") { String.format(Locale.US, "%.2f", it) },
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
                            text = "(${String.format(Locale.US, "%.2f", graphData.vertex.first)}, ${String.format(Locale.US, "%.2f", graphData.vertex.second)})",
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
                            text = "(0, ${String.format(Locale.US, "%.2f", graphData.yIntercept)})",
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

@Composable
fun InteractiveGraphCanvas(
    graphData: MathGraphData,
    baseHalfSpan: Double = 6.0,
    autoYHalfSpan: Double = 8.0,
    zoomScale: Float = 1f,
    panX: Float = 0f,
    panY: Float = 0f,
    tappedX: Double? = null,
    showTangent: Boolean = false,
    tangentX0: Double = 1.0,
    onTransform: (Float, Offset) -> Unit = { _, _ -> },
    onTapAt: (Offset) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val compiled2D = remember(graphData.functionExpression) {
        com.sigmamath.solver.lens.MathGraphEngineCore.compile2DGraph(graphData.functionExpression)
    }
    val polarSamples = remember(compiled2D) {
        if (compiled2D.mode == com.sigmamath.solver.lens.Graph2DMode.POLAR_R_THETA) {
            com.sigmamath.solver.lens.MathGraphEngineCore.samplePolarPoints(compiled2D, steps = 420)
        } else emptyList()
    }

    val curveColor = when (compiled2D.mode) {
        com.sigmamath.solver.lens.Graph2DMode.IMPLICIT_FXY_ZERO -> Color(0xFF0284C7)
        com.sigmamath.solver.lens.Graph2DMode.POLAR_R_THETA -> Color(0xFFDB2777)
        else -> MaterialTheme.colorScheme.primary
    }
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val axisColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
    val rootColor = Color(0xFF10B981)
    val vertexColor = Color(0xFFF59E0B)
    val tangentColor = Color(0xFFE11D48)
    val textMeasurer = rememberTextMeasurer()

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(graphData.functionExpression) {
                detectTransformGestures { _, pan, zoom, _ ->
                    onTransform(zoom, pan)
                }
            }
            .pointerInput(graphData.functionExpression) {
                detectTapGestures { offset ->
                    onTapAt(offset)
                }
            }
    ) {
        val width = size.width
        val height = size.height
        if (width <= 0f || height <= 0f) return@Canvas

        val originX = width / 2f + panX
        val originY = height / 2f + panY

        val isIsotropic = compiled2D.mode == com.sigmamath.solver.lens.Graph2DMode.IMPLICIT_FXY_ZERO ||
            compiled2D.mode == com.sigmamath.solver.lens.Graph2DMode.POLAR_R_THETA
        val xHalfRange = baseHalfSpan / zoomScale
        val yHalfRange = if (isIsotropic) (xHalfRange * (height / width)) else (autoYHalfSpan / zoomScale)

        val scaleX = (width / 2f) / xHalfRange.toFloat()
        val scaleY = if (isIsotropic) scaleX else ((height / 2f) / yHalfRange.toFloat())

        // 1. Dynamic Grid Step
        val xGridStep = when {
            xHalfRange > 20 -> 5.0
            xHalfRange > 10 -> 2.0
            xHalfRange > 3 -> 1.0
            else -> 0.5
        }
        val yGridStep = when {
            yHalfRange > 30 -> 10.0
            yHalfRange > 14 -> 5.0
            yHalfRange > 6 -> 2.0
            yHalfRange > 2.5 -> 1.0
            else -> 0.5
        }

        val minMathX = ((-originX) / scaleX).toDouble()
        val maxMathX = ((width - originX) / scaleX).toDouble()
        val gxStart = kotlin.math.floor(minMathX / xGridStep) * xGridStep
        var gx = gxStart
        while (gx <= maxMathX) {
            val px = originX + gx.toFloat() * scaleX
            drawLine(color = gridColor, start = Offset(px, 0f), end = Offset(px, height), strokeWidth = 1f)
            if (abs(gx) > 1e-3 && px in 14f..(width - 28f)) {
                val label = SmartMathEngine.formatNumber(gx)
                val measured = textMeasurer.measure(label, TextStyle(color = labelColor, fontSize = 8.sp))
                val labelY = (originY + 3f).coerceIn(4f, (height - measured.size.height - 2f).coerceAtLeast(4f))
                drawText(measured, topLeft = Offset(px + 2f, labelY))
            }
            gx += xGridStep
        }

        val minMathY = (-(height - originY) / scaleY).toDouble()
        val maxMathY = (originY / scaleY).toDouble()
        val gyStart = kotlin.math.floor(minMathY / yGridStep) * yGridStep
        var gy = gyStart
        while (gy <= maxMathY) {
            val py = originY - gy.toFloat() * scaleY
            drawLine(color = gridColor, start = Offset(0f, py), end = Offset(width, py), strokeWidth = 1f)
            if (abs(gy) > 1e-3 && py in 6f..(height - 16f)) {
                val label = SmartMathEngine.formatNumber(gy)
                val measured = textMeasurer.measure(label, TextStyle(color = labelColor, fontSize = 8.sp))
                val labelX = (originX + 4f).coerceIn(4f, (width - measured.size.width - 4f).coerceAtLeast(4f))
                drawText(measured, topLeft = Offset(labelX, py - measured.size.height / 2f))
            }
            gy += yGridStep
        }

        // 2. Main Axes
        if (originY in 0f..height) {
            drawLine(color = axisColor, start = Offset(0f, originY), end = Offset(width, originY), strokeWidth = 2f)
        }
        if (originX in 0f..width) {
            drawLine(color = axisColor, start = Offset(originX, 0f), end = Offset(originX, height), strokeWidth = 2f)
        }

        // 3. Plot Curve (Explicit / Implicit Marching Squares / Polar r(theta))
        when (compiled2D.mode) {
            com.sigmamath.solver.lens.Graph2DMode.IMPLICIT_FXY_ZERO -> {
                val segments = com.sigmamath.solver.lens.MathGraphEngineCore.extractImplicitSegments(
                    compiled = compiled2D,
                    minX = minMathX,
                    maxX = maxMathX,
                    minY = minMathY,
                    maxY = maxMathY,
                    gridCols = 56,
                    gridRows = 56
                )
                val path = Path()
                for (seg in segments) {
                    path.moveTo(originX + seg.x1 * scaleX, originY - seg.y1 * scaleY)
                    path.lineTo(originX + seg.x2 * scaleX, originY - seg.y2 * scaleY)
                }
                drawPath(path = path, color = curveColor, style = Stroke(width = 3.5f, cap = StrokeCap.Round))
            }
            com.sigmamath.solver.lens.Graph2DMode.POLAR_R_THETA -> {
                val path = Path()
                var started = false
                for (sample in polarSamples) {
                    if (sample == null) {
                        started = false
                        continue
                    }
                    val sx = originX + sample.first.toFloat() * scaleX
                    val sy = originY - sample.second.toFloat() * scaleY
                    if (!started) {
                        path.moveTo(sx, sy)
                        started = true
                    } else {
                        path.lineTo(sx, sy)
                    }
                }
                drawPath(path = path, color = curveColor, style = Stroke(width = 3.5f, cap = StrokeCap.Round))
            }
            com.sigmamath.solver.lens.Graph2DMode.EXPLICIT_Y_FX -> {
                val path = Path()
                val numSamples = 220
                var firstPoint = true
                var prevScreenY = Float.NaN

                for (i in 0..numSamples) {
                    val screenX = (i.toFloat() / numSamples.toFloat()) * width
                    val mathX = ((screenX - originX) / scaleX).toDouble()
                    val mathY = com.sigmamath.solver.lens.MathGraphEngineCore.evaluateExplicit(compiled2D, mathX)

                    if (!mathY.isNaN() && !mathY.isInfinite()) {
                        val screenY = originY - (mathY.toFloat() * scaleY)
                        val inBounds = screenY in (-height * 0.5f)..(height * 1.5f)
                        val isJump = !prevScreenY.isNaN() && abs(screenY - prevScreenY) > height * 0.75f

                        if (inBounds && !isJump) {
                            if (firstPoint) {
                                path.moveTo(screenX, screenY)
                                firstPoint = false
                            } else {
                                path.lineTo(screenX, screenY)
                            }
                            prevScreenY = screenY
                        } else {
                            firstPoint = true
                            prevScreenY = Float.NaN
                        }
                    } else {
                        firstPoint = true
                        prevScreenY = Float.NaN
                    }
                }

                drawPath(
                    path = path,
                    color = curveColor,
                    style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                )

                // 4. Optional Tangent Line dy/dx
                if (showTangent) {
                    val y0 = com.sigmamath.solver.lens.MathGraphEngineCore.evaluateExplicit(compiled2D, tangentX0)
                    val h = 1e-3
                    val slope = (com.sigmamath.solver.lens.MathGraphEngineCore.evaluateExplicit(compiled2D, tangentX0 + h) -
                        com.sigmamath.solver.lens.MathGraphEngineCore.evaluateExplicit(compiled2D, tangentX0 - h)) / (2.0 * h)
                    if (!y0.isNaN() && !slope.isNaN() && !slope.isInfinite()) {
                        val tx = originX + tangentX0.toFloat() * scaleX
                        val ty = originY - y0.toFloat() * scaleY
                        val x1 = minMathX
                        val y1 = y0 + slope * (x1 - tangentX0)
                        val x2 = maxMathX
                        val y2 = y0 + slope * (x2 - tangentX0)
                        drawLine(
                            color = tangentColor,
                            start = Offset(originX + x1.toFloat() * scaleX, originY - y1.toFloat() * scaleY),
                            end = Offset(originX + x2.toFloat() * scaleX, originY - y2.toFloat() * scaleY),
                            strokeWidth = 2.5f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                        )
                        drawCircle(color = Color.White, radius = 7f, center = Offset(tx, ty))
                        drawCircle(color = tangentColor, radius = 5f, center = Offset(tx, ty))
                    }
                }
            }
            com.sigmamath.solver.lens.Graph2DMode.INVALID -> Unit
        }

        // 5. Plot Roots (Green Dots)
        graphData.roots.forEach { r ->
            val rx = originX + r.toFloat() * scaleX
            val ry = originY
            if (rx in 0f..width && ry in 0f..height) {
                drawCircle(color = Color.White, radius = 7f, center = Offset(rx, ry))
                drawCircle(color = rootColor, radius = 5f, center = Offset(rx, ry))
            }
        }

        // 6. Plot Vertex (Amber Dot)
        graphData.vertex?.let { (vx, vy) ->
            val px = originX + vx.toFloat() * scaleX
            val py = originY - vy.toFloat() * scaleY
            if (px in 0f..width && py in 0f..height) {
                drawCircle(color = Color.White, radius = 7f, center = Offset(px, py))
                drawCircle(color = vertexColor, radius = 5f, center = Offset(px, py))
            }
        }

        // 7. Plot Y-Intercept (Cyan Dot)
        graphData.yIntercept?.let { yVal ->
            val px = originX
            val py = originY - yVal.toFloat() * scaleY
            if (px in 0f..width && py in 0f..height) {
                drawCircle(color = Color.White, radius = 6f, center = Offset(px, py))
                drawCircle(color = Color(0xFF06B6D4), radius = 4f, center = Offset(px, py))
            }
        }

        // 8. Inspected Tap Marker (Explicit mode)
        if (compiled2D.mode == com.sigmamath.solver.lens.Graph2DMode.EXPLICIT_Y_FX) {
            tappedX?.let { txMath ->
                val tyMath = com.sigmamath.solver.lens.MathGraphEngineCore.evaluateExplicit(compiled2D, txMath)
                if (!tyMath.isNaN() && !tyMath.isInfinite()) {
                    val px = originX + txMath.toFloat() * scaleX
                    val py = originY - tyMath.toFloat() * scaleY
                    drawLine(
                        color = curveColor.copy(alpha = 0.45f),
                        start = Offset(px, 0f),
                        end = Offset(px, height),
                        strokeWidth = 1.5f
                    )
                    if (py in 0f..height) {
                        drawCircle(color = Color.White, radius = 7f, center = Offset(px, py))
                        drawCircle(color = curveColor, radius = 5f, center = Offset(px, py))
                    }
                }
            }
        }
    }
}
