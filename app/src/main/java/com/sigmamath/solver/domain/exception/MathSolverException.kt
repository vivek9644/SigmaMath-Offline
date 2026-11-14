package com.sigmamath.solver.domain.exception

/**
 * Base exception for all Offline Math Solver errors
 */
sealed class MathSolverException(
    override val message: String,
    open val code: String = "UNKNOWN_ERROR",
    override val cause: Throwable? = null
) : Exception(message, cause) {

    /**
     * Symbolic computation & evaluation errors
     */
    sealed class ComputationException(
        override val message: String,
        override val code: String = "COMPUTATION_ERROR",
        override val cause: Throwable? = null
    ) : MathSolverException(message, code, cause) {

        data class UnsupportedExpressionException(
            override val message: String = "This expression is not supported by the offline symbolic engine yet.",
            override val cause: Throwable? = null
        ) : ComputationException(message, "UNSUPPORTED_EXPRESSION", cause)

        data class TimeoutException(
            override val message: String = "Calculation timed out. Please simplify the expression and try again.",
            override val cause: Throwable? = null
        ) : ComputationException(message, "TIMEOUT", cause)
    }

    /**
     * Validation errors
     */
    sealed class ValidationException(
        override val message: String,
        override val code: String = "VALIDATION_ERROR",
        override val cause: Throwable? = null
    ) : MathSolverException(message, code, cause) {

        data class InvalidInputException(
            override val message: String = "Invalid input format. Please check and try again.",
            override val cause: Throwable? = null
        ) : ValidationException(message, "INVALID_INPUT", cause)

        data class ImageTooLargeException(
            val maxSizeMb: Int = 5,
            override val message: String = "Image size exceeds $maxSizeMb MB limit.",
            override val cause: Throwable? = null
        ) : ValidationException(message, "IMAGE_TOO_LARGE", cause)

        data class EmptyEquationException(
            override val message: String = "Please enter a math equation or problem first.",
            override val cause: Throwable? = null
        ) : ValidationException(message, "EMPTY_EQUATION", cause)
    }

    /**
     * Data/Storage errors
     */
    sealed class DataException(
        override val message: String,
        override val code: String = "DATA_ERROR",
        override val cause: Throwable? = null
    ) : MathSolverException(message, code, cause) {

        data class DatabaseException(
            override val message: String = "Database operation failed.",
            override val cause: Throwable? = null
        ) : DataException(message, "DATABASE_ERROR", cause)

        data class StorageException(
            override val message: String = "Storage operation failed.",
            override val cause: Throwable? = null
        ) : DataException(message, "STORAGE_ERROR", cause)

        data class ParseException(
            override val message: String = "Failed to parse math expression data.",
            override val cause: Throwable? = null
        ) : DataException(message, "PARSE_ERROR", cause)
    }

    /**
     * Unknown/Unexpected errors
     */
    data class UnknownException(
        override val message: String = "An unexpected error occurred.",
        override val code: String = "UNKNOWN_ERROR",
        override val cause: Throwable? = null
    ) : MathSolverException(message, code, cause)
}
