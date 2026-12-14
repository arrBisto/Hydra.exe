package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface HydraDao {
    // Chat
    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC, id ASC")
    fun observeMessages(): Flow<List<ChatMessageEntity>>

    @Insert
    suspend fun insertMessage(msg: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages")
    suspend fun clearMessages()

    // Projects & Files
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Insert
    suspend fun insertProject(project: ProjectEntity): Long

    @Query("SELECT * FROM project_files WHERE projectId = :projectId ORDER BY path ASC")
    fun observeFilesForProject(projectId: Long): Flow<List<ProjectFileEntity>>

    @Query("SELECT * FROM project_files WHERE projectId = :projectId")
    suspend fun getFilesForProjectOnce(projectId: Long): List<ProjectFileEntity>

    @Query("SELECT COUNT(*) FROM project_files")
    suspend fun countAllFiles(): Int

    @Insert
    suspend fun insertFile(file: ProjectFileEntity): Long

    @Update
    suspend fun updateFile(file: ProjectFileEntity)

    @Update
    suspend fun updateProject(project: ProjectEntity)

    // Custom Bots
    @Query("SELECT * FROM custom_bots ORDER BY id ASC")
    fun observeBots(): Flow<List<CustomBotEntity>>

    @Insert
    suspend fun insertBot(bot: CustomBotEntity): Long

    @Update
    suspend fun updateBot(bot: CustomBotEntity)

    @Query("DELETE FROM custom_bots WHERE id = :id")
    suspend fun deleteBot(id: Long)

    // Skills
    @Query("SELECT * FROM skills ORDER BY category ASC, name ASC")
    fun observeSkills(): Flow<List<SkillEntity>>

    @Query("SELECT name FROM skills")
    suspend fun getAllSkillNamesOnce(): List<String>

    @Insert
    suspend fun insertSkills(skills: List<SkillEntity>)

    @Update
    suspend fun updateSkill(skill: SkillEntity)

    // Asset Library
    @Query("SELECT * FROM asset_items ORDER BY category ASC, name ASC")
    fun observeAssets(): Flow<List<AssetItemEntity>>

    @Insert
    suspend fun insertAssets(assets: List<AssetItemEntity>)

    @Insert
    suspend fun insertAsset(asset: AssetItemEntity): Long

    // Brain Entries
    @Query("SELECT * FROM brain_entries ORDER BY updatedAt DESC")
    fun observeBrainEntries(): Flow<List<BrainEntryEntity>>

    @Query("SELECT COUNT(*) FROM brain_entries WHERE bucket = 'Gotchas'")
    suspend fun countGotchas(): Int

    @Query("SELECT * FROM brain_entries")
    suspend fun getAllBrainEntriesOnce(): List<BrainEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBrainEntry(entry: BrainEntryEntity): Long

    @Query("DELETE FROM brain_entries WHERE id = :id")
    suspend fun deleteBrainEntry(id: Long)

    // Snapshots
    @Query("SELECT * FROM snapshots ORDER BY createdAt DESC")
    fun observeSnapshots(): Flow<List<SnapshotEntity>>

    @Insert
    suspend fun insertSnapshot(snapshot: SnapshotEntity): Long

    // Vault Metadata
    @Query("SELECT * FROM vault_entries ORDER BY createdAt DESC")
    fun observeVaultEntries(): Flow<List<VaultEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVaultEntry(entry: VaultEntryEntity): Long

    @Query("DELETE FROM vault_entries WHERE handleName = :handleName")
    suspend fun deleteVaultEntry(handleName: String)

    // Terminal
    @Query("SELECT * FROM terminal_logs ORDER BY timestamp ASC, id ASC")
    fun observeTerminalLogs(): Flow<List<TerminalLogEntity>>

    @Insert
    suspend fun insertTerminalLog(log: TerminalLogEntity): Long

    @Query("DELETE FROM terminal_logs")
    suspend fun clearTerminalLogs()

    // Waterfall Nodes
    @Query("SELECT * FROM waterfall_nodes ORDER BY priorityOrder ASC")
    fun observeWaterfallNodes(): Flow<List<WaterfallNodeEntity>>

    @Insert
    suspend fun insertWaterfallNodes(nodes: List<WaterfallNodeEntity>)

    @Update
    suspend fun updateWaterfallNode(node: WaterfallNodeEntity)

    // Seeding Checks
    @Query("SELECT COUNT(*) FROM projects")
    suspend fun countProjects(): Int

    @Query("SELECT COUNT(*) FROM custom_bots")
    suspend fun countBots(): Int

    @Query("SELECT COUNT(*) FROM skills")
    suspend fun countSkills(): Int

    @Query("SELECT COUNT(*) FROM asset_items")
    suspend fun countAssets(): Int

    @Query("SELECT COUNT(*) FROM brain_entries")
    suspend fun countBrainEntries(): Int

    @Query("SELECT COUNT(*) FROM waterfall_nodes")
    suspend fun countWaterfallNodes(): Int
}
