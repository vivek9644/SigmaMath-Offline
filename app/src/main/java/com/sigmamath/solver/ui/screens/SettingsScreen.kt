package com.sigmamath.solver.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.sigmamath.solver.lens.InputIntelligenceManager
import com.sigmamath.solver.ui.components.rememberBackupExportActions
import com.sigmamath.solver.ui.viewmodel.MathViewModel

private enum class SettingsDialogState {
    NONE,
    DATA_ROUTING,
    PRIVACY_POLICY,
    TERMS_OF_USE,
    CLEAR_ALL_CONFIRM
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
    val language by viewModel.language.collectAsState()
    val isHindi = language == "hi"
    val userPrefs by viewModel.userPreferences.collectAsState()

    var activeDialog by remember { mutableStateOf(SettingsDialogState.NONE) }
    val backupActions = rememberBackupExportActions(viewModel = viewModel, isHindi = isHindi)
    val hasOemAutoStart = remember { InputIntelligenceManager.OEMAutoStartHelper.hasOEMAutoStartSupport() }
    var isBatteryUnrestricted by remember {
        mutableStateOf(InputIntelligenceManager.OEMAutoStartHelper.isBatteryOptimizationIgnored(context))
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        isBatteryUnrestricted = InputIntelligenceManager.OEMAutoStartHelper.isBatteryOptimizationIgnored(context)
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
            // App Top Bar (Consistent with SolverScreen and SmartLensScreen)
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
                            text = if (isHindi) "सेटिंग्स एवं विन्यास" else "Settings & Configuration",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                        .clickable {
                            viewModel.setLanguage(if (isHindi) "en" else "hi")
                        }
                        .testTag("language_toggle_settings")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(
                            horizontal = 8.dp,
                            vertical = 4.dp
                        )
                    ) {
                        Icon(
                            Icons.Default.Translate,
                            contentDescription = "Language",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isHindi) "हिंदी" else "English",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = horizontalPadding, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 1. Solution Language Card (समाधान भाषा)
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                        .testTag("ai_language_settings_card")
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Translate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isHindi) "समाधान भाषा" else "Solution Language",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isHindi) "चरणबद्ध समाधान प्राप्त करने की भाषा (बाय डिफ़ॉल्ट ऑटो)" else "Select language for step-by-step solutions (Auto by default)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        val currentSolutionLang = userPrefs.solutionLanguage.ifBlank { "auto" }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Auto Option (Default)
                            OutlinedButton(
                                onClick = { viewModel.setSolutionLanguage("auto") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                border = if (currentSolutionLang == "auto") BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                colors = if (currentSolutionLang == "auto") ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                    contentColor = MaterialTheme.colorScheme.primary
                                ) else ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (isHindi) "ऑटो" else "Auto",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (currentSolutionLang == "auto") FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }

                            // Hindi Option
                            OutlinedButton(
                                onClick = { viewModel.setSolutionLanguage("hi") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                border = if (currentSolutionLang == "hi") BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                colors = if (currentSolutionLang == "hi") ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                    contentColor = MaterialTheme.colorScheme.primary
                                ) else ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "हिंदी",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (currentSolutionLang == "hi") FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }

                            // English Option
                            OutlinedButton(
                                onClick = { viewModel.setSolutionLanguage("en") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                border = if (currentSolutionLang == "en") BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                colors = if (currentSolutionLang == "en") ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                    contentColor = MaterialTheme.colorScheme.primary
                                ) else ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "English",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (currentSolutionLang == "en") FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Display Theme Mode Card (System, Light, Dark)
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                        .testTag("theme_settings_card")
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.BrightnessMedium,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isHindi) "थीम मोड" else "Theme Mode",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isHindi) "लाइट, डार्क या सिस्टम थीम चुनें" else "Choose light, dark, or system default theme",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val currentMode = userPrefs.themeMode

                            // System Option
                            OutlinedButton(
                                onClick = { viewModel.setThemeMode("system") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                border = if (currentMode == "system") BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                colors = if (currentMode == "system") ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                    contentColor = MaterialTheme.colorScheme.primary
                                ) else ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Default.SettingsBrightness, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (isHindi) "सिस्टम" else "System",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (currentMode == "system") FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }

                            // Light Option
                            OutlinedButton(
                                onClick = { viewModel.setThemeMode("light") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                border = if (currentMode == "light") BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                colors = if (currentMode == "light") ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                    contentColor = MaterialTheme.colorScheme.primary
                                ) else ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Default.LightMode, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (isHindi) "लाइट" else "Light",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (currentMode == "light") FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }

                            // Dark Option
                            OutlinedButton(
                                onClick = { viewModel.setThemeMode("dark") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                border = if (currentMode == "dark") BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                colors = if (currentMode == "dark") ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                    contentColor = MaterialTheme.colorScheme.primary
                                ) else ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Default.DarkMode, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (isHindi) "डार्क" else "Dark",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (currentMode == "dark") FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Pure Offline Symbolic Math Engine Info
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isHindi) "ऑन-डिवाइस सिंबॉलिक इंजन (Offline-First)" else "On-Device Symbolic Engine (Offline-First)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isHindi)
                                "SigmaMath बिना किसी इंटरनेट, क्लाउड सर्वर या API टोकन के < 30ms में डिवाइस पर ही अंकगणित, बीजगणित, त्रिकोणमिति, आव्यूह, लघुगणक, कैलकुलस और 2D/3D ग्राफ़ हल करता है।"
                            else
                                "SigmaMath computes arithmetic, algebra, trigonometry, matrices, logarithms, calculus, and 2D/3D graphs strictly on-device in under 30ms without internet or servers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Verified,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isHindi)
                                        "ऑफ़लाइन-फर्स्ट सिंबॉलिक इंजन • ऑन-डिवाइस ML Kit OCR • शून्य विज्ञापन/ट्रैकिंग"
                                    else
                                        "Offline-First Symbolic Engine • On-Device ML Kit OCR • Zero Ads or Tracking",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 3.5 Background Stability & Battery Card (Moved from Lens Screen)
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                        .testTag("background_stability_card")
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.BatteryChargingFull,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isHindi) "बैकग्राउंड स्थिरता (Smart Lens)" else "Background Stability (Smart Lens)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isHindi)
                                "फ़्लोटिंग स्मार्ट लेंस को बैकग्राउंड में बिना रुकावट सक्रिय रखने के लिए ऐप बैटरी उपयोग को 'Unrestricted' सेट करें।"
                            else
                                "Set app battery usage to Unrestricted so your system does not pause the floating Smart Lens in the background.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 18.sp
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (hasOemAutoStart) {
                                OutlinedButton(
                                    onClick = {
                                        val opened = InputIntelligenceManager.OEMAutoStartHelper.openOEMAutoStartSettings(context)
                                        if (!opened) {
                                            Toast.makeText(
                                                context,
                                                if (isHindi) "ऑटो-स्टार्ट मेन्यू उपलब्ध नहीं है" else "Auto-start settings not available on this device",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_oem_autostart_btn"),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = if (isHindi) "ऑटो-स्टार्ट" else "Auto-Start",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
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
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = if (isBatteryUnrestricted)
                                        MaterialTheme.colorScheme.primaryContainer
                                    else
                                        MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if (isBatteryUnrestricted)
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    else
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_battery_optimization_btn"),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    if (isBatteryUnrestricted) Icons.Default.CheckCircle else Icons.Default.Bolt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (isBatteryUnrestricted)
                                        (if (isHindi) "बैटरी छूट प्राप्त ✓" else "Unrestricted ✓")
                                    else
                                        (if (isHindi) "बैटरी सेटिंग्स" else "Battery Settings"),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // 4. Legal & Privacy Card (कानूनी और प्राइवेसी)
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                        .testTag("legal_privacy_card")
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isHindi) "कानूनी एवं प्राइवेसी (Legal & Privacy)" else "Legal & Privacy Compliance",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(verticalAlignment = Alignment.Top) {
                                    Icon(
                                        Icons.Default.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp).padding(top = 2.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isHindi)
                                            "गोपनीयता घोषणा: SigmaMath ऑफ़लाइन-फ़र्स्ट शैक्षणिक ऐप है। सभी प्रश्न व स्कैन डिवाइस पर ही हल होते हैं; नेटवर्क अनुमति का उपयोग केवल आवश्यक सर्विस/मॉड्यूल अपडेट के लिए होता है और कोई व्यक्तिगत डेटा बाहर नहीं भेजा जाता।"
                                        else
                                            "Privacy Guarantee: SigmaMath is an offline-first educational math tool. All solving and scans run locally; network access is permitted solely for service/module updates with zero personal data collection.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        lineHeight = 18.sp
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Data Routing Summary Button
                        OutlinedButton(
                            onClick = { activeDialog = SettingsDialogState.DATA_ROUTING },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Icon(Icons.Default.Route, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isHindi) "डेटा सुरक्षा व रूटिंग विवरण" else "Data Security & Routing Details",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Privacy Policy Button (opens Online Privacy Policy directly; falls back to local dialog if unavailable)
                            OutlinedButton(
                                onClick = {
                                    runCatching { uriHandler.openUri(privacyPolicyUrl) }
                                        .onFailure { activeDialog = SettingsDialogState.PRIVACY_POLICY }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_online_privacy_link"),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    Icons.Default.Policy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (isHindi) "प्राइवेसी पॉलिसी" else "Privacy Policy",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    Icons.Default.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }

                            // Terms of Use Button (opens Online Terms directly; falls back to local dialog if unavailable)
                            OutlinedButton(
                                onClick = {
                                    runCatching { uriHandler.openUri(termsOfServiceUrl) }
                                        .onFailure { activeDialog = SettingsDialogState.TERMS_OF_USE }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_online_terms_link"),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    Icons.Default.Gavel,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (isHindi) "उपयोग की शर्तें" else "Terms of Use",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    Icons.Default.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                // 5. Data Management & Reset (DPDP Act 2023 Compliance)
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                        .testTag("data_management_card")
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Storage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isHindi) "डेटा प्रबंधन (DPDP Act 2023)" else "Data Management (DPDP Act 2023)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isHindi)
                                "🔒 लोकल-फ़र्स्ट प्राइवेसी: आपके सभी हल किए गए गणितीय प्रश्न केवल आपके फ़ोन के स्थानीय डेटाबेस (Room SQLite) में रहते हैं। सर्वर पर कोई डेटा स्टोर नहीं होता।"
                            else
                                "🔒 Local-First Privacy: All solved math problems reside exclusively in your local on-device database (Room SQLite). Zero data is stored on remote servers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 18.sp
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = backupActions.exportJson,
                                enabled = !backupActions.isBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_export_json_btn"),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    Icons.Default.CloudDownload,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (isHindi) "JSON बैकअप" else "Backup JSON",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }

                            OutlinedButton(
                                onClick = backupActions.exportCsv,
                                enabled = !backupActions.isBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_export_csv_btn"),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    Icons.Default.TableChart,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (isHindi) "CSV एक्सपोर्ट" else "Export CSV",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        FilledTonalButton(
                            onClick = backupActions.importJson,
                            enabled = !backupActions.isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_import_json_btn"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isHindi) "JSON बैकअप से रिस्टोर करें" else "Restore from JSON Backup",
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { activeDialog = SettingsDialogState.CLEAR_ALL_CONFIRM },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_clear_all_btn"),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isHindi) "सभी सहेजे गए समाधान हटाएँ (Clear All)" else "Clear All Saved Solutions")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    when (activeDialog) {
        SettingsDialogState.NONE -> Unit

        SettingsDialogState.DATA_ROUTING -> {
            AlertDialog(
                onDismissRequest = { activeDialog = SettingsDialogState.NONE },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Route, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isHindi) "ऑफ़लाइन डेटा आर्किटेक्चर" else "Offline Data Architecture")
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = if (isHindi) "1. ऑन-डिवाइस ऑफ़लाइन-फर्स्ट सिंबॉलिक इंजन" else "1. On-Device Offline-First Symbolic Engine",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isHindi)
                                    "सभी समीकरण, बीजगणित, त्रिकोणमिति, आव्यूह, कैलकुलस और ग्राफ़ सीधे आपके फ़ोन पर बिना किसी इंटरनेट या सर्वर कॉल के < 30ms में हल किए जाते हैं।"
                                else
                                    "All algebra, calculus, trigonometry, matrices, and graphs are solved directly on your device via deterministic symbolic rules in under 30ms with zero internet calls.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = if (isHindi) "2. ऑन-डिवाइस कैमरा OCR व स्थानीय डेटाबेस" else "2. On-Device ML Kit OCR & Local Database",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isHindi)
                                    "कैमरा व गैलरी OCR ऑन-डिवाइस ML Kit द्वारा प्रोसेस होता है और सहेजा गया इतिहास केवल आपके डिवाइस की Room SQLite मेमोरी में रहता है।"
                                else
                                    "Camera and gallery recognition run locally via on-device ML Kit OCR, and saved history stays strictly in your local Room SQLite database.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = if (isHindi) "3. बैंकिंग व क्लिपबोर्ड गोपनीयता शील्ड (स्वतः सक्रिय)" else "3. Banking & Clipboard Privacy Shield (Always Active)",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isHindi)
                                    "GPay, PhonePe, Paytm व बैंकिंग ऐप्स में स्मार्ट लेंस स्वतः छिप जाता है और OTP, कार्ड नंबर या पासवर्ड कभी कैप्चर नहीं होते।"
                                else
                                    "Smart Lens automatically hides over GPay, PhonePe, Paytm & banking apps, and never captures OTPs, card numbers, or passwords.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            },
                confirmButton = {
                    Button(onClick = { activeDialog = SettingsDialogState.NONE }) {
                        Text(if (isHindi) "समझ गया" else "Got It")
                    }
                }
            )
        }

        SettingsDialogState.PRIVACY_POLICY -> {
            AlertDialog(
                onDismissRequest = { activeDialog = SettingsDialogState.NONE },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Policy, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isHindi) "प्राइवेसी पॉलिसी" else "Privacy Policy")
                    }
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (isHindi)
                                "• ऑफ़लाइन समाधान व अपडेट अनुमति: सभी गणितीय हल और OCR डिवाइस पर ही चलते हैं। इंटरनेट अनुमति केवल ऑन-डिवाइस ML Kit (जैसे पहली बार हैंडराइटिंग मॉडल) या सिस्टम मॉड्यूल अपडेट के लिए है — आपका कोई डेटा बाहर नहीं भेजा जाता।\n\n" +
                                "• लोकल-फ़र्स्ट डेटाबेस: सभी इतिहास और समाधान केवल आपके डिवाइस में Room SQLite में रहते हैं जिन्हें आप कभी भी 'Clear All' कर सकते हैं।\n\n" +
                                "• सुरक्षित स्मार्ट लेंस: बैंकिंग व वित्तीय ऐप्स में फ़्लोटिंग लेंस स्वतः छिप जाता है।\n\n" +
                                "• कोई विज्ञापन ट्रैकिंग नहीं: हम किसी भी प्रकार का एनालिटिक्स, विज्ञापन SDK या डेटा संग्रह उपयोग नहीं करते।\n\n" +
                                "• गोपनीयता संपर्क (Support): ramlalkapur420@gmail.com"
                            else
                                "• Offline-First & Service Updates: All math solving and OCR run locally on your device. Internet access is permitted solely for downloading/updating on-device ML Kit models (such as Digital Ink handwriting packs) or system service components—never to upload your equations or scans.\n\n" +
                                "• Local-First Storage: All solution history resides exclusively in your on-device Room SQLite database with one-click erasure.\n\n" +
                                "• Safe Smart Lens: Floating lens automatically shields financial & banking apps.\n\n" +
                                "• No Ad Tracking: Zero analytics, tracking SDKs, or external data sharing.\n\n" +
                                "• Privacy & Support Contact: ramlalkapur420@gmail.com",
                            style = MaterialTheme.typography.bodyMedium,
                            lineHeight = 20.sp
                        )

                        OutlinedButton(
                            onClick = {
                                runCatching { uriHandler.openUri(privacyPolicyUrl) }
                            },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().testTag("dialog_online_privacy_link")
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = privacyPolicyUrl,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = { activeDialog = SettingsDialogState.NONE }) {
                        Text(if (isHindi) "बंद करें" else "Close")
                    }
                }
            )
        }

        SettingsDialogState.TERMS_OF_USE -> {
            AlertDialog(
                onDismissRequest = { activeDialog = SettingsDialogState.NONE },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Gavel, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isHindi) "उपयोग की शर्तें (Terms)" else "Terms of Service")
                    }
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (isHindi)
                                "• ऑफ़लाइन शैक्षणिक उपकरण: SigmaMath एक स्वतंत्र ऑन-डिवाइस गणित शिक्षण एवं अभ्यास सहायक है।\n\n" +
                                "• डेटा गोपनीयता: आपके सभी समीकरण और कैमरा स्कैन केवल आपके फ़ोन पर प्रोसेस होते हैं।\n\n" +
                                "• शैक्षणिक सत्यापन: दिए गए चरण और उत्तर सीखने व अभ्यास में सहायता के लिए हैं।"
                            else
                                "• Educational Tool: SigmaMath is an independent on-device math study and practice assistant.\n\n" +
                                "• Data Privacy: All equations and camera scans are processed strictly locally on your device.\n\n" +
                                "• Educational Use: Step-by-step solutions are provided to assist study, practice, and verification.",
                            style = MaterialTheme.typography.bodyMedium,
                            lineHeight = 20.sp
                        )

                        OutlinedButton(
                            onClick = {
                                runCatching { uriHandler.openUri(termsOfServiceUrl) }
                            },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().testTag("dialog_online_terms_link")
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = termsOfServiceUrl,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = { activeDialog = SettingsDialogState.NONE }) {
                        Text(if (isHindi) "बंद करें" else "Close")
                    }
                }
            )
        }

        SettingsDialogState.CLEAR_ALL_CONFIRM -> {
            AlertDialog(
                onDismissRequest = { activeDialog = SettingsDialogState.NONE },
                icon = {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(32.dp)
                    )
                },
                title = {
                    Text(
                        text = if (isHindi) "चेतावनी: पूरा डेटा हटाएँ?" else "Warning: Clear All Data?",
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isHindi)
                                "क्या आप वाकई इस डिवाइस से अपना पूरा स्थानीय डेटा स्थायी रूप से हटाना चाहते हैं? इसमें शामिल हैं:"
                            else
                                "Are you sure you want to permanently erase all local data from this device? This will remove:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (isHindi)
                                    "• सभी सहेजे गए गणितीय हल और पसंदीदा इतिहास\n• आपके बनाए गए सभी कस्टम सूत्र\n• सभी सूत्र बुकमार्क\n• कैश की गई एक्सपोर्टेड PDF फ़ाइलें"
                                else
                                    "• All saved math solutions & favorite history\n• All user-created custom formulas\n• All saved formula bookmarks\n• Cached exported PDF files",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 19.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Text(
                            text = if (isHindi)
                                "यह क्रिया पूर्ववत (Undo) नहीं की जा सकती। यदि चाहें तो पहले ऊपर से JSON बैकअप सहेज लें।"
                            else
                                "This action cannot be undone. Consider saving a JSON backup above before proceeding.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.clearAllLocalData()
                            activeDialog = SettingsDialogState.NONE
                            Toast.makeText(
                                context,
                                if (isHindi) "सारा स्थानीय डेटा, कस्टम सूत्र और कैश PDF साफ़ कर दिए गए"
                                else "All local data, custom formulas, and cached PDFs cleared",
                                Toast.LENGTH_LONG
                            ).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("confirm_clear_all_yes_btn")
                    ) {
                        Text(
                            text = if (isHindi) "हाँ, हटाएँ (Yes)" else "Yes, Delete All",
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = { activeDialog = SettingsDialogState.NONE },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("confirm_clear_all_cancel_btn")
                    ) {
                        Text(if (isHindi) "नहीं / रद्द करें" else "No / Cancel")
                    }
                }
            )
        }
    }
}
