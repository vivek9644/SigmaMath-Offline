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

    @Query("SELECT * FROM math_problems ORDER BY timestamp DESC")
    fun getAllHistoryFlow(): Flow<List<ProblemEntity>>

    @Query("SELECT * FROM math_problems WHERE isFavorite = 1 ORDER BY timestamp DESC")
    fun getFavoriteProblems(): Flow<List<ProblemEntity>>

    @Query("SELECT * FROM math_problems WHERE category = :category ORDER BY timestamp DESC")
    fun getProblemsByCategory(category: String): Flow<List<ProblemEntity>>

    @Query("SELECT * FROM math_problems WHERE syncStatus = 'PENDING_SYNC' ORDER BY timestamp ASC")
    suspend fun getPendingSyncProblems(): List<ProblemEntity>

    @Query("SELECT COUNT(*) FROM math_problems WHERE syncStatus = 'PENDING_SYNC'")
    fun getPendingSyncCountFlow(): Flow<Int>

    @Query("UPDATE math_problems SET syncStatus = :status WHERE id = :id")
    suspend fun updateSyncStatus(id: Long, status: String)

    @Query("""
        SELECT * FROM math_problems 
        WHERE equation LIKE '%' || :query || '%' 
           OR finalAnswer LIKE '%' || :query || '%'
           OR category LIKE '%' || :query || '%'
        ORDER BY timestamp DESC
        LIMIT :limit OFFSET :offset
    """)
    fun searchProblems(
        query: String,
        limit: Int = 50,
        offset: Int = 0
    ): Flow<List<ProblemEntity>>

    @Query("""
        SELECT COUNT(*) FROM math_problems
        WHERE equation LIKE '%' || :query || '%'
           OR finalAnswer LIKE '%' || :query || '%'
           OR category LIKE '%' || :query || '%'
    """)
    fun getSearchResultCount(query: String): Flow<Int>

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

    @Query("SELECT * FROM math_problems WHERE TRIM(LOWER(equation)) = TRIM(LOWER(:equation)) AND finalAnswer != '' ORDER BY timestamp DESC LIMIT 1")
    suspend fun findLatestByEquation(equation: String): ProblemEntity?

    @Query("SELECT * FROM math_problems ORDER BY timestamp DESC")
    suspend fun getAllProblemsSnapshot(): List<ProblemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProblems(problems: List<ProblemEntity>)

    @Query("DELETE FROM math_problems")
    suspend fun clearAll()
}
