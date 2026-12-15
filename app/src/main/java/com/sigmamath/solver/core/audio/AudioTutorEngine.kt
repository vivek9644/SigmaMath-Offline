package com.sigmamath.solver.core.audio

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.sigmamath.solver.core.util.Logger
import com.sigmamath.solver.data.model.MathSolution
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class AudioTutorState {
    IDLE,
    PREPARING,
    SPEAKING,
    PAUSED,
    ERROR
}

/**
 * Interactive Bilingual Audio Tutor Engine:
 * - True Word-Level Pause & Resume via Android API 26+ `UtteranceProgressListener.onRangeStart`
 *   (with elapsed-time word boundary estimation fallback on OEM TTS engines that omit range callbacks).
 * - Live word highlight range (`highlightedWordRange`), queue progress (`queueProgress`),
 *   and dynamic playback speed control (`setSpeechRate`).
 */
class AudioTutorEngine(private val context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(AudioTutorState.IDLE)
    val state: StateFlow<AudioTutorState> = _state.asStateFlow()

    private val _currentSentence = MutableStateFlow("")
    val currentSentence: StateFlow<String> = _currentSentence.asStateFlow()

    private val _highlightedWordRange = MutableStateFlow(IntRange.EMPTY)
    val highlightedWordRange: StateFlow<IntRange> = _highlightedWordRange.asStateFlow()

    private val _queueProgress = MutableStateFlow(0 to 0)
    val queueProgress: StateFlow<Pair<Int, Int>> = _queueProgress.asStateFlow()

    private val _speechRate = MutableStateFlow(0.95f)
    val speechRate: StateFlow<Float> = _speechRate.asStateFlow()

    private var speechQueue: List<String> = emptyList()
    private var currentQueueIndex = 0
    private var currentLangCode = "en"

    // Word-level resume tracking within the currently active sentence
    @Volatile
    private var currentSentenceBaseOffset = 0
    @Volatile
    private var lastRangeStartRelative = 0
    @Volatile
    private var hasRangeCallbackForUtterance = false
    @Volatile
    private var utteranceStartElapsedMs = 0L
    @Volatile
    private var pausedResumeOffset = 0

    @Volatile
    private var isCancelled = false
    @Volatile
    private var playbackEpoch = 0L
    private var onQueueCompleteCallback: (() -> Unit)? = null
    private var pendingInitAction: (() -> Unit)? = null

    val isReady: Boolean
        get() = isInitialized && tts != null

    init {
        try {
            tts = TextToSpeech(context.applicationContext, this)
        } catch (e: Exception) {
            Logger.e("Error initializing TTS", e, "AudioTutorEngine")
            _state.value = AudioTutorState.ERROR
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isInitialized = true
            setupUtteranceListener()
            setTtsLanguage(currentLangCode)
            val pending = pendingInitAction
            pendingInitAction = null
            if (pending != null && !isCancelled) {
                mainHandler.post(pending)
            } else if (_state.value == AudioTutorState.ERROR || _state.value == AudioTutorState.PREPARING) {
                _state.value = AudioTutorState.IDLE
            }
        } else {
            isInitialized = false
            pendingInitAction = null
            val cb = onQueueCompleteCallback
            onQueueCompleteCallback = null
            _state.value = AudioTutorState.ERROR
            cb?.let { mainHandler.post(it) }
            Logger.e("TTS Init failed with status: $status", null, "AudioTutorEngine")
        }
    }

    private fun setupUtteranceListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                val epoch = parseEpoch(utteranceId)
                mainHandler.post {
                    if (!isCancelled && epoch == playbackEpoch) {
                        utteranceStartElapsedMs = SystemClock.elapsedRealtime()
                        hasRangeCallbackForUtterance = false
                        lastRangeStartRelative = 0
                        _state.value = AudioTutorState.SPEAKING
                    }
                }
            }

            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                val epoch = parseEpoch(utteranceId)
                mainHandler.post {
                    if (isCancelled || epoch != playbackEpoch) return@post
                    hasRangeCallbackForUtterance = true
                    lastRangeStartRelative = start.coerceAtLeast(0)

                    val fullText = speechQueue.getOrNull(currentQueueIndex) ?: return@post
                    val absStart = (currentSentenceBaseOffset + start).coerceIn(0, fullText.length)
                    val absEnd = (currentSentenceBaseOffset + end).coerceIn(absStart, fullText.length)
                    _highlightedWordRange.value = if (absEnd > absStart) absStart until absEnd else IntRange.EMPTY
                }
            }

            override fun onDone(utteranceId: String?) {
                val epoch = parseEpoch(utteranceId)
                mainHandler.post {
                    if (isCancelled || epoch != playbackEpoch) return@post
                    currentQueueIndex++
                    currentSentenceBaseOffset = 0
                    pausedResumeOffset = 0
                    lastRangeStartRelative = 0
                    hasRangeCallbackForUtterance = false
                    if (currentQueueIndex < speechQueue.size) {
                        speakNextInQueue(epoch, startOffset = 0)
                    } else {
                        val cb = onQueueCompleteCallback
                        onQueueCompleteCallback = null
                        _state.value = AudioTutorState.IDLE
                        _currentSentence.value = ""
                        _highlightedWordRange.value = IntRange.EMPTY
                        _queueProgress.value = 0 to 0
                        cb?.invoke()
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post { handleUtteranceError(utteranceId) }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                mainHandler.post { handleUtteranceError(utteranceId) }
            }
        })
    }

    private fun parseEpoch(utteranceId: String?): Long? {
        if (utteranceId == null || !utteranceId.startsWith("utt_")) return null
        val parts = utteranceId.split("_")
        return parts.getOrNull(1)?.toLongOrNull()
    }

    private fun handleUtteranceError(utteranceId: String?) {
        val epoch = parseEpoch(utteranceId)
        if (isCancelled || (epoch != null && epoch != playbackEpoch)) return
        val cb = onQueueCompleteCallback
        onQueueCompleteCallback = null
        _state.value = AudioTutorState.ERROR
        _currentSentence.value = ""
        _highlightedWordRange.value = IntRange.EMPTY
        _queueProgress.value = 0 to 0
        cb?.let { mainHandler.post(it) }
    }

    private fun setTtsLanguage(langCode: String) {
        currentLangCode = langCode
        if (!isInitialized || tts == null) return

        val locale = if (langCode == "hi") {
            Locale.forLanguageTag("hi-IN")
        } else {
            Locale.US
        }

        val result = tts?.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.setLanguage(Locale.US)
        }
        tts?.setSpeechRate(_speechRate.value)
        tts?.setPitch(1.02f)
    }

    /**
     * Dynamically adjusts TTS speech rate (`0.75f` .. `1.5f`).
     * If currently speaking, immediately restarts cleanly at the exact current word with the new speed!
     */
    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.65f, 1.6f)
        val unchanged = kotlin.math.abs(clamped - _speechRate.value) < 0.001f
        _speechRate.value = clamped
        if (isInitialized && tts != null) {
            tts?.setSpeechRate(clamped)
            if (!unchanged && _state.value == AudioTutorState.SPEAKING) {
                pause()
                resume()
            }
        }
    }

    fun speakSolution(solution: MathSolution, language: String? = null) {
        val targetLang = when {
            language == "hi" -> "hi"
            language == "en" -> "en"
            else -> solution.detectLanguage()
        }
        val isHi = targetLang == "hi"

        val sentences = mutableListOf<String>()
        if (isHi) {
            sentences.add("नमस्ते! आइए इस प्रश्न को चरण-दर-चरण हल करते हैं।")
            sentences.add("प्रश्न है: ${cleanMathForSpeech(solution.problem, true)}।")
            sentences.add("हम ${cleanMathForSpeech(solution.approach, true)} का उपयोग करेंगे।")
            if (!solution.formulaUsed.isNullOrBlank()) {
                sentences.add("इसके लिए मुख्य सूत्र है: ${cleanMathForSpeech(solution.formulaUsed, true)}।")
            }

            solution.steps.forEachIndexed { index, step ->
                val stepNumWord = when (index + 1) {
                    1 -> "पहला"
                    2 -> "दूसरा"
                    3 -> "तीसरा"
                    4 -> "चौथा"
                    5 -> "पाँचवाँ"
                    else -> "चरण ${index + 1}"
                }
                sentences.add("$stepNumWord चरण: ${step.title}।")
                sentences.add(cleanMathForSpeech(step.explanation, true))
                if (step.expression.isNotBlank() && step.expression != solution.problem) {
                    sentences.add("व्यंजक बना: ${cleanMathForSpeech(step.expression, true)}।")
                }
            }

            sentences.add("अतः हमारा अंतिम उत्तर प्राप्त हुआ: ${cleanMathForSpeech(solution.finalAnswer, true)}।")
            if (!solution.verification.isNullOrBlank()) {
                sentences.add("सत्यापन: ${cleanMathForSpeech(solution.verification, true)}। बहुत बढ़िया!")
            }
        } else {
            sentences.add("Hello student! Let's solve this math problem step-by-step.")
            sentences.add("The problem is: ${cleanMathForSpeech(solution.problem, false)}.")
            sentences.add("We will use the ${cleanMathForSpeech(solution.approach, false)} method.")
            if (!solution.formulaUsed.isNullOrBlank()) {
                sentences.add("The key formula is: ${cleanMathForSpeech(solution.formulaUsed, false)}.")
            }

            solution.steps.forEachIndexed { index, step ->
                sentences.add("Step ${index + 1}: ${step.title}.")
                sentences.add(cleanMathForSpeech(step.explanation, false))
                if (step.expression.isNotBlank() && step.expression != solution.problem) {
                    sentences.add("Which gives: ${cleanMathForSpeech(step.expression, false)}.")
                }
            }

            sentences.add("Therefore, the final answer is: ${cleanMathForSpeech(solution.finalAnswer, false)}.")
            if (!solution.verification.isNullOrBlank()) {
                sentences.add("Verification: ${cleanMathForSpeech(solution.verification, false)}. Great job!")
            }
        }

        startQueuePlayback(sentences, targetLang, onComplete = null)
    }

    private fun ensureTtsReadyOrRecover(): Boolean {
        if (tts != null && isInitialized) {
            if (_state.value == AudioTutorState.ERROR) {
                _state.value = AudioTutorState.IDLE
            }
            return true
        }
        // Auto-recover if TTS hit a transient init/playback error earlier
        if (tts == null || _state.value == AudioTutorState.ERROR) {
            return try {
                runCatching { tts?.shutdown() }
                isInitialized = false
                tts = TextToSpeech(context.applicationContext, this)
                _state.value = AudioTutorState.PREPARING
                true
            } catch (e: Exception) {
                Logger.e("Error re-initializing TTS", e, "AudioTutorEngine")
                _state.value = AudioTutorState.ERROR
                false
            }
        }
        return tts != null
    }

    fun speakStep(
        rawStepText: String,
        language: String? = null,
        onComplete: (() -> Unit)? = null
    ): Boolean {
        if (!ensureTtsReadyOrRecover()) {
            return false
        }
        val targetLang = language ?: if (rawStepText.any { it in '\u0900'..'\u097F' }) "hi" else "en"
        val cleaned = cleanMathForSpeech(rawStepText, targetLang == "hi")
        if (cleaned.isBlank()) {
            return false
        }
        return startQueuePlayback(listOf(cleaned), targetLang, onComplete)
    }

    private fun startQueuePlayback(
        sentences: List<String>,
        targetLang: String,
        onComplete: (() -> Unit)?
    ): Boolean {
        val validSentences = sentences.map { it.trim() }.filter { it.isNotBlank() }
        if (validSentences.isEmpty()) {
            return false
        }
        if (!ensureTtsReadyOrRecover()) {
            return false
        }

        stopInternal()
        val epoch = ++playbackEpoch
        isCancelled = false
        speechQueue = validSentences
        currentQueueIndex = 0
        currentSentenceBaseOffset = 0
        pausedResumeOffset = 0
        lastRangeStartRelative = 0
        hasRangeCallbackForUtterance = false
        onQueueCompleteCallback = onComplete
        _queueProgress.value = 1 to validSentences.size
        _state.value = AudioTutorState.PREPARING

        if (!isInitialized) {
            pendingInitAction = {
                if (!isCancelled && epoch == playbackEpoch && isInitialized) {
                    setTtsLanguage(targetLang)
                    speakNextInQueue(epoch, startOffset = 0)
                }
            }
            return true
        }

        setTtsLanguage(targetLang)
        speakNextInQueue(epoch, startOffset = 0)
        return true
    }

    private fun speakNextInQueue(epoch: Long, startOffset: Int) {
        if (isCancelled || epoch != playbackEpoch) return
        if (currentQueueIndex < speechQueue.size) {
            val fullText = speechQueue[currentQueueIndex]
            val safeOffset = computeWordBoundaryResumeOffset(fullText, startOffset)
            val textToSpeak = if (safeOffset < fullText.length) fullText.substring(safeOffset) else ""

            if (textToSpeak.isBlank()) {
                // Already finished this sentence -> advance to next sentence seamlessly
                currentQueueIndex++
                currentSentenceBaseOffset = 0
                pausedResumeOffset = 0
                speakNextInQueue(epoch, startOffset = 0)
                return
            }

            currentSentenceBaseOffset = safeOffset
            lastRangeStartRelative = 0
            hasRangeCallbackForUtterance = false
            utteranceStartElapsedMs = SystemClock.elapsedRealtime()
            _currentSentence.value = fullText
            _queueProgress.value = (currentQueueIndex + 1) to speechQueue.size
            _state.value = AudioTutorState.SPEAKING

            try {
                val utteranceId = "utt_${epoch}_${currentQueueIndex}_$safeOffset"
                val params = Bundle().apply {
                    putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
                }
                val speakResult = tts?.speak(textToSpeak, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
                if (speakResult == TextToSpeech.ERROR) {
                    handleUtteranceError(utteranceId)
                }
            } catch (e: Exception) {
                Logger.w("TTS speak failed safely", "AudioTutorEngine")
                val cb = onQueueCompleteCallback
                onQueueCompleteCallback = null
                _state.value = AudioTutorState.ERROR
                _currentSentence.value = ""
                _highlightedWordRange.value = IntRange.EMPTY
                _queueProgress.value = 0 to 0
                cb?.let { mainHandler.post(it) }
            }
        } else {
            val cb = onQueueCompleteCallback
            onQueueCompleteCallback = null
            _state.value = AudioTutorState.IDLE
            _currentSentence.value = ""
            _highlightedWordRange.value = IntRange.EMPTY
            _queueProgress.value = 0 to 0
            cb?.let { mainHandler.post(it) }
        }
    }

    /**
     * Pauses playback and snapshots the exact word offset inside the current sentence so
     * [resume] continues seamlessly from that word rather than restarting the whole sentence!
     */
    fun pause() {
        if (_state.value != AudioTutorState.SPEAKING) return
        val fullText = speechQueue.getOrNull(currentQueueIndex)
        if (fullText != null) {
            val relativeOffset = if (hasRangeCallbackForUtterance) {
                lastRangeStartRelative
            } else {
                val elapsed = (SystemClock.elapsedRealtime() - utteranceStartElapsedMs).coerceAtLeast(0L)
                val currentSlice = fullText.substring(currentSentenceBaseOffset.coerceIn(0, fullText.length))
                estimateCharOffsetByElapsedMs(currentSlice, elapsed, _speechRate.value)
            }
            val (nextBaseOffset, _) = computeResumeSlice(fullText, currentSentenceBaseOffset, relativeOffset)
            pausedResumeOffset = nextBaseOffset
        }

        isCancelled = true
        playbackEpoch++
        try {
            tts?.stop()
        } catch (e: Exception) {
            Logger.e("Error pausing TTS", e, "AudioTutorEngine")
        }
        _state.value = AudioTutorState.PAUSED
    }

    /**
     * Resumes playback from the exact paused word within the current sentence!
     */
    fun resume() {
        if (_state.value != AudioTutorState.PAUSED || !isInitialized || tts == null) return
        if (currentQueueIndex < speechQueue.size) {
            val epoch = ++playbackEpoch
            isCancelled = false
            speakNextInQueue(epoch, startOffset = pausedResumeOffset)
        } else {
            _state.value = AudioTutorState.IDLE
        }
    }

    private fun stopInternal() {
        isCancelled = true
        playbackEpoch++
        pendingInitAction = null
        onQueueCompleteCallback = null
        mainHandler.removeCallbacksAndMessages(null)
        try {
            tts?.stop()
        } catch (e: Exception) {
            Logger.e("Error stopping TTS", e, "AudioTutorEngine")
        }
        _currentSentence.value = ""
        _highlightedWordRange.value = IntRange.EMPTY
        _queueProgress.value = 0 to 0
        speechQueue = emptyList()
        currentQueueIndex = 0
        currentSentenceBaseOffset = 0
        pausedResumeOffset = 0
        lastRangeStartRelative = 0
        hasRangeCallbackForUtterance = false
    }

    fun stop() {
        stopInternal()
        _state.value = AudioTutorState.IDLE
    }

    fun shutdown() {
        try {
            stop()
            mainHandler.removeCallbacksAndMessages(null)
            tts?.shutdown()
            tts = null
            isInitialized = false
        } catch (e: Exception) {
            Logger.e("Error shutting down TTS", e, "AudioTutorEngine")
        }
    }

    private fun cleanMathForSpeech(text: String, isHi: Boolean): String {
        return formatSpeechText(text, isHi)
    }

    companion object {
        /**
         * Pure JVM-testable helper: snaps [charPosition] cleanly to the start of the word
         * containing it (skipping leading whitespace), so word-level resume never slices a word in half.
         */
        fun computeWordBoundaryResumeOffset(fullText: String, charPosition: Int): Int {
            if (fullText.isEmpty()) return 0
            val clamped = charPosition.coerceIn(0, fullText.length)
            if (clamped == 0 || clamped >= fullText.length) return clamped

            var idx = clamped
            // If currently mid-word, step back to the start of that word
            while (idx > 0 && !fullText[idx - 1].isWhitespace()) {
                idx--
            }
            // Skip any leading whitespace
            while (idx < fullText.length && fullText[idx].isWhitespace()) {
                idx++
            }
            return idx
        }

        /**
         * Pure JVM-testable helper: computes `(newAbsoluteOffset, remainingSubstring)` across
         * single or multiple Pause/Resume cycles within the same sentence!
         */
        fun computeResumeSlice(
            fullText: String,
            spokenBaseOffset: Int,
            relativeRangeStart: Int
        ): Pair<Int, String> {
            if (fullText.isEmpty()) return 0 to ""
            val rawTarget = (spokenBaseOffset + relativeRangeStart).coerceIn(0, fullText.length)
            val wordBoundary = computeWordBoundaryResumeOffset(fullText, rawTarget)
            val remaining = if (wordBoundary < fullText.length) fullText.substring(wordBoundary) else ""
            return wordBoundary to remaining
        }

        /**
         * Fallback word-position estimator when an OEM TTS engine does not emit `onRangeStart`.
         * Assumes ~14.5 characters/second at 1.0x speech rate.
         */
        fun estimateCharOffsetByElapsedMs(
            remainingText: String,
            elapsedMs: Long,
            speechRate: Float
        ): Int {
            if (remainingText.isEmpty() || elapsedMs <= 250L) return 0
            val charsPerSec = 14.5f * speechRate.coerceIn(0.65f, 1.6f)
            val estimatedChars = ((elapsedMs / 1000f) * charsPerSec).toInt()
            return estimatedChars.coerceIn(0, (remainingText.length - 1).coerceAtLeast(0))
        }

        internal fun formatSpeechText(text: String, isHi: Boolean): String {
            var clean = text
                .replace(Regex("""[✓⚠️🎯💡⚡📋📐🎙️🔄📝📊🔴🟢🟡⚪━*_`]"""), " ")

            // Speak LaTeX fractions naturally ("\frac{a}{b}" -> "a बटा b" / "a over b") before stripping braces
            val fracRegex = Regex("""\\frac\{([^{}]+)\}\{([^{}]+)\}""")
            repeat(3) {
                if (!fracRegex.containsMatchIn(clean)) return@repeat
                clean = clean.replace(fracRegex) { mr ->
                    val num = mr.groupValues[1].trim()
                    val den = mr.groupValues[2].trim()
                    if (isHi) " $num बटा $den " else " $num over $den "
                }
            }

            clean = clean
                .replace("\\frac{", " ")
                .replace("\\sqrt{", if (isHi) " वर्गमूल " else " square root of ")
                .replace("\\cdot", if (isHi) " गुणा " else " times ")
                .replace("\\times", if (isHi) " गुणा " else " multiplied by ")
                .replace("\\pm", if (isHi) " प्लस या माइनस " else " plus or minus ")
                .replace("±", if (isHi) " प्लस या माइनस " else " plus or minus ")
                .replace("d²/dx²", if (isHi) " d स्क्वायर बाय dx स्क्वायर " else " second derivative with respect to x ")
                .replace("d/dx", if (isHi) " d बाय dx " else " d by dx ")
                .replace(Regex("""∂/∂([a-zA-Z])""")) { mr ->
                    val v = mr.groupValues[1]
                    if (isHi) " आंशिक अवकलन सापेक्ष $v " else " partial derivative with respect to $v "
                }
                .replace("x^2", if (isHi) " x स्क्वायर " else " x squared ")
                .replace("x²", if (isHi) " x स्क्वायर " else " x squared ")
                .replace("x^3", if (isHi) " x क्यूब " else " x cubed ")
                .replace("x³", if (isHi) " x क्यूब " else " x cubed ")
                .replace("^2", if (isHi) " स्क्वायर " else " squared ")
                .replace("^3", if (isHi) " क्यूब " else " cubed ")
                .replace("^", if (isHi) " की घात " else " to the power ")
                .replace(Regex("""\bint\b"""), if (isHi) " समाकलन " else " integral of ")
                .replace("∫", if (isHi) " समाकलन " else " integral of ")
                .replace(Regex("""\bdet\b"""), if (isHi) " सारणिक " else " determinant ")
                .replace("Δx", if (isHi) " डेल्टा x " else " delta x ")
                .replace("Δy", if (isHi) " डेल्टा y " else " delta y ")
                .replace("Δ", if (isHi) " डेल्टा " else " delta ")
                .replace(Regex("""\bsin\("""), if (isHi) " साइन " else " sine of ")
                .replace(Regex("""\bcos\("""), if (isHi) " कॉस " else " cosine of ")
                .replace(Regex("""\btan\("""), if (isHi) " टैन " else " tangent of ")
                .replace(Regex("""\basin\("""), if (isHi) " आर्क साइन " else " arc sine of ")
                .replace(Regex("""\bacos\("""), if (isHi) " आर्क कॉस " else " arc cosine of ")
                .replace(Regex("""\batan\("""), if (isHi) " आर्क टैन " else " arc tangent of ")
                .replace(Regex("""\blog10\("""), if (isHi) " लॉग आधार दस " else " log base 10 of ")
                .replace(Regex("""\blog2\("""), if (isHi) " लॉग आधार दो " else " log base 2 of ")
                .replace(Regex("""\blog\("""), if (isHi) " लॉग " else " log of ")
                .replace(Regex("""\bln\("""), if (isHi) " नेचुरल लॉग " else " natural log of ")
                .replace(Regex("""\bsqrt\("""), if (isHi) " वर्गमूल " else " square root of ")
                .replace(Regex("""\bcbrt\("""), if (isHi) " घनमूल " else " cube root of ")
                .replace("≤", if (isHi) " छोटा या बराबर " else " less than or equal to ")
                .replace("≥", if (isHi) " बड़ा या बराबर " else " greater than or equal to ")
                .replace("≠", if (isHi) " बराबर नहीं " else " not equal to ")
                .replace("→", if (isHi) " की ओर अग्रसर " else " approaches ")
                .replace("∞", if (isHi) " अनंत " else " infinity ")
                .replace("π", if (isHi) " पाई " else " pi ")
                .replace("θ", if (isHi) " थीटा " else " theta ")
                .replace("°", if (isHi) " डिग्री " else " degrees ")
                .replace("−", if (isHi) " माइनस " else " minus ")
                .replace("=", if (isHi) " बराबर " else " equals ")
                .replace("+", if (isHi) " प्लस " else " plus ")
                .replace(" - ", if (isHi) " माइनस " else " minus ")
                .replace(Regex("""(^|(?<=[\s=(,;]))-(?=\d|\(|[xyzXYZ]\b)"""), if (isHi) " माइनस " else " minus ")
                .replace(Regex("""(?<=[\d\)xyzXYZ])-(?=\d|\(|[xyzXYZ]\b)"""), if (isHi) " माइनस " else " minus ")
                .replace("*", if (isHi) " गुणा " else " times ")
                .replace("·", if (isHi) " गुणा " else " times ")
                .replace("×", if (isHi) " गुणा " else " multiplied by ")
                .replace("÷", if (isHi) " भाग " else " divided by ")
                .replace(Regex("""(\d|\)|[xyzXYZ])\s*/\s*(\d|\(|[xyzXYZ])""")) { mr ->
                    val sep = if (isHi) " बटा " else " over "
                    "${mr.groupValues[1]}$sep${mr.groupValues[2]}"
                }
                .replace(" / ", if (isHi) ", " else ", ")
                .replace("%", if (isHi) " प्रतिशत " else " percent ")
                .replace("{", "")
                .replace("}", "")
                .replace("[", "")
                .replace("]", "")
                .replace(";", ", ")
                .replace("√", if (isHi) " वर्गमूल " else " square root of ")

            clean = clean.replace(Regex("""\s+"""), " ")
            return clean.trim()
        }
    }
}
