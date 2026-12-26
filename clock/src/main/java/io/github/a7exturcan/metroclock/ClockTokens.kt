package io.github.a7exturcan.metroclock

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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

object ClockMetro {
    val Bg = Color(0xFF0B0B0C)
    val Line = Color(0xFF26262A)
    val BorderDim = Color(0xFF3A3A40)
    val Text = Color(0xFFFFFFFF)
    val TextSoft = Color(0xFFC8C8CC)
    val TextMuted = Color(0xFFA0A0A6)
    val TextDim = Color(0xFF5A5A60)
    val SlowDelta = Color(0xFFFF8A80)
    var DefaultAccent by mutableStateOf(Color(0xFFE3007D))

    fun syncAccent(context: Context) {
        val raw = runCatching {
            Settings.Secure.getString(context.contentResolver, "metro_accent_color")
        }.getOrNull()?.trim()
        if (!raw.isNullOrEmpty()) {
            runCatching { DefaultAccent = Color(android.graphics.Color.parseColor(raw)) }
        }
    }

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
fun ClockText(
    text: String,
    sizeSp: Float,
    modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Normal,
    color: Color = ClockMetro.Text,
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
            fontFamily = ClockMetro.Inter,
            fontWeight = weight,
            fontSize = sizeSp.sp,
            letterSpacing = trackingSp.sp,
            color = color,
            textAlign = align,
        ),
    )
}

@Composable
fun MetroSquareSwitch(
    checked: Boolean,
    accent: Color,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .width(48.dp)
            .height(24.dp)
            .border(2.dp, if (checked) accent else Color.White)
            .background(if (checked) accent else Color.Transparent)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onToggle)
            .padding(horizontal = 3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(14.dp).background(Color.White))
    }
}

@Composable
fun ClockCircleButton(
    size: Dp,
    filled: Boolean,
    accent: Color,
    onClick: () -> Unit,
    icon: DrawScope.(Color) -> Unit,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (filled) accent else Color(0x40000000))
            .then(if (!filled) Modifier.border(2.dp, Color.White, CircleShape) else Modifier)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size * 0.42f)) {
            icon(Color.White)
        }
    }
}

fun DrawScope.drawPlusIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.11f
    drawLine(color, Offset(w * 0.5f, h * 0.14f), Offset(w * 0.5f, h * 0.86f), sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.14f, h * 0.5f), Offset(w * 0.86f, h * 0.5f), sw, cap = StrokeCap.Round)
}

fun DrawScope.drawPauseIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.11f
    drawLine(color, Offset(w * 0.30f, h * 0.16f), Offset(w * 0.30f, h * 0.84f), sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.70f, h * 0.16f), Offset(w * 0.70f, h * 0.84f), sw, cap = StrokeCap.Round)
}

fun DrawScope.drawPlayIcon(color: Color) {
    val w = size.width
    val h = size.height
    val p = Path().apply {
        moveTo(w * 0.24f, h * 0.14f)
        lineTo(w * 0.84f, h * 0.50f)
        lineTo(w * 0.24f, h * 0.86f)
        close()
    }
    drawPath(p, color)
}

fun DrawScope.drawResetIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.10f
    drawArc(
        color = color,
        startAngle = -140f,
        sweepAngle = 310f,
        useCenter = false,
        topLeft = Offset(w * 0.12f, h * 0.12f),
        size = Size(w * 0.76f, h * 0.76f),
        style = Stroke(sw, cap = StrokeCap.Round),
    )
    drawLine(color, Offset(w * 0.12f, h * 0.14f), Offset(w * 0.12f, h * 0.38f), sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.12f, h * 0.38f), Offset(w * 0.36f, h * 0.38f), sw, cap = StrokeCap.Round)
}

fun DrawScope.drawFlagIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.10f
    drawLine(color, Offset(w * 0.22f, h * 0.12f), Offset(w * 0.22f, h * 0.88f), sw, cap = StrokeCap.Round)
    val p = Path().apply {
        moveTo(w * 0.22f, h * 0.14f)
        lineTo(w * 0.78f, h * 0.14f)
        lineTo(w * 0.64f, h * 0.34f)
        lineTo(w * 0.78f, h * 0.54f)
        lineTo(w * 0.22f, h * 0.54f)
    }
    drawPath(p, color, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

fun DrawScope.drawAlarmBellIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.10f
    drawCircle(color, radius = w * 0.36f, center = Offset(w * 0.5f, h * 0.54f), style = Stroke(sw))
    drawLine(color, Offset(w * 0.5f, h * 0.36f), Offset(w * 0.5f, h * 0.54f), sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.5f, h * 0.54f), Offset(w * 0.64f, h * 0.64f), sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.18f, h * 0.12f), Offset(w * 0.08f, h * 0.26f), sw, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.82f, h * 0.12f), Offset(w * 0.92f, h * 0.26f), sw, cap = StrokeCap.Round)
}

fun DrawScope.drawZzzIcon(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.10f
    val p1 = Path().apply {
        moveTo(w * 0.14f, h * 0.22f)
        lineTo(w * 0.44f, h * 0.22f)
        lineTo(w * 0.14f, h * 0.58f)
        lineTo(w * 0.44f, h * 0.58f)
    }
    val p2 = Path().apply {
        moveTo(w * 0.56f, h * 0.42f)
        lineTo(w * 0.86f, h * 0.42f)
        lineTo(w * 0.56f, h * 0.78f)
        lineTo(w * 0.86f, h * 0.78f)
    }
    drawPath(p1, color, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(p2, color, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
