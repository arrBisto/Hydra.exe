package com.example.core

import com.example.data.db.BrainEntryEntity
import kotlin.math.ln

data class RankedMemory(
    val entry: BrainEntryEntity,
    val score: Double
)

/**
 * Pure-Kotlin BM25 full-text retriever over Hydra's Room Brain entries
 * (Hippocampus, LongTerm, Scratchpad, Gotchas, ToolRAG).
 * Avoids device-dependent SQLite FTS5 compile flags while delivering fast,
 * deterministic relevance ranking for both UI search and chat auto-retrieval.
 */
object BrainBm25Retriever {
    private const val K1 = 1.5
    private const val B = 0.75

    private val stopwords = setOf(
        "the", "and", "for", "with", "that", "this", "from", "are", "was", "were",
        "have", "has", "had", "not", "but", "you", "your", "can", "will", "into",
        "about", "what", "how", "when", "where", "why", "who", "use", "using", "just",
        "all", "any", "get", "got", "one", "two", "also", "then", "than", "our", "out"
    )

    fun search(
        entries: List<BrainEntryEntity>,
        query: String,
        limit: Int = 5
    ): List<RankedMemory> {
        if (entries.isEmpty()) return emptyList()
        val queryTokens = tokenize(query)
        if (queryTokens.isEmpty()) return emptyList()

        // Weighted field text: title repeated 3x, tag repeated 2x, content 1x
        val docs = entries.map { entry ->
            val tokens = ArrayList<String>()
            val titleTokens = tokenize(entry.title)
            val tagTokens = tokenize(entry.tag)
            val contentTokens = tokenize(entry.content)
            repeat(3) { tokens.addAll(titleTokens) }
            repeat(2) { tokens.addAll(tagTokens) }
            tokens.addAll(contentTokens)
            val freqs = HashMap<String, Int>()
            tokens.forEach { t -> freqs[t] = (freqs[t] ?: 0) + 1 }
            Triple(entry, freqs, tokens.size.coerceAtLeast(1))
        }

        val docCount = docs.size.toDouble()
        val avgLen = docs.sumOf { it.third }.toDouble() / docCount
        val uniqueQuery = queryTokens.toSet()

        val idf = HashMap<String, Double>()
        for (term in uniqueQuery) {
            val df = docs.count { (_, freqs, _) -> (freqs[term] ?: 0) > 0 }
            if (df > 0) {
                idf[term] = ln((docCount - df + 0.5) / (df + 0.5) + 1.0)
            }
        }

        return docs.mapNotNull { (entry, freqs, len) ->
            var score = 0.0
            for (term in uniqueQuery) {
                val tf = (freqs[term] ?: 0).toDouble()
                val termIdf = idf[term] ?: continue
                val denom = tf + K1 * (1.0 - B + B * (len / avgLen))
                score += termIdf * ((tf * (K1 + 1.0)) / denom)
            }
            if (score <= 0.0) return@mapNotNull null
            // Slight boost for Gotchas & ToolRAG when relevant
            val bucketBoost = when (entry.bucket) {
                "Gotchas" -> 1.2
                "ToolRAG" -> 1.15
                else -> 1.0
            }
            RankedMemory(entry = entry, score = score * bucketBoost)
        }
            .sortedByDescending { it.score }
            .take(limit)
    }

    fun buildPromptContextBlock(
        entries: List<BrainEntryEntity>,
        query: String,
        limit: Int = 4,
        maxCharsPerEntry: Int = 360
    ): List<String> {
        return search(entries, query, limit).map { ranked ->
            val e = ranked.entry
            val snippet = e.content.replace(Regex("\\s+"), " ").trim().take(maxCharsPerEntry)
            "[${e.bucket}] ${e.title}: $snippet"
        }
    }

    private fun tokenize(text: String): List<String> {
        return text.lowercase()
            .split(Regex("[^a-z0-9_]+"))
            .filter { it.length >= 2 && it !in stopwords }
    }
}
