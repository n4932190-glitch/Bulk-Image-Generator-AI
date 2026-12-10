package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.local.SettingsRepository
import com.example.data.local.dao.PromptDao
import com.example.data.local.entity.PromptItemEntity
import com.example.data.local.entity.PromptListEntity
import com.example.domain.model.FluxModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

data class PromptImportSummary(
    val importedCount: Int,
    val skippedDueToLimitCount: Int,
    val totalInList: Int
)

class PromptRepository(
    private val promptDao: PromptDao,
    private val settingsRepository: SettingsRepository
) {
    val allListsFlow: Flow<List<PromptListEntity>> = promptDao.observeAllLists()
    val activeListIdFlow: Flow<Long?> = settingsRepository.activePromptListIdFlow

    @OptIn(ExperimentalCoroutinesApi::class)
    val activePromptsFlow: Flow<List<PromptItemEntity>> = activeListIdFlow.flatMapLatest { listId ->
        if (listId == null) flowOf(emptyList()) else promptDao.observePromptsForList(listId)
    }

    suspend fun ensureDefaultListExists(): Long {
        val existing = promptDao.getAllListsOnce()
        if (existing.isEmpty()) {
            val newId = promptDao.insertList(PromptListEntity(name = "Batch List #1"))
            settingsRepository.setActivePromptListId(newId)
            return newId
        }
        val activeId = settingsRepository.activePromptListIdFlow
        var currentActive: Long? = null
        activeId.let { flow ->
            // Read current list match safely
            val lists = existing
            val prefId = settingsRepository.getActiveListIdOrNull()
            currentActive = if (prefId != null && lists.any { it.id == prefId }) {
                prefId
            } else {
                val firstId = lists.first().id
                settingsRepository.setActivePromptListId(firstId)
                firstId
            }
        }
        return currentActive ?: existing.first().id
    }

    suspend fun selectList(listId: Long) {
        settingsRepository.setActivePromptListId(listId)
    }

    suspend fun createList(name: String): Long {
        val cleanName = name.trim().ifBlank { "Untitled Batch" }
        val newId = promptDao.insertList(PromptListEntity(name = cleanName))
        settingsRepository.setActivePromptListId(newId)
        return newId
    }

    suspend fun renameList(listId: Long, newName: String) {
        val list = promptDao.getListById(listId) ?: return
        val cleanName = newName.trim().ifBlank { return }
        promptDao.updateList(
            list.copy(name = cleanName, updatedAt = System.currentTimeMillis())
        )
    }

    suspend fun deleteList(listId: Long) {
        val lists = promptDao.getAllListsOnce()
        if (lists.size <= 1) {
            // Keep at least one list; just clear its prompts
            promptDao.replacePromptsInList(listId, emptyList())
            return
        }
        promptDao.deleteListById(listId)
        val remaining = promptDao.getAllListsOnce()
        if (remaining.isNotEmpty()) {
            settingsRepository.setActivePromptListId(remaining.first().id)
        }
    }

    suspend fun importBulkText(
        listId: Long,
        rawText: String,
        replaceExisting: Boolean
    ): PromptImportSummary {
        val parsedLines = parsePromptLines(rawText)
        val existing = if (replaceExisting) emptyList() else promptDao.getPromptsForListOnce(listId)
        val availableSlots = (FluxModelConfig.MAX_PROMPTS_PER_BATCH - existing.size).coerceAtLeast(0)
        val toAdd = parsedLines.take(availableSlots)
        val skipped = (parsedLines.size - toAdd.size).coerceAtLeast(0)

        val combined = buildList {
            existing.forEachIndexed { idx, item ->
                add(item.copy(promptNumber = idx + 1))
            }
            toAdd.forEachIndexed { idx, line ->
                add(
                    PromptItemEntity(
                        listId = listId,
                        promptNumber = existing.size + idx + 1,
                        text = line
                    )
                )
            }
        }
        promptDao.replacePromptsInList(listId, combined)
        return PromptImportSummary(
            importedCount = toAdd.size,
            skippedDueToLimitCount = skipped,
            totalInList = combined.size
        )
    }

    suspend fun importFromTxtUri(
        context: Context,
        listId: Long,
        uri: Uri,
        replaceExisting: Boolean
    ): Result<PromptImportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val content = context.contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
            } ?: error("Unable to read selected TXT file.")
            importBulkText(listId, content, replaceExisting)
        }
    }

    suspend fun addSinglePrompt(listId: Long, text: String): Boolean {
        val clean = text.trim()
        if (clean.isBlank()) return false
        val existing = promptDao.getPromptsForListOnce(listId)
        if (existing.size >= FluxModelConfig.MAX_PROMPTS_PER_BATCH) return false
        promptDao.insertPrompt(
            PromptItemEntity(
                listId = listId,
                promptNumber = existing.size + 1,
                text = clean
            )
        )
        promptDao.touchList(listId)
        return true
    }

    suspend fun updatePrompt(promptId: Long, newText: String) {
        val clean = newText.trim()
        if (clean.isBlank()) return
        promptDao.updatePromptText(promptId, clean)
    }

    suspend fun deletePromptAndRenumber(listId: Long, promptId: Long) {
        promptDao.deletePromptById(promptId)
        val remaining = promptDao.getPromptsForListOnce(listId)
        val renumbered = remaining.mapIndexed { idx, item ->
            item.copy(promptNumber = idx + 1)
        }
        promptDao.replacePromptsInList(listId, renumbered)
    }

    suspend fun clearPrompts(listId: Long) {
        promptDao.replacePromptsInList(listId, emptyList())
    }

    companion object {
        fun parsePromptLines(rawText: String): List<String> =
            rawText
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toList()
    }
}
