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
    val themeMode: String = "system", // "system", "light", "dark"
    val isHapticEnabled: Boolean = true,
    val hapticStrength: String = "medium",
    val hasAcceptedTermsAndPrivacy: Boolean = false
)
