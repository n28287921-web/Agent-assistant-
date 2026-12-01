package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

private const val TAG = "BilingualVoiceManager"

class BilingualVoiceManager(context: Context) {

    private val appContext = context.applicationContext

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private val _activeVoiceInfo = MutableStateFlow("Initializing female voice...")
    val activeVoiceInfo: StateFlow<String> = _activeVoiceInfo.asStateFlow()

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var hindiFemaleVoice: Voice? = null
    private var englishFemaleVoice: Voice? = null

    private var speechRecognizer: SpeechRecognizer? = null

    init {
        initTextToSpeech()
    }

    private fun initTextToSpeech() {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                selectFemaleVoices()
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
            } else {
                _activeVoiceInfo.value = "TTS engine unavailable (status=$status)"
                Log.e(TAG, "TTS initialization failed: $status")
            }
        }
    }

    private fun selectFemaleVoices() {
        val engine = tts ?: return
        val voices = runCatching { engine.voices }.getOrNull().orEmpty()

        fun findBestFemaleVoice(languageCodes: List<String>): Voice? {
            val matching = voices.filter { v ->
                val tag = v.locale.toLanguageTag().lowercase(Locale.ROOT)
                languageCodes.any { code -> tag.startsWith(code.lowercase(Locale.ROOT)) }
            }
            // Prefer voices explicitly labeled female or common Google female voice codes
            return matching.firstOrNull { v ->
                val name = v.name.lowercase(Locale.ROOT)
                val features = v.features?.joinToString(",").orEmpty().lowercase(Locale.ROOT)
                name.contains("female") ||
                    features.contains("female") ||
                    name.contains("-hi-in-x-hia") ||
                    name.contains("-hi-in-x-hie") ||
                    name.contains("-en-in-x-ena") ||
                    name.contains("-en-in-x-end") ||
                    name.contains("-en-us-x-sfg") ||
                    name.contains("-en-us-x-tpf")
            } ?: matching.firstOrNull()
        }

        hindiFemaleVoice = findBestFemaleVoice(listOf("hi-in", "hi"))
        englishFemaleVoice = findBestFemaleVoice(listOf("en-in", "en-us", "en-gb", "en"))

        val hiLabel = hindiFemaleVoice?.name ?: "Default hi-IN"
        val enLabel = englishFemaleVoice?.name ?: "Default en-IN"
        _activeVoiceInfo.value = "Female Voice Ready • HI: $hiLabel | EN: $enLabel"
    }

    fun speak(text: String, languageMode: String = "AUTO") {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return
        val engine = tts
        if (engine == null || !ttsReady) {
            Log.w(TAG, "TTS not ready yet; skipping speech.")
            return
        }

        val isHindi = when (languageMode) {
            "HI" -> true
            "EN" -> false
            else -> looksLikeHindi(cleanText)
        }

        if (isHindi) {
            val hiLocale = Locale("hi", "IN")
            val chosen = hindiFemaleVoice
            if (chosen != null) {
                engine.voice = chosen
            } else {
                engine.language = hiLocale
            }
        } else {
            val enLocale = Locale("en", "IN")
            val chosen = englishFemaleVoice
            if (chosen != null) {
                engine.voice = chosen
            } else {
                engine.language = enLocale
            }
        }

        // Slightly elevated pitch for warm female assistant timbre
        engine.setPitch(1.08f)
        engine.setSpeechRate(0.98f)
        engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
    }

    fun stopSpeaking() {
        tts?.stop()
        _isSpeaking.value = false
    }

    fun startListening(
        languageMode: String = "AUTO",
        onFinalResult: (String) -> Unit
    ) {
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _voiceError.value = "Speech recognition service is not installed on this device."
            return
        }
        _voiceError.value = null
        _partialTranscript.value = ""
        stopSpeaking()

        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _isListening.value = true
                }

                override fun onBeginningOfSpeech() {
                    _isListening.value = true
                }

                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    _isListening.value = false
                }

                override fun onError(error: Int) {
                    _isListening.value = false
                    _voiceError.value = mapSpeechError(error)
                }

                override fun onResults(results: Bundle?) {
                    _isListening.value = false
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull().orEmpty().trim()
                    _partialTranscript.value = ""
                    if (best.isNotEmpty()) {
                        onFinalResult(best)
                    } else {
                        _voiceError.value = "No speech detected. Try speaking clearly."
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (partial.isNotBlank()) {
                        _partialTranscript.value = partial
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }

        val localeTag = when (languageMode) {
            "HI" -> "hi-IN"
            "EN" -> "en-US"
            else -> "en-IN" // en-IN supports natural Hindi/Hinglish + English code-switching on Google Speech
        }

        val recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        speechRecognizer?.startListening(recognizerIntent)
    }

    fun stopListening() {
        speechRecognizer?.stopListening()
        _isListening.value = false
    }

    fun clearError() {
        _voiceError.value = null
    }

    fun release() {
        speechRecognizer?.destroy()
        speechRecognizer = null
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    private fun looksLikeHindi(text: String): Boolean {
        if (text.any { it in '\u0900'..'\u097F' }) return true
        val lower = text.lowercase(Locale.ROOT)
        val hindiMarkers = listOf(
            "namaste", "kaise", "karo", "bhejo", "kholo", "lagao",
            "haan", "nahi", "abhi", "aap", "main ", "hoon", "raha", "rahi", "kripya"
        )
        return hindiMarkers.any { lower.contains(it) }
    }

    private fun mapSpeechError(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "Speech recognition network error."
        SpeechRecognizer.ERROR_NO_MATCH -> "Could not understand speech. Please try again."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice recognizer is busy."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech heard before timeout."
        else -> "Voice input error ($code)."
    }
}
