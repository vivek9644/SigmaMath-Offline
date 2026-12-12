package com.sigmamath.solver.lens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.ui.components.sanitizeDisplayText
import com.sigmamath.solver.ui.theme.OverlayEmerald
import com.sigmamath.solver.ui.theme.OverlayEmeraldMint
import com.sigmamath.solver.ui.theme.OverlayEmeraldSurface

@Composable
internal fun MathSolutionSurface(
    solution: MathSolution,
    currentEquation: String,
    isHindi: Boolean,
    areStepsExpanded: Boolean,
    copySuccess: Boolean,
    isTtsSpeaking: Boolean,
    onToggleSteps: () -> Unit,
    onCopyAnswer: () -> Unit,
    onEditEquation: () -> Unit = {},
    onTtsToggle: () -> Unit,
    onCopyFull: () -> Unit,
    onRefresh: () -> Unit,
    onOpenGraph: () -> Unit,
    onOpenInMainApp: () -> Unit = {}
) {
    val isOfflineLimited = SmartMathEngine.isOfflineLimited(solution)
    val cs = MaterialTheme.colorScheme

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Clean Status Header Banner (Zero duplicate controls — actions live in the unified bar below)
        item {
            val shortCategory = solution.category.substringBefore("(").trim()
            Surface(
                color = cs.primaryContainer.copy(alpha = 0.72f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = cs.primary,
                            modifier = Modifier.size(22.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "Σ",
                                    color = cs.onPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isHindi) "100% ऑफ़लाइन त्वरित हल" else "100% Offline Instant Solution",
                            color = cs.onPrimaryContainer,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (shortCategory.isNotBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = cs.surface.copy(alpha = 0.75f),
                            border = BorderStroke(0.8.dp, cs.primary.copy(alpha = 0.3f))
                        ) {
                            Text(
                                text = shortCategory,
                                color = cs.primary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }

        // Detected Equation Card (1-Tap Editable for any valid or OCR-detected equation)
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerHigh),
                border = BorderStroke(1.dp, cs.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onEditEquation)
                    .testTag("floating_detected_equation_card")
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isHindi) "पहचाना गया समीकरण" else "DETECTED EQUATION",
                            color = cs.primary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = cs.primaryContainer.copy(alpha = 0.85f),
                            border = BorderStroke(0.8.dp, cs.primary.copy(alpha = 0.45f)),
                            modifier = Modifier.testTag("floating_detected_eq_edit_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (isHindi) "संपादित करें" else "Edit",
                                    color = cs.onPrimaryContainer,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = EquationNormalizer.toReadableMath(currentEquation.ifBlank { solution.problem }),
                        color = cs.onSurface,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Prominent Final Answer Card with safe 1-Tap Copy (48dp touch height)
        item {
            if (isOfflineLimited) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = cs.errorContainer.copy(alpha = 0.55f)),
                    border = BorderStroke(1.dp, cs.error.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = cs.error,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (isHindi) "सीधा हल नहीं मिल सका" else "COULD NOT SOLVE DIRECTLY",
                                    color = cs.onErrorContainer,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = if (isHindi) "समीकरण की जांच या संपादन करें (उदा. 2x+5=15)" else "Check or edit equation syntax (e.g. 2x+5=15)",
                                color = cs.onErrorContainer,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        Spacer(Modifier.width(8.dp))

                        FilledTonalButton(
                            onClick = onEditEquation,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("floating_solution_edit_btn"),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = cs.error,
                                contentColor = cs.onError
                            )
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isHindi) "संपादित करें" else "Edit", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = OverlayEmeraldSurface),
                    border = BorderStroke(1.dp, OverlayEmerald),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "अंतिम उत्तर" else "FINAL ANSWER",
                                color = OverlayEmeraldMint,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = solution.finalAnswer,
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        FilledTonalButton(
                            onClick = onCopyAnswer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("floating_solution_copy_answer_btn"),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = OverlayEmerald,
                                contentColor = Color.Black
                            )
                        ) {
                            Icon(
                                if (copySuccess) Icons.Default.Check else Icons.Default.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (copySuccess) {
                                    if (isHindi) "कॉपी हुआ" else "Copied"
                                } else {
                                    if (isHindi) "1-टैप कॉपी" else "1-Tap Copy"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Formula used badge
        solution.formulaUsed?.let { formula ->
            if (formula.isNotBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = cs.surfaceContainerHigh,
                        border = BorderStroke(1.dp, cs.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Functions,
                                contentDescription = null,
                                tint = cs.tertiary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${if (isHindi) "प्रयुक्त सूत्र: " else "Formula: "}$formula",
                                color = cs.onSurface,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }

        // Collapsible Step-by-Step Breakdown
        if (solution.steps.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerHigh),
                    border = BorderStroke(1.dp, cs.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(onClick = onToggleSteps),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) "चरण-दर-चरण समाधान (${solution.steps.size})" else "Step-by-Step Breakdown (${solution.steps.size})",
                                color = cs.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                if (areStepsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (isHindi) "स्टेप्स खोलें या बंद करें" else "Toggle steps",
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        AnimatedVisibility(visible = areStepsExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                solution.steps.forEach { step ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = cs.surface,
                                        border = BorderStroke(0.5.dp, cs.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Text(
                                                text = "${step.stepNumber}. ${step.title}",
                                                color = cs.primary,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = sanitizeDisplayText(step.explanation),
                                                color = cs.onSurface,
                                                fontSize = 11.5.sp
                                            )
                                            if (step.expression.isNotBlank() && step.expression != step.title) {
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = step.expression,
                                                    color = cs.secondary,
                                                    fontSize = 10.5.sp,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Unified Single-Source Action Toolbar (48dp touch targets, labeled, zero duplicates)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FloatingSolutionActionTile(
                    icon = if (isTtsSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                    label = if (isTtsSpeaking) (if (isHindi) "रोकें" else "Stop") else (if (isHindi) "सुनें" else "Listen"),
                    containerColor = if (isTtsSpeaking) cs.errorContainer else cs.secondaryContainer,
                    contentColor = if (isTtsSpeaking) cs.onErrorContainer else cs.onSecondaryContainer,
                    onClick = onTtsToggle,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("floating_action_tts")
                )

                FloatingSolutionActionTile(
                    icon = Icons.Default.ContentCopy,
                    label = if (isHindi) "पूरा कॉपी" else "Copy All",
                    containerColor = cs.secondaryContainer,
                    contentColor = cs.onSecondaryContainer,
                    onClick = onCopyFull,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("floating_action_copy")
                )

                FloatingSolutionActionTile(
                    icon = Icons.AutoMirrored.Filled.ShowChart,
                    label = if (isHindi) "ग्राफ़" else "Graph",
                    containerColor = cs.primaryContainer,
                    contentColor = cs.onPrimaryContainer,
                    onClick = onOpenGraph,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("floating_action_graph")
                )

                FloatingSolutionActionTile(
                    icon = Icons.Default.Edit,
                    label = if (isHindi) "संपादित करें" else "Edit",
                    containerColor = cs.primary,
                    contentColor = cs.onPrimary,
                    onClick = onEditEquation,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("floating_action_edit")
                )
            }
        }

        item {
            OutlinedButton(
                onClick = onOpenInMainApp,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("floating_open_full_solution_btn")
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isHindi) "मुख्य ऐप में पूरा हल व ग्राफ़ देखें" else "Open Full Solution & Graph in App",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun FloatingSolutionActionTile(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun GraphSurface(
    equation: String,
    isHindi: Boolean,
    onClose: () -> Unit,
    onOpenFullGraphInApp: () -> Unit = {}
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(320.dp)
            .padding(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isHindi) "2D ग्राफ़ प्रीव्यू ($equation)" else "2D Graph Preview ($equation)",
                color = cs.primary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(
                onClick = onClose,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(if (isHindi) "वापस" else "Back", fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(cs.surfaceContainerLowest)
                .border(1.dp, cs.outlineVariant, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            FloatingGraphEngine(
                initialFunction = equation.ifBlank { "x^2 - 4" },
                isHindi = isHindi,
                compactMode = true,
                onOpenFullGraph = onOpenFullGraphInApp,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
internal fun LoadingSurface(isHindi: Boolean) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                color = cs.primary,
                strokeWidth = 3.dp,
                modifier = Modifier.size(36.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (isHindi) "ऑफ़लाइन गणना हो रही है..." else "Solving locally...",
                color = cs.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
