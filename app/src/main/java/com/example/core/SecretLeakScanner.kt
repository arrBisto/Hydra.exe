package com.example.core

data class SecretFinding(
    val filePath: String,
    val line: Int,
    val rule: String,
    val snippet: String
)

object SecretLeakScanner {
    private val patterns: List<Pair<String, Regex>> = listOf(
        "Google API Key" to Regex("""AIza[0-9A-Za-z\-_]{20,}"""),
        "OpenAI/Generic sk Key" to Regex("""sk-[0-9A-Za-z\-_]{16,}"""),
        "GitHub Token" to Regex("""gh[pousr]_[0-9A-Za-z]{20,}"""),
        "AWS Access Key" to Regex("""AKIA[0-9A-Z]{16}"""),
        "Private Key Header" to Regex("""-----BEGIN [A-Z ]*PRIVATE KEY-----"""),
        "Bearer Token Literal" to Regex("""Bearer\s+[0-9A-Za-z\-_.]{24,}""")
    )

    fun scan(filePath: String, content: String): List<SecretFinding> {
        val findings = mutableListOf<SecretFinding>()
        content.lineSequence().forEachIndexed { index, lineText ->
            for ((rule, regex) in patterns) {
                val match = regex.find(lineText)
                if (match != null) {
                    val value = match.value
                    val redacted = if (value.length > 10) {
                        "${value.take(5)}••••${value.takeLast(3)}"
                    } else {
                        "••••"
                    }
                    findings.add(
                        SecretFinding(
                            filePath = filePath,
                            line = index + 1,
                            rule = rule,
                            snippet = redacted
                        )
                    )
                }
            }
        }
        return findings
    }
}
