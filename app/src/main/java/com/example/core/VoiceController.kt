package com.example.core

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "VoiceController"

class VoiceController(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var tts: TextToSpeech? = try {
        TextToSpeech(appContext, this)
    } catch (e: Exception) {
        Log.e(TAG, "Failed to construct TextToSpeech", e)
        null
    }
    private var ttsReady = false
    private var lastUtteranceId: String? = null
    private var pendingSpeech: Pair<String, String>? = null

    private var speechRecognizer: SpeechRecognizer? = null
    private var onFinalTranscript: ((String) -> Unit)? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    // Normalized 0f..1f microphone level derived from onRmsChanged
    private val _soundLevel = MutableStateFlow(0f)
    val soundLevel: StateFlow<Float> = _soundLevel.asStateFlow()

    private val _peakSoundLevel = MutableStateFlow(0f)
    val peakSoundLevel: StateFlow<Float> = _peakSoundLevel.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private val _ttsReadyState = MutableStateFlow(false)
    val ttsReadyState: StateFlow<Boolean> = _ttsReadyState.asStateFlow()

    private val _lipLevel = MutableStateFlow(0f)
    val lipLevel: StateFlow<Float> = _lipLevel.asStateFlow()

    private var activeWordBurst = 0f

    init {
        if (tts == null) {
            _voiceError.value = "Text-to-Speech engine could not be initialized on this device."
        }
    }

    override fun onInit(status: Int) {
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) {
            ttsReady = false
            _ttsReadyState.value = false
            Log.e(TAG, "TextToSpeech init failed with status=$status")
            _voiceError.value = "Text-to-Speech engine failed to start (code $status). Check device Speech Services."
            return
        }

        val usResult = engine.setLanguage(Locale.US)
        if (usResult == TextToSpeech.LANG_MISSING_DATA || usResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            val defaultLocale = Locale.getDefault()
            val fallbackResult = engine.setLanguage(defaultLocale)
            if (fallbackResult == TextToSpeech.LANG_MISSING_DATA || fallbackResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.w(TAG, "TTS language missing/unsupported for both en-US and $defaultLocale")
                _voiceError.value = "Text-to-Speech voice data is missing on this device. Install a voice in Android Settings."
            }
        }

        engine.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )

        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _isSpeaking.value = true
                activeWordBurst = 0.85f
                _lipLevel.value = 0.85f
            }

            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                // Modulate mouth openness with word length/position for crisp syllable lip-sync
                val span = (end - start).coerceIn(1, 12)
                val target = (0.35f + (span / 12f) * 0.65f).coerceIn(0.35f, 1.0f)
                activeWordBurst = target
                _lipLevel.value = target
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId == null || utteranceId == lastUtteranceId) {
                    _isSpeaking.value = false
                    activeWordBurst = 0f
                    _lipLevel.value = 0f
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _isSpeaking.value = false
                activeWordBurst = 0f
                _lipLevel.value = 0f
                _voiceError.value = "Text-to-Speech playback failed."
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                _isSpeaking.value = false
                activeWordBurst = 0f
                _lipLevel.value = 0f
                _voiceError.value = "Text-to-Speech playback error (code $errorCode)."
            }
        })

        ttsReady = true
        _ttsReadyState.value = true

        pendingSpeech?.let { (text, profile) ->
            pendingSpeech = null
            speakChunked(text, profile)
        }
    }

    fun clearError() {
        _voiceError.value = null
    }

    fun isSpeechRecognitionAvailable(): Boolean {
        return try {
            SpeechRecognizer.isRecognitionAvailable(appContext)
        } catch (_: Exception) {
            false
        }
    }

    fun speakChunked(text: String, voiceProfile: String, tone: SoulToneState? = null) {
        val clean = TtsHumanizer.prepare(text)
        if (clean.isBlank()) return

        val engine = tts
        if (engine == null) {
            _voiceError.value = "Text-to-Speech engine is not available on this device."
            return
        }
        if (!ttsReady) {
            pendingSpeech = clean to voiceProfile
            return
        }

        val (basePitch, baseRate) = when (voiceProfile) {
            "af_bella" -> 1.06f to 1.04f
            "af_sarah" -> 1.12f to 0.98f
            "am_adam" -> 0.88f to 1.02f
            "bf_emma" -> 1.02f to 0.96f
            else -> 1.0f to 1.0f
        }
        val pitch = (basePitch * (tone?.pitchMultiplier ?: 1f)).coerceIn(0.8f, 1.25f)
        val rate = (baseRate * (tone?.rateMultiplier ?: 1f)).coerceIn(0.8f, 1.25f)
        engine.setPitch(pitch)
        engine.setSpeechRate(rate)

        val maxLen = TextToSpeech.getMaxSpeechInputLength().coerceAtLeast(1000) - 50
        val rawSentences = clean.split(Regex("(?<=[.!?])\\s+")).filter { it.isNotBlank() }
        val chunks = buildList {
            for (sentence in rawSentences) {
                if (sentence.length <= maxLen) {
                    add(sentence)
                } else {
                    var idx = 0
                    while (idx < sentence.length) {
                        val end = (idx + maxLen).coerceAtMost(sentence.length)
                        add(sentence.substring(idx, end))
                        idx = end
                    }
                }
            }
        }
        if (chunks.isEmpty()) return

        val batchId = System.currentTimeMillis()
        lastUtteranceId = "hydra_utt_${batchId}_${chunks.lastIndex}"
        var queuedAny = false
        chunks.forEachIndexed { idx, chunk ->
            val mode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val res = engine.speak(chunk, mode, null, "hydra_utt_${batchId}_$idx")
            if (res == TextToSpeech.SUCCESS) {
                queuedAny = true
            } else {
                Log.e(TAG, "tts.speak returned ERROR for chunk $idx")
            }
        }
        if (queuedAny) {
            _isSpeaking.value = true
            _voiceError.value = null
        } else {
            _isSpeaking.value = false
            _voiceError.value = "Text-to-Speech failed to speak. Check device TTS engine in Android Settings."
        }
    }

    fun startListening(onResult: (String) -> Unit) {
        mainHandler.post {
            _voiceError.value = null
            _partialTranscript.value = ""
            _soundLevel.value = 0f
            _peakSoundLevel.value = 0f

            if (!isSpeechRecognitionAvailable()) {
                _isListening.value = false
                _voiceError.value = "No speech recognition service is available on this device. Install or enable Google Speech Services."
                return@post
            }

            // Interrupt active TTS so mic doesn't hear the app speaking
            stopSpeakingOnly()

            try {
                if (speechRecognizer == null) {
                    speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
                }
                val recognizer = speechRecognizer ?: run {
                    _voiceError.value = "Could not create SpeechRecognizer on this device."
                    return@post
                }
                onFinalTranscript = onResult

                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                        _voiceError.value = null
                    }

                    override fun onBeginningOfSpeech() {
                        _isListening.value = true
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        // Typical Android SpeechRecognizer RMS range is roughly -2 dB .. 10 dB
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        _soundLevel.value = normalized
                        if (normalized > _peakSoundLevel.value) {
                            _peakSoundLevel.value = normalized
                        }
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        _soundLevel.value = 0f
                    }

                    override fun onError(error: Int) {
                        _isListening.value = false
                        _soundLevel.value = 0f
                        _partialTranscript.value = ""
                        val message = describeSpeechError(error, _peakSoundLevel.value)
                        Log.w(TAG, "SpeechRecognizer error=$error peak=${_peakSoundLevel.value} ($message)")
                        _voiceError.value = message
                    }

                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        _soundLevel.value = 0f
                        val text = results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        _partialTranscript.value = ""
                        if (text.isNotEmpty()) {
                            onFinalTranscript?.invoke(text)
                        } else {
                            val peakPct = (_peakSoundLevel.value * 100).toInt()
                            _voiceError.value = if (_peakSoundLevel.value < 0.08f) {
                                "No microphone audio reached the app (peak $peakPct%). If using the browser emulator, live mic audio may not be passed through."
                            } else {
                                "Mic heard audio (peak $peakPct%), but no words were matched. Speak closer and try again."
                            }
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        if (partial.isNotEmpty()) {
                            _partialTranscript.value = partial
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 3000L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
                }

                _isListening.value = true
                recognizer.startListening(intent)
            } catch (e: Exception) {
                Log.e(TAG, "startListening failed", e)
                _isListening.value = false
                _soundLevel.value = 0f
                _voiceError.value = "Voice input failed to start: ${e.localizedMessage ?: e::class.java.simpleName}"
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {
                // Ignore stop errors when already idle
            }
            _isListening.value = false
            _soundLevel.value = 0f
        }
    }

    fun cancelListening() {
        mainHandler.post {
            try {
                speechRecognizer?.cancel()
            } catch (_: Exception) {
                // Ignore cancel errors
            }
            _isListening.value = false
            _soundLevel.value = 0f
            _partialTranscript.value = ""
        }
    }

    private fun stopSpeakingOnly() {
        try {
            tts?.stop()
        } catch (_: Exception) {
            // Ignore
        }
        _isSpeaking.value = false
        activeWordBurst = 0f
        _lipLevel.value = 0f
    }

    fun stop() {
        stopSpeakingOnly()
        cancelListening()
    }

    fun shutdown() {
        stopSpeakingOnly()
        mainHandler.post {
            try {
                speechRecognizer?.destroy()
            } catch (_: Exception) {
                // Ignore
            }
            speechRecognizer = null
            onFinalTranscript = null
        }
        try {
            tts?.shutdown()
        } catch (_: Exception) {
            // Ignore
        }
        tts = null
        ttsReady = false
        _ttsReadyState.value = false
        _isSpeaking.value = false
        _isListening.value = false
        _soundLevel.value = 0f
        _partialTranscript.value = ""
    }

    private fun describeSpeechError(code: Int, peak: Float): String {
        val peakPct = (peak * 100).toInt()
        return when (code) {
            SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error — check that no other app is using the mic."
            SpeechRecognizer.ERROR_CLIENT -> "Speech recognizer client error. Try tapping the mic again."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required for voice input."
            SpeechRecognizer.ERROR_NETWORK -> "Speech recognition network error. Check your internet connection."
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech recognition timed out. Check your connection and try again."
            SpeechRecognizer.ERROR_NO_MATCH -> if (peak < 0.08f) {
                "No microphone audio reached the app (peak $peakPct%). The browser emulator may not pass live mic audio — test on your phone or check mic mute."
            } else {
                "Mic picked up audio (peak $peakPct%), but couldn't match speech clearly. Try speaking closer to the mic."
            }
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy. Wait a moment and try again."
            SpeechRecognizer.ERROR_SERVER -> "Speech recognition server error. Try again shortly."
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> if (peak < 0.08f) {
                "No microphone audio detected (peak $peakPct%). Check mic mute or test on a real phone if using the emulator."
            } else {
                "Stopped listening after hearing sound (peak $peakPct%). Tap mic and speak clearly."
            }
            SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "Too many speech requests. Wait a second and try again."
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "Selected language isn't supported by the device recognizer."
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "Speech language pack isn't downloaded on this device."
            else -> "Speech recognition failed (error code $code)."
        }
    }
}
