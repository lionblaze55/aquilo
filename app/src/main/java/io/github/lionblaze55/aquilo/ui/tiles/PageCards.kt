/*
 * Cards that several tile pages share.
 */
package io.github.lionblaze55.aquilo.ui.tiles

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.ui.CardTitle
import io.github.lionblaze55.aquilo.ui.Dot
import io.github.lionblaze55.aquilo.ui.GlassCard
import io.github.lionblaze55.aquilo.ui.TextDim
import java.util.Locale

/** One level in a [ScaleCard]. */
internal class Level(val color: Color, val name: String, val note: String)

/** A list of levels with a colour, a name and a line of advice. The [current] one is lit (-1 for none). */
@Composable
internal fun ScaleCard(title: String, levels: List<Level>, current: Int) {
    GlassCard {
        CardTitle(title)
        levels.forEachIndexed { i, level ->
            val on = i == current
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(if (on) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Dot(level.color, 10)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(level.name, color = Color.White, fontSize = 15.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                    Text(level.note, color = TextDim, fontSize = 13.sp)
                }
            }
        }
    }
}

/** Facts (a label and a value each) in two columns. */
@Composable
internal fun Facts(vararg facts: Pair<String, String>) {
    facts.toList().chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            row.forEach { (label, value) ->
                Column(Modifier.weight(1f)) {
                    Text(label, color = TextDim, fontSize = 13.sp)
                    Text(value, color = Color.White, fontSize = 17.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** "6.5 h" for a number of seconds. */
internal fun hoursText(sec: Double) = String.format(Locale.getDefault(), "%.1f h", sec / 3600)
