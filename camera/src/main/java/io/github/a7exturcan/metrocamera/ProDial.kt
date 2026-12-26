package io.github.a7exturcan.metrocamera

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun ProStripBar(
    pro: ProState,
    activeParam: ProParam,
    accent: Color,
    onSelect: (ProParam) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        ProParam.entries.forEach { param ->
            val selected = param == activeParam
            Column(
                modifier = Modifier
                    .background(if (selected) accent else Metro.Scrim)
                    .clickable(remember { MutableInteractionSource() }, indication = null) { onSelect(param) }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                MetroText(param.label, 11f, weight = FontWeight.SemiBold, trackingSp = 1f)
                MetroText(pro.shortValue(param), 14f, weight = FontWeight.Normal)
            }
        }
    }
}

/**
 * Lumia Camera's iconic right-edge curved thumb dial matching Camera.dc.html.
 * Dragging vertically anywhere along the right half turns the dial smoothly across values.
 */
@Composable
fun LumiaProArcDial(
    param: ProParam,
    pro: ProState,
    accent: Color,
    onValueIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val labels = when (param) {
        ProParam.WB -> ProState.WbLabels
        ProParam.FOCUS -> ProState.FocusLabels
        ProParam.ISO -> ProState.IsoLabels
        ProParam.SHUTTER -> ProState.ShutterLabels
        ProParam.EV -> ProState.EvSteps.map { ProState.formatEv(it) }
    }
    val selectedIndex = when (param) {
        ProParam.WB -> pro.wbIndex
        ProParam.FOCUS -> pro.focusIndex
        ProParam.ISO -> pro.isoIndex
        ProParam.SHUTTER -> pro.shutterIndex
        ProParam.EV -> (pro.evStep + 6).coerceIn(0, ProState.EvSteps.lastIndex)
    }

    var dragAccum by remember(param) { mutableFloatStateOf(0f) }
    val density = LocalDensity.current

    Box(modifier.fillMaxSize()) {
        // Hint badge matching Camera.dc.html
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .padding(start = 16.dp)
                .offset(y = (-64).dp)
                .background(Metro.Scrim)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            MetroText("turn the dial with your thumb", 13f, color = Color(0xFFE4E4E8))
        }

        // Right-edge touch & arc canvas
        Canvas(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(220.dp)
                .height(380.dp)
                .pointerInput(param, selectedIndex, labels.size) {
                    val stepPx = with(density) { 42.dp.toPx() }
                    detectVerticalDragGestures(
                        onDragEnd = { dragAccum = 0f },
                        onDragCancel = { dragAccum = 0f },
                    ) { _, dragAmount ->
                        dragAccum += dragAmount
                        val delta = (-dragAccum / stepPx).toInt()
                        if (delta != 0) {
                            dragAccum += delta * stepPx
                            val next = (selectedIndex + delta).coerceIn(0, labels.lastIndex)
                            if (next != selectedIndex) onValueIndexChange(next)
                        }
                    }
                },
        ) {
            // Center sits slightly off the right edge of the screen, creating a natural thumb arc
            val cx = size.width + with(density) { 44.dp.toPx() }
            val cy = size.height * 0.54f
            val rOuter = with(density) { 228.dp.toPx() }
            val rInner = with(density) { 150.dp.toPx() }
            val rTickOuter = with(density) { 220.dp.toPx() }
            val rTickMinor = with(density) { 212.dp.toPx() }
            val rTickMajor = with(density) { 202.dp.toPx() }
            val rLabel = with(density) { 176.dp.toPx() }

            // Translucent curved sector background (140 deg .. 220 deg, centered at 180 deg = left)
            val startDeg = 140f
            val sweepDeg = 80f
            val arcPath = Path().apply {
                arcTo(
                    rect = Rect(cx - rOuter, cy - rOuter, cx + rOuter, cy + rOuter),
                    startAngleDegrees = startDeg,
                    sweepAngleDegrees = sweepDeg,
                    forceMoveTo = true,
                )
                arcTo(
                    rect = Rect(cx - rInner, cy - rInner, cx + rInner, cy + rInner),
                    startAngleDegrees = startDeg + sweepDeg,
                    sweepAngleDegrees = -sweepDeg,
                    forceMoveTo = false,
                )
                close()
            }
            drawPath(arcPath, Color(0x88000000))

            // 31 radial ticks along the arc (146..214 deg)
            val tickCount = 30
            for (i in 0..tickCount) {
                val deg = 146f + (i.toFloat() / tickCount) * 68f
                val rad = deg * (PI / 180.0)
                val major = (i % 5 == 0)
                val rIn = if (major) rTickMajor else rTickMinor
                drawLine(
                    color = Color.White,
                    start = Offset((cx + rTickOuter * cos(rad)).toFloat(), (cy + rTickOuter * sin(rad)).toFloat()),
                    end = Offset((cx + rIn * cos(rad)).toFloat(), (cy + rIn * sin(rad)).toFloat()),
                    strokeWidth = if (major) with(density) { 2.dp.toPx() } else with(density) { 1.dp.toPx() },
                )
            }

            // Visible labels centered around selectedIndex (up to 6 visible around the arc)
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            }
            val visibleIndices = if (labels.size <= 7) {
                labels.indices.toList()
            } else {
                val start = (selectedIndex - 3).coerceIn(0, (labels.size - 7).coerceAtLeast(0))
                (start until (start + 7).coerceAtMost(labels.size)).toList()
            }

            visibleIndices.forEachIndexed { slot, idx ->
                val frac = if (visibleIndices.size <= 1) 0.5f else slot.toFloat() / (visibleIndices.size - 1)
                // Bottom -> Top along left side of arc: 150 deg (bottom) -> 210 deg (top)
                val deg = 150f + frac * 60f
                val rad = deg * (PI / 180.0)
                val lx = (cx + rLabel * cos(rad)).toFloat()
                val ly = (cy + rLabel * sin(rad)).toFloat()
                val isSel = (idx == selectedIndex)
                textPaint.color = if (isSel) android.graphics.Color.WHITE else android.graphics.Color.parseColor("#C8C8CC")
                textPaint.textSize = with(density) { (if (isSel) 15.dp else 12.5.dp).toPx() }
                textPaint.typeface = Typeface.create("sans-serif", if (isSel) Typeface.BOLD else Typeface.NORMAL)
                drawContext.canvas.nativeCanvas.drawText(labels[idx], lx, ly + textPaint.textSize * 0.35f, textPaint)

                // Accent diamond pointer beside active value
                if (isSel) {
                    val rPtr = rOuter + with(density) { 10.dp.toPx() }
                    val px = (cx + rPtr * cos(rad)).toFloat()
                    val py = (cy + rPtr * sin(rad)).toFloat()
                    val d = with(density) { 7.dp.toPx() }
                    val diamond = Path().apply {
                        moveTo(px, py - d)
                        lineTo(px + d, py)
                        lineTo(px, py + d)
                        lineTo(px - d, py)
                        close()
                    }
                    drawPath(diamond, accent)
                }
            }
        }
    }
}

/**
 * Half-press focus reticle + "focus locked" badge + right-edge EV slider + "camera key half pressed" indicator
 * matching Camera.dc.html board 3.
 */
@Composable
fun FocusAndKeyOverlay(
    reticleNorm: Offset,
    afLocked: Boolean,
    halfPressed: Boolean,
    evStep: Int,
    accent: Color,
    onEvStepChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    Box(modifier.fillMaxSize()) {
        // Square Metro focus reticle
        Box(
            Modifier
                .align(Alignment.TopStart)
                .fillMaxSize(),
        ) {
            val boxSize = 110.dp
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset {
                        val ox = ((reticleNorm.x - 0.5f) * with(density) { 260.dp.toPx() }).roundToInt()
                        val oy = ((reticleNorm.y - 0.5f) * with(density) { 420.dp.toPx() }).roundToInt()
                        IntOffset(ox, oy)
                    },
                horizontalAlignment = Alignment.Start,
            ) {
                Box(
                    Modifier
                        .size(boxSize)
                        .border(2.dp, accent),
                )
                Box(
                    Modifier
                        .padding(top = 8.dp)
                        .background(accent)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    MetroText(
                        if (afLocked) "focus locked" else "focusing…",
                        13f,
                        weight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // Right-edge EV slider
        var evDrag by remember { mutableFloatStateOf(0f) }
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 18.dp)
                .pointerInput(evStep) {
                    val stepPx = with(density) { 22.dp.toPx() }
                    detectVerticalDragGestures(onDragEnd = { evDrag = 0f }) { _, dy ->
                        evDrag += dy
                        val delta = (-evDrag / stepPx).toInt()
                        if (delta != 0) {
                            evDrag += delta * stepPx
                            onEvStepChange((evStep + delta).coerceIn(-6, 6))
                        }
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Canvas(Modifier.size(18.dp)) { drawSunIcon(Color.White) }
            Box(
                Modifier
                    .width(4.dp)
                    .height(160.dp)
                    .background(Color(0x59FFFFFF)),
            ) {
                val frac = (6 - evStep) / 12f
                Box(
                    Modifier
                        .offset(x = (-6).dp, y = (frac * 144f).dp)
                        .size(16.dp)
                        .background(Color.White),
                )
            }
            MetroText(ProState.formatEv(evStep), 12f)
        }

        // Physical Lumia 950 XL two-stage camera key badge on right edge
        if (halfPressed) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 150.dp)
                    .width(6.dp)
                    .height(64.dp)
                    .background(accent),
            )
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 158.dp, end = 14.dp)
                    .background(Color(0x8C000000))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
            ) {
                MetroText(
                    "camera key\nhalf pressed",
                    12f,
                    weight = FontWeight.SemiBold,
                    align = TextAlign.End,
                    maxLines = 2,
                )
            }
        }
    }
}
