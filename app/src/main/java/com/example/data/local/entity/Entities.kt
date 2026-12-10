package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.BatchStatus
import com.example.domain.model.TaskStatus

@Entity(tableName = "prompt_lists")
data class PromptListEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "prompt_items",
    foreignKeys = [
        ForeignKey(
            entity = PromptListEntity::class,
            parentColumns = ["id"],
            childColumns = ["listId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("listId")]
)
data class PromptItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val listId: Long,
    val promptNumber: Int,
    val text: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "generation_jobs")
data class GenerationJobEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val listId: Long,
    val listName: String,
    val modelId: String,
    val aspectRatioLabel: String,
    val steps: Int,
    val concurrency: Int,
    val status: String = BatchStatus.IDLE.name,
    val totalCount: Int,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "generation_tasks",
    foreignKeys = [
        ForeignKey(
            entity = GenerationJobEntity::class,
            parentColumns = ["id"],
            childColumns = ["jobId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("jobId"), Index("status")]
)
data class GenerationTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val jobId: Long,
    val promptNumber: Int,
    val promptText: String,
    val aspectRatioLabel: String,
    val status: String = TaskStatus.PENDING.name,
    val imagePath: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val errorMessage: String? = null,
    val httpStatus: Int? = null,
    val retryCount: Int = 0,
    val durationMs: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
)

@Entity(tableName = "generated_images", indices = [Index("createdAt")])
data class GeneratedImageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val jobId: Long,
    val promptNumber: Int,
    val promptText: String,
    val modelId: String,
    val aspectRatioLabel: String,
    val filePath: String,
    val fileName: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long,
    val generationDurationMs: Long,
    val isSavedToDeviceGallery: Boolean = false,
    val isUpscaled: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
