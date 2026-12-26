package io.github.a7exturcan.metroiris

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.unit.sp

object IrisMetro {
    val Bg = Color(0xFF0B0B0C)
    val Card = Color(0xFF1A1A1D)
    val Line = Color(0xFF26262A)
    val Text = Color(0xFFFFFFFF)
    val TextSoft = Color(0xFFE4E4E8)
    val TextMuted = Color(0xFFB5B5BA)
    val TextDim = Color(0xFF8E8E95)
    var Accent by mutableStateOf(Color(0xFFE3007D))

    fun syncAccent(context: Context) {
        val raw = runCatching {
            Settings.Secure.getString(context.contentResolver, "metro_accent_color")
        }.getOrNull()?.trim()
        if (!raw.isNullOrEmpty()) {
            runCatching { Accent = Color(android.graphics.Color.parseColor(raw)) }
        }
    }
    val IrRed = Color(0xFFFF3B30)
    val ErrorSoft = Color(0xFFFFB4A9)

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
fun IrisText(
    text: String,
    sizeSp: Float,
    modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Normal,
    color: Color = IrisMetro.Text,
    trackingSp: Float = 0f,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = 3,
) {
    BasicText(
        text = text,
        modifier = modifier,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(
            fontFamily = IrisMetro.Inter,
            fontWeight = weight,
            fontSize = sizeSp.sp,
            letterSpacing = trackingSp.sp,
            color = color,
            textAlign = align,
        ),
    )
}

fun DrawScope.drawEyeIcon(color: Color, strokePx: Float = size.width * 0.055f) {
    val w = size.width
    val h = size.height
    val p = Path().apply {
        moveTo(w * 0.08f, h * 0.50f)
        cubicTo(w * 0.24f, h * 0.20f, w * 0.76f, h * 0.20f, w * 0.92f, h * 0.50f)
        cubicTo(w * 0.76f, h * 0.80f, w * 0.24f, h * 0.80f, w * 0.08f, h * 0.50f)
        close()
    }
    drawPath(p, color, style = Stroke(strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawCircle(color, radius = w * 0.14f, center = Offset(w * 0.50f, h * 0.50f), style = Stroke(strokePx))
}

fun DrawScope.drawRulerIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.10f
    val p = Path().apply {
        moveTo(w * 0.14f, h * 0.72f)
        lineTo(w * 0.72f, h * 0.14f)
        lineTo(w * 0.86f, h * 0.28f)
        lineTo(w * 0.28f, h * 0.86f)
        close()
    }
    drawPath(p, color, style = Stroke(sw, join = StrokeJoin.Round))
    drawLine(color, Offset(w * 0.30f, h * 0.56f), Offset(w * 0.38f, h * 0.64f), sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.44f, h * 0.42f), Offset(w * 0.52f, h * 0.50f), sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.58f, h * 0.28f), Offset(w * 0.66f, h * 0.36f), sw, cap = StrokeCap.Round)
}

fun DrawScope.drawGlassesIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.10f
    drawCircle(color, w * 0.16f, Offset(w * 0.26f, h * 0.56f), style = Stroke(sw))
    drawCircle(color, w * 0.16f, Offset(w * 0.74f, h * 0.56f), style = Stroke(sw))
    drawLine(color, Offset(w * 0.42f, h * 0.56f), Offset(w * 0.58f, h * 0.56f), sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.10f, h * 0.56f), Offset(w * 0.20f, h * 0.28f), sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.90f, h * 0.56f), Offset(w * 0.80f, h * 0.28f), sw, cap = StrokeCap.Round)
}

fun DrawScope.drawMoonIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.10f
    drawArc(
        color = color,
        startAngle = 35f,
        sweepAngle = 250f,
        useCenter = false,
        topLeft = Offset(w * 0.16f, h * 0.16f),
        size = Size(w * 0.68f, h * 0.68f),
        style = Stroke(sw, cap = StrokeCap.Round),
    )
    drawArc(
        color = color,
        startAngle = 60f,
        sweepAngle = 155f,
        useCenter = false,
        topLeft = Offset(w * 0.34f, h * 0.14f),
        size = Size(w * 0.52f, h * 0.52f),
        style = Stroke(sw, cap = StrokeCap.Round),
    )
}

fun DrawScope.drawLockIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.10f
    drawRect(color, Offset(w * 0.22f, h * 0.46f), Size(w * 0.56f, h * 0.42f), style = Stroke(sw, join = StrokeJoin.Round))
    drawArc(color, 180f, 180f, false, Offset(w * 0.32f, h * 0.18f), Size(w * 0.36f, h * 0.52f), style = Stroke(sw, cap = StrokeCap.Round))
}
