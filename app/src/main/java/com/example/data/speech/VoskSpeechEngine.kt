package com.example.data.speech

import com.example.domain.speech.SpeechEvent
import com.example.domain.speech.SpeechRecognitionEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VoskSpeechEngine @Inject constructor(
    private val json: Json
) : SpeechRecognitionEngine, RecognitionListener {

    private val _events = MutableSharedFlow<SpeechEvent>(
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val events: Flow<SpeechEvent> = _events.asSharedFlow()

    private var voskModel: Model? = null
    private var loadedModelPath: String? = null
    private var speechService: SpeechService? = null
    private var activeWakeWord: String? = null
    private var wakeTriggeredInCurrentUtterance = false

    @Volatile
    private var armedUntilMs: Long = 0L

    @Volatile
    private var listening: Boolean = false

    override val isListening: Boolean
        get() = listening

    override suspend fun startListening(
        modelDirectoryPath: String,
        wakeWordPhrase: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val modelDir = File(modelDirectoryPath)
            require(modelDir.exists() && modelDir.isDirectory) {
                "Vosk model directory not found. Download your language speech model first."
            }

            stopListeningInternal()

            if (loadedModelPath != modelDir.absolutePath || voskModel == null) {
                voskModel?.close()
                voskModel = Model(modelDir.absolutePath)
                loadedModelPath = modelDir.absolutePath
            }

            activeWakeWord = wakeWordPhrase?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            wakeTriggeredInCurrentUtterance = false
            armedUntilMs = 0L

            val recognizer = Recognizer(voskModel, SAMPLE_RATE_HZ)
            val service = SpeechService(recognizer, SAMPLE_RATE_HZ)
            speechService = service
            service.startListening(this@VoskSpeechEngine)
            listening = true
            _events.tryEmit(SpeechEvent.Ready)
            Unit
        }
    }

    override fun armDirectCommandWindow(durationMs: Long) {
        armedUntilMs = System.currentTimeMillis() + durationMs
    }

    override suspend fun stopListening() {
        withContext(Dispatchers.IO) {
            stopListeningInternal()
            _events.tryEmit(SpeechEvent.Stopped)
        }
    }

    private fun stopListeningInternal() {
        runCatching {
            speechService?.stop()
            speechService?.shutdown()
        }
        speechService = null
        listening = false
        armedUntilMs = 0L
    }

    override fun release() {
        stopListeningInternal()
        runCatching { voskModel?.close() }
        voskModel = null
        loadedModelPath = null
    }

    override fun onPartialResult(hypothesis: String?) {
        val text = extractField(hypothesis, "partial") ?: return
        if (text.isBlank()) return

        val wake = activeWakeWord
        if (wake != null && !wakeTriggeredInCurrentUtterance && text.lowercase().contains(wake)) {
            wakeTriggeredInCurrentUtterance = true
            _events.tryEmit(SpeechEvent.WakeWordDetected(wake))
        }
        _events.tryEmit(SpeechEvent.PartialText(text))
    }

    override fun onResult(hypothesis: String?) {
        val text = extractField(hypothesis, "text") ?: return
        if (text.isBlank()) return
        emitFinalWithWakeCheck(text)
        wakeTriggeredInCurrentUtterance = false
    }

    override fun onFinalResult(hypothesis: String?) {
        val text = extractField(hypothesis, "text")
        if (!text.isNullOrBlank()) {
            emitFinalWithWakeCheck(text)
        }
        listening = false
        wakeTriggeredInCurrentUtterance = false
        _events.tryEmit(SpeechEvent.Stopped)
    }

    override fun onError(exception: Exception?) {
        listening = false
        _events.tryEmit(
            SpeechEvent.Error(exception?.localizedMessage ?: "Speech recognition error")
        )
    }

    override fun onTimeout() {
        listening = false
        _events.tryEmit(SpeechEvent.Stopped)
    }

    private fun emitFinalWithWakeCheck(rawText: String) {
        val outcome = evaluateWakeWordUtterance(
            rawText = rawText,
            wakePhrase = activeWakeWord,
            wasPartialWakeDetected = wakeTriggeredInCurrentUtterance,
            isArmedWindowActive = System.currentTimeMillis() <= armedUntilMs
        )
        when (outcome) {
            is WakeMatchOutcome.Command -> {
                armedUntilMs = 0L
                _events.tryEmit(SpeechEvent.FinalText(outcome.commandText))
            }
            is WakeMatchOutcome.WakeOnly -> {
                armedUntilMs = System.currentTimeMillis() + SIRI_ARM_WINDOW_MS
                _events.tryEmit(SpeechEvent.WakeWordDetected(outcome.phrase))
            }
            is WakeMatchOutcome.Ignored -> Unit
        }
    }

    private fun extractField(rawJson: String?, key: String): String? {
        if (rawJson.isNullOrBlank()) return null
        return runCatching {
            json.parseToJsonElement(rawJson).jsonObject[key]?.jsonPrimitive?.content?.trim()
        }.getOrNull()
    }

    companion object {
        private const val SAMPLE_RATE_HZ = 16_000.0f
        private const val SIRI_ARM_WINDOW_MS = 10_000L

        internal sealed interface WakeMatchOutcome {
            data class Command(val commandText: String) : WakeMatchOutcome
            data class WakeOnly(val phrase: String) : WakeMatchOutcome
            data object Ignored : WakeMatchOutcome
        }

        internal fun evaluateWakeWordUtterance(
            rawText: String,
            wakePhrase: String?,
            wasPartialWakeDetected: Boolean,
            isArmedWindowActive: Boolean
        ): WakeMatchOutcome {
            val cleaned = rawText.trim()
            if (cleaned.isEmpty()) return WakeMatchOutcome.Ignored
            val wake = wakePhrase?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
                ?: return WakeMatchOutcome.Command(cleaned)

            val lower = cleaned.lowercase()
            if (lower.contains(wake)) {
                val stripped = cleaned
                    .replace(Regex("^(?:hey|ok|hi|hello)?\\s*" + Regex.escape(wake) + "\\b[,:]?\\s*", RegexOption.IGNORE_CASE), "")
                    .replace(Regex(Regex.escape(wake), RegexOption.IGNORE_CASE), "")
                    .trim()
                return if (stripped.isNotBlank()) {
                    WakeMatchOutcome.Command(stripped)
                } else {
                    WakeMatchOutcome.WakeOnly(wake)
                }
            }

            return if (wasPartialWakeDetected || isArmedWindowActive) {
                WakeMatchOutcome.Command(cleaned)
            } else {
                WakeMatchOutcome.Ignored
            }
        }
    }
}
