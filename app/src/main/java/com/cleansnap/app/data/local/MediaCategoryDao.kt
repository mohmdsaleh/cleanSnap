package com.cleansnap.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaCategoryDao {

    @Query("SELECT * FROM media_categories")
    fun observeAll(): Flow<List<MediaCategoryEntity>>

    @Query("SELECT * FROM media_categories")
    suspend fun getAll(): List<MediaCategoryEntity>

    @Query("SELECT * FROM media_categories WHERE mediaId IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<MediaCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<MediaCategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: MediaCategoryEntity)

    @Query("DELETE FROM media_categories WHERE mediaId IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM media_categories")
    suspend fun clearAll()
}
