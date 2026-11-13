package com.example.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.entity.FormulaEntity
import com.example.data.entity.ProblemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProblemDao {
    @Query("SELECT * FROM problems ORDER BY timestamp DESC")
    fun getAllProblems(): Flow<List<ProblemEntity>>

    @Query("SELECT * FROM problems WHERE isFavorite = 1 ORDER BY timestamp DESC")
    fun getFavoriteProblems(): Flow<List<ProblemEntity>>

    @Query("SELECT * FROM problems WHERE equation LIKE '%' || :query || '%' OR finalAnswer LIKE '%' || :query || '%' OR category LIKE '%' || :query || '%' OR stepsJson LIKE '%' || :query || '%' ORDER BY timestamp DESC")
    fun searchProblems(query: String): Flow<List<ProblemEntity>>

    @Query("SELECT * FROM problems WHERE isFavorite = 1 AND (equation LIKE '%' || :query || '%' OR finalAnswer LIKE '%' || :query || '%' OR category LIKE '%' || :query || '%' OR stepsJson LIKE '%' || :query || '%') ORDER BY timestamp DESC")
    fun searchFavoriteProblems(query: String): Flow<List<ProblemEntity>>

    @Query("SELECT * FROM problems WHERE canonicalKey = :canonicalKey LIMIT 1")
    suspend fun getByCanonicalKey(canonicalKey: String): ProblemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProblem(problem: ProblemEntity): Long

    @Update
    suspend fun updateProblem(problem: ProblemEntity)

    @Delete
    suspend fun deleteProblem(problem: ProblemEntity)

    @Query("UPDATE problems SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun updateFavorite(id: Long, isFavorite: Boolean)

    @Query("DELETE FROM problems")
    suspend fun clearHistory()
}

@Dao
interface FormulaDao {
    @Query("SELECT * FROM formulas ORDER BY category, id ASC")
    fun getAllFormulas(): Flow<List<FormulaEntity>>

    @Query("SELECT * FROM formulas WHERE category = :category ORDER BY id ASC")
    fun getFormulasByCategory(category: String): Flow<List<FormulaEntity>>

    @Query("SELECT * FROM formulas WHERE titleEn LIKE '%' || :query || '%' OR titleHi LIKE '%' || :query || '%' OR formula LIKE '%' || :query || '%' OR category LIKE '%' || :query || '%'")
    fun searchFormulas(query: String): Flow<List<FormulaEntity>>

    @Query("SELECT titleEn FROM formulas")
    suspend fun getAllTitles(): List<String>

    @Query("SELECT COUNT(*) FROM formulas")
    suspend fun getCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(formulas: List<FormulaEntity>)
}
