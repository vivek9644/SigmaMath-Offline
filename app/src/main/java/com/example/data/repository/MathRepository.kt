package com.example.data.repository

import com.example.data.FormulaSeedData
import com.example.data.dao.FormulaDao
import com.example.data.dao.ProblemDao
import com.example.data.entity.FormulaEntity
import com.example.data.entity.ProblemEntity
import kotlinx.coroutines.flow.Flow

class MathRepository(
    private val problemDao: ProblemDao,
    private val formulaDao: FormulaDao
) {
    val allProblems: Flow<List<ProblemEntity>> = problemDao.getAllProblems()
    val favoriteProblems: Flow<List<ProblemEntity>> = problemDao.getFavoriteProblems()
    val allFormulas: Flow<List<FormulaEntity>> = formulaDao.getAllFormulas()

    fun searchProblems(query: String): Flow<List<ProblemEntity>> =
        problemDao.searchProblems(query)

    fun searchFavoriteProblems(query: String): Flow<List<ProblemEntity>> =
        problemDao.searchFavoriteProblems(query)

    fun getFormulasByCategory(category: String): Flow<List<FormulaEntity>> =
        formulaDao.getFormulasByCategory(category)

    fun searchFormulas(query: String): Flow<List<FormulaEntity>> =
        formulaDao.searchFormulas(query)

    suspend fun getByCanonicalKey(canonicalKey: String): ProblemEntity? =
        problemDao.getByCanonicalKey(canonicalKey)

    suspend fun saveProblem(
        equation: String,
        canonicalKey: String,
        finalAnswer: String,
        stepsJson: String,
        category: String,
        executionTimeMs: Long
    ): ProblemEntity {
        val existing = problemDao.getByCanonicalKey(canonicalKey)
        if (existing != null) {
            val updated = existing.copy(
                equation = equation,
                finalAnswer = finalAnswer,
                stepsJson = stepsJson,
                category = category,
                executionTimeMs = executionTimeMs,
                timestamp = System.currentTimeMillis(),
                status = "LOCAL_COMPLETED"
            )
            problemDao.updateProblem(updated)
            return updated
        }
        val entity = ProblemEntity(
            equation = equation,
            canonicalKey = canonicalKey,
            finalAnswer = finalAnswer,
            stepsJson = stepsJson,
            category = category,
            executionTimeMs = executionTimeMs,
            status = "LOCAL_COMPLETED"
        )
        val newId = problemDao.insertProblem(entity)
        return entity.copy(id = newId)
    }

    suspend fun toggleFavorite(id: Long, isFavorite: Boolean) {
        problemDao.updateFavorite(id, isFavorite)
    }

    suspend fun deleteProblem(problem: ProblemEntity) {
        problemDao.deleteProblem(problem)
    }

    suspend fun clearHistory() {
        problemDao.clearHistory()
    }

    suspend fun checkAndSeedFormulas() {
        val allSeed = FormulaSeedData.getInitialFormulas()
        val existingCount = formulaDao.getCount()
        if (existingCount == 0) {
            formulaDao.insertAll(allSeed)
        } else if (existingCount < allSeed.size) {
            val existingTitles = formulaDao.getAllTitles().toHashSet()
            val missing = allSeed.filter { it.titleEn !in existingTitles }
            if (missing.isNotEmpty()) {
                formulaDao.insertAll(missing)
            }
        }
    }
}
