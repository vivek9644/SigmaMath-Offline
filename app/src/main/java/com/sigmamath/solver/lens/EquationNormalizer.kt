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
        """^(what\s+is\s+(the\s+)?(value|result)\s+of(\s+the\s+(expression|equation))?|evaluate(\s+the\s+(expression|equation|value\s+of))?|find(\s+the\s+(value|solution|root|roots)\s+of|\s+[a-zA-Z]\s+(?:if|when|from))?|solve(\s+for\s+[a-zA-Z]|\s+the\s+(equation|expression|following))?|calculate(\s+the\s+(value|result)\s+of)?|simplify(\s+the\s+expression)?|determine(\s+the\s+value\s+of)?|compute|given\s+that|if|example|ex\.?|ans(?:wer)?|उदाहरण|सत्यापन|कैप्चा|captcha|verification|यदि|अगर|मान\s*ज्ञात\s*(?:कीजिए|करें|करो)|हल\s*(?:कीजिए|करें|करो)|सरल\s*(?:कीजिए|करें|करो)|समीकरण|का\s*मान\s*क्या\s*है|उत्तर\s*बताएं)\s*[:=\-,]?\s*""",
        RegexOption.IGNORE_CASE
    )

    private val LEADING_NUMBERING = Regex(
        """^\s*(q(?:\.|uestion)?\s*\d{1,3}[\.\)]?|प्रश्न\s*\d{1,3}[\.\)]?|प्र\.?\s*\d{1,3}[\.\)]?|exercise\s*\d{1,3}[\.\)]?|ex\.?\s*\d{1,3}[\.\)]?|\d{1,3}\.|\d{1,3}\)|\([0-9a-zA-Z]{1,3}\)|[a-zA-Z][\.\)])\s*[:\-]?\s*""",
        RegexOption.IGNORE_CASE
    )

    private val TRAILING_INSTRUCTION_NOISE = Regex(
        """\s*(?:(?:,\s*)?(?:for\s+[a-zA-Z](?:\s*,\s*[a-zA-Z])*|where\s+.*|when\s+.*|find\s+[a-zA-Z].*)|(?:हो\s*तो|है\s*तो|तो)\s*.*|(?:का\s*मान\s*(?:ज्ञात|बताइए|निकालें|क्या\s*है).*|(?:को\s*)?(?:हल|सरल)\s*(?:करें|कीजिए|करो).*)|(?:\((?:cbse|ncert|icse|ssc|rrb|jee|neet|class|board|marks?|exam)[^)]*\))|(?:\[\s*\d+\s*(?:marks?|अंक)\s*\]))\s*$""",
        RegexOption.IGNORE_CASE
    )

    // MCQ option line detector (e.g., "• A) 19", "A) ₹1,750", "(B) 13", "c. 10", "Option A: 19")
    private val MCQ_OPTION_LINE_REGEX = Regex(
        """^\s*(?:[•●○▪▫◦\-–—\*]\s*)?(?:\([A-Ea-e]\)|[A-Ea-e][\)\.]|option\s+[A-Ea-e]\s*[:\.\-]?)\s+\S+.*$""",
        RegexOption.IGNORE_CASE
    )

    // Trailing MCQ option block glued onto the end of a question line (e.g., "... - 5? • A) 19 • B) 13" or "... - 5? * A) 19")
    private val TRAILING_MCQ_AFTER_QUESTION_REGEX = Regex(
        """(?<=[?।!])\s*(?:[•●○▪▫◦\-–—\*]\s*)?(?:\([A-Ea-e]\)|[A-Ea-e][\)\.]|option\s+[A-Ea-e]\s*[:\.\-]?)\s+.*$""",
        RegexOption.IGNORE_CASE
    )
    private val TRAILING_BULLET_MCQ_REGEX = Regex(
        """\s+[•●○▪▫◦]\s*(?:\([A-Ea-e]\)|[A-Ea-e][\)\.]|option\s+[A-Ea-e]\s*[:\.\-]?)\s+.*$""",
        RegexOption.IGNORE_CASE
    )
    private val TRAILING_MULTI_MCQ_REGEX = Regex(
        """\s+(?:\([A-Ea-e]\)|[A-Ea-e]\))\s+[^\n]{1,40}\s+(?:\([B-Eb-e]\)|[B-Eb-e]\))\s+.*$""",
        RegexOption.IGNORE_CASE
    )

    private val EMBEDDED_EQUATION_REGEX = Regex(
        """(?:(?<![a-zA-Z0-9])[-+]?\s*(?:(?:sin|cos|tan|log\d*|ln|sqrt|abs)\s*\([^)]+\)|[0-9a-zA-Z√π()\[\].\s]+(?:[+\-*/×÷^]\s*[0-9a-zA-Z√π()\[\].\s]+)*)\s*(?:=|<=|>=|≤|≥)\s*[-+]?\s*(?:(?:sin|cos|tan|log\d*|ln|sqrt|abs)\s*\([^)]+\)|[0-9a-zA-Z√π()\[\].\s]+(?:[+\-*/×÷^]\s*[0-9a-zA-Z√π()\[\].\s]+)*))""",
        RegexOption.IGNORE_CASE
    )

    private val EMBEDDED_FUNCTION_CALL_REGEX = Regex(
        """(?i)\b(?:det|inv|trace|transpose|rref|d/dx|integrate|lim|sum|product|ncr|npr|gcd|lcm|sin|cos|tan|cot|sec|csc|arcsin|arccos|arctan|log\d*|ln|sqrt|abs)\s*\([^)]+\)(?:\s*[+\-*/×÷^]\s*(?:(?:sin|cos|tan|log\d*|ln|sqrt|abs)\s*\([^)]+\)|[0-9a-zA-Z√π().]+))*"""
    )

    private val EMBEDDED_ARITHMETIC_REGEX = Regex(
        """(?<![a-zA-Z0-9.])[-+]?(?:\(\s*[-+]?\d+(?:\.\d+)?(?:\s*[+\-*/×÷^]\s*[-+]?\d+(?:\.\d+)?)+\s*\)|√\s*\(?\s*\d+(?:\.\d+)?\s*\)?|\d+(?:\.\d+)?)(?:\s*[+\-*/×÷^]\s*(?:\(\s*[-+]?\d+(?:\.\d+)?(?:\s*[+\-*/×÷^]\s*[-+]?\d+(?:\.\d+)?)+\s*\)|√\s*\(?\s*\d+(?:\.\d+)?\s*\)?|\d+(?:\.\d+)?))+"""
    )

    private val EMBEDDED_PERCENT_REGEX = Regex(
        """(?i)\b\d+(?:\.\d+)?\s*%\s*(?:of|का)\s*\d+(?:\.\d+)?\b"""
    )

    private val PURE_MATH_SPAN_ALLOWED_WORDS = setOf(
        "sin", "cos", "tan", "cot", "sec", "csc", "arcsin", "arccos", "arctan",
        "log", "ln", "sqrt", "det", "inv", "trace", "transpose", "rref",
        "lim", "sum", "product", "integrate", "ncr", "npr", "gcd", "lcm", "abs", "mod", "pi", "inf", "of"
    )

    private val WORD_PROBLEM_KEYWORDS = listOf(
        // Hindi Word Problem Keywords (कार्य, समय, चाल, लाभ, हानि, प्रतिशत, क्षेत्रमिति, प्रायिकता, मिश्रण, नाव-धारा)
        "काम", "दिन", "लोग", "आधा", "घंटे", "समय", "चाल", "दूरी", "किलोमीटर", "किमी", "मीटर", "गति", "ट्रेन", "रेलगाड़ी", "स्पीड", "प्लेटफार्म",
        "लाभ", "हानि", "प्रतिशत", "क्रय मूल्य", "विक्रय मूल्य", "अंकित मूल्य", "छूट", "बट्टा", "रुपये", "रुपए", "अनुपात", "समानुपात",
        "आयु", "उम्र", "वर्ष", "साल", "पिता", "पुत्र", "ब्याज", "मूलधन", "दर", "मिश्रधन", "साधारण", "चक्रवृद्धि",
        "कार्य", "क्षमता", "कार्यक्षमता", "टंकी", "नल", "पाइप", "मिलकर", "अकेला", "औसत", "संख्या", "गुणनफल", "योग", "अंतर", "शेषफल",
        "क्षेत्रफल", "परिमाप", "परिधि", "आयतन", "पृष्ठीय", "वक्र पृष्ठ", "त्रिज्या", "व्यास",
        "वृत्त", "आयत", "वर्ग", "त्रिभुज", "बेलन", "शंकु", "गोला", "गोले", "घन", "घनाभ",
        "नाव", "धारा", "शांत जल", "अनुकूल", "प्रतिकूल", "अनुप्रवाह", "उर्ध्वप्रवाह",
        "प्रायिकता", "संभावना", "पासा", "पासे", "सिक्का", "सिक्के", "गेंद", "गेंदें", "थैले", "ताश", "पत्ता", "पत्ते",
        "मिश्रण", "दूध", "पानी", "मिलाया", "मिलाएँ", "पृथ्थीकरण",
        "कितने", "कितना", "कितनी", "ज्ञात", "हल", "मान",
        // English Word Problem Keywords
        "work", "days", "men", "workers", "people", "hours", "together", "alone",
        "speed", "distance", "train", "platform", "bridge", "km/h", "kmph", "m/s",
        "profit", "loss", "cost price", "selling price", "marked price", "discount", "percent", "percentage",
        "ratio", "proportion", "age", "ages", "years", "interest", "principal", "rate", "simple interest", "compound interest",
        "average", "mean", "sum", "difference", "product", "remainder", "tank", "pipe", "cistern",
        "area", "perimeter", "circumference", "volume", "surface area", "radius", "diameter",
        "circle", "rectangle", "square", "triangle", "cylinder", "cone", "sphere", "cube", "cuboid",
        "boat", "stream", "current", "upstream", "downstream", "still water",
        "probability", "chance", "dice", "die", "coin", "coins", "ball", "balls", "bag", "card", "cards", "deck",
        "mixture", "alligation", "milk", "water", "concentration", "cheaper", "dearer",
        "how many", "how much", "find", "calculate", "solve", "total"
    )

    private val PROBABILITY_CUE_KEYWORDS = listOf("प्रायिकता", "संभावना", "probability", "chance")
    private val PROBABILITY_OBJECT_KEYWORDS = listOf("पासा", "पासे", "सिक्का", "सिक्के", "ताश", "पत्ता", "पत्ते", "dice", "die", "coin", "coins", "card", "cards", "deck")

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

        // Reject short UI card headings like "3×3 सारणिक", "3×3 Determinant", "3-गुणनखंड विस्तार", "3-चर रैखिक निकाय"
        val pureHeadingRegex = Regex(
            """^\d+\s*[×xX]\s*\d+\s+(सारणिक|व्युत्क्रम|आव्यूह|रैखिक\s*निकाय|determinant|inverse|matrix|linear\s+system|system)\s*$""" +
                """|^\d+[-\s]+(गुणनखंड\s*विस्तार|चर\s*रैखिक\s*निकाय|factor\s+poly|var\s+system|step|चरण)[\w\s\u0900-\u097F]*$""",
            RegexOption.IGNORE_CASE
        )
        if (pureHeadingRegex.matches(trimmed)) return false

        val hasDigits = trimmed.any { it.isDigit() || it in '\u0966'..'\u096F' }

        // 1. Check for Word Problem Patterns (Hindi / English with numbers and boundary-safe topic keywords)
        val hasWordProblemKeyword = WORD_PROBLEM_KEYWORDS.any { kw ->
            containsBoundaryAware(lower, trimmed, kw)
        }
        if (hasWordProblemKeyword && hasDigits) {
            return true
        }

        // 1b. Digit-less classical probability problems (e.g., "एक पासा फेंकने पर सम संख्या आने की प्रायिकता", "Probability of getting an ace from a deck of cards")
        val hasProbCue = PROBABILITY_CUE_KEYWORDS.any { containsBoundaryAware(lower, trimmed, it) }
        val hasProbObj = PROBABILITY_OBJECT_KEYWORDS.any { containsBoundaryAware(lower, trimmed, it) }
        if (hasProbCue && hasProbObj) {
            return true
        }

        // 2. Questions containing numbers and interrogatives ("कितने दिन", "what is", "?")
        if (hasDigits && (trimmed.contains("?") || trimmed.contains("कितने") || trimmed.contains("कितना") ||
                    containsBoundaryAware(lower, trimmed, "how many") ||
                    containsBoundaryAware(lower, trimmed, "how much") ||
                    containsBoundaryAware(lower, trimmed, "find") ||
                    containsBoundaryAware(lower, trimmed, "मान"))
        ) {
            return true
        }

        val mathFunctionRegex = Regex(
            """(?i)\b(d/dx|lim|sin|cos|tan|cot|sec|csc|arcsin|arccos|arctan|log\d*|ln|sqrt|det|inv|trace|rref|ncr|npr|integrate|sum|product)\s*\(|\b(derivative|integral|matrix|अवकलन|समाकलन)\b"""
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

    private fun containsBoundaryAware(lower: String, original: String, keyword: String): Boolean {
        if (keyword.isEmpty()) return false
        val isAscii = keyword.all { it.code < 128 }
        return if (isAscii) {
            if (keyword.contains(" ") || keyword.contains("/")) {
                lower.contains(keyword)
            } else {
                Regex("""(?<![a-zA-Z0-9])${Regex.escape(keyword)}(?![a-zA-Z0-9])""").containsMatchIn(lower)
            }
        } else {
            Regex("""(?<![\u0900-\u097F])${Regex.escape(keyword)}(?![\u0900-\u097F])""").containsMatchIn(original)
        }
    }

    /**
     * Detects whether a single line is a Multiple-Choice Quiz option (e.g. `"• A) 19"`, `"(B) ₹1,800"`).
     */
    fun isMcqOptionLine(line: String): Boolean {
        val t = line.trim()
        if (t.isBlank() || t.length > 90) return false
        return MCQ_OPTION_LINE_REGEX.matches(t)
    }

    /**
     * Strips trailing MCQ option noise glued onto a question (e.g. `"12 + 24 ÷ 4 × 2 - 5? • A) 19"` -> `"12 + 24 ÷ 4 × 2 - 5?"`).
     */
    fun stripTrailingMcqOptions(raw: String): String {
        var text = raw.trim()
        text = text.replace(TRAILING_MCQ_AFTER_QUESTION_REGEX, "").trim()
        text = text.replace(TRAILING_BULLET_MCQ_REGEX, "").trim()
        text = text.replace(TRAILING_MULTI_MCQ_REGEX, "").trim()
        return text
    }

    /**
     * Normalizes and cleans raw OCR or Accessibility text into a standardized math formula string.
     */
    fun normalize(raw: String): String {
        var text = raw.replace("\n", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        // 0. Strip trailing MCQ options BEFORE any bullet-to-multiply conversion (fixes "? • A) 19" -> "? * A) 19")
        text = stripTrailingMcqOptions(text)

        // 0b. Strip stray leading list bullets (•, ●, ○, ▪, ▫)
        text = text.replace(Regex("""^[•●○▪▫◦]+\s*"""), "").trim()

        // 1. Strip leading numbering and labels (e.g. "Q1. ", "12) ", "(a) ", "प्रश्न 1: ")
        text = text.replace(LEADING_NUMBERING, "")

        // 2. Strip leading conversational/question prefixes (loop up to 2x for "Q1. Solve for x: ...")
        repeat(2) {
            val stripped = text.replace(QUESTION_PREFIXES, "").trim()
            if (stripped.isNotBlank() && stripped != text) {
                text = stripped
            }
        }

        // 3. Normalize Multilingual / Indic Numerals (Bengali, Hindi/Devanagari, Tamil, Urdu/Arabic)
        text = normalizeIndicNumerals(text)

        // 4. Normalize Unicode math symbols (preserve square brackets for matrix notation like det([1,2;3,4]))
        //    Only convert '•'/'·' to '*' when sandwiched between real math operands (NEVER list bullets!).
        val isMatrixSyntax = Regex("""(?i)\b(det|inv|trace|transpose|rref)\s*\(|\[[^\]]*;[^\]]*\]""").containsMatchIn(text)
        text = text
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace("—", "-")
            .replace("–", "-")
            .replace(Regex("""(?<=[\d\)a-zA-Z])\s*[•·]\s*(?=[\d\(a-zA-Z](?!\)))"""), "*")
            .replace(Regex("""[•●○▪▫◦]"""), " ")
            .replace(Regex("""\s+"""), " ")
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
     * Extracts a clean, standalone mathematical equation or expression embedded inside a noisy line
     * (e.g., `"Q1. Solve 2x + 5 = 15 for x"` -> `"2x + 5 = 15"`,
     * `"यदि 3x - 7 = 14 है तो x का मान ज्ञात करें"` -> `"3x - 7 = 14"`,
     * `"25 × 4 + 10 = ? (CBSE 2024)"` -> `"25 * 4 + 10"`).
     * Returns `null` for plain prose sentences without a genuine symbolic math expression.
     */
    fun extractCleanMathFromLine(raw: String): String? {
        return extractCandidateMathSpans(raw).firstOrNull()
    }

    /**
     * Returns an ordered list of clean symbolic math candidates extracted from [raw]
     * (highest-confidence equations first, followed by math function calls, arithmetic, and percentages).
     * Strictly rejects dates, times, phone numbers, URLs, and plain non-math prose.
     */
    fun extractCandidateMathSpans(raw: String): List<String> {
        val trimmed = raw.replace("\n", " ").replace(Regex("""\s+"""), " ").trim()
        if (trimmed.length < 2 || trimmed.length > 600) return emptyList()
        if (DATE_PATTERN.matcher(trimmed).matches() ||
            TIME_PATTERN.matcher(trimmed).matches() ||
            PHONE_PATTERN.matcher(trimmed).matches() ||
            SIMPLE_BULLET.matcher(trimmed).matches()
        ) {
            return emptyList()
        }

        val results = LinkedHashSet<String>()

        // 1. Strip both leading & trailing prompt noise from normalized text
        val normalized = normalize(trimmed)
        val stripped = stripTrailingInstructionNoise(normalized)
        if (isCleanSymbolicMathCandidate(stripped)) {
            results.add(stripped)
        }
        if (isCleanSymbolicMathCandidate(normalized)) {
            results.add(normalized)
        }

        // Normalize Indic digits & math symbols on the full string for span scanning
        val scanBase = normalizeIndicNumerals(trimmed)
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace("—", "-")
            .replace("–", "-")
            .replace("²", "^2")
            .replace("³", "^3")
            .replace("⁴", "^4")
            .replace("⁵", "^5")

        // 2. Embedded algebraic / numeric equations (`LHS = RHS`)
        EMBEDDED_EQUATION_REGEX.findAll(scanBase)
            .map { cleanExtractedSpan(it.value) }
            .filter { isCleanSymbolicMathCandidate(it) }
            .sortedByDescending { it.length }
            .forEach { results.add(it) }

        // 3. Embedded math function calls (`sin(30) + cos(60)`, `det([1,2;3,4])`, `sqrt(144)`)
        EMBEDDED_FUNCTION_CALL_REGEX.findAll(scanBase)
            .map { cleanExtractedSpan(it.value) }
            .filter { isCleanSymbolicMathCandidate(it) }
            .sortedByDescending { it.length }
            .forEach { results.add(it) }

        // 4. Embedded percentage expressions (`15% of 240`)
        EMBEDDED_PERCENT_REGEX.findAll(scanBase)
            .map { it.value.trim() }
            .filter { it.isNotBlank() }
            .forEach { results.add(it) }

        // 5. Embedded arithmetic expressions (`(25 + 15) * 4`, `12^2 - 44`)
        EMBEDDED_ARITHMETIC_REGEX.findAll(scanBase)
            .map { cleanExtractedSpan(it.value) }
            .filter { candidate ->
                !DATE_PATTERN.matcher(candidate).matches() &&
                    !PHONE_PATTERN.matcher(candidate).matches() &&
                    isCleanSymbolicMathCandidate(candidate)
            }
            .sortedByDescending { it.length }
            .forEach { results.add(it) }

        return results.toList()
    }

    private fun stripTrailingInstructionNoise(input: String): String {
        var cur = input.trim()
        repeat(2) {
            val next = cur.replace(TRAILING_INSTRUCTION_NOISE, "").trim()
                .replace(Regex("""=\s*[\?_]+$"""), "").trim()
                .replace(Regex("""[,\.\?\:\;]+$"""), "").trim()
            if (next.isNotBlank() && next != cur) {
                cur = next
            }
        }
        return cur
    }

    private fun cleanExtractedSpan(span: String): String {
        var s = span.trim()
            .replace(Regex("""=\s*[\?_]+$"""), "").trim()
            .replace(Regex("""^[,.;:]+|[,.;:?]+$"""), "").trim()
        // Balance unmatched outer parentheses/brackets left over from surrounding prose like "(2x + 5 = 15)"
        while (s.startsWith("(") && s.endsWith(")") && hasBalancedParens(s.substring(1, s.length - 1))) {
            s = s.substring(1, s.length - 1).trim()
        }
        val openCount = s.count { it == '(' }
        val closeCount = s.count { it == ')' }
        if (closeCount > openCount && s.endsWith(")")) {
            s = s.dropLast(closeCount - openCount).trim()
        } else if (openCount > closeCount && s.startsWith("(")) {
            s = s.drop(openCount - closeCount).trim()
        }
        return normalize(s)
    }

    private fun hasBalancedParens(s: String): Boolean {
        var depth = 0
        for (ch in s) {
            if (ch == '(') depth++
            else if (ch == ')') {
                depth--
                if (depth < 0) return false
            }
        }
        return depth == 0
    }

    private fun isCleanSymbolicMathCandidate(candidate: String): Boolean {
        val s = candidate.trim()
        if (s.length < 2 || s.length > 180) return false
        if (s.contains('?')) return false
        if (!hasBalancedParens(s)) return false
        if (DATE_PATTERN.matcher(s).matches() ||
            TIME_PATTERN.matcher(s).matches() ||
            PHONE_PATTERN.matcher(s).matches()
        ) return false
        // Reject Devanagari prose mixed into a symbolic span
        if (s.any { it in '\u0900'..'\u0965' || it in '\u0970'..'\u097F' }) return false

        // Must contain at least one digit or math constant/variable AND a real math operator or function call
        val hasDigits = s.any { it.isDigit() }
        val hasMathFunc = Regex("""(?i)\b(?:sin|cos|tan|cot|sec|csc|log\d*|ln|sqrt|det|inv|trace|transpose|rref|d/dx|integrate|lim|sum|product|ncr|npr|gcd|lcm|abs)\s*\(""").containsMatchIn(s)
        val hasOp = Regex("""[+*×÷^=√π∫≤≥<>]|(?<=[\d\)\]])\s*[-/]\s*(?=[\d\(\[a-zA-Z])|(?<![a-zA-Z])[xyzXYZ]\s*[-/]\s*(?=[\d\(\[xyzXYZ](?![a-zA-Z]))""").containsMatchIn(s)
        if (!hasOp && !hasMathFunc) return false
        if (!hasDigits && !hasMathFunc) return false

        // Reject if it contains regular English prose words (2+ letter words outside math functions)
        val nonMathWords = Regex("""[a-zA-Z]{2,}""").findAll(s).count { match ->
            match.value.lowercase() !in PURE_MATH_SPAN_ALLOWED_WORDS
        }
        return nonMathWords == 0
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
        return stripThousandsCommasSafely(sb.toString())
    }

    /**
     * Strips ONLY genuine thousands grouping commas (Western `1,000,000` or Indian `1,23,456`)
     * while preserving structural commas inside matrices (`det([1,2,3; 0,4,5; 1,0,6])`)
     * and multi-argument math functions (`nCr(5,2)`, `integrate(x^2,0,2)`, `sum(k,1,10)`).
     */
    private fun stripThousandsCommasSafely(input: String): String {
        if (!input.contains(",")) return input
        // Preserve commas inside matrix brackets [...] or multi-arg math functions
        val protectedCallRegex = Regex(
            """(?i)\b(?:det|inv|trace|transpose|rref|ncr|npr|c|p|integrate|sum|product|gcd|lcm)\s*\("""
        )
        val out = StringBuilder(input.length)
        var i = 0
        var bracketDepth = 0
        val protectedParenDepths = ArrayDeque<Int>()
        var parenDepth = 0

        while (i < input.length) {
            val ch = input[i]
            if (ch == '[') {
                bracketDepth++
                out.append(ch)
                i++
                continue
            }
            if (ch == ']') {
                if (bracketDepth > 0) bracketDepth--
                out.append(ch)
                i++
                continue
            }
            if (ch == '(') {
                parenDepth++
                // Check if this '(' belongs to a protected multi-arg math function
                val prefix = input.substring(0, i + 1)
                if (protectedCallRegex.findAll(prefix).any { it.range.last == i }) {
                    protectedParenDepths.addLast(parenDepth)
                }
                out.append(ch)
                i++
                continue
            }
            if (ch == ')') {
                if (protectedParenDepths.lastOrNull() == parenDepth) {
                    protectedParenDepths.removeLast()
                }
                if (parenDepth > 0) parenDepth--
                out.append(ch)
                i++
                continue
            }

            if (ch == ',' && bracketDepth == 0 && protectedParenDepths.isEmpty() && i > 0 && input[i - 1].isDigit()) {
                val rest = input.substring(i + 1)
                // Match Western thousands: ,ddd(?!d) or Indian thousands: ,dd,ddd(?!d)
                val isWesternGroup = Regex("""^\d{3}(?:,\d{3})*(?!\d)""").containsMatchIn(rest)
                val isIndianGroup = Regex("""^\d{2}(?:,\d{2})*,\d{3}(?!\d)""").containsMatchIn(rest)
                if (isWesternGroup || isIndianGroup) {
                    i++
                    continue
                }
            }
            out.append(ch)
            i++
        }
        return out.toString()
    }

    /**
     * Extracts mathematical candidate segments from a large block of text without breaking
     * matrix notation (`det([1,2,3; 0,4,5; 1,0,6])`), multi-arg functions (`nCr(5,2)`),
     * thousands separators (`1,000 + 2,500`), or semicolon-joined equation systems (`x+y=5; x-y=1`).
     */
    fun extractAllMathExpressions(rawText: String): List<String> {
        val candidates = mutableListOf<String>()

        for (rawLine in rawText.lines()) {
            val trimmedLine = rawLine.trim()
            if (trimmedLine.isBlank()) continue

            // Keep semicolon- or comma-separated linear systems intact as one candidate
            if (isSemicolonEquationSystem(trimmedLine) || isCommaEquationSystem(trimmedLine)) {
                if (isLikelyMathExpression(trimmedLine)) {
                    candidates.add(normalize(trimmedLine))
                }
                continue
            }

            val segments = splitTopLevelMathSegments(trimmedLine)
            for (seg in segments) {
                val trimmed = seg.trim()
                if (trimmed.isNotBlank() && isLikelyMathExpression(trimmed)) {
                    candidates.add(normalize(trimmed))
                }
            }
        }

        return candidates.filter { it.length >= 2 }.distinct()
    }

    private fun isSemicolonEquationSystem(line: String): Boolean {
        if (!line.contains(';')) return false
        val parts = splitTopLevel(line, ';')
        return parts.size in 2..4 && parts.all { part ->
            val p = part.trim()
            p.contains('=') && p.any { it.isLetter() }
        }
    }

    private fun isCommaEquationSystem(line: String): Boolean {
        if (!line.contains(',')) return false
        if (line.contains('^') || line.contains('²') || line.contains('³')) return false
        val parts = splitTopLevel(line, ',')
        if (parts.size !in 2..4) return false
        val varRegex = Regex("""(?<![a-zA-Z])[a-zA-Z](?![a-zA-Z])""")
        val allVars = mutableSetOf<Char>()
        for (part in parts) {
            val p = part.trim()
            if (!p.contains('=')) return false
            val varsInPart = varRegex.findAll(p).map { it.value.lowercase()[0] }.toSet()
            if (varsInPart.isEmpty()) return false
            allVars.addAll(varsInPart)
        }
        return allVars.size >= 2
    }

    private fun splitTopLevel(text: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var parenDepth = 0
        var bracketDepth = 0
        var braceDepth = 0
        for (i in text.indices) {
            val ch = text[i]
            when (ch) {
                '(' -> parenDepth++
                ')' -> if (parenDepth > 0) parenDepth--
                '[' -> bracketDepth++
                ']' -> if (bracketDepth > 0) bracketDepth--
                '{' -> braceDepth++
                '}' -> if (braceDepth > 0) braceDepth--
            }
            if (ch == delimiter && parenDepth == 0 && bracketDepth == 0 && braceDepth == 0) {
                result.add(current.toString())
                current.clear()
            } else {
                current.append(ch)
            }
        }
        if (current.isNotEmpty()) result.add(current.toString())
        return result
    }

    private fun splitTopLevelMathSegments(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var parenDepth = 0
        var bracketDepth = 0
        var braceDepth = 0

        for (i in line.indices) {
            val ch = line[i]
            when (ch) {
                '(' -> parenDepth++
                ')' -> if (parenDepth > 0) parenDepth--
                '[' -> bracketDepth++
                ']' -> if (bracketDepth > 0) bracketDepth--
                '{' -> braceDepth++
                '}' -> if (braceDepth > 0) braceDepth--
            }

            val atTopLevel = parenDepth == 0 && bracketDepth == 0 && braceDepth == 0
            if (atTopLevel && (ch == ';' || ch == ',')) {
                // Never split a thousands separator comma like 1,000 or 1,23,456
                if (ch == ',' && i > 0 && line[i - 1].isDigit()) {
                    val rest = line.substring(i + 1)
                    val isThousands = Regex("""^\d{3}(?:,\d{3})*(?!\d)""").containsMatchIn(rest) ||
                        Regex("""^\d{2}(?:,\d{2})*,\d{3}(?!\d)""").containsMatchIn(rest)
                    if (isThousands) {
                        current.append(ch)
                        continue
                    }
                }
                result.add(current.toString())
                current.clear()
            } else {
                current.append(ch)
            }
        }
        if (current.isNotEmpty()) {
            result.add(current.toString())
        }
        return result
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
            .replace(Regex("""\bsqrt\b""", RegexOption.IGNORE_CASE), "\\\\sqrt")
            .replace(Regex("""\bpi\b""", RegexOption.IGNORE_CASE), "\\\\pi")
            .replace(Regex("""\b(?:infinity|inf)\b""", RegexOption.IGNORE_CASE), "\\\\infty")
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
