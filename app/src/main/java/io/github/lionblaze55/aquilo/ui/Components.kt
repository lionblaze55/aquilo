/*
 * Shared building blocks: frosted GlassCard (the blurred sky behind it is drawn in its own small
 * layer), weather icon bitmaps (IconCache), card titles and the native-looking list screens.
 */
package io.github.lionblaze55.aquilo.ui

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.lionblaze55.aquilo.data.IconKind
import io.github.lionblaze55.aquilo.data.Motion
import io.github.lionblaze55.aquilo.data.services.text

/** A weather icon, drawn once per kind and size and cached (see IconCache). */
@Composable
fun WeatherIcon(kind: IconKind, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        val img = IconCache.get(kind, s.toInt())
        drawImage(img, topLeft = Offset((size.width - img.width) / 2f, (size.height - img.height) / 2f))
    }
}

/** Weather icons rendered once per kind and size, so lists and charts just stamp a bitmap. */
object IconCache {
    private val cache = LruCache<Long, ImageBitmap>(96)
    /** The icon bitmap for a kind at [px] pixels square, from the cache or drawn now. */
    fun get(kind: IconKind, px: Int): ImageBitmap {
        val n = px.coerceAtLeast(1)
        val key = kind.ordinal.toLong() shl 32 or n.toLong()
        cache.get(key)?.let { return it }
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        WeatherIconPainter.draw(android.graphics.Canvas(bmp), n.toFloat(), kind)
        return bmp.asImageBitmap().also { cache.put(key, it) }
    }
}

/** Corner shape shared by all cards. */
val CardShape = RoundedCornerShape(26.dp)
/** Secondary text colour on the sky. */
val TextDim = Color.White.copy(alpha = 0.72f)
/** Tertiary text colour on the sky (labels, small print). */
val TextFaint = Color.White.copy(alpha = 0.62f)

/** Translucent card used on the weather screens. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val motion = LocalMotion.current
    val scale by animateFloatAsState(
        if (pressed && onClick != null && motion != Motion.OFF) 0.97f else 1f,
        tween(if (pressed) 90 else 260, easing = EaseOutSmooth), label = "press",
    )
    val glass = LocalGlass.current
    val fill = LocalCardFill.current.let { if (pressed && onClick != null) it.copy(alpha = it.alpha + 0.06f) else it }
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .fillMaxWidth()
            .clip(CardShape),
    ) {
        if (glass != null) FrostLayer(glass, Modifier.matchParentSize())
        Column(
            Modifier
                .fillMaxWidth()
                .background(fill)
                .then(if (onClick != null) Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick) else Modifier)
                .padding(padding),
            content = content,
        )
    }
}

/**
 * The blurred sky exactly behind a card. It sits in its own layer, so while the page scrolls only
 * this one image is redrawn, not the card's text and charts.
 */
@Composable
internal fun FrostLayer(glass: Glass, modifier: Modifier) {
    var pos by remember { mutableStateOf(Offset.Zero) }
    Spacer(
        modifier
            .onGloballyPositioned { pos = it.positionInRoot() }
            .graphicsLayer()
            .drawBehind {
                drawImage(
                    glass.image, IntOffset.Zero,
                    IntSize(glass.image.width, glass.image.height),
                    IntOffset(-pos.x.toInt(), -pos.y.toInt()), glass.size,
                    filterQuality = FilterQuality.Low,
                )
                drawRect(Color.White.copy(alpha = 0.06f), size = Size(size.width, 1.dp.toPx()))
            }
    )
}

/** The small title at the top of a card, with optional content on the right. */
@Composable
fun CardTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = TextDim, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        trailing()
    }
}

// ---------------------------------------------------------------------------------------
// List screens: large title in the top third that collapses into an app bar.
// ---------------------------------------------------------------------------------------

/** A settings-style screen: title bar with back button and a scrolling list. */
@Composable
fun ListScreen(
    title: String,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit = {},
    state: LazyListState = rememberLazyListState(),
    subtitle: String? = null,
    content: LazyListScope.() -> Unit,
) {
    val colors = LocalListColors.current
    val headerDp = (LocalConfiguration.current.screenHeightDp * 0.28f).dp
    val headerPx = with(LocalDensity.current) { headerDp.toPx() }
    val progress by remember {
        derivedStateOf {
            if (state.firstVisibleItemIndex > 0) 1f
            else (state.firstVisibleItemScrollOffset / (headerPx * 0.55f)).coerceIn(0f, 1f)
        }
    }
    Box(Modifier.fillMaxSize().background(colors.background)) {
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp + with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }),
        ) {
            item(key = "__header") {
                Box(Modifier.fillMaxWidth().statusBarsPadding().height(headerDp)) {
                    Column(
                        Modifier.align(Alignment.Center).graphicsLayer { alpha = 1f - progress },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(title, color = colors.text, fontSize = 34.sp, fontWeight = FontWeight.Normal)
                        if (subtitle != null) Text(subtitle, color = colors.subText, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            content()
        }
        Column(Modifier.fillMaxWidth().background(colors.background.copy(alpha = progress))) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = colors.text) }
                } else Spacer(Modifier.width(16.dp))
                Text(
                    title, color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).padding(start = 4.dp).graphicsLayer { alpha = progress },
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                actions()
            }
        }
    }
}

/** Section title above a [ListGroup]. */
@Composable
fun GroupHeader(text: String) {
    Text(
        text, color = LocalListColors.current.subText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 30.dp, top = 18.dp, bottom = 8.dp),
    )
}

/** A rounded group of list rows. */
@Composable
fun ListGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(CardShape).background(LocalListColors.current.card)
            .padding(vertical = 4.dp),
        content = content,
    )
}

/** Thin divider between rows in a [ListGroup]. */
@Composable
fun GroupDivider() = HorizontalDivider(Modifier.padding(horizontal = 20.dp), thickness = 0.6.dp, color = LocalListColors.current.divider)

/** A tappable list row: title, optional summary, and optional content on the right. */
@Composable
fun SettingRow(
    title: String,
    summary: String? = null,
    summaryAccent: Boolean = true,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val c = LocalListColors.current
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 15.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.text, fontSize = 17.sp)
            if (!summary.isNullOrBlank()) {
                Text(summary, color = if (summaryAccent) c.accent else c.subText, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
        trailing()
    }
}

/** A list row with a switch. */
@Composable
fun SwitchRow(title: String, summary: String? = null, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    SettingRow(title, summary, summaryAccent = false, enabled = enabled, onClick = { onChange(!checked) }) {
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked, onCheckedChange = if (enabled) onChange else null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = LocalListColors.current.accent, checkedThumbColor = Color.White,
                uncheckedBorderColor = Color.Transparent, uncheckedTrackColor = LocalListColors.current.subText.copy(alpha = 0.45f),
                uncheckedThumbColor = Color.White,
            ),
        )
    }
}

/** Single choice dialog. */
@Composable
fun <T> ChoiceDialog(title: String, options: List<Pair<T, String>>, selected: T, onDismiss: () -> Unit, onSelect: (T) -> Unit) {
    val c = LocalListColors.current
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(CardShape).background(c.card).padding(vertical = 20.dp)) {
            Text(title, color = c.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
            Spacer(Modifier.height(8.dp))
            Column(Modifier.fillMaxWidth().height((options.size.coerceAtMost(8) * 52).dp)
                .verticalScroll(rememberScrollState())) {
                options.forEach { (value, label) ->
                    Row(
                        Modifier.fillMaxWidth().height(52.dp).clickable { onSelect(value); onDismiss() }.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = value == selected, onClick = { onSelect(value); onDismiss() },
                            colors = RadioButtonDefaults.colors(selectedColor = c.accent))
                        Text(label, color = c.text, fontSize = 16.sp)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center) {
                Text("Cancel", color = c.accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onDismiss).padding(horizontal = 28.dp, vertical = 10.dp))
            }
        }
    }
}

/** A small coloured dot (AQI and pollen levels). */
@Composable
fun Dot(color: Color, size: Int = 6) = Box(Modifier.size(size.dp).clip(RoundedCornerShape(50)).background(color))
