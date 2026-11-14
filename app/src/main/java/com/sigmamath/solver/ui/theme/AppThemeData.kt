package com.sigmamath.solver.ui.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

data class AppThemePalette(
    val id: String,
    val nameEn: String,
    val nameHi: String,
    val icon: String,
    val bgDark: Color,
    val bgSecondary: Color,
    val cardSurface: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val primaryAccent: Color,
    val primaryGlow: Color,
    val secondaryAccent: Color,
    val secondaryGlow: Color,
    val isOledPureBlack: Boolean = false,
    val previewColors: List<Color>
)

object AppThemePalettes {
    val CyberNeon = AppThemePalette(
        id = "cyber_neon",
        nameEn = "AMOLED Cyber (Pitch Black)",
        nameHi = "AMOLED साइबर (प्योर ब्लैक)",
        icon = "🖤",
        bgDark = Color(0xFF000000),
        bgSecondary = Color(0xFF080808),
        cardSurface = Color(0xFF121212),
        glassSurface = Color(0xDD121212),
        glassBorder = Color(0x3300F2FF),
        primaryAccent = Color(0xFF00F2FF),
        primaryGlow = Color(0x3300F2FF),
        secondaryAccent = Color(0xFF8B5CF6),
        secondaryGlow = Color(0x338B5CF6),
        isOledPureBlack = true,
        previewColors = listOf(Color(0xFF000000), Color(0xFF00F2FF), Color(0xFF8B5CF6))
    )

    val AmoledBlack = AppThemePalette(
        id = "amoled_black",
        nameEn = "AMOLED Pure Black",
        nameHi = "AMOLED प्योर ब्लैक (बैटरी सेवर)",
        icon = "🖤",
        bgDark = Color(0xFF000000),
        bgSecondary = Color(0xFF080808),
        cardSurface = Color(0xFF121212),
        glassSurface = Color(0xDD121212),
        glassBorder = Color(0x4000F2FF),
        primaryAccent = Color(0xFF00F2FF),
        primaryGlow = Color(0x2600F2FF),
        secondaryAccent = Color(0xFFA78BFA),
        secondaryGlow = Color(0x26A78BFA),
        isOledPureBlack = true,
        previewColors = listOf(Color(0xFF000000), Color(0xFF00F2FF), Color(0xFFA78BFA))
    )

    val CosmicViolet = AppThemePalette(
        id = "cosmic_violet",
        nameEn = "Cosmic Violet",
        nameHi = "कॉस्मिक वॉयलेट (नेबुला)",
        icon = "🌌",
        bgDark = Color(0xFF0D0714),
        bgSecondary = Color(0xFF160D22),
        cardSurface = Color(0xFF221435),
        glassSurface = Color(0xCC221435),
        glassBorder = Color(0x33E879F9),
        primaryAccent = Color(0xFFE879F9),
        primaryGlow = Color(0x33E879F9),
        secondaryAccent = Color(0xFFA855F7),
        secondaryGlow = Color(0x33A855F7),
        isOledPureBlack = false,
        previewColors = listOf(Color(0xFF0D0714), Color(0xFFE879F9), Color(0xFFA855F7))
    )

    val EmeraldMatrix = AppThemePalette(
        id = "emerald_matrix",
        nameEn = "Emerald Matrix",
        nameHi = "एमराल्ड मैट्रिक्स (ग्रीन)",
        icon = "🌿",
        bgDark = Color(0xFF04120A),
        bgSecondary = Color(0xFF091F12),
        cardSurface = Color(0xFF0F2C1B),
        glassSurface = Color(0xCC0F2C1B),
        glassBorder = Color(0x3310B981),
        primaryAccent = Color(0xFF10B981),
        primaryGlow = Color(0x3310B981),
        secondaryAccent = Color(0xFF34D399),
        secondaryGlow = Color(0x3334D399),
        isOledPureBlack = false,
        previewColors = listOf(Color(0xFF04120A), Color(0xFF10B981), Color(0xFF34D399))
    )

    val SunsetAmber = AppThemePalette(
        id = "sunset_amber",
        nameEn = "Sunset Amber",
        nameHi = "सनसेट एम्बर (गोल्डन)",
        icon = "🌅",
        bgDark = Color(0xFF140C07),
        bgSecondary = Color(0xFF21140C),
        cardSurface = Color(0xFF2F1D12),
        glassSurface = Color(0xCC2F1D12),
        glassBorder = Color(0x33F59E0B),
        primaryAccent = Color(0xFFF59E0B),
        primaryGlow = Color(0x33F59E0B),
        secondaryAccent = Color(0xFFFB923C),
        secondaryGlow = Color(0x33FB923C),
        isOledPureBlack = false,
        previewColors = listOf(Color(0xFF140C07), Color(0xFFF59E0B), Color(0xFFFB923C))
    )

    val OceanSapphire = AppThemePalette(
        id = "ocean_sapphire",
        nameEn = "Ocean Sapphire",
        nameHi = "ओशन सफायर (डीप ब्लू)",
        icon = "🌊",
        bgDark = Color(0xFF061224),
        bgSecondary = Color(0xFF0B1E38),
        cardSurface = Color(0xFF112B4F),
        glassSurface = Color(0xCC112B4F),
        glassBorder = Color(0x3338BDF8),
        primaryAccent = Color(0xFF38BDF8),
        primaryGlow = Color(0x3338BDF8),
        secondaryAccent = Color(0xFF818CF8),
        secondaryGlow = Color(0x33818CF8),
        isOledPureBlack = false,
        previewColors = listOf(Color(0xFF061224), Color(0xFF38BDF8), Color(0xFF818CF8))
    )

    val allThemes = listOf(
        CyberNeon,
        AmoledBlack,
        CosmicViolet,
        EmeraldMatrix,
        SunsetAmber,
        OceanSapphire
    )

    fun getById(id: String): AppThemePalette {
        return allThemes.find { it.id == id } ?: CyberNeon
    }
}

val LocalAppTheme = compositionLocalOf { AppThemePalettes.CyberNeon }
