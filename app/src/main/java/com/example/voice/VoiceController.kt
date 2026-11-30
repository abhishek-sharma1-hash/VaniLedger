package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import com.example.data.VoiceLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class VoiceRecognitionUiState(
    val isListening: Boolean = false,
    val partialTranscript: String = "",
    val finalTranscript: String = "",
    val rmsDb: Float = 0f,
    val errorMessage: String? = null,
    val isSpeechAvailable: Boolean = true
)

class VoiceController(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(
        VoiceRecognitionUiState(
            isSpeechAvailable = SpeechRecognizer.isRecognitionAvailable(context)
        )
    )
    val state: StateFlow<VoiceRecognitionUiState> = _state.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var isTtsReady = false
    private var pendingSpeech: Pair<String, VoiceLanguage>? = null

    private var isContinuousMode = false
    private var activeLanguage: VoiceLanguage = VoiceLanguage.HINGLISH
    private val accumulatedSegments = mutableListOf<String>()
    private var latestPartialSegment: String = ""
    private var onLiveTranscriptCallback: ((String) -> Unit)? = null
    private var onFinalResultCallback: ((String) -> Unit)? = null

    init {
        initTts()
    }

    private fun initTts() {
        textToSpeech = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isTtsReady = true
                configureTtsLocale(VoiceLanguage.HINGLISH)
                pendingSpeech?.let { (text, lang) ->
                    pendingSpeech = null
                    speak(text, lang)
                }
            }
        }
    }

    private fun configureTtsLocale(language: VoiceLanguage) {
        val tts = textToSpeech ?: return
        val preferredLocale = when (language) {
            VoiceLanguage.ENGLISH_IN -> Locale("en", "IN")
            VoiceLanguage.HINDI -> Locale("hi", "IN")
            VoiceLanguage.HINGLISH -> Locale("hi", "IN")
        }
        val result = tts.setLanguage(preferredLocale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            val fallbackResult = tts.setLanguage(Locale("en", "IN"))
            if (fallbackResult == TextToSpeech.LANG_MISSING_DATA || fallbackResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(Locale.US)
            }
        }
        tts.setSpeechRate(0.96f)
    }

    fun speak(message: String, language: VoiceLanguage) {
        if (message.isBlank()) return
        if (!isTtsReady) {
            pendingSpeech = message to language
            return
        }
        configureTtsLocale(language)
        textToSpeech?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "vaniledger_tts_${System.currentTimeMillis()}")
    }

    /**
     * Smart continuous listening with NO fixed countdown timer.
     * Seamlessly bridges pauses until all required fields (Customer Name, Item, Quantity, Amount)
     * are detected (which auto-stops recognition and triggers Hands-Free mode) or until stopped manually.
     */
    fun startContinuousListening(
        language: VoiceLanguage,
        onLiveUpdate: (String) -> Unit,
        onSessionComplete: (String) -> Unit
    ) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _state.value = _state.value.copy(
                isListening = false,
                isSpeechAvailable = false,
                errorMessage = "Voice recognition service is unavailable on this device. You can type a phrase or tap a quick example below."
            )
            return
        }

        stopListening()

        isContinuousMode = true
        activeLanguage = language
        accumulatedSegments.clear()
        latestPartialSegment = ""
        onLiveTranscriptCallback = onLiveUpdate
        onFinalResultCallback = onSessionComplete

        _state.value = _state.value.copy(
            isListening = true,
            partialTranscript = "",
            finalTranscript = "",
            errorMessage = null
        )

        launchRecognizerPass(language, isSingleShot = false)
    }

    /**
     * Quick single-shot listening for hands-free confirmation commands ("Save", "Haan", "Dobara", "Cancel").
     */
    fun startListening(language: VoiceLanguage, onResult: (String) -> Unit) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _state.value = _state.value.copy(
                isListening = false,
                isSpeechAvailable = false,
                errorMessage = "Voice recognition service is unavailable on this device."
            )
            return
        }

        stopListening()

        isContinuousMode = false
        activeLanguage = language
        accumulatedSegments.clear()
        latestPartialSegment = ""
        onLiveTranscriptCallback = null
        onFinalResultCallback = onResult

        _state.value = _state.value.copy(
            isListening = true,
            partialTranscript = "",
            errorMessage = null
        )

        launchRecognizerPass(language, isSingleShot = true)
    }

    /**
     * Ends an active continuous listening session immediately and delivers the
     * full accumulated transcript.
     */
    fun finishContinuousSession() {
        if (!isContinuousMode) {
            stopListening()
            return
        }
        val combined = buildCombinedTranscript()
        val callback = onFinalResultCallback
        stopListening()
        if (combined.isNotBlank()) {
            _state.value = _state.value.copy(
                finalTranscript = combined,
                partialTranscript = combined,
                errorMessage = null
            )
            callback?.invoke(combined)
        } else {
            _state.value = _state.value.copy(
                errorMessage = "No speech detected. Tap the mic and speak customer name, item, quantity, and amount."
            )
        }
    }

    private fun buildCombinedTranscript(): String {
        val all = buildList {
            addAll(accumulatedSegments)
            if (latestPartialSegment.isNotBlank()) {
                val lastCommitted = accumulatedSegments.lastOrNull().orEmpty()
                if (!lastCommitted.equals(latestPartialSegment, ignoreCase = true)) {
                    add(latestPartialSegment)
                }
            }
        }
        return all.joinToString(" ").replace(Regex("\\s+"), " ").trim()
    }

    private fun launchRecognizerPass(language: VoiceLanguage, isSingleShot: Boolean) {
        destroyRecognizerOnly()

        val recognizer = SpeechRecognizer.createSpeechRecognizer(context).also {
            speechRecognizer = it
        }

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _state.value = _state.value.copy(isListening = true, errorMessage = null)
            }

            override fun onBeginningOfSpeech() {
                _state.value = _state.value.copy(isListening = true)
            }

            override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                _state.value = _state.value.copy(rmsDb = normalized)
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                if (!isContinuousMode) {
                    _state.value = _state.value.copy(isListening = false, rmsDb = 0f)
                }
            }

            override fun onError(error: Int) {
                if (isContinuousMode) {
                    val isRecoverable = error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                    if (isRecoverable) {
                        if (latestPartialSegment.isNotBlank()) {
                            accumulatedSegments.add(latestPartialSegment)
                            latestPartialSegment = ""
                        }
                        mainHandler.postDelayed({
                            if (isContinuousMode) {
                                launchRecognizerPass(activeLanguage, isSingleShot = false)
                            }
                        }, 200L)
                        return
                    }
                }

                val friendlyError = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Could not capture audio. Please check your microphone."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required for voice entry."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "Network issue while recognizing speech. Try again or type manually."
                    SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that clearly. Please tap the mic and speak again."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected. Tap the mic and speak your entry."
                    else -> "Voice input paused. Tap the mic to retry or use manual entry."
                }
                isContinuousMode = false
                _state.value = _state.value.copy(
                    isListening = false,
                    rmsDb = 0f,
                    errorMessage = friendlyError
                )
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val best = matches?.firstOrNull().orEmpty().trim()

                if (isContinuousMode) {
                    if (best.isNotBlank()) {
                        accumulatedSegments.add(best)
                    }
                    latestPartialSegment = ""
                    val combined = buildCombinedTranscript()
                    _state.value = _state.value.copy(
                        partialTranscript = combined,
                        finalTranscript = combined,
                        rmsDb = 0f,
                        errorMessage = null
                    )
                    if (combined.isNotBlank()) {
                        onLiveTranscriptCallback?.invoke(combined)
                    }
                    // If onLiveTranscriptCallback didn't auto-stop (all 4 details not complete yet), keep listening
                    if (isContinuousMode) {
                        mainHandler.postDelayed({
                            if (isContinuousMode) {
                                launchRecognizerPass(activeLanguage, isSingleShot = false)
                            }
                        }, 180L)
                    }
                } else {
                    _state.value = _state.value.copy(
                        isListening = false,
                        rmsDb = 0f,
                        finalTranscript = best,
                        partialTranscript = best,
                        errorMessage = if (best.isBlank()) "Didn't catch that. Please try again." else null
                    )
                    if (best.isNotBlank()) {
                        onFinalResultCallback?.invoke(best)
                    }
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty().trim()
                if (partial.isNotBlank()) {
                    if (isContinuousMode) {
                        latestPartialSegment = partial
                        val combined = buildCombinedTranscript()
                        _state.value = _state.value.copy(partialTranscript = combined)
                        onLiveTranscriptCallback?.invoke(combined)
                    } else {
                        _state.value = _state.value.copy(partialTranscript = partial)
                    }
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val silenceMs = if (isSingleShot) 10_000L else 15_000L
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.localeTag)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, language == VoiceLanguage.HINDI)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, silenceMs)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, silenceMs)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2_500L)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak customer name, item, quantity & amount")
        }

        runCatching {
            recognizer.startListening(intent)
        }.onFailure {
            isContinuousMode = false
            _state.value = _state.value.copy(
                isListening = false,
                errorMessage = "Unable to start microphone right now. You can type or tap a sample phrase."
            )
        }
    }

    private fun destroyRecognizerOnly() {
        runCatching {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    fun stopListening() {
        isContinuousMode = false
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizerOnly()
        _state.value = _state.value.copy(
            isListening = false,
            rmsDb = 0f
        )
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }

    fun release() {
        stopListening()
        runCatching {
            textToSpeech?.stop()
            textToSpeech?.shutdown()
        }
        textToSpeech = null
    }
}
