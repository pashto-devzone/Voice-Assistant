package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class ModelType {
    LLM,
    VOSK_STT
}

@Serializable
data class ModelEntry(
    val id: String,
    val name: String,
    val type: ModelType,
    val tier: DeviceTier,
    val sizeBytes: Long,
    val url: String,
    val sha256: String,
    val minRamMb: Long,
    val license: String,
    val quantization: String = "",
    val parameterCount: String = "",
    val languageCode: String = "multi",
    val languageName: String = "Multilingual",
    val description: String = "",
    val fileName: String
)

@Serializable
data class ModelRegistryCatalog(
    val schemaVersion: Int,
    val models: List<ModelEntry>
)

sealed interface ModelInstallState {
    data object NotDownloaded : ModelInstallState
    data object Queued : ModelInstallState
    data class Downloading(
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : ModelInstallState {
        val progressFraction: Float
            get() = if (totalBytes > 0L) {
                (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
    }

    data class Paused(
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val reason: String? = null
    ) : ModelInstallState {
        val progressFraction: Float
            get() = if (totalBytes > 0L) {
                (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
    }

    data object Verifying : ModelInstallState

    data class Downloaded(
        val localFilePath: String,
        val verifiedSha256: String,
        val sizeBytes: Long,
        val verifiedAtEpochMs: Long
    ) : ModelInstallState

    data class Error(
        val message: String,
        val bytesDownloaded: Long = 0L,
        val totalBytes: Long = 0L,
        val canResume: Boolean = false
    ) : ModelInstallState
}

data class ModelWithStatus(
    val entry: ModelEntry,
    val installState: ModelInstallState,
    val isActive: Boolean,
    val isRecommendedForDevice: Boolean,
    val exceedsDeviceRam: Boolean
)

@Serializable
data class SpeechLanguageOption(
    val code: String,
    val displayName: String,
    val nativeName: String
)
