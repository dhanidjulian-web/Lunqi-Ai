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
    val color: Color,
    val pulseDurationMs: Int = 1000,
    val maxScale: Float = 1.05f,
    val description: String = ""
)

enum class CharacterEmotionalPreset(val info: EmotionalStateInfo) {
    AFFECTIONATE(
        EmotionalStateInfo(
            emoji = "💖",
            label = "Kasih Sayang Hangat",
            color = Color(0xFFFF85B3),
            pulseDurationMs = 1200,
            maxScale = 1.05f,
            description = "Lembut, hangat, dan penuh perhatian."
        )
    ),
    SPEAKING(
        EmotionalStateInfo(
            emoji = "🗣️",
            label = "Sedang Berbicara",
            color = Color(0xFF64B5F6),
            pulseDurationMs = 620,
            maxScale = 1.07f,
            description = "Animasi ritmis aktif saat TTS diputar."
        )
    ),
    THINKING(
        EmotionalStateInfo(
            emoji = "💭",
            label = "Sedang Berpikir...",
            color = Color(0xFFBA68C8),
            pulseDurationMs = 950,
            maxScale = 1.04f,
            description = "Tampil ketika AI menyusun balasan."
        )
    ),
    PASSIONATE(
        EmotionalStateInfo(
            emoji = "✨",
            label = "Ekspresif & Hangat",
            color = Color(0xFFE91E63),
            pulseDurationMs = 820,
            maxScale = 1.06f,
            description = "Energi emosional tinggi & ekspresif."
        )
    ),
    SHY(
        EmotionalStateInfo(
            emoji = "🌸",
            label = "Tersipu Malu",
            color = Color(0xFFFFA6C9),
            pulseDurationMs = 1400,
            maxScale = 1.035f,
            description = "Lembut dengan denyut perlahan."
        )
    ),
    CONFIDENT(
        EmotionalStateInfo(
            emoji = "⚡",
            label = "Tegas & Karismatik",
            color = Color(0xFFFFB74D),
            pulseDurationMs = 760,
            maxScale = 1.06f,
            description = "Fokus, kuat, dan penuh percaya diri."
        )
    ),
    PLAYFUL(
        EmotionalStateInfo(
            emoji = "😊",
            label = "Ceria & Manja",
            color = Color(0xFFFF6E9C),
            pulseDurationMs = 880,
            maxScale = 1.06f,
            description = "Ringan, ceria, dan interaktif."
        )
    ),
    FOCUSED(
        EmotionalStateInfo(
            emoji = "🎯",
            label = "Fokus & Strategis",
            color = Color(0xFF26A69A),
            pulseDurationMs = 1100,
            maxScale = 1.03f,
            description = "Analitis, tenang, dan terstruktur."
        )
    ),
    SERENE(
        EmotionalStateInfo(
            emoji = "🌌",
            label = "Tenang & Misterius",
            color = Color(0xFFAB47BC),
            pulseDurationMs = 1550,
            maxScale = 1.035f,
            description = "Nuansa puitis dan mendalam."
        )
    ),
    ADULT_MODE(
        EmotionalStateInfo(
            emoji = "🔥",
            label = "Mode 18+ / Unfiltered",
            color = Color(0xFFFF5252),
            pulseDurationMs = 720,
            maxScale = 1.07f,
            description = "Aktif saat mode dewasa terverifikasi dinyalakan."
        )
    ),
    LOYAL(
        EmotionalStateInfo(
            emoji = "💫",
            label = "Setia Menemani",
            color = Color(0xFF5CE0A8),
            pulseDurationMs = 1350,
            maxScale = 1.04f,
            description = "Status default tenang dan siap membantu."
        )
    )
}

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
            isNsfw || isUnfiltered -> CharacterEmotionalPreset.ADULT_MODE.info
            isAudioPlaying -> CharacterEmotionalPreset.SPEAKING.info
            isSending -> CharacterEmotionalPreset.THINKING.info
            personaName.contains("Keira", true) -> CharacterEmotionalPreset.PASSIONATE.info
            personaName.contains("Chloe", true) -> CharacterEmotionalPreset.SHY.info
            personaName.contains("Valerie", true) -> CharacterEmotionalPreset.CONFIDENT.info
            personaName.contains("Maya", true) -> CharacterEmotionalPreset.PLAYFUL.info
            personaName.contains("Luna", true) -> CharacterEmotionalPreset.AFFECTIONATE.info
            personaName.contains("Aira", true) -> CharacterEmotionalPreset.FOCUSED.info
            personaName.contains("Sora", true) -> CharacterEmotionalPreset.SERENE.info
            else -> CharacterEmotionalPreset.LOYAL.info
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
        initialValue = 0.96f,
        targetValue = stateInfo.maxScale,
        animationSpec = infiniteRepeatable(
            animation = tween(stateInfo.pulseDurationMs),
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


