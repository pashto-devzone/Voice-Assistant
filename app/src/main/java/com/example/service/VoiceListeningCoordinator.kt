package com.example.service

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.example.data.local.db.DownloadStatusRecord
import com.example.data.local.db.ModelDownloadDao
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.registry.ModelRegistryRepository
import com.example.data.speech.AndroidTtsSpeaker
import com.example.domain.agent.AgentLoopOrchestrator
import com.example.domain.speech.SpeechEvent
import com.example.domain.speech.SpeechRecognitionEngine
import com.example.ui.i18n.AppStrings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

data class ListeningState(
    val isListening: Boolean = false,
    val isWakeWordMode: Boolean = false,
    val wakeWordPhrase: String = "Agent",
    val partialTranscript: String = "",
    val lastError: String? = null
)

@Singleton
class VoiceListeningCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val speechEngine: SpeechRecognitionEngine,
    private val preferencesRepository: UserPreferencesRepository,
    private val modelDownloadDao: ModelDownloadDao,
    private val registryRepository: ModelRegistryRepository,
    private val orchestrator: AgentLoopOrchestrator,
    private val ttsSpeaker: AndroidTtsSpeaker
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(ListeningState())
    val state: StateFlow<ListeningState> = _state.asStateFlow()

    @Volatile
    private var userManuallyStopped = false

    @Volatile
    private var observerStarted = false

    init {
        scope.launch {
            speechEngine.events.collect { event ->
                val prefs = preferencesRepository.getSnapshot()
                when (event) {
                    is SpeechEvent.Ready -> {
                        _state.value = ListeningState(
                            isListening = true,
                            isWakeWordMode = prefs.wakeWordEnabled || prefs.alwaysRunInBackground,
                            wakeWordPhrase = prefs.wakeWordPhrase.ifBlank { "Agent" },
                            partialTranscript = ""
                        )
                    }

                    is SpeechEvent.PartialText -> {
                        _state.value = _state.value.copy(
                            isListening = true,
                            partialTranscript = event.text
                        )
                    }

                    is SpeechEvent.WakeWordDetected -> {
                        val greeting = AppStrings.wakeGreeting(
                            languageCode = prefs.preferredLanguageCode,
                            userName = prefs.userName
                        )
                        _state.value = _state.value.copy(
                            isListening = true,
                            partialTranscript = greeting
                        )
                        if (prefs.speakResponsesEnabled) {
                            ttsSpeaker.speak(greeting, prefs.preferredLanguageCode)
                        }
                    }

                    is SpeechEvent.FinalText -> {
                        _state.value = _state.value.copy(partialTranscript = event.text)
                        orchestrator.startCommandAsync(event.text, sourceLabel = "Voice")
                    }

                    is SpeechEvent.Error -> {
                        _state.value = _state.value.copy(
                            isListening = false,
                            lastError = event.message
                        )
                        maybeAutoRestartBackground(delayMs = 1_500L)
                    }

                    is SpeechEvent.Stopped -> {
                        _state.value = _state.value.copy(isListening = false)
                        maybeAutoRestartBackground(delayMs = 350L)
                    }
                }
            }
        }
    }

    fun startAutoObserveAndBootCheck() {
        if (observerStarted) {
            scope.launch { ensureBackgroundListeningIfEnabled() }
            return
        }
        observerStarted = true
        scope.launch {
            combine(
                preferencesRepository.preferencesFlow,
                modelDownloadDao.observeAll()
            ) { prefs, downloads -> prefs to downloads }.collect { (prefs, downloads) ->
                val voskId = prefs.activeVoskModelId
                    ?: registryRepository.recommendedVoskForLanguage(prefs.preferredLanguageCode).id
                val voskReady = downloads.any {
                    it.modelId == voskId && it.status == DownloadStatusRecord.DOWNLOADED.name && !it.localFilePath.isNullOrBlank()
                }
                if (prefs.alwaysRunInBackground && prefs.onboardingCompleted && voskReady && hasRecordAudioPermission()) {
                    if (!speechEngine.isListening && !userManuallyStopped) {
                        startForegroundListening(useWakeWord = true, alwaysOn = true)
                    }
                }
            }
        }
    }

    fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun startForegroundListening(useWakeWord: Boolean = true, alwaysOn: Boolean = true) {
        if (!hasRecordAudioPermission()) {
            _state.value = _state.value.copy(
                isListening = false,
                lastError = "Microphone permission is required for voice commands."
            )
            return
        }
        userManuallyStopped = false
        val intent = Intent(context, VoiceListeningService::class.java).apply {
            action = VoiceListeningService.ACTION_START
            putExtra(VoiceListeningService.EXTRA_WAKE_WORD, useWakeWord)
            putExtra(VoiceListeningService.EXTRA_ALWAYS_ON, alwaysOn)
        }
        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }.onFailure { err ->
            _state.value = _state.value.copy(
                lastError = err.localizedMessage ?: "Open app once to start background listening."
            )
        }
    }

    fun armDirectCommandWindow() {
        if (speechEngine.isListening) {
            speechEngine.armDirectCommandWindow(10_000L)
            scope.launch {
                val prefs = preferencesRepository.getSnapshot()
                val greeting = AppStrings.wakeGreeting(prefs.preferredLanguageCode, prefs.userName)
                _state.value = _state.value.copy(partialTranscript = greeting)
                if (prefs.speakResponsesEnabled) {
                    ttsSpeaker.speak(greeting, prefs.preferredLanguageCode)
                }
            }
        } else {
            startForegroundListening(useWakeWord = false, alwaysOn = false)
        }
    }

    fun stopForegroundListening() {
        userManuallyStopped = true
        val intent = Intent(context, VoiceListeningService::class.java).apply {
            action = VoiceListeningService.ACTION_STOP
        }
        runCatching { context.startService(intent) }
    }

    suspend fun ensureBackgroundListeningIfEnabled() {
        val prefs = preferencesRepository.getSnapshot()
        if (!prefs.alwaysRunInBackground || !prefs.onboardingCompleted || !hasRecordAudioPermission()) return
        val voskModelId = prefs.activeVoskModelId
            ?: registryRepository.recommendedVoskForLanguage(prefs.preferredLanguageCode).id
        val record = modelDownloadDao.getById(voskModelId)
        val ready = record != null &&
            record.status == DownloadStatusRecord.DOWNLOADED.name &&
            !record.localFilePath.isNullOrBlank()
        if (ready && !speechEngine.isListening && !userManuallyStopped) {
            startForegroundListening(useWakeWord = true, alwaysOn = true)
        }
    }

    fun applyBackgroundSetting(enabled: Boolean) {
        if (enabled) {
            userManuallyStopped = false
            scope.launch { ensureBackgroundListeningIfEnabled() }
        } else {
            stopForegroundListening()
        }
    }

    fun restartIfListening() {
        if (!speechEngine.isListening) return
        scope.launch {
            val prefs = preferencesRepository.getSnapshot()
            startForegroundListening(
                useWakeWord = prefs.wakeWordEnabled || prefs.alwaysRunInBackground,
                alwaysOn = prefs.alwaysRunInBackground
            )
        }
    }

    suspend fun startEngineSession(useWakeWord: Boolean): Result<Unit> {
        val prefs = preferencesRepository.getSnapshot()
        val voskModelId = prefs.activeVoskModelId
            ?: registryRepository.recommendedVoskForLanguage(prefs.preferredLanguageCode).id
        val record = modelDownloadDao.getById(voskModelId)

        if (record == null || record.status != DownloadStatusRecord.DOWNLOADED.name || record.localFilePath.isNullOrBlank()) {
            val msg = "Download the ${prefs.preferredLanguageCode.uppercase()} speech model in Models first."
            _state.value = _state.value.copy(isListening = false, lastError = msg)
            return Result.failure(IllegalStateException(msg))
        }

        val effectiveUseWake = useWakeWord && (prefs.wakeWordEnabled || prefs.alwaysRunInBackground)
        val wake = if (effectiveUseWake) prefs.wakeWordPhrase.ifBlank { "Agent" } else null
        val res = speechEngine.startListening(record.localFilePath, wake)
        if (res.isFailure) {
            _state.value = _state.value.copy(
                isListening = false,
                lastError = res.exceptionOrNull()?.localizedMessage ?: "Failed to start Vosk recognizer."
            )
        }
        return res
    }

    suspend fun stopEngineSession() {
        userManuallyStopped = true
        speechEngine.stopListening()
        _state.value = _state.value.copy(isListening = false)
    }

    private fun maybeAutoRestartBackground(delayMs: Long) {
        if (userManuallyStopped) return
        scope.launch {
            delay(delayMs)
            val prefs = preferencesRepository.getSnapshot()
            if (prefs.alwaysRunInBackground && !userManuallyStopped && !speechEngine.isListening && hasRecordAudioPermission()) {
                startEngineSession(useWakeWord = true)
            }
        }
    }
}
