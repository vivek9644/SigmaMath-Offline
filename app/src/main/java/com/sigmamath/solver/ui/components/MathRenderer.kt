package com.sigmamath.solver.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Universal text sanitizer for math explanations, steps, labels, and guides.
 * - Converts escaped newlines (\n, \r\n, \r) into authentic line breaks.
 * - Removes double-escaped JSON string artifacts (\\n, \\r, \\t).
 * - Fixes corrupted apostrophe-escaped newlines ("’n", "'n") that appear due to encoding/keyboard errors.
 * - Cleans unescaped quotation backslashes (\', \").
 * - Trims extraneous whitespace while preserving intentional multiline formatting.
 */
fun sanitizeDisplayText(input: String?): String {
    if (input.isNullOrBlank()) return ""
    var str = input
    // If a raw JSON string was mistakenly passed to UI, extract the true answer
    if ((str.trim().startsWith("{") || str.contains("\"originalEquation\"")) && str.contains("\"finalAnswer\"")) {
        val ansMatch = Regex("\"finalAnswer\"\\s*:\\s*\"([^\"]+)\"").find(str)
        if (ansMatch != null) {
            str = ansMatch.groupValues[1]
        }
    }
    return str
        .replace("\r\n", "\n")
        .replace("\r", "\n")
        .replace("\\n", "\n")
        .replace("\\r", "")
        .replace("\\t", "    ")
        .replace(Regex("""(?<=[.:;?!।,\s])['’]n(?=[\S])"""), "\n")
        .replace(Regex("""^['’]n(?=[\S])"""), "\n")
        .replace("\\'", "'")
        .replace("\\\"", "\"")
        .trimEnd()
}

/**
 * Universal text formatter for plain-text export (PDFs, WhatsApp share cards, Clipboard)
 * and plain-text card views. Transforms LaTeX macros (\frac, \sqrt, \int, \cdot, etc.)
 * into clean, human-readable Unicode mathematical expressions.
 */
fun formatMathForPlainText(input: String?): String {
    if (input.isNullOrBlank()) return ""
    var str = sanitizeDisplayText(input)

    // Remove raw JSON wrapper string if mistakenly present
    if ((str.trim().startsWith("{") || str.contains("\"originalEquation\"")) && str.contains("\"finalAnswer\"")) {
        val ansMatch = Regex("\"finalAnswer\"\\s*:\\s*\"([^\"]+)\"").find(str)
        if (ansMatch != null) {
            str = ansMatch.groupValues[1]
        }
    }

    // 1. Fractions \frac{num}{den} -> (num)/(den) or num/den
    var maxIter = 5
    while (str.contains("\\frac") && maxIter > 0) {
        val newStr = str.replace(Regex("""\\frac\{([^{}]+)\}\{([^{}]+)\}""")) { match ->
            val num = match.groupValues[1].trim()
            val den = match.groupValues[2].trim()
            if (num == "d" && den == "dx") "d/dx"
            else if (num.length <= 6 && den.length <= 6 && !num.contains(' ') && !den.contains(' ')) "($num)/($den)"
            else "($num) / ($den)"
        }
        if (newStr == str) break
        str = newStr
        maxIter--
    }

    // 2. Radicals \sqrt{inner} -> √(inner)
    str = str.replace(Regex("""\\sqrt\{([^{}]+)\}""")) { match ->
        "√(${match.groupValues[1].trim()})"
    }.replace("\\sqrt", "√")

    // 3. Operators & Symbols
    str = str.replace("\\int", "∫ ")
        .replace("\\sum", "∑ ")
        .replace("\\prod", "∏ ")
        .replace("\\lim", "lim ")
        .replace("\\partial", "∂")
        .replace("\\infty", "∞")
        .replace("\\cdot", " · ")
        .replace("\\times", " × ")
        .replace("\\div", " ÷ ")
        .replace("\\pm", " ± ")
        .replace("\\mp", " ∓ ")
        .replace("\\degree", "°")
        .replace("^\\circ", "°")
        .replace("\\approx", " ≈ ")
        .replace("\\le", " ≤ ")
        .replace("\\ge", " ≥ ")
        .replace("\\ne", " ≠ ")
        .replace("\\quad", " ")
        .replace("\\qquad", "    ")
        .replace("\\\\", "\n")

    // 4. Greek Letters
    str = str.replace("\\pi", "π")
        .replace("\\theta", "θ")
        .replace("\\alpha", "α")
        .replace("\\beta", "β")
        .replace("\\gamma", "γ")
        .replace("\\delta", "δ")
        .replace("\\Delta", "Δ")
        .replace("\\lambda", "λ")
        .replace("\\mu", "μ")
        .replace("\\sigma", "σ")

    // 5. Superscripts: x^2 -> x², x^3 -> x³, x^(n+1) -> xⁿ⁺¹
    str = str.replace(Regex("""\^(\d+|\w+|\([^\)]+\))""")) { match ->
        val power = match.groupValues[1].removePrefix("(").removeSuffix(")")
        power.map { c ->
            when (c) {
                '0' -> '⁰'; '1' -> '¹'; '2' -> '²'; '3' -> '³'; '4' -> '⁴'
                '5' -> '⁵'; '6' -> '⁶'; '7' -> '⁷'; '8' -> '⁸'; '9' -> '⁹'
                '+' -> '⁺'; '-' -> '⁻'; '=' -> '⁼'; '(' -> '⁽'; ')' -> '⁾'
                'n' -> 'ⁿ'; 'x' -> 'ˣ'; 'y' -> 'ʸ'
                else -> c
            }
        }.joinToString("")
    }

    // 6. Subscripts: x_1 -> x₁
    str = str.replace(Regex("""_(\d+|\w+|\([^\)]+\))""")) { match ->
        val sub = match.groupValues[1].removePrefix("(").removeSuffix(")")
        sub.map { c ->
            when (c) {
                '0' -> '₀'; '1' -> '₁'; '2' -> '₂'; '3' -> '₃'; '4' -> '₄'
                '5' -> '₅'; '6' -> '₆'; '7' -> '₇'; '8' -> '⁸'; '9' -> '₉'
                '+' -> '₊'; '-' -> '₋'; '=' -> '₌'; '(' -> '₍'; ')' -> '₎'
                'a' -> 'ₐ'; 'e' -> 'ₑ'; 'i' -> 'ᵢ'; 'j' -> 'ⱼ'; 'o' -> 'ₒ'
                'r' -> 'ᵣ'; 'u' -> 'ᵤ'; 'v' -> 'ᵥ'; 'x' -> 'ₓ'
                else -> c
            }
        }.joinToString("")
    }

    // 7. Clean remaining backslashes and LaTeX noise
    str = str.replace(Regex("""\\([a-zA-Z]+)"""), "$1")
    str = str.replace("\\", "")

    return str.trim()
}

/**
 * High-performance Pretty Math Display Renderer.
 * Supports both Native Compose Math formatting (for fast reactive layout)
 * and Embedded KaTeX Math rendering (for complex LaTeX fractions, radicals, matrices, systems, and integrals).
 */
@Composable
fun PrettyMathText(
    expression: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 16.sp,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    fontWeight: FontWeight = FontWeight.SemiBold,
    useKaTeXIfComplex: Boolean = false
) {
    val sanitizedExpr = remember(expression) { sanitizeDisplayText(expression) }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val isComplexLaTeX = remember(sanitizedExpr) {
        sanitizedExpr.contains("\\frac") ||
                sanitizedExpr.contains("\\sqrt") ||
                sanitizedExpr.contains("\\int") ||
                sanitizedExpr.contains("\\sum") ||
                sanitizedExpr.contains("\\begin") ||
                sanitizedExpr.contains("\\matrix") ||
                sanitizedExpr.contains("\\pmatrix") ||
                sanitizedExpr.contains("\\bmatrix") ||
                sanitizedExpr.contains("\\aligned") ||
                sanitizedExpr.contains("\\cases") ||
                sanitizedExpr.contains("\\lim") ||
                sanitizedExpr.contains("\\prod") ||
                sanitizedExpr.contains("\\binom") ||
                sanitizedExpr.contains("\\partial") ||
                sanitizedExpr.contains("\\left") ||
                sanitizedExpr.contains("\\right") ||
                sanitizedExpr.contains("\\\\")
    }

    Crossfade(
        targetState = useKaTeXIfComplex && isComplexLaTeX,
        animationSpec = tween(250),
        label = "math_renderer_crossfade",
        modifier = modifier
    ) { showKaTeX ->
        if (showKaTeX) {
            KaTeXMathView(
                latex = sanitizedExpr,
                isDark = isDark,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            val hasDevanagari = remember(sanitizedExpr) { sanitizedExpr.any { it in '\u0900'..'\u097F' } }
            val hasMathSyntax = remember(sanitizedExpr) {
                sanitizedExpr.contains('\\') || sanitizedExpr.contains('^') || sanitizedExpr.contains('_') || sanitizedExpr.contains("sqrt") || sanitizedExpr.contains("int")
            }

            if (hasDevanagari && !hasMathSyntax) {
                // Direct clean text for Hindi / natural language questions and explanations
                Text(
                    text = sanitizedExpr,
                    fontSize = fontSize,
                    fontWeight = fontWeight,
                    color = textColor
                )
            } else {
                // Native Compose Typographic Math Parser
                val annotated = remember(sanitizedExpr, textColor, accentColor) {
                    parseMathToAnnotatedString(sanitizedExpr, textColor, accentColor)
                }

                Text(
                    text = annotated,
                    fontSize = fontSize,
                    fontWeight = fontWeight,
                    color = textColor
                )
            }
        }
    }
}

/**
 * Beautiful Math Card for highlighting equations with fractional and matrix awareness.
 */
@Composable
fun MathEquationBadge(
    expression: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
    borderColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
    textColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .horizontalScroll(rememberScrollState()),
            contentAlignment = Alignment.CenterStart
        ) {
            PrettyMathText(
                expression = expression,
                fontSize = 16.sp,
                textColor = textColor,
                accentColor = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                useKaTeXIfComplex = true
            )
        }
    }
}

/**
 * Embedded Lightweight KaTeX micro-view for rendering complex LaTeX notation (fractions, matrices, summations, systems).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun KaTeXMathView(
    latex: String,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val textHex = if (isDark) "#F1F5F9" else "#0F172A"

    val htmlContent = remember(latex, isDark) {
        val jsonEscapedLatex = org.json.JSONObject.quote(latex).replace("</script>", "<\\/script>")
        val htmlEscapedLatex = android.text.Html.escapeHtml(latex)

        """
        <!DOCTYPE html>
        <html>
        <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, user-scalable=no">
            <link rel="stylesheet" href="https://cdn.jsdelivr.net/npm/katex@0.16.8/dist/katex.min.css">
            <script defer src="https://cdn.jsdelivr.net/npm/katex@0.16.8/dist/katex.min.js"></script>
            <style>
                * { box-sizing: border-box; }
                body {
                    margin: 0;
                    padding: 6px 8px;
                    background-color: transparent !important;
                    color: $textHex;
                    font-family: 'KaTeX_Main', 'STIX Two Math', 'Times New Roman', serif;
                    font-size: 16px;
                    display: flex;
                    align-items: center;
                    justify-content: flex-start;
                    overflow-x: auto;
                    -webkit-tap-highlight-color: transparent;
                }
                .katex { font-size: 1.18em !important; }
                .katex-display { margin: 0.2em 0 !important; }
                #fallback {
                    display: none;
                    font-family: 'Courier New', monospace;
                    font-size: 15px;
                    padding: 4px;
                    font-weight: bold;
                    white-space: pre-wrap;
                }
            </style>
        </head>
        <body>
            <div id="math"></div>
            <div id="fallback">$htmlEscapedLatex</div>
            <script>
                function showFallback() {
                    var m = document.getElementById('math');
                    var f = document.getElementById('fallback');
                    if (m) m.style.display = 'none';
                    if (f) f.style.display = 'block';
                }
                setTimeout(function() {
                    if (typeof katex === 'undefined') {
                        showFallback();
                    }
                }, 400);
                document.addEventListener("DOMContentLoaded", function() {
                    try {
                        if (typeof katex !== 'undefined') {
                            var latexFormula = $jsonEscapedLatex;
                            katex.render(latexFormula, document.getElementById('math'), {
                                throwOnError: false,
                                displayMode: true,
                                fleqn: true
                            });
                        } else {
                            showFallback();
                        }
                    } catch(e) {
                        showFallback();
                    }
                });
            </script>
        </body>
        </html>
        """.trimIndent()
    }

    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                tag = htmlContent
                setBackgroundColor(AndroidColor.TRANSPARENT)
                setLayerType(WebView.LAYER_TYPE_SOFTWARE, null)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = false
                webViewClient = WebViewClient()
                loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
            }
        },
        update = { webView ->
            if (webView.tag != htmlContent) {
                webView.tag = htmlContent
                webView.loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
            }
        },
        onRelease = { webView ->
            try {
                webView.stopLoading()
                webView.loadUrl("about:blank")
                webView.destroy()
            } catch (_: Exception) {}
        },
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp, max = 240.dp)
    )
}

/**
 * Native Compose parser that transforms math expressions (e.g. x^2, x_1, sqrt(x), fractions, integrals, greek)
 * into rich AnnotatedString with styled superscripts, subscripts, variable italics, and highlighted symbols.
 */
fun parseMathToAnnotatedString(
    input: String,
    baseColor: Color,
    accentColor: Color
): AnnotatedString {
    val clean = sanitizeDisplayText(input)

    // If the input has Devanagari characters (Hindi) and no mathematical syntax requiring superscript/subscript/latex commands, return clean text directly to prevent ligature breaking
    if (clean.any { it in '\u0900'..'\u097F' } && !clean.contains('^') && !clean.contains('_') && !clean.contains('\\')) {
        return AnnotatedString(clean)
    }

    return buildAnnotatedString {
        var i = 0
        val len = clean.length

        while (i < len) {
            val c = clean[i]

            when {
                // LaTeX backslash commands and symbols
                c == '\\' -> {
                    when {
                        clean.startsWith("\\times", i) -> {
                            pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accentColor))
                            append(" × ")
                            pop()
                            i += 6
                        }
                        clean.startsWith("\\div", i) -> {
                            pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accentColor))
                            append(" ÷ ")
                            pop()
                            i += 4
                        }
                        clean.startsWith("\\pm", i) -> {
                            pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accentColor))
                            append(" ± ")
                            pop()
                            i += 3
                        }
                        clean.startsWith("\\mp", i) -> {
                            pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accentColor))
                            append(" ∓ ")
                            pop()
                            i += 3
                        }
                        clean.startsWith("\\cdot", i) -> {
                            pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accentColor))
                            append(" · ")
                            pop()
                            i += 5
                        }
                        clean.startsWith("\\approx", i) -> {
                            pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accentColor))
                            append(" ≈ ")
                            pop()
                            i += 7
                        }
                        clean.startsWith("\\le", i) -> {
                            pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accentColor))
                            append(" ≤ ")
                            pop()
                            i += 3
                        }
                        clean.startsWith("\\ge", i) -> {
                            pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accentColor))
                            append(" ≥ ")
                            pop()
                            i += 3
                        }
                        clean.startsWith("\\ne", i) -> {
                            pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accentColor))
                            append(" ≠ ")
                            pop()
                            i += 3
                        }
                        clean.startsWith("\\infty", i) -> {
                            pushStyle(SpanStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, color = accentColor))
                            append("∞")
                            pop()
                            i += 6
                        }
                        clean.startsWith("\\degree", i) -> {
                            append("°")
                            i += 7
                        }
                        clean.startsWith("\\pi", i) -> {
                            pushStyle(SpanStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold))
                            append("π")
                            pop()
                            i += 3
                        }
                        clean.startsWith("\\theta", i) -> {
                            pushStyle(SpanStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold))
                            append("θ")
                            pop()
                            i += 6
                        }
                        clean.startsWith("\\alpha", i) -> {
                            pushStyle(SpanStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold))
                            append("α")
                            pop()
                            i += 6
                        }
                        clean.startsWith("\\beta", i) -> {
                            pushStyle(SpanStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold))
                            append("β")
                            pop()
                            i += 5
                        }
                        clean.startsWith("\\gamma", i) -> {
                            pushStyle(SpanStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold))
                            append("γ")
                            pop()
                            i += 6
                        }
                        clean.startsWith("\\delta", i) -> {
                            pushStyle(SpanStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold))
                            append("δ")
                            pop()
                            i += 6
                        }
                        clean.startsWith("\\Delta", i) -> {
                            pushStyle(SpanStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold))
                            append("Δ")
                            pop()
                            i += 6
                        }
                        clean.startsWith("\\lambda", i) -> {
                            pushStyle(SpanStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold))
                            append("λ")
                            pop()
                            i += 7
                        }
                        clean.startsWith("\\mu", i) -> {
                            pushStyle(SpanStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold))
                            append("μ")
                            pop()
                            i += 3
                        }
                        clean.startsWith("\\sigma", i) -> {
                            pushStyle(SpanStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold))
                            append("σ")
                            pop()
                            i += 6
                        }
                        clean.startsWith("\\sqrt", i) -> {
                            pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accentColor))
                            append("√")
                            pop()
                            i += 5
                        }
                        clean.startsWith("\\quad", i) -> {
                            append("  ")
                            i += 5
                        }
                        clean.startsWith("\\qquad", i) -> {
                            append("    ")
                            i += 6
                        }
                        clean.startsWith("\\\\", i) -> {
                            append("\n")
                            i += 2
                        }
                        clean.startsWith("\\n", i) -> {
                            append("\n")
                            i += 2
                        }
                        clean.startsWith("\\,", i) || clean.startsWith("\\;", i) || clean.startsWith("\\:", i) || clean.startsWith("\\ ", i) -> {
                            append(" ")
                            i += 2
                        }
                        clean.startsWith("\\left", i) -> {
                            i += 5
                        }
                        clean.startsWith("\\right", i) -> {
                            i += 6
                        }
                        else -> {
                            // Single stray backslash: skip to avoid treating subsequent character as variable
                            i++
                        }
                    }
                }

                // Superscripts: x^2 or x^(n+1)
                c == '^' -> {
                    i++
                    if (i < len && clean[i] == '(') {
                        val closeIdx = clean.indexOf(')', i)
                        if (closeIdx != -1) {
                            val supText = clean.substring(i + 1, closeIdx)
                            pushStyle(
                                SpanStyle(
                                    fontSize = 11.sp,
                                    baselineShift = BaselineShift.Superscript,
                                    fontWeight = FontWeight.Bold,
                                    color = baseColor
                                )
                            )
                            append(supText)
                            pop()
                            i = closeIdx + 1
                        } else {
                            append(c)
                        }
                    } else if (i < len) {
                        val supChar = clean[i]
                        pushStyle(
                            SpanStyle(
                                fontSize = 11.sp,
                                baselineShift = BaselineShift.Superscript,
                                fontWeight = FontWeight.Bold,
                                color = baseColor
                            )
                        )
                        append(toUnicodeSuperscript(supChar))
                        pop()
                        i++
                    }
                }

                // Subscripts: x_1 or a_(ij)
                c == '_' -> {
                    i++
                    if (i < len && clean[i] == '(') {
                        val closeIdx = clean.indexOf(')', i)
                        if (closeIdx != -1) {
                            val subText = clean.substring(i + 1, closeIdx)
                            pushStyle(
                                SpanStyle(
                                    fontSize = 11.sp,
                                    baselineShift = BaselineShift.Subscript,
                                    color = accentColor
                                )
                            )
                            append(subText)
                            pop()
                            i = closeIdx + 1
                        } else {
                            append(c)
                        }
                    } else if (i < len) {
                        val subChar = clean[i]
                        pushStyle(
                            SpanStyle(
                                fontSize = 11.sp,
                                baselineShift = BaselineShift.Subscript,
                                color = accentColor
                            )
                        )
                        append(toUnicodeSubscript(subChar))
                        pop()
                        i++
                    }
                }

                // Unicode Superscripts directly embedded: ², ³, ⁴, ⁿ, etc.
                c in "⁰¹²³⁴⁵⁶⁷⁸⁹⁺⁻⁼⁽⁾ⁿˣ" -> {
                    pushStyle(
                        SpanStyle(
                            fontSize = 11.sp,
                            baselineShift = BaselineShift.Superscript,
                            fontWeight = FontWeight.Bold,
                            color = baseColor
                        )
                    )
                    append(c)
                    pop()
                    i++
                }

                // Unicode Subscripts directly embedded: ₀, ₁, ₂, etc.
                c in "₀₁₂₃₄₅₆₇₈₉₊₋₌₍₎ₐₑᵢⱼₒ" -> {
                    pushStyle(
                        SpanStyle(
                            fontSize = 11.sp,
                            baselineShift = BaselineShift.Subscript,
                            color = baseColor
                        )
                    )
                    append(c)
                    pop()
                    i++
                }

                // Degree symbol (30° -> 30°)
                c == '°' -> {
                    pushStyle(
                        SpanStyle(
                            fontSize = 11.sp,
                            baselineShift = BaselineShift.Superscript,
                            fontWeight = FontWeight.Bold,
                            color = baseColor
                        )
                    )
                    append("°")
                    pop()
                    i++
                }

                // Calculus differential operator d/dx
                c == 'd' && clean.startsWith("d/dx", i) -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accentColor))
                    append("d/dx")
                    pop()
                    i += 4
                }

                // Trigonometric & Logarithmic function identifiers (never italicized as variables)
                c == 's' && clean.startsWith("sin", i) && (i + 3 >= len || !clean[i + 3].isLetter()) -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accentColor))
                    append("sin")
                    pop()
                    i += 3
                }
                c == 'c' && clean.startsWith("cos", i) && (i + 3 >= len || !clean[i + 3].isLetter()) -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accentColor))
                    append("cos")
                    pop()
                    i += 3
                }
                c == 't' && clean.startsWith("tan", i) && (i + 3 >= len || !clean[i + 3].isLetter()) -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accentColor))
                    append("tan")
                    pop()
                    i += 3
                }
                c == 'l' && (clean.startsWith("log", i) || clean.startsWith("ln", i)) -> {
                    val fn = if (clean.startsWith("log", i)) "log" else "ln"
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accentColor))
                    append(fn)
                    pop()
                    i += fn.length
                }

                // Mathematical Variables (x, y, z, t, n, k, a, b, c) -> Italic serif styling ONLY for single Latin ASCII letters
                (c in 'a'..'z' || c in 'A'..'Z') &&
                (i == 0 || (clean[i - 1] !in 'a'..'z' && clean[i - 1] !in 'A'..'Z')) &&
                (i + 1 >= len || (clean[i + 1] !in 'a'..'z' && clean[i + 1] !in 'A'..'Z')) -> {
                    pushStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Serif,
                            fontStyle = FontStyle.Italic,
                            fontWeight = FontWeight.Bold,
                            color = baseColor
                        )
                    )
                    append(c)
                    pop()
                    i++
                }

                // Markdown bold inside math string: **...**
                c == '*' && clean.startsWith("**", i) -> {
                    val endIdx = clean.indexOf("**", i + 2)
                    if (endIdx != -1) {
                        val inner = clean.substring(i + 2, endIdx)
                        pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                        append(inner)
                        pop()
                        i = endIdx + 2
                    } else {
                        i += 2
                    }
                }

                // LaTeX dollar delimiters inside math string: $...$
                c == '$' -> {
                    val endIdx = clean.indexOf('$', i + 1)
                    if (endIdx != -1) {
                        val inner = clean.substring(i + 1, endIdx)
                        pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = accentColor))
                        append(formatMathForPlainText(inner))
                        pop()
                        i = endIdx + 1
                    } else {
                        i++
                    }
                }

                // Mathematical Operators and Equal signs
                c == '=' || c == '+' || c == '-' || c == '*' || c == '/' || c == '±' || c == '×' || c == '÷' || c == '−' -> {
                    pushStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            color = accentColor
                        )
                    )
                    append(if (c == '*') " · " else if (c == '=') " = " else if (c == '+') " + " else if (c == '-' || c == '−') " − " else "$c")
                    pop()
                    i++
                }

                // Greek letters and math symbols replacement
                c == 'p' && clean.startsWith("pi", i) && (i + 2 >= len || !clean[i + 2].isLetter()) -> {
                    pushStyle(SpanStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold))
                    append("π")
                    pop()
                    i += 2
                }

                c == 't' && clean.startsWith("theta", i) -> {
                    pushStyle(SpanStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold))
                    append("θ")
                    pop()
                    i += 5
                }

                c == 's' && clean.startsWith("sqrt", i) -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accentColor))
                    append("√")
                    pop()
                    i += 4
                }

                c == 'i' && clean.startsWith("int", i) && (i + 3 >= len || !clean[i + 3].isLetter()) -> {
                    pushStyle(SpanStyle(fontFamily = FontFamily.Serif, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = accentColor))
                    append("∫ ")
                    pop()
                    i += 3
                }

                c == 'l' && clean.startsWith("lim", i) && (i + 3 >= len || !clean[i + 3].isLetter()) -> {
                    pushStyle(SpanStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, color = accentColor))
                    append("lim ")
                    pop()
                    i += 3
                }

                else -> {
                    append(c)
                    i++
                }
            }
        }
    }
}

private fun toUnicodeSuperscript(c: Char): String = when (c) {
    '0' -> "⁰"
    '1' -> "¹"
    '2' -> "²"
    '3' -> "³"
    '4' -> "⁴"
    '5' -> "⁵"
    '6' -> "⁶"
    '7' -> "⁷"
    '8' -> "⁸"
    '9' -> "⁹"
    '+' -> "⁺"
    '-' -> "⁻"
    '=' -> "⁼"
    '(' -> "⁽"
    ')' -> "⁾"
    'n' -> "ⁿ"
    'x' -> "ˣ"
    else -> "$c"
}

private fun toUnicodeSubscript(c: Char): String = when (c) {
    '0' -> "₀"
    '1' -> "₁"
    '2' -> "₂"
    '3' -> "₃"
    '4' -> "₄"
    '5' -> "₅"
    '6' -> "₆"
    '7' -> "₇"
    '8' -> "₈"
    '9' -> "₉"
    '+' -> "₊"
    '-' -> "₋"
    '=' -> "₌"
    '(' -> "₍"
    ')' -> "₎"
    'a' -> "ₐ"
    'e' -> "ₑ"
    'i' -> "ᵢ"
    'j' -> "ⱼ"
    'o' -> "ₒ"
    'r' -> "ᵣ"
    'u' -> "ᵤ"
    'v' -> "ᵥ"
    'x' -> "ₓ"
    else -> "$c"
}

/**
 * Rich Markdown and Math Renderer.
 * Parses and displays AI Tutor / LLM responses containing markdown headings (#, ##, ###),
 * bold (**text**), italics (*text*), horizontal rules (---), bullet points (* or -),
 * numbered lists, inline code (`code`), and LaTeX math expressions ($2x + 7 = 21$, $$...$$).
 * Strips raw markdown syntax markers and renders beautiful native typography.
 */
@Composable
fun RichMarkdownMathText(
    markdown: String,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    bodyStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    lineHeight: TextUnit = 22.sp
) {
    val sanitized = remember(markdown) { sanitizeDisplayText(markdown) }
    if (sanitized.isBlank()) return

    val lines = remember(sanitized) { sanitized.lines() }

    Column(modifier = modifier.fillMaxWidth()) {
        lines.forEachIndexed { index, rawLine ->
            val trimmed = rawLine.trim()
            val trimmedStart = rawLine.trimStart()

            when {
                // 1. Empty line -> Paragraph spacing
                trimmed.isEmpty() -> {
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // 2. Horizontal divider: ---, ***, ___
                trimmed.matches(Regex("^[-*_]{3,}$")) -> {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 10.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                }

                // 3. Headings: #, ##, ###, ####
                trimmedStart.startsWith("# ") -> {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = parseInlineMarkdownMath(trimmedStart.removePrefix("# ").trim(), accentColor, accentColor),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = accentColor,
                        lineHeight = 26.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }

                trimmedStart.startsWith("## ") -> {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = parseInlineMarkdownMath(trimmedStart.removePrefix("## ").trim(), accentColor, accentColor),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        fontSize = 16.sp,
                        lineHeight = 22.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }

                trimmedStart.startsWith("### ") -> {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = parseInlineMarkdownMath(trimmedStart.removePrefix("### ").trim(), accentColor, accentColor),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        fontSize = 15.sp,
                        lineHeight = 22.sp
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                }

                trimmedStart.startsWith("#### ") -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = parseInlineMarkdownMath(trimmedStart.removePrefix("#### ").trim(), accentColor, accentColor),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        lineHeight = 20.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }

                // 4. Standalone Display Math Block: $$math$$ or \[math\]
                trimmed.startsWith("$$") && trimmed.endsWith("$$") && trimmed.length > 4 -> {
                    val mathContent = trimmed.removePrefix("$$").removeSuffix("$$").trim()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        PrettyMathText(
                            expression = mathContent,
                            fontSize = 16.sp,
                            textColor = textColor,
                            accentColor = accentColor,
                            fontWeight = FontWeight.Bold,
                            useKaTeXIfComplex = true
                        )
                    }
                }

                trimmed.startsWith("\\[") && trimmed.endsWith("\\]") && trimmed.length > 4 -> {
                    val mathContent = trimmed.removePrefix("\\[").removeSuffix("\\]").trim()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        PrettyMathText(
                            expression = mathContent,
                            fontSize = 16.sp,
                            textColor = textColor,
                            accentColor = accentColor,
                            fontWeight = FontWeight.Bold,
                            useKaTeXIfComplex = true
                        )
                    }
                }

                // 5. Bullet list item: "* ", "- ", "+ ", "• "
                trimmedStart.startsWith("* ") ||
                trimmedStart.startsWith("- ") ||
                trimmedStart.startsWith("+ ") ||
                trimmedStart.startsWith("• ") -> {
                    val itemContent = when {
                        trimmedStart.startsWith("* ") -> trimmedStart.substring(2)
                        trimmedStart.startsWith("- ") -> trimmedStart.substring(2)
                        trimmedStart.startsWith("+ ") -> trimmedStart.substring(2)
                        trimmedStart.startsWith("• ") -> trimmedStart.substring(2)
                        else -> trimmedStart
                    }.trim()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "•",
                            style = bodyStyle,
                            color = accentColor,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        Text(
                            text = parseInlineMarkdownMath(itemContent, textColor, accentColor),
                            style = bodyStyle,
                            color = textColor,
                            lineHeight = lineHeight
                        )
                    }
                }

                // 6. Numbered list item: "1. ", "2. ", etc.
                trimmedStart.matches(Regex("^\\d+[.)]\\s+.*")) -> {
                    val match = Regex("^(\\d+)[.)]\\s+(.*)").find(trimmedStart)
                    if (match != null) {
                        val number = match.groupValues[1]
                        val itemContent = match.groupValues[2]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 4.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "$number.",
                                style = bodyStyle,
                                color = accentColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(end = 6.dp)
                            )
                            Text(
                                text = parseInlineMarkdownMath(itemContent, textColor, accentColor),
                                style = bodyStyle,
                                color = textColor,
                                lineHeight = lineHeight
                            )
                        }
                    } else {
                        Text(
                            text = parseInlineMarkdownMath(rawLine, textColor, accentColor),
                            style = bodyStyle,
                            color = textColor,
                            lineHeight = lineHeight
                        )
                    }
                }

                // 7. Regular paragraph line
                else -> {
                    Text(
                        text = parseInlineMarkdownMath(rawLine, textColor, accentColor),
                        style = bodyStyle,
                        color = textColor,
                        lineHeight = lineHeight
                    )
                }
            }
        }
    }
}

/**
 * Transforms inline markdown and math markup (*italic*, **bold**, ***bold italic***, `code`, $math$, $$math$$)
 * into a rich Compose AnnotatedString without leaving raw markdown symbols.
 */
fun parseInlineMarkdownMath(
    text: String,
    textColor: Color,
    accentColor: Color
): AnnotatedString {
    val clean = sanitizeDisplayText(text)
    if (clean.isBlank()) return AnnotatedString("")

    return buildAnnotatedString {
        parseInlineRecursive(clean, this, textColor, accentColor)
    }
}

private fun parseInlineRecursive(
    text: String,
    builder: AnnotatedString.Builder,
    textColor: Color,
    accentColor: Color
) {
    var i = 0
    val len = text.length

    while (i < len) {
        val c = text[i]

        when {
            // 1. Math block or inline math with dollar signs: $$...$$ or $...$
            c == '$' -> {
                val isDouble = i + 1 < len && text[i + 1] == '$'
                val delim = if (isDouble) "$$" else "$"
                val startContent = i + delim.length
                val endIdx = text.indexOf(delim, startContent)
                if (endIdx != -1) {
                    val rawMath = text.substring(startContent, endIdx).trim()
                    val formattedMath = formatMathForPlainText(rawMath)
                    builder.pushStyle(
                        SpanStyle(
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor
                        )
                    )
                    builder.append(formattedMath)
                    builder.pop()
                    i = endIdx + delim.length
                } else {
                    builder.append(c)
                    i++
                }
            }

            // 2. Bold + Italic: ***...***
            c == '*' && text.startsWith("***", i) -> {
                val endIdx = text.indexOf("***", i + 3)
                if (endIdx != -1) {
                    val inner = text.substring(i + 3, endIdx)
                    builder.pushStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            fontStyle = FontStyle.Italic
                        )
                    )
                    parseInlineRecursive(inner, builder, textColor, accentColor)
                    builder.pop()
                    i = endIdx + 3
                } else {
                    builder.append("***")
                    i += 3
                }
            }

            // 3. Bold: **...**
            c == '*' && text.startsWith("**", i) -> {
                val endIdx = text.indexOf("**", i + 2)
                if (endIdx != -1) {
                    val inner = text.substring(i + 2, endIdx)
                    builder.pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    parseInlineRecursive(inner, builder, textColor, accentColor)
                    builder.pop()
                    i = endIdx + 2
                } else {
                    builder.append("**")
                    i += 2
                }
            }

            // 4. Bold with underscores: __...__
            c == '_' && text.startsWith("__", i) -> {
                val endIdx = text.indexOf("__", i + 2)
                if (endIdx != -1) {
                    val inner = text.substring(i + 2, endIdx)
                    builder.pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    parseInlineRecursive(inner, builder, textColor, accentColor)
                    builder.pop()
                    i = endIdx + 2
                } else {
                    builder.append("__")
                    i += 2
                }
            }

            // 5. Italic: *...*
            // An opening asterisk must not be followed by space or another asterisk
            c == '*' && i + 1 < len && text[i + 1] != ' ' && text[i + 1] != '*' -> {
                var endIdx = -1
                var searchPos = i + 1
                while (searchPos < len) {
                    val nextStar = text.indexOf('*', searchPos)
                    if (nextStar == -1) break
                    val isDouble = (nextStar + 1 < len && text[nextStar + 1] == '*') ||
                                   (nextStar - 1 >= 0 && text[nextStar - 1] == '*')
                    if (!isDouble && text[nextStar - 1] != ' ') {
                        endIdx = nextStar
                        break
                    }
                    searchPos = nextStar + 1
                }

                if (endIdx != -1) {
                    val inner = text.substring(i + 1, endIdx)
                    builder.pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    parseInlineRecursive(inner, builder, textColor, accentColor)
                    builder.pop()
                    i = endIdx + 1
                } else {
                    builder.append(c)
                    i++
                }
            }

            // 6. Inline code: `...`
            c == '`' -> {
                val endIdx = text.indexOf('`', i + 1)
                if (endIdx != -1) {
                    val inner = text.substring(i + 1, endIdx)
                    builder.pushStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            background = accentColor.copy(alpha = 0.12f),
                            color = accentColor
                        )
                    )
                    builder.append(" $inner ")
                    builder.pop()
                    i = endIdx + 1
                } else {
                    builder.append(c)
                    i++
                }
            }

            // 7. Strikethrough: ~~...~~
            c == '~' && text.startsWith("~~", i) -> {
                val endIdx = text.indexOf("~~", i + 2)
                if (endIdx != -1) {
                    val inner = text.substring(i + 2, endIdx)
                    builder.pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                    parseInlineRecursive(inner, builder, textColor, accentColor)
                    builder.pop()
                    i = endIdx + 2
                } else {
                    builder.append("~~")
                    i += 2
                }
            }

            else -> {
                builder.append(c)
                i++
            }
        }
    }
}


