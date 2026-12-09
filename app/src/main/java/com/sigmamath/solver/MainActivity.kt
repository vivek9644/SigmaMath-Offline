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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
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
import com.sigmamath.solver.ui.components.OnboardingFlow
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
    CAMERA_SCAN,
    GRAPH_EXPLORER
}

data class PendingLaunchAction(
    val seq: Long = 0L,
    val openScanner: Boolean = false,
    val openGraph: Boolean = false,
    val openTab: String? = null,
    val equation: String? = null,
    val requestAudioPermission: Boolean = false,
    val showAccessibilityDisclosure: Boolean = false
)

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_OPEN_TAB = "EXTRA_OPEN_TAB"
        const val EXTRA_OPEN_EQUATION = "EXTRA_OPEN_EQUATION"
        const val EXTRA_OPEN_GRAPH = "EXTRA_OPEN_GRAPH"
    }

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
        val openGraph = targetIntent.getBooleanExtra(EXTRA_OPEN_GRAPH, false)
        val openTab = targetIntent.getStringExtra(EXTRA_OPEN_TAB)
        val equation = targetIntent.getStringExtra(EXTRA_OPEN_EQUATION)
        val requestAudio = targetIntent.getBooleanExtra("EXTRA_REQUEST_RECORD_AUDIO_PERMISSION", false)
        val showAccDisclosure = targetIntent.getBooleanExtra("EXTRA_REQUEST_ACCESSIBILITY_DISCLOSURE", false)

        if (openScanner) targetIntent.removeExtra("OPEN_SCANNER")
        if (openGraph) targetIntent.removeExtra(EXTRA_OPEN_GRAPH)
        if (openTab != null) targetIntent.removeExtra(EXTRA_OPEN_TAB)
        if (equation != null) targetIntent.removeExtra(EXTRA_OPEN_EQUATION)
        if (requestAudio) targetIntent.removeExtra("EXTRA_REQUEST_RECORD_AUDIO_PERMISSION")
        if (showAccDisclosure) targetIntent.removeExtra("EXTRA_REQUEST_ACCESSIBILITY_DISCLOSURE")

        if (openScanner || openGraph || openTab != null || !equation.isNullOrBlank() || requestAudio || showAccDisclosure) {
            pendingLaunchAction = PendingLaunchAction(
                seq = ++actionSeq,
                openScanner = openScanner,
                openGraph = openGraph,
                openTab = openTab,
                equation = equation,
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

    val showOnboarding = !userPrefs.hasAcceptedTermsAndPrivacy

    // Consume deep-link / overlay actions reliably ONLY after onboarding completes
    LaunchedEffect(pendingLaunchAction.seq, showOnboarding) {
        if (showOnboarding) return@LaunchedEffect
        val hasAction = pendingLaunchAction.openScanner ||
            pendingLaunchAction.openGraph ||
            pendingLaunchAction.openTab != null ||
            !pendingLaunchAction.equation.isNullOrBlank() ||
            pendingLaunchAction.requestAudioPermission ||
            pendingLaunchAction.showAccessibilityDisclosure
        if (!hasAction) return@LaunchedEffect

        pendingLaunchAction.openTab?.uppercase()?.let { tabName ->
            runCatching { ScreenTab.valueOf(tabName) }.getOrNull()?.let { target ->
                currentTab = target
            }
        }
        val eq = pendingLaunchAction.equation
        if (!eq.isNullOrBlank()) {
            viewModel.setEquation(eq)
            if (!pendingLaunchAction.openGraph) {
                viewModel.solveMath(eq)
            }
            currentTab = ScreenTab.SOLVER
        }
        if (pendingLaunchAction.openGraph) {
            solverLaunchTarget = SolverLaunchTarget.GRAPH_EXPLORER
            currentTab = ScreenTab.SOLVER
        }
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
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isHindi) "ऑनलाइन शर्तें (Terms) खोलें" else "Open Online Terms of Service",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { activeLegalDialog = MainLegalDialog.NONE },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(if (isHindi) "बंद करें" else "Close")
                    }
                }
            )
        }

        MainLegalDialog.PRIVACY -> {
            AlertDialog(
                onDismissRequest = { activeLegalDialog = MainLegalDialog.NONE },
                title = { Text(if (isHindi) "गोपनीयता नीति (Privacy Policy)" else "Privacy Policy") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (isHindi)
                                "• 100% ऑफ़लाइन • शून्य इंटरनेट अनुमति: इस ऐप में इंटरनेट की अनुमति ही नहीं है। सभी गणित हल, कैमरा OCR और वॉइस सॉल्विंग पूरी तरह आपके फ़ोन पर चलते हैं।\n• कोई डेटा संग्रहण नहीं: आपका कोई भी प्रश्न, फ़ोटो, इतिहास या व्यक्तिगत जानकारी कभी किसी सर्वर पर नहीं भेजी जाती।\n• सुरक्षित रीड-ओनली लेंस: स्मार्ट लेंस केवल स्क्रीन के गणित टेक्स्ट को पढ़ने के लिए है और बैंकिंग व UPI ऐप्स पर स्वतः छिप जाता है।"
                            else
                                "• 100% Offline • Zero Internet Permission: SigmaMath requests no internet permission at all. Every calculation, camera scan, and voice solve runs strictly on your device.\n• Zero Data Collection: Your equations, photos, and history never leave your phone.\n• Read-Only Privacy Shield: Smart Lens is a read-only math reader that automatically hides over banking and UPI apps.",
                            style = MaterialTheme.typography.bodySmall,
                            lineHeight = 19.sp
                        )
                        OutlinedButton(
                            onClick = { runCatching { uriHandler.openUri(privacyPolicyUrl) } },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("main_privacy_link_btn")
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
                        onClick = { activeLegalDialog = MainLegalDialog.NONE },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(if (isHindi) "बंद करें" else "Close")
                    }
                }
            )
        }
    }

    // Value-First Non-Blocking 3-Card Visual Onboarding on First Launch
    if (showOnboarding) {
        OnboardingFlow(
            language = language,
            onSelectLanguage = { viewModel.setLanguage(it) },
            onOpenTerms = { activeLegalDialog = MainLegalDialog.TERMS },
            onOpenPrivacy = { activeLegalDialog = MainLegalDialog.PRIVACY },
            onComplete = { viewModel.acceptTermsAndPrivacy() }
        )
        return
    }

    BackHandler(enabled = currentTab != ScreenTab.SOLVER) {
        currentTab = ScreenTab.SOLVER
    }

    val backdropModifier = Modifier.fillMaxSize()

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
                                initialOpenGraph = solverLaunchTarget == SolverLaunchTarget.GRAPH_EXPLORER,
                                onGraphOpened = {
                                    if (solverLaunchTarget == SolverLaunchTarget.GRAPH_EXPLORER) {
                                        solverLaunchTarget = SolverLaunchTarget.NONE
                                    }
                                }
                            )
                            ScreenTab.SMART_LENS -> SmartLensScreen(
                                viewModel = viewModel,
                                initialShowAccessibilityDisclosure = triggerAccessibilityDisclosure,
                                onAccessibilityDisclosureHandled = { triggerAccessibilityDisclosure = false }
                            )
                            ScreenTab.HISTORY -> HistoryScreen(
                                viewModel = viewModel,
                                onSelectProblem = { currentTab = ScreenTab.SOLVER },
                                onBack = null,
                                onOpenBackupSettings = { currentTab = ScreenTab.SETTINGS }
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
