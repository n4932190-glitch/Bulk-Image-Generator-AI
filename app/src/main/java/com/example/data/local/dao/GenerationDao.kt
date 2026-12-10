package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.GenerationJobEntity
import com.example.data.local.entity.GenerationTaskEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface GenerationDao {
    @Query("SELECT * FROM generation_jobs ORDER BY id DESC LIMIT 1")
    fun observeLatestJob(): Flow<GenerationJobEntity?>

    @Query("SELECT * FROM generation_jobs ORDER BY id DESC LIMIT 1")
    suspend fun getLatestJobOnce(): GenerationJobEntity?

    @Query("SELECT * FROM generation_jobs WHERE id = :jobId LIMIT 1")
    suspend fun getJobById(jobId: Long): GenerationJobEntity?

    @Query("SELECT * FROM generation_jobs WHERE id = :jobId LIMIT 1")
    fun observeJobById(jobId: Long): Flow<GenerationJobEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJob(job: GenerationJobEntity): Long

    @Query("UPDATE generation_jobs SET status = :status, updatedAt = :updatedAt WHERE id = :jobId")
    suspend fun updateJobStatus(
        jobId: Long,
        status: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTasks(tasks: List<GenerationTaskEntity>)

    @Query("SELECT * FROM generation_tasks WHERE jobId = :jobId ORDER BY promptNumber ASC, id ASC")
    fun observeTasksForJob(jobId: Long): Flow<List<GenerationTaskEntity>>

    @Query("SELECT * FROM generation_tasks WHERE jobId = :jobId ORDER BY promptNumber ASC, id ASC")
    suspend fun getTasksForJobOnce(jobId: Long): List<GenerationTaskEntity>

    @Query(
        "SELECT * FROM generation_tasks WHERE jobId = :jobId AND status = :status ORDER BY promptNumber ASC, id ASC"
    )
    suspend fun getTasksByStatus(jobId: Long, status: String): List<GenerationTaskEntity>

    @Query("UPDATE generation_tasks SET status = :status, errorMessage = :errorMessage WHERE id = :taskId")
    suspend fun updateTaskStatus(taskId: Long, status: String, errorMessage: String? = null)

    @Query(
        """
        UPDATE generation_tasks
        SET status = :status,
            imagePath = :imagePath,
            width = :width,
            height = :height,
            errorMessage = NULL,
            httpStatus = :httpStatus,
            durationMs = :durationMs,
            completedAt = :completedAt
        WHERE id = :taskId
        """
    )
    suspend fun markTaskCompleted(
        taskId: Long,
        status: String,
        imagePath: String,
        width: Int,
        height: Int,
        httpStatus: Int,
        durationMs: Long,
        completedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE generation_tasks
        SET status = :status,
            errorMessage = :errorMessage,
            httpStatus = :httpStatus,
            retryCount = retryCount + 1
        WHERE id = :taskId
        """
    )
    suspend fun markTaskFailed(
        taskId: Long,
        status: String,
        errorMessage: String,
        httpStatus: Int?
    )

    @Query("UPDATE generation_tasks SET status = 'PENDING', errorMessage = NULL WHERE jobId = :jobId AND status = 'FAILED'")
    suspend fun resetFailedTasksToPending(jobId: Long): Int

    @Query("UPDATE generation_tasks SET status = 'PENDING' WHERE jobId = :jobId AND status = 'GENERATING'")
    suspend fun resetInFlightTasksToPending(jobId: Long)

    @Query("UPDATE generation_tasks SET status = 'CANCELLED' WHERE jobId = :jobId AND (status = 'PENDING' OR status = 'GENERATING')")
    suspend fun cancelRemainingTasks(jobId: Long)
}
