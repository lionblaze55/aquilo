/*
 * The app's colours, and how frosted cards look. The sky's colours are in ui/sky/SkyColors.kt.
 */
package io.github.lionblaze55.aquilo.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.IntSize

/** The app's accent blue: switches, sliders, selection marks. */
val AccentBlue = Color(0xFF3E91FF)

/** Colours for the light/dark list screens (locations, search, alerts). */
data class ListColors(
    val background: Color,
    val card: Color,
    val text: Color,
    val subText: Color,
    val divider: Color,
    val accent: Color,
)

/** Colours for the settings-style list screens, light or dark to match the system. */
val LocalListColors = staticCompositionLocalOf {
    ListColors(Color(0xFFF2F2F2), Color.White, Color(0xFF111111), Color(0xFF737373), Color(0x14000000), AccentBlue)
}

/** The app theme: Material colours with the accent blue, in light or dark to follow the system, and the matching list colours. */
@Composable
fun AquiloTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = if (dark) darkColorScheme(
        primary = AccentBlue, background = Color.Black, surface = Color(0xFF171717),
        surfaceContainerHigh = Color(0xFF252525), onSurface = Color(0xFFFAFAFA),
    ) else lightColorScheme(
        primary = AccentBlue, background = Color(0xFFF2F2F2), surface = Color.White,
        surfaceContainerHigh = Color.White, onSurface = Color(0xFF111111),
    )
    val list = if (dark) ListColors(Color.Black, Color(0xFF171717), Color(0xFFFAFAFA), Color(0xFF9A9A9A), Color(0x1FFFFFFF), Color(0xFF5DA4FF))
    else ListColors(Color(0xFFF2F2F2), Color.White, Color(0xFF111111), Color(0xFF6F6F6F), Color(0x14000000), AccentBlue)
    CompositionLocalProvider(LocalListColors provides list) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** Card fill that keeps white text readable: darkens bright skies, lightens dark ones. */
fun cardFillFor(sky: List<Color>): Color =
    if (sky.last().luminance() > 0.2f) Color.Black.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.12f)

/** The fill behind card content: a tint matched to the sky, or plain translucent white. */
val LocalCardFill = staticCompositionLocalOf { Color.White.copy(alpha = 0.13f) }

/** A blurred copy of the scene behind the page, and the window size it covers, for frosted cards. */
class Glass(val image: ImageBitmap, val size: IntSize)

/** The frosted-glass image cards draw behind themselves, or null for plain translucent cards. */
val LocalGlass = compositionLocalOf<Glass?> { null }

/** Tint laid over the frosted glass: a light frost, slightly darker on bright scenes for white text. */
fun glassTint(sky: List<Color>): Color =
    if (sky.last().luminance() > 0.2f) Color(0x24000000) else Color(0x1FFFFFFF)
