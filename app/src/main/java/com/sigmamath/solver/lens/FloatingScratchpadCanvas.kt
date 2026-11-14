package com.sigmamath.solver.lens

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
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
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.sigmamath.solver.core.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class DrawingStroke(
    val points: List<Offset>,
    val color: Color,
    val strokeWidth: Float
)

/**
 * Floating Digital Scratchpad (Rough Canvas):
 * Allows students and professionals to scribble math equations directly on screen
 * and tap "Instant Solve" to recognize and solve handwriting locally via ML Kit.
 */
@Composable
fun FloatingScratchpadCanvas(
    onSolveEquation: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strokes = remember { mutableStateListOf<DrawingStroke>() }
    var currentPoints = remember { mutableStateListOf<Offset>() }
    var selectedColor by remember { mutableStateOf(Color(0xFF00E5FF)) }
    var strokeWidth by remember { mutableStateOf(6f) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var isSolving by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val availableColors = listOf(
        Color(0xFF00E5FF), // Cyan
        Color(0xFFFFD600), // Yellow
        Color(0xFFFFFFFF), // White
        Color(0xFFFF4081), // Pink
        Color(0xFF00E676)  // Green
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0B0F19))
            .padding(10.dp)
    ) {
        // Toolbar: Color choices, Undo, Clear, and Instant Solve
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Colors
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                availableColors.forEach { color ->
                    val isSelected = color == selectedColor
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(
                                width = if (isSelected) 2.dp else 0.dp,
                                color = if (isSelected) Color.White else Color.Transparent,
                                shape = CircleShape
                            )
                            .clickable { selectedColor = color }
                    )
                }
            }

            // Stroke Width Toggle
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { strokeWidth = if (strokeWidth == 4f) 8f else 4f },
                    modifier = Modifier.size(32.dp).background(Color(0xFF1E2638), RoundedCornerShape(6.dp))
                ) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = "Width",
                        tint = if (strokeWidth == 8f) Color(0xFF00E5FF) else Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Spacer(Modifier.width(6.dp))

                // Undo
                IconButton(
                    onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
                    enabled = strokes.isNotEmpty(),
                    modifier = Modifier.size(32.dp).background(Color(0xFF1E2638), RoundedCornerShape(6.dp))
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", tint = Color.White, modifier = Modifier.size(16.dp))
                }

                Spacer(Modifier.width(6.dp))

                // Clear
                IconButton(
                    onClick = {
                        strokes.clear()
                        currentPoints.clear()
                        statusMessage = null
                    },
                    modifier = Modifier.size(32.dp).background(Color(0xFF1E2638), RoundedCornerShape(6.dp))
                ) {
                    Icon(Icons.Default.Clear, contentDescription = "Clear", tint = Color(0xFFFF5252), modifier = Modifier.size(16.dp))
                }
            }
        }

        // The Drawing Canvas Board
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF121826))
                .border(1.dp, Color(0xFF232D42), RoundedCornerShape(12.dp))
                .onSizeChanged { canvasSize = it }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            currentPoints = mutableStateListOf(offset)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            currentPoints.add(change.position)
                        },
                        onDragEnd = {
                            if (currentPoints.isNotEmpty()) {
                                strokes.add(
                                    DrawingStroke(
                                        points = currentPoints.toList(),
                                        color = selectedColor,
                                        strokeWidth = strokeWidth
                                    )
                                )
                                currentPoints = mutableStateListOf()
                            }
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Completed strokes
                strokes.forEach { stroke ->
                    if (stroke.points.size > 1) {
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

                // Currently active stroke being drawn
                if (currentPoints.size > 1) {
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

            // Helper hint when canvas is empty
            if (strokes.isEmpty() && currentPoints.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "✍️ Scribble equations here",
                        color = Color(0xFF5E6E8C),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "e.g. 3x + 15 = 45 or ∫x² dx",
                        color = Color(0xFF3F4B63),
                        fontSize = 11.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Status or solve action
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            statusMessage?.let {
                Text(
                    text = it,
                    color = Color(0xFF90CAF9),
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
            } ?: Spacer(Modifier.weight(1f))

            Button(
                onClick = {
                    if (strokes.isEmpty() || canvasSize.width <= 0 || canvasSize.height <= 0) {
                        statusMessage = "Please write an equation first!"
                        return@Button
                    }
                    isSolving = true
                    statusMessage = "Recognizing handwriting..."

                    scope.launch {
                        try {
                            val recognized = recognizeCanvasWriting(strokes.toList(), canvasSize)
                            if (!recognized.isNullOrBlank()) {
                                statusMessage = "Solved: $recognized"
                                onSolveEquation(recognized)
                            } else {
                                statusMessage = "Could not clearly read writing. Try writing larger!"
                            }
                        } catch (e: Exception) {
                            Logger.e("Error recognizing canvas writing", e, "FloatingScratchpad")
                            statusMessage = "OCR error: ${e.localizedMessage}"
                        } finally {
                            isSolving = false
                        }
                    }
                },
                enabled = strokes.isNotEmpty() && !isSolving,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF2563EB),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.height(38.dp)
            ) {
                if (isSolving) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("Solving...", fontSize = 12.sp)
                } else {
                    Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Instant Solve", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Renders stroke paths onto an in-memory Android Bitmap with high contrast,
 * and passes it through ML Kit TextRecognition for on-device equation parsing.
 */
private suspend fun recognizeCanvasWriting(
    strokes: List<DrawingStroke>,
    size: IntSize
): String? = withContext(Dispatchers.Default) {
    if (size.width <= 0 || size.height <= 0) return@withContext null

    // Create high-contrast white-on-black or black-on-white bitmap
    val bitmap = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    canvas.drawColor(android.graphics.Color.WHITE) // High contrast white canvas

    val paint = AndroidPaint().apply {
        color = android.graphics.Color.BLACK
        isAntiAlias = true
        style = AndroidPaint.Style.STROKE
        strokeCap = AndroidPaint.Cap.ROUND
        strokeJoin = AndroidPaint.Join.ROUND
    }

    strokes.forEach { stroke ->
        paint.strokeWidth = stroke.strokeWidth.coerceAtLeast(8f)
        if (stroke.points.size > 1) {
            val androidPath = android.graphics.Path().apply {
                moveTo(stroke.points.first().x, stroke.points.first().y)
                for (i in 1 until stroke.points.size) {
                    lineTo(stroke.points[i].x, stroke.points[i].y)
                }
            }
            canvas.drawPath(androidPath, paint)
        }
    }

    try {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val image = InputImage.fromBitmap(bitmap, 0)
        val visionText = suspendCancellableCoroutine { continuation ->
            recognizer.process(image)
                .addOnSuccessListener { text ->
                    if (continuation.isActive) continuation.resume(text)
                }
                .addOnFailureListener { error ->
                    if (continuation.isActive) continuation.resumeWithException(error)
                }
        }
        recognizer.close()
        bitmap.recycle()

        val fullText = visionText.text.trim()
        if (fullText.isNotBlank()) {
            return@withContext fullText
        }
    } catch (e: Exception) {
        Logger.e("ML Kit failed on scratchpad", e, "FloatingScratchpad")
    }

    null
}
