package com.sigmamath.solver.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.sigmamath.solver.data.model.MathFormula
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "custom_formulas")
data class CustomFormulaEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val titleHi: String,
    val category: String,
    val formula: String,
    val description: String,
    val descriptionHi: String,
    val example: String,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toMathFormula(): MathFormula = MathFormula(
        id = id,
        title = title,
        titleHi = titleHi.ifBlank { title },
        category = category.ifBlank { "Custom" },
        formula = formula,
        description = description,
        descriptionHi = descriptionHi.ifBlank { description },
        example = example.ifBlank { formula },
        isCustom = true
    )
}

@Entity(tableName = "formula_bookmarks")
data class FormulaBookmarkEntity(
    @PrimaryKey
    val formulaId: String,
    val bookmarkedAt: Long = System.currentTimeMillis()
)

@Dao
interface FormulaDao {
    @Query("SELECT * FROM custom_formulas ORDER BY createdAt DESC")
    fun getAllCustomFormulasFlow(): Flow<List<CustomFormulaEntity>>

    @Query("SELECT * FROM custom_formulas ORDER BY createdAt DESC")
    suspend fun getAllCustomFormulasSnapshot(): List<CustomFormulaEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomFormula(formula: CustomFormulaEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomFormulas(formulas: List<CustomFormulaEntity>)

    @Query("DELETE FROM custom_formulas WHERE id = :id")
    suspend fun deleteCustomFormulaById(id: String)

    @Query("SELECT formulaId FROM formula_bookmarks ORDER BY bookmarkedAt DESC")
    fun getBookmarkedFormulaIdsFlow(): Flow<List<String>>

    @Query("SELECT * FROM formula_bookmarks ORDER BY bookmarkedAt DESC")
    suspend fun getAllBookmarksSnapshot(): List<FormulaBookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addBookmark(bookmark: FormulaBookmarkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmarks(bookmarks: List<FormulaBookmarkEntity>)

    @Query("DELETE FROM formula_bookmarks WHERE formulaId = :formulaId")
    suspend fun removeBookmark(formulaId: String)

    @Query("DELETE FROM custom_formulas")
    suspend fun clearAllCustomFormulas()

    @Query("DELETE FROM formula_bookmarks")
    suspend fun clearAllBookmarks()
}
