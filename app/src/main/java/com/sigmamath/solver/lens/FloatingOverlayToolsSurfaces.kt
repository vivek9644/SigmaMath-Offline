package com.sigmamath.solver.lens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import com.sigmamath.solver.data.local.ProblemEntity
import com.sigmamath.solver.data.repository.FormulaRepository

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

@Composable
internal fun RadialQuickMenuSurface(
    screenContext: SigmaScreenContext?,
    isHindi: Boolean,
    onAreaSnip: () -> Unit,
    onHandwriting: () -> Unit,
    onSolve: () -> Unit,
    onSolveDetected: (String) -> Unit = { onSolve() },
    onFormulas: () -> Unit,
    onOpenGraph: () -> Unit,
    onOpenHistory: () -> Unit,
    onSettings: () -> Unit,
    onClose: () -> Unit
) {
    val detectedText = screenContext?.rawText.orEmpty()
    val hasDetectedMath = screenContext?.isMath == true && detectedText.isNotBlank()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (hasDetectedMath) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF1E1B4B).copy(alpha = 0.8f),
                border = BorderStroke(1.dp, Color(0xFF6366F1).copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clickable { onSolveDetected(detectedText) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "🎯", fontSize = 12.sp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = screenContext?.previewSnippet ?: detectedText,
                        color = Color(0xFFE2E8F0),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isHindi) "हल करें ➔" else "Solve ➔",
                        color = Color(0xFF38BDF8),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RadialActionButton(
                    icon = Icons.Default.Crop,
                    label = if (isHindi) "📷 स्क्रीन स्निप" else "📷 Area Snip",
                    subtitle = if (isHindi) "स्क्रीन से सवाल चुनें" else "Snip from screen",
                    accentColor = Color(0xFF06B6D4),
                    gradientColors = listOf(Color(0xFF0E7490), Color(0xFF06B6D4)),
                    onClick = onAreaSnip,
                    modifier = Modifier.weight(1f)
                )

                RadialActionButton(
                    icon = Icons.Default.Edit,
                    label = if (isHindi) "✏️ हस्तलेखन" else "✏️ Handwriting",
                    subtitle = if (isHindi) "स्क्रीन पर लिखकर हल" else "Draw & solve",
                    accentColor = Color(0xFFF59E0B),
                    gradientColors = listOf(Color(0xFFB45309), Color(0xFFF59E0B)),
                    onClick = onHandwriting,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RadialActionButton(
                    icon = Icons.Default.Calculate,
                    label = if (isHindi) "🧮 समीकरण हल" else "🧮 Math Solver",
                    subtitle = if (isHindi) "टाइप / पेस्ट करें" else "Type / Paste math",
                    accentColor = Color(0xFF818CF8),
                    gradientColors = listOf(Color(0xFF4338CA), Color(0xFF6366F1)),
                    onClick = onSolve,
                    modifier = Modifier.weight(1f)
                )

                RadialActionButton(
                    icon = Icons.Default.Functions,
                    label = if (isHindi) "📐 सूत्र निर्देशिका" else "📐 Formulas",
                    subtitle = if (isHindi) "सर्वसमिका व सूत्र" else "Math reference",
                    accentColor = Color(0xFF10B981),
                    gradientColors = listOf(Color(0xFF047857), Color(0xFF10B981)),
                    onClick = onFormulas,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RadialActionButton(
                    icon = Icons.Default.ShowChart,
                    label = if (isHindi) "📊 2D ग्राफ़" else "📊 2D Graph",
                    subtitle = if (isHindi) "कर्व और रूट्स" else "Plot equation curve",
                    accentColor = Color(0xFFEC4899),
                    gradientColors = listOf(Color(0xFFBE185D), Color(0xFFEC4899)),
                    onClick = onOpenGraph,
                    modifier = Modifier.weight(1f)
                )

                RadialActionButton(
                    icon = Icons.Default.Settings,
                    label = if (isHindi) "⚙️ सेटिंग्स" else "⚙️ Settings",
                    subtitle = if (isHindi) "बबल नियंत्रण" else "Bubble options",
                    accentColor = Color(0xFF94A3B8),
                    gradientColors = listOf(Color(0xFF334155), Color(0xFF475569)),
                    onClick = onSettings,
                    modifier = Modifier.weight(1f)
                )
            }

            // Compact Recent History quick bar in the unified hub
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF141B2D),
                border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenHistory)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isHindi) "हाल के हल किए गए सवाल (इतिहास)" else "Recent Solved History",
                        color = Color(0xFFE2E8F0),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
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
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.6f)),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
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
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = Color(0xFF94A3B8),
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun FloatingHandwritingSurface(
    isHindi: Boolean,
    onSolveEquation: (String) -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = onBack,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFF334155)),
                modifier = Modifier.height(28.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isHindi) "वापस मेनू" else "Back", fontSize = 10.sp, color = Color.White)
            }
            Text(
                text = if (isHindi) "✏️ हस्तलेखन कैनवास" else "✏️ Handwriting Scratchpad",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFFF87171), modifier = Modifier.size(14.dp))
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, Color(0xFF334155), RoundedCornerShape(14.dp))
        ) {
            FloatingScratchpadCanvas(
                onSolveEquation = onSolveEquation,
                isHindi = isHindi,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
internal fun FloatingFormulaSheetSurface(
    isHindi: Boolean,
    onSolveFormula: (String) -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }

    val allFormulas = remember { FormulaRepository.formulas }
    val categories = remember(allFormulas) {
        listOf("All") + allFormulas.map { it.category }.distinct()
    }

    val filteredFormulas = remember(searchQuery, selectedCategory) {
        allFormulas.filter { f ->
            val matchesCategory = selectedCategory == "All" || f.category.equals(selectedCategory, ignoreCase = true)
            val query = searchQuery.trim().lowercase()
            val matchesQuery = query.isBlank() ||
                f.title.lowercase().contains(query) ||
                f.titleHi.lowercase().contains(query) ||
                f.formula.lowercase().contains(query) ||
                f.category.lowercase().contains(query)
            matchesCategory && matchesQuery
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = onBack,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFF334155)),
                modifier = Modifier.height(28.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isHindi) "वापस मेनू" else "Back", fontSize = 10.sp, color = Color.White)
            }
            Text(
                text = if (isHindi) "📐 सूत्र संदर्भ (${filteredFormulas.size})" else "📐 Formulas (${filteredFormulas.size})",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFFF87171), modifier = Modifier.size(14.dp))
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(if (isHindi) "सूत्र खोजें (उदा: द्विघात, quad, sin)..." else "Search formulas...", fontSize = 11.sp, color = Color(0xFF94A3B8)) },
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(15.dp)) },
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(20.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Clear", tint = Color(0xFF94A3B8), modifier = Modifier.size(12.dp))
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = Color(0xFF00E5FF),
                unfocusedBorderColor = Color(0xFF222222),
                focusedContainerColor = Color(0xFF121212),
                unfocusedContainerColor = Color(0xFF121212)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        )

        Spacer(Modifier.height(4.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            categories.forEach { cat ->
                val isSelected = selectedCategory == cat
                val catLabel = FormulaRepository.localizedCategory(cat, isHindi)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) Color(0xFF00E5FF) else Color(0xFF121212),
                    modifier = Modifier.clickable { selectedCategory = cat }
                ) {
                    Text(
                        text = catLabel,
                        color = if (isSelected) Color.Black else Color.White,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(filteredFormulas, key = { it.id }) { item ->
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF121212)),
                    border = BorderStroke(1.dp, Color(0xFF222222)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) item.titleHi else item.title,
                                color = Color(0xFF38BDF8),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xFF000000)
                            ) {
                                Text(
                                    text = FormulaRepository.localizedCategory(item.category, isHindi),
                                    color = Color(0xFF818CF8),
                                    fontSize = 8.sp,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(3.dp))

                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFF000000),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = item.formula,
                                color = Color(0xFFFCD34D),
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(6.dp)
                            )
                        }

                        Spacer(Modifier.height(4.dp))

                        Text(
                            text = if (isHindi) item.descriptionHi else item.description,
                            color = Color(0xFF94A3B8),
                            fontSize = 9.sp,
                            maxLines = 2
                        )

                        Spacer(Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    val clip = ClipData.newPlainText("Formula", item.formula)
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(clip)
                                    Toast.makeText(context, if (isHindi) "सूत्र कॉपी किया गया" else "Formula copied", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = Color(0xFF94A3B8), modifier = Modifier.size(13.dp))
                            }

                            Spacer(Modifier.width(6.dp))

                            Button(
                                onClick = {
                                    val target = item.example.ifBlank { item.formula }
                                    onSolveFormula(target)
                                },
                                shape = RoundedCornerShape(6.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1)),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Text(
                                    text = if (isHindi) "हल करें" else "Solve",
                                    fontSize = 10.sp,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FloatingSettingsSurface(
    isHindi: Boolean,
    initialOpacity: Float = 1.0f,
    initialSizeDp: Float = 56f,
    onLanguageToggle: () -> Unit,
    onBubbleOpacityChange: (Float) -> Unit,
    onBubbleSizeChange: (Float) -> Unit,
    onResetBubblePosition: () -> Unit = {},
    onStopFloatingService: () -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit
) {
    val maxSafeOpacity = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        OverlayWindowManager.SAFE_MAX_OVERLAY_ALPHA
    } else {
        1.0f
    }
    var opacity by remember(initialOpacity) { mutableStateOf(initialOpacity.coerceIn(0.3f, maxSafeOpacity)) }
    var selectedSize by remember(initialSizeDp) { mutableStateOf(initialSizeDp) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = onBack,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFF334155)),
                modifier = Modifier.height(28.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isHindi) "वापस मेनू" else "Back", fontSize = 10.sp, color = Color.White)
            }
            Text(
                text = if (isHindi) "⚙️ फ्लोटिंग सेटिंग्स" else "⚙️ Floating Settings",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFFF87171), modifier = Modifier.size(14.dp))
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF121212)),
                    border = BorderStroke(1.dp, Color(0xFF222222)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (isHindi) "भाषा / Language" else "Language",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isHindi) "वर्तमान: हिन्दी" else "Current: English",
                                color = Color(0xFF94A3B8),
                                fontSize = 9.sp
                            )
                        }
                        Button(
                            onClick = onLanguageToggle,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF), contentColor = Color.Black),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text(if (isHindi) "Switch to EN" else "हिन्दी चुनें", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0E1629)),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "लाइव बबल प्रीव्यू" else "Live Bubble Preview",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (isHindi) {
                                    "आकार: ${selectedSize.toInt()}dp • पारदर्शिता: ${(opacity * 100).toInt()}%"
                                } else {
                                    "Size: ${selectedSize.toInt()}dp • Opacity: ${(opacity * 100).toInt()}%"
                                },
                                color = Color(0xFF94A3B8),
                                fontSize = 9.5.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(74.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF050816))
                                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(selectedSize.dp)
                                    .alpha(opacity)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(
                                                Color(0xFF6366F1),
                                                Color(0xFFA855F7),
                                                Color(0xFFEC4899)
                                            )
                                        )
                                    )
                                    .border(2.dp, Color.White, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Σ",
                                    color = Color.White,
                                    fontSize = (selectedSize * 0.42f).sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(2.dp)
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF10B981))
                                        .border(1.dp, Color.White, CircleShape)
                                )
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF121212)),
                    border = BorderStroke(1.dp, Color(0xFF222222)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) "बबल पारदर्शिता (Opacity)" else "Bubble Opacity",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${(opacity * 100).toInt()}%",
                                color = Color(0xFF38BDF8),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = opacity,
                            onValueChange = {
                                opacity = it
                                onBubbleOpacityChange(it)
                            },
                            valueRange = 0.3f..maxSafeOpacity,
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFF00E5FF),
                                activeTrackColor = Color(0xFF00E5FF),
                                inactiveTrackColor = Color(0xFF222222)
                            )
                        )
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF121212)),
                    border = BorderStroke(1.dp, Color(0xFF222222)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = if (isHindi) "बबल का आकार (Size)" else "Bubble Size",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val sizes = listOf(
                                Pair(44f, if (isHindi) "छोटा" else "Small"),
                                Pair(56f, if (isHindi) "मानक" else "Normal"),
                                Pair(68f, if (isHindi) "बड़ा" else "Large")
                            )
                            sizes.forEach { (sz, label) ->
                                val isSelected = selectedSize == sz
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isSelected) Color(0xFF00E5FF) else Color(0xFF000000),
                                    border = BorderStroke(1.dp, if (isSelected) Color(0xFF00E5FF) else Color(0xFF222222)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            selectedSize = sz
                                            onBubbleSizeChange(sz)
                                        }
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (isSelected) Color.Black else Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = onResetBubblePosition,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.65f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF38BDF8)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isHindi) "बबल पोज़िशन रीसेट करें" else "Reset Bubble Position",
                        color = Color(0xFF38BDF8),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            item {
                Button(
                    onClick = onStopFloatingService,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isHindi) "फ्लोटिंग बबल बंद करें" else "Stop Floating Bubble",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
internal fun FloatingHistorySurface(
    recentProblems: List<ProblemEntity>,
    isHindi: Boolean,
    onSelectEquation: (String) -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    val filtered = remember(recentProblems, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) recentProblems
        else recentProblems.filter {
            it.equation.lowercase().contains(q) || it.finalAnswer.lowercase().contains(q)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = onBack,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFF334155)),
                modifier = Modifier.height(28.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isHindi) "वापस मेनू" else "Back", fontSize = 10.sp, color = Color.White)
            }
            Text(
                text = if (isHindi) "📜 हाल के हल (${filtered.size})" else "📜 Recent History (${filtered.size})",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFFF87171), modifier = Modifier.size(14.dp))
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(if (isHindi) "इतिहास खोजें..." else "Search history...", fontSize = 11.sp, color = Color(0xFF94A3B8)) },
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(15.dp)) },
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(20.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Clear", tint = Color(0xFF94A3B8), modifier = Modifier.size(12.dp))
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = Color(0xFF00E5FF),
                unfocusedBorderColor = Color(0xFF222222),
                focusedContainerColor = Color(0xFF121212),
                unfocusedContainerColor = Color(0xFF121212)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        )

        Spacer(Modifier.height(6.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isHindi) "अभी कोई हालिया हल सहेजा नहीं गया है" else "No recent solved problems yet",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filtered, key = { it.id }) { item ->
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF121212)),
                        border = BorderStroke(1.dp, Color(0xFF222222)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectEquation(item.equation) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.equation,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "= ${item.finalAnswer}",
                                    color = Color(0xFF34D399),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("SigmaMath", item.finalAnswer))
                                    Toast.makeText(context, if (isHindi) "उत्तर कॉपी किया गया" else "Answer copied", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = Color(0xFF94A3B8), modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun QuickSolverInputSurface(
    currentEquation: String,
    isHindi: Boolean,
    autoStartVoiceSeq: Long = 0L,
    onSolveEquation: (String) -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var inputEquation by remember(currentEquation) { mutableStateOf(currentEquation) }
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

    LaunchedEffect(voiceState) {
        when (val st = voiceState) {
            is VoiceState.Success -> {
                inputEquation = st.recognizedText
                voiceRecognizer.resetState()
                onSolveEquation(st.recognizedText)
            }
            is VoiceState.Error -> {
                Toast.makeText(context, st.message, Toast.LENGTH_SHORT).show()
                voiceRecognizer.resetState()
            }
            else -> Unit
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = onBack,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFF1A1A1A)),
                modifier = Modifier.height(28.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isHindi) "वापस मेनू" else "Back", fontSize = 10.sp, color = Color.White)
            }
            Text(
                text = if (isHindi) "🧮 त्वरित गणित सॉल्वर" else "🧮 Quick Math Solver",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFFF87171), modifier = Modifier.size(14.dp))
            }
        }

        if (isVoiceActive) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFF1E1B4B),
                border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            ) {
                Text(
                    text = voicePartial.ifBlank { if (isHindi) "🎤 सुन रहा है... समीकरण बोलें" else "🎤 Listening... speak equation" },
                    color = Color(0xFF38BDF8),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        OutlinedTextField(
            value = inputEquation,
            onValueChange = { inputEquation = it },
            placeholder = { Text(if (isHindi) "यहाँ गणितीय प्रश्न लिखें या बोलें..." else "Type, paste, or speak equation...", fontSize = 11.sp, color = Color(0xFF94A3B8)) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = Color(0xFF00E5FF),
                unfocusedBorderColor = Color(0xFF222222),
                focusedContainerColor = Color(0xFF121212),
                unfocusedContainerColor = Color(0xFF121212)
            ),
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (inputEquation.isNotBlank()) {
                        IconButton(onClick = { inputEquation = "" }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Clear", tint = Color(0xFF94A3B8), modifier = Modifier.size(13.dp))
                        }
                    }
                    IconButton(
                        onClick = startVoiceInput,
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            if (isVoiceActive) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = if (isHindi) "बोलकर लिखें" else "Voice input",
                            tint = if (isVoiceActive) Color(0xFFF87171) else Color(0xFF34D399),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val text = cm.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                            if (text.isNotBlank()) inputEquation = text
                        },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(Icons.Default.ContentPaste, contentDescription = "Paste", tint = Color(0xFF38BDF8), modifier = Modifier.size(13.dp))
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
        )

        Spacer(Modifier.height(6.dp))

        Button(
            onClick = {
                if (inputEquation.isNotBlank()) {
                    onSolveEquation(inputEquation)
                }
            },
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF), contentColor = Color.Black),
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
        ) {
            Icon(Icons.Default.ElectricBolt, contentDescription = null, tint = Color.Black, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (isHindi) "⚡ तुरंत हल करें" else "⚡ Solve Offline",
                color = Color.Black,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(6.dp))

        val symbols = listOf("+", "-", "×", "÷", "=", "^", "√", "π", "x", "y", "(", ")", "d/dx", "∫", "lim", "log", "sin", "cos", "tan", "²")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            symbols.forEach { sym ->
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFF141414),
                    modifier = Modifier.clickable {
                        inputEquation += formatFloatingSymbolInsert(sym)
                    }
                ) {
                    Text(
                        text = sym,
                        color = Color(0xFFE2E8F0),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
