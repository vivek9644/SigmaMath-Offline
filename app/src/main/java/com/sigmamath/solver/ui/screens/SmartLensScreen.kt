package com.sigmamath.solver.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sigmamath.solver.R
import com.sigmamath.solver.lens.PermissionState
import com.sigmamath.solver.lens.SmartLensManager
import com.sigmamath.solver.ui.components.SmartLensWalkthroughDialog
import com.sigmamath.solver.ui.viewmodel.MathViewModel

private enum class SmartLensModalState {
    NONE,
    ACCESSIBILITY_DISCLOSURE,
    PRIVACY_POLICY_FROM_DISCLOSURE,
    WALKTHROUGH
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartLensScreen(
    viewModel: MathViewModel,
    modifier: Modifier = Modifier,
    initialShowAccessibilityDisclosure: Boolean = false,
    onAccessibilityDisclosureHandled: () -> Unit = {}
) {
    val context = LocalContext.current
    val language by viewModel.language.collectAsStateWithLifecycle()
    val isHindi = language == "hi"

    val permissionState by SmartLensManager.permissionState.collectAsStateWithLifecycle()
    val isLensActive by SmartLensManager.isLensActive.collectAsStateWithLifecycle()
    var modalState by remember {
        mutableStateOf(
            if (initialShowAccessibilityDisclosure) SmartLensModalState.ACCESSIBILITY_DISCLOSURE
            else SmartLensModalState.NONE
        )
    }

    LaunchedEffect(initialShowAccessibilityDisclosure) {
        if (initialShowAccessibilityDisclosure) {
            modalState = SmartLensModalState.ACCESSIBILITY_DISCLOSURE
            onAccessibilityDisclosureHandled()
        }
    }

    // Lifecycle-driven permission refresh when returning from System Settings (no polling loop)
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        SmartLensManager.refreshPermissionState(context)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        SmartLensManager.refreshPermissionState(context)
    }

    val startLensWithToast: () -> Unit = {
        val started = SmartLensManager.startLensService(context)
        if (started) {
            Toast.makeText(
                context,
                if (isHindi) "स्मार्ट लेंस सक्रिय! फ़्लोटिंग बबल देखें" else "Smart Lens is active! Floating bubble is ready",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        startLensWithToast()
    }

    val toggleLensAction: () -> Unit = {
        if (isLensActive) {
            SmartLensManager.stopLensService(context)
            Toast.makeText(
                context,
                if (isHindi) "स्मार्ट लेंस बंद कर दिया गया" else "Smart Lens stopped",
                Toast.LENGTH_SHORT
            ).show()
        } else {
            if (!permissionState.hasOverlay) {
                Toast.makeText(
                    context,
                    if (isHindi) "कृपया पहले 'अन्य ऐप्स के ऊपर प्रदर्शन' अनुमति दें" else "Please grant 'Display over other apps' permission first",
                    Toast.LENGTH_LONG
                ).show()
                SmartLensManager.openOverlaySettings(context)
            } else if (!permissionState.hasAccessibility) {
                modalState = SmartLensModalState.ACCESSIBILITY_DISCLOSURE
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                startLensWithToast()
            }
        }
    }

    when (modalState) {
        SmartLensModalState.NONE -> Unit

        SmartLensModalState.ACCESSIBILITY_DISCLOSURE -> {
            AlertDialog(
                onDismissRequest = { modalState = SmartLensModalState.NONE },
            icon = {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.AccessibilityNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            },
            title = {
                Text(
                    text = if (isHindi) "एक्सेसिबिलिटी सर्विस प्रकटीकरण (Disclosure)" else "Accessibility Service Disclosure",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (isHindi) "Google Play Policy अनिवार्य प्रकटीकरण:" else "Google Play Policy Disclosure:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (isHindi)
                                    "• SigmaMath एक्सेसिबिलिटी सर्विस (AccessibilityService API) का उपयोग केवल रीड-ओनली (Read-Only) स्क्रीन व ऑडियो गणित रीडर के रूप में करता है, ताकि आप किसी भी स्क्रीन पर लिखे समीकरणों को पढ़कर चरण-दर-चरण हल व ऑडियो ट्यूटर सुन सकें और 1-टैप में उत्तर कॉपी कर सकें।\n\n" +
                                    "• यह सेवा किसी भी अन्य ऐप में टेक्स्ट नहीं लिखती और न ही कोई ऑटो-फ़िल या क्लिक करती है।\n\n" +
                                    "• ऑन-डिमांड स्क्रीनशॉट (canTakeScreenshot) केवल तभी लिया जाता है जब आप एरिया स्निप या मैग्नीफ़ायर स्कैन करते हैं। इमेज RAM में ऑन-डिवाइस OCR होकर तुरंत नष्ट हो जाती है।\n\n" +
                                    "• इस ऐप में इंटरनेट अनुमति ही नहीं है — कोई व्यक्तिगत डेटा, पासवर्ड या बैंकिंग जानकारी कभी एकत्र या साझा नहीं होती। GPay, PhonePe, Paytm व बैंकिंग ऐप्स में यह सेवा स्वतः निष्क्रिय रहती है।"
                                else
                                    "• SigmaMath uses the AccessibilityService API strictly as a read-only Screen & Audio Math Reader to detect visible math expressions when you aim the Smart Lens, provide step-by-step spoken/visual explanations, and let you safely 1-tap Copy answers.\n\n" +
                                    "• It NEVER injects text, auto-fills fields, or performs automated clicks in other apps.\n\n" +
                                    "• On-demand screen capture (canTakeScreenshot) runs only when you trigger Area Snip or Magnifier scan. Captures are processed ephemerally in RAM via on-device OCR and discarded immediately.\n\n" +
                                    "• SigmaMath has ZERO internet permission—no personal data, passwords, or messages ever leave your device. Banking & payment apps (GPay, PhonePe, Paytm) are automatically shielded.",
                                style = MaterialTheme.typography.bodySmall,
                                lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { modalState = SmartLensModalState.PRIVACY_POLICY_FROM_DISCLOSURE },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isHindi) "प्राइवेसी पॉलिसी पढ़ें (Privacy Policy)" else "Read Privacy Policy",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        modalState = SmartLensModalState.NONE
                        SmartLensManager.openAccessibilitySettings(context)
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text(
                        text = if (isHindi) "सहमत हैं और सेटिंग्स खोलें" else "Agree & Open Settings",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { modalState = SmartLensModalState.NONE },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(if (isHindi) "रद्द करें" else "Cancel")
                }
            }
        )
        }

        SmartLensModalState.PRIVACY_POLICY_FROM_DISCLOSURE -> {
            val uriHandler = LocalUriHandler.current
            val privacyPolicyUrl = stringResource(R.string.privacy_policy_url)
            AlertDialog(
                onDismissRequest = { modalState = SmartLensModalState.ACCESSIBILITY_DISCLOSURE },
                title = { Text(if (isHindi) "प्राइवेसी पॉलिसी" else "Privacy Policy") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (isHindi)
                                "• 100% ऑफ़लाइन • शून्य इंटरनेट अनुमति: SigmaMath के सभी गणितीय समाधान और स्मार्ट लेंस स्कैन पूरी तरह आपके फ़ोन पर ऑफ़लाइन चलते हैं।\n• कोई डेटा बाहर नहीं जाता: इस ऐप में इंटरनेट अनुमति ही नहीं है — कोई भी स्क्रीनशॉट, समीकरण या व्यक्तिगत डेटा कभी साझा नहीं होता।\n• बैंकिंग व पेमेंट ऐप्स में स्मार्ट लेंस स्वतः छिप जाता है।"
                            else
                                "• 100% Offline • Zero Internet Permission: All math solving and Smart Lens scans run strictly offline on your phone.\n• Zero Data Transmission: SigmaMath requests no internet permission at all—no screenshots, equations, or personal data ever leave your device.\n• Smart Lens automatically hides over banking and payment apps.",
                            style = MaterialTheme.typography.bodySmall,
                            lineHeight = 19.sp
                        )
                        OutlinedButton(
                            onClick = {
                                runCatching { uriHandler.openUri(privacyPolicyUrl) }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("smartlens_online_privacy_link")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isHindi) "ऑनलाइन प्राइवेसी पॉलिसी खोलें (वैकल्पिक)" else "Open Online Privacy Policy (Optional)",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { modalState = SmartLensModalState.ACCESSIBILITY_DISCLOSURE },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(if (isHindi) "समझ गया" else "Close")
                    }
                }
            )
        }

        SmartLensModalState.WALKTHROUGH -> {
            SmartLensWalkthroughDialog(
                isHindi = isHindi,
                hasOverlay = permissionState.hasOverlay,
                hasAccessibility = permissionState.hasAccessibility,
                onOpenOverlaySettings = {
                    SmartLensManager.openOverlaySettings(context)
                },
                onOpenAccessibilityAction = {
                    modalState = SmartLensModalState.ACCESSIBILITY_DISCLOSURE
                },
                onDismiss = { modalState = SmartLensModalState.NONE }
            )
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val isCompact = maxWidth < 360.dp
        val horizontalPadding = if (isCompact) 8.dp else 12.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.TopCenter)
        ) {
            // App Top Bar (Consistent logo and title adjustment matching SettingsScreen)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_app_logo),
                        contentDescription = if (isHindi) "सिग्मा मैथ्स लोगो" else "SigmaMath Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                                RoundedCornerShape(10.dp)
                            )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = if (isHindi) "सिग्मा मैथ्स" else "SigmaMath",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (isHindi) "ऑफ़लाइन-फर्स्ट गणित सॉल्वर" else "Offline-First Math Solver",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { viewModel.setLanguage(if (isHindi) "en" else "hi") }
                        .testTag("language_toggle")
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Icon(
                                Icons.Default.Translate,
                                contentDescription = if (isHindi) "भाषा बदलें" else "Switch Language",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (isHindi) "हिंदी" else "English",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = horizontalPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(top = 2.dp, bottom = 24.dp)
            ) {
                // 1. COMPACT REFINED REACTOR BUTTON (ELEGANT PULSING GLOW)
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        ReactorOrbButton(
                            isActive = isLensActive,
                            isHindi = isHindi,
                            onClick = toggleLensAction
                        )
                    }
                }

                // 2. COMPACT MASTER CONTROLLER CARD
                item {
                    MasterAssistantCard(
                        isActive = isLensActive,
                        isHindi = isHindi,
                        onToggle = toggleLensAction
                    )
                }

                // 2b. INTERACTIVE VISUAL SETUP WALKTHROUGH BANNER
                item {
                    OutlinedButton(
                        onClick = { modalState = SmartLensModalState.WALKTHROUGH },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("smart_lens_walkthrough_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isHindi) "स्मार्ट लेंस विज़ुअल सेटअप गाइड (4 आसान स्टेप)" else "Smart Lens Visual Setup Walkthrough (4 Steps)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // 3. COMPACT UNIFIED PERMISSIONS SECTION
                item {
                    CompactStepPermissionSection(
                        hasOverlay = permissionState.hasOverlay,
                        hasAccessibility = permissionState.hasAccessibility,
                        onOpenOverlay = { SmartLensManager.openOverlaySettings(context) },
                        onOpenAccessibility = {
                            if (!permissionState.hasAccessibility) {
                                modalState = SmartLensModalState.ACCESSIBILITY_DISCLOSURE
                            } else {
                                SmartLensManager.openAccessibilitySettings(context)
                            }
                        },
                        isHindi = isHindi
                    )
                }

                // 4. PRIVACY SHIELD & HOW TO USE HIGHLIGHTS (FOCUSED, ZERO CLUTTER)
                item {
                    SmartLensHighlightsCard(isHindi = isHindi)
                }
            }
        }
    }
}

/**
 * Compact Futuristic Reactor Button with smooth breathing concentric rings.
 */
@Composable
fun ReactorOrbButton(
    isActive: Boolean,
    isHindi: Boolean,
    onClick: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "ReactorPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "PulseScale"
    )
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "GlowAlpha"
    )

    val ringColor = if (isActive) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
    val coreStart = if (isActive) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer
    val coreEnd = if (isActive) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.28f) else MaterialTheme.colorScheme.surfaceVariant
    val labelColor = if (isActive) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = Modifier
            .size(86.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        // Outer glowing ring
        Box(
            modifier = Modifier
                .size(84.dp)
                .scale(if (isActive) pulseScale else 1.0f)
                .clip(CircleShape)
                .background(Color.Transparent)
                .border(1.8.dp, ringColor.copy(alpha = if (isActive) glowAlpha else 0.35f), CircleShape)
        )

        // Middle ring
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.2.dp, ringColor.copy(alpha = 0.6f), CircleShape)
        )

        // Inner Core
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(colors = listOf(coreStart, coreEnd))
                )
                .border(1.8.dp, ringColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Σ",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    color = ringColor
                )
                Text(
                    text = if (isActive)
                        (if (isHindi) "सक्रिय" else "ACTIVE")
                    else
                        (if (isHindi) "शुरू करें" else "START"),
                    fontSize = 8.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = labelColor,
                    letterSpacing = 0.8.sp
                )
            }
        }
    }
}

/**
 * Compact Master Controller Card
 */
@Composable
fun MasterAssistantCard(
    isActive: Boolean,
    isHindi: Boolean,
    onToggle: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.TouchApp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (isHindi) "फ्लोटिंग असिस्टेंट शुरू करें" else "Start Floating Assistant",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isHindi) "स्क्रीन पर कहीं भी गणित हल करें" else "Solve math anywhere on screen",
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onToggle() }
                        .padding(start = 6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isActive) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = if (isActive) (if (isHindi) "चालू" else "ON") else (if (isHindi) "बंद" else "OFF"),
                            color = if (isActive) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), thickness = 0.8.dp)
            Spacer(modifier = Modifier.height(5.dp))

            Text(
                text = if (isHindi)
                    "💡 फ्लोटिंग लेंस को स्क्रीन पर किसी भी सवाल के ऊपर ले जाकर तुरंत हल करें"
                else
                    "💡 Drag floating lens over any math question on screen to solve",
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Compact Unified Step Permission Section
 */
@Composable
fun CompactStepPermissionSection(
    hasOverlay: Boolean,
    hasAccessibility: Boolean,
    onOpenOverlay: () -> Unit,
    onOpenAccessibility: () -> Unit,
    isHindi: Boolean
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val grantedAccent = MaterialTheme.colorScheme.tertiary
        val pendingAccent = MaterialTheme.colorScheme.secondary
        if (hasOverlay && hasAccessibility) {
            // Sleek compact confirmation banner when both are granted
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, grantedAccent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = grantedAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isHindi) "सभी अनुमतियाँ प्राप्त हैं • स्मार्ट लेंस तैयार है ✓" else "All Permissions Granted • Smart Lens Ready ✓",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        } else {
            // Unified compact permissions card
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Step 1: Overlay Permission
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable(enabled = !hasOverlay) { onOpenOverlay() }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (hasOverlay) grantedAccent.copy(alpha = 0.2f) else pendingAccent.copy(alpha = 0.15f),
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    if (hasOverlay) Icons.Default.Check else Icons.Default.Layers,
                                    contentDescription = null,
                                    tint = if (hasOverlay) grantedAccent else pendingAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "चरण 1/2: अन्य ऐप्स के ऊपर प्रदर्शन (Overlay)" else "Step 1/2: Display over other apps",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (hasOverlay) (if (isHindi) "अनुमति प्राप्त है ✓" else "Permission Granted ✓") else (if (isHindi) "अनुमति देने के लिए टैप करें" else "Tap to grant permission"),
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 11.sp,
                                color = if (hasOverlay) grantedAccent else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!hasOverlay) {
                            Icon(
                                Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = pendingAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), thickness = 0.8.dp)

                    // Step 2: Accessibility Permission
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable(enabled = !hasAccessibility) { onOpenAccessibility() }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (hasAccessibility) grantedAccent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    if (hasAccessibility) Icons.Default.Check else Icons.Default.Accessibility,
                                    contentDescription = null,
                                    tint = if (hasAccessibility) grantedAccent else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "चरण 2/2: एक्सेसिबिलिटी अनुमति (Accessibility)" else "Step 2/2: Accessibility Permission",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (hasAccessibility) (if (isHindi) "अनुमति प्राप्त है ✓" else "Permission Granted ✓") else (if (isHindi) "सक्षम करने के लिए टैप करें" else "Tap to enable service"),
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 11.sp,
                                color = if (hasAccessibility) grantedAccent else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!hasAccessibility) {
                            Icon(
                                Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Reassuring compatibility badge for Android 8–10 (API 26–29) devices using Accessibility text detection
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.30f),
                        shape = RoundedCornerShape(12.dp)
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.AccessibilityNew,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isHindi) {
                            "Android 8–10 मोड: Accessibility सेवा से तुरंत स्क्रीन टेक्स्ट स्कैन उपलब्ध है (फुल स्क्रीनशॉट स्निप Android 11+ पर चलता है)।"
                        } else {
                            "Android 8–10 Mode: Instant Accessibility text scanning is active (full screenshot Area Snip requires Android 11+)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }
    }
}

/**
 * Clean, focused Smart Lens highlights card (Auto-Detach Shield + Gesture-Safe Controls).
 */
@Composable
private fun SmartLensHighlightsCard(isHindi: Boolean) {
    val highlights = remember(isHindi) {
        if (isHindi) {
            listOf(
                Triple(
                    Icons.Default.CropFree,
                    "स्क्रीन से तुरंत स्कैन करें",
                    "YouTube, PDF या ब्राउज़र पर Σ बबल टैप कर एरिया स्निप से कोई भी सवाल हल करें।"
                ),
                Triple(
                    Icons.Default.VerifiedUser,
                    "ऑटो-डिटैच प्राइवेसी शील्ड",
                    "बैंकिंग, UPI, सरकारी/शिक्षक ऐप्स, ChatGPT और सिस्टम अनुमति पॉपअप पर ओवरले पूरी तरह हट जाता है ताकि कोई ऐप बाधित न हो।"
                ),
                Triple(
                    Icons.Default.TouchApp,
                    "जेस्चर-सेफ़ बबल और 1-टैप क्विक टाइल",
                    "बबल साइड बैक-स्वाइप ज़ोन से दूर रहता है (सेटिंग्स में फ्री-फ्लोट विकल्प) और नोटिफिकेशन या Quick Settings टाइल से 1-टैप में रोकें/चलाएँ।"
                )
            )
        } else {
            listOf(
                Triple(
                    Icons.Default.CropFree,
                    "Instant Screen Snip",
                    "Tap the Σ bubble over YouTube, PDFs, or web pages and frame any math question."
                ),
                Triple(
                    Icons.Default.VerifiedUser,
                    "Auto-Detach Privacy Shield",
                    "Completely detaches the overlay over Banking, UPI, Govt/Shikshak, ChatGPT & Permission dialogs so other apps open smoothly."
                ),
                Triple(
                    Icons.Default.TouchApp,
                    "Gesture-Safe Bubble & Quick Tile",
                    "Stays clear of side Back-Swipe zones (with Free-Float toggle in Settings) and pauses in 1 tap from Notifications or Quick Settings."
                )
            )
        }
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isHindi) "स्मार्ट लेंस कैसे काम करता है" else "How Smart Lens Works",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            highlights.forEachIndexed { index, (icon, title, desc) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 18.sp
                        )
                    }
                }
                if (index < highlights.lastIndex) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        thickness = 0.8.dp
                    )
                }
            }
        }
    }
}
