package com.sigmamath.solver.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sigmamath.solver.SigmaMathApplication
import com.sigmamath.solver.core.audio.AudioTutorEngine
import com.sigmamath.solver.core.audio.AudioTutorState
import com.sigmamath.solver.core.util.BackupImportResult
import com.sigmamath.solver.core.util.Result
import com.sigmamath.solver.data.engine.PracticeProblem
import com.sigmamath.solver.data.engine.PracticeProblemGenerator
import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.data.local.PreferencesManager
import com.sigmamath.solver.data.local.ProblemEntity
import com.sigmamath.solver.data.local.UserPreferences
import com.sigmamath.solver.data.model.ErrorType
import com.sigmamath.solver.data.model.MathFormula
import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.data.model.SolverUiState
import com.sigmamath.solver.data.repository.FormulaRepository
import com.sigmamath.solver.data.repository.MathRepository
import com.sigmamath.solver.di.DefaultAppContainer
import com.sigmamath.solver.domain.exception.ErrorHandler
import com.sigmamath.solver.domain.exception.MathSolverException
import com.sigmamath.solver.domain.usecase.GetHistoryUseCase
import com.sigmamath.solver.domain.usecase.SolveMathUseCase
import com.sigmamath.solver.domain.usecase.ToggleFavoriteUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

open class MathViewModel(
    application: Application,
    private val repository: MathRepository,
    private val preferencesManager: PreferencesManager,
    private val solveMathUseCase: SolveMathUseCase = SolveMathUseCase(repository),
    private val getHistoryUseCase: GetHistoryUseCase = GetHistoryUseCase(repository),
    private val toggleFavoriteUseCase: ToggleFavoriteUseCase = ToggleFavoriteUseCase(repository)
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow<SolverUiState>(SolverUiState.Idle)
    val uiState: StateFlow<SolverUiState> = _uiState.asStateFlow()

    private var activeSolveJob: Job? = null

    val userPreferences: StateFlow<UserPreferences> = preferencesManager.userPreferences

    init {
        val initialPrefs = userPreferences.value
        syncMathEngineConfig(initialPrefs)
        if (initialPrefs.autoDeleteHistoryEnabled) {
            viewModelScope.launch {
                repository.pruneHistoryByAge(initialPrefs.autoDeleteHistoryDays)
            }
        }
    }

    private fun syncMathEngineConfig(prefs: UserPreferences = preferencesManager.getPreferences()) {
        SmartMathEngine.updateConfig(
            angleUnit = prefs.angleUnit,
            decimalPrecision = prefs.decimalPrecision,
            answerFormat = prefs.answerFormat
        )
    }

    private val _inputEquation = MutableStateFlow("")
    val inputEquation: StateFlow<String> = _inputEquation.asStateFlow()

    val language: StateFlow<String> = preferencesManager.language

    val allHistory: StateFlow<List<ProblemEntity>> = getHistoryUseCase.getAllHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customFormulas: StateFlow<List<MathFormula>> = repository.customFormulas
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allFormulas: StateFlow<List<MathFormula>> = customFormulas
        .map { custom -> custom + FormulaRepository.formulas }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FormulaRepository.formulas)

    val bookmarkedFormulaIds: StateFlow<Set<String>> = repository.bookmarkedFormulaIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _categoryFilter = MutableStateFlow("All")
    val categoryFilter: StateFlow<String> = _categoryFilter.asStateFlow()

    val filteredHistory: StateFlow<List<ProblemEntity>> = combine(
        allHistory,
        _searchQuery,
        _categoryFilter
    ) { history, query, category ->
        history.filter { item ->
            val matchesQuery = query.isBlank() ||
                    item.equation.contains(query, ignoreCase = true) ||
                    item.finalAnswer.contains(query, ignoreCase = true) ||
                    item.category.contains(query, ignoreCase = true)
            val matchesCategory = when (category) {
                "All" -> true
                "Favorites" -> item.isFavorite
                else -> matchesHistoryCategory(item.category, category)
            }
            matchesQuery && matchesCategory
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    companion object {
        fun matchesHistoryCategory(itemCategory: String, selectedFilter: String): Boolean {
            if (selectedFilter == "All") return true
            val c = itemCategory.lowercase()
            return when (selectedFilter) {
                "Matrices" -> c.contains("matrix") || c.contains("matrices") || c.contains("आव्यूह")
                "Logarithms" -> c.contains("log") || c.contains("लघुगणक")
                "Combinatorics" -> c.contains("combinat") || c.contains("क्रमचय") || c.contains("संचय")
                "Fractions" -> c.contains("fraction") || c.contains("भिन्न")
                "Linear Systems" -> c.contains("linear system") || c.contains("युग्म")
                "Word Problems" -> c.contains("word problem") || c.contains("इबारती")
                "Algebra" -> (c.contains("algebra") || c.contains("polynomial") || c.contains("quadratic") || c.contains("inequal") ||
                        c.contains("linear equation") || c.contains("बीजगणित") || c.contains("द्विघात") || c.contains("रैखिक") || c.contains("असमिका")) &&
                        !c.contains("linear system") && !c.contains("युग्म") && !c.contains("matrix")
                "Calculus" -> c.contains("calculus") || c.contains("derivative") || c.contains("integral") || c.contains("limit") ||
                        c.contains("series") || c.contains("कलन") || c.contains("अवकलन") || c.contains("समाकलन") || c.contains("सीमा") || c.contains("श्रेणी")
                "Trigonometry" -> c.contains("trig") || c.contains("त्रिकोणमिति")
                "Geometry" -> c.contains("geom") || c.contains("area") || c.contains("perimeter") || c.contains("volume") ||
                        c.contains("triangle") || c.contains("circle") || c.contains("ज्यामिति") || c.contains("क्षेत्रफल") || c.contains("परिमाप") || c.contains("आयतन")
                "Statistics" -> c.contains("stat") || c.contains("probab") || c.contains("mean") || c.contains("median") ||
                        c.contains("mode") || c.contains("variance") || c.contains("deviation") || c.contains("सांख्यिकी") || c.contains("प्रायिकता")
                "Arithmetic" -> c.contains("arithmetic") || c.contains("percent") || c.contains("अंकगणित") || c.contains("प्रतिशत")
                else -> c.contains(selectedFilter.lowercase())
            }
        }
    }

    fun onEquationChange(newEquation: String) {
        if (_inputEquation.value != newEquation) {
            _practiceProblem.value = null
        }
        _inputEquation.value = newEquation
    }

    fun onClearInput() {
        activeSolveJob?.cancel()
        activeSolveJob = null
        stopAudioSolution()
        _inputEquation.value = ""
        _practiceProblem.value = null
        _uiState.value = SolverUiState.Idle
    }

    fun setEquation(eq: String) {
        if (_inputEquation.value != eq) {
            _practiceProblem.value = null
        }
        _inputEquation.value = eq
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setCategoryFilter(category: String) {
        _categoryFilter.value = category
    }

    fun solve() {
        val eq = _inputEquation.value.trim()
        solveMath(eq)
    }

    private fun emitEmptyEquationError() {
        val emptyException = MathSolverException.ValidationException.EmptyEquationException()
        _uiState.value = SolverUiState.Error(
            message = ErrorHandler.getLocalizedMessage(emptyException, isHindi = false),
            messageHi = ErrorHandler.getLocalizedMessage(emptyException, isHindi = true),
            errorCode = emptyException.code,
            isRetryable = false,
            errorType = ErrorType.INVALID_INPUT
        )
    }

    private fun resolveEffectiveSolutionLanguage(equation: String): String {
        val prefLang = userPreferences.value.solutionLanguage
        val hasDevanagari = equation.any { it in '\u0900'..'\u097F' }
        val appUiLang = if (language.value.equals("hi", ignoreCase = true)) "hi" else "en"
        return when {
            prefLang.equals("hi", ignoreCase = true) || prefLang.equals("hindi", ignoreCase = true) -> "hi"
            prefLang.equals("en", ignoreCase = true) || prefLang.equals("english", ignoreCase = true) -> "en"
            hasDevanagari -> "hi"
            else -> appUiLang
        }
    }

    fun solveMath(
        equation: String,
        forceRefresh: Boolean = false,
        statusMessage: String? = null,
        statusMessageHi: String? = null
    ) {
        val eq = equation.trim()
        if (eq.isBlank()) {
            activeSolveJob?.cancel()
            activeSolveJob = null
            emitEmptyEquationError()
            return
        }

        activeSolveJob?.cancel()
        stopAudioSolution()
        _practiceProblem.value = null
        _inputEquation.value = eq
        _uiState.value = SolverUiState.Solving(
            statusMessage = statusMessage,
            statusMessageHi = statusMessageHi
        )

        activeSolveJob = viewModelScope.launch {
            try {
                syncMathEngineConfig()
                val targetLang = resolveEffectiveSolutionLanguage(eq)

                val result = withTimeout(12_000L) {
                    solveMathUseCase(
                        equation = eq,
                        language = targetLang,
                        forceRefresh = forceRefresh
                    )
                }
                when (result) {
                    is Result.Success -> {
                        if (_inputEquation.value.isBlank()) {
                            _inputEquation.value = result.data.problem
                        }
                        _uiState.value = SolverUiState.Solved(result.data)
                    }
                    is Result.Error -> {
                        val ex = result.exception
                        val errorType = when (ex) {
                            is MathSolverException.ValidationException -> ErrorType.INVALID_INPUT
                            is MathSolverException.ComputationException.TimeoutException -> ErrorType.TIMEOUT
                            is MathSolverException.DataException.DatabaseException -> ErrorType.DATABASE
                            else -> ErrorType.UNKNOWN
                        }
                        val isRetryable = errorType == ErrorType.TIMEOUT

                        _uiState.value = SolverUiState.Error(
                            message = ErrorHandler.getLocalizedMessage(ex, isHindi = false),
                            messageHi = ErrorHandler.getLocalizedMessage(ex, isHindi = true),
                            errorCode = ex.code,
                            isRetryable = isRetryable,
                            errorType = errorType,
                            failedEquation = eq
                        )
                    }
                    is Result.Loading -> {
                        _uiState.value = SolverUiState.Solving(
                            statusMessage = statusMessage,
                            statusMessageHi = statusMessageHi
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: TimeoutCancellationException) {
                _uiState.value = SolverUiState.Error(
                    message = "Calculation timeout. Please try again.",
                    messageHi = "गणना में अधिक समय लगा। कृपया पुनः प्रयास करें।",
                    errorCode = "ERR_TIMEOUT",
                    isRetryable = true,
                    errorType = ErrorType.TIMEOUT,
                    failedEquation = eq
                )
            } catch (e: Exception) {
                val solverEx = ErrorHandler.handle(e)
                val errorType = when (solverEx) {
                    is MathSolverException.ValidationException -> ErrorType.INVALID_INPUT
                    is MathSolverException.ComputationException.TimeoutException -> ErrorType.TIMEOUT
                    is MathSolverException.DataException.DatabaseException -> ErrorType.DATABASE
                    else -> ErrorType.UNKNOWN
                }
                _uiState.value = SolverUiState.Error(
                    message = ErrorHandler.getLocalizedMessage(solverEx, isHindi = false),
                    messageHi = ErrorHandler.getLocalizedMessage(solverEx, isHindi = true),
                    errorCode = solverEx.code,
                    isRetryable = false,
                    errorType = errorType,
                    failedEquation = eq
                )
            }
        }
    }

    fun retry() {
        solve()
    }

    fun loadFromHistory(entity: ProblemEntity) {
        activeSolveJob?.cancel()
        activeSolveJob = null
        stopAudioSolution()
        _practiceProblem.value = null
        val decoded = repository.decodeSolution(entity)
        _inputEquation.value = entity.equation
        _uiState.value = SolverUiState.Solved(decoded)
    }

    fun toggleFavorite(entity: ProblemEntity) {
        viewModelScope.launch {
            toggleFavoriteUseCase(entity.id, entity.isFavorite)
        }
    }

    fun deleteProblem(entity: ProblemEntity) {
        viewModelScope.launch {
            repository.deleteProblem(entity.id)
        }
    }

    fun clearAllHistory(
        includeFavorites: Boolean = false,
        categoryFilter: String = "All"
    ) {
        viewModelScope.launch {
            repository.clearHistory(
                includeFavorites = includeFavorites,
                categoryFilter = categoryFilter
            )
        }
    }

    fun clearAllLocalData() {
        activeSolveJob?.cancel()
        activeSolveJob = null
        stopAudioSolution()
        _inputEquation.value = ""
        _searchQuery.value = ""
        _categoryFilter.value = "All"
        _practiceProblem.value = null
        _uiState.value = SolverUiState.Idle
        viewModelScope.launch {
            repository.clearAllLocalData(getApplication())
        }
    }

    fun toggleFormulaBookmark(formulaId: String) {
        val currentlySaved = bookmarkedFormulaIds.value.contains(formulaId)
        viewModelScope.launch {
            repository.setFormulaBookmarked(formulaId, !currentlySaved)
        }
    }

    fun addCustomFormula(
        title: String,
        titleHi: String,
        category: String,
        formula: String,
        description: String,
        example: String
    ) {
        if (title.isBlank() || formula.isBlank()) return
        viewModelScope.launch {
            repository.addCustomFormula(title, titleHi, category, formula, description, example)
        }
    }

    fun deleteCustomFormula(id: String) {
        viewModelScope.launch {
            repository.deleteCustomFormula(id)
        }
    }

    suspend fun exportHistoryToJson(): String = repository.exportHistoryToJson()

    suspend fun exportHistoryToCsv(): String = repository.exportHistoryToCsv()

    suspend fun importHistoryFromJson(rawJson: String): BackupImportResult =
        repository.importHistoryFromJson(rawJson)

    fun setLanguage(lang: String) {
        val changed = !language.value.equals(lang, ignoreCase = true)
        preferencesManager.setLanguage(lang)
        if (changed) {
            stopAudioSolution()
            val activeEq = _inputEquation.value.trim()
            if (_uiState.value is SolverUiState.Solved && activeEq.isNotBlank()) {
                val desiredLang = resolveEffectiveSolutionLanguage(activeEq)
                val currentSolutionLang = (_uiState.value as? SolverUiState.Solved)?.solution?.detectLanguage()
                if (currentSolutionLang != desiredLang) {
                    solveMath(activeEq, forceRefresh = false)
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            com.sigmamath.solver.widget.DailyFormulaWidgetProvider.refreshAllWidgets(getApplication())
        }
    }

    fun setSolutionLanguage(lang: String) {
        val changed = !userPreferences.value.solutionLanguage.equals(lang, ignoreCase = true)
        preferencesManager.setSolutionLanguage(lang)
        if (changed) {
            stopAudioSolution()
            val activeEq = _inputEquation.value.trim()
            if (_uiState.value is SolverUiState.Solved && activeEq.isNotBlank()) {
                val desiredLang = resolveEffectiveSolutionLanguage(activeEq)
                val currentSolutionLang = (_uiState.value as? SolverUiState.Solved)?.solution?.detectLanguage()
                if (currentSolutionLang != desiredLang) {
                    solveMath(activeEq, forceRefresh = false)
                }
            }
        }
    }

    private var _audioTutorEngine: AudioTutorEngine? = null
    private val _audioTutorState = MutableStateFlow(AudioTutorState.IDLE)
    val audioTutorState: StateFlow<AudioTutorState> = _audioTutorState.asStateFlow()

    private val _audioTutorSentence = MutableStateFlow("")
    val audioTutorSentence: StateFlow<String> = _audioTutorSentence.asStateFlow()

    private val _audioHighlightedWordRange = MutableStateFlow(IntRange.EMPTY)
    val audioHighlightedWordRange: StateFlow<IntRange> = _audioHighlightedWordRange.asStateFlow()

    private val _audioQueueProgress = MutableStateFlow(0 to 0)
    val audioQueueProgress: StateFlow<Pair<Int, Int>> = _audioQueueProgress.asStateFlow()

    private val _audioSpeechRate = MutableStateFlow(0.95f)
    val audioSpeechRate: StateFlow<Float> = _audioSpeechRate.asStateFlow()

    private fun ensureAudioTutorEngine(): AudioTutorEngine {
        _audioTutorEngine?.let { return it }
        val engine = AudioTutorEngine(getApplication())
        engine.setSpeechRate(_audioSpeechRate.value)
        _audioTutorEngine = engine
        viewModelScope.launch { engine.state.collect { _audioTutorState.value = it } }
        viewModelScope.launch { engine.currentSentence.collect { _audioTutorSentence.value = it } }
        viewModelScope.launch { engine.highlightedWordRange.collect { _audioHighlightedWordRange.value = it } }
        viewModelScope.launch { engine.queueProgress.collect { _audioQueueProgress.value = it } }
        viewModelScope.launch { engine.speechRate.collect { _audioSpeechRate.value = it } }
        return engine
    }

    private val _practiceProblem = MutableStateFlow<PracticeProblem?>(null)
    val practiceProblem: StateFlow<PracticeProblem?> = _practiceProblem.asStateFlow()

    fun playAudioSolution(solution: MathSolution) {
        ensureAudioTutorEngine().speakSolution(solution)
    }

    fun playAudioStep(
        stepSpeech: String,
        isHindi: Boolean,
        onCompleted: () -> Unit = {}
    ): Boolean {
        return ensureAudioTutorEngine().speakStep(
            rawStepText = stepSpeech,
            language = if (isHindi) "hi" else "en",
            onComplete = onCompleted
        )
    }

    fun pauseAudioSolution() {
        _audioTutorEngine?.pause()
    }

    fun resumeAudioSolution() {
        _audioTutorEngine?.resume()
    }

    fun stopAudioSolution() {
        _audioTutorEngine?.stop()
    }

    fun setAudioSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.65f, 1.6f)
        _audioSpeechRate.value = clamped
        _audioTutorEngine?.setSpeechRate(clamped)
    }

    fun generateSimilarPracticeProblem(problem: String, category: String) {
        val isHi = language.value == "hi"
        val practice = PracticeProblemGenerator.generateSimilar(problem, category, isHi)
        _practiceProblem.value = practice
    }

    fun clearPracticeProblem() {
        _practiceProblem.value = null
    }

    fun acceptTermsAndPrivacy() {
        preferencesManager.setTermsAndPrivacyAccepted(true)
    }

    fun setThemeMode(mode: String) {
        preferencesManager.setThemeMode(mode)
    }

    fun setDynamicColor(enabled: Boolean) {
        preferencesManager.setDynamicColor(enabled)
    }

    fun setAdvancedMathMode(enabled: Boolean) {
        preferencesManager.setAdvancedMathMode(enabled)
    }

    fun setFloatingHubTheme(theme: String) {
        preferencesManager.setFloatingHubTheme(theme)
    }

    fun setAngleUnit(unit: String) {
        preferencesManager.setAngleUnit(unit)
        // Live re-evaluate active solved equation when angle unit changes
        if (_uiState.value is SolverUiState.Solved && _inputEquation.value.isNotBlank()) {
            solveMath(_inputEquation.value, forceRefresh = true)
        }
    }

    fun toggleAngleUnit() {
        val next = if (userPreferences.value.angleUnit == "RAD") "DEG" else "RAD"
        setAngleUnit(next)
    }

    fun setDecimalPrecision(digits: Int) {
        preferencesManager.setDecimalPrecision(digits)
        if (_uiState.value is SolverUiState.Solved && _inputEquation.value.isNotBlank()) {
            solveMath(_inputEquation.value, forceRefresh = true)
        }
    }

    fun setAnswerFormat(format: String) {
        preferencesManager.setAnswerFormat(format)
        if (_uiState.value is SolverUiState.Solved && _inputEquation.value.isNotBlank()) {
            solveMath(_inputEquation.value, forceRefresh = true)
        }
    }

    fun setAutoDeleteHistory(enabled: Boolean, days: Int = userPreferences.value.autoDeleteHistoryDays) {
        preferencesManager.setAutoDeleteHistory(enabled, days)
        val updated = preferencesManager.getPreferences()
        if (updated.autoDeleteHistoryEnabled) {
            viewModelScope.launch {
                repository.pruneHistoryByAge(updated.autoDeleteHistoryDays)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        activeSolveJob?.cancel()
        try {
            _audioTutorEngine?.shutdown()
            _audioTutorEngine = null
        } catch (_: Exception) {}
    }

    class Factory(private val application: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val container = if (application is SigmaMathApplication) {
                application.container
            } else {
                DefaultAppContainer(application)
            }
            return MathViewModel(
                application = application,
                repository = container.mathRepository,
                preferencesManager = container.preferencesManager,
                solveMathUseCase = container.solveMathUseCase,
                getHistoryUseCase = container.getHistoryUseCase,
                toggleFavoriteUseCase = container.toggleFavoriteUseCase
            ) as T
        }
    }
}
