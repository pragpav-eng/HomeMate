package com.homemate.app.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

// Text on Mint is always Plum: white or mint text on light backgrounds is unreadable.
internal val HomeMateColors = lightColorScheme(
    primary = Teal,
    onPrimary = White,
    primaryContainer = TealTint,
    onPrimaryContainer = Plum,
    secondary = Plum,
    onSecondary = White,
    secondaryContainer = PlumTint,
    onSecondaryContainer = Plum,
    tertiary = Mint,
    onTertiary = Plum,
    background = Mist,
    onBackground = Ink,
    surface = White,
    onSurface = Ink,
    surfaceVariant = Mist,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = White,
    surfaceContainerLow = White,
    surfaceContainer = White,
    surfaceContainerHigh = White,
    surfaceContainerHighest = White,
    outline = Outline,
    outlineVariant = OutlineSoft,
    error = Danger,
    onError = White,
)

private val HomeMateShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun HomeMateTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = HomeMateColors, shapes = HomeMateShapes, content = content)
}
