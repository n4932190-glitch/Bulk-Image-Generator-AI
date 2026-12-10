package com.example.ui.viewmodel

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SettingsRepository
import com.example.data.local.entity.GeneratedImageEntity
import com.example.data.repository.GalleryRepository
import com.example.data.storage.ZipExportResult
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GalleryUiState(
    val images: List<GeneratedImageEntity> = emptyList(),
    val selectedIds: Set<Long> = emptySet(),
    val isSelectionMode: Boolean = false,
    val isExportingZip: Boolean = false,
    val isUpscalingImageId: Long? = null,
    val isUpscaleConfigured: Boolean = false,
    val lastExportedZip: ZipExportResult? = null
)

class GalleryViewModel(
    private val galleryRepository: GalleryRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _isSelectionMode = MutableStateFlow(false)
    private val _isExportingZip = MutableStateFlow(false)
    private val _upscalingId = MutableStateFlow<Long?>(null)
    private val _lastExportedZip = MutableStateFlow<ZipExportResult?>(null)

    private val _events = MutableSharedFlow<String>()
    val events = _events.asSharedFlow()

    val uiState: StateFlow<GalleryUiState> = combine(
        galleryRepository.allImagesFlow,
        _selectedIds,
        _isSelectionMode,
        _isExportingZip,
        _upscalingId,
        settingsRepository.settingsFlow,
        _lastExportedZip
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val images = values[0] as List<GeneratedImageEntity>
        @Suppress("UNCHECKED_CAST")
        val selected = values[1] as Set<Long>
        val selectionMode = values[2] as Boolean
        val exportingZip = values[3] as Boolean
        val upscalingId = values[4] as Long?
        val settings = values[5] as com.example.domain.model.AppSettings
        val lastZip = values[6] as ZipExportResult?

        val validIds = images.map { it.id }.toSet()
        GalleryUiState(
            images = images,
            selectedIds = selected.intersect(validIds),
            isSelectionMode = selectionMode,
            isExportingZip = exportingZip,
            isUpscalingImageId = upscalingId,
            isUpscaleConfigured = settings.isUpscaleConfigured,
            lastExportedZip = lastZip
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = GalleryUiState()
    )

    fun toggleSelectionMode() {
        val next = !_isSelectionMode.value
        _isSelectionMode.value = next
        if (!next) _selectedIds.value = emptySet()
    }

    fun toggleImageSelection(imageId: Long) {
        if (!_isSelectionMode.value) _isSelectionMode.value = true
        _selectedIds.update { current ->
            if (imageId in current) current - imageId else current + imageId
        }
    }

    fun selectAll() {
        _isSelectionMode.value = true
        _selectedIds.value = uiState.value.images.map { it.id }.toSet()
    }

    fun clearSelection() {
        _isSelectionMode.value = false
        _selectedIds.value = emptySet()
    }

    fun downloadSingleImage(image: GeneratedImageEntity) {
        viewModelScope.launch {
            galleryRepository.downloadImageToDeviceGallery(image)
                .onSuccess {
                    _events.emit("Saved #${image.promptNumber} to Pictures/BulkImageGeneratorAI")
                }
                .onFailure { err ->
                    _events.emit(err.message ?: "Failed to save image to device storage")
                }
        }
    }

    fun downloadSelectedImages() {
        val ids = uiState.value.selectedIds
        if (ids.isEmpty()) return
        viewModelScope.launch {
            galleryRepository.downloadSelectedToDeviceGallery(ids)
                .onSuccess { count ->
                    _events.emit("Saved $count image(s) to Pictures/BulkImageGeneratorAI")
                    clearSelection()
                }
                .onFailure { err ->
                    _events.emit(err.message ?: "Failed to save selected images")
                }
        }
    }

    fun downloadAllAsZip() {
        if (uiState.value.images.isEmpty() || _isExportingZip.value) return
        viewModelScope.launch {
            _isExportingZip.value = true
            galleryRepository.exportAllAsZip()
                .onSuccess { result ->
                    _lastExportedZip.value = result
                    _events.emit("Exported ${result.imageCount} images to ${result.displayLocation}")
                }
                .onFailure { err ->
                    _events.emit(err.message ?: "ZIP export failed")
                }
            _isExportingZip.value = false
        }
    }

    fun downloadSelectedAsZip() {
        val ids = uiState.value.selectedIds
        if (ids.isEmpty() || _isExportingZip.value) return
        viewModelScope.launch {
            _isExportingZip.value = true
            galleryRepository.exportSelectedAsZip(ids)
                .onSuccess { result ->
                    _lastExportedZip.value = result
                    _events.emit("Exported ${result.imageCount} selected images to ${result.displayLocation}")
                    clearSelection()
                }
                .onFailure { err ->
                    _events.emit(err.message ?: "ZIP export failed")
                }
            _isExportingZip.value = false
        }
    }

    fun writeZipToSafUri(uri: Uri, selectedOnly: Boolean) {
        viewModelScope.launch {
            _isExportingZip.value = true
            val ids = if (selectedOnly) uiState.value.selectedIds else null
            galleryRepository.writeZipToUri(uri, ids)
                .onSuccess { count ->
                    _events.emit("Saved $count images to ZIP file")
                }
                .onFailure { err ->
                    _events.emit(err.message ?: "Failed writing ZIP file")
                }
            _isExportingZip.value = false
        }
    }

    fun upscaleImage(image: GeneratedImageEntity) {
        if (_upscalingId.value != null) return
        viewModelScope.launch {
            _upscalingId.value = image.id
            galleryRepository.upscaleImageIfConfigured(image)
                .onSuccess { updated ->
                    _events.emit("Upscaled #${updated.promptNumber} to ${updated.width}×${updated.height}")
                }
                .onFailure { err ->
                    _events.emit(err.message ?: "Upscaling failed")
                }
            _upscalingId.value = null
        }
    }

    fun deleteSelectedImages() {
        val ids = uiState.value.selectedIds
        if (ids.isEmpty()) return
        viewModelScope.launch {
            galleryRepository.deleteImages(ids)
            clearSelection()
            _events.emit("Deleted ${ids.size} image(s)")
        }
    }

    fun deleteSingleImage(image: GeneratedImageEntity) {
        viewModelScope.launch {
            galleryRepository.deleteSingleImage(image)
            _events.emit("Deleted #${image.promptNumber}")
        }
    }

    fun createShareImageIntent(image: GeneratedImageEntity): Intent =
        galleryRepository.createShareImageIntent(image)

    fun createShareZipIntent(uri: Uri): Intent =
        galleryRepository.createShareZipIntent(uri)
}
