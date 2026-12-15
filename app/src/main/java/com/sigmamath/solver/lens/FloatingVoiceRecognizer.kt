package com.sigmamath.solver.lens

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.sigmamath.solver.core.util.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

sealed class VoiceState {
    object Idle : VoiceState()
    object Starting : VoiceState()
    object Listening : VoiceState()
    data class Success(val recognizedText: String) : VoiceState()
    data class Error(val message: String, val isOfflinePackIssue: Boolean = false) : VoiceState()
}

/**
 * On-Device Push-to-Talk Voice Assistant Helper:
 * - Privacy-first push-to-talk speech-to-text with auto-silence timeout
 * - Bilingual (English + Hindi Devanagari & Hinglish) Spoken Number-Word to Digit conversion
 * - Live normalized math preview (`normalizedPartialText`) while speaking
 */
class FloatingVoiceRecognizer(private val context: Context) {
    private var speechRecognizer: SpeechRecognizer? = null
    private val _voiceState = MutableStateFlow<VoiceState>(VoiceState.Idle)
    val voiceState: StateFlow<VoiceState> = _voiceState.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _normalizedPartialText = MutableStateFlow("")
    val normalizedPartialText: StateFlow<String> = _normalizedPartialText.asStateFlow()

    @Volatile
    private var currentSessionId = 0L

    private val mainHandler = Handler(Looper.getMainLooper())
    private var stopTimeoutRunnable: Runnable? = null

    private fun cancelStopTimeout() {
        stopTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        stopTimeoutRunnable = null
    }

    fun hasAudioPermission(): Boolean {
        return hasAudioPermission(context)
    }

    companion object {
        fun hasAudioPermission(context: Context): Boolean {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        }

        /**
         * Opens Android's Offline Speech Recognition / Voice Input settings screen directly
         * with graceful fallbacks across OEMs so users can download Hindi/English offline packs.
         */
        fun openOfflineSpeechSettings(context: Context): Boolean {
            val candidates = listOf(
                Intent().apply {
                    component = ComponentName(
                        "com.google.android.googlequicksearchbox",
                        "com.google.android.voicesearch.greco3.languagepack.InstallActivity"
                    )
                },
                Intent("android.settings.VOICE_INPUT_SETTINGS"),
                Intent(Settings.ACTION_INPUT_METHOD_SETTINGS),
                Intent(Settings.ACTION_LOCALE_SETTINGS),
                Intent(Settings.ACTION_SETTINGS)
            )
            for (intent in candidates) {
                try {
                    if (context !is Activity) {
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (intent.resolveActivity(context.packageManager) != null) {
                        context.startActivity(intent)
                        return true
                    }
                } catch (_: Exception) {
                    // Try next fallback settings screen
                }
            }
            return false
        }

        private val ENGLISH_UNITS = mapOf(
            "zero" to 0L, "oh" to 0L, "one" to 1L, "two" to 2L, "three" to 3L,
            "four" to 4L, "five" to 5L, "six" to 6L, "seven" to 7L, "eight" to 8L, "nine" to 9L,
            "ten" to 10L, "eleven" to 11L, "twelve" to 12L, "thirteen" to 13L, "fourteen" to 14L,
            "fifteen" to 15L, "sixteen" to 16L, "seventeen" to 17L, "eighteen" to 18L, "nineteen" to 19L
        )

        private val ENGLISH_TENS = mapOf(
            "twenty" to 20L, "thirty" to 30L, "forty" to 40L, "fourty" to 40L,
            "fifty" to 50L, "sixty" to 60L, "seventy" to 70L, "eighty" to 80L, "ninety" to 90L
        )

        private val ENGLISH_SCALES = mapOf(
            "hundred" to 100L, "thousand" to 1000L, "lakh" to 100000L, "million" to 1000000L
        )

        // Complete Hindi Devanagari number dictionary (0..100 + common spelling variants)
        private val HINDI_NUMBERS = mapOf(
            "शून्य" to 0L, "जीरो" to 0L, "ज़िरो" to 0L,
            "एक" to 1L, "दो" to 2L, "तीन" to 3L, "चार" to 4L,
            "पांच" to 5L, "पाँच" to 5L, "छह" to 6L, "छः" to 6L, "छे" to 6L,
            "सात" to 7L, "आठ" to 8L, "नौ" to 9L, "दस" to 10L,
            "ग्यारह" to 11L, "बारह" to 12L, "तेरह" to 13L, "चौदह" to 14L, "पंद्रह" to 15L, "पन्द्रह" to 15L,
            "सोलह" to 16L, "सत्रह" to 17L, "अठारह" to 18L, "अट्ठारह" to 18L, "उन्नीस" to 19L, "बीस" to 20L,
            "इक्कीस" to 21L, "बाईस" to 22L, "तेईस" to 23L, "चौबीस" to 24L, "पच्चीस" to 25L,
            "छब्बीस" to 26L, "सत्ताईस" to 27L, "अट्ठाईस" to 28L, "उनतीस" to 29L, "तीस" to 30L,
            "इकतीस" to 31L, "बत्तीस" to 32L, "तैंतीस" to 33L, "चौंतीस" to 34L, "पैंतीस" to 35L,
            "छत्तीस" to 36L, "सैंतीस" to 37L, "अड़तीस" to 38L, "उनतालीस" to 39L, "चालीस" to 40L,
            "इकतालीस" to 41L, "बयालीस" to 42L, "तैंतालीस" to 43L, "चवालीस" to 44L, "पैंतालीस" to 45L,
            "छियालीस" to 46L, "सैंतालीस" to 47L, "अड़तालीस" to 48L, "उनचास" to 49L, "पचास" to 50L,
            "इक्यावन" to 51L, "बावन" to 52L, "तिरपन" to 53L, "चौवन" to 54L, "पचपन" to 55L,
            "छप्पन" to 56L, "सत्तावन" to 57L, "अट्ठावन" to 58L, "उनसठ" to 59L, "साठ" to 60L,
            "इकसठ" to 61L, "बासठ" to 62L, "तिरसठ" to 63L, "चौंसठ" to 64L, "पैंसठ" to 65L,
            "छियासठ" to 66L, "सड़सठ" to 67L, "अड़सठ" to 68L, "उनहत्तर" to 69L, "सत्तर" to 70L,
            "इकहत्तर" to 71L, "बहत्तर" to 72L, "तिहत्तर" to 73L, "चौहत्तर" to 74L, "पचहत्तर" to 75L,
            "छिहत्तर" to 76L, "सतहत्तर" to 77L, "अठहत्तर" to 78L, "उनासी" to 79L, "अस्सी" to 80L,
            "इक्यासी" to 81L, "बयासी" to 82L, "तिरासी" to 83L, "चौरासी" to 84L, "पचासी" to 85L,
            "छियासी" to 86L, "सत्तासी" to 87L, "अट्ठासी" to 88L, "नवासी" to 89L, "नब्बे" to 90L,
            "इक्यानवे" to 91L, "बानवे" to 92L, "तिरानवे" to 93L, "चौरानवे" to 94L, "पचानवे" to 95L,
            "छियानवे" to 96L, "सत्तानवे" to 97L, "अट्ठानवे" to 98L, "निन्यानवे" to 99L
        )

        private val HINDI_SCALES = mapOf(
            "सौ" to 100L, "हजार" to 1000L, "हज़ार" to 1000L, "लाख" to 100000L
        )

        // Common Hinglish number words (excluding "do" unless in math context to avoid English verb collision)
        private val HINGLISH_NUMBERS = mapOf(
            "shunya" to 0L, "ek" to 1L, "teen" to 3L, "chaar" to 4L, "char" to 4L,
            "paanch" to 5L, "panch" to 5L, "chhah" to 6L, "chhe" to 6L,
            "saat" to 7L, "aath" to 8L, "nau" to 9L, "das" to 10L,
            "gyarah" to 11L, "barah" to 12L, "terah" to 13L, "chaudah" to 14L,
            "pandrah" to 15L, "solah" to 16L, "satrah" to 17L, "atharah" to 18L,
            "unnis" to 19L, "bees" to 20L, "pachis" to 25L, "tees" to 30L,
            "chalis" to 40L, "pachas" to 50L, "sattar" to 70L, "assi" to 80L, "nabbe" to 90L
        )

        private val HINGLISH_SCALES = mapOf(
            "sau" to 100L, "hazaar" to 1000L, "hazar" to 1000L
        )

        private fun normalizeDevanagariDigits(input: String): String {
            val sb = StringBuilder(input.length)
            for (ch in input) {
                if (ch in '\u0966'..'\u096F') {
                    sb.append(('0'.code + (ch.code - '\u0966'.code)).toChar())
                } else {
                    sb.append(ch)
                }
            }
            return sb.toString()
        }

        private fun isNumberToken(token: String): Boolean {
            return token in ENGLISH_UNITS || token in ENGLISH_TENS || token in ENGLISH_SCALES ||
                token in HINDI_NUMBERS || token in HINDI_SCALES ||
                token in HINGLISH_NUMBERS || token in HINGLISH_SCALES
        }

        /**
         * Converts English, Hindi Devanagari, and Hinglish spoken number phrases (including compound
         * numbers like "one hundred forty four", "twenty five", "दो सौ पचास", and decimals like
         * "three point five" / "तीन दशमलव पांच") into clean numeric digits while preserving prose words.
         */
        fun convertSpokenNumbersToDigits(input: String): String {
            val tokens = input.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
            if (tokens.isEmpty()) return input

            val out = mutableListOf<String>()
            var i = 0

            while (i < tokens.size) {
                val t = tokens[i]

                // Handle hyphenated English compounds like "twenty-five"
                if (t.contains("-") && t.split("-").all { it in ENGLISH_TENS || it in ENGLISH_UNITS }) {
                    val subTokens = t.split("-")
                    var sum = 0L
                    for (sub in subTokens) {
                        sum += ENGLISH_TENS[sub] ?: ENGLISH_UNITS[sub] ?: 0L
                    }
                    out.add(sum.toString())
                    i++
                    continue
                }

                // Special contextual handling for Hinglish "do" (avoid altering English verb "do" in prose)
                if (t == "do") {
                    val next = tokens.getOrNull(i + 1)
                    val prev = tokens.getOrNull(i - 1)
                    val mathNeighbor = next in setOf("x", "y", "z", "+", "-", "*", "/", "=", "sau", "hazar", "hazaar", "गुणा", "प्लस") ||
                        prev in setOf("+", "-", "*", "/", "=", "बराबर", "प्लस", "माइनस")
                    if (mathNeighbor) {
                        // Treat as 2 (or 200 if followed by sau)
                        if (next in HINGLISH_SCALES) {
                            val scale = HINGLISH_SCALES[next]!!
                            out.add((2L * scale).toString())
                            i += 2
                        } else {
                            out.add("2")
                            i++
                        }
                        continue
                    }
                }

                if (!isNumberToken(t)) {
                    out.add(t)
                    i++
                    continue
                }

                // Parse a contiguous spoken number sequence (e.g., "one hundred forty four" or "दो सौ पचास")
                var total = 0L
                var current = 0L
                var consumed = 0

                while (i + consumed < tokens.size) {
                    val tok = tokens[i + consumed]
                    if (tok == "and" || tok == "और") {
                        // Allow "one hundred and five" ONLY if the next token is a number word
                        val peekNext = tokens.getOrNull(i + consumed + 1)
                        if (peekNext != null && isNumberToken(peekNext) && (total > 0L || current >= 100L)) {
                            consumed++
                            continue
                        } else {
                            break
                        }
                    }

                    val unitVal = ENGLISH_UNITS[tok] ?: HINDI_NUMBERS[tok] ?: HINGLISH_NUMBERS[tok]
                    val tensVal = ENGLISH_TENS[tok]
                    val scaleVal = ENGLISH_SCALES[tok] ?: HINDI_SCALES[tok] ?: HINGLISH_SCALES[tok]

                    when {
                        unitVal != null -> {
                            // Two standalone numbers like "two five" after a tens/unit without scale:
                            // e.g. "twenty five" -> current(20) + 5 = 25; but "two three" -> stop so separate tokens stay intact
                            if (current > 0L && current < 20L) break
                            if (current >= 20L && current % 10L != 0L) break
                            current += unitVal
                            consumed++
                        }
                        tensVal != null -> {
                            if (current > 0L && current < 100L) break
                            current += tensVal
                            consumed++
                        }
                        scaleVal != null -> {
                            if (scaleVal == 100L) {
                                current = if (current == 0L) 100L else current * 100L
                            } else {
                                total += (if (current == 0L) 1L else current) * scaleVal
                                current = 0L
                            }
                            consumed++
                        }
                        else -> break
                    }
                }

                if (consumed > 0) {
                    val intPart = (total + current).toString()
                    i += consumed

                    // Check for decimal marker ("point", "decimal", "दशमलव", "पॉइंट") followed by digit(s) or number words
                    val decTok = tokens.getOrNull(i)
                    if (decTok in setOf("point", "decimal", "दशमलव", "पॉइंट", "dot")) {
                        val fracBuilder = StringBuilder()
                        var j = i + 1
                        while (j < tokens.size) {
                            val ft = tokens[j]
                            val dVal = ENGLISH_UNITS[ft] ?: HINDI_NUMBERS[ft] ?: HINGLISH_NUMBERS[ft]
                            when {
                                dVal != null -> {
                                    fracBuilder.append(dVal.toString())
                                    j++
                                }
                                Regex("""^\d+$""").matches(ft) -> {
                                    fracBuilder.append(ft)
                                    j++
                                }
                                else -> break
                            }
                        }
                        if (fracBuilder.isNotEmpty()) {
                            out.add("$intPart.$fracBuilder")
                            i = j
                            continue
                        }
                    }

                    out.add(intPart)
                } else {
                    out.add(t)
                    i++
                }
            }

            // Also merge numeric token + decimal word + numeric token (e.g. "3 point 5" -> "3.5")
            val merged = mutableListOf<String>()
            var k = 0
            while (k < out.size) {
                if (k + 2 < out.size &&
                    Regex("""^\d+$""").matches(out[k]) &&
                    out[k + 1] in setOf("point", "decimal", "दशमलव", "पॉइंट", "dot") &&
                    Regex("""^\d+$""").matches(out[k + 2])
                ) {
                    merged.add("${out[k]}.${out[k + 2]}")
                    k += 3
                } else {
                    merged.add(out[k])
                    k++
                }
            }

            return merged.joinToString(" ")
        }

        fun normalizeVoiceMathInput(spoken: String): String {
            var res = normalizeDevanagariDigits(spoken).lowercase(Locale.ROOT)

            // 0. Spoken Hindi variable names -> standard Latin math variables
            res = res
                .replace(Regex("""(?U)(?<=^|\s)एक्स(?=\s|$)"""), "x")
                .replace(Regex("""(?U)(?<=^|\s)वाई(?=\s|$)"""), "y")
                .replace(Regex("""(?U)(?<=^|\s)(जेड|ज़ेड)(?=\s|$)"""), "z")

            // 1. Multi-word phrases and roots first (prevents partial word collisions; (?U) enables Devanagari \b)
            // Tag "square root of" / "cube root of" with temporary markers so we can wrap their arguments in (...)
            res = res.replace(Regex("""(?U)\b(square\s+root\s+of|स्क्वायर\s*रूट\s+ऑफ)\b""", RegexOption.IGNORE_CASE), " __SQRT_OF__ ")
                .replace(Regex("""(?U)\b(square\s+root|स्क्वायर\s*रूट|वर्गमूल)\b""", RegexOption.IGNORE_CASE), " __SQRT__ ")
                .replace(Regex("""(?U)\b(cube\s+root\s+of|क्यूब\s*रूट\s+ऑफ)\b""", RegexOption.IGNORE_CASE), " __CBRT_OF__ ")
                .replace(Regex("""(?U)\b(cube\s+root|क्यूब\s*रूट|घनमूल)\b""", RegexOption.IGNORE_CASE), " __CBRT__ ")
                .replace(Regex("""(?U)\b(percent\s+of|प्रतिशत\s+का)\b""", RegexOption.IGNORE_CASE), "% *")
                .replace(Regex("""\b(multiplied\s+by)\b""", RegexOption.IGNORE_CASE), "*")
                .replace(Regex("""\b(divided\s+by)\b""", RegexOption.IGNORE_CASE), "/")
                .replace(Regex("""\b(equal\s+to|is\s+equal\s+to)\b""", RegexOption.IGNORE_CASE), "=")
                .replace(Regex("""(?U)\b(to\s+the\s+power\s+of|to\s+the\s+power|raised\s+to|की\s+घात)\b""", RegexOption.IGNORE_CASE), "^")

            // 2. Convert spoken English/Hindi/Hinglish number words -> digits BEFORE context-aware math rules
            res = convertSpokenNumbersToDigits(res)

            // 3. Context-aware exponents:
            // - "squared" and "cubed" are unambiguous exponents.
            // - Bare "square" / "cube" become ^2 / ^3 ONLY when immediately preceded by a number, single variable, or ')'
            //   and NOT followed by geometry/word-problem nouns (e.g. "area of square side 5" stays intact!).
            res = res.replace(Regex("""\b(squared)\b""", RegexOption.IGNORE_CASE), "^2")
                .replace(Regex("""\b(cubed)\b""", RegexOption.IGNORE_CASE), "^3")
                .replace(
                    Regex("""(?<=\d|\b[a-zA-Z]|\))\s+\b(square)\b(?!\s+(?:side|of|with|has|whose|area|perimeter|feet|ft|meter|meters|m|cm|mm|km|inch|inches|unit|units)\b)""", RegexOption.IGNORE_CASE),
                    " ^2"
                )
                .replace(
                    Regex("""(?<=\d|\b[a-zA-Z]|\))\s+\b(cube)\b(?!\s+(?:side|of|with|has|whose|area|volume|edge|feet|ft|meter|meters|m|cm|mm|km|inch|inches|unit|units)\b)""", RegexOption.IGNORE_CASE),
                    " ^3"
                )
                .replace(Regex("""(?U)(?<=\d|\)|[a-zA-Z])\s+(स्क्वायर|वर्ग)(?=\s|$)"""), " ^2")
                .replace(Regex("""(?U)(?<=\d|\)|[a-zA-Z])\s+(क्यूब|घन)(?=\s|$)"""), " ^3")

            // 4. Mathematical operators with strict word boundaries
            // Context-aware "over" / "by": only convert to "/" when between numeric/variable math tokens
            // so phrases like "increased by 20 percent" or "decreased by 10" are preserved intact!
            res = res.replace(Regex("""\b(plus)\b""", RegexOption.IGNORE_CASE), "+")
                .replace(Regex("""\b(minus)\b""", RegexOption.IGNORE_CASE), "-")
                .replace(Regex("""\b(times|into)\b""", RegexOption.IGNORE_CASE), "*")
                .replace(Regex("""(?<=\d|\b[a-zA-Z]|\))\s+\b(over)\b\s+(?=\d|\(|[a-zA-Z]\b)""", RegexOption.IGNORE_CASE), " / ")
                .replace(Regex("""(?<=\d|\b[a-zA-Z]|\))\s+\b(by)\b\s+(?=\d|\(|[a-zA-Z]\b)""", RegexOption.IGNORE_CASE), " / ")
                .replace(Regex("""\b(equals)\b""", RegexOption.IGNORE_CASE), "=")

            // 5. Hindi math operator terms (Devanagari Unicode-aware)
            res = res.replace(Regex("""(?U)\b(प्लस|धन|जोड़)\b"""), "+")
                .replace(Regex("""(?U)\b(माइनस|ऋण|घटा|घटाव)\b"""), "-")
                .replace(Regex("""(?U)\b(गुणा|गुना)\b"""), "*")
                .replace(Regex("""(?U)\b(भाग|बटा|बटे)\b"""), "/")
                .replace(Regex("""(?U)\b(बराबर)\b"""), "=")

            // 6. Hindi math context "का" or "ka" (meaning 'of', e.g. 50 का 20% or 10 ka 5)
            // Strictly matched only between numeric/variable tokens to preserve Hindi prose words
            res = res.replace(Regex("""(?<=\d|%|\)|\b[a-zA-Z])\s*\bka\b\s*(?=\d|\(|[a-zA-Z]\b)""", RegexOption.IGNORE_CASE), " * ")
                .replace(Regex("""(?U)(?<=\d|%|\)|[a-z])\s*का\s*(?=\d|\(|[a-z])"""), " * ")

            // 6b. Spoken trig, log, factorial, and pi (English + Hindi Devanagari)
            res = res
                .replace(Regex("""(?U)(?<=^|\s)पाई(?=\s|$)"""), "pi")
                .replace(Regex("""(?<=\d|[+\-*/=(])\s*\bpie\b""", RegexOption.IGNORE_CASE), " pi")
                .replace(Regex("""(?U)(?<=\d|\))\s*(?:factorial|फैक्टोरियल|फ़ैक्टोरियल)(?=\s|$)""", RegexOption.IGNORE_CASE), "!")
                .replace(Regex("""(?U)\b(?:natural\s+log\s+of|natural\s+log|नेचुरल\s+लॉग)\s+(\([^)]+\)|[0-9a-zA-Z.]+)""", RegexOption.IGNORE_CASE)) { m ->
                    val arg = m.groupValues[1].trim()
                    if (arg.startsWith("(") && arg.endsWith(")")) "ln$arg" else "ln($arg)"
                }
                .replace(Regex("""(?U)(?:\b(?:sine|sin)\s+(?:of\s+)?|(?<=^|\s)साइन\s+)(\([^)]+\)|[0-9a-zA-Z.]+)""", RegexOption.IGNORE_CASE)) { m ->
                    val arg = m.groupValues[1].trim()
                    if (arg.startsWith("(") && arg.endsWith(")")) "sin$arg" else "sin($arg)"
                }
                .replace(Regex("""(?U)(?:\b(?:cosine|cos)\s+(?:of\s+)?|(?<=^|\s)कॉस\s+)(\([^)]+\)|[0-9a-zA-Z.]+)""", RegexOption.IGNORE_CASE)) { m ->
                    val arg = m.groupValues[1].trim()
                    if (arg.startsWith("(") && arg.endsWith(")")) "cos$arg" else "cos($arg)"
                }
                .replace(Regex("""(?U)(?:\b(?:tangent|tan)\s+(?:of\s+)?|(?<=^|\s)टैन\s+)(\([^)]+\)|[0-9a-zA-Z.]+)""", RegexOption.IGNORE_CASE)) { m ->
                    val arg = m.groupValues[1].trim()
                    if (arg.startsWith("(") && arg.endsWith(")")) "tan$arg" else "tan($arg)"
                }
                .replace(Regex("""(?U)(?:\blog\s+(?:of\s+)?|(?<=^|\s)लॉग\s+)(\([^)]+\)|[0-9a-zA-Z.]+)""", RegexOption.IGNORE_CASE)) { m ->
                    val arg = m.groupValues[1].trim()
                    if (arg.startsWith("(") && arg.endsWith(")")) "log$arg" else "log($arg)"
                }
                .replace(Regex("""\bln\s+(?:of\s+)?(\([^)]+\)|[0-9a-zA-Z.]+)""", RegexOption.IGNORE_CASE)) { m ->
                    val arg = m.groupValues[1].trim()
                    if (arg.startsWith("(") && arg.endsWith(")")) "ln$arg" else "ln($arg)"
                }

            // 7. Restore root markers with clean parentheses:
            //    "__SQRT_OF__ 16 + 9" -> "sqrt(16 + 9)"
            //    "__SQRT__ 16" -> "sqrt(16)"
            res = res.replace(Regex("""\s+"""), " ").trim()
            res = wrapRootMarker(res, "__SQRT_OF__", "sqrt", captureCompound = true)
            res = wrapRootMarker(res, "__CBRT_OF__", "cbrt", captureCompound = true)
            res = wrapRootMarker(res, "__SQRT__", "sqrt", captureCompound = false)
            res = wrapRootMarker(res, "__CBRT__", "cbrt", captureCompound = false)

            // Clean up repeated spaces
            res = res.replace(Regex("""\s+"""), " ").trim()
            return res
        }

        private fun wrapRootMarker(
            input: String,
            marker: String,
            fnName: String,
            captureCompound: Boolean
        ): String {
            val pattern = if (captureCompound) {
                // Captures the math expression after "square root of" up to '=' / '<' / '>' / another root marker / end
                Regex("""${Regex.escape(marker)}\s+([^=<>]+?)(?=\s*(?:[=<>]|__SQRT|__CBRT|$))""")
            } else {
                // Captures a single term (parenthesized group, number, variable with optional exponent)
                Regex("""${Regex.escape(marker)}\s+(\([^)]+\)|[0-9a-zA-Z.]+(?:\^[0-9a-zA-Z.]+)?)""")
            }
            return input.replace(pattern) { mr ->
                val inner = mr.groupValues[1].trim()
                if (inner.startsWith("(") && inner.endsWith(")")) "$fnName$inner" else "$fnName($inner)"
            }.replace(marker, fnName)
        }
    }

    @Volatile
    private var activeIsHindi: Boolean = false

    fun startListening(isHindi: Boolean = (Locale.getDefault().language == "hi")) {
        if (_voiceState.value is VoiceState.Starting || _voiceState.value is VoiceState.Listening) {
            return
        }

        activeIsHindi = isHindi

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _voiceState.value = VoiceState.Error(
                message = if (isHindi) "इस डिवाइस पर ऑफ़लाइन वॉइस पहचान उपलब्ध नहीं है। सेटिंग्स से वॉइस पैक जांचें।"
                else "Offline speech recognition is not available. Check voice input settings.",
                isOfflinePackIssue = true
            )
            return
        }

        if (!hasAudioPermission()) {
            _voiceState.value = VoiceState.Error(
                if (isHindi) "माइक्रोफ़ोन अनुमति आवश्यक है। कृपया ऑडियो अनुमति दें।"
                else "Record audio permission required. Please allow microphone access."
            )
            return
        }

        try {
            destroy()
            val sessionId = ++currentSessionId
            activeIsHindi = isHindi
            _voiceState.value = VoiceState.Starting

            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        if (sessionId != currentSessionId) return
                        _voiceState.value = VoiceState.Listening
                    }

                    override fun onBeginningOfSpeech() {}

                    override fun onRmsChanged(rmsdB: Float) {
                        if (sessionId != currentSessionId) return
                        _rmsLevel.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {}

                    override fun onError(error: Int) {
                        if (sessionId != currentSessionId) return
                        val hi = activeIsHindi
                        val isOfflinePackIssue = error == SpeechRecognizer.ERROR_NETWORK ||
                            error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                            error == SpeechRecognizer.ERROR_SERVER ||
                            error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                            error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED
                        val message = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH ->
                                if (hi) "कोई आवाज़ स्पष्ट नहीं सुनी गई। कृपया फिर से बोलें!" else "No speech detected. Try again!"
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                                if (hi) "बोलने का समय समाप्त हुआ। फिर प्रयास करें।" else "Speech timed out. Please try again."
                            SpeechRecognizer.ERROR_AUDIO ->
                                if (hi) "ऑडियो रिकॉर्डिंग त्रुटि।" else "Audio recording error."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                                if (hi) "माइक्रोफ़ोन अनुमति आवश्यक है।" else "Record audio permission required. Please grant permission."
                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                            SpeechRecognizer.ERROR_SERVER,
                            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ->
                                if (hi) "ऑफ़लाइन वॉइस पैक उपलब्ध नहीं है। नीचे दिए बटन से ऑफ़लाइन स्पीच पैक डाउनलोड करें या टाइप करें।"
                                else "Offline voice pack unavailable. Download offline speech data in settings below or type your equation."
                            else ->
                                if (hi) "वॉइस पहचान रुक गई। कृपया पुनः प्रयास करें।" else "Voice recognition stopped."
                        }
                        _voiceState.value = VoiceState.Error(message = message, isOfflinePackIssue = isOfflinePackIssue)
                        destroy()
                    }

                    override fun onResults(results: Bundle?) {
                        if (sessionId != currentSessionId) return
                        val hi = activeIsHindi
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull()?.trim()
                        if (!text.isNullOrBlank()) {
                            val sanitizedMath = normalizeVoiceMathInput(text)
                            _voiceState.value = VoiceState.Success(sanitizedMath)
                        } else {
                            _voiceState.value = VoiceState.Error(
                                if (hi) "गणित का समीकरण स्पष्ट नहीं सुना जा सका।" else "Could not hear math equation."
                            )
                        }
                        destroy()
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        if (sessionId != currentSessionId) return
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                        if (!partial.isNullOrBlank()) {
                            _partialText.value = partial
                            _normalizedPartialText.value = normalizeVoiceMathInput(partial)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }

            val languageTag = if (isHindi) "hi-IN" else "en-US"
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1000L)
            }

            _rmsLevel.value = 0f
            _partialText.value = ""
            _normalizedPartialText.value = ""
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            Logger.e("Failed to start speech recognizer", e, "FloatingVoiceRecognizer")
            destroy()
            _voiceState.value = VoiceState.Error(
                if (isHindi) "माइक्रोफ़ोन शुरू नहीं हो सका" else "Failed to start microphone"
            )
        }
    }

    fun stopListening() {
        try {
            if (_voiceState.value is VoiceState.Starting) {
                destroy()
            } else {
                val expectedSession = currentSessionId
                speechRecognizer?.stopListening()
                cancelStopTimeout()
                val timeout = Runnable {
                    if (currentSessionId == expectedSession &&
                        (_voiceState.value is VoiceState.Listening || _voiceState.value is VoiceState.Starting)
                    ) {
                        destroy()
                    }
                }
                stopTimeoutRunnable = timeout
                mainHandler.postDelayed(timeout, 1500L)
            }
        } catch (e: Exception) {
            Logger.w("Error stopping listening: ${e.message}", "FloatingVoiceRecognizer")
            destroy()
        }
    }

    fun resetState() {
        _rmsLevel.value = 0f
        _partialText.value = ""
        _normalizedPartialText.value = ""
        if (_voiceState.value is VoiceState.Success || _voiceState.value is VoiceState.Error) {
            _voiceState.value = VoiceState.Idle
        }
    }

    fun destroy() {
        cancelStopTimeout()
        currentSessionId++
        _rmsLevel.value = 0f
        _partialText.value = ""
        _normalizedPartialText.value = ""
        try {
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            Logger.w("Error destroying speech recognizer: ${e.message}", "FloatingVoiceRecognizer")
        } finally {
            speechRecognizer = null
            if (_voiceState.value is VoiceState.Starting || _voiceState.value is VoiceState.Listening) {
                _voiceState.value = VoiceState.Idle
            }
        }
    }

    fun normalizeVoiceMathInput(spoken: String): String = Companion.normalizeVoiceMathInput(spoken)
}
