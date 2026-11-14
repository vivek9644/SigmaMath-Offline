package com.sigmamath.solver.data.repository

import com.sigmamath.solver.core.util.Logger
import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.data.local.ProblemDao
import com.sigmamath.solver.data.local.ProblemEntity
import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.data.model.SolutionStep
import com.sigmamath.solver.lens.EquationNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class MathRepository(
    private val problemDao: ProblemDao
) {
    val allProblems: Flow<List<ProblemEntity>> = problemDao.getAllProblems()
    val allHistory: Flow<List<ProblemEntity>> = problemDao.getAllHistoryFlow().flowOn(Dispatchers.IO)
    val favoriteProblems: Flow<List<ProblemEntity>> = problemDao.getFavoriteProblems()

    fun searchProblems(query: String): Flow<List<ProblemEntity>> {
        return problemDao.searchProblems(query)
    }

    fun getByCategory(category: String): Flow<List<ProblemEntity>> {
        return problemDao.getProblemsByCategory(category)
    }

    suspend fun solveAndSave(
        equation: String,
        language: String,
        forceRefresh: Boolean = false
    ): MathSolution = withContext(Dispatchers.IO) {
        val rawTrimmed = equation.trim()
        val canonical = EquationNormalizer.normalize(rawTrimmed).trim()
        val compact = canonical.replace(" ", "")

        // 1. Local Room DB Cache Pre-Check (0ms latency)
        if (canonical.isNotBlank() && !forceRefresh) {
            var cached = problemDao.findLatestByEquation(canonical)
            if (cached == null && compact != canonical) {
                cached = problemDao.findLatestByEquation(compact)
            }
            if (cached == null && rawTrimmed != canonical && rawTrimmed != compact && rawTrimmed.isNotBlank()) {
                cached = problemDao.findLatestByEquation(rawTrimmed)
            }

            if (cached != null && cached.finalAnswer.isNotBlank() && (cached.language.equals(language, ignoreCase = true) || language == "auto")) {
                Logger.i("Room DB Cache HIT for '$canonical' (0ms offline)", "MathRepository")
                return@withContext decodeSolution(cached)
            }
        }

        // 2. Deterministic On-Device SmartMathEngine Solve (< 30ms)
        val solution = SmartMathEngine.solve(canonical.ifBlank { rawTrimmed }, language)
        if (!SmartMathEngine.isOfflineLimited(solution)) {
            saveSolution(solution, language, "LOCAL_COMPLETED")
        }
        solution
    }

    suspend fun saveSolution(solution: MathSolution, language: String, syncStatus: String = "LOCAL_COMPLETED") {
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

        val actualLang = if (language == "hi" || language == "en") language else solution.detectLanguage()
        val entity = ProblemEntity(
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
            isFavorite = false,
            language = actualLang,
            isAiGenerated = false,
            syncStatus = syncStatus
        )
        problemDao.insertProblem(entity)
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

    suspend fun clearHistory() {
        problemDao.clearAll()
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
            isAiGenerated = false,
            language = entity.language
        )
    }
}
