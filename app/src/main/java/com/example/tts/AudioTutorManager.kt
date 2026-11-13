package com.example.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.domain.model.MathSolution
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

class AudioTutorManager(context: Context) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var isInitialized = false

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking

    private val hindiLocale = Locale.forLanguageTag("hi-IN")
    private val englishLocale = Locale.US

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isInitialized = true
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                }

                override fun onDone(utteranceId: String?) {
                    _isSpeaking.value = false
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                }
            })
        }
    }

    fun speakSolution(solution: MathSolution, isHindi: Boolean, speechRate: Float = 1.0f) {
        if (!isInitialized || tts == null) return

        stop()
        tts?.setSpeechRate(speechRate.coerceIn(0.6f, 1.6f))

        val targetLocale = if (isHindi) hindiLocale else englishLocale
        val available = tts?.isLanguageAvailable(targetLocale) ?: TextToSpeech.LANG_NOT_SUPPORTED
        if (available >= TextToSpeech.LANG_AVAILABLE) {
            tts?.language = targetLocale
        } else {
            tts?.language = englishLocale
        }

        val textToSpeak = StringBuilder()
        if (isHindi) {
            textToSpeak.append("समीकरण का हल: ").append(solution.equation).append(". ")
            textToSpeak.append("अंतिम उत्तर है: ").append(solution.finalAnswer).append(". ")
            solution.steps.forEach { step ->
                textToSpeak.append("चरण ").append(step.stepNumber).append(": ")
                    .append(step.titleHi).append(". ")
                    .append(step.detailHi).append(". ")
            }
            if (solution.verificationProof != null) {
                textToSpeak.append("सत्यापन: ").append(solution.verificationProof)
            }
        } else {
            textToSpeak.append("Solution for equation: ").append(solution.equation).append(". ")
            textToSpeak.append("The final answer is: ").append(solution.finalAnswer).append(". ")
            solution.steps.forEach { step ->
                textToSpeak.append("Step ").append(step.stepNumber).append(": ")
                    .append(step.titleEn).append(". ")
                    .append(step.detailEn).append(". ")
            }
            if (solution.verificationProof != null) {
                textToSpeak.append("Verification: ").append(solution.verificationProof)
            }
        }

        tts?.speak(textToSpeak.toString(), TextToSpeech.QUEUE_FLUSH, null, "SigmaMathAudioTutor")
    }

    fun stop() {
        if (tts?.isSpeaking == true) {
            tts?.stop()
        }
        _isSpeaking.value = false
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        isInitialized = false
    }
}
