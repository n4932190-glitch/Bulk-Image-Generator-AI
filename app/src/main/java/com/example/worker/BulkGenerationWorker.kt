package com.example.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.BulkImageApplication
import com.example.R
import com.example.data.local.entity.GeneratedImageEntity
import com.example.data.remote.GenerationResult
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.BatchStatus
import com.example.domain.model.TaskStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger

class BulkGenerationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    override suspend fun doWork(): Result {
        val jobId = inputData.getLong(KEY_JOB_ID, -1L)
        if (jobId <= 0L) return Result.failure()

        val container = (applicationContext as BulkImageApplication).container
        val generationDao = container.database.generationDao()
        val galleryDao = container.database.galleryDao()
        val settingsRepo = container.settingsRepository
        val workerClient = container.cloudflareWorkerClient
        val storageManager = container.imageStorageManager

        val job = generationDao.getJobById(jobId) ?: return Result.failure()
        if (job.status == BatchStatus.CANCELLED.name || job.status == BatchStatus.PAUSED.name) {
            return Result.success()
        }

        // Recover any task left in GENERATING if process was interrupted
        generationDao.resetInFlightTasksToPending(jobId)

        val settings = settingsRepo.getSettingsSnapshot()
        if (!settings.isBackendConfigured) {
            val pending = generationDao.getTasksByStatus(jobId, TaskStatus.PENDING.name)
            pending.forEach { task ->
                generationDao.markTaskFailed(
                    taskId = task.id,
                    status = TaskStatus.FAILED.name,
                    errorMessage = "Cloudflare Worker URL is not configured. Open Settings to add your HTTPS Worker URL.",
                    httpStatus = null
                )
            }
            generationDao.updateJobStatus(jobId, BatchStatus.PAUSED.name)
            return Result.failure()
        }

        val pendingTasks = generationDao.getTasksByStatus(jobId, TaskStatus.PENDING.name)
        if (pendingTasks.isEmpty()) {
            generationDao.updateJobStatus(jobId, BatchStatus.COMPLETED.name)
            return Result.success()
        }

        val allTasksInitial = generationDao.getTasksForJobOnce(jobId)
        val initialCompleted = allTasksInitial.count { it.status == TaskStatus.COMPLETED.name }
        val completedCounter = AtomicInteger(initialCompleted)
        val totalCount = job.totalCount.coerceAtLeast(allTasksInitial.size)

        trySetForeground(completedCounter.get(), totalCount)

        val aspectRatio = AspectRatioOption.fromLabel(job.aspectRatioLabel)
        val semaphore = Semaphore(job.concurrency.coerceIn(1, 3))

        try {
            coroutineScope {
                pendingTasks.map { task ->
                    async {
                        semaphore.withPermit {
                            if (isStopped) return@withPermit
                            val latestJob = generationDao.getJobById(jobId)
                            if (latestJob == null || latestJob.status != BatchStatus.RUNNING.name) {
                                return@withPermit
                            }

                            generationDao.updateTaskStatus(task.id, TaskStatus.GENERATING.name, null)

                            var attempt = 0
                            var finalResult: GenerationResult? = null
                            while (attempt <= MAX_RATE_LIMIT_RETRIES && !isStopped) {
                                val currentJobState = generationDao.getJobById(jobId)?.status
                                if (currentJobState != BatchStatus.RUNNING.name) {
                                    generationDao.updateTaskStatus(task.id, TaskStatus.PENDING.name, null)
                                    return@withPermit
                                }

                                val result = workerClient.generateImage(
                                    backendUrl = settings.backendUrl,
                                    prompt = task.promptText,
                                    aspectRatio = aspectRatio,
                                    steps = job.steps,
                                    timeoutSeconds = settings.timeoutSeconds
                                )

                                if (result is GenerationResult.Failure &&
                                    result.isRateLimited &&
                                    attempt < MAX_RATE_LIMIT_RETRIES
                                ) {
                                    val waitSeconds = (result.retryAfterSeconds ?: 10).coerceIn(2, 30)
                                    generationDao.updateTaskStatus(
                                        task.id,
                                        TaskStatus.GENERATING.name,
                                        "Rate limited (429). Retrying in ${waitSeconds}s..."
                                    )
                                    delay(waitSeconds * 1000L)
                                    attempt++
                                } else {
                                    finalResult = result
                                    break
                                }
                            }

                            val postCheckStatus = generationDao.getJobById(jobId)?.status
                            if (isStopped || postCheckStatus != BatchStatus.RUNNING.name) {
                                if (finalResult is GenerationResult.Success) {
                                    // Preserve completed image even if pause/stop happened right as response arrived
                                    saveSuccess(
                                        jobId = jobId,
                                        task = task,
                                        jobModelId = job.modelId,
                                        result = finalResult,
                                        autoSaveToGallery = settings.autoSaveToGallery,
                                        storageManager = storageManager,
                                        generationDao = generationDao,
                                        galleryDao = galleryDao
                                    )
                                } else {
                                    generationDao.updateTaskStatus(task.id, TaskStatus.PENDING.name, null)
                                }
                                return@withPermit
                            }

                            when (val resolved = finalResult) {
                                is GenerationResult.Success -> {
                                    saveSuccess(
                                        jobId = jobId,
                                        task = task,
                                        jobModelId = job.modelId,
                                        result = resolved,
                                        autoSaveToGallery = settings.autoSaveToGallery,
                                        storageManager = storageManager,
                                        generationDao = generationDao,
                                        galleryDao = galleryDao
                                    )
                                    val doneCount = completedCounter.incrementAndGet()
                                    trySetForeground(doneCount, totalCount)
                                }

                                is GenerationResult.Failure -> {
                                    generationDao.markTaskFailed(
                                        taskId = task.id,
                                        status = TaskStatus.FAILED.name,
                                        errorMessage = resolved.errorMessage,
                                        httpStatus = resolved.httpStatus
                                    )
                                }

                                null -> {
                                    generationDao.updateTaskStatus(task.id, TaskStatus.PENDING.name, null)
                                }
                            }
                        }
                    }
                }.awaitAll()
            }
        } catch (ce: CancellationException) {
            generationDao.resetInFlightTasksToPending(jobId)
            throw ce
        }

        val finalJob = generationDao.getJobById(jobId)
        if (finalJob != null && finalJob.status == BatchStatus.RUNNING.name) {
            val remainingPending = generationDao.getTasksByStatus(jobId, TaskStatus.PENDING.name)
            val nextStatus = if (remainingPending.isEmpty()) {
                BatchStatus.COMPLETED.name
            } else {
                BatchStatus.PAUSED.name
            }
            generationDao.updateJobStatus(jobId, nextStatus)
        }

        return Result.success()
    }

    private suspend fun saveSuccess(
        jobId: Long,
        task: com.example.data.local.entity.GenerationTaskEntity,
        jobModelId: String,
        result: GenerationResult.Success,
        autoSaveToGallery: Boolean,
        storageManager: com.example.data.storage.ImageStorageManager,
        generationDao: com.example.data.local.dao.GenerationDao,
        galleryDao: com.example.data.local.dao.GalleryDao
    ) {
        val (file, fileName) = storageManager.saveGeneratedImageLocally(
            jobId = jobId,
            promptNumber = task.promptNumber,
            promptText = task.promptText,
            bytes = result.bytes,
            mimeType = result.mimeType
        )
        generationDao.markTaskCompleted(
            taskId = task.id,
            status = TaskStatus.COMPLETED.name,
            imagePath = file.absolutePath,
            width = result.width,
            height = result.height,
            httpStatus = result.httpStatus,
            durationMs = result.durationMs
        )
        val imageEntity = GeneratedImageEntity(
            jobId = jobId,
            promptNumber = task.promptNumber,
            promptText = task.promptText,
            modelId = jobModelId,
            aspectRatioLabel = task.aspectRatioLabel,
            filePath = file.absolutePath,
            fileName = fileName,
            mimeType = result.mimeType,
            width = result.width,
            height = result.height,
            fileSizeBytes = result.bytes.size.toLong(),
            generationDurationMs = result.durationMs
        )
        val insertedId = galleryDao.insertImage(imageEntity)
        if (autoSaveToGallery) {
            val saved = storageManager.saveImageToDeviceGallery(imageEntity.copy(id = insertedId))
            if (saved.isSuccess) {
                galleryDao.markSavedToDeviceGallery(insertedId, true)
            }
        }
    }

    private suspend fun trySetForeground(completed: Int, total: Int) {
        try {
            setForeground(createForegroundInfo(completed, total))
        } catch (_: Exception) {
            // Do not crash batch if notification permission or foreground promotion is restricted
        }
    }

    private fun createForegroundInfo(completed: Int, total: Int): ForegroundInfo {
        val channelId = applicationContext.getString(R.string.notification_channel_id)
        ensureChannel(channelId)

        val cancelIntent = WorkManager.getInstance(applicationContext)
            .createCancelPendingIntent(id)

        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setContentTitle(applicationContext.getString(R.string.app_name))
            .setContentText("Generating images: $completed / $total")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(total.coerceAtLeast(1), completed.coerceAtMost(total), false)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Pause", cancelIntent)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureChannel(channelId: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val existing = notificationManager.getNotificationChannel(channelId)
            if (existing == null) {
                val channel = NotificationChannel(
                    channelId,
                    applicationContext.getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = applicationContext.getString(R.string.notification_channel_description)
                }
                notificationManager.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        const val KEY_JOB_ID = "job_id"
        const val UNIQUE_WORK_NAME = "bulk_image_generation"
        private const val NOTIFICATION_ID = 4102
        private const val MAX_RATE_LIMIT_RETRIES = 2
    }
}
