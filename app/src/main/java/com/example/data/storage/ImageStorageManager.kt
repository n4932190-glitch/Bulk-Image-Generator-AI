package com.example.data.storage

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.local.entity.GeneratedImageEntity
import com.example.data.remote.CloudflareWorkerClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ZipExportResult(
    val uri: Uri,
    val displayLocation: String,
    val imageCount: Int
)

class ImageStorageManager(private val context: Context) {

    private val internalImagesDir: File
        get() = File(context.filesDir, "generated_images").apply { mkdirs() }

    private val internalExportsDir: File
        get() = File(context.filesDir, "exports").apply { mkdirs() }

    suspend fun saveGeneratedImageLocally(
        jobId: Long,
        promptNumber: Int,
        promptText: String,
        bytes: ByteArray,
        mimeType: String
    ): Pair<File, String> = withContext(Dispatchers.IO) {
        val ext = CloudflareWorkerClient.extensionForMime(mimeType)
        val slug = sanitizeSlug(promptText)
        val numPadded = promptNumber.toString().padStart(3, '0')
        val timestamp = System.currentTimeMillis()
        val fileName = "${numPadded}_${slug}_${timestamp}.$ext"
        val file = File(internalImagesDir, "job_${jobId}_$fileName")
        FileOutputStream(file).use { it.write(bytes) }
        file to fileName
    }

    suspend fun saveImageToDeviceGallery(
        image: GeneratedImageEntity
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val sourceFile = File(image.filePath)
            require(sourceFile.exists()) { "Image file no longer exists on disk." }
            val bytes = sourceFile.readBytes()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, image.fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, image.mimeType)
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/$APP_FOLDER_NAME"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Could not create MediaStore entry for image.")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                    } ?: error("Failed to open output stream for MediaStore URI.")
                    val finalizeValues = ContentValues().apply {
                        put(MediaStore.Images.Media.IS_PENDING, 0)
                    }
                    resolver.update(uri, finalizeValues, null, null)
                    uri
                } catch (t: Throwable) {
                    resolver.delete(uri, null, null)
                    throw t
                }
            } else {
                @Suppress("DEPRECATION")
                val picturesDir = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_PICTURES
                )
                val targetDir = File(picturesDir, APP_FOLDER_NAME).apply { mkdirs() }
                val targetFile = File(targetDir, image.fileName)
                FileOutputStream(targetFile).use { it.write(bytes) }
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(targetFile.absolutePath),
                    arrayOf(image.mimeType),
                    null
                )
                Uri.fromFile(targetFile)
            }
        }
    }

    suspend fun exportImagesAsZip(
        images: List<GeneratedImageEntity>
    ): Result<ZipExportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val validImages = images.filter { File(it.filePath).exists() }
            require(validImages.isNotEmpty()) { "No available images to package into ZIP." }

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val zipFileName = "bulk_images_$stamp.zip"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, zipFileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                    put(
                        MediaStore.Downloads.RELATIVE_PATH,
                        "${Environment.DIRECTORY_DOWNLOADS}/$APP_FOLDER_NAME"
                    )
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("Could not create ZIP entry in Downloads.")
                try {
                    resolver.openOutputStream(uri)?.use { outputStream ->
                        writeZipArchive(BufferedOutputStream(outputStream), validImages)
                    } ?: error("Failed to open ZIP output stream.")

                    val finalizeValues = ContentValues().apply {
                        put(MediaStore.Downloads.IS_PENDING, 0)
                    }
                    resolver.update(uri, finalizeValues, null, null)
                    ZipExportResult(
                        uri = uri,
                        displayLocation = "Downloads/$APP_FOLDER_NAME/$zipFileName",
                        imageCount = validImages.size
                    )
                } catch (t: Throwable) {
                    resolver.delete(uri, null, null)
                    throw t
                }
            } else {
                val exportFile = File(internalExportsDir, zipFileName)
                FileOutputStream(exportFile).use { fos ->
                    writeZipArchive(BufferedOutputStream(fos), validImages)
                }
                val uri = getShareUri(exportFile)
                ZipExportResult(
                    uri = uri,
                    displayLocation = exportFile.name,
                    imageCount = validImages.size
                )
            }
        }
    }

    suspend fun writeZipToUri(
        destinationUri: Uri,
        images: List<GeneratedImageEntity>
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val validImages = images.filter { File(it.filePath).exists() }
            require(validImages.isNotEmpty()) { "No available images to package into ZIP." }
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                writeZipArchive(BufferedOutputStream(out), validImages)
            } ?: error("Could not open selected destination file.")
            validImages.size
        }
    }

    fun getShareUri(file: File): Uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )

    fun createShareImageIntent(image: GeneratedImageEntity): Intent {
        val uri = getShareUri(File(image.filePath))
        return Intent(Intent.ACTION_SEND).apply {
            type = image.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "#${image.promptNumber}: ${image.promptText}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun createShareZipIntent(uri: Uri): Intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/zip"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    suspend fun deleteLocalFile(filePath: String) = withContext(Dispatchers.IO) {
        runCatching { File(filePath).delete() }
    }

    private fun writeZipArchive(
        outputStream: BufferedOutputStream,
        images: List<GeneratedImageEntity>
    ) {
        val usedNames = mutableSetOf<String>()
        ZipOutputStream(outputStream).use { zos ->
            val manifestBuilder = StringBuilder()
            manifestBuilder.appendLine("Bulk Image Generator AI - Export Manifest")
            manifestBuilder.appendLine("Total Images: ${images.size}")
            manifestBuilder.appendLine("============================================================")

            images.sortedBy { it.promptNumber }.forEach { img ->
                val source = File(img.filePath)
                if (!source.exists()) return@forEach

                val entryName = ensureUniqueName(img.fileName, usedNames)
                zos.putNextEntry(ZipEntry(entryName))
                source.inputStream().use { input -> input.copyTo(zos) }
                zos.closeEntry()

                manifestBuilder.appendLine(
                    "#${img.promptNumber.toString().padStart(3, '0')} | $entryName | ${img.width}x${img.height} (${img.aspectRatioLabel}) | ${img.modelId}"
                )
                manifestBuilder.appendLine("Prompt: ${img.promptText}")
                manifestBuilder.appendLine()
            }

            zos.putNextEntry(ZipEntry("prompts_manifest.txt"))
            zos.write(manifestBuilder.toString().toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
    }

    private fun ensureUniqueName(candidate: String, usedNames: MutableSet<String>): String {
        if (usedNames.add(candidate)) return candidate
        val dotIdx = candidate.lastIndexOf('.')
        val base = if (dotIdx > 0) candidate.substring(0, dotIdx) else candidate
        val ext = if (dotIdx > 0) candidate.substring(dotIdx) else ""
        var counter = 2
        while (true) {
            val next = "${base}_$counter$ext"
            if (usedNames.add(next)) return next
            counter++
        }
    }

    private fun sanitizeSlug(prompt: String): String {
        val cleaned = prompt
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(28)
        return cleaned.ifBlank { "image" }
    }

    companion object {
        const val APP_FOLDER_NAME = "BulkImageGeneratorAI"
    }
}
