package com.sigmamath.solver

import android.Manifest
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sigmamath.solver.ui.screens.FormulasScreen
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
    SOLVER("सॉल्वर", "Solver", Icons.Filled.Calculate, Icons.Outlined.Calculate),
    SMART_LENS("स्मार्ट लेंस", "Smart Lens", Icons.Filled.CenterFocusStrong, Icons.Outlined.CenterFocusStrong),
    FORMULAS("सूत्र सूची", "Formulas", Icons.AutoMirrored.Filled.MenuBook, Icons.AutoMirrored.Outlined.MenuBook),
    SETTINGS("सेटिंग्स", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val app = this.application
            val viewModel: MathViewModel = viewModel(factory = MathViewModel.Factory(app))
            val userPrefs by viewModel.userPreferences.collectAsState()

            MyApplicationTheme(themeMode = userPrefs.themeMode) {
                SigmaMathApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun SigmaMathApp(viewModel: MathViewModel) {
    val context = LocalContext.current
    var currentTab by remember { mutableStateOf(ScreenTab.SMART_LENS) }
    val language by viewModel.language.collectAsState()
    val isHindi = language == "hi"
    val userPrefs by viewModel.userPreferences.collectAsState()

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

    // Runtime Permission Launcher: POST_NOTIFICATIONS (Android 13+ / API 33+)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        com.sigmamath.solver.core.util.Logger.i("POST_NOTIFICATIONS granted: $isGranted", "MainActivity")
    }

    // Check runtime permissions on startup / background intent trigger
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        val requestAudio = (context as? ComponentActivity)?.intent?.getBooleanExtra("EXTRA_REQUEST_RECORD_AUDIO_PERMISSION", false) == true
        if (requestAudio) {
            (context as? ComponentActivity)?.intent?.removeExtra("EXTRA_REQUEST_RECORD_AUDIO_PERMISSION")
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    var showLocalTermsDialog by remember { mutableStateOf(false) }
    var showLocalPrivacyDialog by remember { mutableStateOf(false) }

    if (showLocalTermsDialog) {
        AlertDialog(
            onDismissRequest = { showLocalTermsDialog = false },
            title = { Text(if (isHindi) "उपयोग की शर्तें (Terms)" else "Terms of Service") },
            text = {
                Text(
                    text = if (isHindi)
                        "• SigmaMath Offline 100% ऑन-डिवाइस गणित सॉल्वर है।\n• सभी गणनाएँ और OCR आपके डिवाइस पर ही होते हैं।\n• यह ऐप शैक्षणिक अभ्यास और चरणबद्ध सीखने के लिए डिज़ाइन किया गया है।"
                    else
                        "• SigmaMath Offline is a 100% on-device symbolic math solver.\n• All math computation and ML Kit OCR run locally on your device.\n• Provided for educational study, step-by-step practice, and verification.",
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(onClick = { showLocalTermsDialog = false }) {
                    Text(if (isHindi) "बंद करें" else "Close")
                }
            }
        )
    }

    if (showLocalPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showLocalPrivacyDialog = false },
            title = { Text(if (isHindi) "प्राइवेसी पॉलिसी" else "Privacy Policy") },
            text = {
                Text(
                    text = if (isHindi)
                        "• शून्य इंटरनेट उपयोग: ऐप में इंटरनेट अनुमति नहीं है और कोई डेटा बाहर नहीं भेजा जाता।\n• स्थानीय इतिहास: आपके हल केवल आपके फ़ोन में Room SQLite में रहते हैं।\n• सुरक्षित स्मार्ट लेंस: बैंकिंग व पेमेंट ऐप्स में लेंस स्वतः छिप जाता है।"
                    else
                        "• Zero Network Dependency: This app has no internet permission and transmits zero data.\n• Local-First Storage: Your solved history stays strictly in your on-device Room SQLite database.\n• Safe Smart Lens: Floating lens automatically shields financial & banking apps.",
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(onClick = { showLocalPrivacyDialog = false }) {
                    Text(if (isHindi) "बंद करें" else "Close")
                }
            }
        )
    }

    // Google Play Policy: First-Time Terms & Conditions / Privacy Policy Consent Dialog
    if (!userPrefs.hasAcceptedTermsAndPrivacy) {
        AlertDialog(
            onDismissRequest = { /* Non-dismissible without agreement */ },
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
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
                Text(
                    text = if (isHindi) "सिग्मा मैथ्स में आपका स्वागत है" else "Welcome to SigmaMath",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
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
                            "सिग्मा मैथ्स ऐप का उपयोग शुरू करने से पहले, कृपया उपयोग की शर्तें (Terms of Service) और गोपनीयता नीति (Privacy Policy) स्वीकार करें।"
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
                                text = if (isHindi) "🔒 100% ऑफ़लाइन गोपनीयता सिद्धांत:" else "🔒 100% Offline Privacy Principles:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (isHindi)
                                    "• शून्य इंटरनेट डेटा: कोई भी समीकरण या फोटो किसी सर्वर पर नहीं भेजा जाता।\n" +
                                    "• स्थानीय भंडारण: समाधान का इतिहास केवल आपके फ़ोन में रहता है।\n" +
                                    "• सुरक्षित लेंस: बैंकिंग व वित्तीय ऐप्स में कैमरा/लेंस स्वतः छिप जाता है।"
                                else
                                    "• Zero Network Traffic: No equations, photos, or text ever leave your device.\n" +
                                    "• Local-First: Solution history stays strictly on your local device.\n" +
                                    "• Safe Lens: Financial & banking apps are automatically shielded.",
                                style = MaterialTheme.typography.bodySmall,
                                lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showLocalTermsDialog = true },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (isHindi) "शर्तें (Terms)" else "Terms",
                                fontSize = 11.sp
                            )
                        }

                        OutlinedButton(
                            onClick = { showLocalPrivacyDialog = true },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (isHindi) "प्राइवेसी (Privacy)" else "Privacy",
                                fontSize = 11.sp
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

    BackHandler(enabled = currentTab != ScreenTab.SMART_LENS) {
        currentTab = ScreenTab.SMART_LENS
    }

    var directOpenScan by remember { mutableStateOf(false) }
    var directOpenHistory by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            val bottomNavTabs = remember {
                listOf(ScreenTab.SMART_LENS, ScreenTab.SOLVER, ScreenTab.SETTINGS)
            }

            // Modern, Smart & Compact Floating Pill Navigation Dock
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 24.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    tonalElevation = 6.dp,
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .widthIn(max = 400.dp)
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(32.dp)
                        )
                        .testTag("main_navigation_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        bottomNavTabs.forEach { tab ->
                            val isSelected = currentTab == tab
                            val interactionSource = remember { MutableInteractionSource() }

                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(22.dp))
                                    .clickable(
                                        interactionSource = interactionSource,
                                        indication = null
                                    ) {
                                        currentTab = tab
                                    }
                                    .testTag("nav_tab_${tab.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = if (isHindi) tab.titleHi else tab.titleEn,
                                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    AnimatedVisibility(visible = isSelected) {
                                        Row {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (isHindi) tab.titleHi else tab.titleEn,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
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
                        initialScanOpen = directOpenScan,
                        onScanOpened = { directOpenScan = false },
                        initialLibraryOpen = directOpenHistory,
                        onLibraryOpened = { directOpenHistory = false },
                        onNavigateToHistory = { /* Handled directly in SolverScreen */ },
                        onNavigateToFormulas = { currentTab = ScreenTab.FORMULAS },
                        onNavigateToSettings = { currentTab = ScreenTab.SETTINGS }
                    )
                    ScreenTab.SMART_LENS -> {
                        val requestedDisclosure = remember {
                            (context as? ComponentActivity)?.intent?.getBooleanExtra("EXTRA_REQUEST_ACCESSIBILITY_DISCLOSURE", false) == true
                        }
                        SmartLensScreen(
                            viewModel = viewModel,
                            initialShowAccessibilityDisclosure = requestedDisclosure,
                            onNavigateToSolver = { currentTab = ScreenTab.SOLVER },
                            onNavigateToScan = {
                                directOpenScan = true
                                currentTab = ScreenTab.SOLVER
                            },
                            onNavigateToFormulas = { currentTab = ScreenTab.FORMULAS },
                            onNavigateToSettings = { currentTab = ScreenTab.SETTINGS },
                            onNavigateToHistory = {
                                directOpenHistory = true
                                currentTab = ScreenTab.SOLVER
                            }
                        )
                    }
                    ScreenTab.FORMULAS -> FormulasScreen(
                        viewModel = viewModel,
                        onUseFormula = { currentTab = ScreenTab.SOLVER },
                        onBack = { currentTab = ScreenTab.SOLVER }
                    )
                    ScreenTab.SETTINGS -> SettingsScreen(
                        viewModel = viewModel
                    )
                }
            }
        }
    }
}
