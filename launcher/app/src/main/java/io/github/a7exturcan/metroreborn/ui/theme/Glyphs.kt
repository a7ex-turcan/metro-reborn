package io.github.a7exturcan.metroreborn.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Line icons from the design files, as SVG path data on a 24 × 24 grid. */
object Glyphs {
    const val Music = "M9 18V5l11-2v13M9 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0zM20 16a3 3 0 1 1-6 0 3 3 0 0 1 6 0z"
    const val Chat = "M4 5h16v11H9l-5 4z"
    const val Maps = "M9 4 3 6v14l6-2 6 2 6-2V4l-6 2zM9 4v14M15 6v14"
    const val Mail = "M3 5h18v14H3zM3 6l9 7 9-7"
    const val Camera = "M4 8h4l2-3h4l2 3h4v11H4zM15.5 13a3.5 3.5 0 1 1-7 0 3.5 3.5 0 0 1 7 0z"
    const val Calendar = "M4 5h16v15H4zM4 10h16M9 3v4M15 3v4"
    const val Settings = "M15.5 12a3.5 3.5 0 1 1-7 0 3.5 3.5 0 0 1 7 0zM12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.1 2.1M16.3 16.3l2.1 2.1M5.6 18.4l2.1-2.1M16.3 7.7l2.1-2.1"
    const val Weather = "M7 16a4 4 0 0 1 .5-8A5.5 5.5 0 0 1 18 9a3.5 3.5 0 0 1-1 7z"
    const val Photos = "M3 5h18v14H3zM3 16l5-5 4 4 3-3 6 6M17 9h.01"
    const val Phone = "M5 4h4l2 5-2.5 1.5a11 11 0 0 0 5 5L15 13l5 2v4a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2"
    const val Torch = "M8 3h8v5l-2 3v10h-4V11L8 8zM8 8h8"
    const val Silent = "M6 16V11a6 6 0 0 1 12 0v5l2 2H4zM10 21h4M4 4l16 16"
    const val Wifi = "M2 9a15 15 0 0 1 20 0M5 12.5a10 10 0 0 1 14 0M8.5 16a5 5 0 0 1 7 0M12 19.5h.01"
    const val Rotate = "M20 11a8 8 0 0 0-14.5-4.5L4 8M4 4v4h4M4 13a8 8 0 0 0 14.5 4.5L20 16M20 20v-4h-4"
    const val Sun = "M16 12a4 4 0 1 1-8 0 4 4 0 0 1 8 0zM12 2v3M12 19v3M2 12h3M19 12h3M4.9 4.9l2.1 2.1M17 17l2.1 2.1M4.9 19.1 7 17M17 7l2.1-2.1"
    const val Moon = "M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z"
    const val Cloud = "M7 18a4.5 4.5 0 0 1 .5-9A6 6 0 0 1 19 10a4 4 0 0 1-1 8z"
    const val Rain = "M7 15a4.5 4.5 0 0 1 .5-9A6 6 0 0 1 19 7a4 4 0 0 1-1 8zM8 18l-1 3M12 18l-1 3M16 18l-1 3"
    const val Snow = "M12 2v20M3.3 7l17.4 10M3.3 17l17.4-10M9 3.5l3 2 3-2M9 20.5l3-2 3 2M3 10.5l3.4-.4L5 7M21 10.5l-3.4-.4L19 7M3 13.5l3.4.4L5 17M21 13.5l-3.4.4L19 17"
    const val Fog = "M4 8h16M3 12h18M5 16h14M8 20h8"
    const val Storm = "M7 15a4.5 4.5 0 0 1 .5-9A6 6 0 0 1 19 7a4 4 0 0 1-1 8zM13 13l-3 5h4l-3 5"
    const val Search = "M11 18a7 7 0 1 1 0-14 7 7 0 0 1 0 14zM16 16l5 5"
    const val Globe = "M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0zM3 12h18M12 3c3 3 3 15 0 18M12 3c-3 3-3 15 0 18"
    const val Contacts = "M6 3h12v18H6zM15 10a3 3 0 1 1-6 0 3 3 0 0 1 6 0zM8.5 17a4 4 0 0 1 7 0"
    const val People = "M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM2 21a7 7 0 0 1 14 0M17 11a3 3 0 1 0 0-6M22 21a6 6 0 0 0-4-5.6"
    const val Person = "M16 8a4 4 0 1 1-8 0 4 4 0 0 1 8 0zM4 21a8 8 0 0 1 16 0"
    const val Stage = "M3 4h18v16H3zM3 16l5-5 4 4 3-3 6 6"
    const val AllApps = "M4 6h3M10 6h10M4 12h3M10 12h10M4 18h3M10 18h10"
    const val Video = "M3 7h12v10H3zM15 11l6-4v10l-6-4"
    const val Directions = "M3 11l18-8-8 18-2-8z"
    const val ChevronLeft = "M15 5l-7 7 7 7"
    const val ChevronRight = "M9 5l7 7-7 7"
    const val Check = "M5 12l5 5 9-10"
    const val Close = "M6 6l12 12M18 6 6 18"
    const val Resize = "M14 4h6v6M20 4l-7 7M10 20H4v-6M4 20l7-7"
    const val Pin = "M9 3h6l-1 6 3 3v2H7v-2l3-3zM12 14v7"
    const val Info = "M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0zM12 11v6M12 7.5h.01"
    const val Trash = "M5 7h14M9 7V4h6v3M7 7l1 14h8l1-14"
    const val Hide = "M3 3l18 18M10.6 6.2A9.6 9.6 0 0 1 12 6c5 0 9 6 9 6a15 15 0 0 1-2.6 3M6.3 7.7A15 15 0 0 0 3 12s4 6 9 6a9 9 0 0 0 3.5-.7M9.9 9.9a3 3 0 0 0 4.2 4.2"
    const val ArrowRight = "M4 12h16M14 6l6 6-6 6"
    const val ArrowLeft = "M20 12H4M10 6l-6 6 6 6"
    const val ArrowDown = "M12 4v16M6 14l6 6 6-6"
    const val CornerArrow = "M8 16l8-8M9 8h7v7"
    const val Image = "M3 5h18v14H3zM3 16l5-5 4 4 3-3 6 6"

    // Filled.
    const val Star = "m12 3 2.8 5.7 6.2.9-4.5 4.4 1 6.2L12 17.3 6.5 20.2l1-6.2L3 9.6l6.2-.9z"

    // Filled transport icons.
    const val Play = "M8 5v14l11-7z"
    const val Pause = "M7 5h3.5v14H7zM13.5 5H17v14h-3.5z"
    const val Previous = "M19 5v14l-10-7zM6 5h2.5v14H6z"
    const val Next = "M5 5v14l10-7zM15.5 5H18v14h-2.5z"
}

private val pathCache = HashMap<String, Path>()

private fun pathFor(d: String): Path = synchronized(pathCache) {
    pathCache.getOrPut(d) { PathParser().parsePathString(d).toPath() }
}

/** Draws one glyph. Stroked like the designs unless [filled]. */
@Composable
fun Glyph(
    d: String,
    size: Dp,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    stroke: Float = 1.5f,
    filled: Boolean = false,
) {
    val path = remember(d) { pathFor(d) }
    Canvas(modifier.size(size)) {
        val s = this.size.width / 24f
        scale(s, s, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            if (filled) drawPath(path, color) else drawPath(path, color, style = Stroke(width = stroke))
        }
    }
}

val GlyphSmall = 18.dp
