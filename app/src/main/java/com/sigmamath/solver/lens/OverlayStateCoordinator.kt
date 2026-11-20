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

    fun getLanguage(): String {
        val app = context.applicationContext as? SigmaMathApplication
        return app?.container?.preferencesManager?.language?.value ?: "en"
    }

    fun setLanguage(lang: String) {
        val normalized = if (lang.equals("hi", ignoreCase = true)) "hi" else "en"
        val app = context.applicationContext as? SigmaMathApplication
        app?.container?.preferencesManager?.setLanguage(normalized)
        isHindiState.value = (normalized == "hi")
    }

    fun refreshLanguageFromPreferences() {
        isHindiState.value = (getLanguage() == "hi")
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
        onResult: ((MathSolution?) -> Unit)? = null
    ) {
        val cleaned = rawEquation.trim()
        if (cleaned.isBlank()) {
            cancelActiveSolve()
            onResult?.invoke(null)
            return
        }

        cancelActiveSolve()
        equation.value = cleaned
        errorMessage.value = null

        val app = context.applicationContext as? SigmaMathApplication
        val prefSolLang = app?.container?.preferencesManager?.userPreferences?.value?.solutionLanguage ?: "auto"
        val uiLang = getLanguage()
        val hasHindi = cleaned.any { it in '\u0900'..'\u097F' }
        val targetLang = when {
            prefSolLang.equals("hi", ignoreCase = true) || prefSolLang.equals("hindi", ignoreCase = true) -> "hi"
            prefSolLang.equals("en", ignoreCase = true) || prefSolLang.equals("english", ignoreCase = true) -> "en"
            hasHindi -> "hi"
            uiLang.equals("hi", ignoreCase = true) -> "hi"
            else -> "en"
        }

        // 1. On-Device Instant Fast Path
        val localFast = try {
            val candidate = SmartMathEngine.solveOrNull(cleaned, targetLang)
            if (candidate != null && com.sigmamath.solver.domain.usecase.SolveMathUseCase.isMathematicallyValid(candidate, cleaned)) {
                candidate
            } else null
        } catch (_: Exception) { null }

        if (localFast != null) {
            solution.value = localFast
            isLoading.value = false
            onResult?.invoke(localFast)

            serviceScope.launch(Dispatchers.IO) {
                try {
                    app?.container?.mathRepository?.saveSolution(localFast, targetLang, "LOCAL_COMPLETED")
                } catch (e: Exception) {
                    Logger.w("Could not save local overlay solution: ${e.message}", TAG)
                }
            }
            return
        }

        // 2. Repository Offline Evaluation & Fallback
        isLoading.value = true
        activeSolveJob = serviceScope.launch(Dispatchers.IO) {
            try {
                val container = app?.container
                val finalSol = if (container != null) {
                    container.mathRepository.solveAndSave(
                        equation = cleaned,
                        language = targetLang
                    )
                } else {
                    SmartMathEngine.solve(cleaned, targetLang)
                }

                withContext(Dispatchers.Main) {
                    solution.value = finalSol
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
