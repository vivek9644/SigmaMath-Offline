package com.sigmamath.solver.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sigmamath.solver.R
import com.sigmamath.solver.data.local.RevisionProgressTracker
import com.sigmamath.solver.data.model.MathFormula
import com.sigmamath.solver.data.repository.FormulaRepository
import com.sigmamath.solver.ui.components.FormulaFlashcardDialog
import com.sigmamath.solver.ui.components.FormulaQuizDialog
import com.sigmamath.solver.ui.components.PrettyMathText
import com.sigmamath.solver.ui.viewmodel.MathViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormulasScreen(
    viewModel: MathViewModel,
    modifier: Modifier = Modifier,
    onUseFormula: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val language by viewModel.language.collectAsStateWithLifecycle()
    val isHindi = language == "hi"

    val allFormulas by viewModel.allFormulas.collectAsStateWithLifecycle()
    val bookmarkedIds by viewModel.bookmarkedFormulaIds.collectAsStateWithLifecycle()
    val revisionProgress by RevisionProgressTracker.summary.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { RevisionProgressTracker.refresh(context) }
    val customCount = remember(allFormulas) { allFormulas.count { it.isCustom } }

    var selectedCategory by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var pendingDeleteFormula by remember { mutableStateOf<MathFormula?>(null) }
    var showFlashcards by remember { mutableStateOf(false) }
    var showMiniQuiz by remember { mutableStateOf(false) }
    var activeRevisionDeck by remember { mutableStateOf<List<MathFormula>>(emptyList()) }

    val categoryOptions = remember(isHindi) {
        FormulaRepository.categories.map { catKey ->
            catKey to FormulaRepository.localizedCategory(catKey, isHindi)
        }
    }

    val filteredFormulas = remember(allFormulas, bookmarkedIds, selectedCategory, searchQuery, isHindi) {
        allFormulas.filter { f ->
            val matchesCategory = when (selectedCategory) {
                "All" -> true
                "Bookmarked" -> bookmarkedIds.contains(f.id)
                "Custom" -> f.isCustom
                else -> f.category.equals(selectedCategory, ignoreCase = true)
            }
            val matchesQuery = searchQuery.isBlank() ||
                    f.title.contains(searchQuery, ignoreCase = true) ||
                    f.titleHi.contains(searchQuery, ignoreCase = true) ||
                    f.formula.contains(searchQuery, ignoreCase = true) ||
                    f.description.contains(searchQuery, ignoreCase = true) ||
                    f.descriptionHi.contains(searchQuery, ignoreCase = true) ||
                    f.category.contains(searchQuery, ignoreCase = true) ||
                    FormulaRepository.localizedCategory(f.category, isHindi).contains(searchQuery, ignoreCase = true)
            matchesCategory && matchesQuery
        }
    }

    BackHandler(enabled = onBack != null) {
        onBack?.invoke()
    }
    BackHandler(enabled = searchQuery.isNotBlank() || selectedCategory != "All") {
        searchQuery = ""
        selectedCategory = "All"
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
                .padding(horizontal = horizontalPadding)
        ) {
            // App Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (onBack != null) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("formulas_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = if (isHindi) "वापस" else "Back",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                    }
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
                            text = if (isHindi) "गणित सूत्र कोश" else "Math Formula Hub",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1
                        )
                        Text(
                            text = if (isHindi)
                                "${allFormulas.size} सूत्र • ${bookmarkedIds.size} बुकमार्क"
                            else
                                "${allFormulas.size} formulas • ${bookmarkedIds.size} saved",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { viewModel.setLanguage(if (isHindi) "en" else "hi") }
                            .testTag("language_toggle_formulas")
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    Icons.Default.Translate,
                                    contentDescription = if (isHindi) "भाषा बदलें" else "Switch Language",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isHindi) "हिंदी" else "EN",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    FilledTonalIconButton(
                        onClick = { showAddDialog = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("add_custom_formula_btn"),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = if (isHindi) "कस्टम सूत्र जोड़ें" else "Add Custom Formula"
                        )
                    }
                }
            }

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        if (isHindi) "सूत्र, अध्याय या नाम खोजें (जैसे त्रिकोणमिति, sin, क्षेत्रफल)..."
                        else "Search formulas, topics, or symbols...",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = if (isHindi) "खोजें" else "Search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("formula_clear_search_btn")
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = if (isHindi) "खोज साफ़ करें" else "Clear search",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .testTag("formula_search_input")
            )

            // Category Filter Row (13 categories: All, Bookmarked, Custom + 10 Math Domains)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                categoryOptions.forEach { (catKey, catLabel) ->
                    val isSelected = selectedCategory == catKey
                    val badgeSuffix = when (catKey) {
                        "Bookmarked" -> if (bookmarkedIds.isNotEmpty()) " (${bookmarkedIds.size})" else ""
                        "Custom" -> if (customCount > 0) " ($customCount)" else ""
                        else -> ""
                    }
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedCategory = catKey },
                        leadingIcon = when (catKey) {
                            "Bookmarked" -> {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Bookmark,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                            "Custom" -> {
                                {
                                    Icon(
                                        imageVector = Icons.Default.EditNote,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            else -> null
                        },
                        label = { Text("$catLabel$badgeSuffix", fontSize = 12.sp) },
                        shape = RoundedCornerShape(20.dp),
                        border = if (isSelected) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.testTag("formula_filter_$catKey")
                    )
                }
            }

            // 1-Tap Active Recall Revision Bar (Flashcards & Quick Mini Quiz for current filtered deck)
            if (filteredFormulas.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = {
                            activeRevisionDeck = filteredFormulas
                            showFlashcards = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("formulas_start_flashcards_btn")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Style,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(7.dp))
                            Column {
                                Text(
                                    text = if (isHindi) "रिवीज़न फ़्लैशकार्ड" else "Flashcards",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1
                                )
                                Text(
                                    text = if (isHindi) "${filteredFormulas.size} कार्ड तैयार" else "${filteredFormulas.size} cards ready",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = {
                            activeRevisionDeck = filteredFormulas
                            showMiniQuiz = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("formulas_start_quiz_btn")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Quiz,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(7.dp))
                            Column {
                                Text(
                                    text = if (isHindi) "मिनी क्विज़" else "Quick Quiz",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    maxLines = 1
                                )
                                Text(
                                    text = if (isHindi) "बोर्ड / SSC / JEE टेस्ट" else "Exam recall test",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Revision Progress, Daily Streak & Weak-Chapter Insights Card
            if (revisionProgress.dailyStreak > 0 || revisionProgress.totalMasteredCards > 0 || revisionProgress.totalQuizAttempted > 0) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .testTag("formulas_revision_progress_card")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer
                                ) {
                                    Text(
                                        text = if (isHindi) "🔥 ${revisionProgress.dailyStreak} दिन स्ट्रीक"
                                        else "🔥 ${revisionProgress.dailyStreak}d Streak",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                if (revisionProgress.totalQuizAttempted > 0) {
                                    Text(
                                        text = if (isHindi)
                                            "सटीकता: ${revisionProgress.overallQuizAccuracy}%"
                                        else
                                            "Accuracy: ${revisionProgress.overallQuizAccuracy}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Text(
                                text = if (isHindi)
                                    "${revisionProgress.totalMasteredCards} याद हुए"
                                else
                                    "${revisionProgress.totalMasteredCards} mastered",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (revisionProgress.weakCategories.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (isHindi) "दोहराएँ:" else "Focus:",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error
                                )
                                revisionProgress.weakCategories.forEach { weak ->
                                    AssistChip(
                                        onClick = { selectedCategory = weak.category },
                                        label = {
                                            Text(
                                                text = "${FormulaRepository.localizedCategory(weak.category, isHindi)} (${weak.accuracyPercent}%)",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        },
                                        modifier = Modifier.testTag("weak_chapter_${weak.category}")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Formulas List or Contextual Empty State
            if (filteredFormulas.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = when (selectedCategory) {
                                "Bookmarked" -> Icons.Default.BookmarkBorder
                                "Custom" -> Icons.AutoMirrored.Filled.NoteAdd
                                else -> Icons.Default.SearchOff
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = when (selectedCategory) {
                                "Bookmarked" -> if (isHindi) "अभी कोई सूत्र बुकमार्क नहीं है" else "No bookmarked formulas yet"
                                "Custom" -> if (isHindi) "अभी कोई कस्टम सूत्र नहीं जोड़ा गया" else "No custom formulas added yet"
                                else -> if (isHindi) "कोई मिलता-जुलता सूत्र नहीं मिला" else "No matching formulas found"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = when (selectedCategory) {
                                "Bookmarked" -> if (isHindi)
                                    "किसी भी सूत्र कार्ड पर बुकमार्क आइकन दबाकर उसे त्वरित रिवीजन के लिए सहेजें।"
                                else
                                    "Tap the bookmark icon on any formula card to pin it for quick revision."
                                "Custom" -> if (isHindi)
                                    "अपने परीक्षा नोट्स या शॉर्टकट सूत्र जोड़ें और उन्हें कभी भी खोजें।"
                                else
                                    "Create your own exam shortcuts and study formulas — stored offline permanently."
                                else -> if (isHindi)
                                    "खोज शब्द बदलें या अपना नया कस्टम सूत्र जोड़ें।"
                                else
                                    "Try another search term or add your own custom formula."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (selectedCategory == "Custom" || searchQuery.isNotBlank() || selectedCategory != "All") {
                            Spacer(modifier = Modifier.height(14.dp))
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (searchQuery.isNotBlank() || selectedCategory != "All") {
                                    OutlinedButton(
                                        onClick = {
                                            searchQuery = ""
                                            selectedCategory = "All"
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("empty_reset_filters_btn")
                                    ) {
                                        Icon(
                                            Icons.Default.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isHindi) "सभी सूत्र दिखाएँ" else "Reset Filters")
                                    }
                                }
                                if (selectedCategory == "Custom" || searchQuery.isNotBlank()) {
                                    Button(
                                        onClick = { showAddDialog = true },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("empty_add_custom_formula_btn")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isHindi) "नया कस्टम सूत्र जोड़ें" else "Add Custom Formula")
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(filteredFormulas, key = { it.id }) { formula ->
                        FormulaCard(
                            formula = formula,
                            isHindi = isHindi,
                            isBookmarked = bookmarkedIds.contains(formula.id),
                            onToggleBookmark = {
                                viewModel.toggleFormulaBookmark(formula.id)
                            },
                            onDeleteCustom = if (formula.isCustom) {
                                { pendingDeleteFormula = formula }
                            } else null,
                            onUseInSolver = {
                                if (formula.example.isNotBlank()) {
                                    viewModel.setEquation(formula.example)
                                    viewModel.solve()
                                } else {
                                    viewModel.setEquation(formula.formula)
                                }
                                onUseFormula()
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddCustomFormulaDialog(
            isHindi = isHindi,
            onDismiss = { showAddDialog = false },
            onSave = { title, titleHi, category, expr, description, example ->
                viewModel.addCustomFormula(
                    title = title,
                    titleHi = titleHi.ifBlank { title },
                    category = category,
                    formula = expr,
                    description = description,
                    example = example
                )
                showAddDialog = false
                Toast.makeText(
                    context,
                    if (isHindi) "नया कस्टम सूत्र सहेजा गया!" else "Custom formula saved!",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    pendingDeleteFormula?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteFormula = null },
            title = {
                Text(if (isHindi) "कस्टम सूत्र हटाएँ?" else "Delete Custom Formula?")
            },
            text = {
                Text(
                    if (isHindi)
                        "क्या आप \"${target.titleHi}\" को स्थायी रूप से हटाना चाहते हैं?"
                    else
                        "Are you sure you want to permanently delete \"${target.title}\"?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteCustomFormula(target.id)
                        pendingDeleteFormula = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(if (isHindi) "हटाएँ" else "Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteFormula = null }) {
                    Text(if (isHindi) "रद्द करें" else "Cancel")
                }
            }
        )
    }

    if (showFlashcards && activeRevisionDeck.isNotEmpty()) {
        FormulaFlashcardDialog(
            deck = activeRevisionDeck,
            deckLabel = FormulaRepository.localizedCategory(selectedCategory, isHindi),
            bookmarkedIds = bookmarkedIds,
            isHindi = isHindi,
            onToggleBookmark = { id -> viewModel.toggleFormulaBookmark(id) },
            onTryInSolver = { formula ->
                showFlashcards = false
                val targetExpr = formula.example.ifBlank { formula.formula }
                viewModel.setEquation(targetExpr)
                viewModel.solve()
                onUseFormula()
            },
            onSwitchToQuiz = {
                showFlashcards = false
                showMiniQuiz = true
            },
            onDismiss = { showFlashcards = false }
        )
    }

    if (showMiniQuiz && activeRevisionDeck.isNotEmpty()) {
        FormulaQuizDialog(
            deck = activeRevisionDeck,
            allFormulas = allFormulas,
            deckLabel = FormulaRepository.localizedCategory(selectedCategory, isHindi),
            bookmarkedIds = bookmarkedIds,
            isHindi = isHindi,
            onToggleBookmark = { id -> viewModel.toggleFormulaBookmark(id) },
            onSwitchToFlashcards = {
                showMiniQuiz = false
                showFlashcards = true
            },
            onDismiss = { showMiniQuiz = false }
        )
    }
}

@Composable
fun FormulaCard(
    formula: MathFormula,
    isHindi: Boolean,
    isBookmarked: Boolean = false,
    onToggleBookmark: () -> Unit = {},
    onDeleteCustom: (() -> Unit)? = null,
    onUseInSolver: () -> Unit
) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isBookmarked) 1.5.dp else 1.dp,
                color = if (isBookmarked) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(18.dp)
            )
            .clickable { expanded = !expanded }
            .testTag("formula_card_${formula.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = FormulaRepository.localizedCategory(formula.category, isHindi),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (formula.isCustom) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = if (isHindi) "कस्टम" else "Custom",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleBookmark,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("bookmark_formula_${formula.id}")
                    ) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = if (isBookmarked) {
                                if (isHindi) "बुकमार्क हटाएँ" else "Remove bookmark"
                            } else {
                                if (isHindi) "बुकमार्क करें" else "Bookmark formula"
                            },
                            tint = if (isBookmarked) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(
                                ClipData.newPlainText(
                                    "Formula",
                                    "${if (isHindi) formula.titleHi else formula.title}: ${formula.formula}"
                                )
                            )
                            Toast.makeText(
                                context,
                                if (isHindi) "सूत्र कॉपी किया गया!" else "Formula copied!",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("copy_formula_${formula.id}")
                    ) {
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = if (isHindi) "कॉपी करें" else "Copy",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (onDeleteCustom != null) {
                        IconButton(
                            onClick = onDeleteCustom,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("delete_custom_formula_${formula.id}")
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = if (isHindi) "सूत्र हटाएँ" else "Delete formula",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) {
                            if (isHindi) "छोटा करें" else "Collapse"
                        } else {
                            if (isHindi) "विस्तार करें" else "Expand"
                        },
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = if (isHindi) formula.titleHi else formula.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Main Formula Box
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
            ) {
                Box(modifier = Modifier.padding(12.dp)) {
                    PrettyMathText(
                        expression = formula.formula,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        textColor = MaterialTheme.colorScheme.primary
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column {
                    val desc = if (isHindi) formula.descriptionHi else formula.description
                    if (desc.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 18.sp
                        )
                    }

                    val hasExample = formula.example.isNotBlank()
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Text(
                                text = if (hasExample) {
                                    if (isHindi) "उदाहरण प्रश्न:" else "Example Problem:"
                                } else {
                                    if (isHindi) "मान भरने हेतु सूत्र:" else "Formula Template:"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            PrettyMathText(
                                expression = if (hasExample) formula.example else formula.formula,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                textColor = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        if (hasExample) {
                            Button(
                                onClick = onUseInSolver,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("use_formula_${formula.id}")
                            ) {
                                Icon(Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    if (isHindi) "हल करके देखें" else "Try Example",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            OutlinedButton(
                                onClick = onUseInSolver,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("use_formula_${formula.id}")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    if (isHindi) "सॉल्वर में लिखें" else "Load in Solver",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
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
private fun AddCustomFormulaDialog(
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSave: (title: String, titleHi: String, category: String, formula: String, description: String, example: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var titleHi by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(FormulaRepository.editableCategories.first()) }
    var formulaExpr by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var example by remember { mutableStateOf("") }

    val canSave = title.isNotBlank() && formulaExpr.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.AddCircleOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isHindi) "नया कस्टम सूत्र जोड़ें" else "Add Custom Formula",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(if (isHindi) "सूत्र का नाम *" else "Formula Title *") },
                    placeholder = {
                        Text(if (isHindi) "उदा. Kinematic Equation" else "e.g., Kinematic Equation")
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_formula_title_input")
                )

                OutlinedTextField(
                    value = titleHi,
                    onValueChange = { titleHi = it },
                    label = { Text(if (isHindi) "हिंदी नाम (वैकल्पिक)" else "Hindi Title (Optional)") },
                    placeholder = {
                        Text(if (isHindi) "उदा. गति का समीकरण" else "e.g., गति का समीकरण")
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_formula_title_hi_input")
                )

                Text(
                    text = if (isHindi) "श्रेणी चुनें:" else "Select Category:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FormulaRepository.editableCategories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(FormulaRepository.localizedCategory(cat, isHindi), fontSize = 11.sp) }
                        )
                    }
                }

                OutlinedTextField(
                    value = formulaExpr,
                    onValueChange = { formulaExpr = it },
                    label = { Text(if (isHindi) "गणितीय सूत्र *" else "Math Expression *") },
                    placeholder = {
                        Text(if (isHindi) "उदा. v^2 = u^2 + 2as या (a+b)/2" else "e.g., v^2 = u^2 + 2as or (a+b)/2")
                    },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_formula_expr_input")
                )

                if (formulaExpr.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = if (isHindi) "लाइव प्रीव्यू:" else "Live Preview:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            PrettyMathText(
                                expression = formulaExpr,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                textColor = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(if (isHindi) "विवरण / नोट्स (वैकल्पिक)" else "Description / Notes (Optional)") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_formula_desc_input")
                )

                OutlinedTextField(
                    value = example,
                    onValueChange = { example = it },
                    label = { Text(if (isHindi) "उदाहरण प्रश्न (वैकल्पिक)" else "Try-in-Solver Example (Optional)") },
                    placeholder = { Text("2x + 5 = 15") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_formula_example_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        title.trim(),
                        titleHi.trim(),
                        selectedCategory,
                        formulaExpr.trim(),
                        description.trim(),
                        example.trim()
                    )
                },
                enabled = canSave,
                modifier = Modifier.testTag("save_custom_formula_btn")
            ) {
                Text(if (isHindi) "सहेजें" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isHindi) "रद्द करें" else "Cancel")
            }
        }
    )
}
