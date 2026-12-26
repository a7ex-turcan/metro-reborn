package io.github.a7exturcan.metrocamera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Metro {
    val Bg = Color(0xFF000000)
    val Surface = Color(0xFF0B0B0C)
    val Card = Color(0xFF1A1A1D)
    val Line = Color(0xFF26262A)
    val Text = Color(0xFFFFFFFF)
    val TextSoft = Color(0xFFC8C8CC)
    val TextDim = Color(0xFF8E8E95)
    val RecordRed = Color(0xFFC42B1C)
    val Scrim = Color(0x73000000)

    val Accents = listOf(
        "magenta" to Color(0xFFE3007D),
        "cobalt" to Color(0xFF1F4FE0),
        "violet" to Color(0xFF6A2BD9),
        "emerald" to Color(0xFF0A7A4F),
    )

    @OptIn(ExperimentalTextApi::class)
    val Inter = FontFamily(
        Font(R.font.inter, FontWeight.ExtraLight, variationSettings = FontVariation.Settings(FontVariation.weight(200))),
        Font(R.font.inter, FontWeight.Light, variationSettings = FontVariation.Settings(FontVariation.weight(300))),
        Font(R.font.inter, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
        Font(R.font.inter, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
        Font(R.font.inter, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
    )
}

@Composable
fun MetroText(
    text: String,
    sizeSp: Float,
    modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Metro.Text,
    trackingSp: Float = 0f,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = 2,
) {
    BasicText(
        text = text,
        modifier = modifier,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(
            fontFamily = Metro.Inter,
            fontWeight = weight,
            fontSize = sizeSp.sp,
            letterSpacing = trackingSp.sp,
            color = color,
            textAlign = align,
        ),
    )
}

@Composable
fun MetroCircleButton(
    size: Dp = 40.dp,
    active: Boolean = false,
    accent: Color = Color(0xFFE3007D),
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: DrawScope.(Color) -> Unit,
) {
    val bg = if (active) accent else Metro.Scrim
    val strokeColor = if (active) accent else Color.White
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .border(2.dp, if (active) Color.White else strokeColor, CircleShape)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size * 0.45f)) {
            icon(Color.White)
        }
    }
}

fun DrawScope.drawFlashIcon(color: Color, slash: Boolean = false) {
    val w = size.width
    val h = size.height
    val sw = w * 0.11f
    val p = Path().apply {
        moveTo(w * 0.56f, h * 0.06f)
        lineTo(w * 0.16f, h * 0.58f)
        lineTo(w * 0.48f, h * 0.58f)
        lineTo(w * 0.42f, h * 0.94f)
        lineTo(w * 0.84f, h * 0.42f)
        lineTo(w * 0.52f, h * 0.42f)
        close()
    }
    drawPath(p, color, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    if (slash) {
        drawLine(color, Offset(w * 0.12f, h * 0.12f), Offset(w * 0.88f, h * 0.88f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

fun DrawScope.drawTimerIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.11f
    drawLine(color, Offset(w * 0.36f, h * 0.08f), Offset(w * 0.64f, h * 0.08f), strokeWidth = sw, cap = StrokeCap.Round)
    drawCircle(color, radius = w * 0.34f, center = Offset(w * 0.5f, h * 0.56f), style = Stroke(sw))
    drawLine(color, Offset(w * 0.5f, h * 0.36f), Offset(w * 0.5f, h * 0.56f), strokeWidth = sw, cap = StrokeCap.Round)
}

fun DrawScope.drawSwitchIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.11f
    drawLine(color, Offset(w * 0.15f, h * 0.36f), Offset(w * 0.80f, h * 0.36f), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.64f, h * 0.20f), Offset(w * 0.80f, h * 0.36f), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.85f, h * 0.64f), Offset(w * 0.20f, h * 0.64f), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.36f, h * 0.80f), Offset(w * 0.20f, h * 0.64f), strokeWidth = sw, cap = StrokeCap.Round)
}

fun DrawScope.drawSettingsIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.11f
    val c = Offset(w * 0.5f, h * 0.5f)
    drawCircle(color, radius = w * 0.20f, center = c, style = Stroke(sw))
    drawLine(color, Offset(w * 0.5f, h * 0.10f), Offset(w * 0.5f, h * 0.25f), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.5f, h * 0.75f), Offset(w * 0.5f, h * 0.90f), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.10f, h * 0.5f), Offset(w * 0.25f, h * 0.5f), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.75f, h * 0.5f), Offset(w * 0.90f, h * 0.5f), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.22f, h * 0.22f), Offset(w * 0.32f, h * 0.32f), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.68f, h * 0.68f), Offset(w * 0.78f, h * 0.78f), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.78f, h * 0.22f), Offset(w * 0.68f, h * 0.32f), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.32f, h * 0.68f), Offset(w * 0.22f, h * 0.78f), strokeWidth = sw, cap = StrokeCap.Round)
}

fun DrawScope.drawVideoIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.10f
    drawRect(color, topLeft = Offset(w * 0.08f, h * 0.26f), size = Size(w * 0.54f, h * 0.48f), style = Stroke(sw, join = StrokeJoin.Round))
    val p = Path().apply {
        moveTo(w * 0.64f, h * 0.42f)
        lineTo(w * 0.92f, h * 0.26f)
        lineTo(w * 0.92f, h * 0.74f)
        lineTo(w * 0.64f, h * 0.58f)
        close()
    }
    drawPath(p, color, style = Stroke(sw, join = StrokeJoin.Round))
}

fun DrawScope.drawPauseIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.12f
    drawLine(color, Offset(w * 0.32f, h * 0.18f), Offset(w * 0.32f, h * 0.82f), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.68f, h * 0.18f), Offset(w * 0.68f, h * 0.82f), strokeWidth = sw, cap = StrokeCap.Round)
}

fun DrawScope.drawShareIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.10f
    drawLine(color, Offset(w * 0.5f, h * 0.12f), Offset(w * 0.5f, h * 0.64f), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.28f, h * 0.34f), Offset(w * 0.5f, h * 0.12f), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.72f, h * 0.34f), Offset(w * 0.5f, h * 0.12f), strokeWidth = sw, cap = StrokeCap.Round)
    val p = Path().apply {
        moveTo(w * 0.18f, h * 0.54f)
        lineTo(w * 0.18f, h * 0.88f)
        lineTo(w * 0.82f, h * 0.88f)
        lineTo(w * 0.82f, h * 0.54f)
    }
    drawPath(p, color, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

fun DrawScope.drawEditIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.10f
    val p = Path().apply {
        moveTo(w * 0.16f, h * 0.84f)
        lineTo(w * 0.34f, h * 0.84f)
        lineTo(w * 0.84f, h * 0.34f)
        lineTo(w * 0.66f, h * 0.16f)
        lineTo(w * 0.16f, h * 0.66f)
        close()
    }
    drawPath(p, color, style = Stroke(sw, join = StrokeJoin.Round))
}

fun DrawScope.drawInfoIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.10f
    drawCircle(color, radius = w * 0.40f, center = Offset(w * 0.5f, h * 0.5f), style = Stroke(sw))
    drawLine(color, Offset(w * 0.5f, h * 0.46f), Offset(w * 0.5f, h * 0.72f), strokeWidth = sw, cap = StrokeCap.Round)
    drawCircle(color, radius = sw * 0.6f, center = Offset(w * 0.5f, h * 0.30f))
}

fun DrawScope.drawDeleteIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.10f
    drawLine(color, Offset(w * 0.14f, h * 0.28f), Offset(w * 0.86f, h * 0.28f), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.36f, h * 0.14f), Offset(w * 0.64f, h * 0.14f), strokeWidth = sw, cap = StrokeCap.Round)
    val p = Path().apply {
        moveTo(w * 0.24f, h * 0.28f)
        lineTo(w * 0.30f, h * 0.86f)
        lineTo(w * 0.70f, h * 0.86f)
        lineTo(w * 0.76f, h * 0.28f)
    }
    drawPath(p, color, style = Stroke(sw, join = StrokeJoin.Round))
    drawLine(color, Offset(w * 0.42f, h * 0.44f), Offset(w * 0.42f, h * 0.72f), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.58f, h * 0.44f), Offset(w * 0.58f, h * 0.72f), strokeWidth = sw, cap = StrokeCap.Round)
}

fun DrawScope.drawSunIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.10f
    drawCircle(color, radius = w * 0.20f, center = Offset(w * 0.5f, h * 0.5f), style = Stroke(sw))
    drawLine(color, Offset(w * 0.5f, h * 0.08f), Offset(w * 0.5f, h * 0.20f), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.5f, h * 0.80f), Offset(w * 0.5f, h * 0.92f), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.08f, h * 0.5f), Offset(w * 0.20f, h * 0.5f), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.80f, h * 0.5f), Offset(w * 0.92f, h * 0.5f), strokeWidth = sw, cap = StrokeCap.Round)
}
