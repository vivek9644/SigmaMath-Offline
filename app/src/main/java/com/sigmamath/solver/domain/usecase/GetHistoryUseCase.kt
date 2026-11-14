package com.sigmamath.solver.domain.usecase

import com.sigmamath.solver.data.local.ProblemEntity
import com.sigmamath.solver.data.repository.MathRepository
import kotlinx.coroutines.flow.Flow

/**
 * UseCase for retrieving and filtering problem history
 */
class GetHistoryUseCase(
    private val repository: MathRepository
) {
    fun getAllHistory(): Flow<List<ProblemEntity>> = repository.allProblems
    fun getAllHistoryFlow(): Flow<List<ProblemEntity>> = repository.allHistory
    fun getFavoriteHistory(): Flow<List<ProblemEntity>> = repository.favoriteProblems
    fun searchHistory(query: String): Flow<List<ProblemEntity>> = repository.searchProblems(query)
    fun getByCategory(category: String): Flow<List<ProblemEntity>> = repository.getByCategory(category)
}
