package com.example.ui.providers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ProviderVaultRepository
import com.example.data.model.ExternalProviderConfig
import com.example.data.model.GEMINI_PROVIDER_ID
import com.example.data.model.ProviderRole
import com.example.data.remote.ByokValidationReport
import com.example.data.remote.DiscoveredModel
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
    private val openAiClient: OpenAiCompatibleClient,
    val isGuestMode: Boolean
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

    val roleDefaults: StateFlow<Map<ProviderRole, String>> = vault.roleDefaultsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyMap()
        )

    private val _selectedRoleFilter = MutableStateFlow<ProviderRole?>(null)
    val selectedRoleFilter: StateFlow<ProviderRole?> = _selectedRoleFilter.asStateFlow()

    private val _testingProviderId = MutableStateFlow<String?>(null)
    val testingProviderId: StateFlow<String?> = _testingProviderId.asStateFlow()

    private val _editorTestResult = MutableStateFlow<ProviderTestResult?>(null)
    val editorTestResult: StateFlow<ProviderTestResult?> = _editorTestResult.asStateFlow()

    private val _modelProbeResult = MutableStateFlow<ProviderTestResult?>(null)
    val modelProbeResult: StateFlow<ProviderTestResult?> = _modelProbeResult.asStateFlow()

    private val _discoveredModels = MutableStateFlow<List<DiscoveredModel>>(emptyList())
    val discoveredModels: StateFlow<List<DiscoveredModel>> = _discoveredModels.asStateFlow()

    private val _isTestingInEditor = MutableStateFlow(false)
    val isTestingInEditor: StateFlow<Boolean> = _isTestingInEditor.asStateFlow()

    private val _isProbingModel = MutableStateFlow(false)
    val isProbingModel: StateFlow<Boolean> = _isProbingModel.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _upgradePromptMessage = MutableStateFlow<String?>(null)
    val upgradePromptMessage: StateFlow<String?> = _upgradePromptMessage.asStateFlow()

    fun selectRoleFilter(role: ProviderRole?) {
        _selectedRoleFilter.value = role
    }

    fun validateByokDraft(baseUrl: String, apiKey: String): ByokValidationReport {
        return openAiClient.validateByokInputs(baseUrl, apiKey)
    }

    fun setActiveProvider(providerId: String) {
        viewModelScope.launch {
            vault.setActiveProvider(providerId)
            _statusMessage.value = "Penyedia aktif diperbarui."
        }
    }

    fun setActiveProviderForRole(role: ProviderRole, providerId: String) {
        viewModelScope.launch {
            vault.setActiveProviderForRole(role, providerId)
            _statusMessage.value = "Default ${role.shortLabel} diperbarui."
        }
    }

    fun testSavedProvider(config: ExternalProviderConfig) {
        if (config.isBuiltInGemini) {
            _statusMessage.value = "Google Gemini aktif via Firebase App Check (keyless)."
            return
        }
        viewModelScope.launch {
            _testingProviderId.value = config.id
            val modelCheck = openAiClient.fetchAndValidateEndpoint(config.baseUrl, config.apiKey, config.modelId)
            val isChatCapable = config.roleEnum() in setOf(ProviderRole.CHAT, ProviderRole.THINKING, ProviderRole.FLASH)
            val probe = if (isChatCapable && modelCheck.success && !modelCheck.chatProbePassed && config.modelId.isNotBlank()) {
                openAiClient.testModelCompletion(config)
            } else {
                modelCheck
            }
            val updated = config.copy(
                lastTestStatus = if (probe.success) {
                    if (isChatCapable) "Verified · ${probe.latencyMs}ms" else "Models OK · ${probe.latencyMs}ms"
                } else {
                    "Failed (${probe.statusCode})"
                },
                lastLatencyMs = probe.latencyMs
            )
            vault.saveProvider(updated)
            _testingProviderId.value = null
            _statusMessage.value = probe.message
        }
    }

    fun fetchModelsForSavedProvider(config: ExternalProviderConfig) {
        viewModelScope.launch {
            _isTestingInEditor.value = true
            _editorTestResult.value = null
            _modelProbeResult.value = null
            val res = openAiClient.fetchAndValidateEndpoint(
                baseUrl = config.baseUrl,
                apiKey = config.apiKey,
                preferredModelId = config.modelId
            )
            _editorTestResult.value = res
            _discoveredModels.value = res.discoveredModelInfos
            _isTestingInEditor.value = false
        }
    }

    fun applyModelToSavedProvider(config: ExternalProviderConfig, newModelId: String) {
        val cleanModel = newModelId.trim()
        if (cleanModel.isEmpty()) return
        viewModelScope.launch {
            vault.saveProvider(config.copy(modelId = cleanModel))
            vault.setActiveProviderForRole(config.roleEnum(), config.id)
            _statusMessage.value = "Model '${cleanModel}' dipilih & diaktifkan (${config.roleEnum().shortLabel}) untuk ${config.name}."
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
            val res = openAiClient.fetchAndValidateEndpoint(
                baseUrl = baseUrl,
                apiKey = apiKey,
                preferredModelId = modelId
            )
            _editorTestResult.value = res
            if (res.discoveredModelInfos.isNotEmpty()) {
                _discoveredModels.value = res.discoveredModelInfos
            } else if (res.discoveredModels.isNotEmpty()) {
                _discoveredModels.value = res.discoveredModels.map { DiscoveredModel(id = it) }
            }
            _isTestingInEditor.value = false
        }
    }

    fun testSelectedModelInEditor(
        name: String,
        baseUrl: String,
        apiKey: String,
        modelId: String,
        temperature: Float
    ) {
        viewModelScope.launch {
            _isProbingModel.value = true
            _modelProbeResult.value = null
            val draft = ExternalProviderConfig(
                id = "draft_probe",
                name = name.ifBlank { "BYOK Endpoint" },
                baseUrl = baseUrl,
                apiKey = apiKey,
                modelId = modelId,
                temperature = temperature
            )
            _modelProbeResult.value = openAiClient.testModelCompletion(draft)
            _isProbingModel.value = false
        }
    }

    fun clearEditorTestState() {
        _editorTestResult.value = null
        _modelProbeResult.value = null
        _discoveredModels.value = emptyList()
    }

    fun saveExternalProvider(
        existingId: String?,
        name: String,
        baseUrl: String,
        apiKey: String,
        modelId: String,
        temperature: Float,
        activateImmediately: Boolean,
        role: ProviderRole = ProviderRole.CHAT,
        note: String = ""
    ): Boolean {
        val cleanName = name.trim()
        val cleanModel = modelId.trim()
        val validation = openAiClient.validateByokInputs(baseUrl, apiKey)
        if (cleanName.isEmpty() || !validation.isValid || cleanModel.isEmpty()) {
            _statusMessage.value = validation.baseUrlError
                ?: validation.apiKeyError
                ?: "Nama, Base URL, dan Model ID wajib diisi dengan format valid."
            return false
        }

        val lastProbe = _modelProbeResult.value ?: _editorTestResult.value
        val statusLabel = when {
            lastProbe?.chatProbePassed == true -> "Verified · ${lastProbe.latencyMs}ms"
            lastProbe?.success == true -> "Models OK · ${lastProbe.latencyMs}ms"
            lastProbe != null -> "Untested / Warning"
            else -> null
        }

        val config = ExternalProviderConfig(
            id = existingId?.takeIf { it.isNotBlank() } ?: "ext_${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            baseUrl = validation.normalizedBaseUrl,
            apiKey = apiKey.trim(),
            modelId = cleanModel,
            temperature = temperature,
            isBuiltInGemini = false,
            lastTestStatus = statusLabel,
            lastLatencyMs = lastProbe?.latencyMs,
            role = role.name,
            note = note.trim()
        )

        viewModelScope.launch {
            vault.saveProvider(config)
            if (activateImmediately) {
                vault.setActiveProviderForRole(role, config.id)
            }
            clearEditorTestState()
            _statusMessage.value = "Endpoint ${config.name} · ${role.shortLabel} (${config.modelId}) tersimpan aman."
        }
        return true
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

    fun clearUpgradePrompt() {
        _upgradePromptMessage.value = null
    }
}
