package com.sigmamath.solver.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sigmamath.solver.data.model.MathSolution

/**
 * Interactive Guided Step-by-Step Practice Mode ("खुद हल करें"):
 * Hides upcoming steps and the final answer initially so students can think through
 * each step on paper and reveal hints one step at a time.
 */
@Composable
fun GuidedPracticeSolutionView(
    solution: MathSolution,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    val totalSteps = solution.steps.size
    val initialRevealedCount = if (totalSteps > 1) 1 else 0
    var revealedStepCount by remember(solution.problem, solution.finalAnswer, totalSteps) {
        mutableIntStateOf(initialRevealedCount)
    }
    var isAnswerRevealed by remember(solution.problem, solution.finalAnswer) {
        mutableStateOf(false)
    }

    val allStepsRevealed = revealedStepCount >= totalSteps
    val progress = if (totalSteps == 0) {
        if (isAnswerRevealed) 1f else 0f
    } else {
        ((revealedStepCount + if (isAnswerRevealed) 1 else 0).toFloat() / (totalSteps + 1).toFloat())
            .coerceIn(0f, 1f)
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("guided_practice_solution_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Psychology,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = if (isHindi) "गाइडेड अभ्यास मोड (खुद हल करें)" else "Guided Practice Mode",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isHindi)
                                "पहले कॉपी में सोचें, फिर एक-एक चरण हिंट खोलें"
                            else
                                "Try on paper first, then reveal hints step by step",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (revealedStepCount > initialRevealedCount || isAnswerRevealed) {
                    IconButton(
                        onClick = {
                            revealedStepCount = initialRevealedCount
                            isAnswerRevealed = false
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("guided_reset_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Replay,
                            contentDescription = if (isHindi) "फिर से छुपाएँ" else "Reset Hints",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Progress Bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isHindi) "खोले गए चरण: $revealedStepCount / $totalSteps"
                        else "Revealed Steps: $revealedStepCount / $totalSteps",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Text(
                        text = if (isAnswerRevealed) {
                            if (isHindi) "उत्तर खुला ✓" else "Answer Revealed ✓"
                        } else {
                            if (isHindi) "उत्तर छुपा हुआ" else "Answer Hidden"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = MaterialTheme.colorScheme.tertiary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            // Problem Statement
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = if (isHindi) "प्रश्न:" else "Problem:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    PrettyMathText(
                        expression = solution.problem,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        textColor = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Revealed Steps List
            solution.steps.take(revealedStepCount).forEachIndexed { idx, step ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("guided_revealed_step_${idx + 1}")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${idx + 1}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = step.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (step.explanation.isNotBlank()) {
                            Text(
                                text = sanitizeDisplayText(step.explanation),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 18.sp
                            )
                        }
                        if (step.expression.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(modifier = Modifier.padding(10.dp)) {
                                    PrettyMathText(
                                        expression = step.expression,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        textColor = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Reveal Next Step CTA (while steps remain hidden)
            if (!allStepsRevealed) {
                Button(
                    onClick = { revealedStepCount = (revealedStepCount + 1).coerceAtMost(totalSteps) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("guided_reveal_next_step_btn")
                ) {
                    Icon(Icons.Default.Lightbulb, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isHindi)
                            "अगला हिंट दिखाएँ (चरण ${revealedStepCount + 1}/$totalSteps)"
                        else
                            "Reveal Next Hint (Step ${revealedStepCount + 1}/$totalSteps)",
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            // Final Answer Lock / Reveal Box
            AnimatedVisibility(
                visible = isAnswerRevealed,
                enter = fadeIn() + expandVertically()
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("guided_revealed_answer_box")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = if (isHindi) "सत्यापित अंतिम उत्तर" else "Verified Final Answer",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(6.dp))
                        PrettyMathText(
                            expression = solution.finalAnswer,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textColor = MaterialTheme.colorScheme.primary,
                            useKaTeXIfComplex = true
                        )
                    }
                }
            }

            if (!isAnswerRevealed) {
                OutlinedButton(
                    onClick = {
                        revealedStepCount = totalSteps
                        isAnswerRevealed = true
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("guided_reveal_answer_btn")
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (allStepsRevealed) {
                            if (isHindi) "अंतिम उत्तर सत्यापित करें" else "Check Final Answer"
                        } else {
                            if (isHindi) "सभी चरण व अंतिम उत्तर देखें" else "Reveal All Steps & Answer"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
