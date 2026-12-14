package com.example.core

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import kotlin.math.sqrt

private const val TAG = "NeuralTtsClient"
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
private const val SAMPLE_RATE_HZ = 24_000

/**
 * Streams natural neural speech (raw 24 kHz 16-bit mono PCM) from OpenAI TTS or ElevenLabs
 * straight into [AudioTrack] with live RMS energy callbacks for genuine audio-driven lip-sync.
 */
class NeuralTtsClient(private val vaultStore: EncryptedVaultStore) {

    fun hasOpenAiKey(): Boolean = !vaultStore.readSecret("OPENAI_API_KEY").isNullOrBlank()
    fun hasElevenLabsKey(): Boolean =
        !vaultStore.readSecret("ELEVENLABS_API_KEY").isNullOrBlank() ||
            !vaultStore.readSecret("ELEVEN_LABS_API_KEY").isNullOrBlank()

    fun resolveEngine(requestedMode: String): String? = when (requestedMode) {
        HydraSettings.TTS_ENGINE_DEVICE -> null
        HydraSettings.TTS_ENGINE_OPENAI -> if (hasOpenAiKey()) HydraSettings.TTS_ENGINE_OPENAI else null
        HydraSettings.TTS_ENGINE_ELEVENLABS -> if (hasElevenLabsKey()) HydraSettings.TTS_ENGINE_ELEVENLABS else null
        else -> when {
            hasElevenLabsKey() -> HydraSettings.TTS_ENGINE_ELEVENLABS
            hasOpenAiKey() -> HydraSettings.TTS_ENGINE_OPENAI
            else -> null
        }
    }

    suspend fun streamAndPlay(
        text: String,
        engineMode: String,
        openAiVoice: String,
        elevenLabsVoiceId: String,
        speed: Float,
        onAmplitude: (Float) -> Unit,
        onStarted: () -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        val resolved = resolveEngine(engineMode)
            ?: return@withContext Result.failure(IllegalStateException("No neural TTS API key sealed in Vault."))

        val request = try {
            when (resolved) {
                HydraSettings.TTS_ENGINE_OPENAI -> buildOpenAiRequest(text, openAiVoice, speed)
                HydraSettings.TTS_ENGINE_ELEVENLABS -> buildElevenLabsRequest(text, elevenLabsVoiceId, speed)
                else -> return@withContext Result.failure(IllegalStateException("Unsupported neural TTS engine: $resolved"))
            }
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }

        val response = try {
            HttpClientProvider.awaitResponse(HttpClientProvider.shared, request)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "$resolved connection failed", e)
            return@withContext Result.failure(e)
        }

        var track: AudioTrack? = null
        try {
            response.use { res ->
                if (!res.isSuccessful) {
                    val err = runCatching { res.body?.string()?.take(200) }.getOrNull().orEmpty()
                    return@withContext Result.failure(
                        IllegalStateException("$resolved HTTP ${res.code}: $err")
                    )
                }
                val stream = res.body?.byteStream()
                    ?: return@withContext Result.failure(IllegalStateException("$resolved returned empty audio."))

                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(4096)

                val audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE_HZ)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                track = audioTrack
                audioTrack.play()
                onStarted()

                val buffer = ByteArray(4096)
                var leftoverByte: Byte? = null
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = stream.read(buffer)
                    if (read <= 0) break

                    // Ensure 16-bit PCM frame alignment across socket chunk boundaries
                    val merged: ByteArray
                    val count: Int
                    if (leftoverByte != null) {
                        merged = ByteArray(read + 1)
                        merged[0] = leftoverByte
                        System.arraycopy(buffer, 0, merged, 1, read)
                        count = merged.size
                        leftoverByte = null
                    } else {
                        merged = buffer
                        count = read
                    }

                    val usable = if (count % 2 == 1) {
                        leftoverByte = merged[count - 1]
                        count - 1
                    } else {
                        count
                    }
                    if (usable <= 0) continue

                    val rms = computePcm16Rms(merged, usable)
                    onAmplitude(rms)
                    audioTrack.write(merged, 0, usable)
                }

                // Wait briefly for tail audio to drain cleanly
                runCatching { audioTrack.stop() }
                onAmplitude(0f)
                Result.success(resolved)
            }
        } catch (e: CancellationException) {
            runCatching { track?.pause(); track?.flush(); track?.stop() }
            onAmplitude(0f)
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "$resolved playback error", e)
            onAmplitude(0f)
            Result.failure(e)
        } finally {
            runCatching { track?.release() }
        }
    }

    private fun buildOpenAiRequest(text: String, voice: String, speed: Float): Request {
        val apiKey = vaultStore.readSecret("OPENAI_API_KEY")
            ?: throw IllegalStateException("OPENAI_API_KEY not found in Vault.")
        val json = JSONObject()
            .put("model", "gpt-4o-mini-tts")
            .put("voice", voice.ifBlank { "nova" })
            .put("input", text)
            .put("response_format", "pcm")
            .put("speed", speed.coerceIn(0.75f, 1.35f).toDouble())
            .toString()
        return Request.Builder()
            .url("https://api.openai.com/v1/audio/speech")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(json.toRequestBody(JSON_MEDIA_TYPE))
            .build()
    }

    private fun buildElevenLabsRequest(text: String, voiceId: String, speed: Float): Request {
        val apiKey = vaultStore.readSecret("ELEVENLABS_API_KEY")
            ?: vaultStore.readSecret("ELEVEN_LABS_API_KEY")
            ?: throw IllegalStateException("ELEVENLABS_API_KEY not found in Vault.")
        val id = voiceId.trim().ifBlank { "21m00Tcm4TlvDq8ikWAM" }
        val json = JSONObject()
            .put("text", text)
            .put("model_id", "eleven_flash_v2_5")
            .put(
                "voice_settings",
                JSONObject()
                    .put("stability", 0.45)
                    .put("similarity_boost", 0.78)
                    .put("speed", speed.coerceIn(0.7f, 1.2f).toDouble())
            )
            .toString()
        return Request.Builder()
            .url("https://api.elevenlabs.io/v1/text-to-speech/$id/stream?output_format=pcm_24000")
            .addHeader("xi-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "application/octet-stream")
            .post(json.toRequestBody(JSON_MEDIA_TYPE))
            .build()
    }

    private fun computePcm16Rms(bytes: ByteArray, length: Int): Float {
        var sumSq = 0.0
        val sampleCount = length / 2
        if (sampleCount == 0) return 0f
        var i = 0
        while (i + 1 < length) {
            val lo = bytes[i].toInt() and 0xFF
            val hi = bytes[i + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort().toDouble() / 32768.0
            sumSq += sample * sample
            i += 2
        }
        val rms = sqrt(sumSq / sampleCount).toFloat()
        // Boost conversational speech RMS (~0.05..0.28) into a lively 0..1 lip-sync curve
        return (rms * 4.2f).coerceIn(0f, 1f)
    }
}
