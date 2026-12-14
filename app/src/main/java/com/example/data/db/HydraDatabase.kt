package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ChatMessageEntity::class,
        ProjectEntity::class,
        ProjectFileEntity::class,
        CustomBotEntity::class,
        SkillEntity::class,
        AssetItemEntity::class,
        BrainEntryEntity::class,
        SnapshotEntity::class,
        VaultEntryEntity::class,
        TerminalLogEntity::class,
        WaterfallNodeEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class HydraDatabase : RoomDatabase() {
    abstract fun hydraDao(): HydraDao

    companion object {
        @Volatile
        private var INSTANCE: HydraDatabase? = null

        fun getInstance(context: Context): HydraDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    HydraDatabase::class.java,
                    "hydra_core.db"
                ).fallbackToDestructiveMigration(true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
