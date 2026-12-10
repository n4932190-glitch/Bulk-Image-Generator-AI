package com.example

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.SettingsRepository
import com.example.data.remote.CloudflareWorkerClient
import com.example.data.remote.GenerationResult
import com.example.data.repository.PromptRepository
import com.example.domain.model.AppSettings
import com.example.domain.model.FluxModelConfig
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `app name matches Bulk Image Generator AI`() {
        val appName = context.getString(R.string.app_name)
        assertEquals("Bulk Image Generator AI", appName)
    }

    @Test
    fun `prompt repository enforces 200 prompt limit and renumbers on delete`() = runTest {
        val settingsRepo = SettingsRepository(context)
        val promptRepo = PromptRepository(database.promptDao(), settingsRepo)
        val listId = promptRepo.createList("Test Batch")

        val lines = (1..230).joinToString("\n") { "Prompt line $it" }
        val summary = promptRepo.importBulkText(listId, lines, replaceExisting = true)

        assertEquals(200, summary.importedCount)
        assertEquals(30, summary.skippedDueToLimitCount)
        assertEquals(200, summary.totalInList)

        val stored = database.promptDao().getPromptsForListOnce(listId)
        assertEquals(200, stored.size)
        assertEquals(1, stored.first().promptNumber)
        assertEquals(200, stored.last().promptNumber)

        promptRepo.deletePromptAndRenumber(listId, stored[1].id)
        val afterDelete = database.promptDao().getPromptsForListOnce(listId)
        assertEquals(199, afterDelete.size)
        assertEquals(2, afterDelete[1].promptNumber)
        assertEquals("Prompt line 3", afterDelete[1].text)
    }

    @Test
    fun `cloudflare client validates HTTPS and rejects placeholder URL`() {
        val client = CloudflareWorkerClient()
        assertNotNull(client.validateWorkerUrl(FluxModelConfig.DEFAULT_BACKEND_PLACEHOLDER))
        assertNotNull(client.validateWorkerUrl("http://insecure.workers.dev"))
        assertEquals(null, client.validateWorkerUrl("https://flux.example.workers.dev"))
    }

    @Test
    fun `cloudflare client parses base64 JSON image response and measures real dimensions`() {
        val bitmap = Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888)
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        val base64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        val jsonBytes = """{"result":{"image":"$base64"}}""".toByteArray(Charsets.UTF_8)

        val client = CloudflareWorkerClient()
        val parsed = client.parseImagePayload(
            rawBytes = jsonBytes,
            contentType = "application/json",
            httpStatus = 200,
            durationMs = 120L
        )

        assertTrue(parsed is GenerationResult.Success)
        val success = parsed as GenerationResult.Success
        assertEquals(64, success.width)
        assertEquals(32, success.height)
        assertEquals("image/png", success.mimeType)
    }

    @Test
    fun `upscale and backend flags reflect real configuration`() {
        val defaultSettings = AppSettings()
        assertFalse(defaultSettings.isBackendConfigured)
        assertFalse(defaultSettings.isUpscaleConfigured)

        val configured = AppSettings(
            backendUrl = "https://my-flux-worker.example.workers.dev",
            upscaleEndpointUrl = "https://my-upscaler.example.com/upscale"
        )
        assertTrue(configured.isBackendConfigured)
        assertTrue(configured.isUpscaleConfigured)
    }

    @Test
    fun `generation dao preserves completed tasks and resets interrupted or failed tasks`() = runTest {
        val dao = database.generationDao()
        val jobId = dao.insertJob(
            com.example.data.local.entity.GenerationJobEntity(
                listId = 1L,
                listName = "Batch 1",
                modelId = FluxModelConfig.MODEL_ID,
                aspectRatioLabel = "1:1",
                steps = 4,
                concurrency = 1,
                status = com.example.domain.model.BatchStatus.RUNNING.name,
                totalCount = 3
            )
        )
        dao.insertTasks(
            listOf(
                com.example.data.local.entity.GenerationTaskEntity(
                    jobId = jobId,
                    promptNumber = 1,
                    promptText = "Prompt 1",
                    aspectRatioLabel = "1:1",
                    status = com.example.domain.model.TaskStatus.COMPLETED.name,
                    imagePath = "/tmp/p1.png",
                    width = 1024,
                    height = 1024
                ),
                com.example.data.local.entity.GenerationTaskEntity(
                    jobId = jobId,
                    promptNumber = 2,
                    promptText = "Prompt 2",
                    aspectRatioLabel = "1:1",
                    status = com.example.domain.model.TaskStatus.GENERATING.name
                ),
                com.example.data.local.entity.GenerationTaskEntity(
                    jobId = jobId,
                    promptNumber = 3,
                    promptText = "Prompt 3",
                    aspectRatioLabel = "1:1",
                    status = com.example.domain.model.TaskStatus.FAILED.name,
                    errorMessage = "HTTP 429"
                )
            )
        )

        dao.resetInFlightTasksToPending(jobId)
        val afterRecover = dao.getTasksForJobOnce(jobId)
        assertEquals(com.example.domain.model.TaskStatus.COMPLETED.name, afterRecover[0].status)
        assertEquals(com.example.domain.model.TaskStatus.PENDING.name, afterRecover[1].status)
        assertEquals(com.example.domain.model.TaskStatus.FAILED.name, afterRecover[2].status)

        val resetFailed = dao.resetFailedTasksToPending(jobId)
        assertEquals(1, resetFailed)
        assertEquals(
            2,
            dao.getTasksByStatus(jobId, com.example.domain.model.TaskStatus.PENDING.name).size
        )
    }

    @Test
    fun `image storage manager packages generated images and manifest into valid ZIP`() = runTest {
        val storage = com.example.data.storage.ImageStorageManager(context)
        val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val pngBytes = ByteArrayOutputStream().also {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }.toByteArray()

        val (file, fileName) = storage.saveGeneratedImageLocally(
            jobId = 99L,
            promptNumber = 1,
            promptText = "Neon mountain skyline",
            bytes = pngBytes,
            mimeType = "image/png"
        )
        assertTrue(file.exists())

        val entity = com.example.data.local.entity.GeneratedImageEntity(
            id = 1L,
            jobId = 99L,
            promptNumber = 1,
            promptText = "Neon mountain skyline",
            modelId = FluxModelConfig.MODEL_ID,
            aspectRatioLabel = "1:1",
            filePath = file.absolutePath,
            fileName = fileName,
            mimeType = "image/png",
            width = 16,
            height = 16,
            fileSizeBytes = pngBytes.size.toLong(),
            generationDurationMs = 150L
        )

        val zipFile = java.io.File(context.cacheDir, "test_export.zip")
        val countResult = storage.writeZipToUri(android.net.Uri.fromFile(zipFile), listOf(entity))
        assertTrue(countResult.isSuccess)
        assertEquals(1, countResult.getOrThrow())

        val entries = mutableListOf<String>()
        java.util.zip.ZipInputStream(zipFile.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries.add(entry.name)
                entry = zis.nextEntry
            }
        }
        assertTrue(entries.contains(fileName))
        assertTrue(entries.contains("prompts_manifest.txt"))
    }
}
