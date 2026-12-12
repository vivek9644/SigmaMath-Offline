package com.sigmamath.solver.lens

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sigmamath.solver.ui.theme.OverlayCyan
import com.sigmamath.solver.ui.theme.OverlayCyanDeep
import com.sigmamath.solver.ui.theme.OverlayEmerald
import com.sigmamath.solver.ui.theme.OverlayEmeraldDeep
import com.sigmamath.solver.ui.theme.OverlayIndigo
import com.sigmamath.solver.ui.theme.OverlayIndigoDeep
import com.sigmamath.solver.ui.theme.OverlayPink
import com.sigmamath.solver.ui.theme.OverlayPinkDeep

internal fun formatFloatingSymbolInsert(sym: String): String = when (sym) {
    "×" -> "*"
    "÷" -> "/"
    "√" -> "sqrt("
    "²" -> "^2"
    "sin" -> "sin("
    "cos" -> "cos("
    "tan" -> "tan("
    "log" -> "log("
    "d/dx" -> "d/dx("
    "∫" -> "int("
    "lim" -> "lim x->0 ("
    else -> sym
}

/**
 * Streamlined Micro-Tool Quick Menu for the Floating Bubble:
 * Keeps only fast floating actions (Area Snip, Quick Type/Voice, Screen Scan, 2D Graph Preview)
 * and provides clean 1-tap deep-links into the Main App for Formulas, History, and Settings.
 */
@Composable
internal fun RadialQuickMenuSurface(
    screenContext: SigmaScreenContext?,
    isHindi: Boolean,
    onAreaSnip: () -> Unit,
    onScreenScan: () -> Unit,
    onSolve: () -> Unit,
    onSolveDetected: (String) -> Unit = { onSolve() },
    onOpenGraph: () -> Unit,
    onOpenMainAppTab: (String) -> Unit,
    onStopFloatingService: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val detectedText = screenContext?.rawText.orEmpty()
    val hasDetectedMath = screenContext?.isMath == true && detectedText.isNotBlank()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (hasDetectedMath) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = cs.primaryContainer,
                border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { onSolveDetected(detectedText) }
                    .testTag("floating_detected_math_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "🎯", fontSize = 14.sp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = screenContext?.previewSnippet ?: detectedText,
                        color = cs.onPrimaryContainer,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isHindi) "हल करें ➔" else "Solve ➔",
                        color = cs.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 4 Focused Micro-Tools (2×2 Grid)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RadialActionButton(
                icon = Icons.Default.Crop,
                label = if (isHindi) "एरिया स्निप" else "Area Snip",
                subtitle = if (isHindi) "बॉक्स से सवाल चुनें" else "Crop from screen",
                accentColor = OverlayCyan,
                gradientColors = listOf(OverlayCyanDeep, OverlayCyan),
                onClick = onAreaSnip,
                modifier = Modifier
                    .weight(1f)
                    .testTag("floating_tool_area_snip")
            )

            RadialActionButton(
                icon = Icons.Default.Calculate,
                label = if (isHindi) "टाइप / वॉइस" else "Type / Voice",
                subtitle = if (isHindi) "तुरंत समीकरण हल" else "Quick offline solve",
                accentColor = OverlayIndigo,
                gradientColors = listOf(OverlayIndigoDeep, OverlayIndigo),
                onClick = onSolve,
                modifier = Modifier
                    .weight(1f)
                    .testTag("floating_tool_quick_solve")
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RadialActionButton(
                icon = Icons.Default.TrackChanges,
                label = if (isHindi) "स्क्रीन स्कैन" else "Screen Scan",
                subtitle = if (isHindi) "पूरे स्क्रीन से सवाल" else "Scan visible math",
                accentColor = OverlayEmerald,
                gradientColors = listOf(OverlayEmeraldDeep, OverlayEmerald),
                onClick = onScreenScan,
                modifier = Modifier
                    .weight(1f)
                    .testTag("floating_tool_screen_scan")
            )

            RadialActionButton(
                icon = Icons.AutoMirrored.Filled.ShowChart,
                label = if (isHindi) "2D ग्राफ़" else "2D Graph",
                subtitle = if (isHindi) "कर्व व रूट्स प्रीव्यू" else "Quick curve preview",
                accentColor = OverlayPink,
                gradientColors = listOf(OverlayPinkDeep, OverlayPink),
                onClick = onOpenGraph,
                modifier = Modifier
                    .weight(1f)
                    .testTag("floating_tool_graph")
            )
        }

        // 1-Tap Main App Deep-Link Shortcuts (No duplicate mini-apps inside overlay!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DeepLinkQuickChip(
                icon = Icons.Default.Functions,
                label = if (isHindi) "सूत्र" else "Formulas",
                onClick = { onOpenMainAppTab("FORMULAS") },
                modifier = Modifier
                    .weight(1f)
                    .testTag("floating_deeplink_formulas")
            )
            DeepLinkQuickChip(
                icon = Icons.Default.History,
                label = if (isHindi) "इतिहास" else "History",
                onClick = { onOpenMainAppTab("HISTORY") },
                modifier = Modifier
                    .weight(1f)
                    .testTag("floating_deeplink_history")
            )
            DeepLinkQuickChip(
                icon = Icons.Default.Settings,
                label = if (isHindi) "सेटिंग्स" else "Settings",
                onClick = { onOpenMainAppTab("SETTINGS") },
                modifier = Modifier
                    .weight(1f)
                    .testTag("floating_deeplink_settings")
            )
        }

        // Clean 1-Tap Stop Bubble Strip (48dp touch height)
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = cs.errorContainer.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, cs.error.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onStopFloatingService)
                .testTag("floating_stop_service_btn")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PowerSettingsNew,
                    contentDescription = null,
                    tint = cs.error,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isHindi) "फ़्लोटिंग बबल बंद करें" else "Stop Floating Bubble",
                    color = cs.onErrorContainer,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun DeepLinkQuickChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cs.surfaceContainerHigh,
        border = BorderStroke(1.dp, cs.outlineVariant),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = cs.primary, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                color = cs.onSurface,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun RadialActionButton(
    icon: ImageVector,
    label: String,
    subtitle: String,
    accentColor: Color,
    gradientColors: List<Color>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerHigh),
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.55f)),
        modifier = modifier
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Transparent,
                modifier = Modifier
                    .size(36.dp)
                    .background(Brush.linearGradient(gradientColors), CircleShape)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    color = cs.onSurface,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = cs.onSurfaceVariant,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun QuickSolverInputSurface(
    currentEquation: String,
    isHindi: Boolean,
    autoStartVoiceSeq: Long = 0L,
    onSolveEquation: (String) -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var inputFieldValue by remember(currentEquation) {
        mutableStateOf(TextFieldValue(currentEquation, TextRange(currentEquation.length)))
    }
    val voiceRecognizer = remember { FloatingVoiceRecognizer(context) }
    val voiceState by voiceRecognizer.voiceState.collectAsState()
    val voicePartial by voiceRecognizer.partialText.collectAsState()
    val isVoiceActive = voiceState is VoiceState.Listening || voiceState is VoiceState.Starting

    DisposableEffect(Unit) {
        onDispose { voiceRecognizer.destroy() }
    }

    val startVoiceInput: () -> Unit = {
        if (isVoiceActive) {
            voiceRecognizer.stopListening()
        } else if (voiceRecognizer.hasAudioPermission()) {
            voiceRecognizer.startListening(isHindi = isHindi)
        } else {
            Toast.makeText(
                context,
                if (isHindi) "वॉइस इनपुट के लिए माइक्रोफ़ोन अनुमति आवश्यक है" else "Microphone permission required for voice input",
                Toast.LENGTH_LONG
            ).show()
            try {
                val intent = Intent(context, com.sigmamath.solver.MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra("EXTRA_REQUEST_RECORD_AUDIO_PERMISSION", true)
                }
                context.startActivity(intent)
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(autoStartVoiceSeq) {
        if (autoStartVoiceSeq > 0L) {
            startVoiceInput()
        }
    }

    var offlineVoiceError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(voiceState) {
        when (val st = voiceState) {
            is VoiceState.Starting,
            is VoiceState.Listening -> {
                offlineVoiceError = null
            }
            is VoiceState.Success -> {
                offlineVoiceError = null
                inputFieldValue = TextFieldValue(st.recognizedText, TextRange(st.recognizedText.length))
                voiceRecognizer.resetState()
                Toast.makeText(
                    context,
                    if (isHindi) "सुना गया — जांचें और 'हल करें' दबाएँ" else "Heard — review and tap Solve",
                    Toast.LENGTH_SHORT
                ).show()
            }
            is VoiceState.Error -> {
                if (st.isOfflinePackIssue) {
                    offlineVoiceError = st.message
                } else {
                    Toast.makeText(context, st.message, Toast.LENGTH_SHORT).show()
                }
                voiceRecognizer.resetState()
            }
            else -> Unit
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (isVoiceActive) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = cs.primaryContainer,
                border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = voicePartial.ifBlank { if (isHindi) "🎤 सुन रहा है... समीकरण बोलें" else "🎤 Listening... speak equation" },
                    color = cs.onPrimaryContainer,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }

        if (offlineVoiceError != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = cs.secondaryContainer.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, cs.secondary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = offlineVoiceError.orEmpty(),
                        color = cs.onSecondaryContainer,
                        fontSize = 11.sp
                    )
                    FilledTonalButton(
                        onClick = {
                            offlineVoiceError = null
                            FloatingVoiceRecognizer.openOfflineSpeechSettings(context)
                        },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("floating_voice_offline_pack_btn")
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isHindi) "ऑफ़लाइन वॉइस पैक सेटिंग्स" else "Offline Voice Pack Settings",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = inputFieldValue,
            onValueChange = { inputFieldValue = it },
            placeholder = {
                Text(
                    if (isHindi) "यहाँ गणितीय प्रश्न लिखें या बोलें..." else "Type, paste, or speak equation...",
                    fontSize = 12.sp
                )
            },
            singleLine = true,
            trailingIcon = {
                if (inputFieldValue.text.isNotBlank()) {
                    IconButton(
                        onClick = { inputFieldValue = TextFieldValue("") },
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = if (isHindi) "साफ़ करें" else "Clear",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("floating_quick_input_field")
        )

        // Clean Voice & Paste row so the equation input box stays wide and readable
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = startVoiceInput,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("floating_quick_voice_btn")
            ) {
                Icon(
                    if (isVoiceActive) Icons.Default.MicOff else Icons.Default.Mic,
                    contentDescription = null,
                    tint = if (isVoiceActive) cs.error else cs.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isVoiceActive) {
                        if (isHindi) "रोकें" else "Stop"
                    } else {
                        if (isHindi) "बोलकर लिखें" else "Voice"
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FilledTonalButton(
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val text = cm?.primaryClip
                        ?.takeIf { it.itemCount > 0 }
                        ?.getItemAt(0)
                        ?.text
                        ?.toString()
                        ?.trim()
                        .orEmpty()
                    if (text.isNotBlank()) {
                        inputFieldValue = TextFieldValue(text, TextRange(text.length))
                    } else {
                        Toast.makeText(
                            context,
                            if (isHindi) "क्लिपबोर्ड खाली है" else "Clipboard is empty",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("floating_quick_paste_btn")
            ) {
                Icon(
                    Icons.Default.ContentPaste,
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isHindi) "पेस्ट करें" else "Paste",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Button(
            onClick = {
                val target = inputFieldValue.text.trim()
                if (target.isNotBlank()) {
                    onSolveEquation(target)
                }
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("floating_quick_solve_btn")
        ) {
            Icon(Icons.Default.ElectricBolt, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (isHindi) "तुरंत ऑफ़लाइन हल करें" else "Solve Offline Now",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }

        val symbols = listOf("+", "-", "×", "÷", "=", "^", "√", "π", "x", "y", "(", ")", "d/dx", "∫", "log", "sin", "cos", "²")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            symbols.forEach { sym ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = cs.surfaceContainerHigh,
                    border = BorderStroke(0.5.dp, cs.outlineVariant),
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            val insert = formatFloatingSymbolInsert(sym)
                            val curText = inputFieldValue.text
                            val start = inputFieldValue.selection.min.coerceIn(0, curText.length)
                            val end = inputFieldValue.selection.max.coerceIn(start, curText.length)
                            val updated = curText.substring(0, start) + insert + curText.substring(end)
                            val newCursor = start + insert.length
                            inputFieldValue = TextFieldValue(updated, TextRange(newCursor))
                        }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text(
                            text = sym,
                            color = cs.onSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
