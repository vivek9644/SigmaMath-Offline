package com.sigmamath.solver.ui.components.solution

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.ui.components.PrettyMathText

/**
 * Clean, high-impact Answer Hero Card used at the top of Step Cards mode.
 * All icon buttons enforce minimum 48dp touch targets while keeping icons crisp at 18–20dp.
 */
@Composable
fun AnswerHeroCard(
    solution: MathSolution,
    activeMethodName: String,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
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
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        val displayCategory = if (isHindi) {
                            val lower = solution.category.lowercase()
                            when {
                                lower.contains("linear system") -> "युग्म समीकरण"
                                lower.contains("word problem") -> "इबारती प्रश्न"
                                lower.contains("matrix") || lower.contains("matrices") -> "आव्यूह"
                                lower.contains("log") -> "लघुगणक"
                                lower.contains("fraction") -> "भिन्न"
                                lower.contains("combinat") -> "क्रमचय-संचय"
                                lower.contains("stat") -> "सांख्यिकी"
                                lower.contains("probab") -> "प्रायिकता"
                                lower.contains("number theory") -> "संख्या सिद्धांत"
                                lower.contains("inequal") -> "असमिकाएँ"
                                lower.contains("percent") -> "प्रतिशत"
                                lower.contains("quadratic") -> "द्विघात समीकरण"
                                lower.contains("polynomial") -> "बहुपद"
                                lower.contains("algebra") -> "बीजगणित"
                                lower.contains("calculus") || lower.contains("derivative") || lower.contains("integral") || lower.contains("limit") -> "कलन"
                                lower.contains("trig") -> "त्रिकोणमिति"
                                lower.contains("geom") -> "ज्यामिति"
                                lower.contains("arithmetic") -> "अंकगणित"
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

                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                Icons.Default.Bolt,
                                contentDescription = if (isHindi) "100% ऑफ़लाइन" else "100% Offline",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = if (isHindi) "ऑफ़लाइन" else "Offline",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                IconButton(
                    onClick = { copyFullSolutionWithToast(context, solution, isHindi) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("copy_answer_button")
                ) {
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = if (isHindi) "संपूर्ण हल कॉपी करें" else "Copy Full Solution",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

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
                                text = if (isHindi) "मुख्य अवधारणा:" else "Core Concept:",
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

            // Prominent Final Answer Banner
            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isHindi) "अंतिम उत्तर" else "Final Answer",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        PrettyMathText(
                            expression = solution.finalAnswer,
                            fontSize = 21.sp,
                            textColor = MaterialTheme.colorScheme.primary,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.ExtraBold,
                            useKaTeXIfComplex = true
                        )
                    }
                    IconButton(
                        onClick = { copyFinalAnswerWithToast(context, solution, isHindi) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("copy_final_answer_only_btn")
                    ) {
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = if (isHindi) "अंतिम उत्तर कॉपी करें" else "Copy Final Answer",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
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
}
