/*
 * The card that opens the radar map.
 */
package io.github.lionblaze55.aquilo.ui.cards

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.ui.GlassCard
import io.github.lionblaze55.aquilo.ui.TextDim

/** The small radar preview card that opens the radar map. */
@Composable
fun RadarCard(onClick: () -> Unit) {
    GlassCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF16263C))) {
                val c = Offset(size.width / 2, size.height / 2)
                for (r in 1..3) drawCircle(Color.White.copy(alpha = 0.18f), size.width * 0.16f * r, c, style = Stroke(1.dp.toPx()))
                drawCircle(Color(0xFF52D273).copy(alpha = 0.75f), size.width * 0.2f, Offset(size.width * 0.38f, size.height * 0.4f))
                drawCircle(Color(0xFFF5D04B).copy(alpha = 0.8f), size.width * 0.1f, Offset(size.width * 0.42f, size.height * 0.42f))
                drawCircle(Color(0xFF3D8BFF).copy(alpha = 0.7f), size.width * 0.14f, Offset(size.width * 0.66f, size.height * 0.64f))
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text("Radar & satellite map", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text("Live precipitation radar and satellite imagery", color = TextDim, fontSize = 13.sp)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextDim)
        }
    }
}
