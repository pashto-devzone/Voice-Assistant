package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ModelDownloadDao {
    @Query("SELECT * FROM model_downloads")
    fun observeAll(): Flow<List<ModelDownloadEntity>>

    @Query("SELECT * FROM model_downloads WHERE modelId = :modelId")
    fun observeById(modelId: String): Flow<ModelDownloadEntity?>

    @Query("SELECT * FROM model_downloads WHERE modelId = :modelId")
    suspend fun getById(modelId: String): ModelDownloadEntity?

    @Query("SELECT * FROM model_downloads")
    suspend fun getAll(): List<ModelDownloadEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ModelDownloadEntity)

    @Query("DELETE FROM model_downloads WHERE modelId = :modelId")
    suspend fun deleteById(modelId: String)

    @Query("DELETE FROM model_downloads WHERE status IN (:statuses)")
    suspend fun deleteByStatuses(statuses: List<String>)
}
