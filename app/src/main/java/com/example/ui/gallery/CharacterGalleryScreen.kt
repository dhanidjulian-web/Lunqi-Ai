package com.example.ui.gallery

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.CustomAvatarVault
import com.example.data.local.CustomGalleryPhoto
import com.example.data.local.DefaultGalleryPhoto
import com.example.data.model.Persona
import com.example.ui.components.AnimatedEmotionalBadge
import com.example.ui.components.CharacterEmotionalPreset
import com.example.ui.components.PersonaAvatar
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CharacterGalleryScreen(
    viewModel: CharacterGalleryViewModel,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenMediaStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val defaultPhotos = viewModel.defaultPhotos
    val customPhotos by viewModel.customPhotos.collectAsStateWithLifecycle()
    val isLoadingCustom by viewModel.isLoadingCustom.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val selectedPreset by viewModel.selectedEmotionalPreset.collectAsStateWithLifecycle()
    val previewSelection by viewModel.selectedPreviewPhoto.collectAsStateWithLifecycle()
    val personas by viewModel.personas.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val isWorking by viewModel.isWorking.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var managingPhoto by remember { mutableStateOf<GalleryPhotoSelection?>(null) }
    var pendingDeletePhoto by remember { mutableStateOf<CustomGalleryPhoto?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.importCustomPhoto(uri)
        }
    }

    LaunchedEffect(actionMessage) {
        actionMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearActionMessage()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("gallery_add_photo_fab")
            ) {
                Icon(
                    imageVector = Icons.Filled.AddPhotoAlternate,
                    contentDescription = "Tambah foto persona kustom"
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("gallery_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali"
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Galeri Karakter",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${defaultPhotos.size} default · ${customPhotos.size} kustom · ${CharacterEmotionalPreset.entries.size} state animasi",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = viewModel::refreshCustomPhotos,
                        modifier = Modifier.testTag("gallery_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Muat ulang galeri",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onOpenMediaStudio,
                        modifier = Modifier.testTag("gallery_open_studio_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = "Buka Studio Foto AI",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Filter Chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(GalleryFilter.entries) { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { viewModel.selectFilter(filter) },
                        label = { Text(filter.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("gallery_filter_${filter.name}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Main adaptive grid
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 152.dp),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 6.dp,
                    bottom = 96.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("character_gallery_grid")
            ) {
                // Live Animated State Preview Hero Card
                item(
                    key = "live_preview_hero",
                    span = { GridItemSpan(maxLineSpan) }
                ) {
                    LiveAnimatedPreviewCard(
                        selection = previewSelection,
                        selectedPreset = selectedPreset,
                        onSelectPreset = viewModel::selectEmotionalPreset,
                        onManagePhoto = { previewSelection?.let { managingPhoto = it } },
                        onAddCustomPhoto = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                }

                // Custom Photos Section
                if (selectedFilter == GalleryFilter.ALL || selectedFilter == GalleryFilter.CUSTOM_PHOTOS) {
                    item(
                        key = "custom_header",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        SectionHeaderRow(
                            title = "Foto Kustom Anda",
                            subtitle = "Disimpan aman di penyimpanan privat aplikasi",
                            countLabel = "${customPhotos.size} foto",
                            icon = Icons.Filled.PhotoLibrary
                        )
                    }

                    if (isLoadingCustom && customPhotos.isEmpty()) {
                        item(
                            key = "custom_loading",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    } else if (customPhotos.isEmpty()) {
                        item(
                            key = "custom_empty",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            EmptyCustomPhotosCard(
                                onPickPhoto = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            )
                        }
                    } else {
                        items(
                            items = customPhotos,
                            key = { "custom_${it.filePath}" }
                        ) { photo ->
                            val assignedNames = personas
                                .filter { it.localAvatarPath == photo.filePath }
                                .map { it.name }
                            val isPreviewed = previewSelection is GalleryPhotoSelection.CustomPhoto &&
                                (previewSelection as GalleryPhotoSelection.CustomPhoto).item.filePath == photo.filePath
                            CustomPhotoCard(
                                photo = photo,
                                assignedNames = assignedNames,
                                isSelected = isPreviewed,
                                onSelect = {
                                    val sel = GalleryPhotoSelection.CustomPhoto(photo)
                                    viewModel.selectPreviewPhoto(sel)
                                    managingPhoto = sel
                                },
                                onDelete = { pendingDeletePhoto = photo }
                            )
                        }
                    }
                }

                // Default Portraits Section
                if (selectedFilter == GalleryFilter.ALL || selectedFilter == GalleryFilter.DEFAULT_PHOTOS) {
                    item(
                        key = "default_header",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        SectionHeaderRow(
                            title = "Foto Default Persona",
                            subtitle = "Ketuk foto untuk pratinjau animasi atau terapkan ke karakter",
                            countLabel = "${defaultPhotos.size} potret",
                            icon = Icons.Filled.Collections
                        )
                    }

                    items(
                        items = defaultPhotos,
                        key = { "default_${it.key}" }
                    ) { photo ->
                        val assignedNames = personas
                            .filter { it.localAvatarPath.isNullOrBlank() && it.avatarKey == photo.key }
                            .map { it.name }
                        val isPreviewed = previewSelection is GalleryPhotoSelection.DefaultPhoto &&
                            (previewSelection as GalleryPhotoSelection.DefaultPhoto).item.key == photo.key
                        DefaultPhotoCard(
                            photo = photo,
                            assignedNames = assignedNames,
                            isSelected = isPreviewed,
                            onClick = {
                                val sel = GalleryPhotoSelection.DefaultPhoto(photo)
                                viewModel.selectPreviewPhoto(sel)
                                managingPhoto = sel
                            }
                        )
                    }
                }

                // Animated Emotional States Showcase Section
                if (selectedFilter == GalleryFilter.ALL || selectedFilter == GalleryFilter.ANIMATED_STATES) {
                    item(
                        key = "states_header",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        SectionHeaderRow(
                            title = "Koleksi State Emosi Animasi",
                            subtitle = "Ketuk kartu untuk menguji efek denyut pada pratinjau di atas",
                            countLabel = "${CharacterEmotionalPreset.entries.size} state",
                            icon = Icons.Filled.Animation
                        )
                    }

                    items(
                        items = CharacterEmotionalPreset.entries,
                        key = { "state_${it.name}" }
                    ) { preset ->
                        EmotionalStateShowcaseCard(
                            preset = preset,
                            isSelected = selectedPreset == preset,
                            onClick = { viewModel.selectEmotionalPreset(preset) }
                        )
                    }
                }
            }
        }
    }

    // Manage / Assign Photo Bottom Sheet
    managingPhoto?.let { selection ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { managingPhoto = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            ManageGalleryPhotoSheet(
                selection = selection,
                selectedPreset = selectedPreset,
                personas = personas,
                isWorking = isWorking,
                onAssignToPersona = { persona ->
                    when (selection) {
                        is GalleryPhotoSelection.DefaultPhoto ->
                            viewModel.assignDefaultPhotoToPersona(persona, selection.item.key)
                        is GalleryPhotoSelection.CustomPhoto ->
                            viewModel.assignCustomPhotoToPersona(persona, selection.item.filePath)
                    }
                },
                onOpenChat = { personaId ->
                    managingPhoto = null
                    onOpenChat(personaId)
                },
                onDeleteCustom = if (selection is GalleryPhotoSelection.CustomPhoto) {
                    {
                        val toDelete = selection.item
                        managingPhoto = null
                        pendingDeletePhoto = toDelete
                    }
                } else null
            )
        }
    }

    // Confirm Delete Dialog for Custom Photo
    pendingDeletePhoto?.let { photo ->
        AlertDialog(
            onDismissRequest = { pendingDeletePhoto = null },
            title = { Text("Hapus Foto Kustom?") },
            text = {
                Text("Foto '${photo.fileName}' akan dihapus dari galeri. Karakter yang memakainya akan otomatis kembali ke avatar default.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteCustomPhoto(photo)
                        pendingDeletePhoto = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_gallery_photo")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingDeletePhoto = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun LiveAnimatedPreviewCard(
    selection: GalleryPhotoSelection?,
    selectedPreset: CharacterEmotionalPreset,
    onSelectPreset: (CharacterEmotionalPreset) -> Unit,
    onManagePhoto: () -> Unit,
    onAddCustomPhoto: () -> Unit
) {
    val context = LocalContext.current
    val stateInfo = selectedPreset.info
    val infiniteTransition = rememberInfiniteTransition(label = "gallery_preview_halo")
    val haloScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = stateInfo.maxScale + 0.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(stateInfo.pulseDurationMs),
            repeatMode = RepeatMode.Reverse
        ),
        label = "halo_scale"
    )

    val imageData: Any? = remember(selection) {
        when (selection) {
            is GalleryPhotoSelection.DefaultPhoto -> selection.item.drawableResId
            is GalleryPhotoSelection.CustomPhoto -> File(selection.item.filePath)
            null -> null
        }
    }
    val photoLabel = when (selection) {
        is GalleryPhotoSelection.DefaultPhoto -> "${selection.item.label} · ${selection.item.styleTag}"
        is GalleryPhotoSelection.CustomPhoto -> "Foto Kustom · ${CustomAvatarVault.formatFileSize(selection.item.sizeBytes)}"
        null -> "Belum ada foto dipilih"
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f)
        ),
        border = BorderStroke(1.dp, stateInfo.color.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gallery_live_preview_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            stateInfo.color.copy(alpha = 0.16f),
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.08f)
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(96.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = stateInfo.color.copy(alpha = 0.25f),
                            modifier = Modifier
                                .size(90.dp)
                                .scale(haloScale)
                        ) {}
                        if (imageData != null) {
                            Surface(
                                shape = CircleShape,
                                border = BorderStroke(2.dp, stateInfo.color),
                                modifier = Modifier.size(76.dp)
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(imageData)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = "Pratinjau foto karakter",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Pratinjau State Animasi",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = photoLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        AnimatedEmotionalBadge(stateInfo = stateInfo)
                        Text(
                            text = stateInfo.description,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(CharacterEmotionalPreset.entries) { preset ->
                        FilterChip(
                            selected = preset == selectedPreset,
                            onClick = { onSelectPreset(preset) },
                            label = {
                                Text(
                                    text = "${preset.info.emoji} ${preset.info.label}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.testTag("preview_preset_${preset.name}")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onAddCustomPhoto,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("gallery_hero_add_photo_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddPhotoAlternate,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Tambah Foto", style = MaterialTheme.typography.labelMedium)
                    }
                    Button(
                        onClick = onManagePhoto,
                        enabled = selection != null,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("gallery_hero_assign_btn")
                    ) {
                        Text("Terapkan ke Persona", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    subtitle: String,
    countLabel: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f)
        ) {
            Text(
                text = countLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun EmptyCustomPhotosCard(onPickPhoto: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.AddPhotoAlternate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = "Belum ada foto kustom",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Tambahkan foto dari perangkat Anda untuk dijadikan avatar persona pribadi.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onPickPhoto,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("gallery_empty_add_photo_btn")
            ) {
                Text("Pilih Foto dari Galeri")
            }
        }
    }
}

@Composable
private fun DefaultPhotoCard(
    photo: DefaultGalleryPhoto,
    assignedNames: List<String>,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
        ),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("default_photo_card_${photo.key}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(photo.drawableResId)
                        .crossfade(true)
                        .build(),
                    contentDescription = "Potret default ${photo.label}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (assignedNames.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = assignedNames.first() + if (assignedNames.size > 1) " +${assignedNames.size - 1}" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = photo.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = photo.styleTag,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CustomPhotoCard(
    photo: CustomGalleryPhoto,
    assignedNames: List<String>,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
        ),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.tertiary
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("custom_photo_card_${photo.fileName}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(File(photo.filePath))
                        .crossfade(true)
                        .build(),
                    contentDescription = "Foto kustom ${photo.fileName}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (assignedNames.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = assignedNames.first(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Foto Kustom",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = CustomAvatarVault.formatFileSize(photo.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_custom_photo_${photo.fileName}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Hapus foto kustom",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmotionalStateShowcaseCard(
    preset: CharacterEmotionalPreset,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val info = preset.info
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)
        ),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) info.color else info.color.copy(alpha = 0.35f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("state_card_${preset.name}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnimatedEmotionalBadge(stateInfo = info)
            Text(
                text = info.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Tempo denyut: ${info.pulseDurationMs} ms",
                style = MaterialTheme.typography.labelSmall,
                color = info.color
            )
        }
    }
}

@Composable
private fun ManageGalleryPhotoSheet(
    selection: GalleryPhotoSelection,
    selectedPreset: CharacterEmotionalPreset,
    personas: List<Persona>,
    isWorking: Boolean,
    onAssignToPersona: (Persona) -> Unit,
    onOpenChat: (String) -> Unit,
    onDeleteCustom: (() -> Unit)?
) {
    val context = LocalContext.current
    val imageData: Any = when (selection) {
        is GalleryPhotoSelection.DefaultPhoto -> selection.item.drawableResId
        is GalleryPhotoSelection.CustomPhoto -> File(selection.item.filePath)
    }
    val title = when (selection) {
        is GalleryPhotoSelection.DefaultPhoto -> selection.item.label
        is GalleryPhotoSelection.CustomPhoto -> "Foto Kustom"
    }
    val subtitle = when (selection) {
        is GalleryPhotoSelection.DefaultPhoto -> "Potret Default · ${selection.item.styleTag}"
        is GalleryPhotoSelection.CustomPhoto -> "${selection.item.fileName} · ${CustomAvatarVault.formatFileSize(selection.item.sizeBytes)}"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag("manage_gallery_photo_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(imageData)
                    .crossfade(true)
                    .build(),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(18.dp))
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                AnimatedEmotionalBadge(stateInfo = selectedPreset.info)
            }
        }

        if (onDeleteCustom != null) {
            OutlinedButton(
                onClick = onDeleteCustom,
                enabled = !isWorking,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sheet_delete_custom_photo_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Hapus Foto Kustom dari Galeri")
            }
        }

        Text(
            text = "Terapkan ke Persona",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )

        if (personas.isEmpty()) {
            Text(
                text = "Belum ada persona tersimpan. Buat karakter baru di tab Creator.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            personas.forEach { persona ->
                val isAssigned = when (selection) {
                    is GalleryPhotoSelection.DefaultPhoto ->
                        persona.localAvatarPath.isNullOrBlank() && persona.avatarKey == selection.item.key
                    is GalleryPhotoSelection.CustomPhoto ->
                        persona.localAvatarPath == selection.item.filePath
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isAssigned) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isAssigned) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PersonaAvatar(
                            avatarKey = persona.avatarKey,
                            localAvatarPath = persona.localAvatarPath,
                            contentDescription = persona.name,
                            size = 44.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = persona.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = persona.tagline.ifBlank { persona.categoryEnum().displayName },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isAssigned) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Sudah digunakan",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            IconButton(onClick = { onOpenChat(persona.id) }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Chat,
                                    contentDescription = "Buka chat ${persona.name}",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        } else {
                            Button(
                                onClick = { onAssignToPersona(persona) },
                                enabled = !isWorking,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("assign_photo_to_${persona.id}")
                            ) {
                                Text("Pakai", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
    }
}
