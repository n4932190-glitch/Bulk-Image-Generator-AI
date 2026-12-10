package com.example.data.repository

import android.content.Intent
import android.net.Uri
import com.example.data.local.SettingsRepository
import com.example.data.local.dao.GalleryDao
import com.example.data.local.entity.GeneratedImageEntity
import com.example.data.remote.CloudflareWorkerClient
import com.example.data.remote.GenerationResult
import com.example.data.storage.ImageStorageManager
import com.example.data.storage.ZipExportResult
import kotlinx.coroutines.flow.Flow
import java.io.File

class GalleryRepository(
    private val galleryDao: GalleryDao,
    private val settingsRepository: SettingsRepository,
    private val workerClient: CloudflareWorkerClient,
    private val storageManager: ImageStorageManager
) {
    val allImagesFlow: Flow<List<GeneratedImageEntity>> = galleryDao.observeAllImages()

    suspend fun downloadImageToDeviceGallery(image: GeneratedImageEntity): Result<Uri> {
        val result = storageManager.saveImageToDeviceGallery(image)
        if (result.isSuccess) {
            galleryDao.markSavedToDeviceGallery(image.id, true)
        }
        return result
    }

    suspend fun downloadSelectedToDeviceGallery(ids: Set<Long>): Result<Int> = runCatching {
        val images = galleryDao.getImagesByIds(ids.toList())
        require(images.isNotEmpty()) { "No images selected." }
        var savedCount = 0
        images.forEach { image ->
            val res = storageManager.saveImageToDeviceGallery(image)
            if (res.isSuccess) {
                galleryDao.markSavedToDeviceGallery(image.id, true)
                savedCount++
            }
        }
        require(savedCount > 0) { "Failed to export selected images to device gallery." }
        savedCount
    }

    suspend fun exportAllAsZip(): Result<ZipExportResult> {
        val all = galleryDao.getAllImagesOnce()
        return storageManager.exportImagesAsZip(all)
    }

    suspend fun exportSelectedAsZip(ids: Set<Long>): Result<ZipExportResult> {
        val selected = galleryDao.getImagesByIds(ids.toList())
        return storageManager.exportImagesAsZip(selected)
    }

    suspend fun writeZipToUri(destinationUri: Uri, ids: Set<Long>?): Result<Int> {
        val targetImages = if (ids.isNullOrEmpty()) {
            galleryDao.getAllImagesOnce()
        } else {
            galleryDao.getImagesByIds(ids.toList())
        }
        return storageManager.writeZipToUri(destinationUri, targetImages)
    }

    suspend fun upscaleImageIfConfigured(image: GeneratedImageEntity): Result<GeneratedImageEntity> =
        runCatching {
            val settings = settingsRepository.getSettingsSnapshot()
            require(settings.isUpscaleConfigured) {
                "Upscaling service is not configured."
            }
            val sourceFile = File(image.filePath)
            require(sourceFile.exists()) { "Image file missing from storage." }
            val response = workerClient.upscaleImage(
                upscaleEndpointUrl = settings.upscaleEndpointUrl,
                imageBytes = sourceFile.readBytes(),
                mimeType = image.mimeType,
                timeoutSeconds = settings.timeoutSeconds
            )
            when (response) {
                is GenerationResult.Success -> {
                    val (newFile, newName) = storageManager.saveGeneratedImageLocally(
                        jobId = image.jobId,
                        promptNumber = image.promptNumber,
                        promptText = "${image.promptText}_upscaled",
                        bytes = response.bytes,
                        mimeType = response.mimeType
                    )
                    galleryDao.updateAfterUpscale(
                        id = image.id,
                        filePath = newFile.absolutePath,
                        fileName = newName,
                        width = response.width,
                        height = response.height,
                        fileSizeBytes = response.bytes.size.toLong()
                    )
                    storageManager.deleteLocalFile(image.filePath)
                    galleryDao.getImageById(image.id) ?: image
                }

                is GenerationResult.Failure -> error(response.errorMessage)
            }
        }

    suspend fun deleteImages(ids: Set<Long>) {
        val images = galleryDao.getImagesByIds(ids.toList())
        images.forEach { storageManager.deleteLocalFile(it.filePath) }
        galleryDao.deleteImagesByIds(ids.toList())
    }

    suspend fun deleteSingleImage(image: GeneratedImageEntity) {
        storageManager.deleteLocalFile(image.filePath)
        galleryDao.deleteImageById(image.id)
    }

    fun createShareImageIntent(image: GeneratedImageEntity): Intent =
        storageManager.createShareImageIntent(image)

    fun createShareZipIntent(uri: Uri): Intent =
        storageManager.createShareZipIntent(uri)
}
