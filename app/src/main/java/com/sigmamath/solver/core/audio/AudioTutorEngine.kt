package com.sigmamath.solver.core.audio

import android.content.Context
import android.os.Bundle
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

    private val _state = MutableStateFlow(AudioTutorState.IDLE)
    val state: StateFlow<AudioTutorState> = _state.asStateFlow()

    private val _currentSentence = MutableStateFlow("")
    val currentSentence: StateFlow<String> = _currentSentence.asStateFlow()

    private var speechQueue: List<String> = emptyList()
    private var currentQueueIndex = 0
    private var currentLangCode = "en"
    @Volatile
    private var isCancelled = false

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
        } else {
            isInitialized = false
            _state.value = AudioTutorState.ERROR
            Log.e("AudioTutorEngine", "TTS Init failed with status: $status")
        }
    }

    private fun setupUtteranceListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                if (!isCancelled) {
                    _state.value = AudioTutorState.SPEAKING
                }
            }

            override fun onDone(utteranceId: String?) {
                if (isCancelled) return
                currentQueueIndex++
                if (currentQueueIndex < speechQueue.size) {
                    speakNextInQueue()
                } else {
                    _state.value = AudioTutorState.IDLE
                    _currentSentence.value = ""
                }
            }

            override fun onError(utteranceId: String?) {
                if (isCancelled) return
                _state.value = AudioTutorState.IDLE
            }
        })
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
            // Fallback to English if Hindi voice data is not present on device
            tts?.setLanguage(Locale.US)
        }
        tts?.setSpeechRate(0.92f) // Slightly relaxed pace for math teaching
        tts?.setPitch(1.02f)
    }

    /**
     * Converts a MathSolution into clear, student-friendly spoken audio paragraphs.
     * Automatically speaks in the exact same language (Hindi or English) in which the solution was generated!
     */
    fun speakSolution(solution: MathSolution, language: String? = null) {
        if (!isInitialized || tts == null) {
            Log.w("AudioTutorEngine", "TTS engine unavailable on this device; falling back silently")
            _state.value = AudioTutorState.IDLE
            return
        }

        stop()
        // Automatically match the speech language to the solution's actual language
        val targetLang = when {
            language == "hi" -> "hi"
            language == "en" -> "en"
            else -> solution.detectLanguage()
        }
        setTtsLanguage(targetLang)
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

        speechQueue = sentences
        currentQueueIndex = 0
        isCancelled = false
        speakNextInQueue()
    }

    private fun speakNextInQueue() {
        if (isCancelled) return
        if (currentQueueIndex < speechQueue.size) {
            val text = speechQueue[currentQueueIndex]
            _currentSentence.value = text
            _state.value = AudioTutorState.SPEAKING

            try {
                val params = Bundle()
                params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "utterance_$currentQueueIndex")
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, "utterance_$currentQueueIndex")
            } catch (e: Exception) {
                Log.w("AudioTutorEngine", "TTS speak failed safely: ${e.message}")
                _state.value = AudioTutorState.IDLE
            }
        } else {
            _state.value = AudioTutorState.IDLE
            _currentSentence.value = ""
        }
    }

    fun stop() {
        isCancelled = true
        try {
            tts?.stop()
            _state.value = AudioTutorState.IDLE
            _currentSentence.value = ""
            speechQueue = emptyList()
            currentQueueIndex = 0
        } catch (e: Exception) {
            Log.e("AudioTutorEngine", "Error stopping TTS", e)
        }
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
     * Converts mathematical equations and symbols into natural verbal words.
     */
    private fun cleanMathForSpeech(text: String, isHi: Boolean): String {
        var clean = text
            .replace("\\frac{", if (isHi) " " else " ")
            .replace("\\sqrt{", if (isHi) " वर्गमूल " else " square root of ")
            .replace("\\cdot", if (isHi) " गुणा " else " times ")
            .replace("\\times", if (isHi) " गुणा " else " multiplied by ")
            .replace("\\pm", if (isHi) " प्लस या माइनस " else " plus or minus ")
            .replace("±", if (isHi) " प्लस या माइनस " else " plus or minus ")
            .replace("x^2", if (isHi) " x स्क्वायर " else " x squared ")
            .replace("x²", if (isHi) " x स्क्वायर " else " x squared ")
            .replace("x^3", if (isHi) " x क्यूब " else " x cubed ")
            .replace("x³", if (isHi) " x क्यूब " else " x cubed ")
            .replace("^2", if (isHi) " स्क्वायर " else " squared ")
            .replace("^3", if (isHi) " क्यूब " else " cubed ")
            .replace("^", if (isHi) " की घात " else " to the power ")
            .replace("d/dx", if (isHi) " d बाय dx " else " d by dx ")
            .replace("int", if (isHi) " समाकलन " else " integral of ")
            .replace("∫", if (isHi) " समाकलन " else " integral of ")
            .replace("det", if (isHi) " सारणिक " else " determinant ")
            .replace("Δx", if (isHi) " डेल्टा x " else " delta x ")
            .replace("Δy", if (isHi) " डेल्टा y " else " delta y ")
            .replace("Δ", if (isHi) " डेल्टा " else " delta ")
            .replace("sin(", if (isHi) " साइन " else " sine of ")
            .replace("cos(", if (isHi) " कॉस " else " cosine of ")
            .replace("tan(", if (isHi) " टैन " else " tangent of ")
            .replace("asin(", if (isHi) " आर्क साइन " else " arc sine of ")
            .replace("acos(", if (isHi) " आर्क कॉस " else " arc cosine of ")
            .replace("atan(", if (isHi) " आर्क टैन " else " arc tangent of ")
            .replace("=", if (isHi) " बराबर " else " equals ")
            .replace("+", if (isHi) " प्लस " else " plus ")
            .replace(" - ", if (isHi) " माइनस " else " minus ")
            .replace("*", if (isHi) " गुणा " else " times ")
            .replace("/", if (isHi) " बटा " else " divided by ")
            .replace("%", if (isHi) " प्रतिशत " else " percent ")
            .replace("{", "")
            .replace("}", "")
            .replace("[", "")
            .replace("]", "")
            .replace(";", ", ")
            .replace("√", if (isHi) " वर्गमूल " else " square root of ")

        return clean.trim()
    }
}
