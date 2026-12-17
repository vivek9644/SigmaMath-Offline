package com.sigmamath.solver.lens

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sigmamath.solver.ui.components.smartParenthesisFor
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
    "ln" -> "ln("
    "π" -> "pi"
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
                label = if (isHindi) "त्वरित सॉल्वर" else "Quick Solver",
                subtitle = if (isHindi) "कीपैड से समीकरण हल" else "Math keypad & solve",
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
    useSystemKeyboard: Boolean = false,
    onUseSystemKeyboardChange: (Boolean) -> Unit = {},
    onSolveEquation: (String) -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    var inputFieldValue by remember(currentEquation) {
        mutableStateOf(TextFieldValue(currentEquation, TextRange(currentEquation.length)))
    }
    var activeKeypadTab by remember { mutableIntStateOf(0) } // 0 = 123 Numeric, 1 = f(x) Scientific

    LaunchedEffect(useSystemKeyboard) {
        if (useSystemKeyboard) {
            kotlinx.coroutines.delay(90L)
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
        } else {
            keyboardController?.hide()
        }
    }

    fun insertToken(rawToken: String) {
        val text = inputFieldValue.text
        val start = minOf(inputFieldValue.selection.start, inputFieldValue.selection.end).coerceIn(0, text.length)
        val end = maxOf(inputFieldValue.selection.start, inputFieldValue.selection.end).coerceIn(start, text.length)
        val token = if (rawToken == "( )") {
            smartParenthesisFor(text.substring(0, start))
        } else {
            formatFloatingSymbolInsert(rawToken)
        }
        val updated = text.substring(0, start) + token + text.substring(end)
        val newCursor = (start + token.length).coerceIn(0, updated.length)
        inputFieldValue = TextFieldValue(updated, TextRange(newCursor))
    }

    fun handleBackspace() {
        val text = inputFieldValue.text
        val start = minOf(inputFieldValue.selection.start, inputFieldValue.selection.end).coerceIn(0, text.length)
        val end = maxOf(inputFieldValue.selection.start, inputFieldValue.selection.end).coerceIn(start, text.length)
        if (start != end) {
            val updated = text.substring(0, start) + text.substring(end)
            inputFieldValue = TextFieldValue(updated, TextRange(start))
        } else if (start > 0) {
            val updated = text.substring(0, start - 1) + text.substring(start)
            inputFieldValue = TextFieldValue(updated, TextRange(start - 1))
        }
    }

    fun submitEquation() {
        val target = inputFieldValue.text.trim()
        if (target.isNotBlank()) {
            onUseSystemKeyboardChange(false)
            keyboardController?.hide()
            onSolveEquation(target)
        } else {
            Toast.makeText(
                context,
                if (isHindi) "कृपया पहले समीकरण दर्ज करें" else "Please enter an equation first",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = inputFieldValue,
            onValueChange = { inputFieldValue = it },
            readOnly = !useSystemKeyboard,
            textStyle = TextStyle(
                color = cs.onSurface,
                fontSize = 15.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            ),
            placeholder = {
                Text(
                    text = if (isHindi) "नीचे कीपैड से समीकरण लिखें (जैसे 2x+5=15)" else "Tap keypad below (e.g. 2x+5=15)",
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submitEquation() }),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = cs.surfaceContainerHigh,
                unfocusedContainerColor = cs.surfaceContainerHigh,
                focusedBorderColor = cs.primary,
                unfocusedBorderColor = cs.outlineVariant
            ),
            trailingIcon = {
                if (inputFieldValue.text.isNotBlank()) {
                    IconButton(
                        onClick = { inputFieldValue = TextFieldValue("", TextRange.Zero) },
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("floating_quick_clear_btn")
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = if (isHindi) "साफ़ करें" else "Clear",
                            tint = cs.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .testTag("floating_quick_input_field")
        )

        // Keypad Mode Strip: [123] | [f(x)] | [⌨ Phone] | [Paste] — all 48dp touch height
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val isNumericMode = !useSystemKeyboard && activeKeypadTab == 0
            val isFunctionMode = !useSystemKeyboard && activeKeypadTab == 1

            FloatingModeTabChip(
                label = "123",
                selected = isNumericMode,
                onClick = {
                    activeKeypadTab = 0
                    onUseSystemKeyboardChange(false)
                },
                modifier = Modifier
                    .weight(0.85f)
                    .testTag("floating_keypad_tab_num")
            )

            FloatingModeTabChip(
                label = "f(x)",
                selected = isFunctionMode,
                onClick = {
                    activeKeypadTab = 1
                    onUseSystemKeyboardChange(false)
                },
                modifier = Modifier
                    .weight(0.85f)
                    .testTag("floating_keypad_tab_fn")
            )

            Surface(
                onClick = { onUseSystemKeyboardChange(!useSystemKeyboard) },
                shape = RoundedCornerShape(10.dp),
                color = if (useSystemKeyboard) cs.primary else cs.surfaceContainerHigh,
                contentColor = if (useSystemKeyboard) cs.onPrimary else cs.onSurface,
                border = BorderStroke(
                    1.dp,
                    if (useSystemKeyboard) cs.primary else cs.outlineVariant
                ),
                modifier = Modifier
                    .weight(1.15f)
                    .heightIn(min = 48.dp)
                    .testTag("floating_toggle_system_keyboard_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Keyboard,
                        contentDescription = if (isHindi) "फ़ोन कीबोर्ड टॉगल" else "Toggle Phone Keyboard",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (isHindi) "फ़ोन" else "Phone",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val clipText = cm?.primaryClip
                        ?.takeIf { it.itemCount > 0 }
                        ?.getItemAt(0)
                        ?.text
                        ?.toString()
                        ?.trim()
                        .orEmpty()
                    if (clipText.isNotBlank()) {
                        inputFieldValue = TextFieldValue(clipText, TextRange(clipText.length))
                    } else {
                        Toast.makeText(
                            context,
                            if (isHindi) "क्लिपबोर्ड खाली है" else "Clipboard is empty",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                shape = RoundedCornerShape(10.dp),
                color = cs.secondaryContainer,
                contentColor = cs.onSecondaryContainer,
                border = BorderStroke(1.dp, cs.outlineVariant),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("floating_quick_paste_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentPaste,
                        contentDescription = if (isHindi) "पेस्ट करें" else "Paste",
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (isHindi) "पेस्ट" else "Paste",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (!useSystemKeyboard) {
            if (activeKeypadTab == 0) {
                // Full Built-In Numeric + Basic Operator Keypad (0-9, ., +, -, ×, ÷, =, ( ), C, ⌫, Solve✓)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    FloatingKeypadRow(
                        keys = listOf("7", "8", "9", "÷", "C"),
                        onKeyClick = { key ->
                            if (key == "C") inputFieldValue = TextFieldValue("", TextRange.Zero)
                            else insertToken(key)
                        },
                        specialStyleFor = { key ->
                            when (key) {
                                "C" -> FloatingKeyVisual.CLEAR
                                "÷" -> FloatingKeyVisual.OPERATOR
                                else -> FloatingKeyVisual.NUMBER
                            }
                        }
                    )
                    FloatingKeypadRow(
                        keys = listOf("4", "5", "6", "×", "⌫"),
                        onKeyClick = { key ->
                            if (key == "⌫") handleBackspace()
                            else insertToken(key)
                        },
                        specialStyleFor = { key ->
                            when (key) {
                                "⌫" -> FloatingKeyVisual.ACTION
                                "×" -> FloatingKeyVisual.OPERATOR
                                else -> FloatingKeyVisual.NUMBER
                            }
                        }
                    )
                    FloatingKeypadRow(
                        keys = listOf("1", "2", "3", "-", "( )"),
                        onKeyClick = { key -> insertToken(key) },
                        specialStyleFor = { key ->
                            when (key) {
                                "-", "( )" -> FloatingKeyVisual.OPERATOR
                                else -> FloatingKeyVisual.NUMBER
                            }
                        }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        listOf("0", ".", "=", "+").forEach { key ->
                            val visual = if (key == "+" || key == "=") FloatingKeyVisual.OPERATOR else FloatingKeyVisual.NUMBER
                            FloatingKeypadKey(
                                label = key,
                                visual = visual,
                                onClick = { insertToken(key) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("floating_key_${key.lowercase()}")
                            )
                        }
                        Surface(
                            onClick = { submitEquation() },
                            shape = RoundedCornerShape(10.dp),
                            color = cs.primary,
                            contentColor = cs.onPrimary,
                            modifier = Modifier
                                .weight(1.15f)
                                .heightIn(min = 48.dp)
                                .testTag("floating_quick_solve_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                Text(
                                    text = if (isHindi) "हल ✓" else "Solve ✓",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            } else {
                // Built-In Scientific / Algebra / Calculus Keypad (f(x) tab)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    FloatingKeypadRow(
                        keys = listOf("x", "y", "z", "C", "⌫"),
                        onKeyClick = { key ->
                            when (key) {
                                "C" -> inputFieldValue = TextFieldValue("", TextRange.Zero)
                                "⌫" -> handleBackspace()
                                else -> insertToken(key)
                            }
                        },
                        specialStyleFor = { key ->
                            when (key) {
                                "C" -> FloatingKeyVisual.CLEAR
                                "⌫" -> FloatingKeyVisual.ACTION
                                else -> FloatingKeyVisual.OPERATOR
                            }
                        }
                    )
                    FloatingKeypadRow(
                        keys = listOf("^", "²", "√", "π", "!"),
                        onKeyClick = { insertToken(it) },
                        specialStyleFor = { FloatingKeyVisual.OPERATOR }
                    )
                    FloatingKeypadRow(
                        keys = listOf("sin", "cos", "tan", "log", "ln"),
                        onKeyClick = { insertToken(it) },
                        specialStyleFor = { FloatingKeyVisual.FUNCTION }
                    )
                    FloatingKeypadRow(
                        keys = listOf("d/dx", "∫", "lim", "%", ","),
                        onKeyClick = { insertToken(it) },
                        specialStyleFor = { FloatingKeyVisual.FUNCTION }
                    )
                    Button(
                        onClick = { submitEquation() },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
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
                }
            }
        } else {
            // System Phone Keyboard Mode: quick math helpers + primary Solve CTA
            val quickSymbols = listOf("+", "-", "×", "÷", "=", "^", "√", "(", ")", "x", "π")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                quickSymbols.forEach { sym ->
                    FloatingKeypadKey(
                        label = sym,
                        visual = FloatingKeyVisual.OPERATOR,
                        onClick = { insertToken(sym) },
                        modifier = Modifier.width(48.dp)
                    )
                }
            }

            Button(
                onClick = { submitEquation() },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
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
        }
    }
}

private enum class FloatingKeyVisual {
    NUMBER,
    OPERATOR,
    FUNCTION,
    ACTION,
    CLEAR
}

@Composable
private fun FloatingModeTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) cs.primaryContainer else cs.surfaceContainerHigh,
        contentColor = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
        border = BorderStroke(
            1.dp,
            if (selected) cs.primary else cs.outlineVariant
        ),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun FloatingKeypadRow(
    keys: List<String>,
    onKeyClick: (String) -> Unit,
    specialStyleFor: (String) -> FloatingKeyVisual
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        keys.forEach { key ->
            FloatingKeypadKey(
                label = key,
                visual = specialStyleFor(key),
                onClick = { onKeyClick(key) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("floating_key_${key.lowercase().replace(" ", "")}")
            )
        }
    }
}

@Composable
private fun FloatingKeypadKey(
    label: String,
    visual: FloatingKeyVisual,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val containerColor = when (visual) {
        FloatingKeyVisual.NUMBER -> cs.surfaceContainerHigh
        FloatingKeyVisual.OPERATOR -> cs.primaryContainer.copy(alpha = 0.6f)
        FloatingKeyVisual.FUNCTION -> cs.secondaryContainer.copy(alpha = 0.65f)
        FloatingKeyVisual.ACTION -> cs.secondaryContainer
        FloatingKeyVisual.CLEAR -> cs.errorContainer
    }
    val contentColor = when (visual) {
        FloatingKeyVisual.NUMBER -> cs.onSurface
        FloatingKeyVisual.OPERATOR -> cs.primary
        FloatingKeyVisual.FUNCTION -> cs.onSecondaryContainer
        FloatingKeyVisual.ACTION -> cs.onSecondaryContainer
        FloatingKeyVisual.CLEAR -> cs.onErrorContainer
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(0.6.dp, cs.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 2.dp)) {
            if (label == "⌫") {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = "Backspace",
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Text(
                    text = label,
                    fontSize = if (label.length >= 4) 11.sp else 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
