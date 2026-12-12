package com.sigmamath.solver.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.CameraEnhance
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sigmamath.solver.lens.FloatingGraphEngine

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScanSourceBottomSheet(
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onCameraScan: () -> Unit,
    onGalleryPick: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (isHindi) "प्रश्न स्कैन करने का तरीका चुनें" else "Choose Scan Method",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            SolverToolRow(
                icon = Icons.Default.CameraEnhance,
                title = if (isHindi) "लाइव कैमरा स्कैन" else "Live Camera Scan",
                subtitle = if (isHindi) "कॉपी या किताब के प्रश्न पर कैमरा रखें" else "Point camera at a printed or written problem",
                testTag = "sheet_btn_camera_scan",
                onClick = onCameraScan
            )
            SolverToolRow(
                icon = Icons.Default.PhotoLibrary,
                title = if (isHindi) "गैलरी से फ़ोटो चुनें" else "Pick Photo from Gallery",
                subtitle = if (isHindi) "बिना स्टोरेज अनुमति के सुरक्षित फ़ोटो क्रॉप व स्कैन" else "Zero-permission photo picker with crop & rotate",
                testTag = "btn_gallery_picker_solver",
                onClick = onGalleryPick
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SolverToolsBottomSheet(
    isHindi: Boolean,
    isProMode: Boolean,
    onDismiss: () -> Unit,
    onOpenGraph: () -> Unit,
    onOpenUnitConverter: () -> Unit,
    onOpenMatrixBuilder: () -> Unit,
    onOpenFractionBuilder: () -> Unit,
    onToggleProMode: (Boolean) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (isHindi) "गणित टूल्स (Math Tools)" else "Math Tools",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            SolverToolRow(
                icon = Icons.Default.AutoGraph,
                title = if (isHindi) "2D ग्राफ़ एक्सप्लोरर" else "2D Graph Explorer",
                subtitle = if (isHindi) "दो वक्र तुलना, प्रतिच्छेदन बिंदु व निश्चित समाकलन क्षेत्रफल" else "Compare 2 curves, find intersections & shaded integral area",
                testTag = "quick_chip_graph_2d_3d",
                onClick = onOpenGraph
            )
            SolverToolRow(
                icon = Icons.Default.Straighten,
                title = if (isHindi) "इकाई व स्थिरांक कन्वर्टर" else "Units & Scientific Constants",
                subtitle = if (isHindi) "लंबाई, तापमान, कोण, π, e, गुरुत्व स्थिरांक" else "Length, temperature, angles & constants (π, e, g, c)",
                testTag = "quick_chip_unit_converter",
                onClick = onOpenUnitConverter
            )
            SolverToolRow(
                icon = Icons.Default.GridOn,
                title = if (isHindi) "आव्यूह (Matrix) बिल्डर" else "Visual Matrix Builder",
                subtitle = if (isHindi) "2×2 और 3×3 सारणिक (det), व्युत्क्रम (inv) व ट्रेस (trace) आसानी से बनाएँ" else "Build 2×2 or 3×3 determinant, inverse & trace easily",
                testTag = "tool_matrix_builder",
                onClick = onOpenMatrixBuilder
            )
            SolverToolRow(
                icon = Icons.Default.Functions,
                title = if (isHindi) "भिन्न (Fraction) बिल्डर" else "Visual Fraction Builder",
                subtitle = if (isHindi) "मिश्रित व बीजगणितीय भिन्न बिना कोष्ठक गलती के लिखें" else "Build simple, mixed, or algebraic fractions cleanly",
                testTag = "tool_fraction_builder",
                onClick = onOpenFractionBuilder
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // Simple (Student) vs Pro (College) Mode Toggle
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isHindi) "प्रो (कॉलेज) मोड" else "Pro (College) Mode",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isHindi) {
                                "चालू करने पर कलन, आव्यूह व लघुगणक के उन्नत उदाहरण दिखेंगे"
                            } else {
                                "Highlights calculus, matrices & advanced college presets"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = isProMode,
                        onCheckedChange = onToggleProMode,
                        modifier = Modifier.testTag("switch_pro_mode_tools")
                    )
                }
            }
        }
    }
}

@Composable
internal fun SolverGraphExplorerDialog(
    initialGraphExpr: String,
    isHindi: Boolean,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.82f)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.AutoGraph,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isHindi) "इंटरैक्टिव 2D ग्राफ़ एक्सप्लोरर" else "Interactive 2D Graph Explorer",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("btn_close_solver_graph_dialog")
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = if (isHindi) "बंद करें" else "Close"
                        )
                    }
                }
                HorizontalDivider()
                FloatingGraphEngine(
                    initialFunction = initialGraphExpr,
                    isHindi = isHindi,
                    darkSurfaceStyle = false,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }
        }
    }
}

@Composable
internal fun SolverToolRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
