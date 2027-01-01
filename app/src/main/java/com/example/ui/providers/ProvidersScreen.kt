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
import androidx.compose.material.icons.filled.ContentCopy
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
import com.example.data.model.ProviderRole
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
    val roleDefaults by viewModel.roleDefaults.collectAsStateWithLifecycle()
    val selectedRoleFilter by viewModel.selectedRoleFilter.collectAsStateWithLifecycle()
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
    var isDuplicatingDraft by remember { mutableStateOf(false) }
    var showEditorSheet by remember { mutableStateOf(false) }
    var pickingModelForProvider by remember { mutableStateOf<ExternalProviderConfig?>(null) }

    val displayedProviders = remember(providers, selectedRoleFilter) {
        if (selectedRoleFilter == null) providers
        else providers.filter { it.isBuiltInGemini || it.roleEnum() == selectedRoleFilter }
    }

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
                    isDuplicatingDraft = false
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

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Slot Model Tanpa Batas (${providers.count { !it.isBuiltInGemini }} endpoint BYOK tersimpan)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Pisahkan model sesuai fungsi: Chat, Thinking, Flash, Image, Video, atau TTS. Gunakan tombol \"+Model\" untuk menduplikasi Base URL & API key router yang sama (Aivoke, Decoder AI, ATM Router, OpenRouter, dll.).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = selectedRoleFilter == null,
                                onClick = { viewModel.selectRoleFilter(null) },
                                label = { Text("Semua (${providers.size})") },
                                modifier = Modifier.testTag("provider_role_filter_all")
                            )
                        }
                        items(ProviderRole.entries) { role ->
                            val roleCount = providers.count { !it.isBuiltInGemini && it.roleEnum() == role }
                            FilterChip(
                                selected = selectedRoleFilter == role,
                                onClick = { viewModel.selectRoleFilter(role) },
                                label = { Text("${role.shortLabel} ($roleCount)") },
                                modifier = Modifier.testTag("provider_role_filter_${role.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            items(displayedProviders, key = { it.id }) { provider ->
                val pRole = provider.roleEnum()
                val isActive = provider.id == activeProviderId
                val isRoleDefault = roleDefaults[pRole] == provider.id
                val isTesting = testingProviderId == provider.id
                ProviderCard(
                    provider = provider,
                    isActive = isActive,
                    isRoleDefault = isRoleDefault,
                    isTesting = isTesting,
                    onActivate = { viewModel.setActiveProviderForRole(pRole, provider.id) },
                    onTest = { viewModel.testSavedProvider(provider) },
                    onBrowseModels = {
                        pickingModelForProvider = provider
                        viewModel.fetchModelsForSavedProvider(provider)
                    },
                    onDuplicate = {
                        editingProvider = provider.copy(
                            id = "",
                            modelId = "",
                            lastTestStatus = null,
                            lastLatencyMs = null
                        )
                        isDuplicatingDraft = true
                        viewModel.clearEditorTestState()
                        showEditorSheet = true
                    },
                    onEdit = {
                        editingProvider = provider
                        isDuplicatingDraft = false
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
                isDuplicate = isDuplicatingDraft,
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
                onSave = { name, url, key, model, temp, activate, role, note ->
                    val targetId = if (isDuplicatingDraft) null else editingProvider?.id
                    val saved = viewModel.saveExternalProvider(
                        existingId = targetId,
                        name = name,
                        baseUrl = url,
                        apiKey = key,
                        modelId = model,
                        temperature = temp,
                        activateImmediately = activate,
                        role = role,
                        note = note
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
    isRoleDefault: Boolean,
    isTesting: Boolean,
    onActivate: () -> Unit,
    onTest: () -> Unit,
    onBrowseModels: () -> Unit,
    onDuplicate: () -> Unit,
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = provider.roleEnum().shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = provider.modelId,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Text(
                        text = provider.baseUrl,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (provider.note.isNotBlank()) {
                        Text(
                            text = provider.note,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val activeLabel = when {
                    isActive -> "Aktif"
                    isRoleDefault -> "Default ${provider.roleEnum().shortLabel}"
                    else -> "Pakai"
                }
                Button(
                    onClick = onActivate,
                    enabled = !isActive && !isRoleDefault,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.weight(1.1f)
                ) {
                    Text(activeLabel, maxLines = 1)
                }

                if (!provider.isBuiltInGemini) {
                    OutlinedButton(
                        onClick = onDuplicate,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Duplicate endpoint for another model", modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("+Model", maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = onBrowseModels,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.weight(0.95f)
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Cari", maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = onTest,
                        enabled = !isTesting,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.weight(0.8f)
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.NetworkCheck, contentDescription = "Test endpoint", modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(3.dp))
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
    isDuplicate: Boolean = false,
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
    onSave: (String, String, String, String, Float, Boolean, ProviderRole, String) -> Unit,
    onBack: () -> Unit = {}
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var baseUrl by remember { mutableStateOf(initial?.baseUrl ?: "https://api.openai.com/v1") }
    var apiKey by remember { mutableStateOf(initial?.apiKey ?: "") }
    var modelId by remember { mutableStateOf(initial?.modelId ?: "gpt-4o-mini") }
    var selectedRole by remember { mutableStateOf(initial?.roleEnum() ?: ProviderRole.CHAT) }
    var note by remember { mutableStateOf(initial?.note ?: "") }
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
                text = when {
                    isDuplicate -> "Tambah Model Lain dari Router Ini"
                    initial == null -> "Tambah BYOK OpenAI-Compatible"
                    else -> "Edit Konfigurasi BYOK"
                },
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f)
            )
        }

        Text(
            text = "1. Fungsi / Kategori Model:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ProviderRole.entries) { role ->
                FilterChip(
                    selected = selectedRole == role,
                    onClick = {
                        selectedRole = role
                        if (modelId.isBlank()) modelId = role.defaultModelHint
                    },
                    label = { Text(role.displayName) },
                    modifier = Modifier.testTag("byok_role_chip_${role.name.lowercase()}")
                )
            }
        }

        Text(
            text = "2. Pilih Preset atau Isi Endpoint Manual:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(PersonaAssets.providerPresets) { preset ->
                FilterChip(
                    selected = validation.normalizedBaseUrl == preset.baseUrl && modelId == preset.suggestedModel,
                    onClick = {
                        name = preset.label
                        baseUrl = preset.baseUrl
                        modelId = preset.suggestedModel
                        selectedRole = preset.defaultRole
                    },
                    label = { Text(preset.label) }
                )
            }
        }

        SuggestableOutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = "Nama Penyedia / Router *",
            placeholder = "Contoh: Aivoke / Decoder AI / ATM Router / OpenRouter",
            staticSuggestions = listOf("Aivoke", "Decoder AI", "ATM Router") + PersonaAssets.providerPresets.map { it.label },
            suggestTag = "provider_name_suggest",
            inputTag = "provider_name_input",
            singleLine = true
        )

        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("Catatan (opsional)") },
            placeholder = { Text("Contoh: Saldo token promo / khusus reasoning / suara") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("provider_note_input")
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
                text = "Jadikan default untuk fungsi ${selectedRole.shortLabel}",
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
                    activateImmediately,
                    selectedRole,
                    note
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
            Text("Simpan Model ${selectedRole.shortLabel}")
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
            if (models.any { it.id.contains("r1", ignoreCase = true) || it.id.contains("reason", ignoreCase = true) || it.id.contains("think", ignoreCase = true) }) add("Thinking")
            if (models.any { it.id.contains("flash", ignoreCase = true) || it.id.contains("mini", ignoreCase = true) || it.id.contains("turbo", ignoreCase = true) }) add("Flash")
            if (models.any { it.id.contains("image", ignoreCase = true) || it.id.contains("dall", ignoreCase = true) || it.id.contains("flux", ignoreCase = true) }) add("Image")
            if (models.any { it.id.contains("video", ignoreCase = true) || it.id.contains("sora", ignoreCase = true) || it.id.contains("veo", ignoreCase = true) }) add("Video")
            if (models.any { it.id.contains("tts", ignoreCase = true) || it.id.contains("speech", ignoreCase = true) || it.id.contains("whisper", ignoreCase = true) }) add("TTS")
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
                "Thinking" -> m.id.contains("r1", true) || m.id.contains("reason", true) || m.id.contains("think", true)
                "Flash" -> m.id.contains("flash", true) || m.id.contains("mini", true) || m.id.contains("turbo", true)
                "Image" -> m.id.contains("image", true) || m.id.contains("dall", true) || m.id.contains("flux", true)
                "Video" -> m.id.contains("video", true) || m.id.contains("sora", true) || m.id.contains("veo", true)
                "TTS" -> m.id.contains("tts", true) || m.id.contains("speech", true) || m.id.contains("whisper", true)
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
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("byok_model_family_row")
                ) {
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
