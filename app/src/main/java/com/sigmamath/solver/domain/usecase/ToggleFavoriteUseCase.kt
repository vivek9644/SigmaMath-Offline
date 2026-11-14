package com.sigmamath.solver.domain.usecase

import com.sigmamath.solver.data.repository.MathRepository

/**
 * UseCase for toggling bookmark / favorite status
 */
class ToggleFavoriteUseCase(
    private val repository: MathRepository
) {
    suspend operator fun invoke(id: Long, currentStatus: Boolean) {
        repository.toggleFavorite(id, currentStatus)
    }
}
