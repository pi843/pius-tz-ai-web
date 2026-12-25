package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val PiusDarkColorScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = OnEmerald,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = EmeraldPrimary,
    secondary = ChampionshipGold,
    onSecondary = OnGold,
    secondaryContainer = GoldContainer,
    onSecondaryContainer = ChampionshipGold,
    tertiary = TelemetryCyan,
    onTertiary = OnCyan,
    tertiaryContainer = CyanContainer,
    onTertiaryContainer = TelemetryCyan,
    error = AlertCoral,
    onError = OnCoral,
    errorContainer = CoralContainer,
    onErrorContainer = AlertCoral,
    background = PitchVoid,
    onBackground = TextPrimary,
    surface = PitchSurface,
    onSurface = TextPrimary,
    surfaceVariant = PitchSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = PitchVoid,
    surfaceContainerLow = PitchSurface,
    surfaceContainer = PitchSurfaceElevated,
    surfaceContainerHigh = PitchSurfaceHigh,
    surfaceContainerHighest = PitchSurfaceHighest,
    outline = OutlineSubtle,
    outlineVariant = OutlineStrong,
)

private val PiusLightColorScheme = lightColorScheme(
    primary = LightEmeraldPrimary,
    onPrimary = LightPitchSurface,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = EmeraldPrimary,
    secondary = ChampionshipGold,
    onSecondary = OnGold,
    background = LightPitchBackground,
    onBackground = LightTextPrimary,
    surface = LightPitchSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightPitchElevated,
    onSurfaceVariant = LightTextSecondary,
    outline = LightOutline,
)

val PiusShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PiusTzTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    // Keep Stadium Night dark tactical aesthetic consistent across devices.
    val colorScheme = if (darkTheme) PiusDarkColorScheme else PiusLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PiusTypography,
        shapes = PiusShapes,
        content = content
    )
}
