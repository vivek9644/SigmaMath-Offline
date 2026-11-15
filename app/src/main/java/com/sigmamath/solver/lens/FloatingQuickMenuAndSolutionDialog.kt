package com.sigmamath.solver.lens

import com.sigmamath.solver.SigmaMathApplication
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sigmamath.solver.MainActivity
import com.sigmamath.solver.core.audio.AudioTutorEngine
import com.sigmamath.solver.core.audio.AudioTutorState
import com.sigmamath.solver.data.model.MathFormula
import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.data.repository.FormulaRepository

enum class FloatingOverlayMode {
    RADIAL_QUICK_MENU,
    QUICK_MENU,
    HANDWRITING_CANVAS,
    FORMULAS_SHEET,
    FLOATING_SETTINGS,
    MORE_TOOLS,
    SOLUTION_DIALOG,
    GRAPH_DIALOG,
    WORKSPACE_MINI_OS
}

/**
 * System-Wide Floating Offline Interaction Layer & Multi-Surface Mini Launcher:
 * 1. Context-Aware Launcher (Math vs Article vs URL vs Screen OCR)
 * 2. In-Place Math Solver with 1-Tap AutoFill to active app & Audio Tutor
 * 3. In-Place Interactive 2D Graph Visualizer
 */
@Composable
fun FloatingQuickMenuAndSolutionDialog(
    mode: FloatingOverlayMode,
    screenContext: SigmaScreenContext?,
    currentEquation: String,
    currentSolution: MathSolution?,
    isLoading: Boolean,
    audioTutorEngine: AudioTutorEngine,
    onSolveEquation: (String) -> Unit,
    onActionSelected: (SigmaActionId, String) -> Unit,
    onScanScreen: () -> Unit,
    onAreaSnip: () -> Unit,
    onScreenVision: () -> Unit,
    onClipboardSolve: () -> Unit,
    onLiveCamera: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenMiniOs: () -> Unit,
    onClose: () -> Unit,
    onModeChange: (FloatingOverlayMode) -> Unit = {},
    onBubbleOpacityChange: (Float) -> Unit = {},
    onBubbleSizeChange: (Float) -> Unit = {},
    onStopFloatingService: () -> Unit = {},
    isHindiOverride: Boolean? = null,
    onLanguageToggle: (() -> Unit)? = null,
    initialBubbleOpacity: Float = 1.0f,
    initialBubbleSizeDp: Float = 56f,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val app = context.applicationContext as? SigmaMathApplication
    val initialIsHindi = (app?.container?.preferencesManager?.language?.value ?: "en") == "hi"
    var localIsHindi by remember { mutableStateOf(initialIsHindi) }
    val isHindi = isHindiOverride ?: localIsHindi
    val toggleLanguage: () -> Unit = {
        if (onLanguageToggle != null) {
            onLanguageToggle()
        } else {
            val next = !localIsHindi
            localIsHindi = next
            app?.container?.preferencesManager?.setLanguage(if (next) "hi" else "en")
        }
    }
    var editedEquation by remember(currentEquation) { mutableStateOf(currentEquation) }
    var areStepsExpanded by remember(currentSolution, currentEquation) { mutableStateOf(true) }
    var autoFillSuccess by remember(currentSolution, currentEquation) { mutableStateOf(false) }

    val audioState by audioTutorEngine.state.collectAsState()
    val isTtsSpeaking = audioState == AudioTutorState.SPEAKING

    val glassBackground = Brush.verticalGradient(
        colors = listOf(
            Color(0xFA000000),
            Color(0xF50A0A0A),
            Color(0xFA000000)
        )
    )

    val borderGradient = Brush.linearGradient(
        colors = listOf(
            Color(0xFF00E5FF).copy(alpha = 0.8f),
            Color(0xFFA855F7).copy(alpha = 0.5f),
            Color(0xFF00E5FF).copy(alpha = 0.8f)
        )
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(22.dp))
            .background(glassBackground)
            .border(1.5.dp, borderGradient, RoundedCornerShape(22.dp))
            .padding(12.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ==========================================
            // HEADER BAR: BRANDING + CONTEXT BADGE + CONTROLS
            // ==========================================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (mode != FloatingOverlayMode.RADIAL_QUICK_MENU) {
                        IconButton(
                            onClick = { onModeChange(FloatingOverlayMode.RADIAL_QUICK_MENU) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Default.ArrowBack,
                                contentDescription = "Back to Menu",
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF6366F1).copy(alpha = 0.25f),
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.ElectricBolt,
                                    contentDescription = null,
                                    tint = Color(0xFF818CF8),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    Column {
                        val headerTitle = when (mode) {
                            FloatingOverlayMode.RADIAL_QUICK_MENU -> if (isHindi) "Sigma त्वरित नियंत्रण" else "Sigma Quick Control"
                            FloatingOverlayMode.QUICK_MENU -> if (isHindi) "🧮 त्वरित सॉल्वर" else "🧮 Quick Solver"
                            FloatingOverlayMode.HANDWRITING_CANVAS -> if (isHindi) "✏️ हस्तलेखन" else "✏️ Handwriting"
                            FloatingOverlayMode.FORMULAS_SHEET -> if (isHindi) "📐 सूत्र निर्देशिका" else "📐 Formulas"
                            FloatingOverlayMode.FLOATING_SETTINGS -> if (isHindi) "⚙️ बबल सेटिंग्स" else "⚙️ Bubble Settings"
                            FloatingOverlayMode.MORE_TOOLS -> if (isHindi) "⋮ अधिक टूल्स" else "⋮ More Tools"
                            FloatingOverlayMode.SOLUTION_DIALOG -> if (isHindi) "⚡ ऑफ़लाइन समाधान" else "⚡ Offline Solution"
                            FloatingOverlayMode.GRAPH_DIALOG -> if (isHindi) "📊 2D/3D ग्राफ़" else "📊 2D/3D Graph"
                            FloatingOverlayMode.WORKSPACE_MINI_OS -> "Sigma Mini-OS"
                        }
                        Text(
                            text = headerTitle,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        screenContext?.let { sc ->
                            val badgeText = when (sc.contextType) {
                                ContextType.MATH_EQUATION -> if (isHindi) "⚡ गणित समीकरण पहचाना" else "⚡ Math Detected"
                                ContextType.TEXT_ARTICLE -> if (isHindi) "🌐 लेख / टेक्स्ट पहचाना" else "🌐 Article Detected"
                                ContextType.URL_LINK -> if (isHindi) "🔗 वेब लिंक पहचाना" else "🔗 Web Link"
                                else -> if (isHindi) "⚡ 100% ऑफ़लाइन लेंस" else "⚡ 100% Offline Lens"
                            }
                            Text(
                                text = badgeText,
                                color = Color(0xFF38BDF8),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Language Switcher (HI / EN)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF334155),
                        modifier = Modifier
                            .clickable { toggleLanguage() }
                            .padding(end = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Language,
                                contentDescription = "Language",
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (isHindi) "हिन्दी" else "EN",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Mini-OS Expand button
                    IconButton(
                        onClick = onOpenMiniOs,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.OpenInFull,
                            contentDescription = "Expand to Mini-OS",
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    // Close button
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Close",
                            tint = Color(0xFFF87171),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = Color(0xFF334155).copy(alpha = 0.5f))
            Spacer(Modifier.height(6.dp))

            // ==========================================
            // MAIN BODY: SWITCHES BETWEEN SURFACES
            // ==========================================
            when {
                isLoading -> {
                    LoadingSurface(isHindi = isHindi)
                }

                mode == FloatingOverlayMode.RADIAL_QUICK_MENU -> {
                    RadialQuickMenuSurface(
                        screenContext = screenContext,
                        isHindi = isHindi,
                        onAreaSnip = onAreaSnip,
                        onHandwriting = { onModeChange(FloatingOverlayMode.HANDWRITING_CANVAS) },
                        onSolve = { onModeChange(FloatingOverlayMode.QUICK_MENU) },
                        onFormulas = { onModeChange(FloatingOverlayMode.FORMULAS_SHEET) },
                        onOpenGraph = { onModeChange(FloatingOverlayMode.GRAPH_DIALOG) },
                        onSettings = { onModeChange(FloatingOverlayMode.FLOATING_SETTINGS) },
                        onClose = onClose
                    )
                }

                mode == FloatingOverlayMode.HANDWRITING_CANVAS -> {
                    FloatingHandwritingSurface(
                        isHindi = isHindi,
                        onSolveEquation = onSolveEquation,
                        onBack = { onModeChange(FloatingOverlayMode.RADIAL_QUICK_MENU) },
                        onClose = onClose
                    )
                }

                mode == FloatingOverlayMode.FORMULAS_SHEET -> {
                    FloatingFormulaSheetSurface(
                        isHindi = isHindi,
                        onSolveFormula = onSolveEquation,
                        onBack = { onModeChange(FloatingOverlayMode.RADIAL_QUICK_MENU) },
                        onClose = onClose
                    )
                }

                mode == FloatingOverlayMode.FLOATING_SETTINGS -> {
                    FloatingSettingsSurface(
                        isHindi = isHindi,
                        initialOpacity = initialBubbleOpacity,
                        initialSizeDp = initialBubbleSizeDp,
                        onLanguageToggle = toggleLanguage,
                        onBubbleOpacityChange = onBubbleOpacityChange,
                        onBubbleSizeChange = onBubbleSizeChange,
                        onStopFloatingService = onStopFloatingService,
                        onBack = { onModeChange(FloatingOverlayMode.RADIAL_QUICK_MENU) },
                        onClose = onClose
                    )
                }

                mode == FloatingOverlayMode.SOLUTION_DIALOG -> {
                    if (currentSolution != null) {
                        MathSolutionSurface(
                            solution = currentSolution,
                            currentEquation = currentEquation,
                            isHindi = isHindi,
                            areStepsExpanded = areStepsExpanded,
                            autoFillSuccess = autoFillSuccess,
                            isTtsSpeaking = isTtsSpeaking,
                            onToggleSteps = { areStepsExpanded = !areStepsExpanded },
                            onAutoFill = {
                                val filled = SmartLensAccessibilityService.instance?.autoFillAnswer(currentSolution.finalAnswer) ?: false
                                autoFillSuccess = filled
                                Toast.makeText(
                                    context,
                                    if (filled) (if (isHindi) "सक्रिय इनपुट में उत्तर स्वतः भरा गया!" else "Auto-Filled into active field!")
                                    else (if (isHindi) "उत्तर क्लिपबोर्ड में कॉपी किया गया" else "Answer copied to clipboard"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            onTtsToggle = {
                                if (isTtsSpeaking) {
                                    audioTutorEngine.stop()
                                } else {
                                    audioTutorEngine.speakSolution(currentSolution)
                                }
                            },
                            onCopy = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val fullText = com.sigmamath.solver.ui.components.buildFullSolutionCopyText(currentSolution, isHindi)
                                clipboard.setPrimaryClip(ClipData.newPlainText("SigmaMath", fullText))
                                Toast.makeText(context, if (isHindi) "📋 संपूर्ण समाधान कॉपी किया गया" else "📋 Complete solution copied!", Toast.LENGTH_SHORT).show()
                            },
                            onRefresh = {
                                onSolveEquation(editedEquation.ifBlank { currentEquation })
                            },
                            onOpenGraph = {
                                onActionSelected(SigmaActionId.GRAPH_2D, currentEquation)
                            }
                        )
                    } else {
                        QuickSolverInputSurface(
                            currentEquation = currentEquation,
                            isHindi = isHindi,
                            onSolveEquation = onSolveEquation,
                            onBack = { onModeChange(FloatingOverlayMode.RADIAL_QUICK_MENU) },
                            onClose = onClose
                        )
                    }
                }

                mode == FloatingOverlayMode.GRAPH_DIALOG -> {
                    GraphSurface(
                        equation = currentEquation.ifBlank { "y = x^2 - 4" },
                        isHindi = isHindi,
                        onClose = {
                            onModeChange(
                                if (currentSolution != null) FloatingOverlayMode.SOLUTION_DIALOG
                                else FloatingOverlayMode.RADIAL_QUICK_MENU
                            )
                        }
                    )
                }

                mode == FloatingOverlayMode.MORE_TOOLS -> {
                    SmartMiniLauncherHub(
                        screenContext = screenContext,
                        isHindi = isHindi,
                        onActionSelected = onActionSelected,
                        onScanScreen = onScanScreen,
                        onAreaSnip = onAreaSnip,
                        onScreenVision = onScreenVision,
                        onClipboardSolve = onClipboardSolve,
                        onLiveCamera = onLiveCamera,
                        onOpenHistory = onOpenMiniOs
                    )
                }

                else -> {
                    QuickSolverInputSurface(
                        currentEquation = currentEquation,
                        isHindi = isHindi,
                        onSolveEquation = onSolveEquation,
                        onBack = { onModeChange(FloatingOverlayMode.RADIAL_QUICK_MENU) },
                        onClose = onClose
                    )
                }
            }

            if (mode == FloatingOverlayMode.SOLUTION_DIALOG && currentSolution != null && !isLoading) {
                Spacer(Modifier.height(4.dp))
                HorizontalDivider(color = Color(0xFF334155).copy(alpha = 0.4f))
                Spacer(Modifier.height(4.dp))

                // Quick inline equation composer bar: edit symbols first, then tap Solve.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = editedEquation.ifBlank { currentEquation },
                        color = Color(0xFF94A3B8),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (editedEquation.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFF1E293B),
                            modifier = Modifier.clickable {
                                editedEquation = editedEquation.dropLast(1)
                            }
                        ) {
                            Text(
                                text = "⌫",
                                color = Color(0xFFF87171),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFF00E5FF),
                        modifier = Modifier.clickable {
                            val target = editedEquation.trim()
                            if (target.isNotBlank()) {
                                onSolveEquation(target)
                            }
                        }
                    ) {
                        Text(
                            text = if (isHindi) "हल करें ✓" else "Solve ✓",
                            color = Color.Black,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                val mathSymbols = listOf("+", "-", "×", "÷", "^", "√", "π", "x", "y", "(", ")", "=", "d/dx", "∫", "lim", "log", "sin", "cos", "tan", "²")

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    mathSymbols.forEach { sym ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFF141414),
                            modifier = Modifier
                                .clickable {
                                    val cleanSym = sym.replace("×", "*").replace("÷", "/")
                                    editedEquation += cleanSym
                                }
                        ) {
                            Text(
                                text = sym,
                                color = Color(0xFFE2E8F0),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartMiniLauncherHub(
    screenContext: SigmaScreenContext?,
    isHindi: Boolean,
    onActionSelected: (SigmaActionId, String) -> Unit,
    onScanScreen: () -> Unit,
    onAreaSnip: () -> Unit,
    onScreenVision: () -> Unit,
    onClipboardSolve: () -> Unit,
    onLiveCamera: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val context = LocalContext.current
    val detectedText = screenContext?.rawText.orEmpty()
    val hasContextText = detectedText.isNotBlank()

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .height(280.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Context Preview Glowing Banner (if text detected on screen)
        if (hasContextText) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF121212)),
                    border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0xFF00E5FF).copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) "पहचाना गया कंटेंट" else "DETECTED ON SCREEN",
                                color = Color(0xFF818CF8),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFF000000)
                            ) {
                                Text(
                                    text = screenContext?.contextType?.name ?: "TEXT",
                                    color = Color(0xFF38BDF8),
                                    fontSize = 8.sp,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = screenContext?.previewSnippet ?: detectedText,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 2. Context Suggested Primary Actions Grid
        item {
            Text(
                text = if (hasContextText) (if (isHindi) "स्मार्ट क्रियाएं" else "Context Actions")
                else (if (isHindi) "त्वरित क्रियाएं" else "Quick Actions"),
                color = Color(0xFF94A3B8),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 2.dp, top = 2.dp)
            )
        }

        // Dynamic 2-column action cards
        val actions = screenContext?.suggestedActions ?: ContextAnalyzer.getDefaultActions()

        items(actions.chunked(2)) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { action ->
                    QuickActionTile(
                        title = if (isHindi) action.titleHi else action.titleEn,
                        subtitle = if (isHindi) action.subtitleHi else action.subtitleEn,
                        icon = action.icon,
                        iconColor = action.accentColor,
                        isPrimary = action.isPrimary,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            when (action.id) {
                                SigmaActionId.OCR_SCAN -> onScanScreen()
                                SigmaActionId.AREA_SNIP -> onAreaSnip()
                                SigmaActionId.OPEN_FULL_APP -> {
                                    val intent = Intent(context, MainActivity::class.java).apply {
                                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                    }
                                    context.startActivity(intent)
                                }
                                else -> onActionSelected(action.id, detectedText)
                            }
                        }
                    )
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        // 3. System Tools Row (Snip, Camera, Clipboard, Full App)
        item {
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (isHindi) "अतिरिक्त टूल्स" else "More Tools",
                color = Color(0xFF94A3B8),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 2.dp)
            )
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MiniToolChip(
                    icon = Icons.Default.Crop,
                    label = if (isHindi) "स्निप" else "Snip",
                    tint = Color(0xFFF472B6),
                    onClick = onAreaSnip,
                    modifier = Modifier.weight(1f)
                )
                MiniToolChip(
                    icon = Icons.Default.ContentPaste,
                    label = if (isHindi) "क्लिपबोर्ड" else "Clipboard",
                    tint = Color(0xFFFBBF24),
                    onClick = onClipboardSolve,
                    modifier = Modifier.weight(1f)
                )
                MiniToolChip(
                    icon = Icons.Default.CameraAlt,
                    label = if (isHindi) "कैमरा" else "Camera",
                    tint = Color(0xFFA78BFA),
                    onClick = onLiveCamera,
                    modifier = Modifier.weight(1f)
                )
                MiniToolChip(
                    icon = Icons.Default.OpenInNew,
                    label = if (isHindi) "मुख्य ऐप" else "Full App",
                    tint = Color(0xFF10B981),
                    onClick = {
                        val intent = Intent(context, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        context.startActivity(intent)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MathSolutionSurface(
    solution: MathSolution,
    currentEquation: String,
    isHindi: Boolean,
    areStepsExpanded: Boolean,
    autoFillSuccess: Boolean,
    isTtsSpeaking: Boolean,
    onToggleSteps: () -> Unit,
    onAutoFill: () -> Unit,
    onTtsToggle: () -> Unit,
    onCopy: () -> Unit,
    onRefresh: () -> Unit,
    onOpenGraph: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 400.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Instant On-Device Response Header Banner
        item {
            Surface(
                color = Color(0xFF1E1B4B).copy(alpha = 0.8f),
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF6366F1).copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.ElectricBolt,
                            contentDescription = null,
                            tint = Color(0xFF818CF8),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isHindi) "⚡ ऑन-डिवाइस त्वरित हल" else "⚡ On-Device Instant Solution",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onTtsToggle, modifier = Modifier.size(26.dp)) {
                            Icon(
                                imageVector = if (isTtsSpeaking) Icons.Default.Stop else Icons.Default.VolumeUp,
                                contentDescription = "TTS",
                                tint = if (isTtsSpeaking) Color(0xFFF87171) else Color(0xFF38BDF8),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        IconButton(onClick = onCopy, modifier = Modifier.size(26.dp)) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = "Copy",
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }

        // Detected Equation Card
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF121212)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF222222)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isHindi) "पहचाना गया समीकरण" else "DETECTED EQUATION",
                            color = Color(0xFF818CF8),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "LaTeX",
                            color = Color(0xFF94A3B8),
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = EquationNormalizer.toCleanLatex(currentEquation.ifBlank { solution.problem }),
                        color = Color.White,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Prominent Final Answer Card with 1-Tap Auto-Fill
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF042F24)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF10B981)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isHindi) "अंतिम उत्तर" else "FINAL ANSWER",
                            color = Color(0xFF6EE7B7),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = solution.finalAnswer,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    // Auto-Fill Action button
                    FilledTonalButton(
                        onClick = onAutoFill,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFF10B981),
                            contentColor = Color.Black
                        )
                    ) {
                        Icon(
                            if (autoFillSuccess) Icons.Default.Check else Icons.Default.ElectricBolt,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isHindi) "स्वतः भरें" else "Auto-Fill",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Formula used badge
        solution.formulaUsed?.let { formula ->
            if (formula.isNotBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF121212),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2E2E2E)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Functions,
                                contentDescription = null,
                                tint = Color(0xFFFBBF24),
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${if (isHindi) "प्रयुक्त सूत्र: " else "Formula: "}$formula",
                                color = Color(0xFFFDE68A),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }

        // Collapsible Step-by-Step Breakdown
        if (solution.steps.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF121212)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF222222)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onToggleSteps),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) "चरण-दर-चरण समाधान (${solution.steps.size})" else "Step-by-Step Breakdown (${solution.steps.size})",
                                color = Color(0xFF93C5FD),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                if (areStepsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        AnimatedVisibility(visible = areStepsExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                solution.steps.forEach { step ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFF000000),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Text(
                                                text = "${step.stepNumber}. ${step.title}",
                                                color = Color(0xFF67E8F9),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = step.explanation,
                                                color = Color(0xFFCBD5E1),
                                                fontSize = 11.sp
                                            )
                                            if (step.expression.isNotBlank() && step.expression != step.title) {
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = step.expression,
                                                    color = Color(0xFFA5F3FC),
                                                    fontSize = 10.sp,
                                                    fontFamily = FontFamily.Monospace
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
        }

        // Quick Action Bar
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onTtsToggle,
                    modifier = Modifier
                        .size(32.dp)
                        .background(if (isTtsSpeaking) Color(0xFFEC4899) else Color(0xFF334155), CircleShape)
                ) {
                    Icon(
                        if (isTtsSpeaking) Icons.Default.Stop else Icons.Default.VolumeUp,
                        contentDescription = "Audio TTS",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }

                IconButton(
                    onClick = onCopy,
                    modifier = Modifier
                        .size(32.dp)
                        .background(Color(0xFF334155), CircleShape)
                ) {
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = "Copy LaTeX",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }

                IconButton(
                    onClick = onOpenGraph,
                    modifier = Modifier
                        .size(32.dp)
                        .background(Color(0xFF0284C7), CircleShape)
                ) {
                    Icon(
                        Icons.Default.ShowChart,
                        contentDescription = "2D Graph",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }

                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .size(32.dp)
                        .background(Color(0xFF6366F1), CircleShape)
                ) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = "Re-Solve",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun GraphSurface(
    equation: String,
    isHindi: Boolean,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(280.dp)
            .padding(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isHindi) "2D ग्राफ दृश्य ($equation)" else "2D Graph View ($equation)",
                color = Color(0xFF38BDF8),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            FilledTonalButton(
                onClick = onClose,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFF334155))
            ) {
                Text(if (isHindi) "वापस" else "Back", fontSize = 10.sp, color = Color.White)
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF000000))
                .border(1.dp, Color(0xFF222222), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            FloatingGraphEngine(
                initialFunction = equation.ifBlank { "x^2 - 4" },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun LoadingSurface(isHindi: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(260.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                color = Color(0xFF818CF8),
                strokeWidth = 3.dp,
                modifier = Modifier.size(36.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (isHindi) "गणना हो रही है..." else "Solving locally...",
                color = Color(0xFF94A3B8),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconColor: Color,
    isPrimary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isPrimary) Color(0xFF161426) else Color(0xFF121212)
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (isPrimary) iconColor.copy(alpha = 0.8f) else Color(0xFF222222)
        ),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = iconColor.copy(alpha = 0.2f),
                modifier = Modifier.size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = Color(0xFF94A3B8),
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MiniToolChip(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF121212),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF222222)),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text(text = label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

// ==========================================
// RADIAL QUICK MENU SURFACE (Bubble Tap Mini Launcher)
// ==========================================
@Composable
private fun RadialQuickMenuSurface(
    screenContext: SigmaScreenContext?,
    isHindi: Boolean,
    onAreaSnip: () -> Unit,
    onHandwriting: () -> Unit,
    onSolve: () -> Unit,
    onFormulas: () -> Unit,
    onOpenGraph: () -> Unit,
    onSettings: () -> Unit,
    onClose: () -> Unit
) {
    val detectedText = screenContext?.rawText.orEmpty()
    val hasContextText = detectedText.isNotBlank()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Detected context bar if any text is found on screen
        if (hasContextText) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF1E1B4B).copy(alpha = 0.8f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF6366F1).copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clickable { onSolve() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🎯",
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = screenContext?.previewSnippet ?: detectedText,
                        color = Color(0xFFE2E8F0),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isHindi) "हल करें ➔" else "Solve ➔",
                        color = Color(0xFF38BDF8),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 6 Radial / Quick Action Buttons (2 Columns x 3 Rows)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Row 1: 📷 OCR & ✏️ Handwriting
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RadialActionButton(
                    icon = Icons.Default.Crop,
                    label = if (isHindi) "📷 OCR स्निप" else "📷 Area OCR",
                    subtitle = if (isHindi) "स्क्रीन से सवाल चुनें" else "Snip from screen",
                    accentColor = Color(0xFF06B6D4), // Cyan
                    gradientColors = listOf(Color(0xFF0E7490), Color(0xFF06B6D4)),
                    onClick = onAreaSnip,
                    modifier = Modifier.weight(1f)
                )

                RadialActionButton(
                    icon = Icons.Default.Edit,
                    label = if (isHindi) "✏️ हस्तलेखन" else "✏️ Handwriting",
                    subtitle = if (isHindi) "स्क्रीन पर लिखकर हल" else "Draw & solve",
                    accentColor = Color(0xFFF59E0B), // Amber
                    gradientColors = listOf(Color(0xFFB45309), Color(0xFFF59E0B)),
                    onClick = onHandwriting,
                    modifier = Modifier.weight(1f)
                )
            }

            // Row 2: 🧮 Solve & 📐 Formula
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RadialActionButton(
                    icon = Icons.Default.Calculate,
                    label = if (isHindi) "🧮 समीकरण हल" else "🧮 Math Solver",
                    subtitle = if (isHindi) "टाइप / पेस्ट करें" else "Type / Paste math",
                    accentColor = Color(0xFF818CF8), // Indigo
                    gradientColors = listOf(Color(0xFF4338CA), Color(0xFF6366F1)),
                    onClick = onSolve,
                    modifier = Modifier.weight(1f)
                )

                RadialActionButton(
                    icon = Icons.Default.Functions,
                    label = if (isHindi) "📐 सूत्र निर्देशिका" else "📐 Formulas",
                    subtitle = if (isHindi) "सर्वसमिका व सूत्र" else "Math reference",
                    accentColor = Color(0xFF10B981), // Emerald
                    gradientColors = listOf(Color(0xFF047857), Color(0xFF10B981)),
                    onClick = onFormulas,
                    modifier = Modifier.weight(1f)
                )
            }

            // Row 3: 📊 2D Graph & ⚙️ Settings
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RadialActionButton(
                    icon = Icons.Default.ShowChart,
                    label = if (isHindi) "📊 2D ग्राफ़" else "📊 2D Graph",
                    subtitle = if (isHindi) "कर्व और रूट्स" else "Plot equation curve",
                    accentColor = Color(0xFFEC4899), // Pink
                    gradientColors = listOf(Color(0xFFBE185D), Color(0xFFEC4899)),
                    onClick = onOpenGraph,
                    modifier = Modifier.weight(1f)
                )

                RadialActionButton(
                    icon = Icons.Default.Settings,
                    label = if (isHindi) "⚙️ सेटिंग्स" else "⚙️ Settings",
                    subtitle = if (isHindi) "बबल नियंत्रण" else "Bubble options",
                    accentColor = Color(0xFF94A3B8), // Slate
                    gradientColors = listOf(Color(0xFF334155), Color(0xFF475569)),
                    onClick = onSettings,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun RadialActionButton(
    icon: ImageVector,
    label: String,
    subtitle: String,
    accentColor: Color,
    gradientColors: List<Color>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
        border = androidx.compose.foundation.BorderStroke(1.2.dp, accentColor.copy(alpha = 0.6f)),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Transparent,
                modifier = Modifier
                    .size(36.dp)
                    .background(Brush.linearGradient(gradientColors), CircleShape)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = Color(0xFF94A3B8),
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// ==========================================
// FLOATING HANDWRITING SURFACE
// ==========================================
@Composable
private fun FloatingHandwritingSurface(
    isHindi: Boolean,
    onSolveEquation: (String) -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = onBack,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFF334155)),
                modifier = Modifier.height(28.dp)
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isHindi) "वापस मेनू" else "Back", fontSize = 10.sp, color = Color.White)
            }
            Text(
                text = if (isHindi) "✏️ हस्तलेखन कैनवास" else "✏️ Handwriting Scratchpad",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFFF87171), modifier = Modifier.size(14.dp))
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, Color(0xFF334155), RoundedCornerShape(14.dp))
        ) {
            FloatingScratchpadCanvas(
                onSolveEquation = onSolveEquation,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

// ==========================================
// FLOATING FORMULA SHEET SURFACE
// ==========================================
@Composable
private fun FloatingFormulaSheetSurface(
    isHindi: Boolean,
    onSolveFormula: (String) -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }

    val categories = listOf("All", "Algebra", "Calculus", "Trigonometry", "Geometry")
    val allFormulas = remember { FormulaRepository.formulas }

    val filteredFormulas = remember(searchQuery, selectedCategory) {
        allFormulas.filter { f ->
            val matchesCategory = selectedCategory == "All" || f.category.equals(selectedCategory, ignoreCase = true)
            val query = searchQuery.trim().lowercase()
            val matchesQuery = query.isBlank() ||
                f.title.lowercase().contains(query) ||
                f.titleHi.lowercase().contains(query) ||
                f.formula.lowercase().contains(query) ||
                f.category.lowercase().contains(query)
            matchesCategory && matchesQuery
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = onBack,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFF334155)),
                modifier = Modifier.height(28.dp)
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isHindi) "वापस मेनू" else "Back", fontSize = 10.sp, color = Color.White)
            }
            Text(
                text = if (isHindi) "📐 सूत्र संदर्भ" else "📐 Formula Reference",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFFF87171), modifier = Modifier.size(14.dp))
            }
        }

        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(if (isHindi) "सूत्र खोजें (उदा: द्विघात, quad, sin)..." else "Search formulas...", fontSize = 11.sp, color = Color(0xFF94A3B8)) },
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(15.dp)) },
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(20.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Clear", tint = Color(0xFF94A3B8), modifier = Modifier.size(12.dp))
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = Color(0xFF00E5FF),
                unfocusedBorderColor = Color(0xFF222222),
                focusedContainerColor = Color(0xFF121212),
                unfocusedContainerColor = Color(0xFF121212)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        )

        Spacer(Modifier.height(4.dp))

        // Category Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            categories.forEach { cat ->
                val isSelected = selectedCategory == cat
                val catLabel = when (cat) {
                    "All" -> if (isHindi) "सभी" else "All"
                    "Algebra" -> if (isHindi) "बीजगणित" else "Algebra"
                    "Calculus" -> if (isHindi) "कलन" else "Calculus"
                    "Trigonometry" -> if (isHindi) "त्रिकोणमिति" else "Trigonometry"
                    "Geometry" -> if (isHindi) "ज्यामिति" else "Geometry"
                    else -> cat
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) Color(0xFF00E5FF) else Color(0xFF121212),
                    modifier = Modifier
                        .clickable { selectedCategory = cat }
                ) {
                    Text(
                        text = catLabel,
                        color = if (isSelected) Color.Black else Color.White,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Formula List
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(filteredFormulas) { item ->
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF121212)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF222222)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) item.titleHi else item.title,
                                color = Color(0xFF38BDF8),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xFF000000)
                            ) {
                                Text(
                                    text = item.category,
                                    color = Color(0xFF818CF8),
                                    fontSize = 8.sp,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(3.dp))

                        // Formula Expression
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFF000000),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = item.formula,
                                color = Color(0xFFFCD34D),
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(6.dp)
                            )
                        }

                        Spacer(Modifier.height(4.dp))

                        Text(
                            text = if (isHindi) item.descriptionHi else item.description,
                            color = Color(0xFF94A3B8),
                            fontSize = 9.sp,
                            maxLines = 2
                        )

                        Spacer(Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Copy button
                            IconButton(
                                onClick = {
                                    val clip = ClipData.newPlainText("Formula", item.formula)
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(clip)
                                    Toast.makeText(context, if (isHindi) "सूत्र कॉपी किया गया" else "Formula copied", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = Color(0xFF94A3B8), modifier = Modifier.size(13.dp))
                            }

                            Spacer(Modifier.width(6.dp))

                            // Solve button
                            Button(
                                onClick = {
                                    val target = item.example.ifBlank { item.formula }
                                    onSolveFormula(target)
                                },
                                shape = RoundedCornerShape(6.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1)),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Text(
                                    text = if (isHindi) "हल करें" else "Solve",
                                    fontSize = 10.sp,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// FLOATING SETTINGS SURFACE
// ==========================================
@Composable
private fun FloatingSettingsSurface(
    isHindi: Boolean,
    initialOpacity: Float = 1.0f,
    initialSizeDp: Float = 56f,
    onLanguageToggle: () -> Unit,
    onBubbleOpacityChange: (Float) -> Unit,
    onBubbleSizeChange: (Float) -> Unit,
    onStopFloatingService: () -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit
) {
    var opacity by remember(initialOpacity) { mutableStateOf(initialOpacity.coerceIn(0.3f, 1.0f)) }
    var selectedSize by remember(initialSizeDp) { mutableStateOf(initialSizeDp) }

    Column(
        modifier = Modifier
            .fillMaxSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = onBack,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFF334155)),
                modifier = Modifier.height(28.dp)
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isHindi) "वापस मेनू" else "Back", fontSize = 10.sp, color = Color.White)
            }
            Text(
                text = if (isHindi) "⚙️ फ्लोटिंग सेटिंग्स" else "⚙️ Floating Settings",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFFF87171), modifier = Modifier.size(14.dp))
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Language Setting
            item {
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF121212)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF222222)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (isHindi) "भाषा / Language" else "Language",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isHindi) "वर्तमान: हिन्दी" else "Current: English",
                                color = Color(0xFF94A3B8),
                                fontSize = 9.sp
                            )
                        }
                        Button(
                            onClick = onLanguageToggle,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF), contentColor = Color.Black),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text(if (isHindi) "Switch to EN" else "हिन्दी चुनें", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 2. Bubble Opacity Slider
            item {
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF121212)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF222222)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) "बबल पारदर्शिता (Opacity)" else "Bubble Opacity",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${(opacity * 100).toInt()}%",
                                color = Color(0xFF38BDF8),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = opacity,
                            onValueChange = {
                                opacity = it
                                onBubbleOpacityChange(it)
                            },
                            valueRange = 0.3f..1.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFF00E5FF),
                                activeTrackColor = Color(0xFF00E5FF),
                                inactiveTrackColor = Color(0xFF222222)
                            )
                        )
                    }
                }
            }

            // 3. Bubble Size Selector
            item {
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF121212)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF222222)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = if (isHindi) "बबल का आकार (Size)" else "Bubble Size",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val sizes = listOf(
                                Triple(44f, if (isHindi) "छोटा" else "Small", "44dp"),
                                Triple(56f, if (isHindi) "मानक" else "Normal", "56dp"),
                                Triple(68f, if (isHindi) "बड़ा" else "Large", "68dp")
                            )
                            sizes.forEach { (sz, label, sub) ->
                                val isSelected = selectedSize == sz
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isSelected) Color(0xFF00E5FF) else Color(0xFF000000),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, if (isSelected) Color(0xFF00E5FF) else Color(0xFF222222)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            selectedSize = sz
                                            onBubbleSizeChange(sz)
                                        }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(text = label, color = if (isSelected) Color.Black else Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        Text(text = sub, color = if (isSelected) Color(0xFF1A202C) else Color(0xFF94A3B8), fontSize = 8.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Stop Bubble Service Button
            item {
                Button(
                    onClick = onStopFloatingService,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isHindi) "फ्लोटिंग बबल बंद करें" else "Stop Floating Bubble",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

// ==========================================
// QUICK SOLVER INPUT SURFACE
// ==========================================
@Composable
private fun QuickSolverInputSurface(
    currentEquation: String,
    isHindi: Boolean,
    onSolveEquation: (String) -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var inputEquation by remember(currentEquation) { mutableStateOf(currentEquation) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = onBack,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFF1A1A1A)),
                modifier = Modifier.height(28.dp)
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isHindi) "वापस मेनू" else "Back", fontSize = 10.sp, color = Color.White)
            }
            Text(
                text = if (isHindi) "🧮 त्वरित गणित सॉल्वर" else "🧮 Quick Math Solver",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFFF87171), modifier = Modifier.size(14.dp))
            }
        }

        // Input Field
        OutlinedTextField(
            value = inputEquation,
            onValueChange = { inputEquation = it },
            placeholder = { Text(if (isHindi) "यहाँ गणितीय प्रश्न लिखें या पेस्ट करें..." else "Enter equation or math problem...", fontSize = 11.sp, color = Color(0xFF94A3B8)) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = Color(0xFF00E5FF),
                unfocusedBorderColor = Color(0xFF222222),
                focusedContainerColor = Color(0xFF121212),
                unfocusedContainerColor = Color(0xFF121212)
            ),
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (inputEquation.isNotBlank()) {
                        IconButton(onClick = { inputEquation = "" }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Clear", tint = Color(0xFF94A3B8), modifier = Modifier.size(13.dp))
                        }
                    }
                    IconButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val text = cm.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                            if (text.isNotBlank()) inputEquation = text
                        },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(Icons.Default.ContentPaste, contentDescription = "Paste", tint = Color(0xFF38BDF8), modifier = Modifier.size(13.dp))
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
        )

        Spacer(Modifier.height(6.dp))

        // Solve Button
        Button(
            onClick = {
                if (inputEquation.isNotBlank()) {
                    onSolveEquation(inputEquation)
                }
            },
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF), contentColor = Color.Black),
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
        ) {
            Icon(Icons.Default.ElectricBolt, contentDescription = null, tint = Color.Black, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (isHindi) "⚡ तुरंत हल करें (Solve)" else "⚡ Solve Offline",
                color = Color.Black,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(6.dp))

        // Math Keyboard Symbol Bar
        val symbols = listOf("+", "-", "×", "÷", "=", "^", "√", "π", "x", "y", "(", ")", "d/dx", "∫", "lim", "log", "sin", "cos", "tan", "²")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            symbols.forEach { sym ->
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFF141414),
                    modifier = Modifier
                        .clickable {
                            val clean = sym.replace("×", "*").replace("÷", "/")
                            inputEquation += clean
                        }
                ) {
                    Text(
                        text = sym,
                        color = Color(0xFFE2E8F0),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
