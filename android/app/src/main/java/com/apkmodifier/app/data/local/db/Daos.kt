package com.apkmodifier.app.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RecentApkDao {
    @Query("SELECT * FROM recent_apks ORDER BY analyzedAtEpochMs DESC LIMIT 20")
    fun observeRecentApks(): Flow<List<RecentApkEntity>>

    @Query("SELECT * FROM recent_apks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): RecentApkEntity?

    @Query("SELECT * FROM recent_apks ORDER BY analyzedAtEpochMs DESC LIMIT 1")
    suspend fun getLatest(): RecentApkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RecentApkEntity)

    @Query("DELETE FROM recent_apks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM recent_apks")
    suspend fun clearAll()
}

@Dao
interface CachedModificationDao {
    @Query("SELECT * FROM cached_modifications ORDER BY isFeatured DESC, title ASC")
    fun observeAll(): Flow<List<CachedModificationEntity>>

    @Query("SELECT * FROM cached_modifications WHERE isFeatured = 1 ORDER BY title ASC")
    fun observeFeatured(): Flow<List<CachedModificationEntity>>

    @Query("SELECT * FROM cached_modifications WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<CachedModificationEntity?>

    @Query("SELECT * FROM cached_modifications WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CachedModificationEntity?

    @Query("SELECT COUNT(*) FROM cached_modifications WHERE isDownloadedOffline = 1")
    fun observeOfflineDownloadedCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<CachedModificationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CachedModificationEntity)

    @Query("UPDATE cached_modifications SET recipeJson = :recipeJson, isDownloadedOffline = :downloaded WHERE id = :id")
    suspend fun updateRecipePayload(id: String, recipeJson: String?, downloaded: Boolean)

    @Query("DELETE FROM cached_modifications WHERE isDownloadedOffline = 0 AND id NOT IN (:retainedIds)")
    suspend fun deleteRemovedRemoteEntries(retainedIds: List<String>)

    @Query("UPDATE cached_modifications SET recipeJson = NULL, isDownloadedOffline = 0")
    suspend fun clearDownloadedRecipes()

    @Query("DELETE FROM cached_modifications")
    suspend fun clearAll()
}

@Dao
interface ProcessingHistoryDao {
    @Query("SELECT * FROM processing_history ORDER BY finishedAtEpochMs DESC LIMIT 50")
    fun observeHistory(): Flow<List<ProcessingHistoryEntity>>

    @Query("SELECT * FROM processing_history WHERE runId = :runId LIMIT 1")
    suspend fun getByRunId(runId: String): ProcessingHistoryEntity?

    @Query("SELECT * FROM processing_history ORDER BY finishedAtEpochMs DESC LIMIT 1")
    suspend fun getLatest(): ProcessingHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ProcessingHistoryEntity)

    @Query("DELETE FROM processing_history")
    suspend fun clearAll()
}
