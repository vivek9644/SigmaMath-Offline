package com.sigmamath.solver.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sigmamath.solver.data.model.SolverUiState

@Composable
fun SolvingProgressCard(
    state: SolverUiState.Solving,
    isHindi: Boolean
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))

            val hasCustomNotice = (isHindi && state.statusMessageHi != null) || (!isHindi && state.statusMessage != null)

            if (hasCustomNotice) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.padding(bottom = 10.dp)
                ) {
                    Text(
                        text = if (isHindi) "ऑन-डिवाइस स्मार्ट इंजन" else "On-Device Smart Engine",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = if (isHindi) state.statusMessageHi ?: "" else state.statusMessage ?: "",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 22.sp
                )
            } else {
                Text(
                    text = if (isHindi) "समीकरण का विश्लेषण हो रहा है..." else "Solving & Analyzing Problem...",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isHindi) "ऑफ़लाइन चरणबद्ध व्याख्या तैयार की जा रही है" else "Generating offline step-by-step breakdown & verification",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private data class SmartStarterSample(
    val titleHi: String,
    val titleEn: String,
    val exprHi: String,
    val exprEn: String
)

/**
 * Compact, categorized interactive starter deck shown on Idle so students can explore
 * Algebra, Calculus, Matrices/Systems, and Bilingual Word Problems in one tap.
 */
@Composable
fun SmartStarterDeckCard(
    isHindi: Boolean,
    onSelectExample: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val categories = remember(isHindi) {
        listOf(
            if (isHindi) "बीजगणित" else "Algebra",
            if (isHindi) "कलन" else "Calculus",
            if (isHindi) "आव्यूह" else "Matrices",
            if (isHindi) "इबारती प्रश्न" else "Word Problems"
        )
    }

    val samplesByTab = remember {
        listOf(
            // 0: Algebra & Fractions
            listOf(
                SmartStarterSample("भिन्नात्मक समीकरण", "Fraction Linear Eq", "x/2 + 3 = 5", "x/2 + 3 = 5"),
                SmartStarterSample("द्विघात विस्तार", "Expanded Quadratic", "(x + 1)^2 = 4", "(x + 1)^2 = 4"),
                SmartStarterSample("लघुगणक समीकरण", "Log Equation", "log2(x - 3) = 4", "log2(x - 3) = 4"),
                SmartStarterSample("3-गुणनखंड विस्तार", "3-Factor Poly", "(x + 1)(x + 2)(x + 3)", "(x + 1)(x + 2)(x + 3)"),
                SmartStarterSample("बहु-पद भिन्न", "Multi-Term Fractions", "1/2 + 1/3 + 1/4", "1/2 + 1/3 + 1/4")
            ),
            // 1: Calculus
            listOf(
                SmartStarterSample("भागफल नियम अवकलन", "Quotient Rule", "d/dx(x / (x + 1))", "d/dx(x / (x + 1))"),
                SmartStarterSample("खंडशः समाकलन", "Integration by Parts", "∫ (x*e^x) dx", "∫ (x*e^x) dx"),
                SmartStarterSample("त्रिकोणमितीय घात", "Trig Power Integral", "∫ sin^2(x) dx", "∫ sin^2(x) dx"),
                SmartStarterSample("प्रतिस्थापन समाकलन", "u-Substitution", "∫ (2x/(x^2+1)) dx", "∫ (2x/(x^2+1)) dx"),
                SmartStarterSample("लघुगणक समाकलन", "Integral of ln(x)", "∫ ln(x) dx", "∫ ln(x) dx")
            ),
            // 2: Matrices & 3x3 Systems
            listOf(
                SmartStarterSample("3×3 सारणिक", "3×3 Determinant", "det([1,2,3; 0,4,5; 1,0,6])", "det([1,2,3; 0,4,5; 1,0,6])"),
                SmartStarterSample("आव्यूह अनुरेख (Trace)", "Matrix Trace", "trace([4, 2, 1; 0, 5, 3; 2, 1, 6])", "trace([4, 2, 1; 0, 5, 3; 2, 1, 6])"),
                SmartStarterSample("3×3 व्युत्क्रम", "3×3 Inverse", "inv([1,2,3; 0,1,4; 5,6,0])", "inv([1,2,3; 0,1,4; 5,6,0])"),
                SmartStarterSample("3-चर रैखिक निकाय", "3×3 Linear System", "x+y+z=6; 2x-y+z=3; x+2y-z=2", "x+y+z=6; 2x-y+z=3; x+2y-z=2")
            ),
            // 3: Word Problems (Hindi & English)
            listOf(
                SmartStarterSample(
                    "नाव और धारा", "Boat & Stream",
                    "शांत जल में नाव की चाल 10 km/h और धारा की चाल 2 km/h है। 24 किमी प्रतिकूल जाने में कितना समय लगेगा?",
                    "Boat speed in still water is 10 km/h and stream speed is 2 km/h. Find time for 24 km upstream."
                ),
                SmartStarterSample(
                    "क्षेत्रमिति (बेलन)", "Mensuration (Cylinder)",
                    "एक बेलन की त्रिज्या 7 सेमी और ऊँचाई 10 सेमी है, आयतन ज्ञात करें",
                    "Find volume of a cylinder with radius 7 and height 10"
                ),
                SmartStarterSample(
                    "प्रायिकता (गेंदें)", "Probability (Balls)",
                    "एक थैले में 4 लाल और 6 नीली गेंदें हैं। लाल गेंद निकलने की प्रायिकता क्या होगी?",
                    "A bag has 4 red and 6 blue balls. What is the probability of drawing a red ball?"
                ),
                SmartStarterSample(
                    "मिश्रण और पृथ्थीकरण", "Mixture & Alligation",
                    "60 लीटर दूध और पानी के मिश्रण में अनुपात 2:1 है, कितना पानी मिलाएँ कि अनुपात 1:2 हो जाए?",
                    "In a 60 liter milk and water mixture of ratio 2:1, how much water to add for ratio 1:2?"
                )
            )
        )
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .testTag("smart_starter_deck_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isHindi) "त्वरित अभ्यास उदाहरण (1-टैप हल)" else "Smart Starter Examples (1-Tap Solve)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEachIndexed { idx, label ->
                    val selected = selectedTab == idx
                    FilterChip(
                        selected = selected,
                        onClick = { selectedTab = idx },
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("starter_tab_$idx")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val activeSamples = samplesByTab[selectedTab]
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                activeSamples.forEachIndexed { idx, item ->
                    val prompt = if (isHindi) item.exprHi else item.exprEn
                    Surface(
                        onClick = { onSelectExample(prompt) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("starter_sample_${selectedTab}_$idx")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isHindi) item.titleHi else item.titleEn,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                if (selectedTab == 3) {
                                    Text(
                                        text = prompt,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 6
                                    )
                                } else {
                                    PrettyMathText(
                                        expression = prompt,
                                        fontSize = 13.sp,
                                        textColor = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = if (isHindi) "हल करें" else "Solve example",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SolverErrorCard(
    state: SolverUiState.Error,
    isHindi: Boolean,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onTryExample: ((String) -> Unit)? = null
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    Icons.Default.ErrorOutline,
                    contentDescription = if (isHindi) "त्रुटि" else "Error",
                    tint = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isHindi) "त्रुटि" else "Error",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Spacer(modifier = Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = state.errorCode,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isHindi) state.messageHi else state.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )

            if (onTryExample != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (isHindi) "मानक उदाहरण आज़माएँ:" else "Try a valid format:",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("x/2 + 3 = 5", "log(x) = 2", "det([1,2,3;0,4,5;1,0,6])").forEach { ex ->
                        SuggestionChip(
                            onClick = { onTryExample(ex) },
                            label = {
                                Text(
                                    text = ex,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                            modifier = Modifier.testTag("error_try_$ex")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state.isRetryable) {
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("error_retry_button")
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isHindi) "पुनः प्रयास करें" else "Retry")
                    }
                } else {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("error_dismiss_button")
                    ) {
                        Text(if (isHindi) "हटाएँ" else "Dismiss")
                    }
                }
            }
        }
    }
}
