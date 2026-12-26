/*
 * The icons on buttons and in menus. (Weather icons are drawn in WeatherIconPainter.kt.)
 *
 * Each one is the "d" text of an SVG path, 24 wide and 24 high. To add one, open an SVG icon in a text
 * editor and copy that text. These come from Google's Material Icons.
 */
package io.github.lionblaze55.aquilo.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Icons for buttons and menus. */
internal object AppIcons {
    val Add = icon("M19,13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z")
    val ArrowDown = icon("M7.41,8.59L12,13.17l4.59,-4.58L18,10l-6,6l-6,-6l1.41,-1.41z")
    val ArrowRight = icon("M8.59,16.59L13.17,12L8.59,7.41L10,6l6,6l-6,6l-1.41,-1.41z", mirrored = true)
    val ArrowUp = icon("M7.41,15.41L12,10.83l4.59,4.58L18,14l-6,-6l-6,6z")
    val Back = icon("M20,11H7.83l5.59,-5.59L12,4l-8,8l8,8l1.41,-1.41L7.83,13H20v-2z", mirrored = true)
    val Check = icon("M9,16.17L4.83,12l-1.42,1.41L9,19L21,7l-1.41,-1.41z")
    val Delete = icon("M6,19c0,1.1,0.9,2,2,2h8c1.1,0,2,-0.9,2,-2V7H6v12zM19,4h-3.5l-1,-1h-5l-1,1H5v2h14V4z")
    val Info = icon(
        "M12,2C6.48,2,2,6.48,2,12s4.48,10,10,10s10,-4.48,10,-10S17.52,2,12,2zM13,17h-2v-6h2v6zM13,9h-2L11,7h2v2z",
    )
    val List = icon(
        "M3,13h2v-2L3,11v2zM3,17h2v-2L3,15v2zM3,9h2L5,7L3,7v2zM7,13h14v-2L7,11v2zM7,17h14v-2L7,15v2zM7,7v2h14L21,7L7,7z",
        mirrored = true,
    )
    val Location = icon(
        "M12,2C8.13,2,5,5.13,5,9c0,5.25,7,13,7,13s7,-7.75,7,-13c0,-3.87,-3.13,-7,-7,-7zM12,11.5c-1.38,0,-2.5,-1.12,-2.5,-2.5" +
            "s1.12,-2.5,2.5,-2.5s2.5,1.12,2.5,2.5s-1.12,2.5,-2.5,2.5z",
    )
    val More = icon(
        "M12,8c1.1,0,2,-0.9,2,-2s-0.9,-2,-2,-2s-2,0.9,-2,2s0.9,2,2,2zM12,10c-1.1,0,-2,0.9,-2,2s0.9,2,2,2s2,-0.9,2,-2" +
            "s-0.9,-2,-2,-2zM12,16c-1.1,0,-2,0.9,-2,2s0.9,2,2,2s2,-0.9,2,-2s-0.9,-2,-2,-2z",
    )
    val Play = icon("M8,5v14l11,-7z")
    val Search = icon(
        "M15.5,14h-0.79l-0.28,-0.27C15.41,12.59,16,11.11,16,9.5C16,5.91,13.09,3,9.5,3S3,5.91,3,9.5S5.91,16,9.5,16" +
            "c1.61,0,3.09,-0.59,4.23,-1.57l0.27,0.28v0.79l5,4.99L20.49,19l-4.99,-5zM9.5,14C7.01,14,5,11.99,5,9.5S7.01,5,9.5,5" +
            "S14,7.01,14,9.5S11.99,14,9.5,14z",
    )
    val Settings = icon(
        "M19.14,12.94c0.04,-0.3,0.06,-0.61,0.06,-0.94c0,-0.32,-0.02,-0.64,-0.07,-0.94l2.03,-1.58" +
            "c0.18,-0.14,0.23,-0.41,0.12,-0.61l-1.92,-3.32c-0.12,-0.22,-0.37,-0.29,-0.59,-0.22l-2.39,0.96" +
            "c-0.5,-0.38,-1.03,-0.7,-1.62,-0.94L14.4,2.81c-0.04,-0.24,-0.24,-0.41,-0.48,-0.41h-3.84" +
            "c-0.24,0,-0.43,0.17,-0.47,0.41L9.25,5.35C8.66,5.59,8.12,5.92,7.63,6.29L5.24,5.33c-0.22,-0.08,-0.47,0,-0.59,0.22" +
            "L2.74,8.87C2.62,9.08,2.66,9.34,2.86,9.48l2.03,1.58C4.84,11.36,4.8,11.69,4.8,12s0.02,0.64,0.07,0.94l-2.03,1.58" +
            "c-0.18,0.14,-0.23,0.41,-0.12,0.61l1.92,3.32c0.12,0.22,0.37,0.29,0.59,0.22l2.39,-0.96c0.5,0.38,1.03,0.7,1.62,0.94" +
            "l0.36,2.54c0.05,0.24,0.24,0.41,0.48,0.41h3.84c0.24,0,0.44,-0.17,0.47,-0.41l0.36,-2.54" +
            "c0.59,-0.24,1.13,-0.56,1.62,-0.94l2.39,0.96c0.22,0.08,0.47,0,0.59,-0.22l1.92,-3.32" +
            "c0.12,-0.22,0.07,-0.47,-0.12,-0.61L19.14,12.94zM12,15.6c-1.98,0,-3.6,-1.62,-3.6,-3.6s1.62,-3.6,3.6,-3.6" +
            "s3.6,1.62,3.6,3.6S13.98,15.6,12,15.6z",
    )
    val Share = icon(
        "M18,16.08c-0.76,0,-1.44,0.3,-1.96,0.77L8.91,12.7c0.05,-0.23,0.09,-0.46,0.09,-0.7s-0.04,-0.47,-0.09,-0.7l7.05,-4.11" +
            "c0.54,0.5,1.25,0.81,2.04,0.81c1.66,0,3,-1.34,3,-3s-1.34,-3,-3,-3s-3,1.34,-3,3c0,0.24,0.04,0.47,0.09,0.7L8.04,9.81" +
            "C7.5,9.31,6.79,9,6,9c-1.66,0,-3,1.34,-3,3s1.34,3,3,3c0.79,0,1.5,-0.31,2.04,-0.81l7.12,4.16" +
            "c-0.05,0.21,-0.08,0.43,-0.08,0.65c0,1.61,1.31,2.92,2.92,2.92c1.61,0,2.92,-1.31,2.92,-2.92s-1.31,-2.92,-2.92,-2.92z",
    )
    val Warning = icon("M1,21h22L12,2L1,21zM13,18h-2v-2h2v2zM13,14h-2v-4h2v4z")

    /** Makes an icon from an SVG path. [mirrored] flips it for languages that read right to left. */
    private fun icon(path: String, mirrored: Boolean = false): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f, autoMirror = mirrored)
            .addPath(addPathNodes(path), fill = SolidColor(Color.Black)).build()
}
