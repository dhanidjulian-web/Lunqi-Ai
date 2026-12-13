package com.example.ui.studio

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.GuestLimits
import com.example.ui.components.SuggestableOutlinedTextField
import com.example.ui.components.UpgradeToDashboardDialog
import com.example.video.VideoMotionStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaStudioScreen(
    viewModel: MediaStudioViewModel,
    onBack: (() -> Unit)? = null,
    onAvatarApplied: ((String) -> Unit)? = null,
    onSendPhotoToChat: ((Bitmap) -> Unit)? = null,
    onOpenDashboard: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val genState by viewModel.genState.collectAsStateWithLifecycle()
    val personas by viewModel.personas.collectAsStateWithLifecycle()
    val providers by viewModel.externalProviders.collectAsStateWithLifecycle()
    val usageSnapshot by viewModel.usageSnapshot.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.statusNotice) {
        uiState.statusNotice?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusNotice()
        }
    }

    val referencePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                            decoder.isMutableRequired = true
                            val maxDim = maxOf(info.size.width, info.size.height)
                            if (maxDim > 1024) {
                                val scale = 1024f / maxDim
                                decoder.setTargetSize(
                                    (info.size.width * scale).toInt().coerceAtLeast(1),
                                    (info.size.height * scale).toInt().coerceAtLeast(1)
                                )
                            }
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                    }
                }
                viewModel.setReferenceBitmap(bmp, enableRemix = true)
            }
        }
    }

    val selectedPersona = personas.firstOrNull { it.id == uiState.selectedPersonaId }
    val generatedFrames = (genState as? StudioGenerationState.Success)?.frames.orEmpty()
    val previewBitmap = generatedFrames.getOrNull(uiState.selectedFrameIndex) ?: uiState.referenceBitmap

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("studio_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Persona Media Studio",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = "Generator Foto, Avatar & Video Reel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (viewModel.isGuestMode) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Mode Tamu: Sisa ${usageSnapshot.remainingStudioImages}/${GuestLimits.MAX_DAILY_STUDIO_IMAGES} foto hari ini · Ekspor .MP4 khusus Google.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onOpenDashboard) {
                            Text("Dashboard")
                        }
                    }
                }
            }

            // Mode Switcher: Avatar / Foto / Video Reel
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(StudioMediaMode.entries) { mode ->
                    FilterChip(
                        selected = uiState.mode == mode,
                        onClick = { viewModel.setMode(mode) },
                        label = { Text(mode.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("studio_mode_${mode.name}")
                    )
                }
            }

            // Target Persona Selector
            if (personas.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Karakter Target",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(personas, key = { it.id }) { persona ->
                            FilterChip(
                                selected = uiState.selectedPersonaId == persona.id,
                                onClick = { viewModel.selectPersona(persona) },
                                label = { Text(persona.name) }
                            )
                        }
                    }
                }
            }

            // Stage Preview Card (Live Animated Preview in Video Mode, Sharp Preview in Photo/Avatar Mode)
            MediaStagePreviewCard(
                bitmap = previewBitmap,
                isLoading = genState is StudioGenerationState.Loading,
                errorMessage = (genState as? StudioGenerationState.Error)?.message,
                mode = uiState.mode,
                aspectRatio = uiState.aspectRatio,
                motionStyle = uiState.motionStyle,
                personaName = selectedPersona?.name ?: "Persona Preview",
                tagline = selectedPersona?.tagline ?: "Luna AI Studio"
            )

            // Keyframes Filmstrip (if multiple frames generated)
            if (generatedFrames.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Galeri Frame Sesi (${generatedFrames.size}/6)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        itemsIndexed(generatedFrames) { idx, bmp ->
                            val isSelected = idx == uiState.selectedFrameIndex
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .size(68.dp)
                                    .clickable { viewModel.selectFrame(idx) }
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Generated frame ${idx + 1}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }

            // Video Reel Controls (when in VIDEO_REEL mode)
            if (uiState.mode == StudioMediaMode.VIDEO_REEL) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Pengaturan Video Motion Reel (.mp4)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(VideoMotionStyle.entries) { mStyle ->
                                FilterChip(
                                    selected = uiState.motionStyle == mStyle,
                                    onClick = { viewModel.setMotionStyle(mStyle) },
                                    label = { Text(mStyle.displayName) }
                                )
                            }
                        }
                        Text(
                            text = uiState.motionStyle.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (uiState.isExportingVideo) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                LinearProgressIndicator(
                                    progress = { uiState.videoExportProgress },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = "Merender video H.264 (${(uiState.videoExportProgress * 100).toInt()}%)...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = viewModel::playCharacterVoicePreview,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (uiState.isAudioPlaying) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "Preview character voice",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (uiState.isAudioPlaying) "Stop" else "Suara")
                            }

                            Button(
                                onClick = viewModel::exportVideoReel,
                                enabled = !uiState.isExportingVideo && generatedFrames.isNotEmpty(),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1.4f)
                                    .testTag("export_video_reel_button")
                            ) {
                                Icon(Icons.Filled.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Ekspor .MP4")
                            }
                        }

                        uiState.exportedVideoPath?.let { path ->
                            Text(
                                text = "Video tersimpan ke Movies/LunaAI (${path.substringAfterLast('/')})",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF5CE0A8),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Prompt & Art Style Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Prompt Visual & Gaya",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                TextButton(onClick = viewModel::autoBuildPromptFromSelectedPersona) {
                    Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Isi dari Persona")
                }
            }

            SuggestableOutlinedTextField(
                value = uiState.prompt,
                onValueChange = viewModel::updatePrompt,
                label = "Deskripsi Foto / Avatar / Adegan",
                placeholder = "Contoh: Potret close-up hangat di kafe senja, gaun rajut lembut, pencahayaan golden hour...",
                staticSuggestions = listOf(
                    "Photorealistic close-up portrait in warm golden hour window light, natural skin texture, cozy knit sweater, soft smile",
                    "Photorealistic candid evening cafe scene, shallow depth of field 85mm lens, warm bokeh city lights behind",
                    "Photorealistic editorial studio portrait, tailored blazer, crisp natural lighting, expressive confident gaze"
                ),
                suggestTag = "studio_prompt_suggest",
                inputTag = "studio_prompt_input",
                minLines = 3,
                maxLines = 5,
                onFetchAiSuggestions = { cur -> viewModel.suggestForField("Prompt foto atau avatar AI realistis", cur) }
            )

            // Style Chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(VisualArtStyle.entries) { style ->
                    FilterChip(
                        selected = uiState.style == style,
                        onClick = { viewModel.setStyle(style) },
                        label = { Text(style.label) },
                        leadingIcon = if (uiState.style == style) {
                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
                        } else null
                    )
                }
            }

            // Aspect Ratio & Reference Remix Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("1:1", "3:4", "16:9").forEach { ratio ->
                    FilterChip(
                        selected = uiState.aspectRatio == ratio,
                        onClick = { viewModel.setAspectRatio(ratio) },
                        label = { Text(ratio) }
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                OutlinedButton(
                    onClick = {
                        referencePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Ref Foto", style = MaterialTheme.typography.labelMedium)
                }
            }

            if (uiState.referenceBitmap != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Mode Remix (Image-to-Image)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Edit atau ubah gaya berdasarkan foto referensi saat ini",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.useReferenceRemix,
                            onCheckedChange = viewModel::toggleReferenceRemix
                        )
                    }
                }
            }

            // Provider Engine Picker
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Engine Generator Gambar",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ImageEngineChoice.entries) { choice ->
                        FilterChip(
                            selected = uiState.selectedEngineId == choice.id,
                            onClick = { viewModel.selectEngine(choice.id) },
                            label = { Text(choice.label) }
                        )
                    }
                    items(providers.filter { !it.isBuiltInGemini }, key = { it.id }) { ext ->
                        FilterChip(
                            selected = uiState.selectedEngineId == ext.id,
                            onClick = { viewModel.selectEngine(ext.id) },
                            label = { Text(ext.name) }
                        )
                    }
                }
                if (uiState.selectedEngineId !in ImageEngineChoice.entries.map { it.id }) {
                    SuggestableOutlinedTextField(
                        value = uiState.externalImageModelOverride,
                        onValueChange = viewModel::updateExternalImageModel,
                        label = "Image Model ID (OpenAI-Compatible)",
                        placeholder = "gpt-image-1 / dall-e-3 / flux",
                        staticSuggestions = listOf(
                            "gpt-image-1",
                            "dall-e-3",
                            "black-forest-labs/FLUX.1-dev",
                            "sdxl-turbo"
                        ),
                        suggestTag = "studio_ext_model_suggest",
                        inputTag = "studio_ext_model_input",
                        singleLine = true
                    )
                }
            }

            // Primary Generate Button
            Button(
                onClick = viewModel::generateMedia,
                enabled = genState !is StudioGenerationState.Loading,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("studio_generate_button")
            ) {
                if (genState is StudioGenerationState.Loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Menghasilkan Foto AI...")
                } else {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (uiState.useReferenceRemix) "Remix Foto Karakter" else "Generate Foto / Avatar AI"
                    )
                }
            }

            // Post-generation actions
            if (previewBitmap != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp)
                ) {
                    OutlinedButton(
                        onClick = viewModel::saveSelectedToGallery,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("studio_save_gallery_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Galeri", style = MaterialTheme.typography.labelMedium)
                    }

                    Button(
                        onClick = {
                            viewModel.applySelectedAsPersonaAvatar { path ->
                                onAvatarApplied?.invoke(path)
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                            .testTag("studio_apply_avatar_button")
                    ) {
                        Icon(Icons.Filled.FaceRetouchingNatural, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pakai Avatar", style = MaterialTheme.typography.labelMedium)
                    }

                    if (onSendPhotoToChat != null) {
                        Button(
                            onClick = {
                                viewModel.currentSelectedBitmap()?.let { bmp ->
                                    onSendPhotoToChat(bmp)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.2f)
                                .height(48.dp)
                                .testTag("studio_send_to_chat_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Kirim", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    UpgradeToDashboardDialog(
        message = uiState.upgradePromptMessage,
        onDismiss = viewModel::clearUpgradePrompt,
        onGoToDashboard = onOpenDashboard
    )
}

@Composable
private fun MediaStagePreviewCard(
    bitmap: Bitmap?,
    isLoading: Boolean,
    errorMessage: String?,
    mode: StudioMediaMode,
    aspectRatio: String,
    motionStyle: VideoMotionStyle,
    personaName: String,
    tagline: String
) {
    val ratioFloat = when (aspectRatio) {
        "3:4" -> 0.75f
        "16:9" -> 1.45f
        else -> 1.0f
    }

    val infiniteTransition = rememberInfiniteTransition(label = "reel_stage")
    val animPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "reel_phase"
    )

    val liveScale = if (mode == StudioMediaMode.VIDEO_REEL) {
        when (motionStyle) {
            VideoMotionStyle.BREATHING_GLOW -> 1.03f + 0.045f * sin(animPhase * 2f * PI).toFloat()
            VideoMotionStyle.CINEMATIC_ZOOM -> 1.02f + 0.10f * sin(animPhase * PI).toFloat()
            VideoMotionStyle.ASTRAL_SPARKLE -> 1.04f + 0.03f * cos(animPhase * 2f * PI).toFloat()
        }
    } else 1f

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(ratioFloat)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "$personaName generated visual",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = liveScale
                            scaleY = liveScale
                        }
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                    MaterialTheme.colorScheme.surface
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Ketuk Generate untuk membuat Avatar, Foto, atau Video Reel AI",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (mode == StudioMediaMode.VIDEO_REEL && bitmap != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val count = if (motionStyle == VideoMotionStyle.ASTRAL_SPARKLE) 14 else 8
                    for (i in 0 until count) {
                        val x = ((i * 0.13f + 0.1f * sin(animPhase * 2 * PI + i)).toFloat() % 1f).let {
                            if (it < 0f) it + 1f else it
                        } * size.width
                        val y = (((i * 0.21f + animPhase * 0.4f) % 1f)) * size.height
                        val alpha = (0.3f + 0.4f * sin(animPhase * 2 * PI + i).toFloat()).coerceIn(0.1f, 0.7f)
                        drawCircle(
                            color = if (i % 2 == 0) Color(0xFFF5A9B8).copy(alpha = alpha) else Color(0xFFF6C892).copy(alpha = alpha),
                            radius = (6f + (i % 4) * 3f),
                            center = Offset(x, y)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomStart)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                            )
                        )
                        .padding(16.dp)
                ) {
                    Column {
                        Text(
                            text = personaName,
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White
                        )
                        Text(
                            text = tagline,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFF5C8D6)
                        )
                    }
                }
            }

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.62f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Merender potret dengan AI (15–60 detik)...",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White
                        )
                    }
                }
            }

            errorMessage?.let { err ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(14.dp)
                        .fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}
