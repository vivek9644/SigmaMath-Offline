package com.sigmamath.solver.lens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.mutableStateOf
import com.sigmamath.solver.SigmaMathApplication
import com.sigmamath.solver.core.util.Logger
import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.data.local.ProblemEntity
import com.sigmamath.solver.data.model.MathSolution
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * OverlayStateCoordinator: Centralizes state, single-collector history syncing,
 * persisted language preferences, and cancellable offline math operations
 * for the floating mini-OS overlay surfaces.
 */
class OverlayStateCoordinator(
    private val context: Context,
    private val serviceScope: CoroutineScope
) {

    companion object {
        private const val TAG = "OverlayStateCoordinator"
    }

    val overlayMode = mutableStateOf(FloatingOverlayMode.QUICK_MENU)
    val screenContext = mutableStateOf<SigmaScreenContext?>(null)
    val equation = mutableStateOf("")
    val solution = mutableStateOf<MathSolution?>(null)
    val isLoading = mutableStateOf(false)
    val errorMessage = mutableStateOf<String?>(null)
    val recentProblems = mutableStateOf<List<ProblemEntity>>(emptyList())
    val isHindiState = mutableStateOf(getLanguage() == "hi")
    val clipboardMathSuggestion = mutableStateOf<String?>(null)

    private var recentProblemsJob: Job? = null
    private var activeSolveJob: Job? = null
    private var lastSolvedCanonical: String = ""
    private var lastSolvedLang: String = ""

    fun getLanguage(): String {
        val app = context.applicationContext as? SigmaMathApplication
        return app?.container?.preferencesManager?.language?.value ?: "en"
    }

    fun setLanguage(lang: String) {
        val normalized = if (lang.equals("hi", ignoreCase = true)) "hi" else "en"
        val app = context.applicationContext as? SigmaMathApplication
        app?.container?.preferencesManager?.setLanguage(normalized)
        isHindiState.value = (normalized == "hi")

        // Immediately re-solve active equation in the newly selected language when viewing a solution
        val activeEq = equation.value.trim()
        if (overlayMode.value == FloatingOverlayMode.SOLUTION_DIALOG && activeEq.isNotBlank()) {
            executeSolve(activeEq, saveToHistory = false, forceRefresh = true)
        }
    }

    fun refreshLanguageFromPreferences() {
        isHindiState.value = (getLanguage() == "hi")
    }

    fun syncMathEngineNow() {
        syncMathEngineFromPreferences(context.applicationContext as? SigmaMathApplication)
    }

    private fun syncMathEngineFromPreferences(app: SigmaMathApplication?) {
        val prefs = app?.container?.preferencesManager?.userPreferences?.value ?: return
        SmartMathEngine.updateConfig(
            angleUnit = prefs.angleUnit,
            decimalPrecision = prefs.decimalPrecision,
            answerFormat = prefs.answerFormat
        )
    }

    fun loadRecentProblems() {
        if (recentProblemsJob?.isActive == true) return
        recentProblemsJob = serviceScope.launch(Dispatchers.IO) {
            try {
                val app = context.applicationContext as? SigmaMathApplication
                app?.container?.mathRepository?.allProblems?.collect { list ->
                    withContext(Dispatchers.Main) {
                        recentProblems.value = list.take(40)
                    }
                }
            } catch (e: Exception) {
                Logger.e("Failed to load history for workspace", e, TAG)
            }
        }
    }

    fun cancelActiveSolve() {
        activeSolveJob?.cancel()
        activeSolveJob = null
        isLoading.value = false
    }

    fun destroy() {
        recentProblemsJob?.cancel()
        recentProblemsJob = null
        cancelActiveSolve()
    }

    fun refreshClipboardSuggestion(): String? {
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
            val safeMath = InputIntelligenceManager.SensitiveClipboardFilter.sanitizeAndExtractMath(clipboard)
            if (!safeMath.isNullOrBlank()) {
                val normalized = EquationNormalizer.normalize(safeMath).ifBlank { safeMath.trim() }
                clipboardMathSuggestion.value = normalized
                normalized
            } else {
                clipboardMathSuggestion.value = null
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun checkClipboardForMath() {
        val detected = refreshClipboardSuggestion()
        if (!detected.isNullOrBlank() && (equation.value.isBlank() || equation.value == "2x + 5 = 15")) {
            if (EquationNormalizer.isLikelyMathExpression(detected)) {
                equation.value = detected
            }
        }
    }

    fun executeSolve(
        rawEquation: String,
        saveToHistory: Boolean = true,
        forceRefresh: Boolean = false,
        onResult: ((MathSolution?) -> Unit)? = null
    ) {
        val rawTrimmed = rawEquation.trim()
        if (rawTrimmed.isBlank()) {
            cancelActiveSolve()
            onResult?.invoke(null)
            return
        }

        // Normalize OCR / Unicode / Hindi digits / prefixes while preserving matrix brackets
        val cleaned = EquationNormalizer.normalize(rawTrimmed).ifBlank { rawTrimmed }

        val app = context.applicationContext as? SigmaMathApplication
        syncMathEngineFromPreferences(app)

        val prefSolLang = app?.container?.preferencesManager?.userPreferences?.value?.solutionLanguage ?: "auto"
        val uiLang = getLanguage()
        val hasHindi = rawTrimmed.any { it in '\u0900'..'\u097F' }
        val targetLang = when {
            prefSolLang.equals("hi", ignoreCase = true) || prefSolLang.equals("hindi", ignoreCase = true) -> "hi"
            prefSolLang.equals("en", ignoreCase = true) || prefSolLang.equals("english", ignoreCase = true) -> "en"
            uiLang.equals("hi", ignoreCase = true) -> "hi"
            hasHindi -> "hi"
            else -> "en"
        }

        // Deduplicate: if we already hold a fresh, valid solution for this exact normalized equation & language, reuse it without double-saving to history
        val existingSol = solution.value
        if (!forceRefresh &&
            existingSol != null &&
            !SmartMathEngine.isOfflineLimited(existingSol) &&
            lastSolvedCanonical == cleaned &&
            lastSolvedLang == targetLang
        ) {
            equation.value = cleaned
            isLoading.value = false
            onResult?.invoke(existingSol)
            return
        }

        cancelActiveSolve()
        equation.value = cleaned
        errorMessage.value = null

        // 1. On-Device Instant Fast Path (< 5ms)
        val localFast = try {
            val candidate = SmartMathEngine.solveOrNull(cleaned, targetLang)
            if (candidate != null &&
                !SmartMathEngine.isOfflineLimited(candidate) &&
                com.sigmamath.solver.domain.usecase.SolveMathUseCase.isMathematicallyValid(candidate, cleaned)
            ) {
                candidate
            } else null
        } catch (_: Exception) { null }

        if (localFast != null) {
            solution.value = localFast
            lastSolvedCanonical = cleaned
            lastSolvedLang = targetLang
            isLoading.value = false
            onResult?.invoke(localFast)

            if (saveToHistory) {
                serviceScope.launch(Dispatchers.IO) {
                    try {
                        app?.container?.mathRepository?.saveSolution(localFast, targetLang, "LOCAL_COMPLETED")
                    } catch (e: Exception) {
                        Logger.w("Could not save local overlay solution: ${e.message}", TAG)
                    }
                }
            }
            return
        }

        // 2. Repository Offline Evaluation & Fallback
        isLoading.value = true
        activeSolveJob = serviceScope.launch(Dispatchers.IO) {
            try {
                val container = app?.container
                val finalSol = if (container != null && saveToHistory) {
                    container.mathRepository.solveAndSave(
                        equation = cleaned,
                        language = targetLang,
                        forceRefresh = forceRefresh
                    )
                } else {
                    SmartMathEngine.solve(cleaned, targetLang)
                }

                withContext(Dispatchers.Main) {
                    solution.value = finalSol
                    lastSolvedCanonical = cleaned
                    lastSolvedLang = targetLang
                    isLoading.value = false
                    onResult?.invoke(finalSol)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("Error solving in overlay coordinator", e, TAG)
                val fallback = SmartMathEngine.solve(cleaned, targetLang)
                withContext(Dispatchers.Main) {
                    isLoading.value = false
                    solution.value = fallback
                    lastSolvedCanonical = cleaned
                    lastSolvedLang = targetLang
                    onResult?.invoke(fallback)
                }
            }
        }
    }

    fun copyToClipboard(text: String, label: String = "SigmaMath Answer") {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, text)
        clipboard.setPrimaryClip(clip)
    }
}
