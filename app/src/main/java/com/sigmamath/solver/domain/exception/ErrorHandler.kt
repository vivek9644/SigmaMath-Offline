package com.sigmamath.solver.domain.exception

import android.database.sqlite.SQLiteException
import com.sigmamath.solver.core.util.Logger
import kotlinx.coroutines.TimeoutCancellationException

/**
 * Centralized offline error handling and bilingual mapping
 */
object ErrorHandler {

    private const val TAG = "ErrorHandler"

    /**
     * Handle exception types and convert to typed MathSolverException
     */
    fun handle(exception: Throwable): MathSolverException {
        Logger.e("Handling exception: ${exception::class.java.simpleName}", exception, TAG)

        return when (exception) {
            is MathSolverException -> exception
            is TimeoutCancellationException -> MathSolverException.ComputationException.TimeoutException(cause = exception)
            is SQLiteException -> MathSolverException.DataException.DatabaseException(cause = exception)
            is IllegalArgumentException -> MathSolverException.ValidationException.InvalidInputException(
                message = "Invalid math expression format.",
                cause = exception
            )
            else -> MathSolverException.UnknownException(
                message = "Unexpected error occurred. Please try again.",
                cause = exception
            )
        }
    }

    /**
     * Get user-friendly error message in specific language (Hindi or English)
     */
    fun getLocalizedMessage(
        exception: MathSolverException,
        isHindi: Boolean = true
    ): String = when (exception) {
        is MathSolverException.ComputationException.UnsupportedExpressionException -> {
            if (isHindi) "यह प्रश्न अभी ऑफ़लाइन सिंबॉलिक इंजन में समर्थित नहीं है। कृपया मानक गणितीय समीकरण (जैसे 2x+5=15, x^2-5x+6=0, d/dx(sin(x))) दर्ज करें।"
            else "This expression is not supported by the offline symbolic engine yet. Try standard notation like 2x+5=15, x^2-5x+6=0, or d/dx(sin(x))."
        }
        is MathSolverException.ComputationException.TimeoutException -> {
            if (isHindi) "गणना में अधिक समय लगा। कृपया समीकरण को सरल बनाकर पुनः प्रयास करें।"
            else "Calculation timed out. Please simplify the expression and try again."
        }
        is MathSolverException.ValidationException.EmptyEquationException -> {
            if (isHindi) "कृपया पहले कोई गणितीय समीकरण या प्रश्न दर्ज करें।"
            else "Please enter a math equation or problem first."
        }
        is MathSolverException.ValidationException.InvalidInputException -> {
            if (isHindi) "अमान्य समीकरण प्रारूप। कृपया प्रतीकों की जांच करें।"
            else "Invalid math equation format. Please check the symbols."
        }
        is MathSolverException.ValidationException.ImageTooLargeException -> {
            if (isHindi) "छवि का आकार 5MB से अधिक है। कृपया छोटी छवि चुनें।"
            else "Image size exceeds 5MB limit. Please choose a smaller image."
        }
        is MathSolverException.DataException.DatabaseException -> {
            if (isHindi) "लोकल डेटाबेस ऑपरेशन विफल रहा।"
            else "Local database operation failed."
        }
        is MathSolverException.DataException.StorageException -> {
            if (isHindi) "डिवाइस स्टोरेज ऑपरेशन विफल रहा।"
            else "Device storage operation failed."
        }
        is MathSolverException.DataException.ParseException -> {
            if (isHindi) "समीकरण डेटा पार्स करने में विफल। कृपया प्रारूप जांचें।"
            else "Failed to parse math expression. Please check syntax."
        }
        else -> {
            if (isHindi) "कुछ अप्रत्याशित त्रुटि हुई। कृपया पुनः प्रयास करें।"
            else "Something went wrong. Please try again."
        }
    }
}
