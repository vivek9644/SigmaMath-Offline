package com.sigmamath.solver.ui.screens

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CameraEnhance
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardHide
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sigmamath.solver.R
import com.sigmamath.solver.data.engine.PolynomialAndEquationHelper
import com.sigmamath.solver.data.model.SolverUiState
import com.sigmamath.solver.lens.FloatingVoiceRecognizer
import com.sigmamath.solver.ui.components.PrettyMathText
import com.sigmamath.solver.ui.components.ScientificSmartKeypad
import com.sigmamath.solver.ui.components.SmartStarterDeckCard
import com.sigmamath.solver.ui.components.SolutionCard
import com.sigmamath.solver.ui.components.SolverErrorCard
import com.sigmamath.solver.ui.components.SolvingProgressCard
import com.sigmamath.solver.ui.components.UnitConverterAndConstantsDialog
import com.sigmamath.solver.ui.components.VisualFractionBuilderDialog
import com.sigmamath.solver.ui.components.VisualMatrixBuilderDialog
import com.sigmamath.solver.ui.viewmodel.MathViewModel

private enum class SolverSubScreen {
    MAIN,
    CAMERA_SCAN,
    GALLERY_CROP
}

@Composable
fun SolverScreen(
    viewModel: MathViewModel,
    modifier: Modifier = Modifier,
    initialScanOpen: Boolean = false,
    onScanOpened: (() -> Unit)? = null,
    initialOpenGraph: Boolean = false,
    onGraphOpened: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val equation by viewModel.inputEquation.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    val userPrefs by viewModel.userPreferences.collectAsStateWithLifecycle()
    val isHindi = language == "hi"
    val isProMode = userPrefs.isAdvancedMathMode

    var pendingGalleryUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val audioTutorState by viewModel.audioTutorState.collectAsStateWithLifecycle()
    val audioTutorSentence by viewModel.audioTutorSentence.collectAsStateWithLifecycle()
    val audioHighlightedWordRange by viewModel.audioHighlightedWordRange.collectAsStateWithLifecycle()
    val audioQueueProgress by viewModel.audioQueueProgress.collectAsStateWithLifecycle()
    val audioSpeechRate by viewModel.audioSpeechRate.collectAsStateWithLifecycle()
    val practiceProblem by viewModel.practiceProblem.collectAsStateWithLifecycle()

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

    val voiceRecognizer = remember { FloatingVoiceRecognizer(context) }
    val voiceState by voiceRecognizer.voiceState.collectAsStateWithLifecycle()
    val voiceRms by voiceRecognizer.rmsLevel.collectAsStateWithLifecycle()
    val voicePartial by voiceRecognizer.partialText.collectAsStateWithLifecycle()
    val voiceNormalizedPartial by voiceRecognizer.normalizedPartialText.collectAsStateWithLifecycle()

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

    var offlineVoicePackErrorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(voiceState) {
        when (val state = voiceState) {
            is com.sigmamath.solver.lens.VoiceState.Starting,
            is com.sigmamath.solver.lens.VoiceState.Listening -> {
                offlineVoicePackErrorMsg = null
            }
            is com.sigmamath.solver.lens.VoiceState.Success -> {
                offlineVoicePackErrorMsg = null
                textFieldValue = TextFieldValue(state.recognizedText, TextRange(state.recognizedText.length))
                viewModel.onEquationChange(state.recognizedText)
                voiceRecognizer.resetState()
                Toast.makeText(
                    context,
                    if (isHindi) "सुना गया — जाँचें और 'हल करें' दबाएँ" else "Heard — review and tap Solve",
                    Toast.LENGTH_SHORT
                ).show()
            }
            is com.sigmamath.solver.lens.VoiceState.Error -> {
                if (state.isOfflinePackIssue) {
                    offlineVoicePackErrorMsg = state.message
                } else {
                    Toast.makeText(context, state.message, Toast.LENGTH_SHORT).show()
                }
                voiceRecognizer.resetState()
            }
            else -> {}
        }
    }

    DisposableEffect(Unit) {
        onDispose { voiceRecognizer.destroy() }
    }

    fun handleKeypadInsertion(symbol: String) {
        val text = textFieldValue.text
        val sel = textFieldValue.selection
        val start = minOf(sel.start, sel.end).coerceIn(0, text.length)
        val end = maxOf(sel.start, sel.end).coerceIn(0, text.length)
        val hasSelection = start != end
        val selectedSubstring = if (hasSelection) text.substring(start, end) else ""

        if (symbol == ")" && !hasSelection && start < text.length && text[start] == ')') {
            val openCount = text.count { it == '(' }
            val closeCount = text.count { it == ')' }
            if (openCount <= closeCount) {
                textFieldValue = textFieldValue.copy(selection = TextRange(start + 1))
                return
            }
        }

        val (insertedText, cursorOffset) = when {
            symbol == "(" -> {
                if (hasSelection) Pair("($selectedSubstring)", selectedSubstring.length + 2)
                else Pair("(", 1)
            }
            symbol.endsWith("(") -> {
                if (hasSelection) Pair("$symbol$selectedSubstring)", symbol.length + selectedSubstring.length + 1)
                else Pair("$symbol)", symbol.length)
            }
            else -> Pair(symbol, symbol.length)
        }

        val newText = text.substring(0, start) + insertedText + text.substring(end)
        val newCursor = (start + cursorOffset).coerceIn(0, newText.length)
        textFieldValue = TextFieldValue(text = newText, selection = TextRange(newCursor))
        viewModel.onEquationChange(newText)
    }

    fun handleKeypadBackspace() {
        val text = textFieldValue.text
        val sel = textFieldValue.selection
        val start = minOf(sel.start, sel.end).coerceIn(0, text.length)
        val end = maxOf(sel.start, sel.end).coerceIn(0, text.length)

        if (start != end) {
            val newText = text.substring(0, start) + text.substring(end)
            textFieldValue = TextFieldValue(text = newText, selection = TextRange(start))
            viewModel.onEquationChange(newText)
        } else if (start > 0) {
            val isBetweenEmptyParens = start < text.length && text[start - 1] == '(' && text[start] == ')'
            val newText = if (isBetweenEmptyParens) {
                text.substring(0, start - 1) + text.substring(start + 1)
            } else {
                text.substring(0, start - 1) + text.substring(start)
            }
            val newCursor = (start - 1).coerceIn(0, newText.length)
            textFieldValue = TextFieldValue(text = newText, selection = TextRange(newCursor))
            viewModel.onEquationChange(newText)
        }
    }

    var showKeypad by remember { mutableStateOf(uiState !is SolverUiState.Solved) }
    val equationInputInteractionSource = remember { MutableInteractionSource() }
    var showGraphExplorerDialog by remember { mutableStateOf(false) }
    var showUnitConverterDialog by remember { mutableStateOf(false) }
    var showMatrixBuilderDialog by remember { mutableStateOf(false) }
    var showFractionBuilderDialog by remember { mutableStateOf(false) }
    var showToolsSheet by remember { mutableStateOf(false) }
    var showScanSourceSheet by remember { mutableStateOf(false) }
    var activeSubScreen by remember { mutableStateOf(SolverSubScreen.MAIN) }

    LaunchedEffect(uiState) {
        when (uiState) {
            is SolverUiState.Solved -> {
                showKeypad = false
                keyboardController?.hide()
            }
            is SolverUiState.Idle -> {
                showKeypad = true
            }
            else -> Unit
        }
    }

    LaunchedEffect(equationInputInteractionSource) {
        equationInputInteractionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release && !showKeypad) {
                showKeypad = true
            }
        }
    }

    LaunchedEffect(initialScanOpen) {
        if (initialScanOpen) {
            activeSubScreen = SolverSubScreen.CAMERA_SCAN
            onScanOpened?.invoke()
        }
    }

    LaunchedEffect(initialOpenGraph) {
        if (initialOpenGraph) {
            showGraphExplorerDialog = true
            onGraphOpened?.invoke()
        }
    }

    BackHandler(enabled = activeSubScreen != SolverSubScreen.MAIN) {
        activeSubScreen = SolverSubScreen.MAIN
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingGalleryUri = uri
            activeSubScreen = SolverSubScreen.GALLERY_CROP
        }
    }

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
                onGalleryImagePicked = { uri ->
                    pendingGalleryUri = uri
                    activeSubScreen = SolverSubScreen.GALLERY_CROP
                },
                showTopBar = true
            )
        }
        SolverSubScreen.GALLERY_CROP -> {
            val cropUri = pendingGalleryUri
            if (cropUri != null) {
                GalleryCropScreen(
                    imageUri = cropUri,
                    isHindi = isHindi,
                    onNavigateBack = {
                        pendingGalleryUri = null
                        activeSubScreen = SolverSubScreen.MAIN
                    },
                    onSolveEquation = { scannedText ->
                        pendingGalleryUri = null
                        activeSubScreen = SolverSubScreen.MAIN
                        if (scannedText.isNotBlank()) {
                            viewModel.setEquation(scannedText)
                            viewModel.solveMath(scannedText)
                        }
                    }
                )
            } else {
                activeSubScreen = SolverSubScreen.MAIN
            }
        }
        SolverSubScreen.MAIN -> {
            val smartPills = remember(isProMode) {
                if (isProMode) {
                    listOf(
                        "d/dx(x/(x+1))",
                        "∫ sin^2(x) dx",
                        "det([1,2,3;0,4,5;1,0,6])",
                        "log(x) = 2"
                    )
                } else {
                    listOf(
                        "2x + 5 = 15",
                        "(x + 1)^2 = 4",
                        "1/2 + 1/3 + 1/4",
                        "x^2 - 5x + 6 = 0"
                    )
                }
            }

            val isVoiceActive = voiceState is com.sigmamath.solver.lens.VoiceState.Listening ||
                voiceState is com.sigmamath.solver.lens.VoiceState.Starting

            BoxWithConstraints(
                modifier = modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                val isCompact = maxWidth < 360.dp
                val horizontalPadding = if (isCompact) 8.dp else 14.dp

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 680.dp)
                        .align(Alignment.TopCenter)
                ) {
                    // Calm App Top Bar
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
                                    text = if (isProMode) {
                                        if (isHindi) "प्रो कॉलेज मोड • 100% ऑफ़लाइन" else "Pro College Mode • 100% Offline"
                                    } else {
                                        if (isHindi) "100% ऑफ़लाइन गणित सॉल्वर" else "100% Offline Math Solver"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { viewModel.setLanguage(if (isHindi) "en" else "hi") }
                                .testTag("language_toggle_solver")
                        ) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Translate,
                                        contentDescription = if (isHindi) "भाषा बदलें" else "Switch Language",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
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

                    // Main Scrollable Workspace
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Single "Tools" Bottom Sheet Trigger + 4 Smart Example Chips
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AssistChip(
                                    onClick = { showToolsSheet = true },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Build,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = if (isHindi) "टूल्स (Tools)" else "Tools",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        labelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_open_tools_sheet")
                                )

                                smartPills.forEach { pill ->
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
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("pill_$pill")
                                    )
                                }
                            }
                        }

                        // Focused Smart Input Box + 2 Input Methods (Scan, Voice) + Solve CTA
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
                                            onClick = { showKeypad = !showKeypad },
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
                                        interactionSource = equationInputInteractionSource,
                                        placeholder = {
                                            Text(
                                                text = if (isHindi) "उदा. 2x + 5 = 15 या x^2 - 5x + 6 = 0" else "e.g. 2x + 5 = 15 or x^2 - 5x + 6 = 0",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                                fontSize = 15.sp
                                            )
                                        },
                                        trailingIcon = {
                                            if (textFieldValue.text.isNotBlank()) {
                                                IconButton(
                                                    onClick = {
                                                        textFieldValue = TextFieldValue("", TextRange.Zero)
                                                        viewModel.onClearInput()
                                                    },
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .testTag("clear_input_btn")
                                                ) {
                                                    Icon(
                                                        Icons.Default.Clear,
                                                        contentDescription = if (isHindi) "हटाएँ" else "Clear",
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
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

                                    val showLivePreview = remember(textFieldValue.text) {
                                        val t = textFieldValue.text.trim()
                                        t.length in 2..90 &&
                                            !t.any { it in '\u0900'..'\u097F' } &&
                                            (t.contains("^") || t.contains("sqrt") || t.contains("∫") ||
                                                t.contains("d/dx", ignoreCase = true) || t.contains("pi", ignoreCase = true) ||
                                                t.contains("<=") || t.contains(">=") || t.contains("/"))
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

                                    // Live Voice Waveform Bar
                                    AnimatedVisibility(visible = isVoiceActive) {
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
                                                            text = voiceNormalizedPartial,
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
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(if (isHindi) "रोकें" else "Stop", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }

                                    // Inline Offline Voice Pack Recovery Card with direct Android Settings shortcut
                                    AnimatedVisibility(visible = offlineVoicePackErrorMsg != null) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 8.dp)
                                                .testTag("voice_offline_pack_banner")
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = offlineVoicePackErrorMsg.orEmpty(),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    IconButton(
                                                        onClick = { offlineVoicePackErrorMsg = null },
                                                        modifier = Modifier
                                                            .size(48.dp)
                                                            .testTag("voice_offline_pack_dismiss_btn")
                                                    ) {
                                                        Icon(
                                                            Icons.Default.Clear,
                                                            contentDescription = if (isHindi) "बंद करें" else "Dismiss",
                                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                                FilledTonalButton(
                                                    onClick = {
                                                        val opened = FloatingVoiceRecognizer.openOfflineSpeechSettings(context)
                                                        if (!opened) {
                                                            Toast.makeText(
                                                                context,
                                                                if (isHindi) "वॉइस सेटिंग्स नहीं खुल सकीं" else "Could not open voice settings",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                    },
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 48.dp)
                                                        .testTag("voice_offline_pack_settings_btn")
                                                ) {
                                                    Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        text = if (isHindi) "ऑफ़लाइन वॉइस पैक सेटिंग्स खोलें" else "Open Offline Voice Pack Settings",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    // Focused Input Actions: Scan (Camera/Gallery), Voice, and Solve CTA
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilledTonalButton(
                                            onClick = { showScanSourceSheet = true },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                                .testTag("btn_camera_scan_solver"),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.filledTonalButtonColors(
                                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                contentColor = MaterialTheme.colorScheme.primary
                                            ),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                                        ) {
                                            Icon(Icons.Default.CameraEnhance, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (isHindi) "स्कैन" else "Scan",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                maxLines = 1
                                            )
                                        }

                                        FilledTonalButton(
                                            onClick = {
                                                if (isVoiceActive) {
                                                    voiceRecognizer.stopListening()
                                                } else if (FloatingVoiceRecognizer.hasAudioPermission(context)) {
                                                    voiceRecognizer.startListening(isHindi = isHindi)
                                                } else {
                                                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                }
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                                .testTag("voice_input_btn"),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.filledTonalButtonColors(
                                                containerColor = if (isVoiceActive) {
                                                    MaterialTheme.colorScheme.errorContainer
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceVariant
                                                },
                                                contentColor = if (isVoiceActive) {
                                                    MaterialTheme.colorScheme.onErrorContainer
                                                } else {
                                                    MaterialTheme.colorScheme.tertiary
                                                }
                                            ),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isVoiceActive) Icons.Default.MicOff else Icons.Default.Mic,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (isHindi) "बोलें" else "Voice",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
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
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                                        ) {
                                            Icon(Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (isHindi) "हल करें" else "Solve",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Solver States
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
                                item { SolvingProgressCard(state = state, isHindi = isHindi) }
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
                                        onStopAudio = { viewModel.stopAudioSolution() },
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

                    // Smart Math Keypad
                    AnimatedVisibility(
                        visible = showKeypad,
                        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                    ) {
                        val cursorIdx = minOf(textFieldValue.selection.start, textFieldValue.selection.end)
                            .coerceIn(0, textFieldValue.text.length)
                        ScientificSmartKeypad(
                            onKeyPress = { handleKeypadInsertion(it) },
                            onBackspace = { handleKeypadBackspace() },
                            onClear = {
                                textFieldValue = TextFieldValue("", TextRange.Zero)
                                viewModel.onClearInput()
                            },
                            onSolve = { viewModel.solve() },
                            isHindi = isHindi,
                            angleUnit = userPrefs.angleUnit,
                            currentExpressionBeforeCursor = textFieldValue.text.substring(0, cursorIdx),
                            onToggleAngleUnit = { viewModel.toggleAngleUnit() },
                            onReplaceEquation = { expr ->
                                textFieldValue = TextFieldValue(expr, TextRange(expr.length))
                                viewModel.setEquation(expr)
                            },
                            onReplaceAndSolve = { expr ->
                                textFieldValue = TextFieldValue(expr, TextRange(expr.length))
                                viewModel.setEquation(expr)
                                viewModel.solveMath(expr)
                            },
                            onOpenMatrixBuilder = { showMatrixBuilderDialog = true }
                        )
                    }
                }

                if (showScanSourceSheet) {
                    ScanSourceBottomSheet(
                        isHindi = isHindi,
                        onDismiss = { showScanSourceSheet = false },
                        onCameraScan = {
                            showScanSourceSheet = false
                            activeSubScreen = SolverSubScreen.CAMERA_SCAN
                        },
                        onGalleryPick = {
                            showScanSourceSheet = false
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                }

                if (showToolsSheet) {
                    SolverToolsBottomSheet(
                        isHindi = isHindi,
                        isProMode = isProMode,
                        onDismiss = { showToolsSheet = false },
                        onOpenGraph = {
                            showToolsSheet = false
                            showGraphExplorerDialog = true
                        },
                        onOpenUnitConverter = {
                            showToolsSheet = false
                            showUnitConverterDialog = true
                        },
                        onOpenMatrixBuilder = {
                            showToolsSheet = false
                            showMatrixBuilderDialog = true
                        },
                        onOpenFractionBuilder = {
                            showToolsSheet = false
                            showFractionBuilderDialog = true
                        },
                        onToggleProMode = { viewModel.setAdvancedMathMode(it) }
                    )
                }

                if (showGraphExplorerDialog) {
                    val solvedGraphExpr = (uiState as? SolverUiState.Solved)?.solution?.graphData?.functionExpression
                    val initialGraphExpr = when {
                        !solvedGraphExpr.isNullOrBlank() -> solvedGraphExpr
                        equation.contains("x", ignoreCase = true) && !equation.contains("=") -> equation.trim()
                        else -> "x^2 - 4"
                    }
                    SolverGraphExplorerDialog(
                        initialGraphExpr = initialGraphExpr,
                        isHindi = isHindi,
                        onDismiss = { showGraphExplorerDialog = false }
                    )
                }

                if (showUnitConverterDialog) {
                    UnitConverterAndConstantsDialog(
                        isHindi = isHindi,
                        onInsertIntoSolver = { valueStr ->
                            showUnitConverterDialog = false
                            handleKeypadInsertion(valueStr)
                        },
                        onDismiss = { showUnitConverterDialog = false }
                    )
                }

                if (showMatrixBuilderDialog) {
                    VisualMatrixBuilderDialog(
                        isHindi = isHindi,
                        onDismiss = { showMatrixBuilderDialog = false },
                        onInsert = { expr ->
                            showMatrixBuilderDialog = false
                            handleKeypadInsertion(expr)
                        },
                        onInsertAndSolve = { expr ->
                            showMatrixBuilderDialog = false
                            textFieldValue = TextFieldValue(expr, TextRange(expr.length))
                            viewModel.setEquation(expr)
                            viewModel.solveMath(expr)
                        }
                    )
                }

                if (showFractionBuilderDialog) {
                    VisualFractionBuilderDialog(
                        isHindi = isHindi,
                        onDismiss = { showFractionBuilderDialog = false },
                        onInsert = { expr ->
                            showFractionBuilderDialog = false
                            handleKeypadInsertion(expr)
                        },
                        onInsertAndSolve = { expr ->
                            showFractionBuilderDialog = false
                            textFieldValue = TextFieldValue(expr, TextRange(expr.length))
                            viewModel.setEquation(expr)
                            viewModel.solveMath(expr)
                        }
                    )
                }
            }
        }
    }
}
