package com.homemate.app.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.unit.dp

// Text on Mint is always Plum: white or mint text on light backgrounds is unreadable.
internal val HomeMateColors = lightColorScheme(
    primary = Teal,
    onPrimary = White,
    primaryContainer = TealTint,
    onPrimaryContainer = Plum,
    secondary = Plum,
    onSecondary = White,
    secondaryContainer = TealTint,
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

private val Night = Color(0xFF101416)
private val NightCard = Color(0xFF1A2023)
private val NightText = Color(0xFFE3E7EA)

internal val HomeMateDarkColors = darkColorScheme(
    primary = Color(0xFF6FD3D6),
    onPrimary = Color(0xFF00373A),
    primaryContainer = Color(0xFF14494C),
    onPrimaryContainer = TealTint,
    secondary = Color(0xFFCFC3F0),
    onSecondary = Plum,
    secondaryContainer = Color(0xFF17484B),
    onSecondaryContainer = TealTint,
    tertiary = Mint,
    onTertiary = Plum,
    background = Night,
    onBackground = NightText,
    surface = NightCard,
    onSurface = NightText,
    surfaceVariant = Color(0xFF232A2E),
    onSurfaceVariant = Color(0xFFB8C2C9),
    surfaceContainerLowest = Night,
    surfaceContainerLow = NightCard,
    surfaceContainer = NightCard,
    surfaceContainerHigh = Color(0xFF232A2E),
    surfaceContainerHighest = Color(0xFF2A3236),
    outline = Color(0xFF8B969E),
    outlineVariant = Color(0xFF3A444A),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

private val HomeMateShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

/** Lets colours outside the Material scheme follow the theme. */
val LocalDarkTheme = staticCompositionLocalOf { false }

@Composable
fun HomeMateTheme(dark: Boolean = false, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDarkTheme provides dark) {
        MaterialTheme(
            colorScheme = if (dark) HomeMateDarkColors else HomeMateColors,
            shapes = HomeMateShapes,
            content = content,
        )
    }
}
