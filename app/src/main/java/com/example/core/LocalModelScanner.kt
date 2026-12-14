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
    val format: String    // "GGUF", "BIN", "ONNX", "SAFETENSORS"
) {
    val sizeDisplay: String
        get() = when {
            sizeBytes >= 1024L * 1024L * 1024L ->
                String.format(Locale.US, "%.2f GB", sizeBytes / (1024f * 1024f * 1024f))
            sizeBytes >= 1024L * 1024L ->
                String.format(Locale.US, "%.1f MB", sizeBytes / (1024f * 1024f))
            sizeBytes >= 1024L ->
                String.format(Locale.US, "%.0f KB", sizeBytes / 1024f)
            else -> "$sizeBytes B"
        }

    val shortName: String
        get() = name.substringBeforeLast(".").take(16)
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
    val folderLabel: String
)

class LocalModelScanner(private val context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveTreeUri(uri: Uri) {
        prefs.edit().putString(KEY_TREE_URI, uri.toString()).commit()
    }

    fun getSavedTreeUri(): Uri? {
        val raw = prefs.getString(KEY_TREE_URI, null) ?: return null
        return try {
            Uri.parse(raw)
        } catch (_: Exception) {
            null
        }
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
                    add(
                        ScannedModel(
                            name = o.optString("name"),
                            uriString = o.optString("uri"),
                            sizeBytes = o.optLong("size", 0L),
                            category = o.optString("category", "Model"),
                            format = o.optString("format", "GGUF")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun scanTree(treeUri: Uri): ModelScanResult {
        val results = mutableListOf<ScannedModel>()
        var foldersVisited = 0

        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.add(rootDocId to 0)

        while (queue.isNotEmpty() && foldersVisited < MAX_FOLDERS && results.size < MAX_FILES) {
            val (docId, depth) = queue.removeFirst()
            foldersVisited++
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
                            if (depth < MAX_DEPTH) queue.add(childId to depth + 1)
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
                                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                                results.add(
                                    ScannedModel(
                                        name = name,
                                        uriString = docUri.toString(),
                                        sizeBytes = size,
                                        category = classifyModel(lower),
                                        format = ext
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

        val sorted = results.sortedWith(compareBy({ it.category }, { it.name.lowercase(Locale.US) }))
        saveScannedModels(sorted)
        val label = rootDocId.substringAfter(":").ifBlank { treeUri.lastPathSegment ?: "Linked Folder" }
        return ModelScanResult(sorted, foldersVisited, label)
    }

    fun inspectNativeLibraries(): List<NativeLibStatus> {
        val libDir = File(context.applicationInfo.nativeLibraryDir)
        val targets = listOf(
            "libproot.so" to "Userspace proot launcher (Kali rootfs)",
            "libtalloc.so" to "Memory allocator required by proot",
            "libhydra_bridge.so" to "Rust async/FFI bridge layer",
            "libbrain_core.so" to "C++20 cognitive & inference core",
            "libllama.so" to "llama.cpp ARM64 runtime"
        )
        return targets.map { (fileName, role) ->
            val f = File(libDir, fileName)
            NativeLibStatus(
                fileName = fileName,
                role = role,
                bundled = f.exists() && f.isFile,
                sizeBytes = if (f.exists()) f.length() else 0L
            )
        }
    }

    fun nativeLibraryDirPath(): String = context.applicationInfo.nativeLibraryDir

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
        private const val MAX_DEPTH = 3
        private const val MAX_FOLDERS = 64
        private const val MAX_FILES = 250
    }
}
