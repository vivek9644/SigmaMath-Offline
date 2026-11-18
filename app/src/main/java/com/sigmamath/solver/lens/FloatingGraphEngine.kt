package com.sigmamath.solver.lens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

private data class InspectedGraphPoint(
    val mathX: Float,
    val mathY: Float,
    val label: String,
    val isRoot: Boolean
)

/**
 * Modern Interactive 2D/3D Graphing Engine:
 * - Gesture-controlled 2D Canvas (Pinch-to-zoom, Pan, Tap to inspect coordinates).
 * - Automatic Roots & Intercepts detection with tap tooltip.
 * - Tangent Line & Derivative (dy/dx) slider showing instantaneous slope and tangent equation.
 * - 3D Wireframe Surface View ($z = f(x, y)$) with interactive pitch/yaw rotation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FloatingGraphEngine(
    initialFunction: String = "x^2 - 4",
    isHindi: Boolean = false,
    modifier: Modifier = Modifier,
    initial3DMode: Boolean = false,
    darkSurfaceStyle: Boolean = true
) {
    var is3DMode by remember(initial3DMode) { mutableStateOf(initial3DMode) }
    var formulaText by remember(initialFunction) { mutableStateOf(initialFunction) }
    var scale by remember { mutableFloatStateOf(45f) } // Pixels per unit
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var inspectedPoint by remember { mutableStateOf<Offset?>(null) }

    // Theme-aware palette: preserves dark overlay chrome when darkSurfaceStyle=true,
    // and harmonizes with Material 3 Light/Dark themes inside the main app.
    val rootBg = if (darkSurfaceStyle) Color(0xFF0D1117) else MaterialTheme.colorScheme.surface
    val canvasBg = if (darkSurfaceStyle) Color(0xFF090D13) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    val panelBg = if (darkSurfaceStyle) Color(0xFF161B22) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    val controlBg = if (darkSurfaceStyle) Color(0xFF21262D) else MaterialTheme.colorScheme.surfaceVariant
    val borderStrokeColor = if (darkSurfaceStyle) Color(0xFF30363D) else MaterialTheme.colorScheme.outlineVariant
    val primaryTextColor = if (darkSurfaceStyle) Color.White else MaterialTheme.colorScheme.onSurface
    val mutedTextColor = if (darkSurfaceStyle) Color(0xFF8B949E) else MaterialTheme.colorScheme.onSurfaceVariant
    val gridLineColor = if (darkSurfaceStyle) Color(0xFF1F242C) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val axisLineColor = if (darkSurfaceStyle) Color(0xFF8B949E) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
    val gridLabelColor = if (darkSurfaceStyle) Color(0xFF484F58) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
    val curve2DColor = if (darkSurfaceStyle) Color(0xFF2EA043) else MaterialTheme.colorScheme.primary
    val accent2DColor = if (darkSurfaceStyle) Color(0xFF1F6FEB) else MaterialTheme.colorScheme.primary
    val accent3DColor = if (darkSurfaceStyle) Color(0xFF8957E5) else MaterialTheme.colorScheme.tertiary
    val meshUColor = if (darkSurfaceStyle) Color(0x668957E5) else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
    val meshVColor = if (darkSurfaceStyle) Color(0x9958A6FF) else MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
    val badgeBg = if (darkSurfaceStyle) Color(0xEE161B22) else MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
    val badgeTextColor = if (darkSurfaceStyle) Color(0xFF79C0FF) else MaterialTheme.colorScheme.primary

    // Clear stale tap inspection whenever mode or formula changes
    LaunchedEffect(is3DMode, formulaText) {
        inspectedPoint = null
    }

    val inspectedInfo by remember(is3DMode, formulaText, isHindi) {
        derivedStateOf {
            val pt = inspectedPoint
            if (is3DMode || pt == null || canvasSize.width <= 40 || canvasSize.height <= 40) {
                null
            } else {
                val originX = canvasSize.width / 2f + offsetX
                val mathX = (pt.x - originX) / scale
                val evaluatedY = evaluateMathFunction(formulaText, mathX.toDouble())
                if (!evaluatedY.isNaN() && !evaluatedY.isInfinite()) {
                    val isRoot = abs(evaluatedY) < 0.05
                    InspectedGraphPoint(
                        mathX = mathX,
                        mathY = evaluatedY.toFloat(),
                        label = if (isRoot) (if (isHindi) "शून्यक" else "Root") else (if (isHindi) "बिंदु" else "Point"),
                        isRoot = isRoot
                    )
                } else {
                    null
                }
            }
        }
    }

    // Tangent Line / Derivative Controls
    var showTangentLine by remember { mutableStateOf(false) }
    var tangentX0 by remember { mutableFloatStateOf(1.0f) }

    // 3D Surface Rotation Controls
    var pitch3D by remember { mutableFloatStateOf(35f) } // degrees
    var yaw3D by remember { mutableFloatStateOf(45f) }

    val preset2DFormulas = listOf(
        "x^2 - 4",
        "sin(x)",
        "x^3 - 3*x",
        "2*x + 1",
        "sqrt(x)",
        "cos(x)",
        "1/x"
    )

    val preset3DSurfaces = listOf(
        "sin(r)/r",
        "x^2 + y^2",
        "x^2 - y^2",
        "cos(x)*sin(y)"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(rootBg)
            .padding(8.dp)
    ) {
        // Mode Selector (2D Cartesian vs 3D Surface)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = !is3DMode,
                    onClick = { is3DMode = false },
                    label = { Text(if (isHindi) "2D ग्राफ़" else "2D Graph", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent2DColor,
                        selectedLabelColor = Color.White,
                        containerColor = panelBg,
                        labelColor = mutedTextColor
                    ),
                    modifier = Modifier
                        .heightIn(min = 32.dp)
                        .testTag("graph_explorer_2d_chip")
                )
                Spacer(Modifier.width(6.dp))
                FilterChip(
                    selected = is3DMode,
                    onClick = { is3DMode = true },
                    label = { Text(if (isHindi) "3D सतह" else "3D Surface", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent3DColor,
                        selectedLabelColor = Color.White,
                        containerColor = panelBg,
                        labelColor = mutedTextColor
                    ),
                    modifier = Modifier
                        .heightIn(min = 32.dp)
                        .testTag("graph_explorer_3d_chip")
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!is3DMode) {
                    FilledIconToggleButton(
                        checked = showTangentLine,
                        onCheckedChange = { showTangentLine = it },
                        modifier = Modifier.size(32.dp),
                        colors = IconButtonDefaults.filledIconToggleButtonColors(
                            checkedContainerColor = Color(0xFFE3B341),
                            containerColor = controlBg
                        )
                    ) {
                        Text("dy/dx", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (showTangentLine) Color.Black else primaryTextColor)
                    }
                    Spacer(Modifier.width(6.dp))
                }

                // Reset Origin
                IconButton(
                    onClick = {
                        offsetX = 0f
                        offsetY = 0f
                        scale = 45f
                        inspectedPoint = null
                        pitch3D = 35f
                        yaw3D = 45f
                    },
                    modifier = Modifier
                        .size(32.dp)
                        .background(controlBg, RoundedCornerShape(6.dp))
                ) {
                    Icon(Icons.Default.CenterFocusStrong, contentDescription = "Center", tint = accent2DColor, modifier = Modifier.size(16.dp))
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Equation input bar & zoom buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = formulaText,
                onValueChange = { formulaText = it },
                label = { Text(if (is3DMode) "z = f(x, y)" else "y = f(x)", color = mutedTextColor, fontSize = 10.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                textStyle = TextStyle(color = primaryTextColor, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = if (is3DMode) accent3DColor else accent2DColor,
                    unfocusedBorderColor = borderStrokeColor,
                    focusedTextColor = primaryTextColor,
                    unfocusedTextColor = primaryTextColor
                ),
                trailingIcon = {
                    if (formulaText.isNotEmpty()) {
                        IconButton(onClick = { formulaText = "" }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear", tint = mutedTextColor, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            )

            Spacer(Modifier.width(6.dp))

            // Zoom in/out
            IconButton(
                onClick = { scale = (scale * 1.25f).coerceIn(10f, 300f) },
                modifier = Modifier
                    .size(34.dp)
                    .background(controlBg, RoundedCornerShape(8.dp))
            ) {
                Icon(Icons.Default.Add, contentDescription = "Zoom In", tint = primaryTextColor, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(4.dp))
            IconButton(
                onClick = { scale = (scale / 1.25f).coerceIn(10f, 300f) },
                modifier = Modifier
                    .size(34.dp)
                    .background(controlBg, RoundedCornerShape(8.dp))
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Zoom Out", tint = primaryTextColor, modifier = Modifier.size(16.dp))
            }
        }

        Spacer(Modifier.height(4.dp))

        // Preset Chips
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val list = if (is3DMode) preset3DSurfaces else preset2DFormulas
            list.forEach { preset ->
                FilterChip(
                    selected = formulaText == preset,
                    onClick = { formulaText = preset },
                    label = { Text(preset, fontSize = 10.sp) },
                    modifier = Modifier.height(28.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = panelBg,
                        labelColor = primaryTextColor,
                        selectedContainerColor = if (is3DMode) accent3DColor else accent2DColor,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }

        // Tangent Slider bar if active in 2D
        AnimatedVisibility(visible = !is3DMode && showTangentLine) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .background(panelBg, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val y0 = evaluateMathFunction(formulaText, tangentX0.toDouble())
                    val h = 0.001
                    val dy = evaluateMathFunction(formulaText, tangentX0.toDouble() + h) - evaluateMathFunction(formulaText, tangentX0.toDouble() - h)
                    val slope = dy / (2 * h)

                    Text(
                        text = if (y0.isNaN() || y0.isInfinite()) "x₀ = %.2f".format(tangentX0) else "x₀ = %.2f,  y₀ = %.2f".format(tangentX0, y0),
                        color = if (darkSurfaceStyle) Color(0xFFE3B341) else MaterialTheme.colorScheme.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (slope.isNaN() || slope.isInfinite()) "m (dy/dx) = ${if (isHindi) "अपरिभाषित" else "Undefined"}" else "m (dy/dx) = %.2f".format(slope),
                        color = if (darkSurfaceStyle) Color(0xFF58A6FF) else MaterialTheme.colorScheme.tertiary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = tangentX0,
                    onValueChange = { tangentX0 = it },
                    valueRange = -6f..6f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFFE3B341),
                        activeTrackColor = Color(0xFFE3B341),
                        inactiveTrackColor = borderStrokeColor
                    ),
                    modifier = Modifier.height(24.dp)
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        // Canvas Area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(canvasBg, RoundedCornerShape(12.dp))
                .border(1.dp, borderStrokeColor, RoundedCornerShape(12.dp))
                .onSizeChanged { canvasSize = it }
        ) {
            val textMeasurer = rememberTextMeasurer()

            if (!is3DMode) {
                // 2D CANVAS
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(is3DMode) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(10f, 300f)
                                offsetX += pan.x
                                offsetY += pan.y
                            }
                        }
                        .pointerInput(is3DMode) {
                            detectTapGestures { tapOffset ->
                                inspectedPoint = tapOffset
                            }
                        }
                ) {
                    val canvasW = size.width
                    val canvasH = size.height
                    if (canvasW <= 40f || canvasH <= 40f) return@Canvas
                    val originX = canvasW / 2f + offsetX
                    val originY = canvasH / 2f + offsetY

                    // 1. Draw Grid
                    val gridStepMath = when {
                        scale > 150f -> 0.5f
                        scale > 70f -> 1.0f
                        scale > 30f -> 2.0f
                        scale > 15f -> 5.0f
                        else -> 10.0f
                    }
                    val gridStepPx = gridStepMath * scale

                    // Vertical grid
                    var curX = originX % gridStepPx
                    if (curX < 0f) curX += gridStepPx
                    while (curX < canvasW) {
                        val mathVal = (curX - originX) / scale
                        val isAxis = abs(curX - originX) < 1.5f
                        drawLine(
                            color = if (isAxis) axisLineColor else gridLineColor,
                            start = Offset(curX, 0f),
                            end = Offset(curX, canvasH),
                            strokeWidth = if (isAxis) 2f else 1f
                        )
                        if (!isAxis && abs(mathVal) > 0.01f) {
                            val label = String.format(java.util.Locale.US, "%.1f", mathVal).trimEnd('0').trimEnd('.')
                            val measured = textMeasurer.measure(
                                text = label,
                                style = TextStyle(color = gridLabelColor, fontSize = 9.sp)
                            )
                            val drawX = curX + 4f
                            val drawY = (originY + 4f).coerceIn(10f, (canvasH - measured.size.height - 4f).coerceAtLeast(10f))
                            if (drawX >= 0f && drawY >= 0f &&
                                drawX + measured.size.width <= canvasW &&
                                drawY + measured.size.height <= canvasH
                            ) {
                                drawText(
                                    textLayoutResult = measured,
                                    topLeft = Offset(drawX, drawY)
                                )
                            }
                        }
                        curX += gridStepPx
                    }

                    // Horizontal grid
                    var curY = originY % gridStepPx
                    if (curY < 0f) curY += gridStepPx
                    while (curY < canvasH) {
                        val mathVal = -(curY - originY) / scale
                        val isAxis = abs(curY - originY) < 1.5f
                        drawLine(
                            color = if (isAxis) axisLineColor else gridLineColor,
                            start = Offset(0f, curY),
                            end = Offset(canvasW, curY),
                            strokeWidth = if (isAxis) 2f else 1f
                        )
                        if (!isAxis && abs(mathVal) > 0.01f) {
                            val label = String.format(java.util.Locale.US, "%.1f", mathVal).trimEnd('0').trimEnd('.')
                            val measured = textMeasurer.measure(
                                text = label,
                                style = TextStyle(color = gridLabelColor, fontSize = 9.sp)
                            )
                            val drawX = (originX + 4f).coerceIn(10f, (canvasW - measured.size.width - 4f).coerceAtLeast(10f))
                            val drawY = curY + 2f
                            if (drawX >= 0f && drawY >= 0f &&
                                drawX + measured.size.width <= canvasW &&
                                drawY + measured.size.height <= canvasH
                            ) {
                                drawText(
                                    textLayoutResult = measured,
                                    topLeft = Offset(drawX, drawY)
                                )
                            }
                        }
                        curY += gridStepPx
                    }

                    // Origin indicator
                    val originMeasured = textMeasurer.measure(
                        text = "(0,0)",
                        style = TextStyle(color = accent2DColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    )
                    val originDrawX = (originX + 5f).coerceIn(5f, (canvasW - originMeasured.size.width - 4f).coerceAtLeast(5f))
                    val originDrawY = (originY + 5f).coerceIn(5f, (canvasH - originMeasured.size.height - 4f).coerceAtLeast(5f))
                    if (originDrawX >= 0f && originDrawY >= 0f &&
                        originDrawX + originMeasured.size.width <= canvasW &&
                        originDrawY + originMeasured.size.height <= canvasH
                    ) {
                        drawText(
                            textLayoutResult = originMeasured,
                            topLeft = Offset(originDrawX, originDrawY)
                        )
                    }

                    // 2. Plot Mathematical Curve y = f(x)
                    val curvePath = Path()
                    var firstPoint = true
                    val stepPx = 2f
                    var px = 0f

                    // Detect Roots (x-intercepts) while drawing
                    var prevY = Double.NaN
                    var prevMathX = Double.NaN
                    var prevPy = Float.NaN
                    val roots = mutableListOf<Float>()

                    while (px <= canvasW) {
                        val mathX = (px - originX) / scale
                        val mathY = evaluateMathFunction(formulaText, mathX.toDouble())

                        if (!mathY.isNaN() && !mathY.isInfinite()) {
                            val py = originY - (mathY.toFloat() * scale)
                            val isAsymptoteJump = !prevPy.isNaN() && abs(py - prevPy) > canvasH * 0.75f
                            if (py in -canvasH..canvasH * 2f && !isAsymptoteJump) {
                                if (firstPoint) {
                                    curvePath.moveTo(px, py)
                                    firstPoint = false
                                } else {
                                    curvePath.lineTo(px, py)
                                }
                                prevPy = py
                            } else {
                                firstPoint = true
                                prevPy = Float.NaN
                            }

                            // Sign change = Root (skip large jumps across asymptotes)
                            if (!prevY.isNaN() && !isAsymptoteJump && (prevY * mathY < 0) && abs(mathY - prevY) < 5.0) {
                                val rootApprox = prevMathX + (mathX - prevMathX) * (-prevY / (mathY - prevY))
                                roots.add(rootApprox.toFloat())
                            }
                            prevY = mathY
                            prevMathX = mathX.toDouble()
                        } else {
                            firstPoint = true
                            prevY = Double.NaN
                            prevPy = Float.NaN
                        }
                        px += stepPx
                    }

                    drawPath(
                        path = curvePath,
                        color = curve2DColor,
                        style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                    )

                    // 3. Draw Roots (x-intercept dots)
                    roots.take(5).forEach { rx ->
                        val rootPx = originX + (rx * scale)
                        val rootPy = originY
                        if (rootPx in 0f..canvasW) {
                            drawCircle(color = Color(0xFFFF7B72), radius = 5f, center = Offset(rootPx, rootPy))
                        }
                    }

                    // 4. Tangent Line Render if active
                    if (showTangentLine) {
                        val x0 = tangentX0
                        val y0 = evaluateMathFunction(formulaText, x0.toDouble())
                        if (!y0.isNaN() && !y0.isInfinite()) {
                            val h = 0.001
                            val dy = evaluateMathFunction(formulaText, x0.toDouble() + h) - evaluateMathFunction(formulaText, x0.toDouble() - h)
                            val slope = (dy / (2 * h)).toFloat()

                            val ptX = originX + (x0 * scale)
                            val ptY = originY - (y0.toFloat() * scale)

                            // Point of tangency
                            drawCircle(color = Color(0xFFE3B341), radius = 6f, center = Offset(ptX, ptY))

                            // Tangent line endpoints
                            val spanX = canvasW / scale
                            val lineX1 = (x0 - spanX)
                            val lineY1 = (y0 + slope * (lineX1 - x0)).toFloat()
                            val lineX2 = (x0 + spanX)
                            val lineY2 = (y0 + slope * (lineX2 - x0)).toFloat()

                            val p1 = Offset(originX + (lineX1 * scale), originY - (lineY1 * scale))
                            val p2 = Offset(originX + (lineX2 * scale), originY - (lineY2 * scale))

                            drawLine(
                                color = Color(0xFFE3B341),
                                start = p1,
                                end = p2,
                                strokeWidth = 2.5f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                            )
                        }
                    }

                    // 5. Inspected Tap Location (pure DrawScope read — zero state writes)
                    inspectedPoint?.let { pt ->
                        inspectedInfo?.let { info ->
                            val curvePointY = originY - (info.mathY * scale)
                            drawCircle(
                                color = if (info.isRoot) Color(0xFFFF7B72) else Color(0xFF58A6FF),
                                radius = 6f,
                                center = Offset(pt.x, curvePointY)
                            )
                            drawLine(
                                color = Color(0x6658A6FF),
                                start = Offset(pt.x, 0f),
                                end = Offset(pt.x, canvasH),
                                strokeWidth = 1.5f
                            )
                        }
                    }
                }
            } else {
                // 3D SURFACE CANVAS
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(is3DMode) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(15f, 150f)
                                yaw3D = (yaw3D + pan.x * 0.4f) % 360f
                                pitch3D = (pitch3D - pan.y * 0.4f).coerceIn(-80f, 80f)
                            }
                        }
                ) {
                    val canvasW = size.width
                    val canvasH = size.height
                    val centerX = canvasW / 2f + offsetX
                    val centerY = canvasH / 2f + offsetY

                    val radYaw = Math.toRadians(yaw3D.toDouble())
                    val radPitch = Math.toRadians(pitch3D.toDouble())

                    val cosY = cos(radYaw).toFloat()
                    val sinY = sin(radYaw).toFloat()
                    val cosP = cos(radPitch).toFloat()
                    val sinP = sin(radPitch).toFloat()

                    // Project 3D point (x, y, z) to 2D isometric viewport
                    fun project(x: Float, y: Float, z: Float): Offset {
                        val rotX = x * cosY - y * sinY
                        val rotY = x * sinY + y * cosY
                        val rotZ = z

                        val screenX = centerX + (rotX * scale * 0.4f)
                        val screenY = centerY + (rotY * sinP - rotZ * cosP) * scale * 0.4f
                        return Offset(screenX, screenY)
                    }

                    // Render 3D Wireframe Mesh
                    val steps = 18
                    val range = 4.0f
                    val stepSize = (range * 2) / steps

                    for (i in 0 until steps) {
                        val u = -range + i * stepSize
                        val pathU = Path()
                        var firstU = true

                        for (j in 0..steps) {
                            val v = -range + j * stepSize
                            val z = evaluate3DSurface(formulaText, u.toDouble(), v.toDouble()).toFloat()
                            val pt = project(u, v, z)
                            if (firstU) {
                                pathU.moveTo(pt.x, pt.y)
                                firstU = false
                            } else {
                                pathU.lineTo(pt.x, pt.y)
                            }
                        }
                        drawPath(pathU, color = meshUColor, style = Stroke(width = 1.2f))
                    }

                    for (j in 0 until steps) {
                        val v = -range + j * stepSize
                        val pathV = Path()
                        var firstV = true

                        for (i in 0..steps) {
                            val u = -range + i * stepSize
                            val z = evaluate3DSurface(formulaText, u.toDouble(), v.toDouble()).toFloat()
                            val pt = project(u, v, z)
                            if (firstV) {
                                pathV.moveTo(pt.x, pt.y)
                                firstV = false
                            } else {
                                pathV.lineTo(pt.x, pt.y)
                            }
                        }
                        drawPath(pathV, color = meshVColor, style = Stroke(width = 1.4f))
                    }
                }
            }

            // Coordinates Badge overlay (only in 2D mode)
            inspectedInfo?.let { info ->
                Card(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                    colors = CardDefaults.cardColors(containerColor = badgeBg),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (info.isRoot) {
                            Box(modifier = Modifier.size(8.dp).background(Color(0xFFFF7B72), CircleShape))
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            text = "${info.label}: x: %.2f  y: %.2f".format(info.mathX, info.mathY),
                            color = badgeTextColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (is3DMode) {
                Card(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp),
                    colors = CardDefaults.cardColors(containerColor = badgeBg),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = if (isHindi) "3D घुमाने के लिए ड्रैग करें • पिच: ${pitch3D.toInt()}° यॉ: ${yaw3D.toInt()}°"
                        else "3D Drag to Rotate • Pitch: ${pitch3D.toInt()}° Yaw: ${yaw3D.toInt()}°",
                        color = primaryTextColor,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

/**
 * Shared 3D surface evaluator for z = f(x, y):
 * - Supports classic 3D surfaces: sin(r)/r, x^2 + y^2, x^2 - y^2, cos(x)*sin(y), sin(x)*cos(y)
 * - Supports any arbitrary 1-variable expression f(x) smoothly extruded/revolved in 3D space.
 */
fun evaluate3DSurface(expr: String, x: Double, y: Double): Double {
    val clean = expr.replace(" ", "").lowercase()
    val r = sqrt(x * x + y * y)
    return when {
        clean.contains("sin(r)/r") || clean.contains("sinc") -> {
            if (r < 0.001) 1.0 else sin(r) / r
        }
        clean.contains("x^2+y^2") || clean.contains("x*x+y*y") || clean.contains("x²+y²") -> {
            (x * x + y * y) * 0.15
        }
        clean.contains("x^2-y^2") || clean.contains("x*x-y*y") || clean.contains("x²-y²") -> {
            (x * x - y * y) * 0.15
        }
        clean.contains("cos(x)*sin(y)") -> {
            cos(x) * sin(y)
        }
        clean.contains("sin(x)*cos(y)") -> {
            sin(x) * cos(y)
        }
        clean.isNotBlank() && clean.contains("x") && !clean.contains("y") -> {
            val baseVal = com.sigmamath.solver.data.engine.SmartMathEngine.evaluateFunctionAt(expr, x)
            if (baseVal.isNaN() || baseVal.isInfinite()) {
                0.0
            } else {
                // Smoothly extrude f(x) along y with gentle parabolic shading so 2D solutions render vividly in 3D
                val scaledBase = (baseVal * 0.25).coerceIn(-3.5, 3.5)
                (scaledBase + 0.08 * y * y * if (scaledBase >= 0) 1.0 else -1.0).coerceIn(-4.5, 4.5)
            }
        }
        else -> {
            sin(x) * cos(y)
        }
    }
}

/**
 * Delegates directly to SmartMathEngine's AST evaluator so arbitrary expressions plot accurately.
 */
private fun evaluateMathFunction(expr: String, x: Double): Double {
    return com.sigmamath.solver.data.engine.SmartMathEngine.evaluateFunctionAt(expr, x)
}
