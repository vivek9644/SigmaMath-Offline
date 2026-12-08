package com.sigmamath.solver.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sigmamath.solver.data.engine.PracticeProblem
import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.data.model.SolutionStep
import com.sigmamath.solver.ui.components.solution.AlternativeMethodsStrip
import com.sigmamath.solver.ui.components.solution.AnswerHeroCard
import com.sigmamath.solver.ui.components.solution.AudioTutorControlBar
import com.sigmamath.solver.ui.components.solution.CommonMistakesAndTipsCard
import com.sigmamath.solver.ui.components.solution.PracticeChallengeCard
import com.sigmamath.solver.ui.components.solution.SolutionActionPillBar
import com.sigmamath.solver.ui.components.solution.SolutionFooterActions
import com.sigmamath.solver.ui.components.solution.StepItemCardView
import com.sigmamath.solver.ui.components.solution.TutorFluidStepsCard
import com.sigmamath.solver.ui.components.solution.VerificationSelfCheckCard
import com.sigmamath.solver.ui.components.solution.buildSolutionCopyText

/**
 * Layered, distraction-free Math Solution Card coordinator.
 *
 * Layer 1 (Primary): Answer Hero + Step-by-Step Breakdown (Tutor / Step Cards / Guided Practice).
 * Layer 2 (On-Demand): Horizontal Action Pill Bar revealing Audio Tutor, Alternative Methods,
 * 2D Graph, Verification & Exam Tips, Similar Practice, and PDF/Copy/Share cleanly on tap.
 */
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
    var selectedViewMode by remember { mutableIntStateOf(0) } // 0 = Tutor, 1 = Steps, 2 = Guided
    var selectedMethodIndex by remember(solution.problem, solution.finalAnswer, solution.alternativeMethods.size) {
        mutableIntStateOf(0)
    }

    // Progressive-disclosure panel states (reset cleanly per solved problem)
    var showAltMethodsPanel by remember(solution.problem, solution.finalAnswer) { mutableStateOf(false) }
    var showGraphPanel by remember(solution.problem, solution.finalAnswer) { mutableStateOf(false) }
    var showTipsPanel by remember(solution.problem, solution.finalAnswer) { mutableStateOf(false) }
    var showExportOptions by remember(solution.problem, solution.finalAnswer) { mutableStateOf(false) }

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

    val hasTipsOrVerification = !solution.commonMistakes.isNullOrBlank() ||
        !solution.proTip.isNullOrBlank() ||
        !solution.verification.isNullOrBlank()

    // Stop active speech cleanly when switching into Guided Practice or changing method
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
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // View Mode Switcher: Tutor vs Step Cards vs Guided Practice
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

        // Live Audio Tutor Player Bar (visible only while actively speaking or paused)
        AudioTutorControlBar(
            isSpeaking = isSpeaking,
            isAudioPaused = isAudioPaused,
            currentAudioSentence = currentAudioSentence,
            highlightedWordRange = highlightedWordRange,
            audioQueueProgress = audioQueueProgress,
            audioSpeechRate = audioSpeechRate,
            isHindi = isHindi,
            onPauseAudio = onPauseAudio,
            onResumeAudio = onResumeAudio,
            onStopAudio = onStopAudio,
            onChangeAudioSpeed = onChangeAudioSpeed
        )

        // Expandable Alternative Methods Strip (when user taps "Other Methods" pill)
        AnimatedVisibility(
            visible = showAltMethodsPanel && solution.alternativeMethods.isNotEmpty(),
            enter = fadeIn() + expandVertically(),
            exit = shrinkVertically()
        ) {
            AlternativeMethodsStrip(
                alternativeMethods = solution.alternativeMethods,
                selectedMethodIndex = clampedMethodIndex,
                isHindi = isHindi,
                onSelectMethod = { selectedMethodIndex = it }
            )
        }

        // LAYER 1: Answer Hero + Step-by-Step Breakdown
        when (selectedViewMode) {
            0 -> {
                TutorFluidStepsCard(
                    solution = displaySolution,
                    isHindi = isHindi,
                    isSpeaking = isSpeaking || isAudioPaused,
                    onToggleAudio = { onToggleAudio(displaySolution) }
                )
            }
            2 -> {
                GuidedPracticeSolutionView(
                    solution = displaySolution,
                    isHindi = isHindi
                )
            }
            else -> {
                AnswerHeroCard(
                    solution = displaySolution,
                    activeMethodName = activeMethodName,
                    isHindi = isHindi,
                    isSpeaking = isSpeaking || isAudioPaused,
                    onToggleAudio = { onToggleAudio(displaySolution) }
                )
                InteractiveStepPlaybackTutor(
                    steps = activeSteps,
                    isHindi = isHindi,
                    isSpeaking = isSpeaking,
                    onSpeakStep = onSpeakStep,
                    onStopAudio = onStopAudio
                )
            }
        }

        // LAYER 2: Clean On-Demand Action Pill Bar
        SolutionActionPillBar(
            isHindi = isHindi,
            isAudioActive = isSpeaking || isAudioPaused,
            hasAlternativeMethods = solution.alternativeMethods.isNotEmpty(),
            showAlternativeMethods = showAltMethodsPanel,
            hasGraphData = solution.graphData != null,
            showGraphPanel = showGraphPanel,
            hasTipsOrVerification = hasTipsOrVerification,
            showTipsPanel = showTipsPanel,
            hasPracticeProblem = practiceProblem != null,
            showExportOptions = showExportOptions,
            onToggleAudio = { onToggleAudio(displaySolution) },
            onToggleAlternativeMethods = { showAltMethodsPanel = !showAltMethodsPanel },
            onToggleGraphPanel = { showGraphPanel = !showGraphPanel },
            onToggleTipsPanel = { showTipsPanel = !showTipsPanel },
            onPracticeSimilar = onPracticeSimilar,
            onToggleExportOptions = { showExportOptions = !showExportOptions }
        )

        // Expandable 2D Graph Panel
        AnimatedVisibility(
            visible = showGraphPanel && solution.graphData != null,
            enter = fadeIn() + expandVertically(),
            exit = shrinkVertically()
        ) {
            solution.graphData?.let { graphData ->
                MathGraphCard(graphData = graphData, isHindi = isHindi)
            }
        }

        // Expandable Common Traps, Pro Tips & Verification Panel
        AnimatedVisibility(
            visible = showTipsPanel && hasTipsOrVerification,
            enter = fadeIn() + expandVertically(),
            exit = shrinkVertically()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!solution.commonMistakes.isNullOrBlank() || !solution.proTip.isNullOrBlank()) {
                    CommonMistakesAndTipsCard(
                        mistakes = solution.commonMistakes,
                        proTip = solution.proTip,
                        isHindi = isHindi
                    )
                }
                if (!solution.verification.isNullOrBlank()) {
                    VerificationSelfCheckCard(
                        verification = solution.verification,
                        isHindi = isHindi
                    )
                }
            }
        }

        // Generated Practice Challenge Card (appears automatically when user requests similar practice)
        if (practiceProblem != null) {
            PracticeChallengeCard(
                practiceProblem = practiceProblem,
                isHindi = isHindi,
                onLoadPracticeProblem = onLoadPracticeProblem
            )
        }

        // Compact Footer Actions (Export row expands on demand + New Problem CTA)
        SolutionFooterActions(
            solution = displaySolution,
            isHindi = isHindi,
            showExportOptions = showExportOptions,
            onSolveAnother = onSolveAnother
        )
    }
}

// Public compatibility wrappers preserving existing package imports across the codebase

@Composable
fun StepItemCard(
    step: SolutionStep,
    isHindi: Boolean
) = StepItemCardView(step = step, isHindi = isHindi)

@Composable
fun CommonMistakesCard(
    mistakes: String?,
    proTip: String?,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) = CommonMistakesAndTipsCard(
    mistakes = mistakes,
    proTip = proTip,
    isHindi = isHindi,
    modifier = modifier
)

fun buildFullSolutionCopyText(solution: MathSolution, isHindi: Boolean): String =
    buildSolutionCopyText(solution = solution, isHindi = isHindi)

@Composable
fun GptStyleSolutionView(
    solution: MathSolution,
    isHindi: Boolean = true,
    isSpeaking: Boolean = false,
    onToggleAudio: () -> Unit = {}
) = TutorFluidStepsCard(
    solution = solution,
    isHindi = isHindi,
    isSpeaking = isSpeaking,
    onToggleAudio = onToggleAudio
)
