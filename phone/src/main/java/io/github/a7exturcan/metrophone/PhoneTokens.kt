package io.github.a7exturcan.metrophone

import android.content.Context
import android.provider.Settings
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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

object PhoneMetro {
    val Bg = Color(0xFF0B0B0C)
    val Card = Color(0xFF1A1A1D)
    val TileOff = Color(0xFF26262A)
    val Line = Color(0xFF26262A)
    val Text = Color(0xFFFFFFFF)
    val TextSoft = Color(0xFFC8C8CC)
    val TextMuted = Color(0xFFB5B5BA)
    val TextDim = Color(0xFF5A5A60)
    var Accent by mutableStateOf(Color(0xFFE3007D))

    fun syncAccent(context: Context) {
        val raw = runCatching {
            Settings.Secure.getString(context.contentResolver, "metro_accent_color")
        }.getOrNull()?.trim()
        if (!raw.isNullOrEmpty()) {
            runCatching { Accent = Color(android.graphics.Color.parseColor(raw)) }
        }
    }
    val AnswerGreen = Color(0xFF0A7A4F)
    val DeclineRed = Color(0xFFC42B1C)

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
fun PhoneText(
    text: String,
    sizeSp: Float,
    modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Normal,
    color: Color = PhoneMetro.Text,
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
            fontFamily = PhoneMetro.Inter,
            fontWeight = weight,
            fontSize = sizeSp.sp,
            letterSpacing = trackingSp.sp,
            color = color,
            textAlign = align,
        ),
    )
}

@Composable
fun PhoneCircleButton(
    size: Dp,
    fill: Color?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: DrawScope.(Color) -> Unit,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .then(
                if (fill != null) Modifier.background(fill)
                else Modifier.border(2.dp, Color.White, CircleShape),
            )
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size * 0.42f)) { icon(Color.White) }
    }
}

fun DrawScope.drawHandsetIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.10f
    val p = Path().apply {
        moveTo(w * 0.22f, h * 0.16f)
        lineTo(w * 0.38f, h * 0.16f)
        lineTo(w * 0.46f, h * 0.36f)
        lineTo(w * 0.36f, h * 0.42f)
        cubicTo(w * 0.42f, h * 0.56f, w * 0.50f, h * 0.62f, w * 0.60f, h * 0.64f)
        lineTo(w * 0.66f, h * 0.54f)
        lineTo(w * 0.86f, h * 0.62f)
        lineTo(w * 0.86f, h * 0.78f)
        cubicTo(w * 0.86f, h * 0.84f, w * 0.80f, h * 0.88f, w * 0.74f, h * 0.88f)
        cubicTo(w * 0.36f, h * 0.84f, w * 0.14f, h * 0.58f, w * 0.14f, h * 0.26f)
        cubicTo(w * 0.14f, h * 0.20f, w * 0.18f, h * 0.16f, w * 0.22f, h * 0.16f)
        close()
    }
    drawPath(p, color, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

fun DrawScope.drawHangupIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.10f
    val p = Path().apply {
        moveTo(w * 0.10f, h * 0.58f)
        cubicTo(w * 0.32f, h * 0.34f, w * 0.68f, h * 0.34f, w * 0.90f, h * 0.58f)
        lineTo(w * 0.80f, h * 0.70f)
        lineTo(w * 0.64f, h * 0.62f)
        lineTo(w * 0.64f, h * 0.50f)
        cubicTo(w * 0.56f, h * 0.48f, w * 0.44f, h * 0.48f, w * 0.36f, h * 0.50f)
        lineTo(w * 0.36f, h * 0.62f)
        lineTo(w * 0.20f, h * 0.70f)
        close()
    }
    drawPath(p, color, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

fun DrawScope.drawMessageIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.10f
    val p = Path().apply {
        moveTo(w * 0.14f, h * 0.20f)
        lineTo(w * 0.86f, h * 0.20f)
        lineTo(w * 0.86f, h * 0.68f)
        lineTo(w * 0.40f, h * 0.68f)
        lineTo(w * 0.14f, h * 0.86f)
        close()
    }
    drawPath(p, color, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

fun DrawScope.drawMuteIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.10f
    drawRoundRect(color, Offset(w * 0.38f, h * 0.12f), Size(w * 0.24f, h * 0.46f), style = Stroke(sw))
    drawArc(color, 0f, 180f, false, Offset(w * 0.22f, h * 0.26f), Size(w * 0.56f, h * 0.44f), style = Stroke(sw, cap = StrokeCap.Round))
    drawLine(color, Offset(w * 0.50f, h * 0.70f), Offset(w * 0.50f, h * 0.88f), sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.14f, h * 0.14f), Offset(w * 0.86f, h * 0.86f), sw, cap = StrokeCap.Round)
}

fun DrawScope.drawSpeakerIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.10f
    val p = Path().apply {
        moveTo(w * 0.14f, h * 0.36f)
        lineTo(w * 0.34f, h * 0.36f)
        lineTo(w * 0.56f, h * 0.18f)
        lineTo(w * 0.56f, h * 0.82f)
        lineTo(w * 0.34f, h * 0.64f)
        lineTo(w * 0.14f, h * 0.64f)
        close()
    }
    drawPath(p, color, style = Stroke(sw, join = StrokeJoin.Round))
    drawArc(color, -45f, 90f, false, Offset(w * 0.54f, h * 0.32f), Size(w * 0.22f, h * 0.36f), style = Stroke(sw, cap = StrokeCap.Round))
    drawArc(color, -45f, 90f, false, Offset(w * 0.62f, h * 0.20f), Size(w * 0.30f, h * 0.60f), style = Stroke(sw, cap = StrokeCap.Round))
}

fun DrawScope.drawKeypadIcon(color: Color) {
    val w = size.width
    val h = size.height
    val r = w * 0.08f
    for (row in 0..2) {
        for (col in 0..2) {
            drawCircle(color, r, Offset(w * (0.24f + col * 0.26f), h * (0.22f + row * 0.28f)))
        }
    }
}

fun DrawScope.drawPlusIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.11f
    drawLine(color, Offset(w * 0.5f, h * 0.16f), Offset(w * 0.5f, h * 0.84f), sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.16f, h * 0.5f), Offset(w * 0.84f, h * 0.5f), sw, cap = StrokeCap.Round)
}

fun DrawScope.drawHoldIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.11f
    drawLine(color, Offset(w * 0.34f, h * 0.18f), Offset(w * 0.34f, h * 0.82f), sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.66f, h * 0.18f), Offset(w * 0.66f, h * 0.82f), sw, cap = StrokeCap.Round)
}

fun DrawScope.drawBluetoothIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.10f
    val p = Path().apply {
        moveTo(w * 0.28f, h * 0.28f)
        lineTo(w * 0.72f, h * 0.70f)
        lineTo(w * 0.50f, h * 0.88f)
        lineTo(w * 0.50f, h * 0.12f)
        lineTo(w * 0.72f, h * 0.30f)
        lineTo(w * 0.28f, h * 0.72f)
    }
    drawPath(p, color, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

fun DrawScope.drawBackspaceIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.10f
    drawLine(color, Offset(w * 0.68f, h * 0.22f), Offset(w * 0.32f, h * 0.50f), sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.32f, h * 0.50f), Offset(w * 0.68f, h * 0.78f), sw, cap = StrokeCap.Round)
}
