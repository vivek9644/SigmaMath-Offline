package com.sigmamath.solver.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sigmamath.solver.core.util.Logger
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
 * Reusable Digital Ink Handwriting Pad:
 * Captures stroke trajectories with timestamps, recognizes equations & Hindi word problems via
 * ML Kit Digital Ink Recognition (+ 2D spatial fraction/superscript parsing + offline OCR fallback),
 * and feeds recognized math directly into SigmaMath's solver.
 */
@Composable
fun MathScratchpadBoard(
    onSolveEquation: (String) -> Unit,
    isHindi: Boolean = false,
    darkSurfaceStyle: Boolean = true,
    modifier: Modifier = Modifier
) {
    val strokes = remember { mutableStateListOf<InkStrokeData>() }
    val currentPoints = remember { mutableStateListOf<Offset>() }
    val currentTimestamps = remember { mutableStateListOf<Long>() }

    var scriptMode by remember(isHindi) {
        mutableStateOf(if (isHindi) InkScriptMode.HINDI_DEVA else InkScriptMode.MATH_EN)
    }
    var isInkModelReady by remember { mutableStateOf(false) }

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
    val scope = rememberCoroutineScope()
    val isSolving = boardState == ScratchpadBoardState.SOLVING

    LaunchedEffect(scriptMode) {
        isInkModelReady = withContext(Dispatchers.IO) {
            MathDigitalInkHelper.isModelDownloaded(scriptMode) ||
                MathDigitalInkHelper.ensureModelDownloadedAsync(scriptMode)
        }
    }

    val containerBg = if (darkSurfaceStyle) Color(0xFF0B0F19) else MaterialTheme.colorScheme.surface
    val canvasBg = if (darkSurfaceStyle) Color(0xFF121826) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    val canvasBorder = if (darkSurfaceStyle) Color(0xFF232D42) else MaterialTheme.colorScheme.outlineVariant
    val buttonBg = if (darkSurfaceStyle) Color(0xFF1E2638) else MaterialTheme.colorScheme.surfaceVariant

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(containerBg)
            .padding(10.dp)
    ) {
        // Top Toolbar: Pen Colors + Script Switch + Width + Undo + Clear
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
                            .size(24.dp)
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

                // Script toggle: EN/Math vs HI/Devanagari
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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { strokeWidth = if (strokeWidth < 7f) 9f else 5f },
                    enabled = !isSolving,
                    modifier = Modifier
                        .size(36.dp)
                        .background(buttonBg, RoundedCornerShape(8.dp))
                ) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = if (isHindi) "स्ट्रोक मोटाई" else "Stroke Width",
                        tint = if (strokeWidth >= 7f) Color(0xFF00E5FF) else (if (darkSurfaceStyle) Color.White else MaterialTheme.colorScheme.onSurface),
                        modifier = Modifier.size(17.dp)
                    )
                }

                IconButton(
                    onClick = {
                        if (strokes.isNotEmpty() && !isSolving) {
                            strokes.removeAt(strokes.lastIndex)
                            statusMessage = null
                            boardState = if (strokes.isEmpty()) ScratchpadBoardState.EMPTY else ScratchpadBoardState.DRAWING
                        }
                    },
                    enabled = strokes.isNotEmpty() && !isSolving,
                    modifier = Modifier
                        .size(36.dp)
                        .background(buttonBg, RoundedCornerShape(8.dp))
                        .testTag("scratchpad_undo_btn")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Undo,
                        contentDescription = if (isHindi) "पूर्ववत" else "Undo",
                        tint = if (strokes.isNotEmpty() && !isSolving) {
                            if (darkSurfaceStyle) Color.White else MaterialTheme.colorScheme.onSurface
                        } else Color(0xFF64748B),
                        modifier = Modifier.size(17.dp)
                    )
                }

                IconButton(
                    onClick = {
                        if (!isSolving) {
                            strokes.clear()
                            currentPoints.clear()
                            currentTimestamps.clear()
                            statusMessage = null
                            boardState = ScratchpadBoardState.EMPTY
                        }
                    },
                    enabled = (strokes.isNotEmpty() || currentPoints.isNotEmpty() || statusMessage != null) && !isSolving,
                    modifier = Modifier
                        .size(36.dp)
                        .background(buttonBg, RoundedCornerShape(8.dp))
                        .testTag("scratchpad_clear_btn")
                ) {
                    Icon(
                        Icons.Default.Clear,
                        contentDescription = if (isHindi) "साफ़ करें" else "Clear",
                        tint = if (!isSolving && (strokes.isNotEmpty() || statusMessage != null)) Color(0xFFFF5252) else Color(0xFF64748B),
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        // Drawing Canvas Surface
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

            if (strokes.isEmpty() && currentPoints.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (isHindi) "✍️ उंगली से समीकरण या भिन्न यहाँ लिखें" else "✍️ Write equations or fractions here",
                        color = if (darkSurfaceStyle) Color(0xFF7B8CA8) else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (isHindi) "उदा. 2x + 5 = 15, x², या (3/4)" else "e.g. 2x + 5 = 15, x^2, or 3/4",
                        color = if (darkSurfaceStyle) Color(0xFF52627E) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        fontSize = 11.sp
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val defaultHint = if (isInkModelReady) {
                if (isHindi) "Digital Ink तैयार है" else "Digital Ink Ready"
            } else {
                if (isHindi) "ऑफ़लाइन लिखावट मोड" else "Offline Ink Mode"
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
                            val recognized = MathDigitalInkHelper.recognizeHandwriting(
                                strokes = strokes.toList(),
                                canvasSize = canvasSize,
                                scriptMode = scriptMode
                            )
                            if (!recognized.isNullOrBlank()) {
                                boardState = ScratchpadBoardState.SOLVED
                                statusMessage = if (isHindi) "पहचाना गया: $recognized" else "Recognized: $recognized"
                                onSolveEquation(recognized)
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
                            statusMessage = if (isHindi) "पहचान त्रुटि: ${e.localizedMessage}" else "Recognition error: ${e.localizedMessage}"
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
