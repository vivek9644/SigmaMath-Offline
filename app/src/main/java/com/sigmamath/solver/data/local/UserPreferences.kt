package com.sigmamath.solver.data.local

/**
 * Type-safe user preferences data model
 */
data class UserPreferences(
    val appLanguage: String = "en",
    val solutionLanguage: String = "auto",
    val isOfflineMode: Boolean = true,
    val isNotificationBarEnabled: Boolean = true,
    val appTheme: String = "cyber_neon",
    val themeMode: String = "system", // "system", "light", "dark", "amoled"
    val useDynamicColor: Boolean = false,
    val hasAcceptedTermsAndPrivacy: Boolean = false,
    // Math Engine Preferences
    val angleUnit: String = "DEG", // "DEG" or "RAD"
    val decimalPrecision: Int = 4, // 2, 4, or 6
    val answerFormat: String = "FRACTION", // "FRACTION" or "DECIMAL"
    // Time-Based Auto-Delete History (Favorites are always preserved)
    val autoDeleteHistoryEnabled: Boolean = false,
    val autoDeleteHistoryDays: Int = 30 // 7, 15, 30, or 90
)
