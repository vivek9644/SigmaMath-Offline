package com.sigmamath.solver.ui.components.solution

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sigmamath.solver.data.engine.PracticeProblem
import com.sigmamath.solver.data.model.AlternativeMethod
import com.sigmamath.solver.ui.components.PrettyMathText

/**
 * Clean progressive-disclosure Action Pill Bar positioned right below the core solution.
 * Keeps secondary tools (Audio Tutor, Alternative Methods, 2D Graph, Verification/Tips,
 * Similar Practice, PDF/Copy) 1 tap away without overwhelming the student on first glance.
 */
@Composable
fun SolutionActionPillBar(
    isHindi: Boolean,
    isAudioActive: Boolean,
    hasAlternativeMethods: Boolean,
    showAlternativeMethods: Boolean,
    hasGraphData: Boolean,
    showGraphPanel: Boolean,
    hasTipsOrVerification: Boolean,
    showTipsPanel: Boolean,
    hasPracticeProblem: Boolean,
    showExportOptions: Boolean,
    onToggleAudio: () -> Unit,
    onToggleAlternativeMethods: () -> Unit,
    onToggleGraphPanel: () -> Unit,
    onToggleTipsPanel: () -> Unit,
    onPracticeSimilar: () -> Unit,
    onToggleExportOptions: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("solution_action_pill_bar"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. Audio Tutor Pill
        FilterChip(
            selected = isAudioActive,
            onClick = onToggleAudio,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("pill_action_audio_tutor"),
            leadingIcon = {
                Icon(
                    imageVector = if (isAudioActive) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            label = {
                Text(
                    text = if (isHindi) "ऑडियो ट्यूटर" else "Audio Tutor",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
            },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        )

        // 2. Alternative Methods Pill (only when available)
        if (hasAlternativeMethods) {
            FilterChip(
                selected = showAlternativeMethods,
                onClick = onToggleAlternativeMethods,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("pill_action_alt_methods"),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.AltRoute,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                label = {
                    Text(
                        text = if (isHindi) "अन्य विधि" else "Other Methods",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                }
            )
        }

        // 3. 2D Graph Pill (only when graph data is available)
        if (hasGraphData) {
            FilterChip(
                selected = showGraphPanel,
                onClick = onToggleGraphPanel,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("pill_action_graph"),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.AutoGraph,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                label = {
                    Text(
                        text = if (isHindi) "2D ग्राफ़" else "2D Graph",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                }
            )
        }

        // 4. Similar Practice Pill
        FilterChip(
            selected = hasPracticeProblem,
            onClick = onPracticeSimilar,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("btn_practice_similar"),
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Psychology,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            label = {
                Text(
                    text = if (isHindi) "समान प्रश्न" else "Practice Similar",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
            }
        )

        // 5. Verification & Exam Tips Pill (only when available)
        if (hasTipsOrVerification) {
            FilterChip(
                selected = showTipsPanel,
                onClick = onToggleTipsPanel,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("pill_action_tips_verify"),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                label = {
                    Text(
                        text = if (isHindi) "सत्यापन व टिप्स" else "Verify & Tips",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                }
            )
        }

        // 6. PDF / Copy / Share Pill
        FilterChip(
            selected = showExportOptions,
            onClick = onToggleExportOptions,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("pill_action_export"),
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            label = {
                Text(
                    text = if (isHindi) "PDF / कॉपी" else "PDF / Copy",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
            }
        )
    }
}

@Composable
fun AlternativeMethodsStrip(
    alternativeMethods: List<AlternativeMethod>,
    selectedMethodIndex: Int,
    isHindi: Boolean,
    onSelectMethod: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = if (isHindi) "हल करने की वैकल्पिक विधियाँ:" else "Alternative Solving Methods:",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedMethodIndex == 0,
                    onClick = { onSelectMethod(0) },
                    modifier = Modifier.heightIn(min = 48.dp),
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
                alternativeMethods.forEachIndexed { idx, alt ->
                    val isSelected = selectedMethodIndex == idx + 1
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectMethod(idx + 1) },
                        modifier = Modifier.heightIn(min = 48.dp),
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

@Composable
fun PracticeChallengeCard(
    practiceProblem: PracticeProblem,
    isHindi: Boolean,
    onLoadPracticeProblem: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
        ),
        modifier = modifier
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
                        text = if (isHindi) "अभ्यास प्रश्न" else "Practice Challenge",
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
                    .heightIn(min = 48.dp)
                    .testTag("btn_load_practice_problem"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isHindi) "यह प्रश्न इनपुट में लोड करें और हल करें" else "Load & Solve This Problem",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
