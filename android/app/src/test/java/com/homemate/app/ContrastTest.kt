package com.homemate.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.homemate.app.core.designsystem.HomeMateColors
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every text/background pair in the theme must meet WCAG AA (4.5:1). */
class ContrastTest {

    private fun ratio(a: Color, b: Color): Float {
        val (high, low) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (high + 0.05f) / (low + 0.05f)
    }

    @Test
    fun themeTextIsReadable() = with(HomeMateColors) {
        listOf(
            "primary" to (onPrimary to primary),
            "primaryContainer" to (onPrimaryContainer to primaryContainer),
            "secondary" to (onSecondary to secondary),
            "secondaryContainer" to (onSecondaryContainer to secondaryContainer),
            "tertiary" to (onTertiary to tertiary),
            "background" to (onBackground to background),
            "muted text" to (onSurfaceVariant to background),
            "primary as text" to (primary to background),
            "error" to (onError to error),
        ).forEach { (name, pair) ->
            val value = ratio(pair.first, pair.second)
            assertTrue("$name contrast is $value", value >= 4.5f)
        }
    }
}
