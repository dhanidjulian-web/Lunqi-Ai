package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = RoseBlush,
    onPrimary = RoseDeep,
    primaryContainer = RoseContainer,
    onPrimaryContainer = RoseOnContainer,
    secondary = StarlightLavender,
    onSecondary = TwilightPlum,
    secondaryContainer = LavenderContainer,
    onSecondaryContainer = LavenderOnContainer,
    tertiary = ChampagneGold,
    onTertiary = TwilightPlum,
    tertiaryContainer = ChampagneContainer,
    onTertiaryContainer = ChampagneOnContainer,
    background = MidnightObsidian,
    onBackground = IvoryText,
    surface = TwilightPlum,
    onSurface = IvoryText,
    surfaceVariant = VelvetSurface,
    onSurfaceVariant = MutedLavenderText,
    surfaceContainerLowest = MidnightObsidian,
    surfaceContainerLow = TwilightPlum,
    surfaceContainer = VelvetSurface,
    surfaceContainerHigh = VelvetSurfaceHigh,
    outline = VelvetOutline,
    error = CoralError,
    onError = RoseDeep,
    errorContainer = CoralErrorContainer,
    onErrorContainer = RoseOnContainer
)

private val LightColorScheme = lightColorScheme(
    primary = RosePrimaryLight,
    onPrimary = WarmIvory,
    primaryContainer = RoseContainerLight,
    onPrimaryContainer = RoseOnContainerLight,
    secondary = PlumSecondaryLight,
    onSecondary = WarmIvory,
    secondaryContainer = PlumContainerLight,
    onSecondaryContainer = InkDarkText,
    tertiary = GoldAccentLight,
    onTertiary = WarmIvory,
    tertiaryContainer = GoldContainerLight,
    onTertiaryContainer = InkDarkText,
    background = WarmIvory,
    onBackground = InkDarkText,
    surface = WarmIvory,
    onSurface = InkDarkText,
    surfaceVariant = SoftRoseSurface,
    onSurfaceVariant = InkMutedText,
    surfaceContainerLow = SoftRoseSurface,
    surfaceContainer = SoftRoseCard,
    outline = PlumSecondaryLight.copy(alpha = 0.25f)
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun LunaTheme(
    darkTheme: Boolean = true, // Twilight editorial aesthetic by default, toggleable or system-responsive
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
