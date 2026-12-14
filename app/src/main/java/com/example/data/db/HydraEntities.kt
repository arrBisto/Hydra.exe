package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String, // "user", "assistant", "system"
    val senderName: String,
    val content: String,
    val thinkingTrace: String = "",
    val diffPreview: String = "",
    val modelTag: String = "Offline Sample",
    val tokenCount: Int = 0,
    val isSampleNotice: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val language: String,
    val branch: String = "main",
    val description: String,
    val lastCommitMsg: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "project_files")
data class ProjectFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val path: String,
    val content: String,
    val astSymbols: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_bots")
data class CustomBotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val handle: String,
    val role: String,
    val assignedModel: String,
    val voiceProfile: String,
    val skillsSummary: String,
    val ramBudgetMb: Int,
    val isEnabled: Boolean,
    val accentHex: Long
)

@Entity(tableName = "skills")
data class SkillEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String, // "Analysis", "Game Dev", "Crypto & Signing", "System & Web"
    val runtime: String,  // "LuaJIT Tier-1" or "Sandbox Script"
    val description: String,
    val ramFootprint: String,
    val isEnabled: Boolean
)

@Entity(tableName = "asset_items")
data class AssetItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String, // "Sprites", "3D_Models", "Shaders", "Music", "SFX", "Game_Logic"
    val format: String,
    val sizeLabel: String,
    val previewKey: String, // drawable key or "audio" or "code"
    val metadata: String,
    val indexedInRag: Boolean = true
)

@Entity(tableName = "brain_entries")
data class BrainEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bucket: String, // "Hippocampus", "LongTerm", "Scratchpad", "Gotchas"
    val title: String,
    val content: String,
    val tag: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "snapshots")
data class SnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val reason: String,
    val bootClean: Boolean,
    val filesCount: Int,
    val gotchasCount: Int,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "vault_entries")
data class VaultEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val handleName: String, // e.g., "OPENROUTER_KEY" -> {{SECRET:OPENROUTER_KEY}}
    val providerLabel: String,
    val maskedPreview: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "terminal_logs")
data class TerminalLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val command: String,
    val output: String,
    val exitCode: Int,
    val quarantined: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "waterfall_nodes")
data class WaterfallNodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val priorityOrder: Int,
    val modelName: String,
    val provider: String,
    val tierType: String, // "Offline", "Cloud"
    val status: String,   // "Active", "Standby", "Cooldown", "Needs Setup"
    val tokensUsed: Int
)
