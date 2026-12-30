package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LanDeckDarkColorScheme = darkColorScheme(
    primary = SignalTeal,
    onPrimary = ObsidianBackground,
    primaryContainer = SignalTealContainer,
    onPrimaryContainer = SignalTealOnContainer,
    secondary = SignalAmber,
    onSecondary = ObsidianBackground,
    secondaryContainer = SignalAmberContainer,
    onSecondaryContainer = SignalAmberOnContainer,
    tertiary = SignalEmerald,
    onTertiary = ObsidianBackground,
    tertiaryContainer = SignalEmeraldContainer,
    onTertiaryContainer = SignalEmerald,
    error = SignalCoral,
    onError = ObsidianBackground,
    errorContainer = SignalCoralContainer,
    onErrorContainer = SignalCoralOnContainer,
    background = ObsidianBackground,
    onBackground = FrostText,
    surface = GraphiteSurface,
    onSurface = FrostText,
    surfaceVariant = SlateSurfaceVariant,
    onSurfaceVariant = CoolSlateText,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = GraphiteSurface,
    surfaceContainer = SlateSurfaceVariant,
    surfaceContainerHigh = ElevatedSlate,
    surfaceContainerHighest = Color(0xFF283446),
    outline = HairlineSteel,
    outlineVariant = Color(0xFF1D2735),
)

private val LanDeckLightColorScheme = lightColorScheme(
    primary = TealLightPrimary,
    onPrimary = Color.White,
    primaryContainer = TealLightContainer,
    onPrimaryContainer = TealLightOnContainer,
    secondary = Color(0xFFB45309),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFEF3C7),
    onSecondaryContainer = Color(0xFF78350F),
    tertiary = Color(0xFF047857),
    onTertiary = Color.White,
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
    background = StudioLightBackground,
    onBackground = StudioLightText,
    surface = StudioLightSurface,
    onSurface = StudioLightText,
    surfaceVariant = StudioLightSurfaceVariant,
    onSurfaceVariant = StudioLightTextMuted,
    outline = StudioLightOutline,
    outlineVariant = Color(0xFFE2E8F0),
)

val LanDeckShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun LanDeckTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) LanDeckDarkColorScheme else LanDeckLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = LanDeckTypography,
        shapes = LanDeckShapes,
        content = content,
    )
}
