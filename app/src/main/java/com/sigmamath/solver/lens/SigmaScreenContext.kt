package com.sigmamath.solver.lens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.ui.theme.OverlayEmerald
import com.sigmamath.solver.ui.theme.OverlayIndigo
import com.sigmamath.solver.ui.theme.OverlayRosePink
import com.sigmamath.solver.ui.theme.OverlaySky

/**
 * Contextual classification of content detected on user's current screen.
 */
enum class ContextType {
    MATH_EQUATION,
    TEXT_SNIPPET,
    GENERAL_EMPTY
}

/**
 * Action available inside the Sigma Floating Mini Launcher & Result Surfaces.
 */
enum class SigmaActionId {
    SOLVE_MATH,
    GRAPH_2D,
    OCR_SCAN,
    AREA_SNIP,
    VOICE_INPUT,
    COPY_TEXT,
    OPEN_FULL_APP
}

data class SigmaActionItem(
    val id: SigmaActionId,
    val titleHi: String,
    val titleEn: String,
    val subtitleHi: String,
    val subtitleEn: String,
    val icon: ImageVector,
    val accentColor: Color,
    val isPrimary: Boolean = false
)

data class SigmaScreenContext(
    val rawText: String,
    val contextType: ContextType,
    val previewSnippet: String,
    val isMath: Boolean,
    val sourcePackage: String?,
    val suggestedActions: List<SigmaActionItem>
)

object ContextAnalyzer {

    fun analyze(text: String?, sourcePackage: String? = null): SigmaScreenContext {
        val trimmed = text?.trim().orEmpty()

        if (trimmed.isBlank()) {
            return SigmaScreenContext(
                rawText = "",
                contextType = ContextType.GENERAL_EMPTY,
                previewSnippet = "स्क्रीन पर कोई सक्रिय टेक्स्ट नहीं मिला",
                isMath = false,
                sourcePackage = sourcePackage,
                suggestedActions = getDefaultActions()
            )
        }

        // 1. Math Equation check
        val isMath = isMathContent(trimmed)
        if (isMath) {
            val preview = if (trimmed.length > 60) trimmed.take(57) + "..." else trimmed
            return SigmaScreenContext(
                rawText = trimmed,
                contextType = ContextType.MATH_EQUATION,
                previewSnippet = preview,
                isMath = true,
                sourcePackage = sourcePackage,
                suggestedActions = listOf(
                    SigmaActionItem(
                        id = SigmaActionId.SOLVE_MATH,
                        titleHi = "समीकरण हल करें",
                        titleEn = "Solve Math",
                        subtitleHi = "तुरंत चरणबद्ध हल",
                        subtitleEn = "Instant step-by-step",
                        icon = Icons.Default.Calculate,
                        accentColor = OverlayIndigo,
                        isPrimary = true
                    ),
                    SigmaActionItem(
                        id = SigmaActionId.GRAPH_2D,
                        titleHi = "2D ग्राफ देखें",
                        titleEn = "2D Graph",
                        subtitleHi = "कर्व और रूट्स",
                        subtitleEn = "Interactive curve",
                        icon = Icons.AutoMirrored.Filled.ShowChart,
                        accentColor = OverlaySky,
                        isPrimary = false
                    ),
                    SigmaActionItem(
                        id = SigmaActionId.AREA_SNIP,
                        titleHi = "एरिया स्निप (OCR)",
                        titleEn = "Area Snip",
                        subtitleHi = "बॉक्स से चुनें",
                        subtitleEn = "Crop equation area",
                        icon = Icons.Default.Crop,
                        accentColor = OverlayRosePink,
                        isPrimary = false
                    ),
                    SigmaActionItem(
                        id = SigmaActionId.COPY_TEXT,
                        titleHi = "1-टैप कॉपी",
                        titleEn = "1-Tap Copy",
                        subtitleHi = "उत्तर क्लिपबोर्ड में कॉपी करें",
                        subtitleEn = "Copy answer to clipboard",
                        icon = Icons.Default.ContentCopy,
                        accentColor = OverlayEmerald,
                        isPrimary = false
                    )
                )
            )
        }

        // 2. Non-math text snippet on screen — prioritize offline Area Snip & OCR to capture equations
        val preview = if (trimmed.length > 70) trimmed.take(67) + "..." else trimmed
        return SigmaScreenContext(
            rawText = trimmed,
            contextType = ContextType.TEXT_SNIPPET,
            previewSnippet = preview,
            isMath = false,
            sourcePackage = sourcePackage,
            suggestedActions = listOf(
                SigmaActionItem(
                    id = SigmaActionId.AREA_SNIP,
                    titleHi = "एरिया स्निप (OCR)",
                    titleEn = "Area Snip",
                    subtitleHi = "समीकरण बॉक्स से चुनें",
                    subtitleEn = "Crop math area offline",
                    icon = Icons.Default.Crop,
                    accentColor = OverlayRosePink,
                    isPrimary = true
                ),
                SigmaActionItem(
                    id = SigmaActionId.OCR_SCAN,
                    titleHi = "स्क्रीन स्कैन (OCR)",
                    titleEn = "Screen Scan",
                    subtitleHi = "स्क्रीन से गणित खोजें",
                    subtitleEn = "Extract math on-device",
                    icon = Icons.Default.TrackChanges,
                    accentColor = OverlaySky,
                    isPrimary = false
                ),
                SigmaActionItem(
                    id = SigmaActionId.SOLVE_MATH,
                    titleHi = "समीकरण जांचें",
                    titleEn = "Evaluate Text",
                    subtitleHi = "ऑफ़लाइन सॉल्वर में खोलें",
                    subtitleEn = "Open in offline solver",
                    icon = Icons.Default.Calculate,
                    accentColor = OverlayIndigo,
                    isPrimary = false
                ),
                SigmaActionItem(
                    id = SigmaActionId.COPY_TEXT,
                    titleHi = "टेक्स्ट कॉपी",
                    titleEn = "Copy Text",
                    subtitleHi = "क्लिपबोर्ड में सहेजें",
                    subtitleEn = "Copy to clipboard",
                    icon = Icons.Default.ContentCopy,
                    accentColor = OverlayEmerald,
                    isPrimary = false
                )
            )
        )
    }

    private fun isMathContent(text: String): Boolean {
        val normalized = EquationNormalizer.normalize(text)
        if (normalized.isNotBlank() && SmartMathEngine.canSolve(normalized)) return true
        if (EquationNormalizer.isLikelyMathExpression(text)) return true

        val mathChars = "+*×÷=^√π%±≈≠≤≥∑∫"
        val countMath = text.count { mathChars.contains(it) }
        val hasDigits = text.any { it.isDigit() || it in '\u0966'..'\u096F' }
        val hasEquals = text.contains("=") || text.contains("<") || text.contains(">")

        if (hasDigits && (countMath >= 2 || (hasEquals && countMath >= 1))) {
            return true
        }

        val lower = text.lowercase()
        val strictFunctionKeywords = listOf("d/dx", "sin(", "cos(", "tan(", "log(", "ln(", "sqrt(", "det(", "inv(", "lim ")
        return strictFunctionKeywords.any { lower.contains(it) }
    }

    fun getDefaultActions(): List<SigmaActionItem> {
        return listOf(
            SigmaActionItem(
                id = SigmaActionId.OCR_SCAN,
                titleHi = "स्क्रीन स्कैन (OCR)",
                titleEn = "Screen Scan",
                subtitleHi = "पूरा स्क्रीन पढ़ें",
                subtitleEn = "Extract text & math",
                icon = Icons.Default.TrackChanges,
                accentColor = OverlaySky,
                isPrimary = true
            ),
            SigmaActionItem(
                id = SigmaActionId.AREA_SNIP,
                titleHi = "एरिया स्निप",
                titleEn = "Area Snip",
                subtitleHi = "बॉक्स बनाकर चुनें",
                subtitleEn = "Crop rectangular area",
                icon = Icons.Default.Crop,
                accentColor = OverlayRosePink,
                isPrimary = false
            ),
            SigmaActionItem(
                id = SigmaActionId.SOLVE_MATH,
                titleHi = "मैथ सॉल्वर",
                titleEn = "Math Solver",
                subtitleHi = "समीकरण इनपुट",
                subtitleEn = "Solve custom equation",
                icon = Icons.Default.Calculate,
                accentColor = OverlayIndigo,
                isPrimary = false
            ),
            SigmaActionItem(
                id = SigmaActionId.VOICE_INPUT,
                titleHi = "वॉयस इनपुट",
                titleEn = "Voice Input",
                subtitleHi = "बोलकर सवाल पूछें",
                subtitleEn = "Speak math problem",
                icon = Icons.Default.Mic,
                accentColor = OverlayEmerald,
                isPrimary = false
            )
        )
    }
}
