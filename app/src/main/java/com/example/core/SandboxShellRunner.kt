package com.example.core

import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ShellResult(
    val output: String,
    val exitCode: Int
)

/**
 * Sandboxed local workstation command runner confined strictly to app-private storage.
 * Uses allowlisted safe operations with canonical path checks to prevent traversal or injection.
 */
class SandboxShellRunner(context: Context) {
    private val sandboxRoot: File = File(context.filesDir, "hydra_sandbox").apply {
        if (!exists()) mkdirs()
        ensureStarterFiles(this)
    }
    private val quarantineRoot: File = File(context.filesDir, "hydra_quarantine").apply {
        if (!exists()) mkdirs()
    }
    private val appContext = context.applicationContext
    private val udsClient = BrainUdsClient(context)

    private fun ensureStarterFiles(root: File) {
        val readme = File(root, "README.txt")
        if (!readme.exists()) {
            readme.writeText(
                "Hydra.exe App-Private Sandbox Workspace\n" +
                    "Type 'help' to list safe built-in commands.\n" +
                    "Network and external storage access are isolated.\n"
            )
        }
        val notes = File(root, "notes")
        if (!notes.exists()) {
            notes.mkdirs()
            File(notes, "checklist.md").writeText(
                "- StageGuard single-slot budget verified\n" +
                    "- Secret handles stored in Android Keystore\n" +
                    "- Pre-push regex scanner armed\n"
            )
        }
    }

    private fun resolveSafePath(root: File, relativePath: String): File? {
        val clean = relativePath.trim().removePrefix("/")
        val target = File(root, clean).canonicalFile
        val rootCanonical = root.canonicalPath
        return if (target.path == rootCanonical || target.path.startsWith(rootCanonical + File.separator)) {
            target
        } else {
            null
        }
    }

    fun execute(rawCommand: String, quarantined: Boolean, telemetry: DeviceTelemetry): ShellResult {
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) return ShellResult("", 0)

        val root = if (quarantined) quarantineRoot else sandboxRoot
        val parts = trimmed.split(Regex("\\s+"))
        val cmd = parts[0].lowercase(Locale.US)
        val args = parts.drop(1)

        return when (cmd) {
            "help" -> ShellResult(
                """
                Built-in sandbox commands (${if (quarantined) "QUARANTINE TMP" else "WORKSPACE"}):
                  ls [dir]          List files inside sandbox
                  tree              List sandbox directory tree
                  find [query]      Find files matching name
                  pwd               Show logical sandbox path
                  cat <file>        Print UTF-8 file contents
                  touch <file>      Create empty file
                  mkdir <dir>       Create directory
                  echo <text>       Print text
                  write <file> <t>  Write text to file
                  append <file> <t> Append text line to file
                  rm <file>         Delete file inside sandbox
                  date              Current device timestamp
                  uname             Device ABI and kernel info
                  mem               Current RAM & temperature telemetry
                  scan <file>       Run pre-push secret-leak regex check
                  rea <file>        Run read-only REA dossier triage
                  calc <expr>       Evaluate math safely on-device
                  uds               Probe NDJSON brain socket (@lilith_brain_uds)
                  brain-logs        Inspect Brain UDS link state & recent events
                  seccomp-status    Report nativeLibraryDir & sandbox guard status
                  whoami            Current sandbox identity
                  clear             Clear console buffer
                """.trimIndent(),
                0
            )
            "pwd" -> ShellResult(if (quarantined) "/quarantine" else "/workspace", 0)
            "whoami" -> ShellResult(if (quarantined) "sandbox_quarantine" else "hydra_local", 0)
            "date" -> ShellResult(
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date()),
                0
            )
            "uname" -> ShellResult(
                "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) ${Build.SUPPORTED_ABIS.joinToString(",")}",
                0
            )
            "mem" -> ShellResult(
                "RAM: ${telemetry.ramDisplay}  Avail: ${String.format(Locale.US, "%.2f GB", telemetry.availRamGb)}  Temp: ${telemetry.tempDisplay}${if (telemetry.isThermalThrottled) " [THROTTLED]" else ""}  CPU: ${telemetry.clusterDisplay}",
                0
            )
            "echo" -> ShellResult(args.joinToString(" "), 0)
            "ls" -> {
                val target = if (args.isEmpty()) root else resolveSafePath(root, args[0])
                if (target == null) return ShellResult("error: path escapes sandbox boundary", 1)
                if (!target.exists() || !target.isDirectory) {
                    return ShellResult("ls: directory not found", 1)
                }
                val entries = target.listFiles()?.sortedBy { it.name }.orEmpty()
                if (entries.isEmpty()) {
                    ShellResult("(empty directory)", 0)
                } else {
                    ShellResult(
                        entries.joinToString("\n") {
                            if (it.isDirectory) "${it.name}/" else "${it.name}  (${it.length()}B)"
                        },
                        0
                    )
                }
            }
            "cat" -> {
                val rel = args.firstOrNull() ?: return ShellResult("usage: cat <file>", 1)
                val target = resolveSafePath(root, rel)
                    ?: return ShellResult("error: path escapes sandbox boundary", 1)
                if (!target.exists() || !target.isFile) return ShellResult("cat: file not found", 1)
                ShellResult(target.readText().take(4096), 0)
            }
            "touch" -> {
                val rel = args.firstOrNull() ?: return ShellResult("usage: touch <file>", 1)
                val target = resolveSafePath(root, rel)
                    ?: return ShellResult("error: path escapes sandbox boundary", 1)
                target.parentFile?.mkdirs()
                if (!target.exists()) target.createNewFile()
                ShellResult("created: ${target.name}", 0)
            }
            "mkdir" -> {
                val rel = args.firstOrNull() ?: return ShellResult("usage: mkdir <dir>", 1)
                val target = resolveSafePath(root, rel)
                    ?: return ShellResult("error: path escapes sandbox boundary", 1)
                val ok = target.mkdirs() || target.isDirectory
                if (ok) ShellResult("dir ready: ${target.name}/", 0) else ShellResult("mkdir failed", 1)
            }
            "tree" -> {
                val lines = mutableListOf<String>()
                fun walk(dir: File, prefix: String, depth: Int) {
                    if (depth > 4) return
                    val items = dir.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name })).orEmpty()
                    items.forEachIndexed { idx, f ->
                        val last = idx == items.lastIndex
                        val branch = if (last) "└── " else "├── "
                        lines.add("$prefix$branch${f.name}${if (f.isDirectory) "/" else " (${f.length()}B)"}")
                        if (f.isDirectory) walk(f, prefix + if (last) "    " else "│   ", depth + 1)
                    }
                }
                lines.add(if (quarantined) "/quarantine" else "/workspace")
                walk(root, "", 0)
                ShellResult(lines.joinToString("\n"), 0)
            }
            "find" -> {
                val query = args.firstOrNull().orEmpty().lowercase(Locale.US)
                val matches = root.walkTopDown()
                    .filter { it != root }
                    .filter { query.isEmpty() || it.name.lowercase(Locale.US).contains(query) }
                    .take(60)
                    .map { it.relativeTo(root).path + if (it.isDirectory) "/" else "" }
                    .toList()
                ShellResult(if (matches.isEmpty()) "(no matching entries)" else matches.joinToString("\n"), 0)
            }
            "write" -> {
                if (args.size < 2) return ShellResult("usage: write <file> <text>", 1)
                val rel = args[0]
                val target = resolveSafePath(root, rel)
                    ?: return ShellResult("error: path escapes sandbox boundary", 1)
                target.parentFile?.mkdirs()
                target.writeText(args.drop(1).joinToString(" "))
                ShellResult("wrote ${target.length()} bytes to ${target.name}", 0)
            }
            "append" -> {
                if (args.size < 2) return ShellResult("usage: append <file> <text>", 1)
                val rel = args[0]
                val target = resolveSafePath(root, rel)
                    ?: return ShellResult("error: path escapes sandbox boundary", 1)
                target.parentFile?.mkdirs()
                target.appendText(args.drop(1).joinToString(" ") + "\n")
                ShellResult("appended to ${target.name} (${target.length()} bytes total)", 0)
            }
            "rm" -> {
                val rel = args.firstOrNull() ?: return ShellResult("usage: rm <file>", 1)
                val target = resolveSafePath(root, rel)
                    ?: return ShellResult("error: path escapes sandbox boundary", 1)
                if (target.canonicalPath == root.canonicalPath) {
                    return ShellResult("error: cannot remove sandbox root", 1)
                }
                if (!target.exists()) return ShellResult("rm: target not found", 1)
                val deleted = if (target.isDirectory) target.deleteRecursively() else target.delete()
                if (deleted) ShellResult("removed: $rel", 0) else ShellResult("rm: failed to delete $rel", 1)
            }
            "scan" -> {
                val rel = args.firstOrNull() ?: return ShellResult("usage: scan <file>", 1)
                val target = resolveSafePath(root, rel)
                    ?: return ShellResult("error: path escapes sandbox boundary", 1)
                if (!target.exists() || !target.isFile) return ShellResult("scan: file not found", 1)
                val findings = SecretLeakScanner.scan(target.name, target.readText())
                if (findings.isEmpty()) {
                    ShellResult("PASS: 0 secret patterns detected in ${target.name}", 0)
                } else {
                    ShellResult(
                        findings.joinToString("\n") { "WARN [${it.rule}] line ${it.line}: ${it.snippet}" },
                        2
                    )
                }
            }
            "rea", "inspect" -> {
                val rel = args.firstOrNull() ?: return ShellResult("usage: rea <file>", 1)
                val target = resolveSafePath(root, rel)
                    ?: return ShellResult("error: path escapes sandbox boundary", 1)
                if (!target.exists() || !target.isFile) return ShellResult("rea: file not found", 1)
                val dossier = ReaBinaryInspector.inspectFile(target)
                ShellResult(dossier.formatDossier(), 0)
            }
            "calc" -> {
                val expr = args.joinToString(" ")
                if (expr.isBlank()) return ShellResult("usage: calc <expression> (e.g. calc sqrt(144)+pi*2)", 1)
                val result = SafeMathEvaluator.evaluate(expr)
                result.fold(
                    onSuccess = { ShellResult("$expr = ${SafeMathEvaluator.formatValue(it)}", 0) },
                    onFailure = { ShellResult("calc error: ${it.message}", 1) }
                )
            }
            "uds" -> {
                val status = udsClient.probe()
                ShellResult(
                    "Endpoint: ${status.endpoint}\nLink State: ${status.linkState.label}\nReachable: ${status.reachable}\nDetail: ${status.detail}",
                    if (status.reachable) 0 else 1
                )
            }
            "brain-logs" -> {
                val logs = udsClient.getLogs()
                val body = if (logs.isEmpty()) {
                    "Link State: ${udsClient.linkState.label}\n(No Brain UDS events logged yet — run 'uds' to probe.)"
                } else {
                    "Link State: ${udsClient.linkState.label}\n" + logs.takeLast(20).joinToString("\n")
                }
                ShellResult(body, 0)
            }
            "seccomp-status" -> {
                val rawDir = appContext.applicationInfo?.nativeLibraryDir
                val libDir = if (!rawDir.isNullOrBlank()) File(rawDir) else null
                val libs = listOf("liblilith_brain.so", "libproot.so", "libtalloc.so", "libllama.so", "libhydra_bridge.so")
                val report = buildString {
                    appendLine("nativeLibraryDir: ${libDir?.absolutePath ?: "unavailable"}")
                    appendLine("extractNativeLibs: ${(appContext.applicationInfo?.flags ?: 0) and android.content.pm.ApplicationInfo.FLAG_EXTRACT_NATIVE_LIBS != 0}")
                    appendLine("Sandbox Mode: ${if (quarantined) "QUARANTINE (air-gapped)" else "WORKSPACE (app-private)"}")
                    appendLine("ABI: ${Build.SUPPORTED_ABIS.joinToString(", ")}")
                    libs.forEach { name ->
                        val f = libDir?.let { File(it, name) }
                        appendLine("  $name -> ${if (f != null && f.exists()) "PRESENT (${f.length()}B)" else "NOT BUNDLED"}")
                    }
                }.trim()
                ShellResult(report, 0)
            }
            else -> ShellResult(
                "command '$cmd' is not available inside the sandbox. Type 'help' for built-ins.",
                127
            )
        }
    }
}
