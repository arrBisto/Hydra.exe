package com.example.core

/**
 * Structured tool directives that the AI can emit inside a turn so HYDRA.EXE
 * executes real actions on behalf of the user (sandbox terminal commands,
 * Brain memory storage, navigation, telemetry inspection, voice & reasoning controls).
 */
sealed interface AgentToolCall {
    val label: String

    data class RunTerminal(val command: String) : AgentToolCall {
        override val label: String = "TERM: $command"
    }

    data class SaveBrainMemory(
        val title: String,
        val bucket: String,
        val content: String
    ) : AgentToolCall {
        override val label: String = "BRAIN_SAVE: $title ($bucket)"
    }

    data class OpenScreen(val screen: String) : AgentToolCall {
        override val label: String = "OPEN_SCREEN: $screen"
    }

    data object SystemInfo : AgentToolCall {
        override val label: String = "SYS_INFO"
    }

    data class SetTone(val preset: String) : AgentToolCall {
        override val label: String = "BOT_TONE: $preset"
    }

    data class SetReasoning(val mode: String) : AgentToolCall {
        override val label: String = "REASONING: $mode"
    }

    data class Speak(val text: String) : AgentToolCall {
        override val label: String = "SPEAK"
    }
}

object AgentToolExecutor {
    private val toolTagRegex = Regex("\\[\\[TOOL:([A-Z_]+)(?:\\|([^\\]]*))?\\]\\]")
    private val partialToolTagRegex = Regex("\\[\\[TOOL:[^\\]]*$")

    val SYSTEM_TOOLS_PROMPT: String = """
        [HYDRA.EXE LIVE TOOL ACCESS — ENABLED]
        You can directly execute real actions inside the user's app when helpful or requested.
        To run a tool, emit one or more single-line tags and nothing else for those lines:
        - [[TOOL:TERM|<command>]] -> Run a real command inside the app-private sandbox terminal (also logged live in Kali/Shell). Allowed commands: help, pwd, whoami, date, uname, mem, ls [dir], tree, find [query], cat <file>, touch <file>, mkdir <dir>, write <file> <text>, append <file> <text>, rm <file>, scan <file>, rea <file>, calc <expr>, uds, brain-logs, seccomp-status.
        - [[TOOL:BRAIN_SAVE|<title>|<bucket>|<content>]] -> Save a note, fact, or gotcha into persistent Brain Memory (bucket: Facts, Scratchpad, Gotchas, Notes).
        - [[TOOL:OPEN_SCREEN|<screen>]] -> Open a workspace screen (chat, avatar, projects, bots, terminal, web, skills, assets, brain, dynamic, snapshots, settings).
        - [[TOOL:SYS_INFO]] -> Query real device RAM, CPU, temperature, Brain UDS link state, active TTS engine, and linked models/avatars count.
        - [[TOOL:BOT_TONE|<preset>]] -> Switch assistant Soul Tone (Engineer, Concise, Mentor, Auditor).
        - [[TOOL:REASONING|<mode>]] -> Switch reasoning mode (Fast, Deep Think, Agentic).
        - [[TOOL:SPEAK|<text>]] -> Speak a short message aloud using the configured TTS voice.
        Only emit tool tags when an action or live lookup genuinely helps complete the user's request. After you emit tool tags, HYDRA.EXE will execute them and return real outputs so you can report the exact results to the user.
    """.trimIndent()

    fun parseToolCalls(text: String): List<AgentToolCall> {
        if (!text.contains("[[TOOL:")) return emptyList()
        return toolTagRegex.findAll(text).mapNotNull { match ->
            val name = match.groupValues[1].trim()
            val rawArgs = match.groupValues.getOrNull(2).orEmpty()
            when (name) {
                "TERM" -> rawArgs.trim().takeIf { it.isNotEmpty() }?.let { AgentToolCall.RunTerminal(it) }
                "BRAIN_SAVE" -> {
                    val parts = rawArgs.split('|', limit = 3)
                    if (parts.size == 3 && parts[0].isNotBlank() && parts[2].isNotBlank()) {
                        AgentToolCall.SaveBrainMemory(
                            title = parts[0].trim(),
                            bucket = normalizeBucket(parts[1].trim()),
                            content = parts[2].trim()
                        )
                    } else null
                }
                "OPEN_SCREEN" -> rawArgs.trim().takeIf { it.isNotEmpty() }?.let { AgentToolCall.OpenScreen(it) }
                "SYS_INFO" -> AgentToolCall.SystemInfo
                "BOT_TONE" -> rawArgs.trim().takeIf { it.isNotEmpty() }?.let { AgentToolCall.SetTone(it) }
                "REASONING" -> rawArgs.trim().takeIf { it.isNotEmpty() }?.let { AgentToolCall.SetReasoning(it) }
                "SPEAK" -> rawArgs.trim().takeIf { it.isNotEmpty() }?.let { AgentToolCall.Speak(it) }
                else -> null
            }
        }.toList()
    }

    /** Removes completed and still-streaming [[TOOL:...]] tags from user-visible text and TTS. */
    fun stripToolTags(text: String): String {
        if (!text.contains("[[TOOL:")) return text
        return text
            .replace(toolTagRegex, "")
            .replace(partialToolTagRegex, "")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    private fun normalizeBucket(raw: String): String {
        return when (raw.lowercase()) {
            "gotcha", "gotchas" -> "Gotchas"
            "scratchpad", "todo", "tasks" -> "Scratchpad"
            "note", "notes" -> "Notes"
            else -> "Facts"
        }
    }
}
