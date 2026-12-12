package com.example.data.backup

import android.content.Context
import android.net.Uri
import com.example.data.local.db.AgentDao
import com.example.data.local.db.SavedRoutineEntity
import com.example.data.local.db.VoiceShortcutEntity
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.domain.model.ThemeMode
import com.example.domain.model.UserPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class BackupRoutineDto(
    val name: String,
    val voiceTrigger: String,
    val stepsJson: String,
    val isFavorite: Boolean
)

@Serializable
data class BackupShortcutDto(
    val spokenPhrase: String,
    val targetCommand: String
)

@Serializable
data class VoiceAgentBackupPayload(
    val schemaVersion: Int = 1,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val wifiOnlyDownloads: Boolean,
    val preferredLanguageCode: String,
    val themeMode: String,
    val dynamicColorEnabled: Boolean,
    val alwaysRunInBackground: Boolean = true,
    val wakeWordEnabled: Boolean,
    val wakeWordPhrase: String,
    val userName: String = "",
    val speakResponsesEnabled: Boolean,
    val batteryThermalGuardEnabled: Boolean,
    val restrictToAllowedApps: Boolean,
    val allowedPackageNames: List<String>,
    val routines: List<BackupRoutineDto>,
    val shortcuts: List<BackupShortcutDto>
)

@Singleton
class SettingsBackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesRepository: UserPreferencesRepository,
    private val agentDao: AgentDao,
    private val json: Json
) {
    suspend fun exportToUri(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val prefs = preferencesRepository.getSnapshot()
            val routines = agentDao.getAllRoutines().map {
                BackupRoutineDto(it.name, it.voiceTrigger, it.stepsJson, it.isFavorite)
            }
            val shortcuts = agentDao.getAllShortcuts().map {
                BackupShortcutDto(it.spokenPhrase, it.targetCommand)
            }

            val payload = VoiceAgentBackupPayload(
                wifiOnlyDownloads = prefs.wifiOnlyDownloads,
                preferredLanguageCode = prefs.preferredLanguageCode,
                themeMode = prefs.themeMode.name,
                dynamicColorEnabled = prefs.dynamicColorEnabled,
                alwaysRunInBackground = prefs.alwaysRunInBackground,
                wakeWordEnabled = prefs.wakeWordEnabled,
                wakeWordPhrase = prefs.wakeWordPhrase,
                userName = prefs.userName,
                speakResponsesEnabled = prefs.speakResponsesEnabled,
                batteryThermalGuardEnabled = prefs.batteryThermalGuardEnabled,
                restrictToAllowedApps = prefs.restrictToAllowedApps,
                allowedPackageNames = prefs.allowedPackageNames.toList(),
                routines = routines,
                shortcuts = shortcuts
            )

            val encoded = json.encodeToString(VoiceAgentBackupPayload.serializer(), payload)
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(encoded.toByteArray(Charsets.UTF_8))
            } ?: error("Cannot open destination file.")

            routines.size + shortcuts.size
        }
    }

    suspend fun importFromUri(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.readBytes().toString(Charsets.UTF_8)
            } ?: error("Cannot read selected backup file.")

            val payload = json.decodeFromString(VoiceAgentBackupPayload.serializer(), raw)
            val current = preferencesRepository.getSnapshot()

            val restoredPrefs = current.copy(
                wifiOnlyDownloads = payload.wifiOnlyDownloads,
                preferredLanguageCode = payload.preferredLanguageCode,
                themeMode = runCatching { ThemeMode.valueOf(payload.themeMode) }.getOrDefault(ThemeMode.SYSTEM),
                dynamicColorEnabled = payload.dynamicColorEnabled,
                alwaysRunInBackground = payload.alwaysRunInBackground,
                wakeWordEnabled = payload.wakeWordEnabled,
                wakeWordPhrase = payload.wakeWordPhrase,
                userName = payload.userName,
                speakResponsesEnabled = payload.speakResponsesEnabled,
                batteryThermalGuardEnabled = payload.batteryThermalGuardEnabled,
                restrictToAllowedApps = payload.restrictToAllowedApps,
                allowedPackageNames = payload.allowedPackageNames.toSet()
            )
            preferencesRepository.importPreferences(restoredPrefs)

            payload.routines.forEach { r ->
                agentDao.upsertRoutine(
                    SavedRoutineEntity(
                        name = r.name,
                        voiceTrigger = r.voiceTrigger,
                        stepsJson = r.stepsJson,
                        isFavorite = r.isFavorite
                    )
                )
            }
            payload.shortcuts.forEach { s ->
                agentDao.upsertShortcut(
                    VoiceShortcutEntity(
                        spokenPhrase = s.spokenPhrase,
                        targetCommand = s.targetCommand
                    )
                )
            }

            payload.routines.size + payload.shortcuts.size
        }
    }
}
