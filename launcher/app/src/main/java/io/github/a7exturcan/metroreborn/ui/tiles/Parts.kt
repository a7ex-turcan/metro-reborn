package io.github.a7exturcan.metroreborn.ui.tiles

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.a7exturcan.metroreborn.data.WallpaperMode
import io.github.a7exturcan.metroreborn.ui.theme.Glyph
import io.github.a7exturcan.metroreborn.ui.theme.Glyphs
import io.github.a7exturcan.metroreborn.ui.theme.Mr
import io.github.a7exturcan.metroreborn.ui.theme.MrText
import io.github.a7exturcan.metroreborn.ui.theme.contrast
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt

val TileShape = RoundedCornerShape(Mr.TileRadius)

/**
 * The wallpaper as the tiles need it: where it sits on screen right now, and what colour it
 * is under a given tile (for the glass contrast steps).
 */
@Immutable
class WallpaperModel(
    val mode: WallpaperMode,
    val glass: Boolean,
    val image: ImageBitmap?,
    /** A few dozen pixels wide: enough to tell how bright the wallpaper is under a tile. */
    private val tiny: ImageBitmap?,
    private val tinyPixels: IntArray?,
    val screen: Size,
    /** Left edge of the drawn wallpaper, in pixels, including the pan. Read in the draw phase. */
    val left: () -> Float,
) {
    val drawnHeight: Float get() = screen.height
    val drawnWidth: Float
        get() {
            val img = image ?: return screen.width
            return img.width.toFloat() / img.height * drawnHeight * zoom
        }

    /** Extra zoom so a narrow picture still has room to pan. */
    val zoom: Float
        get() {
            val img = image ?: return 1f
            val natural = img.width.toFloat() / img.height * screen.height
            val wanted = screen.width * 1.95f
            return if (natural >= wanted) 1f else (wanted / natural).coerceAtMost(2.2f)
        }

    fun draw(scope: DrawScope, at: Offset, alpha: Float = 1f) {
        val img = image ?: return
        val h = drawnHeight * zoom
        val top = at.y - (h - drawnHeight) / 2f
        scope.drawImage(
            img,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(img.width, img.height),
            dstOffset = IntOffset(at.x.roundToInt(), top.roundToInt()),
            dstSize = IntSize(drawnWidth.roundToInt(), h.roundToInt()),
            alpha = alpha,
            filterQuality = FilterQuality.Medium,
        )
    }

    /** Average wallpaper colour under [rect] (screen pixels), with the 32% darkening applied. */
    fun colourUnder(rect: Rect): Color? {
        val px = tinyPixels ?: return null
        val t = tiny ?: return null
        val l = left()
        val w = drawnWidth
        val h = drawnHeight * zoom
        val top = -(h - drawnHeight) / 2f
        val x0 = (((rect.left - l) / w) * t.width).toInt().coerceIn(0, t.width - 1)
        val x1 = (((rect.right - l) / w) * t.width).toInt().coerceIn(x0, t.width - 1)
        val y0 = (((rect.top - top) / h) * t.height).toInt().coerceIn(0, t.height - 1)
        val y1 = (((rect.bottom - top) / h) * t.height).toInt().coerceIn(y0, t.height - 1)
        var r = 0L
        var g = 0L
        var b = 0L
        var n = 0
        for (y in y0..y1) for (x in x0..x1) {
            val c = px[y * t.width + x]
            r += (c shr 16) and 0xFF
            g += (c shr 8) and 0xFF
            b += c and 0xFF
            n++
        }
        if (n == 0) return null
        val mean = Color((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
        return Color.Black.copy(alpha = 0.32f).compositeOver(mean)
    }
}

val LocalWallpaper = staticCompositionLocalOf<WallpaperModel?> { null }

/** Where this tile's top-left corner is on screen, in pixels. Read in the draw phase only. */
val LocalTileOrigin = compositionLocalOf<() -> Offset> { { Offset.Zero } }

/** Glass steps from the legibility rules: the first that gives white text 4.5:1 wins. */
private val GlassSteps = floatArrayOf(0.72f, 0.80f, 0.88f, 0.94f, 1f)

fun glassAlpha(tile: Color, under: Color?): Float {
    if (under == null) return GlassSteps[0]
    for (a in GlassSteps) {
        if (contrast(Color.White, tile.copy(alpha = a).compositeOver(under)) >= 4.5f) return a
    }
    return 1f
}

private val WashSteps = floatArrayOf(0.38f, 0.5f, 0.62f, 0.74f, 0.86f)

/** How dark the wash over a window tile must be for white text to read on the picture behind it. */
fun windowWash(under: Color?): Float {
    if (under == null) return WashSteps[0]
    for (a in WashSteps) {
        if (contrast(Color.White, Color.Black.copy(alpha = a).compositeOver(under)) >= 4.5f) return a
    }
    return WashSteps.last()
}

/**
 * The background every tile sits on: a solid colour, the colour as glass over the wallpaper,
 * or a window onto the wallpaper, depending on the look chosen in settings.
 */
@Composable
fun TileFrame(
    color: Color,
    modifier: Modifier = Modifier,
    /** Photo tiles stay solid in every mode. */
    solid: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val wp = LocalWallpaper.current
    val origin = LocalTileOrigin.current
    val mode = if (wp?.image == null || solid) WallpaperMode.None else wp.mode
    Box(
        modifier
            .clip(TileShape)
            .drawWithContent {
                when {
                    mode == WallpaperMode.Through && wp != null -> {
                        val o = origin()
                        drawRect(Color.Black)
                        wp.draw(this, Offset(wp.left() - o.x, -o.y))
                        drawRect(Color.Black.copy(alpha = windowWash(wp.colourUnder(Rect(o, size)))))
                    }

                    mode == WallpaperMode.Behind && wp != null && wp.glass -> {
                        val o = origin()
                        val a = glassAlpha(color, wp.colourUnder(Rect(o, size)))
                        drawRect(color.copy(alpha = a))
                    }

                    else -> drawRect(color)
                }
                drawContent()
            },
        content = content,
    )
}

/**
 * Whatever scrolls is cut at the bottom of the status bar with an 8 dp fade, so text never sits
 * on the clock. It is erased rather than painted over, so a wallpaper carries on underneath.
 * Goes before the scroll modifier. [moved] says whether the content has left its resting place;
 * until then nothing changes.
 */
fun Modifier.cutAtStatusBar(topInset: Dp, moved: () -> Boolean): Modifier = this
    .graphicsLayer { compositingStrategy = if (moved()) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
    .drawWithContent {
        drawContent()
        if (moved()) {
            val edge = topInset.toPx()
            val fade = 8.dp.toPx()
            drawRect(Color.Black, size = Size(size.width, edge), blendMode = BlendMode.DstOut)
            drawRect(
                Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = edge, endY = edge + fade),
                topLeft = Offset(0f, edge), size = Size(size.width, fade), blendMode = BlendMode.DstOut,
            )
        }
    }

/** Dims and shrinks whatever is pressed: the whole tile to 0.96, a circle to 0.92. */
fun Modifier.pressedLook(pressed: Boolean, scale: Float): Modifier = this
    .graphicsLayer {
        val s = if (pressed) scale else 1f
        scaleX = s
        scaleY = s
    }
    .drawWithContent {
        drawContent()
        if (pressed) dim()
    }

private fun ContentDrawScope.dim() = drawRect(Color.Black.copy(alpha = 0.2f))

/**
 * Rule 1: anything you can press sits in a circle. Outlined by default, filled when [fill] is set.
 * The touch target is never smaller than 44 dp even when the circle is.
 */
@Composable
fun CircleButton(
    glyph: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    glyphSize: Dp = 16.dp,
    fill: Color? = null,
    tint: Color = Color.White,
    filledGlyph: Boolean = false,
    stroke: Float = 2f,
    backdrop: Color? = null,
    enabled: Boolean = true,
    /** A small arrow on the corner: this opens a system panel. */
    opensPanel: Boolean = false,
    /** Diameter of the drawn circle when it is smaller than the touch target. */
    inner: Dp? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val drawn = inner ?: size
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        modifier
            .size(size)
            .graphicsLayer {
                val s = if (pressed) 0.92f else 1f
                scaleX = s
                scaleY = s
                alpha = if (pressed) 0.8f else 1f
            }
            .semantics {
                contentDescription = label
                role = Role.Button
            }
            .then(
                if (onLongClick != null) Modifier.combinedClickable(source, indication = null, enabled = enabled, onClick = onClick, onLongClick = onLongClick)
                else Modifier.clickable(source, indication = null, enabled = enabled, onClick = onClick),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(drawn)
                .then(
                    if (fill != null) Modifier.background(fill, CircleShape)
                    else Modifier
                        .then(if (backdrop != null) Modifier.background(backdrop, CircleShape) else Modifier)
                        .border(2.dp, Color.White, CircleShape),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Glyph(glyph, glyphSize, color = tint, stroke = stroke, filled = filledGlyph)
        }
        if (opensPanel) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding((size - drawn) / 2)
                    .size(14.dp)
                    .background(Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(Glyphs.CornerArrow, 10.dp, color = Mr.Bg, stroke = 3f)
            }
        }
    }
}

/** Rule 2: text over a photo sits on a dark label. */
@Composable
fun Chip(text: String, modifier: Modifier = Modifier) {
    Box(modifier.background(Mr.Chip).padding(horizontal = 8.dp, vertical = 4.dp)) {
        MrText(text, 12f)
    }
}

/** The time now, moved on at each new minute while this is on screen. */
@Composable
fun rememberMinute(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(60_000 - System.currentTimeMillis() % 60_000)
            now = System.currentTimeMillis()
        }
    }
    return now
}

/** Counts above 99 read "99+". */
fun countText(n: Int): String = if (n > 99) "99+" else n.toString()
