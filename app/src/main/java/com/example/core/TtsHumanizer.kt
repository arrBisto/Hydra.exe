package com.example.core

import java.net.URI

/**
 * Humanization Pre-Processor for Android Text-to-Speech.
 * Cleans markdown, fenced code blocks, raw URLs, diff markers, and symbol clutter
 * so spoken replies sound smoother and respond faster.
 */
object TtsHumanizer {
    private val fencedCodeRegex = Regex("```[a-zA-Z0-9_+-]*\\s*[\\s\\S]*?```")
    private val inlineCodeRegex = Regex("`([^`]+)`")
    private val mdLinkRegex = Regex("\\[([^\\]]+)]\\((https?://[^)]+)\\)")
    private val urlRegex = Regex("https?://[^\\s)]+")
    private val bulletRegex = Regex("(?m)^\\s*(?:[-*•]|\\d+[.)])\\s+")
    private val headerRegex = Regex("(?m)^\\s*#{1,6}\\s+")
    private val multiPunctRegex = Regex("([!?.,])\\1+")
    private val multiSpaceRegex = Regex("\\s+")

    fun prepare(raw: String): String {
        var text = raw
        if (text.isBlank()) return ""

        text = text.replace(fencedCodeRegex, " Code snippet omitted. ")
        text = text.replace(mdLinkRegex) { it.groupValues[1] }
        text = text.replace(urlRegex) { match ->
            try {
                val host = URI(match.value).host?.removePrefix("www.")
                if (!host.isNullOrBlank()) " link to $host " else " link "
            } catch (_: Exception) {
                " link "
            }
        }
        text = text.replace(inlineCodeRegex) { match ->
            val inner = match.groupValues[1]
            if (inner.length > 32) " identifier " else inner.replace('_', ' ')
        }
        text = text.replace(headerRegex, "")
        text = text.replace(bulletRegex, ". ")
        text = text.replace("|", ", ")
        text = text.replace(Regex("[*_~<>^\\\\]"), " ")
        text = text.replace(Regex("->|=>"), " to ")
        text = text.replace(Regex("\\bSHA-256\\b", RegexOption.IGNORE_CASE), "sha 256")
        text = text.replace(Regex("\\bAPI\\b"), "A P I")
        text = text.replace(Regex("\\bCLI\\b"), "C L I")
        text = text.replace(Regex("\\bTTS\\b"), "T T S")
        text = text.replace(Regex("\\bSTT\\b"), "S T T")
        text = text.replace(multiPunctRegex) { it.groupValues[1] }
        text = text.replace(multiSpaceRegex, " ").trim()
        return text.removePrefix(".").trim()
    }
}
