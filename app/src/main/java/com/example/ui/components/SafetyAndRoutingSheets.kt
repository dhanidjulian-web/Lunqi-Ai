package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explicit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AgeVerificationPolicy
import com.example.data.local.CorePersonaEntry
import com.example.data.local.CorePersonaGroup
import com.example.data.local.MediaRouteMode
import com.example.data.local.MediaRoutingConfig
import com.example.data.local.MediaRoutingResolver
import com.example.data.local.ProviderVaultRepository
import com.example.data.local.ResolvedMediaRoute
import com.example.data.local.SafetyAndMediaState
import com.example.data.model.ExternalProviderConfig
import com.example.data.repository.AppSession

@Composable
fun AgeVerificationDialog(
    initialBirthYear: Int? = null,
    initialBirthMonth: Int? = null,
    initialBirthDay: Int? = null,
    onDismiss: () -> Unit,
    onConfirmAge: (birthYear: Int, birthMonth: Int, birthDay: Int, consentConfirmed: Boolean) -> Unit
) {
    var yearText by remember { mutableStateOf(initialBirthYear?.toString().orEmpty()) }
    var monthText by remember { mutableStateOf((initialBirthMonth ?: 1).toString()) }
    var dayText by remember { mutableStateOf((initialBirthDay ?: 1).toString()) }
    var consentChecked by remember { mutableStateOf(false) }

    val parsedYear = yearText.trim().toIntOrNull()
    val parsedMonth = monthText.trim().toIntOrNull() ?: 1
    val parsedDay = dayText.trim().toIntOrNull() ?: 1
    val validation = remember(parsedYear, parsedMonth, parsedDay, consentChecked) {
        AgeVerificationPolicy.validateBirthDate(
            birthYear = parsedYear,
            birthMonth = parsedMonth,
            birthDay = parsedDay,
            adultConsentConfirmed = consentChecked
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("age_gate_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Filled.Explicit,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("age_gate_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back"
                    )
                }
                Text("Verifikasi Umur 18+")
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Fitur Unfiltered / NSFW hanya untuk pengguna berusia minimal 18 tahun. Masukkan tanggal lahir Anda untuk membuka mode ini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = dayText,
                        onValueChange = { if (it.length <= 2) dayText = it.filter(Char::isDigit) },
                        label = { Text("Tgl") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(0.8f)
                            .testTag("age_birth_day_input")
                    )
                    OutlinedTextField(
                        value = monthText,
                        onValueChange = { if (it.length <= 2) monthText = it.filter(Char::isDigit) },
                        label = { Text("Bln") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(0.8f)
                            .testTag("age_birth_month_input")
                    )
                    OutlinedTextField(
                        value = yearText,
                        onValueChange = { if (it.length <= 4) yearText = it.filter(Char::isDigit) },
                        label = { Text("Tahun *") },
                        placeholder = { Text("1995") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("age_birth_year_input")
                    )
                }

                if (yearText.isNotBlank() && validation.errorMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = validation.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier
                                .padding(10.dp)
                                .testTag("age_validation_error_text")
                        )
                    }
                } else if (validation.computedAge >= AgeVerificationPolicy.MIN_ADULT_AGE && yearText.isNotBlank()) {
                    Surface(
                        color = Color(0xFF163D2E),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Usia terdeteksi: ${validation.computedAge} tahun (Memenuhi syarat 18+)",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFA6F4C5),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = consentChecked,
                        onCheckedChange = { consentChecked = it },
                        modifier = Modifier.testTag("age_consent_checkbox")
                    )
                    Text(
                        text = "Saya menyatakan berusia ≥18 tahun & memahami bahwa hasil tetap mengikuti kebijakan masing-masing model/provider.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val y = parsedYear ?: return@Button
                    onConfirmAge(y, parsedMonth, parsedDay, consentChecked)
                },
                enabled = validation.isValidAdult,
                modifier = Modifier.testTag("age_verify_confirm_button")
            ) {
                Text("Verifikasi & Aktifkan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
fun SafetyUnfilteredCard(
    safetyState: SafetyAndMediaState,
    onOpenAgeVerification: () -> Unit,
    onToggleNsfw: (Boolean) -> Unit,
    onRevokeVerification: () -> Unit,
    modifier: Modifier = Modifier,
    onToggleUnfiltered: (Boolean) -> Unit = onToggleNsfw
) {
    val unfilteredActive = safetyState.isEffectiveUnfilteredActive
    val nsfwActive = safetyState.isEffectiveNsfwActive
    val anyActive = safetyState.isEffectiveAnyAdultActive

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (anyActive) {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)
            }
        ),
        border = BorderStroke(
            1.dp,
            if (anyActive) MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("safety_unfiltered_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = if (safetyState.isAge18Verified) Icons.Filled.VerifiedUser else Icons.Filled.Lock,
                    contentDescription = null,
                    tint = if (anyActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Verifikasi 18+ · Unfiltered & NSFW",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            anyActive -> {
                                val parts = buildList {
                                    if (unfilteredActive) add("Unfiltered ON")
                                    if (nsfwActive) add("NSFW ON")
                                }
                                "${parts.joinToString(" · ")} (mengikuti kebijakan model)"
                            }
                            safetyState.isAge18Verified ->
                                "Umur 18+ terverifikasi (Tahun ${safetyState.verifiedBirthYear ?: "-"}) · Semua filter standar"
                            else ->
                                "Terkunci · Verifikasi usia 18+ diperlukan sebelum mengaktifkan"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            // Toggle 1: Mode Unfiltered (On/Off)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Mode Unfiltered",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (unfilteredActive) {
                            "ON · Hapus sensor tambahan & wrapper pembatasan app"
                        } else {
                            "OFF · Gunakan filter respons standar aplikasi"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (unfilteredActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = unfilteredActive,
                    onCheckedChange = { checked ->
                        if (checked && !safetyState.isAge18Verified) {
                            onOpenAgeVerification()
                        } else {
                            onToggleUnfiltered(checked)
                        }
                    },
                    modifier = Modifier.testTag("unfiltered_toggle_switch")
                )
            }

            // Toggle 2: Mode NSFW 18+ (On/Off)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Mode NSFW (18+)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (nsfwActive) {
                            "ON · Izinkan roleplay dewasa & HarmBlockThreshold.NONE"
                        } else {
                            "OFF · Konten eksplisit dewasa diblokir di level app"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (nsfwActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = nsfwActive,
                    onCheckedChange = { checked ->
                        if (checked && !safetyState.isAge18Verified) {
                            onOpenAgeVerification()
                        } else {
                            onToggleNsfw(checked)
                        }
                    },
                    modifier = Modifier.testTag("nsfw_toggle_switch")
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Unfiltered dan NSFW dapat dinyalakan/dimatikan terpisah setelah verifikasi 18+. Hasil akhir tetap bergantung kebijakan masing-masing model / BYOK provider.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (!safetyState.isAge18Verified) {
                    Button(
                        onClick = onOpenAgeVerification,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_age_verify_button")
                    ) {
                        Text("Verifikasi Umur 18+")
                    }
                } else {
                    OutlinedButton(
                        onClick = onRevokeVerification,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("revoke_age_verify_button")
                    ) {
                        Text("Cabut Verifikasi 18+ & Matikan Semua")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaRoutingConfigCard(
    session: AppSession,
    routing: MediaRoutingConfig,
    activeProviderId: String,
    providers: List<ExternalProviderConfig>,
    onUpdateRouting: ((MediaRoutingConfig) -> MediaRoutingConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val extProviders = remember(providers) { providers.filter { !it.isBuiltInGemini } }
    val voiceResolved = remember(routing, session, activeProviderId, providers) {
        MediaRoutingResolver.resolveVoiceRoute(routing, session, activeProviderId, providers)
    }
    val imageResolved = remember(routing, session, activeProviderId, providers) {
        MediaRoutingResolver.resolveImageRoute(routing, session, activeProviderId, providers)
    }
    val videoResolved = remember(routing, session, activeProviderId, providers) {
        MediaRoutingResolver.resolveVideoRoute(routing, session, activeProviderId, providers)
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("media_routing_config_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Hub, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Konfigurasi Routing Voice · Image · Video",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Status Akun: ${voiceResolved.accountStatusLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Voice Routing
            MediaChannelSection(
                icon = Icons.Filled.GraphicEq,
                title = "Modul Voice (TTS & Voice Call)",
                mode = routing.voiceRouteMode,
                resolved = voiceResolved,
                extProviders = extProviders,
                selectedProviderId = routing.voiceProviderId,
                modelValue = routing.voiceExternalModel,
                modelLabel = "Model TTS (/audio/speech)",
                voiceValue = routing.voiceExternalVoice,
                testTagPrefix = "route_voice",
                onSelectMode = { mode -> onUpdateRouting { it.copy(voiceRouteMode = mode) } },
                onSelectProvider = { id -> onUpdateRouting { it.copy(voiceProviderId = id) } },
                onModelChange = { m -> onUpdateRouting { it.copy(voiceExternalModel = m) } },
                onVoiceChange = { v -> onUpdateRouting { it.copy(voiceExternalVoice = v) } }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            // Image Routing
            MediaChannelSection(
                icon = Icons.Filled.Image,
                title = "Modul Image (Avatar & Foto Studio)",
                mode = routing.imageRouteMode,
                resolved = imageResolved,
                extProviders = extProviders,
                selectedProviderId = routing.imageProviderId,
                modelValue = routing.imageExternalModel,
                modelLabel = "Model Image (/images/generations)",
                voiceValue = null,
                testTagPrefix = "route_image",
                onSelectMode = { mode -> onUpdateRouting { it.copy(imageRouteMode = mode) } },
                onSelectProvider = { id -> onUpdateRouting { it.copy(imageProviderId = id) } },
                onModelChange = { m -> onUpdateRouting { it.copy(imageExternalModel = m) } }
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Pakai Gemini 3 Pro Image otomatis saat Login Google",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = routing.imageUseProWhenGoogleSignedIn,
                    onCheckedChange = { checked ->
                        onUpdateRouting { it.copy(imageUseProWhenGoogleSignedIn = checked) }
                    }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            // Video Routing
            MediaChannelSection(
                icon = Icons.Filled.Movie,
                title = "Modul Video (Reel .MP4 / External API)",
                mode = routing.videoRouteMode,
                resolved = videoResolved,
                extProviders = extProviders,
                selectedProviderId = routing.videoProviderId,
                modelValue = routing.videoExternalModel,
                modelLabel = "Model Video (/videos/generations)",
                voiceValue = null,
                testTagPrefix = "route_video",
                onSelectMode = { mode -> onUpdateRouting { it.copy(videoRouteMode = mode) } },
                onSelectProvider = { id -> onUpdateRouting { it.copy(videoProviderId = id) } },
                onModelChange = { m -> onUpdateRouting { it.copy(videoExternalModel = m) } }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Batasi fitur opsional saat konektor cloud belum aktif (nonaktif default)",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = routing.respectGoogleAccountLimits,
                    onCheckedChange = { checked ->
                        onUpdateRouting { it.copy(respectGoogleAccountLimits = checked) }
                    },
                    modifier = Modifier.testTag("respect_google_limits_switch")
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Fallback otomatis ke Gemini bila endpoint BYOK error",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = routing.fallbackToGeminiOnExternalError,
                    onCheckedChange = { checked ->
                        onUpdateRouting { it.copy(fallbackToGeminiOnExternalError = checked) }
                    },
                    modifier = Modifier.testTag("fallback_gemini_switch")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MediaChannelSection(
    icon: ImageVector,
    title: String,
    mode: MediaRouteMode,
    resolved: ResolvedMediaRoute,
    extProviders: List<ExternalProviderConfig>,
    selectedProviderId: String,
    modelValue: String,
    modelLabel: String,
    voiceValue: String?,
    testTagPrefix: String,
    onSelectMode: (MediaRouteMode) -> Unit,
    onSelectProvider: (String) -> Unit,
    onModelChange: (String) -> Unit,
    onVoiceChange: ((String) -> Unit)? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
            Text(text = title, style = MaterialTheme.typography.labelLarge)
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MediaRouteMode.entries.forEach { entry ->
                FilterChip(
                    selected = mode == entry,
                    onClick = { onSelectMode(entry) },
                    label = { Text(entry.displayName, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("${testTagPrefix}_mode_${entry.name}")
                )
            }
        }

        if (mode == MediaRouteMode.EXTERNAL_BYOK || (mode == MediaRouteMode.AUTO_FOLLOW_ACTIVE && extProviders.isNotEmpty())) {
            if (extProviders.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = selectedProviderId.isBlank(),
                            onClick = { onSelectProvider("") },
                            label = { Text("Ikuti Aktif", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                    items(extProviders, key = { it.id }) { p ->
                        FilterChip(
                            selected = selectedProviderId == p.id,
                            onClick = { onSelectProvider(p.id) },
                            label = { Text(p.name, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
            if (mode == MediaRouteMode.EXTERNAL_BYOK) {
                OutlinedTextField(
                    value = modelValue,
                    onValueChange = onModelChange,
                    label = { Text(modelLabel) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (voiceValue != null && onVoiceChange != null) {
                    OutlinedTextField(
                        value = voiceValue,
                        onValueChange = onVoiceChange,
                        label = { Text("Nama Voice OpenAI-Compatible (mis. nova, shimmer, alloy)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Target aktif: ${resolved.routeSummary}" +
                    (resolved.lockedReason?.let { " · ⚠ $it" } ?: ""),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = if (resolved.isAllowed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("${testTagPrefix}_resolved_summary")
            )
        }
    }
}

@Composable
fun CorePersonaPickerSheetContent(
    title: String,
    entries: List<CorePersonaEntry>,
    onSelectEntry: (CorePersonaEntry) -> Unit,
    onBack: (() -> Unit)? = null
) {
    var query by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf<CorePersonaGroup?>(null) }

    val filtered = remember(entries, query, selectedGroup) {
        val q = query.trim().lowercase()
        entries.filter { entry ->
            val groupMatch = selectedGroup == null || entry.group == selectedGroup
            val queryMatch = q.isEmpty() ||
                entry.persona.name.lowercase().contains(q) ||
                entry.code.lowercase().contains(q) ||
                entry.subgroup.lowercase().contains(q) ||
                entry.role.lowercase().contains(q) ||
                entry.persona.tagline.lowercase().contains(q)
            groupMatch && queryMatch
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag("core_persona_picker_sheet"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("core_picker_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back"
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = "Tersedia ${entries.size} persona siap pakai (25 Live Guide + 250 Musyawarah Planner + 250 Goro Executor).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Cari nama, kode (#001), atau peran...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search core personas") },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("core_picker_search_input")
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = selectedGroup == null,
                    onClick = { selectedGroup = null },
                    label = { Text("Semua (${entries.size})") }
                )
            }
            items(CorePersonaGroup.entries) { group ->
                val groupCount = when (group) {
                    CorePersonaGroup.AI_LIVE_GUIDE -> 25
                    CorePersonaGroup.MUSYAWARAH_PLANNER -> 250
                    CorePersonaGroup.GORO_EXECUTOR -> 250
                }
                FilterChip(
                    selected = selectedGroup == group,
                    onClick = { selectedGroup = if (selectedGroup == group) null else group },
                    label = { Text("${group.displayName} ($groupCount)") }
                )
            }
        }

        if (filtered.isEmpty()) {
            Text(
                text = "Tidak ada Core Persona yang cocok.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .testTag("core_picker_list"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.persona.id }) { entry ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectEntry(entry) }
                            .testTag("core_picker_item_${entry.persona.id}")
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = entry.code,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = entry.persona.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${entry.group.displayName} · ${entry.subgroup}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = entry.role.ifBlank { entry.persona.tagline },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun CharacterMemoryDialog(
    personaName: String,
    memorySummary: com.example.data.local.PersonaLongTermMemorySummary?,
    onDismiss: () -> Unit,
    onClearMemory: () -> Unit,
    onExportTranscript: () -> Unit
) {
    if (memorySummary == null) return
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("character_memory_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Hub,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text("Memori Jangka Panjang · $personaName")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Sistem ingatan persisten mencatat seluruh percakapan secara rapi agar karakter tetap konsisten dan mengenali konteks interaksi sebelumnya.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Statistik Ingatan:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text("• Total Pesan Tercatat: ${memorySummary.totalMessages}", style = MaterialTheme.typography.bodySmall)
                        Text("• Pesan Pengguna: ${memorySummary.userMessageCount} | Balasan Persona: ${memorySummary.modelMessageCount}", style = MaterialTheme.typography.bodySmall)
                        Text("• Topik Utama: ${memorySummary.keyTopics.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Ringkasan Memori Kontekstual:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                        Text(memorySummary.memorySummaryText, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onExportTranscript,
                    modifier = Modifier.testTag("export_memory_button")
                ) {
                    Text("Ekspor")
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_memory_button")
                ) {
                    Text("Tutup")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onClearMemory,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Text("Bersihkan Memori")
            }
        }
    )
}


