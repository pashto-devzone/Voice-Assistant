package com.example.data.registry

import com.example.config.ModelRegistryConfig
import com.example.domain.model.DeviceCapabilities
import com.example.domain.model.DeviceTier
import com.example.domain.model.ModelEntry
import com.example.domain.model.ModelRegistryCatalog
import com.example.domain.model.ModelType
import com.example.domain.model.SpeechLanguageOption
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ModelRegistryRepository @Inject constructor(
    private val json: Json
) {
    private val catalog: ModelRegistryCatalog by lazy {
        json.decodeFromString<ModelRegistryCatalog>(ModelRegistryConfig.MODEL_REGISTRY_JSON)
    }

    fun getAllModels(): List<ModelEntry> = catalog.models

    fun getLlmModels(): List<ModelEntry> =
        catalog.models.filter { it.type == ModelType.LLM }

    fun getVoskModels(): List<ModelEntry> =
        catalog.models.filter { it.type == ModelType.VOSK_STT }

    fun getSupportedLanguages(): List<SpeechLanguageOption> =
        ModelRegistryConfig.SUPPORTED_SPEECH_LANGUAGES

    fun findById(modelId: String): ModelEntry? =
        catalog.models.firstOrNull { it.id == modelId }

    fun recommendedLlmForTier(tier: DeviceTier): ModelEntry {
        val llmModels = getLlmModels()
        return llmModels.firstOrNull { it.tier == tier }
            ?: llmModels.minBy { it.minRamMb }
    }

    fun recommendedVoskForLanguage(languageCode: String): ModelEntry {
        val voskModels = getVoskModels()
        return voskModels.firstOrNull { it.languageCode.equals(languageCode, ignoreCase = true) }
            ?: voskModels.first { it.languageCode == "en" }
    }

    fun recommendedBundle(
        capabilities: DeviceCapabilities,
        languageCode: String
    ): Pair<ModelEntry, ModelEntry> {
        val llm = recommendedLlmForTier(capabilities.tier)
        val vosk = recommendedVoskForLanguage(languageCode)
        return llm to vosk
    }

    fun exceedsDeviceRam(model: ModelEntry, capabilities: DeviceCapabilities): Boolean {
        return model.type == ModelType.LLM && model.minRamMb > capabilities.totalRamMb
    }
}
