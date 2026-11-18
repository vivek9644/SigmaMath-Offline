package com.sigmamath.solver.core.audio

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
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

class AudioTutorEngine(private val context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(AudioTutorState.IDLE)
    val state: StateFlow<AudioTutorState> = _state.asStateFlow()

    private val _currentSentence = MutableStateFlow("")
    val currentSentence: StateFlow<String> = _currentSentence.asStateFlow()

    private var speechQueue: List<String> = emptyList()
    private var currentQueueIndex = 0
    private var currentLangCode = "en"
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
            Log.e("AudioTutorEngine", "Error initializing TTS", e)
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
            Log.e("AudioTutorEngine", "TTS Init failed with status: $status")
        }
    }

    private fun setupUtteranceListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                val epoch = parseEpoch(utteranceId)
                if (!isCancelled && epoch == playbackEpoch) {
                    _state.value = AudioTutorState.SPEAKING
                }
            }

            override fun onDone(utteranceId: String?) {
                val epoch = parseEpoch(utteranceId)
                if (isCancelled || epoch != playbackEpoch) return
                currentQueueIndex++
                if (currentQueueIndex < speechQueue.size) {
                    speakNextInQueue(epoch)
                } else {
                    val cb = onQueueCompleteCallback
                    onQueueCompleteCallback = null
                    _state.value = AudioTutorState.IDLE
                    _currentSentence.value = ""
                    cb?.let { mainHandler.post(it) }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                handleUtteranceError(utteranceId)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                handleUtteranceError(utteranceId)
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
        tts?.setSpeechRate(0.92f)
        tts?.setPitch(1.02f)
    }

    /**
     * Converts a MathSolution into clear, student-friendly spoken audio paragraphs.
     * Automatically speaks in the exact same language (Hindi or English) in which the solution was generated!
     */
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

    /**
     * Speaks a single step or sentence with completion callback for synchronized UI step playback.
     * Returns true if TTS playback was started or queued, false if TTS is unavailable on this device.
     */
    fun speakStep(
        rawStepText: String,
        language: String? = null,
        onComplete: (() -> Unit)? = null
    ): Boolean {
        if (tts == null || _state.value == AudioTutorState.ERROR) {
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
        if (tts == null || _state.value == AudioTutorState.ERROR) {
            return false
        }

        stopInternal()
        val epoch = ++playbackEpoch
        isCancelled = false
        speechQueue = sentences
        currentQueueIndex = 0
        onQueueCompleteCallback = onComplete
        _state.value = AudioTutorState.PREPARING

        if (!isInitialized) {
            pendingInitAction = {
                if (!isCancelled && epoch == playbackEpoch && isInitialized) {
                    setTtsLanguage(targetLang)
                    speakNextInQueue(epoch)
                }
            }
            return true
        }

        setTtsLanguage(targetLang)
        speakNextInQueue(epoch)
        return true
    }

    private fun speakNextInQueue(epoch: Long) {
        if (isCancelled || epoch != playbackEpoch) return
        if (currentQueueIndex < speechQueue.size) {
            val text = speechQueue[currentQueueIndex]
            _currentSentence.value = text
            _state.value = AudioTutorState.SPEAKING

            try {
                val utteranceId = "utt_${epoch}_$currentQueueIndex"
                val params = Bundle().apply {
                    putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
                }
                val speakResult = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
                if (speakResult == TextToSpeech.ERROR) {
                    handleUtteranceError(utteranceId)
                }
            } catch (e: Exception) {
                Log.w("AudioTutorEngine", "TTS speak failed safely: ${e.message}")
                val cb = onQueueCompleteCallback
                onQueueCompleteCallback = null
                _state.value = AudioTutorState.ERROR
                _currentSentence.value = ""
                cb?.let { mainHandler.post(it) }
            }
        } else {
            val cb = onQueueCompleteCallback
            onQueueCompleteCallback = null
            _state.value = AudioTutorState.IDLE
            _currentSentence.value = ""
            cb?.let { mainHandler.post(it) }
        }
    }

    fun pause() {
        if (_state.value != AudioTutorState.SPEAKING) return
        isCancelled = true
        playbackEpoch++
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.e("AudioTutorEngine", "Error pausing TTS", e)
        }
        _state.value = AudioTutorState.PAUSED
    }

    fun resume() {
        if (_state.value != AudioTutorState.PAUSED || !isInitialized || tts == null) return
        if (currentQueueIndex < speechQueue.size) {
            val epoch = ++playbackEpoch
            isCancelled = false
            speakNextInQueue(epoch)
        } else {
            _state.value = AudioTutorState.IDLE
        }
    }

    private fun stopInternal() {
        isCancelled = true
        playbackEpoch++
        pendingInitAction = null
        onQueueCompleteCallback = null
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.e("AudioTutorEngine", "Error stopping TTS", e)
        }
        _currentSentence.value = ""
        speechQueue = emptyList()
        currentQueueIndex = 0
    }

    fun stop() {
        stopInternal()
        _state.value = AudioTutorState.IDLE
    }

    fun shutdown() {
        try {
            stop()
            tts?.shutdown()
            tts = null
            isInitialized = false
        } catch (e: Exception) {
            Log.e("AudioTutorEngine", "Error shutting down TTS", e)
        }
    }

    /**
     * Converts mathematical equations and symbols into natural verbal words without corrupting English words.
     */
    private fun cleanMathForSpeech(text: String, isHi: Boolean): String {
        return formatSpeechText(text, isHi)
    }

    companion object {
        internal fun formatSpeechText(text: String, isHi: Boolean): String {
            var clean = text
                // Strip decorative symbols & markdown
                .replace(Regex("""[✓⚠️🎯💡⚡📋📐🎙️🔄📝📊🔴🟢🟡⚪━*_`]"""), " ")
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
                // Word-boundary math keywords ONLY (never corrupts point, intercept, interval, determinant)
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
                .replace("=", if (isHi) " बराबर " else " equals ")
                .replace("+", if (isHi) " प्लस " else " plus ")
                .replace(" - ", if (isHi) " माइनस " else " minus ")
                .replace("*", if (isHi) " गुणा " else " times ")
                .replace("·", if (isHi) " गुणा " else " times ")
                .replace("×", if (isHi) " गुणा " else " multiplied by ")
                .replace("÷", if (isHi) " भाग " else " divided by ")
                // Speak math fractions/divisions without corrupting prose slashes like "BODMAS / PEMDAS" or "LHS / RHS"
                .replace(Regex("""(\d|\)|[xyzxyzXYZ])\s*/\s*(\d|\(|[xyzXYZ])""")) { mr ->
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
