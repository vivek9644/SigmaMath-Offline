package com.example.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "problems")
data class ProblemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val equation: String,
    val canonicalKey: String,
    val finalAnswer: String,
    val stepsJson: String,
    val category: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isFavorite: Boolean = false,
    val executionTimeMs: Long = 0L,
    val status: String = "LOCAL_COMPLETED"
)

@Entity(tableName = "formulas")
data class FormulaEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val titleEn: String,
    val titleHi: String,
    val category: String,
    val formula: String,
    val descriptionEn: String,
    val descriptionHi: String,
    val example: String
)
