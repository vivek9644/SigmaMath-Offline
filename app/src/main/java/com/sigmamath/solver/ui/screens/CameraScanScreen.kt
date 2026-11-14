package com.sigmamath.solver.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.sigmamath.solver.R
import com.sigmamath.solver.core.util.AppHaptics
import com.sigmamath.solver.core.util.ImageOptimizationUtil
import com.sigmamath.solver.ui.theme.DimensConstants
import com.sigmamath.solver.ui.viewmodel.MathViewModel
import java.util.concurrent.Executors

enum class ScanFilterOption(val titleRes: Int) {
    AUTO(R.string.camera_filter_auto),
    BLACK_WHITE(R.string.camera_filter_bw),
    ORIGINAL(R.string.camera_filter_original)
}

data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

data class DetectedLiveBox(
    val id: String,
    val text: String,
    val normalizedBox: NormalizedRect
)

class SafeCameraExecutor : java.util.concurrent.Executor {
    @Volatile
    private var isDisposed = false
    private var executorService = Executors.newSingleThreadExecutor()

    fun getExecutor(): java.util.concurrent.ExecutorService {
        synchronized(this) {
            if (executorService.isShutdown || executorService.isTerminated) {
                executorService = Executors.newSingleThreadExecutor()
                isDisposed = false
            }
            return executorService
        }
    }

    override fun execute(command: Runnable) {
        synchronized(this) {
            if (!isDisposed) {
                try {
                    getExecutor().execute(command)
                } catch (_: java.util.concurrent.RejectedExecutionException) {
                    // Suppress during unbinding/teardown
                }
            }
        }
    }

    fun shutdown() {
        synchronized(this) {
            isDisposed = true
            try {
                executorService.shutdown()
            } catch (_: Exception) {}
        }
    }
}

class SafeTextRecognizerHolder {
    private var client: com.google.mlkit.vision.text.TextRecognizer? = null

    fun getClient(): com.google.mlkit.vision.text.TextRecognizer {
        synchronized(this) {
            var c = client
            if (c == null) {
                c = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                client = c
            }
            return c
        }
    }

    fun close() {
        synchronized(this) {
            try {
                client?.close()
            } catch (_: Exception) {}
            client = null
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScanScreen(
    viewModel: MathViewModel,
    onNavigateBack: () -> Unit = {},
    onSolveEquation: (equation: String) -> Unit,
    showTopBar: Boolean = true
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val language by viewModel.language.collectAsState()
    val isHindi = language == "hi"

    BackHandler(onBack = onNavigateBack)

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasCameraPermission = isGranted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var selectedFilter by remember { mutableStateOf(ScanFilterOption.AUTO) }
    var isFlashEnabled by remember { mutableStateOf(false) }
    var detectedBoxes by remember { mutableStateOf<List<DetectedLiveBox>>(emptyList()) }
    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isProcessingImage by remember { mutableStateOf(false) }
    var processingMessage by remember { mutableStateOf<String?>(null) }

    // Safe lifecycle-guarded Camera Executor and MLKit Recognizer
    val cameraExecutor = remember { SafeCameraExecutor() }
    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var cameraControlRef by remember { mutableStateOf<CameraControl?>(null) }
    val textRecognizerHolder = remember { SafeTextRecognizerHolder() }

    // Gallery Picker Launcher (100% On-Device ML Kit OCR)
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isProcessingImage = true
            processingMessage = context.getString(R.string.camera_processing_vision)
            cameraExecutor.execute {
                var rawBitmap: Bitmap? = null
                var filtered: Bitmap? = null
                var enhanced: Bitmap? = null
                try {
                    rawBitmap = ImageOptimizationUtil.decodeSampledBitmapFromUri(
                        context = context,
                        uri = uri,
                        reqWidth = 1080,
                        reqHeight = 1920
                    )

                    if (rawBitmap != null) {
                        val processedBitmap = applyScanFilter(rawBitmap, selectedFilter)
                        filtered = processedBitmap
                        val inputImg = InputImage.fromBitmap(processedBitmap, 0)
                        val firstText = try {
                            com.google.android.gms.tasks.Tasks.await(
                                textRecognizerHolder.getClient().process(inputImg)
                            ).text.trim()
                        } catch (_: Exception) {
                            ""
                        }

                        var finalText = firstText
                        if (finalText.isBlank() || ImageOptimizationUtil.isLikelyGarbledOcr(finalText)) {
                            enhanced = ImageOptimizationUtil.enhanceLowLightAndNotebook(rawBitmap)
                            val retryImg = InputImage.fromBitmap(enhanced, 0)
                            val retryText = try {
                                com.google.android.gms.tasks.Tasks.await(
                                    textRecognizerHolder.getClient().process(retryImg)
                                ).text.trim()
                            } catch (_: Exception) {
                                ""
                            }
                            if (retryText.isNotBlank() && !ImageOptimizationUtil.isLikelyGarbledOcr(retryText)) {
                                finalText = retryText
                            }
                        }

                        val cleanText = if (ImageOptimizationUtil.isLikelyGarbledOcr(finalText)) "" else finalText
                        Handler(Looper.getMainLooper()).post {
                            isProcessingImage = false
                            processingMessage = null
                            if (cleanText.isNotBlank()) {
                                AppHaptics.success(context)
                                onSolveEquation(cleanText)
                            } else {
                                AppHaptics.error(context)
                                Toast.makeText(
                                    context,
                                    if (isHindi) "फोटो में गणित का समीकरण स्पष्ट नहीं पढ़ा जा सका। कृपया साफ फोटो चुनें या टाइप करें।" else "Could not clearly read equation from photo. Please try a clearer image or type it.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    } else {
                        Handler(Looper.getMainLooper()).post {
                            isProcessingImage = false
                            processingMessage = null
                            AppHaptics.error(context)
                            Toast.makeText(
                                context,
                                if (isHindi) "गैलरी से फ़ोटो लोड नहीं हो सकी" else "Could not load image from gallery",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                } catch (e: Exception) {
                    Handler(Looper.getMainLooper()).post {
                        isProcessingImage = false
                        processingMessage = null
                        AppHaptics.error(context)
                        Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                } finally {
                    try {
                        if (enhanced != null && enhanced !== rawBitmap && enhanced !== filtered && !enhanced.isRecycled) {
                            enhanced.recycle()
                        }
                        if (filtered != null && filtered !== rawBitmap && !filtered.isRecycled) {
                            filtered.recycle()
                        }
                        if (rawBitmap != null && !rawBitmap.isRecycled) {
                            rawBitmap.recycle()
                        }
                    } catch (_: Exception) {}
                }
            }
        }
    }

    LaunchedEffect(isFlashEnabled) {
        try {
            cameraControlRef?.enableTorch(isFlashEnabled)
        } catch (_: Exception) {}
    }

    DisposableEffect(lifecycleOwner) {
        onDispose {
            try {
                cameraControlRef?.enableTorch(false)
                cameraProviderRef?.unbindAll()
                textRecognizerHolder.close()
                cameraExecutor.shutdown()
            } catch (e: Exception) {
                Log.e("CameraCleanup", "Error during camera executor cleanup", e)
            }
        }
    }

    Scaffold(
        topBar = {
            if (showTopBar) {
                TopAppBar(
                    title = {
                        Text(
                            text = if (isHindi) "स्मार्ट कैमरा OCR स्कैन" else "Smart Camera OCR Scan",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = if (isHindi) "पीछे जाएँ" else "Back"
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { isFlashEnabled = !isFlashEnabled }) {
                            Icon(
                                imageVector = if (isFlashEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                contentDescription = if (isHindi) "फ़्लैश टॉगल" else "Toggle Flash",
                                tint = if (isFlashEnabled) Color(0xFFFFD700) else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Black.copy(alpha = 0.7f),
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White
                    )
                )
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(Color.Black)
        ) {
            if (!hasCameraPermission) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = if (isHindi) "गणित के समीकरणों को सीधे स्कैन करने के लिए कैमरा अनुमति आवश्यक है।" else "Camera permission is required to scan math problems directly.",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                        Text(if (isHindi) "कैमरा अनुमति दें" else "Grant Camera Permission")
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isHindi) "गैलरी से फ़ोटो चुनें" else "Choose from Gallery")
                    }
                }
            } else {
                // Live Camera Preview with OCR Box Overlay
                var imageCaptureUseCase by remember { mutableStateOf<ImageCapture?>(null) }

                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)

                        cameraProviderFuture.addListener({
                            val cameraProvider = cameraProviderFuture.get()
                            cameraProviderRef = cameraProvider

                            val preview = Preview.Builder().build().also {
                                it.setSurfaceProvider(previewView.surfaceProvider)
                            }

                            val imageCapture = ImageCapture.Builder()
                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                .build()
                            imageCaptureUseCase = imageCapture

                            val imageAnalysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()

                            var lastAnalyzedTimestamp = 0L
                            val isAnalyzingFrame = java.util.concurrent.atomic.AtomicBoolean(false)

                            imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                val currentTimestamp = System.currentTimeMillis()
                                if (isProcessingImage || currentTimestamp - lastAnalyzedTimestamp < 300L || !isAnalyzingFrame.compareAndSet(false, true)) {
                                    imageProxy.close()
                                    return@setAnalyzer
                                }
                                lastAnalyzedTimestamp = currentTimestamp

                                try {
                                    @Suppress("UnsafeOptInUsageError")
                                    val mediaImage = imageProxy.image
                                    if (mediaImage != null) {
                                        val inputImage = InputImage.fromMediaImage(
                                            mediaImage,
                                            imageProxy.imageInfo.rotationDegrees
                                        )
                                        val imgW = inputImage.width.toFloat()
                                        val imgH = inputImage.height.toFloat()

                                         textRecognizerHolder.getClient().process(inputImage)
                                            .addOnSuccessListener { visionText ->
                                                val boxes = mutableListOf<DetectedLiveBox>()
                                                for (block in visionText.textBlocks) {
                                                    val text = block.text.trim()
                                                    val rect = block.boundingBox
                                                    if (text.isNotEmpty() && rect != null && imgW > 0 && imgH > 0) {
                                                        val normLeft = rect.left / imgW
                                                        val normTop = rect.top / imgH
                                                        val normRight = rect.right / imgW
                                                        val normBottom = rect.bottom / imgH

                                                        if (normLeft >= 0f && normRight <= 1f &&
                                                            normTop >= 0f && normBottom <= 1f &&
                                                            normRight > normLeft && normBottom > normTop
                                                        ) {
                                                            boxes.add(
                                                                DetectedLiveBox(
                                                                    id = "${rect.left}_${rect.top}",
                                                                    text = text,
                                                                    normalizedBox = NormalizedRect(
                                                                        normLeft, normTop, normRight, normBottom
                                                                    )
                                                                )
                                                            )
                                                        }
                                                    }
                                                }
                                                Handler(Looper.getMainLooper()).post {
                                                    detectedBoxes = boxes
                                                }
                                            }
                                            .addOnCompleteListener {
                                                try {
                                                    imageProxy.close()
                                                } finally {
                                                    isAnalyzingFrame.set(false)
                                                }
                                            }
                                    } else {
                                        imageProxy.close()
                                        isAnalyzingFrame.set(false)
                                    }
                                } catch (e: Exception) {
                                    Log.e("CameraAnalyzer", "Analyzer frame error", e)
                                    try {
                                        imageProxy.close()
                                    } finally {
                                        isAnalyzingFrame.set(false)
                                    }
                                }
                            }

                            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

                            try {
                                cameraProvider.unbindAll()
                                val camera = cameraProvider.bindToLifecycle(
                                    lifecycleOwner,
                                    cameraSelector,
                                    preview,
                                    imageCapture,
                                    imageAnalysis
                                )
                                cameraControlRef = camera.cameraControl
                            } catch (exc: Exception) {
                                Log.e("CameraScan", "Use case binding failed", exc)
                            }
                        }, ContextCompat.getMainExecutor(ctx))

                        previewView
                    },
                    onRelease = {
                        try {
                            cameraControlRef?.enableTorch(false)
                            cameraProviderRef?.unbindAll()
                        } catch (_: Exception) {}
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Live Box Validation & Tap-to-Solve Overlay Drawing
                val primaryColor = MaterialTheme.colorScheme.primary
                val accentColor = Color(0xFFFFD700)
                var selectedBoxId by remember { mutableStateOf<String?>(null) }

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(detectedBoxes) {
                            detectTapGestures { tapOffset ->
                                val canvasW = size.width
                                val canvasH = size.height
                                if (canvasW > 0 && canvasH > 0) {
                                    val tapNormX = tapOffset.x / canvasW
                                    val tapNormY = tapOffset.y / canvasH

                                    val tappedBox = detectedBoxes.firstOrNull { box ->
                                        tapNormX >= box.normalizedBox.left - 0.04f &&
                                        tapNormX <= box.normalizedBox.right + 0.04f &&
                                        tapNormY >= box.normalizedBox.top - 0.04f &&
                                        tapNormY <= box.normalizedBox.bottom + 0.04f
                                    }
                                    if (tappedBox != null) {
                                        selectedBoxId = tappedBox.id
                                        AppHaptics.heavyClick(context)
                                        onSolveEquation(tappedBox.text)
                                    }
                                }
                            }
                        }
                ) {
                    val canvasW = size.width
                    val canvasH = size.height

                    // 1. Central Viewfinder Reticle
                    val reticleW = canvasW * 0.86f
                    val reticleH = canvasH * 0.36f
                    val reticleLeft = (canvasW - reticleW) / 2f
                    val reticleTop = (canvasH - reticleH) / 2.3f.coerceAtLeast(0f)
                    val cornerLen = 28.dp.toPx()
                    val strokeW = 3.dp.toPx()
                    val reticleColor = Color.White.copy(alpha = 0.85f)

                    // Top-Left Corner
                    drawLine(reticleColor, androidx.compose.ui.geometry.Offset(reticleLeft, reticleTop), androidx.compose.ui.geometry.Offset(reticleLeft + cornerLen, reticleTop), strokeWidth = strokeW)
                    drawLine(reticleColor, androidx.compose.ui.geometry.Offset(reticleLeft, reticleTop), androidx.compose.ui.geometry.Offset(reticleLeft, reticleTop + cornerLen), strokeWidth = strokeW)

                    // Top-Right Corner
                    drawLine(reticleColor, androidx.compose.ui.geometry.Offset(reticleLeft + reticleW, reticleTop), androidx.compose.ui.geometry.Offset(reticleLeft + reticleW - cornerLen, reticleTop), strokeWidth = strokeW)
                    drawLine(reticleColor, androidx.compose.ui.geometry.Offset(reticleLeft + reticleW, reticleTop), androidx.compose.ui.geometry.Offset(reticleLeft + reticleW, reticleTop + cornerLen), strokeWidth = strokeW)

                    // Bottom-Left Corner
                    drawLine(reticleColor, androidx.compose.ui.geometry.Offset(reticleLeft, reticleTop + reticleH), androidx.compose.ui.geometry.Offset(reticleLeft + cornerLen, reticleTop + reticleH), strokeWidth = strokeW)
                    drawLine(reticleColor, androidx.compose.ui.geometry.Offset(reticleLeft, reticleTop + reticleH), androidx.compose.ui.geometry.Offset(reticleLeft, reticleTop + reticleH - cornerLen), strokeWidth = strokeW)

                    // Bottom-Right Corner
                    drawLine(reticleColor, androidx.compose.ui.geometry.Offset(reticleLeft + reticleW, reticleTop + reticleH), androidx.compose.ui.geometry.Offset(reticleLeft + reticleW - cornerLen, reticleTop + reticleH), strokeWidth = strokeW)
                    drawLine(reticleColor, androidx.compose.ui.geometry.Offset(reticleLeft + reticleW, reticleTop + reticleH), androidx.compose.ui.geometry.Offset(reticleLeft + reticleW, reticleTop + reticleH - cornerLen), strokeWidth = strokeW)

                    // 2. Detected Live Math Boxes with interactive highlight
                    detectedBoxes.forEach { box ->
                        val isValidBox = box.normalizedBox.run {
                            left >= 0f && right <= 1f &&
                            top >= 0f && bottom <= 1f &&
                            right > left && bottom > top
                        }

                        if (isValidBox) {
                            val rectLeft = canvasW * box.normalizedBox.left
                            val rectTop = canvasH * box.normalizedBox.top
                            val rectRight = canvasW * box.normalizedBox.right
                            val rectBottom = canvasH * box.normalizedBox.bottom
                            val isSelected = box.id == selectedBoxId

                            // Semi-transparent highlight fill
                            drawRect(
                                color = if (isSelected) accentColor.copy(alpha = 0.25f) else primaryColor.copy(alpha = 0.12f),
                                topLeft = androidx.compose.ui.geometry.Offset(rectLeft, rectTop),
                                size = androidx.compose.ui.geometry.Size(
                                    rectRight - rectLeft,
                                    rectBottom - rectTop
                                )
                            )

                            // Clean outline border
                            drawRect(
                                color = if (isSelected) accentColor else primaryColor,
                                topLeft = androidx.compose.ui.geometry.Offset(rectLeft, rectTop),
                                size = androidx.compose.ui.geometry.Size(
                                    rectRight - rectLeft,
                                    rectBottom - rectTop
                                ),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = if (isSelected) 4.dp.toPx() else 2.5.dp.toPx())
                            )
                        }
                    }
                }

                // Overlay Controls (Filters + Capture & Gallery Buttons + Detected List)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Top Prompt
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.Black.copy(alpha = 0.65f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    Icons.Default.Bolt,
                                    contentDescription = null,
                                    tint = Color(0xFFFFD700),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = processingMessage ?: (if (isHindi) "गणित के समीकरण को फ़्रेम के बीच में रखें" else "Align equation inside frame"),
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }

                    // Bottom Panel
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Detected Math Blocks Selector Sheet
                        if (detectedBoxes.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.Black.copy(alpha = 0.8f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = if (isHindi) "पहचाने गए सवाल (${detectedBoxes.size})" else "Detected Math Problems (${detectedBoxes.size})",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(detectedBoxes.take(5)) { box ->
                                            SuggestionChip(
                                                onClick = { onSolveEquation(box.text) },
                                                label = {
                                                    Text(
                                                        text = box.text.take(20),
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        maxLines = 1
                                                    )
                                                },
                                                colors = SuggestionChipDefaults.suggestionChipColors(
                                                    containerColor = MaterialTheme.colorScheme.primaryContainer
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Filter Selection Row
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            items(ScanFilterOption.values()) { filter ->
                                val isSelected = filter == selectedFilter
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.6f),
                                    modifier = Modifier.clickable {
                                        AppHaptics.tick(context)
                                        selectedFilter = filter
                                    }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }
                                        val filterName = if (isHindi) {
                                            when (filter) {
                                                ScanFilterOption.AUTO -> "ऑटो एन्हांस"
                                                ScanFilterOption.BLACK_WHITE -> "श्वेत-श्याम (B&W)"
                                                ScanFilterOption.ORIGINAL -> "मूल (Original)"
                                            }
                                        } else {
                                            when (filter) {
                                                ScanFilterOption.AUTO -> "Auto Enhance"
                                                ScanFilterOption.BLACK_WHITE -> "B & W"
                                                ScanFilterOption.ORIGINAL -> "Original"
                                            }
                                        }
                                        Text(
                                            text = filterName,
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Capture Controls Row (Gallery Button + Shutter Button + AI Vision Button)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Gallery Photo Picker Button
                            IconButton(
                                onClick = {
                                    AppHaptics.click(context)
                                    galleryLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .size(52.dp)
                                    .background(Color.White.copy(alpha = 0.2f), CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PhotoLibrary,
                                    contentDescription = "Pick from Gallery",
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }

                            // Capture Shutter Button
                            FloatingActionButton(
                                onClick = {
                                    val captureUseCase = imageCaptureUseCase ?: return@FloatingActionButton
                                    AppHaptics.heavyClick(context)
                                    isProcessingImage = true
                                    processingMessage = if (isHindi) "ऑफ़लाइन OCR विश्लेषण..." else "Scanning math offline..."

                                    captureUseCase.takePicture(
                                        cameraExecutor,
                                        object : ImageCapture.OnImageCapturedCallback() {
                                            override fun onCaptureSuccess(imageProxy: ImageProxy) {
                                                val bitmap = imageProxyToBitmap(imageProxy)
                                                if (bitmap != null) {
                                                    var filtered: Bitmap? = null
                                                    var enhanced: Bitmap? = null
                                                    try {
                                                        filtered = applyScanFilter(bitmap, selectedFilter)
                                                        val inputImg = InputImage.fromBitmap(filtered, 0)
                                                        val firstText = try {
                                                            com.google.android.gms.tasks.Tasks.await(
                                                                textRecognizerHolder.getClient().process(inputImg)
                                                            ).text.trim()
                                                        } catch (_: Exception) {
                                                            ""
                                                        }

                                                        var finalText = firstText
                                                        if (finalText.isBlank() || ImageOptimizationUtil.isLikelyGarbledOcr(finalText)) {
                                                            enhanced = ImageOptimizationUtil.enhanceLowLightAndNotebook(bitmap)
                                                            val retryImg = InputImage.fromBitmap(enhanced, 0)
                                                            val retryText = try {
                                                                com.google.android.gms.tasks.Tasks.await(
                                                                    textRecognizerHolder.getClient().process(retryImg)
                                                                ).text.trim()
                                                            } catch (_: Exception) {
                                                                ""
                                                            }
                                                            if (retryText.isNotBlank() && !ImageOptimizationUtil.isLikelyGarbledOcr(retryText)) {
                                                                finalText = retryText
                                                            }
                                                        }

                                                        val cleanText = if (ImageOptimizationUtil.isLikelyGarbledOcr(finalText)) "" else finalText
                                                        Handler(Looper.getMainLooper()).post {
                                                            isProcessingImage = false
                                                            processingMessage = null
                                                            if (cleanText.isNotBlank()) {
                                                                AppHaptics.success(context)
                                                                onSolveEquation(cleanText)
                                                            } else {
                                                                AppHaptics.error(context)
                                                                Toast.makeText(
                                                                    context,
                                                                    if (isHindi) "समीकरण पढ़ा नहीं जा सका। कृपया बेहतर रोशनी में फ़ोटो लें।" else "Could not read equation clearly. Please retry in better light.",
                                                                    Toast.LENGTH_LONG
                                                                ).show()
                                                            }
                                                        }
                                                    } finally {
                                                        try {
                                                            if (enhanced != null && enhanced !== bitmap && enhanced !== filtered && !enhanced.isRecycled) {
                                                                enhanced.recycle()
                                                            }
                                                            if (filtered != null && filtered !== bitmap && !filtered.isRecycled) {
                                                                filtered.recycle()
                                                            }
                                                            if (!bitmap.isRecycled) bitmap.recycle()
                                                        } catch (_: Exception) {}
                                                    }
                                                } else {
                                                    Handler(Looper.getMainLooper()).post {
                                                        isProcessingImage = false
                                                        processingMessage = null
                                                        AppHaptics.error(context)
                                                    }
                                                }
                                            }

                                            override fun onError(exception: ImageCaptureException) {
                                                Handler(Looper.getMainLooper()).post {
                                                    isProcessingImage = false
                                                    processingMessage = null
                                                    AppHaptics.error(context)
                                                    Log.e("CameraScan", "Capture failed: ${exception.message}", exception)
                                                }
                                            }
                                        }
                                    )
                                },
                                containerColor = Color.White,
                                contentColor = Color.Black,
                                shape = CircleShape,
                                modifier = Modifier.size(68.dp)
                            ) {
                                if (isProcessingImage) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(30.dp),
                                        color = Color.Black,
                                        strokeWidth = 3.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Camera,
                                        contentDescription = "Capture Math",
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }

                            // Instant On-Device High-Contrast OCR Shutter
                            IconButton(
                                onClick = {
                                    val captureUseCase = imageCaptureUseCase ?: return@IconButton
                                    AppHaptics.heavyClick(context)
                                    isProcessingImage = true
                                    processingMessage = context.getString(R.string.camera_processing_vision)

                                    captureUseCase.takePicture(
                                        cameraExecutor,
                                        object : ImageCapture.OnImageCapturedCallback() {
                                            override fun onCaptureSuccess(imageProxy: ImageProxy) {
                                                val bitmap = imageProxyToBitmap(imageProxy)
                                                if (bitmap != null) {
                                                    var enhanced: Bitmap? = null
                                                    try {
                                                        enhanced = ImageOptimizationUtil.enhanceLowLightAndNotebook(bitmap)
                                                        val inputImg = InputImage.fromBitmap(enhanced, 0)
                                                        val recognized = try {
                                                            com.google.android.gms.tasks.Tasks.await(
                                                                textRecognizerHolder.getClient().process(inputImg)
                                                            ).text.trim()
                                                        } catch (_: Exception) {
                                                            ""
                                                        }
                                                        val cleanText = if (ImageOptimizationUtil.isLikelyGarbledOcr(recognized)) "" else recognized
                                                        Handler(Looper.getMainLooper()).post {
                                                            isProcessingImage = false
                                                            processingMessage = null
                                                            if (cleanText.isNotBlank()) {
                                                                AppHaptics.success(context)
                                                                onSolveEquation(cleanText)
                                                            } else {
                                                                AppHaptics.error(context)
                                                                Toast.makeText(
                                                                    context,
                                                                    if (isHindi) "स्पष्ट पाठ नहीं मिला, कृपया पुनः स्कैन करें।" else "No clear math text found. Please scan again.",
                                                                    Toast.LENGTH_LONG
                                                                ).show()
                                                            }
                                                        }
                                                    } finally {
                                                        try {
                                                            if (enhanced != null && enhanced !== bitmap && !enhanced.isRecycled) {
                                                                enhanced.recycle()
                                                            }
                                                            if (!bitmap.isRecycled) bitmap.recycle()
                                                        } catch (_: Exception) {}
                                                    }
                                                } else {
                                                    Handler(Looper.getMainLooper()).post {
                                                        isProcessingImage = false
                                                        processingMessage = null
                                                        AppHaptics.error(context)
                                                    }
                                                }
                                            }

                                            override fun onError(exception: ImageCaptureException) {
                                                Handler(Looper.getMainLooper()).post {
                                                    isProcessingImage = false
                                                    processingMessage = null
                                                    AppHaptics.error(context)
                                                }
                                            }
                                        }
                                    )
                                },
                                modifier = Modifier
                                    .size(52.dp)
                                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Bolt,
                                    contentDescription = if (isHindi) "त्वरित OCR स्कैन" else "Instant OCR Scan",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }
            }
        }
    }
}

/**
 * Converts ImageProxy to Bitmap with Graceful Degradation & OutOfMemoryError protection.
 */
private fun imageProxyToBitmap(imageProxy: ImageProxy): Bitmap? {
    return try {
        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        val buffer = imageProxy.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)

        val rawBitmap = com.sigmamath.solver.core.util.ImageOptimizationUtil.decodeSampledBitmapFromByteArray(
            bytes = bytes,
            reqWidth = 1080,
            reqHeight = 1920
        ) ?: return null

        val matrix = Matrix().apply {
            postRotate(rotationDegrees.toFloat())
        }
        val rotated = Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
        if (rotated !== rawBitmap && !rawBitmap.isRecycled) {
            rawBitmap.recycle()
        }
        rotated
    } catch (e: OutOfMemoryError) {
        Log.e("ImageCapture", "Out of memory during bitmap conversion", e)
        null
    } catch (e: Exception) {
        Log.e("ImageCapture", "Bitmap conversion failed", e)
        null
    } finally {
        imageProxy.close()
    }
}

/**
 * Applies ImageFilter selection (Auto Low-Light & Notebook Enhance, Black & White contrast, Original).
 */
private fun applyScanFilter(bitmap: Bitmap, filter: ScanFilterOption): Bitmap {
    return when (filter) {
        ScanFilterOption.ORIGINAL -> bitmap
        ScanFilterOption.BLACK_WHITE -> {
            try {
                val bwBitmap = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bwBitmap)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                val cm = ColorMatrix().apply {
                    setSaturation(0f) // Convert to Grayscale
                }
                // High contrast document threshold matrix
                val contrast = 1.5f
                val translate = ((-0.5f * contrast + 0.5f) * 255f) + 20f
                val contrastMatrix = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast, 0f, 0f, translate,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                cm.postConcat(contrastMatrix)
                paint.colorFilter = ColorMatrixColorFilter(cm)
                canvas.drawBitmap(bitmap, 0f, 0f, paint)
                bwBitmap
            } catch (e: Exception) {
                bitmap
            }
        }
        ScanFilterOption.AUTO -> {
            com.sigmamath.solver.core.util.ImageOptimizationUtil.enhanceLowLightAndNotebook(bitmap)
        }
    }
}
