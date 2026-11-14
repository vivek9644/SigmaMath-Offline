package com.sigmamath.solver.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sigmamath.solver.core.util.AppHaptics
import com.sigmamath.solver.data.model.SolutionStep
import kotlinx.coroutines.delay

/**
 * Animated Step-by-Step Interactive Playback Tutor:
 * - Dual Mode: Interactive Playback (Slide-by-Step with Voice) vs. Full List.
 * - Controls: Play / Pause, Previous Step, Next Step, Step Progress Bar.
 * - Active step highlighted with glowing border, KaTeX math rendering, and synchronized audio explanation.
 */
@Composable
fun InteractiveStepPlaybackTutor(
    steps: List<SolutionStep>,
    modifier: Modifier = Modifier,
    isHindi: Boolean = true,
    isSpeaking: Boolean = false,
    onSpeakStep: (String) -> Unit = {},
    onStopAudio: () -> Unit = {}
) {
    val context = LocalContext.current
    if (steps.isEmpty()) return

    var isPlaybackMode by remember { mutableStateOf(true) }
    var currentStepIndex by remember { mutableIntStateOf(0) }
    var isAutoPlaying by remember { mutableStateOf(false) }

    val currentStep = steps.getOrNull(currentStepIndex) ?: steps.first()

    DisposableEffect(Unit) {
        onDispose {
            onStopAudio()
        }
    }

    // Auto-advance loop when playing
    LaunchedEffect(isAutoPlaying, currentStepIndex) {
        if (isAutoPlaying) {
            val stepSpeech = "${if (isHindi) "चरण" else "Step"} ${currentStep.stepNumber}: ${currentStep.explanation}. ${currentStep.expression}"
            onSpeakStep(stepSpeech)
            // Wait for reading duration proportional to text length
            val durationMs = (stepSpeech.length * 75L).coerceIn(3000L, 8000L)
            delay(durationMs)
            if (currentStepIndex < steps.size - 1) {
                currentStepIndex++
            } else {
                isAutoPlaying = false
                onStopAudio()
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Mode Header & Mode Switcher
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.School,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isHindi) "एनिमेटेड चरणबद्ध ट्यूटर" else "Step-by-Step Interactive Tutor",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // Toggle Playback vs List Mode
            FilledTonalIconToggleButton(
                checked = isPlaybackMode,
                onCheckedChange = {
                    AppHaptics.tick(context)
                    isPlaybackMode = it
                    if (!it) {
                        isAutoPlaying = false
                        onStopAudio()
                    }
                },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    if (isPlaybackMode) Icons.Default.ViewCarousel else Icons.Default.ViewAgenda,
                    contentDescription = "Toggle view",
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (isPlaybackMode) {
            // ==========================================
            // INTERACTIVE PLAYBACK CARD
            // ==========================================
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        BorderStroke(
                            2.dp,
                            Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.tertiary
                                )
                            )
                        ),
                        RoundedCornerShape(18.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Step Progress Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "${if (isHindi) "चरण" else "Step"} ${currentStepIndex + 1} / ${steps.size}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }

                        // Playback Controls (Prev, Play/Pause, Next)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    AppHaptics.tick(context)
                                    if (currentStepIndex > 0) {
                                        currentStepIndex--
                                        if (isAutoPlaying) {
                                            val stepSpeech = "${if (isHindi) "चरण" else "Step"} ${steps[currentStepIndex].stepNumber}: ${steps[currentStepIndex].explanation}"
                                            onSpeakStep(stepSpeech)
                                        }
                                    }
                                },
                                enabled = currentStepIndex > 0,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.SkipPrevious, contentDescription = "Previous Step", modifier = Modifier.size(20.dp))
                            }

                            FilledIconButton(
                                onClick = {
                                    AppHaptics.click(context)
                                    isAutoPlaying = !isAutoPlaying
                                    if (!isAutoPlaying) {
                                        onStopAudio()
                                    }
                                },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = if (isAutoPlaying) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    if (isAutoPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isAutoPlaying) "Pause" else "Play",
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    AppHaptics.tick(context)
                                    if (currentStepIndex < steps.size - 1) {
                                        currentStepIndex++
                                        if (isAutoPlaying) {
                                            val stepSpeech = "${if (isHindi) "चरण" else "Step"} ${steps[currentStepIndex].stepNumber}: ${steps[currentStepIndex].explanation}"
                                            onSpeakStep(stepSpeech)
                                        }
                                    }
                                },
                                enabled = currentStepIndex < steps.size - 1,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.SkipNext, contentDescription = "Next Step", modifier = Modifier.size(20.dp))
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // Linear Animated Step Progress Bar
                    val progress = (currentStepIndex + 1).toFloat() / steps.size.toFloat()
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )

                    Spacer(Modifier.height(14.dp))

                    // Animated Step Content Display
                    AnimatedContent(
                        targetState = currentStep,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(180))
                        },
                        label = "step_animation"
                    ) { targetStep ->
                        Column {
                            // Step Title & Rule Applied
                            if (targetStep.title.isNotBlank()) {
                                Text(
                                    text = targetStep.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(4.dp))
                            }

                            if (!targetStep.ruleApplied.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                    modifier = Modifier.padding(bottom = 8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Functions,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "${if (isHindi) "नियम/प्रमेय" else "Rule/Property"}: ${targetStep.ruleApplied}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            // Step Mathematical Expression Banner
                            if (targetStep.expression.isNotBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        PrettyMathText(
                                            expression = targetStep.expression,
                                            fontSize = 18.sp,
                                            textColor = MaterialTheme.colorScheme.primary,
                                            accentColor = MaterialTheme.colorScheme.secondary,
                                            fontWeight = FontWeight.Bold,
                                            useKaTeXIfComplex = true
                                        )
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                            }

                            // Pedagogical Explanation (Why and How)
                            Text(
                                text = sanitizeDisplayText(targetStep.explanation),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 22.sp
                            )

                            // Sub-steps if available
                            if (targetStep.subSteps.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = if (isHindi) "विस्तृत उप-चरण (Sub-steps):" else "Sub-steps:",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        targetStep.subSteps.forEach { sub ->
                                            Text(
                                                text = "• ${sanitizeDisplayText(sub)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            if (!targetStep.tip.isNullOrBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.Lightbulb,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "${if (isHindi) "सुझाव" else "Tip"}: ${sanitizeDisplayText(targetStep.tip)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // ==========================================
            // FULL LIST MODE (TRADITIONAL VIEW)
            // ==========================================
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                steps.forEach { step ->
                    StepItemCard(
                        step = step,
                        isHindi = isHindi
                    )
                }
            }
        }
    }
}
