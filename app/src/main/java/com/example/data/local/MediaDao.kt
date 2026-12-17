package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaDao {
    @Query("SELECT * FROM media_items ORDER BY sortOrder ASC, id ASC")
    fun observeAllMedia(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllMediaSnapshot(): List<MediaItemEntity>

    @Query("SELECT * FROM media_items WHERE isActive = 1 ORDER BY sortOrder ASC, id ASC")
    fun observeActiveMedia(): Flow<List<MediaItemEntity>>

    @Query("SELECT COUNT(*) FROM media_items")
    suspend fun getMediaCount(): Int

    @Query("SELECT MAX(sortOrder) FROM media_items")
    suspend fun getMaxSortOrder(): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: MediaItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<MediaItemEntity>)

    @Update
    suspend fun update(item: MediaItemEntity)

    @Update
    suspend fun updateAll(items: List<MediaItemEntity>)

    @Delete
    suspend fun delete(item: MediaItemEntity)
}
