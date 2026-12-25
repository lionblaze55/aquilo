/*
 * The grid of tiles on the main page, and the pieces a tile is made of.
 */
package io.github.lionblaze55.aquilo.ui.tiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.GlassCard
import io.github.lionblaze55.aquilo.ui.TextDim
import io.github.lionblaze55.aquilo.ui.TextFaint

/** All tiles in two columns. Tapping one calls [onOpen] with its page. */
@Composable
fun TileGrid(b: WeatherBundle, f: Fmt, onOpen: (TileKind) -> Unit = {}) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TileKind.entries.filter { it.info.inGrid }.chunked(2).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { kind ->
                    TileFrame(kind.info.gridTitle(b) ?: kind.title, Modifier.weight(1f), { onOpen(kind) }) {
                        with(kind.info) { GridTile(b, f) }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** A half-width tile with a title. */
@Composable
private fun TileFrame(title: String, modifier: Modifier, onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    // Grows with large font sizes instead of clipping; rows give both tiles the same height.
    GlassCard(modifier.heightIn(min = 180.dp).fillMaxHeight(), onClick = onClick, padding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = TextDim, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            // A small chevron says the tile opens a page of its own.
            Text("›", color = TextFaint, fontSize = 18.sp)
        }
        Spacer(Modifier.height(6.dp))
        content()
    }
}

/** The large value in a tile, with an optional unit. */
@Composable
internal fun BigValue(text: String, unit: String? = null) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(text, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Normal, lineHeight = 36.sp)
        if (unit != null) Text(unit, color = Color.White, fontSize = 16.sp, modifier = Modifier.padding(start = 4.dp, bottom = 5.dp))
    }
}

/** The explanation at the bottom of a tile. */
@Composable
internal fun ColumnScope.Footnote(text: String) {
    Spacer(Modifier.weight(1f))
    Text(text, color = TextDim, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
}
