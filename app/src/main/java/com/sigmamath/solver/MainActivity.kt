package com.sigmamath.solver

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sigmamath.solver.ui.screens.FormulasScreen
import com.sigmamath.solver.ui.screens.HistoryScreen
import com.sigmamath.solver.ui.screens.SettingsScreen
import com.sigmamath.solver.ui.screens.SmartLensScreen
import com.sigmamath.solver.ui.screens.SolverScreen
import com.sigmamath.solver.ui.theme.MyApplicationTheme
import com.sigmamath.solver.ui.viewmodel.MathViewModel

enum class ScreenTab(
    val titleHi: String,
    val titleEn: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    SOLVER("सॉल्वर", "Solve", Icons.Filled.Calculate, Icons.Outlined.Calculate),
    SMART_LENS("लेंस", "Lens", Icons.Filled.CenterFocusStrong, Icons.Outlined.CenterFocusStrong),
    HISTORY("इतिहास", "History", Icons.Filled.History, Icons.Outlined.History),
    FORMULAS("सूत्र", "Formulas", Icons.AutoMirrored.Filled.MenuBook, Icons.AutoMirrored.Outlined.MenuBook),
    SETTINGS("सेटिंग्स", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
}

private enum class MainLegalDialog {
    NONE,
    TERMS,
    PRIVACY
}

private enum class SolverLaunchTarget {
    NONE,
    CAMERA_SCAN
}

data class PendingLaunchAction(
    val seq: Long = 0L,
    val openScanner: Boolean = false,
    val requestAudioPermission: Boolean = false,
    val showAccessibilityDisclosure: Boolean = false
)

class MainActivity : ComponentActivity() {
    private var pendingLaunchAction by mutableStateOf(PendingLaunchAction())
    private var actionSeq = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeIntent(intent)
        setContent {
            val app = this.application
            val viewModel: MathViewModel = viewModel(factory = MathViewModel.Factory(app))
            val userPrefs by viewModel.userPreferences.collectAsStateWithLifecycle()

            val isSystemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val isEffectiveDark = when (userPrefs.themeMode) {
                "light" -> false
                "dark", "amoled" -> true
                else -> isSystemDark
            }
            LaunchedEffect(isEffectiveDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isEffectiveDark) {
                        androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        androidx.activity.SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    },
                    navigationBarStyle = if (isEffectiveDark) {
                        androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        androidx.activity.SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                )
            }

            MyApplicationTheme(
                themeMode = userPrefs.themeMode,
                dynamicColor = userPrefs.useDynamicColor
            ) {
                SigmaMathApp(
                    viewModel = viewModel,
                    pendingLaunchAction = pendingLaunchAction,
                    onLaunchActionConsumed = {
                        pendingLaunchAction = PendingLaunchAction(seq = pendingLaunchAction.seq)
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeIntent(intent)
    }

    private fun consumeIntent(targetIntent: Intent?) {
        if (targetIntent == null) return
        val openScanner = targetIntent.getBooleanExtra("OPEN_SCANNER", false)
        val requestAudio = targetIntent.getBooleanExtra("EXTRA_REQUEST_RECORD_AUDIO_PERMISSION", false)
        val showAccDisclosure = targetIntent.getBooleanExtra("EXTRA_REQUEST_ACCESSIBILITY_DISCLOSURE", false)

        if (openScanner) targetIntent.removeExtra("OPEN_SCANNER")
        if (requestAudio) targetIntent.removeExtra("EXTRA_REQUEST_RECORD_AUDIO_PERMISSION")
        if (showAccDisclosure) targetIntent.removeExtra("EXTRA_REQUEST_ACCESSIBILITY_DISCLOSURE")

        if (openScanner || requestAudio || showAccDisclosure) {
            pendingLaunchAction = PendingLaunchAction(
                seq = ++actionSeq,
                openScanner = openScanner,
                requestAudioPermission = requestAudio,
                showAccessibilityDisclosure = showAccDisclosure
            )
        }
    }
}

@Composable
fun SigmaMathApp(
    viewModel: MathViewModel,
    pendingLaunchAction: PendingLaunchAction = PendingLaunchAction(),
    onLaunchActionConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    var currentTab by remember { mutableStateOf(ScreenTab.SOLVER) }
    var solverLaunchTarget by remember { mutableStateOf(SolverLaunchTarget.NONE) }
    var triggerAccessibilityDisclosure by remember { mutableStateOf(false) }
    val language by viewModel.language.collectAsStateWithLifecycle()
    val isHindi = language == "hi"
    val userPrefs by viewModel.userPreferences.collectAsStateWithLifecycle()

    // Runtime Permission Launcher: RECORD_AUDIO
    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            Toast.makeText(context, if (isHindi) "माइक्रोफ़ोन अनुमति स्वीकृत!" else "Microphone permission granted!", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, if (isHindi) "वॉइस इनपुट हेतु माइक्रोफ़ोन अनुमति आवश्यक है" else "Microphone permission is required for voice input", Toast.LENGTH_LONG).show()
        }
    }

    // Consume deep-link / overlay actions reliably across cold launch and onNewIntent
    LaunchedEffect(pendingLaunchAction.seq) {
        val hasAction = pendingLaunchAction.openScanner ||
            pendingLaunchAction.requestAudioPermission ||
            pendingLaunchAction.showAccessibilityDisclosure
        if (!hasAction) return@LaunchedEffect

        if (pendingLaunchAction.openScanner) {
            solverLaunchTarget = SolverLaunchTarget.CAMERA_SCAN
            currentTab = ScreenTab.SOLVER
        }
        if (pendingLaunchAction.showAccessibilityDisclosure) {
            triggerAccessibilityDisclosure = true
            currentTab = ScreenTab.SMART_LENS
        }
        if (pendingLaunchAction.requestAudioPermission) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        onLaunchActionConsumed()
    }

    var activeLegalDialog by remember { mutableStateOf(MainLegalDialog.NONE) }
    val uriHandler = LocalUriHandler.current
    val termsUrl = stringResource(R.string.terms_of_service_url)
    val privacyPolicyUrl = stringResource(R.string.privacy_policy_url)

    when (activeLegalDialog) {
        MainLegalDialog.NONE -> Unit

        MainLegalDialog.TERMS -> {
            AlertDialog(
                onDismissRequest = { activeLegalDialog = MainLegalDialog.NONE },
                title = { Text(if (isHindi) "उपयोग की शर्तें (Terms)" else "Terms of Service") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (isHindi)
                                "• SigmaMath 100% ऑन-डिवाइस गणित सॉल्वर है।\n• सभी गणनाएँ और कैमरा स्कैन आपके फ़ोन पर ही होते हैं।\n• यह ऐप शैक्षणिक अभ्यास और चरणबद्ध सीखने के लिए डिज़ाइन किया गया है।"
                            else
                                "• SigmaMath is a 100% on-device math solver.\n• All math calculations and camera scans run privately on your phone.\n• Designed for educational study, step-by-step practice, and verification.",
                            style = MaterialTheme.typography.bodySmall,
                            lineHeight = 19.sp
                        )
                        OutlinedButton(
                            onClick = { runCatching { uriHandler.openUri(termsUrl) } },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("main_terms_link_btn")
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isHindi) "ऑनलाइन शर्तें (Terms) खोलें" else "Open Online Terms of Service",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = { activeLegalDialog = MainLegalDialog.NONE }) {
                        Text(if (isHindi) "बंद करें" else "Close")
                    }
                }
            )
        }

        MainLegalDialog.PRIVACY -> {
            AlertDialog(
                onDismissRequest = { activeLegalDialog = MainLegalDialog.NONE },
                title = { Text(if (isHindi) "प्राइवेसी पॉलिसी" else "Privacy Policy") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (isHindi)
                                "• ऑन-डिवाइस समाधान: सभी गणितीय गणनाएँ और कैमरा स्कैन आपके फ़ोन पर ही होते हैं; कोई व्यक्तिगत डेटा सर्वर पर नहीं भेजा जाता।\n• नेटवर्क व अपडेट अनुमति: इंटरनेट अनुमति केवल आवश्यक भाषा पैक या सिस्टम अपडेट के लिए है — कभी भी विज्ञापन या ट्रैकिंग के लिए नहीं।\n• स्थानीय इतिहास व सुरक्षा: आपके हल केवल आपके फ़ोन में सहेजे जाते हैं और बैंकिंग ऐप्स में स्मार्ट लेंस स्वतः छिप जाता है।"
                            else
                                "• On-Device Solving: All math calculations and camera scans run locally on your phone with zero personal data collection.\n• Network & Update Access: Internet permission is only used for optional handwriting language packs or system updates—never for ads or tracking.\n• Local History & Safety: Your solved history stays privately on your phone, and Smart Lens automatically hides over banking & payment apps.",
                            style = MaterialTheme.typography.bodySmall,
                            lineHeight = 19.sp
                        )
                        OutlinedButton(
                            onClick = {
                                runCatching { uriHandler.openUri(privacyPolicyUrl) }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("main_privacy_link_btn")
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isHindi) "ऑनलाइन प्राइवेसी पॉलिसी खोलें" else "Open Online Privacy Policy",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = { activeLegalDialog = MainLegalDialog.NONE }) {
                        Text(if (isHindi) "बंद करें" else "Close")
                    }
                }
            )
        }
    }

    val showConsentDialog = !userPrefs.hasAcceptedTermsAndPrivacy

    // Google Play Policy: First-Time Terms & Conditions / Privacy Policy Consent Dialog
    if (showConsentDialog) {
        AlertDialog(
            onDismissRequest = { /* Non-dismissible without agreement */ },
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            tonalElevation = 10.dp,
            icon = {
                Image(
                    painter = painterResource(id = R.drawable.ic_app_logo),
                    contentDescription = "SigmaMath",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                )
            },
            title = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isHindi) "सिग्मा मैथ्स में आपका स्वागत है" else "Welcome to SigmaMath",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    // Prominent Instant Bilingual Switcher on First Launch
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.testTag("welcome_language_switcher")
                    ) {
                        Row(
                            modifier = Modifier.padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf("en" to "English", "hi" to "हिंदी").forEach { (code, label) ->
                                val selected = language == code
                                Surface(
                                    onClick = { viewModel.setLanguage(code) },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    modifier = Modifier.testTag("welcome_lang_$code")
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isHindi)
                            "सिग्मा मैथ्स का उपयोग शुरू करने से पहले, कृपया उपयोग की शर्तें और गोपनीयता नीति स्वीकार करें।"
                        else
                            "Before using SigmaMath, please review and accept our Terms of Service and Privacy Policy.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (isHindi) "🔒 ऑफ़लाइन-फर्स्ट गोपनीयता सिद्धांत:" else "🔒 Offline-First Privacy Principles:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (isHindi)
                                    "• ऑन-डिवाइस गोपनीयता: कोई भी समीकरण, फ़ोटो या व्यक्तिगत डेटा हमारे सर्वर पर नहीं भेजा जाता (नेटवर्क अनुमति केवल सर्विस अपडेट हेतु)।\n" +
                                    "• स्थानीय भंडारण: समाधान का इतिहास केवल आपके फ़ोन में रहता है।\n" +
                                    "• सुरक्षित लेंस: बैंकिंग व वित्तीय ऐप्स में कैमरा/लेंस स्वतः छिप जाता है।"
                                else
                                    "• On-Device Privacy: Equations, photos, or personal data are never uploaded (network access is permitted solely for module/service updates).\n" +
                                    "• Local-First: Solution history stays strictly on your local device.\n" +
                                    "• Safe Lens: Financial & banking apps are automatically shielded.",
                                style = MaterialTheme.typography.bodySmall,
                                lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = if (isHindi) "पूरा दस्तावेज़ ऑनलाइन पढ़ें:" else "Read full documents online:",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                runCatching { uriHandler.openUri(termsUrl) }
                                    .onFailure { activeLegalDialog = MainLegalDialog.TERMS }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("consent_terms_link_btn"),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Gavel,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (isHindi) "शर्तें (Terms)" else "Terms",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                        }

                        FilledTonalButton(
                            onClick = {
                                runCatching { uriHandler.openUri(privacyPolicyUrl) }
                                    .onFailure { activeLegalDialog = MainLegalDialog.PRIVACY }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("consent_privacy_link_btn"),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Policy,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (isHindi) "प्राइवेसी" else "Privacy",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.acceptTermsAndPrivacy()
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text(
                        text = if (isHindi) "मैं सहमत हूँ और आगे बढ़ें ✓" else "I Agree & Continue ✓",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        )
    }

    BackHandler(enabled = currentTab != ScreenTab.SOLVER) {
        currentTab = ScreenTab.SOLVER
    }

    val backdropModifier = if (showConsentDialog && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.fillMaxSize().blur(10.dp)
    } else {
        Modifier.fillMaxSize()
    }

    val bottomNavTabs = remember {
        listOf(
            ScreenTab.SOLVER,
            ScreenTab.SMART_LENS,
            ScreenTab.HISTORY,
            ScreenTab.FORMULAS,
            ScreenTab.SETTINGS
        )
    }

    BoxWithConstraints(modifier = backdropModifier) {
        val useNavigationRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavigationRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start))
                        .testTag("main_navigation_rail")
                ) {
                    Spacer(Modifier.height(12.dp))
                    bottomNavTabs.forEach { tab ->
                        val isSelected = currentTab == tab
                        NavigationRailItem(
                            selected = isSelected,
                            onClick = { currentTab = tab },
                            icon = {
                                Icon(
                                    imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = if (isHindi) tab.titleHi else tab.titleEn
                                )
                            },
                            label = {
                                Text(
                                    text = if (isHindi) tab.titleHi else tab.titleEn,
                                    maxLines = 1,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                        )
                    }
                }
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (!useNavigationRail) {
                        // Modern Floating Pill Navigation Dock with Material Ripple & clear labels on all 5 tabs
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.navigationBars)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(28.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
                                tonalElevation = 6.dp,
                                shadowElevation = 10.dp,
                                modifier = Modifier
                                    .widthIn(max = 500.dp)
                                    .fillMaxWidth()
                                    .border(
                                        width = 1.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                        shape = RoundedCornerShape(28.dp)
                                    )
                                    .testTag("main_navigation_bar")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    bottomNavTabs.forEach { tab ->
                                        val isSelected = currentTab == tab
                                        Surface(
                                            onClick = { currentTab = tab },
                                            shape = RoundedCornerShape(20.dp),
                                            color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 50.dp)
                                                .testTag("nav_tab_${tab.name.lowercase()}")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Icon(
                                                    imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = if (isHindi) tab.titleHi else tab.titleEn,
                                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = if (isHindi) tab.titleHi else tab.titleEn,
                                                    fontSize = 10.sp,
                                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    AnimatedContent(
                        targetState = currentTab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "ScreenTransition"
                    ) { targetScreen ->
                        when (targetScreen) {
                            ScreenTab.SOLVER -> SolverScreen(
                                viewModel = viewModel,
                                initialScanOpen = solverLaunchTarget == SolverLaunchTarget.CAMERA_SCAN,
                                onScanOpened = {
                                    if (solverLaunchTarget == SolverLaunchTarget.CAMERA_SCAN) {
                                        solverLaunchTarget = SolverLaunchTarget.NONE
                                    }
                                },
                                onNavigateToHistory = { currentTab = ScreenTab.HISTORY },
                                onNavigateToFormulas = { currentTab = ScreenTab.FORMULAS },
                                onNavigateToSettings = { currentTab = ScreenTab.SETTINGS }
                            )
                            ScreenTab.SMART_LENS -> SmartLensScreen(
                                viewModel = viewModel,
                                initialShowAccessibilityDisclosure = triggerAccessibilityDisclosure,
                                onAccessibilityDisclosureHandled = { triggerAccessibilityDisclosure = false }
                            )
                            ScreenTab.HISTORY -> HistoryScreen(
                                viewModel = viewModel,
                                onSelectProblem = { currentTab = ScreenTab.SOLVER },
                                onBack = null
                            )
                            ScreenTab.FORMULAS -> FormulasScreen(
                                viewModel = viewModel,
                                onUseFormula = { currentTab = ScreenTab.SOLVER },
                                onBack = null
                            )
                            ScreenTab.SETTINGS -> SettingsScreen(
                                viewModel = viewModel
                            )
                        }
                    }
                }
            }
        }
    }
}
