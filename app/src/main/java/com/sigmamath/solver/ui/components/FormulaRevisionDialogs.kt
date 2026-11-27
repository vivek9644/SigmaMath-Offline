package com.sigmamath.solver.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sigmamath.solver.data.local.RevisionProgressTracker
import com.sigmamath.solver.data.model.MathFormula
import com.sigmamath.solver.data.repository.FormulaRepository

// =========================================================================
// 1. INTERACTIVE 3D FLIP FLASHCARD REVISION DIALOG
// =========================================================================
@Composable
fun FormulaFlashcardDialog(
    deck: List<MathFormula>,
    deckLabel: String,
    bookmarkedIds: Set<String>,
    isHindi: Boolean,
    onToggleBookmark: (String) -> Unit,
    onTryInSolver: (MathFormula) -> Unit,
    onSwitchToQuiz: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var queue by remember(deck) { mutableStateOf(deck.distinctBy { it.id }) }
    var masteredIds by remember(deck) { mutableStateOf(emptySet<String>()) }
    var reviewCount by remember(deck) { mutableIntStateOf(0) }
    var isFlipped by remember { mutableStateOf(false) }

    val totalUnique = remember(deck) { deck.distinctBy { it.id }.size.coerceAtLeast(1) }
    val currentCard = queue.firstOrNull()
    val progress = (masteredIds.size.toFloat() / totalUnique.toFloat()).coerceIn(0f, 1f)

    val rotationY by animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "flashcard_flip"
    )

    fun restartDeck(shuffle: Boolean) {
        val base = deck.distinctBy { it.id }
        queue = if (shuffle) base.shuffled() else base
        masteredIds = emptySet()
        reviewCount = 0
        isFlipped = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(26.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.86f)
                .widthIn(max = 520.dp)
                .testTag("formula_flashcard_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isHindi) "रिवीज़न फ़्लैशकार्ड" else "Revision Flashcards",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "$deckLabel • ${masteredIds.size}/$totalUnique " +
                                    if (isHindi) "याद हुए" else "mastered",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { restartDeck(shuffle = true) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("flashcard_shuffle_btn")
                        ) {
                            Icon(
                                Icons.Default.Shuffle,
                                contentDescription = if (isHindi) "क्रम बदलें" else "Shuffle Deck",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("flashcard_close_btn")
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = if (isHindi) "बंद करें" else "Close"
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Spacer(Modifier.height(14.dp))

                if (currentCard == null) {
                    // Session Completed View
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(80.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.EmojiEvents,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(44.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = if (isHindi) "सभी सूत्र दोहरा लिए गए!" else "Deck Complete!",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (isHindi)
                                "आपने $totalUnique सूत्रों का रिवीज़न पूरा किया (पुनरावृत्ति: $reviewCount बार)।"
                            else
                                "You mastered all $totalUnique formulas in this deck ($reviewCount extra reviews).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(22.dp))
                        Button(
                            onClick = onSwitchToQuiz,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("flashcard_done_start_quiz_btn")
                        ) {
                            Icon(Icons.Default.Quiz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isHindi) "अब मिनी क्विज़ से टेस्ट लें" else "Test Yourself with Mini Quiz",
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { restartDeck(shuffle = true) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("flashcard_restart_btn")
                        ) {
                            Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isHindi) "दोबारा अभ्यास करें" else "Practice Again",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    val isBookmarked = bookmarkedIds.contains(currentCard.id)
                    val remaining = queue.size

                    // 3D Flipping Flashcard Container
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .graphicsLayer {
                                this.rotationY = rotationY
                                cameraDistance = 14f * density
                            }
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.surface,
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                                    )
                                )
                            )
                            .border(
                                width = 1.5.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(24.dp)
                            )
                            .clickable { isFlipped = !isFlipped }
                            .testTag("flashcard_interactive_card")
                    ) {
                        if (rotationY <= 90f) {
                            // FRONT FACE (Question / Formula Title)
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = FormulaRepository.localizedCategory(currentCard.category, isHindi),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = if (isHindi) "शेष: $remaining" else "$remaining left",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        IconButton(
                                            onClick = { onToggleBookmark(currentCard.id) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                                contentDescription = if (isHindi) "बुकमार्क" else "Bookmark",
                                                tint = if (isBookmarked) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (isHindi) "इस सूत्र को याद करें:" else "Recall the formula for:",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    Text(
                                        text = if (isHindi) currentCard.titleHi else currentCard.title,
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        lineHeight = 30.sp
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.TouchApp,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (isHindi) "उत्तर देखने के लिए कार्ड टैप करें" else "Tap card to flip & reveal formula",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        } else {
                            // BACK FACE (Counter-rotated so text reads naturally!)
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { this.rotationY = 180f }
                                    .padding(20.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isHindi) currentCard.titleHi else currentCard.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onToggleBookmark(currentCard.id) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                            contentDescription = if (isHindi) "बुकमार्क" else "Bookmark",
                                            tint = if (isBookmarked) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp)
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                        shape = RoundedCornerShape(16.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 22.dp)
                                        ) {
                                            PrettyMathText(
                                                expression = currentCard.formula,
                                                fontSize = 21.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                textColor = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }

                                    val desc = if (isHindi) currentCard.descriptionHi else currentCard.description
                                    if (desc.isNotBlank()) {
                                        Spacer(Modifier.height(14.dp))
                                        Text(
                                            text = desc,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            lineHeight = 20.sp
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = { onTryInSolver(currentCard) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 44.dp)
                                        .testTag("flashcard_try_solver_btn")
                                ) {
                                    Icon(Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (isHindi) "उदाहरण हल करके देखें" else "Try Example in Solver",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Bottom Action Bar
                    if (!isFlipped) {
                        Button(
                            onClick = { isFlipped = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("flashcard_reveal_btn")
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isHindi) "सूत्र देखें" else "Reveal Formula",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    reviewCount += 1
                                    isFlipped = false
                                    queue = if (queue.size > 1) {
                                        queue.drop(1) + currentCard
                                    } else {
                                        queue
                                    }
                                },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f),
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .testTag("flashcard_review_again_btn")
                            ) {
                                Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isHindi) "फिर दोहराएँ" else "Review Again",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }

                            Button(
                                onClick = {
                                    masteredIds = masteredIds + currentCard.id
                                    RevisionProgressTracker.recordFlashcardMastered(context, currentCard.category)
                                    isFlipped = false
                                    queue = queue.drop(1)
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1.1f)
                                    .heightIn(min = 52.dp)
                                    .testTag("flashcard_got_it_btn")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isHindi) "याद हो गया" else "Got It!",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 2. QUICK REVISION MINI-QUIZ DIALOG
// =========================================================================
@Composable
fun FormulaQuizDialog(
    deck: List<MathFormula>,
    allFormulas: List<MathFormula>,
    deckLabel: String,
    bookmarkedIds: Set<String>,
    isHindi: Boolean,
    onToggleBookmark: (String) -> Unit,
    onSwitchToFlashcards: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var quizSeed by remember { mutableIntStateOf(0) }
    val questions = remember(deck, allFormulas, quizSeed) {
        FormulaRevisionEngine.buildQuizQuestions(
            deck = deck,
            allFormulas = allFormulas,
            maxQuestions = minOf(8, deck.distinctBy { it.id }.size.coerceAtLeast(1))
        )
    }

    var currentIndex by remember(quizSeed) { mutableIntStateOf(0) }
    var selectedOption by remember(quizSeed, currentIndex) { mutableStateOf<Int?>(null) }
    var correctCount by remember(quizSeed) { mutableIntStateOf(0) }
    var streak by remember(quizSeed) { mutableIntStateOf(0) }
    var bestStreak by remember(quizSeed) { mutableIntStateOf(0) }
    var missedFormulas by remember(quizSeed) { mutableStateOf<List<MathFormula>>(emptyList()) }
    var quizFinished by remember(quizSeed) { mutableStateOf(false) }

    val totalQuestions = questions.size.coerceAtLeast(1)
    val currentQuestion = questions.getOrNull(currentIndex)
    val progress = if (quizFinished) 1f else ((currentIndex + if (selectedOption != null) 1 else 0).toFloat() / totalQuestions.toFloat()).coerceIn(0f, 1f)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(26.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f)
                .widthIn(max = 520.dp)
                .testTag("formula_quiz_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isHindi) "त्वरित सूत्र मिनी क्विज़" else "Quick Formula Mini Quiz",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = if (quizFinished) {
                                "$deckLabel • " + if (isHindi) "परिणाम" else "Summary"
                            } else {
                                "$deckLabel • ${currentIndex + 1}/$totalQuestions"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (!quizFinished && streak >= 2) {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = "🔥 $streak",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("quiz_close_btn")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = if (isHindi) "बंद करें" else "Close")
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Spacer(Modifier.height(14.dp))

                if (quizFinished || currentQuestion == null) {
                    val percent = FormulaRevisionEngine.calculateMasteryPercent(correctCount, totalQuestions)
                    val (tierTitle, tierSubtitle) = FormulaRevisionEngine.getResultTier(percent, isHindi)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(20.dp)
                            ) {
                                Text(
                                    text = "$percent%",
                                    style = MaterialTheme.typography.displaySmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("quiz_score_percent")
                                )
                                Text(
                                    text = if (isHindi)
                                        "$correctCount / $totalQuestions सही • सर्वश्रेष्ठ स्ट्रीक: $bestStreak"
                                    else
                                        "$correctCount / $totalQuestions Correct • Best Streak: $bestStreak",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = tierTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = tierSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        if (missedFormulas.isNotEmpty()) {
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = if (isHindi) "दोहराने योग्य सूत्र (1-टैप बुकमार्क करें):"
                                else "Missed Formulas (Tap bookmark to save):",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                            )
                            missedFormulas.distinctBy { it.id }.forEach { missed ->
                                val saved = bookmarkedIds.contains(missed.id)
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(12.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (isHindi) missed.titleHi else missed.title,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(Modifier.height(3.dp))
                                            PrettyMathText(
                                                expression = missed.formula,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                textColor = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(
                                            onClick = { onToggleBookmark(missed.id) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                                contentDescription = if (isHindi) "बुकमार्क" else "Bookmark",
                                                tint = if (saved) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { quizSeed += 1 },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("quiz_play_again_btn")
                        ) {
                            Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isHindi) "नया क्विज़ शुरू करें" else "Play New Quiz",
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onSwitchToFlashcards,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("quiz_switch_flashcards_btn")
                        ) {
                            Icon(Icons.Default.Style, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isHindi) "फ़्लैशकार्ड से दोहराएँ" else "Revise with Flashcards",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    val answered = selectedOption != null
                    val target = currentQuestion.targetFormula

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Question Prompt Card
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = FormulaRepository.localizedCategory(target.category, isHindi),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = when (currentQuestion.type) {
                                        QuizQuestionType.FORMULA_FROM_TITLE ->
                                            if (isHindi) "सही गणितीय सूत्र चुनें:" else "Select the correct formula for:"
                                        QuizQuestionType.TITLE_FROM_FORMULA ->
                                            if (isHindi) "यह सूत्र किस अवधारणा का है?" else "Which formula is shown below?"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(8.dp))
                                if (currentQuestion.type == QuizQuestionType.FORMULA_FROM_TITLE) {
                                    Text(
                                        text = if (isHindi) target.titleHi else target.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                } else {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Box(modifier = Modifier.padding(14.dp)) {
                                            PrettyMathText(
                                                expression = target.formula,
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                textColor = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Answer Options
                        currentQuestion.options.forEachIndexed { optIdx, optionFormula ->
                            val isSelected = selectedOption == optIdx
                            val isCorrect = optIdx == currentQuestion.correctIndex

                            val containerColor = when {
                                !answered -> MaterialTheme.colorScheme.surface
                                isCorrect -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                                isSelected -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f)
                                else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
                            }
                            val borderColor = when {
                                !answered -> MaterialTheme.colorScheme.outlineVariant
                                isCorrect -> MaterialTheme.colorScheme.primary
                                isSelected -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            }

                            Surface(
                                onClick = {
                                    if (!answered) {
                                        selectedOption = optIdx
                                        RevisionProgressTracker.recordQuizAnswer(context, target.category, isCorrect)
                                        if (isCorrect) {
                                            correctCount += 1
                                            streak += 1
                                            if (streak > bestStreak) bestStreak = streak
                                        } else {
                                            streak = 0
                                            missedFormulas = missedFormulas + target
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = containerColor,
                                border = BorderStroke(if (answered && (isCorrect || isSelected)) 1.5.dp else 1.dp, borderColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 56.dp)
                                    .testTag("quiz_option_$optIdx")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (answered && isCorrect) MaterialTheme.colorScheme.primary
                                        else if (answered && isSelected) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = listOf("A", "B", "C", "D").getOrElse(optIdx) { "${optIdx + 1}" },
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (answered && (isCorrect || isSelected)) Color.White
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Box(modifier = Modifier.weight(1f)) {
                                        if (currentQuestion.type == QuizQuestionType.FORMULA_FROM_TITLE) {
                                            PrettyMathText(
                                                expression = optionFormula.formula,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                textColor = MaterialTheme.colorScheme.onSurface
                                            )
                                        } else {
                                            Text(
                                                text = if (isHindi) optionFormula.titleHi else optionFormula.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                    if (answered && isCorrect) {
                                        Icon(
                                            Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    } else if (answered && isSelected) {
                                        Icon(
                                            Icons.Default.Cancel,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Instant Learning Feedback Banner after answer
                        AnimatedVisibility(visible = answered) {
                            val desc = if (isHindi) target.descriptionHi else target.description
                            val wasCorrect = selectedOption == currentQuestion.correctIndex
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (wasCorrect) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = if (wasCorrect) {
                                            if (isHindi) "बिल्कुल सही!" else "Spot on!"
                                        } else {
                                            if (isHindi) "सही उत्तर ऊपर हाइलाइट किया गया है" else "Correct answer highlighted above"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (wasCorrect) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                    )
                                    if (desc.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = desc,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            lineHeight = 18.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Button(
                        onClick = {
                            if (currentIndex + 1 < questions.size) {
                                currentIndex += 1
                            } else {
                                quizFinished = true
                            }
                        },
                        enabled = answered,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("quiz_next_btn")
                    ) {
                        Text(
                            text = if (currentIndex + 1 < questions.size) {
                                if (isHindi) "अगला प्रश्न" else "Next Question"
                            } else {
                                if (isHindi) "परिणाम देखें" else "View Results"
                            },
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
