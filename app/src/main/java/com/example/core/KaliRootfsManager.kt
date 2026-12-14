package com.example.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import android.system.Os
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

private const val TAG = "KaliRootfsManager"
private const val KALI_ROOTFS_BASE = "https://kali.download/nethunter-images/current/rootfs/"
private const val KALI_SHA256SUMS_URL = "${KALI_ROOTFS_BASE}SHA256SUMS"
private const val MAX_REDIRECTS = 6

enum class KaliProfile(
    val id: String,
    val label: String,
    val fileName: String,
    val approxSizeLabel: String,
    val minFreeBytes: Long,
    val description: String
) {
    MINIMAL(
        id = "minimal",
        label = "Minimal",
        fileName = "kali-nethunter-rootfs-minimal-arm64.tar.xz",
        approxSizeLabel = "~100 MB",
        minFreeBytes = 700L * 1024L * 1024L,
        description = "Fastest starter with apt, bash, and core utilities."
    ),
    NANO(
        id = "nano",
        label = "Nano",
        fileName = "kali-nethunter-rootfs-nano-arm64.tar.xz",
        approxSizeLabel = "~180 MB",
        minFreeBytes = 1024L * 1024L * 1024L,
        description = "Compact Kali set with common CLI & networking tools."
    ),
    FULL(
        id = "full",
        label = "Full",
        fileName = "kali-nethunter-rootfs-full-arm64.tar.xz",
        approxSizeLabel = "~1.5 GB",
        minFreeBytes = 6L * 1024L * 1024L * 1024L,
        description = "Complete NetHunter ARM64 suite (Wi-Fi strongly recommended)."
    );

    val downloadUrl: String get() = "$KALI_ROOTFS_BASE$fileName"
}

enum class KaliWizardPhase {
    IDLE,
    CHECKING,
    DOWNLOADING,
    VERIFYING,
    EXTRACTING,
    READY,
    ERROR
}

data class KaliInstalledInfo(
    val profileLabel: String,
    val fileName: String,
    val sha256Short: String,
    val extractedEntries: Int,
    val installedAtMs: Long
)

data class KaliWizardState(
    val selectedProfile: KaliProfile = KaliProfile.MINIMAL,
    val phase: KaliWizardPhase = KaliWizardPhase.IDLE,
    val progress: Float = 0f,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val extractedEntries: Int = 0,
    val freeStorageBytes: Long = 0L,
    val statusMessage: String = "Ready to download & unpack Kali Linux ARM64 rootfs.",
    val errorMessage: String? = null,
    val verifiedSha256: String? = null,
    val installed: KaliInstalledInfo? = null,
    val logs: List<String> = emptyList()
) {
    val isBusy: Boolean
        get() = phase == KaliWizardPhase.CHECKING ||
            phase == KaliWizardPhase.DOWNLOADING ||
            phase == KaliWizardPhase.VERIFYING ||
            phase == KaliWizardPhase.EXTRACTING
}

class KaliRootfsManager(context: Context) {
    private val appContext = context.applicationContext
    val rootfsDir: File = File(appContext.filesDir, "kali_rootfs")
    private val cacheDir: File = File(appContext.filesDir, "kali_cache")
    private val markerFile: File = File(rootfsDir, ".hydra_rootfs.json")

    fun availableStorageBytes(): Long {
        return try {
            val stat = StatFs(appContext.filesDir.absolutePath)
            stat.availableBytes
        } catch (_: Exception) {
            0L
        }
    }

    fun isNetworkConnected(): Boolean {
        return try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    fun readInstalledInfo(): KaliInstalledInfo? {
        if (!markerFile.exists()) return null
        return try {
            val json = JSONObject(markerFile.readText())
            KaliInstalledInfo(
                profileLabel = json.optString("profileLabel", "Kali ARM64"),
                fileName = json.optString("fileName", "rootfs"),
                sha256Short = json.optString("sha256Short", "local"),
                extractedEntries = json.optInt("extractedEntries", 0),
                installedAtMs = json.optLong("installedAtMs", 0L)
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun removeInstalledRootfs() = withContext(Dispatchers.IO) {
        if (rootfsDir.exists()) rootfsDir.deleteRecursively()
        if (cacheDir.exists()) cacheDir.deleteRecursively()
    }

    suspend fun downloadVerifyAndExtract(
        profile: KaliProfile,
        onProgress: (KaliWizardState) -> Unit
    ): KaliWizardState = withContext(Dispatchers.IO) {
        val logBuffer = mutableListOf<String>()
        var state = KaliWizardState(
            selectedProfile = profile,
            phase = KaliWizardPhase.CHECKING,
            freeStorageBytes = availableStorageBytes(),
            installed = readInstalledInfo()
        )

        fun emit(
            phase: KaliWizardPhase = state.phase,
            progress: Float = state.progress,
            bytesDownloaded: Long = state.bytesDownloaded,
            totalBytes: Long = state.totalBytes,
            extractedEntries: Int = state.extractedEntries,
            statusMessage: String = state.statusMessage,
            errorMessage: String? = state.errorMessage,
            verifiedSha256: String? = state.verifiedSha256,
            installed: KaliInstalledInfo? = state.installed,
            logLine: String? = null
        ) {
            if (!logLine.isNullOrBlank()) {
                logBuffer.add(logLine)
                if (logBuffer.size > 60) logBuffer.removeAt(0)
            }
            state = state.copy(
                phase = phase,
                progress = progress,
                bytesDownloaded = bytesDownloaded,
                totalBytes = totalBytes,
                extractedEntries = extractedEntries,
                freeStorageBytes = availableStorageBytes(),
                statusMessage = statusMessage,
                errorMessage = errorMessage,
                verifiedSha256 = verifiedSha256,
                installed = installed,
                logs = logBuffer.toList()
            )
            onProgress(state)
        }

        val partFile = File(cacheDir, "${profile.fileName}.part")
        try {
            emit(
                phase = KaliWizardPhase.CHECKING,
                progress = 0.02f,
                statusMessage = "Checking internet connection & free storage...",
                logLine = "[CHECK] Selected ${profile.label} (${profile.fileName})"
            )

            if (!isNetworkConnected()) {
                throw IllegalStateException("No internet connection detected. Connect to Wi-Fi or mobile data and retry.")
            }

            val free = availableStorageBytes()
            if (free in 1 until profile.minFreeBytes) {
                throw IllegalStateException(
                    "Not enough free storage (${formatBytes(free)} available, need at least ${formatBytes(profile.minFreeBytes)})."
                )
            }

            cacheDir.mkdirs()
            if (partFile.exists()) partFile.delete()

            // Step 1: Fetch official SHA256SUMS (best effort; abort later only on mismatch)
            emit(
                phase = KaliWizardPhase.CHECKING,
                progress = 0.05f,
                statusMessage = "Fetching official Kali SHA256SUMS...",
                logLine = "[HASH] Querying official Kali mirror SHA256SUMS..."
            )
            val expectedSha = fetchExpectedSha256(profile.fileName)
            if (expectedSha != null) {
                emit(logLine = "[HASH] Expected SHA-256: ${expectedSha.take(16)}…${expectedSha.takeLast(8)}")
            } else {
                emit(logLine = "[HASH] Warning: SHA256SUMS unreachable; will still compute local SHA-256.")
            }

            // Step 2: Download tarball over HTTPS with live progress & streaming SHA-256
            emit(
                phase = KaliWizardPhase.DOWNLOADING,
                progress = 0f,
                bytesDownloaded = 0L,
                totalBytes = -1L,
                statusMessage = "Connecting to kali.download...",
                logLine = "[NET] GET ${profile.downloadUrl}"
            )

            val conn = openHttpsWithRedirects(profile.downloadUrl)
            val contentLength = conn.contentLengthLong
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            var lastUiUpdateMs = 0L

            try {
                conn.inputStream.use { rawIn ->
                    FileOutputStream(partFile).use { out ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = rawIn.read(buffer)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            if (now - lastUiUpdateMs >= 180L) {
                                lastUiUpdateMs = now
                                val pct = if (contentLength > 0) (downloaded.toFloat() / contentLength).coerceIn(0f, 1f) else -1f
                                emit(
                                    phase = KaliWizardPhase.DOWNLOADING,
                                    progress = pct,
                                    bytesDownloaded = downloaded,
                                    totalBytes = contentLength,
                                    statusMessage = if (contentLength > 0) {
                                        "Downloading ${formatBytes(downloaded)} / ${formatBytes(contentLength)}"
                                    } else {
                                        "Downloading ${formatBytes(downloaded)}..."
                                    }
                                )
                            }
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }

            val actualSha = digest.digest().toHex()
            val shortSha = "${actualSha.take(16)}…${actualSha.takeLast(8)}"

            // Step 3: Verify SHA-256
            emit(
                phase = KaliWizardPhase.VERIFYING,
                progress = 1f,
                bytesDownloaded = downloaded,
                totalBytes = if (contentLength > 0) contentLength else downloaded,
                verifiedSha256 = shortSha,
                statusMessage = "Verifying archive integrity (SHA-256)...",
                logLine = "[VERIFY] Downloaded ${formatBytes(downloaded)} • SHA-256=$shortSha"
            )

            if (expectedSha != null && !actualSha.equals(expectedSha, ignoreCase = true)) {
                partFile.delete()
                throw SecurityException("SHA-256 mismatch! Archive was deleted for safety. Retry download.")
            }
            emit(
                logLine = if (expectedSha != null) {
                    "[VERIFY] PASS — checksum matches official Kali SHA256SUMS"
                } else {
                    "[VERIFY] Computed local SHA-256 (mirror checksum list unavailable)"
                }
            )

            // Step 4: Extract .tar.xz safely into filesDir/kali_rootfs
            val count = extractTarArchive(
                inputProvider = { FileInputStream(partFile) },
                fileName = profile.fileName,
                onEntryProgress = { extracted, latestPath ->
                    emit(
                        phase = KaliWizardPhase.EXTRACTING,
                        progress = -1f,
                        extractedEntries = extracted,
                        statusMessage = "Extracting ($extracted entries): ${latestPath.takeLast(32)}",
                        logLine = if (extracted == 1 || extracted % 1500 == 0) "[TAR] $extracted entries extracted..." else null
                    )
                }
            )

            val installedInfo = KaliInstalledInfo(
                profileLabel = profile.label,
                fileName = profile.fileName,
                sha256Short = shortSha,
                extractedEntries = count,
                installedAtMs = System.currentTimeMillis()
            )
            writeMarker(installedInfo)
            partFile.delete()

            emit(
                phase = KaliWizardPhase.READY,
                progress = 1f,
                extractedEntries = count,
                verifiedSha256 = shortSha,
                installed = installedInfo,
                statusMessage = "Kali ${profile.label} extracted ($count entries). Temp archive cleaned.",
                logLine = "[DONE] Rootfs ready at ${rootfsDir.absolutePath} ($count entries)."
            )
            state
        } catch (e: CancellationException) {
            partFile.delete()
            throw e
        } catch (e: Exception) {
            partFile.delete()
            Log.e(TAG, "Kali wizard failed", e)
            val msg = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e::class.java.simpleName
            emit(
                phase = KaliWizardPhase.ERROR,
                progress = 0f,
                statusMessage = "Setup failed",
                errorMessage = msg,
                logLine = "[ERROR] $msg"
            )
            state
        }
    }

    suspend fun extractFromLocalUri(
        uri: Uri,
        onProgress: (KaliWizardState) -> Unit
    ): KaliWizardState = withContext(Dispatchers.IO) {
        val logBuffer = mutableListOf<String>()
        var state = KaliWizardState(
            phase = KaliWizardPhase.VERIFYING,
            freeStorageBytes = availableStorageBytes(),
            installed = readInstalledInfo()
        )

        fun emit(
            phase: KaliWizardPhase = state.phase,
            progress: Float = state.progress,
            extractedEntries: Int = state.extractedEntries,
            statusMessage: String = state.statusMessage,
            errorMessage: String? = state.errorMessage,
            verifiedSha256: String? = state.verifiedSha256,
            installed: KaliInstalledInfo? = state.installed,
            logLine: String? = null
        ) {
            if (!logLine.isNullOrBlank()) {
                logBuffer.add(logLine)
                if (logBuffer.size > 60) logBuffer.removeAt(0)
            }
            state = state.copy(
                phase = phase,
                progress = progress,
                extractedEntries = extractedEntries,
                freeStorageBytes = availableStorageBytes(),
                statusMessage = statusMessage,
                errorMessage = errorMessage,
                verifiedSha256 = verifiedSha256,
                installed = installed,
                logs = logBuffer.toList()
            )
            onProgress(state)
        }

        try {
            var fileName = uri.lastPathSegment?.substringAfterLast("/") ?: "kali-rootfs.tar.xz"
            appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && idx >= 0) {
                    fileName = cursor.getString(idx) ?: fileName
                }
            }

            emit(
                phase = KaliWizardPhase.VERIFYING,
                progress = -1f,
                statusMessage = "Hashing local archive $fileName...",
                logLine = "[LOCAL] Inspecting $fileName"
            )

            val md = MessageDigest.getInstance("SHA-256")
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val r = stream.read(buf)
                    if (r <= 0) break
                    md.update(buf, 0, r)
                }
            } ?: throw IllegalStateException("Could not open selected archive stream.")

            val shortSha = md.digest().toHex().let { "${it.take(16)}…${it.takeLast(8)}" }
            emit(
                verifiedSha256 = shortSha,
                logLine = "[VERIFY] Local SHA-256=$shortSha"
            )

            val count = extractTarArchive(
                inputProvider = {
                    appContext.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("Could not re-open archive for extraction.")
                },
                fileName = fileName,
                onEntryProgress = { extracted, latest ->
                    emit(
                        phase = KaliWizardPhase.EXTRACTING,
                        progress = -1f,
                        extractedEntries = extracted,
                        statusMessage = "Extracting ($extracted entries): ${latest.takeLast(32)}",
                        logLine = if (extracted == 1 || extracted % 1500 == 0) "[TAR] $extracted entries extracted..." else null
                    )
                }
            )

            val installedInfo = KaliInstalledInfo(
                profileLabel = "Local Archive",
                fileName = fileName,
                sha256Short = shortSha,
                extractedEntries = count,
                installedAtMs = System.currentTimeMillis()
            )
            writeMarker(installedInfo)

            emit(
                phase = KaliWizardPhase.READY,
                progress = 1f,
                extractedEntries = count,
                verifiedSha256 = shortSha,
                installed = installedInfo,
                statusMessage = "Extracted $fileName ($count entries).",
                logLine = "[DONE] Rootfs ready at ${rootfsDir.absolutePath}"
            )
            state
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Local archive extraction failed", e)
            val msg = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e::class.java.simpleName
            emit(
                phase = KaliWizardPhase.ERROR,
                progress = 0f,
                statusMessage = "Extraction failed",
                errorMessage = msg,
                logLine = "[ERROR] $msg"
            )
            state
        }
    }

    private suspend fun extractTarArchive(
        inputProvider: () -> InputStream,
        fileName: String,
        onEntryProgress: (Int, String) -> Unit
    ): Int {
        if (rootfsDir.exists()) rootfsDir.deleteRecursively()
        rootfsDir.mkdirs()
        val canonicalRoot = rootfsDir.canonicalPath

        val lower = fileName.lowercase(Locale.US)
        var extracted = 0
        var lastReportMs = 0L

        inputProvider().use { raw ->
            val buffered = BufferedInputStream(raw, 64 * 1024)
            val decompressed: InputStream = when {
                lower.endsWith(".xz") || lower.endsWith(".txz") -> XZCompressorInputStream(buffered, true)
                lower.endsWith(".gz") || lower.endsWith(".tgz") -> GzipCompressorInputStream(buffered)
                else -> buffered
            }
            TarArchiveInputStream(decompressed).use { tar ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val entry: TarArchiveEntry = tar.nextEntry ?: break
                    val cleanName = entry.name.removePrefix("./").trimStart('/')
                    if (cleanName.isEmpty()) continue

                    val dest = File(rootfsDir, cleanName)
                    val destCanonical = dest.canonicalPath
                    if (!destCanonical.startsWith(canonicalRoot + File.separator) && destCanonical != canonicalRoot) {
                        // Zip-slip path traversal guard
                        continue
                    }

                    when {
                        entry.isDirectory -> dest.mkdirs()
                        entry.isSymbolicLink -> {
                            dest.parentFile?.mkdirs()
                            if (dest.exists()) dest.delete()
                            try {
                                Os.symlink(entry.linkName, dest.absolutePath)
                            } catch (_: Exception) {
                                // Ignore unsupported symlink targets on non-POSIX backing stores
                            }
                        }
                        entry.isLink -> {
                            // Hardlink within rootfs
                            val targetClean = entry.linkName.removePrefix("./").trimStart('/')
                            val target = File(rootfsDir, targetClean)
                            if (target.canonicalPath.startsWith(canonicalRoot + File.separator) && target.exists()) {
                                dest.parentFile?.mkdirs()
                                if (dest.exists()) dest.delete()
                                try {
                                    Os.link(target.absolutePath, dest.absolutePath)
                                } catch (_: Exception) {
                                    target.copyTo(dest, overwrite = true)
                                }
                            }
                        }
                        entry.isFile -> {
                            dest.parentFile?.mkdirs()
                            FileOutputStream(dest).use { out ->
                                while (true) {
                                    val r = tar.read(buf)
                                    if (r <= 0) break
                                    out.write(buf, 0, r)
                                }
                            }
                            if ((entry.mode and 0x49) != 0) {
                                dest.setExecutable(true, false)
                            }
                            dest.setReadable(true, false)
                        }
                    }

                    extracted++
                    val now = System.currentTimeMillis()
                    if (extracted == 1 || now - lastReportMs >= 200L) {
                        lastReportMs = now
                        onEntryProgress(extracted, cleanName)
                    }
                }
            }
        }
        return extracted
    }

    private fun fetchExpectedSha256(targetFileName: String): String? {
        return try {
            val conn = openHttpsWithRedirects(KALI_SHA256SUMS_URL, connectTimeoutMs = 10_000, readTimeoutMs = 12_000)
            try {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                body.lineSequence()
                    .map { it.trim() }
                    .firstOrNull { it.endsWith(targetFileName) }
                    ?.substringBefore(" ")
                    ?.trim()
                    ?.takeIf { it.length == 64 }
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not fetch SHA256SUMS: ${e.message}")
            null
        }
    }

    private fun openHttpsWithRedirects(
        startUrl: String,
        connectTimeoutMs: Int = 20_000,
        readTimeoutMs: Int = 30_000
    ): HttpURLConnection {
        var current = startUrl
        repeat(MAX_REDIRECTS) {
            val url = URL(current)
            if (!url.protocol.equals("https", ignoreCase = true)) {
                throw SecurityException("Blocked non-HTTPS redirect: ${url.protocol}")
            }
            val conn = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Hydra.exe-Android")
            }
            conn.connect()
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect missing Location header (HTTP $code)")
                }
                current = URL(url, location).toString()
            } else if (code in 200..299) {
                return conn
            } else {
                conn.disconnect()
                throw IllegalStateException("HTTP $code from mirror (${url.host})")
            }
        }
        throw IllegalStateException("Too many redirects while downloading from Kali mirror.")
    }

    private fun writeMarker(info: KaliInstalledInfo) {
        val json = JSONObject().apply {
            put("profileLabel", info.profileLabel)
            put("fileName", info.fileName)
            put("sha256Short", info.sha256Short)
            put("extractedEntries", info.extractedEntries)
            put("installedAtMs", info.installedAtMs)
        }
        markerFile.writeText(json.toString())
    }

    private fun ByteArray.toHex(): String = joinToString("") { String.format(Locale.US, "%02x", it) }

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes < 0L) return "Unknown"
            val mb = bytes / (1024.0 * 1024.0)
            return if (mb >= 1024.0) {
                String.format(Locale.US, "%.2f GB", mb / 1024.0)
            } else {
                String.format(Locale.US, "%.1f MB", mb)
            }
        }
    }
}
