package com.sigmamath.solver.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.sigmamath.solver.core.util.Logger
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.ViewHeadline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.sigmamath.solver.R
import com.sigmamath.solver.core.util.ImageOptimizationUtil
import com.sigmamath.solver.core.util.MathOcrProcessor
import com.sigmamath.solver.ui.viewmodel.MathViewModel
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

enum class ScanFilterOption(val titleRes: Int) {
    AUTO(R.string.camera_filter_auto),
    BLACK_WHITE(R.string.camera_filter_bw),
    ORIGINAL(R.string.camera_filter_original)
}

enum class CameraScanScope {
    RETICLE_CROP,
    WORD_PROBLEM_CROP,
    FULL_FRAME
}

enum class OcrScriptMode {
    AUTO_DUAL,
    HINDI_DEVANAGARI,
    ENGLISH_MATH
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
    val normalizedBox: NormalizedRect,
    val isHindiScript: Boolean = false
)

/**
 * Single source of truth for viewfinder reticle normalized coordinates `[0..1]` in PreviewView space.
 * Both the Canvas reticle overlay AND [cropReticleRegion] consume this exact rectangle so there is
 * zero alignment drift across 20:9 phones, 16:9 phones, foldables, or 4:3 tablets.
 */
private fun reticleNormalizedRectFor(scope: CameraScanScope): NormalizedRect {
    return when (scope) {
        CameraScanScope.RETICLE_CROP -> NormalizedRect(
            left = 0.07f,
            top = 0.27f,
            right = 0.93f,
            bottom = 0.49f
        )
        CameraScanScope.WORD_PROBLEM_CROP -> NormalizedRect(
            left = 0.06f,
            top = 0.20f,
            right = 0.94f,
            bottom = 0.56f
        )
        CameraScanScope.FULL_FRAME -> NormalizedRect(0f, 0f, 1f, 1f)
    }
}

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

sealed class CameraScanState {
    object LiveScanning : CameraScanState()
    data class Processing(val message: String) : CameraScanState()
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
    val language by viewModel.language.collectAsStateWithLifecycle()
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
    var scanScope by remember { mutableStateOf(CameraScanScope.RETICLE_CROP) }
    // Default to fast Math/En equation mode (2x faster & avoids Devanagari misreads on algebra);
    // users can switch to Auto (Hi+En) or Hindi OCR in 1 tap at the top bar.
    var scriptMode by remember { mutableStateOf(OcrScriptMode.ENGLISH_MATH) }
    var isFlashEnabled by remember { mutableStateOf(false) }
    var hasFlashUnit by remember { mutableStateOf(true) }
    var zoomLevel by remember { mutableFloatStateOf(1f) }
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }
    var detectedBoxes by remember { mutableStateOf<List<DetectedLiveBox>>(emptyList()) }
    var scanState by remember { mutableStateOf<CameraScanState>(CameraScanState.LiveScanning) }
    var previewViewSize by remember { mutableStateOf(IntSize.Zero) }
    val isProcessingImage = scanState is CameraScanState.Processing
    val processingMessage = (scanState as? CameraScanState.Processing)?.message

    // Dedicated executors: analysis frames never starve or deadlock high-res photo capture / gallery OCR
    val analysisExecutor = remember { SafeCameraExecutor() }
    val captureExecutor = remember { SafeCameraExecutor() }
    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var cameraControlRef by remember { mutableStateOf<CameraControl?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    val ocrProcessor = remember { MathOcrProcessor() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val isDisposed = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val latestIsProcessing by rememberUpdatedState(isProcessingImage)
    val latestSelectedFilter by rememberUpdatedState(selectedFilter)
    val latestScanScope by rememberUpdatedState(scanScope)
    val latestScriptMode by rememberUpdatedState(scriptMode)
    val latestPreviewSize by rememberUpdatedState(previewViewSize)

    // Auto-clear visual focus ring after 1 second
    LaunchedEffect(focusTapOffset) {
        if (focusTapOffset != null) {
            kotlinx.coroutines.delay(950L)
            focusTapOffset = null
        }
    }

    // Gallery Picker Launcher (On-Device Dual-Script ML Kit OCR)
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && !latestIsProcessing && !isDisposed.get()) {
            scanState = CameraScanState.Processing(context.getString(R.string.camera_processing_vision))
            val activeFilter = latestSelectedFilter
            val activeScript = latestScriptMode
            captureExecutor.execute {
                var rawBitmap: Bitmap? = null
                try {
                    rawBitmap = ImageOptimizationUtil.decodeSampledBitmapFromUri(
                        context = context,
                        uri = uri,
                        reqWidth = 1080,
                        reqHeight = 1920
                    )

                    if (rawBitmap != null) {
                        val cleanText = runFilteredOfflineOcr(
                            bitmap = rawBitmap,
                            filter = activeFilter,
                            ocrProcessor = ocrProcessor,
                            preferDevanagari = activeScript != OcrScriptMode.ENGLISH_MATH,
                            forceHighContrastFallback = true
                        )
                        mainHandler.post {
                            if (isDisposed.get()) return@post
                            scanState = CameraScanState.LiveScanning
                            if (cleanText.isNotBlank()) {
                                onSolveEquation(cleanText)
                            } else {
                                Toast.makeText(
                                    context,
                                    if (isHindi) "फोटो में गणित का समीकरण स्पष्ट नहीं पढ़ा जा सका। कृपया साफ फोटो चुनें या टाइप करें।"
                                    else "Could not clearly read equation from photo. Please try a clearer image or type it.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    } else {
                        mainHandler.post {
                            if (isDisposed.get()) return@post
                            scanState = CameraScanState.LiveScanning
                            Toast.makeText(
                                context,
                                if (isHindi) "गैलरी से फ़ोटो लोड नहीं हो सकी" else "Could not load image from gallery",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                } catch (e: Exception) {
                    Logger.e("Gallery OCR error", e, "CameraScanScreen")
                    mainHandler.post {
                        if (isDisposed.get()) return@post
                        scanState = CameraScanState.LiveScanning
                        Toast.makeText(
                            context,
                            if (isHindi) "फोटो स्कैन करने में समस्या आई। कृपया पुनः प्रयास करें।"
                            else "Could not scan the selected photo. Please try again.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } finally {
                    try {
                        if (rawBitmap != null && !rawBitmap.isRecycled) {
                            rawBitmap.recycle()
                        }
                    } catch (_: Exception) {}
                }
            }
        }
    }

    LaunchedEffect(isFlashEnabled, cameraControlRef) {
        try {
            cameraControlRef?.enableTorch(isFlashEnabled)
        } catch (_: Exception) {}
    }

    LaunchedEffect(zoomLevel, cameraControlRef) {
        try {
            cameraControlRef?.setZoomRatio(zoomLevel)
        } catch (_: Exception) {}
    }

    DisposableEffect(lifecycleOwner) {
        onDispose {
            isDisposed.set(true)
            mainHandler.removeCallbacksAndMessages(null)
            try {
                cameraControlRef?.enableTorch(false)
                cameraProviderRef?.unbindAll()
                ocrProcessor.close()
                analysisExecutor.shutdown()
                captureExecutor.shutdown()
            } catch (e: Exception) {
                Logger.e("Error during camera executor cleanup", e, "CameraCleanup")
            }
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "ReticleLaser")
    val laserProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "LaserSweep"
    )

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (showTopBar) {
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    title = {
                        Column {
                            Text(
                                text = if (isHindi) "कैमरा स्कैन" else "Camera Scan",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when (scriptMode) {
                                    OcrScriptMode.AUTO_DUAL -> if (isHindi) "हिंदी + गणित डुअल" else "Hindi + Math Dual"
                                    OcrScriptMode.HINDI_DEVANAGARI -> if (isHindi) "हिंदी OCR मोड" else "Hindi OCR Mode"
                                    OcrScriptMode.ENGLISH_MATH -> if (isHindi) "फ़ास्ट समीकरण मोड" else "Fast Math Mode"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF38BDF8),
                                maxLines = 1
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = if (isHindi) "पीछे जाएँ" else "Back"
                            )
                        }
                    },
                    actions = {
                        // Quick 1x / 1.5x / 2x Zoom pill
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .heightIn(min = 36.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    zoomLevel = when {
                                        zoomLevel < 1.3f -> 1.5f
                                        zoomLevel < 1.8f -> 2.0f
                                        else -> 1.0f
                                    }
                                }
                                .testTag("camera_zoom_btn")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "${if (zoomLevel == 1f) "1" else if (zoomLevel == 2f) "2" else "1.5"}×",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Prominent Flash / Torch toggle pill (icon + clear text so it is never missed)
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (isFlashEnabled) Color(0xFFFFD700).copy(alpha = 0.24f) else Color.White.copy(alpha = 0.16f),
                            border = BorderStroke(
                                1.2.dp,
                                if (isFlashEnabled) Color(0xFFFFD700) else Color.White.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .heightIn(min = 36.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable {
                                    if (!hasFlashUnit) {
                                        Toast.makeText(
                                            context,
                                            if (isHindi) "इस डिवाइस के कैमरे में टॉर्च/फ़्लैश उपलब्ध नहीं है"
                                            else "Flash/Torch is not available on this device camera",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } else {
                                        isFlashEnabled = !isFlashEnabled
                                    }
                                }
                                .testTag("camera_flash_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isFlashEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                    contentDescription = if (isHindi) "फ़्लैश टॉगल" else "Toggle Flash",
                                    tint = if (isFlashEnabled) Color(0xFFFFD700) else Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isHindi) {
                                        if (isFlashEnabled) "टॉर्च ON" else "टॉर्च"
                                    } else {
                                        if (isFlashEnabled) "Flash ON" else "Flash"
                                    },
                                    color = if (isFlashEnabled) Color(0xFFFFD700) else Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xD90B1120),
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
                        .padding(24.dp)
                        .navigationBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                        modifier = Modifier.size(72.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Camera,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = if (isHindi) "गणित के समीकरणों और हिंदी प्रश्नों को सीधे स्कैन करने के लिए कैमरा अनुमति आवश्यक है।"
                        else "Camera permission is required to scan math equations and Hindi/English word problems live.",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(if (isHindi) "कैमरा अनुमति दें" else "Grant Camera Permission")
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isHindi) "गैलरी से फ़ोटो चुनें" else "Choose from Gallery")
                    }
                }
            } else {
                var imageCaptureUseCase by remember { mutableStateOf<ImageCapture?>(null) }

                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }
                        previewViewRef = previewView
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

                            imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                val currentTimestamp = System.currentTimeMillis()
                                val mode = latestScriptMode
                                val minInterval = if (mode == OcrScriptMode.AUTO_DUAL) 450L else 320L
                                if (isDisposed.get() || latestIsProcessing || currentTimestamp - lastAnalyzedTimestamp < minInterval || !isAnalyzingFrame.compareAndSet(false, true)) {
                                    imageProxy.close()
                                    return@setAnalyzer
                                }
                                lastAnalyzedTimestamp = currentTimestamp

                                if (!ocrProcessor.acquireLease()) {
                                    imageProxy.close()
                                    isAnalyzingFrame.set(false)
                                    return@setAnalyzer
                                }

                                fun finishFrame() {
                                    try { imageProxy.close() } catch (_: Exception) {}
                                    ocrProcessor.releaseLease()
                                    isAnalyzingFrame.set(false)
                                }

                                try {
                                    @Suppress("UnsafeOptInUsageError")
                                    val mediaImage = imageProxy.image
                                    if (mediaImage == null) {
                                        finishFrame()
                                        return@setAnalyzer
                                    }

                                    val rotationDeg = imageProxy.imageInfo.rotationDegrees
                                    val inputImage = InputImage.fromMediaImage(mediaImage, rotationDeg)
                                    val viewSize = latestPreviewSize
                                    val viewW = if (viewSize.width > 0) viewSize.width else inputImage.width
                                    val viewH = if (viewSize.height > 0) viewSize.height else inputImage.height

                                    fun toLiveBoxes(visionText: Text?): List<com.sigmamath.solver.core.util.OcrLiveNormalizedBox> {
                                        if (visionText == null) return emptyList()
                                        return MathOcrProcessor.mapVisionBlocksToViewNormalized(
                                            visionText = visionText,
                                            inputWidth = inputImage.width,
                                            inputHeight = inputImage.height,
                                            rotationDegrees = rotationDeg,
                                            viewWidth = viewW,
                                            viewHeight = viewH
                                        )
                                    }

                                    fun publishMergedBoxes(merged: List<com.sigmamath.solver.core.util.OcrLiveNormalizedBox>) {
                                        if (isDisposed.get()) return
                                        val uiBoxes = merged.map { m ->
                                            DetectedLiveBox(
                                                id = m.id,
                                                text = m.text,
                                                normalizedBox = NormalizedRect(m.left, m.top, m.right, m.bottom),
                                                isHindiScript = m.isHindiScript
                                            )
                                        }
                                        mainHandler.post {
                                            if (!isDisposed.get() && !latestIsProcessing) {
                                                detectedBoxes = uiBoxes
                                            }
                                        }
                                    }

                                    val latinClient = if (mode != OcrScriptMode.HINDI_DEVANAGARI) ocrProcessor.getLatinClient() else null
                                    val devClient = if (mode != OcrScriptMode.ENGLISH_MATH) ocrProcessor.getDevanagariClient() else null

                                    when {
                                        latinClient != null && devClient != null -> {
                                            val latinTask = latinClient.process(inputImage)
                                            val devTask = devClient.process(inputImage)
                                            Tasks.whenAllComplete(latinTask, devTask)
                                                .addOnCompleteListener {
                                                    try {
                                                        val latinResult = if (latinTask.isSuccessful) latinTask.result else null
                                                        val devResult = if (devTask.isSuccessful) devTask.result else null
                                                        val merged = MathOcrProcessor.mergeLiveDualBoxes(
                                                            latinBoxes = toLiveBoxes(latinResult),
                                                            devanagariBoxes = toLiveBoxes(devResult)
                                                        )
                                                        publishMergedBoxes(merged)
                                                    } catch (t: Throwable) {
                                                        Logger.e("Dual analyzer merge error", t, "CameraAnalyzer")
                                                    } finally {
                                                        finishFrame()
                                                    }
                                                }
                                        }
                                        devClient != null -> {
                                            devClient.process(inputImage)
                                                .addOnSuccessListener { visionText ->
                                                    publishMergedBoxes(toLiveBoxes(visionText))
                                                }
                                                .addOnCompleteListener {
                                                    finishFrame()
                                                }
                                        }
                                        latinClient != null -> {
                                            latinClient.process(inputImage)
                                                .addOnSuccessListener { visionText ->
                                                    publishMergedBoxes(toLiveBoxes(visionText))
                                                }
                                                .addOnCompleteListener {
                                                    finishFrame()
                                                }
                                        }
                                        else -> {
                                            finishFrame()
                                        }
                                    }
                                } catch (t: Throwable) {
                                    Logger.e("Analyzer frame error", t, "CameraAnalyzer")
                                    finishFrame()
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
                                hasFlashUnit = camera.cameraInfo.hasFlashUnit()
                            } catch (exc: Exception) {
                                Logger.e("Use case binding failed", exc, "CameraScan")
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
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { previewViewSize = it }
                )

                // Live Box Validation, Exact Reticle Scrim & Tap-to-Solve / Tap-to-Focus Overlay
                val primaryColor = MaterialTheme.colorScheme.primary
                val hindiBoxColor = Color(0xFF10B981)
                val mathBoxColor = Color(0xFF38BDF8)
                val accentColor = Color(0xFFFFD700)
                var selectedBoxId by remember { mutableStateOf<String?>(null) }
                val activeReticleNorm = reticleNormalizedRectFor(scanScope)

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
                                        tapNormX >= box.normalizedBox.left - 0.035f &&
                                            tapNormX <= box.normalizedBox.right + 0.035f &&
                                            tapNormY >= box.normalizedBox.top - 0.035f &&
                                            tapNormY <= box.normalizedBox.bottom + 0.035f
                                    }
                                    if (tappedBox != null) {
                                        selectedBoxId = tappedBox.id
                                        onSolveEquation(tappedBox.text)
                                    } else {
                                        // Tap-to-Focus & Metering on PreviewView
                                        focusTapOffset = tapOffset
                                        try {
                                            val pv = previewViewRef
                                            val cc = cameraControlRef
                                            if (pv != null && cc != null) {
                                                val point = pv.meteringPointFactory.createPoint(tapOffset.x, tapOffset.y)
                                                val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                                                    .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                                    .build()
                                                cc.startFocusAndMetering(action)
                                            }
                                        } catch (_: Exception) {}
                                    }
                                }
                            }
                        }
                ) {
                    val canvasW = size.width
                    val canvasH = size.height

                    // 1. Exact Viewfinder Reticle & 4-panel Translucent Scrim (matches cropReticleRegion 1:1)
                    if (scanScope != CameraScanScope.FULL_FRAME) {
                        val rLeft = canvasW * activeReticleNorm.left
                        val rTop = canvasH * activeReticleNorm.top
                        val rRight = canvasW * activeReticleNorm.right
                        val rBottom = canvasH * activeReticleNorm.bottom
                        val rW = rRight - rLeft
                        val rH = rBottom - rTop

                        val scrimColor = Color.Black.copy(alpha = 0.50f)
                        drawRect(scrimColor, Offset(0f, 0f), Size(canvasW, rTop))
                        drawRect(scrimColor, Offset(0f, rBottom), Size(canvasW, (canvasH - rBottom).coerceAtLeast(0f)))
                        drawRect(scrimColor, Offset(0f, rTop), Size(rLeft, rH))
                        drawRect(scrimColor, Offset(rRight, rTop), Size((canvasW - rRight).coerceAtLeast(0f), rH))

                        // Subtle crisp inner border
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.28f),
                            topLeft = Offset(rLeft, rTop),
                            size = Size(rW, rH),
                            cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                            style = Stroke(width = 1.dp.toPx())
                        )

                        // Animated scanning laser beam inside reticle while actively scanning
                        if (!isProcessingImage) {
                            val beamY = rTop + (rH * (0.08f + 0.84f * laserProgress))
                            drawLine(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color(0xFF38BDF8).copy(alpha = 0.85f),
                                        Color(0xFFA855F7).copy(alpha = 0.85f),
                                        Color.Transparent
                                    ),
                                    startX = rLeft + 8.dp.toPx(),
                                    endX = rRight - 8.dp.toPx()
                                ),
                                start = Offset(rLeft + 8.dp.toPx(), beamY),
                                end = Offset(rRight - 8.dp.toPx(), beamY),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }

                        // Bold rounded corner brackets
                        val cornerLen = 28.dp.toPx()
                        val strokeW = 3.8.dp.toPx()
                        val reticleColor = if (scanScope == CameraScanScope.WORD_PROBLEM_CROP) hindiBoxColor else Color(0xFF38BDF8)

                        // Top-Left
                        drawLine(reticleColor, Offset(rLeft, rTop), Offset(rLeft + cornerLen, rTop), strokeWidth = strokeW, cap = StrokeCap.Round)
                        drawLine(reticleColor, Offset(rLeft, rTop), Offset(rLeft, rTop + cornerLen), strokeWidth = strokeW, cap = StrokeCap.Round)
                        // Top-Right
                        drawLine(reticleColor, Offset(rRight, rTop), Offset(rRight - cornerLen, rTop), strokeWidth = strokeW, cap = StrokeCap.Round)
                        drawLine(reticleColor, Offset(rRight, rTop), Offset(rRight, rTop + cornerLen), strokeWidth = strokeW, cap = StrokeCap.Round)
                        // Bottom-Left
                        drawLine(reticleColor, Offset(rLeft, rBottom), Offset(rLeft + cornerLen, rBottom), strokeWidth = strokeW, cap = StrokeCap.Round)
                        drawLine(reticleColor, Offset(rLeft, rBottom), Offset(rLeft, rBottom - cornerLen), strokeWidth = strokeW, cap = StrokeCap.Round)
                        // Bottom-Right
                        drawLine(reticleColor, Offset(rRight, rBottom), Offset(rRight - cornerLen, rBottom), strokeWidth = strokeW, cap = StrokeCap.Round)
                        drawLine(reticleColor, Offset(rRight, rBottom), Offset(rRight, rBottom - cornerLen), strokeWidth = strokeW, cap = StrokeCap.Round)
                    } else {
                        // Subtle full-frame corner accents
                        val pad = 16.dp.toPx()
                        val cornerLen = 22.dp.toPx()
                        val frameColor = Color.White.copy(alpha = 0.65f)
                        val strokeW = 2.5.dp.toPx()
                        drawLine(frameColor, Offset(pad, pad), Offset(pad + cornerLen, pad), strokeWidth = strokeW)
                        drawLine(frameColor, Offset(pad, pad), Offset(pad, pad + cornerLen), strokeWidth = strokeW)
                        drawLine(frameColor, Offset(canvasW - pad, pad), Offset(canvasW - pad - cornerLen, pad), strokeWidth = strokeW)
                        drawLine(frameColor, Offset(canvasW - pad, pad), Offset(canvasW - pad, pad + cornerLen), strokeWidth = strokeW)
                    }

                    // 2. Detected Live Math & Hindi Boxes with color-coded highlights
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
                            val boxTint = when {
                                isSelected -> accentColor
                                box.isHindiScript -> hindiBoxColor
                                else -> mathBoxColor
                            }

                            drawRoundRect(
                                color = boxTint.copy(alpha = if (isSelected) 0.28f else 0.14f),
                                topLeft = Offset(rectLeft, rectTop),
                                size = Size(rectRight - rectLeft, rectBottom - rectTop),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                            )

                            drawRoundRect(
                                color = boxTint,
                                topLeft = Offset(rectLeft, rectTop),
                                size = Size(rectRight - rectLeft, rectBottom - rectTop),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                                style = Stroke(width = if (isSelected) 3.5.dp.toPx() else 2.2.dp.toPx())
                            )
                        }
                    }

                    // 3. Tap-to-Focus visual ring
                    focusTapOffset?.let { pt ->
                        drawCircle(
                            color = accentColor.copy(alpha = 0.9f),
                            radius = 28.dp.toPx(),
                            center = pt,
                            style = Stroke(width = 2.dp.toPx())
                        )
                        drawCircle(
                            color = accentColor.copy(alpha = 0.2f),
                            radius = 10.dp.toPx(),
                            center = pt
                        )
                    }
                }

                // Overlay Controls (Top Status + Script Mode Switcher + Bottom Frosted Dock)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .padding(bottom = 12.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Top Guided Prompt + Dual-Script Mode Selector
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, start = 12.dp, end = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xBF0F172A),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Icon(
                                    Icons.Default.Bolt,
                                    contentDescription = null,
                                    tint = Color(0xFFFFD700),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = processingMessage ?: when (scanScope) {
                                        CameraScanScope.RETICLE_CROP ->
                                            if (isHindi) "समीकरण को बॉक्स में रखें या किसी बॉक्स पर टैप करें"
                                            else "Align equation in box or tap any highlighted block"
                                        CameraScanScope.WORD_PROBLEM_CROP ->
                                            if (isHindi) "हिंदी/अंग्रेज़ी इबारती सवाल को बड़े बॉक्स में रखें"
                                            else "Frame Hindi or English word problem inside box"
                                        CameraScanScope.FULL_FRAME ->
                                            if (isHindi) "पूरे पेज के सवाल स्कैन करने के लिए शटर दबाएँ"
                                            else "Tap shutter to scan entire visible page"
                                    },
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Live OCR Script Selector (Auto Dual Hindi+En | Hindi | Math/En)
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = Color(0xB80F172A),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                        ) {
                            Row(
                                modifier = Modifier.padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OcrScriptMode.entries.forEach { mode ->
                                    val selected = scriptMode == mode
                                    val label = when (mode) {
                                        OcrScriptMode.AUTO_DUAL -> if (isHindi) "ऑटो (हिं+En)" else "Auto (हिं+En)"
                                        OcrScriptMode.HINDI_DEVANAGARI -> if (isHindi) "हिंदी OCR" else "Hindi"
                                        OcrScriptMode.ENGLISH_MATH -> if (isHindi) "गणित/En" else "Math/En"
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = if (selected) {
                                            if (mode == OcrScriptMode.HINDI_DEVANAGARI) Color(0xFF10B981)
                                            else MaterialTheme.colorScheme.primary
                                        } else Color.Transparent,
                                        modifier = Modifier
                                            .clickable { scriptMode = mode }
                                            .testTag("camera_script_${mode.name.lowercase()}")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            if (mode == OcrScriptMode.AUTO_DUAL) {
                                                Icon(
                                                    Icons.Default.AutoAwesome,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                            } else if (mode == OcrScriptMode.HINDI_DEVANAGARI) {
                                                Icon(
                                                    Icons.Default.Translate,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                            }
                                            Text(
                                                text = label,
                                                color = if (selected) Color.White else Color.White.copy(alpha = 0.78f),
                                                fontSize = 11.5.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Bottom Frosted Dock (Live Tap Chips + Filters + Shutter Controls)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Detected Live Math / Hindi Blocks Selector Strip
                        AnimatedVisibility(
                            visible = detectedBoxes.isNotEmpty() && !isProcessingImage,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xD90F172A),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = if (isHindi) "टैप कर हल करें (${detectedBoxes.size})" else "Tap to Solve (${detectedBoxes.size})",
                                            color = Color(0xFF38BDF8),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                        val hasHindiDetected = detectedBoxes.any { it.isHindiScript }
                                        if (hasHindiDetected) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = Color(0xFF10B981).copy(alpha = 0.22f)
                                            ) {
                                                Text(
                                                    text = if (isHindi) "हिंदी पहचानी गई ✓" else "Hindi Detected ✓",
                                                    color = Color(0xFF34D399),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(detectedBoxes.take(6)) { box ->
                                            val chipAccent = if (box.isHindiScript) Color(0xFF10B981) else MaterialTheme.colorScheme.primary
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = chipAccent.copy(alpha = 0.22f),
                                                border = BorderStroke(1.dp, chipAccent.copy(alpha = 0.65f)),
                                                modifier = Modifier.clickable { onSolveEquation(box.text) }
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                                ) {
                                                    Text(
                                                        text = if (box.isHindiScript) "हिं" else "Σ",
                                                        color = chipAccent,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.ExtraBold
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = box.text.take(28),
                                                        color = Color.White,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Filter Selection Row
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            items(ScanFilterOption.entries) { filter ->
                                val isSelected = filter == selectedFilter
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color(0xB80F172A),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) Color.White.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.16f)
                                    ),
                                    modifier = Modifier.clickable {
                                        selectedFilter = filter
                                    }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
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
                                            fontSize = 11.5.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Capture Controls Dock (Gallery + Unified Primary Shutter + Smart 3-Way Scope Toggle)
                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            color = Color(0xCC0F172A),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Gallery Photo Picker Button
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    IconButton(
                                        onClick = {
                                            if (isProcessingImage) return@IconButton
                                            galleryLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        enabled = !isProcessingImage,
                                        modifier = Modifier
                                            .size(50.dp)
                                            .background(Color.White.copy(alpha = if (isProcessingImage) 0.08f else 0.16f), CircleShape)
                                            .testTag("camera_gallery_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PhotoLibrary,
                                            contentDescription = if (isHindi) "गैलरी से चुनें" else "Pick from Gallery",
                                            tint = Color.White,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = if (isHindi) "गैलरी" else "Gallery",
                                        color = Color.White.copy(alpha = 0.85f),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                // Unified Primary OCR Shutter Button with outer ring
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(78.dp)
                                        .border(2.5.dp, Color.White.copy(alpha = 0.65f), CircleShape)
                                ) {
                                    FloatingActionButton(
                                        onClick = {
                                            if (isProcessingImage) return@FloatingActionButton
                                            val captureUseCase = imageCaptureUseCase ?: return@FloatingActionButton
                                            scanState = CameraScanState.Processing(
                                                if (isHindi) "OCR विश्लेषण हो रहा है..." else "Scanning math..."
                                            )
                                            val activeFilter = latestSelectedFilter
                                            val activeScope = latestScanScope
                                            val activeScript = latestScriptMode
                                            val capturedViewSize = latestPreviewSize
                                            val reticleNorm = reticleNormalizedRectFor(activeScope)

                                            try {
                                                captureUseCase.takePicture(
                                                    captureExecutor,
                                                    object : ImageCapture.OnImageCapturedCallback() {
                                                        override fun onCaptureSuccess(imageProxy: ImageProxy) {
                                                            var rawBitmap: Bitmap? = null
                                                            var croppedBitmap: Bitmap? = null
                                                            try {
                                                                rawBitmap = imageProxyToBitmap(imageProxy)
                                                                if (rawBitmap != null && !isDisposed.get()) {
                                                                    val targetBitmap = if (activeScope != CameraScanScope.FULL_FRAME) {
                                                                        cropReticleRegion(
                                                                            bitmap = rawBitmap,
                                                                            viewSize = capturedViewSize,
                                                                            reticleNorm = reticleNorm
                                                                        ).also { croppedBitmap = it }
                                                                    } else {
                                                                        rawBitmap
                                                                    }
                                                                    val cleanText = runFilteredOfflineOcr(
                                                                        bitmap = targetBitmap,
                                                                        filter = activeFilter,
                                                                        ocrProcessor = ocrProcessor,
                                                                        preferDevanagari = activeScript != OcrScriptMode.ENGLISH_MATH,
                                                                        forceHighContrastFallback = true
                                                                    )
                                                                    mainHandler.post {
                                                                        if (isDisposed.get()) return@post
                                                                        scanState = CameraScanState.LiveScanning
                                                                        if (cleanText.isNotBlank()) {
                                                                            onSolveEquation(cleanText)
                                                                        } else {
                                                                            Toast.makeText(
                                                                                context,
                                                                                if (isHindi) "समीकरण पढ़ा नहीं जा सका। कृपया बेहतर रोशनी में फ़ोटो लें।"
                                                                                else "Could not read equation clearly. Please retry in better light.",
                                                                                Toast.LENGTH_LONG
                                                                            ).show()
                                                                        }
                                                                    }
                                                                } else {
                                                                    mainHandler.post {
                                                                        if (isDisposed.get()) return@post
                                                                        scanState = CameraScanState.LiveScanning
                                                                        Toast.makeText(
                                                                            context,
                                                                            if (isHindi) "कैमरा फ़ोटो प्रोसेस नहीं हो सकी। कृपया पुनः प्रयास करें।"
                                                                            else "Could not process captured photo. Please try again.",
                                                                            Toast.LENGTH_SHORT
                                                                        ).show()
                                                                    }
                                                                }
                                                            } catch (t: Throwable) {
                                                                Logger.e("Camera capture OCR crash prevented", t, "CameraScan")
                                                                mainHandler.post {
                                                                    if (isDisposed.get()) return@post
                                                                    scanState = CameraScanState.LiveScanning
                                                                    Toast.makeText(
                                                                        context,
                                                                        if (isHindi) "स्कैन करते समय समस्या आई। कृपया पुनः प्रयास करें।"
                                                                        else "Scanning error occurred. Please try again.",
                                                                        Toast.LENGTH_SHORT
                                                                    ).show()
                                                                }
                                                            } finally {
                                                                try { imageProxy.close() } catch (_: Exception) {}
                                                                try {
                                                                    if (croppedBitmap != null && croppedBitmap !== rawBitmap && !croppedBitmap!!.isRecycled) {
                                                                        croppedBitmap!!.recycle()
                                                                    }
                                                                    if (rawBitmap != null && !rawBitmap.isRecycled) {
                                                                        rawBitmap.recycle()
                                                                    }
                                                                } catch (_: Exception) {}
                                                            }
                                                        }

                                                        override fun onError(exception: ImageCaptureException) {
                                                            Logger.e("Image capture failed", exception, "CameraScan")
                                                            mainHandler.post {
                                                                if (isDisposed.get()) return@post
                                                                scanState = CameraScanState.LiveScanning
                                                                Toast.makeText(
                                                                    context,
                                                                    if (isHindi) "फ़ोटो कैप्चर नहीं हो सकी। कृपया पुनः प्रयास करें।"
                                                                    else "Photo capture failed. Please try again.",
                                                                    Toast.LENGTH_SHORT
                                                                ).show()
                                                            }
                                                        }
                                                    }
                                                )
                                            } catch (t: Throwable) {
                                                Logger.e("takePicture invocation failed", t, "CameraScan")
                                                scanState = CameraScanState.LiveScanning
                                                Toast.makeText(
                                                    context,
                                                    if (isHindi) "कैमरा अभी तैयार नहीं है। कृपया एक सेकंड बाद प्रयास करें।"
                                                    else "Camera not ready yet. Please try again in a moment.",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        },
                                        containerColor = Color.White,
                                        contentColor = Color(0xFF0F172A),
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .size(66.dp)
                                            .testTag("camera_shutter_btn")
                                    ) {
                                        if (isProcessingImage) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(28.dp),
                                                color = Color(0xFF0F172A),
                                                strokeWidth = 3.dp
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.Camera,
                                                contentDescription = if (isHindi) "समीकरण स्कैन करें" else "Capture Math",
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }
                                    }
                                }

                                // 3-Way Scan Scope Toggle (Equation Box -> Word Problem Box -> Full Page)
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    IconButton(
                                        onClick = {
                                            scanScope = when (scanScope) {
                                                CameraScanScope.RETICLE_CROP -> CameraScanScope.WORD_PROBLEM_CROP
                                                CameraScanScope.WORD_PROBLEM_CROP -> CameraScanScope.FULL_FRAME
                                                CameraScanScope.FULL_FRAME -> CameraScanScope.RETICLE_CROP
                                            }
                                        },
                                        enabled = !isProcessingImage,
                                        modifier = Modifier
                                            .size(50.dp)
                                            .background(
                                                when (scanScope) {
                                                    CameraScanScope.RETICLE_CROP -> MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)
                                                    CameraScanScope.WORD_PROBLEM_CROP -> Color(0xFF10B981).copy(alpha = 0.9f)
                                                    CameraScanScope.FULL_FRAME -> Color.White.copy(alpha = 0.16f)
                                                },
                                                CircleShape
                                            )
                                            .testTag("camera_scope_toggle_btn")
                                    ) {
                                        Icon(
                                            imageVector = when (scanScope) {
                                                CameraScanScope.RETICLE_CROP -> Icons.Default.CropFree
                                                CameraScanScope.WORD_PROBLEM_CROP -> Icons.Default.ViewHeadline
                                                CameraScanScope.FULL_FRAME -> Icons.Default.Fullscreen
                                            },
                                            contentDescription = if (isHindi) "स्कैन क्षेत्र बदलें" else "Toggle Scan Area",
                                            tint = Color.White,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = when (scanScope) {
                                            CameraScanScope.RETICLE_CROP -> if (isHindi) "समीकरण" else "Equation"
                                            CameraScanScope.WORD_PROBLEM_CROP -> if (isHindi) "बड़ा बॉक्स" else "Paragraph"
                                            CameraScanScope.FULL_FRAME -> if (isHindi) "पूरा पेज" else "Full Page"
                                        },
                                        color = Color.White.copy(alpha = 0.9f),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Converts ImageProxy (JPEG or YUV/RGBA) to an upright, memory-capped Bitmap
 * with full OutOfMemoryError and OEM buffer-format protection.
 */
private fun imageProxyToBitmap(imageProxy: ImageProxy): Bitmap? {
    return try {
        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        val decoded: Bitmap? = if (imageProxy.format == ImageFormat.JPEG && imageProxy.planes.isNotEmpty()) {
            val buffer = imageProxy.planes[0].buffer
            buffer.rewind()
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            ImageOptimizationUtil.decodeSampledBitmapFromByteArray(
                bytes = bytes,
                reqWidth = 1080,
                reqHeight = 1920
            )
        } else {
            val raw = imageProxy.toBitmap()
            val maxDim = maxOf(raw.width, raw.height)
            if (maxDim > 1600) {
                val scale = 1600f / maxDim.toFloat()
                val scaled = Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).toInt().coerceAtLeast(1),
                    (raw.height * scale).toInt().coerceAtLeast(1),
                    true
                )
                if (scaled !== raw && !raw.isRecycled) raw.recycle()
                scaled
            } else {
                raw
            }
        }
        val rawBitmap = decoded ?: return null
        if (rotationDegrees % 360 == 0) {
            return rawBitmap
        }
        val matrix = Matrix().apply {
            postRotate(rotationDegrees.toFloat())
        }
        val rotated = Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
        if (rotated !== rawBitmap && !rawBitmap.isRecycled) {
            rawBitmap.recycle()
        }
        rotated
    } catch (e: OutOfMemoryError) {
        Logger.e("Out of memory during bitmap conversion", e, "ImageCapture")
        null
    } catch (t: Throwable) {
        Logger.e("Bitmap conversion failed", t, "ImageCapture")
        null
    } finally {
        try { imageProxy.close() } catch (_: Exception) {}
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
                    setSaturation(0f)
                }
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
            } catch (_: Exception) {
                bitmap
            }
        }
        ScanFilterOption.AUTO -> {
            ImageOptimizationUtil.enhanceLowLightAndNotebook(bitmap)
        }
    }
}

/**
 * Crops the upright camera bitmap using the exact inverse projection of
 * [PreviewView.ScaleType.FILL_CENTER], guaranteeing WYSIWYG alignment between
 * the viewfinder reticle and cropped pixels on every screen aspect ratio.
 */
private fun cropReticleRegion(
    bitmap: Bitmap,
    viewSize: IntSize,
    reticleNorm: NormalizedRect
): Bitmap {
    return try {
        val bounds = MathOcrProcessor.mapViewNormalizedRectToBitmapCrop(
            bitmapWidth = bitmap.width,
            bitmapHeight = bitmap.height,
            viewWidth = viewSize.width,
            viewHeight = viewSize.height,
            viewRectLeft = reticleNorm.left,
            viewRectTop = reticleNorm.top,
            viewRectRight = reticleNorm.right,
            viewRectBottom = reticleNorm.bottom,
            safetyMarginFraction = 0.025f
        )
        Bitmap.createBitmap(bitmap, bounds.left, bounds.top, bounds.width, bounds.height)
    } catch (_: Exception) {
        bitmap
    }
}

private fun runFilteredOfflineOcr(
    bitmap: Bitmap,
    filter: ScanFilterOption,
    ocrProcessor: MathOcrProcessor,
    preferDevanagari: Boolean,
    forceHighContrastFallback: Boolean
): String {
    var filtered: Bitmap? = null
    return try {
        filtered = applyScanFilter(bitmap, filter)
        ocrProcessor.recognizeBitmap(
            bitmap = filtered,
            forceHighContrastFallback = forceHighContrastFallback,
            preferDevanagariIfPresent = preferDevanagari
        )
    } finally {
        try {
            if (filtered != null && filtered !== bitmap && !filtered.isRecycled) {
                filtered.recycle()
            }
        } catch (_: Exception) {}
    }
}
