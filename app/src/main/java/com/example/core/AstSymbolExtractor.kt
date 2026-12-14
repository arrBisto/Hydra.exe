package com.example.core

/**
 * Lightweight regex AST symbol extractor for Kotlin, C/C++, Rust, Python, Lua, and GDScript
 * so the Projects workspace jumps to functions/classes immediately without native tree-sitter.
 */
object AstSymbolExtractor {
    private val patterns = listOf(
        Regex("""\b(?:class|struct|interface|object|enum\s+class)\s+([A-Za-z_][A-Za-z0-9_]*)"""),
        Regex("""\b(?:fun|func|fn|def)\s+([A-Za-z_][A-Za-z0-9_]*)\s*\("""),
        Regex("""\b(?:void|bool|int|float|double|auto)\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(""")
    )

    fun extractSymbols(code: String): String {
        val found = linkedSetOf<String>()
        code.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("//") || trimmed.startsWith("#") || trimmed.startsWith("/*")) return@forEach
            patterns.forEach { regex ->
                val match = regex.find(trimmed)
                if (match != null) {
                    val name = match.groupValues[1]
                    if (name !in RESERVED_KEYWORDS) {
                        found.add(if (trimmed.contains("(")) "$name()" else name)
                    }
                }
            }
        }
        return found.take(8).joinToString(", ").ifBlank { "No symbols detected" }
    }

    private val RESERVED_KEYWORDS = setOf("if", "for", "while", "when", "switch", "return", "catch")
}
