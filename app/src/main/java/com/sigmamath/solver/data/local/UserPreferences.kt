package com.sigmamath.solver.data.local

/**
 * Type-safe user preferences data model
 */
data class UserPreferences(
    val appLanguage: String = "en",
    val solutionLanguage: String = "auto",
    val themeMode: String = "system", // "system", "light", "dark", "amoled"
    val useDynamicColor: Boolean = false,
    val hasAcceptedTermsAndPrivacy: Boolean = false,
    // Math Engine Preferences
    val angleUnit: String = "DEG", // "DEG" or "RAD"
    val decimalPrecision: Int = 4, // 2, 4, or 6
    val answerFormat: String = "FRACTION", // "FRACTION" or "DECIMAL"
    // Time-Based Auto-Delete History (Favorites are always preserved)
    val autoDeleteHistoryEnabled: Boolean = false,
    val autoDeleteHistoryDays: Int = 30, // 7, 15, 30, or 90
    // UX Complexity & Floating Hub Theme Preferences
    val isAdvancedMathMode: Boolean = false, // false = Simple Student Mode, true = Pro/College Mode
    val floatingHubTheme: String = "follow_app" // "follow_app" or "always_dark"
)
