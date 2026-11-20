package com.sigmamath.solver.lens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.lerp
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
import java.util.Locale
import kotlin.math.*

private data class InspectedGraphPoint(
    val mathX: Float,
    val mathY: Float,
    val label: String,
    val isRoot: Boolean,
    val polarR: Float? = null,
    val polarThetaDeg: Float? = null
)

/**
 * Modern Interactive 2D/3D Graphing Engine:
 * - 2D Explicit Cartesian `y = f(x)` with automatic Roots, Asymptote breaks, and Tangent `dy/dx` slider.
 * - 2D Implicit Equations `F(x, y) = 0` (e.g. `x^2 + y^2 = 25`, `x^2/9 + y^2/4 = 1`) via Marching Squares.
 * - 2D Polar Curves `r = f(theta)` (e.g. `r = 2 + 2*cos(theta)`, `r = 3*sin(3*theta)`) with polar grid rings.
 * - 3D Wireframe Surface View `z = f(x, y)` powered by genuine 2-variable AST evaluation, elevation shading & 3D axes.
 */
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

    // Pre-compile AST once per formula edit (zero per-frame string parsing)
    val compiled2D = remember(formulaText) { MathGraphEngineCore.compile2DGraph(formulaText) }
    val compiled3D = remember(formulaText) { MathGraphEngineCore.compile3DSurface(formulaText) }

    // Theme-aware palette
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
    val curve2DColor = when (compiled2D.mode) {
        Graph2DMode.IMPLICIT_FXY_ZERO -> if (darkSurfaceStyle) Color(0xFF38BDF8) else Color(0xFF0284C7)
        Graph2DMode.POLAR_R_THETA -> if (darkSurfaceStyle) Color(0xFFF472B6) else Color(0xFFDB2777)
        else -> if (darkSurfaceStyle) Color(0xFF2EA043) else MaterialTheme.colorScheme.primary
    }
    val accent2DColor = if (darkSurfaceStyle) Color(0xFF1F6FEB) else MaterialTheme.colorScheme.primary
    val accent3DColor = if (darkSurfaceStyle) Color(0xFF8957E5) else MaterialTheme.colorScheme.tertiary
    val badgeBg = if (darkSurfaceStyle) Color(0xEE161B22) else MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
    val badgeTextColor = if (darkSurfaceStyle) Color(0xFF79C0FF) else MaterialTheme.colorScheme.primary

    // Clear stale tap inspection whenever mode or formula changes
    LaunchedEffect(is3DMode, formulaText) {
        inspectedPoint = null
    }

    // Polar samples cached per formula
    val polarSamples = remember(compiled2D) {
        if (compiled2D.mode == Graph2DMode.POLAR_R_THETA) {
            MathGraphEngineCore.samplePolarPoints(compiled2D, steps = 540)
        } else {
            emptyList()
        }
    }

    val inspectedInfo by remember(is3DMode, compiled2D, polarSamples, isHindi, offsetX, offsetY, scale, canvasSize) {
        derivedStateOf {
            val pt = inspectedPoint
            if (is3DMode || pt == null || canvasSize.width <= 40 || canvasSize.height <= 40) {
                null
            } else {
                val originX = canvasSize.width / 2f + offsetX
                val originY = canvasSize.height / 2f + offsetY
                val mathX = (pt.x - originX) / scale
                val mathYTap = -(pt.y - originY) / scale

                when (compiled2D.mode) {
                    Graph2DMode.EXPLICIT_Y_FX -> {
                        val evaluatedY = MathGraphEngineCore.evaluateExplicit(compiled2D, mathX.toDouble())
                        if (!evaluatedY.isNaN() && !evaluatedY.isInfinite()) {
                            val isRoot = abs(evaluatedY) < 0.05
                            InspectedGraphPoint(
                                mathX = mathX,
                                mathY = evaluatedY.toFloat(),
                                label = if (isRoot) (if (isHindi) "शून्यक" else "Root") else (if (isHindi) "बिंदु" else "Point"),
                                isRoot = isRoot
                            )
                        } else null
                    }
                    Graph2DMode.POLAR_R_THETA -> {
                        var bestDist = Double.POSITIVE_INFINITY
                        var bestX = 0.0
                        var bestY = 0.0
                        for (sample in polarSamples) {
                            if (sample == null) continue
                            val d = hypot(sample.first - mathX, sample.second - mathYTap)
                            if (d < bestDist) {
                                bestDist = d
                                bestX = sample.first
                                bestY = sample.second
                            }
                        }
                        if (bestDist.isFinite()) {
                            val rVal = hypot(bestX, bestY).toFloat()
                            val deg = Math.toDegrees(atan2(bestY, bestX)).toFloat().let { if (it < 0f) it + 360f else it }
                            InspectedGraphPoint(
                                mathX = bestX.toFloat(),
                                mathY = bestY.toFloat(),
                                label = if (isHindi) "ध्रुवीय" else "Polar",
                                isRoot = false,
                                polarR = rVal,
                                polarThetaDeg = deg
                            )
                        } else null
                    }
                    Graph2DMode.IMPLICIT_FXY_ZERO -> {
                        // Snap tapped point toward zero contour via 4 Newton-gradient refinement steps
                        var cx = mathX.toDouble()
                        var cy = mathYTap.toDouble()
                        val eps = 1e-4
                        repeat(6) {
                            val f = MathGraphEngineCore.evaluateImplicit(compiled2D, cx, cy)
                            if (f.isNaN() || abs(f) < 1e-5) return@repeat
                            val dfdx = (MathGraphEngineCore.evaluateImplicit(compiled2D, cx + eps, cy) - f) / eps
                            val dfdy = (MathGraphEngineCore.evaluateImplicit(compiled2D, cx, cy + eps) - f) / eps
                            val gradSq = dfdx * dfdx + dfdy * dfdy
                            if (gradSq > 1e-10) {
                                cx -= (f * dfdx / gradSq).coerceIn(-1.5, 1.5)
                                cy -= (f * dfdy / gradSq).coerceIn(-1.5, 1.5)
                            }
                        }
                        if (!cx.isNaN() && !cy.isNaN()) {
                            InspectedGraphPoint(
                                mathX = cx.toFloat(),
                                mathY = cy.toFloat(),
                                label = if (isHindi) "वक्र बिंदु" else "Curve",
                                isRoot = abs(cy) < 0.06
                            )
                        } else null
                    }
                    Graph2DMode.INVALID -> null
                }
            }
        }
    }

    // Tangent Line / Derivative Controls (only for Explicit y=f(x))
    var showTangentLine by remember { mutableStateOf(false) }
    var tangentX0 by remember { mutableFloatStateOf(1.0f) }

    // 3D Surface Rotation Controls
    var pitch3D by remember { mutableFloatStateOf(35f) } // degrees
    var yaw3D by remember { mutableFloatStateOf(45f) }

    val preset2DFormulas = remember {
        listOf(
            "x^2 - 4" to "x² − 4",
            "x^2 + y^2 = 25" to "⭕ x²+y²=25",
            "x^2/9 + y^2/4 = 1" to "🥚 Ellipse",
            "r = 2 + 2*cos(theta)" to "♥ Cardioid",
            "r = 3*sin(3*theta)" to "✿ Rose",
            "x^2 - y^2 = 4" to "x²−y²=4",
            "sin(x)" to "sin(x)",
            "1/x" to "1/x"
        )
    }

    val preset3DSurfaces = remember {
        listOf(
            "sin(r)/r" to "sin(r)/r",
            "x*y" to "x·y",
            "sin(x) + cos(y)" to "sin(x)+cos(y)",
            "x^2 + 2*y" to "x²+2y",
            "x^2 + y^2" to "x²+y²",
            "x^2 - y^2" to "x²−y²",
            "cos(x)*sin(y)" to "cos(x)sin(y)"
        )
    }

    val modeTagLabel = when {
        is3DMode -> if (compiled3D.isValid) "3D z = f(x, y)" else (if (isHindi) "अमान्य 3D सूत्र" else "Invalid 3D Formula")
        compiled2D.mode == Graph2DMode.IMPLICIT_FXY_ZERO -> if (isHindi) "अस्पष्ट F(x,y)=0" else "Implicit F(x,y)=0"
        compiled2D.mode == Graph2DMode.POLAR_R_THETA -> if (isHindi) "ध्रुवीय r(θ)" else "Polar r(θ)"
        compiled2D.mode == Graph2DMode.EXPLICIT_Y_FX -> "y = f(x)"
        else -> if (isHindi) "सूत्र जाँचें" else "Check Syntax"
    }
    val modeTagColor = when {
        (is3DMode && !compiled3D.isValid) || (!is3DMode && compiled2D.mode == Graph2DMode.INVALID) -> Color(0xFFEF4444)
        is3DMode -> accent3DColor
        else -> curve2DColor
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(rootBg)
            .padding(8.dp)
    ) {
        // Mode Selector (2D Cartesian/Implicit/Polar vs 3D Surface)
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
                        .heightIn(min = 34.dp)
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
                        .heightIn(min = 34.dp)
                        .testTag("graph_explorer_3d_chip")
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!is3DMode && compiled2D.mode == Graph2DMode.EXPLICIT_Y_FX) {
                    FilledIconToggleButton(
                        checked = showTangentLine,
                        onCheckedChange = { showTangentLine = it },
                        modifier = Modifier.size(36.dp),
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
                        .size(36.dp)
                        .background(controlBg, RoundedCornerShape(8.dp))
                ) {
                    Icon(Icons.Default.CenterFocusStrong, contentDescription = if (isHindi) "केंद्र पर लाएँ" else "Reset Center", tint = accent2DColor, modifier = Modifier.size(18.dp))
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
                label = {
                    Text(
                        text = if (is3DMode) {
                            if (isHindi) "z = f(x, y) उदा. x*y, sin(x)+cos(y)" else "z = f(x, y) e.g. x*y, sin(x)+cos(y)"
                        } else {
                            if (isHindi) "y=f(x), x²+y²=25, या r=2+2cos(theta)" else "y=f(x), x²+y²=25, or r=2+2cos(theta)"
                        },
                        color = mutedTextColor,
                        fontSize = 10.sp
                    )
                },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("graph_formula_input"),
                textStyle = TextStyle(color = primaryTextColor, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = modeTagColor,
                    unfocusedBorderColor = borderStrokeColor,
                    focusedTextColor = primaryTextColor,
                    unfocusedTextColor = primaryTextColor
                ),
                trailingIcon = {
                    if (formulaText.isNotEmpty()) {
                        IconButton(onClick = { formulaText = "" }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear", tint = mutedTextColor, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            )

            Spacer(Modifier.width(6.dp))

            IconButton(
                onClick = { scale = (scale * 1.25f).coerceIn(10f, 300f) },
                modifier = Modifier
                    .size(38.dp)
                    .background(controlBg, RoundedCornerShape(8.dp))
            ) {
                Icon(Icons.Default.Add, contentDescription = "Zoom In", tint = primaryTextColor, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(4.dp))
            IconButton(
                onClick = { scale = (scale / 1.25f).coerceIn(10f, 300f) },
                modifier = Modifier
                    .size(38.dp)
                    .background(controlBg, RoundedCornerShape(8.dp))
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Zoom Out", tint = primaryTextColor, modifier = Modifier.size(18.dp))
            }
        }

        Spacer(Modifier.height(6.dp))

        // Scrollable Preset Chips (clean single-row ribbon so canvas gets maximum room)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val list = if (is3DMode) preset3DSurfaces else preset2DFormulas
            list.forEach { (formula, chipLabel) ->
                FilterChip(
                    selected = formulaText.trim().equals(formula, ignoreCase = true),
                    onClick = { formulaText = formula },
                    label = { Text(chipLabel, fontSize = 10.sp, fontWeight = FontWeight.SemiBold) },
                    modifier = Modifier.height(30.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = panelBg,
                        labelColor = primaryTextColor,
                        selectedContainerColor = if (is3DMode) accent3DColor else accent2DColor,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }

        // Tangent Slider bar if active in 2D Explicit mode
        AnimatedVisibility(visible = !is3DMode && showTangentLine && compiled2D.mode == Graph2DMode.EXPLICIT_Y_FX) {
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
                    val y0 = MathGraphEngineCore.evaluateExplicit(compiled2D, tangentX0.toDouble())
                    val h = 0.001
                    val dy = MathGraphEngineCore.evaluateExplicit(compiled2D, tangentX0.toDouble() + h) -
                        MathGraphEngineCore.evaluateExplicit(compiled2D, tangentX0.toDouble() - h)
                    val slope = dy / (2 * h)

                    Text(
                        text = if (y0.isNaN() || y0.isInfinite()) "x₀ = %.2f".format(Locale.US, tangentX0)
                        else "x₀ = %.2f,  y₀ = %.2f".format(Locale.US, tangentX0, y0),
                        color = if (darkSurfaceStyle) Color(0xFFE3B341) else MaterialTheme.colorScheme.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (slope.isNaN() || slope.isInfinite()) "m (dy/dx) = ${if (isHindi) "अपरिभाषित" else "Undefined"}"
                        else "m (dy/dx) = %.2f".format(Locale.US, slope),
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

        Spacer(Modifier.height(6.dp))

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
                // 2D CANVAS (Explicit + Implicit Marching Squares + Polar r(theta))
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

                    // 1. Draw Grid (plus Polar concentric rings when in Polar mode)
                    val gridStepMath = when {
                        scale > 150f -> 0.5f
                        scale > 70f -> 1.0f
                        scale > 30f -> 2.0f
                        scale > 15f -> 5.0f
                        else -> 10.0f
                    }
                    val gridStepPx = gridStepMath * scale

                    if (compiled2D.mode == Graph2DMode.POLAR_R_THETA) {
                        val maxRadiusPx = hypot(canvasW, canvasH)
                        var rPx = gridStepPx
                        while (rPx < maxRadiusPx) {
                            drawCircle(
                                color = gridLineColor.copy(alpha = 0.85f),
                                radius = rPx,
                                center = Offset(originX, originY),
                                style = Stroke(width = 1f)
                            )
                            rPx += gridStepPx
                        }
                        for (deg in 0 until 360 step 30) {
                            val rad = Math.toRadians(deg.toDouble())
                            drawLine(
                                color = gridLineColor.copy(alpha = 0.65f),
                                start = Offset(originX, originY),
                                end = Offset(
                                    originX + (maxRadiusPx * cos(rad)).toFloat(),
                                    originY - (maxRadiusPx * sin(rad)).toFloat()
                                ),
                                strokeWidth = 1f
                            )
                        }
                    }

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
                            val label = String.format(Locale.US, "%.1f", mathVal).trimEnd('0').trimEnd('.')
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
                                drawText(textLayoutResult = measured, topLeft = Offset(drawX, drawY))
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
                            val label = String.format(Locale.US, "%.1f", mathVal).trimEnd('0').trimEnd('.')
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
                                drawText(textLayoutResult = measured, topLeft = Offset(drawX, drawY))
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
                        drawText(textLayoutResult = originMeasured, topLeft = Offset(originDrawX, originDrawY))
                    }

                    // 2. Render Curve based on detected 2D Mode
                    when (compiled2D.mode) {
                        Graph2DMode.EXPLICIT_Y_FX -> {
                            val curvePath = Path()
                            var firstPoint = true
                            val stepPx = 2f
                            var px = 0f
                            var prevY = Double.NaN
                            var prevMathX = Double.NaN
                            var prevPy = Float.NaN
                            val roots = mutableListOf<Float>()

                            while (px <= canvasW) {
                                val mathX = (px - originX) / scale
                                val mathY = MathGraphEngineCore.evaluateExplicit(compiled2D, mathX.toDouble())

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

                            roots.take(6).forEach { rx ->
                                val rootPx = originX + (rx * scale)
                                val rootPy = originY
                                if (rootPx in 0f..canvasW && rootPy in 0f..canvasH) {
                                    drawCircle(color = Color(0xFFFF7B72), radius = 5f, center = Offset(rootPx, rootPy))
                                }
                            }

                            if (showTangentLine) {
                                val x0 = tangentX0
                                val y0 = MathGraphEngineCore.evaluateExplicit(compiled2D, x0.toDouble())
                                if (!y0.isNaN() && !y0.isInfinite()) {
                                    val h = 0.001
                                    val dy = MathGraphEngineCore.evaluateExplicit(compiled2D, x0.toDouble() + h) -
                                        MathGraphEngineCore.evaluateExplicit(compiled2D, x0.toDouble() - h)
                                    val slope = (dy / (2 * h)).toFloat()

                                    val ptX = originX + (x0 * scale)
                                    val ptY = originY - (y0.toFloat() * scale)
                                    drawCircle(color = Color(0xFFE3B341), radius = 6f, center = Offset(ptX, ptY))

                                    val spanX = canvasW / scale
                                    val lineX1 = x0 - spanX
                                    val lineY1 = (y0 + slope * (lineX1 - x0)).toFloat()
                                    val lineX2 = x0 + spanX
                                    val lineY2 = (y0 + slope * (lineX2 - x0)).toFloat()
                                    drawLine(
                                        color = Color(0xFFE3B341),
                                        start = Offset(originX + (lineX1 * scale), originY - (lineY1 * scale)),
                                        end = Offset(originX + (lineX2 * scale), originY - (lineY2 * scale)),
                                        strokeWidth = 2.5f,
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                                    )
                                }
                            }
                        }

                        Graph2DMode.IMPLICIT_FXY_ZERO -> {
                            val minMathX = (-originX / scale).toDouble()
                            val maxMathX = ((canvasW - originX) / scale).toDouble()
                            val minMathY = (-(canvasH - originY) / scale).toDouble()
                            val maxMathY = (originY / scale).toDouble()

                            val segments = MathGraphEngineCore.extractImplicitSegments(
                                compiled = compiled2D,
                                minX = minMathX,
                                maxX = maxMathX,
                                minY = minMathY,
                                maxY = maxMathY,
                                gridCols = 68,
                                gridRows = 68
                            )
                            val implicitPath = Path()
                            for (seg in segments) {
                                val sx1 = originX + seg.x1 * scale
                                val sy1 = originY - seg.y1 * scale
                                val sx2 = originX + seg.x2 * scale
                                val sy2 = originY - seg.y2 * scale
                                implicitPath.moveTo(sx1, sy1)
                                implicitPath.lineTo(sx2, sy2)
                            }
                            drawPath(
                                path = implicitPath,
                                color = curve2DColor,
                                style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                            )
                        }

                        Graph2DMode.POLAR_R_THETA -> {
                            val polarPath = Path()
                            var started = false
                            var prevPx = Float.NaN
                            var prevPy = Float.NaN
                            for (sample in polarSamples) {
                                if (sample == null) {
                                    started = false
                                    prevPx = Float.NaN
                                    prevPy = Float.NaN
                                    continue
                                }
                                val sx = originX + (sample.first.toFloat() * scale)
                                val sy = originY - (sample.second.toFloat() * scale)
                                val isJump = !prevPx.isNaN() && hypot(sx - prevPx, sy - prevPy) > maxOf(canvasW, canvasH) * 0.65f
                                if (!isJump && sx in -canvasW..canvasW * 2f && sy in -canvasH..canvasH * 2f) {
                                    if (!started) {
                                        polarPath.moveTo(sx, sy)
                                        started = true
                                    } else {
                                        polarPath.lineTo(sx, sy)
                                    }
                                    prevPx = sx
                                    prevPy = sy
                                } else {
                                    started = false
                                    prevPx = Float.NaN
                                    prevPy = Float.NaN
                                }
                            }
                            drawPath(
                                path = polarPath,
                                color = curve2DColor,
                                style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                            )
                        }

                        Graph2DMode.INVALID -> Unit
                    }

                    // 3. Inspected Tap Marker
                    inspectedInfo?.let { info ->
                        val curvePx = originX + (info.mathX * scale)
                        val curvePy = originY - (info.mathY * scale)
                        if (compiled2D.mode == Graph2DMode.POLAR_R_THETA) {
                            drawLine(
                                color = curve2DColor.copy(alpha = 0.55f),
                                start = Offset(originX, originY),
                                end = Offset(curvePx, curvePy),
                                strokeWidth = 1.8f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                            )
                        } else {
                            drawLine(
                                color = Color(0x6658A6FF),
                                start = Offset(curvePx, 0f),
                                end = Offset(curvePx, canvasH),
                                strokeWidth = 1.2f
                            )
                        }
                        drawCircle(color = Color.White, radius = 7.5f, center = Offset(curvePx, curvePy))
                        drawCircle(
                            color = if (info.isRoot) Color(0xFFFF7B72) else curve2DColor,
                            radius = 5.5f,
                            center = Offset(curvePx, curvePy)
                        )
                    }
                }
            } else {
                // 3D SURFACE CANVAS (Real 2-variable AST evaluator + auto-scaled Z + elevation color gradient + 3D axes)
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

                    fun project(x: Float, y: Float, z: Float): Offset {
                        val rotX = x * cosY - y * sinY
                        val rotY = x * sinY + y * cosY
                        val screenX = centerX + (rotX * scale * 0.40f)
                        val screenY = centerY + (rotY * sinP - z * cosP) * scale * 0.40f
                        return Offset(screenX, screenY)
                    }

                    // Draw 3D Coordinate Axes (X, Y, Z)
                    val axisLen = 4.4f
                    val oPt = project(0f, 0f, 0f)
                    val xEnd = project(axisLen, 0f, 0f)
                    val yEnd = project(0f, axisLen, 0f)
                    val zEnd = project(0f, 0f, 3.2f)
                    drawLine(Color(0x88EF4444), oPt, xEnd, strokeWidth = 1.6f)
                    drawLine(Color(0x8822C55E), oPt, yEnd, strokeWidth = 1.6f)
                    drawLine(Color(0x883B82F6), oPt, zEnd, strokeWidth = 1.6f)

                    if (!compiled3D.isValid) return@Canvas

                    // Pre-sample grid once for fast elevation normalization & color mapping
                    val steps = 20
                    val range = 4.0f
                    val stepSize = (range * 2f) / steps
                    val gridN = steps + 1
                    val zValues = FloatArray(gridN * gridN) { Float.NaN }
                    var minZ = Float.POSITIVE_INFINITY
                    var maxZ = Float.NEGATIVE_INFINITY

                    for (i in 0..steps) {
                        val u = -range + i * stepSize
                        for (j in 0..steps) {
                            val v = -range + j * stepSize
                            val z = MathGraphEngineCore.evaluate3DCompiled(compiled3D, u.toDouble(), v.toDouble(), exact = false)
                            if (!z.isNaN() && !z.isInfinite()) {
                                val zf = z.toFloat()
                                zValues[i * gridN + j] = zf
                                if (zf < minZ) minZ = zf
                                if (zf > maxZ) maxZ = zf
                            }
                        }
                    }

                    if (!minZ.isFinite() || !maxZ.isFinite()) return@Canvas
                    val zSpan = (maxZ - minZ).coerceAtLeast(1e-3f)
                    val maxAbsZ = maxOf(abs(minZ), abs(maxZ)).coerceAtLeast(1f)
                    val zVisualScale = if (maxAbsZ > 3.5f) 3.2f / maxAbsZ else 1.0f

                    val lowColor = if (darkSurfaceStyle) Color(0xFF38BDF8) else Color(0xFF2563EB)
                    val midColor = if (darkSurfaceStyle) Color(0xFFA855F7) else Color(0xFF7C3AED)
                    val highColor = if (darkSurfaceStyle) Color(0xFFF59E0B) else Color(0xFFEA580C)

                    fun elevationColor(zVal: Float): Color {
                        val t = ((zVal - minZ) / zSpan).coerceIn(0f, 1f)
                        return if (t < 0.5f) lerp(lowColor, midColor, t * 2f) else lerp(midColor, highColor, (t - 0.5f) * 2f)
                    }

                    // Draw U-lines & V-lines with elevation color gradient
                    for (i in 0..steps) {
                        val u = -range + i * stepSize
                        for (j in 0 until steps) {
                            val z1 = zValues[i * gridN + j]
                            val z2 = zValues[i * gridN + (j + 1)]
                            if (z1.isNaN() || z2.isNaN()) continue
                            val v1 = -range + j * stepSize
                            val v2 = -range + (j + 1) * stepSize
                            val p1 = project(u, v1, z1 * zVisualScale)
                            val p2 = project(u, v2, z2 * zVisualScale)
                            drawLine(
                                color = elevationColor((z1 + z2) * 0.5f).copy(alpha = 0.72f),
                                start = p1,
                                end = p2,
                                strokeWidth = 1.4f
                            )
                        }
                    }

                    for (j in 0..steps) {
                        val v = -range + j * stepSize
                        for (i in 0 until steps) {
                            val z1 = zValues[i * gridN + j]
                            val z2 = zValues[(i + 1) * gridN + j]
                            if (z1.isNaN() || z2.isNaN()) continue
                            val u1 = -range + i * stepSize
                            val u2 = -range + (i + 1) * stepSize
                            val p1 = project(u1, v, z1 * zVisualScale)
                            val p2 = project(u2, v, z2 * zVisualScale)
                            drawLine(
                                color = elevationColor((z1 + z2) * 0.5f).copy(alpha = 0.88f),
                                start = p1,
                                end = p2,
                                strokeWidth = 1.5f
                            )
                        }
                    }
                }
            }

            // Top-Start Live Formula Mode Badge
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .testTag("graph_mode_status_badge"),
                color = badgeBg,
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, modeTagColor.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(7.dp).background(modeTagColor, CircleShape))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = modeTagLabel,
                        color = modeTagColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Invalid Formula Friendly Overlay Message (never silently plots a wrong surface!)
            if ((is3DMode && !compiled3D.isValid) || (!is3DMode && compiled2D.mode == Graph2DMode.INVALID)) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(16.dp),
                    color = badgeBg,
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x88EF4444))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(22.dp))
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (isHindi) {
                                if (is3DMode) "कृपया मान्य 3D समीकरण लिखें (जैसे x*y या sin(x)+cos(y))"
                                else "कृपया मान्य 2D समीकरण लिखें (जैसे x^2+y^2=25 या r=2+2*cos(theta))"
                            } else {
                                if (is3DMode) "Enter a valid 3D surface (e.g. x*y or sin(x)+cos(y))"
                                else "Enter a valid 2D equation (e.g. x^2+y^2=25 or r=2+2*cos(theta))"
                            },
                            color = primaryTextColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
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
                        val coordText = if (info.polarR != null && info.polarThetaDeg != null) {
                            "r: %.2f  θ: %.0f°  (%.2f, %.2f)".format(Locale.US, info.polarR, info.polarThetaDeg, info.mathX, info.mathY)
                        } else {
                            "${info.label}: x: %.2f  y: %.2f".format(Locale.US, info.mathX, info.mathY)
                        }
                        Text(
                            text = coordText,
                            color = badgeTextColor,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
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
                        text = if (isHindi) "3D घुमाने हेतु ड्रैग करें • पिच: ${pitch3D.toInt()}° यॉ: ${yaw3D.toInt()}°"
                        else "Drag to Rotate 3D • Pitch: ${pitch3D.toInt()}° Yaw: ${yaw3D.toInt()}°",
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
 * Shared 3D surface evaluator for `z = f(x, y)` powered by genuine recursive-descent AST evaluation.
 * Supports ANY arbitrary 2-variable expression (`x*y`, `sin(x) + cos(y)`, `x^2 + 2*y`, `sin(r)/r`,
 * `x^2 + y^2`, `x^2 - y^2`, `cos(x)*sin(y)`, `exp(-(x^2+y^2)/4)`, etc.) without silent fallback to `sin(x)*cos(y)`.
 */
fun evaluate3DSurface(expr: String, x: Double, y: Double): Double {
    val compiled = MathGraphEngineCore.compile3DSurface(expr)
    if (!compiled.isValid) return Double.NaN
    return MathGraphEngineCore.evaluate3DCompiled(compiled, x, y, exact = false)
}
