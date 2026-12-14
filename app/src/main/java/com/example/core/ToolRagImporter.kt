package com.example.core

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader

data class ToolRagRecord(
    val title: String,
    val content: String,
    val tag: String
)

data class ToolRagImportSummary(
    val records: List<ToolRagRecord>,
    val skippedLines: Int,
    val truncatedAtCap: Boolean
)

/**
 * Parses offline Tool API RAG `.jsonl` files (such as `godot_blender_rag.jsonl`
 * generated from Godot `--doctool` ClassDB XML and Blender `bpy` docstrings).
 */
object ToolRagImporter {
    private const val MAX_RECORDS = 1500
    private const val MAX_CONTENT_CHARS = 1200

    fun parseJsonl(inputStream: InputStream): ToolRagImportSummary {
        val records = ArrayList<ToolRagRecord>()
        val seenTitles = HashSet<String>()
        var skipped = 0
        var truncated = false

        BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).useLines { lines ->
            for (raw in lines) {
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                if (records.size >= MAX_RECORDS) {
                    truncated = true
                    break
                }
                val parsed = parseLine(line)
                if (parsed == null) {
                    skipped++
                    continue
                }
                if (seenTitles.add(parsed.title.lowercase())) {
                    records.add(parsed)
                }
            }
        }
        return ToolRagImportSummary(records = records, skippedLines = skipped, truncatedAtCap = truncated)
    }

    private fun parseLine(line: String): ToolRagRecord? {
        return try {
            val obj = JSONObject(line)
            val title = listOf("symbol", "title", "name", "class", "id")
                .firstNotNullOfOrNull { key -> obj.optString(key).takeIf { it.isNotBlank() } }
                ?.trim()
                ?.take(120)
                ?: return null

            val body = listOf("content", "doc", "docstring", "description", "summary", "text", "signature")
                .firstNotNullOfOrNull { key -> obj.optString(key).takeIf { it.isNotBlank() } }
                ?.trim()
                ?.take(MAX_CONTENT_CHARS)
                ?: return null

            val toolTag = listOf("tool", "source", "category", "tag")
                .firstNotNullOfOrNull { key -> obj.optString(key).takeIf { it.isNotBlank() } }
                ?.lowercase()
                ?.replace(Regex("[^a-z0-9_]+"), "_")
                ?.take(28)
                ?.ifBlank { "tool_rag" }
                ?: "tool_rag"

            ToolRagRecord(title = title, content = body, tag = toolTag)
        } catch (_: Exception) {
            null
        }
    }
}
