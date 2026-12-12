package com.example.domain.llm

import kotlinx.coroutines.flow.Flow

/**
 * Runtime abstraction for on-device LLM inference.
 *
 * Phase 3 wires MediaPipe LLM Inference API (Gemma family) as the primary implementation behind
 * this interface, while allowing a llama.cpp JNI backend to be swapped in via Hilt bindings.
 */
interface LocalLlmRuntime {
    val backendName: String
    val isLoaded: Boolean
    val loadedModelId: String?

    suspend fun loadModel(config: LlmLoadConfig): Result<Unit>
    fun generateStream(request: LlmGenerationRequest): Flow<LlmTokenEvent>
    suspend fun generate(request: LlmGenerationRequest): Result<LlmGenerationResult>
    suspend fun unloadModel()
}

data class LlmLoadConfig(
    val modelId: String,
    val modelFilePath: String,
    val maxTokens: Int = 1024,
    val topK: Int = 40,
    val temperature: Float = 0.2f,
    val preferGpuDelegate: Boolean = true
)

data class LlmGenerationRequest(
    val systemPrompt: String,
    val userPrompt: String,
    val maxOutputTokens: Int = 256
)

sealed interface LlmTokenEvent {
    data class PartialToken(val text: String) : LlmTokenEvent
    data class Completed(val result: LlmGenerationResult) : LlmTokenEvent
    data class Failed(val error: Throwable) : LlmTokenEvent
}

data class LlmGenerationResult(
    val text: String,
    val promptTokens: Int,
    val outputTokens: Int,
    val latencyMs: Long
)
