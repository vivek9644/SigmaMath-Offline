package com.sigmamath.solver.core.util

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log

object Logger {
    private const val DEFAULT_TAG = "SigmaMath"
    private var isInitialized = false
    @Volatile
    private var isDebuggableBuild = false

    private val API_KEY_REGEX = Regex("AIza[0-9A-Za-z\\-_]{35}")
    private val EMAIL_REGEX = Regex("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}")
    private val BEARER_REGEX = Regex("Bearer\\s+[A-Za-z0-9\\-._~+/]+=*")

    fun sanitize(message: String): String {
        return message
            .replace(API_KEY_REGEX, "AIzaSy...[REDACTED]")
            .replace(BEARER_REGEX, "Bearer [REDACTED_JWT]")
            .replace(EMAIL_REGEX, "[EMAIL_REDACTED]")
    }

    fun init(context: Context) {
        isInitialized = true
        isDebuggableBuild = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (isDebuggableBuild) {
            d("Logger initialized for ${context.packageName}")
        }
    }

    fun d(message: String, tag: String = DEFAULT_TAG) {
        if (!isDebuggableBuild) return
        val cleanMsg = sanitize(message)
        val result = runCatching { Log.d(tag, cleanMsg) }
        if (result.isFailure) println("DEBUG [$tag]: $cleanMsg")
    }

    fun i(message: String, tag: String = DEFAULT_TAG) {
        if (!isDebuggableBuild) return
        val cleanMsg = sanitize(message)
        val result = runCatching { Log.i(tag, cleanMsg) }
        if (result.isFailure) println("INFO [$tag]: $cleanMsg")
    }

    fun w(message: String, tag: String = DEFAULT_TAG) {
        if (!isDebuggableBuild) return
        val cleanMsg = sanitize(message)
        val result = runCatching { Log.w(tag, cleanMsg) }
        if (result.isFailure) println("WARN [$tag]: $cleanMsg")
    }

    fun e(message: String, throwable: Throwable? = null, tag: String = DEFAULT_TAG) {
        if (!isDebuggableBuild) return
        val cleanMsg = sanitize(message)
        val cleanThrowableMsg = throwable?.message?.let { sanitize(it) }
        val result = runCatching {
            if (throwable != null) {
                Log.e(tag, cleanMsg, throwable)
            } else {
                Log.e(tag, cleanMsg)
            }
        }
        if (result.isFailure) {
            println("ERROR [$tag]: $cleanMsg ${cleanThrowableMsg ?: ""}")
        }
    }
}
