package com.example.config

import com.example.domain.model.SpeechLanguageOption

/**
 * SINGLE CONFIGURATION FILE FOR VOICE AGENT MODEL ENDPOINTS & REGISTRY.
 *
 * Replace [LLM_BASE_URL], [VOSK_BASE_URL], and each entry's `url` / `sha256` with your hosted
 * release artifacts before shipping. No cloud AI keys are used anywhere in this application.
 */
object ModelRegistryConfig {

    /** Base URL hosting your quantized Gemma / llama.cpp GGUF or MediaPipe .task model bundles. */
    const val LLM_BASE_URL = "https://models.example.com/voice-agent/llm/v1"

    /** Base URL hosting Vosk offline speech recognition archives (.zip). */
    const val VOSK_BASE_URL = "https://alphacephei.com/vosk/models"

    /**
     * Supported speech recognition languages. Add additional locales here; matching Vosk models
     * in [MODEL_REGISTRY_JSON] will automatically appear in Onboarding, Models, and Settings.
     */
    val SUPPORTED_SPEECH_LANGUAGES: List<SpeechLanguageOption> = listOf(
        SpeechLanguageOption(code = "en", displayName = "English", nativeName = "English"),
        SpeechLanguageOption(code = "ur", displayName = "Urdu", nativeName = "اردو"),
        SpeechLanguageOption(code = "ar", displayName = "Arabic", nativeName = "العربية"),
        SpeechLanguageOption(code = "hi", displayName = "Hindi", nativeName = "हिन्दी"),
        SpeechLanguageOption(code = "es", displayName = "Spanish", nativeName = "Español")
    )

    /**
     * Declarative JSON model catalog parsed by [com.example.data.registry.ModelRegistryRepository].
     * Update `url` and `sha256` values to match your hosted model files.
     */
    val MODEL_REGISTRY_JSON: String = """
        {
          "schemaVersion": 1,
          "models": [
            {
              "id": "gemma-3n-e4b-it-int4",
              "name": "Gemma 3n E4B (Quantized)",
              "type": "LLM",
              "tier": "HIGH",
              "sizeBytes": 2980000000,
              "url": "$LLM_BASE_URL/gemma-3n-e4b-it-int4.task",
              "sha256": "REPLACE_WITH_SHA256_GEMMA_3N_E4B_INT4",
              "minRamMb": 7100,
              "license": "Gemma Terms of Use",
              "quantization": "INT4",
              "parameterCount": "4B",
              "languageCode": "multi",
              "languageName": "Multilingual",
              "description": "High-accuracy local reasoning for complex multi-step phone navigation on 8 GB+ devices.",
              "fileName": "gemma-3n-e4b-it-int4.task"
            },
            {
              "id": "gemma-2-2b-it-int4",
              "name": "Gemma 2 2B Instruct (Quantized)",
              "type": "LLM",
              "tier": "HIGH",
              "sizeBytes": 1680000000,
              "url": "$LLM_BASE_URL/gemma-2-2b-it-int4.task",
              "sha256": "REPLACE_WITH_SHA256_GEMMA_2_2B_INT4",
              "minRamMb": 6200,
              "license": "Gemma Terms of Use",
              "quantization": "INT4",
              "parameterCount": "2B",
              "languageCode": "multi",
              "languageName": "Multilingual",
              "description": "Fast 2B model balancing snappy command planning with strong screen comprehension.",
              "fileName": "gemma-2-2b-it-int4.task"
            },
            {
              "id": "gemma-3n-e2b-it-int4",
              "name": "Gemma 3n E2B (Quantized)",
              "type": "LLM",
              "tier": "MEDIUM",
              "sizeBytes": 1480000000,
              "url": "$LLM_BASE_URL/gemma-3n-e2b-it-int4.task",
              "sha256": "REPLACE_WITH_SHA256_GEMMA_3N_E2B_INT4",
              "minRamMb": 5200,
              "license": "Gemma Terms of Use",
              "quantization": "INT4",
              "parameterCount": "2B",
              "languageCode": "multi",
              "languageName": "Multilingual",
              "description": "Balanced on-device model tuned for 6 GB RAM phones with reliable JSON action output.",
              "fileName": "gemma-3n-e2b-it-int4.task"
            },
            {
              "id": "qwen-2.5-1.5b-instruct-q4",
              "name": "Qwen 2.5 1.5B Instruct (Q4)",
              "type": "LLM",
              "tier": "MEDIUM",
              "sizeBytes": 1080000000,
              "url": "$LLM_BASE_URL/qwen-2.5-1.5b-instruct-q4.gguf",
              "sha256": "REPLACE_WITH_SHA256_QWEN_25_15B_Q4",
              "minRamMb": 5000,
              "license": "Apache-2.0",
              "quantization": "Q4_K_M",
              "parameterCount": "1.5B",
              "languageCode": "multi",
              "languageName": "Multilingual",
              "description": "Compact 1.5B fallback compatible with llama.cpp runtime for 6 GB devices.",
              "fileName": "qwen-2.5-1.5b-instruct-q4.gguf"
            },
            {
              "id": "gemma-3-1b-it-int4",
              "name": "Gemma 3 1B Instruct (Compact)",
              "type": "LLM",
              "tier": "LOW",
              "sizeBytes": 690000000,
              "url": "$LLM_BASE_URL/gemma-3-1b-it-int4.task",
              "sha256": "REPLACE_WITH_SHA256_GEMMA_3_1B_INT4",
              "minRamMb": 3072,
              "license": "Gemma Terms of Use",
              "quantization": "INT4",
              "parameterCount": "1B",
              "languageCode": "multi",
              "languageName": "Multilingual",
              "description": "Memory-conscious 1B language model designed for devices under 6 GB RAM.",
              "fileName": "gemma-3-1b-it-int4.task"
            },
            {
              "id": "qwen-2.5-0.5b-instruct-q4",
              "name": "Qwen 2.5 0.5B Instruct (Ultra-Light)",
              "type": "LLM",
              "tier": "LOW",
              "sizeBytes": 430000000,
              "url": "$LLM_BASE_URL/qwen-2.5-0.5b-instruct-q4.gguf",
              "sha256": "REPLACE_WITH_SHA256_QWEN_25_05B_Q4",
              "minRamMb": 2048,
              "license": "Apache-2.0",
              "quantization": "Q4_K_M",
              "parameterCount": "0.5B",
              "languageCode": "multi",
              "languageName": "Multilingual",
              "description": "Ultra-lightweight 0.5B model for tight RAM budgets and low-storage handsets.",
              "fileName": "qwen-2.5-0.5b-instruct-q4.gguf"
            },
            {
              "id": "vosk-small-en-us-0.15",
              "name": "Vosk English (Small)",
              "type": "VOSK_STT",
              "tier": "LOW",
              "sizeBytes": 41200000,
              "url": "$VOSK_BASE_URL/vosk-model-small-en-us-0.15.zip",
              "sha256": "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498",
              "minRamMb": 256,
              "license": "Apache-2.0",
              "quantization": "Kaldi Compact",
              "parameterCount": "40 MB",
              "languageCode": "en",
              "languageName": "English",
              "description": "Fast offline English speech-to-text model for continuous voice commands.",
              "fileName": "vosk-model-small-en-us-0.15.zip"
            },
            {
              "id": "vosk-small-ur-0.4",
              "name": "Vosk Urdu (Small)",
              "type": "VOSK_STT",
              "tier": "LOW",
              "sizeBytes": 49500000,
              "url": "$VOSK_BASE_URL/vosk-model-small-ur-0.4.zip",
              "sha256": "REPLACE_WITH_SHA256_VOSK_UR_SMALL",
              "minRamMb": 256,
              "license": "Apache-2.0",
              "quantization": "Kaldi Compact",
              "parameterCount": "49 MB",
              "languageCode": "ur",
              "languageName": "Urdu (اردو)",
              "description": "Offline Urdu acoustic and language model for local voice recognition.",
              "fileName": "vosk-model-small-ur-0.4.zip"
            },
            {
              "id": "vosk-small-ar-tn-0.1",
              "name": "Vosk Arabic (Small)",
              "type": "VOSK_STT",
              "tier": "LOW",
              "sizeBytes": 54000000,
              "url": "$VOSK_BASE_URL/vosk-model-small-ar-tn-0.1.zip",
              "sha256": "REPLACE_WITH_SHA256_VOSK_AR_SMALL",
              "minRamMb": 256,
              "license": "Apache-2.0",
              "quantization": "Kaldi Compact",
              "parameterCount": "54 MB",
              "languageCode": "ar",
              "languageName": "Arabic (العربية)",
              "description": "Compact offline Arabic speech recognition model.",
              "fileName": "vosk-model-small-ar-tn-0.1.zip"
            },
            {
              "id": "vosk-small-hi-0.22",
              "name": "Vosk Hindi (Small)",
              "type": "VOSK_STT",
              "tier": "LOW",
              "sizeBytes": 44000000,
              "url": "$VOSK_BASE_URL/vosk-model-small-hi-0.22.zip",
              "sha256": "REPLACE_WITH_SHA256_VOSK_HI_SMALL",
              "minRamMb": 256,
              "license": "Apache-2.0",
              "quantization": "Kaldi Compact",
              "parameterCount": "44 MB",
              "languageCode": "hi",
              "languageName": "Hindi (हिन्दी)",
              "description": "Compact offline Hindi speech recognition model.",
              "fileName": "vosk-model-small-hi-0.22.zip"
            },
            {
              "id": "vosk-small-es-0.42",
              "name": "Vosk Spanish (Small)",
              "type": "VOSK_STT",
              "tier": "LOW",
              "sizeBytes": 40500000,
              "url": "$VOSK_BASE_URL/vosk-model-small-es-0.42.zip",
              "sha256": "REPLACE_WITH_SHA256_VOSK_ES_SMALL",
              "minRamMb": 256,
              "license": "Apache-2.0",
              "quantization": "Kaldi Compact",
              "parameterCount": "40 MB",
              "languageCode": "es",
              "languageName": "Spanish (Español)",
              "description": "Compact offline Spanish speech recognition model.",
              "fileName": "vosk-model-small-es-0.42.zip"
            }
          ]
        }
    """.trimIndent()
}
