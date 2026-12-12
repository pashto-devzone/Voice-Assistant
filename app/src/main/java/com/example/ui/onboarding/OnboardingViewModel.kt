package com.example.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.download.ModelDownloadManager
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.registry.ModelRegistryRepository
import com.example.domain.capability.DeviceCapabilityChecker
import com.example.domain.model.DeviceCapabilities
import com.example.domain.model.ModelEntry
import com.example.domain.model.ModelInstallState
import com.example.domain.model.ModelWithStatus
import com.example.domain.model.SpeechLanguageOption
import com.example.domain.model.StorageCheckResult
import com.example.service.VoiceListeningCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed interface OnboardingUiState {
    data object Loading : OnboardingUiState

    data class Ready(
        val capabilities: DeviceCapabilities,
        val recommendedLlm: ModelWithStatus,
        val recommendedVosk: ModelWithStatus,
        val supportedLanguages: List<SpeechLanguageOption>,
        val selectedLanguageCode: String,
        val agentName: String,
        val userName: String,
        val wifiOnlyDownloads: Boolean,
        val totalBundleBytes: Long,
        val remainingDownloadBytes: Long,
        val storageCheck: StorageCheckResult,
        val areAllBundleModelsDownloaded: Boolean,
        val isAnyDownloading: Boolean
    ) : OnboardingUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val capabilityChecker: DeviceCapabilityChecker,
    private val modelRegistryRepository: ModelRegistryRepository,
    private val downloadManager: ModelDownloadManager,
    private val preferencesRepository: UserPreferencesRepository,
    private val listeningCoordinator: VoiceListeningCoordinator
) : ViewModel() {

    private val capabilitiesFlow = MutableStateFlow<DeviceCapabilities?>(null)

    init {
        refreshCapabilities()
    }

    val uiState: StateFlow<OnboardingUiState> = capabilitiesFlow
        .filterNotNull()
        .flatMapLatest { caps ->
            combine(
                preferencesRepository.preferencesFlow,
                downloadManager.observeModels(caps)
            ) { prefs, models ->
                val (recLlmEntry, recVoskEntry) = modelRegistryRepository.recommendedBundle(
                    capabilities = caps,
                    languageCode = prefs.preferredLanguageCode
                )
                val recLlm = models.firstOrNull { it.entry.id == recLlmEntry.id }
                    ?: toFallbackStatus(recLlmEntry, caps, prefs.activeLlmModelId)
                val recVosk = models.firstOrNull { it.entry.id == recVoskEntry.id }
                    ?: toFallbackStatus(recVoskEntry, caps, prefs.activeVoskModelId)

                val totalBundleBytes = recLlmEntry.sizeBytes + recVoskEntry.sizeBytes
                val remainingBytes = remainingBytesFor(recLlm) + remainingBytesFor(recVosk)
                val storageCheck = capabilityChecker.checkStorage(remainingBytes)
                val allDownloaded = recLlm.installState is ModelInstallState.Downloaded &&
                    recVosk.installState is ModelInstallState.Downloaded
                val anyDownloading = listOf(recLlm.installState, recVosk.installState).any {
                    it is ModelInstallState.Downloading ||
                        it is ModelInstallState.Queued ||
                        it is ModelInstallState.Verifying
                }

                OnboardingUiState.Ready(
                    capabilities = caps,
                    recommendedLlm = recLlm,
                    recommendedVosk = recVosk,
                    supportedLanguages = modelRegistryRepository.getSupportedLanguages(),
                    selectedLanguageCode = prefs.preferredLanguageCode,
                    agentName = prefs.wakeWordPhrase,
                    userName = prefs.userName,
                    wifiOnlyDownloads = prefs.wifiOnlyDownloads,
                    totalBundleBytes = totalBundleBytes,
                    remainingDownloadBytes = remainingBytes,
                    storageCheck = storageCheck,
                    areAllBundleModelsDownloaded = allDownloaded,
                    isAnyDownloading = anyDownloading
                ) as OnboardingUiState
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = OnboardingUiState.Loading
        )

    fun refreshCapabilities() {
        viewModelScope.launch {
            val inspected = withContext(Dispatchers.IO) { capabilityChecker.inspect() }
            capabilitiesFlow.value = inspected
        }
    }

    fun selectLanguage(languageCode: String) {
        viewModelScope.launch {
            preferencesRepository.setPreferredLanguageCode(languageCode)
        }
    }

    fun updateAgentName(name: String) {
        viewModelScope.launch {
            preferencesRepository.setWakeWordPhrase(name)
        }
    }

    fun updateUserName(name: String) {
        viewModelScope.launch {
            preferencesRepository.setUserName(name)
        }
    }

    fun setWifiOnly(wifiOnly: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setWifiOnlyDownloads(wifiOnly)
        }
    }

    fun startBundleDownload() {
        val current = uiState.value as? OnboardingUiState.Ready ?: return
        if (current.storageCheck is StorageCheckResult.Insufficient) return

        viewModelScope.launch {
            val toDownload = buildList {
                if (current.recommendedLlm.installState !is ModelInstallState.Downloaded) {
                    add(current.recommendedLlm.entry.id)
                }
                if (current.recommendedVosk.installState !is ModelInstallState.Downloaded) {
                    add(current.recommendedVosk.entry.id)
                }
            }
            if (toDownload.isNotEmpty()) {
                downloadManager.enqueueBundle(toDownload)
            }
        }
    }

    fun downloadModel(modelId: String) {
        viewModelScope.launch {
            downloadManager.enqueueDownload(modelId)
        }
    }

    fun pauseDownload(modelId: String) {
        viewModelScope.launch {
            downloadManager.pauseDownload(modelId)
        }
    }

    fun resumeDownload(modelId: String) {
        viewModelScope.launch {
            downloadManager.resumeDownload(modelId)
        }
    }

    fun cancelDownload(modelId: String) {
        viewModelScope.launch {
            downloadManager.cancelDownload(modelId)
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            preferencesRepository.setOnboardingCompleted(true)
            listeningCoordinator.ensureBackgroundListeningIfEnabled()
        }
    }

    private fun remainingBytesFor(model: ModelWithStatus): Long {
        return when (val state = model.installState) {
            is ModelInstallState.Downloaded -> 0L
            is ModelInstallState.Downloading -> (model.entry.sizeBytes - state.bytesDownloaded).coerceAtLeast(0L)
            is ModelInstallState.Paused -> (model.entry.sizeBytes - state.bytesDownloaded).coerceAtLeast(0L)
            is ModelInstallState.Error -> (model.entry.sizeBytes - state.bytesDownloaded).coerceAtLeast(0L)
            else -> model.entry.sizeBytes
        }
    }

    private fun toFallbackStatus(
        entry: ModelEntry,
        capabilities: DeviceCapabilities,
        activeId: String?
    ): ModelWithStatus {
        return ModelWithStatus(
            entry = entry,
            installState = ModelInstallState.NotDownloaded,
            isActive = activeId == entry.id,
            isRecommendedForDevice = true,
            exceedsDeviceRam = modelRegistryRepository.exceedsDeviceRam(entry, capabilities)
        )
    }
}
