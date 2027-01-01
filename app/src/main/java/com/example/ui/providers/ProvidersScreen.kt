package com.example.ui.providers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.GuestLimits
import com.example.data.model.ExternalProviderConfig
import com.example.data.model.PersonaAssets
import com.example.data.remote.ByokValidationReport
import com.example.data.remote.DiscoveredModel
import com.example.data.remote.OpenAiCompatibleClient
import com.example.data.remote.ProviderTestResult
import com.example.ui.components.SuggestChipTray
import com.example.ui.components.SuggestTogglePill
import com.example.ui.components.SuggestableOutlinedTextField
import com.example.ui.components.UpgradeToDashboardDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProvidersScreen(
    viewModel: ProvidersViewModel,
    isGuestMode: Boolean = false,
    onOpenDashboard: () -> Unit = {},
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val activeProviderId by viewModel.activeProviderId.collectAsStateWithLifecycle()
    val testingProviderId by viewModel.testingProviderId.collectAsStateWithLifecycle()
    val editorTestResult by viewModel.editorTestResult.collectAsStateWithLifecycle()
    val modelProbeResult by viewModel.modelProbeResult.collectAsStateWithLifecycle()
    val discoveredModels by viewModel.discoveredModels.collectAsStateWithLifecycle()
    val isTestingInEditor by viewModel.isTestingInEditor.collectAsStateWithLifecycle()
    val isProbingModel by viewModel.isProbingModel.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val upgradePromptMessage by viewModel.upgradePromptMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var editingProvider by remember { mutableStateOf<ExternalProviderConfig?>(null) }
    var showEditorSheet by remember { mutableStateOf(false) }
    var pickingModelForProvider by remember { mutableStateOf<ExternalProviderConfig?>(null) }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingProvider = null
                    viewModel.clearEditorTestState()
                    showEditorSheet = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_provider_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add BYOK OpenAI-compatible provider")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 16.dp,
                bottom = 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            item {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("providers_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                        Text(
                            text = "BYOK & AI Providers",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Bring Your Own Key: atur Base URL & API Key OpenAI-compatible, validasi koneksi, lalu cari & pilih model.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = "API Key BYOK dienkripsi lokal dengan Android Keystore AES-256-GCM. Tes Chat hanya memvalidasi /models dan /chat/completions; Voice, Image, dan Video perlu endpoint/model yang mendukung masing-masing fitur. Model untuk Video Call juga harus mendukung input gambar/vision.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            if (isGuestMode) {
                item {
                    val customExtCount = providers.count { !it.isBuiltInGemini }
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.48f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Mode Tamu: Maksimal ${GuestLimits.MAX_EXTERNAL_PROVIDERS} endpoint BYOK ($customExtCount/${GuestLimits.MAX_EXTERNAL_PROVIDERS}).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            TextButton(onClick = onOpenDashboard) {
                                Text("Buka Dashboard")
                            }
                        }
                    }
                }
            }

            items(providers, key = { it.id }) { provider ->
                val isActive = provider.id == activeProviderId
                val isTesting = testingProviderId == provider.id
                ProviderCard(
                    provider = provider,
                    isActive = isActive,
                    isTesting = isTesting,
                    onActivate = { viewModel.setActiveProvider(provider.id) },
                    onTest = { viewModel.testSavedProvider(provider) },
                    onBrowseModels = {
                        pickingModelForProvider = provider
                        viewModel.fetchModelsForSavedProvider(provider)
                    },
                    onEdit = {
                        editingProvider = provider
                        viewModel.clearEditorTestState()
                        showEditorSheet = true
                    },
                    onDelete = { viewModel.deleteProvider(provider.id) }
                )
            }
        }
    }

    if (showEditorSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showEditorSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            ByokEditorSheetContent(
                initial = editingProvider,
                isCheckingModels = isTestingInEditor,
                isProbingModel = isProbingModel,
                endpointResult = editorTestResult,
                modelProbeResult = modelProbeResult,
                discoveredModels = discoveredModels,
                validateInputs = viewModel::validateByokDraft,
                onCheckAndFetchModels = { name, url, key, model ->
                    viewModel.testDraftEndpoint(name, url, key, model)
                },
                onTestSelectedModel = { name, url, key, model, temp ->
                    viewModel.testSelectedModelInEditor(name, url, key, model, temp)
                },
                onBack = { showEditorSheet = false },
                onSave = { name, url, key, model, temp, activate ->
                    val saved = viewModel.saveExternalProvider(
                        existingId = editingProvider?.id,
                        name = name,
                        baseUrl = url,
                        apiKey = key,
                        modelId = model,
                        temperature = temp,
                        activateImmediately = activate
                    )
                    if (saved) {
                        showEditorSheet = false
                    }
                }
            )
        }
    }

    pickingModelForProvider?.let { targetProvider ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { pickingModelForProvider = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            SavedProviderModelPickerSheet(
                provider = targetProvider,
                isLoading = isTestingInEditor,
                testResult = editorTestResult,
                discoveredModels = discoveredModels,
                onBack = { pickingModelForProvider = null },
                onRefresh = { viewModel.fetchModelsForSavedProvider(targetProvider) },
                onSelectModel = { modelId ->
                    viewModel.applyModelToSavedProvider(targetProvider, modelId)
                    pickingModelForProvider = null
                }
            )
        }
    }

    UpgradeToDashboardDialog(
        message = upgradePromptMessage,
        onDismiss = viewModel::clearUpgradePrompt,
        onGoToDashboard = onOpenDashboard
    )
}

@Composable
private fun ProviderCard(
    provider: ExternalProviderConfig,
    isActive: Boolean,
    isTesting: Boolean,
    onActivate: () -> Unit,
    onTest: () -> Unit,
    onBrowseModels: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
            }
        ),
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("provider_card_${provider.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (provider.isBuiltInGemini) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer
                    },
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (provider.isBuiltInGemini) Icons.Filled.AutoAwesome else Icons.Filled.Hub,
                            contentDescription = null,
                            tint = if (provider.isBuiltInGemini) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            }
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = provider.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isActive) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Active provider",
                                tint = Color(0xFF5CE0A8),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = "Model: ${provider.modelId}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = provider.baseUrl,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!provider.isBuiltInGemini) {
                    Row {
                        IconButton(onClick = onEdit) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit provider", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onDelete) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = "Delete provider",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            provider.lastTestStatus?.let { status ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Status: $status",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onActivate,
                    enabled = !isActive,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (isActive) "Aktif" else "Gunakan")
                }

                if (!provider.isBuiltInGemini) {
                    OutlinedButton(
                        onClick = onBrowseModels,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Model", maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = onTest,
                        enabled = !isTesting,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Uji", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ByokEditorSheetContent(
    initial: ExternalProviderConfig?,
    isCheckingModels: Boolean,
    isProbingModel: Boolean,
    endpointResult: ProviderTestResult?,
    modelProbeResult: ProviderTestResult?,
    discoveredModels: List<DiscoveredModel>,
    validateInputs: (baseUrl: String, apiKey: String) -> ByokValidationReport = { url, key ->
        OpenAiCompatibleClient().validateByokInputs(url, key)
    },
    onCheckAndFetchModels: (String, String, String, String) -> Unit,
    onTestSelectedModel: (String, String, String, String, Float) -> Unit,
    onSave: (String, String, String, String, Float, Boolean) -> Unit,
    onBack: () -> Unit = {}
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var baseUrl by remember { mutableStateOf(initial?.baseUrl ?: "https://api.openai.com/v1") }
    var apiKey by remember { mutableStateOf(initial?.apiKey ?: "") }
    var modelId by remember { mutableStateOf(initial?.modelId ?: "gpt-4o-mini") }
    var temperature by remember { mutableFloatStateOf(initial?.temperature ?: 0.85f) }
    var showKey by remember { mutableStateOf(false) }
    var activateImmediately by remember { mutableStateOf(true) }
    var apiKeySuggestEnabled by remember { mutableStateOf(false) }
    var apiKeyGuideHint by remember { mutableStateOf<String?>(null) }
    var modelSearchQuery by remember { mutableStateOf("") }
    var selectedFamilyFilter by remember { mutableStateOf("Semua") }

    val validation = remember(baseUrl, apiKey) { validateInputs(baseUrl, apiKey) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag("byok_editor_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("byok_editor_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back"
                )
            }
            Text(
                text = if (initial == null) "Tambah BYOK OpenAI-Compatible" else "Edit Konfigurasi BYOK",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f)
            )
        }

        Text(
            text = "1. Pilih Preset atau Isi Endpoint Manual:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(PersonaAssets.providerPresets) { preset ->
                FilterChip(
                    selected = validation.normalizedBaseUrl == preset.baseUrl,
                    onClick = {
                        name = preset.label
                        baseUrl = preset.baseUrl
                        modelId = preset.suggestedModel
                    },
                    label = { Text(preset.label) }
                )
            }
        }

        SuggestableOutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = "Nama Penyedia *",
            placeholder = "Contoh: OpenAI / Groq / OpenRouter",
            staticSuggestions = PersonaAssets.providerPresets.map { it.label },
            suggestTag = "provider_name_suggest",
            inputTag = "provider_name_input",
            singleLine = true
        )

        SuggestableOutlinedTextField(
            value = baseUrl,
            onValueChange = { baseUrl = it },
            label = "Base URL (OpenAI-Compatible) *",
            placeholder = "https://api.openai.com/v1",
            staticSuggestions = PersonaAssets.providerPresets.map { it.baseUrl },
            suggestTag = "provider_baseurl_suggest",
            inputTag = "provider_baseurl_input",
            singleLine = true
        )

        // Inline Live Validation Banner for Base URL
        ValidationHintLine(
            isError = validation.baseUrlError != null,
            isWarning = validation.warningMessage != null,
            text = validation.baseUrlError
                ?: validation.warningMessage
                ?: "Format URL valid → ${validation.normalizedBaseUrl}",
            testTag = "byok_url_validation_status"
        )

        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "API Key (Terenkripsi Android Keystore)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                SuggestTogglePill(
                    checked = apiKeySuggestEnabled,
                    onCheckedChange = { apiKeySuggestEnabled = it },
                    testTag = "provider_apikey_suggest"
                )
            }
            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                placeholder = { Text("sk-... (opsional untuk Ollama lokal)") },
                leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null) },
                trailingIcon = {
                    val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                clipboardManager.getText()?.text?.let { pasted ->
                                    if (pasted.isNotBlank()) apiKey = pasted.trim()
                                }
                            },
                            modifier = Modifier.testTag("paste_apikey_button")
                        ) {
                            Icon(
                                imageVector = androidx.compose.material.icons.Icons.Filled.ContentPaste,
                                contentDescription = "Paste API Key from Clipboard",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = "Toggle API key visibility"
                            )
                        }
                    }
                },
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                isError = validation.apiKeyError != null,
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("provider_apikey_input")
            )
            Spacer(modifier = Modifier.height(4.dp))
            ValidationHintLine(
                isError = validation.apiKeyError != null,
                isWarning = false,
                text = validation.apiKeyError ?: when {
                    validation.isLocalHost && apiKey.isBlank() ->
                        "Mode lokal terdeteksi — API Key boleh dikosongkan."
                    apiKey.isBlank() ->
                        "Perbaiki Base URL terlebih dahulu, atau masukkan API Key."
                    else ->
                        "Format API Key valid (${apiKey.trim().length} karakter)."
                },
                testTag = "byok_apikey_validation_status"
            )
            SuggestChipTray(
                visible = apiKeySuggestEnabled,
                suggestions = listOf(
                    "Kosongkan (Local Ollama)",
                    "Format OpenAI: sk-...",
                    "Format Groq: gsk_...",
                    "Format OpenRouter: sk-or-..."
                ),
                errorText = apiKeyGuideHint,
                onSelectSuggestion = { chosen ->
                    when {
                        chosen.startsWith("Kosongkan") -> {
                            apiKey = ""
                            apiKeyGuideHint = "API Key dikosongkan untuk endpoint Ollama lokal."
                        }
                        else -> {
                            apiKeyGuideHint = "Panduan $chosen — tempel key asli dari dashboard provider."
                        }
                    }
                },
                trayTestTag = "provider_apikey_suggest_tray"
            )
        }

        // Step 2: Check & Fetch Models
        Button(
            onClick = {
                onCheckAndFetchModels(
                    name,
                    validation.normalizedBaseUrl,
                    apiKey.trim(),
                    modelId
                )
            },
            enabled = validation.isValid && !isCheckingModels,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("test_endpoint_button")
        ) {
            if (isCheckingModels) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onSecondary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Memvalidasi & Mengambil Model...")
            } else {
                Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Cek Validasi & Cari Daftar Model")
            }
        }

        endpointResult?.let { res ->
            ProbeStatusBanner(result = res, testTag = "byok_endpoint_result_banner")
        }

        // Step 3: Search & Pick Model
        Text(
            text = "2. Cari & Pilih Model AI:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )

        if (discoveredModels.isNotEmpty()) {
            ByokModelPickerSection(
                models = discoveredModels,
                selectedModelId = modelId,
                searchQuery = modelSearchQuery,
                onSearchQueryChange = { modelSearchQuery = it },
                selectedFamily = selectedFamilyFilter,
                onSelectFamily = { selectedFamilyFilter = it },
                onSelectModel = { picked -> modelId = picked }
            )
        }

        SuggestableOutlinedTextField(
            value = modelId,
            onValueChange = { modelId = it },
            label = "Model ID Aktif *",
            placeholder = "gpt-4o-mini / llama-3.3-70b-versatile",
            staticSuggestions = if (discoveredModels.isNotEmpty()) {
                discoveredModels.take(6).map { it.id }
            } else {
                PersonaAssets.providerPresets.map { it.suggestedModel }
            },
            suggestTag = "provider_model_suggest",
            inputTag = "provider_model_input",
            singleLine = true
        )

        // Step 4: Live Chat Completion Test on Selected Model
        OutlinedButton(
            onClick = {
                onTestSelectedModel(
                    name,
                    validation.normalizedBaseUrl,
                    apiKey.trim(),
                    modelId.trim(),
                    temperature
                )
            },
            enabled = validation.isValid && modelId.isNotBlank() && !isProbingModel,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("byok_test_model_button")
        ) {
            if (isProbingModel) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Menguji Respon Chat Model...")
            } else {
                Icon(Icons.Filled.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Tes Chat Model (${modelId.ifBlank { "-" }})")
            }
        }

        modelProbeResult?.let { probe ->
            ProbeStatusBanner(result = probe, testTag = "byok_model_probe_banner")
        }

        Column {
            Text(
                text = "Temperature: ${"%.2f".format(temperature)}",
                style = MaterialTheme.typography.labelMedium
            )
            Slider(
                value = temperature,
                onValueChange = { temperature = it },
                valueRange = 0.1f..1.5f
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = activateImmediately,
                onCheckedChange = { activateImmediately = it }
            )
            Text(
                text = "Jadikan penyedia aktif setelah disimpan",
                style = MaterialTheme.typography.bodySmall
            )
        }

        Button(
            onClick = {
                onSave(
                    name,
                    validation.normalizedBaseUrl,
                    apiKey.trim(),
                    modelId.trim(),
                    temperature,
                    activateImmediately
                )
            },
            enabled = name.isNotBlank() && validation.isValid && modelId.isNotBlank(),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
                .height(52.dp)
                .testTag("save_endpoint_button")
        ) {
            Text("Simpan Endpoint BYOK")
        }
    }
}

@Composable
fun ByokModelPickerSection(
    models: List<DiscoveredModel>,
    selectedModelId: String,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    selectedFamily: String,
    onSelectFamily: (String) -> Unit,
    onSelectModel: (String) -> Unit,
    listMaxHeightDp: Int = 220
) {
    val familyChips = remember(models) {
        buildList {
            add("Semua")
            if (models.any { it.id.contains("gpt", ignoreCase = true) || it.id.contains("o1", ignoreCase = true) || it.id.contains("o3", ignoreCase = true) }) add("GPT")
            if (models.any { it.id.contains("llama", ignoreCase = true) }) add("Llama")
            if (models.any { it.id.contains("deepseek", ignoreCase = true) }) add("DeepSeek")
            if (models.any { it.id.contains("claude", ignoreCase = true) }) add("Claude")
            if (models.any { it.id.contains("gemini", ignoreCase = true) }) add("Gemini")
            if (models.any { it.id.contains("qwen", ignoreCase = true) }) add("Qwen")
            if (models.any { it.id.contains(":free", ignoreCase = true) }) add("Free")
        }
    }

    val effectiveFamily = if (selectedFamily in familyChips) selectedFamily else "Semua"

    val filteredModels = remember(models, searchQuery, effectiveFamily) {
        val q = searchQuery.trim().lowercase()
        models.filter { m ->
            val familyMatch = when (effectiveFamily) {
                "GPT" -> m.id.contains("gpt", true) || m.id.contains("o1", true) || m.id.contains("o3", true)
                "Llama" -> m.id.contains("llama", true)
                "DeepSeek" -> m.id.contains("deepseek", true)
                "Claude" -> m.id.contains("claude", true)
                "Gemini" -> m.id.contains("gemini", true)
                "Qwen" -> m.id.contains("qwen", true)
                "Free" -> m.id.contains(":free", true)
                else -> true
            }
            val queryMatch = q.isEmpty() ||
                m.id.lowercase().contains(q) ||
                m.ownedBy.lowercase().contains(q)
            familyMatch && queryMatch
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("byok_model_picker_section")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Daftar Model Endpoint (${filteredModels.size}/${models.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Cari nama model (gpt-4o, llama, deepseek...)") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search models") },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear model search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("byok_model_search_input")
            )

            if (familyChips.size > 1) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(familyChips) { family ->
                        FilterChip(
                            selected = effectiveFamily == family,
                            onClick = { onSelectFamily(family) },
                            label = { Text(family, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            if (filteredModels.isEmpty()) {
                Text(
                    text = "Tidak ada model yang cocok dengan pencarian \"$searchQuery\".",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = listMaxHeightDp.dp)
                        .testTag("byok_discovered_models_list")
                ) {
                    items(filteredModels, key = { it.id }) { model ->
                        val isSelected = model.id == selectedModelId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectModel(model.id) }
                                .padding(horizontal = 8.dp, vertical = 10.dp)
                                .testTag("byok_model_item_${model.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = model.id,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val metaParts = buildList {
                                    if (model.ownedBy.isNotBlank()) add(model.ownedBy)
                                    model.contextLength?.let { ctx ->
                                        add(if (ctx >= 1000) "${ctx / 1000}K ctx" else "$ctx ctx")
                                    }
                                }
                                if (metaParts.isNotEmpty()) {
                                    Text(
                                        text = metaParts.joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected model",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedProviderModelPickerSheet(
    provider: ExternalProviderConfig,
    isLoading: Boolean,
    testResult: ProviderTestResult?,
    discoveredModels: List<DiscoveredModel>,
    onRefresh: () -> Unit,
    onSelectModel: (String) -> Unit,
    onBack: () -> Unit = {}
) {
    var query by remember { mutableStateOf("") }
    var family by remember { mutableStateOf("Semua") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("saved_picker_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back"
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Pilih Model · ${provider.name}",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "Aktif saat ini: ${provider.modelId}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            OutlinedButton(onClick = onRefresh, enabled = !isLoading) {
                Text("Muat Ulang")
            }
        }

        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            testResult?.let { res ->
                ProbeStatusBanner(result = res, testTag = "saved_picker_status_banner")
            }
            if (discoveredModels.isNotEmpty()) {
                ByokModelPickerSection(
                    models = discoveredModels,
                    selectedModelId = provider.modelId,
                    searchQuery = query,
                    onSearchQueryChange = { query = it },
                    selectedFamily = family,
                    onSelectFamily = { family = it },
                    onSelectModel = onSelectModel,
                    listMaxHeightDp = 360
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun ValidationHintLine(
    isError: Boolean,
    isWarning: Boolean,
    text: String,
    testTag: String
) {
    val color = when {
        isError -> MaterialTheme.colorScheme.error
        isWarning -> Color(0xFFFFB74D)
        else -> Color(0xFF5CE0A8)
    }
    val icon = when {
        isError -> Icons.Filled.ErrorOutline
        isWarning -> Icons.Filled.WarningAmber
        else -> Icons.Filled.CheckCircle
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ProbeStatusBanner(
    result: ProviderTestResult,
    testTag: String
) {
    Surface(
        color = if (result.success) {
            Color(0xFF163D2E)
        } else {
            MaterialTheme.colorScheme.errorContainer
        },
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Text(
            text = result.message,
            style = MaterialTheme.typography.bodySmall,
            color = if (result.success) Color(0xFFA6F4C5) else MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(12.dp)
        )
    }
}
