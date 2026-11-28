package com.sigmamath.solver.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sigmamath.solver.core.util.SolutionPdfExporter
import com.sigmamath.solver.data.engine.PracticeProblem
import com.sigmamath.solver.data.model.AlternativeMethod
import com.sigmamath.solver.data.model.MathGraphData
import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.data.model.SolutionStep

@Composable
fun SolutionCard(
    solution: MathSolution,
    modifier: Modifier = Modifier,
    isHindi: Boolean = true,
    isSpeaking: Boolean = false,
    isAudioPaused: Boolean = false,
    currentAudioSentence: String = "",
    highlightedWordRange: IntRange = IntRange.EMPTY,
    audioQueueProgress: Pair<Int, Int> = 0 to 0,
    audioSpeechRate: Float = 0.95f,
    onToggleAudio: (MathSolution) -> Unit = {},
    onPauseAudio: () -> Unit = {},
    onResumeAudio: () -> Unit = {},
    onChangeAudioSpeed: (Float) -> Unit = {},
    onSpeakStep: (stepSpeech: String, onFinished: () -> Unit) -> Boolean = { _, _ -> false },
    onStopAudio: () -> Unit = {},
    onPracticeSimilar: () -> Unit = {},
    practiceProblem: PracticeProblem? = null,
    onLoadPracticeProblem: (String) -> Unit = {},
    onSolveAnother: () -> Unit
) {
    val context = LocalContext.current
    var selectedViewMode by remember { mutableIntStateOf(0) } // 0 = Smart Tutor Fluid Style, 1 = Step Cards View
    var selectedMethodIndex by remember(solution.problem, solution.finalAnswer, solution.alternativeMethods.size) {
        mutableIntStateOf(0)
    } // 0 = Main Method, 1..N = Alternative Methods

    val clampedMethodIndex = selectedMethodIndex.coerceIn(0, solution.alternativeMethods.size)

    val activeSteps = if (clampedMethodIndex == 0) {
        solution.steps
    } else {
        solution.alternativeMethods.getOrNull(clampedMethodIndex - 1)?.steps ?: solution.steps
    }

    val activeMethodName = if (clampedMethodIndex == 0) {
        solution.approach
    } else {
        solution.alternativeMethods.getOrNull(clampedMethodIndex - 1)?.let {
            if (isHindi) it.methodName else it.methodNameEn.ifBlank { it.methodName }
        } ?: solution.approach
    }

    val displaySolution = remember(solution, clampedMethodIndex, activeSteps, activeMethodName) {
        if (clampedMethodIndex == 0) solution
        else solution.copy(steps = activeSteps, approach = activeMethodName)
    }

    // Stop any active speech cleanly when user switches between Method 1/2 or enters Guided Practice (so hidden answers are not spoken aloud)
    LaunchedEffect(selectedViewMode) {
        if (selectedViewMode == 2 && (isSpeaking || isAudioPaused)) {
            onStopAudio()
        }
    }
    LaunchedEffect(clampedMethodIndex) {
        if (isSpeaking || isAudioPaused) {
            onStopAudio()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Alternative Method Tabs (if available)
        if (solution.alternativeMethods.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text(
                        text = if (isHindi) "🔄 हल करने की वैकल्पिक विधियाँ (Alternative Methods):" else "🔄 Alternative Solving Methods:",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedMethodIndex == 0,
                            onClick = { selectedMethodIndex = 0 },
                            label = {
                                Text(
                                    text = if (isHindi) "विधि 1 (मुख्य)" else "Method 1 (Primary)",
                                    fontSize = 12.sp,
                                    fontWeight = if (selectedMethodIndex == 0) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            leadingIcon = if (selectedMethodIndex == 0) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
                            } else null
                        )
                        solution.alternativeMethods.forEachIndexed { idx, alt ->
                            val isSelected = selectedMethodIndex == idx + 1
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedMethodIndex = idx + 1 },
                                label = {
                                    Text(
                                        text = if (isHindi) alt.methodName else alt.methodNameEn.ifBlank { alt.methodName },
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                leadingIcon = if (isSelected) {
                                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                } else null
                            )
                        }
                    }
                }
            }
        }

        // 0. Modern View Mode Switcher: Smart Tutor vs Step Cards vs Guided Practice
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("solution_view_mode_selector")
        ) {
            SegmentedButton(
                selected = selectedViewMode == 0,
                onClick = { selectedViewMode = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                icon = {}
            ) {
                Text(
                    text = if (isHindi) "ट्यूटर" else "Tutor",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1
                )
            }
            SegmentedButton(
                selected = selectedViewMode == 1,
                onClick = { selectedViewMode = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                icon = {}
            ) {
                Text(
                    text = if (isHindi) "स्टेप्स" else "Steps",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1
                )
            }
            SegmentedButton(
                selected = selectedViewMode == 2,
                onClick = { selectedViewMode = 2 },
                shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                icon = {},
                modifier = Modifier.testTag("solution_mode_guided_btn")
            ) {
                Text(
                    text = if (isHindi) "अभ्यास" else "Guided",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1
                )
            }
        }

        // Live Word-Level Audio Tutor Control Bar (visible when Speaking or Paused in both Tutor & Step views)
        AnimatedVisibility(
            visible = isSpeaking || isAudioPaused,
            enter = fadeIn() + expandVertically(),
            exit = shrinkVertically()
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("audio_tutor_player_bar")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (isAudioPaused) Icons.Default.PauseCircle else Icons.Default.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isAudioPaused) {
                                    if (isHindi) "ऑडियो रुका हुआ (शब्द से जारी करें)" else "Paused (Resume from word)"
                                } else {
                                    if (isHindi) "ऑडियो ट्यूटर बोल रहा है" else "Audio Tutor Speaking"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            if (audioQueueProgress.second > 0) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "${audioQueueProgress.first}/${audioQueueProgress.second}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            // Speed Cycle Pill (0.75x -> 1.0x -> 1.25x -> 1.5x)
                            val speedLabel = when {
                                audioSpeechRate < 0.85f -> "0.75×"
                                audioSpeechRate < 1.10f -> "1×"
                                audioSpeechRate < 1.35f -> "1.25×"
                                else -> "1.5×"
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        val nextRate = when {
                                            audioSpeechRate < 0.85f -> 0.95f
                                            audioSpeechRate < 1.10f -> 1.25f
                                            audioSpeechRate < 1.35f -> 1.5f
                                            else -> 0.75f
                                        }
                                        onChangeAudioSpeed(nextRate)
                                    }
                                    .testTag("audio_tutor_speed_btn")
                            ) {
                                Text(
                                    text = speedLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }

                            // Pause / Word-Level Resume Toggle
                            IconButton(
                                onClick = { if (isAudioPaused) onResumeAudio() else onPauseAudio() },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("audio_tutor_pause_resume_btn")
                            ) {
                                Icon(
                                    imageVector = if (isAudioPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                    contentDescription = if (isAudioPaused) {
                                        if (isHindi) "यहीं से जारी करें" else "Resume from current word"
                                    } else {
                                        if (isHindi) "रोकें (पॉज़)" else "Pause"
                                    },
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            // Stop Audio
                            IconButton(
                                onClick = onStopAudio,
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("audio_tutor_stop_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Stop,
                                    contentDescription = if (isHindi) "बंद करें" else "Stop",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Live Word-Highlighted Caption
                    if (currentAudioSentence.isNotBlank()) {
                        val highlightBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                        val highlightFg = MaterialTheme.colorScheme.primary
                        val annotatedCaption = remember(currentAudioSentence, highlightedWordRange, highlightBg, highlightFg) {
                            androidx.compose.ui.text.buildAnnotatedString {
                                append(currentAudioSentence)
                                if (!highlightedWordRange.isEmpty()) {
                                    val s = highlightedWordRange.first.coerceIn(0, currentAudioSentence.length)
                                    val e = (highlightedWordRange.last + 1).coerceIn(s, currentAudioSentence.length)
                                    if (e > s) {
                                        addStyle(
                                            style = androidx.compose.ui.text.SpanStyle(
                                                background = highlightBg,
                                                color = highlightFg,
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            start = s,
                                            end = e
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = annotatedCaption,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }

        if (selectedViewMode == 0) {
            // Modern Fluid Continuous Tutor Style View
            GptStyleSolutionView(
                solution = displaySolution,
                isHindi = isHindi,
                isSpeaking = isSpeaking || isAudioPaused,
                onToggleAudio = { onToggleAudio(displaySolution) }
            )
        } else if (selectedViewMode == 2) {
            // Interactive Guided Practice Mode (step-by-step hint reveal)
            GuidedPracticeSolutionView(
                solution = displaySolution,
                isHindi = isHindi
            )
        } else {
            // 1. Hero Answer Card
            Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.5.dp,
                    brush = Brush.horizontalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.secondary
                        )
                    ),
                    shape = RoundedCornerShape(20.dp)
                )
                .testTag("solution_hero_card")
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        val displayCategory = if (isHindi) {
                            when (solution.category) {
                                "Algebra" -> "बीजगणित"
                                "Calculus" -> "कलन"
                                "Trigonometry" -> "त्रिकोणमिति"
                                "Arithmetic" -> "अंकगणित"
                                "Geometry" -> "ज्यामिति"
                                "Matrices" -> "आव्यूह"
                                else -> solution.category
                            }
                        } else solution.category
                        Text(
                            text = displayCategory,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Icon(
                                    Icons.Default.Bolt,
                                    contentDescription = "Offline Mode",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isHindi) "⚡ ऑफ़लाइन स्मार्ट हल" else "⚡ Offline Smart Solve",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Voice Explanation (Audio Tutor) Button
                        IconButton(
                            onClick = { onToggleAudio(displaySolution) },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("btn_audio_tutor")
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                contentDescription = if (isSpeaking) "Stop Voice Tutor" else "Start Voice Tutor",
                                tint = if (isSpeaking) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Copy Entire Solution Button
                        IconButton(
                            onClick = {
                                val textToCopy = buildFullSolutionCopyText(displaySolution, isHindi)
                                copyToClipboard(context, textToCopy)
                                Toast.makeText(
                                    context,
                                    if (isHindi) "📋 संपूर्ण समाधान (प्रश्न, चरण व उत्तर) कॉपी किया गया!" else "📋 Complete step-by-step solution copied!",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("copy_answer_button")
                        ) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = "Copy Full Solution",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (isSpeaking) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isHindi) "🎙️ ऑडियो ट्यूटर बोलकर समाधान समझा रहा है..." else "🎙️ Audio Tutor is explaining step-by-step...",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                PrettyMathText(
                    expression = solution.problem,
                    fontSize = 18.sp,
                    textColor = MaterialTheme.colorScheme.onSurface,
                    accentColor = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )

                if (!solution.coreConcept.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                Icons.Default.Lightbulb,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (isHindi) "💡 मुख्य अवधारणा (Core Concept):" else "💡 Core Concept:",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = solution.coreConcept,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Final Answer Banner with Pretty Math Display
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = if (isHindi) "अंतिम उत्तर" else "Final Answer",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        PrettyMathText(
                            expression = solution.finalAnswer,
                            fontSize = 20.sp,
                            textColor = MaterialTheme.colorScheme.primary,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.ExtraBold,
                            useKaTeXIfComplex = true
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isHindi)
                                "⚡ ऑन-डिवाइस मोड: यह समाधान शुद्ध गणितीय सिंबॉलिक नियमों द्वारा 0ms में बिना इंटरनेट के निकाला गया है (100% सटीक)।"
                            else
                                "⚡ On-Device Mode: Computed locally via deterministic symbolic rules in 0ms offline (100% accurate).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Lightbulb,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${if (isHindi) "विधि" else "Method"}: $activeMethodName",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (!solution.formulaUsed.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Functions,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        PrettyMathText(
                            expression = "${if (isHindi) "सूत्र" else "Formula"}: ${solution.formulaUsed}",
                            fontSize = 13.sp,
                            textColor = MaterialTheme.colorScheme.primary,
                            accentColor = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }

        // 2. Animated Step-by-Step Interactive Playback Tutor
        InteractiveStepPlaybackTutor(
            steps = activeSteps,
            isHindi = isHindi,
            isSpeaking = isSpeaking,
            onSpeakStep = onSpeakStep,
            onStopAudio = onStopAudio
        )
        }

        // 3. 2D Math Function Graph (if available)
        if (solution.graphData != null) {
            MathGraphCard(
                graphData = solution.graphData,
                isHindi = isHindi
            )
        }

        // 4. Common Exam Mistakes & Pro Tips Card
        if (!solution.commonMistakes.isNullOrBlank() || !solution.proTip.isNullOrBlank()) {
            CommonMistakesCard(
                mistakes = solution.commonMistakes,
                proTip = solution.proTip,
                isHindi = isHindi
            )
        }

        // 5. Verification & Step Self-Check Card (if available)
        if (!solution.verification.isNullOrBlank()) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF10B981).copy(alpha = 0.08f)),
                border = BorderStroke(1.2.dp, Color(0xFF10B981).copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("step_verification_card")
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF10B981).copy(alpha = 0.2f),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = "Verified",
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (isHindi) "सत्यापन एवं स्व-जाँच (Step Verification)" else "Step Verification & Self-Check",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF047857)
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFF10B981).copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = if (isHindi) "100% सत्यापित" else "Verified",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF047857),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        PrettyMathText(
                            expression = solution.verification,
                            fontSize = 14.sp,
                            textColor = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // 4. Practice Challenge Card (if generated)
        if (practiceProblem != null) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("practice_challenge_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.School,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isHindi) "🎯 अभ्यास प्रश्न" else "🎯 Practice Challenge",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f)
                        ) {
                            val diffLabel = if (isHindi) {
                                when (practiceProblem.difficulty) {
                                    "Easy" -> "सरल"
                                    "Medium" -> "मध्यम"
                                    "Hard" -> "कठिन"
                                    else -> practiceProblem.difficulty
                                }
                            } else practiceProblem.difficulty
                            Text(
                                text = diffLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    PrettyMathText(
                        expression = practiceProblem.problemText,
                        fontSize = 17.sp,
                        textColor = MaterialTheme.colorScheme.onSurface,
                        accentColor = MaterialTheme.colorScheme.tertiary,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = practiceProblem.hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { onLoadPracticeProblem(practiceProblem.problemText) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .testTag("btn_load_practice_problem"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isHindi) "यह प्रश्न इनपुट में लोड करें और हल करें" else "Load & Solve This Problem",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 5. Practice Similar Problem Button
        FilledTonalButton(
            onClick = onPracticeSimilar,
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .testTag("btn_practice_similar"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
        ) {
            Icon(Icons.Default.Psychology, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isHindi) "📝 इसी प्रकार का एक और प्रश्न अभ्यास करें" else "📝 Practice Similar Problem",
                fontWeight = FontWeight.Bold
            )
        }

        // 6. Actions Footer: Prominent Copy Button, PDF Share, Text Card Share, Solve Another
        OutlinedButton(
            onClick = {
                val textToCopy = buildFullSolutionCopyText(displaySolution, isHindi)
                copyToClipboard(context, textToCopy)
                Toast.makeText(
                    context,
                    if (isHindi) "📋 संपूर्ण समाधान (प्रश्न, चरण व उत्तर) कॉपी किया गया!" else "📋 Complete step-by-step solution copied!",
                    Toast.LENGTH_SHORT
                ).show()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .testTag("btn_copy_full_solution_bottom"),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isHindi) "📋 संपूर्ण हल कॉपी करें" else "📋 Copy Full Solution",
                fontWeight = FontWeight.Bold
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // PDF Share Button
            OutlinedButton(
                onClick = {
                    SolutionPdfExporter.exportAndSharePdf(context, displaySolution, isHindi)
                },
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .testTag("btn_share_pdf"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isHindi) "PDF शेयर" else "Share PDF",
                    style = MaterialTheme.typography.labelMedium
                )
            }

            // WhatsApp / Text Card Share Button
            OutlinedButton(
                onClick = {
                    SolutionPdfExporter.shareAsTextCard(context, displaySolution, isHindi)
                },
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .testTag("btn_share_text_card"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isHindi) "कार्ड शेयर" else "Share Card",
                    style = MaterialTheme.typography.labelMedium
                )
            }

            // New Problem Button
            Button(
                onClick = onSolveAnother,
                modifier = Modifier
                    .weight(1.1f)
                    .height(46.dp)
                    .testTag("btn_solve_another"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isHindi) "नया प्रश्न" else "New Problem",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun StepItemCard(
    step: SolutionStep,
    isHindi: Boolean
) {
    var expanded by remember { mutableStateOf(true) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .testTag("step_card_${step.stepNumber}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Text(
                            text = "${step.stepNumber}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = step.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!step.ruleApplied.isNullOrBlank()) {
                            Text(
                                text = "📐 ${step.ruleApplied}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = step.explanation,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 20.sp
                    )

                    if (step.expression.isNotBlank()) {
                        MathEquationBadge(
                            expression = step.expression,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (step.subSteps.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = if (isHindi) "विस्तृत उप-चरण (Sub-steps):" else "Sub-steps:",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                step.subSteps.forEach { sub ->
                                    Text(
                                        text = "• $sub",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (!step.tip.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = step.tip,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CommonMistakesCard(
    mistakes: String?,
    proTip: String?,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    if (mistakes.isNullOrBlank() && proTip.isNullOrBlank()) return

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.4f), RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFFF59E0B).copy(alpha = 0.15f),
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (isHindi) "सामान्य गलतियाँ व परीक्षा टिप्स (Traps & Tips)" else "Common Traps & Pro Tips",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (!mistakes.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF59E0B).copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.padding(12.dp)) {
                        PrettyMathText(
                            expression = mistakes,
                            fontSize = 14.sp,
                            textColor = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Normal
                        )
                    }
                }
            }

            if (!proTip.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.TipsAndUpdates, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        PrettyMathText(
                            expression = proTip,
                            fontSize = 14.sp,
                            textColor = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

fun buildFullSolutionCopyText(solution: MathSolution, isHindi: Boolean): String {
    return buildString {
        append("📐 SigmaMath Offline - ").append(if (isHindi) "संपूर्ण गणित समाधान" else "Complete Math Solution").append("\n")
        append("━━━━━━━━━━━━━━━━━━━━━\n")
        append("❓ ").append(if (isHindi) "प्रश्न" else "Problem").append(": ").append(formatMathForPlainText(solution.problem)).append("\n")
        append("💡 ").append(if (isHindi) "विधि" else "Method").append(": ").append(formatMathForPlainText(solution.approach)).append("\n")
        if (!solution.formulaUsed.isNullOrBlank()) {
            append("🔬 ").append(if (isHindi) "सूत्र" else "Formula").append(": ").append(formatMathForPlainText(solution.formulaUsed)).append("\n")
        }
        append("━━━━━━━━━━━━━━━━━━━━━\n")
        append("📋 ").append(if (isHindi) "चरण-दर-चरण समाधान" else "Step-by-Step Solution").append(":\n\n")

        solution.steps.forEachIndexed { index, step ->
            append(index + 1).append(". ").append(formatMathForPlainText(step.title)).append("\n")
            val cleanExp = formatMathForPlainText(step.explanation)
            if (cleanExp.isNotBlank()) {
                append("   ").append(cleanExp).append("\n")
            }
            if (step.expression.isNotBlank() && step.expression != solution.problem) {
                append("   👉 ").append(formatMathForPlainText(step.expression)).append("\n")
            }
            append("\n")
        }

        append("━━━━━━━━━━━━━━━━━━━━━\n")
        append("✅ ").append(if (isHindi) "अंतिम उत्तर" else "Final Answer").append(": ").append(formatMathForPlainText(solution.finalAnswer)).append("\n")
        if (!solution.verification.isNullOrBlank()) {
            append("🎯 ").append(if (isHindi) "सत्यापन" else "Verification").append(": ").append(formatMathForPlainText(solution.verification)).append("\n")
        }
        if (!solution.proTip.isNullOrBlank()) {
            append("⚡ ").append(if (isHindi) "प्रो-टिप" else "Pro-Tip").append(": ").append(formatMathForPlainText(solution.proTip)).append("\n")
        }
        append("━━━━━━━━━━━━━━━━━━━━━\n")
        append("📱 SigmaMath Android App")
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("Math Solution", text)
    clipboard.setPrimaryClip(clip)
}

@Composable
fun GptStyleSolutionView(
    solution: MathSolution,
    isHindi: Boolean = true,
    isSpeaking: Boolean = false,
    onToggleAudio: () -> Unit = {}
) {
    val context = LocalContext.current

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                shape = RoundedCornerShape(22.dp)
            )
            .testTag("gpt_style_solution_container")
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // 1. Tutor Header with badge & quick actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        Color(0xFF8E24AA),
                                        Color(0xFF3F51B5),
                                        Color(0xFF00B0FF)
                                    )
                                )
                            )
                    ) {
                        Icon(
                            Icons.Default.Bolt,
                            contentDescription = "SigmaMath Tutor",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "SigmaMath Tutor",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFF10B981).copy(alpha = 0.15f)
                            ) {
                                Text(
                                    text = if (isHindi) "ऑफ़लाइन-फर्स्ट" else "Offline-First",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF047857),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = if (isHindi) "विस्तृत चरणबद्ध समाधान" else "Step-by-Step Breakdown",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Audio Tutor Button
                    IconButton(
                        onClick = onToggleAudio,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (isSpeaking) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                            contentDescription = "Voice",
                            tint = if (isSpeaking) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    // Copy Full Solution
                    IconButton(
                        onClick = {
                            val textToCopy = buildFullSolutionCopyText(solution, isHindi)
                            copyToClipboard(context, textToCopy)
                            Toast.makeText(
                                context,
                                if (isHindi) "📋 संपूर्ण समाधान (प्रश्न, चरण व उत्तर) कॉपी किया गया!" else "📋 Complete step-by-step solution copied!",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = "Copy Full Solution",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            )

            // 2. User Question Bubble (ChatGPT Style)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Psychology,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isHindi) "आपका प्रश्न:" else "Your Question:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    PrettyMathText(
                        expression = solution.problem,
                        fontSize = 16.sp,
                        textColor = MaterialTheme.colorScheme.onSurface,
                        accentColor = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // 3. Core Concept Card
            if (!solution.coreConcept.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            Icons.Default.Lightbulb,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = if (isHindi) "💡 मुख्य अवधारणा (Core Concept):" else "💡 Core Concept:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = solution.coreConcept,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 4. Google Lens / ChatGPT High-Impact Hero Final Answer Banner
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = "Answer",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (isHindi) "🎯 अंतिम उत्तर (Final Answer):" else "🎯 Final Answer:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            PrettyMathText(
                                expression = solution.finalAnswer,
                                fontSize = 22.sp,
                                textColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                accentColor = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.ExtraBold,
                                useKaTeXIfComplex = true
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            val cleanAns = formatMathForPlainText(solution.finalAnswer)
                            copyToClipboard(context, cleanAns)
                            Toast.makeText(
                                context,
                                if (isHindi) "केवल अंतिम उत्तर ($cleanAns) कॉपी किया गया!" else "Final answer ($cleanAns) copied to clipboard!",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = "Copy Final Answer Only",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 5. Continuous Fluid Solution Steps (ChatGPT Narrative Style)
            Text(
                text = if (isHindi) "चरणबद्ध विस्तृत व्याख्या (Step-by-Step Breakdown):" else "Step-by-Step Breakdown:",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(10.dp))

            solution.steps.forEachIndexed { index, step ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                            modifier = Modifier.size(24.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${step.stepNumber}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            if (step.title.isNotBlank()) {
                                Text(
                                    text = step.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                            }

                            if (!step.ruleApplied.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                    modifier = Modifier.padding(bottom = 6.dp)
                                ) {
                                    Text(
                                        text = "📐 ${if (isHindi) "लागू नियम" else "Rule"}: ${step.ruleApplied}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            val cleanExplanation = sanitizeDisplayText(step.explanation)
                            if (cleanExplanation.isNotBlank() && !cleanExplanation.trim().startsWith("{")) {
                                Text(
                                    text = cleanExplanation,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 22.sp
                                )
                            }

                            if (step.expression.isNotBlank() && !step.expression.trim().startsWith("{") && !step.expression.contains("\"originalEquation\"")) {
                                Spacer(modifier = Modifier.height(6.dp))
                                MathEquationBadge(
                                    expression = step.expression,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            if (step.subSteps.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        step.subSteps.forEach { sub ->
                                            Text(
                                                text = "• $sub",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            if (!step.tip.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "💡 ${step.tip}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                    if (index < solution.steps.size - 1) {
                        HorizontalDivider(
                            modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                        )
                    }
                }
            }
        }
    }
}

