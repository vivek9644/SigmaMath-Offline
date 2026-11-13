package com.example.ui.components

import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.*
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors

@Composable
fun CameraOcrDialog(
    onEquationExtracted: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var detectedEquation by remember { mutableStateOf<String?>(null) }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val recognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    DisposableEffect(Unit) {
        onDispose {
            recognizer.close()
            cameraExecutor.shutdown()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DarkBackground)
                .testTag("camera_ocr_dialog")
        ) {
            // CameraX Live Preview
            AndroidView(
                factory = { ctx ->
                    val previewView = PreviewView(ctx)
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)

                    cameraProviderFuture.addListener({
                        try {
                            val cameraProvider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }

                            val capture = ImageCapture.Builder()
                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                .build()
                            imageCapture = capture

                            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                cameraSelector,
                                preview,
                                capture
                            )
                        } catch (e: Exception) {
                            Log.e("CameraOcr", "Failed to bind camera lifecycle", e)
                        }
                    }, ContextCompat.getMainExecutor(ctx))

                    previewView
                },
                modifier = Modifier.fillMaxSize()
            )

            // Scanning Overlay Box with glowing cyan corners
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(180.dp)
                    .align(Alignment.Center)
                    .border(2.dp, NeonCyan, RoundedCornerShape(16.dp))
                    .background(Color(0x1A00E5FF), RoundedCornerShape(16.dp))
            ) {
                Text(
                    text = "Center Equation Inside Box\nसमीकरण को फ्रेम के बीच में रखें",
                    color = NeonCyan,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                )
            }

            // Top Control Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = DarkSurface.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(20.dp),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "📷 Offline Math OCR",
                            color = NeonCyan,
                            fontSize = 13.sp
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(40.dp)
                        .background(DarkSurface.copy(alpha = 0.85f), CircleShape)
                        .testTag("ocr_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Camera",
                        tint = TextPrimary
                    )
                }
            }

            // Bottom Capture Controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(DarkSurface.copy(alpha = 0.92f))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (detectedEquation != null) {
                    Text(
                        text = "⚡ Math Detected: $detectedEquation",
                        color = NeonCyan,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Quick sample buttons for emulator / rapid test
                    OutlinedButton(
                        onClick = {
                            onEquationExtracted("2x^2 + 5x - 12 = 0")
                            onDismiss()
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
                        modifier = Modifier.testTag("ocr_sample1_button")
                    ) {
                        Text("Quadratic (नमूना 1)", fontSize = 11.sp)
                    }

                    // Shutter button
                    IconButton(
                        onClick = {
                            if (isProcessing) return@IconButton
                            isProcessing = true
                            val capture = imageCapture
                            if (capture != null) {
                                capture.takePicture(
                                    cameraExecutor,
                                    object : ImageCapture.OnImageCapturedCallback() {
                                        override fun onCaptureSuccess(imageProxy: ImageProxy) {
                                            val mediaImage = imageProxy.image
                                            if (mediaImage != null) {
                                                val image = InputImage.fromMediaImage(
                                                    mediaImage,
                                                    imageProxy.imageInfo.rotationDegrees
                                                )
                                                 val mainExecutor = ContextCompat.getMainExecutor(context)
                                                 recognizer.process(image)
                                                     .addOnSuccessListener(mainExecutor) { visionText ->
                                                         val extracted = filterMathEquation(visionText.text)
                                                         if (extracted.isNotBlank()) {
                                                             detectedEquation = extracted
                                                             onEquationExtracted(extracted)
                                                             onDismiss()
                                                         } else {
                                                             Toast.makeText(
                                                                 context,
                                                                 "No equation detected. Align math clearly inside the frame.",
                                                                 Toast.LENGTH_SHORT
                                                             ).show()
                                                         }
                                                     }
                                                     .addOnFailureListener(mainExecutor) {
                                                         Toast.makeText(
                                                             context,
                                                             "OCR recognition failed. Please try again.",
                                                             Toast.LENGTH_SHORT
                                                         ).show()
                                                     }
                                                     .addOnCompleteListener(mainExecutor) {
                                                         imageProxy.close()
                                                         isProcessing = false
                                                     }
                                             } else {
                                                 imageProxy.close()
                                                 ContextCompat.getMainExecutor(context).execute {
                                                     isProcessing = false
                                                 }
                                             }
                                         }

                                         override fun onError(exception: ImageCaptureException) {
                                             ContextCompat.getMainExecutor(context).execute {
                                                 isProcessing = false
                                                 Toast.makeText(
                                                     context,
                                                     "Camera capture failed. Try again or use a sample.",
                                                     Toast.LENGTH_SHORT
                                                 ).show()
                                             }
                                         }
                                     }
                                 )
                             } else {
                                 isProcessing = false
                                 Toast.makeText(
                                     context,
                                     "Camera is still initializing. Please wait or select a sample.",
                                     Toast.LENGTH_SHORT
                                 ).show()
                             }
                        },
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(NeonCyan)
                            .testTag("ocr_shutter_button")
                    ) {
                        if (isProcessing) {
                            CircularProgressIndicator(
                                color = DarkBackground,
                                modifier = Modifier.size(32.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = "Capture Equation",
                                tint = DarkBackground,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            onEquationExtracted("d/dx (3x^3 - 5x + 2)")
                            onDismiss()
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
                        modifier = Modifier.testTag("ocr_sample2_button")
                    ) {
                        Text("Calculus (नमूना 2)", fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

// Clean and extract mathematical lines from raw OCR text
private fun filterMathEquation(raw: String): String {
    val lines = raw.lines()
    for (line in lines) {
        val clean = line.trim()
        if (clean.contains("=") || clean.contains("x") || clean.contains("+") ||
            clean.contains("-") || clean.contains("/") || clean.contains("sin") ||
            clean.contains("cos") || clean.contains("∫") || clean.contains("d/dx")) {
            return clean
        }
    }
    return raw.trim()
}
