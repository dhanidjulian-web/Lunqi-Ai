package com.example.ui.providers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ExternalProviderConfig
import com.example.data.model.PersonaAssets
import com.example.ui.auth.signOut
import com.example.ui.components.SuggestChipTray
import com.example.ui.components.SuggestTogglePill
import com.example.ui.components.SuggestableOutlinedTextField
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProvidersScreen(
    viewModel: ProvidersViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val activeProviderId by viewModel.activeProviderId.collectAsStateWithLifecycle()
    val testingProviderId by viewModel.testingProviderId.collectAsStateWithLifecycle()
    val editorTestResult by viewModel.editorTestResult.collectAsStateWithLifecycle()
    val isTestingInEditor by viewModel.isTestingInEditor.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var editingProvider by remember { mutableStateOf<ExternalProviderConfig?>(null) }
    var showEditorSheet by remember { mutableStateOf(false) }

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
                    viewModel.clearEditorTestResult()
                    showEditorSheet = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_provider_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add OpenAI-compatible provider")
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
                    Text(
                        text = "AI Providers & Vault",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Kelola endpoint OpenAI-compatible & Google Gemini secara bersamaan.",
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
                            text = "Seluruh API Key pihak ketiga dienkripsi lokal menggunakan Android Keystore AES-256-GCM dan tidak pernah dikirim ke cloud.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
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
                    onEdit = {
                        editingProvider = provider
                        viewModel.clearEditorTestResult()
                        showEditorSheet = true
                    },
                    onDelete = { viewModel.deleteProvider(provider.id) }
                )
            }

            // Account & Sign Out Card
            item {
                val user = Firebase.auth.currentUser
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = user?.displayName ?: "Akun Google",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = user?.email ?: "Signed in",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = { signOut(credentialManager, scope) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "Sign out",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Keluar")
                        }
                    }
                }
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
            ProviderEditorSheetContent(
                initial = editingProvider,
                isTesting = isTestingInEditor,
                testResult = editorTestResult,
                onTest = { name, url, key, model ->
                    viewModel.testDraftEndpoint(name, url, key, model)
                },
                onSave = { name, url, key, model, temp, activate ->
                    viewModel.saveExternalProvider(
                        existingId = editingProvider?.id,
                        name = name,
                        baseUrl = url,
                        apiKey = key,
                        modelId = model,
                        temperature = temp,
                        activateImmediately = activate
                    )
                    showEditorSheet = false
                }
            )
        }
    }
}

@Composable
private fun ProviderCard(
    provider: ExternalProviderConfig,
    isActive: Boolean,
    isTesting: Boolean,
    onActivate: () -> Unit,
    onTest: () -> Unit,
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
                        onClick = onTest,
                        enabled = !isTesting,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Uji Koneksi")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderEditorSheetContent(
    initial: ExternalProviderConfig?,
    isTesting: Boolean,
    testResult: com.example.data.remote.ProviderTestResult?,
    onTest: (String, String, String, String) -> Unit,
    onSave: (String, String, String, String, Float, Boolean) -> Unit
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (initial == null) "Tambah Endpoint OpenAI-Compatible" else "Edit Endpoint",
            style = MaterialTheme.typography.headlineSmall
        )

        Text(
            text = "Preset Cepat:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(PersonaAssets.providerPresets) { preset ->
                FilterChip(
                    selected = baseUrl == preset.baseUrl,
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

        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "API Key (Terenkripsi Keystore)",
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
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(
                            imageVector = if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = "Toggle API key visibility"
                        )
                    }
                },
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("provider_apikey_input")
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

        SuggestableOutlinedTextField(
            value = modelId,
            onValueChange = { modelId = it },
            label = "Model ID *",
            placeholder = "gpt-4o-mini / llama-3.3-70b-versatile",
            staticSuggestions = PersonaAssets.providerPresets.map { it.suggestedModel },
            suggestTag = "provider_model_suggest",
            inputTag = "provider_model_input",
            singleLine = true
        )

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

        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = activateImmediately,
                onCheckedChange = { activateImmediately = it }
            )
            Text(
                text = "Jadikan penyedia aktif setelah disimpan",
                style = MaterialTheme.typography.bodySmall
            )
        }

        testResult?.let { res ->
            Surface(
                color = if (res.success) {
                    Color(0xFF163D2E)
                } else {
                    MaterialTheme.colorScheme.errorContainer
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = res.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (res.success) Color(0xFFA6F4C5) else MaterialTheme.colorScheme.onErrorContainer
                    )
                    if (res.discoveredModels.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Ketuk model untuk memilih:",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFA6F4C5)
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(res.discoveredModels) { discovered ->
                                FilterChip(
                                    selected = modelId == discovered,
                                    onClick = { modelId = discovered },
                                    label = { Text(discovered, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            OutlinedButton(
                onClick = { onTest(name, baseUrl, apiKey, modelId) },
                enabled = !isTesting,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("test_endpoint_button")
            ) {
                if (isTesting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Uji Koneksi")
                }
            }

            Button(
                onClick = { onSave(name, baseUrl, apiKey, modelId, temperature, activateImmediately) },
                enabled = name.isNotBlank() && baseUrl.isNotBlank() && modelId.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1.2f)
                    .height(50.dp)
                    .testTag("save_endpoint_button")
            ) {
                Text("Simpan Endpoint")
            }
        }
    }
}
