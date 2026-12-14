package com.example.core

import org.json.JSONArray
import org.json.JSONObject

sealed interface DynamicWidget {
    data class MetricsGrid(val items: List<MetricItem>) : DynamicWidget
    data class ProgressBarItem(val label: String, val value: Float, val detail: String) : DynamicWidget
    data class InfoCard(val title: String, val body: String, val badge: String = "") : DynamicWidget
    data class ListBlock(val title: String, val rows: List<String>) : DynamicWidget
    data class ActionButton(val label: String, val command: String) : DynamicWidget
}

data class MetricItem(
    val label: String,
    val value: String,
    val hint: String = ""
)

data class DynamicTabSchema(
    val id: String,
    val title: String,
    val subtitle: String,
    val accentHex: Long,
    val widgets: List<DynamicWidget>,
    val rawJson: String
)

object DynamicTabParser {
    fun parse(rawJson: String): Result<DynamicTabSchema> = runCatching {
        val root = JSONObject(rawJson.trim())
        val title = root.optString("title", "Dynamic Panel")
        val subtitle = root.optString("subtitle", "Declarative JSON UI")
        val id = root.optString("id", title.lowercase().replace(Regex("[^a-z0-9]+"), "_"))
        val accentStr = root.optString("accent", "#00F0FF").removePrefix("#")
        val accentHex = when (accentStr.length) {
            6 -> "FF$accentStr".toLongOrNull(16) ?: 0xFF00F0FF
            8 -> accentStr.toLongOrNull(16) ?: 0xFF00F0FF
            else -> 0xFF00F0FF
        }

        val widgets = mutableListOf<DynamicWidget>()
        val sections: JSONArray? = root.optJSONArray("sections") ?: root.optJSONArray("widgets")
        if (sections != null) {
            for (i in 0 until sections.length()) {
                val obj = sections.optJSONObject(i) ?: continue
                when (obj.optString("type").lowercase()) {
                    "metrics" -> {
                        val arr = obj.optJSONArray("items") ?: JSONArray()
                        val list = buildList {
                            for (j in 0 until arr.length()) {
                                val m = arr.optJSONObject(j) ?: continue
                                add(
                                    MetricItem(
                                        label = m.optString("label", "METRIC"),
                                        value = m.optString("value", "—"),
                                        hint = m.optString("hint", "")
                                    )
                                )
                            }
                        }
                        if (list.isNotEmpty()) widgets.add(DynamicWidget.MetricsGrid(list))
                    }
                    "progress" -> {
                        val rawVal = obj.optDouble("value", 0.0).toFloat()
                        val norm = if (rawVal > 1f) (rawVal / 100f).coerceIn(0f, 1f) else rawVal.coerceIn(0f, 1f)
                        widgets.add(
                            DynamicWidget.ProgressBarItem(
                                label = obj.optString("label", "Progress"),
                                value = norm,
                                detail = obj.optString("detail", "${(norm * 100).toInt()}%")
                            )
                        )
                    }
                    "card" -> widgets.add(
                        DynamicWidget.InfoCard(
                            title = obj.optString("title", "Info"),
                            body = obj.optString("body", ""),
                            badge = obj.optString("badge", "")
                        )
                    )
                    "list" -> {
                        val arr = obj.optJSONArray("items") ?: JSONArray()
                        val rows = buildList {
                            for (j in 0 until arr.length()) {
                                val v = arr.optString(j)
                                if (v.isNotBlank()) add(v)
                            }
                        }
                        widgets.add(DynamicWidget.ListBlock(obj.optString("title", "Items"), rows))
                    }
                    "button" -> widgets.add(
                        DynamicWidget.ActionButton(
                            label = obj.optString("label", "Run Action"),
                            command = obj.optString("command", "")
                        )
                    )
                }
            }
        }
        DynamicTabSchema(
            id = id,
            title = title,
            subtitle = subtitle,
            accentHex = accentHex,
            widgets = widgets,
            rawJson = rawJson.trim()
        )
    }

    val presetSystemHealthJson: String = """
        {
          "id": "system_health",
          "title": "System Health Panel",
          "subtitle": "Live hardware & brain link deck",
          "accent": "#22E69E",
          "sections": [
            {
              "type": "metrics",
              "items": [
                { "label": "INFERENCE", "value": "GEMINI", "hint": "Firebase AI Logic" },
                { "label": "BRAIN UDS", "value": "NDJSON", "hint": "@lilith_brain_uds" },
                { "label": "SAFETY", "value": "ARMED", "hint": "Action Approval" },
                { "label": "LOOP GUARD", "value": "3 TRY", "hint": "Auto-Checkpoint" }
              ]
            },
            {
              "type": "progress",
              "label": "Prompt Context Budget",
              "value": 0.42,
              "detail": "42% nominal"
            },
            {
              "type": "card",
              "title": "Declarative UI Ready",
              "badge": "JSON SCHEMA",
              "body": "Any DYNAMIC_TAB_SCHEMA event pushed by the Brain daemon—or pasted below—renders natively here in OLED glass style."
            },
            {
              "type": "button",
              "label": "Probe Brain UDS",
              "command": "probe_uds"
            },
            {
              "type": "button",
              "label": "Run Terminal Diagnostics",
              "command": "open_terminal_logs"
            }
          ]
        }
    """.trimIndent()

    val presetAgentControlJson: String = """
        {
          "id": "agent_control",
          "title": "Agent Control Deck",
          "subtitle": "Quick swarm & workflow triggers",
          "accent": "#C06BFF",
          "sections": [
            {
              "type": "card",
              "title": "Active Tooling Pipeline",
              "badge": "PLAYBOOKS",
              "body": "Blender headless CLI, REA static triage, Craft Anything clean-room specs, and BM25 RAG retrieval are loaded on demand."
            },
            {
              "type": "list",
              "title": "Quick Actions",
              "items": [
                "Use Chat Reasoning chips to switch Fast / Deep / Agentic",
                "Toggle @RAG to pause or resume memory auto-injection",
                "Open Avatar Stage to talk directly to a .glb/.vrm rig"
              ]
            },
            {
              "type": "button",
              "label": "Open 3D Avatar Stage",
              "command": "open_avatar"
            },
            {
              "type": "button",
              "label": "Run Sleep Consolidation",
              "command": "sleep_repair"
            }
          ]
        }
    """.trimIndent()
}
