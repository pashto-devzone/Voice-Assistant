package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AgentDao {
    // Command history & favorites
    @Query("SELECT * FROM command_history ORDER BY timestampMs DESC LIMIT 100")
    fun observeHistory(): Flow<List<CommandHistoryEntity>>

    @Insert
    suspend fun insertHistory(item: CommandHistoryEntity): Long

    @Query("UPDATE command_history SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("DELETE FROM command_history WHERE id = :id")
    suspend fun deleteHistory(id: Long)

    @Query("DELETE FROM command_history")
    suspend fun clearHistory()

    // Accessibility action logs
    @Query("SELECT * FROM action_logs ORDER BY timestampMs DESC LIMIT 120")
    fun observeActionLogs(): Flow<List<ActionLogEntity>>

    @Insert
    suspend fun insertActionLog(log: ActionLogEntity)

    // Scheduled tasks
    @Query("SELECT * FROM scheduled_tasks ORDER BY id DESC")
    fun observeScheduledTasks(): Flow<List<ScheduledTaskEntity>>

    @Query("SELECT * FROM scheduled_tasks WHERE isEnabled = 1")
    suspend fun getEnabledScheduledTasks(): List<ScheduledTaskEntity>

    @Query("SELECT * FROM scheduled_tasks WHERE id = :id")
    suspend fun getScheduledTask(id: Long): ScheduledTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScheduledTask(task: ScheduledTaskEntity): Long

    @Query("UPDATE scheduled_tasks SET isEnabled = :enabled WHERE id = :id")
    suspend fun setTaskEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE scheduled_tasks SET lastRunMs = :runMs, lastStatus = :status WHERE id = :id")
    suspend fun updateTaskExecution(id: Long, runMs: Long, status: String)

    @Query("DELETE FROM scheduled_tasks WHERE id = :id")
    suspend fun deleteScheduledTask(id: Long)

    // Saved routines
    @Query("SELECT * FROM saved_routines ORDER BY isFavorite DESC, id DESC")
    fun observeRoutines(): Flow<List<SavedRoutineEntity>>

    @Query("SELECT * FROM saved_routines")
    suspend fun getAllRoutines(): List<SavedRoutineEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoutine(routine: SavedRoutineEntity): Long

    @Query("DELETE FROM saved_routines WHERE id = :id")
    suspend fun deleteRoutine(id: Long)

    // Voice shortcuts
    @Query("SELECT * FROM voice_shortcuts ORDER BY id DESC")
    fun observeShortcuts(): Flow<List<VoiceShortcutEntity>>

    @Query("SELECT * FROM voice_shortcuts")
    suspend fun getAllShortcuts(): List<VoiceShortcutEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShortcut(shortcut: VoiceShortcutEntity): Long

    @Query("DELETE FROM voice_shortcuts WHERE id = :id")
    suspend fun deleteShortcut(id: Long)
}
