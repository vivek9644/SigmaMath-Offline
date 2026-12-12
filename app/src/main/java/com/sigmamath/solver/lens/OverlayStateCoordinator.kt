package com.sigmamath.solver.lens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.mutableStateOf
import com.sigmamath.solver.SigmaMathApplication
import com.sigmamath.solver.core.util.Logger
import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.data.model.MathSolution
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * OverlayStateCoordinator: Centralizes state, persisted language preferences,
 * config-aware deduplication, and cancellable offline math operations
 * for the floating overlay surfaces.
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
    val isHindiState = mutableStateOf(getLanguage() == "hi")
    val clipboardMathSuggestion = mutableStateOf<String?>(null)
    val screenScanCandidates = mutableStateOf<List<String>>(emptyList())

    private var activeSolveJob: Job? = null
    private var lastSolvedCanonical: String = ""
    private var lastSolvedLang: String = ""
    private var lastSolvedEngineConfig: String = ""

    fun getLanguage(): String {
        val app = context.applicationContext as? SigmaMathApplication
        return app?.container?.preferencesManager?.language?.value ?: "en"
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

    fun cancelActiveSolve() {
        activeSolveJob?.cancel()
        activeSolveJob = null
        isLoading.value = false
    }

    fun destroy() {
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
        val currentEngineConfig = SmartMathEngine.currentConfigKey()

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

        // Deduplicate ONLY when equation, language, AND engine config (DEG/RAD, precision, format) match
        val existingSol = solution.value
        if (!forceRefresh &&
            existingSol != null &&
            !SmartMathEngine.isOfflineLimited(existingSol) &&
            lastSolvedCanonical == cleaned &&
            lastSolvedLang == targetLang &&
            lastSolvedEngineConfig == currentEngineConfig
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
            lastSolvedEngineConfig = currentEngineConfig
            isLoading.value = false
            onResult?.invoke(localFast)

            if (saveToHistory) {
                serviceScope.launch(Dispatchers.IO) {
                    try {
                        app?.container?.mathRepository?.saveSolution(localFast, targetLang)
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
                    lastSolvedEngineConfig = currentEngineConfig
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
                    lastSolvedEngineConfig = currentEngineConfig
                    onResult?.invoke(fallback)
                }
            }
        }
    }

    fun copyToClipboard(text: String, label: String = "SigmaMath Answer") {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = ClipData.newPlainText(label, text)
        clipboard.setPrimaryClip(clip)
    }
}
