package com.example.domain.speech

import kotlinx.coroutines.flow.Flow

sealed interface SpeechEvent {
    data object Ready : SpeechEvent
    data class PartialText(val text: String) : SpeechEvent
    data class FinalText(val text: String) : SpeechEvent
    data class WakeWordDetected(val phrase: String) : SpeechEvent
    data class Error(val message: String) : SpeechEvent
    data object Stopped : SpeechEvent
}

interface SpeechRecognitionEngine {
    val isListening: Boolean
    val events: Flow<SpeechEvent>

    suspend fun startListening(
        modelDirectoryPath: String,
        wakeWordPhrase: String? = null
    ): Result<Unit>

    fun armDirectCommandWindow(durationMs: Long = 10_000L)

    suspend fun stopListening()
    fun release()
}
