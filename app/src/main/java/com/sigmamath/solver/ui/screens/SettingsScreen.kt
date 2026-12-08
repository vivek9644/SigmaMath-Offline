package com.sigmamath.solver.ui.screens

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.sigmamath.solver.R
import com.sigmamath.solver.lens.FloatingSmartLensService
import com.sigmamath.solver.lens.InputIntelligenceManager
import com.sigmamath.solver.lens.OverlayWindowManager
import com.sigmamath.solver.lens.SmartLensManager
import com.sigmamath.solver.ui.components.CollapsibleSettingsCard
import com.sigmamath.solver.ui.components.DangerZoneCard
import com.sigmamath.solver.ui.components.EngineFeatureTagChip
import com.sigmamath.solver.ui.components.SettingsChoicePill
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sigmamath.solver.ui.components.SettingsDialogState
import com.sigmamath.solver.ui.components.SettingsDialogsHost
import com.sigmamath.solver.ui.components.SettingsSearchBar
import com.sigmamath.solver.ui.components.rememberBackupExportActions
import com.sigmamath.solver.ui.viewmodel.MathViewModel
import kotlin.math.roundToInt

private enum class SettingsSectionId {
    APPEARANCE,
    MATH_ENGINE,
    LANGUAGE,
    SMART_LENS,
    BACKUP_PRIVACY
}

@Composable
fun SettingsScreen(
    viewModel: MathViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val privacyPolicyUrl = stringResource(R.string.privacy_policy_url)
    val termsOfServiceUrl = stringResource(R.string.terms_of_service_url)
    val language by viewModel.language.collectAsStateWithLifecycle()
    val isHindi = language == "hi"
    val userPrefs by viewModel.userPreferences.collectAsStateWithLifecycle()
    val permissionState by SmartLensManager.permissionState.collectAsStateWithLifecycle()

    var activeDialog by remember { mutableStateOf(SettingsDialogState.NONE) }
    var searchQuery by remember { mutableStateOf("") }
    var expandedSections by remember {
        mutableStateOf(
            setOf(
                SettingsSectionId.APPEARANCE,
                SettingsSectionId.MATH_ENGINE
            )
        )
    }

    val backupActions = rememberBackupExportActions(viewModel = viewModel, isHindi = isHindi)
    val hasOemAutoStart = remember { InputIntelligenceManager.OEMAutoStartHelper.hasOEMAutoStartSupport() }
    val overlayWindowManager = remember(context) { OverlayWindowManager(context) }
    var bubbleOpacity by remember { mutableFloatStateOf(overlayWindowManager.getSavedBubbleOpacity()) }
    var bubbleSizeDp by remember { mutableFloatStateOf(overlayWindowManager.getSavedBubbleSizeDp()) }
    var edgeSnapEnabled by remember { mutableStateOf(overlayWindowManager.isEdgeSnapEnabled()) }
    var isBatteryUnrestricted by remember {
        mutableStateOf(InputIntelligenceManager.OEMAutoStartHelper.isBatteryOptimizationIgnored(context))
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        SmartLensManager.refreshPermissionState(context)
        isBatteryUnrestricted = InputIntelligenceManager.OEMAutoStartHelper.isBatteryOptimizationIgnored(context)
        bubbleOpacity = overlayWindowManager.getSavedBubbleOpacity()
        bubbleSizeDp = overlayWindowManager.getSavedBubbleSizeDp()
        edgeSnapEnabled = overlayWindowManager.isEdgeSnapEnabled()
    }

    val normalizedQuery = searchQuery.trim().lowercase()
    fun matchesSearch(keywords: String): Boolean {
        if (normalizedQuery.isEmpty()) return true
        return keywords.lowercase().contains(normalizedQuery)
    }

    val showAppearance = matchesSearch(
        "theme appearance amoled black dark light system material you dynamic color font typography inter plus jakarta sans थीम डार्क लाइट ब्लैक फ़ॉन्ट रंग"
    )
    val showMathEngine = matchesSearch(
        "math engine angle degree radian deg rad decimal precision fraction format symbolic offline गणित कोण डिग्री रेडियन दशमलव भिन्न उत्तर इंजन"
    )
    val showLanguage = matchesSearch(
        "language hindi english solution explanation translation भाषा हिंदी इंग्लिश समाधान"
    )
    val showSmartLens = matchesSearch(
        "smart lens floating bubble opacity size position reset snap float gesture back tile edge walkthrough guide battery optimization unrestricted autostart स्मार्ट लेंस बबल गाइड बैटरी ऑटोस्टार्ट किनारा बैक स्वाइप जेस्चर फ्री फ्लोट"
    )
    val showBackupPrivacy = matchesSearch(
        "history auto delete days backup json csv export restore privacy policy terms legal dpdp routing इतिहास ऑटो डिलीट दिन बैकअप प्राइवेसी शर्तें"
    )
    val showDangerZone = matchesSearch(
        "danger zone clear all delete reset erase storage data डेंजर ज़ोन हटाएँ डिलीट रीसेट साफ़"
    )

    fun toggleSection(id: SettingsSectionId) {
        expandedSections = if (expandedSections.contains(id)) expandedSections - id else expandedSections + id
    }

    fun isSectionExpanded(id: SettingsSectionId): Boolean =
        normalizedQuery.isNotEmpty() || expandedSections.contains(id)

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
            // App Top Bar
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
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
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
                            text = if (isHindi) "सेटिंग्स एवं विन्यास" else "Settings & Preferences",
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
                            Icon(Icons.Default.Translate, contentDescription = "Language", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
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

            // Live Settings Search Bar
            SettingsSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                isHindi = isHindi,
                modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 4.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = horizontalPadding, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val anyVisible = showAppearance || showMathEngine || showLanguage || showSmartLens || showBackupPrivacy || showDangerZone
                if (!anyVisible) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.SearchOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(36.dp))
                            Text(
                                text = if (isHindi) "'$searchQuery' के लिए कोई सेटिंग नहीं मिली" else "No settings found for '$searchQuery'",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = { searchQuery = "" }) {
                                Text(if (isHindi) "खोज साफ़ करें" else "Clear search")
                            }
                        }
                    }
                }

                // =============================================================
                // 1. APPEARANCE, AMOLED BLACK & CUSTOM TYPOGRAPHY
                // =============================================================
                if (showAppearance) {
                    val themeSummary = when (userPrefs.themeMode) {
                        "light" -> if (isHindi) "लाइट थीम" else "Light"
                        "dark" -> if (isHindi) "डार्क स्लेट" else "Dark Slate"
                        "amoled" -> if (isHindi) "AMOLED ब्लैक" else "AMOLED Black"
                        else -> if (isHindi) "सिस्टम डिफ़ॉल्ट" else "System Default"
                    } + if (userPrefs.useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) " • Material You" else ""

                    CollapsibleSettingsCard(
                        title = if (isHindi) "दिखावट और थीम" else "Appearance & Theme",
                        subtitle = themeSummary,
                        icon = Icons.Default.Palette,
                        expanded = isSectionExpanded(SettingsSectionId.APPEARANCE),
                        onToggleExpand = { toggleSection(SettingsSectionId.APPEARANCE) },
                        modifier = Modifier.testTag("settings_section_appearance")
                    ) {
                        Text(
                            text = if (isHindi) "ऐप थीम चुनें" else "Choose App Theme",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        // 2x2 Theme Grid: System, Light, Dark Slate, AMOLED Black (#000000)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SettingsChoicePill(
                                label = if (isHindi) "सिस्टम" else "System",
                                selected = userPrefs.themeMode == "system",
                                onClick = { viewModel.setThemeMode("system") },
                                leadingDotColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f).testTag("theme_mode_system")
                            )
                            SettingsChoicePill(
                                label = if (isHindi) "लाइट" else "Light",
                                selected = userPrefs.themeMode == "light",
                                onClick = { viewModel.setThemeMode("light") },
                                leadingDotColor = Color(0xFFF8FAFC),
                                modifier = Modifier.weight(1f).testTag("theme_mode_light")
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SettingsChoicePill(
                                label = if (isHindi) "डार्क स्लेट" else "Dark Slate",
                                selected = userPrefs.themeMode == "dark",
                                onClick = { viewModel.setThemeMode("dark") },
                                leadingDotColor = Color(0xFF151F32),
                                modifier = Modifier.weight(1f).testTag("theme_mode_dark")
                            )
                            SettingsChoicePill(
                                label = if (isHindi) "AMOLED ब्लैक" else "AMOLED Black",
                                sublabel = if (isHindi) "गहरा काला • बैटरी बचत" else "True Black • Battery Saver",
                                selected = userPrefs.themeMode == "amoled",
                                onClick = { viewModel.setThemeMode("amoled") },
                                leadingDotColor = Color(0xFF000000),
                                modifier = Modifier.weight(1f).testTag("theme_mode_amoled")
                            )
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isHindi) "Material You (डायनामिक रंग)" else "Material You (Dynamic Colors)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (isHindi) "वॉलपेपर के रंग लागू करें (AMOLED ब्लैक के साथ भी काम करता है)"
                                        else "Adapt accents from wallpaper (also pairs with AMOLED Black)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Switch(
                                    checked = userPrefs.useDynamicColor,
                                    onCheckedChange = { viewModel.setDynamicColor(it) },
                                    modifier = Modifier.testTag("settings_dynamic_color_switch")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        Spacer(modifier = Modifier.height(10.dp))

                        // Floating Hub Theme Sync (Follow App vs Always Dark)
                        Text(
                            text = if (isHindi) "फ़्लोटिंग हब थीम (Floating Hub Theme)" else "Floating Hub Theme",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SettingsChoicePill(
                                label = if (isHindi) "ऐप के अनुसार" else "Follow App",
                                sublabel = if (isHindi) "लाइट/डार्क/AMOLED सिंक" else "Syncs Light/Dark/AMOLED",
                                selected = userPrefs.floatingHubTheme != "always_dark",
                                onClick = { viewModel.setFloatingHubTheme("follow_app") },
                                modifier = Modifier.weight(1f).testTag("settings_hub_theme_follow")
                            )
                            SettingsChoicePill(
                                label = if (isHindi) "हमेशा डार्क" else "Always Dark",
                                sublabel = if (isHindi) "रात में पढ़ने हेतु" else "High-contrast dark overlay",
                                selected = userPrefs.floatingHubTheme == "always_dark",
                                onClick = { viewModel.setFloatingHubTheme("always_dark") },
                                modifier = Modifier.weight(1f).testTag("settings_hub_theme_dark")
                            )
                        }
                    }
                }

                // =============================================================
                // 2. MATH ENGINE PREFERENCES (DEG/RAD, PRECISION, FRACTION/DECIMAL)
                // =============================================================
                if (showMathEngine) {
                    val formatLabel = if (userPrefs.answerFormat == "DECIMAL") {
                        if (isHindi) "दशमलव" else "Decimal"
                    } else {
                        if (isHindi) "भिन्न (Fraction)" else "Fraction"
                    }
                    val mathSummary = "${userPrefs.angleUnit} • ${userPrefs.decimalPrecision} ${if (isHindi) "अंक" else "digits"} • $formatLabel"

                    CollapsibleSettingsCard(
                        title = if (isHindi) "गणित इंजन सेटिंग्स" else "Math Engine Preferences",
                        subtitle = mathSummary,
                        icon = Icons.Default.Calculate,
                        expanded = isSectionExpanded(SettingsSectionId.MATH_ENGINE),
                        onToggleExpand = { toggleSection(SettingsSectionId.MATH_ENGINE) },
                        modifier = Modifier.testTag("settings_section_math_engine")
                    ) {
                        // Angle Unit (DEG / RAD)
                        Text(
                            text = if (isHindi) "कोण इकाई (Angle Unit — त्रिकोणमिति व कीपैड)" else "Angle Unit (Trigonometry & Keypad)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SettingsChoicePill(
                                label = if (isHindi) "डिग्री (DEG °)" else "Degrees (DEG °)",
                                sublabel = "sin(30) = 0.5",
                                selected = userPrefs.angleUnit == "DEG",
                                onClick = { viewModel.setAngleUnit("DEG") },
                                modifier = Modifier.weight(1f).testTag("settings_angle_deg")
                            )
                            SettingsChoicePill(
                                label = if (isHindi) "रेडियन (RAD π)" else "Radians (RAD π)",
                                sublabel = "sin(1) = 0.8415",
                                selected = userPrefs.angleUnit == "RAD",
                                onClick = { viewModel.setAngleUnit("RAD") },
                                modifier = Modifier.weight(1f).testTag("settings_angle_rad")
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Decimal Precision (2, 4, 6)
                        val piSample = when (userPrefs.decimalPrecision) {
                            2 -> "3.14"
                            6 -> "3.141593"
                            else -> "3.1416"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) "दशमलव सटीकता (Decimal Precision)" else "Decimal Precision",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "π ≈ $piSample",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(2, 4, 6).forEach { digits ->
                                SettingsChoicePill(
                                    label = if (isHindi) "$digits अंक" else "$digits Digits",
                                    selected = userPrefs.decimalPrecision == digits,
                                    onClick = { viewModel.setDecimalPrecision(digits) },
                                    modifier = Modifier.weight(1f).testTag("settings_precision_$digits")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Fraction vs Decimal Answer Format
                        Text(
                            text = if (isHindi) "डिफ़ॉल्ट उत्तर फ़ॉर्मेट (Answer Format)" else "Default Answer Format",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SettingsChoicePill(
                                label = if (isHindi) "भिन्न (Fraction)" else "Fraction (a/b)",
                                sublabel = "3/4 (0.75)",
                                selected = userPrefs.answerFormat == "FRACTION",
                                onClick = { viewModel.setAnswerFormat("FRACTION") },
                                modifier = Modifier.weight(1f).testTag("settings_format_fraction")
                            )
                            SettingsChoicePill(
                                label = if (isHindi) "दशमलव (Decimal)" else "Decimal (0.75)",
                                sublabel = "0.75",
                                selected = userPrefs.answerFormat == "DECIMAL",
                                onClick = { viewModel.setAnswerFormat("DECIMAL") },
                                modifier = Modifier.weight(1f).testTag("settings_format_decimal")
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        Spacer(modifier = Modifier.height(10.dp))

                        // Student (Simple) vs Pro (College) Mode
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isHindi) "प्रो (कॉलेज) गणित मोड" else "Pro (College) Math Mode",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (isHindi) {
                                        "बंद: सरल छात्र मोड (बीजगणित/भिन्न) • चालू: कलन, आव्यूह व लघुगणक प्रीसेट"
                                    } else {
                                        "Off: Simple Student mode • On: Highlights calculus, matrices & log presets"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = userPrefs.isAdvancedMathMode,
                                onCheckedChange = { viewModel.setAdvancedMathMode(it) },
                                modifier = Modifier.testTag("settings_advanced_math_mode_switch")
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        Spacer(modifier = Modifier.height(10.dp))

                        // Compact Symbolic Engine Badges
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            EngineFeatureTagChip(
                                text = if (isHindi) "⚡ झटपट हल" else "⚡ Instant Solve",
                                modifier = Modifier.weight(1f)
                            )
                            EngineFeatureTagChip(
                                text = if (isHindi) "📶 100% ऑफ़लाइन" else "📶 100% Offline",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            EngineFeatureTagChip(
                                text = if (isHindi) "🔒 ज़ीरो क्लाउड डेटा" else "🔒 Zero Cloud Data",
                                modifier = Modifier.weight(1f)
                            )
                            EngineFeatureTagChip(
                                text = if (isHindi) "🌐 द्विभाषी चरण" else "🌐 Bilingual Steps",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // =============================================================
                // 3. LANGUAGE SETTINGS
                // =============================================================
                if (showLanguage) {
                    val solLangLabel = when (userPrefs.solutionLanguage) {
                        "hi" -> "हिंदी"
                        "en" -> "English"
                        else -> "Auto"
                    }
                    CollapsibleSettingsCard(
                        title = if (isHindi) "भाषा और समाधान शैली" else "Language & Explanations",
                        subtitle = "${if (isHindi) "ऐप: हिंदी" else "App: English"} • ${if (isHindi) "हल: $solLangLabel" else "Solutions: $solLangLabel"}",
                        icon = Icons.Default.Language,
                        expanded = isSectionExpanded(SettingsSectionId.LANGUAGE),
                        onToggleExpand = { toggleSection(SettingsSectionId.LANGUAGE) },
                        modifier = Modifier.testTag("settings_section_language")
                    ) {
                        Text(
                            text = if (isHindi) "ऐप इंटरफ़ेस भाषा" else "App Interface Language",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SettingsChoicePill(
                                label = "हिंदी (Hindi)",
                                selected = isHindi,
                                onClick = { viewModel.setLanguage("hi") },
                                modifier = Modifier.weight(1f).testTag("settings_lang_hi")
                            )
                            SettingsChoicePill(
                                label = "English",
                                selected = !isHindi,
                                onClick = { viewModel.setLanguage("en") },
                                modifier = Modifier.weight(1f).testTag("settings_lang_en")
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = if (isHindi) "गणित समाधान की भाषा" else "Step-by-Step Solution Language",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SettingsChoicePill(
                                label = if (isHindi) "स्वतः (Auto)" else "Auto",
                                selected = userPrefs.solutionLanguage == "auto",
                                onClick = { viewModel.setSolutionLanguage("auto") },
                                modifier = Modifier.weight(1f)
                            )
                            SettingsChoicePill(
                                label = "हिंदी",
                                selected = userPrefs.solutionLanguage == "hi",
                                onClick = { viewModel.setSolutionLanguage("hi") },
                                modifier = Modifier.weight(1f)
                            )
                            SettingsChoicePill(
                                label = "English",
                                selected = userPrefs.solutionLanguage == "en",
                                onClick = { viewModel.setSolutionLanguage("en") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // =============================================================
                // 4. FLOATING SMART LENS, WALKTHROUGH & BATTERY STABILITY
                // =============================================================
                if (showSmartLens) {
                    val batteryBadgeText = if (isBatteryUnrestricted) (if (isHindi) "अप्रतिबंधित ✓" else "Unrestricted ✓") else (if (isHindi) "ऑप्टिमाइज़्ड ⚠️" else "Optimized ⚠️")
                    val badgeColor = if (isBatteryUnrestricted) Color(0xFF10B981) else Color(0xFFF59E0B)
                    val bubbleSizeLabel = when {
                        bubbleSizeDp < 50f -> if (isHindi) "छोटा" else "Small"
                        bubbleSizeDp > 62f -> if (isHindi) "बड़ा" else "Large"
                        else -> if (isHindi) "मध्यम" else "Medium"
                    }

                    CollapsibleSettingsCard(
                        title = if (isHindi) "स्मार्ट लेंस और बैकग्राउंड स्थिरता" else "Smart Lens & Background Stability",
                        subtitle = "${(bubbleOpacity * 100).roundToInt()}% • $bubbleSizeLabel • $batteryBadgeText",
                        icon = Icons.Default.BubbleChart,
                        expanded = isSectionExpanded(SettingsSectionId.SMART_LENS),
                        onToggleExpand = { toggleSection(SettingsSectionId.SMART_LENS) },
                        headerTrailing = {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = badgeColor.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f)),
                                modifier = Modifier.testTag("settings_battery_status_badge")
                            ) {
                                Text(
                                    text = if (isBatteryUnrestricted) "✓" else "⚠️",
                                    color = badgeColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        },
                        modifier = Modifier.testTag("settings_section_smart_lens")
                    ) {
                        // Visual Setup Walkthrough Launcher
                        FilledTonalButton(
                            onClick = { activeDialog = SettingsDialogState.SMART_LENS_WALKTHROUGH },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 46.dp)
                                .testTag("settings_smart_lens_walkthrough_btn")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isHindi) "स्मार्ट लेंस विज़ुअल सेटअप गाइड देखें (4 स्टेप)" else "Open Smart Lens Visual Setup Walkthrough",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Live Bubble Preview + Opacity + Size + Reset Position
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val maxSafeOpacity = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    OverlayWindowManager.SAFE_MAX_OVERLAY_ALPHA
                                } else {
                                    1.0f
                                }
                                Text(
                                    text = if (isHindi) "बबल पारदर्शिता: ${(bubbleOpacity * 100).roundToInt()}%" else "Bubble Opacity: ${(bubbleOpacity * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Slider(
                                    value = bubbleOpacity.coerceIn(OverlayWindowManager.MIN_BUBBLE_OPACITY, maxSafeOpacity),
                                    onValueChange = { newVal ->
                                        val clamped = newVal.coerceIn(OverlayWindowManager.MIN_BUBBLE_OPACITY, maxSafeOpacity)
                                        bubbleOpacity = clamped
                                        overlayWindowManager.saveBubbleOpacity(clamped)
                                        FloatingSmartLensService.refreshBubbleAppearanceIfRunning()
                                    },
                                    valueRange = OverlayWindowManager.MIN_BUBBLE_OPACITY..maxSafeOpacity,
                                    modifier = Modifier.testTag("settings_bubble_opacity_slider")
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Box(
                                modifier = Modifier
                                    .size((bubbleSizeDp * 0.85f).coerceIn(36f, 58f).dp)
                                    .alpha(bubbleOpacity)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.radialGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primary,
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                            )
                                        )
                                    )
                                    .border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Σ", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                            }
                        }

                        Text(
                            text = if (isHindi) "बबल आकार (Size)" else "Bubble Size",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                Triple(44f, "छोटा", "Small"),
                                Triple(56f, "मध्यम", "Medium"),
                                Triple(68f, "बड़ा", "Large")
                            ).forEach { (dpVal, hiLbl, enLbl) ->
                                SettingsChoicePill(
                                    label = if (isHindi) hiLbl else enLbl,
                                    selected = kotlin.math.abs(bubbleSizeDp - dpVal) < 4f,
                                    onClick = {
                                        bubbleSizeDp = dpVal
                                        overlayWindowManager.saveBubbleSizeDp(dpVal)
                                        FloatingSmartLensService.refreshBubbleAppearanceIfRunning()
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 10.dp)
                                ) {
                                    Text(
                                        text = if (isHindi) "बबल ऑटो-स्नैप (किनारे से सुरक्षित)" else "Gesture-Safe Edge Snap",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (isHindi) {
                                            if (edgeSnapEnabled) {
                                                "चालू: बबल बैक-स्वाइप ज़ोन से दूर सुरक्षित किनारे पर रुकता है।"
                                            } else {
                                                "बंद (फ्री-फ्लोट): बबल स्क्रीन पर जहाँ छोड़ेंगे वहीं रहेगा।"
                                            }
                                        } else {
                                            if (edgeSnapEnabled) {
                                                "On: Bubble snaps cleanly inside back-swipe safe margins."
                                            } else {
                                                "Off (Free Float): Bubble stays exactly where you release it."
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = edgeSnapEnabled,
                                    onCheckedChange = { enabled ->
                                        edgeSnapEnabled = enabled
                                        overlayWindowManager.saveEdgeSnapEnabled(enabled)
                                        FloatingSmartLensService.refreshBubbleAppearanceIfRunning()
                                    },
                                    modifier = Modifier.testTag("settings_bubble_edge_snap_switch")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                overlayWindowManager.resetBubblePosition()
                                FloatingSmartLensService.refreshBubbleAppearanceIfRunning(resetPosition = true)
                                Toast.makeText(
                                    context,
                                    if (isHindi) "बबल की स्थिति रीसेट कर दी गई" else "Bubble position reset to default",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .testTag("settings_reset_bubble_pos_btn")
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isHindi) "बबल पोज़िशन रीसेट करें" else "Reset Bubble Position")
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        Spacer(modifier = Modifier.height(10.dp))

                        // Battery Optimization Status & OEM Guide
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isHindi) "बैटरी बैकग्राउंड स्थिति" else "Battery Background Status",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = badgeColor.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = batteryBadgeText,
                                    color = badgeColor,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (hasOemAutoStart) {
                                OutlinedButton(
                                    onClick = {
                                        val opened = InputIntelligenceManager.OEMAutoStartHelper.openOEMAutoStartSettings(context)
                                        if (!opened) {
                                            Toast.makeText(
                                                context,
                                                if (isHindi) "ऑटो-स्टार्ट मेन्यू उपलब्ध नहीं है" else "Auto-start settings not available",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 46.dp).testTag("settings_oem_autostart_btn"),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isHindi) "ऑटो-स्टार्ट" else "Auto-Start", fontSize = 12.sp, maxLines = 1)
                                }
                            }
                            FilledTonalButton(
                                onClick = {
                                    val opened = InputIntelligenceManager.OEMAutoStartHelper.openBatterySettings(context)
                                    if (!opened) {
                                        Toast.makeText(
                                            context,
                                            if (isHindi) "बैटरी सेटिंग्स नहीं खुल सकीं" else "Unable to open battery settings",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 46.dp).testTag("settings_battery_optimization_btn"),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    if (isBatteryUnrestricted) Icons.Default.CheckCircle else Icons.Default.Bolt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isHindi) "बैटरी सेटिंग्स" else "Battery Settings",
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                        }

                        TextButton(
                            onClick = { activeDialog = SettingsDialogState.BATTERY_HOW_TO },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_battery_how_to_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isHindi) "कैसे सेट करें? (फ़ोन ब्रांड के अनुसार स्टेप गाइड)" else "How to set Unrestricted? (Step-by-Step Guide)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // =============================================================
                // 5. AUTO-DELETE HISTORY, BACKUP & PRIVACY COMPLIANCE
                // =============================================================
                if (showBackupPrivacy) {
                    val autoDeleteSummary = if (userPrefs.autoDeleteHistoryEnabled) {
                        if (isHindi) "ऑटो-डिलीट: ${userPrefs.autoDeleteHistoryDays} दिन • बैकअप" else "Auto-Delete: ${userPrefs.autoDeleteHistoryDays}d • Backup"
                    } else {
                        if (isHindi) "ऑटो-डिलीट: बंद • बैकअप व प्राइवेसी" else "Auto-Delete: Off • Backup & Privacy"
                    }

                    CollapsibleSettingsCard(
                        title = if (isHindi) "इतिहास सफाई, बैकअप और प्राइवेसी" else "History Cleanup, Backup & Privacy",
                        subtitle = autoDeleteSummary,
                        icon = Icons.Default.Security,
                        expanded = isSectionExpanded(SettingsSectionId.BACKUP_PRIVACY),
                        onToggleExpand = { toggleSection(SettingsSectionId.BACKUP_PRIVACY) },
                        modifier = Modifier.testTag("settings_section_backup_privacy")
                    ) {
                        // Time-Based Auto-Delete History Switch + Day Options
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isHindi) "पुराना इतिहास स्वतः हटाएँ (Auto-Delete)" else "Auto-Delete Old History",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (isHindi)
                                        "चुने गए दिनों से पुराने हल स्वतः हटेंगे (पसंदीदा ★ हमेशा सुरक्षित रहेंगे)"
                                    else
                                        "Automatically cleans history older than chosen days (Favorites ★ stay safe)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = userPrefs.autoDeleteHistoryEnabled,
                                onCheckedChange = { enabled ->
                                    viewModel.setAutoDeleteHistory(enabled, userPrefs.autoDeleteHistoryDays)
                                    Toast.makeText(
                                        context,
                                        if (enabled) {
                                            if (isHindi) "${userPrefs.autoDeleteHistoryDays} दिन बाद स्वतः सफाई चालू की गई"
                                            else "Auto-delete enabled (${userPrefs.autoDeleteHistoryDays} days)"
                                        } else {
                                            if (isHindi) "स्वतः इतिहास सफाई बंद की गई" else "Auto-delete history turned off"
                                        },
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                modifier = Modifier.testTag("settings_auto_delete_switch")
                            )
                        }

                        if (userPrefs.autoDeleteHistoryEnabled) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(7, 15, 30, 90).forEach { days ->
                                    SettingsChoicePill(
                                        label = if (isHindi) "$days दिन" else "${days}d",
                                        selected = userPrefs.autoDeleteHistoryDays == days,
                                        onClick = {
                                            viewModel.setAutoDeleteHistory(true, days)
                                            Toast.makeText(
                                                context,
                                                if (isHindi) "$days दिन से पुराना इतिहास स्वतः हटेगा" else "History older than $days days will auto-delete",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        },
                                        modifier = Modifier.weight(1f).testTag("settings_auto_delete_days_$days")
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        Spacer(modifier = Modifier.height(10.dp))

                        // Backup & Restore (System File Picker)
                        Text(
                            text = if (isHindi) "बैकअप और एक्सपोर्ट" else "Backup & Export",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = backupActions.exportJson,
                                enabled = !backupActions.isBusy,
                                modifier = Modifier.weight(1f).heightIn(min = 46.dp).testTag("settings_export_json_btn"),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(if (isHindi) "बैकअप सहेजें" else "Save Backup", fontSize = 12.sp, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = backupActions.exportCsv,
                                enabled = !backupActions.isBusy,
                                modifier = Modifier.weight(1f).heightIn(min = 46.dp).testTag("settings_export_csv_btn"),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(if (isHindi) "CSV एक्सपोर्ट" else "Export CSV", fontSize = 12.sp, maxLines = 1)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        FilledTonalButton(
                            onClick = backupActions.importJson,
                            enabled = !backupActions.isBusy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp).testTag("settings_import_json_btn"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isHindi) "बैकअप फ़ाइल से रिस्टोर करें" else "Restore from Backup File", fontWeight = FontWeight.SemiBold)
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        Spacer(modifier = Modifier.height(10.dp))

                        // Legal & Privacy (ALWAYS opens in-app offline viewer first; optional online link inside)
                        OutlinedButton(
                            onClick = { activeDialog = SettingsDialogState.DATA_ROUTING },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isHindi) "ऑफ़लाइन गोपनीयता व सुरक्षा विवरण" else "Offline Privacy & Security Details", fontSize = 12.5.sp)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { activeDialog = SettingsDialogState.PRIVACY_POLICY },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_online_privacy_link"),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Policy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(if (isHindi) "गोपनीयता नीति" else "Privacy Policy", fontSize = 12.sp, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { activeDialog = SettingsDialogState.TERMS_OF_USE },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_online_terms_link"),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Gavel, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(if (isHindi) "उपयोग की शर्तें" else "Terms of Use", fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }

                // =============================================================
                // 6. DEDICATED DANGER ZONE (SEPARATED FROM NORMAL SETTINGS)
                // =============================================================
                if (showDangerZone) {
                    Spacer(modifier = Modifier.height(4.dp))
                    DangerZoneCard(
                        isHindi = isHindi,
                        onClearAllClick = { activeDialog = SettingsDialogState.CLEAR_ALL_CONFIRM }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    SettingsDialogsHost(
        activeDialog = activeDialog,
        isHindi = isHindi,
        hasOverlay = permissionState.hasOverlay,
        hasAccessibility = permissionState.hasAccessibility,
        onDismiss = { activeDialog = SettingsDialogState.NONE },
        onConfirmClearAll = {
            viewModel.clearAllLocalData()
            Toast.makeText(
                context,
                if (isHindi) "सारा स्थानीय डेटा, कस्टम सूत्र और कैश PDF साफ़ कर दिए गए"
                else "All local data, custom formulas, and cached PDFs cleared",
                Toast.LENGTH_LONG
            ).show()
        }
    )
}
