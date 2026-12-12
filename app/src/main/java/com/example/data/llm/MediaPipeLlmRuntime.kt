package com.example.data.llm

import android.content.Context
import com.example.domain.llm.LlmGenerationRequest
import com.example.domain.llm.LlmGenerationResult
import com.example.domain.llm.LlmLoadConfig
import com.example.domain.llm.LlmTokenEvent
import com.example.domain.llm.LocalLlmRuntime
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaPipeLlmRuntime @Inject constructor(
    @ApplicationContext private val context: Context
) : LocalLlmRuntime {

    override val backendName: String = "MediaPipe LLM Inference (Gemma)"

    private val mutex = Mutex()
    private var llmInference: LlmInference? = null
    private var currentModelId: String? = null
    private var currentLoadConfig: LlmLoadConfig? = null

    override val isLoaded: Boolean
        get() = llmInference != null

    override val loadedModelId: String?
        get() = currentModelId

    override suspend fun loadModel(config: LlmLoadConfig): Result<Unit> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val modelFile = File(config.modelFilePath)
                require(modelFile.exists() && modelFile.isFile) {
                    "Model file missing at ${config.modelFilePath}"
                }

                if (currentModelId == config.modelId && llmInference != null) {
                    currentLoadConfig = config
                    return@runCatching
                }

                llmInference?.close()
                llmInference = null
                currentModelId = null

                val options = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(modelFile.absolutePath)
                    .setMaxTokens(config.maxTokens)
                    .setMaxTopK(config.topK)
                    .build()

                llmInference = LlmInference.createFromOptions(context, options)
                currentModelId = config.modelId
                currentLoadConfig = config
            }
        }
    }

    override fun generateStream(request: LlmGenerationRequest): Flow<LlmTokenEvent> = callbackFlow {
        val engine = llmInference
        if (engine == null) {
            trySend(LlmTokenEvent.Failed(IllegalStateException("Local language model is not loaded.")))
            close()
            return@callbackFlow
        }

        val startMs = System.currentTimeMillis()
        val accumulated = StringBuilder()
        val combinedPrompt = buildCombinedPrompt(request)
        val cfg = currentLoadConfig

        val session = try {
            val sessionOptions = LlmInferenceSession.LlmInferenceSessionOptions.builder()
                .setTopK(cfg?.topK ?: 40)
                .setTemperature(cfg?.temperature ?: 0.3f)
                .build()
            LlmInferenceSession.createFromOptions(engine, sessionOptions).also { s ->
                s.addQueryChunk(combinedPrompt)
                s.generateResponseAsync { partialResult, done ->
                    if (!partialResult.isNullOrEmpty()) {
                        accumulated.append(partialResult)
                        trySend(LlmTokenEvent.PartialToken(partialResult))
                    }
                    if (done) {
                        val text = accumulated.toString()
                        trySend(
                            LlmTokenEvent.Completed(
                                LlmGenerationResult(
                                    text = text,
                                    promptTokens = combinedPrompt.length / 4,
                                    outputTokens = (text.length / 4).coerceAtLeast(1),
                                    latencyMs = System.currentTimeMillis() - startMs
                                )
                            )
                        )
                        close()
                    }
                }
            }
        } catch (t: Throwable) {
            trySend(LlmTokenEvent.Failed(t))
            close(t)
            null
        }

        awaitClose {
            runCatching { session?.close() }
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun generate(request: LlmGenerationRequest): Result<LlmGenerationResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val engine = llmInference
                    ?: throw IllegalStateException("Local language model is not loaded.")
                val startMs = System.currentTimeMillis()
                val combinedPrompt = buildCombinedPrompt(request)
                val responseText = engine.generateResponse(combinedPrompt)
                LlmGenerationResult(
                    text = responseText,
                    promptTokens = combinedPrompt.length / 4,
                    outputTokens = (responseText.length / 4).coerceAtLeast(1),
                    latencyMs = System.currentTimeMillis() - startMs
                )
            }
        }

    override suspend fun unloadModel() = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching { llmInference?.close() }
            llmInference = null
            currentModelId = null
            currentLoadConfig = null
        }
    }

    private fun buildCombinedPrompt(request: LlmGenerationRequest): String = buildString {
        if (request.systemPrompt.isNotBlank()) {
            append(request.systemPrompt.trim())
            append("\n\n")
        }
        append(request.userPrompt.trim())
    }
}
