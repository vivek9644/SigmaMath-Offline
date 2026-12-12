package com.sigmamath.solver.core.util

import com.sigmamath.solver.domain.exception.MathSolverException

/**
 * Modern sealed class for handling success/error/loading states
 */
sealed class Result<out T> {
    data class Success<T>(val data: T) : Result<T>()
    data class Error(val exception: MathSolverException) : Result<Nothing>()
    object Loading : Result<Nothing>()
}
