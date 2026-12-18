package io.github.a7exturcan.metroreborn.ui.theme

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.a7exturcan.metroreborn.R
import java.util.Locale

/** The phone's first language, read from the configuration so text follows a language change. */
@Composable
@ReadOnlyComposable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

/** Colours from the design files. Names say what a colour is used for, not what it looks like. */
object Mr {
    val Bg = Color(0xFF0B0B0C)
    val Surface = Color(0xFF1A1A1D)
    val TileOff = Color(0xFF26262A)
    val Line = Color(0xFF3A3A40)
    val Disabled = Color(0xFF5A5A60)
    val TextDim = Color(0xFF8E8E95)
    val TextSoft = Color(0xFFB5B5BA)
    val TextSecond = Color(0xFFD6D6DA)
    val TextDate = Color(0xFFEDEDF0)
    val Chip = Color(0xB80B0B0C)

    val Pink = Color(0xFFE3007D)
    val Cobalt = Color(0xFF1F4FE0)
    val Violet = Color(0xFF6A2BD9)
    val Emerald = Color(0xFF0A7A4F)
    val Orange = Color(0xFFC24A00)
    val Teal = Color(0xFF0A6E8A)
    val Lime = Color(0xFF9CFF5B)

    /** Grid: 8 dp gaps, 16 dp side margins, tiles between 72 and 104 dp. */
    val Gap = 8.dp
    val Margin = 16.dp
    val TileMin = 72.dp
    val TileMax = 104.dp
    val TileRadius = 4.dp
}

enum class Accent(val key: String, val label: String, val color: Color) {
    Pink("pink", "pink", Mr.Pink),
    Cobalt("cobalt", "cobalt", Mr.Cobalt),
    Violet("violet", "violet", Mr.Violet),
    Emerald("emerald", "emerald", Mr.Emerald);

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Pink
    }
}

val LocalAccent = staticCompositionLocalOf { Mr.Pink }

/** One variable font file covers every weight the designs use (200 to 700). */
val Inter = FontFamily(
    listOf(200, 300, 400, 500, 600, 700).map { w ->
        Font(
            R.font.inter,
            weight = FontWeight(w),
            variationSettings = FontVariation.Settings(FontVariation.weight(w)),
        )
    },
)

/** How a text size reacts to the system font size. */
enum class Scale {
    /** Tile text: grows with the system setting up to 1.3 times. */
    Tile,

    /** Lists, settings, sheets: follows the system setting. */
    Free,

    /** The date header and big numbers keep their size. */
    Fixed,
}

@Composable
fun mrSize(px: Float, scale: Scale): TextUnit {
    val d = LocalDensity.current
    // Sizes in the designs are CSS pixels, which are dp. dp.toSp() gives the sp value that
    // renders at exactly that many dp, so the system font scale is applied only where wanted.
    return when (scale) {
        Scale.Tile -> with(d) { (px * d.fontScale.coerceIn(1f, 1.3f)).dp.toSp() }
        Scale.Free -> px.sp
        Scale.Fixed -> with(d) { px.dp.toSp() }
    }
}

/** No text smaller than 12 px, whatever a layout asks for. */
private const val MinText = 12f

@Composable
fun mrStyle(
    size: Float,
    weight: Int = 400,
    color: Color = Color.White,
    tracking: Float = 0f,
    lineHeight: Float? = null,
    scale: Scale = Scale.Tile,
    shadow: Shadow? = null,
    align: TextAlign = TextAlign.Start,
): TextStyle {
    val s = size.coerceAtLeast(MinText)
    return TextStyle(
        color = color,
        fontFamily = Inter,
        fontWeight = FontWeight(weight),
        fontSize = mrSize(s, scale),
        letterSpacing = if (tracking == 0f) TextUnit.Unspecified else (tracking / s).em,
        lineHeight = (lineHeight ?: 1.25f).em,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        shadow = shadow,
        textAlign = align,
    )
}

@Composable
fun MrText(
    text: String,
    size: Float,
    modifier: Modifier = Modifier,
    weight: Int = 400,
    color: Color = Color.White,
    tracking: Float = 0f,
    lineHeight: Float? = null,
    scale: Scale = Scale.Tile,
    maxLines: Int = 1,
    shadow: Shadow? = null,
    align: TextAlign = TextAlign.Start,
    softWrap: Boolean = maxLines > 1,
    overflow: TextOverflow = TextOverflow.Ellipsis,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = mrStyle(size, weight, color, tracking, lineHeight, scale, shadow, align),
        maxLines = maxLines,
        softWrap = softWrap,
        overflow = overflow,
    )
}

/** The soft shadow that keeps the date header readable on every background. */
val HeaderShadow = Shadow(color = Color.Black.copy(alpha = 0.55f), offset = Offset(0f, 2f), blurRadius = 14f)

/** WCAG contrast ratio between two opaque colours. */
fun contrast(a: Color, b: Color): Float {
    val la = a.luminance() + 0.05f
    val lb = b.luminance() + 0.05f
    return if (la > lb) la / lb else lb / la
}

/** Darkens a colour until white text on it passes 4.5:1. */
fun Color.darkenedForWhiteText(): Color {
    var c = this
    var i = 0
    while (contrast(Color.White, c) < 4.5f && i < 40) {
        c = Color(c.red * 0.94f, c.green * 0.94f, c.blue * 0.94f, 1f)
        i++
    }
    return c
}

fun Dp.coerce(min: Dp, max: Dp): Dp = if (this < min) min else if (this > max) max else this
