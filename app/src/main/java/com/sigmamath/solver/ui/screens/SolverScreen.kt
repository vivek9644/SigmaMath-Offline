package com.sigmamath.solver.ui.screens

import android.Manifest
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.sigmamath.solver.lens.FloatingVoiceRecognizer
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.sigmamath.solver.R
import com.sigmamath.solver.ui.components.PrettyMathText
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sigmamath.solver.core.util.ImageOptimizationUtil
import com.sigmamath.solver.core.util.MathOcrProcessor
import com.sigmamath.solver.data.engine.PolynomialAndEquationHelper
import com.sigmamath.solver.data.model.SolverUiState
import com.sigmamath.solver.lens.FloatingGraphEngine
import com.sigmamath.solver.ui.components.MathKeypad
import com.sigmamath.solver.ui.components.MathScratchpadBoard
import com.sigmamath.solver.ui.components.SmartStarterDeckCard
import com.sigmamath.solver.ui.components.SolutionCard
import com.sigmamath.solver.ui.components.SolverErrorCard
import com.sigmamath.solver.ui.components.SolvingProgressCard
import com.sigmamath.solver.ui.viewmodel.MathViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SolverSubScreen {
    MAIN,
    CAMERA_SCAN,
    LIBRARY
}

@Composable
fun SolverScreen(
    viewModel: MathViewModel,
    modifier: Modifier = Modifier,
    initialScanOpen: Boolean = false,
    onScanOpened: (() -> Unit)? = null,
    initialLibraryOpen: Boolean = false,
    onLibraryOpened: (() -> Unit)? = null,
    onNavigateToHistory: () -> Unit = {},
    onNavigateToFormulas: () -> Unit = {},
    onNavigateToSettings: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current

    val uiState by viewModel.uiState.collectAsState()
    val equation by viewModel.inputEquation.collectAsState()
    val language by viewModel.language.collectAsState()
    val isHindi = language == "hi"
    val audioTutorState by viewModel.audioTutorState.collectAsState()
    val audioTutorSentence by viewModel.audioTutorSentence.collectAsState()
    val audioHighlightedWordRange by viewModel.audioHighlightedWordRange.collectAsState()
    val audioQueueProgress by viewModel.audioQueueProgress.collectAsState()
    val audioSpeechRate by viewModel.audioSpeechRate.collectAsState()
    val practiceProblem by viewModel.practiceProblem.collectAsState()
    val isSpeaking = audioTutorState == com.sigmamath.solver.core.audio.AudioTutorState.SPEAKING ||
        audioTutorState == com.sigmamath.solver.core.audio.AudioTutorState.PREPARING
    val isAudioPaused = audioTutorState == com.sigmamath.solver.core.audio.AudioTutorState.PAUSED

    var textFieldValue by remember {
        mutableStateOf(
            TextFieldValue(
                text = equation,
                selection = TextRange(equation.length)
            )
        )
    }

    // Keep textFieldValue in sync whenever ViewModel's inputEquation is updated externally (e.g. OCR, history, presets)
    LaunchedEffect(equation) {
        if (equation != textFieldValue.text) {
            val newCursorPos = if (textFieldValue.selection.start <= equation.length) {
                textFieldValue.selection.start
            } else {
                equation.length
            }
            textFieldValue = TextFieldValue(
                text = equation,
                selection = TextRange(newCursorPos)
            )
        }
    }

    val voiceRecognizer = remember { com.sigmamath.solver.lens.FloatingVoiceRecognizer(context) }
    val voiceState by voiceRecognizer.voiceState.collectAsState()
    val voiceRms by voiceRecognizer.rmsLevel.collectAsState()
    val voicePartial by voiceRecognizer.partialText.collectAsState()
    val voiceNormalizedPartial by voiceRecognizer.normalizedPartialText.collectAsState()

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            voiceRecognizer.startListening(isHindi = isHindi)
        } else {
            Toast.makeText(
                context,
                if (isHindi) "वॉइस इनपुट के लिए माइक्रोफ़ोन अनुमति आवश्यक है" else "Microphone permission required for voice input",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    LaunchedEffect(voiceState) {
        when (val state = voiceState) {
            is com.sigmamath.solver.lens.VoiceState.Success -> {
                textFieldValue = TextFieldValue(state.recognizedText, TextRange(state.recognizedText.length))
                viewModel.onEquationChange(state.recognizedText)
                viewModel.solve()
                voiceRecognizer.resetState()
            }
            is com.sigmamath.solver.lens.VoiceState.Error -> {
                Toast.makeText(context, state.message, Toast.LENGTH_SHORT).show()
                voiceRecognizer.resetState()
            }
            else -> {}
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            voiceRecognizer.destroy()
        }
    }

    fun handleKeypadInsertion(symbol: String) {
        val text = textFieldValue.text
        val sel = textFieldValue.selection
        val start = minOf(sel.start, sel.end).coerceIn(0, text.length)
        val end = maxOf(sel.start, sel.end).coerceIn(0, text.length)
        val hasSelection = start != end
        val selectedSubstring = if (hasSelection) text.substring(start, end) else ""

        val (insertedText, cursorOffset) = when {
            symbol == "(" -> {
                if (hasSelection) Pair("($selectedSubstring)", selectedSubstring.length + 2)
                else Pair("()", 1)
            }
            symbol.endsWith("(") -> {
                if (hasSelection) Pair("$symbol$selectedSubstring)", symbol.length + selectedSubstring.length + 1)
                else Pair("$symbol)", symbol.length)
            }
            else -> {
                Pair(symbol, symbol.length)
            }
        }

        val newText = text.substring(0, start) + insertedText + text.substring(end)
        val newCursor = (start + cursorOffset).coerceIn(0, newText.length)
        val updatedValue = TextFieldValue(text = newText, selection = TextRange(newCursor))
        textFieldValue = updatedValue
        viewModel.onEquationChange(newText)
    }

    fun handleKeypadBackspace() {
        val text = textFieldValue.text
        val sel = textFieldValue.selection
        val start = minOf(sel.start, sel.end).coerceIn(0, text.length)
        val end = maxOf(sel.start, sel.end).coerceIn(0, text.length)

        if (start != end) {
            val newText = text.substring(0, start) + text.substring(end)
            val updatedValue = TextFieldValue(text = newText, selection = TextRange(start))
            textFieldValue = updatedValue
            viewModel.onEquationChange(newText)
        } else if (start > 0) {
            val isBetweenEmptyParens = start < text.length && text[start - 1] == '(' && text[start] == ')'
            val newText = if (isBetweenEmptyParens) {
                text.substring(0, start - 1) + text.substring(start + 1)
            } else {
                text.substring(0, start - 1) + text.substring(start)
            }
            val newCursor = (start - 1).coerceIn(0, newText.length)
            val updatedValue = TextFieldValue(text = newText, selection = TextRange(newCursor))
            textFieldValue = updatedValue
            viewModel.onEquationChange(newText)
        }
    }

    var showKeypad by remember { mutableStateOf(true) }
    var showDrawPadDialog by remember { mutableStateOf(false) }
    var showGraphExplorerDialog by remember { mutableStateOf(false) }
    var activeSubScreen by remember { mutableStateOf(SolverSubScreen.MAIN) }

    LaunchedEffect(initialScanOpen, initialLibraryOpen) {
        when {
            initialScanOpen -> {
                activeSubScreen = SolverSubScreen.CAMERA_SCAN
                onScanOpened?.invoke()
            }
            initialLibraryOpen -> {
                activeSubScreen = SolverSubScreen.LIBRARY
                onLibraryOpened?.invoke()
            }
        }
    }

    BackHandler(enabled = activeSubScreen != SolverSubScreen.MAIN) {
        activeSubScreen = SolverSubScreen.MAIN
    }

    // Gallery Photo Picker (On-Device Dual-Script ML Kit OCR + 2D Geometric Math)
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                try {
                    val (loaded, detectedText) = withContext(Dispatchers.IO) {
                        var bitmap: Bitmap? = null
                        val ocrProcessor = MathOcrProcessor()
                        try {
                            bitmap = ImageOptimizationUtil.decodeSampledBitmapFromUri(
                                context = context,
                                uri = uri,
                                reqWidth = 1080,
                                reqHeight = 1920
                            )
                            if (bitmap == null) {
                                Pair(false, "")
                            } else {
                                val ocrText = ocrProcessor.recognizeBitmap(
                                    bitmap = bitmap,
                                    forceHighContrastFallback = true,
                                    preferDevanagariIfPresent = true
                                )
                                Pair(true, ocrText)
                            }
                        } finally {
                            try {
                                ocrProcessor.close()
                            } catch (_: Exception) {}
                            try {
                                if (bitmap != null && !bitmap.isRecycled) {
                                    bitmap.recycle()
                                }
                            } catch (_: Exception) {}
                        }
                    }

                    if (!loaded) {
                        Toast.makeText(
                            context,
                            if (isHindi) "फोटो लोड नहीं हो सकी" else "Could not load photo",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else if (detectedText.isNotBlank()) {
                        viewModel.setEquation(detectedText)
                        viewModel.solveMath(detectedText)
                    } else {
                        Toast.makeText(
                            context,
                            if (isHindi) "फोटो में गणित का समीकरण स्पष्ट नहीं पढ़ा जा सका। कृपया साफ फोटो चुनें या टाइप करें।" else "Could not clearly read equation from photo. Please choose a clearer photo or type it.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                } catch (e: Exception) {
                    com.sigmamath.solver.core.util.Logger.e("Gallery photo OCR failed", e, "SolverScreen")
                    Toast.makeText(
                        context,
                        if (isHindi) "फोटो प्रोसेस करने में समस्या आई। कृपया पुनः प्रयास करें।"
                        else "Could not process the selected photo. Please try again.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    // Suppress system keyboard when custom math keypad is active
    LaunchedEffect(showKeypad) {
        if (showKeypad) {
            keyboardController?.hide()
        }
    }

    when (activeSubScreen) {
        SolverSubScreen.CAMERA_SCAN -> {
            CameraScanScreen(
                viewModel = viewModel,
                onNavigateBack = { activeSubScreen = SolverSubScreen.MAIN },
                onSolveEquation = { scannedText ->
                    if (scannedText.isNotBlank()) {
                        viewModel.setEquation(scannedText)
                        viewModel.solveMath(scannedText)
                    }
                    activeSubScreen = SolverSubScreen.MAIN
                },
                showTopBar = true
            )
        }
        SolverSubScreen.LIBRARY -> {
            HistoryScreen(
                viewModel = viewModel,
                onSelectProblem = {
                    activeSubScreen = SolverSubScreen.MAIN
                },
                onBack = {
                    activeSubScreen = SolverSubScreen.MAIN
                }
            )
        }
        SolverSubScreen.MAIN -> {
        val quickPills = listOf(
            "x/2 + 3 = 5",
            "(x + 1)^2 = 4",
            "log(x) = 2",
            "d/dx(x/(x+1))",
            "∫ sin^2(x) dx",
            "det([1,2,3;0,4,5;1,0,6])",
            "1/2 + 1/3 + 1/4",
            "(x+1)(x+2)(x+3)"
        )

        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            val isCompact = maxWidth < 360.dp
            val horizontalPadding = if (isCompact) 8.dp else 12.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .align(Alignment.TopCenter)
            ) {
                // App Top Bar (Consistent logo and title adjustment matching SettingsScreen)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPadding, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_app_logo),
                            contentDescription = if (isHindi) "सिग्मा मैथ्स लोगो" else "SigmaMath Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                                    RoundedCornerShape(10.dp)
                                )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = if (isHindi) "सिग्मा मैथ्स" else "SigmaMath",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = if (isHindi) "ऑफ़लाइन-फर्स्ट गणित सॉल्वर" else "Offline-First Math Solver",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Library (लाइब्रेरी) Top Bar Button
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                                .clickable {
                                    activeSubScreen = SolverSubScreen.LIBRARY
                                }
                                .testTag("top_library_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    Icons.Default.FolderSpecial,
                                    contentDescription = "Library",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isHindi) "लाइब्रेरी" else "Library",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Language Switcher (हिंदी / English)
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                                .clickable {
                                    viewModel.setLanguage(if (isHindi) "en" else "hi")
                                }
                                .testTag("language_toggle_solver")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    Icons.Default.Translate,
                                    contentDescription = "Language",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isHindi) "हिंदी" else "English",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

            // Main Scrollable Area for problem input and solutions
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Quick equation chips row with Library shortcut chip
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistChip(
                            onClick = {
                                activeSubScreen = SolverSubScreen.LIBRARY
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.History,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            label = {
                                Text(
                                    text = if (isHindi) "लाइब्रेरी" else "Library",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.primary,
                                leadingIconContentColor = MaterialTheme.colorScheme.primary
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.testTag("quick_chip_library")
                        )

                        AssistChip(
                            onClick = onNavigateToFormulas,
                            leadingIcon = {
                                Icon(
                                    Icons.AutoMirrored.Filled.MenuBook,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.tertiary
                                )
                            },
                            label = {
                                Text(
                                    text = if (isHindi) "सूत्र सूची" else "Formulas",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.tertiary,
                                leadingIconContentColor = MaterialTheme.colorScheme.tertiary
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.testTag("quick_chip_formulas")
                        )

                        AssistChip(
                            onClick = { showGraphExplorerDialog = true },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.AutoGraph,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            },
                            label = {
                                Text(
                                    text = if (isHindi) "2D/3D ग्राफ़" else "2D/3D Graph",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.secondary,
                                leadingIconContentColor = MaterialTheme.colorScheme.secondary
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.testTag("quick_chip_graph_2d_3d")
                        )

                        quickPills.forEach { pill ->
                            SuggestionChip(
                                onClick = {
                                    viewModel.setEquation(pill)
                                    viewModel.solve()
                                },
                                label = {
                                    PrettyMathText(
                                        expression = pill,
                                        fontSize = 12.sp,
                                        textColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                colors = SuggestionChipDefaults.suggestionChipColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.testTag("pill_$pill")
                            )
                        }
                    }
                }

                // Math Equation Input Field Card
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            val liveBadge = remember(textFieldValue.text) {
                                PolynomialAndEquationHelper.detectLiveBadge(textFieldValue.text)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = if (isHindi) "समीकरण या प्रश्न दर्ज करें" else "Enter Equation or Problem",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (liveBadge != null) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        val badgeBg = when (liveBadge.kind) {
                                            "calculus" -> MaterialTheme.colorScheme.tertiaryContainer
                                            "matrix" -> MaterialTheme.colorScheme.secondaryContainer
                                            "word" -> MaterialTheme.colorScheme.primaryContainer
                                            else -> MaterialTheme.colorScheme.surfaceVariant
                                        }
                                        val badgeFg = when (liveBadge.kind) {
                                            "calculus" -> MaterialTheme.colorScheme.onTertiaryContainer
                                            "matrix" -> MaterialTheme.colorScheme.onSecondaryContainer
                                            "word" -> MaterialTheme.colorScheme.onPrimaryContainer
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = badgeBg,
                                            modifier = Modifier.testTag("live_query_domain_badge")
                                        ) {
                                            Text(
                                                text = if (isHindi) liveBadge.labelHi else liveBadge.labelEn,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = badgeFg,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        showKeypad = !showKeypad
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("toggle_keypad_btn")
                                ) {
                                    Icon(
                                        imageVector = if (showKeypad) Icons.Default.KeyboardHide else Icons.Default.Keyboard,
                                        contentDescription = if (isHindi) "कीपैड टॉगल" else "Keypad Toggle",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            OutlinedTextField(
                                value = textFieldValue,
                                onValueChange = { newValue ->
                                    textFieldValue = newValue
                                    viewModel.onEquationChange(newValue.text)
                                },
                                placeholder = {
                                    Text(
                                        text = if (isHindi) "उदा. 2x + 5 = 15 या x^2 - 5x + 6 = 0" else "e.g. 2x + 5 = 15 or x^2 - 5x + 6 = 0",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                        fontSize = 15.sp
                                    )
                                },
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        val isVoiceActive = voiceState is com.sigmamath.solver.lens.VoiceState.Listening ||
                                            voiceState is com.sigmamath.solver.lens.VoiceState.Starting
                                        IconButton(
                                            onClick = {
                                                if (isVoiceActive) {
                                                    voiceRecognizer.stopListening()
                                                } else {
                                                    if (FloatingVoiceRecognizer.hasAudioPermission(context)) {
                                                        voiceRecognizer.startListening(isHindi = isHindi)
                                                    } else {
                                                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                    }
                                                }
                                            },
                                            modifier = Modifier.testTag("voice_input_btn")
                                        ) {
                                            Icon(
                                                imageVector = if (isVoiceActive) Icons.Default.MicOff else Icons.Default.Mic,
                                                contentDescription = if (isHindi) "बोलकर इनपुट करें" else "Voice Input",
                                                tint = if (isVoiceActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                            )
                                        }

                                        if (textFieldValue.text.isNotBlank()) {
                                            IconButton(
                                                onClick = {
                                                    textFieldValue = TextFieldValue("", TextRange.Zero)
                                                    viewModel.onClearInput()
                                                },
                                                modifier = Modifier.testTag("clear_input_btn")
                                            ) {
                                                Icon(
                                                    Icons.Default.Clear,
                                                    contentDescription = if (isHindi) "हटाएँ" else "Clear",
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { focusState ->
                                        if (focusState.isFocused && showKeypad) {
                                            keyboardController?.hide()
                                        }
                                    }
                                    .testTag("equation_input"),
                                shape = RoundedCornerShape(12.dp),
                                textStyle = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { viewModel.solve() }),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                                )
                            )

                            // Live Formatted Math Preview Strip when typing symbolic math notation
                            val showLivePreview = remember(textFieldValue.text) {
                                val t = textFieldValue.text.trim()
                                t.length in 2..90 &&
                                        !t.any { it in '\u0900'..'\u097F' } &&
                                        (t.contains("^") || t.contains("sqrt") || t.contains("∫") ||
                                                t.contains("d/dx", ignoreCase = true) || t.contains("pi", ignoreCase = true) ||
                                                t.contains("<= ") || t.contains(">=") || t.contains("/"))
                            }
                            AnimatedVisibility(visible = showLivePreview) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp)
                                        .testTag("live_pretty_math_preview")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isHindi) "पूर्वावलोकन:" else "Preview:",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        PrettyMathText(
                                            expression = textFieldValue.text.trim(),
                                            fontSize = 14.sp,
                                            textColor = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            // Live Voice Waveform & Partial Speech Bar
                            val isVoiceListeningNow = voiceState is com.sigmamath.solver.lens.VoiceState.Listening ||
                                voiceState is com.sigmamath.solver.lens.VoiceState.Starting
                            AnimatedVisibility(visible = isVoiceListeningNow) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp)
                                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                        .testTag("solver_voice_waveform_bar")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.height(22.dp)
                                        ) {
                                            val multipliers = listOf(0.45f, 0.75f, 1.0f, 0.8f, 0.5f)
                                            multipliers.forEach { mul ->
                                                val barHeight = (6f + voiceRms * 16f * mul).coerceIn(5f, 22f).dp
                                                Box(
                                                    modifier = Modifier
                                                        .width(4.dp)
                                                        .height(barHeight)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.primary)
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (voiceState is com.sigmamath.solver.lens.VoiceState.Starting) {
                                                    if (isHindi) "माइक्रोफ़ोन तैयार हो रहा है..." else "Starting microphone..."
                                                } else if (voicePartial.isNotBlank()) {
                                                    voicePartial
                                                } else {
                                                    if (isHindi) "सुन रहा हूँ... अपना प्रश्न बोलें" else "Listening... Speak your math problem"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (voiceNormalizedPartial.isNotBlank() && voiceNormalizedPartial != voicePartial) {
                                                Text(
                                                    text = "📐 $voiceNormalizedPartial",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        FilledTonalButton(
                                            onClick = { voiceRecognizer.stopListening() },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                            modifier = Modifier.heightIn(min = 36.dp)
                                        ) {
                                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (isHindi) "रोकें" else "Stop", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        activeSubScreen = SolverSubScreen.CAMERA_SCAN
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                        .testTag("btn_camera_scan_solver"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.tertiary
                                    ),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.CameraEnhance,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = if (isHindi) "कैमरा" else "Camera",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                }

                                FilledTonalButton(
                                    onClick = {
                                        galleryLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                        .testTag("btn_gallery_picker_solver"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.primary
                                    ),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.PhotoLibrary,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = if (isHindi) "गैलरी" else "Gallery",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                }

                                FilledTonalButton(
                                    onClick = { showDrawPadDialog = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                        .testTag("btn_draw_math_solver"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.secondary
                                    ),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Draw,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = if (isHindi) "लिखें" else "Draw",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                }

                                Button(
                                    onClick = { viewModel.solve() },
                                    modifier = Modifier
                                        .weight(1.15f)
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_solve_now"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Calculate,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = if (isHindi) "हल" else "Solve",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // Results and States
                when (val state = uiState) {
                is SolverUiState.Idle -> {
                    item {
                        SmartStarterDeckCard(
                            isHindi = isHindi,
                            onSelectExample = { exampleExpr ->
                                viewModel.setEquation(exampleExpr)
                                viewModel.solveMath(exampleExpr)
                            }
                        )
                    }
                }
                is SolverUiState.Solving -> {
                    item {
                        SolvingProgressCard(state = state, isHindi = isHindi)
                    }
                }
                is SolverUiState.Solved -> {
                    item {
                        SolutionCard(
                            solution = state.solution,
                            isHindi = isHindi,
                            isSpeaking = isSpeaking,
                            isAudioPaused = isAudioPaused,
                            currentAudioSentence = audioTutorSentence,
                            highlightedWordRange = audioHighlightedWordRange,
                            audioQueueProgress = audioQueueProgress,
                            audioSpeechRate = audioSpeechRate,
                            onToggleAudio = { activeSolution ->
                                when {
                                    isSpeaking -> viewModel.pauseAudioSolution()
                                    isAudioPaused -> viewModel.resumeAudioSolution()
                                    else -> viewModel.playAudioSolution(activeSolution)
                                }
                            },
                            onPauseAudio = { viewModel.pauseAudioSolution() },
                            onResumeAudio = { viewModel.resumeAudioSolution() },
                            onChangeAudioSpeed = { rate -> viewModel.setAudioSpeechRate(rate) },
                            onSpeakStep = { stepSpeech, onDone ->
                                viewModel.playAudioStep(stepSpeech, isHindi, onDone)
                            },
                            onStopAudio = {
                                viewModel.stopAudioSolution()
                            },
                            onPracticeSimilar = {
                                viewModel.generateSimilarPracticeProblem(state.solution.problem, state.solution.category)
                            },
                            practiceProblem = practiceProblem,
                            onLoadPracticeProblem = { newProblem ->
                                viewModel.onEquationChange(newProblem)
                                viewModel.solveMath(newProblem)
                            },
                            onSolveAnother = {
                                viewModel.stopAudioSolution()
                                viewModel.clearPracticeProblem()
                                viewModel.onClearInput()
                            }
                        )
                    }
                }
                is SolverUiState.Error -> {
                    item {
                        SolverErrorCard(
                            state = state,
                            isHindi = isHindi,
                            onRetry = { viewModel.retry() },
                            onDismiss = { viewModel.onClearInput() },
                            onTryExample = { ex ->
                                viewModel.setEquation(ex)
                                viewModel.solveMath(ex)
                            }
                        )
                    }
                }
            }
        }

        // Smart Math Keypad at Bottom
        AnimatedVisibility(
            visible = showKeypad,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            MathKeypad(
                onKeyPress = { handleKeypadInsertion(it) },
                onBackspace = { handleKeypadBackspace() },
                onClear = {
                    textFieldValue = TextFieldValue("", TextRange.Zero)
                    viewModel.onClearInput()
                },
                onSolve = { viewModel.solve() },
                isHindi = isHindi
            )
        }
            }

            if (showDrawPadDialog) {
                Dialog(
                    onDismissRequest = { showDrawPadDialog = false },
                    properties = DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 8.dp,
                        modifier = Modifier
                            .fillMaxWidth(0.94f)
                            .fillMaxHeight(0.68f)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.Draw,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = if (isHindi) "हस्तलेखन से गणित हल करें (Digital Ink)" else "Handwriting Math Pad (Digital Ink)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                IconButton(
                                    onClick = { showDrawPadDialog = false },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = if (isHindi) "बंद करें" else "Close"
                                    )
                                }
                            }
                            HorizontalDivider()
                            MathScratchpadBoard(
                                onSolveEquation = { drawnEquation ->
                                    showDrawPadDialog = false
                                    viewModel.setEquation(drawnEquation)
                                    viewModel.solveMath(drawnEquation)
                                },
                                isHindi = isHindi,
                                darkSurfaceStyle = false,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            )
                        }
                    }
                }
            }

            if (showGraphExplorerDialog) {
                val solvedGraphExpr = (uiState as? SolverUiState.Solved)?.solution?.graphData?.functionExpression
                val initialGraphExpr = when {
                    !solvedGraphExpr.isNullOrBlank() -> solvedGraphExpr
                    equation.contains("x", ignoreCase = true) && !equation.contains("=") -> equation.trim()
                    else -> "x^2 - 4"
                }
                Dialog(
                    onDismissRequest = { showGraphExplorerDialog = false },
                    properties = DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 8.dp,
                        modifier = Modifier
                            .fillMaxWidth(0.95f)
                            .fillMaxHeight(0.78f)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.AutoGraph,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = if (isHindi) "इंटरैक्टिव 2D/3D ग्राफ़ एक्सप्लोरर" else "Interactive 2D/3D Graph Explorer",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                IconButton(
                                    onClick = { showGraphExplorerDialog = false },
                                    modifier = Modifier.testTag("btn_close_solver_graph_dialog")
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = if (isHindi) "बंद करें" else "Close"
                                    )
                                }
                            }
                            HorizontalDivider()
                            FloatingGraphEngine(
                                initialFunction = initialGraphExpr,
                                isHindi = isHindi,
                                darkSurfaceStyle = false,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
  }
}
