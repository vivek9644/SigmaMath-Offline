package com.sigmamath.solver.ui.screens

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BubbleChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sigmamath.solver.data.local.UserPreferences
import com.sigmamath.solver.lens.FloatingSmartLensService
import com.sigmamath.solver.lens.InputIntelligenceManager
import com.sigmamath.solver.lens.OverlayWindowManager
import com.sigmamath.solver.ui.components.BackupExportActions
import com.sigmamath.solver.ui.components.CollapsibleSettingsCard
import com.sigmamath.solver.ui.components.SettingsChoicePill
import kotlin.math.roundToInt

@Composable
internal fun SmartLensSettingsSection(
    isHindi: Boolean,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    isBatteryUnrestricted: Boolean,
    hasOemAutoStart: Boolean,
    bubbleOpacity: Float,
    onBubbleOpacityChange: (Float) -> Unit,
    bubbleSizeDp: Float,
    onBubbleSizeChange: (Float) -> Unit,
    edgeSnapEnabled: Boolean,
    onEdgeSnapChange: (Boolean) -> Unit,
    overlayWindowManager: OverlayWindowManager,
    onOpenWalkthrough: () -> Unit,
    onOpenBatteryHowTo: () -> Unit
) {
    val context = LocalContext.current
    val batteryBadgeText = if (isBatteryUnrestricted) {
        if (isHindi) "अप्रतिबंधित ✓" else "Unrestricted ✓"
    } else {
        if (isHindi) "ऑप्टिमाइज़्ड ⚠️" else "Optimized ⚠️"
    }
    val badgeColor = if (isBatteryUnrestricted) {
        MaterialTheme.colorScheme.tertiary
    } else {
        MaterialTheme.colorScheme.secondary
    }
    val bubbleSizeLabel = when {
        bubbleSizeDp < 50f -> if (isHindi) "छोटा" else "Small"
        bubbleSizeDp > 62f -> if (isHindi) "बड़ा" else "Large"
        else -> if (isHindi) "मध्यम" else "Medium"
    }

    CollapsibleSettingsCard(
        title = if (isHindi) "स्मार्ट लेंस और बैकग्राउंड स्थिरता" else "Smart Lens & Background Stability",
        subtitle = "${(bubbleOpacity * 100).roundToInt()}% • $bubbleSizeLabel • $batteryBadgeText",
        icon = Icons.Default.BubbleChart,
        expanded = expanded,
        onToggleExpand = onToggleExpand,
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
        FilledTonalButton(
            onClick = onOpenWalkthrough,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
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
                        onBubbleOpacityChange(clamped)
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
                    .border(1.5.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("Σ", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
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
                        onBubbleSizeChange(dpVal)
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
                        onEdgeSnapChange(enabled)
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
                .heightIn(min = 48.dp)
                .testTag("settings_reset_bubble_pos_btn")
        ) {
            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isHindi) "बबल पोज़िशन रीसेट करें" else "Reset Bubble Position")
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        Spacer(modifier = Modifier.height(10.dp))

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
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("settings_oem_autostart_btn"),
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
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("settings_battery_optimization_btn"),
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
            onClick = onOpenBatteryHowTo,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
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

@Composable
internal fun BackupAndPrivacySettingsSection(
    isHindi: Boolean,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    userPrefs: UserPreferences,
    backupActions: BackupExportActions,
    onSetAutoDeleteHistory: (Boolean, Int) -> Unit,
    onOpenDataRouting: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenTermsOfUse: () -> Unit
) {
    val context = LocalContext.current
    val autoDeleteSummary = if (userPrefs.autoDeleteHistoryEnabled) {
        if (isHindi) "ऑटो-डिलीट: ${userPrefs.autoDeleteHistoryDays} दिन • बैकअप" else "Auto-Delete: ${userPrefs.autoDeleteHistoryDays}d • Backup"
    } else {
        if (isHindi) "ऑटो-डिलीट: बंद • बैकअप व प्राइवेसी" else "Auto-Delete: Off • Backup & Privacy"
    }

    CollapsibleSettingsCard(
        title = if (isHindi) "इतिहास सफाई, बैकअप और प्राइवेसी" else "History Cleanup, Backup & Privacy",
        subtitle = autoDeleteSummary,
        icon = Icons.Default.Security,
        expanded = expanded,
        onToggleExpand = onToggleExpand,
        modifier = Modifier.testTag("settings_section_backup_privacy")
    ) {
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
                    text = if (isHindi) {
                        "चुने गए दिनों से पुराने हल स्वतः हटेंगे (पसंदीदा ★ हमेशा सुरक्षित रहेंगे)"
                    } else {
                        "Automatically cleans history older than chosen days (Favorites ★ stay safe)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = userPrefs.autoDeleteHistoryEnabled,
                onCheckedChange = { enabled ->
                    onSetAutoDeleteHistory(enabled, userPrefs.autoDeleteHistoryDays)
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
                            onSetAutoDeleteHistory(true, days)
                            Toast.makeText(
                                context,
                                if (isHindi) "$days दिन से पुराना इतिहास स्वतः हटेगा" else "History older than $days days will auto-delete",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_auto_delete_days_$days")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        Spacer(modifier = Modifier.height(10.dp))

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
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("settings_export_json_btn"),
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
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("settings_export_csv_btn"),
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
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("settings_import_json_btn"),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isHindi) "बैकअप फ़ाइल से रिस्टोर करें" else "Restore from Backup File", fontWeight = FontWeight.SemiBold)
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
            onClick = onOpenDataRouting,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isHindi) "ऑफ़लाइन गोपनीयता व सुरक्षा विवरण" else "Offline Privacy & Security Details", fontSize = 12.5.sp)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onOpenPrivacyPolicy,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("settings_online_privacy_link"),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Default.Policy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text(if (isHindi) "गोपनीयता नीति" else "Privacy Policy", fontSize = 12.sp, maxLines = 1)
            }
            OutlinedButton(
                onClick = onOpenTermsOfUse,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("settings_online_terms_link"),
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
