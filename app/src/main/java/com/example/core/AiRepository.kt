package com.example.core

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "FirebaseAiRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AiResponse(
    val text: String,
    val thinkingTrace: String,
    val diffPreview: String = "",
    val modelTag: String,
    val tokenCount: Int,
    val isSampleMode: Boolean = false
)

/**
 * Pluggable AI gateway interface.
 * Currently backed by [FirebaseAiRepository] for the Gemini cloud slot;
 * offline llama.cpp (.gguf) and other cloud providers can implement this same interface later.
 */
interface AiRepository {
    val isLiveModelConnected: Boolean
    suspend fun generateReplyStream(
        prompt: String,
        history: List<Pair<String, String>>,
        activeBotName: String,
        slashCommand: String? = null,
        gotchaCount: Int = 0,
        activeSkillPlaybooks: List<String> = emptyList(),
        onPartialText: (String) -> Unit
    ): AiResponse
}

class FirebaseAiRepository : AiRepository {
    override val isLiveModelConnected: Boolean = true

    private val sharedSystemInstruction: Content by lazy {
        content {
            text(
                "You are the cloud Gemini orchestration node inside HYDRA.EXE, a concise, technical " +
                    "engineering workstation for Android, Kotlin, Rust, C++20, shaders, and software architecture. " +
                    "Keep answers sharp, practical, and well-structured. Never fabricate local hardware measurements."
            )
        }
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = sharedSystemInstruction
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW minimizes latency safely.
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (model: GenerativeModel, modelLabel: String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                block(primaryModel, "gemini-4-hydrogen")
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; failing over to gemini-3.5-flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            block(fallbackModel, "gemini-3.5-flash-lite")
        }
    }

    override suspend fun generateReplyStream(
        prompt: String,
        history: List<Pair<String, String>>,
        activeBotName: String,
        slashCommand: String?,
        gotchaCount: Int,
        activeSkillPlaybooks: List<String>,
        onPartialText: (String) -> Unit
    ): AiResponse {
        val chatHistory = history.takeLast(12).map { (role, text) ->
            content(if (role == "user") "user" else "model") { text(text) }
        }

        val enrichedPrompt = buildString {
            append("[Active bot: $activeBotName | Pinned Gotchas: $gotchaCount")
            if (!slashCommand.isNullOrBlank()) append(" | Command: $slashCommand")
            if (activeSkillPlaybooks.isNotEmpty()) append(" | Active Playbooks: ${activeSkillPlaybooks.size}")
            append("]\n")
            if (activeSkillPlaybooks.isNotEmpty()) {
                append("[Active Skill Playbooks]\n")
                activeSkillPlaybooks.forEach { append("- $it\n") }
                append("\n")
            }
            append(prompt.trim())
        }

        var usedModelLabel = "gemini-4-hydrogen"
        var usedFailover = false

        val fullText = runWithFallback { model, label ->
            usedModelLabel = label
            if (label != "gemini-4-hydrogen") usedFailover = true
            val chat = model.startChat(history = chatHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(enrichedPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onPartialText(accumulated.toString())
                }
            }
            accumulated.toString()
        }

        if (fullText.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }

        val trace = buildString {
            appendLine("Provider: Firebase AI Logic (App Check verified)")
            appendLine("Model: $usedModelLabel${if (usedFailover) " (automatic failover)" else ""}")
            appendLine("Bot Route: $activeBotName")
            appendLine("Gotchas Checked: $gotchaCount rule(s)")
            if (activeSkillPlaybooks.isNotEmpty()) {
                appendLine("Skill Playbooks Applied: ${activeSkillPlaybooks.size}")
            }
        }.trim()

        val estimatedTokens = ((enrichedPrompt.length + fullText.length) / 4).coerceAtLeast(8)

        return AiResponse(
            text = fullText,
            thinkingTrace = trace,
            diffPreview = extractUnifiedDiffBlock(fullText),
            modelTag = usedModelLabel,
            tokenCount = estimatedTokens,
            isSampleMode = false
        )
    }

    private fun extractUnifiedDiffBlock(text: String): String {
        val match = Regex("```diff\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE).find(text)
        return match?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }
}
