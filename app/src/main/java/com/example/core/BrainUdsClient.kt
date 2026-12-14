package com.example.core

import android.content.Context
import android.net.LocalSocket
import android.net.LocalSocketAddress
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

enum class BrainLinkState(val label: String) {
    STANDBY("STANDBY"),
    CONNECTED("CONNECTED"),
    STREAMING("STREAMING"),
    FAILED("FAILED")
}

data class BrainUdsStatus(
    val reachable: Boolean,
    val endpoint: String,
    val detail: String,
    val linkState: BrainLinkState = if (reachable) BrainLinkState.CONNECTED else BrainLinkState.STANDBY
)

data class PendingBrainAction(
    val actionId: String,
    val actionType: String,
    val target: String,
    val detail: String,
    val rawJson: String
)

sealed interface BrainEvent {
    data class TaskStarted(val taskId: String, val detail: String) : BrainEvent
    data class TaskHeartbeat(val taskId: String, val status: String) : BrainEvent
    data class TokenDelta(val delta: String) : BrainEvent
    data class ScratchpadUpdate(val content: String) : BrainEvent
    data class GotchaRecord(val title: String, val content: String, val tag: String) : BrainEvent
    data class WorkspaceWrite(val path: String, val summary: String) : BrainEvent
    data class DynamicTabSchemaEvent(val schemaJson: String) : BrainEvent
    data class VaultSecretRequest(val alias: String, val reason: String) : BrainEvent
    data class ActionRequest(val action: PendingBrainAction) : BrainEvent
    data class TaskCompleted(val finalText: String) : BrainEvent
    data class TaskFailed(val error: String) : BrainEvent
    data class Unknown(val type: String, val raw: String) : BrainEvent
}

/**
 * Full NDJSON Unix Domain Socket client matching the Lilith-OS Brain contract:
 * checks abstract namespace (`@<configured>`, `@lilith_brain_uds`, `@hydra_brain_uds`)
 * with filesystem fallback inside app-private storage, plus streaming event hooks and log buffer.
 */
class BrainUdsClient(context: Context) {
    private val appContext = context.applicationContext
    private val filesystemFallback = File(appContext.filesDir, "lilith_brain_uds.sock")
    private val legacyFallback = File(appContext.filesDir, "hydra_brain.sock")

    @Volatile
    var linkState: BrainLinkState = BrainLinkState.STANDBY
        private set

    @Volatile
    var configuredSocketName: String = "lilith_brain_uds"

    private fun candidateNames(): List<String> = buildList {
        val clean = configuredSocketName.trim().removePrefix("@")
        if (clean.isNotEmpty()) add(clean)
        if ("lilith_brain_uds" !in this) add("lilith_brain_uds")
        if ("hydra_brain_uds" !in this) add("hydra_brain_uds")
    }

    private fun openConnectedSocket(timeoutMs: Int = 650): Pair<LocalSocket, String>? {
        for (name in candidateNames()) {
            val socket = LocalSocket()
            try {
                socket.connect(LocalSocketAddress(name, LocalSocketAddress.Namespace.ABSTRACT))
                socket.soTimeout = timeoutMs
                return socket to "@$name"
            } catch (_: Exception) {
                runCatching { socket.close() }
            }
        }
        for (file in listOf(filesystemFallback, legacyFallback)) {
            if (file.exists()) {
                val socket = LocalSocket()
                try {
                    socket.connect(
                        LocalSocketAddress(file.absolutePath, LocalSocketAddress.Namespace.FILESYSTEM)
                    )
                    socket.soTimeout = timeoutMs
                    return socket to file.name
                } catch (_: Exception) {
                    runCatching { socket.close() }
                }
            }
        }
        return null
    }

    @Volatile
    private var lastProbeStatus: BrainUdsStatus? = null

    @Volatile
    private var lastProbeAtMs: Long = 0L

    fun invalidateCache() {
        lastProbeStatus = null
        lastProbeAtMs = 0L
    }

    fun probe(forceProbe: Boolean = false): BrainUdsStatus {
        val now = System.currentTimeMillis()
        val cached = lastProbeStatus
        if (!forceProbe && cached != null && !cached.reachable && now - lastProbeAtMs < 5_000L) {
            return cached
        }
        val names = candidateNames().joinToString(" / ") { "@$it" }
        val pair = openConnectedSocket()
        if (pair == null) {
            linkState = BrainLinkState.STANDBY
            appendLog("PROBE -> STANDBY (no daemon listening on $names)")
            return BrainUdsStatus(
                reachable = false,
                endpoint = names,
                detail = "Standalone C++20 brain daemon not running (using Firebase AI Logic / Vault cloud route).",
                linkState = BrainLinkState.STANDBY
            ).also {
                lastProbeStatus = it
                lastProbeAtMs = now
            }
        }
        val (socket, endpoint) = pair
        return try {
            val response = exchangeNdjson(socket, JSONObject().put("type", "ping").toString())
            linkState = BrainLinkState.CONNECTED
            appendLog("PROBE -> CONNECTED ($endpoint): ${response?.take(120) ?: "ack"}")
            BrainUdsStatus(
                reachable = true,
                endpoint = endpoint,
                detail = response ?: "Connected (no ping payload)",
                linkState = BrainLinkState.CONNECTED
            )
        } catch (e: Exception) {
            linkState = BrainLinkState.FAILED
            val msg = e.localizedMessage ?: "handshake error"
            appendLog("PROBE -> FAILED ($endpoint): $msg")
            BrainUdsStatus(
                reachable = false,
                endpoint = endpoint,
                detail = "Socket found but NDJSON handshake failed: $msg",
                linkState = BrainLinkState.FAILED
            )
        } finally {
            runCatching { socket.close() }
        }
    }

    fun sendNdjson(payloadJson: String, timeoutMs: Int = 5000): String? {
        val pair = openConnectedSocket(timeoutMs) ?: return null
        val (socket, endpoint) = pair
        return try {
            appendLog("TX ($endpoint) -> ${payloadJson.take(120)}")
            val res = exchangeNdjson(socket, payloadJson)
            linkState = BrainLinkState.CONNECTED
            if (res != null) appendLog("RX ($endpoint) <- ${res.take(140)}")
            res
        } catch (e: Exception) {
            linkState = BrainLinkState.FAILED
            appendLog("ERR ($endpoint): ${e.localizedMessage ?: "io error"}")
            null
        } finally {
            runCatching { socket.close() }
        }
    }

    /**
     * Streams NDJSON events line-by-line until TASK_COMPLETED, TASK_FAILED, or EOF.
     */
    fun streamPrompt(
        payloadJson: String,
        timeoutMs: Int = 60_000,
        onEvent: (BrainEvent) -> Unit
    ): Boolean {
        val pair = openConnectedSocket(timeoutMs) ?: run {
            linkState = BrainLinkState.STANDBY
            return false
        }
        val (socket, endpoint) = pair
        return try {
            linkState = BrainLinkState.STREAMING
            appendLog("STREAM TX ($endpoint) -> ${payloadJson.take(120)}")
            val writer = BufferedWriter(OutputStreamWriter(socket.outputStream, Charsets.UTF_8))
            writer.write(payloadJson.replace('\n', ' '))
            writer.write("\n")
            writer.flush()
            val reader = BufferedReader(InputStreamReader(socket.inputStream, Charsets.UTF_8))
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) continue
                val event = parseEventLine(line)
                if (event !is BrainEvent.TokenDelta) {
                    appendLog("EVENT <- ${line.take(160)}")
                }
                onEvent(event)
                if (event is BrainEvent.TaskCompleted || event is BrainEvent.TaskFailed) break
            }
            linkState = BrainLinkState.CONNECTED
            true
        } catch (e: Exception) {
            linkState = BrainLinkState.FAILED
            val msg = e.localizedMessage ?: "stream error"
            appendLog("STREAM ERR ($endpoint): $msg")
            onEvent(BrainEvent.TaskFailed(msg))
            true
        } finally {
            runCatching { socket.close() }
        }
    }

    fun sendActionDecision(actionId: String, approved: Boolean): Boolean {
        val payload = JSONObject()
            .put("type", "ACTION_DECISION")
            .put("action_id", actionId)
            .put("approved", approved)
            .toString()
        appendLog("DECISION $actionId -> ${if (approved) "APPROVED" else "DENIED"}")
        return sendNdjson(payload, timeoutMs = 3000) != null
    }

    private fun exchangeNdjson(socket: LocalSocket, line: String): String? {
        val writer = BufferedWriter(OutputStreamWriter(socket.outputStream, Charsets.UTF_8))
        writer.write(line.replace('\n', ' '))
        writer.write("\n")
        writer.flush()
        val reader = BufferedReader(InputStreamReader(socket.inputStream, Charsets.UTF_8))
        return reader.readLine()
    }

    fun parseEventLine(line: String): BrainEvent {
        return try {
            val o = JSONObject(line)
            val type = o.optString("type", o.optString("event", "")).uppercase(Locale.US)
            when (type) {
                "TASK_STARTED" -> BrainEvent.TaskStarted(
                    taskId = o.optString("task_id", ""),
                    detail = o.optString("detail", o.optString("message", "Started"))
                )
                "TASK_HEARTBEAT" -> BrainEvent.TaskHeartbeat(
                    taskId = o.optString("task_id", ""),
                    status = o.optString("status", o.optString("stage", "working"))
                )
                "TOKEN_DELTA" -> BrainEvent.TokenDelta(
                    delta = o.optString("delta", o.optString("text", o.optString("token", "")))
                )
                "SCRATCHPAD_UPDATE" -> BrainEvent.ScratchpadUpdate(
                    content = o.optString("content", o.optString("text", ""))
                )
                "GOTCHA_RECORD" -> BrainEvent.GotchaRecord(
                    title = o.optString("title", "Brain Gotcha"),
                    content = o.optString("content", o.optString("detail", line)),
                    tag = o.optString("tag", "brain_gotcha")
                )
                "WORKSPACE_WRITE" -> BrainEvent.WorkspaceWrite(
                    path = o.optString("path", ""),
                    summary = o.optString("summary", o.optString("detail", "file updated"))
                )
                "DYNAMIC_TAB_SCHEMA" -> BrainEvent.DynamicTabSchemaEvent(
                    schemaJson = o.optJSONObject("schema")?.toString()
                        ?: o.optString("schema", o.toString())
                )
                "VAULT_SECRET_REQUEST" -> BrainEvent.VaultSecretRequest(
                    alias = o.optString("alias", o.optString("key", "")),
                    reason = o.optString("reason", "Requested by Brain daemon")
                )
                "ACTION_REQUEST" -> BrainEvent.ActionRequest(
                    PendingBrainAction(
                        actionId = o.optString("action_id", "act_${System.currentTimeMillis()}"),
                        actionType = o.optString("action", o.optString("command", "ACTION")),
                        target = o.optString("target", o.optString("path", "")),
                        detail = o.optString("detail", o.optString("reason", "Brain requested permission to run this action.")),
                        rawJson = line
                    )
                )
                "TASK_COMPLETED" -> BrainEvent.TaskCompleted(
                    finalText = o.optString("text", o.optString("response", o.optString("output", "")))
                )
                "TASK_FAILED" -> BrainEvent.TaskFailed(
                    error = o.optString("error", o.optString("message", "Unknown Brain failure"))
                )
                else -> BrainEvent.Unknown(type.ifBlank { "RAW" }, line)
            }
        } catch (_: Exception) {
            BrainEvent.Unknown("RAW", line)
        }
    }

    fun getLogs(): List<String> = logBuffer.toList()

    companion object {
        private const val MAX_LOG_LINES = 80
        private val logBuffer = CopyOnWriteArrayList<String>()

        fun appendLog(entry: String) {
            val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
            logBuffer.add("[$ts] $entry")
            while (logBuffer.size > MAX_LOG_LINES) {
                runCatching { logBuffer.removeAt(0) }
            }
        }
    }
}
