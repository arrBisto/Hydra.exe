package com.example.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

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

/**
 * Direct HTTPS SSE streaming client backed strictly by keys sealed inside [EncryptedVaultStore].
 * Falls back automatically to OPENROUTER_API_KEY when a provider-specific key is absent.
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

    suspend fun streamReply(
        requestedProvider: CloudProvider,
        allowOpenRouterFallback: Boolean,
        prompt: String,
        history: List<Pair<String, String>>,
        systemPrompt: String,
        onPartialText: (String) -> Unit
    ): AiResponse = withContext(Dispatchers.IO) {
        val resolved = resolveKey(requestedProvider, allowOpenRouterFallback)
            ?: throw IllegalStateException(
                "No API key sealed in Vault for ${requestedProvider.displayName} (${requestedProvider.vaultAlias}). " +
                    "Add it in Settings → Black Box API Vault, or switch back to Gemini (Firebase)."
            )
        val (apiKey, effectiveProvider, routedViaOpenRouter) = resolved
        val modelId = if (routedViaOpenRouter) requestedProvider.openRouterModelId else effectiveProvider.defaultModel

        val fullText = if (effectiveProvider == CloudProvider.ANTHROPIC) {
            streamAnthropic(effectiveProvider.endpointUrl, apiKey, modelId, systemPrompt, history, prompt, onPartialText)
        } else {
            streamOpenAiCompat(effectiveProvider, apiKey, modelId, systemPrompt, history, prompt, onPartialText)
        }

        if (fullText.isBlank()) {
            throw IllegalStateException("${effectiveProvider.displayName} returned an empty response.")
        }

        val trace = buildString {
            appendLine("Provider: ${effectiveProvider.displayName}${if (routedViaOpenRouter) " (auto-fallback for ${requestedProvider.displayName})" else ""}")
            appendLine("Model: $modelId")
            appendLine("Transport: Direct HTTPS SSE (Keystore Vault)")
        }.trim()

        val tokens = ((prompt.length + fullText.length) / 4).coerceAtLeast(8)
        AiResponse(
            text = fullText,
            thinkingTrace = trace,
            diffPreview = Regex("```diff\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
                .find(fullText)?.groupValues?.getOrNull(1)?.trim().orEmpty(),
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
        onPartialText: (String) -> Unit
    ): String {
        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            history.takeLast(12).forEach { (role, content) ->
                put(JSONObject().put("role", if (role == "user") "user" else "assistant").put("content", content))
            }
            put(JSONObject().put("role", "user").put("content", prompt))
        }
        val body = JSONObject()
            .put("model", modelId)
            .put("stream", true)
            .put("messages", messages)
            .toString()

        val conn = (URL(provider.endpointUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "text/event-stream, application/json")
            if (provider == CloudProvider.OPENROUTER) {
                setRequestProperty("HTTP-Referer", "https://hydra.exe.local")
                setRequestProperty("X-Title", "Hydra.exe")
            }
        }
        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = runCatching {
                    BufferedReader(InputStreamReader(conn.errorStream ?: conn.inputStream)).readText()
                }.getOrDefault("")
                throw IllegalStateException("${provider.displayName} HTTP $code: ${err.take(240)}")
            }
            val contentType = conn.contentType.orEmpty()
            val accumulated = StringBuilder()
            if (contentType.contains("event-stream", ignoreCase = true)) {
                BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val line = reader.readLine() ?: break
                        if (!line.startsWith("data:")) continue
                        val data = line.removePrefix("data:").trim()
                        if (data == "[DONE]") break
                        val delta = runCatching {
                            val json = JSONObject(data)
                            val choice = json.optJSONArray("choices")?.optJSONObject(0)
                            choice?.optJSONObject("delta")?.optString("content")
                                ?: choice?.optJSONObject("message")?.optString("content")
                                ?: ""
                        }.getOrDefault("")
                        if (delta.isNotEmpty()) {
                            accumulated.append(delta)
                            onPartialText(accumulated.toString())
                        }
                    }
                }
            } else {
                val raw = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).readText()
                val json = JSONObject(raw)
                val text = json.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    .orEmpty()
                if (text.isNotEmpty()) {
                    accumulated.append(text)
                    onPartialText(text)
                }
            }
            accumulated.toString()
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun streamAnthropic(
        url: String,
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        history: List<Pair<String, String>>,
        prompt: String,
        onPartialText: (String) -> Unit
    ): String {
        val messages = JSONArray().apply {
            history.takeLast(12).forEach { (role, content) ->
                put(JSONObject().put("role", if (role == "user") "user" else "assistant").put("content", content))
            }
            put(JSONObject().put("role", "user").put("content", prompt))
        }
        val body = JSONObject()
            .put("model", modelId)
            .put("max_tokens", 1024)
            .put("system", systemPrompt)
            .put("stream", true)
            .put("messages", messages)
            .toString()

        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("x-api-key", apiKey)
            setRequestProperty("anthropic-version", "2023-06-01")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "text/event-stream, application/json")
        }
        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = runCatching {
                    BufferedReader(InputStreamReader(conn.errorStream ?: conn.inputStream)).readText()
                }.getOrDefault("")
                throw IllegalStateException("Anthropic HTTP $code: ${err.take(240)}")
            }
            val accumulated = StringBuilder()
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = reader.readLine() ?: break
                    if (!line.startsWith("data:")) continue
                    val data = line.removePrefix("data:").trim()
                    if (data.isEmpty() || data == "[DONE]") continue
                    val delta = runCatching {
                        val json = JSONObject(data)
                        when (json.optString("type")) {
                            "content_block_delta" -> json.optJSONObject("delta")?.optString("text").orEmpty()
                            "message" -> json.optJSONArray("content")?.optJSONObject(0)?.optString("text").orEmpty()
                            else -> ""
                        }
                    }.getOrDefault("")
                    if (delta.isNotEmpty()) {
                        accumulated.append(delta)
                        onPartialText(accumulated.toString())
                    }
                }
            }
            accumulated.toString()
        } finally {
            conn.disconnect()
        }
    }

    suspend fun probeAllKeys(allowOpenRouterFallback: Boolean): List<ProviderKeyStatus> =
        withContext(Dispatchers.IO) {
            CloudProvider.entries
                .filter { it != CloudProvider.GEMINI_FIREBASE }
                .map { provider -> probeSingle(provider, allowOpenRouterFallback) }
        }

    private fun probeSingle(provider: CloudProvider, allowOpenRouterFallback: Boolean): ProviderKeyStatus {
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

        val conn = (URL(provider.probeUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 7_000
            readTimeout = 7_000
            if (provider == CloudProvider.ANTHROPIC) {
                setRequestProperty("x-api-key", directKey)
                setRequestProperty("anthropic-version", "2023-06-01")
            } else {
                setRequestProperty("Authorization", "Bearer $directKey")
            }
        }
        return try {
            val code = conn.responseCode
            if (code in 200..299) {
                ProviderKeyStatus(provider, true, false, "ACTIVE", "HTTP $code • Key verified live")
            } else {
                ProviderKeyStatus(provider, true, false, "ERROR", "HTTP $code • Check key validity/quota")
            }
        } catch (e: Exception) {
            ProviderKeyStatus(provider, true, false, "ERROR", e.localizedMessage ?: "Network probe failed")
        } finally {
            conn.disconnect()
        }
    }
}
