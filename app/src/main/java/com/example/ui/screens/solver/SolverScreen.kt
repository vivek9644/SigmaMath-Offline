package com.example.ui.screens.solver

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.overlay.FloatingLensService
import com.example.ui.components.CameraOcrDialog
import com.example.ui.components.HandwritingCanvas
import com.example.ui.components.MathKeypad
import com.example.ui.components.SolutionView
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SolverScreen(
    viewModel: SolverViewModel,
    onNavigateToFloating: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val listState = rememberLazyListState()

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.setShowCameraOcr(true)
        } else {
            Toast.makeText(
                context,
                if (uiState.isHindi) "कैमरा अनुमति आवश्यक है" else "Camera permission required for OCR",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val openCameraOcr = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            viewModel.setShowCameraOcr(true)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val pasteFromClipboard = {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clipText = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
        if (clipText.isNotEmpty()) {
            viewModel.onInputChanged(clipText)
            viewModel.solveEquation(clipText)
        } else {
            Toast.makeText(
                context,
                if (uiState.isHindi) "क्लिपबोर्ड खाली है" else "Clipboard is empty",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "SigmaMath",
                            color = NeonCyan,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            color = DarkSurfaceVariant,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "OFFLINE",
                                color = NeonEmerald,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                },
                actions = {
                    Surface(
                        color = if (uiState.isHindi) KeypadSpecialBg else DarkSurfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .clickable { viewModel.toggleLanguage() }
                            .padding(end = 6.dp)
                            .testTag("btn_language_toggle")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Translate,
                                contentDescription = "Language",
                                tint = NeonCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (uiState.isHindi) "हिन्दी" else "EN",
                                color = TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Smart Floating Bubble trigger
                    IconButton(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                                context.startActivity(intent)
                                Toast.makeText(
                                    context,
                                    if (uiState.isHindi) "फ्लोटिंग बबल के लिए ओवरले अनुमति दें" else "Enable 'Display over other apps' for Floating Bubble",
                                    Toast.LENGTH_LONG
                                ).show()
                            } else {
                                val intent = Intent(context, FloatingLensService::class.java)
                                context.startService(intent)
                                Toast.makeText(
                                    context,
                                    if (uiState.isHindi) "⚡ स्मार्ट फ्लोटिंग बबल सक्रिय!" else "⚡ Smart Floating Bubble active!",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        modifier = Modifier.testTag("topbar_btn_floating_lens")
                    ) {
                        Icon(
                            imageVector = Icons.Default.BubbleChart,
                            contentDescription = "Floating Smart Bubble",
                            tint = NeonCyan
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkBackground)
            )
        },
        containerColor = DarkBackground,
        modifier = modifier.testTag("solver_screen")
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    item {
                        Spacer(modifier = Modifier.height(6.dp))

                        // Horizontal Quick Topic Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            uiState.recentEquations.forEach { eq ->
                                Surface(
                                    color = DarkSurface,
                                    shape = RoundedCornerShape(12.dp),
                                    border = CardDefaults.outlinedCardBorder(),
                                    modifier = Modifier.clickable {
                                        viewModel.onInputChanged(eq)
                                        viewModel.solveEquation(eq)
                                    }
                                ) {
                                    Text(
                                        text = eq,
                                        color = NeonCyan,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Equation Input Box
                        Surface(
                            color = DarkSurface,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.5.dp, NeonCyan, RoundedCornerShape(16.dp))
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (uiState.isHindi) "समीकरण दर्ज करें" else "Enter Math Problem",
                                        color = TextSecondary,
                                        fontSize = 12.sp
                                    )

                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(
                                            onClick = openCameraOcr,
                                            modifier = Modifier.size(32.dp).testTag("btn_camera_ocr")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CameraAlt,
                                                contentDescription = "Camera OCR",
                                                tint = NeonCyan,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }

                                        IconButton(
                                            onClick = { viewModel.setShowScratchpad(true) },
                                            modifier = Modifier.size(32.dp).testTag("btn_handwriting")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Draw,
                                                contentDescription = "Handwriting Scratchpad",
                                                tint = ElectricIndigo,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }

                                        IconButton(
                                            onClick = { viewModel.toggleKeypad() },
                                            modifier = Modifier.size(32.dp).testTag("btn_toggle_keypad")
                                        ) {
                                            Icon(
                                                imageVector = if (uiState.showKeypad) Icons.Default.KeyboardHide else Icons.Default.Keyboard,
                                                contentDescription = "Toggle Keypad",
                                                tint = TextSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }

                                        if (uiState.equationInput.isNotEmpty() || uiState.solution != null) {
                                            IconButton(
                                                onClick = { viewModel.clearInput() },
                                                modifier = Modifier.size(32.dp).testTag("btn_clear_input")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = "Clear",
                                                    tint = NeonRose,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(4.dp))

                                TextField(
                                    value = uiState.equationInput,
                                    onValueChange = { viewModel.onInputChanged(it) },
                                    placeholder = {
                                        Text(
                                            text = if (uiState.isHindi) "यहाँ गणित लिखें (जैसे 2x^2 + 5x - 12 = 0)" else "e.g. 2x^2 + 5x - 12 = 0",
                                            color = TextMuted,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 15.sp
                                        )
                                    },
                                    textStyle = LocalTextStyle.current.copy(
                                        color = TextPrimary,
                                        fontSize = 18.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        disabledContainerColor = Color.Transparent,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent
                                    ),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { viewModel.solveCurrent() }),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("solver_equation_textfield")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Solution View or Ready Empty State
                        val activeSolution = uiState.solution
                        if (activeSolution != null) {
                            SolutionView(
                                solution = activeSolution,
                                isHindi = uiState.isHindi,
                                isSpeaking = uiState.isSpeaking,
                                onSpeakClick = { viewModel.toggleAudio() },
                                onFavoriteClick = { viewModel.toggleFavorite() },
                                isFavorite = uiState.isFavorite
                            )
                        } else {
                            ReadyEmptyStateCard(
                                isHindi = uiState.isHindi,
                                onCameraClick = openCameraOcr,
                                onScratchpadClick = { viewModel.setShowScratchpad(true) },
                                onPasteClick = pasteFromClipboard
                            )
                        }

                        Spacer(modifier = Modifier.height(72.dp))
                    }
                }

                // Bottom Mathematical Keypad
                AnimatedVisibility(
                    visible = uiState.showKeypad,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    MathKeypad(
                        onKeyPress = { k -> viewModel.appendKey(k) },
                        onBackspace = { viewModel.backspace() },
                        onClear = { viewModel.clearInput() },
                        onSolve = { viewModel.solveCurrent() }
                    )
                }
            }

            // Floating "Open Keypad" pill when a solution is displayed and keypad is collapsed
            if (uiState.solution != null && !uiState.showKeypad) {
                ExtendedFloatingActionButton(
                    onClick = { viewModel.setShowKeypad(true) },
                    containerColor = NeonCyan,
                    contentColor = DarkBackground,
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Keyboard,
                            contentDescription = "Open Keypad"
                        )
                    },
                    text = {
                        Text(
                            text = if (uiState.isHindi) "कीपैड खोलें" else "Edit / Keypad",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                        .testTag("fab_show_keypad")
                )
            }
        }

        // Camera OCR Dialog
        if (uiState.showCameraOcr) {
            CameraOcrDialog(
                onEquationExtracted = { extracted ->
                    viewModel.onInputChanged(extracted)
                    viewModel.solveEquation(extracted)
                },
                onDismiss = { viewModel.setShowCameraOcr(false) }
            )
        }

        // Handwriting Scratchpad Dialog
        if (uiState.showScratchpad) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.75f))
                    .clickable { viewModel.setShowScratchpad(false) },
                contentAlignment = Alignment.Center
            ) {
                HandwritingCanvas(
                    onRecognizeText = { text ->
                        viewModel.onInputChanged(text)
                        viewModel.solveEquation(text)
                    },
                    onDismiss = { viewModel.setShowScratchpad(false) },
                    modifier = Modifier.clickable(enabled = false) {}
                )
            }
        }
    }
}

@Composable
private fun ReadyEmptyStateCard(
    isHindi: Boolean,
    onCameraClick: () -> Unit,
    onScratchpadClick: () -> Unit,
    onPasteClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, DarkSurfaceVariant, RoundedCornerShape(18.dp))
            .testTag("solver_empty_state_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(NeonCyanGlow, Color(0x33818CF8))
                            )
                        )
                        .border(1.5.dp, NeonCyan.copy(alpha = 0.6f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Σ",
                        color = NeonCyan,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isHindi) "गणित हल करने के लिए तैयार" else "Ready to Solve • 100% Offline",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isHindi)
                            "कीपैड से लिखें, स्कैन करें या उदाहरण चुनें"
                        else
                            "Type below, scan with camera, draw, or pick a sample chip.",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EmptyActionPill(
                    icon = Icons.Default.CameraAlt,
                    label = if (isHindi) "स्कैन" else "Scan",
                    tint = NeonCyan,
                    onClick = onCameraClick,
                    modifier = Modifier.weight(1f)
                )
                EmptyActionPill(
                    icon = Icons.Default.Draw,
                    label = if (isHindi) "लिखें" else "Draw",
                    tint = ElectricIndigo,
                    onClick = onScratchpadClick,
                    modifier = Modifier.weight(1f)
                )
                EmptyActionPill(
                    icon = Icons.Default.ContentPaste,
                    label = if (isHindi) "पेस्ट" else "Paste",
                    tint = NeonEmerald,
                    onClick = onPasteClick,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun EmptyActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = DarkBackground,
        shape = RoundedCornerShape(12.dp),
        border = CardDefaults.outlinedCardBorder(),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

