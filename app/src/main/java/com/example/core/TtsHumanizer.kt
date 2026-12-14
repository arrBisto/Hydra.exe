package com.example.core

import java.net.URI

/**
 * Humanization Pre-Processor & Streaming Sentence Buffer for Text-to-Speech.
 * Cleans markdown, fenced code blocks, raw URLs, emojis, camelCase identifiers,
 * and technical abbreviations so spoken replies sound natural and responsive.
 */
object TtsHumanizer {
    private val fencedCodeRegex = Regex("```[a-zA-Z0-9_+-]*\\s*[\\s\\S]*?```")
    private val unclosedCodeFenceRegex = Regex("```[\\s\\S]*$")
    private val inlineCodeRegex = Regex("`([^`]+)`")
    private val mdLinkRegex = Regex("\\[([^\\]]+)]\\((https?://[^)]+)\\)")
    private val urlRegex = Regex("https?://[^\\s)]+")
    private val filePathRegex = Regex("(?:[a-zA-Z0-9_.-]+/){2,}[a-zA-Z0-9_.-]+")
    private val bulletRegex = Regex("(?m)^\\s*(?:[-*•]|\\d+[.)])\\s+")
    private val headerRegex = Regex("(?m)^\\s*#{1,6}\\s+")
    private val camelCaseSplitRegex = Regex("([a-z0-9])([A-Z])")
    private val emojiAndSymbolRegex = Regex("[\\p{So}\\p{Cs}\\p{Cn}]+")
    private val multiPunctRegex = Regex("([!?.,;:])\\1+")
    private val multiSpaceRegex = Regex("\\s+")
    private val sentenceBoundaryRegex = Regex("(?<=[.!?])\\s+|\\n{2,}")

    private val abbreviations = listOf(
        Regex("\\be\\.g\\.", RegexOption.IGNORE_CASE) to "for example",
        Regex("\\bi\\.e\\.", RegexOption.IGNORE_CASE) to "that is",
        Regex("\\betc\\.", RegexOption.IGNORE_CASE) to "et cetera",
        Regex("\\bvs\\.", RegexOption.IGNORE_CASE) to "versus",
        Regex("\\bDr\\.") to "Doctor",
        Regex("\\bSHA-256\\b", RegexOption.IGNORE_CASE) to "sha 256",
        Regex("\\bAPI\\b") to "A P I",
        Regex("\\bCLI\\b") to "C L I",
        Regex("\\bTTS\\b") to "T T S",
        Regex("\\bSTT\\b") to "S T T",
        Regex("\\bUDS\\b") to "U D S",
        Regex("\\bURL\\b") to "U R L",
        Regex("\\bRAM\\b") to "ram",
        Regex("\\bCPU\\b") to "C P U",
        Regex("\\bGPU\\b") to "G P U",
        Regex("\\bSQL\\b") to "sequel",
        Regex("\\bJSON\\b") to "jay son"
    )

    fun prepare(raw: String): String {
        var text = AgentToolExecutor.stripToolTags(raw)
        if (text.isBlank()) return ""

        text = text.replace(fencedCodeRegex, " Code snippet omitted. ")
        text = text.replace(unclosedCodeFenceRegex, " ")
        text = text.replace(mdLinkRegex) { it.groupValues[1] }
        text = text.replace(urlRegex) { match ->
            try {
                val host = URI(match.value).host?.removePrefix("www.")
                if (!host.isNullOrBlank()) " link to $host " else " link "
            } catch (_: Exception) {
                " link "
            }
        }
        text = text.replace(filePathRegex) { match ->
            val file = match.value.substringAfterLast('/')
            " file ${humanizeIdentifier(file)} "
        }
        text = text.replace(inlineCodeRegex) { match ->
            val inner = match.groupValues[1]
            if (inner.length > 34) " identifier " else humanizeIdentifier(inner)
        }
        text = text.replace(headerRegex, "")
        text = text.replace(bulletRegex, ", ")
        text = text.replace("|", ", ")
        text = text.replace(Regex("[*_~<>^\\\\#]"), " ")
        text = text.replace(Regex("->|=>"), " to ")
        text = text.replace(emojiAndSymbolRegex, " ")
        for ((pattern, replacement) in abbreviations) {
            text = text.replace(pattern, replacement)
        }
        text = text.replace(multiPunctRegex) { it.groupValues[1] }
        text = text.replace(Regex("\\s+([,.!?;:])"), "$1")
        text = text.replace(multiSpaceRegex, " ").trim()
        return text.trimStart(',', '.', ';', ':').trim()
    }

    /**
     * Splits an incoming streaming buffer into complete speakable sentences plus any trailing remainder.
     * Avoids emitting inside an unclosed fenced code block so code isn't read aloud mid-stream.
     */
    fun extractSpeakableSentences(buffer: String, flushAll: Boolean): Pair<List<String>, String> {
        if (buffer.isBlank()) return emptyList<String>() to ""

        // Do not split mid-code-fence
        val fenceCount = Regex("```").findAll(buffer).count()
        if (!flushAll && fenceCount % 2 == 1) {
            return emptyList<String>() to buffer
        }

        if (flushAll) {
            val cleaned = prepare(buffer)
            return if (cleaned.isNotBlank()) listOf(cleaned) to "" else emptyList<String>() to ""
        }

        val matches = sentenceBoundaryRegex.findAll(buffer).toList()
        if (matches.isEmpty()) {
            // Soft flush very long clauses at a comma after 140 chars so first-voice stays snappy
            if (buffer.length > 140) {
                val lastComma = buffer.lastIndexOf(',')
                if (lastComma > 60) {
                    val head = prepare(buffer.substring(0, lastComma + 1))
                    val tail = buffer.substring(lastComma + 1)
                    return if (head.isNotBlank()) listOf(head) to tail else emptyList<String>() to tail
                }
            }
            return emptyList<String>() to buffer
        }

        val endOfLastSentence = matches.last().range.last + 1
        val completePortion = buffer.substring(0, endOfLastSentence)
        val remainder = buffer.substring(endOfLastSentence)

        val sentences = completePortion
            .split(sentenceBoundaryRegex)
            .map { prepare(it) }
            .filter { it.length >= 2 }

        return sentences to remainder
    }

    private fun humanizeIdentifier(raw: String): String {
        return raw
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(camelCaseSplitRegex, "$1 $2")
            .trim()
    }
}
