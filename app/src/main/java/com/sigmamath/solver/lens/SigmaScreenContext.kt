package com.sigmamath.solver.lens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.sigmamath.solver.data.engine.SmartMathEngine
import java.util.regex.Pattern

/**
 * Contextual classification of content detected on user's current screen.
 */
enum class ContextType {
    MATH_EQUATION,
    TEXT_ARTICLE,
    CODE_SNIPPET,
    URL_LINK,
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
    AUTO_FILL,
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

    private val URL_PATTERN = Pattern.compile("""https?://[^\s]+|www\.[^\s]+""")
    private val CODE_PATTERN = Pattern.compile("""(val |var |def |function|class |import |const |let |return |public |private )""")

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
                        subtitleEn = "Instant KaTeX steps",
                        icon = Icons.Default.Calculate,
                        accentColor = Color(0xFF6366F1),
                        isPrimary = true
                    ),
                    SigmaActionItem(
                        id = SigmaActionId.GRAPH_2D,
                        titleHi = "2D ग्राफ देखें",
                        titleEn = "2D Graph",
                        subtitleHi = "कर्व और रूट्स",
                        subtitleEn = "Interactive curve",
                        icon = Icons.Default.ShowChart,
                        accentColor = Color(0xFF38BDF8),
                        isPrimary = false
                    ),
                    SigmaActionItem(
                        id = SigmaActionId.AREA_SNIP,
                        titleHi = "एरिया स्निप (OCR)",
                        titleEn = "Area Snip",
                        subtitleHi = "बॉक्स से चुनें",
                        subtitleEn = "Crop equation area",
                        icon = Icons.Default.Crop,
                        accentColor = Color(0xFFF472B6),
                        isPrimary = false
                    ),
                    SigmaActionItem(
                        id = SigmaActionId.AUTO_FILL,
                        titleHi = "ऑटो-भरें / कॉपी",
                        titleEn = "Auto-Fill & Copy",
                        subtitleHi = "सीधे इनपुट में डालें",
                        subtitleEn = "Insert into input",
                        icon = Icons.Default.ElectricBolt,
                        accentColor = Color(0xFF10B981),
                        isPrimary = false
                    )
                )
            )
        }

        // 2. URL Link check
        if (URL_PATTERN.matcher(trimmed).find()) {
            return SigmaScreenContext(
                rawText = trimmed,
                contextType = ContextType.URL_LINK,
                previewSnippet = trimmed.take(50),
                isMath = false,
                sourcePackage = sourcePackage,
                suggestedActions = listOf(
                    SigmaActionItem(
                        id = SigmaActionId.COPY_TEXT,
                        titleHi = "लिंक कॉपी",
                        titleEn = "Copy Link",
                        subtitleHi = "क्लिपबोर्ड में सेव",
                        subtitleEn = "To clipboard",
                        icon = Icons.Default.ContentCopy,
                        accentColor = Color(0xFF10B981),
                        isPrimary = true
                    ),
                    SigmaActionItem(
                        id = SigmaActionId.OCR_SCAN,
                        titleHi = "स्क्रीन स्कैन (OCR)",
                        titleEn = "Screen Scan",
                        subtitleHi = "गणित खोजें",
                        subtitleEn = "Scan screen for math",
                        icon = Icons.Default.TrackChanges,
                        accentColor = Color(0xFF38BDF8),
                        isPrimary = false
                    ),
                    SigmaActionItem(
                        id = SigmaActionId.OPEN_FULL_APP,
                        titleHi = "मुख्य ऐप खोलें",
                        titleEn = "Open Full App",
                        subtitleHi = "SigmaMath Offline",
                        subtitleEn = "SigmaMath Offline",
                        icon = Icons.Default.OpenInFull,
                        accentColor = Color(0xFF6366F1),
                        isPrimary = false
                    )
                )
            )
        }

        // 3. Text Article / Paragraph
        val preview = if (trimmed.length > 70) trimmed.take(67) + "..." else trimmed
        return SigmaScreenContext(
            rawText = trimmed,
            contextType = ContextType.TEXT_ARTICLE,
            previewSnippet = preview,
            isMath = false,
            sourcePackage = sourcePackage,
            suggestedActions = listOf(
                SigmaActionItem(
                    id = SigmaActionId.SOLVE_MATH,
                    titleHi = "गणित हल करें",
                    titleEn = "Solve Extracted Math",
                    subtitleHi = "समीकरण जांचें",
                    subtitleEn = "Evaluate offline",
                    icon = Icons.Default.Calculate,
                    accentColor = Color(0xFF6366F1),
                    isPrimary = true
                ),
                SigmaActionItem(
                    id = SigmaActionId.OCR_SCAN,
                    titleHi = "स्क्रीन स्कैन (OCR)",
                    titleEn = "Screen Scan",
                    subtitleHi = "पूरा स्क्रीन पढ़ें",
                    subtitleEn = "Extract text & math",
                    icon = Icons.Default.TrackChanges,
                    accentColor = Color(0xFF38BDF8),
                    isPrimary = false
                ),
                SigmaActionItem(
                    id = SigmaActionId.AREA_SNIP,
                    titleHi = "एरिया स्निप",
                    titleEn = "Area Snip",
                    subtitleHi = "बॉक्स बनाकर चुनें",
                    subtitleEn = "Crop rectangular area",
                    icon = Icons.Default.Crop,
                    accentColor = Color(0xFFF472B6),
                    isPrimary = false
                ),
                SigmaActionItem(
                    id = SigmaActionId.COPY_TEXT,
                    titleHi = "टेक्स्ट कॉपी",
                    titleEn = "Copy Text",
                    subtitleHi = "क्लिपबोर्ड में सेव",
                    subtitleEn = "Copy to clipboard",
                    icon = Icons.Default.ContentCopy,
                    accentColor = Color(0xFF10B981),
                    isPrimary = false
                )
            )
        )
    }

    private fun isMathContent(text: String): Boolean {
        if (SmartMathEngine.canSolve(text)) return true

        // Regex heuristics
        val mathChars = "+-*/=^√π%±≈≠≤≥∑∫()[]"
        val countMath = text.count { mathChars.contains(it) }
        val hasDigits = text.any { it.isDigit() }
        val hasEquals = text.contains("=") || text.contains("<") || text.contains(">")

        if (hasDigits && (countMath >= 2 || (hasEquals && countMath >= 1))) {
            return true
        }

        val lower = text.lowercase()
        val mathKeywords = listOf("solve", "evaluate", "equation", "find x", "find y", "integral", "derivative", "d/dx", "sin(", "cos(", "tan(", "log(", "sqrt(")
        return mathKeywords.any { lower.contains(it) }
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
                accentColor = Color(0xFF38BDF8),
                isPrimary = true
            ),
            SigmaActionItem(
                id = SigmaActionId.AREA_SNIP,
                titleHi = "एरिया स्निप",
                titleEn = "Area Snip",
                subtitleHi = "बॉक्स बनाकर चुनें",
                subtitleEn = "Crop rectangular area",
                icon = Icons.Default.Crop,
                accentColor = Color(0xFFF472B6),
                isPrimary = false
            ),
            SigmaActionItem(
                id = SigmaActionId.SOLVE_MATH,
                titleHi = "मैथ सॉल्वर",
                titleEn = "Math Solver",
                subtitleHi = "समीकरण इनपुट",
                subtitleEn = "Solve custom equation",
                icon = Icons.Default.Calculate,
                accentColor = Color(0xFF6366F1),
                isPrimary = false
            ),
            SigmaActionItem(
                id = SigmaActionId.VOICE_INPUT,
                titleHi = "वॉयस इनपुट",
                titleEn = "Voice Input",
                subtitleHi = "बोलकर सवाल पूछें",
                subtitleEn = "Speak math problem",
                icon = Icons.Default.Mic,
                accentColor = Color(0xFF10B981),
                isPrimary = false
            )
        )
    }
}
