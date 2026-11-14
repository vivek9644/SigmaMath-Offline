package com.sigmamath.solver.data.local

import android.content.Context
import android.content.SharedPreferences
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

    @Synchronized
    private fun loadPreferences(): UserPreferences {
        val appLang = prefs.getString("app_language", prefs.getString(KEY_LANGUAGE, "en") ?: "en") ?: "en"
        val prefsObj = UserPreferences(
            appLanguage = appLang,
            solutionLanguage = prefs.getString("solution_language", "auto") ?: "auto",
            isOfflineMode = true,
            isNotificationBarEnabled = prefs.getBoolean("is_notif_bar", true),
            appTheme = prefs.getString("app_theme", "cyber_neon") ?: "cyber_neon",
            themeMode = prefs.getString("theme_mode", "system") ?: "system",
            isHapticEnabled = prefs.getBoolean("haptics_enabled", true),
            hapticStrength = prefs.getString("haptic_strength", "medium") ?: "medium",
            hasAcceptedTermsAndPrivacy = prefs.getBoolean("terms_privacy_accepted", false)
        )
        com.sigmamath.solver.core.util.AppHaptics.isEnabled = prefsObj.isHapticEnabled
        com.sigmamath.solver.core.util.AppHaptics.strength = prefsObj.hapticStrength
        return prefsObj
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
            putBoolean("haptics_enabled", offlinePrefs.isHapticEnabled)
            putString("haptic_strength", offlinePrefs.hapticStrength)
            putBoolean("terms_privacy_accepted", offlinePrefs.hasAcceptedTermsAndPrivacy)
        }.apply()
        _userPreferences.value = offlinePrefs
        _language.value = offlinePrefs.appLanguage
        com.sigmamath.solver.core.util.AppHaptics.isEnabled = offlinePrefs.isHapticEnabled
        com.sigmamath.solver.core.util.AppHaptics.strength = offlinePrefs.hapticStrength
    }

    @Synchronized
    fun setTermsAndPrivacyAccepted(accepted: Boolean) {
        prefs.edit().putBoolean("terms_privacy_accepted", accepted).apply()
        _userPreferences.value = _userPreferences.value.copy(hasAcceptedTermsAndPrivacy = accepted)
    }

    @Synchronized
    fun setThemeMode(mode: String) {
        val validMode = when (mode) {
            "dark", "light" -> mode
            else -> "system"
        }
        prefs.edit().putString("theme_mode", validMode).apply()
        _userPreferences.value = _userPreferences.value.copy(themeMode = validMode)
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
    fun getOrCreateInstallationId(): String {
        var installId = prefs.getString(KEY_INSTALLATION_ID, null)
        if (installId.isNullOrBlank()) {
            installId = "inst_" + java.util.UUID.randomUUID().toString().replace("-", "")
            prefs.edit().putString(KEY_INSTALLATION_ID, installId).apply()
        }
        return installId
    }

    fun getInstallationId(): String = getOrCreateInstallationId()

    companion object {
        private const val KEY_LANGUAGE = "pref_language"
        private const val KEY_INSTALLATION_ID = "pref_installation_id"
    }
}
