package com.sigmamath.solver.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = CyberCyan,
    onPrimary = Color(0xFF00141A),
    primaryContainer = Color(0xFF083344),
    onPrimaryContainer = Color(0xFFE0F7FA),
    secondary = CyberIndigo,
    onSecondary = Color(0xFF0F172A),
    secondaryContainer = SlateDarkSurfaceVariant,
    onSecondaryContainer = Color(0xFFE0E7FF),
    tertiary = CyberPurple,
    onTertiary = Color.Black,
    background = SlateDarkBackground,
    onBackground = SlateDarkTextPrimary,
    surface = SlateDarkSurface,
    onSurface = SlateDarkTextPrimary,
    surfaceVariant = SlateDarkSurfaceVariant,
    onSurfaceVariant = SlateDarkTextSecondary,
    outline = SlateDarkOutline,
    outlineVariant = SlateDarkOutlineVariant,
    error = CyberRose
)

private val AmoledColorScheme = darkColorScheme(
    primary = CyberCyan,
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF00242B),
    onPrimaryContainer = Color(0xFFE0F7FA),
    secondary = CyberIndigo,
    onSecondary = Color.Black,
    secondaryContainer = CyberSurfaceVariant,
    onSecondaryContainer = Color(0xFFE0E7FF),
    tertiary = CyberPurple,
    onTertiary = Color.Black,
    background = CyberBackground,
    onBackground = CyberTextPrimary,
    surface = CyberSurface,
    onSurface = CyberTextPrimary,
    surfaceVariant = CyberSurfaceVariant,
    onSurfaceVariant = CyberTextSecondary,
    outline = CyberOutline,
    outlineVariant = CyberOutlineVariant,
    error = CyberRose
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0284C7), // High-contrast vibrant cyan-blue for light mode
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF0369A1),
    secondary = Color(0xFF6366F1),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEEF2FF),
    onSecondaryContainer = Color(0xFF3730A3),
    tertiary = Color(0xFF9333EA),
    onTertiary = Color.White,
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFEF4444)
)

@Composable
fun MyApplicationTheme(
    themeMode: String = "dark",
    darkTheme: Boolean = when (themeMode) {
        "light" -> false
        "dark", "amoled" -> true
        else -> isSystemInDarkTheme()
    },
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val isAmoled = themeMode == "amoled"
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (isAmoled) {
                dynamicDarkColorScheme(context).copy(
                    background = Color(0xFF000000),
                    surface = Color(0xFF080808),
                    surfaceVariant = Color(0xFF121212),
                    surfaceContainerLowest = Color(0xFF000000),
                    surfaceContainerLow = Color(0xFF080808),
                    surfaceContainer = Color(0xFF0D0D0D),
                    surfaceContainerHigh = Color(0xFF141414),
                    surfaceContainerHighest = Color(0xFF1C1C1C)
                )
            } else if (darkTheme) {
                dynamicDarkColorScheme(context)
            } else {
                dynamicLightColorScheme(context)
            }
        }
        isAmoled -> AmoledColorScheme
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
