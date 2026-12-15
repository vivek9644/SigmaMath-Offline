package com.sigmamath.solver.ui.screens

import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sigmamath.solver.core.util.ImageOptimizationUtil
import com.sigmamath.solver.core.util.Logger
import com.sigmamath.solver.core.util.MathOcrProcessor
import com.sigmamath.solver.ui.theme.GalleryDarkBar
import com.sigmamath.solver.ui.theme.GalleryDarkCanvas
import com.sigmamath.solver.ui.theme.GalleryDarkFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private enum class CropDragMode {
    NONE, MOVE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT
}

/**
 * Interactive Gallery Photo Crop & Rotate Screen before on-device ML Kit OCR.
 * Uses Android's zero-permission PickVisualMedia URI — zero storage permissions required.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryCropScreen(
    imageUri: Uri,
    isHindi: Boolean,
    onNavigateBack: () -> Unit,
    onSolveEquation: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ocrProcessor = remember { MathOcrProcessor() }
    val bitmapLock = remember { Any() }
    val isDisposed = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val isOcrRunning = remember { java.util.concurrent.atomic.AtomicBoolean(false) }

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var displayBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val allocatedBitmaps = remember { mutableListOf<Bitmap>() }
    var rotationDegrees by remember { mutableIntStateOf(0) }
    var isLoadingImage by remember { mutableStateOf(true) }
    var isScanning by remember { mutableStateOf(false) }
    var scriptMode by remember { mutableStateOf(OcrScriptMode.ENGLISH_MATH) }

    // Normalized crop rectangle within the displayed bitmap [0f..1f]
    var cropLeft by remember { mutableFloatStateOf(0.08f) }
    var cropTop by remember { mutableFloatStateOf(0.24f) }
    var cropRight by remember { mutableFloatStateOf(0.92f) }
    var cropBottom by remember { mutableFloatStateOf(0.76f) }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    fun resetCropBoxForRotation() {
        cropLeft = 0.08f
        cropTop = 0.24f
        cropRight = 0.92f
        cropBottom = 0.76f
    }

    BackHandler {
        if (!isScanning) onNavigateBack()
    }

    // Load original image safely on IO dispatcher
    LaunchedEffect(imageUri) {
        isLoadingImage = true
        val loaded = withContext(Dispatchers.IO) {
            try {
                ImageOptimizationUtil.decodeSampledBitmapFromUri(
                    context = context,
                    uri = imageUri,
                    reqWidth = 1440,
                    reqHeight = 1440
                )
            } catch (t: Throwable) {
                Logger.e("GalleryCropScreen decode failed", t as? Exception ?: Exception(t), "GalleryCropScreen")
                null
            }
        }
        val oldBitmaps = synchronized(bitmapLock) {
            val stale = allocatedBitmaps.toList()
            allocatedBitmaps.clear()
            if (loaded != null) allocatedBitmaps.add(loaded)
            sourceBitmap = loaded
            displayBitmap = loaded
            stale
        }
        rotationDegrees = 0
        isLoadingImage = false
        // Recycle previous image's bitmaps after Compose drops references on the next frame
        if (oldBitmaps.isNotEmpty()) {
            kotlinx.coroutines.delay(150L)
            oldBitmaps.forEach { old ->
                if (old !== loaded && !old.isRecycled) runCatching { old.recycle() }
            }
        }
        if (loaded == null) {
            Toast.makeText(
                context,
                if (isHindi) "फोटो लोड नहीं हो सकी" else "Could not load selected photo",
                Toast.LENGTH_SHORT
            ).show()
            onNavigateBack()
        }
    }

    // Recompute rotated preview bitmap whenever rotation changes (defer recycling until after Compose frame swap)
    LaunchedEffect(sourceBitmap, rotationDegrees) {
        val base = sourceBitmap ?: return@LaunchedEffect
        val normalizedDeg = ((rotationDegrees % 360) + 360) % 360
        var staleRotated: Bitmap? = null
        if (normalizedDeg == 0) {
            synchronized(bitmapLock) {
                val prev = displayBitmap
                if (prev != null && prev !== base) staleRotated = prev
                displayBitmap = base
            }
        } else {
            val rotated = withContext(Dispatchers.Default) {
                synchronized(bitmapLock) {
                    if (isDisposed.get() || base.isRecycled) return@synchronized null
                    try {
                        val m = Matrix().apply { postRotate(normalizedDeg.toFloat()) }
                        Bitmap.createBitmap(base, 0, 0, base.width, base.height, m, true)
                    } catch (_: Throwable) {
                        base
                    }
                }
            } ?: return@LaunchedEffect
            synchronized(bitmapLock) {
                if (!isDisposed.get()) {
                    val prev = displayBitmap
                    if (prev != null && prev !== base && prev !== rotated) staleRotated = prev
                    if (rotated !== base) allocatedBitmaps.add(rotated)
                    displayBitmap = rotated
                } else if (rotated !== base && !rotated.isRecycled) {
                    runCatching { rotated.recycle() }
                }
            }
        }
        staleRotated?.let { stale ->
            kotlinx.coroutines.delay(150L)
            synchronized(bitmapLock) {
                allocatedBitmaps.remove(stale)
                if (displayBitmap !== stale && sourceBitmap !== stale && !stale.isRecycled) {
                    runCatching { stale.recycle() }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            isDisposed.set(true)
            val toRecycle = synchronized(bitmapLock) {
                displayBitmap = null
                sourceBitmap = null
                if (!isOcrRunning.get()) {
                    val list = allocatedBitmaps.toList()
                    allocatedBitmaps.clear()
                    list
                } else {
                    emptyList()
                }
            }
            if (!isOcrRunning.get()) {
                runCatching { ocrProcessor.close() }
                toRecycle.forEach { bmp ->
                    if (!bmp.isRecycled) runCatching { bmp.recycle() }
                }
            }
        }
    }

    Scaffold(
        containerColor = GalleryDarkCanvas,
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Column {
                        Text(
                            text = if (isHindi) "क्रॉप और रोटेट करें" else "Crop & Rotate Photo",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isHindi) "केवल समीकरण के चारों ओर बॉक्स सेट करें" else "Frame only the math equation for best accuracy",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = { if (!isScanning) onNavigateBack() },
                        modifier = Modifier.testTag("gallery_crop_back_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (isHindi) "वापस" else "Back",
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = GalleryDarkBar,
                    titleContentColor = Color.White
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(GalleryDarkCanvas)
        ) {
            // 1. Script Mode Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    Triple(OcrScriptMode.ENGLISH_MATH, "Math / En", "Math / En"),
                    Triple(OcrScriptMode.AUTO_DUAL, "Auto (हिं+En)", "Auto (Hi+En)"),
                    Triple(OcrScriptMode.HINDI_DEVANAGARI, "हिंदी", "Hindi")
                ).forEach { (mode, hiLabel, enLabel) ->
                    val selected = scriptMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = { scriptMode = mode },
                        label = {
                            Text(
                                text = if (isHindi) hiLabel else enLabel,
                                fontSize = 11.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                            selectedLabelColor = Color.White,
                            containerColor = Color.White.copy(alpha = 0.08f),
                            labelColor = Color.White.copy(alpha = 0.78f)
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.2f)
                        ),
                        modifier = Modifier.testTag("gallery_crop_script_${mode.name.lowercase()}")
                    )
                }
            }

            // 2. Interactive Image + Draggable Crop Overlay Viewport
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(GalleryDarkFrame)
                    .onSizeChanged { canvasSize = it },
                contentAlignment = Alignment.Center
            ) {
                val bmp = displayBitmap
                if (isLoadingImage || bmp == null) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                } else {
                    val imageBitmap = remember(bmp) { bmp.asImageBitmap() }

                    // Compute exact rendered image bounds inside Box (ContentScale.Fit)
                    val boxW = canvasSize.width.toFloat().coerceAtLeast(1f)
                    val boxH = canvasSize.height.toFloat().coerceAtLeast(1f)
                    val imgAspect = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
                    val boxAspect = boxW / boxH
                    val drawW = if (imgAspect > boxAspect) boxW else boxH * imgAspect
                    val drawH = if (imgAspect > boxAspect) boxW / imgAspect else boxH
                    val offsetX = (boxW - drawW) / 2f
                    val offsetY = (boxH - drawH) / 2f

                    Image(
                        bitmap = imageBitmap,
                        contentDescription = if (isHindi) "चयनित गणित फोटो" else "Selected math photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )

                    val accentColor = MaterialTheme.colorScheme.primary
                    var activeDragMode by remember { mutableStateOf(CropDragMode.NONE) }

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(drawW, drawH, offsetX, offsetY) {
                                val handleRadiusPx = 42.dp.toPx()
                                val minBoxFraction = 0.12f

                                detectDragGestures(
                                    onDragStart = { pos ->
                                        val leftPx = offsetX + cropLeft * drawW
                                        val topPx = offsetY + cropTop * drawH
                                        val rightPx = offsetX + cropRight * drawW
                                        val bottomPx = offsetY + cropBottom * drawH

                                        activeDragMode = when {
                                            abs(pos.x - leftPx) <= handleRadiusPx && abs(pos.y - topPx) <= handleRadiusPx -> CropDragMode.TOP_LEFT
                                            abs(pos.x - rightPx) <= handleRadiusPx && abs(pos.y - topPx) <= handleRadiusPx -> CropDragMode.TOP_RIGHT
                                            abs(pos.x - leftPx) <= handleRadiusPx && abs(pos.y - bottomPx) <= handleRadiusPx -> CropDragMode.BOTTOM_LEFT
                                            abs(pos.x - rightPx) <= handleRadiusPx && abs(pos.y - bottomPx) <= handleRadiusPx -> CropDragMode.BOTTOM_RIGHT
                                            pos.x in leftPx..rightPx && pos.y in topPx..bottomPx -> CropDragMode.MOVE
                                            else -> CropDragMode.NONE
                                        }
                                    },
                                    onDragEnd = { activeDragMode = CropDragMode.NONE },
                                    onDragCancel = { activeDragMode = CropDragMode.NONE },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        val dx = dragAmount.x / drawW
                                        val dy = dragAmount.y / drawH
                                        when (activeDragMode) {
                                            CropDragMode.MOVE -> {
                                                val w = cropRight - cropLeft
                                                val h = cropBottom - cropTop
                                                val newLeft = (cropLeft + dx).coerceIn(0f, 1f - w)
                                                val newTop = (cropTop + dy).coerceIn(0f, 1f - h)
                                                cropLeft = newLeft
                                                cropRight = newLeft + w
                                                cropTop = newTop
                                                cropBottom = newTop + h
                                            }
                                            CropDragMode.TOP_LEFT -> {
                                                cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - minBoxFraction)
                                                cropTop = (cropTop + dy).coerceIn(0f, cropBottom - minBoxFraction)
                                            }
                                            CropDragMode.TOP_RIGHT -> {
                                                cropRight = (cropRight + dx).coerceIn(cropLeft + minBoxFraction, 1f)
                                                cropTop = (cropTop + dy).coerceIn(0f, cropBottom - minBoxFraction)
                                            }
                                            CropDragMode.BOTTOM_LEFT -> {
                                                cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - minBoxFraction)
                                                cropBottom = (cropBottom + dy).coerceIn(cropTop + minBoxFraction, 1f)
                                            }
                                            CropDragMode.BOTTOM_RIGHT -> {
                                                cropRight = (cropRight + dx).coerceIn(cropLeft + minBoxFraction, 1f)
                                                cropBottom = (cropBottom + dy).coerceIn(cropTop + minBoxFraction, 1f)
                                            }
                                            CropDragMode.NONE -> Unit
                                        }
                                    }
                                )
                            }
                    ) {
                        val left = offsetX + cropLeft * drawW
                        val top = offsetY + cropTop * drawH
                        val right = offsetX + cropRight * drawW
                        val bottom = offsetY + cropBottom * drawH
                        val rectW = (right - left).coerceAtLeast(1f)
                        val rectH = (bottom - top).coerceAtLeast(1f)

                        // Dark exterior scrim
                        val scrim = Color.Black.copy(alpha = 0.62f)
                        drawRect(scrim, Offset.Zero, Size(size.width, top))
                        drawRect(scrim, Offset(0f, bottom), Size(size.width, (size.height - bottom).coerceAtLeast(0f)))
                        drawRect(scrim, Offset(0f, top), Size(left, rectH))
                        drawRect(scrim, Offset(right, top), Size((size.width - right).coerceAtLeast(0f), rectH))

                        // Subtle 3x3 grid inside crop box
                        val gridColor = Color.White.copy(alpha = 0.24f)
                        drawLine(gridColor, Offset(left + rectW / 3f, top), Offset(left + rectW / 3f, bottom), 1f)
                        drawLine(gridColor, Offset(left + 2f * rectW / 3f, top), Offset(left + 2f * rectW / 3f, bottom), 1f)
                        drawLine(gridColor, Offset(left, top + rectH / 3f), Offset(right, top + rectH / 3f), 1f)
                        drawLine(gridColor, Offset(left, top + 2f * rectH / 3f), Offset(right, top + 2f * rectH / 3f), 1f)

                        // Border stroke
                        drawRect(
                            color = accentColor.copy(alpha = 0.85f),
                            topLeft = Offset(left, top),
                            size = Size(rectW, rectH),
                            style = Stroke(width = 2.dp.toPx())
                        )

                        // Corner L-handles
                        val arm = min(22.dp.toPx(), min(rectW, rectH) * 0.35f)
                        val handleStroke = 4.dp.toPx()
                        val corners = listOf(
                            Triple(Offset(left, top), Offset(left + arm, top), Offset(left, top + arm)),
                            Triple(Offset(right, top), Offset(right - arm, top), Offset(right, top + arm)),
                            Triple(Offset(left, bottom), Offset(left + arm, bottom), Offset(left, bottom - arm)),
                            Triple(Offset(right, bottom), Offset(right - arm, bottom), Offset(right, bottom - arm))
                        )
                        corners.forEach { (c, hEnd, vEnd) ->
                            drawLine(accentColor, c, hEnd, strokeWidth = handleStroke, cap = StrokeCap.Round)
                            drawLine(accentColor, c, vEnd, strokeWidth = handleStroke, cap = StrokeCap.Round)
                            drawCircle(Color.White, radius = 4.dp.toPx(), center = c)
                        }
                    }
                }
            }

            // 3. Bottom Controls: Rotate Left / Reset / Rotate Right + Scan & Solve CTA
            Surface(
                color = GalleryDarkBar,
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                rotationDegrees = (rotationDegrees - 90 + 360) % 360
                                resetCropBoxForRotation()
                            },
                            enabled = !isScanning && displayBitmap != null,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("gallery_rotate_left_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.RotateLeft, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isHindi) "बाएँ 90°" else "Left 90°", fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = {
                                cropLeft = 0.05f
                                cropTop = 0.05f
                                cropRight = 0.95f
                                cropBottom = 0.95f
                            },
                            enabled = !isScanning && displayBitmap != null,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("gallery_crop_full_btn")
                        ) {
                            Icon(Icons.Default.CropFree, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isHindi) "पूरा" else "Full", fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = {
                                rotationDegrees = (rotationDegrees + 90) % 360
                                resetCropBoxForRotation()
                            },
                            enabled = !isScanning && displayBitmap != null,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("gallery_rotate_right_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isHindi) "दाएँ 90°" else "Right 90°", fontSize = 12.sp)
                        }
                    }

                    Button(
                        onClick = {
                            if (isScanning || isDisposed.get() || displayBitmap == null) return@Button
                            isScanning = true
                            val snapLeft = cropLeft
                            val snapTop = cropTop
                            val snapRight = cropRight
                            val snapBottom = cropBottom
                            val snapScript = scriptMode
                            scope.launch {
                                val detected = withContext(Dispatchers.IO) {
                                    var cropped: Bitmap? = null
                                    isOcrRunning.set(true)
                                    try {
                                        // Copy the cropped region under bitmapLock so onDispose can never recycle mid-copy
                                        cropped = synchronized(bitmapLock) {
                                            val bmp = displayBitmap
                                            if (isDisposed.get() || bmp == null || bmp.isRecycled) {
                                                null
                                            } else {
                                                val pxLeft = (snapLeft * bmp.width).toInt().coerceIn(0, max(0, bmp.width - 2))
                                                val pxTop = (snapTop * bmp.height).toInt().coerceIn(0, max(0, bmp.height - 2))
                                                val pxWidth = ((snapRight - snapLeft) * bmp.width).toInt().coerceIn(2, bmp.width - pxLeft)
                                                val pxHeight = ((snapBottom - snapTop) * bmp.height).toInt().coerceIn(2, bmp.height - pxTop)
                                                Bitmap.createBitmap(bmp, pxLeft, pxTop, pxWidth, pxHeight)
                                            }
                                        }
                                        val safeCropped = cropped ?: return@withContext ""
                                        if (isDisposed.get()) return@withContext ""

                                        ocrProcessor.recognizeBitmap(
                                            bitmap = safeCropped,
                                            forceHighContrastFallback = true,
                                            preferDevanagariIfPresent = snapScript != OcrScriptMode.ENGLISH_MATH
                                        )
                                    } catch (t: Throwable) {
                                        Logger.e("Gallery cropped OCR failed", t as? Exception ?: Exception(t), "GalleryCropScreen")
                                        ""
                                    } finally {
                                        isOcrRunning.set(false)
                                        runCatching {
                                            if (cropped != null && !cropped.isRecycled) {
                                                cropped.recycle()
                                            }
                                        }
                                        if (isDisposed.get()) {
                                            runCatching { ocrProcessor.close() }
                                            val remaining = synchronized(bitmapLock) {
                                                val list = allocatedBitmaps.toList()
                                                allocatedBitmaps.clear()
                                                list
                                            }
                                            remaining.forEach { bmp ->
                                                if (!bmp.isRecycled) runCatching { bmp.recycle() }
                                            }
                                        }
                                    }
                                }

                                if (isDisposed.get()) return@launch
                                isScanning = false
                                if (detected.isNotBlank()) {
                                    onSolveEquation(detected)
                                } else {
                                    Toast.makeText(
                                        context,
                                        if (isHindi) "चुने हुए हिस्से में समीकरण स्पष्ट नहीं मिला। बॉक्स थोड़ा बड़ा करें या घुमाएँ।"
                                        else "No equation clearly read in selection. Try adjusting the crop box or rotating.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        },
                        enabled = !isScanning && displayBitmap != null,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("gallery_crop_scan_btn")
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = if (isHindi) "समीकरण पढ़ा जा रहा है..." else "Reading equation...",
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isHindi) "क्रॉप किया भाग स्कैन और हल करें" else "Scan & Solve Cropped Area",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
