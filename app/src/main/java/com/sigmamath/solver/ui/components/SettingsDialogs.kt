package com.sigmamath.solver.ui.components

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sigmamath.solver.R
import com.sigmamath.solver.lens.InputIntelligenceManager
import com.sigmamath.solver.lens.SmartLensManager

enum class SettingsDialogState {
    NONE,
    DATA_ROUTING,
    PRIVACY_POLICY,
    TERMS_OF_USE,
    CLEAR_ALL_CONFIRM,
    BATTERY_HOW_TO,
    SMART_LENS_WALKTHROUGH
}

@Composable
fun SettingsDialogsHost(
    activeDialog: SettingsDialogState,
    isHindi: Boolean,
    hasOverlay: Boolean,
    hasAccessibility: Boolean,
    onDismiss: () -> Unit,
    onConfirmClearAll: () -> Unit
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val privacyPolicyUrl = stringResource(R.string.privacy_policy_url)
    val termsOfServiceUrl = stringResource(R.string.terms_of_service_url)

    when (activeDialog) {
        SettingsDialogState.NONE -> Unit

        SettingsDialogState.SMART_LENS_WALKTHROUGH -> {
            SmartLensWalkthroughDialog(
                isHindi = isHindi,
                hasOverlay = hasOverlay,
                hasAccessibility = hasAccessibility,
                onOpenOverlaySettings = { SmartLensManager.openOverlaySettings(context) },
                onOpenAccessibilityAction = { SmartLensManager.openAccessibilitySettings(context) },
                onDismiss = onDismiss
            )
        }

        SettingsDialogState.DATA_ROUTING -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Route, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isHindi) "ऑफ़लाइन गोपनीयता व सुरक्षा" else "Offline Privacy & Security")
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
                                    text = if (isHindi) "1. 100% ऑन-डिवाइस स्मार्ट गणित इंजन" else "1. 100% On-Device Smart Math Engine",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (isHindi)
                                        "सभी समीकरण, बीजगणित, त्रिकोणमिति, आव्यूह, कैलकुलस और ग्राफ़ बिना इंटरनेट सीधे आपके फ़ोन पर तुरंत हल होते हैं।"
                                    else
                                        "All algebra, calculus, trigonometry, matrices, and graphs solve instantly on your phone with zero internet calls.",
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
                                    text = if (isHindi) "2. निजी कैमरा स्कैनर और फ़ोन स्टोरेज" else "2. Private Camera Scanner & Local Storage",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (isHindi)
                                        "कैमरा और गैलरी से स्कैन किए गए सवाल सीधे आपके फ़ोन पर ही पढ़े जाते हैं, और आपका हल इतिहास केवल आपके डिवाइस में सुरक्षित रहता है।"
                                    else
                                        "Camera and gallery scans are recognized privately on your device, and your solved history stays safely on your phone.",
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
                                    text = if (isHindi) "3. बैंकिंग व क्लिपबोर्ड गोपनीयता शील्ड" else "3. Banking & Clipboard Privacy Shield",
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
                    Button(onClick = onDismiss) {
                        Text(if (isHindi) "समझ गया" else "Got It")
                    }
                }
            )
        }

        SettingsDialogState.PRIVACY_POLICY -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Policy, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isHindi) "प्राइवेसी पॉलिसी" else "Privacy Policy")
                    }
                },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (isHindi)
                                "• 100% ऑफ़लाइन • शून्य इंटरनेट अनुमति: SigmaMath में इंटरनेट की अनुमति ही नहीं है। सभी गणितीय हल, कैमरा OCR और हस्तलेखन पूरी तरह आपके फ़ोन पर ही चलते हैं।\n\n" +
                                "• केवल फ़ोन में स्टोरेज: आपके सभी हल, बुकमार्क और रिविज़न प्रगति केवल आपके डिवाइस में ही सुरक्षित रहते हैं।\n\n" +
                                "• कोई विज्ञापन या ट्रैकिंग नहीं: ऐप में कोई विज्ञापन, ट्रैकर या बाहरी डेटा साझाकरण नहीं है।\n\n" +
                                "• सहायता संपर्क: vbhcustomer.support@gmail.com"
                            else
                                "• 100% Offline • Zero Internet Permission: SigmaMath does not request internet permission at all. Every math calculation, camera OCR scan, and handwriting recognition runs locally on your phone.\n\n" +
                                "• Local-Only Storage: All solved history, saved formulas, and revision progress remain exclusively on your phone.\n\n" +
                                "• Zero Ads or Tracking: No ads, no analytics trackers, and no external data sharing.\n\n" +
                                "• Support: vbhcustomer.support@gmail.com",
                            style = MaterialTheme.typography.bodyMedium,
                            lineHeight = 20.sp
                        )
                        OutlinedButton(
                            onClick = { runCatching { uriHandler.openUri(privacyPolicyUrl) } },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("dialog_online_privacy_link")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isHindi) "ऑनलाइन संस्करण खोलें (वैकल्पिक)" else "Open Online Copy (Optional)",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(if (isHindi) "बंद करें" else "Close")
                    }
                }
            )
        }

        SettingsDialogState.TERMS_OF_USE -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Gavel, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isHindi) "उपयोग की शर्तें (Terms)" else "Terms of Service")
                    }
                },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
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
                            onClick = { runCatching { uriHandler.openUri(termsOfServiceUrl) } },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("dialog_online_terms_link")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isHindi) "ऑनलाइन संस्करण खोलें (वैकल्पिक)" else "Open Online Copy (Optional)",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(if (isHindi) "बंद करें" else "Close")
                    }
                }
            )
        }

        SettingsDialogState.CLEAR_ALL_CONFIRM -> {
            AlertDialog(
                onDismissRequest = onDismiss,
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
                                "क्या आप वाकई इस डिवाइस से अपना पूरा स्थानीय डेटा स्थायी रूप से हटाना चाहते हैं?"
                            else
                                "Are you sure you want to permanently erase all local data from this device?",
                            style = MaterialTheme.typography.bodySmall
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
                                lineHeight = 19.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Text(
                            text = if (isHindi)
                                "यह क्रिया वापस (Undo) नहीं की जा सकती। यदि चाहें तो पहले बैकअप फ़ाइल सहेज लें।"
                            else
                                "This action cannot be undone. Consider saving a backup file before proceeding.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onConfirmClearAll()
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("confirm_clear_all_yes_btn")
                    ) {
                        Text(if (isHindi) "हाँ, हटाएँ (Yes)" else "Yes, Delete All", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("confirm_clear_all_cancel_btn")
                    ) {
                        Text(if (isHindi) "नहीं / रद्द करें" else "No / Cancel")
                    }
                }
            )
        }

        SettingsDialogState.BATTERY_HOW_TO -> {
            val brand = remember { InputIntelligenceManager.OEMAutoStartHelper.getDeviceManufacturer() }
            val brandDisplay = remember(brand) {
                when {
                    brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") -> "Xiaomi / Redmi / POCO (MIUI / HyperOS)"
                    brand.contains("samsung") -> "Samsung (One UI)"
                    brand.contains("oppo") || brand.contains("realme") || brand.contains("oneplus") -> "OPPO / Realme / OnePlus (ColorOS / OxygenOS)"
                    brand.contains("vivo") || brand.contains("iqoo") -> "Vivo / iQOO (FuntouchOS)"
                    else -> "Android (${brand.replaceFirstChar { it.uppercase() }})"
                }
            }
            val oemSteps = remember(brand, isHindi) {
                when {
                    brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") -> if (isHindi) listOf(
                        "1. नीचे दिए 'बैटरी सेटिंग्स खोलें' बटन पर टैप करें।",
                        "2. 'Battery saver / बैटरी सेवर' या 'Battery' चुनें।",
                        "3. 'No restrictions (कोई प्रतिबंध नहीं)' चुनें।",
                        "4. (वैकल्पिक) App Info में 'Autostart' चालू करें।"
                    ) else listOf(
                        "1. Tap 'Open Battery Settings' below.",
                        "2. Select 'Battery saver' or 'Battery'.",
                        "3. Choose 'No restrictions'.",
                        "4. (Optional) Enable 'Autostart' in App Info."
                    )
                    brand.contains("samsung") -> if (isHindi) listOf(
                        "1. नीचे दिए 'बैटरी सेटिंग्स खोलें' बटन पर टैप करें।",
                        "2. App Info में 'Battery (बैटरी)' खोलें।",
                        "3. 'Unrestricted (अप्रतिबंधित)' चुनें।"
                    ) else listOf(
                        "1. Tap 'Open Battery Settings' below.",
                        "2. Tap 'Battery' inside App Info.",
                        "3. Select 'Unrestricted'."
                    )
                    brand.contains("oppo") || brand.contains("realme") || brand.contains("oneplus") -> if (isHindi) listOf(
                        "1. नीचे दिए 'बैटरी सेटिंग्स खोलें' बटन पर टैप करें।",
                        "2. 'Battery usage (बैटरी उपयोग)' खोलें।",
                        "3. 'Allow background activity' चालू करें।"
                    ) else listOf(
                        "1. Tap 'Open Battery Settings' below.",
                        "2. Open 'Battery usage' in App Info.",
                        "3. Enable 'Allow background activity' (or Unrestricted)."
                    )
                    brand.contains("vivo") || brand.contains("iqoo") -> if (isHindi) listOf(
                        "1. नीचे दिए 'बैटरी सेटिंग्स खोलें' बटन पर टैप करें।",
                        "2. 'Battery' या 'Background power consumption' खोलें।",
                        "3. 'Unrestricted / High background power usage' चुनें।"
                    ) else listOf(
                        "1. Tap 'Open Battery Settings' below.",
                        "2. Open 'Battery' or 'Background power consumption'.",
                        "3. Select 'Unrestricted / High background power usage'."
                    )
                    else -> if (isHindi) listOf(
                        "1. नीचे दिए 'बैटरी सेटिंग्स खोलें' बटन पर टैप करें।",
                        "2. App Info में 'App battery usage / Battery' चुनें।",
                        "3. 'Unrestricted (अप्रतिबंधित)' चुनें।"
                    ) else listOf(
                        "1. Tap 'Open Battery Settings' below.",
                        "2. Open 'App battery usage' or 'Battery'.",
                        "3. Select 'Unrestricted'."
                    )
                }
            }

            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Default.BatteryChargingFull,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                },
                title = {
                    Text(
                        text = if (isHindi) "बैटरी Unrestricted कैसे सेट करें?" else "How to Set Unrestricted Battery",
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (isHindi) "आपका डिवाइस: $brandDisplay" else "Detected Device: $brandDisplay",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                        oemSteps.forEach { step ->
                            Text(text = step, style = MaterialTheme.typography.bodySmall, lineHeight = 19.sp)
                        }
                        Text(
                            text = if (isHindi)
                                "टिप: सेटिंग बदलकर वापस आते ही ऊपर स्टेटस अपने-आप 'Unrestricted ✓' हो जाएगा।"
                            else
                                "Tip: Return to SigmaMath after changing this setting and the status badge updates automatically.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 17.sp
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onDismiss()
                            val opened = InputIntelligenceManager.OEMAutoStartHelper.openBatterySettings(context)
                            if (!opened) {
                                Toast.makeText(
                                    context,
                                    if (isHindi) "बैटरी सेटिंग्स नहीं खुल सकीं" else "Unable to open battery settings",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("battery_guide_open_settings_btn")
                    ) {
                        Text(if (isHindi) "बैटरी सेटिंग्स खोलें" else "Open Battery Settings", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("battery_guide_close_btn")
                    ) {
                        Text(if (isHindi) "बंद करें" else "Close")
                    }
                }
            )
        }
    }
}
