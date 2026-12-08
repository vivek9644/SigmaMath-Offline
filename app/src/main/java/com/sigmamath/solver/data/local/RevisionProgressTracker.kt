package com.sigmamath.solver.data.local

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import kotlin.math.roundToInt

data class CategoryMastery(
    val category: String,
    val correct: Int,
    val attempted: Int
) {
    val accuracyPercent: Int
        get() = if (attempted <= 0) 0 else ((correct.toFloat() / attempted.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
}

data class RevisionProgressSummary(
    val dailyStreak: Int = 0,
    val totalMasteredCards: Int = 0,
    val totalQuizCorrect: Int = 0,
    val totalQuizAttempted: Int = 0,
    val categoryStats: List<CategoryMastery> = emptyList()
) {
    val overallQuizAccuracy: Int
        get() = if (totalQuizAttempted <= 0) 0 else ((totalQuizCorrect.toFloat() / totalQuizAttempted.toFloat()) * 100f).roundToInt().coerceIn(0, 100)

    /** Chapters sorted weakest-first (only categories with at least 1 attempt and < 85% accuracy). */
    val weakCategories: List<CategoryMastery>
        get() = categoryStats
            .filter { it.attempted > 0 && it.accuracyPercent < 85 }
            .sortedWith(compareBy<CategoryMastery> { it.accuracyPercent }.thenByDescending { it.attempted })
            .take(3)
}

/**
 * Lightweight local tracker for Formula Flashcard & Mini-Quiz progress, daily streak,
 * and weak-chapter identification — zero database schema changes required.
 */
object RevisionProgressTracker {
    private const val PREFS_NAME = "sigmamath_revision_progress"
    private const val KEY_STREAK = "daily_streak"
    private const val KEY_LAST_DAY = "last_study_epoch_day"
    private const val KEY_MASTERED_CARDS = "total_mastered_cards"
    private const val KEY_MASTERED_IDS = "mastered_formula_ids"
    private const val KEY_QUIZ_CORRECT = "total_quiz_correct"
    private const val KEY_QUIZ_ATTEMPTED = "total_quiz_attempted"
    private const val KEY_CATEGORIES_SET = "tracked_categories"

    private val _summary = MutableStateFlow(RevisionProgressSummary())
    val summary: StateFlow<RevisionProgressSummary> = _summary.asStateFlow()

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun refresh(context: Context, todayEpochDay: Long = LocalDate.now().toEpochDay()): RevisionProgressSummary {
        val sp = prefs(context)
        val loaded = readFromPrefs(sp, todayEpochDay)
        _summary.value = loaded
        return loaded
    }

    /**
     * Records a flashcard as mastered using its unique [formulaId] so repeated "Got It" taps on the
     * same formula do not inflate the mastered count or distort Quiz weak-chapter accuracy.
     */
    fun recordFlashcardMastered(
        context: Context,
        formulaId: String,
        todayEpochDay: Long = LocalDate.now().toEpochDay()
    ) {
        val sp = prefs(context)
        val nextStreak = computeNextStreak(sp, todayEpochDay)
        val updatedIds = mergeMasteredFormulaId(
            existingIds = sp.getStringSet(KEY_MASTERED_IDS, emptySet()).orEmpty(),
            formulaId = formulaId
        )
        sp.edit()
            .putInt(KEY_STREAK, nextStreak)
            .putLong(KEY_LAST_DAY, todayEpochDay)
            .putStringSet(KEY_MASTERED_IDS, updatedIds)
            .putInt(KEY_MASTERED_CARDS, updatedIds.size)
            .apply()
        _summary.value = readFromPrefs(sp, todayEpochDay)
    }

    internal fun mergeMasteredFormulaId(existingIds: Set<String>, formulaId: String): Set<String> {
        val normalized = formulaId.trim()
        if (normalized.isEmpty()) return existingIds
        return existingIds + normalized
    }

    fun recordQuizAnswer(
        context: Context,
        category: String,
        isCorrect: Boolean,
        todayEpochDay: Long = LocalDate.now().toEpochDay()
    ) {
        val sp = prefs(context)
        val nextStreak = computeNextStreak(sp, todayEpochDay)
        val totalAttempted = sp.getInt(KEY_QUIZ_ATTEMPTED, 0) + 1
        val totalCorrect = sp.getInt(KEY_QUIZ_CORRECT, 0) + if (isCorrect) 1 else 0
        sp.edit()
            .putInt(KEY_STREAK, nextStreak)
            .putLong(KEY_LAST_DAY, todayEpochDay)
            .putInt(KEY_QUIZ_ATTEMPTED, totalAttempted)
            .putInt(KEY_QUIZ_CORRECT, totalCorrect)
            .apply()
        updateCategoryStat(sp, category, isCorrect = isCorrect)
        _summary.value = readFromPrefs(sp, todayEpochDay)
    }

    /**
     * Erases all stored revision streaks, mastered flashcard IDs, and quiz mastery stats.
     */
    fun clearAll(context: Context) {
        prefs(context).edit().clear().apply()
        _summary.value = RevisionProgressSummary()
    }

    private fun computeNextStreak(sp: SharedPreferences, todayEpochDay: Long): Int {
        val lastDay = sp.getLong(KEY_LAST_DAY, -1L)
        val currentStreak = sp.getInt(KEY_STREAK, 0)
        return when {
            lastDay == todayEpochDay -> currentStreak.coerceAtLeast(1)
            lastDay == todayEpochDay - 1L -> currentStreak + 1
            else -> 1
        }
    }

    private fun updateCategoryStat(sp: SharedPreferences, category: String, isCorrect: Boolean) {
        val keyCat = category.trim().ifEmpty { "General" }
        val existingSet = sp.getStringSet(KEY_CATEGORIES_SET, emptySet())?.toMutableSet() ?: mutableSetOf()
        existingSet.add(keyCat)
        val attempted = sp.getInt("cat_att_$keyCat", 0) + 1
        val correct = sp.getInt("cat_cor_$keyCat", 0) + if (isCorrect) 1 else 0
        sp.edit()
            .putStringSet(KEY_CATEGORIES_SET, existingSet)
            .putInt("cat_att_$keyCat", attempted)
            .putInt("cat_cor_$keyCat", correct)
            .apply()
    }

    private fun readFromPrefs(sp: SharedPreferences, todayEpochDay: Long): RevisionProgressSummary {
        val lastDay = sp.getLong(KEY_LAST_DAY, -1L)
        val rawStreak = sp.getInt(KEY_STREAK, 0)
        val activeStreak = if (lastDay == todayEpochDay || lastDay == todayEpochDay - 1L) rawStreak else 0

        val catNames = sp.getStringSet(KEY_CATEGORIES_SET, emptySet()).orEmpty()
        val stats = catNames.map { cat ->
            CategoryMastery(
                category = cat,
                correct = sp.getInt("cat_cor_$cat", 0),
                attempted = sp.getInt("cat_att_$cat", 0)
            )
        }

        val masteredIds = sp.getStringSet(KEY_MASTERED_IDS, null)
        val uniqueMasteredCount = masteredIds?.size ?: sp.getInt(KEY_MASTERED_CARDS, 0)

        return RevisionProgressSummary(
            dailyStreak = activeStreak,
            totalMasteredCards = uniqueMasteredCount,
            totalQuizCorrect = sp.getInt(KEY_QUIZ_CORRECT, 0),
            totalQuizAttempted = sp.getInt(KEY_QUIZ_ATTEMPTED, 0),
            categoryStats = stats
        )
    }
}
