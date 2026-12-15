package com.sigmamath.solver.ui.screens

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sigmamath.solver.R
import com.sigmamath.solver.lens.InputIntelligenceManager
import com.sigmamath.solver.lens.OverlayWindowManager
import com.sigmamath.solver.lens.SmartLensManager
import com.sigmamath.solver.ui.components.CollapsibleSettingsCard
import com.sigmamath.solver.ui.components.DangerZoneCard
import com.sigmamath.solver.ui.components.EngineFeatureTagChip
import com.sigmamath.solver.ui.components.SettingsChoicePill
import com.sigmamath.solver.ui.components.SettingsDialogState
import com.sigmamath.solver.ui.components.SettingsDialogsHost
import com.sigmamath.solver.ui.components.SettingsSearchBar
import com.sigmamath.solver.ui.components.rememberBackupExportActions
import com.sigmamath.solver.ui.viewmodel.MathViewModel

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
    val language by viewModel.language.collectAsStateWithLifecycle()
    val isHindi = language == "hi"
    val userPrefs by viewModel.userPreferences.collectAsStateWithLifecycle()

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

    BackHandler(enabled = searchQuery.isNotBlank()) {
        searchQuery = ""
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
                            TextButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(if (isHindi) "खोज साफ़ करें" else "Clear search")
                            }
                        }
                    }
                }

                // 1. APPEARANCE, AMOLED BLACK & CUSTOM TYPOGRAPHY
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
                                leadingDotColor = Color.White,
                                modifier = Modifier.weight(1f).testTag("theme_mode_light")
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SettingsChoicePill(
                                label = if (isHindi) "डार्क स्लेट" else "Dark Slate",
                                selected = userPrefs.themeMode == "dark",
                                onClick = { viewModel.setThemeMode("dark") },
                                leadingDotColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f).testTag("theme_mode_dark")
                            )
                            SettingsChoicePill(
                                label = if (isHindi) "AMOLED ब्लैक" else "AMOLED Black",
                                sublabel = if (isHindi) "गहरा काला • बैटरी बचत" else "True Black • Battery Saver",
                                selected = userPrefs.themeMode == "amoled",
                                onClick = { viewModel.setThemeMode("amoled") },
                                leadingDotColor = Color.Black,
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

                // 2. MATH ENGINE PREFERENCES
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

                // 3. LANGUAGE SETTINGS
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
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_sol_lang_auto")
                            )
                            SettingsChoicePill(
                                label = "हिंदी",
                                selected = userPrefs.solutionLanguage == "hi",
                                onClick = { viewModel.setSolutionLanguage("hi") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_sol_lang_hi")
                            )
                            SettingsChoicePill(
                                label = "English",
                                selected = userPrefs.solutionLanguage == "en",
                                onClick = { viewModel.setSolutionLanguage("en") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_sol_lang_en")
                            )
                        }
                    }
                }

                // 4. FLOATING SMART LENS, WALKTHROUGH & BATTERY STABILITY
                if (showSmartLens) {
                    SmartLensSettingsSection(
                        isHindi = isHindi,
                        expanded = isSectionExpanded(SettingsSectionId.SMART_LENS),
                        onToggleExpand = { toggleSection(SettingsSectionId.SMART_LENS) },
                        isBatteryUnrestricted = isBatteryUnrestricted,
                        hasOemAutoStart = hasOemAutoStart,
                        bubbleOpacity = bubbleOpacity,
                        onBubbleOpacityChange = { bubbleOpacity = it },
                        bubbleSizeDp = bubbleSizeDp,
                        onBubbleSizeChange = { bubbleSizeDp = it },
                        edgeSnapEnabled = edgeSnapEnabled,
                        onEdgeSnapChange = { edgeSnapEnabled = it },
                        overlayWindowManager = overlayWindowManager,
                        onOpenBatteryHowTo = { activeDialog = SettingsDialogState.BATTERY_HOW_TO }
                    )
                }

                // 5. AUTO-DELETE HISTORY, BACKUP & PRIVACY COMPLIANCE
                if (showBackupPrivacy) {
                    BackupAndPrivacySettingsSection(
                        isHindi = isHindi,
                        expanded = isSectionExpanded(SettingsSectionId.BACKUP_PRIVACY),
                        onToggleExpand = { toggleSection(SettingsSectionId.BACKUP_PRIVACY) },
                        userPrefs = userPrefs,
                        backupActions = backupActions,
                        onSetAutoDeleteHistory = { enabled, days ->
                            viewModel.setAutoDeleteHistory(enabled, days)
                        },
                        onOpenDataRouting = { activeDialog = SettingsDialogState.DATA_ROUTING },
                        onOpenPrivacyPolicy = { activeDialog = SettingsDialogState.PRIVACY_POLICY },
                        onOpenTermsOfUse = { activeDialog = SettingsDialogState.TERMS_OF_USE }
                    )
                }

                // 6. DEDICATED DANGER ZONE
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
