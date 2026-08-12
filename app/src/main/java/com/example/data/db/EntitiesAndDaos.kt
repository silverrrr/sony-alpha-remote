package com.example.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "shooting_presets")
data class PresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String,
    val iso: String,
    val shutterSpeed: String,
    val aperture: String,
    val exposureCompensation: String,
    val whiteBalance: String,
    val focusMode: String,
    val focusArea: String,
    val driveMode: String,
    val pictureProfile: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "gallery_media")
data class GalleryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val localUri: String,
    val cameraModel: String,
    val iso: String,
    val aperture: String,
    val shutterSpeed: String,
    val focalLength: String,
    val isRaw: Boolean,
    val fileSizeBytes: Long,
    val timestamp: Long = System.currentTimeMillis(),
    val focusX: Float = 0.5f,
    val focusY: Float = 0.4f,
    val focusAreaName: String = "AF-C 跟踪扩展点",
    val isEyeAfLocked: Boolean = true
)

@Dao
interface PresetDao {
    @Query("SELECT * FROM shooting_presets ORDER BY createdAt DESC")
    fun getAllPresets(): Flow<List<PresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPreset(preset: PresetEntity): Long

    @Query("DELETE FROM shooting_presets WHERE id = :id")
    suspend fun deletePresetById(id: Long)
}

@Dao
interface GalleryDao {
    @Query("SELECT * FROM gallery_media ORDER BY timestamp DESC")
    fun getAllGalleryMedia(): Flow<List<GalleryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMedia(media: GalleryEntity): Long

    @Query("DELETE FROM gallery_media WHERE id = :id")
    suspend fun deleteMediaById(id: Long)

    @Query("DELETE FROM gallery_media WHERE id IN (:ids)")
    suspend fun deleteMediaByIds(ids: List<Long>)
}
