package com.example.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class DownloadStatusRecord {
    NOT_DOWNLOADED,
    QUEUED,
    DOWNLOADING,
    PAUSED,
    VERIFYING,
    DOWNLOADED,
    ERROR
}

@Entity(tableName = "model_downloads")
data class ModelDownloadEntity(
    @PrimaryKey val modelId: String,
    val status: String,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val eTag: String? = null,
    val partialFilePath: String? = null,
    val localFilePath: String? = null,
    val verifiedSha256: String? = null,
    val errorMessage: String? = null,
    val canResume: Boolean = false,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)
