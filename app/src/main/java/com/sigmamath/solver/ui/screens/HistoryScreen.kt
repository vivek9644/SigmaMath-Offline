package com.sigmamath.solver.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sigmamath.solver.data.local.ProblemEntity
import com.sigmamath.solver.ui.components.PrettyMathText
import com.sigmamath.solver.ui.viewmodel.MathViewModel
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: MathViewModel,
    modifier: Modifier = Modifier,
    onSelectProblem: () -> Unit,
    onBack: (() -> Unit)? = null,
    onOpenBackupSettings: (() -> Unit)? = null
) {
    val language by viewModel.language.collectAsStateWithLifecycle()
    val isHindi = language == "hi"

    val allHistory by viewModel.allHistory.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val categoryFilter by viewModel.categoryFilter.collectAsStateWithLifecycle()
    val displayList by viewModel.filteredHistory.collectAsStateWithLifecycle()

    if (onBack != null) {
        BackHandler(onBack = onBack)
    }

    var showClearDialog by remember { mutableStateOf(false) }
    val dateFormatter = remember(isHindi) {
        SimpleDateFormat(
            "dd MMM, hh:mm a",
            if (isHindi) Locale.forLanguageTag("hi-IN") else Locale.getDefault()
        )
    }

    val categories = if (isHindi) {
        listOf(
            "All" to "सभी",
            "Favorites" to "पसंदीदा ⭐",
            "Algebra" to "बीजगणित",
            "Calculus" to "कलन",
            "Trigonometry" to "त्रिकोणमिति",
            "Geometry" to "ज्यामिति",
            "Statistics" to "सांख्यिकी",
            "Arithmetic" to "अंकगणित",
            "Matrices" to "आव्यूह",
            "Logarithms" to "लघुगणक",
            "Combinatorics" to "क्रमचय-संचय",
            "Fractions" to "भिन्न",
            "Linear Systems" to "युग्म समीकरण",
            "Word Problems" to "इबारती प्रश्न"
        )
    } else {
        listOf(
            "All" to "All",
            "Favorites" to "Favorites ⭐",
            "Algebra" to "Algebra",
            "Calculus" to "Calculus",
            "Trigonometry" to "Trigonometry",
            "Geometry" to "Geometry",
            "Statistics" to "Statistics",
            "Arithmetic" to "Arithmetic",
            "Matrices" to "Matrices",
            "Logarithms" to "Logarithms",
            "Combinatorics" to "Combinatorics",
            "Fractions" to "Fractions",
            "Linear Systems" to "Linear Systems",
            "Word Problems" to "Word Problems"
        )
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
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onBack != null) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .testTag("history_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = if (isHindi) "सॉल्वर पर वापस" else "Back to Solver",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                    Column {
                        Text(
                            text = if (isHindi) "लाइब्रेरी एवं इतिहास" else "Library & History",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${displayList.size} ${if (isHindi) "समीकरण सहेजे गए" else "saved equations"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { viewModel.setLanguage(if (isHindi) "en" else "hi") }
                            .testTag("language_toggle_history")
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
                    if (onOpenBackupSettings != null) {
                        IconButton(
                            onClick = onOpenBackupSettings,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("history_backup_settings_btn")
                        ) {
                            Icon(
                                Icons.Default.CloudDone,
                                contentDescription = if (isHindi) "बैकअप व एक्सपोर्ट सेटिंग्स" else "Backup & Export in Settings",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (displayList.isNotEmpty()) {
                        IconButton(
                            onClick = { showClearDialog = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("clear_history_btn")
                        ) {
                            Icon(
                                Icons.Default.DeleteSweep,
                                contentDescription = if (isHindi) "सब हटाएँ" else "Clear All",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.setSearchQuery(it) },
                placeholder = {
                    Text(
                        if (isHindi) "समीकरण या उत्तर खोजें..." else "Search equations or answers...",
                        fontSize = 13.sp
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
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = if (isHindi) "खोज साफ़ करें" else "Clear search"
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .testTag("history_search_input")
            )

            // Filter Chips Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                categories.forEach { (catKey, catLabel) ->
                    FilterChip(
                        selected = categoryFilter == catKey,
                        onClick = { viewModel.setCategoryFilter(catKey) },
                        label = { Text(catLabel, fontSize = 12.sp) },
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.testTag("filter_$catKey")
                    )
                }
            }

        // History Items List
        if (displayList.isEmpty()) {
            val hasActiveFilter = searchQuery.isNotBlank() || categoryFilter != "All"
            val isFilteredEmpty = hasActiveFilter && allHistory.isNotEmpty()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 60.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        if (isFilteredEmpty) Icons.Default.FilterAltOff else Icons.Default.HistoryEdu,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (isFilteredEmpty) {
                            if (isHindi) "इस खोज या फ़िल्टर में कोई प्रश्न नहीं मिला" else "No matching problems found"
                        } else {
                            if (isHindi) "कोई सहेजा गया प्रश्न नहीं मिला" else "No history items yet"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isFilteredEmpty) {
                            if (isHindi) "सभी सहेजे गए प्रश्न देखने के लिए फ़िल्टर रीसेट करें।"
                            else "Reset your search or category filter to view all saved items."
                        } else {
                            if (isHindi) "समीकरण हल करें और वे यहाँ अपने आप सहेज लिए जाएँगे।"
                            else "Solve equations and they will be saved here automatically."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                    if (isFilteredEmpty) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = {
                                viewModel.setSearchQuery("")
                                viewModel.setCategoryFilter("All")
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("history_reset_filter_btn")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isHindi) "फ़िल्टर रीसेट करें" else "Reset Filter")
                        }
                    } else if (onOpenBackupSettings != null) {
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedButton(
                            onClick = onOpenBackupSettings,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("history_empty_restore_btn")
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isHindi) "सेटिंग्स से बैकअप रिस्टोर करें" else "Restore Backup in Settings")
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                items(displayList, key = { it.id }) { item ->
                    val formattedDate = remember(item.timestamp, dateFormatter) {
                        dateFormatter.format(Date(item.timestamp))
                    }
                    HistoryItemCard(
                        item = item,
                        isHindi = isHindi,
                        dateStr = formattedDate,
                        onSelect = {
                            viewModel.loadFromHistory(item)
                            onSelectProblem()
                        },
                        onToggleFavorite = { viewModel.toggleFavorite(item) },
                        onDelete = { viewModel.deleteProblem(item) }
                    )
            }
        }
    }
    }

    if (showClearDialog) {
        val activeCategoryLabel = categories.firstOrNull { it.first == categoryFilter }?.second ?: categoryFilter
        val isFavoritesFilter = categoryFilter == "Favorites"
        val isSpecificCategory = categoryFilter != "All" && !isFavoritesFilter
        var alsoDeleteFavorites by remember(showClearDialog, categoryFilter) {
            mutableStateOf(isFavoritesFilter)
        }

        AlertDialog(
            onDismissRequest = { showClearDialog = false },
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
                    text = when {
                        isFavoritesFilter -> if (isHindi) "पसंदीदा (⭐) इतिहास हटाएँ?" else "Clear Favorites History?"
                        isSpecificCategory -> if (isHindi) "'$activeCategoryLabel' इतिहास साफ़ करें?" else "Clear '$activeCategoryLabel' History?"
                        else -> if (isHindi) "इतिहास साफ़ करें?" else "Clear History?"
                    },
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = when {
                            isFavoritesFilter -> if (isHindi)
                                "यह केवल पसंदीदा (⭐) चिह्नित समीकरणों को स्थायी रूप से हटा देगा।"
                            else
                                "This will permanently delete your Favorite (⭐) equations."
                            isSpecificCategory -> if (isHindi)
                                "केवल '$activeCategoryLabel' श्रेणी के सहेजे गए सवाल हटाए जाएँगे। आपके पसंदीदा (⭐) सवाल सुरक्षित रहेंगे।"
                            else
                                "Only saved problems in '$activeCategoryLabel' will be removed. Your Favorites (⭐) stay protected by default."
                            else -> if (isHindi)
                                "सहेजे गए समीकरण हटाए जाएँगे। आपके पसंदीदा (⭐) सवाल सुरक्षित रहेंगे जब तक आप नीचे टिक न करें।"
                            else
                                "Saved history will be cleared. Your Favorites (⭐) remain protected unless you check the box below."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (!isFavoritesFilter) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .toggleable(
                                    value = alsoDeleteFavorites,
                                    role = Role.Checkbox,
                                    onValueChange = { alsoDeleteFavorites = it }
                                )
                                .testTag("clear_history_include_favorites_checkbox")
                        ) {
                            Checkbox(
                                checked = alsoDeleteFavorites,
                                onCheckedChange = null
                            )
                            Text(
                                text = if (isHindi) "पसंदीदा (⭐) सवाल भी हटाएँ" else "Also delete Favorites (⭐)",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllHistory(
                            includeFavorites = alsoDeleteFavorites,
                            categoryFilter = categoryFilter
                        )
                        showClearDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("history_confirm_clear_yes_btn")
                ) {
                    Text(
                        text = if (isHindi) "हाँ, हटाएँ (Yes)" else "Yes, Delete",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showClearDialog = false },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("history_confirm_clear_cancel_btn")
                ) {
                    Text(if (isHindi) "नहीं / रद्द करें" else "No / Cancel")
                }
            }
        )
    }
}
}

@Composable
fun HistoryItemCard(
    item: ProblemEntity,
    isHindi: Boolean,
    dateStr: String,
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit
) {

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("history_card_${item.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    val catText = if (isHindi) {
                        val lowerCat = item.category.lowercase()
                        when {
                            lowerCat.contains("matrix") || lowerCat.contains("matrices") -> "आव्यूह"
                            lowerCat.contains("log") -> "लघुगणक"
                            lowerCat.contains("combinat") -> "क्रमचय-संचय"
                            lowerCat.contains("fraction") -> "भिन्न"
                            lowerCat.contains("linear system") -> "युग्म समीकरण"
                            lowerCat.contains("word problem") || lowerCat.contains("इबारती") -> "इबारती प्रश्न"
                            lowerCat.contains("algebra") || lowerCat.contains("polynomial") || lowerCat.contains("quadratic") || lowerCat.contains("inequal") -> "बीजगणित"
                            lowerCat.contains("calculus") || lowerCat.contains("derivative") || lowerCat.contains("integral") || lowerCat.contains("limit") || lowerCat.contains("series") -> "कलन"
                            lowerCat.contains("trig") -> "त्रिकोणमिति"
                            lowerCat.contains("arithmetic") || lowerCat.contains("percent") -> "अंकगणित"
                            lowerCat.contains("geometry") -> "ज्यामिति"
                            lowerCat.contains("stat") -> "सांख्यिकी"
                            else -> item.category
                        }
                    } else item.category
                    Text(
                        text = catText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = dateStr,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("fav_btn_${item.id}")
                    ) {
                        Icon(
                            imageVector = if (item.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = if (isHindi) "पसंदीदा" else "Favorite",
                            tint = if (item.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("delete_btn_${item.id}")
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = if (isHindi) "हटाएँ" else "Delete",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            PrettyMathText(
                expression = item.equation,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                textColor = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(6.dp))

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Text(
                            text = if (isHindi) "उत्तर: " else "Ans: ",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        PrettyMathText(
                            expression = item.finalAnswer,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            textColor = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (isHindi) "हल देखें" else "View Steps",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}
