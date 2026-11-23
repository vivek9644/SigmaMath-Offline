package com.sigmamath.solver.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.sigmamath.solver.core.util.Logger
import com.sigmamath.solver.data.model.SolutionStep
import org.json.JSONArray

@Entity(tableName = "math_problems")
data class ProblemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val equation: String,
    val category: String,
    val finalAnswer: String,
    val approach: String,
    val stepsRaw: String, // JSON formatted steps for clean offline storage
    val formulaUsed: String? = null,
    val coreConcept: String? = null,
    val verification: String? = null,
    val commonMistakes: String? = null,
    val proTip: String? = null,
    val alternativeMethodsRaw: String? = null,
    val graphDataRaw: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val isFavorite: Boolean = false,
    val language: String = "en",
    val isAiGenerated: Boolean = false,
    val difficulty: String = "MEDIUM",
    val syncStatus: String = "SYNCED"
) {
    /**
     * Robust JSON parsing to avoid app crashes on malformed data
     */
    fun getSteps(): List<SolutionStep> {
        return try {
            if (stepsRaw.isBlank() || stepsRaw == "[]") {
                return emptyList()
            }
            val stepsList = mutableListOf<SolutionStep>()
            val jsonArray = JSONArray(stepsRaw)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val subStepsList = mutableListOf<String>()
                val subArray = obj.optJSONArray("subSteps")
                if (subArray != null) {
                    for (k in 0 until subArray.length()) {
                        val s = subArray.optString(k, "").trim()
                        if (s.isNotBlank()) subStepsList.add(s)
                    }
                }
                stepsList.add(
                    SolutionStep(
                        stepNumber = obj.optInt("stepNumber", i + 1),
                        title = obj.optString("title", "Step ${i + 1}"),
                        explanation = obj.optString("explanation", ""),
                        expression = obj.optString("expression", ""),
                        tip = obj.optString("tip").takeIf { !it.isNullOrBlank() },
                        ruleApplied = obj.optString("ruleApplied").takeIf { !it.isNullOrBlank() },
                        subSteps = subStepsList
                    )
                )
            }
            stepsList
        } catch (e: Exception) {
            Logger.e("Failed to parse steps JSON", e, "ProblemEntity")
            emptyList()
        }
    }

    fun getAlternativeMethods(): List<com.sigmamath.solver.data.model.AlternativeMethod> {
        return try {
            val raw = alternativeMethodsRaw
            if (raw.isNullOrBlank() || raw == "[]") return emptyList()
            val list = mutableListOf<com.sigmamath.solver.data.model.AlternativeMethod>()
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val stepsList = mutableListOf<SolutionStep>()
                val sArr = obj.optJSONArray("steps")
                if (sArr != null) {
                    for (j in 0 until sArr.length()) {
                        val sObj = sArr.getJSONObject(j)
                        stepsList.add(
                            SolutionStep(
                                stepNumber = sObj.optInt("stepNumber", j + 1),
                                title = sObj.optString("title", "Step ${j + 1}"),
                                explanation = sObj.optString("explanation", ""),
                                expression = sObj.optString("expression", "")
                            )
                        )
                    }
                }
                list.add(
                    com.sigmamath.solver.data.model.AlternativeMethod(
                        methodName = obj.optString("methodName", "Method ${i + 1}"),
                        methodNameEn = obj.optString("methodNameEn", "Method ${i + 1}"),
                        steps = stepsList,
                        finalAnswer = obj.optString("finalAnswer", "")
                    )
                )
            }
            list
        } catch (e: Exception) {
            Logger.e("Failed to parse alternativeMethods JSON", e, "ProblemEntity")
            emptyList()
        }
    }

    fun getGraphData(): com.sigmamath.solver.data.model.MathGraphData? {
        return try {
            val raw = graphDataRaw
            if (raw.isNullOrBlank() || raw == "{}") return null
            val obj = org.json.JSONObject(raw)
            val func = obj.optString("functionExpression")
            if (func.isBlank()) return null
            val rootsList = mutableListOf<Double>()
            val rArr = obj.optJSONArray("roots")
            if (rArr != null) {
                for (r in 0 until rArr.length()) {
                    rootsList.add(rArr.optDouble(r))
                }
            }
            val vArr = obj.optJSONArray("vertex")
            val vertexPair = if (vArr != null && vArr.length() >= 2) {
                Pair(vArr.optDouble(0), vArr.optDouble(1))
            } else null

            com.sigmamath.solver.data.model.MathGraphData(
                functionExpression = func,
                roots = rootsList,
                vertex = vertexPair,
                yIntercept = if (obj.has("yIntercept")) obj.optDouble("yIntercept") else null,
                domainMin = obj.optDouble("domainMin", -6.0),
                domainMax = obj.optDouble("domainMax", 6.0),
                isPlotCalculated = true
            )
        } catch (e: Exception) {
            Logger.e("Failed to parse graphData JSON", e, "ProblemEntity")
            null
        }
    }
}
