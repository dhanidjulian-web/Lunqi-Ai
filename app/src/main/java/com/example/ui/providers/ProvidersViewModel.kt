package com.example.ui.providers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ProviderVaultRepository
import com.example.data.model.ExternalProviderConfig
import com.example.data.model.GEMINI_PROVIDER_ID
import com.example.data.remote.OpenAiCompatibleClient
import com.example.data.remote.ProviderTestResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

class ProvidersViewModel(
    private val vault: ProviderVaultRepository,
    private val openAiClient: OpenAiCompatibleClient
) : ViewModel() {

    val providers: StateFlow<List<ExternalProviderConfig>> = vault.providersFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = listOf(ProviderVaultRepository.builtInGeminiProvider)
        )

    val activeProviderId: StateFlow<String> = vault.activeProviderIdFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = GEMINI_PROVIDER_ID
        )

    private val _testingProviderId = MutableStateFlow<String?>(null)
    val testingProviderId: StateFlow<String?> = _testingProviderId.asStateFlow()

    private val _editorTestResult = MutableStateFlow<ProviderTestResult?>(null)
    val editorTestResult: StateFlow<ProviderTestResult?> = _editorTestResult.asStateFlow()

    private val _isTestingInEditor = MutableStateFlow(false)
    val isTestingInEditor: StateFlow<Boolean> = _isTestingInEditor.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun setActiveProvider(providerId: String) {
        viewModelScope.launch {
            vault.setActiveProvider(providerId)
            _statusMessage.value = "Penyedia aktif diperbarui."
        }
    }

    fun testSavedProvider(config: ExternalProviderConfig) {
        if (config.isBuiltInGemini) {
            _statusMessage.value = "Google Gemini aktif via Firebase App Check (keyless)."
            return
        }
        viewModelScope.launch {
            _testingProviderId.value = config.id
            val result = openAiClient.testConnection(config)
            val updated = config.copy(
                lastTestStatus = if (result.success) "OK · ${result.latencyMs}ms" else "Failed (${result.statusCode})",
                lastLatencyMs = result.latencyMs
            )
            vault.saveProvider(updated)
            _testingProviderId.value = null
            _statusMessage.value = result.message
        }
    }

    fun testDraftEndpoint(
        name: String,
        baseUrl: String,
        apiKey: String,
        modelId: String
    ) {
        viewModelScope.launch {
            _isTestingInEditor.value = true
            _editorTestResult.value = null
            val draft = ExternalProviderConfig(
                id = "draft",
                name = name.ifBlank { "Custom Endpoint" },
                baseUrl = baseUrl,
                apiKey = apiKey,
                modelId = modelId
            )
            _editorTestResult.value = openAiClient.testConnection(draft)
            _isTestingInEditor.value = false
        }
    }

    fun clearEditorTestResult() {
        _editorTestResult.value = null
    }

    fun saveExternalProvider(
        existingId: String?,
        name: String,
        baseUrl: String,
        apiKey: String,
        modelId: String,
        temperature: Float,
        activateImmediately: Boolean
    ) {
        val cleanName = name.trim()
        val cleanUrl = baseUrl.trim()
        val cleanModel = modelId.trim()
        if (cleanName.isEmpty() || cleanUrl.isEmpty() || cleanModel.isEmpty()) {
            _statusMessage.value = "Nama, Base URL, dan Model ID wajib diisi."
            return
        }

        val lastTest = _editorTestResult.value
        val config = ExternalProviderConfig(
            id = existingId?.takeIf { it.isNotBlank() } ?: "ext_${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            baseUrl = cleanUrl,
            apiKey = apiKey.trim(),
            modelId = cleanModel,
            temperature = temperature,
            isBuiltInGemini = false,
            lastTestStatus = lastTest?.let {
                if (it.success) "OK · ${it.latencyMs}ms" else "Untested / Warning"
            },
            lastLatencyMs = lastTest?.latencyMs
        )

        viewModelScope.launch {
            vault.saveProvider(config)
            if (activateImmediately) {
                vault.setActiveProvider(config.id)
            }
            _editorTestResult.value = null
            _statusMessage.value = "Endpoint ${config.name} tersimpan aman (terenkripsi di perangkat)."
        }
    }

    fun deleteProvider(providerId: String) {
        viewModelScope.launch {
            vault.deleteProvider(providerId)
            _statusMessage.value = "Endpoint dihapus dari vault."
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }
}
