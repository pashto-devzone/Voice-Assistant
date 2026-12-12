package com.example.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "command_history")
data class CommandHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val commandText: String,
    val responseText: String,
    val routeType: String,
    val stepsSummary: String = "",
    val isFavorite: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "action_logs")
data class ActionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: String,
    val stepIndex: Int,
    val packageName: String,
    val actionType: String,
    val targetDescription: String,
    val outcome: String,
    val wasRiskyConfirmed: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "scheduled_tasks")
data class ScheduledTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val commandText: String,
    val triggerType: String, // TIME, CHARGING, WIFI_CONNECTED, APP_OPENED
    val triggerParam: String = "", // package name or wifi note
    val hour24: Int = 8,
    val minute: Int = 0,
    val recurrence: String = "DAILY", // ONCE, DAILY, WEEKLY
    val isEnabled: Boolean = true,
    val lastRunMs: Long? = null,
    val lastStatus: String = "Scheduled"
)

@Entity(tableName = "saved_routines")
data class SavedRoutineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val voiceTrigger: String,
    val stepsJson: String, // JSON array of command strings
    val isFavorite: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "voice_shortcuts")
data class VoiceShortcutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val spokenPhrase: String,
    val targetCommand: String,
    val createdAtMs: Long = System.currentTimeMillis()
)
