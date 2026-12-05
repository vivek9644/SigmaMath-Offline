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
import com.sigmamath.solver.data.model.MathUiState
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
import kotlinx.coroutines.withContext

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

    val mathUiState: StateFlow<MathUiState> = _uiState
        .map { state ->
            when (state) {
                is SolverUiState.Idle -> MathUiState.Idle
                is SolverUiState.Solving -> MathUiState.Loading
                is SolverUiState.Solved -> MathUiState.Success(state.solution)
                is SolverUiState.Error -> MathUiState.Error(
                    message = state.message,
                    errorType = state.errorType,
                    retryable = state.isRetryable,
                    errorCode = state.errorCode
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, MathUiState.Idle)

    private var activeSolveJob: Job? = null

    private val _userPreferences = MutableStateFlow(preferencesManager.getPreferences())
    val userPreferences: StateFlow<UserPreferences> = _userPreferences.asStateFlow()

    init {
        val initialPrefs = _userPreferences.value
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

    val favoriteHistory: StateFlow<List<ProblemEntity>> = getHistoryUseCase.getFavoriteHistory()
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

    fun onKeypadPress(symbol: String) {
        _practiceProblem.value = null
        _inputEquation.value += symbol
    }

    fun onBackspace() {
        val current = _inputEquation.value
        if (current.isNotEmpty()) {
            _practiceProblem.value = null
            _inputEquation.value = current.dropLast(1)
        }
    }

    fun onClearInput() {
        activeSolveJob?.cancel()
        activeSolveJob = null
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
        val prefLang = _userPreferences.value.solutionLanguage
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

                val result = solveMathUseCase(
                    equation = eq,
                    language = targetLang,
                    forceRefresh = forceRefresh
                )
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

    /**
     * Evaluates directly with the deterministic on-device SmartMathEngine.
     */
    fun solveWithOfflineEngine(equation: String) {
        val eq = equation.trim()
        if (eq.isBlank()) {
            activeSolveJob?.cancel()
            activeSolveJob = null
            emitEmptyEquationError()
            return
        }

        activeSolveJob?.cancel()
        _practiceProblem.value = null
        _inputEquation.value = eq
        _uiState.value = SolverUiState.Solving(
            statusMessage = "Solving with on-device engine...",
            statusMessageHi = "डिवाइस इंजन से हल किया जा रहा है..."
        )

        activeSolveJob = viewModelScope.launch {
            try {
                syncMathEngineConfig()
                val targetLang = resolveEffectiveSolutionLanguage(eq)
                val localSolution = withContext(Dispatchers.Default) {
                    SmartMathEngine.solve(eq, targetLang)
                }
                if (!SmartMathEngine.isOfflineLimited(localSolution)) {
                    withContext(Dispatchers.IO) {
                        repository.saveSolution(localSolution, targetLang, "LOCAL_COMPLETED")
                    }
                }
                _uiState.value = SolverUiState.Solved(localSolution)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val solverEx = ErrorHandler.handle(e)
                _uiState.value = SolverUiState.Error(
                    message = ErrorHandler.getLocalizedMessage(solverEx, isHindi = false),
                    messageHi = ErrorHandler.getLocalizedMessage(solverEx, isHindi = true),
                    errorCode = solverEx.code,
                    isRetryable = false,
                    errorType = ErrorType.UNKNOWN,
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

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }

    fun clearAllLocalData() {
        activeSolveJob?.cancel()
        activeSolveJob = null
        _inputEquation.value = ""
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

    fun updateLanguage(lang: String) {
        viewModelScope.launch {
            val currentPrefs = _userPreferences.value
            val updatedPrefs = currentPrefs.copy(
                appLanguage = lang
            )
            _userPreferences.value = updatedPrefs
            withContext(Dispatchers.IO) {
                preferencesManager.updatePreferences(updatedPrefs)
            }
            com.sigmamath.solver.widget.DailyFormulaWidgetProvider.refreshAllWidgets(getApplication())
        }
    }

    fun setSolutionLanguage(lang: String) {
        preferencesManager.setSolutionLanguage(lang)
        val updated = _userPreferences.value.copy(solutionLanguage = lang)
        _userPreferences.value = updated
    }

    fun updatePreferences(preferences: UserPreferences) {
        viewModelScope.launch {
            val offlinePrefs = preferences.copy(isOfflineMode = true)
            _userPreferences.value = offlinePrefs
            withContext(Dispatchers.IO) {
                preferencesManager.updatePreferences(offlinePrefs)
            }
        }
    }

    val audioTutorEngine by lazy { AudioTutorEngine(getApplication()) }
    val audioTutorState: StateFlow<AudioTutorState> by lazy { audioTutorEngine.state }
    val audioTutorSentence: StateFlow<String> by lazy { audioTutorEngine.currentSentence }
    val audioHighlightedWordRange: StateFlow<IntRange> by lazy { audioTutorEngine.highlightedWordRange }
    val audioQueueProgress: StateFlow<Pair<Int, Int>> by lazy { audioTutorEngine.queueProgress }
    val audioSpeechRate: StateFlow<Float> by lazy { audioTutorEngine.speechRate }

    private val _practiceProblem = MutableStateFlow<PracticeProblem?>(null)
    val practiceProblem: StateFlow<PracticeProblem?> = _practiceProblem.asStateFlow()

    fun playAudioSolution(solution: MathSolution) {
        audioTutorEngine.speakSolution(solution)
    }

    fun playAudioStep(
        stepSpeech: String,
        isHindi: Boolean,
        onCompleted: () -> Unit = {}
    ): Boolean {
        return audioTutorEngine.speakStep(
            rawStepText = stepSpeech,
            language = if (isHindi) "hi" else "en",
            onComplete = onCompleted
        )
    }

    fun pauseAudioSolution() {
        audioTutorEngine.pause()
    }

    fun resumeAudioSolution() {
        audioTutorEngine.resume()
    }

    fun stopAudioSolution() {
        audioTutorEngine.stop()
    }

    fun setAudioSpeechRate(rate: Float) {
        audioTutorEngine.setSpeechRate(rate)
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
        _userPreferences.value = _userPreferences.value.copy(hasAcceptedTermsAndPrivacy = true)
    }

    fun setThemeMode(mode: String) {
        preferencesManager.setThemeMode(mode)
        val updated = _userPreferences.value.copy(themeMode = mode)
        _userPreferences.value = updated
    }

    fun setDynamicColor(enabled: Boolean) {
        preferencesManager.setDynamicColor(enabled)
        _userPreferences.value = _userPreferences.value.copy(useDynamicColor = enabled)
    }

    fun setAngleUnit(unit: String) {
        preferencesManager.setAngleUnit(unit)
        val updated = preferencesManager.getPreferences()
        _userPreferences.value = updated
        syncMathEngineConfig(updated)
        // Live re-evaluate active solved equation when angle unit changes
        if (_uiState.value is SolverUiState.Solved && _inputEquation.value.isNotBlank()) {
            solveMath(_inputEquation.value, forceRefresh = true)
        }
    }

    fun toggleAngleUnit() {
        val next = if (_userPreferences.value.angleUnit == "RAD") "DEG" else "RAD"
        setAngleUnit(next)
    }

    fun setDecimalPrecision(digits: Int) {
        preferencesManager.setDecimalPrecision(digits)
        val updated = preferencesManager.getPreferences()
        _userPreferences.value = updated
        syncMathEngineConfig(updated)
        if (_uiState.value is SolverUiState.Solved && _inputEquation.value.isNotBlank()) {
            solveMath(_inputEquation.value, forceRefresh = true)
        }
    }

    fun setAnswerFormat(format: String) {
        preferencesManager.setAnswerFormat(format)
        val updated = preferencesManager.getPreferences()
        _userPreferences.value = updated
        syncMathEngineConfig(updated)
        if (_uiState.value is SolverUiState.Solved && _inputEquation.value.isNotBlank()) {
            solveMath(_inputEquation.value, forceRefresh = true)
        }
    }

    fun setAutoDeleteHistory(enabled: Boolean, days: Int = _userPreferences.value.autoDeleteHistoryDays) {
        preferencesManager.setAutoDeleteHistory(enabled, days)
        val updated = preferencesManager.getPreferences()
        _userPreferences.value = updated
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
            audioTutorEngine.shutdown()
        } catch (_: Exception) {}
    }

    fun setLanguage(lang: String) {
        updateLanguage(lang)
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
