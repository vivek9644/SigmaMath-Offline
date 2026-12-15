package com.sigmamath.solver.data.repository

import androidx.room.withTransaction
import com.sigmamath.solver.core.util.BackupImportResult
import com.sigmamath.solver.core.util.HistoryBackupManager
import com.sigmamath.solver.core.util.Logger
import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.data.local.AppDatabase
import com.sigmamath.solver.data.local.CustomFormulaEntity
import com.sigmamath.solver.data.local.FormulaBookmarkEntity
import com.sigmamath.solver.data.local.FormulaDao
import com.sigmamath.solver.data.local.ProblemDao
import com.sigmamath.solver.data.local.ProblemEntity
import com.sigmamath.solver.data.model.MathFormula
import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.data.model.SolutionStep
import com.sigmamath.solver.lens.EquationNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class MathRepository(
    private val problemDao: ProblemDao,
    private val formulaDao: FormulaDao? = null,
    private val database: AppDatabase? = null
) {
    val allProblems: Flow<List<ProblemEntity>> = problemDao.getAllProblems()

    val customFormulas: Flow<List<MathFormula>> =
        formulaDao?.getAllCustomFormulasFlow()?.map { list -> list.map { it.toMathFormula() } }
            ?: flowOf(emptyList())

    val bookmarkedFormulaIds: Flow<Set<String>> =
        formulaDao?.getBookmarkedFormulaIdsFlow()?.map { it.toSet() }
            ?: flowOf(emptySet())

    suspend fun solveAndSave(
        equation: String,
        language: String,
        forceRefresh: Boolean = false
    ): MathSolution = withContext(Dispatchers.IO) {
        val rawTrimmed = equation.trim()
        val canonical = EquationNormalizer.normalize(rawTrimmed).trim()
        val compact = canonical.replace(" ", "")

        // 1. Config-Scoped & Language-Scoped Room DB Cache Pre-Check (0ms latency)
        val currentConfigKey = SmartMathEngine.currentConfigKey()
        if (canonical.isNotBlank() && !forceRefresh) {
            val candidates = listOf(canonical, compact, rawTrimmed)
                .filter { it.isNotBlank() }
                .distinct()
            val hasExplicitLanguage = language.equals("hi", ignoreCase = true) ||
                language.equals("en", ignoreCase = true)

            var cached: ProblemEntity? = null
            for (candidate in candidates) {
                cached = if (hasExplicitLanguage) {
                    problemDao.findLatestByEquationLangAndConfig(candidate, language, currentConfigKey)
                } else {
                    problemDao.findLatestByEquationAndConfig(candidate, currentConfigKey)
                }
                if (cached != null) break
            }

            if (cached == null && compact.isNotBlank()) {
                val targetKey = normalizeForEquivalence(canonical)
                cached = problemDao.findAllByCompactEquation(compact.lowercase())
                    .firstOrNull { row ->
                        row.engineConfig == currentConfigKey &&
                            row.finalAnswer.isNotBlank() &&
                            (!hasExplicitLanguage || row.language.equals(language, ignoreCase = true)) &&
                            normalizeForEquivalence(row.equation) == targetKey
                    }
            }

            if (cached != null && cached.finalAnswer.isNotBlank() &&
                (cached.language.equals(language, ignoreCase = true) || language.equals("auto", ignoreCase = true))
            ) {
                Logger.i("Room DB Cache HIT for '$canonical' [$language|$currentConfigKey] (0ms offline)", "MathRepository")
                return@withContext decodeSolution(cached)
            }
        }

        // 2. Deterministic On-Device SmartMathEngine Solve (< 30ms)
        val solution = SmartMathEngine.solve(canonical.ifBlank { rawTrimmed }, language)
        if (!SmartMathEngine.isOfflineLimited(solution)) {
            saveSolution(solution, language)
        }
        solution
    }

    suspend fun saveSolution(solution: MathSolution, language: String) {
        val stepsJsonArray = JSONArray()
        solution.steps.forEach { step ->
            val obj = JSONObject().apply {
                put("stepNumber", step.stepNumber)
                put("title", step.title)
                put("explanation", step.explanation)
                put("expression", step.expression)
                put("tip", step.tip ?: "")
                put("ruleApplied", step.ruleApplied ?: "")
                val subArr = JSONArray()
                step.subSteps.forEach { subArr.put(it) }
                put("subSteps", subArr)
            }
            stepsJsonArray.put(obj)
        }

        val altMethodsJson = if (solution.alternativeMethods.isNotEmpty()) {
            val arr = JSONArray()
            solution.alternativeMethods.forEach { m ->
                val mObj = JSONObject().apply {
                    put("methodName", m.methodName)
                    put("methodNameEn", m.methodNameEn)
                    put("finalAnswer", m.finalAnswer)
                    val sArr = JSONArray()
                    m.steps.forEach { s ->
                        sArr.put(JSONObject().apply {
                            put("stepNumber", s.stepNumber)
                            put("title", s.title)
                            put("explanation", s.explanation)
                            put("expression", s.expression)
                        })
                    }
                    put("steps", sArr)
                }
                arr.put(mObj)
            }
            arr.toString()
        } else null

        val graphDataJson = solution.graphData?.let { gd ->
            val gObj = JSONObject().apply {
                put("functionExpression", gd.functionExpression)
                val rArr = JSONArray()
                gd.roots.forEach { rArr.put(it) }
                put("roots", rArr)
                gd.vertex?.let { v ->
                    val vArr = JSONArray().apply {
                        put(v.first)
                        put(v.second)
                    }
                    put("vertex", vArr)
                }
                gd.yIntercept?.let { put("yIntercept", it) }
                put("domainMin", gd.domainMin)
                put("domainMax", gd.domainMax)
            }
            gObj.toString()
        }

        val actualLang = if (language.equals("hi", ignoreCase = true) || language.equals("en", ignoreCase = true)) {
            language.lowercase()
        } else {
            solution.detectLanguage()
        }
        val rawProblem = solution.problem.trim()
        val canonicalProblem = EquationNormalizer.normalize(rawProblem).trim()
        val compactLower = canonicalProblem.replace(" ", "").lowercase()
        val targetEquivalenceKey = normalizeForEquivalence(rawProblem)

        val upsertBlock: suspend () -> Unit = {
            val existingMatches = (
                problemDao.findAllByEquation(rawProblem) +
                    if (compactLower.isNotBlank()) problemDao.findAllByCompactEquation(compactLower) else emptyList()
                )
                .distinctBy { it.id }
                .filter { normalizeForEquivalence(it.equation) == targetEquivalenceKey }
                .sortedByDescending { it.timestamp }

            val sameLangMatches = existingMatches.filter { it.language.equals(actualLang, ignoreCase = true) }
            val existingId = sameLangMatches.firstOrNull()?.id ?: 0L
            val preservedFavorite = existingMatches.any { it.isFavorite }
            val redundantIds = sameLangMatches.drop(1).map { it.id }

            val entity = ProblemEntity(
                id = existingId,
                equation = solution.problem,
                category = solution.category,
                finalAnswer = solution.finalAnswer,
                approach = solution.approach,
                stepsRaw = stepsJsonArray.toString(),
                formulaUsed = solution.formulaUsed,
                coreConcept = solution.coreConcept,
                verification = solution.verification,
                commonMistakes = solution.commonMistakes,
                proTip = solution.proTip,
                alternativeMethodsRaw = altMethodsJson,
                graphDataRaw = graphDataJson,
                timestamp = System.currentTimeMillis(),
                isFavorite = preservedFavorite,
                language = actualLang,
                engineConfig = SmartMathEngine.currentConfigKey()
            )
            problemDao.insertProblem(entity)
            if (redundantIds.isNotEmpty()) {
                problemDao.deleteProblemsByIds(redundantIds)
            }
        }

        database?.withTransaction { upsertBlock() } ?: upsertBlock()
        try {
            problemDao.pruneOldHistory(500)
        } catch (_: Exception) {}
    }

    suspend fun toggleFavorite(id: Long, currentStatus: Boolean) {
        problemDao.updateFavorite(id, !currentStatus)
    }

    suspend fun deleteProblem(id: Long) {
        problemDao.deleteProblemById(id)
    }

    suspend fun clearHistory(
        includeFavorites: Boolean = false,
        categoryFilter: String = "All"
    ) = withContext(Dispatchers.IO) {
        when {
            categoryFilter == "Favorites" -> {
                if (includeFavorites) problemDao.clearFavoritesOnly()
            }
            categoryFilter != "All" -> {
                val matchingIds = problemDao.getAllProblemsSnapshot()
                    .filter { item ->
                        com.sigmamath.solver.ui.viewmodel.MathViewModel.matchesHistoryCategory(
                            item.category,
                            categoryFilter
                        ) && (includeFavorites || !item.isFavorite)
                    }
                    .map { it.id }

                // Chunk to stay well under SQLite's max bind parameter limit (999)
                matchingIds.chunked(400).forEach { chunk ->
                    if (includeFavorites) {
                        problemDao.deleteProblemsByIds(chunk)
                    } else {
                        problemDao.deleteNonFavoritesByIds(chunk)
                    }
                }
            }
            includeFavorites -> problemDao.clearAll()
            else -> problemDao.clearNonFavorites()
        }
    }

    /**
     * Deletes non-favorite history entries older than [days] days.
     */
    suspend fun pruneHistoryByAge(days: Int): Int = withContext(Dispatchers.IO) {
        val safeDays = days.coerceAtLeast(1)
        val cutoffMillis = System.currentTimeMillis() - safeDays * 24L * 60L * 60L * 1000L
        try {
            problemDao.deleteOlderThan(cutoffMillis)
        } catch (_: Exception) {
            0
        }
    }

    /**
     * Complete local data erasure (DPDP Act 2023): deletes all solved problem history,
     * user-created custom formulas, formula bookmarks, revision progress/streaks, widget state,
     * and cached exported solution PDFs.
     */
    suspend fun clearAllLocalData(context: android.content.Context? = null) = withContext(Dispatchers.IO) {
        problemDao.clearAll()
        formulaDao?.clearAllCustomFormulas()
        formulaDao?.clearAllBookmarks()
        if (context != null) {
            com.sigmamath.solver.data.local.RevisionProgressTracker.clearAll(context)
            com.sigmamath.solver.widget.DailyFormulaWidgetProvider.resetOffset(context)
            com.sigmamath.solver.core.util.SolutionPdfExporter.clearCachedPdfs(context)
        }
    }

    // =========================================================================
    // CUSTOM FORMULAS & FORMULA BOOKMARKS
    // =========================================================================
    suspend fun addCustomFormula(
        title: String,
        titleHi: String,
        category: String,
        formula: String,
        description: String,
        example: String
    ) = withContext(Dispatchers.IO) {
        val dao = formulaDao ?: return@withContext
        val entity = CustomFormulaEntity(
            id = "custom_${System.currentTimeMillis()}_${(1000..9999).random()}",
            title = title.trim(),
            titleHi = titleHi.trim().ifBlank { title.trim() },
            category = category.trim().ifBlank { "Custom" },
            formula = formula.trim(),
            description = description.trim(),
            descriptionHi = description.trim(),
            example = example.trim()
        )
        dao.insertCustomFormula(entity)
    }

    suspend fun deleteCustomFormula(id: String) = withContext(Dispatchers.IO) {
        val dao = formulaDao ?: return@withContext
        dao.deleteCustomFormulaById(id)
        dao.removeBookmark(id)
    }

    suspend fun setFormulaBookmarked(formulaId: String, bookmarked: Boolean) = withContext(Dispatchers.IO) {
        val dao = formulaDao ?: return@withContext
        if (bookmarked) {
            dao.addBookmark(FormulaBookmarkEntity(formulaId = formulaId))
        } else {
            dao.removeBookmark(formulaId)
        }
    }

    // =========================================================================
    // LOSSLESS JSON BACKUP / RESTORE & CSV EXPORT
    // =========================================================================
    suspend fun exportHistoryToJson(): String = withContext(Dispatchers.IO) {
        val problems = problemDao.getAllProblemsSnapshot()
        val customFormulas = formulaDao?.getAllCustomFormulasSnapshot() ?: emptyList()
        val bookmarks = formulaDao?.getAllBookmarksSnapshot()?.map { it.formulaId } ?: emptyList()
        HistoryBackupManager.exportToJson(problems, customFormulas, bookmarks)
    }

    suspend fun exportHistoryToCsv(): String = withContext(Dispatchers.IO) {
        val problems = problemDao.getAllProblemsSnapshot()
        HistoryBackupManager.exportToCsv(problems)
    }

    suspend fun importHistoryFromJson(rawJson: String): BackupImportResult = withContext(Dispatchers.IO) {
        val parsed = HistoryBackupManager.parseBackupJson(rawJson)
        val performImport: suspend () -> BackupImportResult = {
            val existingKeys = problemDao.getAllProblemsSnapshot()
                .map { HistoryBackupManager.dedupKey(it) }
                .toHashSet()

            val toInsert = mutableListOf<ProblemEntity>()
            var skipped = 0
            for (p in parsed.problems) {
                val key = HistoryBackupManager.dedupKey(p)
                if (existingKeys.add(key)) {
                    toInsert.add(p)
                } else {
                    skipped++
                }
            }
            if (toInsert.isNotEmpty()) {
                problemDao.insertProblems(toInsert)
            }

            val dao = formulaDao
            var importedFormulas = 0
            var importedBookmarks = 0
            if (dao != null) {
                if (parsed.customFormulas.isNotEmpty()) {
                    dao.insertCustomFormulas(parsed.customFormulas)
                    importedFormulas = parsed.customFormulas.size
                }
                if (parsed.bookmarkedFormulaIds.isNotEmpty()) {
                    val bookmarkEntities = parsed.bookmarkedFormulaIds.map { FormulaBookmarkEntity(formulaId = it) }
                    dao.insertBookmarks(bookmarkEntities)
                    importedBookmarks = bookmarkEntities.size
                }
            }

            BackupImportResult(
                importedProblems = toInsert.size,
                skippedDuplicates = skipped,
                importedFormulas = importedFormulas,
                importedBookmarks = importedBookmarks
            )
        }

        database?.withTransaction { performImport() } ?: performImport()
    }

    fun decodeSolution(entity: ProblemEntity): MathSolution {
        val parsedSteps = entity.getSteps()
        val steps = if (parsedSteps.isNotEmpty()) {
            parsedSteps
        } else {
            listOf(
                SolutionStep(
                    stepNumber = 1,
                    title = "Solution",
                    explanation = entity.approach,
                    expression = entity.finalAnswer
                )
            )
        }

        return MathSolution(
            problem = entity.equation,
            category = entity.category,
            finalAnswer = entity.finalAnswer,
            approach = entity.approach,
            steps = steps,
            coreConcept = entity.coreConcept,
            formulaUsed = entity.formulaUsed,
            verification = entity.verification,
            commonMistakes = entity.commonMistakes,
            proTip = entity.proTip,
            alternativeMethods = entity.getAlternativeMethods(),
            graphData = entity.getGraphData(),
            language = entity.language
        )
    }

    private fun normalizeForEquivalence(eq: String): String {
        val normalized = EquationNormalizer.normalize(eq).trim().lowercase()
        // Collapse operator spacing while preserving digit-digit spaces (e.g. mixed fractions "2 1/2")
        return normalized
            .replace(Regex("""\s+"""), " ")
            .replace(Regex("""(?<=[^\d])\s+|\s+(?=[^\d])"""), "")
    }
}
