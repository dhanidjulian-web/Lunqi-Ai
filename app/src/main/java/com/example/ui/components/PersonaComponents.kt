package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.PersonaAssets
import java.io.File

@Composable
fun PersonaAvatar(
    avatarKey: String,
    localAvatarPath: String?,
    contentDescription: String,
    size: Dp = 56.dp,
    modifier: Modifier = Modifier,
    showOnlineDot: Boolean = false
) {
    val context = LocalContext.current
    val fallbackResId = remember(avatarKey) { PersonaAssets.drawableForKey(avatarKey) }
    val imageData: Any = remember(localAvatarPath, fallbackResId) {
        val file = localAvatarPath?.takeIf { it.isNotBlank() }?.let { File(it) }
        if (file != null && file.exists()) file else fallbackResId
    }
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.BottomEnd
    ) {
        Surface(
            shape = CircleShape,
            border = BorderStroke(
                width = 1.5.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.tertiary
                    )
                )
            ),
            modifier = Modifier.fillMaxSize()
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(imageData)
                    .crossfade(true)
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
            )
        }
        if (showOnlineDot) {
            Box(
                modifier = Modifier
                    .size((size.value * 0.24f).coerceIn(10f, 16f).dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.background)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF5CE0A8))
            )
        }
    }
}

@Composable
fun CategoryPill(
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
        shape = RoundedCornerShape(50),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

data class EmotionalStateInfo(
    val emoji: String,
    val label: String,
    val color: Color
)

@Composable
fun rememberCharacterEmotionalState(
    personaName: String,
    isAudioPlaying: Boolean,
    isSending: Boolean,
    isUnfiltered: Boolean,
    isNsfw: Boolean
): EmotionalStateInfo {
    return remember(personaName, isAudioPlaying, isSending, isUnfiltered, isNsfw) {
        when {
            isNsfw || isUnfiltered -> EmotionalStateInfo("🔥", "Intim & Tanpa Sensor (18+)", Color(0xFFFF5252))
            isAudioPlaying -> EmotionalStateInfo("🗣️", "Berbicara Mesra", Color(0xFF64B5F6))
            isSending -> EmotionalStateInfo("💭", "Merangkai Kata Cinta...", Color(0xFFBA68C8))
            personaName.contains("Keira", true) -> EmotionalStateInfo("💋", "Bergairah & Membara", Color(0xFFE91E63))
            personaName.contains("Chloe", true) -> EmotionalStateInfo("🌸", "Tersipu-sipu Malu", Color(0xFFFF80AB))
            personaName.contains("Valerie", true) -> EmotionalStateInfo("⚡", "Dominan & Mempesona", Color(0xFFFFB74D))
            personaName.contains("Maya", true) -> EmotionalStateInfo("🥺", "Manja & Rindu Berat", Color(0xFFFF4081))
            personaName.contains("Luna", true) -> EmotionalStateInfo("💖", "Kasih Sayang Hangat", Color(0xFFFF6F00))
            personaName.contains("Aira", true) -> EmotionalStateInfo("✨", "Fokus & Bersemangat", Color(0xFF26A69A))
            personaName.contains("Sora", true) -> EmotionalStateInfo("🌌", "Misterius & Hanyut", Color(0xFFAB47BC))
            else -> EmotionalStateInfo("💫", "Setia Menemani", Color(0xFF5CE0A8))
        }
    }
}

@Composable
fun AnimatedEmotionalBadge(
    stateInfo: EmotionalStateInfo,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "emotion_pulse")
    val scale by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    Surface(
        shape = RoundedCornerShape(50),
        color = stateInfo.color.copy(alpha = 0.2f),
        border = BorderStroke(1.dp, stateInfo.color.copy(alpha = 0.6f)),
        modifier = modifier.scale(scale)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(text = stateInfo.emoji, style = MaterialTheme.typography.labelMedium)
            Text(
                text = stateInfo.label,
                style = MaterialTheme.typography.labelSmall,
                color = stateInfo.color
            )
        }
    }
}

