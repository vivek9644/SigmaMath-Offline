package com.sigmamath.solver

import android.database.sqlite.SQLiteException
import com.sigmamath.solver.core.util.Result
import com.sigmamath.solver.domain.exception.ErrorHandler
import com.sigmamath.solver.domain.exception.MathSolverException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ErrorHandlerAndResultTest {

    @Test
    fun testUnsupportedExpressionMapping() {
        val unsupported = MathSolverException.ComputationException.UnsupportedExpressionException()
        val mapped = ErrorHandler.handle(unsupported)
        assertTrue(mapped is MathSolverException.ComputationException.UnsupportedExpressionException)
        assertEquals("UNSUPPORTED_EXPRESSION", mapped.code)

        val hiMsg = ErrorHandler.getLocalizedMessage(mapped, isHindi = true)
        val enMsg = ErrorHandler.getLocalizedMessage(mapped, isHindi = false)
        assertTrue(hiMsg.contains("ऑफ़लाइन"))
        assertTrue(enMsg.contains("offline"))
    }

    @Test
    fun testDatabaseExceptionMapping() {
        val dbEx = SQLiteException("Database disk is full")
        val mapped = ErrorHandler.handle(dbEx)
        assertTrue(mapped is MathSolverException.DataException.DatabaseException)
        assertEquals("DATABASE_ERROR", mapped.code)

        val hiMsg = ErrorHandler.getLocalizedMessage(mapped, isHindi = true)
        val enMsg = ErrorHandler.getLocalizedMessage(mapped, isHindi = false)
        assertTrue(hiMsg.contains("डेटाबेस"))
        assertTrue(enMsg.contains("database"))
    }

    @Test
    fun testInvalidArgumentMapping() {
        val argEx = IllegalArgumentException("Malformed parenthesis")
        val mapped = ErrorHandler.handle(argEx)
        assertTrue(mapped is MathSolverException.ValidationException.InvalidInputException)
        assertEquals("INVALID_INPUT", mapped.code)

        val hiMsg = ErrorHandler.getLocalizedMessage(mapped, isHindi = true)
        assertTrue(hiMsg.contains("अमान्य"))
    }

    @Test
    fun testResultSuccessAndErrorTransformations() {
        val successResult: Result<String> = Result.Success("x = 42")
        assertTrue(successResult is Result.Success)
        assertEquals("x = 42", (successResult as Result.Success).data)

        val failureResult: Result<String> = Result.Error(
            MathSolverException.ValidationException.EmptyEquationException()
        )
        assertTrue(failureResult is Result.Error)
        assertEquals("EMPTY_EQUATION", (failureResult as Result.Error).exception.code)
    }
}
