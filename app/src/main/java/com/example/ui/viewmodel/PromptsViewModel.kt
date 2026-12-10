package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.entity.PromptItemEntity
import com.example.data.local.entity.PromptListEntity
import com.example.data.repository.PromptRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PromptsUiState(
    val lists: List<PromptListEntity> = emptyList(),
    val activeList: PromptListEntity? = null,
    val prompts: List<PromptItemEntity> = emptyList()
)

class PromptsViewModel(
    private val promptRepository: PromptRepository
) : ViewModel() {

    private val _events = MutableSharedFlow<String>()
    val events = _events.asSharedFlow()

    val uiState: StateFlow<PromptsUiState> = combine(
        promptRepository.allListsFlow,
        promptRepository.activeListIdFlow,
        promptRepository.activePromptsFlow
    ) { lists, activeId, prompts ->
        val activeList = lists.firstOrNull { it.id == activeId } ?: lists.firstOrNull()
        PromptsUiState(
            lists = lists,
            activeList = activeList,
            prompts = prompts
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PromptsUiState()
    )

    fun selectList(listId: Long) {
        viewModelScope.launch {
            promptRepository.selectList(listId)
        }
    }

    fun createList(name: String) {
        viewModelScope.launch {
            promptRepository.createList(name)
            _events.emit("Created prompt list \"$name\"")
        }
    }

    fun renameActiveList(newName: String) {
        val listId = uiState.value.activeList?.id ?: return
        viewModelScope.launch {
            promptRepository.renameList(listId, newName)
            _events.emit("Renamed list")
        }
    }

    fun deleteActiveList() {
        val listId = uiState.value.activeList?.id ?: return
        viewModelScope.launch {
            promptRepository.deleteList(listId)
            _events.emit("List updated")
        }
    }

    fun importBulkText(rawText: String, replaceExisting: Boolean) {
        viewModelScope.launch {
            val listId = uiState.value.activeList?.id
                ?: promptRepository.ensureDefaultListExists()
            val summary = promptRepository.importBulkText(listId, rawText, replaceExisting)
            val msg = if (summary.skippedDueToLimitCount > 0) {
                "Imported ${summary.importedCount} prompts (${summary.skippedDueToLimitCount} skipped due to 200-prompt limit)"
            } else {
                "Imported ${summary.importedCount} prompt(s). Total: ${summary.totalInList}/200"
            }
            _events.emit(msg)
        }
    }

    fun importFromTxtFile(context: Context, uri: Uri, replaceExisting: Boolean) {
        viewModelScope.launch {
            val listId = uiState.value.activeList?.id
                ?: promptRepository.ensureDefaultListExists()
            promptRepository.importFromTxtUri(context, listId, uri, replaceExisting)
                .onSuccess { summary ->
                    val msg = if (summary.skippedDueToLimitCount > 0) {
                        "Imported ${summary.importedCount} from TXT (${summary.skippedDueToLimitCount} over 200 limit)"
                    } else {
                        "Imported ${summary.importedCount} prompt(s) from TXT"
                    }
                    _events.emit(msg)
                }
                .onFailure { err ->
                    _events.emit(err.message ?: "Failed to read TXT file")
                }
        }
    }

    fun addSinglePrompt(text: String) {
        viewModelScope.launch {
            val listId = uiState.value.activeList?.id
                ?: promptRepository.ensureDefaultListExists()
            val added = promptRepository.addSinglePrompt(listId, text)
            if (added) {
                _events.emit("Prompt added")
            } else {
                _events.emit("Prompt is blank or list reached 200-prompt limit")
            }
        }
    }

    fun updatePrompt(promptId: Long, newText: String) {
        viewModelScope.launch {
            promptRepository.updatePrompt(promptId, newText)
            _events.emit("Prompt updated")
        }
    }

    fun deletePrompt(promptId: Long) {
        val listId = uiState.value.activeList?.id ?: return
        viewModelScope.launch {
            promptRepository.deletePromptAndRenumber(listId, promptId)
        }
    }

    fun clearAllPrompts() {
        val listId = uiState.value.activeList?.id ?: return
        viewModelScope.launch {
            promptRepository.clearPrompts(listId)
            _events.emit("Cleared all prompts in active list")
        }
    }
}
