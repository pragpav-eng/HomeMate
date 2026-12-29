package com.homemate.app.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

/** A background with a text or icon colour that is readable on it, for each theme. */
data class Tone(
    val lightContainer: Color,
    val lightContent: Color,
    val darkContainer: Color,
    val darkContent: Color,
) {
    val container: Color
        @Composable @ReadOnlyComposable
        get() = if (LocalDarkTheme.current) darkContainer else lightContainer

    val content: Color
        @Composable @ReadOnlyComposable
        get() = if (LocalDarkTheme.current) darkContent else lightContent
}

object Tones {
    val Teal = Tone(Color(0xFFD7F0F1), Color(0xFF17575B), Color(0xFF123F42), Color(0xFFA6E6E9))
    val Green = Tone(Color(0xFFDDF5E8), Color(0xFF146C43), Color(0xFF113D28), Color(0xFF9FE3BF))
    val Amber = Tone(Color(0xFFFFF0D9), Color(0xFF7A4A00), Color(0xFF473000), Color(0xFFFFD489))
    val Red = Tone(Color(0xFFFCE4E2), Color(0xFFB3261E), Color(0xFF551A16), Color(0xFFFFB4AB))
    val Blue = Tone(Color(0xFFE3EEFC), Color(0xFF1D4E89), Color(0xFF17324F), Color(0xFFB3D1FF))
    val Purple = Tone(Color(0xFFECE7F8), Color(0xFF4B3290), Color(0xFF302454), Color(0xFFD3C6FF))

    val all = listOf(Teal, Green, Amber, Red, Blue, Purple)
}
