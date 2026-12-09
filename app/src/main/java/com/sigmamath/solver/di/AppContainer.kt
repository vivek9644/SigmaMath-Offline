package com.sigmamath.solver.di

import android.content.Context
import com.sigmamath.solver.core.util.Logger
import com.sigmamath.solver.data.local.AppDatabase
import com.sigmamath.solver.data.local.FormulaDao
import com.sigmamath.solver.data.local.PreferencesManager
import com.sigmamath.solver.data.local.ProblemDao
import com.sigmamath.solver.data.repository.FormulaRepository
import com.sigmamath.solver.data.repository.MathRepository
import com.sigmamath.solver.domain.usecase.GetHistoryUseCase
import com.sigmamath.solver.domain.usecase.SolveMathUseCase
import com.sigmamath.solver.domain.usecase.ToggleFavoriteUseCase

/**
 * Dependency Container providing Clean Architecture dependencies & Singletons (100% Offline)
 */
interface AppContainer {
    val preferencesManager: PreferencesManager
    val database: AppDatabase
    val problemDao: ProblemDao
    val formulaDao: FormulaDao
    val mathRepository: MathRepository
    val formulaRepository: FormulaRepository

    // UseCases
    val solveMathUseCase: SolveMathUseCase
    val getHistoryUseCase: GetHistoryUseCase
    val toggleFavoriteUseCase: ToggleFavoriteUseCase
}

class DefaultAppContainer(private val context: Context) : AppContainer {

    companion object {
        private const val TAG = "AppContainer"
    }

    override val preferencesManager: PreferencesManager by lazy {
        PreferencesManager(context).also {
            Logger.d("PreferencesManager initialized in DI Container", TAG)
        }
    }

    override val database: AppDatabase by lazy {
        AppDatabase.getDatabase(context).also {
            Logger.d("AppDatabase initialized in DI Container", TAG)
        }
    }

    override val problemDao: ProblemDao by lazy {
        database.problemDao()
    }

    override val formulaDao: FormulaDao by lazy {
        database.formulaDao()
    }

    override val mathRepository: MathRepository by lazy {
        MathRepository(problemDao, formulaDao, database).also {
            Logger.d("MathRepository initialized in DI Container (100% Offline)", TAG)
        }
    }

    override val formulaRepository: FormulaRepository
        get() = FormulaRepository

    override val solveMathUseCase: SolveMathUseCase by lazy {
        SolveMathUseCase(mathRepository)
    }

    override val getHistoryUseCase: GetHistoryUseCase by lazy {
        GetHistoryUseCase(mathRepository)
    }

    override val toggleFavoriteUseCase: ToggleFavoriteUseCase by lazy {
        ToggleFavoriteUseCase(mathRepository)
    }
}
