package com.sigmamath.solver.lens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sigmamath.solver.data.model.MathGraphData
import com.sigmamath.solver.ui.components.InspectedGraphPoint
import com.sigmamath.solver.ui.components.SigmaGraphCanvas
import com.sigmamath.solver.ui.theme.GraphDarkBadge
import com.sigmamath.solver.ui.theme.GraphDarkBadgeText
import com.sigmamath.solver.ui.theme.GraphDarkBorder
import com.sigmamath.solver.ui.theme.GraphDarkCanvas
import com.sigmamath.solver.ui.theme.GraphDarkGrid
import com.sigmamath.solver.ui.theme.GraphDarkLabel
import com.sigmamath.solver.ui.theme.GraphDarkMuted
import com.sigmamath.solver.ui.theme.GraphDarkPanel
import com.sigmamath.solver.ui.theme.GraphDarkRoot
import com.sigmamath.solver.ui.theme.GraphErrorRed
import com.sigmamath.solver.ui.theme.GraphExplicitGreen
import com.sigmamath.solver.ui.theme.GraphImplicitSkyLight
import com.sigmamath.solver.ui.theme.GraphPolarPinkLight
import com.sigmamath.solver.ui.theme.GraphSecondVioletDark
import com.sigmamath.solver.ui.theme.GraphSecondVioletLight
import com.sigmamath.solver.ui.theme.GraphTangentGold
import com.sigmamath.solver.ui.theme.OverlayRosePink
import com.sigmamath.solver.ui.theme.OverlaySky
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Unified Interactive 2D Graphing Engine used across the main Solver, MathGraphCard, and Floating Bubble.
 * - Explicit Cartesian `y = f(x)` with Roots, Vertex, Y-Intercept, Tangent `dy/dx`,
 *   2nd-Curve Comparison `g(x)` + automatic Intersections, and Definite Integral Area Shading `∫_a^b f(x)dx`.
 * - Implicit Equations `F(x, y) = 0` via Marching Squares + Polar Curves `r = f(theta)`.
 * - In `compactMode = true` (Floating Preview / Inline Card), shows a clean preview with an optional
 *   1-tap "मुख्य ऐप में बड़ा ग्राफ़ खोलें" action.
 */
@Composable
fun FloatingGraphEngine(
    initialFunction: String = "x^2 - 4",
    isHindi: Boolean = false,
    modifier: Modifier = Modifier,
    darkSurfaceStyle: Boolean = true,
    graphData: MathGraphData? = null,
    compactMode: Boolean = false,
    onOpenFullGraph: (() -> Unit)? = null
) {
    var formulaText by remember(initialFunction) { mutableStateOf(initialFunction) }
    var showSecondCurve by remember { mutableStateOf(false) }
    var secondFormulaText by remember { mutableStateOf("x + 2") }
    var showIntegralArea by remember { mutableStateOf(false) }
    var integralA by remember { mutableFloatStateOf(0f) }
    var integralB by remember { mutableFloatStateOf(2f) }
    var showTangentLine by remember { mutableStateOf(false) }
    var tangentX0 by remember { mutableFloatStateOf(1.0f) }

    val defaultScale = remember(graphData) {
        if (graphData != null) {
            val span = max(4.0, max(abs(graphData.domainMin), abs(graphData.domainMax)) + 1.0)
            (180f / span.toFloat()).coerceIn(20f, 65f)
        } else {
            45f
        }
    }
    var scale by remember(defaultScale) { mutableFloatStateOf(defaultScale) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var inspectedPoint by remember { mutableStateOf<Offset?>(null) }

    val compiled2D = remember(formulaText) { MathGraphEngineCore.compile2DGraph(formulaText) }
    val secondCompiled2D = remember(showSecondCurve, secondFormulaText) {
        if (showSecondCurve && secondFormulaText.isNotBlank()) {
            MathGraphEngineCore.compile2DGraph(secondFormulaText)
        } else {
            null
        }
    }

    val intersections = remember(compiled2D, secondCompiled2D, offsetX, scale, canvasSize) {
        if (secondCompiled2D != null && compiled2D.mode == Graph2DMode.EXPLICIT_Y_FX && secondCompiled2D.mode == Graph2DMode.EXPLICIT_Y_FX) {
            val halfSpan = if (canvasSize.width > 40) (canvasSize.width / (2f * scale)).toDouble() + 2.0 else 10.0
            val centerMathX = (-offsetX / scale).toDouble()
            MathGraphEngineCore.findIntersections(
                f = compiled2D,
                g = secondCompiled2D,
                minX = centerMathX - halfSpan,
                maxX = centerMathX + halfSpan
            )
        } else {
            emptyList()
        }
    }

    val integralValue = remember(compiled2D, showIntegralArea, integralA, integralB) {
        if (showIntegralArea && compiled2D.mode == Graph2DMode.EXPLICIT_Y_FX) {
            MathGraphEngineCore.computeDefiniteIntegral(
                f = compiled2D,
                a = min(integralA, integralB).toDouble(),
                b = max(integralA, integralB).toDouble()
            )
        } else {
            Double.NaN
        }
    }

    val polarSamples = remember(compiled2D) {
        if (compiled2D.mode == Graph2DMode.POLAR_R_THETA) {
            MathGraphEngineCore.samplePolarPoints(compiled2D, steps = 540)
        } else {
            emptyList()
        }
    }

    LaunchedEffect(formulaText) { inspectedPoint = null }

    // Theme-aware palette
    val cs = MaterialTheme.colorScheme
    val rootBg = if (darkSurfaceStyle) GraphDarkRoot else cs.surface
    val canvasBg = if (darkSurfaceStyle) GraphDarkCanvas else cs.surfaceVariant.copy(alpha = 0.35f)
    val panelBg = if (darkSurfaceStyle) GraphDarkPanel else cs.surfaceVariant.copy(alpha = 0.65f)
    val borderStrokeColor = if (darkSurfaceStyle) GraphDarkBorder else cs.outlineVariant
    val primaryTextColor = if (darkSurfaceStyle) Color.White else cs.onSurface
    val mutedTextColor = if (darkSurfaceStyle) GraphDarkMuted else cs.onSurfaceVariant
    val gridLineColor = if (darkSurfaceStyle) GraphDarkGrid else cs.outlineVariant.copy(alpha = 0.45f)
    val axisLineColor = if (darkSurfaceStyle) GraphDarkMuted else cs.onSurfaceVariant.copy(alpha = 0.85f)
    val gridLabelColor = if (darkSurfaceStyle) GraphDarkLabel else cs.onSurfaceVariant.copy(alpha = 0.75f)
    val curve2DColor = when (compiled2D.mode) {
        Graph2DMode.IMPLICIT_FXY_ZERO -> if (darkSurfaceStyle) OverlaySky else GraphImplicitSkyLight
        Graph2DMode.POLAR_R_THETA -> if (darkSurfaceStyle) OverlayRosePink else GraphPolarPinkLight
        else -> if (darkSurfaceStyle) GraphExplicitGreen else cs.primary
    }
    val secondCurveColor = if (darkSurfaceStyle) GraphSecondVioletDark else GraphSecondVioletLight
    val integralFillColor = curve2DColor.copy(alpha = 0.22f)
    val badgeBg = if (darkSurfaceStyle) GraphDarkBadge else cs.surface.copy(alpha = 0.94f)
    val badgeTextColor = if (darkSurfaceStyle) GraphDarkBadgeText else cs.primary

    val inspectedInfo by remember(compiled2D, polarSamples, isHindi, offsetX, offsetY, scale, canvasSize) {
        derivedStateOf {
            val pt = inspectedPoint
            if (pt == null || canvasSize.width <= 40 || canvasSize.height <= 40) null
            else {
                val originX = canvasSize.width / 2f + offsetX
                val originY = canvasSize.height / 2f + offsetY
                val mathX = (pt.x - originX) / scale
                val mathYTap = -(pt.y - originY) / scale
                when (compiled2D.mode) {
                    Graph2DMode.EXPLICIT_Y_FX -> {
                        val y = MathGraphEngineCore.evaluateExplicit(compiled2D, mathX.toDouble())
                        if (y.isFinite()) {
                            val isRoot = abs(y) < 0.05
                            InspectedGraphPoint(
                                mathX = mathX,
                                mathY = y.toFloat(),
                                label = if (isRoot) (if (isHindi) "शून्यक" else "Root") else (if (isHindi) "बिंदु" else "Point"),
                                isRoot = isRoot
                            )
                        } else null
                    }
                    Graph2DMode.POLAR_R_THETA -> {
                        val best = polarSamples.filterNotNull().minByOrNull { hypot(it.first - mathX, it.second - mathYTap) }
                        best?.let { (bx, by) ->
                            val deg = Math.toDegrees(atan2(by, bx)).toFloat().let { if (it < 0f) it + 360f else it }
                            InspectedGraphPoint(
                                mathX = bx.toFloat(),
                                mathY = by.toFloat(),
                                label = if (isHindi) "ध्रुवीय" else "Polar",
                                isRoot = false,
                                polarR = hypot(bx, by).toFloat(),
                                polarThetaDeg = deg
                            )
                        }
                    }
                    Graph2DMode.IMPLICIT_FXY_ZERO -> {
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
                        if (cx.isFinite() && cy.isFinite()) {
                            InspectedGraphPoint(cx.toFloat(), cy.toFloat(), if (isHindi) "वक्र" else "Curve", abs(cy) < 0.06)
                        } else null
                    }
                    Graph2DMode.INVALID -> null
                }
            }
        }
    }

    val preset2DFormulas = remember {
        listOf(
            "x^2 - 4" to "x² − 4",
            "x^2 + y^2 = 25" to "x²+y²=25",
            "sin(x)" to "sin(x)",
            "r = 2 + 2*cos(theta)" to "Cardioid"
        )
    }

    val modeTagLabel = when (compiled2D.mode) {
        Graph2DMode.IMPLICIT_FXY_ZERO -> if (isHindi) "अस्पष्ट F(x,y)=0" else "Implicit"
        Graph2DMode.POLAR_R_THETA -> if (isHindi) "ध्रुवीय r(θ)" else "Polar r(θ)"
        Graph2DMode.EXPLICIT_Y_FX -> "y = f(x)"
        Graph2DMode.INVALID -> if (isHindi) "सूत्र जाँचें" else "Check Syntax"
    }
    val modeTagColor = if (compiled2D.mode == Graph2DMode.INVALID) GraphErrorRed else curve2DColor

    Column(
        modifier = modifier
            .background(rootBg)
            .padding(if (compactMode) 0.dp else 8.dp)
    ) {
        // Control Bar (48dp accessible touch targets)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = panelBg,
                border = BorderStroke(1.dp, modeTagColor.copy(alpha = 0.45f)),
                modifier = Modifier.testTag("graph_explorer_2d_chip")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(7.dp).background(modeTagColor, CircleShape))
                    Spacer(Modifier.width(5.dp))
                    Text("2D • $modeTagLabel", color = modeTagColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (compiled2D.mode == Graph2DMode.EXPLICIT_Y_FX && !compactMode) {
                FilterChip(
                    selected = showSecondCurve,
                    onClick = { showSecondCurve = !showSecondCurve },
                    label = { Text("g(x)", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("graph_toggle_second_curve")
                )
                FilterChip(
                    selected = showIntegralArea,
                    onClick = { showIntegralArea = !showIntegralArea },
                    label = { Text("∫ Area", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("graph_toggle_integral_area")
                )
                FilterChip(
                    selected = showTangentLine,
                    onClick = { showTangentLine = !showTangentLine },
                    label = { Text("dy/dx", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("graph_toggle_tangent")
                )
            }

            IconButton(
                onClick = { scale = (scale * 1.25f).coerceIn(12f, 220f) },
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = if (isHindi) "ज़ूम इन" else "Zoom In", tint = primaryTextColor, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = { scale = (scale * 0.8f).coerceIn(12f, 220f) },
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            ) {
                Icon(Icons.Default.Remove, contentDescription = if (isHindi) "ज़ूम आउट" else "Zoom Out", tint = primaryTextColor, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = {
                    scale = defaultScale
                    offsetX = 0f
                    offsetY = 0f
                    inspectedPoint = null
                },
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            ) {
                Icon(Icons.Default.CenterFocusStrong, contentDescription = if (isHindi) "रीसेट" else "Reset View", tint = primaryTextColor, modifier = Modifier.size(18.dp))
            }
        }

        // Formula inputs + 2nd Curve + Integral Controls (full mode only)
        if (!compactMode) {
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = formulaText,
                onValueChange = { formulaText = it },
                singleLine = true,
                textStyle = TextStyle(color = primaryTextColor, fontFamily = FontFamily.Monospace, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                label = { Text(if (isHindi) "f(x) या F(x,y)=0 या r(θ)" else "f(x), F(x,y)=0, or r(θ)", fontSize = 11.sp) },
                trailingIcon = {
                    if (formulaText.isNotEmpty()) {
                        IconButton(onClick = { formulaText = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = if (isHindi) "साफ़ करें" else "Clear", tint = mutedTextColor, modifier = Modifier.size(16.dp))
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = curve2DColor,
                    unfocusedBorderColor = borderStrokeColor,
                    focusedTextColor = primaryTextColor,
                    unfocusedTextColor = primaryTextColor
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("graph_formula_input")
            )

            AnimatedVisibility(visible = showSecondCurve && compiled2D.mode == Graph2DMode.EXPLICIT_Y_FX) {
                OutlinedTextField(
                    value = secondFormulaText,
                    onValueChange = { secondFormulaText = it },
                    singleLine = true,
                    textStyle = TextStyle(color = secondCurveColor, fontFamily = FontFamily.Monospace, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    label = {
                        Text(
                            if (isHindi) "तुलना वक्र g(x) (प्रतिच्छेदन बिंदु स्वतः दिखेंगे)" else "Compare curve g(x) (auto-intersections)",
                            fontSize = 11.sp
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .testTag("graph_second_formula_input")
                )
            }

            AnimatedVisibility(visible = showIntegralArea && compiled2D.mode == Graph2DMode.EXPLICIT_Y_FX) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = panelBg,
                    border = BorderStroke(1.dp, borderStrokeColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        val aVal = min(integralA, integralB)
                        val bVal = max(integralA, integralB)
                        val areaStr = if (integralValue.isFinite()) String.format(Locale.US, "%.4f", integralValue) else "N/A"
                        Text(
                            text = if (isHindi) {
                                "∫ [${String.format(Locale.US, "%.1f", aVal)}, ${String.format(Locale.US, "%.1f", bVal)}] क्षेत्रफल = $areaStr"
                            } else {
                                "∫ [${String.format(Locale.US, "%.1f", aVal)}, ${String.format(Locale.US, "%.1f", bVal)}] Area = $areaStr"
                            },
                            color = curve2DColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("a", fontSize = 11.sp, color = mutedTextColor, fontWeight = FontWeight.Bold)
                            Slider(value = integralA, onValueChange = { integralA = it }, valueRange = -6f..6f, modifier = Modifier.weight(1f))
                            Text("b", fontSize = 11.sp, color = mutedTextColor, fontWeight = FontWeight.Bold)
                            Slider(value = integralB, onValueChange = { integralB = it }, valueRange = -6f..6f, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            AnimatedVisibility(visible = showTangentLine && compiled2D.mode == Graph2DMode.EXPLICIT_Y_FX) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                ) {
                    Text(
                        text = "x₀ = ${String.format(Locale.US, "%.1f", tangentX0)}",
                        color = GraphTangentGold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Slider(
                        value = tangentX0,
                        onValueChange = { tangentX0 = it },
                        valueRange = -6f..6f,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp)
                    )
                }
            }

            // Preset chips (4 compact smart chips)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                preset2DFormulas.forEach { (expr, label) ->
                    SuggestionChip(
                        onClick = { formulaText = expr },
                        label = { Text(label, fontSize = 11.sp) }
                    )
                }
            }
        }

        // Interactive 2D Canvas Box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (compactMode) Modifier.height(210.dp) else Modifier.weight(1f).heightIn(min = 240.dp))
                .background(canvasBg, RoundedCornerShape(12.dp))
                .border(1.dp, borderStrokeColor, RoundedCornerShape(12.dp))
        ) {
            SigmaGraphCanvas(
                compiled2D = compiled2D,
                secondCompiled2D = secondCompiled2D,
                intersections = intersections,
                polarSamples = polarSamples,
                graphData = graphData,
                scale = scale,
                offsetX = offsetX,
                offsetY = offsetY,
                showTangentLine = showTangentLine,
                tangentX0 = tangentX0,
                showIntegralArea = showIntegralArea,
                integralA = integralA,
                integralB = integralB,
                inspectedInfo = inspectedInfo,
                gridLineColor = gridLineColor,
                axisLineColor = axisLineColor,
                gridLabelColor = gridLabelColor,
                curve2DColor = curve2DColor,
                secondCurveColor = secondCurveColor,
                integralFillColor = integralFillColor,
                primaryTextColor = primaryTextColor,
                onCanvasSizeChanged = { canvasSize = it },
                onTransform = { zoom, pan ->
                    scale = (scale * zoom).coerceIn(12f, 220f)
                    offsetX += pan.x
                    offsetY += pan.y
                },
                onTapPoint = { inspectedPoint = it }
            )

            // Live Point Inspection / Intersection Status Pill
            val statusBadgeText = when {
                compiled2D.mode == Graph2DMode.INVALID ->
                    if (isHindi) "समीकरण सिंटैक्स जाँचें" else "Invalid function syntax"
                inspectedInfo != null -> {
                    val p = inspectedInfo!!
                    if (p.polarR != null && p.polarThetaDeg != null) {
                        String.format(Locale.US, "%s: r=%.2f, θ=%.0f°", p.label, p.polarR, p.polarThetaDeg)
                    } else {
                        String.format(Locale.US, "%s: (%.2f, %.2f)", p.label, p.mathX, p.mathY)
                    }
                }
                intersections.isNotEmpty() ->
                    if (isHindi) "प्रतिच्छेदन बिंदु: ${intersections.size}" else "Intersections: ${intersections.size}"
                else -> null
            }

            if (statusBadgeText != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeBg,
                    border = BorderStroke(1.dp, borderStrokeColor),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (compiled2D.mode == Graph2DMode.INVALID) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = GraphErrorRed, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            text = statusBadgeText,
                            color = if (compiled2D.mode == Graph2DMode.INVALID) GraphErrorRed else badgeTextColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        // In compact floating/inline mode, offer a clear 1-tap button to open the full interactive 2D graph
        if (compactMode && onOpenFullGraph != null) {
            Spacer(Modifier.height(6.dp))
            FilledTonalButton(
                onClick = onOpenFullGraph,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("graph_open_full_in_app_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isHindi) "मुख्य ऐप में बड़ा ग्राफ़ खोलें" else "Open Full Graph Explorer",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
