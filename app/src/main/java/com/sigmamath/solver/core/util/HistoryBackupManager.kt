package com.sigmamath.solver.core.util

import com.sigmamath.solver.data.local.CustomFormulaEntity
import com.sigmamath.solver.data.local.ProblemEntity
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ParsedBackupData(
    val schemaVersion: Int,
    val exportedAt: Long,
    val problems: List<ProblemEntity>,
    val customFormulas: List<CustomFormulaEntity>,
    val bookmarkedFormulaIds: List<String>
)

data class BackupImportResult(
    val importedProblems: Int,
    val skippedDuplicates: Int,
    val importedFormulas: Int,
    val importedBookmarks: Int
)

/**
 * Lossless JSON Backup/Restore and RFC-4180 CSV Spreadsheet Exporter
 * for SigmaMath problem history, favorites, custom formulas, and formula bookmarks.
 * Pure Kotlin/org.json implementation — 100% offline and JVM-testable.
 */
object HistoryBackupManager {

    const val CURRENT_SCHEMA_VERSION = 2
    private const val UTF8_BOM = "\uFEFF"

    fun exportToJson(
        problems: List<ProblemEntity>,
        customFormulas: List<CustomFormulaEntity> = emptyList(),
        bookmarkedFormulaIds: List<String> = emptyList(),
        exportedAt: Long = System.currentTimeMillis()
    ): String {
        val root = JSONObject().apply {
            put("app", "SigmaMath")
            put("schemaVersion", CURRENT_SCHEMA_VERSION)
            put("exportedAt", exportedAt)
            put("problemCount", problems.size)

            val problemsArr = JSONArray()
            problems.forEach { p ->
                problemsArr.put(
                    JSONObject().apply {
                        put("equation", p.equation)
                        put("category", p.category)
                        put("finalAnswer", p.finalAnswer)
                        put("approach", p.approach)
                        put("stepsRaw", p.stepsRaw)
                        put("formulaUsed", p.formulaUsed ?: JSONObject.NULL)
                        put("coreConcept", p.coreConcept ?: JSONObject.NULL)
                        put("verification", p.verification ?: JSONObject.NULL)
                        put("commonMistakes", p.commonMistakes ?: JSONObject.NULL)
                        put("proTip", p.proTip ?: JSONObject.NULL)
                        put("alternativeMethodsRaw", p.alternativeMethodsRaw ?: JSONObject.NULL)
                        put("graphDataRaw", p.graphDataRaw ?: JSONObject.NULL)
                        put("timestamp", p.timestamp)
                        put("isFavorite", p.isFavorite)
                        put("language", p.language)
                        put("difficulty", p.difficulty)
                        put("syncStatus", p.syncStatus)
                    }
                )
            }
            put("problems", problemsArr)

            val formulasArr = JSONArray()
            customFormulas.forEach { f ->
                formulasArr.put(
                    JSONObject().apply {
                        put("id", f.id)
                        put("title", f.title)
                        put("titleHi", f.titleHi)
                        put("category", f.category)
                        put("formula", f.formula)
                        put("description", f.description)
                        put("descriptionHi", f.descriptionHi)
                        put("example", f.example)
                        put("createdAt", f.createdAt)
                    }
                )
            }
            put("customFormulas", formulasArr)

            val bookmarksArr = JSONArray()
            bookmarkedFormulaIds.distinct().forEach { bookmarksArr.put(it) }
            put("bookmarkedFormulaIds", bookmarksArr)
        }
        return root.toString(2)
    }

    /**
     * Generates an Excel/Google-Sheets friendly CSV with UTF-8 BOM (for crisp Hindi Devanagari display)
     * and RFC-4180 field escaping.
     */
    fun exportToCsv(problems: List<ProblemEntity>): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder()
        sb.append(UTF8_BOM)
        sb.append("Equation,Category,Final Answer,Approach,Formula Used,Language,Favorite,Saved At\r\n")
        problems.forEach { p ->
            val fields = listOf(
                p.equation,
                p.category,
                p.finalAnswer,
                p.approach,
                p.formulaUsed.orEmpty(),
                p.language,
                if (p.isFavorite) "Yes" else "No",
                sdf.format(Date(p.timestamp))
            )
            sb.append(fields.joinToString(",") { escapeCsvField(it) })
            sb.append("\r\n")
        }
        return sb.toString()
    }

    fun escapeCsvField(raw: String): String {
        val needsQuoting = raw.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuoting) {
            "\"" + raw.replace("\"", "\"\"") + "\""
        } else {
            raw
        }
    }

    fun parseBackupJson(rawJson: String): ParsedBackupData {
        val trimmed = rawJson.trim().removePrefix(UTF8_BOM)
        if (trimmed.isBlank()) {
            throw IllegalArgumentException("Backup file is empty.")
        }

        val root = try {
            JSONObject(trimmed)
        } catch (e: Exception) {
            throw IllegalArgumentException("Invalid JSON backup format: ${e.message}")
        }

        val schemaVersion = root.optInt("schemaVersion", 1)
        val exportedAt = root.optLong("exportedAt", System.currentTimeMillis())

        val problemsList = mutableListOf<ProblemEntity>()
        val problemsArr = root.optJSONArray("problems")
            ?: throw IllegalArgumentException("Missing 'problems' array in backup file.")

        for (i in 0 until problemsArr.length()) {
            val obj = problemsArr.optJSONObject(i) ?: continue
            val equation = obj.optString("equation", "").trim()
            val finalAnswer = obj.optString("finalAnswer", "").trim()
            if (equation.isBlank() && finalAnswer.isBlank()) continue

            problemsList.add(
                ProblemEntity(
                    id = 0,
                    equation = equation,
                    category = obj.optString("category", "General"),
                    finalAnswer = finalAnswer,
                    approach = obj.optString("approach", ""),
                    stepsRaw = obj.optString("stepsRaw", "[]"),
                    formulaUsed = obj.optNullableString("formulaUsed"),
                    coreConcept = obj.optNullableString("coreConcept"),
                    verification = obj.optNullableString("verification"),
                    commonMistakes = obj.optNullableString("commonMistakes"),
                    proTip = obj.optNullableString("proTip"),
                    alternativeMethodsRaw = obj.optNullableString("alternativeMethodsRaw"),
                    graphDataRaw = obj.optNullableString("graphDataRaw"),
                    timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                    isFavorite = obj.optBoolean("isFavorite", false),
                    language = obj.optString("language", "hi"),
                    isAiGenerated = false,
                    difficulty = obj.optString("difficulty", "MEDIUM"),
                    syncStatus = obj.optString("syncStatus", "LOCAL_COMPLETED")
                )
            )
        }

        val formulasList = mutableListOf<CustomFormulaEntity>()
        val formulasArr = root.optJSONArray("customFormulas")
        if (formulasArr != null) {
            for (i in 0 until formulasArr.length()) {
                val obj = formulasArr.optJSONObject(i) ?: continue
                val title = obj.optString("title", "").trim()
                val formula = obj.optString("formula", "").trim()
                if (title.isBlank() || formula.isBlank()) continue
                val id = obj.optString("id", "").ifBlank { "custom_${System.currentTimeMillis()}_$i" }
                formulasList.add(
                    CustomFormulaEntity(
                        id = id,
                        title = title,
                        titleHi = obj.optString("titleHi", title).ifBlank { title },
                        category = obj.optString("category", "Custom").ifBlank { "Custom" },
                        formula = formula,
                        description = obj.optString("description", ""),
                        descriptionHi = obj.optString("descriptionHi", obj.optString("description", "")),
                        example = obj.optString("example", formula).ifBlank { formula },
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        }

        val bookmarkIds = mutableListOf<String>()
        val bookmarksArr = root.optJSONArray("bookmarkedFormulaIds")
        if (bookmarksArr != null) {
            for (i in 0 until bookmarksArr.length()) {
                val id = bookmarksArr.optString(i, "").trim()
                if (id.isNotBlank()) bookmarkIds.add(id)
            }
        }

        return ParsedBackupData(
            schemaVersion = schemaVersion,
            exportedAt = exportedAt,
            problems = problemsList,
            customFormulas = formulasList,
            bookmarkedFormulaIds = bookmarkIds.distinct()
        )
    }

    /**
     * Generates a deterministic dedup key so re-importing the same backup never creates duplicate history entries.
     */
    fun dedupKey(entity: ProblemEntity): String {
        return "${entity.equation.trim().lowercase()}|${entity.finalAnswer.trim().lowercase()}|${entity.timestamp}"
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val v = optString(key, "")
        return v.ifBlank { null }
    }
}
