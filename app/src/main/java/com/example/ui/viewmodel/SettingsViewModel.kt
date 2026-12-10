package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SettingsRepository
import com.example.data.remote.CloudflareWorkerClient
import com.example.data.remote.ConnectionTestResult
import com.example.domain.model.AppSettings
import com.example.domain.model.AspectRatioOption
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val isTestingConnection: Boolean = false,
    val connectionTestResult: ConnectionTestResult? = null
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val workerClient: CloudflareWorkerClient
) : ViewModel() {

    private val _isTesting = MutableStateFlow(false)
    private val _testResult = MutableStateFlow<ConnectionTestResult?>(null)

    private val _events = MutableSharedFlow<String>()
    val events = _events.asSharedFlow()

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.settingsFlow,
        _isTesting,
        _testResult
    ) { settings, testing, result ->
        SettingsUiState(
            settings = settings,
            isTestingConnection = testing,
            connectionTestResult = result
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState()
    )

    fun saveBackendUrl(url: String) {
        viewModelScope.launch {
            settingsRepository.setBackendUrl(url)
            _testResult.value = null
            _events.emit("Backend URL saved")
        }
    }

    fun testConnection(urlToTest: String) {
        if (_isTesting.value) return
        viewModelScope.launch {
            _isTesting.value = true
            settingsRepository.setBackendUrl(urlToTest)
            val result = workerClient.testConnection(urlToTest)
            _testResult.value = result
            _isTesting.value = false
        }
    }

    fun saveUpscaleEndpoint(url: String) {
        viewModelScope.launch {
            settingsRepository.setUpscaleEndpointUrl(url)
            _events.emit(
                if (url.isBlank()) "Upscaling endpoint cleared"
                else "Upscaling endpoint saved"
            )
        }
    }

    fun selectAspectRatio(option: AspectRatioOption) {
        viewModelScope.launch {
            settingsRepository.setAspectRatio(option)
        }
    }

    fun setSteps(steps: Int) {
        viewModelScope.launch {
            settingsRepository.setSteps(steps)
        }
    }

    fun setConcurrency(concurrency: Int) {
        viewModelScope.launch {
            settingsRepository.setConcurrency(concurrency)
        }
    }

    fun setTimeoutSeconds(seconds: Int) {
        viewModelScope.launch {
            settingsRepository.setTimeoutSeconds(seconds)
        }
    }

    fun setAutoSaveToGallery(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAutoSaveToGallery(enabled)
        }
    }
}
