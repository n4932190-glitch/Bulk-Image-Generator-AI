package com.example.data.repository

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.local.SettingsRepository
import com.example.data.local.dao.GenerationDao
import com.example.data.local.dao.PromptDao
import com.example.data.local.entity.GenerationJobEntity
import com.example.data.local.entity.GenerationTaskEntity
import com.example.domain.model.BatchStatus
import com.example.domain.model.FluxModelConfig
import com.example.domain.model.TaskStatus
import com.example.worker.BulkGenerationWorker
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

class GenerationRepository(
    private val context: Context,
    private val generationDao: GenerationDao,
    private val promptDao: PromptDao,
    private val settingsRepository: SettingsRepository
) {
    private val workManager: WorkManager
        get() = WorkManager.getInstance(context)

    val latestJobFlow: Flow<GenerationJobEntity?> = generationDao.observeLatestJob()

    @OptIn(ExperimentalCoroutinesApi::class)
    val latestJobTasksFlow: Flow<List<GenerationTaskEntity>> = latestJobFlow.flatMapLatest { job ->
        if (job == null) flowOf(emptyList()) else generationDao.observeTasksForJob(job.id)
    }

    suspend fun recoverInterruptedJobs() {
        val latest = generationDao.getLatestJobOnce() ?: return
        if (latest.status == BatchStatus.RUNNING.name) {
            val workInfos = runCatching {
                workManager.getWorkInfosForUniqueWork(BulkGenerationWorker.UNIQUE_WORK_NAME).get()
            }.getOrDefault(emptyList())
            val hasActiveWork = workInfos.any {
                it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED
            }
            if (!hasActiveWork) {
                generationDao.resetInFlightTasksToPending(latest.id)
                generationDao.updateJobStatus(latest.id, BatchStatus.PAUSED.name)
            }
        }
    }

    suspend fun startNewBatch(listId: Long): Result<Long> = runCatching {
        val list = promptDao.getListById(listId) ?: error("No active prompt list found.")
        val prompts = promptDao.getPromptsForListOnce(listId)
        require(prompts.isNotEmpty()) { "Add at least one prompt before starting generation." }

        val settings = settingsRepository.getSettingsSnapshot()
        require(settings.isBackendConfigured) {
            "Configure your deployed Cloudflare Worker HTTPS URL in Settings first."
        }

        // Cancel any previous running job cleanly without touching already-generated gallery images
        generationDao.getLatestJobOnce()?.let { previous ->
            if (previous.status == BatchStatus.RUNNING.name || previous.status == BatchStatus.PAUSED.name) {
                generationDao.updateJobStatus(previous.id, BatchStatus.CANCELLED.name)
                generationDao.cancelRemainingTasks(previous.id)
            }
        }

        val cappedPrompts = prompts.take(FluxModelConfig.MAX_PROMPTS_PER_BATCH)
        val jobId = generationDao.insertJob(
            GenerationJobEntity(
                listId = list.id,
                listName = list.name,
                modelId = FluxModelConfig.MODEL_ID,
                aspectRatioLabel = settings.aspectRatio.label,
                steps = settings.steps,
                concurrency = settings.concurrency,
                status = BatchStatus.RUNNING.name,
                totalCount = cappedPrompts.size
            )
        )

        val tasks = cappedPrompts.mapIndexed { idx, prompt ->
            GenerationTaskEntity(
                jobId = jobId,
                promptNumber = idx + 1,
                promptText = prompt.text,
                aspectRatioLabel = settings.aspectRatio.label,
                status = TaskStatus.PENDING.name
            )
        }
        generationDao.insertTasks(tasks)
        enqueueWorker(jobId)
        jobId
    }

    suspend fun pauseBatch(jobId: Long) {
        generationDao.updateJobStatus(jobId, BatchStatus.PAUSED.name)
        generationDao.resetInFlightTasksToPending(jobId)
        workManager.cancelUniqueWork(BulkGenerationWorker.UNIQUE_WORK_NAME)
    }

    suspend fun resumeBatch(jobId: Long): Result<Unit> = runCatching {
        val job = generationDao.getJobById(jobId) ?: error("Generation batch not found.")
        val settings = settingsRepository.getSettingsSnapshot()
        require(settings.isBackendConfigured) {
            "Configure your deployed Cloudflare Worker HTTPS URL in Settings first."
        }
        generationDao.resetInFlightTasksToPending(jobId)
        val pending = generationDao.getTasksByStatus(jobId, TaskStatus.PENDING.name)
        require(pending.isNotEmpty()) { "No pending prompts remaining in this batch." }

        generationDao.updateJobStatus(job.id, BatchStatus.RUNNING.name)
        enqueueWorker(job.id)
    }

    suspend fun cancelBatch(jobId: Long) {
        generationDao.updateJobStatus(jobId, BatchStatus.CANCELLED.name)
        generationDao.cancelRemainingTasks(jobId)
        workManager.cancelUniqueWork(BulkGenerationWorker.UNIQUE_WORK_NAME)
    }

    suspend fun retryFailedPrompts(jobId: Long): Result<Int> = runCatching {
        val settings = settingsRepository.getSettingsSnapshot()
        require(settings.isBackendConfigured) {
            "Configure your deployed Cloudflare Worker HTTPS URL in Settings first."
        }
        val resetCount = generationDao.resetFailedTasksToPending(jobId)
        require(resetCount > 0) { "No failed prompts to retry." }
        generationDao.updateJobStatus(jobId, BatchStatus.RUNNING.name)
        enqueueWorker(jobId)
        resetCount
    }

    suspend fun retrySinglePrompt(jobId: Long, taskId: Long): Result<Unit> = runCatching {
        val settings = settingsRepository.getSettingsSnapshot()
        require(settings.isBackendConfigured) {
            "Configure your deployed Cloudflare Worker HTTPS URL in Settings first."
        }
        generationDao.updateTaskStatus(taskId, TaskStatus.PENDING.name, null)
        generationDao.updateJobStatus(jobId, BatchStatus.RUNNING.name)
        enqueueWorker(jobId)
    }

    private fun enqueueWorker(jobId: Long) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<BulkGenerationWorker>()
            .setInputData(workDataOf(BulkGenerationWorker.KEY_JOB_ID to jobId))
            .setConstraints(constraints)
            .build()

        workManager.enqueueUniqueWork(
            BulkGenerationWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
