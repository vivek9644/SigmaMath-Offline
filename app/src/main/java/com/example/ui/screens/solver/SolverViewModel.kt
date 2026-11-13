package com.example.ui.screens.solver

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.SigmaMathApp
import com.example.domain.model.MathSolution
import com.example.engine.SmartMathEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SolverUiState(
    val equationInput: String = "",
    val solution: MathSolution? = null,
    val currentProblemId: Long? = null,
    val isHindi: Boolean = false,
    val isSpeaking: Boolean = false,
    val isFavorite: Boolean = false,
    val showScratchpad: Boolean = false,
    val showCameraOcr: Boolean = false,
    val showKeypad: Boolean = true,
    val recentEquations: List<String> = listOf(
        "2x^2 + 5x - 12 = 0",
        "3x + 5 = 2x + 15",
        "d/dx(3x^3 - 5x + 2)",
        "∫(3x^2 + 2x) dx",
        "det([2 3; 1 4])",
        "sin(30 deg)",
        "3 1/2 + 2 1/4",
        "nCr(5, 2)"
    )
)

class SolverViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as SigmaMathApp
    private val repository = app.repository
    private val preferencesManager = app.preferencesManager
    private val audioTutor = app.audioTutor

    private val _uiState = MutableStateFlow(SolverUiState())
    val uiState: StateFlow<SolverUiState> = _uiState.asStateFlow()

    private var autoCollapseKeypad = true
    private var ttsSpeechRate = 1.0f

    init {
        viewModelScope.launch {
            audioTutor.isSpeaking.collect { speaking ->
                _uiState.value = _uiState.value.copy(isSpeaking = speaking)
            }
        }
        viewModelScope.launch {
            preferencesManager.prefsFlow.collect { prefs ->
                autoCollapseKeypad = prefs.autoCollapseKeypad
                ttsSpeechRate = prefs.ttsSpeechRate
                _uiState.value = _uiState.value.copy(isHindi = prefs.isHindi)
            }
        }
    }

    fun onInputChanged(newInput: String) {
        _uiState.value = _uiState.value.copy(equationInput = newInput)
    }

    fun appendKey(key: String) {
        val updated = _uiState.value.equationInput + key
        _uiState.value = _uiState.value.copy(equationInput = updated)
    }

    fun backspace() {
        val current = _uiState.value.equationInput
        if (current.isNotEmpty()) {
            val updated = current.dropLast(1)
            _uiState.value = _uiState.value.copy(equationInput = updated)
        }
    }

    fun clearInput() {
        _uiState.value = _uiState.value.copy(
            equationInput = "",
            solution = null,
            currentProblemId = null,
            isFavorite = false,
            showKeypad = true
        )
        audioTutor.stop()
    }

    fun solveCurrent() {
        solveEquation(_uiState.value.equationInput)
    }

    fun solveEquation(equation: String) {
        val trimmed = equation.trim()
        if (trimmed.isEmpty()) return

        val sol = SmartMathEngine.solve(trimmed)
        _uiState.value = _uiState.value.copy(
            equationInput = trimmed,
            solution = sol,
            showKeypad = if (sol.isSuccess && autoCollapseKeypad) false else _uiState.value.showKeypad
        )

        if (!sol.isSuccess) return

        // Save/update in Room DB asynchronously and sync favorite state
        viewModelScope.launch {
            val saved = repository.saveProblem(
                equation = trimmed,
                canonicalKey = trimmed.replace(" ", "").lowercase(),
                finalAnswer = sol.finalAnswer,
                stepsJson = sol.steps.joinToString(";") { it.detailEn },
                category = sol.category,
                executionTimeMs = sol.executionTimeMs
            )
            if (_uiState.value.equationInput == trimmed) {
                _uiState.value = _uiState.value.copy(
                    currentProblemId = saved.id,
                    isFavorite = saved.isFavorite
                )
            }
        }
    }

    fun toggleLanguage() {
        val newLang = !_uiState.value.isHindi
        _uiState.value = _uiState.value.copy(isHindi = newLang)
        viewModelScope.launch {
            preferencesManager.setIsHindi(newLang)
        }
        if (_uiState.value.isSpeaking) {
            _uiState.value.solution?.let { audioTutor.speakSolution(it, newLang, ttsSpeechRate) }
        }
    }

    fun toggleAudio() {
        val state = _uiState.value
        val sol = state.solution ?: return
        if (state.isSpeaking) {
            audioTutor.stop()
        } else {
            audioTutor.speakSolution(sol, state.isHindi, ttsSpeechRate)
        }
    }

    fun toggleFavorite() {
        val state = _uiState.value
        val newFav = !state.isFavorite
        _uiState.value = state.copy(isFavorite = newFav)
        val problemId = state.currentProblemId
        val eq = state.equationInput.trim()
        viewModelScope.launch {
            if (problemId != null) {
                repository.toggleFavorite(problemId, newFav)
            } else if (eq.isNotEmpty()) {
                val existing = repository.getByCanonicalKey(eq.replace(" ", "").lowercase())
                if (existing != null) {
                    repository.toggleFavorite(existing.id, newFav)
                    _uiState.value = _uiState.value.copy(currentProblemId = existing.id)
                }
            }
        }
    }

    fun setShowScratchpad(show: Boolean) {
        _uiState.value = _uiState.value.copy(showScratchpad = show)
    }

    fun setShowCameraOcr(show: Boolean) {
        _uiState.value = _uiState.value.copy(showCameraOcr = show)
    }

    fun setShowKeypad(show: Boolean) {
        _uiState.value = _uiState.value.copy(showKeypad = show)
    }

    fun toggleKeypad() {
        _uiState.value = _uiState.value.copy(showKeypad = !_uiState.value.showKeypad)
    }
}
