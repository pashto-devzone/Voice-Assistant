package com.example.data.download

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.local.db.DownloadStatusRecord
import com.example.data.local.db.ModelDownloadDao
import com.example.data.local.db.ModelDownloadEntity
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.registry.ModelRegistryRepository
import com.example.domain.capability.DeviceCapabilityChecker
import com.example.domain.model.DeviceCapabilities
import com.example.domain.model.ModelEntry
import com.example.domain.model.ModelInstallState
import com.example.domain.model.ModelType
import com.example.domain.model.ModelWithStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ModelDownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val workManager: WorkManager,
    private val modelDownloadDao: ModelDownloadDao,
    private val modelRegistryRepository: ModelRegistryRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val capabilityChecker: DeviceCapabilityChecker,
    private val notificationHelper: DownloadNotificationHelper
) {
    fun observeModels(capabilities: DeviceCapabilities): Flow<List<ModelWithStatus>> {
        return combine(
            modelDownloadDao.observeAll(),
            preferencesRepository.preferencesFlow
        ) { records, prefs ->
            val recordMap = records.associateBy { it.modelId }
            val recommendedLlmId = modelRegistryRepository.recommendedLlmForTier(capabilities.tier).id
            val recommendedVoskId = modelRegistryRepository.recommendedVoskForLanguage(prefs.preferredLanguageCode).id

            modelRegistryRepository.getAllModels().map { entry ->
                val record = recordMap[entry.id]
                val installState = mapInstallState(record)
                val isActive = when (entry.type) {
                    ModelType.LLM -> prefs.activeLlmModelId == entry.id
                    ModelType.VOSK_STT -> prefs.activeVoskModelId == entry.id
                }
                val isRecommended = entry.id == recommendedLlmId || entry.id == recommendedVoskId
                val exceedsRam = modelRegistryRepository.exceedsDeviceRam(entry, capabilities)

                ModelWithStatus(
                    entry = entry,
                    installState = installState,
                    isActive = isActive,
                    isRecommendedForDevice = isRecommended,
                    exceedsDeviceRam = exceedsRam
                )
            }
        }
    }

    suspend fun enqueueDownload(modelId: String) {
        val model = modelRegistryRepository.findById(modelId) ?: return
        val prefs = preferencesRepository.getSnapshot()
        val existing = modelDownloadDao.getById(modelId)

        val partialFile = partialFileFor(model)
        val existingBytes = if (partialFile.exists()) partialFile.length() else 0L

        modelDownloadDao.upsert(
            ModelDownloadEntity(
                modelId = model.id,
                status = DownloadStatusRecord.QUEUED.name,
                bytesDownloaded = existingBytes,
                totalBytes = existing?.totalBytes?.takeIf { it > 0L } ?: model.sizeBytes,
                eTag = existing?.eTag,
                partialFilePath = partialFile.absolutePath,
                errorMessage = null,
                canResume = existingBytes > 0L,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(
                if (prefs.wifiOnlyDownloads) NetworkType.UNMETERED else NetworkType.CONNECTED
            )
            .setRequiresStorageNotLow(true)
            .build()

        val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
            .setInputData(workDataOf(ModelDownloadWorker.KEY_MODEL_ID to model.id))
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .addTag(TAG_MODEL_DOWNLOAD)
            .build()

        workManager.enqueueUniqueWork(
            uniqueWorkName(model.id),
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    suspend fun enqueueBundle(modelIds: List<String>) {
        modelIds.distinct().forEach { enqueueDownload(it) }
    }

    suspend fun pauseDownload(modelId: String) {
        val model = modelRegistryRepository.findById(modelId) ?: return
        val partial = partialFileFor(model)
        val downloaded = if (partial.exists()) partial.length() else 0L
        val existing = modelDownloadDao.getById(modelId)

        modelDownloadDao.upsert(
            ModelDownloadEntity(
                modelId = modelId,
                status = DownloadStatusRecord.PAUSED.name,
                bytesDownloaded = downloaded,
                totalBytes = existing?.totalBytes?.takeIf { it > 0L } ?: model.sizeBytes,
                eTag = existing?.eTag,
                partialFilePath = partial.absolutePath,
                errorMessage = "Paused by user",
                canResume = downloaded > 0L,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
        workManager.cancelUniqueWork(uniqueWorkName(modelId))
        notificationHelper.cancelNotification(modelId)
    }

    suspend fun resumeDownload(modelId: String) {
        enqueueDownload(modelId)
    }

    suspend fun cancelDownload(modelId: String) {
        val model = modelRegistryRepository.findById(modelId)
        workManager.cancelUniqueWork(uniqueWorkName(modelId))
        notificationHelper.cancelNotification(modelId)
        modelDownloadDao.deleteById(modelId)
        if (model != null) {
            partialFileFor(model).delete()
        }
    }

    suspend fun deleteModel(modelId: String) = withContext(Dispatchers.IO) {
        val model = modelRegistryRepository.findById(modelId) ?: return@withContext
        workManager.cancelUniqueWork(uniqueWorkName(modelId))
        notificationHelper.cancelNotification(modelId)
        finalFileFor(model).deleteRecursively()
        voskDirFor(model).deleteRecursively()
        partialFileFor(model).delete()
        modelDownloadDao.deleteById(modelId)

        val prefs = preferencesRepository.getSnapshot()
        if (prefs.activeLlmModelId == modelId) {
            preferencesRepository.setActiveLlmModelId(null)
        }
        if (prefs.activeVoskModelId == modelId) {
            preferencesRepository.setActiveVoskModelId(null)
        }
    }

    suspend fun setActiveModel(modelId: String): Boolean {
        val model = modelRegistryRepository.findById(modelId) ?: return false
        val record = modelDownloadDao.getById(modelId)
        val path = record?.localFilePath?.let { File(it) }
        val exists = path?.exists() == true || finalFileFor(model).exists() || voskDirFor(model).exists()
        if (record?.status != DownloadStatusRecord.DOWNLOADED.name || !exists) {
            return false
        }
        when (model.type) {
            ModelType.LLM -> preferencesRepository.setActiveLlmModelId(model.id)
            ModelType.VOSK_STT -> {
                preferencesRepository.setActiveVoskModelId(model.id)
                preferencesRepository.setPreferredLanguageCode(model.languageCode)
            }
        }
        return true
    }

    suspend fun clearPartialDownloads(): Long = withContext(Dispatchers.IO) {
        val partialDir = File(context.filesDir, "${ModelDownloadWorker.MODELS_DIR}/${ModelDownloadWorker.PARTIAL_DIR}")
        var freed = 0L
        if (partialDir.exists()) {
            partialDir.listFiles()?.forEach { file ->
                freed += file.length()
                file.delete()
            }
        }
        modelDownloadDao.deleteByStatuses(
            listOf(
                DownloadStatusRecord.PAUSED.name,
                DownloadStatusRecord.ERROR.name,
                DownloadStatusRecord.QUEUED.name
            )
        )
        freed
    }

    suspend fun totalInstalledStorageBytes(): Long = withContext(Dispatchers.IO) {
        val modelsDir = File(context.filesDir, ModelDownloadWorker.MODELS_DIR)
        if (!modelsDir.exists()) return@withContext 0L
        modelsDir.walkTopDown()
            .filter { it.isFile && !it.absolutePath.contains("/${ModelDownloadWorker.PARTIAL_DIR}/") }
            .sumOf { it.length() }
    }

    /**
     * Reconciles Room download rows against actual files and WorkManager state on startup so
     * process death or unexpected OS kills never leave stale "Downloading" spinners.
     */
    suspend fun reconcileOnStartup() = withContext(Dispatchers.IO) {
        val records = modelDownloadDao.getAll()
        for (record in records) {
            val model = modelRegistryRepository.findById(record.modelId) ?: continue
            val finalTarget = record.localFilePath?.let { File(it) } ?: finalFileFor(model)
            val partialFile = partialFileFor(model)

            when (record.status) {
                DownloadStatusRecord.DOWNLOADED.name -> {
                    if (!finalTarget.exists()) {
                        modelDownloadDao.deleteById(record.modelId)
                    }
                }
                DownloadStatusRecord.DOWNLOADING.name,
                DownloadStatusRecord.VERIFYING.name,
                DownloadStatusRecord.QUEUED.name -> {
                    val workInfos = workManager.getWorkInfosForUniqueWork(uniqueWorkName(record.modelId)).get()
                    val isRunningOrScheduled = workInfos.any {
                        it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED
                    }
                    if (!isRunningOrScheduled) {
                        val partialLen = if (partialFile.exists()) partialFile.length() else 0L
                        if (partialLen > 0L) {
                            modelDownloadDao.upsert(
                                record.copy(
                                    status = DownloadStatusRecord.PAUSED.name,
                                    bytesDownloaded = partialLen,
                                    canResume = true,
                                    errorMessage = "Download interrupted — tap Resume to continue.",
                                    updatedAtEpochMs = System.currentTimeMillis()
                                )
                            )
                        } else {
                            modelDownloadDao.deleteById(record.modelId)
                        }
                    }
                }
            }
        }
    }

    private fun mapInstallState(record: ModelDownloadEntity?): ModelInstallState {
        if (record == null) return ModelInstallState.NotDownloaded
        return when (record.status) {
            DownloadStatusRecord.QUEUED.name -> ModelInstallState.Queued
            DownloadStatusRecord.DOWNLOADING.name -> ModelInstallState.Downloading(
                bytesDownloaded = record.bytesDownloaded,
                totalBytes = record.totalBytes
            )
            DownloadStatusRecord.PAUSED.name -> ModelInstallState.Paused(
                bytesDownloaded = record.bytesDownloaded,
                totalBytes = record.totalBytes,
                reason = record.errorMessage
            )
            DownloadStatusRecord.VERIFYING.name -> ModelInstallState.Verifying
            DownloadStatusRecord.DOWNLOADED.name -> {
                val path = record.localFilePath
                if (path != null && File(path).exists()) {
                    ModelInstallState.Downloaded(
                        localFilePath = path,
                        verifiedSha256 = record.verifiedSha256.orEmpty(),
                        sizeBytes = record.totalBytes,
                        verifiedAtEpochMs = record.updatedAtEpochMs
                    )
                } else {
                    ModelInstallState.NotDownloaded
                }
            }
            DownloadStatusRecord.ERROR.name -> ModelInstallState.Error(
                message = record.errorMessage ?: "Download failed",
                bytesDownloaded = record.bytesDownloaded,
                totalBytes = record.totalBytes,
                canResume = record.canResume
            )
            else -> ModelInstallState.NotDownloaded
        }
    }

    private fun partialFileFor(model: ModelEntry): File =
        File(context.filesDir, "${ModelDownloadWorker.MODELS_DIR}/${ModelDownloadWorker.PARTIAL_DIR}/${model.fileName}.part")

    private fun finalFileFor(model: ModelEntry): File =
        File(context.filesDir, "${ModelDownloadWorker.MODELS_DIR}/${model.fileName}")

    private fun voskDirFor(model: ModelEntry): File =
        File(context.filesDir, "${ModelDownloadWorker.MODELS_DIR}/vosk/${model.id}")

    private fun uniqueWorkName(modelId: String): String = "model_download_$modelId"

    companion object {
        const val TAG_MODEL_DOWNLOAD = "voice_agent_model_download"
    }
}
