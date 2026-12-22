package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StudioColorScheme = darkColorScheme(
    primary = TallyAmber,
    onPrimary = OnTallyAmber,
    primaryContainer = TallyAmberContainer,
    onPrimaryContainer = TallyAmberBright,
    secondary = SteelBlue,
    onSecondary = StudioBackground,
    secondaryContainer = SteelBlueContainer,
    onSecondaryContainer = InkPrimary,
    tertiary = SignalPass,
    onTertiary = StudioBackground,
    tertiaryContainer = SignalPassContainer,
    onTertiaryContainer = SignalPass,
    background = StudioBackground,
    onBackground = InkPrimary,
    surface = StudioSurface,
    onSurface = InkPrimary,
    surfaceVariant = StudioSurfaceVariant,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = StudioBackground,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceVariant,
    surfaceContainerHigh = StudioSurfaceHigh,
    surfaceContainerHighest = StudioBorder,
    outline = StudioBorder,
    outlineVariant = StudioBorderSubtle,
    error = SignalFail,
    onError = InkPrimary,
    errorContainer = SignalFailContainer,
    onErrorContainer = SignalFail
)

private val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun StockRenderTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = StudioColorScheme,
        typography = AppTypography,
        shapes = StudioShapes,
        content = content
    )
}
