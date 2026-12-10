package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppSettings
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.FluxModelConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "bulk_image_generator_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val BACKEND_URL = stringPreferencesKey("backend_url")
        val UPSCALE_ENDPOINT_URL = stringPreferencesKey("upscale_endpoint_url")
        val ASPECT_RATIO = stringPreferencesKey("aspect_ratio")
        val STEPS = intPreferencesKey("flux_steps")
        val CONCURRENCY = intPreferencesKey("queue_concurrency")
        val TIMEOUT_SECONDS = intPreferencesKey("request_timeout_seconds")
        val AUTO_SAVE_TO_GALLERY = booleanPreferencesKey("auto_save_to_gallery")
        val ACTIVE_PROMPT_LIST_ID = longPreferencesKey("active_prompt_list_id")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            backendUrl = prefs[Keys.BACKEND_URL] ?: FluxModelConfig.DEFAULT_BACKEND_PLACEHOLDER,
            upscaleEndpointUrl = prefs[Keys.UPSCALE_ENDPOINT_URL] ?: "",
            aspectRatio = AspectRatioOption.fromLabel(
                prefs[Keys.ASPECT_RATIO] ?: AspectRatioOption.SQUARE_1_1.label
            ),
            steps = (prefs[Keys.STEPS] ?: FluxModelConfig.DEFAULT_STEPS)
                .coerceIn(FluxModelConfig.MIN_STEPS, FluxModelConfig.MAX_STEPS),
            concurrency = (prefs[Keys.CONCURRENCY] ?: 1).coerceIn(1, 3),
            timeoutSeconds = (prefs[Keys.TIMEOUT_SECONDS] ?: 60).coerceIn(15, 180),
            autoSaveToGallery = prefs[Keys.AUTO_SAVE_TO_GALLERY] ?: false
        )
    }

    val activePromptListIdFlow: Flow<Long?> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_PROMPT_LIST_ID]
    }

    suspend fun getSettingsSnapshot(): AppSettings = settingsFlow.first()

    suspend fun setBackendUrl(url: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.BACKEND_URL] = url.trim()
        }
    }

    suspend fun setUpscaleEndpointUrl(url: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.UPSCALE_ENDPOINT_URL] = url.trim()
        }
    }

    suspend fun setAspectRatio(option: AspectRatioOption) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.ASPECT_RATIO] = option.label
        }
    }

    suspend fun setSteps(steps: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.STEPS] = steps.coerceIn(FluxModelConfig.MIN_STEPS, FluxModelConfig.MAX_STEPS)
        }
    }

    suspend fun setConcurrency(concurrency: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.CONCURRENCY] = concurrency.coerceIn(1, 3)
        }
    }

    suspend fun setTimeoutSeconds(seconds: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.TIMEOUT_SECONDS] = seconds.coerceIn(15, 180)
        }
    }

    suspend fun setAutoSaveToGallery(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.AUTO_SAVE_TO_GALLERY] = enabled
        }
    }

    suspend fun setActivePromptListId(listId: Long) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_PROMPT_LIST_ID] = listId
        }
    }

    suspend fun getActiveListIdOrNull(): Long? = activePromptListIdFlow.first()
}
