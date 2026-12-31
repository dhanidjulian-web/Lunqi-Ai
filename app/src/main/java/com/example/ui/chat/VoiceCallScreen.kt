package com.example.ui.chat

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.ContinuousAudioRecorder
import com.example.audio.SpeechInputController
import com.example.data.local.ResolvedEngineType
import com.example.ui.components.PersonaAvatar
import kotlinx.coroutines.delay

@Composable
fun VoiceCallScreen(
    viewModel: ChatViewModel,
    onEndCall: () -> Unit,
    onSwitchToVideo: () -> Unit
) {
    val context = LocalContext.current
    val persona by viewModel.persona.collectAsStateWithLifecycle()
    val isSending by viewModel.isSending.collectAsStateWithLifecycle()
    val isSynthesizing by viewModel.isSynthesizingAudio.collectAsStateWithLifecycle()
    val isAudioPlaying by viewModel.isAudioPlaying.collectAsStateWithLifecycle()
    val latestReply by viewModel.callLatestReply.collectAsStateWithLifecycle()
    val transientError by viewModel.transientError.collectAsStateWithLifecycle()
    val resolvedVoiceRoute by viewModel.resolvedVoiceRoute.collectAsStateWithLifecycle()
    val safetyState by viewModel.safetyAndMediaState.collectAsStateWithLifecycle()

    var callSeconds by remember { mutableIntStateOf(0) }
    var isListening by remember { mutableStateOf(false) }
    var spokenTranscript by remember { mutableStateOf("") }
    var voiceStatus by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            callSeconds++
        }
    }

    var audioAmplitude by remember { mutableStateOf(0f) }
    val audioRecorder = remember(context) {
        ContinuousAudioRecorder(
            onAmplitudeChanged = { audioAmplitude = it },
            onRecordingStateChanged = { active -> isListening = active }
        )
    }

    val speechController = remember(context) {
        SpeechInputController(
            context = context,
            onListeningChanged = { isListening = it },
            onPartialResult = { spokenTranscript = it },
            onFinalResult = { final ->
                spokenTranscript = final
                viewModel.sendMessage(
                    userText = final,
                    speakReplyAutomatically = true
                )
            },
            onError = { msg -> voiceStatus = msg }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            audioRecorder.stop()
            speechController.stop()
            viewModel.stopAudio()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            audioRecorder.start()
            try {
                speechController.startListening()
            } catch (_: Exception) {}
        } else {
            voiceStatus = "Izin mikrofon diperlukan untuk Voice Chat."
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "voice_halo")
    val haloScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isAudioPlaying || isListening) 1.18f else 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isAudioPlaying || isListening) 700 else 1800),
            repeatMode = RepeatMode.Reverse
        ),
        label = "halo_scale"
    )

    val formattedTimer = remember(callSeconds) {
        val m = callSeconds / 60
        val s = callSeconds % 60
        "%02d:%02d".format(m, s)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .safeDrawingPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onEndCall,
                    modifier = Modifier.testTag("voice_call_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to chat"
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val voiceTag = if (resolvedVoiceRoute.engineType == ResolvedEngineType.EXTERNAL_BYOK) {
                        "VOICE CALL · ${resolvedVoiceRoute.routeSummary.uppercase()}"
                    } else {
                        "VOICE CALL · GEMINI TTS"
                    }
                    Text(
                        text = if (safetyState.isEffectiveAnyAdultActive) "$voiceTag · 18+" else voiceTag,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = formattedTimer,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onSwitchToVideo) {
                    Icon(
                        imageVector = Icons.Filled.Videocam,
                        contentDescription = "Switch to video call",
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            // Center Portrait & Status
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Surface(
                        shape = CircleShape,
                        color = if (isListening) {
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.22f)
                        } else {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                        },
                        modifier = Modifier
                            .size(190.dp)
                            .scale(haloScale)
                    ) {}

                    persona?.let { p ->
                        PersonaAvatar(
                            avatarKey = p.avatarKey,
                            localAvatarPath = p.localAvatarPath,
                            contentDescription = "${p.name} voice portrait",
                            size = 152.dp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                Text(
                    text = persona?.name ?: "Companion",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Spacer(modifier = Modifier.height(6.dp))

                val statusLabel = when {
                    isListening -> "Mendengarkan suara Anda..."
                    isSending -> "Sedang berpikir..."
                    isSynthesizing -> "Menyiapkan suara via ${resolvedVoiceRoute.routeSummary}..."
                    isAudioPlaying -> "Sedang berbicara (${persona?.voiceName ?: "Aoede"})..."
                    else -> "Ketuk mikrofon untuk mulai berbicara"
                }
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(10.dp))

                val emotionState = com.example.ui.components.rememberCharacterEmotionalState(
                    personaName = persona?.name ?: "Companion",
                    isAudioPlaying = isAudioPlaying,
                    isSending = isSending,
                    isUnfiltered = safetyState.isEffectiveUnfilteredActive,
                    isNsfw = safetyState.isEffectiveNsfwActive
                )
                com.example.ui.components.AnimatedEmotionalBadge(stateInfo = emotionState)

                Spacer(modifier = Modifier.height(20.dp))

                // Live Captions Card
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (spokenTranscript.isNotBlank()) {
                            Text(
                                text = "Anda: $spokenTranscript",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        val displayReply = latestReply.ifBlank {
                            persona?.greetingMessage ?: "Halo! Aku siap mendengarkan ceritamu."
                        }
                        Text(
                            text = "${persona?.name ?: "AI"}: $displayReply",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        (transientError ?: voiceStatus)?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                val quickPrompts = listOf(
                    "Halo sayang, kangen ya? ❤️",
                    "Bagaimana agenda kita hari ini?",
                    "Ceritakan sesuatu yang manis...",
                    "Apa langkah kita selanjutnya?"
                )
                androidx.compose.foundation.lazy.LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(quickPrompts) { prompt ->
                        androidx.compose.material3.FilterChip(
                            selected = false,
                            onClick = {
                                viewModel.sendMessage(userText = prompt, speakReplyAutomatically = true)
                            },
                            label = { Text(prompt, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                var manualInputText by remember { mutableStateOf("") }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = manualInputText,
                        onValueChange = { manualInputText = it },
                        placeholder = { Text("Ketik pesan / sapaan...") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voice_manual_input")
                    )
                    Button(
                        onClick = {
                            val t = manualInputText.trim()
                            if (t.isNotBlank()) {
                                manualInputText = ""
                                viewModel.sendMessage(userText = t, speakReplyAutomatically = true)
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.testTag("voice_manual_send_button")
                    ) {
                        Text("Kirim")
                    }
                }
            }

            // Bottom Dock
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(56.dp)
                ) {
                    IconButton(onClick = { viewModel.stopAudio() }) {
                        Icon(
                            imageVector = Icons.Filled.Stop,
                            contentDescription = "Stop speaking audio",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                FloatingActionButton(
                    onClick = {
                        voiceStatus = null
                        if (isListening) {
                            audioRecorder.stop()
                            speechController.stop()
                        } else {
                            viewModel.stopAudio()
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                audioRecorder.start()
                                try {
                                    speechController.startListening()
                                } catch (_: Exception) {}
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    },
                    containerColor = if (isListening) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(74.dp)
                        .testTag("voice_call_mic_button")
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Filled.GraphicEq else Icons.Filled.Mic,
                        contentDescription = "Tap to speak",
                        modifier = Modifier.size(32.dp)
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(56.dp)
                ) {
                    IconButton(
                        onClick = onEndCall,
                        modifier = Modifier.testTag("voice_call_end_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CallEnd,
                            contentDescription = "End voice call",
                            tint = MaterialTheme.colorScheme.onError
                        )
                    }
                }
            }
        }
    }
}
