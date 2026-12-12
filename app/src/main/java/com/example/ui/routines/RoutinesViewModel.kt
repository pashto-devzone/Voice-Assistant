package com.example.ui.routines

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.automation.ScheduleParser
import com.example.automation.TaskScheduler
import com.example.billing.EntitlementManager
import com.example.billing.EntitlementState
import com.example.data.local.db.ActionLogEntity
import com.example.data.local.db.AgentDao
import com.example.data.local.db.CommandHistoryEntity
import com.example.data.local.db.SavedRoutineEntity
import com.example.data.local.db.ScheduledTaskEntity
import com.example.data.local.db.VoiceShortcutEntity
import com.example.domain.agent.AgentLoopOrchestrator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject

enum class RoutinesTab {
    SCHEDULED,
    ROUTINES,
    HISTORY
}

enum class HistoryFilter {
    ALL,
    FAVORITES,
    ACTION_LOG
}

data class RoutinesUiState(
    val selectedTab: RoutinesTab = RoutinesTab.SCHEDULED,
    val historyFilter: HistoryFilter = HistoryFilter.ALL,
    val scheduledTasks: List<ScheduledTaskEntity> = emptyList(),
    val routines: List<SavedRoutineEntity> = emptyList(),
    val shortcuts: List<VoiceShortcutEntity> = emptyList(),
    val history: List<CommandHistoryEntity> = emptyList(),
    val actionLogs: List<ActionLogEntity> = emptyList(),
    val entitlement: EntitlementState = EntitlementState(
        isPro = false,
        activeProductId = null,
        isOfflineGraceActive = false,
        lastSyncedMs = 0L
    ),
    val bannerMessage: String? = null
) {
    val canAddRoutine: Boolean
        get() = entitlement.isPro || routines.size < 3
}

@HiltViewModel
class RoutinesViewModel @Inject constructor(
    private val agentDao: AgentDao,
    private val taskScheduler: TaskScheduler,
    private val orchestrator: AgentLoopOrchestrator,
    private val entitlementManager: EntitlementManager,
    private val json: Json
) : ViewModel() {

    private val selectedTabFlow = MutableStateFlow(RoutinesTab.SCHEDULED)
    private val historyFilterFlow = MutableStateFlow(HistoryFilter.ALL)
    private val bannerMessageFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<RoutinesUiState> = combine(
        selectedTabFlow,
        historyFilterFlow,
        agentDao.observeScheduledTasks(),
        agentDao.observeRoutines(),
        agentDao.observeShortcuts(),
        agentDao.observeHistory(),
        agentDao.observeActionLogs(),
        entitlementManager.entitlementState,
        bannerMessageFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val tasks = values[2] as List<ScheduledTaskEntity>
        @Suppress("UNCHECKED_CAST")
        val routines = values[3] as List<SavedRoutineEntity>
        @Suppress("UNCHECKED_CAST")
        val shortcuts = values[4] as List<VoiceShortcutEntity>
        @Suppress("UNCHECKED_CAST")
        val history = values[5] as List<CommandHistoryEntity>
        @Suppress("UNCHECKED_CAST")
        val logs = values[6] as List<ActionLogEntity>
        val entitlement = values[7] as EntitlementState

        RoutinesUiState(
            selectedTab = values[0] as RoutinesTab,
            historyFilter = values[1] as HistoryFilter,
            scheduledTasks = tasks,
            routines = routines,
            shortcuts = shortcuts,
            history = history,
            actionLogs = logs,
            entitlement = entitlement,
            bannerMessage = values[8] as String?
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RoutinesUiState()
    )

    fun selectTab(tab: RoutinesTab) {
        selectedTabFlow.value = tab
    }

    fun selectHistoryFilter(filter: HistoryFilter) {
        historyFilterFlow.value = filter
    }

    fun addVoiceSchedule(expression: String) {
        if (expression.isBlank()) return
        viewModelScope.launch {
            val parsed = ScheduleParser.parseVoiceSchedule(expression)
            taskScheduler.scheduleTask(parsed)
            bannerMessageFlow.value = "Scheduled \"${parsed.title}\""
        }
    }

    fun saveStructuredTask(
        id: Long = 0L,
        title: String,
        commandText: String,
        triggerType: String,
        triggerParam: String,
        hour24: Int,
        minute: Int,
        recurrence: String
    ) {
        if (commandText.isBlank()) return
        viewModelScope.launch {
            val entity = ScheduledTaskEntity(
                id = id,
                title = title.ifBlank { commandText.take(40) },
                commandText = commandText.trim(),
                triggerType = triggerType,
                triggerParam = triggerParam.trim(),
                hour24 = hour24.coerceIn(0, 23),
                minute = minute.coerceIn(0, 59),
                recurrence = recurrence,
                isEnabled = true
            )
            taskScheduler.scheduleTask(entity)
        }
    }

    fun toggleScheduledTask(task: ScheduledTaskEntity, enabled: Boolean) {
        viewModelScope.launch {
            taskScheduler.setTaskEnabled(task, enabled)
        }
    }

    fun deleteScheduledTask(taskId: Long) {
        viewModelScope.launch {
            taskScheduler.deleteTask(taskId)
        }
    }

    fun runScheduledTaskNow(task: ScheduledTaskEntity) {
        orchestrator.startCommandAsync(task.commandText, sourceLabel = "Manual Run")
    }

    fun createRoutine(name: String, voiceTrigger: String, rawStepsMultiline: String) {
        val steps = rawStepsMultiline.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (name.isBlank() || steps.isEmpty()) return
        viewModelScope.launch {
            agentDao.upsertRoutine(
                SavedRoutineEntity(
                    name = name.trim(),
                    voiceTrigger = voiceTrigger.ifBlank { name }.trim(),
                    stepsJson = json.encodeToString(steps)
                )
            )
        }
    }

    fun runRoutine(routine: SavedRoutineEntity) {
        orchestrator.startCommandAsync(routine.name, sourceLabel = "Routine")
    }

    fun toggleRoutineFavorite(routine: SavedRoutineEntity) {
        viewModelScope.launch {
            agentDao.upsertRoutine(routine.copy(isFavorite = !routine.isFavorite))
        }
    }

    fun deleteRoutine(routineId: Long) {
        viewModelScope.launch {
            agentDao.deleteRoutine(routineId)
        }
    }

    fun createShortcut(spokenPhrase: String, targetCommand: String) {
        if (spokenPhrase.isBlank() || targetCommand.isBlank()) return
        viewModelScope.launch {
            agentDao.upsertShortcut(
                VoiceShortcutEntity(
                    spokenPhrase = spokenPhrase.trim(),
                    targetCommand = targetCommand.trim()
                )
            )
        }
    }

    fun deleteShortcut(id: Long) {
        viewModelScope.launch {
            agentDao.deleteShortcut(id)
        }
    }

    fun replayCommand(commandText: String) {
        orchestrator.startCommandAsync(commandText, sourceLabel = "Replay")
    }

    fun toggleHistoryFavorite(item: CommandHistoryEntity) {
        viewModelScope.launch {
            agentDao.setFavorite(item.id, !item.isFavorite)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            agentDao.clearHistory()
        }
    }

    fun dismissBanner() {
        bannerMessageFlow.value = null
    }

    fun decodeSteps(stepsJson: String): List<String> =
        runCatching { json.decodeFromString<List<String>>(stepsJson) }.getOrDefault(emptyList())
}
