package com.sigmamath.solver.lens

import java.util.regex.Pattern

/**
 * Equation Normalizer and Mathematical Heuristic Parser.
 * - Extracts and isolates mathematical expressions from surrounding chatter, web pages, and documents.
 * - Filters out false positives like timestamps, phone numbers, URLs, dates, and plain list items.
 * - Cleans up OCR anomalies, Unicode superscripts, fractions, and symbols into standard computable strings and LaTeX.
 */
object EquationNormalizer {

    private val DATE_PATTERN = Pattern.compile("""\b\d{1,4}[-/.]\d{1,2}[-/.]\d{1,4}\b""")
    private val TIME_PATTERN = Pattern.compile("""\b\d{1,2}:\d{2}(:\d{2})?\s*(am|pm|AM|PM)?\b""")
    private val PHONE_PATTERN = Pattern.compile("""(\+?\d{1,3}[-.\s]?)?(\(?\d{3}\)?[-.\s]?)?\d{3}[-.\s]?\d{4}""")
    private val IP_OR_URL_PATTERN = Pattern.compile("""\b(\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3}|https?://\S+|www\.\S+)\b""")
    private val SIMPLE_BULLET = Pattern.compile("""^\s*(\d{1,2}|[a-zA-Z]|\([0-9a-zA-Z]+\))[\.\)\:\-]?\s*$""")

    private val MATH_OPERATORS = Pattern.compile("""[\+\-\*\/×÷=\^√π∫%±≈≠≤≥∑∂∆]|d\/dx|lim|sin|cos|tan|log|ln|det\(""")
    private val EQUATION_STRUCTURE = Pattern.compile("""[-+]?([0-9a-zA-Z\(\)\.\s]+)\s*(=|<|>|≤|≥|≈)\s*([0-9a-zA-Z\(\)\.\s]+)""")
    private val ARITHMETIC_EXPRESSION = Pattern.compile("""[-+]?\(?[-+]?\d+(\.\d+)?\)?\s*[\+\-\*\/×÷\^]\s*\(?[-+]?\d+(\.\d+)?\)?""")

    // Question prefix cleanup regexes (English & Hindi)
    private val QUESTION_PREFIXES = Regex(
        """^(what\s+is\s+(the\s+)?(value|result)\s+of(\s+the\s+(expression|equation))?|evaluate(\s+the\s+expression)?|find(\s+the\s+value\s+of)?|solve(\s+for\s+[a-zA-Z]|\s+the\s+equation)?|calculate|simplify|determine|example|ex\.?|उदाहरण|सत्यापन|कैप्चा|captcha|verification|मान\s*ज्ञात\s*कीजिए|हल\s*कीजिए|सरल\s*कीजिए|समीकरण|का\s*मान\s*क्या\s*है|उत्तर\s*बताएं)\s*[:=\-]?\s*""",
        RegexOption.IGNORE_CASE
    )

    private val LEADING_NUMBERING = Regex(
        """^\s*(q(\.|uestion)?\s*\d{1,3}|exercise\s*\d{1,3}|\d{1,3}\.|\d{1,3}\)|\([0-9a-zA-Z]+\)|[a-zA-Z][\.\)])\s*[:\-]?\s*""",
        RegexOption.IGNORE_CASE
    )

    private val WORD_PROBLEM_KEYWORDS = listOf(
        // Hindi Word Problem Keywords (कार्य, समय, चाल, लाभ, हानि, प्रतिशत, आदि)
        "काम", "दिन", "लोग", "आधा", "घंटे", "समय", "चाल", "दूरी", "किलोमीटर", "किमी", "मीटर", "गति", "ट्रेन", "रेलगाड़ी", "स्पीड", "प्लेटफार्म",
        "लाभ", "हानि", "प्रतिशत", "क्रय मूल्य", "विक्रय मूल्य", "अंकित मूल्य", "छूट", "बट्टा", "रुपये", "रुपए", "अनुपात", "समानुपात",
        "आयु", "उम्र", "वर्ष", "साल", "पिता", "पुत्र", "ब्याज", "मूलधन", "दर", "मिश्रधन", "साधारण", "चक्रवृद्धि",
        "कार्य", "क्षमता", "कार्यक्षमता", "टंकी", "नल", "पाइप", "मिलकर", "अकेला", "औसत", "संख्या", "गुणनफल", "योग", "अंतर", "शेषफल",
        "कितने", "कितना", "कितनी", "ज्ञात", "हल", "मान",
        // English Word Problem Keywords
        "work", "days", "men", "workers", "people", "hours", "together", "alone",
        "speed", "distance", "train", "platform", "bridge", "km/h", "kmph", "m/s",
        "profit", "loss", "cost price", "selling price", "marked price", "discount", "percent", "percentage",
        "ratio", "proportion", "age", "years", "interest", "principal", "rate", "simple interest", "compound interest",
        "average", "mean", "sum", "difference", "product", "remainder", "tank", "pipe", "cistern",
        "how many", "how much", "find", "calculate", "solve", "total"
    )

    /**
     * Determines whether a given text snippet contains a recognizable mathematical expression,
     * formula, or quantitative word problem.
     */
    fun isLikelyMathExpression(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.length < 2 || trimmed.length > 800) return false

        // Filter false positives & browser title noise
        val lower = trimmed.lowercase()
        val browserNoise = listOf("- google search", "- bing", "- yahoo", "- duckduckgo", "search or type", "chrome://", "about:blank")
        if (browserNoise.any { lower.contains(it) }) return false

        if (DATE_PATTERN.matcher(trimmed).matches()) return false
        if (TIME_PATTERN.matcher(trimmed).matches()) return false
        if (PHONE_PATTERN.matcher(trimmed).matches()) return false
        if (IP_OR_URL_PATTERN.matcher(trimmed).find() && trimmed.length < 30) return false
        if (SIMPLE_BULLET.matcher(trimmed).matches()) return false

        val hasDigits = trimmed.any { it.isDigit() || it in '\u0966'..'\u096F' }

        // 1. Check for Word Problem Patterns (Hindi / English with numbers and topic keywords)
        val hasWordProblemKeyword = WORD_PROBLEM_KEYWORDS.any { lower.contains(it) || trimmed.contains(it) }
        if (hasWordProblemKeyword && hasDigits) {
            return true
        }

        // 2. Questions containing numbers and interrogatives ("कितने दिन", "what is", "?")
        if (hasDigits && (trimmed.contains("?") || trimmed.contains("कितने") || trimmed.contains("how many") || trimmed.contains("find") || trimmed.contains("मान"))) {
            return true
        }

        val mathFunctionRegex = Regex(
            """(?i)\b(d/dx|lim|sin|cos|tan|cot|sec|csc|arcsin|arccos|arctan|log\d*|ln|sqrt|det|inv|trace|rref)\s*\(|\b(derivative|integral|matrix|अवकलन|समाकलन)\b"""
        )
        val mathCommandRegex = Regex(
            """(?i)\b(solve|evaluate|simplify|calculate|find\s+the\s+value)\b|समीकरण|हल\s*करें|मान\s*ज्ञात|सरल\s*करें"""
        )
        // Only treat '-' or '/' as math operators when adjacent to digits or standalone variables/brackets, never inside hyphenated words like "Offline-First" or "PDFs/web"
        val trueMathOperatorRegex = Regex(
            """[+*×÷^=√π∫±≈≠≤≥]|(?<=[\d\)\]])\s*[-/]\s*(?=[\d\(\[a-zA-Z])|(?<![a-zA-Z])[xyzXYZ]\s*[-/]\s*(?=[\d\(\[xyzXYZ](?![a-zA-Z]))"""
        )
        val standaloneVarRegex = Regex("""(?<![a-zA-Z])[xyzXYZ](?![a-zA-Z])|\d[a-zA-Z](?![a-zA-Z])""")

        val hasMathFunction = mathFunctionRegex.containsMatchIn(trimmed)
        val hasMathCommand = mathCommandRegex.containsMatchIn(trimmed)
        val hasOperators = trueMathOperatorRegex.containsMatchIn(trimmed)
        val hasStandaloneVar = standaloneVarRegex.containsMatchIn(trimmed)

        if (hasMathFunction && (hasDigits || hasStandaloneVar || hasOperators)) {
            return true
        }

        if (hasMathCommand && (hasDigits || hasOperators)) {
            return true
        }

        if (EQUATION_STRUCTURE.matcher(trimmed).find() && (hasDigits || hasStandaloneVar || hasOperators)) {
            return true
        }

        if (ARITHMETIC_EXPRESSION.matcher(trimmed).find()) {
            return true
        }

        if (hasOperators && (hasDigits || hasStandaloneVar)) {
            return true
        }

        // If it contains substantial digits and true arithmetic/equation operators
        if (hasDigits && trimmed.length in 8..500 && hasOperators) {
            return true
        }

        return false
    }

    /**
     * Normalizes and cleans raw OCR or Accessibility text into a standardized math formula string.
     */
    fun normalize(raw: String): String {
        var text = raw.replace("\n", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        // 1. Strip leading numbering and labels (e.g. "Q1. ", "12) ", "(a) ")
        text = text.replace(LEADING_NUMBERING, "")

        // 2. Strip leading conversational/question prefixes
        text = text.replace(QUESTION_PREFIXES, "")

        // 3. Normalize Multilingual / Indic Numerals (Bengali, Hindi/Devanagari, Tamil, Urdu/Arabic)
        text = normalizeIndicNumerals(text)

        // 4. Normalize Unicode math symbols (preserve square brackets for matrix notation like det([1,2;3,4]))
        val isMatrixSyntax = Regex("""(?i)\b(det|inv|trace|transpose|rref)\s*\(|\[[^\]]*;[^\]]*\]""").containsMatchIn(text)
        text = text
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace("—", "-")
            .replace("–", "-")
            .replace("•", "*")
            .replace("·", "*")
            .let { if (isMatrixSyntax) it else it.replace("[", "(").replace("]", ")") }
            .replace("{", "(")
            .replace("}", ")")
            .replace("²", "^2")
            .replace("³", "^3")
            .replace("⁴", "^4")
            .replace("⁵", "^5")
            .replace("⁶", "^6")
            .replace("⁷", "^7")
            .replace("⁸", "^8")
            .replace("⁹", "^9")
            .replace("⁰", "^0")
            .replace("½", "1/2")
            .replace("⅓", "1/3")
            .replace("¼", "1/4")
            .replace("¾", "3/4")

        // 5. Strip trailing punctuation noise like = ?, ?, :, ; or stray trailing =
        text = text.replace(Regex("""=\s*[\?_]+$"""), "").trim()
        text = text.replace(Regex("""[\?\:\;]+$"""), "").trim()
        if (text.endsWith("=") && text.length > 2) {
            val beforeEquals = text.substring(0, text.length - 1).trim()
            if (beforeEquals.any { it.isDigit() || it.isLetter() }) {
                text = beforeEquals
            }
        }

        return text.trim()
    }

    /**
     * Converts Bengali, Devanagari, Tamil, and Urdu/Arabic numerals to standard ASCII digits (0-9).
     */
    fun normalizeIndicNumerals(input: String): String {
        val sb = StringBuilder(input.length)
        for (c in input) {
            val mapped = when (c) {
                // Devanagari / Hindi: ० १ २ ३ ४ ५ ६ ७ ८ ९
                in '\u0966'..'\u096F' -> ('0' + (c - '\u0966'))
                // Bengali: ০ ১ ২ ৩ ৪ ৫ ৬ ৭ ৮ ৯
                in '\u09E6'..'\u09EF' -> ('0' + (c - '\u09E6'))
                // Tamil: ௦ ௧ ௨ ௩ ௪ ௫ ௬ ௭ ௮ ௯
                in '\u0BE6'..'\u0BEF' -> ('0' + (c - '\u0BE6'))
                // Eastern Arabic-Indic / Urdu: ۰ ۱ ۲ ۳ ۴ ۵ ۶ ۷ ۸ ۹
                in '\u06F0'..'\u06F9' -> ('0' + (c - '\u06F0'))
                // Arabic-Indic: ٠ ١ ٢ ٣ ٤ ٥ ٦ ٧ ٨ ٩
                in '\u0660'..'\u0669' -> ('0' + (c - '\u0660'))
                // Gujarati: ૦ ૧ ૨ ૩ ૪ ૫ ૬ ૭ ૮ ૯
                in '\u0AE6'..'\u0AEF' -> ('0' + (c - '\u0AE6'))
                // Telugu: ౦ ౧ ౨ ౩ ౪ ౫ ౬ ౭ ౮ ౯
                in '\u0C66'..'\u0C6F' -> ('0' + (c - '\u0C66'))
                else -> c
            }
            sb.append(mapped)
        }
        return sb.toString().replace(Regex("""(?<=\d),(?=\d)"""), "")
    }

    /**
     * Extracts mathematical candidate segments from a large block of text.
     */
    fun extractAllMathExpressions(rawText: String): List<String> {
        val lines = rawText.split("\n", ";", ",")
        val candidates = mutableListOf<String>()

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isNotBlank() && isLikelyMathExpression(trimmed)) {
                candidates.add(normalize(trimmed))
            }
        }

        return candidates.filter { it.length >= 2 }.distinct()
    }

    /**
     * Generates a clean LaTeX representation for math formulas.
     */
    fun toCleanLatex(raw: String): String {
        val normalized = normalize(raw)
        // Format simple numeric fractions like a/b -> \frac{a}{b} BEFORE replacing remaining '/' with \div
        var latex = normalized.replace(Regex("""(\d+)\s*/\s*(\d+)""")) { m ->
            "\\frac{${m.groupValues[1]}}{${m.groupValues[2]}}"
        }
        latex = latex
            .replace("*", " \\times ")
            .replace("/", " \\div ")
            .replace("sqrt", "\\sqrt")
            .replace("pi", "\\pi")
            .replace("inf", "\\infty")
            .replace("<=", "\\le ")
            .replace(">=", "\\ge ")
            .replace("!=", "\\ne ")

        return latex
    }

    /**
     * Converts raw or normalized math expressions into clean, human-readable Unicode notation
     * for direct display in Compose Text views (without raw LaTeX backslashes).
     */
    fun toReadableMath(raw: String): String {
        val normalized = normalize(raw).ifBlank { raw.trim() }
        return normalized
            .replace("*", " × ")
            .replace("sqrt(", "√(")
            .replace("^2", "²")
            .replace("^3", "³")
            .replace("<=", " ≤ ")
            .replace(">=", " ≥ ")
            .replace("!=", " ≠ ")
            .replace(Regex("""\bpi\b""", RegexOption.IGNORE_CASE), "π")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
    }
}
