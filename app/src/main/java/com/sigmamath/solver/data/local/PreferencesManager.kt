package com.sigmamath.solver.data.local

import android.content.Context
import android.content.SharedPreferences
import com.sigmamath.solver.data.engine.SmartMathEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PreferencesManager(
    context: Context
) {
    private val prefs: SharedPreferences = context.getSharedPreferences("sigmamath_prefs", Context.MODE_PRIVATE)

    private val _language = MutableStateFlow(prefs.getString(KEY_LANGUAGE, "en") ?: "en")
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
        val appLang = prefs.getString("app_language", prefs.getString(KEY_LANGUAGE, "en") ?: "en") ?: "en"
        val rawAngle = prefs.getString("math_angle_unit", "DEG") ?: "DEG"
        val angleUnit = if (rawAngle.equals("RAD", ignoreCase = true)) "RAD" else "DEG"
        val precision = prefs.getInt("math_decimal_precision", 4).let { if (it in setOf(2, 4, 6)) it else 4 }
        val rawFmt = prefs.getString("math_answer_format", "FRACTION") ?: "FRACTION"
        val answerFormat = if (rawFmt.equals("DECIMAL", ignoreCase = true)) "DECIMAL" else "FRACTION"
        val autoDeleteDays = prefs.getInt("auto_delete_history_days", 30).let { if (it in setOf(7, 15, 30, 90)) it else 30 }

        return UserPreferences(
            appLanguage = appLang,
            solutionLanguage = prefs.getString("solution_language", "auto") ?: "auto",
            isOfflineMode = true,
            isNotificationBarEnabled = prefs.getBoolean("is_notif_bar", true),
            appTheme = prefs.getString("app_theme", "cyber_neon") ?: "cyber_neon",
            themeMode = prefs.getString("theme_mode", "system") ?: "system",
            useDynamicColor = prefs.getBoolean("use_dynamic_color", false),
            hasAcceptedTermsAndPrivacy = prefs.getBoolean("terms_privacy_accepted", false),
            angleUnit = angleUnit,
            decimalPrecision = precision,
            answerFormat = answerFormat,
            autoDeleteHistoryEnabled = prefs.getBoolean("auto_delete_history_enabled", false),
            autoDeleteHistoryDays = autoDeleteDays
        )
    }

    @Synchronized
    fun getPreferences(): UserPreferences {
        return _userPreferences.value
    }

    @Synchronized
    fun updatePreferences(preferences: UserPreferences) {
        val offlinePrefs = preferences.copy(isOfflineMode = true)
        prefs.edit().apply {
            putString("app_language", offlinePrefs.appLanguage)
            putString("solution_language", offlinePrefs.solutionLanguage)
            putBoolean("is_offline_mode", true)
            putBoolean("is_notif_bar", offlinePrefs.isNotificationBarEnabled)
            putString("app_theme", offlinePrefs.appTheme)
            putString("theme_mode", offlinePrefs.themeMode)
            putBoolean("use_dynamic_color", offlinePrefs.useDynamicColor)
            putBoolean("terms_privacy_accepted", offlinePrefs.hasAcceptedTermsAndPrivacy)
            putString("math_angle_unit", offlinePrefs.angleUnit)
            putInt("math_decimal_precision", offlinePrefs.decimalPrecision)
            putString("math_answer_format", offlinePrefs.answerFormat)
            putBoolean("auto_delete_history_enabled", offlinePrefs.autoDeleteHistoryEnabled)
            putInt("auto_delete_history_days", offlinePrefs.autoDeleteHistoryDays)
        }.apply()
        _userPreferences.value = offlinePrefs
        _language.value = offlinePrefs.appLanguage
        syncMathEngineConfig(offlinePrefs)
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

    companion object {
        private const val KEY_LANGUAGE = "pref_language"
    }
}
