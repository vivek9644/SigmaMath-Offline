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
import com.sigmamath.solver.data.local.ProblemEntity
import com.sigmamath.solver.data.model.MathFormula
import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.data.repository.FormulaRepository

enum class FloatingOverlayMode {
    RADIAL_QUICK_MENU,
    QUICK_MENU,
    HANDWRITING_CANVAS,
    FORMULAS_SHEET,
    HISTORY_SHEET,
    FLOATING_SETTINGS,
    MORE_TOOLS,
    SOLUTION_DIALOG,
    GRAPH_DIALOG
}

/**
 * Unified Floating Offline Interaction Layer & Multi-Surface Hub:
 * Single cohesive design system for Area Snip, Handwriting, Voice/Quick Solver,
 * History, Formulas, 2D Graph, Bubble Settings, and Step-by-Step Solution with AutoFill.
 */
@Composable
fun FloatingQuickMenuAndSolutionDialog(
    mode: FloatingOverlayMode,
    screenContext: SigmaScreenContext?,
    currentEquation: String,
    currentSolution: MathSolution?,
    isLoading: Boolean,
    audioTutorEngine: AudioTutorEngine,
    recentProblems: List<ProblemEntity> = emptyList(),
    autoStartVoiceSeq: Long = 0L,
    isPinned: Boolean = false,
    onPinToggle: () -> Unit = {},
    onSolveEquation: (String) -> Unit,
    onActionSelected: (SigmaActionId, String) -> Unit,
    onScanScreen: () -> Unit,
    onAreaSnip: () -> Unit,
    onClipboardSolve: () -> Unit,
    onLiveCamera: () -> Unit,
    onOpenHistory: () -> Unit,
    onClose: () -> Unit,
    onModeChange: (FloatingOverlayMode) -> Unit = {},
    onBubbleOpacityChange: (Float) -> Unit = {},
    onBubbleSizeChange: (Float) -> Unit = {},
    onResetBubblePosition: () -> Unit = {},
    onStopFloatingService: () -> Unit = {},
    isHindiOverride: Boolean? = null,
    onLanguageToggle: (() -> Unit)? = null,
    initialBubbleOpacity: Float = 1.0f,
    initialBubbleSizeDp: Float = 56f,
    clipboardMathSuggestion: String? = null,
    onDismissClipboardSuggestion: () -> Unit = {},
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
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(Color(0xFF6366F1), Color(0xFFA855F7))
                                    )
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Σ",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    Column {
                        val headerTitle = when (mode) {
                            FloatingOverlayMode.RADIAL_QUICK_MENU -> if (isHindi) "Sigma त्वरित नियंत्रण" else "Sigma Quick Control"
                            FloatingOverlayMode.QUICK_MENU -> if (isHindi) "🧮 त्वरित सॉल्वर" else "🧮 Quick Solver"
                            FloatingOverlayMode.HANDWRITING_CANVAS -> if (isHindi) "✏️ हस्तलेखन" else "✏️ Handwriting"
                            FloatingOverlayMode.FORMULAS_SHEET -> if (isHindi) "📐 सूत्र निर्देशिका" else "📐 Formulas"
                            FloatingOverlayMode.HISTORY_SHEET -> if (isHindi) "📜 हाल के हल" else "📜 Recent History"
                            FloatingOverlayMode.FLOATING_SETTINGS -> if (isHindi) "⚙️ बबल सेटिंग्स" else "⚙️ Bubble Settings"
                            FloatingOverlayMode.MORE_TOOLS -> if (isHindi) "⋮ अधिक टूल्स" else "⋮ More Tools"
                            FloatingOverlayMode.SOLUTION_DIALOG -> if (isHindi) "Σ ऑफ़लाइन समाधान" else "Σ Offline Solution"
                            FloatingOverlayMode.GRAPH_DIALOG -> if (isHindi) "📊 2D ग्राफ़" else "📊 2D Graph"
                        }
                        Text(
                            text = headerTitle,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        screenContext?.let { sc ->
                            val badgeText = when (sc.contextType) {
                                ContextType.MATH_EQUATION -> if (isHindi) "Σ गणित समीकरण पहचाना" else "Σ Math Detected"
                                ContextType.TEXT_SNIPPET -> if (isHindi) "📝 स्क्रीन टेक्स्ट पहचाना" else "📝 Screen Text Detected"
                                else -> if (isHindi) "Σ ऑफ़लाइन-फर्स्ट लेंस" else "Σ Offline-First Lens"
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

                    // Pin Overlay Open button
                    IconButton(
                        onClick = onPinToggle,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.PushPin,
                            contentDescription = if (isPinned) "Unpin" else "Pin",
                            tint = if (isPinned) Color(0xFF00E5FF) else Color(0xFF94A3B8),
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

            // Smart Android 10+ Focus-Aware Clipboard Math 1-Tap Solve Pill
            if (!clipboardMathSuggestion.isNullOrBlank() &&
                (mode == FloatingOverlayMode.RADIAL_QUICK_MENU || mode == FloatingOverlayMode.QUICK_MENU)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0F2942),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .clickable {
                            val eq = clipboardMathSuggestion
                            onDismissClipboardSuggestion()
                            onSolveEquation(eq)
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "📋 क्लिपबोर्ड सवाल मिला • हल करने हेतु टैप करें" else "📋 Clipboard Math Ready • Tap to Solve",
                                color = Color(0xFF38BDF8),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = clipboardMathSuggestion,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        IconButton(
                            onClick = onDismissClipboardSuggestion,
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = if (isHindi) "हटाएँ" else "Dismiss",
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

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
                        onSolveDetected = { detectedEq -> onSolveEquation(detectedEq) },
                        onFormulas = { onModeChange(FloatingOverlayMode.FORMULAS_SHEET) },
                        onOpenGraph = { onModeChange(FloatingOverlayMode.GRAPH_DIALOG) },
                        onOpenHistory = onOpenHistory,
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

                mode == FloatingOverlayMode.HISTORY_SHEET -> {
                    FloatingHistorySurface(
                        recentProblems = recentProblems,
                        isHindi = isHindi,
                        onSelectEquation = onSolveEquation,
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
                        onResetBubblePosition = onResetBubblePosition,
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
                                if (!filled) {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(ClipData.newPlainText("SigmaMath", currentSolution.finalAnswer))
                                }
                                Toast.makeText(
                                    context,
                                    if (filled) (if (isHindi) "सक्रिय उत्तर बॉक्स में स्वतः भरा गया!" else "Auto-Filled into active input!")
                                    else (if (isHindi) "कोई सक्रिय बॉक्स नहीं मिला — उत्तर कॉपी किया गया (पेस्ट करें)" else "No active input focused — answer copied (tap field to paste)"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            onEditEquation = {
                                onModeChange(FloatingOverlayMode.QUICK_MENU)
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
                                val graphExpr = currentSolution.graphData?.functionExpression
                                    ?.takeIf { it.isNotBlank() }
                                    ?: currentEquation
                                onActionSelected(SigmaActionId.GRAPH_2D, graphExpr)
                            }
                        )
                    } else {
                        QuickSolverInputSurface(
                            currentEquation = currentEquation,
                            isHindi = isHindi,
                            autoStartVoiceSeq = autoStartVoiceSeq,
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
                        onClipboardSolve = onClipboardSolve,
                        onLiveCamera = onLiveCamera,
                        onOpenHistory = onOpenHistory
                    )
                }

                else -> {
                    QuickSolverInputSurface(
                        currentEquation = currentEquation,
                        isHindi = isHindi,
                        autoStartVoiceSeq = autoStartVoiceSeq,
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
                                    editedEquation += formatFloatingSymbolInsert(sym)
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
                                val badgeLabel = when (screenContext?.contextType) {
                                    ContextType.MATH_EQUATION -> if (isHindi) "गणित" else "MATH"
                                    else -> if (isHindi) "टेक्स्ट" else "TEXT"
                                }
                                Text(
                                    text = badgeLabel,
                                    color = Color(0xFF38BDF8),
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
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

