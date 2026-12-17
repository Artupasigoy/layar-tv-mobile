package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

enum class MediaType {
    IMAGE,
    VIDEO,
}

class MediaTypeConverter {
    @TypeConverter
    fun fromMediaType(value: MediaType): String = value.name

    @TypeConverter
    fun toMediaType(value: String): MediaType =
        runCatching { MediaType.valueOf(value) }.getOrDefault(MediaType.IMAGE)
}

@Entity(tableName = "media_items")
data class MediaItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val fileUri: String,
    val mediaType: MediaType,
    val sortOrder: Int,
    val isActive: Boolean = true,
    val fileSizeBytes: Long = 0L,
    val isBundledSample: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)
