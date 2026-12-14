package com.example.core

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

data class ScannedModel(
    val name: String,
    val uriString: String,
    val sizeBytes: Long,
    val category: String, // "Orchestrator", "Coding", "Vision", "Embeddings", "Voice", "Draft", "Model"
    val format: String,   // "GGUF", "BIN", "ONNX", "SAFETENSORS"
    val displayLabel: String = name,
    val parentFolder: String = ""
) {
    val sizeDisplay: String
        get() = formatByteSize(sizeBytes)

    val shortName: String
        get() = displayLabel.substringBeforeLast(".").take(18)
}

data class ScannedAvatar(
    val name: String,
    val uriString: String,
    val sizeBytes: Long,
    val format: String, // "GLB", "GLTF", "VRM"
    val displayLabel: String = name,
    val parentFolder: String = "",
    val treeUriString: String = ""
) {
    val sizeDisplay: String
        get() = formatByteSize(sizeBytes)
}

data class NativeLibStatus(
    val fileName: String,
    val role: String,
    val bundled: Boolean,
    val sizeBytes: Long
)

data class ModelScanResult(
    val models: List<ScannedModel>,
    val scannedFolders: Int,
    val folderLabel: String,
    val duplicatesCollapsed: Int = 0
)

data class AvatarScanResult(
    val avatars: List<ScannedAvatar>,
    val scannedFolders: Int,
    val folderLabel: String,
    val duplicatesCollapsed: Int = 0
)

private fun formatByteSize(sizeBytes: Long): String = when {
    sizeBytes >= 1024L * 1024L * 1024L ->
        String.format(Locale.US, "%.2f GB", sizeBytes / (1024f * 1024f * 1024f))
    sizeBytes >= 1024L * 1024L ->
        String.format(Locale.US, "%.1f MB", sizeBytes / (1024f * 1024f))
    sizeBytes >= 1024L ->
        String.format(Locale.US, "%.0f KB", sizeBytes / 1024f)
    else -> "$sizeBytes B"
}

class LocalModelScanner(private val context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveTreeUri(uri: Uri) {
        prefs.edit().putString(KEY_TREE_URI, uri.toString()).commit()
    }

    fun getSavedTreeUri(): Uri? = parseUriOrNull(prefs.getString(KEY_TREE_URI, null))

    fun saveAvatarTreeUri(uri: Uri) {
        prefs.edit().putString(KEY_AVATAR_TREE_URI, uri.toString()).commit()
    }

    fun getSavedAvatarTreeUri(): Uri? = parseUriOrNull(prefs.getString(KEY_AVATAR_TREE_URI, null))

    private fun parseUriOrNull(raw: String?): Uri? = if (raw.isNullOrBlank()) null else try {
        Uri.parse(raw)
    } catch (_: Exception) {
        null
    }

    fun saveScannedModels(models: List<ScannedModel>) {
        val arr = JSONArray()
        models.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("name", m.name)
                    put("uri", m.uriString)
                    put("size", m.sizeBytes)
                    put("category", m.category)
                    put("format", m.format)
                    put("label", m.displayLabel)
                    put("parent", m.parentFolder)
                }
            )
        }
        prefs.edit().putString(KEY_MODELS_JSON, arr.toString()).commit()
    }

    fun loadSavedModels(): List<ScannedModel> {
        val raw = prefs.getString(KEY_MODELS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val name = o.optString("name")
                    add(
                        ScannedModel(
                            name = name,
                            uriString = o.optString("uri"),
                            sizeBytes = o.optLong("size", 0L),
                            category = o.optString("category", "Model"),
                            format = o.optString("format", "GGUF"),
                            displayLabel = o.optString("label", name).ifBlank { name },
                            parentFolder = o.optString("parent", "")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveScannedAvatars(avatars: List<ScannedAvatar>) {
        val arr = JSONArray()
        avatars.forEach { a ->
            arr.put(
                JSONObject().apply {
                    put("name", a.name)
                    put("uri", a.uriString)
                    put("size", a.sizeBytes)
                    put("format", a.format)
                    put("label", a.displayLabel)
                    put("parent", a.parentFolder)
                    put("tree", a.treeUriString)
                }
            )
        }
        prefs.edit().putString(KEY_AVATARS_JSON, arr.toString()).commit()
    }

    fun loadSavedAvatars(): List<ScannedAvatar> {
        val raw = prefs.getString(KEY_AVATARS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val name = o.optString("name")
                    add(
                        ScannedAvatar(
                            name = name,
                            uriString = o.optString("uri"),
                            sizeBytes = o.optLong("size", 0L),
                            format = o.optString("format", "GLB"),
                            displayLabel = o.optString("label", name).ifBlank { name },
                            parentFolder = o.optString("parent", ""),
                            treeUriString = o.optString("tree", "")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Canonicalizes Android SAF/FUSE doc IDs so case-insensitive folder aliases
     * (e.g. "Ai offline models/foo.gguf" vs "ai offline models/foo.gguf") collapse cleanly.
     */
    private fun canonicalDocKey(docId: String, name: String, sizeBytes: Long): String {
        val relPath = docId.substringAfter(":", docId)
            .replace('\\', '/')
            .trim('/')
            .lowercase(Locale.US)
        return "$relPath|$sizeBytes|${name.lowercase(Locale.US)}"
    }

    fun scanTree(treeUri: Uri): ModelScanResult {
        val results = mutableListOf<ScannedModel>()
        val seenKeys = HashSet<String>()
        val seenFolders = HashSet<String>()
        var duplicatesCollapsed = 0
        var foldersVisited = 0

        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.add(rootDocId to 0)
        seenFolders.add(rootDocId.lowercase(Locale.US))

        while (queue.isNotEmpty() && foldersVisited < MAX_FOLDERS && results.size < MAX_FILES) {
            val (docId, depth) = queue.removeFirst()
            foldersVisited++
            val parentLabel = docId.substringAfter(":", docId)
                .replace('\\', '/')
                .substringAfterLast('/')
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE
            )
            try {
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    while (cursor.moveToNext()) {
                        val childId = if (idIdx >= 0) cursor.getString(idIdx) ?: continue else continue
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: continue else continue
                        val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: "" else ""
                        val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            val folderKey = childId.lowercase(Locale.US)
                            if (depth < MAX_DEPTH && seenFolders.add(folderKey)) {
                                queue.add(childId to depth + 1)
                            }
                        } else {
                            val lower = name.lowercase(Locale.US)
                            val ext = when {
                                lower.endsWith(".gguf") -> "GGUF"
                                lower.endsWith(".bin") -> "BIN"
                                lower.endsWith(".onnx") -> "ONNX"
                                lower.endsWith(".safetensors") -> "SAFETENSORS"
                                else -> null
                            }
                            if (ext != null) {
                                val key = canonicalDocKey(childId, name, size)
                                if (!seenKeys.add(key)) {
                                    duplicatesCollapsed++
                                    continue
                                }
                                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                                results.add(
                                    ScannedModel(
                                        name = name,
                                        uriString = docUri.toString(),
                                        sizeBytes = size,
                                        category = classifyModel(lower),
                                        format = ext,
                                        displayLabel = name,
                                        parentFolder = parentLabel
                                    )
                                )
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Skip unreadable folders safely
            }
        }

        // Disambiguate duplicate filenames located in different subfolders
        val nameCounts = results.groupingBy { it.name.lowercase(Locale.US) }.eachCount()
        val disambiguated = results.map { item ->
            if ((nameCounts[item.name.lowercase(Locale.US)] ?: 0) > 1 && item.parentFolder.isNotBlank()) {
                item.copy(displayLabel = "${item.parentFolder}/${item.name}")
            } else {
                item
            }
        }.sortedWith(compareBy({ it.category }, { it.displayLabel.lowercase(Locale.US) }))

        saveScannedModels(disambiguated)
        val label = rootDocId.substringAfter(":").ifBlank { treeUri.lastPathSegment ?: "Linked Folder" }
        return ModelScanResult(disambiguated, foldersVisited, label, duplicatesCollapsed)
    }

    /**
     * Scans a user-chosen SAF directory tree for 3D avatar rigs (.glb, .gltf, .vrm),
     * deduplicating case-insensitive FUSE aliases and disambiguating duplicate names.
     */
    fun scanAvatarTree(treeUri: Uri): AvatarScanResult {
        val results = mutableListOf<ScannedAvatar>()
        val seenKeys = HashSet<String>()
        val seenFolders = HashSet<String>()
        var duplicatesCollapsed = 0
        var foldersVisited = 0

        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.add(rootDocId to 0)
        seenFolders.add(rootDocId.lowercase(Locale.US))

        while (queue.isNotEmpty() && foldersVisited < MAX_FOLDERS && results.size < MAX_FILES) {
            val (docId, depth) = queue.removeFirst()
            foldersVisited++
            val parentLabel = docId.substringAfter(":", docId)
                .replace('\\', '/')
                .substringAfterLast('/')
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE
            )
            try {
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    while (cursor.moveToNext()) {
                        val childId = if (idIdx >= 0) cursor.getString(idIdx) ?: continue else continue
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: continue else continue
                        val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: "" else ""
                        val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            val folderKey = childId.lowercase(Locale.US)
                            if (depth < MAX_DEPTH && seenFolders.add(folderKey)) {
                                queue.add(childId to depth + 1)
                            }
                        } else {
                            val lower = name.lowercase(Locale.US)
                            val ext = when {
                                lower.endsWith(".vrm") -> "VRM"
                                lower.endsWith(".glb") -> "GLB"
                                lower.endsWith(".gltf") -> "GLTF"
                                else -> null
                            }
                            if (ext != null) {
                                val key = canonicalDocKey(childId, name, size)
                                if (!seenKeys.add(key)) {
                                    duplicatesCollapsed++
                                    continue
                                }
                                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                                results.add(
                                    ScannedAvatar(
                                        name = name,
                                        uriString = docUri.toString(),
                                        sizeBytes = size,
                                        format = ext,
                                        displayLabel = name,
                                        parentFolder = parentLabel,
                                        treeUriString = treeUri.toString()
                                    )
                                )
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Skip unreadable folders safely
            }
        }

        val nameCounts = results.groupingBy { it.name.lowercase(Locale.US) }.eachCount()
        val disambiguated = results.map { item ->
            if ((nameCounts[item.name.lowercase(Locale.US)] ?: 0) > 1 && item.parentFolder.isNotBlank()) {
                item.copy(displayLabel = "${item.parentFolder}/${item.name}")
            } else {
                item
            }
        }.sortedWith(compareBy({ it.format }, { it.displayLabel.lowercase(Locale.US) }))

        saveScannedAvatars(disambiguated)
        val label = rootDocId.substringAfter(":").ifBlank { treeUri.lastPathSegment ?: "3D Models Folder" }
        return AvatarScanResult(disambiguated, foldersVisited, label, duplicatesCollapsed)
    }

    fun inspectNativeLibraries(): List<NativeLibStatus> {
        val rawDir = context.applicationInfo?.nativeLibraryDir
        val libDir = if (!rawDir.isNullOrBlank()) File(rawDir) else null
        val targets = listOf(
            "liblilith_brain.so" to "Standalone C++20 Lilith/Hydra Brain daemon",
            "libproot.so" to "Userspace proot launcher (Kali rootfs)",
            "libtalloc.so" to "Memory allocator required by proot",
            "libhydra_bridge.so" to "Rust async/FFI bridge layer",
            "libbrain_core.so" to "C++20 cognitive & inference core",
            "libllama.so" to "llama.cpp ARM64 runtime"
        )
        return targets.map { (fileName, role) ->
            val f = libDir?.let { File(it, fileName) }
            val exists = f != null && f.exists() && f.isFile
            NativeLibStatus(
                fileName = fileName,
                role = role,
                bundled = exists,
                sizeBytes = if (exists && f != null) f.length() else 0L
            )
        }
    }

    fun nativeLibraryDirPath(): String = context.applicationInfo?.nativeLibraryDir.orEmpty()

    private fun classifyModel(lowerName: String): String = when {
        "mmproj" in lowerName || "gemma" in lowerName || "llava" in lowerName || "vision" in lowerName -> "Vision"
        "coder" in lowerName || "deepseek" in lowerName || "starcoder" in lowerName -> "Coding"
        "embed" in lowerName || "minilm" in lowerName || "bge" in lowerName -> "Embeddings"
        "kokoro" in lowerName || "whisper" in lowerName || "silero" in lowerName ||
            lowerName.startsWith("af_") || lowerName.startsWith("am_") || lowerName.startsWith("bf_") ||
            lowerName.endsWith(".onnx") -> "Voice"
        "0.5b" in lowerName || "draft" in lowerName -> "Draft"
        "dolphin" in lowerName || "3b" in lowerName || "4b" in lowerName || "qwen" in lowerName -> "Orchestrator"
        else -> "Model"
    }

    companion object {
        private const val PREFS_NAME = "hydra_model_catalog"
        private const val KEY_TREE_URI = "saved_tree_uri"
        private const val KEY_MODELS_JSON = "saved_models_json"
        private const val KEY_AVATAR_TREE_URI = "saved_avatar_tree_uri"
        private const val KEY_AVATARS_JSON = "saved_avatars_json"
        private const val MAX_DEPTH = 4
        private const val MAX_FOLDERS = 80
        private const val MAX_FILES = 250
    }
}
