package com.sigmamath.solver.core.util

import com.sigmamath.solver.domain.exception.ErrorHandler
import com.sigmamath.solver.domain.exception.MathSolverException

/**
 * Modern sealed class for handling success/error/loading states
 */
sealed class Result<out T> {
    data class Success<T>(val data: T) : Result<T>()
    data class Error(val exception: MathSolverException) : Result<Nothing>()
    object Loading : Result<Nothing>()

    inline fun <R> map(transform: (T) -> R): Result<R> = when (this) {
        is Success -> Success(transform(data))
        is Error -> Error(exception)
        is Loading -> Loading
    }

    inline fun <R> flatMap(transform: (T) -> Result<R>): Result<R> = when (this) {
        is Success -> transform(data)
        is Error -> Error(exception)
        is Loading -> Loading
    }

    inline fun onSuccess(action: (T) -> Unit): Result<T> {
        if (this is Success) action(data)
        return this
    }

    inline fun onError(action: (MathSolverException) -> Unit): Result<T> {
        if (this is Error) action(exception)
        return this
    }

    inline fun onLoading(action: () -> Unit): Result<T> {
        if (this is Loading) action()
        return this
    }

    fun getOrNull(): T? = (this as? Success)?.data
    fun getErrorOrNull(): MathSolverException? = (this as? Error)?.exception
    fun isSuccess(): Boolean = this is Success
    fun isError(): Boolean = this is Error
    fun isLoading(): Boolean = this is Loading
}

/**
 * Extension for converting any Throwable to Result.Error
 */
fun <T> Throwable.toResult(): Result<T> {
    val exception = if (this is MathSolverException) {
        this
    } else {
        ErrorHandler.handle(this)
    }
    return Result.Error(exception)
}
