package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.GeneratedImageEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface GalleryDao {
    @Query("SELECT * FROM generated_images ORDER BY createdAt DESC, id DESC")
    fun observeAllImages(): Flow<List<GeneratedImageEntity>>

    @Query("SELECT * FROM generated_images ORDER BY createdAt DESC, id DESC")
    suspend fun getAllImagesOnce(): List<GeneratedImageEntity>

    @Query("SELECT * FROM generated_images WHERE id IN (:ids) ORDER BY promptNumber ASC, id ASC")
    suspend fun getImagesByIds(ids: List<Long>): List<GeneratedImageEntity>

    @Query("SELECT * FROM generated_images WHERE id = :id LIMIT 1")
    suspend fun getImageById(id: Long): GeneratedImageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertImage(image: GeneratedImageEntity): Long

    @Query("UPDATE generated_images SET isSavedToDeviceGallery = :saved WHERE id = :id")
    suspend fun markSavedToDeviceGallery(id: Long, saved: Boolean = true)

    @Query(
        """
        UPDATE generated_images
        SET filePath = :filePath,
            fileName = :fileName,
            width = :width,
            height = :height,
            fileSizeBytes = :fileSizeBytes,
            isUpscaled = 1
        WHERE id = :id
        """
    )
    suspend fun updateAfterUpscale(
        id: Long,
        filePath: String,
        fileName: String,
        width: Int,
        height: Int,
        fileSizeBytes: Long
    )

    @Query("DELETE FROM generated_images WHERE id IN (:ids)")
    suspend fun deleteImagesByIds(ids: List<Long>)

    @Query("DELETE FROM generated_images WHERE id = :id")
    suspend fun deleteImageById(id: Long)
}
