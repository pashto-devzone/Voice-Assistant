package com.example.ui.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessibility.AccessibilityBridge
import com.example.billing.BillingUiSnapshot
import com.example.billing.EntitlementManager
import com.example.billing.EntitlementState
import com.example.billing.PlayBillingManager
import com.example.billing.SubscriptionPlanUi
import com.example.data.backup.SettingsBackupManager
import com.example.data.download.ModelDownloadManager
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.registry.ModelRegistryRepository
import com.example.domain.agent.DeviceHealthMonitor
import com.example.domain.agent.DeviceHealthStatus
import com.example.domain.capability.DeviceCapabilityChecker
import com.example.domain.model.DeviceCapabilities
import com.example.domain.model.ModelEntry
import com.example.domain.model.ModelInstallState
import com.example.domain.model.ModelType
import com.example.domain.model.ModelWithStatus
import com.example.domain.model.SpeechLanguageOption
import com.example.domain.model.ThemeMode
import com.example.domain.model.UserPreferences
import com.example.domain.util.ByteFormatter
import com.example.service.FloatingMicOverlayService
import com.example.service.VoiceListeningCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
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

data class InstalledAppItem(
    val packageName: String,
    val label: String
)

sealed interface SettingsUiState {
    data object Loading : SettingsUiState

    data class Ready(
        val capabilities: DeviceCapabilities,
        val preferences: UserPreferences,
        val supportedLanguages: List<SpeechLanguageOption>,
        val llmModels: List<ModelWithStatus>,
        val installedBytes: Long,
        val isAccessibilityConnected: Boolean,
        val healthStatus: DeviceHealthStatus,
        val installedApps: List<InstalledAppItem>,
        val billing: BillingUiSnapshot,
        val entitlement: EntitlementState,
        val pendingHeavyModel: ModelEntry?,
        val snackbarMessage: String?
    ) : SettingsUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val capabilityChecker: DeviceCapabilityChecker,
    private val modelRegistryRepository: ModelRegistryRepository,
    private val downloadManager: ModelDownloadManager,
    private val preferencesRepository: UserPreferencesRepository,
    private val deviceHealthMonitor: DeviceHealthMonitor,
    private val backupManager: SettingsBackupManager,
    private val playBillingManager: PlayBillingManager,
    private val entitlementManager: EntitlementManager,
    private val listeningCoordinator: VoiceListeningCoordinator
) : ViewModel() {

    private val capabilitiesFlow = MutableStateFlow<DeviceCapabilities?>(null)
    private val installedAppsFlow = MutableStateFlow<List<InstalledAppItem>>(emptyList())
    private val healthFlow = MutableStateFlow(deviceHealthMonitor.inspect())
    private val pendingHeavyModelFlow = MutableStateFlow<ModelEntry?>(null)
    private val snackbarMessageFlow = MutableStateFlow<String?>(null)

    init {
        refreshCapabilities()
        loadInstalledApps()
        playBillingManager.connectAndRefresh()
    }

    val uiState: StateFlow<SettingsUiState> = capabilitiesFlow
        .filterNotNull()
        .flatMapLatest { caps ->
            combine(
                preferencesRepository.preferencesFlow,
                downloadManager.observeModels(caps),
                AccessibilityBridge.isConnected,
                healthFlow,
                installedAppsFlow,
                playBillingManager.billingSnapshot,
                entitlementManager.entitlementState,
                pendingHeavyModelFlow,
                snackbarMessageFlow
            ) { values ->
                val prefs = values[0] as UserPreferences
                @Suppress("UNCHECKED_CAST")
                val models = values[1] as List<ModelWithStatus>
                val accessibility = values[2] as Boolean
                val health = values[3] as DeviceHealthStatus
                @Suppress("UNCHECKED_CAST")
                val apps = values[4] as List<InstalledAppItem>
                val billing = values[5] as BillingUiSnapshot
                val entitlement = values[6] as EntitlementState
                val pendingHeavy = values[7] as ModelEntry?
                val snackbar = values[8] as String?

                val llmModels = models.filter { it.entry.type == ModelType.LLM }
                val installedBytes = models.sumOf {
                    (it.installState as? ModelInstallState.Downloaded)?.sizeBytes ?: 0L
                }

                SettingsUiState.Ready(
                    capabilities = caps,
                    preferences = prefs,
                    supportedLanguages = modelRegistryRepository.getSupportedLanguages(),
                    llmModels = llmModels,
                    installedBytes = installedBytes,
                    isAccessibilityConnected = accessibility,
                    healthStatus = health,
                    installedApps = apps,
                    billing = billing,
                    entitlement = entitlement,
                    pendingHeavyModel = pendingHeavy,
                    snackbarMessage = snackbar
                ) as SettingsUiState
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SettingsUiState.Loading
        )

    fun refreshCapabilities() {
        viewModelScope.launch {
            capabilitiesFlow.value = withContext(Dispatchers.IO) { capabilityChecker.inspect() }
            healthFlow.value = deviceHealthMonitor.inspect()
        }
    }

    private fun loadInstalledApps() {
        viewModelScope.launch {
            installedAppsFlow.value = withContext(Dispatchers.IO) {
                val pm = context.packageManager
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
                    .mapNotNull { info ->
                        val pkg = info.activityInfo.packageName
                        if (pkg == context.packageName) null
                        else InstalledAppItem(pkg, info.loadLabel(pm).toString())
                    }
                    .distinctBy { it.packageName }
                    .sortedBy { it.label.lowercase() }
            }
        }
    }

    fun selectLanguage(languageCode: String) {
        viewModelScope.launch {
            preferencesRepository.setPreferredLanguageCode(languageCode)
            val vosk = modelRegistryRepository.recommendedVoskForLanguage(languageCode)
            val switched = downloadManager.setActiveModel(vosk.id)
            if (!switched) {
                downloadManager.enqueueDownload(vosk.id)
                snackbarMessageFlow.value = "Downloading ${vosk.name} for ${vosk.languageName}…"
            } else {
                snackbarMessageFlow.value = "Language set to ${vosk.languageName}."
                listeningCoordinator.restartIfListening()
            }
        }
    }

    fun setAlwaysRunInBackground(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAlwaysRunInBackground(enabled)
            listeningCoordinator.applyBackgroundSetting(enabled)
        }
    }

    fun setSpeakResponses(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setSpeakResponsesEnabled(enabled) }
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setWakeWordEnabled(enabled)
            listeningCoordinator.restartIfListening()
        }
    }

    fun setWakeWordPhrase(phrase: String) {
        viewModelScope.launch {
            preferencesRepository.setWakeWordPhrase(phrase)
            listeningCoordinator.restartIfListening()
        }
    }

    fun setUserName(name: String) {
        viewModelScope.launch { preferencesRepository.setUserName(name) }
    }

    fun setFloatingOverlayEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setFloatingOverlayEnabled(enabled)
            if (enabled) FloatingMicOverlayService.start(context)
            else FloatingMicOverlayService.stop(context)
        }
    }

    fun setAccessibilityConsent(accepted: Boolean) {
        viewModelScope.launch { preferencesRepository.setAccessibilityConsentAccepted(accepted) }
    }

    fun setRestrictToAllowedApps(restrict: Boolean) {
        viewModelScope.launch { preferencesRepository.setRestrictToAllowedApps(restrict) }
    }

    fun toggleAllowedApp(packageName: String, allowed: Boolean) {
        viewModelScope.launch { preferencesRepository.toggleAllowedPackage(packageName, allowed) }
    }

    fun setWifiOnly(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setWifiOnlyDownloads(enabled) }
    }

    fun setBatteryThermalGuard(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setBatteryThermalGuardEnabled(enabled) }
    }

    fun requestSelectLlmModel(modelStatus: ModelWithStatus) {
        val caps = capabilitiesFlow.value ?: return
        if (modelRegistryRepository.exceedsDeviceRam(modelStatus.entry, caps)) {
            pendingHeavyModelFlow.value = modelStatus.entry
        } else {
            applyLlmSelection(modelStatus)
        }
    }

    fun confirmHeavyModelSelection() {
        val entry = pendingHeavyModelFlow.value ?: return
        pendingHeavyModelFlow.value = null
        viewModelScope.launch {
            if (downloadManager.setActiveModel(entry.id)) {
                snackbarMessageFlow.value = "Switched active model to ${entry.name}."
            } else {
                downloadManager.enqueueDownload(entry.id)
                snackbarMessageFlow.value = "Downloading ${entry.name}…"
            }
        }
    }

    fun dismissHeavyModelWarning() {
        pendingHeavyModelFlow.value = null
    }

    private fun applyLlmSelection(modelStatus: ModelWithStatus) {
        viewModelScope.launch {
            if (modelStatus.installState is ModelInstallState.Downloaded) {
                downloadManager.setActiveModel(modelStatus.entry.id)
                snackbarMessageFlow.value = "Active model: ${modelStatus.entry.name}"
            } else {
                downloadManager.enqueueDownload(modelStatus.entry.id)
                snackbarMessageFlow.value = "Downloading ${modelStatus.entry.name}…"
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setDynamicColorEnabled(enabled) }
    }

    fun clearPartialDownloads() {
        viewModelScope.launch {
            val freed = downloadManager.clearPartialDownloads()
            snackbarMessageFlow.value = if (freed > 0L) {
                "Cleared ${ByteFormatter.formatBytes(freed)}."
            } else {
                "No incomplete downloads."
            }
        }
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            backupManager.exportToUri(uri)
                .onSuccess { count -> snackbarMessageFlow.value = "Exported settings & $count automations." }
                .onFailure { err -> snackbarMessageFlow.value = err.localizedMessage ?: "Export failed." }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            backupManager.importFromUri(uri)
                .onSuccess { count -> snackbarMessageFlow.value = "Imported settings & $count automations." }
                .onFailure { err -> snackbarMessageFlow.value = err.localizedMessage ?: "Import failed." }
        }
    }

    fun purchasePlan(activity: Activity?, plan: SubscriptionPlanUi) {
        if (activity == null) return
        playBillingManager.launchPurchase(activity, plan)
    }

    fun restorePurchases() {
        playBillingManager.restorePurchases()
    }

    fun reopenOnboarding() {
        viewModelScope.launch { preferencesRepository.setOnboardingCompleted(false) }
    }

    fun consumeSnackbar() {
        snackbarMessageFlow.value = null
    }
}
