package com.example.data.remote

import android.graphics.BitmapFactory
import android.util.Base64
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.FluxModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLHandshakeException

sealed interface GenerationResult {
    data class Success(
        val bytes: ByteArray,
        val mimeType: String,
        val width: Int,
        val height: Int,
        val httpStatus: Int,
        val durationMs: Long
    ) : GenerationResult

    data class Failure(
        val errorMessage: String,
        val httpStatus: Int? = null,
        val isRateLimited: Boolean = false,
        val retryAfterSeconds: Int? = null,
        val isRetryable: Boolean = true
    ) : GenerationResult
}

sealed interface ConnectionTestResult {
    data class Reachable(
        val httpStatus: Int,
        val latencyMs: Long,
        val detail: String
    ) : ConnectionTestResult

    data class Unreachable(
        val reason: String,
        val httpStatus: Int? = null
    ) : ConnectionTestResult
}

class CloudflareWorkerClient(
    baseClient: OkHttpClient = OkHttpClient()
) {
    private val sharedClient = baseClient

    private fun clientWithTimeout(timeoutSeconds: Int): OkHttpClient {
        val clamped = timeoutSeconds.coerceIn(15, 180).toLong()
        return sharedClient.newBuilder()
            .connectTimeout(minOf(clamped, 30L), TimeUnit.SECONDS)
            .readTimeout(clamped, TimeUnit.SECONDS)
            .writeTimeout(30L, TimeUnit.SECONDS)
            .build()
    }

    suspend fun generateImage(
        backendUrl: String,
        prompt: String,
        aspectRatio: AspectRatioOption,
        steps: Int,
        timeoutSeconds: Int
    ): GenerationResult = withContext(Dispatchers.IO) {
        val cleanUrl = backendUrl.trim()
        val validationError = validateWorkerUrl(cleanUrl)
        if (validationError != null) {
            return@withContext GenerationResult.Failure(
                errorMessage = validationError,
                isRetryable = false
            )
        }

        val payload = JSONObject().apply {
            put("model", FluxModelConfig.MODEL_ID)
            put("prompt", prompt)
            put("steps", steps.coerceIn(FluxModelConfig.MIN_STEPS, FluxModelConfig.MAX_STEPS))
            put("width", aspectRatio.width)
            put("height", aspectRatio.height)
            put("aspect_ratio", aspectRatio.label)
        }

        val requestBody = payload.toString().toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url(cleanUrl)
            .post(requestBody)
            .header("Accept", "image/png, image/jpeg, image/webp, application/json")
            .build()

        val startTime = System.currentTimeMillis()
        try {
            clientWithTimeout(timeoutSeconds).newCall(request).execute().use { response ->
                val durationMs = (System.currentTimeMillis() - startTime).coerceAtLeast(1L)
                val statusCode = response.code
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                val rawBytes = response.body?.bytes() ?: ByteArray(0)

                if (statusCode == 429) {
                    val retryAfter = response.header("Retry-After")?.toIntOrNull()?.coerceIn(1, 120)
                    val serverMsg = extractErrorMessage(rawBytes)
                    return@withContext GenerationResult.Failure(
                        errorMessage = serverMsg ?: "Rate limited by Cloudflare Worker (HTTP 429).",
                        httpStatus = statusCode,
                        isRateLimited = true,
                        retryAfterSeconds = retryAfter ?: 10,
                        isRetryable = true
                    )
                }

                if (!response.isSuccessful) {
                    val serverMsg = extractErrorMessage(rawBytes)
                    val friendly = when (statusCode) {
                        400 -> serverMsg ?: "Invalid prompt or model parameters (HTTP 400)."
                        401, 403 -> serverMsg ?: "Worker rejected request (HTTP $statusCode). Check Worker auth or deployment."
                        404 -> "Worker endpoint not found (HTTP 404). Verify your Worker URL."
                        408, 504 -> "Gateway timeout from Cloudflare Worker (HTTP $statusCode)."
                        in 500..599 -> serverMsg ?: "Cloudflare Worker error (HTTP $statusCode)."
                        else -> serverMsg ?: "Request failed with HTTP $statusCode."
                    }
                    return@withContext GenerationResult.Failure(
                        errorMessage = friendly,
                        httpStatus = statusCode,
                        isRateLimited = false,
                        isRetryable = statusCode == 408 || statusCode >= 500
                    )
                }

                if (rawBytes.isEmpty()) {
                    return@withContext GenerationResult.Failure(
                        errorMessage = "Cloudflare Worker returned an empty response.",
                        httpStatus = statusCode,
                        isRetryable = true
                    )
                }

                return@withContext parseImagePayload(
                    rawBytes = rawBytes,
                    contentType = contentType,
                    httpStatus = statusCode,
                    durationMs = durationMs
                )
            }
        } catch (e: SocketTimeoutException) {
            GenerationResult.Failure(
                errorMessage = "Request timed out after ${timeoutSeconds}s.",
                isRetryable = true
            )
        } catch (e: UnknownHostException) {
            GenerationResult.Failure(
                errorMessage = "Cannot resolve Worker host. Check your internet connection or Worker URL.",
                isRetryable = true
            )
        } catch (e: SSLHandshakeException) {
            GenerationResult.Failure(
                errorMessage = "HTTPS TLS verification failed: ${e.localizedMessage ?: "Untrusted certificate"}",
                isRetryable = false
            )
        } catch (e: IOException) {
            GenerationResult.Failure(
                errorMessage = "Network failure: ${e.localizedMessage ?: "Unable to reach Cloudflare Worker"}",
                isRetryable = true
            )
        }
    }

    suspend fun testConnection(
        backendUrl: String,
        timeoutSeconds: Int = 20
    ): ConnectionTestResult = withContext(Dispatchers.IO) {
        val cleanUrl = backendUrl.trim()
        val validationError = validateWorkerUrl(cleanUrl)
        if (validationError != null) {
            return@withContext ConnectionTestResult.Unreachable(validationError)
        }

        val request = Request.Builder()
            .url(cleanUrl)
            .get()
            .header("Accept", "application/json, text/plain, */*")
            .build()

        val startTime = System.currentTimeMillis()
        try {
            clientWithTimeout(timeoutSeconds).newCall(request).execute().use { response ->
                val latency = (System.currentTimeMillis() - startTime).coerceAtLeast(1L)
                val code = response.code
                val bodyPreview = response.body?.string()?.take(180).orEmpty()
                when {
                    code in 200..299 -> ConnectionTestResult.Reachable(
                        httpStatus = code,
                        latencyMs = latency,
                        detail = if (bodyPreview.isNotBlank()) "Worker responded (HTTP $code)" else "HTTPS handshake & endpoint reachable (HTTP $code)"
                    )
                    code == 405 -> ConnectionTestResult.Reachable(
                        httpStatus = code,
                        latencyMs = latency,
                        detail = "Worker is live and expects POST requests for image generation (HTTP 405 on GET)."
                    )
                    else -> ConnectionTestResult.Unreachable(
                        reason = "Worker responded with HTTP $code${if (bodyPreview.isNotBlank()) ": $bodyPreview" else ""}",
                        httpStatus = code
                    )
                }
            }
        } catch (e: SocketTimeoutException) {
            ConnectionTestResult.Unreachable("Connection timed out while contacting Worker.")
        } catch (e: UnknownHostException) {
            ConnectionTestResult.Unreachable("Host not found. Verify your deployed *.workers.dev or custom HTTPS domain.")
        } catch (e: SSLHandshakeException) {
            ConnectionTestResult.Unreachable("HTTPS TLS error: ${e.localizedMessage ?: "Handshake failed"}")
        } catch (e: IOException) {
            ConnectionTestResult.Unreachable("Network error: ${e.localizedMessage ?: "Connection failed"}")
        }
    }

    suspend fun upscaleImage(
        upscaleEndpointUrl: String,
        imageBytes: ByteArray,
        mimeType: String,
        timeoutSeconds: Int
    ): GenerationResult = withContext(Dispatchers.IO) {
        val cleanUrl = upscaleEndpointUrl.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true) || cleanUrl.length <= 8) {
            return@withContext GenerationResult.Failure(
                errorMessage = "Upscale endpoint URL must be a valid HTTPS URL.",
                isRetryable = false
            )
        }

        val mediaType = mimeType.ifBlank { "image/png" }.toMediaType()
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "image",
                "image.${extensionForMime(mimeType)}",
                imageBytes.toRequestBody(mediaType)
            )
            .build()

        val request = Request.Builder()
            .url(cleanUrl)
            .post(multipart)
            .header("Accept", "image/png, image/jpeg, image/webp, application/json")
            .build()

        val startTime = System.currentTimeMillis()
        try {
            clientWithTimeout(timeoutSeconds).newCall(request).execute().use { response ->
                val durationMs = (System.currentTimeMillis() - startTime).coerceAtLeast(1L)
                val statusCode = response.code
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                val rawBytes = response.body?.bytes() ?: ByteArray(0)
                if (!response.isSuccessful) {
                    return@withContext GenerationResult.Failure(
                        errorMessage = extractErrorMessage(rawBytes)
                            ?: "Upscaling service failed with HTTP $statusCode.",
                        httpStatus = statusCode,
                        isRetryable = statusCode >= 500
                    )
                }
                parseImagePayload(rawBytes, contentType, statusCode, durationMs)
            }
        } catch (e: IOException) {
            GenerationResult.Failure(
                errorMessage = "Upscale request failed: ${e.localizedMessage ?: "Network error"}",
                isRetryable = true
            )
        }
    }

    internal fun validateWorkerUrl(url: String): String? {
        if (url.isBlank() ||
            url.equals(FluxModelConfig.DEFAULT_BACKEND_PLACEHOLDER, ignoreCase = true) ||
            url.contains("your-subdomain.workers.dev", ignoreCase = true)
        ) {
            return "Cloudflare Worker URL is not configured. Add your deployed HTTPS Worker URL in Settings."
        }
        if (!url.startsWith("https://", ignoreCase = true)) {
            return "Backend URL must use HTTPS (e.g. https://flux-worker.your-domain.workers.dev)."
        }
        if (url.length <= "https://".length || url.contains(" ")) {
            return "Backend URL format is invalid."
        }
        return null
    }

    internal fun parseImagePayload(
        rawBytes: ByteArray,
        contentType: String,
        httpStatus: Int,
        durationMs: Long
    ): GenerationResult {
        val imageBytes: ByteArray
        val resolvedMime: String

        if (contentType.startsWith("image/")) {
            imageBytes = rawBytes
            resolvedMime = contentType.substringBefore(';').trim()
        } else {
            val text = rawBytes.toString(Charsets.UTF_8).trim()
            if (text.startsWith("{")) {
                val json = try {
                    JSONObject(text)
                } catch (_: Exception) {
                    return GenerationResult.Failure(
                        errorMessage = "Worker returned malformed JSON response.",
                        httpStatus = httpStatus,
                        isRetryable = false
                    )
                }
                val errorText = extractErrorFromJson(json)
                if (errorText != null) {
                    return GenerationResult.Failure(
                        errorMessage = errorText,
                        httpStatus = httpStatus,
                        isRetryable = false
                    )
                }
                val base64Field = json.optString("image").ifBlank {
                    json.optJSONObject("result")?.optString("image").orEmpty()
                }
                if (base64Field.isBlank()) {
                    return GenerationResult.Failure(
                        errorMessage = "Worker JSON did not include an 'image' base64 field or binary image.",
                        httpStatus = httpStatus,
                        isRetryable = false
                    )
                }
                val pureBase64 = if (base64Field.contains(",")) {
                    base64Field.substringAfter(",")
                } else {
                    base64Field
                }
                imageBytes = try {
                    Base64.decode(pureBase64, Base64.DEFAULT)
                } catch (_: IllegalArgumentException) {
                    return GenerationResult.Failure(
                        errorMessage = "Worker returned invalid Base64 image data.",
                        httpStatus = httpStatus,
                        isRetryable = false
                    )
                }
                resolvedMime = detectMimeType(imageBytes)
            } else {
                // Attempt raw binary decode even if Worker omitted Content-Type
                imageBytes = rawBytes
                resolvedMime = detectMimeType(imageBytes)
            }
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return GenerationResult.Failure(
                errorMessage = "Response bytes could not be decoded as a valid image.",
                httpStatus = httpStatus,
                isRetryable = false
            )
        }

        return GenerationResult.Success(
            bytes = imageBytes,
            mimeType = resolvedMime,
            width = bounds.outWidth,
            height = bounds.outHeight,
            httpStatus = httpStatus,
            durationMs = durationMs
        )
    }

    private fun extractErrorMessage(rawBytes: ByteArray): String? {
        if (rawBytes.isEmpty()) return null
        val text = rawBytes.toString(Charsets.UTF_8).trim()
        if (text.startsWith("{")) {
            return try {
                extractErrorFromJson(JSONObject(text))
            } catch (_: Exception) {
                null
            }
        }
        return text.take(200).ifBlank { null }
    }

    private fun extractErrorFromJson(json: JSONObject): String? {
        val directError = json.optString("error")
        if (directError.isNotBlank()) return directError
        val message = json.optString("message")
        if (message.isNotBlank() && !json.has("image") && !json.has("result")) return message
        val errorsArray = json.optJSONArray("errors")
        if (errorsArray != null && errorsArray.length() > 0) {
            val first = errorsArray.optJSONObject(0)?.optString("message")
                ?: errorsArray.optString(0)
            if (first.isNotBlank()) return first
        }
        return null
    }

    private fun detectMimeType(bytes: ByteArray): String {
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte()
        ) {
            return "image/png"
        }
        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        ) {
            return "image/jpeg"
        }
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
        ) {
            return "image/webp"
        }
        return "image/png"
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun extensionForMime(mimeType: String): String = when {
            mimeType.contains("jpeg", ignoreCase = true) ||
                mimeType.contains("jpg", ignoreCase = true) -> "jpg"
            mimeType.contains("webp", ignoreCase = true) -> "webp"
            else -> "png"
        }
    }
}
