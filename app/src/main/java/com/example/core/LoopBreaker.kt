package com.example.core

data class LoopBreakerState(
    val tripped: Boolean = false,
    val consecutiveFailures: Int = 0,
    val maxAttempts: Int = 3,
    val lastSignature: String = "",
    val checkpointNote: String = ""
)

/**
 * 3-attempt Loop Breaker inspired by Lilith-OS Brain:
 * prevents repeated identical failing commands or AI/tool calls from looping endlessly,
 * recording a checkpoint reason so the user can pivot cleanly.
 */
class LoopBreaker(private val maxAttempts: Int = 3) {
    private var lastSignature: String = ""
    private var failureCount: Int = 0
    private var tripped: Boolean = false

    fun checkAllowed(rawKey: String): Boolean {
        val sig = normalize(rawKey)
        return !(tripped && sig == lastSignature)
    }

    fun recordOutcome(rawKey: String, succeeded: Boolean, detail: String = ""): LoopBreakerState {
        val sig = normalize(rawKey)
        if (succeeded) {
            if (sig == lastSignature || tripped) {
                reset()
            }
            return snapshot("")
        }
        if (sig == lastSignature) {
            failureCount++
        } else {
            lastSignature = sig
            failureCount = 1
            tripped = false
        }
        if (failureCount >= maxAttempts) {
            tripped = true
        }
        val note = if (tripped) {
            "Halted '$sig' after $failureCount consecutive failures. ${detail.take(120)}".trim()
        } else {
            ""
        }
        return snapshot(note)
    }

    fun reset(): LoopBreakerState {
        lastSignature = ""
        failureCount = 0
        tripped = false
        return snapshot("")
    }

    private fun snapshot(note: String): LoopBreakerState = LoopBreakerState(
        tripped = tripped,
        consecutiveFailures = failureCount,
        maxAttempts = maxAttempts,
        lastSignature = lastSignature,
        checkpointNote = note
    )

    private fun normalize(raw: String): String =
        raw.trim().lowercase().replace(Regex("\\s+"), " ").take(64)
}
