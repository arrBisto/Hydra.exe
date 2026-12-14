package com.example.core

import java.util.Locale

/**
 * Lightweight 6D Soul/Tone state inspired by Lilith-OS Brain's SoulMatrix.
 * Tunes prompt style instructions and subtle TTS cadence without extra model overhead.
 */
data class SoulToneState(
    val presetName: String = "Engineer",
    val focus: Float = 0.85f,
    val warmth: Float = 0.45f,
    val brevity: Float = 0.70f,
    val curiosity: Float = 0.65f,
    val caution: Float = 0.80f,
    val energy: Float = 0.60f
) {
    val pitchMultiplier: Float
        get() = (0.94f + (warmth * 0.06f) + (energy * 0.05f)).coerceIn(0.88f, 1.12f)

    val rateMultiplier: Float
        get() = (0.92f + (energy * 0.10f) + (brevity * 0.06f) - (caution * 0.05f)).coerceIn(0.88f, 1.14f)

    fun toPromptTag(): String = String.format(
        Locale.US,
        "Tone=%s(focus=%.1f,warmth=%.1f,brevity=%.1f,caution=%.1f)",
        presetName, focus, warmth, brevity, caution
    )

    companion object {
        val presets: List<SoulToneState> = listOf(
            SoulToneState("Engineer", focus = 0.90f, warmth = 0.40f, brevity = 0.75f, curiosity = 0.60f, caution = 0.80f, energy = 0.55f),
            SoulToneState("Concise", focus = 0.95f, warmth = 0.25f, brevity = 0.95f, curiosity = 0.40f, caution = 0.70f, energy = 0.65f),
            SoulToneState("Mentor", focus = 0.75f, warmth = 0.85f, brevity = 0.45f, curiosity = 0.85f, caution = 0.70f, energy = 0.65f),
            SoulToneState("Auditor", focus = 0.95f, warmth = 0.30f, brevity = 0.70f, curiosity = 0.75f, caution = 0.95f, energy = 0.45f)
        )
    }
}
