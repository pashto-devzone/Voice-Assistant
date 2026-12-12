package com.example.data.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.local.db.DownloadStatusRecord
import com.example.data.local.db.ModelDownloadDao
import com.example.data.local.db.ModelDownloadEntity
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.registry.ModelRegistryRepository
import com.example.domain.capability.DeviceCapabilityChecker
import com.example.domain.model.ModelEntry
import com.example.domain.model.ModelType
import com.example.domain.model.StorageCheckResult
import com.example.domain.util.ByteFormatter
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

@HiltWorker
class ModelDownloadWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val okHttpClient: OkHttpClient,
    private val modelRegistryRepository: ModelRegistryRepository,
    private val modelDownloadDao: ModelDownloadDao,
    private val preferencesRepository: UserPreferencesRepository,
    private val deviceCapabilityChecker: DeviceCapabilityChecker,
    private val notificationHelper: DownloadNotificationHelper
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val modelId = inputData.getString(KEY_MODEL_ID) ?: return@withContext Result.failure()
        val model = modelRegistryRepository.findById(modelId) ?: return@withContext Result.failure()

        val prefs = preferencesRepository.getSnapshot()
        if (prefs.wifiOnlyDownloads && !isUnmeteredNetworkAvailable()) {
            markPaused(
                model = model,
                bytesDownloaded = currentPartialSize(model),
                reason = "Waiting for Wi-Fi connection"
            )
            return@withContext Result.retry()
        }

        val partialFile = partialFileFor(model)
        val finalFile = finalFileFor(model)
        partialFile.parentFile?.mkdirs()
        finalFile.parentFile?.mkdirs()

        // If the final verified file already exists and matches SHA-256, complete immediately
        if (finalFile.exists() && Sha256Verifier.verify(finalFile, model.sha256) is ChecksumResult.Verified) {
            markDownloaded(model, finalFile, model.sha256.lowercase())
            return@withContext Result.success()
        }

        var existingBytes = if (partialFile.exists()) partialFile.length() else 0L
        val existingRecord = modelDownloadDao.getById(model.id)

        // Check storage before requesting network bytes
        val expectedRemaining = (model.sizeBytes - existingBytes).coerceAtLeast(0L)
        val storageCheck = deviceCapabilityChecker.checkStorage(requiredBytes = expectedRemaining)
        if (storageCheck is StorageCheckResult.Insufficient) {
            val message = "Insufficient storage: need ${ByteFormatter.formatBytes(storageCheck.shortfallBytes)} more free space."
            markError(model, existingBytes, model.sizeBytes, message, canResume = existingBytes > 0L)
            notificationHelper.showFailed(model.id, model.name, message)
            return@withContext Result.failure()
        }

        setForeground(
            notificationHelper.createForegroundInfo(
                modelId = model.id,
                modelName = model.name,
                bytesDownloaded = existingBytes,
                totalBytes = model.sizeBytes,
                indeterminate = existingBytes == 0L
            )
        )

        val requestBuilder = Request.Builder().url(model.url)
        if (existingBytes > 0L) {
            requestBuilder.header("Range", "bytes=$existingBytes-")
            existingRecord?.eTag?.takeIf { it.isNotBlank() }?.let { tag ->
                requestBuilder.header("If-Range", tag)
            }
        }

        try {
            okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                val code = response.code

                // Handle 416 Range Not Satisfiable (partial file may already be complete)
                if (code == 416) {
                    if (partialFile.exists() && partialFile.length() > 0L) {
                        return@withContext verifyAndFinalize(model, partialFile, finalFile)
                    } else {
                        partialFile.delete()
                        return@withContext retryOrFail(model, 0L, model.sizeBytes, "Server rejected byte range (HTTP 416).")
                    }
                }

                if (code in 400..499 && code != 408 && code != 429) {
                    val message = when (code) {
                        404 -> "Model file not found at configured URL (HTTP 404). Update ModelRegistryConfig.kt."
                        401, 403 -> "Access denied by model host (HTTP $code)."
                        else -> "Download rejected by server (HTTP $code)."
                    }
                    markError(model, existingBytes, model.sizeBytes, message, canResume = existingBytes > 0L)
                    notificationHelper.showFailed(model.id, model.name, message)
                    return@withContext Result.failure()
                }

                if (!response.isSuccessful) {
                    return@withContext retryOrFail(
                        model = model,
                        bytesDownloaded = existingBytes,
                        totalBytes = model.sizeBytes,
                        reason = "Server error (HTTP $code). Retrying…"
                    )
                }

                val body = response.body ?: return@withContext retryOrFail(
                    model = model,
                    bytesDownloaded = existingBytes,
                    totalBytes = model.sizeBytes,
                    reason = "Empty response from server."
                )

                val isPartialContent = code == 206
                if (!isPartialContent && existingBytes > 0L) {
                    // Server ignored Range header and sent full file from byte 0
                    partialFile.delete()
                    existingBytes = 0L
                }

                val contentLength = body.contentLength().coerceAtLeast(0L)
                val totalBytes = when {
                    isPartialContent && contentLength > 0L -> existingBytes + contentLength
                    contentLength > 0L -> contentLength
                    else -> model.sizeBytes
                }
                val eTag = response.header("ETag") ?: existingRecord?.eTag

                var downloaded = existingBytes
                updateDownloadRecord(
                    model = model,
                    status = DownloadStatusRecord.DOWNLOADING,
                    bytesDownloaded = downloaded,
                    totalBytes = totalBytes,
                    eTag = eTag,
                    partialPath = partialFile.absolutePath,
                    canResume = true
                )

                val buffer = ByteArray(STREAM_BUFFER_SIZE)
                var lastUiUpdateMs = 0L

                body.byteStream().use { input ->
                    FileOutputStream(partialFile, isPartialContent).use { output ->
                        while (true) {
                            if (isStopped) {
                                output.flush()
                                handleWorkerStopped(model, partialFile, downloaded, totalBytes, eTag)
                                return@withContext Result.success()
                            }

                            if (preferencesRepository.getSnapshot().wifiOnlyDownloads && !isUnmeteredNetworkAvailable()) {
                                output.flush()
                                markPaused(model, downloaded, "Paused: waiting for Wi-Fi connection", totalBytes, eTag)
                                return@withContext Result.retry()
                            }

                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            if (now - lastUiUpdateMs >= PROGRESS_UPDATE_INTERVAL_MS) {
                                lastUiUpdateMs = now
                                updateDownloadRecord(
                                    model = model,
                                    status = DownloadStatusRecord.DOWNLOADING,
                                    bytesDownloaded = downloaded,
                                    totalBytes = totalBytes,
                                    eTag = eTag,
                                    partialPath = partialFile.absolutePath,
                                    canResume = true
                                )
                                notificationHelper.updateProgress(
                                    modelId = model.id,
                                    modelName = model.name,
                                    bytesDownloaded = downloaded,
                                    totalBytes = totalBytes
                                )
                            }
                        }
                        output.flush()
                    }
                }

                return@withContext verifyAndFinalize(model, partialFile, finalFile, eTag)
            }
        } catch (io: IOException) {
            val savedBytes = if (partialFile.exists()) partialFile.length() else existingBytes
            val message = io.localizedMessage ?: "Network interrupted"
            return@withContext retryOrFail(
                model = model,
                bytesDownloaded = savedBytes,
                totalBytes = model.sizeBytes,
                reason = "Connection lost ($message)."
            )
        } catch (t: Throwable) {
            val savedBytes = if (partialFile.exists()) partialFile.length() else existingBytes
            val message = t.localizedMessage ?: "Unexpected download error"
            markError(model, savedBytes, model.sizeBytes, message, canResume = savedBytes > 0L)
            notificationHelper.showFailed(model.id, model.name, message)
            return@withContext Result.failure()
        }
    }

    private suspend fun verifyAndFinalize(
        model: ModelEntry,
        partialFile: File,
        finalFile: File,
        eTag: String? = null
    ): Result {
        val finalBytes = partialFile.length()
        updateDownloadRecord(
            model = model,
            status = DownloadStatusRecord.VERIFYING,
            bytesDownloaded = finalBytes,
            totalBytes = finalBytes,
            eTag = eTag,
            partialPath = partialFile.absolutePath,
            canResume = false
        )
        notificationHelper.updateProgress(
            modelId = model.id,
            modelName = model.name,
            bytesDownloaded = finalBytes,
            totalBytes = finalBytes,
            verifying = true
        )

        return when (val checksum = Sha256Verifier.verify(partialFile, model.sha256)) {
            is ChecksumResult.Verified -> {
                if (finalFile.exists()) finalFile.deleteRecursively()
                val moved = partialFile.renameTo(finalFile)
                if (!moved) {
                    partialFile.copyTo(finalFile, overwrite = true)
                    partialFile.delete()
                }
                val resolvedTarget = if (model.fileName.endsWith(".zip", ignoreCase = true)) {
                    val voskDir = File(applicationContext.filesDir, "${MODELS_DIR}/vosk/${model.id}")
                    ZipModelExtractor.extractSafely(finalFile, voskDir)
                    finalFile.delete()
                    voskDir
                } else {
                    finalFile
                }
                markDownloaded(model, resolvedTarget, checksum.actualSha256, finalBytes)
                notificationHelper.showCompleted(model.id, model.name)
                Result.success()
            }

            is ChecksumResult.Mismatch -> {
                partialFile.delete()
                val msg = "SHA-256 verification failed. Expected ${checksum.expected.take(12)}…, got ${checksum.actual.take(12)}…."
                markError(model, 0L, model.sizeBytes, msg, canResume = false)
                notificationHelper.showFailed(model.id, model.name, msg)
                Result.failure()
            }

            is ChecksumResult.NotConfigured -> {
                partialFile.delete()
                val msg = "SHA-256 checksum is not configured in ModelRegistryConfig.kt (downloaded file SHA-256: ${checksum.actualSha256.take(16)}…)."
                markError(model, 0L, model.sizeBytes, msg, canResume = false)
                notificationHelper.showFailed(model.id, model.name, msg)
                Result.failure()
            }
        }
    }

    private suspend fun handleWorkerStopped(
        model: ModelEntry,
        partialFile: File,
        bytesDownloaded: Long,
        totalBytes: Long,
        eTag: String?
    ) {
        val current = modelDownloadDao.getById(model.id)
        when (current?.status) {
            DownloadStatusRecord.NOT_DOWNLOADED.name, null -> {
                partialFile.delete()
                notificationHelper.cancelNotification(model.id)
            }
            DownloadStatusRecord.PAUSED.name -> {
                updateDownloadRecord(
                    model = model,
                    status = DownloadStatusRecord.PAUSED,
                    bytesDownloaded = bytesDownloaded,
                    totalBytes = totalBytes,
                    eTag = eTag,
                    partialPath = partialFile.absolutePath,
                    canResume = true
                )
                notificationHelper.cancelNotification(model.id)
            }
            else -> {
                markPaused(model, bytesDownloaded, "Download interrupted", totalBytes, eTag)
                notificationHelper.cancelNotification(model.id)
            }
        }
    }

    private suspend fun retryOrFail(
        model: ModelEntry,
        bytesDownloaded: Long,
        totalBytes: Long,
        reason: String
    ): Result {
        return if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
            markPaused(
                model = model,
                bytesDownloaded = bytesDownloaded,
                reason = "$reason Retrying automatically (${runAttemptCount + 1}/$MAX_RETRY_ATTEMPTS)…",
                totalBytes = totalBytes
            )
            Result.retry()
        } else {
            markError(model, bytesDownloaded, totalBytes, reason, canResume = bytesDownloaded > 0L)
            notificationHelper.showFailed(model.id, model.name, reason)
            Result.failure()
        }
    }

    private suspend fun markDownloaded(
        model: ModelEntry,
        target: File,
        sha256: String,
        reportedSizeBytes: Long = if (target.isFile) target.length() else directorySize(target)
    ) {
        modelDownloadDao.upsert(
            ModelDownloadEntity(
                modelId = model.id,
                status = DownloadStatusRecord.DOWNLOADED.name,
                bytesDownloaded = reportedSizeBytes,
                totalBytes = reportedSizeBytes,
                partialFilePath = null,
                localFilePath = target.absolutePath,
                verifiedSha256 = sha256,
                errorMessage = null,
                canResume = false,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
        val prefs = preferencesRepository.getSnapshot()
        when (model.type) {
            ModelType.LLM -> if (prefs.activeLlmModelId == null) {
                preferencesRepository.setActiveLlmModelId(model.id)
            }
            ModelType.VOSK_STT -> if (prefs.activeVoskModelId == null) {
                preferencesRepository.setActiveVoskModelId(model.id)
            }
        }
    }

    private fun directorySize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private suspend fun markPaused(
        model: ModelEntry,
        bytesDownloaded: Long,
        reason: String?,
        totalBytes: Long = model.sizeBytes,
        eTag: String? = null
    ) {
        modelDownloadDao.upsert(
            ModelDownloadEntity(
                modelId = model.id,
                status = DownloadStatusRecord.PAUSED.name,
                bytesDownloaded = bytesDownloaded,
                totalBytes = totalBytes,
                eTag = eTag,
                partialFilePath = partialFileFor(model).absolutePath,
                errorMessage = reason,
                canResume = bytesDownloaded > 0L,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    private suspend fun markError(
        model: ModelEntry,
        bytesDownloaded: Long,
        totalBytes: Long,
        message: String,
        canResume: Boolean
    ) {
        modelDownloadDao.upsert(
            ModelDownloadEntity(
                modelId = model.id,
                status = DownloadStatusRecord.ERROR.name,
                bytesDownloaded = bytesDownloaded,
                totalBytes = totalBytes,
                partialFilePath = if (canResume) partialFileFor(model).absolutePath else null,
                errorMessage = message,
                canResume = canResume,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    private suspend fun updateDownloadRecord(
        model: ModelEntry,
        status: DownloadStatusRecord,
        bytesDownloaded: Long,
        totalBytes: Long,
        eTag: String?,
        partialPath: String?,
        canResume: Boolean
    ) {
        modelDownloadDao.upsert(
            ModelDownloadEntity(
                modelId = model.id,
                status = status.name,
                bytesDownloaded = bytesDownloaded,
                totalBytes = totalBytes,
                eTag = eTag,
                partialFilePath = partialPath,
                localFilePath = null,
                verifiedSha256 = null,
                errorMessage = null,
                canResume = canResume,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    private fun partialFileFor(model: ModelEntry): File =
        File(applicationContext.filesDir, "$MODELS_DIR/$PARTIAL_DIR/${model.fileName}.part")

    private fun finalFileFor(model: ModelEntry): File =
        File(applicationContext.filesDir, "$MODELS_DIR/${model.fileName}")

    private fun currentPartialSize(model: ModelEntry): Long {
        val file = partialFileFor(model)
        return if (file.exists()) file.length() else 0L
    }

    private fun isUnmeteredNetworkAvailable(): Boolean {
        val cm = applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    companion object {
        const val KEY_MODEL_ID = "key_model_id"
        const val MODELS_DIR = "models"
        const val PARTIAL_DIR = "partial"
        private const val STREAM_BUFFER_SIZE = 32 * 1024
        private const val PROGRESS_UPDATE_INTERVAL_MS = 450L
        private const val MAX_RETRY_ATTEMPTS = 4
    }
}
