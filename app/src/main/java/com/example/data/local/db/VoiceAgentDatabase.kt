package com.example.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        ModelDownloadEntity::class,
        CommandHistoryEntity::class,
        ActionLogEntity::class,
        ScheduledTaskEntity::class,
        SavedRoutineEntity::class,
        VoiceShortcutEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class VoiceAgentDatabase : RoomDatabase() {
    abstract fun modelDownloadDao(): ModelDownloadDao
    abstract fun agentDao(): AgentDao
}
