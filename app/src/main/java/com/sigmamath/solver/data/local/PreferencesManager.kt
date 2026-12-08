package com.sigmamath.solver.data.local

import android.content.Context
import android.content.SharedPreferences
import com.sigmamath.solver.data.engine.SmartMathEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class PreferencesManager(
    context: Context
) {
    private val prefs: SharedPreferences = context.getSharedPreferences("sigmamath_prefs", Context.MODE_PRIVATE)

    private fun resolveInitialLanguage(): String {
        val saved = prefs.getString("app_language", null) ?: prefs.getString(KEY_LANGUAGE, null)
        if (!saved.isNullOrBlank()) return saved
        return if (Locale.getDefault().language.equals("hi", ignoreCase = true)) "hi" else "en"
    }

    private val _language = MutableStateFlow(resolveInitialLanguage())
    val language: StateFlow<String> = _language.asStateFlow()

    private val _userPreferences = MutableStateFlow(loadPreferences())
    val userPreferences: StateFlow<UserPreferences> = _userPreferences.asStateFlow()

    init {
        syncMathEngineConfig(_userPreferences.value)
    }

    private fun syncMathEngineConfig(p: UserPreferences) {
        SmartMathEngine.updateConfig(
            angleUnit = p.angleUnit,
            decimalPrecision = p.decimalPrecision,
            answerFormat = p.answerFormat
        )
    }

    @Synchronized
    private fun loadPreferences(): UserPreferences {
        val appLang = resolveInitialLanguage()
        val rawAngle = prefs.getString("math_angle_unit", "DEG") ?: "DEG"
        val angleUnit = if (rawAngle.equals("RAD", ignoreCase = true)) "RAD" else "DEG"
        val precision = prefs.getInt("math_decimal_precision", 4).let { if (it in setOf(2, 4, 6)) it else 4 }
        val rawFmt = prefs.getString("math_answer_format", "FRACTION") ?: "FRACTION"
        val answerFormat = if (rawFmt.equals("DECIMAL", ignoreCase = true)) "DECIMAL" else "FRACTION"
        val autoDeleteDays = prefs.getInt("auto_delete_history_days", 30).let { if (it in setOf(7, 15, 30, 90)) it else 30 }

        return UserPreferences(
            appLanguage = appLang,
            solutionLanguage = prefs.getString("solution_language", "auto") ?: "auto",
            themeMode = prefs.getString("theme_mode", "system") ?: "system",
            useDynamicColor = prefs.getBoolean("use_dynamic_color", false),
            hasAcceptedTermsAndPrivacy = prefs.getBoolean("terms_privacy_accepted", false),
            angleUnit = angleUnit,
            decimalPrecision = precision,
            answerFormat = answerFormat,
            autoDeleteHistoryEnabled = prefs.getBoolean("auto_delete_history_enabled", false),
            autoDeleteHistoryDays = autoDeleteDays,
            isAdvancedMathMode = prefs.getBoolean("is_advanced_math_mode", false),
            floatingHubTheme = prefs.getString("floating_hub_theme", "follow_app")
                ?.let { if (it == "always_dark") "always_dark" else "follow_app" } ?: "follow_app"
        )
    }

    @Synchronized
    fun getPreferences(): UserPreferences {
        return _userPreferences.value
    }

    @Synchronized
    fun updatePreferences(preferences: UserPreferences) {
        prefs.edit().apply {
            putString("app_language", preferences.appLanguage)
            putString("solution_language", preferences.solutionLanguage)
            putString("theme_mode", preferences.themeMode)
            putBoolean("use_dynamic_color", preferences.useDynamicColor)
            putBoolean("terms_privacy_accepted", preferences.hasAcceptedTermsAndPrivacy)
            putString("math_angle_unit", preferences.angleUnit)
            putInt("math_decimal_precision", preferences.decimalPrecision)
            putString("math_answer_format", preferences.answerFormat)
            putBoolean("auto_delete_history_enabled", preferences.autoDeleteHistoryEnabled)
            putInt("auto_delete_history_days", preferences.autoDeleteHistoryDays)
            putBoolean("is_advanced_math_mode", preferences.isAdvancedMathMode)
            putString("floating_hub_theme", preferences.floatingHubTheme)
        }.apply()
        _userPreferences.value = preferences
        _language.value = preferences.appLanguage
        syncMathEngineConfig(preferences)
    }

    @Synchronized
    fun setTermsAndPrivacyAccepted(accepted: Boolean) {
        prefs.edit().putBoolean("terms_privacy_accepted", accepted).apply()
        _userPreferences.value = _userPreferences.value.copy(hasAcceptedTermsAndPrivacy = accepted)
    }

    @Synchronized
    fun setThemeMode(mode: String) {
        val validMode = when (mode) {
            "dark", "light", "amoled" -> mode
            else -> "system"
        }
        prefs.edit().putString("theme_mode", validMode).apply()
        _userPreferences.value = _userPreferences.value.copy(themeMode = validMode)
    }

    @Synchronized
    fun setDynamicColor(enabled: Boolean) {
        prefs.edit().putBoolean("use_dynamic_color", enabled).apply()
        _userPreferences.value = _userPreferences.value.copy(useDynamicColor = enabled)
    }

    @Synchronized
    fun setAngleUnit(unit: String) {
        val valid = if (unit.equals("RAD", ignoreCase = true)) "RAD" else "DEG"
        prefs.edit().putString("math_angle_unit", valid).apply()
        val updated = _userPreferences.value.copy(angleUnit = valid)
        _userPreferences.value = updated
        syncMathEngineConfig(updated)
    }

    @Synchronized
    fun setDecimalPrecision(digits: Int) {
        val valid = if (digits in setOf(2, 4, 6)) digits else 4
        prefs.edit().putInt("math_decimal_precision", valid).apply()
        val updated = _userPreferences.value.copy(decimalPrecision = valid)
        _userPreferences.value = updated
        syncMathEngineConfig(updated)
    }

    @Synchronized
    fun setAnswerFormat(format: String) {
        val valid = if (format.equals("DECIMAL", ignoreCase = true)) "DECIMAL" else "FRACTION"
        prefs.edit().putString("math_answer_format", valid).apply()
        val updated = _userPreferences.value.copy(answerFormat = valid)
        _userPreferences.value = updated
        syncMathEngineConfig(updated)
    }

    @Synchronized
    fun setAutoDeleteHistory(enabled: Boolean, days: Int = _userPreferences.value.autoDeleteHistoryDays) {
        val validDays = if (days in setOf(7, 15, 30, 90)) days else 30
        prefs.edit()
            .putBoolean("auto_delete_history_enabled", enabled)
            .putInt("auto_delete_history_days", validDays)
            .apply()
        _userPreferences.value = _userPreferences.value.copy(
            autoDeleteHistoryEnabled = enabled,
            autoDeleteHistoryDays = validDays
        )
    }

    @Synchronized
    fun setLanguage(lang: String) {
        prefs.edit().putString(KEY_LANGUAGE, lang).putString("app_language", lang).apply()
        _language.value = lang
        _userPreferences.value = _userPreferences.value.copy(
            appLanguage = lang
        )
    }

    @Synchronized
    fun setSolutionLanguage(lang: String) {
        prefs.edit().putString("solution_language", lang).apply()
        _userPreferences.value = _userPreferences.value.copy(
            solutionLanguage = lang
        )
    }

    @Synchronized
    fun setAdvancedMathMode(enabled: Boolean) {
        prefs.edit().putBoolean("is_advanced_math_mode", enabled).apply()
        _userPreferences.value = _userPreferences.value.copy(isAdvancedMathMode = enabled)
    }

    @Synchronized
    fun setFloatingHubTheme(theme: String) {
        val valid = if (theme == "always_dark") "always_dark" else "follow_app"
        prefs.edit().putString("floating_hub_theme", valid).apply()
        _userPreferences.value = _userPreferences.value.copy(floatingHubTheme = valid)
    }

    companion object {
        private const val KEY_LANGUAGE = "pref_language"
    }
}
