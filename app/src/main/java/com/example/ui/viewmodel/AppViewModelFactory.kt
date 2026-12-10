package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.AppContainer

class AppViewModelFactory(
    private val container: AppContainer
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(HomeViewModel::class.java) -> HomeViewModel(
            promptRepository = container.promptRepository,
            generationRepository = container.generationRepository,
            settingsRepository = container.settingsRepository
        ) as T

        modelClass.isAssignableFrom(PromptsViewModel::class.java) -> PromptsViewModel(
            promptRepository = container.promptRepository
        ) as T

        modelClass.isAssignableFrom(GalleryViewModel::class.java) -> GalleryViewModel(
            galleryRepository = container.galleryRepository,
            settingsRepository = container.settingsRepository
        ) as T

        modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(
            settingsRepository = container.settingsRepository,
            workerClient = container.cloudflareWorkerClient
        ) as T

        else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
