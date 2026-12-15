package com.sigmamath.solver.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProblemDao {
    @Query("SELECT * FROM math_problems ORDER BY timestamp DESC")
    fun getAllProblems(): Flow<List<ProblemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProblem(problem: ProblemEntity): Long

    @Query("UPDATE math_problems SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun updateFavorite(id: Long, isFavorite: Boolean)

    @Query("DELETE FROM math_problems WHERE id = :id")
    suspend fun deleteProblemById(id: Long)

    @Query("""
        DELETE FROM math_problems 
        WHERE isFavorite = 0 
        AND id NOT IN (
            SELECT id FROM math_problems ORDER BY timestamp DESC LIMIT :keepLimit
        )
    """)
    suspend fun pruneOldHistory(keepLimit: Int)

    @Query("DELETE FROM math_problems WHERE isFavorite = 0 AND timestamp < :cutoffMillis")
    suspend fun deleteOlderThan(cutoffMillis: Long): Int

    @Query("SELECT * FROM math_problems WHERE TRIM(LOWER(equation)) = TRIM(LOWER(:equation)) AND engineConfig = :engineConfig AND finalAnswer != '' ORDER BY timestamp DESC LIMIT 1")
    suspend fun findLatestByEquationAndConfig(equation: String, engineConfig: String): ProblemEntity?

    @Query("SELECT * FROM math_problems WHERE TRIM(LOWER(equation)) = TRIM(LOWER(:equation)) AND LOWER(language) = LOWER(:language) AND engineConfig = :engineConfig AND finalAnswer != '' ORDER BY timestamp DESC LIMIT 1")
    suspend fun findLatestByEquationLangAndConfig(equation: String, language: String, engineConfig: String): ProblemEntity?

    @Query("SELECT * FROM math_problems WHERE TRIM(LOWER(equation)) = TRIM(LOWER(:equation)) ORDER BY timestamp DESC")
    suspend fun findAllByEquation(equation: String): List<ProblemEntity>

    @Query("SELECT * FROM math_problems WHERE REPLACE(LOWER(equation), ' ', '') = :compactLower ORDER BY timestamp DESC")
    suspend fun findAllByCompactEquation(compactLower: String): List<ProblemEntity>

    @Query("SELECT * FROM math_problems ORDER BY timestamp DESC")
    suspend fun getAllProblemsSnapshot(): List<ProblemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProblems(problems: List<ProblemEntity>)

    @Query("DELETE FROM math_problems WHERE isFavorite = 0")
    suspend fun clearNonFavorites()

    @Query("DELETE FROM math_problems WHERE isFavorite = 0 AND id IN (:ids)")
    suspend fun deleteNonFavoritesByIds(ids: List<Long>)

    @Query("DELETE FROM math_problems WHERE id IN (:ids)")
    suspend fun deleteProblemsByIds(ids: List<Long>)

    @Query("DELETE FROM math_problems WHERE isFavorite = 1")
    suspend fun clearFavoritesOnly()

    @Query("DELETE FROM math_problems")
    suspend fun clearAll()
}
