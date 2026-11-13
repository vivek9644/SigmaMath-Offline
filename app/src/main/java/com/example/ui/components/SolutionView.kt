package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeMute
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.MathSolution
import com.example.domain.model.MathStep
import com.example.ui.theme.*

@Composable
fun SolutionView(
    solution: MathSolution,
    isHindi: Boolean,
    isSpeaking: Boolean,
    onSpeakClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    isFavorite: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showAlternateMethod by remember { mutableStateOf(false) }
    var showGraph by remember { mutableStateOf(true) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("solution_view_container")
    ) {
        // 1. Final Answer Hero Card
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurface),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, NeonCyan, RoundedCornerShape(20.dp))
                .testTag("solution_hero_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Category & Performance Latency Badge
                    Surface(
                        color = DarkSurfaceVariant,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "⚡ ${solution.executionTimeMs}ms • 100% Offline",
                                color = NeonCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Action buttons: Speak, Copy, Favorite
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        // TTS Audio Tutor Button
                        IconButton(
                            onClick = onSpeakClick,
                            modifier = Modifier
                                .size(36.dp)
                                .background(
                                    if (isSpeaking) NeonEmerald else DarkSurfaceVariant,
                                    CircleShape
                                )
                                .testTag("btn_audio_tutor")
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeMute,
                                contentDescription = "Audio Tutor",
                                tint = if (isSpeaking) DarkBackground else NeonCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Copy Button
                        IconButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = ClipData.newPlainText("Math Solution", "${solution.equation} = ${solution.finalAnswer}")
                                clipboard.setPrimaryClip(clip)
                                Toast.makeText(context, if (isHindi) "उत्तर कॉपी किया गया!" else "Answer copied to clipboard!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .size(36.dp)
                                .background(DarkSurfaceVariant, CircleShape)
                                .testTag("btn_copy_solution")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy Solution",
                                tint = TextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Bookmark / Favorite Button
                        IconButton(
                            onClick = onFavoriteClick,
                            modifier = Modifier
                                .size(36.dp)
                                .background(DarkSurfaceVariant, CircleShape)
                                .testTag("btn_favorite_solution")
                        ) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Bookmark",
                                tint = if (isFavorite) NeonRose else TextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = if (isHindi) "समीकरण (Equation)" else "Equation",
                    color = TextMuted,
                    fontSize = 12.sp
                )
                Text(
                    text = solution.equation,
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = if (isHindi) "अंतिम उत्तर (Final Result)" else "Final Result",
                    color = NeonEmerald,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = solution.finalAnswer,
                    color = NeonCyan,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.testTag("solution_final_answer_text")
                )

                // Verification Badge (LHS = RHS)
                if (solution.verificationProof != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        color = Color(0x1A10B981),
                        shape = RoundedCornerShape(10.dp),
                        border = CardDefaults.outlinedCardBorder()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = NeonEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = solution.verificationProof,
                                color = NeonEmerald,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // 2. Interactive 2D Graph (if problem is graphable)
        if (solution.canGraph && solution.graphExpression != null) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp)
                    .border(1.dp, DarkSurfaceVariant, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showGraph = !showGraph },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "📈 2D Function Visualizer",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isHindi) "(ग्राफ आलेखन)" else "(Cartesian Plot)",
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                        }

                        Icon(
                            imageVector = if (showGraph) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = NeonCyan
                        )
                    }

                    AnimatedVisibility(visible = showGraph) {
                        Column {
                            Spacer(modifier = Modifier.height(10.dp))
                            GraphCanvas(
                                expression = solution.graphExpression,
                                roots = solution.roots
                            )
                        }
                    }
                }
            }
        }

        // 3. Step-by-Step Breakdown Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isHindi) "चरण-दर-चरण समाधान (${solution.steps.size} चरण)" else "Step-by-Step Solution (${solution.steps.size} Steps)",
                color = TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )

            // Category tag
            Surface(
                color = KeypadSpecialBg,
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = solution.category,
                    color = ElectricIndigo,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Steps cards
        solution.steps.forEach { step ->
            StepCard(step = step, isHindi = isHindi)
            Spacer(modifier = Modifier.height(10.dp))
        }

        // 4. Secondary Alternative Method (Expandable Card)
        if (solution.alternateSteps.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ElectricIndigo, RoundedCornerShape(16.dp))
                    .testTag("alternate_method_card")
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAlternateMethod = !showAlternateMethod },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "🔄 Alternate Method: ",
                                    color = ElectricIndigo,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = if (isHindi) (solution.alternateMethodNameHi ?: "वैकल्पिक विधि") else (solution.alternateMethodNameEn ?: "Alternative Method"),
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = if (isHindi) "दूसरी गणितीय तकनीक से सत्यापन" else "Verification using secondary mathematical approach",
                                color = TextMuted,
                                fontSize = 11.sp
                            )
                        }

                        Icon(
                            imageVector = if (showAlternateMethod) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = ElectricIndigo
                        )
                    }

                    AnimatedVisibility(visible = showAlternateMethod) {
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            solution.alternateSteps.forEach { step ->
                                StepCard(step = step, isHindi = isHindi)
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepCard(
    step: MathStep,
    isHindi: Boolean
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, DarkSurfaceVariant, RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            // Step Number Badge
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(NeonCyanGlow),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${step.stepNumber}",
                    color = NeonCyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                // Title
                Text(
                    text = if (isHindi) step.titleHi else step.titleEn,
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )

                // Detail
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isHindi) step.detailHi else step.detailEn,
                    color = TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )

                // Math Expression
                if (step.expression != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        color = DarkBackground,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = step.expression,
                            color = NeonCyan,
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                // Formula reference
                val formula = if (isHindi) (step.formulaHi ?: step.formulaEn) else step.formulaEn
                if (formula != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "📐 $formula",
                        color = ElectricIndigo,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
