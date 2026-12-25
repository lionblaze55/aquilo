/*
 * A page over the sky: a back button and title, then a scrolling column of frosted cards. Used by
 * the tile pages and the day page.
 */
package io.github.lionblaze55.aquilo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Sky
import io.github.lionblaze55.aquilo.ui.sky.WeatherBackground
import io.github.lionblaze55.aquilo.ui.sky.skyGradient

/**
 * A page over [sky]. [dim] darkens the sky behind the cards (0..1) and [precipRate] is how hard it
 * rains or snows, in mm per hour.
 */
@Composable
internal fun SkyScreen(
    title: String, subtitle: String,
    sky: Sky, night: Boolean, precipRate: Double?, dim: Float, animated: Boolean,
    onBack: () -> Unit,
    content: LazyListScope.() -> Unit,
) {
    var blurredSky by remember { mutableStateOf<ImageBitmap?>(null) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val colors = remember(sky, night) { skyGradient(sky, night, golden = false) }
    Box(Modifier.fillMaxSize().onSizeChanged { size = it }) {
        WeatherBackground(sky, night = night, golden = false, animated = animated, dim = { dim }, precipRate = precipRate,
            onGlass = { blurredSky = it })
        FrostedCards(blurredSky?.takeIf { size.width > 0 }?.let { Glass(it, size) }, colors) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp,
                    bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Row(Modifier.statusBarsPadding().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                        Column {
                            Text(title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Medium)
                            Text(subtitle, color = TextDim, fontSize = 13.sp)
                        }
                    }
                }
                content()
            }
        }
    }
}

/** Makes cards inside [content] look like frosted glass over a sky with these [colors], or plain see-through ones without [glass]. */
@Composable
internal fun FrostedCards(glass: Glass?, colors: List<Color>, content: @Composable () -> Unit) = CompositionLocalProvider(
    LocalCardFill provides (if (glass != null) glassTint(colors) else cardFillFor(colors)),
    LocalGlass provides glass,
    content = content,
)
