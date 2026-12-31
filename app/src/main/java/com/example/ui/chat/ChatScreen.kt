package com.example.ui.chat

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explicit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.SpeechInputController
import com.example.data.local.ChatHistoryExporter
import com.example.data.model.ChatMessage
import com.example.data.model.ExternalProviderConfig
import com.example.data.model.PersonaCategory
import com.example.ui.components.AgeVerificationDialog
import com.example.ui.components.AnimatedEmotionalBadge
import com.example.ui.components.CharacterSpecSheet
import com.example.ui.components.PersonaAvatar
import com.example.ui.components.SuggestChipTray
import com.example.ui.components.SuggestTogglePill
import com.example.ui.components.UpgradeToDashboardDialog
import com.example.ui.components.rememberCharacterEmotionalState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onBack: () -> Unit,
    onStartVoiceCall: () -> Unit,
    onStartVideoCall: () -> Unit,
    onOpenMediaStudio: () -> Unit = {},
    onEditPersona: () -> Unit = {},
    onOpenGallery: () -> Unit = {},
    onOpenDashboard: () -> Unit = {}
) {
    val context = LocalContext.current
    val persona by viewModel.persona.collectAsStateWithLifecycle()
    val personaError by viewModel.personaError.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val isSending by viewModel.isSending.collectAsStateWithLifecycle()
    val isSynthesizingAudio by viewModel.isSynthesizingAudio.collectAsStateWithLifecycle()
    val speakingMessageId by viewModel.speakingMessageId.collectAsStateWithLifecycle()
    val isAudioPlaying by viewModel.isAudioPlaying.collectAsStateWithLifecycle()
    val autoSpeak by viewModel.autoSpeak.collectAsStateWithLifecycle()
    val transientError by viewModel.transientError.collectAsStateWithLifecycle()
    val upgradePromptMessage by viewModel.upgradePromptMessage.collectAsStateWithLifecycle()
    val usageSnapshot by viewModel.usageSnapshot.collectAsStateWithLifecycle()
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val selectedProviderId by viewModel.selectedProviderId.collectAsStateWithLifecycle()
    val safetyState by viewModel.safetyAndMediaState.collectAsStateWithLifecycle()
    val resolvedVoiceRoute by viewModel.resolvedVoiceRoute.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf("") }
    var attachedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showProviderMenu by remember { mutableStateOf(false) }
    var showSpecSheet by remember { mutableStateOf(false) }
    var showAgeGateDialog by remember { mutableStateOf(false) }
    var isListeningVoice by remember { mutableStateOf(false) }
    var voiceStatusHint by remember { mutableStateOf<String?>(null) }
    var chatSuggestEnabled by remember { mutableStateOf(false) }
    var chatAiSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var isLoadingChatSuggest by remember { mutableStateOf(false) }
    var chatSuggestError by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    val speechController = remember(context) {
        SpeechInputController(
            context = context,
            onListeningChanged = { isListeningVoice = it },
            onPartialResult = { partial -> inputText = partial },
            onFinalResult = { final ->
                inputText = final
                voiceStatusHint = null
            },
            onError = { msg -> voiceStatusHint = msg }
        )
    }

    DisposableEffect(Unit) {
        onDispose { speechController.stop() }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            speechController.startListening()
        } else {
            voiceStatusHint = "Izin mikrofon ditolak. Aktifkan untuk dikte suara."
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                try {
                    val bmp = withContext(Dispatchers.IO) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                                decoder.isMutableRequired = true
                                val w = info.size.width
                                val h = info.size.height
                                val maxDim = maxOf(w, h)
                                if (maxDim > 1280) {
                                    val scale = 1280f / maxDim.toFloat()
                                    decoder.setTargetSize(
                                        (w * scale).toInt().coerceAtLeast(1),
                                        (h * scale).toInt().coerceAtLeast(1)
                                    )
                                }
                            }
                        } else {
                            @Suppress("DEPRECATION")
                            MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                        }
                    }
                    attachedBitmap = bmp
                } catch (e: Exception) {
                    voiceStatusHint = "Gagal memuat gambar: ${e.localizedMessage}"
                }
            }
        }
    }

    val exportFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val exportText = viewModel.buildChatExportText()
                val res = ChatHistoryExporter.writeExportToUri(context, uri, exportText)
                res.onSuccess {
                    voiceStatusHint = "Chat & memori berhasil diekspor ke file .txt!"
                }.onFailure { err ->
                    voiceStatusHint = "Gagal mengekspor: ${err.localizedMessage ?: "Error"}"
                }
            }
        }
    }

    LaunchedEffect(transientError) {
        transientError?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    LaunchedEffect(voiceStatusHint) {
        voiceStatusHint?.let {
            snackbarHostState.showSnackbar(it)
            voiceStatusHint = null
        }
    }

    val messagesList = (messagesState as? MessagesUiState.Success)?.messages.orEmpty()
    LaunchedEffect(messagesList.size, streamingReply) {
        if (messagesList.isNotEmpty() || streamingReply != null) {
            val targetIndex = (messagesList.size + (if (streamingReply != null) 1 else 0)).coerceAtLeast(0)
            if (targetIndex > 0) {
                listState.animateScrollToItem(targetIndex - 1)
            }
        }
    }

    val activeProvider: ExternalProviderConfig? = providers.firstOrNull { it.id == selectedProviderId }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to companions"
                        )
                    }
                },
                title = {
                    val p = persona
                    if (p != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.clickable { showSpecSheet = true }
                        ) {
                            PersonaAvatar(
                                avatarKey = p.avatarKey,
                                localAvatarPath = p.localAvatarPath,
                                contentDescription = "${p.name} avatar",
                                size = 40.dp,
                                showOnlineDot = true
                            )
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    text = p.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(activeProvider?.name ?: "Gemini 4 Hydrogen")
                                        if (safetyState.isEffectiveUnfilteredActive) append(" · Unfiltered")
                                        if (safetyState.isEffectiveNsfwActive) append(" · NSFW")
                                        append(" · Tap Spec")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        Text("Obrolan", style = MaterialTheme.typography.titleMedium)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.tryConsumeCallQuota(onStartVoiceCall) },
                        modifier = Modifier.testTag("chat_voice_call_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Call,
                            contentDescription = "Start voice chat",
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    IconButton(
                        onClick = { viewModel.tryConsumeCallQuota(onStartVideoCall) },
                        modifier = Modifier.testTag("chat_video_call_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Videocam,
                            contentDescription = "Start video chat",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                    IconButton(onClick = viewModel::toggleAutoSpeak) {
                        Icon(
                            imageVector = if (autoSpeak) Icons.Outlined.VolumeUp else Icons.Outlined.VolumeOff,
                            contentDescription = if (autoSpeak) "Disable auto voice reply" else "Enable auto voice reply",
                            tint = if (autoSpeak) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box {
                        IconButton(onClick = { showProviderMenu = true }) {
                            Icon(
                                imageVector = Icons.Filled.Hub,
                                contentDescription = "Switch AI provider"
                            )
                        }
                        DropdownMenu(
                            expanded = showProviderMenu,
                            onDismissRequest = { showProviderMenu = false }
                        ) {
                            providers.forEach { provider ->
                                DropdownMenuItem(
                                    text = {
                                        val marker = if (provider.id == selectedProviderId) "✓ " else ""
                                        Text("$marker${provider.name} (${provider.modelId})")
                                    },
                                    onClick = {
                                        viewModel.selectProviderForChat(provider.id)
                                        showProviderMenu = false
                                    }
                                )
                            }
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Outlined.Description, contentDescription = null)
                                },
                                text = { Text("Lihat Character Spec") },
                                onClick = {
                                    showProviderMenu = false
                                    if (persona != null) showSpecSheet = true
                                },
                                modifier = Modifier.testTag("menu_view_character_spec")
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                                },
                                text = { Text("Studio Foto & Video Karakter") },
                                onClick = {
                                    showProviderMenu = false
                                    onOpenMediaStudio()
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Filled.Collections, contentDescription = null)
                                },
                                text = { Text("Galeri Karakter & State") },
                                onClick = {
                                    showProviderMenu = false
                                    onOpenGallery()
                                },
                                modifier = Modifier.testTag("menu_open_character_gallery")
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Filled.Download, contentDescription = null)
                                },
                                text = { Text("Ekspor Chat & Memori (.txt)") },
                                onClick = {
                                    showProviderMenu = false
                                    exportFileLauncher.launch(viewModel.suggestedExportFileName())
                                },
                                modifier = Modifier.testTag("menu_export_chat_txt")
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Filled.Share, contentDescription = null)
                                },
                                text = { Text("Bagikan Ringkasan Chat & Memori") },
                                onClick = {
                                    showProviderMenu = false
                                    val text = viewModel.buildChatExportText()
                                    val name = viewModel.suggestedExportFileName()
                                    ChatHistoryExporter.shareExportText(context, name, text)
                                        .onFailure { err ->
                                            voiceStatusHint = "Gagal membagikan: ${err.localizedMessage ?: "Error"}"
                                        }
                                },
                                modifier = Modifier.testTag("menu_share_chat_txt")
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Filled.Explicit, contentDescription = null)
                                },
                                text = {
                                    Text(
                                        when {
                                            safetyState.isEffectiveUnfilteredActive -> "Unfiltered: ON (Matikan)"
                                            safetyState.isAge18Verified -> "Unfiltered: OFF (Aktifkan)"
                                            else -> "Verifikasi 18+ · Unfiltered"
                                        }
                                    )
                                },
                                onClick = {
                                    showProviderMenu = false
                                    if (!safetyState.isAge18Verified) {
                                        showAgeGateDialog = true
                                    } else {
                                        viewModel.setUnfilteredEnabled(!safetyState.isUnfilteredEnabled)
                                    }
                                },
                                modifier = Modifier.testTag("menu_toggle_unfiltered")
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Filled.Explicit, contentDescription = null)
                                },
                                text = {
                                    Text(
                                        when {
                                            safetyState.isEffectiveNsfwActive -> "NSFW (18+): ON (Matikan)"
                                            safetyState.isAge18Verified -> "NSFW (18+): OFF (Aktifkan)"
                                            else -> "Verifikasi 18+ · NSFW"
                                        }
                                    )
                                },
                                onClick = {
                                    showProviderMenu = false
                                    if (!safetyState.isAge18Verified) {
                                        showAgeGateDialog = true
                                    } else {
                                        viewModel.setNsfwEnabled(!safetyState.isNsfwEnabled)
                                    }
                                },
                                modifier = Modifier.testTag("menu_toggle_18plus")
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Voice: ${resolvedVoiceRoute.routeSummary}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = { showProviderMenu = false }
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Filled.DeleteSweep, contentDescription = null)
                                },
                                text = { Text("Bersihkan Obrolan") },
                                onClick = {
                                    viewModel.clearConversation()
                                    showProviderMenu = false
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            if (personaError != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = personaError.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                return@Column
            }

            // Messages Thread
            Box(modifier = Modifier.weight(1f)) {
                when (messagesState) {
                    is MessagesUiState.Loading -> {
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    is MessagesUiState.Error -> {
                        Text(
                            text = (messagesState as MessagesUiState.Error).message,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp)
                        )
                    }

                    is MessagesUiState.Success -> {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            val activePersona = persona
                            if (activePersona != null) {
                                item(key = "scenario_banner") {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        shape = RoundedCornerShape(16.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Text(
                                                text = activePersona.tagline.ifBlank { activePersona.categoryEnum().displayName },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            val emotionState = rememberCharacterEmotionalState(
                                                personaName = activePersona.name,
                                                isAudioPlaying = isAudioPlaying,
                                                isSending = isSending,
                                                isUnfiltered = safetyState.isEffectiveUnfilteredActive,
                                                isNsfw = safetyState.isEffectiveNsfwActive
                                            )
                                            AnimatedEmotionalBadge(stateInfo = emotionState)
                                            if (activePersona.roleplayScenario.isNotBlank()) {
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = activePersona.roleplayScenario,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }

                                if (messagesList.isEmpty()) {
                                    item(key = "greeting_bubble") {
                                        MessageBubble(
                                            text = activePersona.greetingMessage,
                                            isUser = false,
                                            providerLabel = "Gemini 4 Hydrogen",
                                            hasAttachment = false,
                                            attachmentSummary = null,
                                            isSpeaking = speakingMessageId == "greeting" && (isAudioPlaying || isSynthesizingAudio),
                                            onSpeakClick = {
                                                viewModel.speakText(activePersona.greetingMessage, "greeting")
                                            }
                                        )
                                    }
                                }
                            }

                            items(messagesList, key = { it.id }) { msg ->
                                MessageBubble(
                                    text = msg.text,
                                    isUser = msg.role == "user",
                                    providerLabel = msg.providerLabel,
                                    hasAttachment = msg.hasAttachment,
                                    attachmentSummary = msg.attachmentSummary,
                                    isSpeaking = speakingMessageId == msg.id && (isAudioPlaying || isSynthesizingAudio),
                                    onSpeakClick = {
                                        viewModel.speakText(msg.text, msg.id)
                                    }
                                )
                            }

                            streamingReply?.let { partial ->
                                item(key = "streaming_reply") {
                                    MessageBubble(
                                        text = partial.ifBlank { "..." },
                                        isUser = false,
                                        providerLabel = activeProvider?.name ?: "Streaming...",
                                        hasAttachment = false,
                                        attachmentSummary = null,
                                        isSpeaking = false,
                                        onSpeakClick = {}
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Attachment preview bar
            attachedBitmap?.let { bmp ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Selected photo for analysis",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Foto siap dianalisis",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Akan diproses dengan Gemini 4 Neon (Vision)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = { attachedBitmap = null }) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove photo")
                        }
                    }
                }
            }

            val staticChatSuggestions = remember(persona?.id, persona?.category) {
                when (persona?.categoryEnum()) {
                    PersonaCategory.ROLEPLAY -> listOf(
                        "*Tersenyum pelan dan melangkah lebih dekat* Bagaimana kelanjutannya?",
                        "Ayo kita lanjutkan petualangan roleplay malam ini!",
                        "*Menatap penuh rasa ingin tahu* Ceritakan rahasia tempat ini."
                    )
                    PersonaCategory.ADVISOR -> listOf(
                        "Bantu aku susun strategi terbaik untuk target minggu ini.",
                        "Analisis risiko utama dari rencanaku ini ya.",
                        "Kasih 3 ide paling berdampak yang bisa langsung dieksekusi."
                    )
                    else -> listOf(
                        "Hai sayang, bagaimana harimu hari ini? Kangen ngobrol!",
                        "*Duduk santai di sebelahmu* Ceritakan momen paling berkesan hari ini.",
                        "Lagi pengen ngobrol santai nih—kamu lagi mikirin apa?"
                    )
                }
            }
            val displayedChatSuggestions = if (chatAiSuggestions.isNotEmpty()) chatAiSuggestions else staticChatSuggestions
            val triggerChatSuggestAi: () -> Unit = {
                scope.launch {
                    isLoadingChatSuggest = true
                    chatSuggestError = null
                    try {
                        val aiItems = viewModel.suggestChatReplies(inputText)
                        if (aiItems.isNotEmpty()) {
                            chatAiSuggestions = aiItems
                        }
                    } catch (e: Exception) {
                        chatSuggestError = "AI offline — menampilkan ide balasan preset."
                    } finally {
                        isLoadingChatSuggest = false
                    }
                }
            }

            // Composer Bar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (viewModel.isGuestMode) {
                                "Balas ke ${persona?.name ?: "Karakter"} · Sisa ${usageSnapshot.remainingMessages} pesan"
                            } else {
                                "Balas ke ${persona?.name ?: "Karakter"}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = {
                                    if (!safetyState.isAge18Verified) {
                                        showAgeGateDialog = true
                                    } else {
                                        viewModel.setNsfwUnfilteredEnabled(!safetyState.isNsfwUnfilteredEnabled)
                                    }
                                },
                                shape = RoundedCornerShape(50),
                                color = if (safetyState.isEffectiveUnfilteredActive) {
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier.testTag("chat_18plus_toggle")
                            ) {
                                Text(
                                    text = if (safetyState.isEffectiveUnfilteredActive) "18+ ON" else "18+",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (safetyState.isEffectiveUnfilteredActive) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            SuggestTogglePill(
                                checked = chatSuggestEnabled,
                                onCheckedChange = { enabled ->
                                    chatSuggestEnabled = enabled
                                    if (enabled && chatAiSuggestions.isEmpty()) {
                                        // Keep instant preset chips visible; user can tap ✨ AI to fetch fresh LLM suggestions
                                    }
                                },
                                isLoading = isLoadingChatSuggest,
                                testTag = "chat_suggest_toggle"
                            )
                        }
                    }

                    SuggestChipTray(
                        visible = chatSuggestEnabled,
                        suggestions = displayedChatSuggestions,
                        isLoading = isLoadingChatSuggest,
                        errorText = chatSuggestError,
                        onSelectSuggestion = { chosen -> inputText = chosen },
                        onRefreshAi = triggerChatSuggestAi,
                        trayTestTag = "chat_suggest_tray",
                        modifier = Modifier.padding(bottom = 6.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.testTag("attach_photo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddPhotoAlternate,
                                contentDescription = "Attach photo for image analysis",
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }

                        IconButton(
                            onClick = {
                                if (isListeningVoice) {
                                    speechController.stop()
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        speechController.startListening()
                                    } else {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            },
                            modifier = Modifier.testTag("dictate_voice_button")
                        ) {
                            Icon(
                                imageVector = if (isListeningVoice) Icons.Filled.GraphicEq else Icons.Filled.Mic,
                                contentDescription = "Dictate message by voice",
                                tint = if (isListeningVoice) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                            )
                        }

                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            placeholder = {
                                Text(
                                    if (isListeningVoice) "Mendengarkan..." else "Tulis pesan atau roleplay..."
                                )
                            },
                            maxLines = 4,
                            shape = RoundedCornerShape(22.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_message_input")
                        )

                        Surface(
                            shape = CircleShape,
                            color = if (!isSending && (inputText.isNotBlank() || attachedBitmap != null)) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    val msg = inputText
                                    val img = attachedBitmap
                                    inputText = ""
                                    attachedBitmap = null
                                    viewModel.sendMessage(
                                        userText = msg,
                                        imageBitmap = img,
                                        attachmentLabel = if (img != null) "Photo attached" else null
                                    )
                                },
                                enabled = !isSending && (inputText.isNotBlank() || attachedBitmap != null),
                                modifier = Modifier.testTag("send_message_button")
                            ) {
                                if (isSending) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Send message",
                                        tint = if (inputText.isNotBlank() || attachedBitmap != null) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSpecSheet) {
        persona?.let { activePersona ->
            CharacterSpecSheet(
                persona = activePersona,
                onDismiss = { showSpecSheet = false },
                onEdit = onEditPersona,
                onStartChat = { showSpecSheet = false },
                onOpenStudio = onOpenMediaStudio
            )
        }
    }

    UpgradeToDashboardDialog(
        message = upgradePromptMessage,
        onDismiss = viewModel::clearUpgradePrompt,
        onGoToDashboard = onOpenDashboard
    )

    if (showAgeGateDialog) {
        AgeVerificationDialog(
            initialBirthYear = safetyState.verifiedBirthYear,
            onDismiss = { showAgeGateDialog = false },
            onConfirmAge = { year, month, day, consent ->
                scope.launch {
                    val res = viewModel.verifyAdultAge(year, month, day, consent)
                    if (res.isValidAdult) {
                        showAgeGateDialog = false
                    }
                }
            }
        )
    }
}

@Composable
private fun MessageBubble(
    text: String,
    isUser: Boolean,
    providerLabel: String,
    hasAttachment: Boolean,
    attachmentSummary: String?,
    isSpeaking: Boolean,
    onSpeakClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            color = if (isUser) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (isUser) 20.dp else 6.dp,
                bottomEnd = if (isUser) 6.dp else 20.dp
            ),
            border = if (!isUser) {
                BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            } else null,
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (hasAttachment) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.padding(bottom = 6.dp)
                    ) {
                        Text(
                            text = attachmentSummary ?: "📷 Lampiran Foto",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isUser) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )

                if (!isUser) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = providerLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            onClick = onSpeakClick,
                            shape = RoundedCornerShape(50),
                            color = if (isSpeaking) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                            } else {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSpeaking) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = if (isSpeaking) "Stop speech" else "Play speech via Gemini TTS",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (isSpeaking) "Stop" else "Suara",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
