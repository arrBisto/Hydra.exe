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
import android.speech.tts.Voice
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

private const val TAG = "VoiceController"

data class InstalledVoiceOption(
    val name: String,
    val label: String,
    val localeTag: String,
    val quality: Int,
    val isNetwork: Boolean
)

class VoiceController(
    context: Context,
    private val vaultStore: EncryptedVaultStore? = null
) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val neuralTtsClient: NeuralTtsClient? = vaultStore?.let { NeuralTtsClient(it) }

    private var tts: TextToSpeech? = try {
        TextToSpeech(appContext, this)
    } catch (e: Exception) {
        Log.e(TAG, "Failed to construct TextToSpeech", e)
        null
    }
    private var ttsReady = false
    private var lastUtteranceId: String? = null
    private var pendingSpeech: Triple<String, HydraSettings?, Pair<String, SoulToneState?>>? = null
    private var activeNeuralJob: Job? = null
    private var lastAppliedVoiceName: String = ""
    private var cachedInstalledVoices: List<Voice> = emptyList()

    private var speechRecognizer: SpeechRecognizer? = null
    private var onFinalTranscript: ((String) -> Unit)? = null
    private var onBatchFinished: (() -> Unit)? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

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

    private val _availableVoices = MutableStateFlow<List<InstalledVoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<InstalledVoiceOption>> = _availableVoices.asStateFlow()

    private val _activeTtsLabel = MutableStateFlow("Device Neural")
    val activeTtsLabel: StateFlow<String> = _activeTtsLabel.asStateFlow()

    init {
        if (tts == null) {
            _voiceError.value = "Text-to-Speech engine could not be initialized on this device."
        }
    }

    fun setOnSpeechBatchFinished(callback: (() -> Unit)?) {
        onBatchFinished = callback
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

        refreshInstalledVoices(engine)

        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _isSpeaking.value = true
                _lipLevel.value = 0.78f
            }

            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                val span = (end - start).coerceIn(1, 12)
                val target = (0.36f + (span / 12f) * 0.64f).coerceIn(0.36f, 1.0f)
                _lipLevel.value = target
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId == null || utteranceId == lastUtteranceId) {
                    _isSpeaking.value = false
                    _lipLevel.value = 0f
                    mainHandler.post { onBatchFinished?.invoke() }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _isSpeaking.value = false
                _lipLevel.value = 0f
                _voiceError.value = "Text-to-Speech playback failed."
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                _isSpeaking.value = false
                _lipLevel.value = 0f
                _voiceError.value = "Text-to-Speech playback error (code $errorCode)."
            }
        })

        ttsReady = true
        _ttsReadyState.value = true

        // Fixed bug: now preserves SoulToneState & HydraSettings when speech was queued before onInit!
        pendingSpeech?.let { (text, pendingSettings, profileAndTone) ->
            pendingSpeech = null
            if (pendingSettings != null) {
                speakWithSettings(text, pendingSettings, profileAndTone.second)
            } else {
                speakChunked(text, profileAndTone.first, profileAndTone.second)
            }
        }
    }

    private fun refreshInstalledVoices(engine: TextToSpeech) {
        val raw = runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        cachedInstalledVoices = raw
        val options = raw
            .filter { it.locale?.language.equals("en", ignoreCase = true) }
            .sortedWith(
                compareByDescending<Voice> { scoreVoiceQuality(it) }
                    .thenBy { it.name }
            )
            .take(18)
            .map { v ->
                val locTag = v.locale?.toLanguageTag().orEmpty()
                val qualityLabel = when {
                    v.quality >= Voice.QUALITY_VERY_HIGH -> "HD"
                    v.quality >= Voice.QUALITY_HIGH -> "HQ"
                    else -> "STD"
                }
                val shortName = v.name
                    .removePrefix("en-us-x-")
                    .removePrefix("en-gb-x-")
                    .removeSuffix("-local")
                    .removeSuffix("-network")
                    .replace('-', ' ')
                    .uppercase(Locale.US)
                InstalledVoiceOption(
                    name = v.name,
                    label = "$shortName ($qualityLabel)",
                    localeTag = locTag,
                    quality = v.quality,
                    isNetwork = v.isNetworkConnectionRequired
                )
            }
        _availableVoices.value = options
    }

    private fun scoreVoiceQuality(v: Voice): Int {
        var score = v.quality
        val lower = v.name.lowercase(Locale.US)
        if ("neural" in lower || "wavenet" in lower || "studio" in lower) score += 200
        if (!v.isNetworkConnectionRequired) score += 40 // fast & reliable offline
        if (v.locale?.country.equals("US", ignoreCase = true)) score += 20
        return score
    }

    private fun applyBestAndroidVoice(engine: TextToSpeech, voiceProfile: String, preferredVoiceName: String) {
        val desiredName = preferredVoiceName.trim()
        val chosen: Voice? = if (desiredName.isNotEmpty()) {
            cachedInstalledVoices.firstOrNull { it.name == desiredName }
        } else {
            val targetCountry = if (voiceProfile == "bf_emma") "GB" else "US"
            val prefersMale = voiceProfile == "am_adam"
            cachedInstalledVoices
                .filter { it.locale?.language.equals("en", ignoreCase = true) }
                .sortedWith(
                    compareByDescending<Voice> { v ->
                        var s = scoreVoiceQuality(v)
                        if (v.locale?.country.equals(targetCountry, ignoreCase = true)) s += 150
                        val n = v.name.lowercase(Locale.US)
                        val soundsMale = ("male" in n && "female" !in n) || "-iom-" in n || "-rjs-" in n || "-tpd-" in n
                        val soundsFemale = "female" in n || "-sfg-" in n || "-tpc-" in n || "-iob-" in n || "-fis-" in n
                        if (prefersMale && soundsMale) s += 80
                        if (!prefersMale && soundsFemale) s += 80
                        s
                    }
                )
                .firstOrNull()
        }

        if (chosen != null && chosen.name != lastAppliedVoiceName) {
            val res = runCatching { engine.setVoice(chosen) }.getOrDefault(TextToSpeech.ERROR)
            if (res == TextToSpeech.SUCCESS) {
                lastAppliedVoiceName = chosen.name
            }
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

    /**
     * Speaks full text using the user's configured TTS engine:
     * tries streaming neural cloud TTS (ElevenLabs / OpenAI) when configured & enabled,
     * and gracefully falls back to high-quality Android Neural TTS with no silent failure.
     */
    fun speakWithSettings(
        text: String,
        settings: HydraSettings,
        tone: SoulToneState? = null,
        notifyBatchFinished: Boolean = true
    ) {
        val clean = TtsHumanizer.prepare(text)
        if (clean.isBlank()) return

        val resolvedNeural = neuralTtsClient?.resolveEngine(settings.ttsEngineMode)
        if (resolvedNeural != null && neuralTtsClient != null) {
            stopSpeakingOnly()
            activeNeuralJob = scope.launch {
                _activeTtsLabel.value = resolvedNeural
                _voiceError.value = null
                val effectiveSpeed = (settings.ttsSpeedScale * (tone?.rateMultiplier ?: 1f)).coerceIn(0.75f, 1.35f)
                val result = neuralTtsClient.streamAndPlay(
                    text = clean,
                    engineMode = settings.ttsEngineMode,
                    openAiVoice = settings.openAiTtsVoice,
                    elevenLabsVoiceId = settings.elevenLabsVoiceId,
                    speed = effectiveSpeed,
                    onAmplitude = { amp -> _lipLevel.value = amp },
                    onStarted = { _isSpeaking.value = true }
                )
                if (result.isSuccess) {
                    _isSpeaking.value = false
                    _lipLevel.value = 0f
                    if (notifyBatchFinished) onBatchFinished?.invoke()
                } else {
                    Log.w(TAG, "Neural TTS failed; falling back to Device Neural", result.exceptionOrNull())
                    _activeTtsLabel.value = "Device Neural (fallback)"
                    speakDeviceInternal(
                        clean = clean,
                        voiceProfile = settings.activeVoiceProfile,
                        preferredVoiceName = settings.androidVoiceName,
                        speedScale = settings.ttsSpeedScale,
                        pitchScale = settings.ttsPitchScale,
                        tone = tone,
                        flush = true
                    )
                }
            }
            return
        }

        _activeTtsLabel.value = "Device Neural"
        speakDeviceInternal(
            clean = clean,
            voiceProfile = settings.activeVoiceProfile,
            preferredVoiceName = settings.androidVoiceName,
            speedScale = settings.ttsSpeedScale,
            pitchScale = settings.ttsPitchScale,
            tone = tone,
            flush = true
        )
    }

    /**
     * Queues a single completed sentence immediately during LLM streaming for sub-second first-voice.
     */
    fun speakStreamingSentence(
        sentence: String,
        settings: HydraSettings,
        tone: SoulToneState? = null,
        isFirst: Boolean
    ) {
        val clean = TtsHumanizer.prepare(sentence)
        if (clean.isBlank()) return
        if (isFirst) {
            activeNeuralJob?.cancel()
            activeNeuralJob = null
        }
        _activeTtsLabel.value = "Device Neural (Live Stream)"
        speakDeviceInternal(
            clean = clean,
            voiceProfile = settings.activeVoiceProfile,
            preferredVoiceName = settings.androidVoiceName,
            speedScale = settings.ttsSpeedScale,
            pitchScale = settings.ttsPitchScale,
            tone = tone,
            flush = isFirst
        )
    }

    fun previewVoice(settings: HydraSettings, tone: SoulToneState? = null) {
        val sample = "Voice check online. I am ready to assist whenever you need me."
        speakWithSettings(sample, settings, tone, notifyBatchFinished = false)
    }

    fun speakChunked(text: String, voiceProfile: String, tone: SoulToneState? = null) {
        val clean = TtsHumanizer.prepare(text)
        if (clean.isBlank()) return
        speakDeviceInternal(
            clean = clean,
            voiceProfile = voiceProfile,
            preferredVoiceName = "",
            speedScale = 1.0f,
            pitchScale = 1.0f,
            tone = tone,
            flush = true
        )
    }

    private fun speakDeviceInternal(
        clean: String,
        voiceProfile: String,
        preferredVoiceName: String,
        speedScale: Float,
        pitchScale: Float,
        tone: SoulToneState?,
        flush: Boolean
    ) {
        val engine = tts
        if (engine == null) {
            _voiceError.value = "Text-to-Speech engine is not available on this device."
            return
        }
        if (!ttsReady) {
            pendingSpeech = Triple(clean, null, voiceProfile to tone)
            return
        }

        applyBestAndroidVoice(engine, voiceProfile, preferredVoiceName)

        val (basePitch, baseRate) = when (voiceProfile) {
            "af_bella" -> 1.04f to 1.02f
            "af_sarah" -> 1.10f to 0.98f
            "am_adam" -> 0.89f to 1.01f
            "bf_emma" -> 1.01f to 0.96f
            else -> 1.0f to 1.0f
        }
        val pitch = (basePitch * pitchScale * (tone?.pitchMultiplier ?: 1f)).coerceIn(0.75f, 1.30f)
        val rate = (baseRate * speedScale * (tone?.rateMultiplier ?: 1f)).coerceIn(0.75f, 1.40f)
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

        val batchId = System.nanoTime()
        lastUtteranceId = "hydra_utt_${batchId}_${chunks.lastIndex}"
        var queuedAny = false
        chunks.forEachIndexed { idx, chunk ->
            val mode = if (flush && idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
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
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2200L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1900L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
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
            }
            _isListening.value = false
            _soundLevel.value = 0f
            _partialTranscript.value = ""
        }
    }

    private fun stopSpeakingOnly() {
        activeNeuralJob?.cancel()
        activeNeuralJob = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        _isSpeaking.value = false
        _lipLevel.value = 0f
    }

    fun stop() {
        stopSpeakingOnly()
        cancelListening()
    }

    fun shutdown() {
        stopSpeakingOnly()
        scope.cancel()
        mainHandler.post {
            try {
                speechRecognizer?.destroy()
            } catch (_: Exception) {
            }
            speechRecognizer = null
            onFinalTranscript = null
            onBatchFinished = null
        }
        try {
            tts?.shutdown()
        } catch (_: Exception) {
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
