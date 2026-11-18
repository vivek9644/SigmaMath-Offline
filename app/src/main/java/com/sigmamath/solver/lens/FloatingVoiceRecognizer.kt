package com.sigmamath.solver.lens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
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
    data class Error(val message: String) : VoiceState()
}

/**
 * On-Device Push-to-Talk Voice Assistant Helper:
 * Privacy-first, push-to-talk speech-to-text with auto-silence timeout and math command normalization.
 */
class FloatingVoiceRecognizer(private val context: Context) {
    private var speechRecognizer: SpeechRecognizer? = null
    private val _voiceState = MutableStateFlow<VoiceState>(VoiceState.Idle)
    val voiceState: StateFlow<VoiceState> = _voiceState.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    @Volatile
    private var currentSessionId = 0L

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

        fun normalizeVoiceMathInput(spoken: String): String {
            var res = spoken.lowercase(Locale.ROOT)

            // 1. Multi-word phrases and roots first (prevents partial word collisions)
            res = res.replace(Regex("""\b(square\s+root\s+of|square\s+root|स्क्वायर\s*रूट|वर्गमूल)\b""", RegexOption.IGNORE_CASE), "sqrt")
                .replace(Regex("""\b(cube\s+root\s+of|cube\s+root|क्यूब\s*रूट|घनमूल)\b""", RegexOption.IGNORE_CASE), "cbrt")
                .replace(Regex("""\b(percent\s+of|प्रतिशत\s+का)\b""", RegexOption.IGNORE_CASE), "% *")
                .replace(Regex("""\b(multiplied\s+by)\b""", RegexOption.IGNORE_CASE), "*")
                .replace(Regex("""\b(divided\s+by)\b""", RegexOption.IGNORE_CASE), "/")
                .replace(Regex("""\b(equal\s+to)\b""", RegexOption.IGNORE_CASE), "=")
                .replace(Regex("""\b(to\s+the\s+power\s+of|raised\s+to|की\s+घात)\b""", RegexOption.IGNORE_CASE), "^")

            // 2. High-priority exponents ("squared" and "cubed" BEFORE "square" and "cube")
            res = res.replace(Regex("""\b(squared)\b""", RegexOption.IGNORE_CASE), "^2")
                .replace(Regex("""\b(cubed)\b""", RegexOption.IGNORE_CASE), "^3")
                .replace(Regex("""\b(square)\b""", RegexOption.IGNORE_CASE), "^2")
                .replace(Regex("""\b(cube)\b""", RegexOption.IGNORE_CASE), "^3")

            // 3. Mathematical operators with strict word boundaries
            res = res.replace(Regex("""\b(plus)\b""", RegexOption.IGNORE_CASE), "+")
                .replace(Regex("""\b(minus)\b""", RegexOption.IGNORE_CASE), "-")
                .replace(Regex("""\b(times|into)\b""", RegexOption.IGNORE_CASE), "*")
                .replace(Regex("""\b(equals)\b""", RegexOption.IGNORE_CASE), "=")

            // 4. Hindi math operator terms (Devanagari Unicode-aware)
            res = res.replace(Regex("""(?U)\b(प्लस|धन)\b"""), "+")
                .replace(Regex("""(?U)\b(माइनस|ऋण)\b"""), "-")
                .replace(Regex("""(?U)\b(गुणा)\b"""), "*")
                .replace(Regex("""(?U)\b(भाग|बटा|बटे)\b"""), "/")
                .replace(Regex("""(?U)\b(बराबर)\b"""), "=")

            // 5. Hindi math context "का" or "ka" (meaning 'of', e.g. 50 का 20% or 10 ka 5)
            // Strictly matched only as an isolated word or between numeric/variable tokens to prevent altering words like "विकास" or "make"
            res = res.replace(Regex("""\bka\b""", RegexOption.IGNORE_CASE), "*")
                .replace(Regex("""(?U)(?<=\d|\)|[a-z])\s*का\s*(?=\d|\(|[a-z])"""), " * ")
                .replace(Regex("""(?U)(?<=^|\s)का(?=\s|$)"""), "*")

            // Clean up repeated spaces
            res = res.replace(Regex("""\s+"""), " ").trim()
            return res
        }
    }

    @Volatile
    private var activeIsHindi: Boolean = false

    fun startListening(isHindi: Boolean = (Locale.getDefault().language == "hi")) {
        // Prevent rapid double-tap races while starting or already listening
        if (_voiceState.value is VoiceState.Starting || _voiceState.value is VoiceState.Listening) {
            return
        }

        activeIsHindi = isHindi

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _voiceState.value = VoiceState.Error(
                if (isHindi) "इस डिवाइस पर ऑफ़लाइन वॉइस पहचान उपलब्ध नहीं है"
                else "Speech recognition not available on device"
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

            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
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

                    override fun onEndOfSpeech() {
                        // Will deliver results or error shortly
                    }

                    override fun onError(error: Int) {
                        if (sessionId != currentSessionId) return
                        val hi = activeIsHindi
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
                                if (hi) "ऑफ़लाइन वॉइस पैक उपलब्ध नहीं है। डिवाइस सेटिंग्स में ऑफ़लाइन स्पीच पैक डाउनलोड करें या टाइप करें।"
                                else "Offline voice pack unavailable. Download offline speech data in device settings or type your equation."
                            else ->
                                if (hi) "वॉइस पहचान रुक गई। कृपया पुनः प्रयास करें।" else "Voice recognition stopped."
                        }
                        _voiceState.value = VoiceState.Error(message)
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
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            Logger.e("Failed to start speech recognizer", e, "FloatingVoiceRecognizer")
            destroy()
            _voiceState.value = VoiceState.Error(
                e.localizedMessage ?: if (isHindi) "माइक्रोफ़ोन शुरू नहीं हो सका" else "Failed to start microphone"
            )
        }
    }

    fun stopListening() {
        try {
            if (_voiceState.value is VoiceState.Starting) {
                // Cancel before recognition began
                destroy()
            } else {
                speechRecognizer?.stopListening()
            }
        } catch (e: Exception) {
            Logger.w("Error stopping listening: ${e.message}", "FloatingVoiceRecognizer")
            destroy()
        }
    }

    /**
     * Resets terminal states (Success / Error) back to Idle after UI consumption
     * so recomposition never replays stale recognition outcomes.
     */
    fun resetState() {
        _rmsLevel.value = 0f
        _partialText.value = ""
        if (_voiceState.value is VoiceState.Success || _voiceState.value is VoiceState.Error) {
            _voiceState.value = VoiceState.Idle
        }
    }

    fun destroy() {
        currentSessionId++
        _rmsLevel.value = 0f
        _partialText.value = ""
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

    /**
     * Converts spoken natural phrases into standard mathematical syntax.
     */
    fun normalizeVoiceMathInput(spoken: String): String = Companion.normalizeVoiceMathInput(spoken)
}
