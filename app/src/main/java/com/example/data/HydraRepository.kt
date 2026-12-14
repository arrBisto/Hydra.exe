package com.example.data

import com.example.data.db.AssetItemEntity
import com.example.data.db.BrainEntryEntity
import com.example.data.db.ChatMessageEntity
import com.example.data.db.CustomBotEntity
import com.example.data.db.HydraDao
import com.example.data.db.HydraSeedData
import com.example.data.db.ProjectEntity
import com.example.data.db.ProjectFileEntity
import com.example.data.db.SkillEntity
import com.example.data.db.SnapshotEntity
import com.example.data.db.TerminalLogEntity
import com.example.data.db.VaultEntryEntity
import com.example.data.db.WaterfallNodeEntity
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

class HydraRepository(private val dao: HydraDao) {
    val messages: Flow<List<ChatMessageEntity>> = dao.observeMessages()
    val projects: Flow<List<ProjectEntity>> = dao.observeProjects()
    val bots: Flow<List<CustomBotEntity>> = dao.observeBots()
    val skills: Flow<List<SkillEntity>> = dao.observeSkills()
    val assets: Flow<List<AssetItemEntity>> = dao.observeAssets()
    val brainEntries: Flow<List<BrainEntryEntity>> = dao.observeBrainEntries()
    val snapshots: Flow<List<SnapshotEntity>> = dao.observeSnapshots()
    val vaultEntries: Flow<List<VaultEntryEntity>> = dao.observeVaultEntries()
    val terminalLogs: Flow<List<TerminalLogEntity>> = dao.observeTerminalLogs()
    val waterfallNodes: Flow<List<WaterfallNodeEntity>> = dao.observeWaterfallNodes()

    suspend fun initializeDefaults() {
        HydraSeedData.seedIfEmpty(dao)
    }

    suspend fun diagnosticCounts(): Triple<Int, Int, Int> {
        return Triple(dao.countProjects(), dao.countSkills(), dao.countGotchas())
    }

    suspend fun addMessage(msg: ChatMessageEntity) = dao.insertMessage(msg)
    suspend fun clearChat() = dao.clearMessages()

    fun filesForProject(projectId: Long): Flow<List<ProjectFileEntity>> =
        dao.observeFilesForProject(projectId)

    suspend fun getFilesForProjectOnce(projectId: Long): List<ProjectFileEntity> =
        dao.getFilesForProjectOnce(projectId)

    suspend fun createProject(name: String, language: String, description: String): Long {
        val projectId = dao.insertProject(
            ProjectEntity(
                name = name.trim(),
                language = language.trim(),
                description = description.trim(),
                lastCommitMsg = "init: create workspace scaffold"
            )
        )
        dao.insertFile(
            ProjectFileEntity(
                projectId = projectId,
                path = "src/main.${if (language.contains("Kotlin", true)) "kt" else if (language.contains("Rust", true)) "rs" else "cpp"}",
                astSymbols = "main()",
                content = "// ${name.trim()} entrypoint\nfun main() {\n    println(\"Hydra workspace ready\")\n}\n"
            )
        )
        return projectId
    }

    suspend fun updateFile(file: ProjectFileEntity) = dao.updateFile(file)
    suspend fun updateProject(project: ProjectEntity) = dao.updateProject(project)

    suspend fun addFileToProject(projectId: Long, path: String, content: String) {
        dao.insertFile(
            ProjectFileEntity(
                projectId = projectId,
                path = path.trim(),
                astSymbols = "custom file",
                content = content
            )
        )
    }

    suspend fun addBot(bot: CustomBotEntity) = dao.insertBot(bot)
    suspend fun updateBot(bot: CustomBotEntity) = dao.updateBot(bot)
    suspend fun deleteBot(id: Long) = dao.deleteBot(id)

    suspend fun toggleSkill(skill: SkillEntity) =
        dao.updateSkill(skill.copy(isEnabled = !skill.isEnabled))

    suspend fun addAsset(asset: AssetItemEntity) = dao.insertAsset(asset)

    suspend fun addBrainEntry(bucket: String, title: String, content: String, tag: String) {
        dao.insertBrainEntry(
            BrainEntryEntity(
                bucket = bucket,
                title = title.trim(),
                content = content.trim(),
                tag = tag.trim()
            )
        )
    }

    suspend fun deleteBrainEntry(id: Long) = dao.deleteBrainEntry(id)

    suspend fun createSnapshot(label: String, reason: String, bootClean: Boolean = true) {
        val filesCount = dao.countAllFiles()
        val gotchasCount = dao.countGotchas()
        dao.insertSnapshot(
            SnapshotEntity(
                label = label,
                reason = reason,
                bootClean = bootClean,
                filesCount = filesCount,
                gotchasCount = gotchasCount
            )
        )
    }

    suspend fun recordVaultMetadata(handleName: String, provider: String, masked: String) {
        dao.insertVaultEntry(
            VaultEntryEntity(
                handleName = handleName,
                providerLabel = provider,
                maskedPreview = masked
            )
        )
    }

    suspend fun removeVaultMetadata(handleName: String) = dao.deleteVaultEntry(handleName)

    suspend fun addTerminalLog(command: String, output: String, exitCode: Int, quarantined: Boolean) {
        dao.insertTerminalLog(
            TerminalLogEntity(
                command = command,
                output = output,
                exitCode = exitCode,
                quarantined = quarantined
            )
        )
    }

    suspend fun clearTerminal() = dao.clearTerminalLogs()

    suspend fun updateWaterfallNode(node: WaterfallNodeEntity) = dao.updateWaterfallNode(node)

    suspend fun exportBrainpackJson(): String {
        val root = JSONObject()
        root.put("format", "hydra.brainpack.v1")
        root.put("exportedAt", System.currentTimeMillis())
        root.put("note", "Raw vault secrets are intentionally excluded.")
        val entriesArray = JSONArray()
        dao.getAllBrainEntriesOnce().forEach { entry ->
            val obj = JSONObject()
            obj.put("bucket", entry.bucket)
            obj.put("title", entry.title)
            obj.put("content", entry.content)
            obj.put("tag", entry.tag)
            entriesArray.put(obj)
        }
        root.put("brainEntries", entriesArray)
        return root.toString(2)
    }

    suspend fun importBrainpackJson(jsonText: String): Int {
        val root = JSONObject(jsonText)
        val entries = root.optJSONArray("brainEntries") ?: return 0
        var imported = 0
        for (i in 0 until entries.length()) {
            val obj = entries.getJSONObject(i)
            val bucket = obj.optString("bucket", "LongTerm")
            val title = obj.optString("title").trim()
            val content = obj.optString("content").trim()
            val tag = obj.optString("tag", "imported")
            if (title.isNotEmpty() && content.isNotEmpty()) {
                dao.insertBrainEntry(
                    BrainEntryEntity(
                        bucket = bucket,
                        title = title,
                        content = content,
                        tag = tag
                    )
                )
                imported++
            }
        }
        return imported
    }
}
