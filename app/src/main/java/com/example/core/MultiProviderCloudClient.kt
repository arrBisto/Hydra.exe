package com.example.core

import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

private val CLOUD_JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
private val FENCED_CODE_HISTORY_REGEX = Regex("```[a-zA-Z0-9_+-]*\\s*[\\s\\S]*?```")

enum class CloudProvider(
    val displayName: String,
    val vaultAlias: String,
    val defaultModel: String,
    val openRouterModelId: String,
    val endpointUrl: String,
    val probeUrl: String
) {
    GEMINI_FIREBASE(
        displayName = "Gemini (Firebase)",
        vaultAlias = "",
        defaultModel = "gemini-4-hydrogen",
        openRouterModelId = "google/gemini-2.5-flash",
        endpointUrl = "",
        probeUrl = ""
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        vaultAlias = "OPENROUTER_API_KEY",
        defaultModel = "openrouter/auto",
        openRouterModelId = "openrouter/auto",
        endpointUrl = "https://openrouter.ai/api/v1/chat/completions",
        probeUrl = "https://openrouter.ai/api/v1/auth/key"
    ),
    GROQ(
        displayName = "Groq",
        vaultAlias = "GROQ_API_KEY",
        defaultModel = "llama-3.3-70b-versatile",
        openRouterModelId = "meta-llama/llama-3.3-70b-instruct",
        endpointUrl = "https://api.groq.com/openai/v1/chat/completions",
        probeUrl = "https://api.groq.com/openai/v1/models"
    ),
    OPENAI(
        displayName = "OpenAI",
        vaultAlias = "OPENAI_API_KEY",
        defaultModel = "gpt-4o-mini",
        openRouterModelId = "openai/gpt-4o-mini",
        endpointUrl = "https://api.openai.com/v1/chat/completions",
        probeUrl = "https://api.openai.com/v1/models"
    ),
    DEEPSEEK(
        displayName = "DeepSeek",
        vaultAlias = "DEEPSEEK_API_KEY",
        defaultModel = "deepseek-chat",
        openRouterModelId = "deepseek/deepseek-chat",
        endpointUrl = "https://api.deepseek.com/chat/completions",
        probeUrl = "https://api.deepseek.com/models"
    ),
    ANTHROPIC(
        displayName = "Anthropic",
        vaultAlias = "ANTHROPIC_API_KEY",
        defaultModel = "claude-3-5-sonnet-latest",
        openRouterModelId = "anthropic/claude-3.5-sonnet",
        endpointUrl = "https://api.anthropic.com/v1/messages",
        probeUrl = "https://api.anthropic.com/v1/models"
    );

    companion object {
        fun fromDisplayName(name: String): CloudProvider =
            entries.firstOrNull { it.displayName.equals(name, ignoreCase = true) } ?: GEMINI_FIREBASE
    }
}

data class ProviderKeyStatus(
    val provider: CloudProvider,
    val hasKey: Boolean,
    val usingOpenRouterFallback: Boolean,
    val stateLabel: String, // "ACTIVE", "FALLBACK", "MISSING", "ERROR"
    val detail: String
)

private data class StreamResult(
    val text: String,
    val realTokens: Int?
)

/**
 * Direct HTTPS SSE streaming client backed by a shared OkHttpClient (HTTP/2 + TLS pooling),
 * instant coroutine cancellation, throttled UI updates, history pruning, concurrent key probes,
 * and real API token usage parsing.
 */
class MultiProviderCloudClient(private val vaultStore: EncryptedVaultStore) {

    private fun resolveKey(
        provider: CloudProvider,
        allowOpenRouterFallback: Boolean
    ): Triple<String, CloudProvider, Boolean>? {
        val direct = vaultStore.readSecret(provider.vaultAlias)
            ?: if (provider == CloudProvider.OPENROUTER) vaultStore.readSecret("OPENROUTER_KEY") else null
        if (!direct.isNullOrBlank()) {
            return Triple(direct, provider, false)
        }
        if (allowOpenRouterFallback && provider != CloudProvider.OPENROUTER) {
            val orKey = vaultStore.readSecret("OPENROUTER_API_KEY")
                ?: vaultStore.readSecret("OPENROUTER_KEY")
            if (!orKey.isNullOrBlank()) {
                return Triple(orKey, CloudProvider.OPENROUTER, true)
            }
        }
        return null
    }

    fun hasUsableKey(provider: CloudProvider, allowOpenRouterFallback: Boolean): Boolean {
        if (provider == CloudProvider.GEMINI_FIREBASE) return true
        return resolveKey(provider, allowOpenRouterFallback) != null
    }

    private fun pruneHistory(
        history: List<Pair<String, String>>,
        limit: Int,
        trimCodeBlocks: Boolean
    ): List<Pair<String, String>> {
        val windowed = history.takeLast(limit.coerceIn(2, 24))
        if (!trimCodeBlocks || windowed.size <= 2) return windowed
        return windowed.mapIndexed { idx, (role, content) ->
            // Keep the two most recent turns intact; condense bulky code blocks in older turns
            if (idx < windowed.size - 2 && content.length > 420) {
                val condensed = content.replace(FENCED_CODE_HISTORY_REGEX, "[code block omitted for brevity]")
                role to condensed
            } else {
                role to content
            }
        }
    }

    suspend fun streamReply(
        requestedProvider: CloudProvider,
        allowOpenRouterFallback: Boolean,
        prompt: String,
        history: List<Pair<String, String>>,
        systemPrompt: String,
        historyLimit: Int = 10,
        trimCodeBlocks: Boolean = true,
        streamThrottleMs: Int = 50,
        onPartialText: (String) -> Unit
    ): AiResponse = withContext(Dispatchers.IO) {
        val resolved = resolveKey(requestedProvider, allowOpenRouterFallback)
            ?: throw IllegalStateException(
                "No API key sealed in Vault for ${requestedProvider.displayName} (${requestedProvider.vaultAlias}). " +
                    "Add it in Settings → Black Box API Vault, or switch back to Gemini (Firebase)."
            )
        val (apiKey, effectiveProvider, routedViaOpenRouter) = resolved
        val modelId = if (routedViaOpenRouter) requestedProvider.openRouterModelId else effectiveProvider.defaultModel
        val prunedHistory = pruneHistory(history, historyLimit, trimCodeBlocks)

        val result = if (effectiveProvider == CloudProvider.ANTHROPIC) {
            streamAnthropic(
                effectiveProvider.endpointUrl, apiKey, modelId, systemPrompt, prunedHistory, prompt, streamThrottleMs, onPartialText
            )
        } else {
            streamOpenAiCompat(
                effectiveProvider, apiKey, modelId, systemPrompt, prunedHistory, prompt, streamThrottleMs, onPartialText
            )
        }

        if (result.text.isBlank()) {
            throw IllegalStateException("${effectiveProvider.displayName} returned an empty response.")
        }

        val tokens = result.realTokens ?: ((prompt.length + result.text.length) / 4).coerceAtLeast(8)
        val trace = buildString {
            appendLine("Provider: ${effectiveProvider.displayName}${if (routedViaOpenRouter) " (auto-fallback for ${requestedProvider.displayName})" else ""}")
            appendLine("Model: $modelId")
            appendLine("Transport: OkHttp HTTP/2 SSE (Keystore Vault)")
            appendLine("Tokens: $tokens${if (result.realTokens != null) " (exact)" else " (estimated)"}")
        }.trim()

        AiResponse(
            text = result.text,
            thinkingTrace = trace,
            diffPreview = Regex("```diff\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
                .find(result.text)?.groupValues?.getOrNull(1)?.trim().orEmpty(),
            modelTag = modelId,
            tokenCount = tokens,
            isSampleMode = false
        )
    }

    private suspend fun streamOpenAiCompat(
        provider: CloudProvider,
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        history: List<Pair<String, String>>,
        prompt: String,
        throttleMs: Int,
        onPartialText: (String) -> Unit
    ): StreamResult {
        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            history.forEach { (role, content) ->
                put(JSONObject().put("role", if (role == "user") "user" else "assistant").put("content", content))
            }
            put(JSONObject().put("role", "user").put("content", prompt))
        }
        val bodyJson = JSONObject()
            .put("model", modelId)
            .put("stream", true)
            .put("stream_options", JSONObject().put("include_usage", true))
            .put("messages", messages)
            .toString()

        val reqBuilder = Request.Builder()
            .url(provider.endpointUrl)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "text/event-stream, application/json")
            .post(bodyJson.toRequestBody(CLOUD_JSON_MEDIA_TYPE))
        if (provider == CloudProvider.OPENROUTER) {
            reqBuilder.addHeader("HTTP-Referer", "https://hydra.exe.local")
            reqBuilder.addHeader("X-Title", "Hydra.exe")
        }

        val response = HttpClientProvider.awaitResponse(HttpClientProvider.shared, reqBuilder.build())
        response.use { res ->
            if (!res.isSuccessful) {
                val err = runCatching { res.body?.string()?.take(240) }.getOrNull().orEmpty()
                throw IllegalStateException("${provider.displayName} HTTP ${res.code}: $err")
            }
            val body = res.body ?: throw IllegalStateException("${provider.displayName} returned empty body.")
            val contentType = res.header("Content-Type").orEmpty()
            val accumulated = StringBuilder()
            var realTokens: Int? = null
            var lastEmitMs = 0L

            if (contentType.contains("event-stream", ignoreCase = true)) {
                val source = body.source()
                while (!source.exhausted()) {
                    currentCoroutineContext().ensureActive()
                    val line = source.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val data = line.removePrefix("data:").trim()
                    if (data == "[DONE]") break
                    runCatching {
                        val json = JSONObject(data)
                        json.optJSONObject("usage")?.let { usage ->
                            val total = usage.optInt("total_tokens", 0)
                            if (total > 0) realTokens = total
                        }
                        val choice = json.optJSONArray("choices")?.optJSONObject(0)
                        val delta = choice?.optJSONObject("delta")?.optString("content")
                            ?: choice?.optJSONObject("message")?.optString("content")
                            ?: ""
                        if (delta.isNotEmpty()) {
                            accumulated.append(delta)
                            val now = SystemClock.uptimeMillis()
                            if (throttleMs <= 0 || now - lastEmitMs >= throttleMs) {
                                lastEmitMs = now
                                onPartialText(accumulated.toString())
                            }
                        }
                    }
                }
            } else {
                val raw = body.string()
                val json = JSONObject(raw)
                json.optJSONObject("usage")?.let { usage ->
                    val total = usage.optInt("total_tokens", 0)
                    if (total > 0) realTokens = total
                }
                val text = json.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    .orEmpty()
                if (text.isNotEmpty()) {
                    accumulated.append(text)
                }
            }
            if (accumulated.isNotEmpty()) {
                onPartialText(accumulated.toString())
            }
            return StreamResult(accumulated.toString(), realTokens)
        }
    }

    private suspend fun streamAnthropic(
        url: String,
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        history: List<Pair<String, String>>,
        prompt: String,
        throttleMs: Int,
        onPartialText: (String) -> Unit
    ): StreamResult {
        val messages = JSONArray().apply {
            history.forEach { (role, content) ->
                put(JSONObject().put("role", if (role == "user") "user" else "assistant").put("content", content))
            }
            put(JSONObject().put("role", "user").put("content", prompt))
        }
        val bodyJson = JSONObject()
            .put("model", modelId)
            .put("max_tokens", 1536)
            .put("system", systemPrompt)
            .put("stream", true)
            .put("messages", messages)
            .toString()

        val request = Request.Builder()
            .url(url)
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "text/event-stream, application/json")
            .post(bodyJson.toRequestBody(CLOUD_JSON_MEDIA_TYPE))
            .build()

        val response = HttpClientProvider.awaitResponse(HttpClientProvider.shared, request)
        response.use { res ->
            if (!res.isSuccessful) {
                val err = runCatching { res.body?.string()?.take(240) }.getOrNull().orEmpty()
                throw IllegalStateException("Anthropic HTTP ${res.code}: $err")
            }
            val body = res.body ?: throw IllegalStateException("Anthropic returned empty body.")
            val accumulated = StringBuilder()
            var inputTokens = 0
            var outputTokens = 0
            var lastEmitMs = 0L

            val source = body.source()
            while (!source.exhausted()) {
                currentCoroutineContext().ensureActive()
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.removePrefix("data:").trim()
                if (data.isEmpty() || data == "[DONE]") continue
                runCatching {
                    val json = JSONObject(data)
                    when (json.optString("type")) {
                        "message_start" -> {
                            inputTokens = json.optJSONObject("message")
                                ?.optJSONObject("usage")
                                ?.optInt("input_tokens", 0) ?: inputTokens
                        }
                        "message_delta" -> {
                            outputTokens = json.optJSONObject("usage")
                                ?.optInt("output_tokens", outputTokens) ?: outputTokens
                        }
                        "content_block_delta" -> {
                            val delta = json.optJSONObject("delta")?.optString("text").orEmpty()
                            if (delta.isNotEmpty()) {
                                accumulated.append(delta)
                                val now = SystemClock.uptimeMillis()
                                if (throttleMs <= 0 || now - lastEmitMs >= throttleMs) {
                                    lastEmitMs = now
                                    onPartialText(accumulated.toString())
                                }
                            }
                        }
                        "message" -> {
                            val text = json.optJSONArray("content")?.optJSONObject(0)?.optString("text").orEmpty()
                            if (text.isNotEmpty()) accumulated.append(text)
                        }
                    }
                }
            }
            if (accumulated.isNotEmpty()) {
                onPartialText(accumulated.toString())
            }
            val totalTokens = (inputTokens + outputTokens).takeIf { it > 0 }
            return StreamResult(accumulated.toString(), totalTokens)
        }
    }

    suspend fun probeAllKeys(allowOpenRouterFallback: Boolean): List<ProviderKeyStatus> =
        withContext(Dispatchers.IO) {
            coroutineScope {
                CloudProvider.entries
                    .filter { it != CloudProvider.GEMINI_FIREBASE }
                    .map { provider -> async { probeSingle(provider, allowOpenRouterFallback) } }
                    .awaitAll()
            }
        }

    private suspend fun probeSingle(provider: CloudProvider, allowOpenRouterFallback: Boolean): ProviderKeyStatus {
        val directKey = vaultStore.readSecret(provider.vaultAlias)
            ?: if (provider == CloudProvider.OPENROUTER) vaultStore.readSecret("OPENROUTER_KEY") else null

        if (directKey.isNullOrBlank()) {
            val fallbackReady = allowOpenRouterFallback &&
                provider != CloudProvider.OPENROUTER &&
                (!vaultStore.readSecret("OPENROUTER_API_KEY").isNullOrBlank() ||
                    !vaultStore.readSecret("OPENROUTER_KEY").isNullOrBlank())
            return if (fallbackReady) {
                ProviderKeyStatus(
                    provider = provider,
                    hasKey = false,
                    usingOpenRouterFallback = true,
                    stateLabel = "FALLBACK",
                    detail = "No ${provider.vaultAlias}; will auto-route via OpenRouter."
                )
            } else {
                ProviderKeyStatus(
                    provider = provider,
                    hasKey = false,
                    usingOpenRouterFallback = false,
                    stateLabel = "MISSING",
                    detail = "Seal ${provider.vaultAlias} in Vault to enable."
                )
            }
        }

        val reqBuilder = Request.Builder().url(provider.probeUrl).get()
        if (provider == CloudProvider.ANTHROPIC) {
            reqBuilder.addHeader("x-api-key", directKey)
            reqBuilder.addHeader("anthropic-version", "2023-06-01")
        } else {
            reqBuilder.addHeader("Authorization", "Bearer $directKey")
        }

        return try {
            HttpClientProvider.awaitResponse(HttpClientProvider.probeClient, reqBuilder.build()).use { res ->
                if (res.isSuccessful) {
                    ProviderKeyStatus(provider, true, false, "ACTIVE", "HTTP ${res.code} • Key verified live")
                } else {
                    ProviderKeyStatus(provider, true, false, "ERROR", "HTTP ${res.code} • Check key validity/quota")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ProviderKeyStatus(provider, true, false, "ERROR", e.localizedMessage ?: "Network probe failed")
        }
    }
}
