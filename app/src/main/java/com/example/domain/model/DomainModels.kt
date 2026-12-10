package com.example.domain.model

enum class AspectRatioOption(
    val label: String,
    val width: Int,
    val height: Int
) {
    SQUARE_1_1("1:1", 1024, 1024),
    LANDSCAPE_16_9("16:9", 1024, 576),
    PORTRAIT_9_16("9:16", 576, 1024),
    CLASSIC_4_3("4:3", 1024, 768);

    val dimensionText: String
        get() = "${width}×${height}"

    companion object {
        fun fromLabel(label: String): AspectRatioOption =
            entries.firstOrNull { it.label == label } ?: SQUARE_1_1
    }
}

enum class BatchStatus {
    IDLE,
    RUNNING,
    PAUSED,
    COMPLETED,
    CANCELLED
}

enum class TaskStatus {
    PENDING,
    GENERATING,
    COMPLETED,
    FAILED,
    CANCELLED
}

object FluxModelConfig {
    const val MODEL_ID = "@cf/black-forest-labs/flux-1-schnell"
    const val MODEL_DISPLAY_NAME = "FLUX.1 Schnell"
    const val MIN_STEPS = 1
    const val MAX_STEPS = 8
    const val DEFAULT_STEPS = 4
    const val MAX_PROMPTS_PER_BATCH = 200
    const val DEFAULT_BACKEND_PLACEHOLDER = "https://your-flux-worker.your-subdomain.workers.dev"
}

data class AppSettings(
    val backendUrl: String = FluxModelConfig.DEFAULT_BACKEND_PLACEHOLDER,
    val upscaleEndpointUrl: String = "",
    val aspectRatio: AspectRatioOption = AspectRatioOption.SQUARE_1_1,
    val steps: Int = FluxModelConfig.DEFAULT_STEPS,
    val concurrency: Int = 1,
    val timeoutSeconds: Int = 60,
    val autoSaveToGallery: Boolean = false
) {
    val isBackendConfigured: Boolean
        get() {
            val trimmed = backendUrl.trim()
            return trimmed.startsWith("https://", ignoreCase = true) &&
                trimmed.length > "https://".length &&
                !trimmed.equals(FluxModelConfig.DEFAULT_BACKEND_PLACEHOLDER, ignoreCase = true) &&
                !trimmed.contains("your-subdomain.workers.dev", ignoreCase = true)
        }

    val isUpscaleConfigured: Boolean
        get() {
            val trimmed = upscaleEndpointUrl.trim()
            return trimmed.startsWith("https://", ignoreCase = true) &&
                trimmed.length > "https://".length
        }
}
