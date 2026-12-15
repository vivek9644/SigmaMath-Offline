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
    const val MAX_BACKUP_CHARS = 5_000_000
    const val MAX_IMPORT_PROBLEMS = 10_000
    const val MAX_IMPORT_FORMULAS = 1_000
    const val MAX_IMPORT_BOOKMARKS = 1_000
    const val MAX_FIELD_LEN = 4_000
    private const val MAX_STEPS_LEN = 64_000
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
                        put("engineConfig", p.engineConfig)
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
        val trimmedLeading = raw.trimStart(' ', '\t', '\r', '\n')
        val startsWithControl = raw.isNotEmpty() && (raw[0] == '\t' || raw[0] == '\r')
        val isFormulaTrigger = startsWithControl || (trimmedLeading.isNotEmpty() &&
            (trimmedLeading[0] == '=' ||
                trimmedLeading[0] == '+' ||
                trimmedLeading[0] == '-' ||
                trimmedLeading[0] == '@'))
        val safeValue = if (isFormulaTrigger) "'$raw" else raw
        val needsQuoting = safeValue.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuoting) {
            "\"" + safeValue.replace("\"", "\"\"") + "\""
        } else {
            safeValue
        }
    }

    fun parseBackupJson(rawJson: String): ParsedBackupData {
        if (rawJson.length > MAX_BACKUP_CHARS) {
            throw IllegalArgumentException("Backup file exceeds maximum allowed size.")
        }
        val trimmed = rawJson.trim().removePrefix(UTF8_BOM)
        if (trimmed.isBlank()) {
            throw IllegalArgumentException("Backup file is empty.")
        }

        val root = try {
            JSONObject(trimmed)
        } catch (_: Exception) {
            throw IllegalArgumentException("Invalid JSON backup format.")
        }

        val schemaVersion = root.optInt("schemaVersion", 1)
        val rawExportedAt = root.optLong("exportedAt", 0L)
        val exportedAt = if (rawExportedAt > 0L) rawExportedAt else System.currentTimeMillis()

        val problemsList = mutableListOf<ProblemEntity>()
        val problemsArr = root.optJSONArray("problems")
            ?: throw IllegalArgumentException("Missing 'problems' array in backup file.")

        val maxProblems = minOf(problemsArr.length(), MAX_IMPORT_PROBLEMS)
        for (i in 0 until maxProblems) {
            val obj = problemsArr.optJSONObject(i) ?: continue
            val equation = obj.optString("equation", "").trim().take(MAX_FIELD_LEN)
            val finalAnswer = obj.optString("finalAnswer", "").trim().take(MAX_FIELD_LEN)
            if (equation.isBlank() && finalAnswer.isBlank()) continue

            val rawTimestamp = obj.optLong("timestamp", 0L)
            val safeTimestamp = if (rawTimestamp > 0L) rawTimestamp else System.currentTimeMillis()
            val safeStepsRaw = sanitizeJsonArrayString(obj.optString("stepsRaw", "[]").take(MAX_STEPS_LEN)) ?: "[]"
            val safeAltMethods = obj.optNullableString("alternativeMethodsRaw", MAX_STEPS_LEN)?.let {
                sanitizeJsonArrayString(it)
            }
            val safeGraphData = obj.optNullableString("graphDataRaw", MAX_FIELD_LEN)?.let {
                sanitizeJsonObjectString(it)
            }

            problemsList.add(
                ProblemEntity(
                    id = 0,
                    equation = equation,
                    category = obj.optString("category", "General").ifBlank { "General" }.take(120),
                    finalAnswer = finalAnswer,
                    approach = obj.optString("approach", "").take(MAX_FIELD_LEN),
                    stepsRaw = safeStepsRaw,
                    formulaUsed = obj.optNullableString("formulaUsed", MAX_FIELD_LEN),
                    coreConcept = obj.optNullableString("coreConcept", MAX_FIELD_LEN),
                    verification = obj.optNullableString("verification", MAX_FIELD_LEN),
                    commonMistakes = obj.optNullableString("commonMistakes", MAX_FIELD_LEN),
                    proTip = obj.optNullableString("proTip", MAX_FIELD_LEN),
                    alternativeMethodsRaw = safeAltMethods,
                    graphDataRaw = safeGraphData,
                    timestamp = safeTimestamp,
                    isFavorite = obj.optBoolean("isFavorite", false),
                    language = normalizeLanguageCode(obj.optString("language", "hi")),
                    difficulty = obj.optString("difficulty", "MEDIUM").ifBlank { "MEDIUM" }.take(32),
                    engineConfig = obj.optString("engineConfig", "DEG|4|FRACTION").ifBlank { "DEG|4|FRACTION" }.take(32)
                )
            )
        }

        val formulasList = mutableListOf<CustomFormulaEntity>()
        val formulasArr = root.optJSONArray("customFormulas")
        if (formulasArr != null) {
            val maxFormulas = minOf(formulasArr.length(), MAX_IMPORT_FORMULAS)
            for (i in 0 until maxFormulas) {
                val obj = formulasArr.optJSONObject(i) ?: continue
                val title = obj.optString("title", "").trim().take(240)
                val formula = obj.optString("formula", "").trim().take(MAX_FIELD_LEN)
                if (title.isBlank() || formula.isBlank()) continue
                val id = obj.optString("id", "").trim().take(128)
                    .ifBlank { "custom_${System.currentTimeMillis()}_$i" }
                val rawCreatedAt = obj.optLong("createdAt", 0L)
                val safeCreatedAt = if (rawCreatedAt > 0L) rawCreatedAt else System.currentTimeMillis()
                formulasList.add(
                    CustomFormulaEntity(
                        id = id,
                        title = title,
                        titleHi = obj.optString("titleHi", title).ifBlank { title }.take(240),
                        category = obj.optString("category", "Custom").ifBlank { "Custom" }.take(64),
                        formula = formula,
                        description = obj.optString("description", "").take(MAX_FIELD_LEN),
                        descriptionHi = obj.optString("descriptionHi", obj.optString("description", "")).take(MAX_FIELD_LEN),
                        example = obj.optString("example", formula).ifBlank { formula }.take(MAX_FIELD_LEN),
                        createdAt = safeCreatedAt
                    )
                )
            }
        }

        val bookmarkIds = mutableListOf<String>()
        val bookmarksArr = root.optJSONArray("bookmarkedFormulaIds")
        if (bookmarksArr != null) {
            val maxBookmarks = minOf(bookmarksArr.length(), MAX_IMPORT_BOOKMARKS)
            for (i in 0 until maxBookmarks) {
                val id = bookmarksArr.optString(i, "").trim().take(128)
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

    private fun JSONObject.optNullableString(key: String, maxLen: Int = MAX_FIELD_LEN): String? {
        if (!has(key) || isNull(key)) return null
        val v = optString(key, "").take(maxLen)
        return v.ifBlank { null }
    }

    private fun sanitizeJsonArrayString(raw: String): String? {
        val t = raw.trim()
        if (!t.startsWith("[")) return null
        return try {
            JSONArray(t)
            t
        } catch (_: Exception) {
            null
        }
    }

    private fun sanitizeJsonObjectString(raw: String): String? {
        val t = raw.trim()
        if (!t.startsWith("{")) return null
        return try {
            JSONObject(t)
            t
        } catch (_: Exception) {
            null
        }
    }

    private fun normalizeLanguageCode(raw: String): String {
        val normalized = raw.trim().lowercase(Locale.ROOT)
        return when {
            normalized.isBlank() -> "hi"
            normalized == "hi" || normalized.startsWith("hi-") || normalized.startsWith("hi_") -> "hi"
            normalized == "en" || normalized.startsWith("en-") || normalized.startsWith("en_") -> "en"
            normalized == "auto" -> "auto"
            else -> normalized.take(16)
        }
    }
}
