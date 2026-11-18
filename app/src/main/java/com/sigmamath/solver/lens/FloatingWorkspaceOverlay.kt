package com.sigmamath.solver.lens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sigmamath.solver.core.audio.AudioTutorEngine
import com.sigmamath.solver.core.audio.AudioTutorState
import com.sigmamath.solver.data.local.ProblemEntity
import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.data.repository.FormulaRepository

enum class MiniOsTab(val titleEn: String, val titleHi: String) {
    SOLVER("Solver", "सॉल्वर"),
    GRAPH("2D Graph", "2D ग्राफ़"),
    SCRATCHPAD("Rough Pad", "रफ़ पैड"),
    CHEATSHEET("Formulas", "सूत्र/इतिहास")
}

/**
 * Autonomous Floating Mini-OS Overlay (4-Tab Jetpack Compose Workspace):
 * Zero App Switching: Complete mathematical workflow (Solve -> 2D Graph -> Rough Canvas -> History & Formulas)
 * right on top of YouTube, PDF readers, Zoom, Google Forms, and Chrome.
 */
@Composable
fun FloatingWorkspaceOverlay(
    currentEquation: String,
    currentSolution: MathSolution?,
    isLoading: Boolean,
    errorMessage: String?,
    audioTutorEngine: AudioTutorEngine,
    recentProblems: List<ProblemEntity>,
    onSolveEquation: (String) -> Unit,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onOpacityChange: (Float) -> Unit,
    onResizeDelta: (Float, Float) -> Unit,
    isHindi: Boolean = false,
    autoStartVoiceSeq: Long = 0L,
    onPinChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var opacity by remember { mutableFloatStateOf(1.0f) }
    var showOpacitySlider by remember { mutableStateOf(false) }
    var inputQuery by remember { mutableStateOf(currentEquation) }
    var isPinned by remember { mutableStateOf(false) }

    // Offline Voice Recognizer
    val voiceRecognizer = remember { FloatingVoiceRecognizer(context) }
    val voiceState by voiceRecognizer.voiceState.collectAsState()
    val voiceRms by voiceRecognizer.rmsLevel.collectAsState()
    val voicePartial by voiceRecognizer.partialText.collectAsState()
    val audioState by audioTutorEngine.state.collectAsState()
    val isTtsSpeaking = audioState == AudioTutorState.SPEAKING

    val isVoiceActive = voiceState is VoiceState.Listening || voiceState is VoiceState.Starting

    DisposableEffect(Unit) {
        onDispose {
            voiceRecognizer.destroy()
        }
    }

    LaunchedEffect(autoStartVoiceSeq) {
        if (autoStartVoiceSeq > 0L) {
            selectedTabIndex = MiniOsTab.SOLVER.ordinal
            if (voiceRecognizer.hasAudioPermission()) {
                voiceRecognizer.startListening(isHindi = isHindi)
            } else {
                Toast.makeText(
                    context,
                    if (isHindi) "वॉइस इनपुट के लिए माइक्रोफ़ोन अनुमति आवश्यक है" else "Microphone permission required for voice input",
                    Toast.LENGTH_LONG
                ).show()
                try {
                    val intent = Intent(context, com.sigmamath.solver.MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra("EXTRA_REQUEST_RECORD_AUDIO_PERMISSION", true)
                    }
                    context.startActivity(intent)
                } catch (_: Exception) {}
            }
        }
    }

    LaunchedEffect(currentEquation) {
        if (currentEquation.isNotBlank() && currentEquation != inputQuery) {
            inputQuery = currentEquation
        }
    }

    // React to voice recognition outcome and consume terminal states
    LaunchedEffect(voiceState) {
        when (val state = voiceState) {
            is VoiceState.Success -> {
                inputQuery = state.recognizedText
                onSolveEquation(state.recognizedText)
                voiceRecognizer.resetState()
            }
            is VoiceState.Error -> {
                Toast.makeText(context, state.message, Toast.LENGTH_SHORT).show()
                voiceRecognizer.resetState()
            }
            else -> {}
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xF00D1117))
            .border(1.dp, Brush.horizontalGradient(listOf(Color(0xFF388BFD), Color(0xFF8957E5))), RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ==========================================
            // TOP BAR: BRANDING, CONTROLS & MINI-OS ACTIONS
            // ==========================================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF161B22))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Brand & offline active status
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (isLoading) Color(0xFFFFD600) else Color(0xFF2EA043))
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isHindi) "SigmaMath मिनी-OS" else "SigmaMath Mini-OS",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Controls: Opacity, Mic, Pin, Minimize, Close
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Opacity Button
                    IconButton(
                        onClick = { showOpacitySlider = !showOpacitySlider },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            Icons.Default.Opacity,
                            contentDescription = if (isHindi) "पारदर्शिता" else "Transparency",
                            tint = if (showOpacitySlider) Color(0xFF58A6FF) else Color(0xFF8B949E),
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    // Push-to-Talk Mic
                    IconButton(
                        onClick = {
                            if (isVoiceActive) {
                                voiceRecognizer.stopListening()
                            } else {
                                if (!voiceRecognizer.hasAudioPermission()) {
                                    Toast.makeText(
                                        context,
                                        if (isHindi) "वॉइस इनपुट के लिए माइक्रोफ़ोन अनुमति आवश्यक है" else "Microphone permission required for voice input",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    try {
                                        val intent = Intent(context, com.sigmamath.solver.MainActivity::class.java).apply {
                                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                            putExtra("EXTRA_REQUEST_RECORD_AUDIO_PERMISSION", true)
                                        }
                                        context.startActivity(intent)
                                    } catch (_: Exception) {}
                                } else {
                                    voiceRecognizer.startListening(isHindi = isHindi)
                                }
                            }
                        },
                        modifier = Modifier
                            .size(30.dp)
                            .background(
                                if (isVoiceActive) Color(0xFFFF4081) else Color.Transparent,
                                CircleShape
                            )
                    ) {
                        Icon(
                            if (isVoiceActive) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = if (isHindi) "वॉइस इनपुट" else "Voice Assistant",
                            tint = if (isVoiceActive) Color.White else Color(0xFF8B949E),
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    // Pin toggle (keeps floating workspace open on outside taps)
                    IconButton(
                        onClick = {
                            isPinned = !isPinned
                            onPinChange(isPinned)
                            Toast.makeText(
                                context,
                                if (isPinned) {
                                    if (isHindi) "विंडो पिन की गई (बाहर टैप करने पर बंद नहीं होगी)"
                                    else "Window pinned (stays open on outside tap)"
                                } else {
                                    if (isHindi) "पिन हटाया गया"
                                    else "Window unpinned"
                                },
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            Icons.Default.PushPin,
                            contentDescription = if (isHindi) "पिन करें" else "Pin",
                            tint = if (isPinned) Color(0xFFF0883E) else Color(0xFF8B949E),
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    // Minimize back to compact quick menu
                    IconButton(
                        onClick = onMinimize,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp, 2.5.dp)
                                .background(Color(0xFF8B949E), RoundedCornerShape(2.dp))
                        )
                    }

                    // Close
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = if (isHindi) "बंद करें" else "Close",
                            tint = Color(0xFFFF7B72),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            // Opacity slider dropdown
            AnimatedVisibility(visible = showOpacitySlider) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF21262D))
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isHindi) "पारदर्शिता:" else "Opacity:", color = Color(0xFFC9D1D9), fontSize = 11.sp)
                    Spacer(Modifier.width(8.dp))
                    Slider(
                        value = opacity,
                        onValueChange = {
                            opacity = it
                            onOpacityChange(it)
                        },
                        valueRange = 0.25f..1.0f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF58A6FF),
                            activeTrackColor = Color(0xFF1F6FEB),
                            inactiveTrackColor = Color(0xFF30363D)
                        )
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("${(opacity * 100).toInt()}%", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Voice Status & Animated Waveform indicator
            if (isVoiceActive) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xDDDB2777))
                        .padding(vertical = 6.dp, horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.height(18.dp)
                    ) {
                        val scales = listOf(0.45f, 0.8f, 1.0f, 0.75f, 0.5f)
                        scales.forEach { s ->
                            val barH = (5f + voiceRms * 13f * s).coerceIn(4f, 18f).dp
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(barH)
                                    .clip(CircleShape)
                                    .background(Color.White)
                            )
                        }
                    }
                    Text(
                        text = when {
                            voiceState is VoiceState.Starting ->
                                if (isHindi) "माइक्रोफ़ोन चालू हो रहा है..." else "Starting microphone..."
                            voicePartial.isNotBlank() -> voicePartial
                            else ->
                                if (isHindi) "सुन रहा हूँ... हिंदी या अंग्रेज़ी में बोलें" else "Listening... Speak your math problem"
                        },
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { voiceRecognizer.stopListening() },
                        modifier = Modifier
                            .size(26.dp)
                            .background(Color.White.copy(alpha = 0.2f), CircleShape)
                    ) {
                        Icon(
                            Icons.Default.Stop,
                            contentDescription = if (isHindi) "रोकें" else "Stop",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            // ==========================================
            // MULTI-TAB WORKSPACE TABS
            // ==========================================
            TabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = Color(0xFF161B22),
                contentColor = Color.White,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex]),
                        color = Color(0xFF58A6FF),
                        height = 2.5.dp
                    )
                }
            ) {
                MiniOsTab.values().forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = {
                            Text(
                                text = if (isHindi) tab.titleHi else tab.titleEn,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Normal,
                                color = if (selectedTabIndex == index) Color(0xFF58A6FF) else Color(0xFF8B949E)
                            )
                        }
                    )
                }
            }

            // ==========================================
            // TAB CONTENT AREA
            // ==========================================
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (MiniOsTab.values()[selectedTabIndex]) {
                    MiniOsTab.SOLVER -> {
                        SolverTabContent(
                            query = inputQuery,
                            onQueryChange = { inputQuery = it },
                            onSolve = { onSolveEquation(inputQuery) },
                            solution = currentSolution,
                            isLoading = isLoading,
                            errorMessage = errorMessage,
                            audioTutorEngine = audioTutorEngine,
                            isTtsSpeaking = isTtsSpeaking,
                            isHindi = isHindi
                        )
                    }
                    MiniOsTab.GRAPH -> {
                        FloatingGraphEngine(
                            initialFunction = currentSolution?.problem ?: inputQuery.ifBlank { "x^2 - 4" },
                            isHindi = isHindi,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    MiniOsTab.SCRATCHPAD -> {
                        FloatingScratchpadCanvas(
                            onSolveEquation = { drawnEq ->
                                inputQuery = drawnEq
                                onSolveEquation(drawnEq)
                                selectedTabIndex = MiniOsTab.SOLVER.ordinal
                            },
                            isHindi = isHindi,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    MiniOsTab.CHEATSHEET -> {
                        CheatSheetAndHistoryTab(
                            recentProblems = recentProblems,
                            isHindi = isHindi,
                            onSelectEquation = { eq ->
                                inputQuery = eq
                                onSolveEquation(eq)
                                selectedTabIndex = MiniOsTab.SOLVER.ordinal
                            }
                        )
                    }
                }
            }
        }

        // ==========================================
        // CORNER DRAG RESIZE GRIP
        // ==========================================
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(26.dp)
                .padding(4.dp)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onResizeDelta(dragAmount.x, dragAmount.y)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                // Draw 3 subtle diagonal resize grip lines
                drawLine(Color(0xFF58A6FF), androidx.compose.ui.geometry.Offset(w * 0.7f, h), androidx.compose.ui.geometry.Offset(w, h * 0.7f), 2f)
                drawLine(Color(0xFF58A6FF), androidx.compose.ui.geometry.Offset(w * 0.4f, h), androidx.compose.ui.geometry.Offset(w, h * 0.4f), 2f)
                drawLine(Color(0xFF58A6FF), androidx.compose.ui.geometry.Offset(w * 0.1f, h), androidx.compose.ui.geometry.Offset(w, h * 0.1f), 2f)
            }
        }
    }
}

/**
 * Tab 1: Solver Workspace with equation bar, Step-by-Step cards, TTS Audio Tutor, copy and Quick Share.
 */
@Composable
private fun SolverTabContent(
    query: String,
    onQueryChange: (String) -> Unit,
    onSolve: () -> Unit,
    solution: MathSolution?,
    isLoading: Boolean,
    errorMessage: String?,
    audioTutorEngine: AudioTutorEngine,
    isTtsSpeaking: Boolean,
    isHindi: Boolean
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(10.dp)
    ) {
        // Equation Search & Solve Input
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = {
                    Text(
                        if (isHindi) "समीकरण लिखें या पेस्ट करें..." else "Enter or paste equation...",
                        color = Color(0xFF8B949E),
                        fontSize = 12.sp
                    )
                },
                singleLine = true,
                modifier = Modifier.weight(1f),
                textStyle = TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF58A6FF),
                    unfocusedBorderColor = Color(0xFF30363D)
                )
            )

            Spacer(Modifier.width(6.dp))

            IconButton(
                onClick = onSolve,
                enabled = query.isNotBlank() && !isLoading,
                modifier = Modifier
                    .size(42.dp)
                    .background(Color(0xFF1F6FEB), RoundedCornerShape(8.dp))
            ) {
                if (isLoading) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Calculate, contentDescription = if (isHindi) "हल करें" else "Solve", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Solutions & Steps Scroll Area
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Error State
            errorMessage?.let { err ->
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0x33FF7B72)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = err,
                            color = Color(0xFFFF7B72),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            // Solution Presentation
            if (solution != null) {
                // Final Answer Banner Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF30363D)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = solution.category.ifBlank { if (isHindi) "समाधान" else "Solution" }.uppercase(),
                                    color = Color(0xFF58A6FF),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                Row {
                                    // Audio Tutor TTS Button
                                    IconButton(
                                        onClick = {
                                            if (isTtsSpeaking) {
                                                audioTutorEngine.stop()
                                            } else {
                                                audioTutorEngine.speakSolution(solution)
                                            }
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            if (isTtsSpeaking) Icons.Default.Stop else Icons.Default.VolumeUp,
                                            contentDescription = if (isHindi) "ऑडियो ट्यूटर" else "Audio Tutor",
                                            tint = if (isTtsSpeaking) Color(0xFFFF4081) else Color(0xFF2EA043),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }

                                    // Formula / Text Copy
                                    IconButton(
                                        onClick = {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            val clip = ClipData.newPlainText("Math Solution", "${solution.problem} = ${solution.finalAnswer}\n\nFormula: ${solution.formulaUsed ?: solution.finalAnswer}")
                                            clipboard.setPrimaryClip(clip)
                                            Toast.makeText(context, if (isHindi) "क्लिपबोर्ड में कॉपी किया गया!" else "Copied to clipboard!", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = if (isHindi) "कॉपी" else "Copy", tint = Color(0xFF8B949E), modifier = Modifier.size(16.dp))
                                    }

                                    // Quick Share
                                    IconButton(
                                        onClick = {
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, "SigmaMath Solution")
                                                putExtra(Intent.EXTRA_TEXT, "${if (isHindi) "सवाल" else "Problem"}: ${solution.problem}\n${if (isHindi) "उत्तर" else "Answer"}: ${solution.finalAnswer}\nSolved via SigmaMath Offline")
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            context.startActivity(Intent.createChooser(shareIntent, if (isHindi) "समाधान साझा करें" else "Share Math Solution").apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = if (isHindi) "साझा करें" else "Share", tint = Color(0xFF8B949E), modifier = Modifier.size(16.dp))
                                    }
                                }
                            }

                            Spacer(Modifier.height(4.dp))

                            Text(
                                text = solution.problem,
                                color = Color(0xFFC9D1D9),
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace
                            )

                            Spacer(Modifier.height(4.dp))

                            Text(
                                text = "${if (isHindi) "उत्तर" else "Answer"}: ${solution.finalAnswer}",
                                color = Color(0xFF7EE787),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Step-by-Step Cards
                items(solution.steps) { step ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0D1117)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF21262D)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "${if (isHindi) "चरण" else "Step"} ${step.stepNumber}: ${step.title}",
                                color = Color(0xFF79C0FF),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = step.explanation,
                                color = Color(0xFFC9D1D9),
                                fontSize = 11.sp
                            )
                            if (step.expression.isNotBlank() && step.expression != step.title) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = step.expression,
                                    color = Color(0xFFA5D6FF),
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            } else if (!isLoading && errorMessage == null) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = null, tint = Color(0xFF388BFD), modifier = Modifier.size(36.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (isHindi) "SigmaMath ऑफ़लाइन सॉल्वर" else "SigmaMath Offline Solver",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (isHindi) "स्क्रीन स्कैन करें, रफ़ पैड पर लिखें, बोलें या ऊपर समीकरण दर्ज करें।"
                            else "Scan screen, write in rough pad, speak or enter equation above.",
                            color = Color(0xFF8B949E),
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

/**
 * Tab 4: Formula Cheat-Sheet & Quick History Recall.
 */
@Composable
private fun CheatSheetAndHistoryTab(
    recentProblems: List<ProblemEntity>,
    isHindi: Boolean,
    onSelectEquation: (String) -> Unit
) {
    var subTab by remember { mutableIntStateOf(0) } // 0: History, 1: Formulas
    var formulaSearch by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(10.dp)
    ) {
        // Toggle History / Formulas
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (subTab == 0) Color(0xFF1F6FEB) else Color(0xFF21262D))
                    .clickable { subTab = 0 }
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    if (isHindi) "हाल का इतिहास (${recentProblems.size})" else "Recent History (${recentProblems.size})",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (subTab == 1) Color(0xFF1F6FEB) else Color(0xFF21262D))
                    .clickable { subTab = 1 }
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    if (isHindi) "सूत्र निर्देशिका" else "Formula Cheat-Sheet",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        if (subTab == 0) {
            // History list
            if (recentProblems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (isHindi) "अभी कोई हालिया गणना नहीं है" else "No recent calculations yet",
                        color = Color(0xFF8B949E),
                        fontSize = 12.sp
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(recentProblems) { item ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectEquation(item.equation) },
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22)),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF30363D)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.equation, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text("= ${item.finalAnswer}", color = Color(0xFF7EE787), fontSize = 11.sp)
                                }
                                Text(if (isHindi) "डालें ➔" else "Insert ➔", color = Color(0xFF58A6FF), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        } else {
            // Formula Search & list
            OutlinedTextField(
                value = formulaSearch,
                onValueChange = { formulaSearch = it },
                placeholder = {
                    Text(
                        if (isHindi) "बीजगणित, कलन, त्रिकोणमिति सूत्र खोजें..." else "Search algebra, calculus, trig formulas...",
                        color = Color(0xFF8B949E),
                        fontSize = 11.sp
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = Color.White, fontSize = 12.sp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF58A6FF),
                    unfocusedBorderColor = Color(0xFF30363D)
                )
            )

            Spacer(Modifier.height(8.dp))

            val filtered = FormulaRepository.formulas.filter {
                it.title.contains(formulaSearch, ignoreCase = true) ||
                it.category.contains(formulaSearch, ignoreCase = true) ||
                it.formula.contains(formulaSearch, ignoreCase = true)
            }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(filtered) { formula ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectEquation(formula.example) },
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF30363D)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(formula.title, color = Color(0xFF79C0FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text(formula.category, color = Color(0xFF8B949E), fontSize = 10.sp)
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(formula.formula, color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                            Spacer(Modifier.height(2.dp))
                            Text(formula.description, color = Color(0xFF8B949E), fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }
}
