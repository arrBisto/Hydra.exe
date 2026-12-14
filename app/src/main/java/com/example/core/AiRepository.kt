package com.example.core

import kotlinx.coroutines.delay

data class AiResponse(
    val text: String,
    val thinkingTrace: String,
    val diffPreview: String = "",
    val modelTag: String,
    val tokenCount: Int,
    val isSampleMode: Boolean = true
)

/**
 * Single AI gateway interface. Currently backed by [SampleOfflineAiRepository]
 * because Firebase AI Logic setup was declined. Replace with a Firebase AI Logic
 * implementation once Firebase is enabled.
 */
interface AiRepository {
    val isLiveModelConnected: Boolean
    suspend fun generateReply(
        prompt: String,
        activeBotName: String,
        slashCommand: String? = null,
        gotchaCount: Int = 0
    ): AiResponse
}

class SampleOfflineAiRepository : AiRepository {
    override val isLiveModelConnected: Boolean = false

    override suspend fun generateReply(
        prompt: String,
        activeBotName: String,
        slashCommand: String?,
        gotchaCount: Int
    ): AiResponse {
        delay(320)
        val trimmed = prompt.trim()
        val isDiffRequest = trimmed.contains("diff", true) ||
            trimmed.contains("patch", true) ||
            trimmed.contains("code", true) ||
            slashCommand == "/diff"

        val thinking = buildString {
            appendLine("[SAMPLE TRACE • NO LIVE MODEL]")
            appendLine("1. Routed through $activeBotName via AiRepository")
            appendLine("2. Checked $gotchaCount Universal Gotcha rule(s) in Room DB")
            if (slashCommand != null) appendLine("3. Parsed command modifier: $slashCommand")
            appendLine("4. Returned deterministic sample response (Firebase AI Logic not enabled)")
        }.trim()

        val responseText = when {
            slashCommand == "/status" ->
                "[Sample Mode] System route check complete for $activeBotName. Local Room memory, Keystore vault, and device telemetry are online. Enable Firebase AI Logic to connect live Gemini orchestration."
            slashCommand == "/gotchas" ->
                "[Sample Mode] Loaded $gotchaCount Universal Gotcha entries from local storage. These are pinned into the inspection checklist before diffs are accepted."
            slashCommand == "/compact" ->
                "[Sample Mode] Context compaction preview ready. In live mode, older turns are summarized into the Hippocampus memory bucket automatically."
            trimmed.startsWith("@") ->
                "[Sample Mode] Mention detected ($trimmed). $activeBotName received your directive inside the local workspace. Connect Firebase AI Logic for live multi-turn Gemini reasoning."
            else ->
                "[Sample Mode] Response from $activeBotName to \"$trimmed\":\n\nHydra.exe is running with live local storage, encrypted vault, telemetry, and sandbox tools, while AI generation uses placeholder output because Firebase setup was declined. Enable Firebase AI Logic to activate live Gemini responses."
        }

        val diff = if (isDiffRequest) {
            """
--- a/src/stage_guard.hpp
+++ b/src/stage_guard.hpp
@@ -18,4 +18,6 @@
     ThermalState evaluateThermal(float celsius) const {
         if (celsius >= 43.0f) return {celsius, 2};
+        if (celsius >= 39.0f) return {celsius, 3};
         return {celsius, 4};
     }
            """.trimIndent()
        } else {
            ""
        }

        val estimatedTokens = (responseText.length / 4) + (thinking.length / 4)
        return AiResponse(
            text = responseText,
            thinkingTrace = thinking,
            diffPreview = diff,
            modelTag = "Sample Placeholder (No Firebase)",
            tokenCount = estimatedTokens.coerceAtLeast(24),
            isSampleMode = true
        )
    }
}
