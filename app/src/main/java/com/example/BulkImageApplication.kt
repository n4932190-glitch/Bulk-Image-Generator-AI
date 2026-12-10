package com.example

import android.app.Application
import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.local.SettingsRepository
import com.example.data.remote.CloudflareWorkerClient
import com.example.data.repository.GalleryRepository
import com.example.data.repository.GenerationRepository
import com.example.data.repository.PromptRepository
import com.example.data.storage.ImageStorageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: AppDatabase by lazy { AppDatabase.create(appContext) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(appContext) }
    val cloudflareWorkerClient: CloudflareWorkerClient by lazy { CloudflareWorkerClient() }
    val imageStorageManager: ImageStorageManager by lazy { ImageStorageManager(appContext) }

    val promptRepository: PromptRepository by lazy {
        PromptRepository(
            promptDao = database.promptDao(),
            settingsRepository = settingsRepository
        )
    }

    val generationRepository: GenerationRepository by lazy {
        GenerationRepository(
            context = appContext,
            generationDao = database.generationDao(),
            promptDao = database.promptDao(),
            settingsRepository = settingsRepository
        )
    }

    val galleryRepository: GalleryRepository by lazy {
        GalleryRepository(
            galleryDao = database.galleryDao(),
            settingsRepository = settingsRepository,
            workerClient = cloudflareWorkerClient,
            storageManager = imageStorageManager
        )
    }
}

class BulkImageApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            container.promptRepository.ensureDefaultListExists()
            container.generationRepository.recoverInterruptedJobs()
        }
    }
}
