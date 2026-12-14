package com.example.core

import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.ln

data class ReaDossier(
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val hashTruncated: Boolean,
    val detectedFormat: String,
    val architectureDetail: String,
    val entropyBitsPerByte: Double,
    val stringsSample: List<String>,
    val limitations: List<String>,
    val inspectedAtMs: Long = System.currentTimeMillis()
) {
    val sizeDisplay: String
        get() = when {
            sizeBytes >= 1024L * 1024L -> String.format(Locale.US, "%.2f MB", sizeBytes / (1024.0 * 1024.0))
            sizeBytes >= 1024L -> String.format(Locale.US, "%.1f KB", sizeBytes / 1024.0)
            else -> "$sizeBytes B"
        }

    val sha256Short: String
        get() = if (sha256.length >= 24) "${sha256.take(16)}…${sha256.takeLast(8)}" else sha256

    val entropyLabel: String
        get() = when {
            entropyBitsPerByte >= 7.2 -> "High (likely compressed/encrypted)"
            entropyBitsPerByte >= 5.5 -> "Moderate (mixed code/data)"
            else -> "Low (structured/text/sparse)"
        }

    fun formatDossier(): String = buildString {
        appendLine("REA EVIDENCE DOSSIER")
        appendLine("File: $fileName ($sizeDisplay / $sizeBytes bytes)")
        appendLine("SHA-256${if (hashTruncated) " (first 128 MB)" else ""}: $sha256")
        appendLine("Format: $detectedFormat")
        if (architectureDetail.isNotBlank()) {
            appendLine("Header Details: $architectureDetail")
        }
        appendLine(
            "Entropy (first 64 KB): ${String.format(Locale.US, "%.2f", entropyBitsPerByte)} bits/byte — $entropyLabel"
        )
        appendLine()
        appendLine("Observed Strings Sample (${stringsSample.size}):")
        if (stringsSample.isEmpty()) {
            appendLine("  (none extracted)")
        } else {
            stringsSample.forEach { appendLine("  - $it") }
        }
        appendLine()
        appendLine("Stated Limitations:")
        limitations.forEach { appendLine("  - $it") }
    }.trim()
}

/**
 * Pure-Kotlin, read-only static file & binary triage inspector modeled after REA's
 * evidence-first workflow (format magic bytes, ELF header parsing, SHA-256, entropy,
 * printable ASCII string sampling, and explicit limitations). Never executes target files.
 */
object ReaBinaryInspector {
    private const val SAMPLE_CAPTURE_BYTES = 256 * 1024
    private const val ENTROPY_SAMPLE_BYTES = 64 * 1024
    private const val MAX_HASH_BYTES = 128L * 1024L * 1024L
    private const val MAX_STRINGS = 24
    private const val MIN_STRING_LEN = 5
    private const val MAX_STRING_LEN = 96

    fun inspectFile(file: File): ReaDossier {
        file.inputStream().use { stream ->
            return inspectStream(
                fileName = file.name,
                declaredSize = file.length(),
                inputStream = stream
            )
        }
    }

    fun inspectStream(fileName: String, declaredSize: Long, inputStream: InputStream): ReaDossier {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(16 * 1024)
        val headerCapture = ByteArray(SAMPLE_CAPTURE_BYTES)
        var captured = 0
        var totalRead = 0L
        var hashTruncated = false

        while (true) {
            val read = inputStream.read(buf)
            if (read <= 0) break

            if (captured < SAMPLE_CAPTURE_BYTES) {
                val copyLen = minOf(read, SAMPLE_CAPTURE_BYTES - captured)
                System.arraycopy(buf, 0, headerCapture, captured, copyLen)
                captured += copyLen
            }

            if (totalRead < MAX_HASH_BYTES) {
                val remaining = (MAX_HASH_BYTES - totalRead).coerceAtMost(read.toLong()).toInt()
                md.update(buf, 0, remaining)
                if (remaining < read) hashTruncated = true
            } else {
                hashTruncated = true
            }

            totalRead += read
            if (hashTruncated && captured >= SAMPLE_CAPTURE_BYTES) {
                break
            }
        }

        val sample = if (captured == headerCapture.size) headerCapture else headerCapture.copyOf(captured)
        val sha256 = md.digest().joinToString("") { String.format(Locale.US, "%02x", it) }
        val finalSize = if (declaredSize > 0L) declaredSize else totalRead
        val (format, detail) = detectFormatAndHeader(fileName, sample)
        val entropy = computeShannonEntropy(sample, minOf(sample.size, ENTROPY_SAMPLE_BYTES))
        val strings = extractHighSignalStrings(sample)

        val limitations = mutableListOf(
            "Static header, hash, entropy, and first-256 KB string triage only (no dynamic execution).",
            "No Ghidra/radare2/jadx decompiler is currently attached inside the Android sandbox."
        )
        if (hashTruncated) {
            limitations.add("File exceeded 128 MB cap; SHA-256 covers the first 128 MB only.")
        }
        if (finalSize > SAMPLE_CAPTURE_BYTES) {
            limitations.add("Strings and entropy reflect only the first 256 KB / 64 KB of the file.")
        }
        if (entropy >= 7.2) {
            limitations.add("High entropy indicates compressed, archive-wrapped, or encrypted payload bytes.")
        }

        return ReaDossier(
            fileName = fileName,
            sizeBytes = finalSize,
            sha256 = sha256,
            hashTruncated = hashTruncated,
            detectedFormat = format,
            architectureDetail = detail,
            entropyBitsPerByte = entropy,
            stringsSample = strings,
            limitations = limitations
        )
    }

    private fun detectFormatAndHeader(fileName: String, bytes: ByteArray): Pair<String, String> {
        if (bytes.isEmpty()) return "Empty file" to ""
        val lower = fileName.lowercase(Locale.US)

        // ELF: 7F 45 4C 46
        if (bytes.size >= 4 && bytes[0] == 0x7F.toByte() && bytes[1] == 0x45.toByte() &&
            bytes[2] == 0x4C.toByte() && bytes[3] == 0x46.toByte()
        ) {
            return "ELF Binary / Shared Library" to parseElfHeader(bytes)
        }

        // ZIP / APK / JAR / AAB: 50 4B 03 04 (or empty 05 06 / spanned 07 08)
        if (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() &&
            ((bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()) ||
                (bytes[2] == 0x05.toByte() && bytes[3] == 0x06.toByte()) ||
                (bytes[2] == 0x07.toByte() && bytes[3] == 0x08.toByte()))
        ) {
            val label = when {
                lower.endsWith(".apk") -> "Android APK (ZIP Container)"
                lower.endsWith(".aab") -> "Android App Bundle (ZIP)"
                lower.endsWith(".jar") -> "Java Archive (JAR)"
                lower.endsWith(".aar") -> "Android Archive (AAR)"
                else -> "ZIP Archive"
            }
            val firstEntry = parseFirstZipEntryName(bytes)
            val detail = if (firstEntry != null) "First entry: $firstEntry" else "ZIP local header detected"
            return label to detail
        }

        // Android DEX: "dex\n"
        if (bytes.size >= 8 && bytes[0] == 'd'.code.toByte() && bytes[1] == 'e'.code.toByte() &&
            bytes[2] == 'x'.code.toByte() && bytes[3] == '\n'.code.toByte()
        ) {
            val ver = String(bytes.copyOfRange(4, 7), Charsets.US_ASCII)
            return "Android DEX Bytecode" to "DEX version $ver"
        }

        // PE / Windows EXE / DLL: "MZ"
        if (bytes.size >= 2 && bytes[0] == 'M'.code.toByte() && bytes[1] == 'Z'.code.toByte()) {
            return "PE Executable / DLL (DOS MZ)" to parsePeHeader(bytes)
        }

        // Mach-O 32/64 LE/BE
        if (bytes.size >= 4) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            val b2 = bytes[2].toInt() and 0xFF
            val b3 = bytes[3].toInt() and 0xFF
            val magicBe = (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
            when (magicBe) {
                0xFEEDFACF.toInt() -> return "Mach-O 64-bit (BE)" to "macOS/iOS executable"
                0xCFFAEDFE.toInt() -> return "Mach-O 64-bit (LE)" to "macOS/iOS executable"
                0xFEEDFACE.toInt() -> return "Mach-O 32-bit (BE)" to "macOS/iOS executable"
                0xCEFAEDFE.toInt() -> return "Mach-O 32-bit (LE)" to "macOS/iOS executable"
                0xCAFEBABE.toInt() -> return "Fat Mach-O / Java Class" to "Magic 0xCAFEBABE"
            }
        }

        // GLB (glTF 2.0 Binary): "glTF"
        if (bytes.size >= 12 && bytes[0] == 'g'.code.toByte() && bytes[1] == 'l'.code.toByte() &&
            bytes[2] == 'T'.code.toByte() && bytes[3] == 'F'.code.toByte()
        ) {
            val ver = readU32Le(bytes, 4)
            val totalLen = readU32Le(bytes, 8)
            return "glTF 2.0 Binary (.glb)" to "Version $ver, container length $totalLen bytes"
        }

        // PNG
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        ) {
            return "PNG Image" to "Signature valid"
        }

        // PDF
        if (bytes.size >= 5 && String(bytes.copyOfRange(0, 5), Charsets.US_ASCII) == "%PDF-") {
            val ver = String(bytes.copyOfRange(0, minOf(8, bytes.size)), Charsets.US_ASCII)
            return "PDF Document" to ver
        }

        // XZ: FD 37 7A 58 5A 00
        if (bytes.size >= 6 &&
            bytes[0] == 0xFD.toByte() && bytes[1] == 0x37.toByte() && bytes[2] == 0x7A.toByte() &&
            bytes[3] == 0x58.toByte() && bytes[4] == 0x5A.toByte() && bytes[5] == 0x00.toByte()
        ) {
            return "XZ Compressed Stream" to "Likely .tar.xz archive"
        }

        // GZIP: 1F 8B
        if (bytes.size >= 2 && bytes[0] == 0x1F.toByte() && bytes[1] == 0x8B.toByte()) {
            return "GZIP Compressed Stream" to "Likely .gz or .tar.gz"
        }

        // SQLite 3
        if (bytes.size >= 16 && String(bytes.copyOfRange(0, 15), Charsets.US_ASCII) == "SQLite format 3") {
            return "SQLite 3 Database" to "Standard header match"
        }

        // Check if mostly printable UTF-8 text
        val checkLen = minOf(bytes.size, 4096)
        var nonPrintable = 0
        for (i in 0 until checkLen) {
            val v = bytes[i].toInt() and 0xFF
            val ok = v == 9 || v == 10 || v == 13 || v in 32..126 || v >= 128
            if (!ok) nonPrintable++
        }
        return if (nonPrintable <= checkLen / 50) {
            val kind = when {
                lower.endsWith(".js") || lower.endsWith(".mjs") -> "JavaScript Source"
                lower.endsWith(".py") -> "Python / bpy Script"
                lower.endsWith(".kt") -> "Kotlin Source"
                lower.endsWith(".rs") -> "Rust Source"
                lower.endsWith(".gd") -> "Godot GDScript"
                lower.endsWith(".gdshader") || lower.endsWith(".glsl") -> "Shader Source"
                lower.endsWith(".json") -> "JSON Document"
                lower.endsWith(".xml") -> "XML Document"
                else -> "UTF-8 / ASCII Text"
            }
            kind to "Mostly printable text (${checkLen - nonPrintable}/$checkLen bytes)"
        } else {
            "Unknown Binary Format" to "No common magic header matched"
        }
    }

    private fun parseElfHeader(bytes: ByteArray): String {
        if (bytes.size < 20) return "Truncated ELF header"
        val elfClass = when (bytes[4].toInt()) {
            1 -> "32-bit"
            2 -> "64-bit"
            else -> "unknown-class"
        }
        val isLe = bytes[5].toInt() == 1
        val endian = if (isLe) "LE" else if (bytes[5].toInt() == 2) "BE" else "unknown-endian"
        val eTypeRaw = if (isLe) readU16Le(bytes, 16) else readU16Be(bytes, 16)
        val eType = when (eTypeRaw) {
            1 -> "REL"
            2 -> "EXEC"
            3 -> "DYN/SO"
            4 -> "CORE"
            else -> "type=$eTypeRaw"
        }
        val eMachineRaw = if (isLe) readU16Le(bytes, 18) else readU16Be(bytes, 18)
        val arch = when (eMachineRaw) {
            0x03 -> "x86"
            0x28 -> "ARM (armeabi-v7a)"
            0x3E -> "x86_64"
            0xB7 -> "ARM64 (aarch64)"
            0xF3 -> "RISC-V"
            else -> "machine=0x${eMachineRaw.toString(16)}"
        }
        return "$elfClass $endian • $eType • $arch"
    }

    private fun parsePeHeader(bytes: ByteArray): String {
        if (bytes.size < 0x40) return "MZ header (<64B)"
        val peOffset = readU32Le(bytes, 0x3C).toInt()
        if (peOffset < 0 || peOffset + 6 > bytes.size) return "MZ header (PE offset outside sample)"
        if (bytes[peOffset] != 'P'.code.toByte() || bytes[peOffset + 1] != 'E'.code.toByte()) {
            return "MZ stub (no PE signature at 0x${peOffset.toString(16)})"
        }
        val machine = readU16Le(bytes, peOffset + 4)
        val arch = when (machine) {
            0x014C -> "x86 (i386)"
            0x8664 -> "x86_64 (AMD64)"
            0xAA64 -> "ARM64"
            else -> "machine=0x${machine.toString(16)}"
        }
        return "PE32/PE32+ • $arch"
    }

    private fun parseFirstZipEntryName(bytes: ByteArray): String? {
        if (bytes.size < 30) return null
        val nameLen = readU16Le(bytes, 26)
        if (nameLen <= 0 || nameLen > 128 || 30 + nameLen > bytes.size) return null
        val raw = String(bytes.copyOfRange(30, 30 + nameLen), Charsets.UTF_8)
        return raw.replace(Regex("[^\\x20-\\x7E]"), "").takeIf { it.isNotBlank() }
    }

    private fun computeShannonEntropy(bytes: ByteArray, length: Int): Double {
        if (length <= 0) return 0.0
        val counts = IntArray(256)
        for (i in 0 until length) {
            counts[bytes[i].toInt() and 0xFF]++
        }
        var entropy = 0.0
        val total = length.toDouble()
        for (count in counts) {
            if (count > 0) {
                val p = count / total
                entropy -= p * (ln(p) / ln(2.0))
            }
        }
        return entropy.coerceIn(0.0, 8.0)
    }

    private fun extractHighSignalStrings(bytes: ByteArray): List<String> {
        val all = LinkedHashSet<String>()
        val sb = StringBuilder()
        for (b in bytes) {
            val c = b.toInt() and 0xFF
            if (c in 32..126) {
                if (sb.length < MAX_STRING_LEN) sb.append(c.toChar())
            } else {
                if (sb.length >= MIN_STRING_LEN) {
                    val s = sb.toString().trim()
                    if (s.length >= MIN_STRING_LEN) all.add(s)
                }
                sb.setLength(0)
            }
            if (all.size >= 400) break
        }
        if (sb.length >= MIN_STRING_LEN && all.size < 400) {
            val s = sb.toString().trim()
            if (s.length >= MIN_STRING_LEN) all.add(s)
        }

        val interestingTokens = listOf(
            "http://", "https://", ".so", ".dex", ".xml", "Android", "classes",
            "META-INF", "/system/", "/lib/", "blender", "bpy", "godot", "glsl",
            "lib", "function", "class ", "export", "import", "GLTF", "manifest"
        )
        val prioritized = all.filter { str ->
            interestingTokens.any { token -> str.contains(token, ignoreCase = true) }
        }
        val combined = LinkedHashSet<String>()
        prioritized.take(MAX_STRINGS).forEach { combined.add(it) }
        if (combined.size < MAX_STRINGS) {
            all.forEach {
                if (combined.size >= MAX_STRINGS) return@forEach
                if (it.any { ch -> ch.isLetter() }) combined.add(it)
            }
        }
        return combined.toList()
    }

    private fun readU16Le(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)

    private fun readU16Be(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    private fun readU32Le(b: ByteArray, off: Int): Long =
        ((b[off].toLong() and 0xFF) or
            ((b[off + 1].toLong() and 0xFF) shl 8) or
            ((b[off + 2].toLong() and 0xFF) shl 16) or
            ((b[off + 3].toLong() and 0xFF) shl 24))
}
