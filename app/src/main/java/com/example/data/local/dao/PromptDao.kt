package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.local.entity.PromptItemEntity
import com.example.data.local.entity.PromptListEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PromptDao {
    @Query("SELECT * FROM prompt_lists ORDER BY updatedAt DESC, id DESC")
    fun observeAllLists(): Flow<List<PromptListEntity>>

    @Query("SELECT * FROM prompt_lists ORDER BY updatedAt DESC, id DESC")
    suspend fun getAllListsOnce(): List<PromptListEntity>

    @Query("SELECT * FROM prompt_lists WHERE id = :listId LIMIT 1")
    suspend fun getListById(listId: Long): PromptListEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertList(list: PromptListEntity): Long

    @Update
    suspend fun updateList(list: PromptListEntity)

    @Query("DELETE FROM prompt_lists WHERE id = :listId")
    suspend fun deleteListById(listId: Long)

    @Query("UPDATE prompt_lists SET updatedAt = :timestamp WHERE id = :listId")
    suspend fun touchList(listId: Long, timestamp: Long = System.currentTimeMillis())

    @Query("SELECT * FROM prompt_items WHERE listId = :listId ORDER BY promptNumber ASC, id ASC")
    fun observePromptsForList(listId: Long): Flow<List<PromptItemEntity>>

    @Query("SELECT * FROM prompt_items WHERE listId = :listId ORDER BY promptNumber ASC, id ASC")
    suspend fun getPromptsForListOnce(listId: Long): List<PromptItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPrompts(items: List<PromptItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPrompt(item: PromptItemEntity): Long

    @Query("UPDATE prompt_items SET text = :newText, updatedAt = :updatedAt WHERE id = :promptId")
    suspend fun updatePromptText(
        promptId: Long,
        newText: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM prompt_items WHERE id = :promptId")
    suspend fun deletePromptById(promptId: Long)

    @Query("DELETE FROM prompt_items WHERE listId = :listId")
    suspend fun deleteAllPromptsInList(listId: Long)

    @Transaction
    suspend fun replacePromptsInList(listId: Long, items: List<PromptItemEntity>) {
        deleteAllPromptsInList(listId)
        if (items.isNotEmpty()) {
            insertPrompts(items)
        }
        touchList(listId)
    }
}
