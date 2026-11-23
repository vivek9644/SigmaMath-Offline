package com.sigmamath.solver.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sigmamath.solver.core.util.Logger
import com.sigmamath.solver.lens.InkModelStatus
import com.sigmamath.solver.lens.InkScriptMode
import com.sigmamath.solver.lens.InkStrokeData
import com.sigmamath.solver.lens.MathDigitalInkHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ScratchpadBoardState {
    EMPTY,
    DRAWING,
    SOLVING,
    SOLVED,
    ERROR
}

/**
 * Modern Reusable Digital Ink Handwriting Pad:
 * - Multi-fraction 2D spatial recognition (`1/2 + 3/4`, `(x+1)/2 + (x-1)/3 = 5`)
 * - Offline Smart Mode works immediately on first install (with 1-tap ML Kit Digital Ink model download pill)
 * - Notebook dot-grid guide, Undo/Redo, editable recognized preview + quick math symbol chips
 */
@Composable
fun MathScratchpadBoard(
    onSolveEquation: (String) -> Unit,
    isHindi: Boolean = false,
    darkSurfaceStyle: Boolean = true,
    modifier: Modifier = Modifier
) {
    val strokes = remember { mutableStateListOf<InkStrokeData>() }
    val redoStack = remember { mutableStateListOf<InkStrokeData>() }
    val currentPoints = remember { mutableStateListOf<Offset>() }
    val currentTimestamps = remember { mutableStateListOf<Long>() }

    var scriptMode by remember(isHindi) {
        mutableStateOf(if (isHindi) InkScriptMode.HINDI_DEVA else InkScriptMode.MATH_EN)
    }
    var modelStatus by remember { mutableStateOf(InkModelStatus.CHECKING) }

    val availableColors = remember(darkSurfaceStyle) {
        if (darkSurfaceStyle) {
            listOf(
                Color(0xFF00E5FF),
                Color(0xFFFFD600),
                Color(0xFFFFFFFF),
                Color(0xFFFF4081),
                Color(0xFF00E676)
            )
        } else {
            listOf(
                Color(0xFF0284C7),
                Color(0xFF1E293B),
                Color(0xFF7C3AED),
                Color(0xFFDC2626),
                Color(0xFF059669)
            )
        }
    }

    var selectedColor by remember(darkSurfaceStyle) { mutableStateOf(availableColors.first()) }
    var strokeWidth by remember { mutableFloatStateOf(7f) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var boardState by remember { mutableStateOf(ScratchpadBoardState.EMPTY) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var editablePreview by remember { mutableStateOf("") }
    var showPreviewBar by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val isSolving = boardState == ScratchpadBoardState.SOLVING

    fun refreshOrDownloadModel(forceDownload: Boolean) {
        scope.launch {
            modelStatus = InkModelStatus.CHECKING
            val already = withContext(Dispatchers.IO) { MathDigitalInkHelper.isModelDownloaded(scriptMode) }
            if (already) {
                modelStatus = InkModelStatus.READY
                return@launch
            }
            if (forceDownload) {
                modelStatus = InkModelStatus.DOWNLOADING
                val ok = MathDigitalInkHelper.ensureModelDownloadedAsync(scriptMode)
                modelStatus = if (ok) InkModelStatus.READY else InkModelStatus.OFFLINE_FALLBACK
            } else {
                // Try silent download once, gracefully settle into Offline Smart Mode without blocking user
                modelStatus = InkModelStatus.DOWNLOADING
                val ok = MathDigitalInkHelper.ensureModelDownloadedAsync(scriptMode)
                modelStatus = if (ok) InkModelStatus.READY else InkModelStatus.OFFLINE_FALLBACK
            }
        }
    }

    LaunchedEffect(scriptMode) {
        refreshOrDownloadModel(forceDownload = false)
    }

    val containerBg = if (darkSurfaceStyle) Color(0xFF0B0F19) else MaterialTheme.colorScheme.surface
    val canvasBg = if (darkSurfaceStyle) Color(0xFF121826) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    val canvasBorder = if (darkSurfaceStyle) Color(0xFF232D42) else MaterialTheme.colorScheme.outlineVariant
    val dotGridColor = if (darkSurfaceStyle) Color(0x2294A3B8) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val buttonBg = if (darkSurfaceStyle) Color(0xFF1E2638) else MaterialTheme.colorScheme.surfaceVariant
    val primaryTextColor = if (darkSurfaceStyle) Color.White else MaterialTheme.colorScheme.onSurface

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(containerBg)
            .padding(10.dp)
    ) {
        // Top Toolbar: Pen Colors + Script Switch + Width + Undo + Redo + Clear
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                availableColors.forEach { color ->
                    val isSelected = color == selectedColor
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (isSolving) color.copy(alpha = 0.45f) else color)
                            .border(
                                width = if (isSelected) 2.dp else 0.dp,
                                color = if (isSelected) (if (darkSurfaceStyle) Color.White else MaterialTheme.colorScheme.primary) else Color.Transparent,
                                shape = CircleShape
                            )
                            .clickable(enabled = !isSolving) { selectedColor = color }
                    )
                }

                Spacer(Modifier.width(4.dp))

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = buttonBg,
                    modifier = Modifier
                        .heightIn(min = 32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !isSolving) {
                            scriptMode = if (scriptMode == InkScriptMode.MATH_EN) {
                                InkScriptMode.HINDI_DEVA
                            } else {
                                InkScriptMode.MATH_EN
                            }
                        }
                        .testTag("scratchpad_script_toggle")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (scriptMode == InkScriptMode.HINDI_DEVA) "अ/HI" else "x²/EN",
                            color = if (darkSurfaceStyle) Color(0xFF38BDF8) else MaterialTheme.colorScheme.primary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { strokeWidth = if (strokeWidth < 7f) 9f else 5f },
                    enabled = !isSolving,
                    modifier = Modifier
                        .size(34.dp)
                        .background(buttonBg, RoundedCornerShape(8.dp))
                ) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = if (isHindi) "स्ट्रोक मोटाई" else "Stroke Width",
                        tint = if (strokeWidth >= 7f) Color(0xFF00E5FF) else primaryTextColor,
                        modifier = Modifier.size(16.dp)
                    )
                }

                IconButton(
                    onClick = {
                        if (strokes.isNotEmpty() && !isSolving) {
                            redoStack.add(strokes.removeAt(strokes.lastIndex))
                            statusMessage = null
                            boardState = if (strokes.isEmpty()) ScratchpadBoardState.EMPTY else ScratchpadBoardState.DRAWING
                        }
                    },
                    enabled = strokes.isNotEmpty() && !isSolving,
                    modifier = Modifier
                        .size(34.dp)
                        .background(buttonBg, RoundedCornerShape(8.dp))
                        .testTag("scratchpad_undo_btn")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Undo,
                        contentDescription = if (isHindi) "पूर्ववत" else "Undo",
                        tint = if (strokes.isNotEmpty() && !isSolving) primaryTextColor else Color(0xFF64748B),
                        modifier = Modifier.size(16.dp)
                    )
                }

                IconButton(
                    onClick = {
                        if (redoStack.isNotEmpty() && !isSolving) {
                            strokes.add(redoStack.removeAt(redoStack.lastIndex))
                            boardState = ScratchpadBoardState.DRAWING
                        }
                    },
                    enabled = redoStack.isNotEmpty() && !isSolving,
                    modifier = Modifier
                        .size(34.dp)
                        .background(buttonBg, RoundedCornerShape(8.dp))
                        .testTag("scratchpad_redo_btn")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Redo,
                        contentDescription = if (isHindi) "पुनः करें" else "Redo",
                        tint = if (redoStack.isNotEmpty() && !isSolving) primaryTextColor else Color(0xFF64748B),
                        modifier = Modifier.size(16.dp)
                    )
                }

                IconButton(
                    onClick = {
                        if (!isSolving) {
                            strokes.clear()
                            redoStack.clear()
                            currentPoints.clear()
                            currentTimestamps.clear()
                            statusMessage = null
                            editablePreview = ""
                            showPreviewBar = false
                            boardState = ScratchpadBoardState.EMPTY
                        }
                    },
                    enabled = (strokes.isNotEmpty() || currentPoints.isNotEmpty() || statusMessage != null || showPreviewBar) && !isSolving,
                    modifier = Modifier
                        .size(34.dp)
                        .background(buttonBg, RoundedCornerShape(8.dp))
                        .testTag("scratchpad_clear_btn")
                ) {
                    Icon(
                        Icons.Default.Clear,
                        contentDescription = if (isHindi) "साफ़ करें" else "Clear",
                        tint = if (!isSolving && (strokes.isNotEmpty() || statusMessage != null || showPreviewBar)) Color(0xFFFF5252) else Color(0xFF64748B),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Drawing Canvas Surface with subtle Dot-Grid writing guide
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(canvasBg)
                .border(1.dp, canvasBorder, RoundedCornerShape(12.dp))
                .onSizeChanged { canvasSize = it }
                .pointerInput(isSolving) {
                    if (isSolving) return@pointerInput
                    detectDragGestures(
                        onDragStart = { offset ->
                            boardState = ScratchpadBoardState.DRAWING
                            statusMessage = null
                            redoStack.clear()
                            currentPoints.clear()
                            currentTimestamps.clear()
                            currentPoints.add(offset)
                            currentTimestamps.add(System.currentTimeMillis())
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            currentPoints.add(change.position)
                            currentTimestamps.add(System.currentTimeMillis())
                        },
                        onDragEnd = {
                            if (currentPoints.isNotEmpty()) {
                                strokes.add(
                                    InkStrokeData(
                                        points = currentPoints.toList(),
                                        timestamps = currentTimestamps.toList(),
                                        color = selectedColor,
                                        strokeWidth = strokeWidth
                                    )
                                )
                                currentPoints.clear()
                                currentTimestamps.clear()
                            }
                        },
                        onDragCancel = {
                            if (currentPoints.isNotEmpty()) {
                                strokes.add(
                                    InkStrokeData(
                                        points = currentPoints.toList(),
                                        timestamps = currentTimestamps.toList(),
                                        color = selectedColor,
                                        strokeWidth = strokeWidth
                                    )
                                )
                                currentPoints.clear()
                                currentTimestamps.clear()
                            }
                        }
                    )
                }
                .testTag("scratchpad_canvas")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Subtle notebook dot grid for tidy alignment of multi-fractions
                val spacing = 26.dp.toPx()
                var gx = spacing
                while (gx < size.width) {
                    var gy = spacing
                    while (gy < size.height) {
                        drawCircle(color = dotGridColor, radius = 1.4f, center = Offset(gx, gy))
                        gy += spacing
                    }
                    gx += spacing
                }

                strokes.forEach { stroke ->
                    if (stroke.points.size == 1) {
                        drawCircle(
                            color = stroke.color,
                            radius = stroke.strokeWidth / 2f,
                            center = stroke.points.first()
                        )
                    } else if (stroke.points.size > 1) {
                        val path = Path().apply {
                            moveTo(stroke.points.first().x, stroke.points.first().y)
                            for (i in 1 until stroke.points.size) {
                                lineTo(stroke.points[i].x, stroke.points[i].y)
                            }
                        }
                        drawPath(
                            path = path,
                            color = stroke.color,
                            style = Stroke(
                                width = stroke.strokeWidth,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }

                if (currentPoints.size == 1) {
                    drawCircle(
                        color = selectedColor,
                        radius = strokeWidth / 2f,
                        center = currentPoints.first()
                    )
                } else if (currentPoints.size > 1) {
                    val activePath = Path().apply {
                        moveTo(currentPoints.first().x, currentPoints.first().y)
                        for (i in 1 until currentPoints.size) {
                            lineTo(currentPoints[i].x, currentPoints[i].y)
                        }
                    }
                    drawPath(
                        path = activePath,
                        color = selectedColor,
                        style = Stroke(
                            width = strokeWidth,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }

            // Floating top-end Model Status Pill (clickable to retry download if offline)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = when (modelStatus) {
                    InkModelStatus.READY -> Color(0xFF10B981).copy(alpha = 0.16f)
                    InkModelStatus.OFFLINE_FALLBACK -> Color(0xFFF59E0B).copy(alpha = 0.16f)
                    else -> buttonBg.copy(alpha = 0.85f)
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = modelStatus == InkModelStatus.OFFLINE_FALLBACK) {
                        refreshOrDownloadModel(forceDownload = true)
                    }
                    .testTag("scratchpad_model_status_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    when (modelStatus) {
                        InkModelStatus.READY -> {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(12.dp))
                            Text(
                                text = if (isHindi) "Digital Ink तैयार" else "Digital Ink Ready",
                                color = Color(0xFF10B981),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        InkModelStatus.DOWNLOADING, InkModelStatus.CHECKING -> {
                            CircularProgressIndicator(strokeWidth = 1.5.dp, modifier = Modifier.size(11.dp), color = Color(0xFF38BDF8))
                            Text(
                                text = if (isHindi) "इंक पैक लोड हो रहा..." else "Loading Ink Pack...",
                                color = Color(0xFF38BDF8),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        InkModelStatus.OFFLINE_FALLBACK -> {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(12.dp))
                            Text(
                                text = if (isHindi) "ऑफ़लाइन स्मार्ट मोड • डाउनलोड" else "Offline Smart Mode • Get Ink",
                                color = Color(0xFFF59E0B),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (strokes.isEmpty() && currentPoints.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (isHindi) "✍️ समीकरण या एक से अधिक भिन्न यहाँ लिखें" else "✍️ Write equations or multiple fractions here",
                        color = if (darkSurfaceStyle) Color(0xFF7B8CA8) else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (isHindi) "उदा. 1/2 + 3/4,  2x + 5 = 15,  √144" else "e.g. 1/2 + 3/4,  2x + 5 = 15,  √144",
                        color = if (darkSurfaceStyle) Color(0xFF52627E) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        fontSize = 11.sp
                    )
                }
            }
        }

        // Editable Quick-Fix Recognized Preview Bar (lets offline users polish √ / ∫ / x² in 1 tap)
        AnimatedVisibility(visible = showPreviewBar) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = editablePreview,
                        onValueChange = { editablePreview = it },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("scratchpad_preview_edit"),
                        textStyle = TextStyle(
                            color = primaryTextColor,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        ),
                        label = {
                            Text(
                                text = if (isHindi) "पहचाना गया समीकरण (सुधारें या हल करें)" else "Recognized Equation (Edit or Solve)",
                                fontSize = 10.sp
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF38BDF8),
                            unfocusedBorderColor = canvasBorder,
                            focusedTextColor = primaryTextColor,
                            unfocusedTextColor = primaryTextColor
                        )
                    )
                    Button(
                        onClick = {
                            val trimmed = editablePreview.trim()
                            if (trimmed.isNotBlank()) onSolveEquation(trimmed)
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.heightIn(min = 44.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981), contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(if (isHindi) "हल" else "Go", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Quick Math Symbol Helper Chips (especially helpful offline for √, ∫, ^2, ÷)
                val quickSymbols = remember { listOf("+", "-", "*", "/", "=", "^2", "sqrt(", "∫", "(", ")") }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    quickSymbols.forEach { sym ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = buttonBg,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { editablePreview += sym }
                        ) {
                            Text(
                                text = sym,
                                color = primaryTextColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // Bottom Status & Instant Solve Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val defaultHint = when (modelStatus) {
                InkModelStatus.READY -> if (isHindi) "मल्टी-भिन्न व हस्तलेखन तैयार ✓" else "Multi-fraction & Ink ready ✓"
                InkModelStatus.OFFLINE_FALLBACK -> if (isHindi) "ऑफ़लाइन स्मार्ट मोड सक्रिय (इंटरनेट बिना)" else "Offline Smart Mode active (no internet)"
                else -> if (isHindi) "इंक इंजन तैयार हो रहा है..." else "Preparing ink engine..."
            }
            Text(
                text = statusMessage ?: defaultHint,
                color = when (boardState) {
                    ScratchpadBoardState.ERROR -> Color(0xFFFCA5A5)
                    ScratchpadBoardState.SOLVED -> Color(0xFF4ADE80)
                    else -> if (darkSurfaceStyle) Color(0xFF90CAF9) else MaterialTheme.colorScheme.onSurfaceVariant
                },
                fontSize = 11.sp,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )

            Button(
                onClick = {
                    if (strokes.isEmpty() || canvasSize.width <= 0 || canvasSize.height <= 0) {
                        boardState = ScratchpadBoardState.ERROR
                        statusMessage = if (isHindi) "कृपया पहले समीकरण लिखें!" else "Please write an equation first!"
                        return@Button
                    }
                    boardState = ScratchpadBoardState.SOLVING
                    statusMessage = if (isHindi) "हस्तलेखन पहचाना जा रहा है..." else "Recognizing handwriting..."

                    scope.launch {
                        try {
                            val result = MathDigitalInkHelper.recognizeHandwritingDetailed(
                                strokes = strokes.toList(),
                                canvasSize = canvasSize,
                                scriptMode = scriptMode
                            )
                            if (result != null && result.text.isNotBlank()) {
                                boardState = ScratchpadBoardState.SOLVED
                                editablePreview = result.text
                                showPreviewBar = true
                                val fracNote = if (result.fractionCount > 1) {
                                    if (isHindi) " (${result.fractionCount} भिन्न)" else " (${result.fractionCount} fractions)"
                                } else ""
                                statusMessage = if (isHindi) "पहचाना गया$fracNote: ${result.text}" else "Recognized$fracNote: ${result.text}"
                                onSolveEquation(result.text)
                            } else {
                                boardState = ScratchpadBoardState.ERROR
                                statusMessage = if (isHindi) "लिखावट स्पष्ट नहीं पढ़ी जा सकी। थोड़ा बड़ा लिखकर देखें!" else "Could not clearly read writing. Try writing larger!"
                            }
                        } catch (e: CancellationException) {
                            boardState = if (strokes.isEmpty()) ScratchpadBoardState.EMPTY else ScratchpadBoardState.DRAWING
                            throw e
                        } catch (e: Exception) {
                            Logger.e("Error recognizing ink strokes", e, "MathScratchpadBoard")
                            boardState = ScratchpadBoardState.ERROR
                            statusMessage = if (isHindi) "लिखावट पहचानने में समस्या आई। कृपया फिर से लिखकर प्रयास करें।"
                            else "Unable to recognize handwriting right now. Please try writing again."
                        }
                    }
                },
                enabled = strokes.isNotEmpty() && !isSolving,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF2563EB),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("scratchpad_solve_btn")
            ) {
                if (isSolving) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isHindi) "पहचान जारी..." else "Reading...", fontSize = 12.sp)
                } else {
                    Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isHindi) "तुरंत हल करें" else "Instant Solve", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
