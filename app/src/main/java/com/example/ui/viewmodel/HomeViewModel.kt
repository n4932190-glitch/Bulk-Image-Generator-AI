package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SettingsRepository
import com.example.data.local.entity.GenerationJobEntity
import com.example.data.local.entity.GenerationTaskEntity
import com.example.data.local.entity.PromptItemEntity
import com.example.data.local.entity.PromptListEntity
import com.example.data.repository.GenerationRepository
import com.example.data.repository.PromptRepository
import com.example.domain.model.AppSettings
import com.example.domain.model.BatchStatus
import com.example.domain.model.TaskStatus
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val settings: AppSettings = AppSettings(),
    val activeList: PromptListEntity? = null,
    val activePromptCount: Int = 0,
    val currentJob: GenerationJobEntity? = null,
    val tasks: List<GenerationTaskEntity> = emptyList(),
    val completedCount: Int = 0,
    val pendingCount: Int = 0,
    val generatingCount: Int = 0,
    val failedCount: Int = 0,
    val totalCount: Int = 0,
    val batchStatus: BatchStatus = BatchStatus.IDLE
)

class HomeViewModel(
    private val promptRepository: PromptRepository,
    private val generationRepository: GenerationRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val _events = MutableSharedFlow<String>()
    val events = _events.asSharedFlow()

    val uiState: StateFlow<HomeUiState> = combine(
        settingsRepository.settingsFlow,
        promptRepository.allListsFlow,
        promptRepository.activeListIdFlow,
        promptRepository.activePromptsFlow,
        generationRepository.latestJobFlow,
        generationRepository.latestJobTasksFlow
    ) { values ->
        val settings = values[0] as AppSettings
        @Suppress("UNCHECKED_CAST")
        val lists = values[1] as List<PromptListEntity>
        val activeListId = values[2] as Long?
        @Suppress("UNCHECKED_CAST")
        val prompts = values[3] as List<PromptItemEntity>
        val job = values[4] as GenerationJobEntity?
        @Suppress("UNCHECKED_CAST")
        val tasks = values[5] as List<GenerationTaskEntity>

        val activeList = lists.firstOrNull { it.id == activeListId } ?: lists.firstOrNull()
        val completed = tasks.count { it.status == TaskStatus.COMPLETED.name }
        val generating = tasks.count { it.status == TaskStatus.GENERATING.name }
        val pending = tasks.count {
            it.status == TaskStatus.PENDING.name || it.status == TaskStatus.GENERATING.name
        }
        val failed = tasks.count { it.status == TaskStatus.FAILED.name }
        val status = job?.let {
            runCatching { BatchStatus.valueOf(it.status) }.getOrDefault(BatchStatus.IDLE)
        } ?: BatchStatus.IDLE

        HomeUiState(
            settings = settings,
            activeList = activeList,
            activePromptCount = prompts.size,
            currentJob = job,
            tasks = tasks,
            completedCount = completed,
            pendingCount = pending,
            generatingCount = generating,
            failedCount = failed,
            totalCount = job?.totalCount ?: tasks.size,
            batchStatus = status
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState()
    )

    fun startNewBatch() {
        viewModelScope.launch {
            val listId = uiState.value.activeList?.id
                ?: promptRepository.ensureDefaultListExists()
            generationRepository.startNewBatch(listId)
                .onSuccess {
                    _events.emit("Bulk generation started")
                }
                .onFailure { err ->
                    _events.emit(err.message ?: "Unable to start batch")
                }
        }
    }

    fun pauseBatch() {
        val jobId = uiState.value.currentJob?.id ?: return
        viewModelScope.launch {
            generationRepository.pauseBatch(jobId)
            _events.emit("Queue paused. Progress saved.")
        }
    }

    fun resumeBatch() {
        val jobId = uiState.value.currentJob?.id ?: return
        viewModelScope.launch {
            generationRepository.resumeBatch(jobId)
                .onSuccess { _events.emit("Queue resumed") }
                .onFailure { _events.emit(it.message ?: "Unable to resume queue") }
        }
    }

    fun cancelBatch() {
        val jobId = uiState.value.currentJob?.id ?: return
        viewModelScope.launch {
            generationRepository.cancelBatch(jobId)
            _events.emit("Batch cancelled. Completed images kept in Gallery.")
        }
    }

    fun retryFailed() {
        val jobId = uiState.value.currentJob?.id ?: return
        viewModelScope.launch {
            generationRepository.retryFailedPrompts(jobId)
                .onSuccess { count -> _events.emit("Retrying $count failed prompt(s)") }
                .onFailure { _events.emit(it.message ?: "Unable to retry failed prompts") }
        }
    }

    fun retrySingleTask(taskId: Long) {
        val jobId = uiState.value.currentJob?.id ?: return
        viewModelScope.launch {
            generationRepository.retrySinglePrompt(jobId, taskId)
                .onSuccess { _events.emit("Retrying prompt") }
                .onFailure { _events.emit(it.message ?: "Unable to retry prompt") }
        }
    }
}
