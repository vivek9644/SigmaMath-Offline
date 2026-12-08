package com.sigmamath.solver.lens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sigmamath.solver.MainActivity
import com.sigmamath.solver.SigmaMathApplication
import com.sigmamath.solver.core.audio.AudioTutorEngine
import com.sigmamath.solver.core.audio.AudioTutorState
import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.ui.theme.MyApplicationTheme

enum class FloatingOverlayMode {
    RADIAL_QUICK_MENU,
    QUICK_MENU,
    SOLUTION_DIALOG,
    GRAPH_DIALOG
}

/**
 * Streamlined Theme-Aware Floating Micro-Tool Hub:
 * - Syncs automatically with the main app's theme (Light, Dark, AMOLED, Material You)
 *   OR stays Always Dark for night PDF reading via `UserPreferences.floatingHubTheme`.
 * - Enforces 48dp minimum touch targets on header and action buttons.
 * - Deep-links seamlessly into MainActivity for Formulas, History, Settings, and Full Solutions/Graphs.
 */
@Composable
fun FloatingQuickMenuAndSolutionDialog(
    mode: FloatingOverlayMode,
    screenContext: SigmaScreenContext?,
    currentEquation: String,
    currentSolution: MathSolution?,
    isLoading: Boolean,
    audioTutorEngine: AudioTutorEngine,
    autoStartVoiceSeq: Long = 0L,
    isPinned: Boolean = false,
    onPinToggle: () -> Unit = {},
    onSolveEquation: (String) -> Unit,
    onActionSelected: (SigmaActionId, String) -> Unit,
    onScanScreen: () -> Unit,
    onAreaSnip: () -> Unit,
    onClose: () -> Unit,
    onModeChange: (FloatingOverlayMode) -> Unit = {},
    onStopFloatingService: () -> Unit = {},
    isHindiOverride: Boolean? = null,
    clipboardMathSuggestion: String? = null,
    onDismissClipboardSuggestion: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val app = context.applicationContext as? SigmaMathApplication
    val prefsState = app?.container?.preferencesManager?.userPreferences?.collectAsState()
    val prefs = prefsState?.value

    val isHindi = isHindiOverride ?: ((prefs?.appLanguage ?: "en") == "hi")
    val effectiveThemeMode = if (prefs?.floatingHubTheme == "always_dark") {
        "dark"
    } else {
        prefs?.themeMode ?: "system"
    }
    val effectiveDynamicColor = if (prefs?.floatingHubTheme == "always_dark") {
        false
    } else {
        prefs?.useDynamicColor ?: false
    }

    fun openMainApp(tab: String? = null, equation: String? = null, openGraph: Boolean = false) {
        onClose()
        try {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                if (!tab.isNullOrBlank()) putExtra(MainActivity.EXTRA_OPEN_TAB, tab)
                if (!equation.isNullOrBlank()) putExtra(MainActivity.EXTRA_OPEN_EQUATION, equation)
                if (openGraph) putExtra(MainActivity.EXTRA_OPEN_GRAPH, true)
            }
            context.startActivity(intent)
        } catch (_: Exception) {}
    }

    MyApplicationTheme(
        themeMode = effectiveThemeMode,
        dynamicColor = effectiveDynamicColor
    ) {
        val cs = MaterialTheme.colorScheme
        var editedEquation by remember(currentEquation) { mutableStateOf(currentEquation) }
        var areStepsExpanded by remember(currentSolution, currentEquation) { mutableStateOf(true) }
        var copySuccess by remember(currentSolution, currentEquation) { mutableStateOf(false) }

        val audioState by audioTutorEngine.state.collectAsState()
        val isTtsSpeaking = audioState == AudioTutorState.SPEAKING

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = cs.surface.copy(alpha = 0.97f),
            tonalElevation = 6.dp,
            border = BorderStroke(1.5.dp, cs.primary.copy(alpha = 0.55f)),
            modifier = modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
            ) {
                // HEADER BAR: 48dp touch targets, compact 18dp icons, zero duplicate language toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (mode != FloatingOverlayMode.RADIAL_QUICK_MENU) {
                            IconButton(
                                onClick = { onModeChange(FloatingOverlayMode.RADIAL_QUICK_MENU) },
                                modifier = Modifier
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("floating_hub_back_btn")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = if (isHindi) "वापस" else "Back",
                                    tint = cs.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(cs.primary, cs.tertiary)
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Σ",
                                    color = cs.onPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            val headerTitle = when (mode) {
                                FloatingOverlayMode.RADIAL_QUICK_MENU -> if (isHindi) "Sigma त्वरित टूल्स" else "Sigma Quick Tools"
                                FloatingOverlayMode.QUICK_MENU -> if (isHindi) "त्वरित सॉल्वर" else "Quick Solver"
                                FloatingOverlayMode.SOLUTION_DIALOG -> if (isHindi) "ऑफ़लाइन समाधान" else "Offline Solution"
                                FloatingOverlayMode.GRAPH_DIALOG -> if (isHindi) "2D ग्राफ़ प्रीव्यू" else "2D Graph Preview"
                            }
                            Text(
                                text = headerTitle,
                                color = cs.onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            screenContext?.let { sc ->
                                val badgeText = when (sc.contextType) {
                                    ContextType.MATH_EQUATION -> if (isHindi) "गणित समीकरण पहचाना" else "Math Detected"
                                    ContextType.TEXT_SNIPPET -> if (isHindi) "स्क्रीन टेक्स्ट पहचाना" else "Screen Text Detected"
                                    else -> if (isHindi) "100% ऑफ़लाइन लेंस" else "100% Offline Lens"
                                }
                                Text(
                                    text = badgeText,
                                    color = cs.primary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onPinToggle,
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("floating_hub_pin_btn")
                        ) {
                            Icon(
                                Icons.Default.PushPin,
                                contentDescription = if (isPinned) (if (isHindi) "अनपिन करें" else "Unpin") else (if (isHindi) "पिन करें" else "Pin"),
                                tint = if (isPinned) cs.primary else cs.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("floating_hub_close_btn")
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = if (isHindi) "बंद करें" else "Close",
                                tint = cs.error,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))
                Spacer(Modifier.height(6.dp))

                // Focus-Aware Clipboard Math 1-Tap Solve Pill
                if (!clipboardMathSuggestion.isNullOrBlank() &&
                    (mode == FloatingOverlayMode.RADIAL_QUICK_MENU || mode == FloatingOverlayMode.QUICK_MENU)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.secondaryContainer,
                        border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.45f)),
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
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isHindi) "📋 क्लिपबोर्ड सवाल • हल हेतु टैप करें" else "📋 Clipboard Math • Tap to Solve",
                                    color = cs.primary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = clipboardMathSuggestion,
                                    color = cs.onSecondaryContainer,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = onDismissClipboardSuggestion,
                                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = if (isHindi) "हटाएँ" else "Dismiss",
                                    tint = cs.onSecondaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // MAIN BODY
                Box(modifier = Modifier.weight(1f, fill = false)) {
                    when {
                        isLoading -> LoadingSurface(isHindi = isHindi)

                        mode == FloatingOverlayMode.RADIAL_QUICK_MENU -> {
                            RadialQuickMenuSurface(
                                screenContext = screenContext,
                                isHindi = isHindi,
                                onAreaSnip = onAreaSnip,
                                onScreenScan = onScanScreen,
                                onSolve = { onModeChange(FloatingOverlayMode.QUICK_MENU) },
                                onSolveDetected = { detectedEq -> onSolveEquation(detectedEq) },
                                onOpenGraph = { onModeChange(FloatingOverlayMode.GRAPH_DIALOG) },
                                onOpenMainAppTab = { tab -> openMainApp(tab = tab) },
                                onStopFloatingService = onStopFloatingService
                            )
                        }

                        mode == FloatingOverlayMode.SOLUTION_DIALOG -> {
                            if (currentSolution != null) {
                                MathSolutionSurface(
                                    solution = currentSolution,
                                    currentEquation = currentEquation,
                                    isHindi = isHindi,
                                    areStepsExpanded = areStepsExpanded,
                                    copySuccess = copySuccess,
                                    isTtsSpeaking = isTtsSpeaking,
                                    onToggleSteps = { areStepsExpanded = !areStepsExpanded },
                                    onCopyAnswer = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        clipboard?.setPrimaryClip(ClipData.newPlainText("SigmaMath Answer", currentSolution.finalAnswer))
                                        copySuccess = true
                                        Toast.makeText(
                                            context,
                                            if (isHindi) "✓ उत्तर कॉपी किया गया: ${currentSolution.finalAnswer}" else "✓ Answer copied: ${currentSolution.finalAnswer}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onEditEquation = { onModeChange(FloatingOverlayMode.QUICK_MENU) },
                                    onTtsToggle = {
                                        if (isTtsSpeaking) audioTutorEngine.stop()
                                        else audioTutorEngine.speakSolution(currentSolution)
                                    },
                                    onCopyFull = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        val fullText = com.sigmamath.solver.ui.components.buildFullSolutionCopyText(currentSolution, isHindi)
                                        clipboard?.setPrimaryClip(ClipData.newPlainText("SigmaMath", fullText))
                                        Toast.makeText(
                                            context,
                                            if (isHindi) "📋 संपूर्ण समाधान कॉपी किया गया" else "📋 Complete solution copied!",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onRefresh = {
                                        onSolveEquation(editedEquation.ifBlank { currentEquation })
                                    },
                                    onOpenGraph = {
                                        val graphExpr = currentSolution.graphData?.functionExpression
                                            ?.takeIf { it.isNotBlank() }
                                            ?: currentEquation
                                        onActionSelected(SigmaActionId.GRAPH_2D, graphExpr)
                                    },
                                    onOpenInMainApp = {
                                        openMainApp(
                                            tab = "SOLVER",
                                            equation = currentEquation.ifBlank { currentSolution.problem },
                                            openGraph = false
                                        )
                                    }
                                )
                            } else {
                                QuickSolverInputSurface(
                                    currentEquation = currentEquation,
                                    isHindi = isHindi,
                                    autoStartVoiceSeq = autoStartVoiceSeq,
                                    onSolveEquation = onSolveEquation
                                )
                            }
                        }

                        mode == FloatingOverlayMode.GRAPH_DIALOG -> {
                            val eq = currentEquation.ifBlank { "x^2 - 4" }
                            GraphSurface(
                                equation = eq,
                                isHindi = isHindi,
                                onClose = {
                                    onModeChange(
                                        if (currentSolution != null) FloatingOverlayMode.SOLUTION_DIALOG
                                        else FloatingOverlayMode.RADIAL_QUICK_MENU
                                    )
                                },
                                onOpenFullGraphInApp = {
                                    openMainApp(tab = "SOLVER", equation = eq, openGraph = true)
                                }
                            )
                        }

                        else -> {
                            QuickSolverInputSurface(
                                currentEquation = currentEquation,
                                isHindi = isHindi,
                                autoStartVoiceSeq = autoStartVoiceSeq,
                                onSolveEquation = onSolveEquation
                            )
                        }
                    }
                }

                // Compact inline symbol tweak bar under Solution
                if (mode == FloatingOverlayMode.SOLUTION_DIALOG && currentSolution != null && !isLoading) {
                    Spacer(Modifier.height(4.dp))
                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                    Spacer(Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = editedEquation.ifBlank { currentEquation },
                            color = cs.onSurfaceVariant,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (editedEquation.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = cs.surfaceContainerHigh,
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .clickable { editedEquation = editedEquation.dropLast(1) }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                    Text("⌫", color = cs.error, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = cs.primary,
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .clickable {
                                    val target = editedEquation.trim()
                                    if (target.isNotBlank()) onSolveEquation(target)
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                Text(
                                    text = if (isHindi) "हल करें ✓" else "Solve ✓",
                                    color = cs.onPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    val mathSymbols = listOf("+", "-", "×", "÷", "^", "√", "x", "y", "(", ")", "=", "²")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        mathSymbols.forEach { sym ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = cs.surfaceContainerHigh,
                                modifier = Modifier.clickable { editedEquation += formatFloatingSymbolInsert(sym) }
                            ) {
                                Text(
                                    text = sym,
                                    color = cs.onSurface,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
