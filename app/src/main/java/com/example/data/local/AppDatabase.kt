package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.local.dao.GalleryDao
import com.example.data.local.dao.GenerationDao
import com.example.data.local.dao.PromptDao
import com.example.data.local.entity.GeneratedImageEntity
import com.example.data.local.entity.GenerationJobEntity
import com.example.data.local.entity.GenerationTaskEntity
import com.example.data.local.entity.PromptItemEntity
import com.example.data.local.entity.PromptListEntity

@Database(
    entities = [
        PromptListEntity::class,
        PromptItemEntity::class,
        GenerationJobEntity::class,
        GenerationTaskEntity::class,
        GeneratedImageEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun promptDao(): PromptDao
    abstract fun generationDao(): GenerationDao
    abstract fun galleryDao(): GalleryDao

    companion object {
        private const val DB_NAME = "bulk_image_generator.db"

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                DB_NAME
            )
                .fallbackToDestructiveMigration(dropAllTables = false)
                .build()
    }
}
