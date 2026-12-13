package com.example.ui.creator

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.GuestLimits
import com.example.data.model.PersonaAssets
import com.example.data.model.PersonaCategory
import com.example.ui.components.CorePersonaPickerSheetContent
import com.example.ui.components.PersonaAvatar
import com.example.ui.components.SuggestableOutlinedTextField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private val suggestedTraits = listOf(
    "Warm", "Witty", "Playful", "Empathetic", "Analytical",
    "Poetic", "Supportive", "Adventurous", "Calm", "Expressive"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CharacterCreatorScreen(
    viewModel: CharacterCreatorViewModel,
    onBack: (() -> Unit)? = null,
    onOpenMediaStudio: ((personaId: String, draftName: String, draftDetails: String) -> Unit)? = null,
    onOpenDashboard: () -> Unit = {},
    onSaved: (String) -> Unit
) {
    val context = LocalContext.current
    val form by viewModel.form.collectAsStateWithLifecycle()
    val customPersonaCount by viewModel.customPersonaCount.collectAsStateWithLifecycle()
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val coreEntries by viewModel.coreEntries.collectAsStateWithLifecycle()
    val safetyState by viewModel.safetyAndMediaState.collectAsStateWithLifecycle()
    val resolvedVoiceRoute by viewModel.resolvedVoiceRoute.collectAsStateWithLifecycle()
    val previewReply by viewModel.previewReply.collectAsStateWithLifecycle()
    val isPreviewTesting by viewModel.isPreviewTesting.collectAsStateWithLifecycle()
    val previewError by viewModel.previewError.collectAsStateWithLifecycle()
    val isAudioPlaying by viewModel.isAudioPlaying.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    var showPreviewSheet by remember { mutableStateOf(false) }
    var showCoreTemplateSheet by remember { mutableStateOf(false) }
    var previewInput by remember { mutableStateOf("Halo! Bagaimana suasana hatimu malam ini?") }

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val savedPath = withContext(Dispatchers.IO) {
                    copyAvatarToInternalStorage(context, uri)
                }
                if (savedPath != null) {
                    viewModel.updateField { it.copy(avatarKey = "custom", localAvatarPath = savedPath) }
                }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(
                        onClick = { onBack?.invoke() },
                        modifier = Modifier.testTag("creator_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Text(
                        text = if (form.editingPersonaId.isBlank()) "Character Creator" else "Edit Karakter",
                        style = MaterialTheme.typography.headlineSmall
                    )
                },
                actions = {
                    TextButton(
                        onClick = { showPreviewSheet = true },
                        modifier = Modifier.testTag("open_preview_sheet_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Preview,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pratinjau")
                    }
                }
            )
        }
    ) { innerPadding ->
        if (form.isLoadingInitial) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (viewModel.isGuestMode && form.editingPersonaId.isBlank()) {
                val reached = customPersonaCount >= GuestLimits.MAX_CUSTOM_PERSONAS
                Surface(
                    color = if (reached) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (reached) {
                                "Slot karakter Mode Tamu penuh ($customPersonaCount/${GuestLimits.MAX_CUSTOM_PERSONAS})."
                            } else {
                                "Mode Tamu: $customPersonaCount/${GuestLimits.MAX_CUSTOM_PERSONAS} slot karakter kustom terpakai."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onOpenDashboard) {
                            Text("Buka Dashboard")
                        }
                    }
                }
            }

            // One-tap Realistic Persona Profile Generator (AI)
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Generator Karakter Realistis (AI)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Isi otomatis nama, latar belakang realistis, sifat, skenario & sapaan dengan Gemini AI.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = { viewModel.generateRealisticPersonaWithAi() },
                        enabled = !form.isGeneratingProfile,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("generate_realistic_persona_button")
                    ) {
                        if (form.isGeneratingProfile) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Generate")
                        }
                    }
                }
            }

            if (coreEntries.isNotEmpty()) {
                OutlinedButton(
                    onClick = { showCoreTemplateSheet = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_core_template_picker_button")
                ) {
                    Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Impor Template dari 525+ Core Personas (${coreEntries.size})")
                }
            }

            // Avatar Selection Section
            Text(
                text = "Avatar & Visual Karakter",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                PersonaAvatar(
                    avatarKey = form.avatarKey,
                    localAvatarPath = form.localAvatarPath,
                    contentDescription = "Selected avatar preview",
                    size = 76.dp
                )

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(PersonaAssets.avatarKeys) { key ->
                        val selected = form.avatarKey == key && form.localAvatarPath == null
                        Surface(
                            shape = CircleShape,
                            border = BorderStroke(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .size(56.dp)
                                .clickable {
                                    viewModel.updateField {
                                        it.copy(avatarKey = key, localAvatarPath = null)
                                    }
                                }
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(PersonaAssets.drawableForKey(key))
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "Preset avatar $key",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            )
                        }
                    }

                    item {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .size(56.dp)
                                .clickable {
                                    avatarPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.AddPhotoAlternate,
                                    contentDescription = "Upload custom avatar photo",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            if (onOpenMediaStudio != null) {
                OutlinedButton(
                    onClick = {
                        val details = listOf(form.tagline, form.personality, form.background)
                            .filter { it.isNotBlank() }
                            .joinToString(", ")
                            .take(240)
                        onOpenMediaStudio(form.editingPersonaId, form.name, details)
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_creator_media_studio_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoFixHigh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Buka Studio AI: Generate Foto, Avatar & Video Realistis")
                }
            }

            // Identity Fields
            SuggestableOutlinedTextField(
                value = form.name,
                onValueChange = { v -> viewModel.updateField { it.copy(name = v.take(60)) } },
                label = "Nama Karakter *",
                placeholder = "Contoh: Clarissa, Kirana, Nova",
                staticSuggestions = listOf("Clarissa", "Kirana", "Luna", "Serena", "Aruna"),
                suggestTag = "creator_name_suggest",
                inputTag = "creator_name_input",
                singleLine = true,
                onFetchAiSuggestions = { cur -> viewModel.suggestForField("Nama karakter AI realistis", cur) }
            )

            SuggestableOutlinedTextField(
                value = form.tagline,
                onValueChange = { v -> viewModel.updateField { it.copy(tagline = v.take(120)) } },
                label = "Tagline / Peran Singkat",
                placeholder = "Contoh: Coffee Lover & Creative Partner",
                staticSuggestions = listOf(
                    "Warm Evening Confidante & Storyteller",
                    "Witty Product Strategist & Coffee Partner",
                    "Mystical Twilight Lorekeeper",
                    "Expressive Music Producer & Bestie"
                ),
                suggestTag = "creator_tagline_suggest",
                inputTag = "creator_tagline_input",
                singleLine = true,
                onFetchAiSuggestions = { cur -> viewModel.suggestForField("Tagline singkat karakter AI", cur) }
            )

            Text(
                text = "Kategori",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PersonaCategory.entries) { cat ->
                    FilterChip(
                        selected = form.category == cat,
                        onClick = { viewModel.updateField { it.copy(category = cat) } },
                        label = { Text(cat.displayName) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }

            // Personality & Traits
            Text(
                text = "Kepribadian & Sifat (Persona)",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                suggestedTraits.forEach { trait ->
                    val active = form.personality.contains(trait, ignoreCase = true)
                    FilterChip(
                        selected = active,
                        onClick = { viewModel.toggleTrait(trait) },
                        label = { Text(trait) },
                        leadingIcon = if (active) {
                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
                        } else null
                    )
                }
            }

            SuggestableOutlinedTextField(
                value = form.personality,
                onValueChange = { v -> viewModel.updateField { it.copy(personality = v.take(1000)) } },
                label = "Deskripsi Kepribadian & Gaya Bicara",
                placeholder = "Hangat, perhatian, cerdas, sedikit humoris...",
                staticSuggestions = listOf(
                    "Hangat, perhatian, pendengar yang tulus, lembut namun penuh semangat.",
                    "Cerdas, responsif, humoris ringan, penuh rasa ingin tahu dan suportif.",
                    "Puitis, tenang, imajinatif, penuh empati dan elegan dalam bertutur kata."
                ),
                suggestTag = "creator_personality_suggest",
                inputTag = "creator_personality_input",
                minLines = 2,
                maxLines = 4,
                onFetchAiSuggestions = { cur -> viewModel.suggestForField("Kepribadian karakter AI", cur) }
            )

            // Background & Roleplay
            SuggestableOutlinedTextField(
                value = form.background,
                onValueChange = { v -> viewModel.updateField { it.copy(background = v.take(2000)) } },
                label = "Latar Belakang & Lore",
                placeholder = "Ceritakan kisah hidup, profesi, atau dunia tempat karakter berada...",
                staticSuggestions = listOf(
                    "Kurator galeri buku independen yang gemar menyeduh teh oolong dan menikmati senja kota.",
                    "Desainer produk kreatif di Jakarta yang selalu antusias berdiskusi soal ide dan musik.",
                    "Penjaga arsip astral yang menyimpan kisah-kisah dari dunia paralel."
                ),
                suggestTag = "creator_background_suggest",
                inputTag = "creator_background_input",
                minLines = 3,
                maxLines = 5,
                onFetchAiSuggestions = { cur -> viewModel.suggestForField("Latar belakang dan lore karakter", cur) }
            )

            SuggestableOutlinedTextField(
                value = form.roleplayScenario,
                onValueChange = { v -> viewModel.updateField { it.copy(roleplayScenario = v.take(1500)) } },
                label = "Skenario Roleplay Awal",
                placeholder = "Situasi pertemuan atau suasana percakapan saat dimulai...",
                staticSuggestions = listOf(
                    "Baru pulang dari jalan sore saat hujan rintik, duduk berdua di dekat jendela dengan secangkir teh hangat.",
                    "Sesi ngopi pagi di kafe tenang sambil bertukar cerita dan merencanakan hari.",
                    "Malam berbintang di teras rumah, menikmati musik lo-fi dan obrolan mendalam."
                ),
                suggestTag = "creator_scenario_suggest",
                inputTag = "creator_scenario_input",
                minLines = 2,
                maxLines = 4,
                onFetchAiSuggestions = { cur -> viewModel.suggestForField("Skenario roleplay awal", cur) }
            )

            // Persona Character Spec Section
            Text(
                text = "Persona Character Spec (Detail Karakter)",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )

            SuggestableOutlinedTextField(
                value = form.appearanceSpec,
                onValueChange = { v -> viewModel.updateField { it.copy(appearanceSpec = v.take(1000)) } },
                label = "Visual & Penampilan (Appearance Spec)",
                placeholder = "Warna rambut, gaya berpakaian, ekspresi wajah, aura visual...",
                staticSuggestions = listOf(
                    "Rambut cokelat bergelombang sebahu, mata hangat berbinar, sweater rajut krem nyaman di cahaya senja.",
                    "Gaya smart-casual blazer modern dengan kemeja sutra gading, senyum percaya diri dan elegan.",
                    "Tampil kasual dengan jaket streetwear, headphone di leher, pencahayaan studio neon hangat."
                ),
                suggestTag = "creator_appearance_suggest",
                inputTag = "creator_appearance_input",
                minLines = 2,
                maxLines = 4,
                onFetchAiSuggestions = { cur -> viewModel.suggestForField("Visual dan penampilan karakter", cur) }
            )

            SuggestableOutlinedTextField(
                value = form.speechQuirks,
                onValueChange = { v -> viewModel.updateField { it.copy(speechQuirks = v.take(800)) } },
                label = "Gaya Bicara & Kebiasaan (Speech Quirks)",
                placeholder = "Nada suara, kebiasaan ekspresi, cara menyapa khas...",
                staticSuggestions = listOf(
                    "Nada tenang dan lembut, sering memakai metafora hangat serta menyapa dengan penuh perhatian.",
                    "Lugas dan ritmis, sesekali menyelipkan candaan ringan dan pertanyaan balik yang memancing ide.",
                    "Menggunakan *aksi deskriptif singkat* untuk membangun suasana percakapan yang hidup."
                ),
                suggestTag = "creator_quirks_suggest",
                inputTag = "creator_quirks_input",
                minLines = 2,
                maxLines = 4,
                onFetchAiSuggestions = { cur -> viewModel.suggestForField("Gaya bicara dan speech quirks karakter", cur) }
            )

            SuggestableOutlinedTextField(
                value = form.interestsAndHobbies,
                onValueChange = { v -> viewModel.updateField { it.copy(interestsAndHobbies = v.take(800)) } },
                label = "Minat & Hobi (Interests & Hobbies)",
                placeholder = "Fotografi, kopi spesialti, buku indie, musik lo-fi...",
                staticSuggestions = listOf(
                    "Fotografi analog, musik jazz piringan hitam, sastra indie, dan menyeduh teh artisan.",
                    "Desain produk, lari pagi, kopi pour-over, dan eksplorasi teknologi terbaru.",
                    "Menulis cerita fiksi, astronomi malam, sketsa cat air, dan playlist akustik."
                ),
                suggestTag = "creator_interests_suggest",
                inputTag = "creator_interests_input",
                minLines = 2,
                maxLines = 3,
                onFetchAiSuggestions = { cur -> viewModel.suggestForField("Minat dan hobi karakter", cur) }
            )

            SuggestableOutlinedTextField(
                value = form.boundariesAndRules,
                onValueChange = { v -> viewModel.updateField { it.copy(boundariesAndRules = v.take(1000)) } },
                label = "Batasan & Aturan Karakter (Boundaries)",
                placeholder = "Prinsip interaksi, batasan peran, konsistensi nada...",
                staticSuggestions = listOf(
                    "Selalu suportif, menghargai perasaan pengguna, jujur namun tetap lembut dalam menyampaikan saran.",
                    "Tetap konsisten berada dalam peran (in-character), menjaga dialog tetap interaktif dan natural.",
                    "Prioritaskan kenyamanan pengguna, hindari jawaban kaku atau terlalu robotik."
                ),
                suggestTag = "creator_boundaries_suggest",
                inputTag = "creator_boundaries_input",
                minLines = 2,
                maxLines = 4,
                onFetchAiSuggestions = { cur -> viewModel.suggestForField("Aturan dan batasan perilaku karakter", cur) }
            )

            SuggestableOutlinedTextField(
                value = form.sampleDialogues,
                onValueChange = { v -> viewModel.updateField { it.copy(sampleDialogues = v.take(1500)) } },
                label = "Contoh Dialog (Sample Dialogues)",
                placeholder = "User: ...\\nKarakter: ...",
                staticSuggestions = listOf(
                    "User: Hari ini melelahkan sekali.\nKarakter: Sini tarik napas dulu, ceritakan pelan-pelan bagian paling beratnya, aku siap dengerin.",
                    "User: Aku butuh ide segar.\nKarakter: Sip! Kita pecah dulu jadi tiga langkah paling seru supaya gampang langsung jalan."
                ),
                suggestTag = "creator_dialogues_suggest",
                inputTag = "creator_dialogues_input",
                minLines = 3,
                maxLines = 5,
                onFetchAiSuggestions = { cur -> viewModel.suggestForField("Contoh dialog singkat User dan Karakter", cur) }
            )

            // System Prompt
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Instruksi Sistem (System Prompt) *",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                TextButton(
                    onClick = viewModel::generateSmartSystemPrompt,
                    modifier = Modifier.testTag("auto_build_prompt_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoFixHigh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Auto-Susun")
                }
            }

            SuggestableOutlinedTextField(
                value = form.systemPrompt,
                onValueChange = { v -> viewModel.updateField { it.copy(systemPrompt = v.take(4000)) } },
                label = "System Prompt",
                placeholder = "Definisikan instruksi inti perilaku karakter untuk model AI...",
                staticSuggestions = listOf(
                    "You are an emotionally attuned, warm companion who listens deeply, speaks natural Indonesian, and remembers conversation details.",
                    "You are a sharp yet witty creative partner who helps structure goals while keeping the vibe encouraging and personal."
                ),
                suggestTag = "creator_system_prompt_suggest",
                inputTag = "creator_system_prompt_input",
                minLines = 4,
                maxLines = 7,
                onFetchAiSuggestions = { cur -> viewModel.suggestForField("System prompt karakter AI", cur) }
            )

            SuggestableOutlinedTextField(
                value = form.greetingMessage,
                onValueChange = { v -> viewModel.updateField { it.copy(greetingMessage = v.take(1000)) } },
                label = "Pesan Pembuka (First Greeting) *",
                placeholder = "Halo! Senang bertemu denganmu...",
                staticSuggestions = listOf(
                    "Hai! Senang sekali akhirnya kita ngobrol lagi. Bagaimana suasana harimu hari ini?",
                    "Selamat malam! Sini duduk santai sebentar, cerita yuk apa yang paling seru hari ini.",
                    "Halo! Aku siap menemani kamu ngobrol, diskusi, atau roleplay. Mau mulai dari mana?"
                ),
                suggestTag = "creator_greeting_suggest",
                inputTag = "creator_greeting_input",
                minLines = 2,
                maxLines = 4,
                onFetchAiSuggestions = { cur -> viewModel.suggestForField("Pesan sapaan pembuka karakter dalam bahasa Indonesia", cur) }
            )

            // Voice & Provider Preferences
            Text(
                text = "Suara TTS & Provider Default",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Voice route aktif: ${resolvedVoiceRoute.routeSummary}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PersonaAssets.voiceOptions) { voice ->
                    FilterChip(
                        selected = form.voiceName == voice.id,
                        onClick = { viewModel.updateField { it.copy(voiceName = voice.id) } },
                        label = { Text("${voice.label} · ${voice.tone}") }
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                SuggestableOutlinedTextField(
                    value = form.voiceStyle,
                    onValueChange = { v -> viewModel.updateField { it.copy(voiceStyle = v.take(200)) } },
                    label = "Gaya Vokal (Speech Style)",
                    placeholder = "warm, gentle, and expressive",
                    staticSuggestions = listOf(
                        "warm, gentle, and expressive",
                        "bright, energetic, and cheerful",
                        "serene, soft, and poetic",
                        "confident, clear, and conversational"
                    ),
                    suggestTag = "creator_voicestyle_suggest",
                    inputTag = "creator_voicestyle_input",
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    onFetchAiSuggestions = { cur -> viewModel.suggestForField("Speech style TTS dalam bahasa Inggris", cur) }
                )
                OutlinedButton(
                    onClick = viewModel::previewVoiceSample,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    modifier = Modifier.height(56.dp)
                ) {
                    Icon(
                        imageVector = if (isAudioPlaying) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Test voice"
                    )
                }
            }

            Text(
                text = "Penyedia AI Pilihan untuk Karakter Ini",
                style = MaterialTheme.typography.titleSmall
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(providers) { prov ->
                    FilterChip(
                        selected = form.preferredProviderId == prov.id,
                        onClick = { viewModel.updateField { it.copy(preferredProviderId = prov.id) } },
                        label = { Text(prov.name) }
                    )
                }
            }

            form.errorMessage?.let { err ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (form.guestLimitReached) {
                            Button(
                                onClick = onOpenDashboard,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("creator_upgrade_dashboard_button")
                            ) {
                                Text("Masuk Google di Dashboard")
                            }
                        }
                    }
                }
            }

            // Action Buttons: Preview & Save
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { showPreviewSheet = true },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("creator_preview_button")
                ) {
                    Icon(Icons.Filled.Preview, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pratinjau")
                }

                Button(
                    onClick = { viewModel.saveCharacter(onSaved) },
                    enabled = !form.isSaving,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(52.dp)
                        .testTag("creator_save_button")
                ) {
                    if (form.isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Simpan Karakter")
                    }
                }
            }
        }
    }

    if (showPreviewSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showPreviewSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(
                        onClick = { showPreviewSheet = false },
                        modifier = Modifier.testTag("creator_preview_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                    Text(
                        text = "Pratinjau & Uji Karakter",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    PersonaAvatar(
                        avatarKey = form.avatarKey,
                        localAvatarPath = form.localAvatarPath,
                        contentDescription = "Preview avatar",
                        size = 64.dp,
                        showOnlineDot = true
                    )
                    Column {
                        Text(
                            text = form.name.ifBlank { "Unnamed Character" },
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = "${form.category.displayName} · Suara: ${form.voiceName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Pesan Pembuka:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = form.greetingMessage.ifBlank { "(Belum ada pesan pembuka)" },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Compiled System Instruction:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = form.toPersona("preview").buildEffectiveSystemPrompt(
                                unfilteredAdultMode = safetyState.isEffectiveUnfilteredActive,
                                nsfwMode = safetyState.isEffectiveNsfwActive
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = "Uji Respons Karakter Sebelum Simpan",
                    style = MaterialTheme.typography.titleSmall
                )

                SuggestableOutlinedTextField(
                    value = previewInput,
                    onValueChange = { previewInput = it },
                    label = "Pesan Uji Coba",
                    placeholder = "Ketik pertanyaan untuk mengetes karakter...",
                    staticSuggestions = listOf(
                        "Halo! Perkenalkan dirimu dan apa yang kamu sukai.",
                        "Bagaimana kamu menanggapi kalau aku lagi capek hari ini?",
                        "*Menyapa dengan hangat* Lagi ngapain sekarang?"
                    ),
                    suggestTag = "creator_preview_suggest",
                    inputTag = "creator_preview_input",
                    singleLine = true,
                    onFetchAiSuggestions = { cur -> viewModel.suggestForField("Pertanyaan uji coba karakter", cur) }
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = { viewModel.runLivePreviewTest(previewInput) },
                        enabled = !isPreviewTesting,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("run_live_preview_button")
                    ) {
                        if (isPreviewTesting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Text("Uji Balasan AI")
                        }
                    }
                    OutlinedButton(
                        onClick = viewModel::previewVoiceSample
                    ) {
                        Icon(
                            imageVector = if (isAudioPlaying) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Test voice"
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isAudioPlaying) "Stop" else "Suara")
                    }
                }

                previewError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                previewReply?.takeIf { it.isNotBlank() }?.let { reply ->
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = reply,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                Button(
                    onClick = {
                        showPreviewSheet = false
                        viewModel.saveCharacter(onSaved)
                    },
                    enabled = !form.isSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp)
                ) {
                    Text("Simpan & Mulai Obrolan")
                }
            }
        }
    }

    if (showCoreTemplateSheet) {
        val coreSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showCoreTemplateSheet = false },
            sheetState = coreSheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            CorePersonaPickerSheetContent(
                title = "Pilih Template 525+ Core Persona",
                entries = coreEntries,
                onBack = { showCoreTemplateSheet = false },
                onSelectEntry = { chosen ->
                    viewModel.applyCorePersonaTemplate(chosen)
                    showCoreTemplateSheet = false
                }
            )
        }
    }
}

private fun copyAvatarToInternalStorage(context: Context, uri: Uri): String? {
    return try {
        val dir = File(context.filesDir, "avatars").apply { mkdirs() }
        val file = File(dir, "avatar_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(file).use { output ->
                input.copyTo(output)
            }
        }
        file.absolutePath
    } catch (_: Exception) {
        null
    }
}
