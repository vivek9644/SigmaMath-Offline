package com.sigmamath.solver.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sigmamath.solver.ui.theme.AmberWarning
import com.sigmamath.solver.ui.theme.EmeraldSuccess

/**
 * Interactive 4-step Visual Setup Walkthrough for Floating Smart Lens.
 * Can be launched from both SmartLensScreen and SettingsScreen.
 */
@Composable
fun SmartLensWalkthroughDialog(
    isHindi: Boolean,
    hasOverlay: Boolean,
    hasAccessibility: Boolean,
    onOpenOverlaySettings: () -> Unit,
    onOpenAccessibilityAction: () -> Unit,
    onDismiss: () -> Unit
) {
    var currentStep by remember { mutableIntStateOf(0) }
    val totalSteps = 4

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 460.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
                .testTag("smart_lens_walkthrough_dialog")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isHindi) "स्मार्ट लेंस सेटअप गाइड" else "Smart Lens Visual Guide",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    ) {
                        Text(
                            text = "${currentStep + 1} / $totalSteps",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                // Visual Illustration Stage
                WalkthroughIllustrationBox(
                    step = currentStep,
                    isHindi = isHindi,
                    hasOverlay = hasOverlay,
                    hasAccessibility = hasAccessibility
                )

                // Step Title + Explanation
                when (currentStep) {
                    0 -> {
                        Text(
                            text = if (isHindi) "1. किसी भी ऐप के ऊपर गणित हल करें" else "1. Solve Math Over Any App",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isHindi)
                                "YouTube, PDF, क्विज़ या ब्राउज़र को छोड़े बिना फ़्लोटिंग 'Σ' बबल से स्क्रीन का कोई भी सवाल स्कैन करें और तुरंत स्टेप-बाय-स्टेप हल पाएं — 100% ऑफ़लाइन!"
                            else
                                "Scan equations over YouTube, PDFs, quizzes, or web pages using the floating 'Σ' bubble and get instant step-by-step solutions — 100% offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 19.sp
                        )
                    }
                    1 -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (isHindi) "2. Display Over Other Apps अनुमति" else "2. Display Over Other Apps",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            WalkthroughStatusPill(isGranted = hasOverlay, isHindi = isHindi)
                        }
                        Text(
                            text = if (isHindi)
                                "फ़्लोटिंग Σ बबल को दूसरे ऐप्स के ऊपर दिखाने के लिए Android की Overlay अनुमति चालू करें। सेटिंग में जाकर 'SigmaMath' का स्विच ON करें।"
                            else
                                "Enable Android's Overlay permission so the floating Σ bubble can hover above your study apps. Tap below and switch on 'SigmaMath'.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 19.sp
                        )
                        if (!hasOverlay) {
                            FilledTonalButton(
                                onClick = onOpenOverlaySettings,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("walkthrough_overlay_btn")
                            ) {
                                Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isHindi) "Overlay सेटिंग्स खोलें" else "Open Overlay Settings",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    2 -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (isHindi) "3. स्मार्ट स्कैन व बैंकिंग प्राइवेसी शील्ड" else "3. Smart Scan & Privacy Shield",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            WalkthroughStatusPill(isGranted = hasAccessibility, isHindi = isHindi)
                        }
                        Text(
                            text = if (isHindi)
                                "स्क्रीन के गणितीय हिस्से को पढ़ने के लिए Accessibility चालू करें। निश्चिंत रहें: बैंकिंग/UPI ऐप्स (GPay, PhonePe, Paytm) में यह स्वतः बंद रहता है और कोई डेटा सर्वर पर नहीं जाता।"
                            else
                                "Enable Accessibility so Smart Lens can read math snippets when you tap Snip. Financial apps (GPay, PhonePe, Banking) are automatically shielded, and zero data leaves your phone.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 19.sp
                        )
                        if (!hasAccessibility) {
                            FilledTonalButton(
                                onClick = onOpenAccessibilityAction,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("walkthrough_accessibility_btn")
                            ) {
                                Icon(Icons.Default.AccessibilityNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isHindi) "Accessibility प्रकटीकरण व सेटिंग्स" else "View Disclosure & Enable",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    else -> {
                        Text(
                            text = if (isHindi) "4. स्मार्ट मैग्नीफ़ायर के 4 आसान उपयोग" else "4. 4 Smart Ways to Use the Magnifier",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                if (isHindi) "• ड्रैग-टू-मैग्नीफ़ायर: Σ बबल को खींचकर किसी भी सवाल या टेक्स्ट पर ले जाएँ — 0.5 सेकंड रोकने पर लाइव उत्तर/प्रीव्यू दिखेगा।"
                                else "• Drag-to-Magnifier: Drag the Σ bubble over any question or text — hold 0.5s for an instant live preview.",
                                if (isHindi) "• छोड़ने पर मिनी उत्तर कार्ड: उँगली छोड़ते ही उत्तर पिल खुलेगी जहाँ से 1-टैप कॉपी, स्टेप्स या ऑडियो सुन सकते हैं।"
                                else "• Release for Mini Answer Pill: Drop on math or text for 1-tap Copy, Step-by-Step solution, or Audio Tutor.",
                                if (isHindi) "• 3 सेकंड में स्मार्ट एज-डॉक: किनारे पर छोड़ने के 3 सेकंड बाद बबल छोटे ऐरो (‹ / ›) में सिमट जाता है — टैप से खुलेगा और सीधे ड्रैग से मैग्नीफ़ायर चलेगा।"
                                else "• 3s Smart Edge Dock: After 3s at the edge, the bubble tucks into a slim arrow (‹ / ›) — tap to expand or drag directly to scan.",
                                if (isHindi) "• सिंगल टैप / लॉन्ग प्रेस: बबल पर टैप से त्वरित टूल्स (Area Snip, 2D ग्राफ़) और लॉन्ग-प्रेस से तुरंत बॉक्स-स्निप खुलता है।"
                                else "• Single Tap / Long Press: Tap for Quick Tools (Area Snip, 2D Graph) or long-press for instant Area Snip."
                            ).forEach { tip ->
                                Text(
                                    text = tip,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    }
                }

                // Step Indicator Dots
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(totalSteps) { idx ->
                        val active = idx == currentStep
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .height(7.dp)
                                .width(if (active) 22.dp else 7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                )
                        )
                    }
                }

                // Navigation Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (currentStep > 0) {
                        OutlinedButton(
                            onClick = { currentStep-- },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isHindi) "पीछे" else "Back")
                        }
                    } else {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(if (isHindi) "बंद करें" else "Close")
                        }
                    }

                    Button(
                        onClick = {
                            if (currentStep < totalSteps - 1) currentStep++ else onDismiss()
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("walkthrough_next_btn")
                    ) {
                        Text(
                            text = if (currentStep < totalSteps - 1) {
                                if (isHindi) "आगे" else "Next"
                            } else {
                                if (isHindi) "तैयार है!" else "Got It!"
                            },
                            fontWeight = FontWeight.Bold
                        )
                        if (currentStep < totalSteps - 1) {
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WalkthroughStatusPill(isGranted: Boolean, isHindi: Boolean) {
    val color = if (isGranted) EmeraldSuccess else AmberWarning
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f))
    ) {
        Text(
            text = if (isGranted) (if (isHindi) "चालू ✓" else "Granted ✓") else (if (isHindi) "बाकी है" else "Needed"),
            color = color,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun WalkthroughIllustrationBox(
    step: Int,
    isHindi: Boolean,
    hasOverlay: Boolean,
    hasAccessibility: Boolean
) {
    val primary = MaterialTheme.colorScheme.primary
    val surfaceVar = MaterialTheme.colorScheme.surfaceVariant
    val emerald = EmeraldSuccess

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(148.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        primary.copy(alpha = 0.14f),
                        surfaceVar.copy(alpha = 0.7f)
                    )
                )
            )
            .border(1.dp, primary.copy(alpha = 0.3f), RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center
    ) {
        when (step) {
            0 -> {
                // Visual phone mockup with math equation + floating Sigma bubble + scan box
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cardW = size.width * 0.62f
                    val cardH = size.height * 0.66f
                    val cardLeft = size.width * 0.12f
                    val cardTop = (size.height - cardH) / 2f
                    drawRoundRect(
                        color = primary.copy(alpha = 0.14f),
                        topLeft = Offset(cardLeft, cardTop),
                        size = Size(cardW, cardH),
                        cornerRadius = CornerRadius(14.dp.toPx())
                    )
                    drawRoundRect(
                        color = primary,
                        topLeft = Offset(cardLeft + 14.dp.toPx(), cardTop + 18.dp.toPx()),
                        size = Size(cardW - 28.dp.toPx(), cardH * 0.42f),
                        cornerRadius = CornerRadius(8.dp.toPx()),
                        style = Stroke(
                            width = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                        )
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.padding(start = 18.dp)) {
                        Text(
                            text = "2x² - 5x + 3 = 0",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "x = 1,  x = 3/2  ✓",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = emerald
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(Brush.radialGradient(listOf(primary, primary.copy(alpha = 0.7f))))
                            .border(2.dp, Color.White.copy(alpha = 0.8f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Σ", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                }
            }
            1 -> {
                // Visual Android Settings Toggle Card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (hasOverlay) emerald else primary.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(0.84f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Layers, contentDescription = null, tint = primary, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("SigmaMath", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(
                                    text = if (isHindi) "अन्य ऐप्स के ऊपर प्रदर्शन" else "Allow display over other apps",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(checked = true, onCheckedChange = null)
                    }
                }
            }
            2 -> {
                // Visual Privacy Shield + Accessibility Badge
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = primary.copy(alpha = 0.2f),
                            modifier = Modifier.size(52.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.AccessibilityNew, contentDescription = null, tint = primary, modifier = Modifier.size(28.dp))
                            }
                        }
                        Icon(Icons.Default.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Surface(
                            shape = CircleShape,
                            color = emerald.copy(alpha = 0.2f),
                            modifier = Modifier.size(52.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = emerald, modifier = Modifier.size(28.dp))
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = emerald.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, emerald.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = if (isHindi) "UPI व बैंकिंग ऐप्स स्वतः सुरक्षित 🔒" else "UPI & Banking Apps Auto-Shielded 🔒",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = emerald,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            else -> {
                // 3-Step Mini Pipeline Icons
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WalkthroughMiniStep(Icons.Default.TouchApp, if (isHindi) "1. बबल टैप" else "1. Tap Σ", primary)
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    WalkthroughMiniStep(Icons.Default.CropFree, if (isHindi) "2. एरिया स्निप" else "2. Area Snip", primary)
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    WalkthroughMiniStep(Icons.Default.CheckCircle, if (isHindi) "3. तुरंत हल!" else "3. Instant Solve", emerald)
                }
            }
        }
    }
}

@Composable
private fun WalkthroughMiniStep(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            shape = CircleShape,
            color = tint.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
            modifier = Modifier.size(46.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            }
        }
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
