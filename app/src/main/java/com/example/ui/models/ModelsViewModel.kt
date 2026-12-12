package com.example.ui.models

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.download.ModelDownloadManager
import com.example.data.registry.ModelRegistryRepository
import com.example.domain.capability.DeviceCapabilityChecker
import com.example.domain.model.DeviceCapabilities
import com.example.domain.model.ModelEntry
import com.example.domain.model.ModelType
import com.example.domain.model.ModelWithStatus
import com.example.domain.model.StorageCheckResult
import com.example.domain.util.ByteFormatter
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

enum class ModelFilterTab {
    ALL,
    LLM,
    SPEECH,
    INSTALLED
}

data class PendingHeavyModelAction(
    val model: ModelEntry,
    val actionType: HeavyActionType
)

enum class HeavyActionType {
    DOWNLOAD,
    ACTIVATE
}

sealed interface ModelsUiState {
    data object Loading : ModelsUiState

    data class Ready(
        val capabilities: DeviceCapabilities,
        val models: List<ModelWithStatus>,
        val selectedFilter: ModelFilterTab,
        val installedBytes: Long,
        val pendingHeavyWarning: PendingHeavyModelAction?,
        val bannerMessage: String?
    ) : ModelsUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ModelsViewModel @Inject constructor(
    private val capabilityChecker: DeviceCapabilityChecker,
    private val modelRegistryRepository: ModelRegistryRepository,
    private val downloadManager: ModelDownloadManager
) : ViewModel() {

    private val capabilitiesFlow = MutableStateFlow<DeviceCapabilities?>(null)
    private val filterFlow = MutableStateFlow(ModelFilterTab.ALL)
    private val heavyWarningFlow = MutableStateFlow<PendingHeavyModelAction?>(null)
    private val bannerMessageFlow = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            capabilitiesFlow.value = withContext(Dispatchers.IO) { capabilityChecker.inspect() }
        }
    }

    val uiState: StateFlow<ModelsUiState> = capabilitiesFlow
        .filterNotNull()
        .flatMapLatest { caps ->
            combine(
                downloadManager.observeModels(caps),
                filterFlow,
                heavyWarningFlow,
                bannerMessageFlow
            ) { allModels, filter, warning, banner ->
                val filtered = when (filter) {
                    ModelFilterTab.ALL -> allModels
                    ModelFilterTab.LLM -> allModels.filter { it.entry.type == ModelType.LLM }
                    ModelFilterTab.SPEECH -> allModels.filter { it.entry.type == ModelType.VOSK_STT }
                    ModelFilterTab.INSTALLED -> allModels.filter {
                        it.installState is com.example.domain.model.ModelInstallState.Downloaded
                    }
                }
                val installedBytes = allModels.sumOf {
                    (it.installState as? com.example.domain.model.ModelInstallState.Downloaded)?.sizeBytes ?: 0L
                }

                ModelsUiState.Ready(
                    capabilities = caps,
                    models = filtered,
                    selectedFilter = filter,
                    installedBytes = installedBytes,
                    pendingHeavyWarning = warning,
                    bannerMessage = banner
                ) as ModelsUiState
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ModelsUiState.Loading
        )

    fun selectFilter(tab: ModelFilterTab) {
        filterFlow.value = tab
    }

    fun dismissBanner() {
        bannerMessageFlow.value = null
    }

    fun requestDownload(modelStatus: ModelWithStatus) {
        val caps = capabilitiesFlow.value ?: return
        val storageCheck = capabilityChecker.checkStorage(modelStatus.entry.sizeBytes)
        if (storageCheck is StorageCheckResult.Insufficient) {
            bannerMessageFlow.value = "Cannot download ${modelStatus.entry.name}: needs ${
                ByteFormatter.formatBytes(storageCheck.shortfallBytes)
            } more free storage."
            return
        }

        if (modelRegistryRepository.exceedsDeviceRam(modelStatus.entry, caps)) {
            heavyWarningFlow.value = PendingHeavyModelAction(
                model = modelStatus.entry,
                actionType = HeavyActionType.DOWNLOAD
            )
        } else {
            viewModelScope.launch {
                downloadManager.enqueueDownload(modelStatus.entry.id)
            }
        }
    }

    fun requestActivate(modelStatus: ModelWithStatus) {
        val caps = capabilitiesFlow.value ?: return
        if (modelRegistryRepository.exceedsDeviceRam(modelStatus.entry, caps)) {
            heavyWarningFlow.value = PendingHeavyModelAction(
                model = modelStatus.entry,
                actionType = HeavyActionType.ACTIVATE
            )
        } else {
            viewModelScope.launch {
                downloadManager.setActiveModel(modelStatus.entry.id)
            }
        }
    }

    fun confirmHeavyModelAction() {
        val pending = heavyWarningFlow.value ?: return
        heavyWarningFlow.value = null
        viewModelScope.launch {
            when (pending.actionType) {
                HeavyActionType.DOWNLOAD -> downloadManager.enqueueDownload(pending.model.id)
                HeavyActionType.ACTIVATE -> downloadManager.setActiveModel(pending.model.id)
            }
        }
    }

    fun dismissHeavyModelWarning() {
        heavyWarningFlow.value = null
    }

    fun pauseDownload(modelId: String) {
        viewModelScope.launch { downloadManager.pauseDownload(modelId) }
    }

    fun resumeDownload(modelId: String) {
        viewModelScope.launch { downloadManager.resumeDownload(modelId) }
    }

    fun cancelDownload(modelId: String) {
        viewModelScope.launch { downloadManager.cancelDownload(modelId) }
    }

    fun deleteModel(modelId: String) {
        viewModelScope.launch { downloadManager.deleteModel(modelId) }
    }
}
