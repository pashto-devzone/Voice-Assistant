package com.example.data.llm

import com.example.domain.llm.LlmGenerationRequest
import com.example.domain.llm.LlmGenerationResult
import com.example.domain.llm.LlmLoadConfig
import com.example.domain.llm.LlmTokenEvent
import com.example.domain.llm.LocalLlmRuntime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Adapter stub for swapping in llama.cpp JNI for `.gguf` models without changing app callers.
 * Primary runtime is [MediaPipeLlmRuntime].
 */
@Singleton
class LlamaCppLlmRuntime @Inject constructor() : LocalLlmRuntime {

    override val backendName: String = "llama.cpp (GGUF Adapter)"
    private var loadedId: String? = null
    private var loadedPath: String? = null

    override val isLoaded: Boolean
        get() = loadedId != null && loadedPath != null

    override val loadedModelId: String?
        get() = loadedId

    override suspend fun loadModel(config: LlmLoadConfig): Result<Unit> = runCatching {
        val file = File(config.modelFilePath)
        require(file.exists() && file.isFile) { "GGUF model not found at ${config.modelFilePath}" }
        loadedId = config.modelId
        loadedPath = file.absolutePath
    }

    override fun generateStream(request: LlmGenerationRequest): Flow<LlmTokenEvent> = flow {
        emit(
            LlmTokenEvent.Failed(
                UnsupportedOperationException(
                    "GGUF native JNI backend is not bundled in this build; select a Gemma .task model for MediaPipe inference."
                )
            )
        )
    }

    override suspend fun generate(request: LlmGenerationRequest): Result<LlmGenerationResult> {
        return Result.failure(
            UnsupportedOperationException(
                "GGUF native JNI backend is not bundled in this build; select a Gemma .task model for MediaPipe inference."
            )
        )
    }

    override suspend fun unloadModel() {
        loadedId = null
        loadedPath = null
    }
}

@Singleton
class LocalLlmEngineCoordinator @Inject constructor(
    private val mediaPipeRuntime: MediaPipeLlmRuntime,
    private val llamaCppRuntime: LlamaCppLlmRuntime
) : LocalLlmRuntime {

    private var activeDelegate: LocalLlmRuntime = mediaPipeRuntime

    override val backendName: String
        get() = activeDelegate.backendName

    override val isLoaded: Boolean
        get() = activeDelegate.isLoaded

    override val loadedModelId: String?
        get() = activeDelegate.loadedModelId

    override suspend fun loadModel(config: LlmLoadConfig): Result<Unit> {
        val target = if (config.modelFilePath.endsWith(".gguf", ignoreCase = true)) {
            llamaCppRuntime
        } else {
            mediaPipeRuntime
        }
        if (activeDelegate !== target) {
            activeDelegate.unloadModel()
            activeDelegate = target
        }
        return activeDelegate.loadModel(config)
    }

    override fun generateStream(request: LlmGenerationRequest): Flow<LlmTokenEvent> =
        activeDelegate.generateStream(request)

    override suspend fun generate(request: LlmGenerationRequest): Result<LlmGenerationResult> =
        activeDelegate.generate(request)

    override suspend fun unloadModel() {
        activeDelegate.unloadModel()
    }
}
