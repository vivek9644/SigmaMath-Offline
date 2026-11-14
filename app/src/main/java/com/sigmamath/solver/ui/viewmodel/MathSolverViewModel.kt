package com.sigmamath.solver.ui.viewmodel

import android.app.Application
import com.sigmamath.solver.data.local.PreferencesManager
import com.sigmamath.solver.data.repository.MathRepository
import com.sigmamath.solver.domain.usecase.GetHistoryUseCase
import com.sigmamath.solver.domain.usecase.SolveMathUseCase
import com.sigmamath.solver.domain.usecase.ToggleFavoriteUseCase

/**
 * MathSolverViewModel provides state management, typed preferences persistence,
 * and comprehensive error state tracking.
 */
class MathSolverViewModel(
    application: Application,
    repository: MathRepository,
    preferencesManager: PreferencesManager,
    solveMathUseCase: SolveMathUseCase = SolveMathUseCase(repository),
    getHistoryUseCase: GetHistoryUseCase = GetHistoryUseCase(repository),
    toggleFavoriteUseCase: ToggleFavoriteUseCase = ToggleFavoriteUseCase(repository)
) : MathViewModel(
    application = application,
    repository = repository,
    preferencesManager = preferencesManager,
    solveMathUseCase = solveMathUseCase,
    getHistoryUseCase = getHistoryUseCase,
    toggleFavoriteUseCase = toggleFavoriteUseCase
)
