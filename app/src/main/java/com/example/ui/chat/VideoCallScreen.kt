package com.example.ui.chat

import android.Manifest
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.audio.SpeechInputController
import com.example.data.model.PersonaAssets
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun VideoCallScreen(
    viewModel: ChatViewModel,
    onEndCall: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val persona by viewModel.persona.collectAsStateWithLifecycle()
    val isSending by viewModel.isSending.collectAsStateWithLifecycle()
    val isAudioPlaying by viewModel.isAudioPlaying.collectAsStateWithLifecycle()
    val isSynthesizing by viewModel.isSynthesizingAudio.collectAsStateWithLifecycle()
    val latestReply by viewModel.callLatestReply.collectAsStateWithLifecycle()
    val transientError by viewModel.transientError.collectAsStateWithLifecycle()
    val resolvedVoiceRoute by viewModel.resolvedVoiceRoute.collectAsStateWithLifecycle()
    val safetyState by viewModel.safetyAndMediaState.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var useFrontCamera by remember { mutableStateOf(true) }
    var isCameraEnabled by remember { mutableStateOf(true) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var isListening by remember { mutableStateOf(false) }
    var callSeconds by remember { mutableIntStateOf(0) }
    var statusNotice by remember { mutableStateOf<String?>(null) }

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            callSeconds++
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val speechController = remember(context) {
        SpeechInputController(
            context = context,
            onListeningChanged = { isListening = it },
            onPartialResult = {},
            onFinalResult = { final ->
                viewModel.sendMessage(
                    userText = final,
                    speakReplyAutomatically = true
                )
            },
            onError = { msg -> statusNotice = msg }
        )
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            speechController.startListening()
        } else {
            statusNotice = "Izin mikrofon diperlukan untuk berbicara."
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Bind CameraX Preview when permission is granted
    DisposableEffect(hasCameraPermission, useFrontCamera, isCameraEnabled, lifecycleOwner) {
        var cameraProvider: ProcessCameraProvider? = null
        if (hasCameraPermission && isCameraEnabled) {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                try {
                    val provider = future.get()
                    cameraProvider = provider
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()
                    val selector = if (useFrontCamera) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                    imageCapture = capture
                } catch (e: Exception) {
                    imageCapture = null
                    statusNotice = e.localizedMessage ?: "Kamera tidak dapat dimulai."
                }
            }, ContextCompat.getMainExecutor(context))
        }
        onDispose {
            imageCapture = null
            try {
                cameraProvider?.unbindAll()
            } catch (_: Exception) {
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            speechController.stop()
            viewModel.stopAudio()
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "video_stage")
    val stageScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (isAudioPlaying) 1.035f else 1.01f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isAudioPlaying) 850 else 2800),
            repeatMode = RepeatMode.Reverse
        ),
        label = "stage_scale"
    )

    val formattedTimer = remember(callSeconds) {
        val m = callSeconds / 60
        val s = callSeconds % 60
        "%02d:%02d".format(m, s)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0812))
    ) {
        // Main Persona Full-Bleed Stage
        val p = persona
        val stageData: Any = remember(p?.localAvatarPath, p?.avatarKey) {
            val file = p?.localAvatarPath?.takeIf { it.isNotBlank() }?.let { File(it) }
            if (file != null && file.exists()) file else PersonaAssets.drawableForKey(p?.avatarKey ?: "luna")
        }
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(stageData)
                .crossfade(true)
                .build(),
            contentDescription = "${p?.name ?: "Persona"} video stage",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .scale(stageScale)
        )

        // Cinematic gradient scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.58f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.84f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar + CameraX Self-View PiP
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.48f),
                        shape = CircleShape
                    ) {
                        IconButton(
                            onClick = onEndCall,
                            modifier = Modifier.testTag("video_call_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White
                            )
                        }
                    }
                    Column {
                        Text(
                            text = p?.name ?: "Video Call",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF5CE0A8))
                            )
                            Text(
                                text = buildString {
                                    append(formattedTimer)
                                    append(" · ")
                                    append(if (isAudioPlaying) "Speaking" else "Live")
                                    if (safetyState.isEffectiveAnyAdultActive) append(" · 18+")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                }

                // PiP Self-View CameraX Preview
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(width = 104.dp, height = 144.dp)
                ) {
                    if (hasCameraPermission && isCameraEnabled) {
                        AndroidView(
                            factory = { previewView },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Filled.VideocamOff,
                                    contentDescription = "Camera off",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (hasCameraPermission) "Kamera Off" else "No Camera",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Subtitle Card + Floating Call Controls
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.62f),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        val stateBadge = when {
                            isListening -> "Mendengarkan suara Anda..."
                            isSending -> "Memproses dengan Vision / Chat AI..."
                            isSynthesizing -> "Menyiapkan suara via ${resolvedVoiceRoute.routeSummary}..."
                            isAudioPlaying -> "Sedang berbicara..."
                            else -> "Ketuk Kamera untuk berbagi tampilan ke ${p?.name ?: "AI"}"
                        }
                        Text(
                            text = stateBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = latestReply.ifBlank { p?.greetingMessage ?: "Senang bisa video call sama kamu!" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                        (transientError ?: statusNotice)?.let { msg ->
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                // Control Dock
                Surface(
                    color = Color.Black.copy(alpha = 0.68f),
                    shape = RoundedCornerShape(32.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (!hasCameraPermission) {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                } else {
                                    isCameraEnabled = !isCameraEnabled
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (isCameraEnabled) Icons.Filled.Cameraswitch else Icons.Filled.VideocamOff,
                                contentDescription = "Toggle camera",
                                tint = Color.White
                            )
                        }

                        // Capture a frame for the configured chat model's vision endpoint.
                        IconButton(
                            onClick = {
                                val capture = imageCapture
                                if (capture == null) {
                                    statusNotice = "Kamera belum siap. Coba aktifkan kamera lagi."
                                    return@IconButton
                                }
                                statusNotice = null
                                val frameFile = try {
                                    File.createTempFile("luna_video_frame_", ".jpg", context.cacheDir)
                                } catch (e: Exception) {
                                    statusNotice = e.localizedMessage ?: "Gagal menyiapkan penyimpanan frame."
                                    return@IconButton
                                }
                                val output = ImageCapture.OutputFileOptions.Builder(frameFile).build()
                                capture.takePicture(
                                    output,
                                    ContextCompat.getMainExecutor(context),
                                    object : ImageCapture.OnImageSavedCallback() {
                                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                            val bitmap: Bitmap? = try {
                                                BitmapFactory.decodeFile(
                                                    frameFile.absolutePath,
                                                    BitmapFactory.Options().apply { inSampleSize = 2 }
                                                )
                                            } catch (e: Exception) {
                                                statusNotice = e.localizedMessage ?: "Gagal membaca frame kamera."
                                                null
                                            } finally {
                                                frameFile.delete()
                                            }
                                            if (bitmap == null) {
                                                statusNotice = "Frame kamera kosong atau tidak dapat dibaca."
                                            } else {
                                                viewModel.sendMessage(
                                                    userText = "Lihat aku lewat video call ini sekarang! Beri komentar hangat dan natural.",
                                                    imageBitmap = bitmap,
                                                    attachmentLabel = "Video call snapshot",
                                                    speakReplyAutomatically = true
                                                )
                                            }
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            frameFile.delete()
                                            statusNotice = exception.localizedMessage
                                                ?: "Gagal mengambil gambar dari kamera."
                                        }
                                    }
                                )
                            },
                            enabled = isCameraEnabled && imageCapture != null,
                            modifier = Modifier.testTag("video_call_vision_snap_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhotoCamera,
                                contentDescription = "Share camera frame with the active AI model",
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                        }

                        FloatingActionButton(
                            onClick = {
                                statusNotice = null
                                if (isListening) {
                                    speechController.stop()
                                } else {
                                    viewModel.stopAudio()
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
                            containerColor = if (isListening) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            shape = CircleShape,
                            modifier = Modifier
                                .size(56.dp)
                                .testTag("video_call_mic_button")
                        ) {
                            Icon(
                                imageVector = if (isListening) Icons.Filled.GraphicEq else Icons.Filled.Mic,
                                contentDescription = "Speak in video call"
                            )
                        }

                        if (hasCameraPermission && isCameraEnabled) {
                            IconButton(onClick = { useFrontCamera = !useFrontCamera }) {
                                Icon(
                                    imageVector = Icons.Filled.Cameraswitch,
                                    contentDescription = "Flip camera",
                                    tint = Color.White
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(48.dp)
                        ) {
                            IconButton(
                                onClick = onEndCall,
                                modifier = Modifier.testTag("video_call_end_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CallEnd,
                                    contentDescription = "End video call",
                                    tint = MaterialTheme.colorScheme.onError
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
