package com.example.ui.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessibility.AccessibilityBridge
import com.example.data.local.db.AgentDao
import com.example.data.local.db.CommandHistoryEntity
import com.example.data.local.db.DownloadStatusRecord
import com.example.data.local.db.ModelDownloadDao
import com.example.data.local.db.VoiceShortcutEntity
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.domain.agent.AgentLoopOrchestrator
import com.example.domain.agent.AgentRunStatus
import com.example.domain.agent.DeviceHealthMonitor
import com.example.domain.agent.DeviceHealthStatus
import com.example.service.ListeningState
import com.example.service.VoiceListeningCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AssistantUiState(
    val languageCode: String = "en",
    val agentName: String = "Agent",
    val userName: String = "",
    val alwaysRunInBackground: Boolean = true,
    val isLlmReady: Boolean = false,
    val isSpeechReady: Boolean = false,
    val isAccessibilityEnabled: Boolean = false,
    val listeningState: ListeningState = ListeningState(),
    val runStatus: AgentRunStatus = AgentRunStatus(),
    val healthStatus: DeviceHealthStatus? = null,
    val history: List<CommandHistoryEntity> = emptyList(),
    val shortcuts: List<VoiceShortcutEntity> = emptyList()
)

@HiltViewModel
class AssistantViewModel @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val modelDownloadDao: ModelDownloadDao,
    private val agentDao: AgentDao,
    private val listeningCoordinator: VoiceListeningCoordinator,
    private val orchestrator: AgentLoopOrchestrator,
    private val deviceHealthMonitor: DeviceHealthMonitor
) : ViewModel() {

    private val healthFlow = MutableStateFlow(deviceHealthMonitor.inspect())

    init {
        viewModelScope.launch {
            listeningCoordinator.ensureBackgroundListeningIfEnabled()
        }
    }

    val uiState: StateFlow<AssistantUiState> = combine(
        preferencesRepository.preferencesFlow,
        modelDownloadDao.observeAll(),
        AccessibilityBridge.isConnected,
        listeningCoordinator.state,
        orchestrator.runStatus,
        agentDao.observeHistory(),
        agentDao.observeShortcuts(),
        healthFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val prefs = values[0] as com.example.domain.model.UserPreferences
        @Suppress("UNCHECKED_CAST")
        val downloads = values[1] as List<com.example.data.local.db.ModelDownloadEntity>
        val accessibility = values[2] as Boolean
        val listening = values[3] as ListeningState
        val runStatus = values[4] as AgentRunStatus
        @Suppress("UNCHECKED_CAST")
        val history = values[5] as List<CommandHistoryEntity>
        @Suppress("UNCHECKED_CAST")
        val shortcuts = values[6] as List<VoiceShortcutEntity>
        val health = values[7] as DeviceHealthStatus

        val llmReady = prefs.activeLlmModelId != null && downloads.any {
            it.modelId == prefs.activeLlmModelId && it.status == DownloadStatusRecord.DOWNLOADED.name
        }
        val speechReady = prefs.activeVoskModelId != null && downloads.any {
            it.modelId == prefs.activeVoskModelId && it.status == DownloadStatusRecord.DOWNLOADED.name
        }

        AssistantUiState(
            languageCode = prefs.preferredLanguageCode,
            agentName = prefs.wakeWordPhrase.ifBlank { "Agent" },
            userName = prefs.userName,
            alwaysRunInBackground = prefs.alwaysRunInBackground,
            isLlmReady = llmReady,
            isSpeechReady = speechReady,
            isAccessibilityEnabled = accessibility,
            listeningState = listening,
            runStatus = runStatus,
            healthStatus = health,
            history = history,
            shortcuts = shortcuts
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AssistantUiState()
    )

    fun refreshHealth() {
        healthFlow.value = deviceHealthMonitor.inspect()
    }

    fun sendCommand(text: String) {
        if (text.isBlank()) return
        orchestrator.startCommandAsync(text, sourceLabel = "Text")
    }

    fun onMicTapped() {
        val currentState = uiState.value
        if (currentState.listeningState.isListening && currentState.alwaysRunInBackground) {
            listeningCoordinator.armDirectCommandWindow()
        } else if (currentState.listeningState.isListening) {
            listeningCoordinator.stopForegroundListening()
        } else {
            viewModelScope.launch {
                val prefs = preferencesRepository.getSnapshot()
                listeningCoordinator.startForegroundListening(
                    useWakeWord = prefs.alwaysRunInBackground || prefs.wakeWordEnabled,
                    alwaysOn = prefs.alwaysRunInBackground
                )
            }
        }
    }

    fun onMicPermissionGranted() {
        viewModelScope.launch {
            listeningCoordinator.ensureBackgroundListeningIfEnabled()
            if (!uiState.value.alwaysRunInBackground) {
                listeningCoordinator.startForegroundListening(useWakeWord = false, alwaysOn = false)
            }
        }
    }

    fun stopAgentRun() {
        orchestrator.stopActiveRun()
    }

    fun resolveSafetyPrompt(approved: Boolean) {
        orchestrator.resolveSafetyPrompt(approved)
    }

    fun toggleFavorite(item: CommandHistoryEntity) {
        viewModelScope.launch {
            agentDao.setFavorite(item.id, !item.isFavorite)
        }
    }
}
