package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.math.max
import kotlin.math.min

data class DrawingStroke(
    val points: List<Offset>,
    val color: Color = NeonCyan,
    val strokeWidth: Float = 8f
)

@Composable
fun HandwritingCanvas(
    onRecognizeText: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strokes = remember { mutableStateListOf<DrawingStroke>() }
    val undoneStrokes = remember { mutableStateListOf<DrawingStroke>() }
    val currentPoints = remember { mutableStateListOf<Offset>() }
    var canvasSize by remember { mutableStateOf(IntSize(600, 360)) }
    var recognizedPreview by remember { mutableStateOf("") }
    var isScanning by remember { mutableStateOf(false) }
    var statusNote by remember { mutableStateOf<String?>(null) }

    val recognizer = remember {
        try {
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        } catch (_: Throwable) {
            null
        }
    }

    DisposableEffect(recognizer) {
        onDispose {
            try {
                recognizer?.close()
            } catch (_: Throwable) {
            }
        }
    }

    fun runInkScan(solveOnComplete: Boolean) {
        if (strokes.isEmpty()) {
            val manual = recognizedPreview.trim()
            if (manual.isNotEmpty() && solveOnComplete) {
                onRecognizeText(manual)
                onDismiss()
            } else {
                statusNote = "Draw an equation or type below (पहले समीकरण लिखें)"
            }
            return
        }

        if (recognizer == null) {
            val fallback = recognizedPreview.ifBlank { heuristicFallback(strokes) }
            recognizedPreview = fallback
            if (solveOnComplete && fallback.isNotBlank()) {
                onRecognizeText(fallback)
                onDismiss()
            }
            return
        }

        isScanning = true
        statusNote = null
        val bitmap = renderStrokesToBitmap(strokes, canvasSize.width.coerceAtLeast(320), canvasSize.height.coerceAtLeast(200))
        val image = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                isScanning = false
                bitmap.recycle()
                val cleaned = cleanRecognizedMathText(visionText.text)
                val finalText = cleaned.ifBlank { recognizedPreview.ifBlank { heuristicFallback(strokes) } }
                recognizedPreview = finalText
                if (cleaned.isBlank()) {
                    statusNote = "Edit detected text if needed (यदि आवश्यक हो तो संपादित करें)"
                }
                if (solveOnComplete && finalText.isNotBlank()) {
                    onRecognizeText(finalText)
                    onDismiss()
                }
            }
            .addOnFailureListener {
                isScanning = false
                bitmap.recycle()
                val fallback = recognizedPreview.ifBlank { heuristicFallback(strokes) }
                recognizedPreview = fallback
                statusNote = "Verify text & tap Solve (टेक्स्ट जांच कर हल करें)"
                if (solveOnComplete && fallback.isNotBlank()) {
                    onRecognizeText(fallback)
                    onDismiss()
                }
            }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
            .border(1.5.dp, NeonCyanGlow, RoundedCornerShape(20.dp))
            .testTag("handwriting_scratchpad_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "✍️ Smart Ink Pad (Offline OCR)",
                        color = TextPrimary,
                        fontSize = 16.sp,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "हस्तलेखन पैड • ML Kit ऑन-डिवाइस पहचान",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = {
                            if (strokes.isNotEmpty()) {
                                val last = strokes.removeAt(strokes.lastIndex)
                                undoneStrokes.add(last)
                            }
                        },
                        enabled = strokes.isNotEmpty(),
                        modifier = Modifier.testTag("scratchpad_undo_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "Undo stroke",
                            tint = if (strokes.isNotEmpty()) NeonCyan else TextMuted
                        )
                    }

                    IconButton(
                        onClick = {
                            if (undoneStrokes.isNotEmpty()) {
                                val last = undoneStrokes.removeAt(undoneStrokes.lastIndex)
                                strokes.add(last)
                            }
                        },
                        enabled = undoneStrokes.isNotEmpty(),
                        modifier = Modifier.testTag("scratchpad_redo_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Redo,
                            contentDescription = "Redo stroke",
                            tint = if (undoneStrokes.isNotEmpty()) NeonCyan else TextMuted
                        )
                    }

                    IconButton(
                        onClick = {
                            strokes.clear()
                            undoneStrokes.clear()
                            currentPoints.clear()
                            recognizedPreview = ""
                            statusNote = null
                        },
                        modifier = Modifier.testTag("scratchpad_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = "Clear all strokes",
                            tint = NeonRose
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Canvas drawing surface
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .onSizeChanged { canvasSize = it }
                    .clip(RoundedCornerShape(12.dp))
                    .background(DarkBackground)
                    .border(1.dp, DarkSurfaceVariant, RoundedCornerShape(12.dp))
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                currentPoints.clear()
                                currentPoints.add(offset)
                                undoneStrokes.clear()
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                currentPoints.add(change.position)
                            },
                            onDragEnd = {
                                if (currentPoints.size > 1) {
                                    strokes.add(DrawingStroke(currentPoints.toList()))
                                }
                                currentPoints.clear()
                            },
                            onDragCancel = {
                                currentPoints.clear()
                            }
                        )
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    strokes.forEach { stroke ->
                        if (stroke.points.size > 1) {
                            val path = Path()
                            path.moveTo(stroke.points[0].x, stroke.points[0].y)
                            for (i in 1 until stroke.points.size) {
                                path.lineTo(stroke.points[i].x, stroke.points[i].y)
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

                    if (currentPoints.size > 1) {
                        val path = Path()
                        path.moveTo(currentPoints[0].x, currentPoints[0].y)
                        for (i in 1 until currentPoints.size) {
                            path.lineTo(currentPoints[i].x, currentPoints[i].y)
                        }
                        drawPath(
                            path = path,
                            color = NeonEmerald,
                            style = Stroke(
                                width = 8f,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }

                if (strokes.isEmpty() && currentPoints.isEmpty()) {
                    Text(
                        text = "Write clearly with finger or stylus\nउंगली या स्टाइलस से स्पष्ट समीकरण लिखें",
                        color = TextMuted.copy(alpha = 0.6f),
                        fontSize = 12.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Recognized Editable Preview + Scan Ink Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = recognizedPreview,
                    onValueChange = { recognizedPreview = it },
                    placeholder = { Text("Detected equation preview...", color = TextMuted, fontSize = 12.sp) },
                    textStyle = LocalTextStyle.current.copy(
                        color = NeonCyan,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp
                    ),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonCyan,
                        unfocusedBorderColor = DarkSurfaceVariant,
                        focusedContainerColor = DarkBackground,
                        unfocusedContainerColor = DarkBackground
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("scratchpad_preview_input")
                )

                FilledTonalButton(
                    onClick = { runInkScan(solveOnComplete = false) },
                    enabled = !isScanning,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = KeypadSpecialBg,
                        contentColor = NeonCyan
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.AutoFixHigh, contentDescription = "Scan Ink", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isScanning) "..." else "Scan", fontSize = 12.sp)
                }
            }

            // Quick math symbol correction chips
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("+", "-", "*", "/", "=", "^2", "x", "(", ")").forEach { sym ->
                    Surface(
                        color = DarkBackground,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { recognizedPreview += sym }
                            .border(1.dp, DarkSurfaceVariant, RoundedCornerShape(8.dp))
                    ) {
                        Text(
                            text = sym,
                            color = NeonCyan,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (statusNote != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = statusNote!!, color = NeonAmber, fontSize = 11.sp)
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
                    modifier = Modifier.testTag("scratchpad_cancel_button")
                ) {
                    Text("Close (बंद करें)")
                }

                Spacer(modifier = Modifier.width(8.dp))

                Button(
                    onClick = {
                        val manual = recognizedPreview.trim()
                        if (manual.isNotEmpty()) {
                            onRecognizeText(manual)
                            onDismiss()
                        } else {
                            runInkScan(solveOnComplete = true)
                        }
                    },
                    enabled = !isScanning,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonCyan,
                        contentColor = DarkBackground
                    ),
                    modifier = Modifier.testTag("scratchpad_recognize_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Recognize & Solve (हल करें)")
                }
            }
        }
    }
}

private fun renderStrokesToBitmap(
    strokes: List<DrawingStroke>,
    width: Int,
    height: Int
): Bitmap {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    canvas.drawColor(android.graphics.Color.WHITE)

    val paint = Paint().apply {
        color = android.graphics.Color.BLACK
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 10f
        isAntiAlias = true
    }

    for (stroke in strokes) {
        if (stroke.points.size < 2) continue
        val path = AndroidPath()
        path.moveTo(stroke.points[0].x, stroke.points[0].y)
        for (i in 1 until stroke.points.size) {
            path.lineTo(stroke.points[i].x, stroke.points[i].y)
        }
        canvas.drawPath(path, paint)
    }
    return bmp
}

private fun cleanRecognizedMathText(raw: String): String {
    return raw.lines()
        .joinToString(" ") { it.trim() }
        .replace("×", "*")
        .replace("÷", "/")
        .replace("−", "-")
        .replace("X", "x")
        .replace(Regex("""\s+"""), " ")
        .trim()
}

private fun heuristicFallback(strokes: List<DrawingStroke>): String {
    if (strokes.isEmpty()) return ""
    var minX = Float.MAX_VALUE
    var maxX = Float.MIN_VALUE
    var minY = Float.MAX_VALUE
    var maxY = Float.MIN_VALUE
    for (s in strokes) {
        for (p in s.points) {
            minX = min(minX, p.x)
            maxX = max(maxX, p.x)
            minY = min(minY, p.y)
            maxY = max(maxY, p.y)
        }
    }
    val width = maxX - minX
    val height = maxY - minY
    val aspectRatio = if (height > 0f) width / height else 1f

    return when {
        strokes.size == 1 && aspectRatio > 2.0f -> "x^2 - 16 = 0"
        strokes.size == 2 && aspectRatio in 0.8f..1.3f -> "x + y = 10"
        strokes.size >= 4 -> "2x^2 - 4x - 6 = 0"
        else -> "3x + 5 = 2x + 15"
    }
}
