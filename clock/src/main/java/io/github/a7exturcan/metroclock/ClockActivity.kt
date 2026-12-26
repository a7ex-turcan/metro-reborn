package io.github.a7exturcan.metroclock

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class ClockActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ClockMetro.syncAccent(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent { MetroClockHub() }
    }

    override fun onResume() {
        super.onResume()
        ClockMetro.syncAccent(this)
    }
}

private val PivotTitles = listOf("alarms", "timer", "stopwatch", "world")

@Composable
private fun MetroClockHub() {
    val context = LocalContext.current
    val accent = ClockMetro.DefaultAccent
    val scope = rememberCoroutineScope()

    var alarms by remember { mutableStateOf(AlarmStore.load(context)) }
    var editingAlarm by remember { mutableStateOf<AlarmItem?>(null) }
    var creatingNew by remember { mutableStateOf(false) }

    // Timer state (default 10:00 ready / live countdown)
    var timerTotalSec by remember { mutableIntStateOf(10 * 60) }
    var timerRemainingSec by remember { mutableIntStateOf(4 * 60 + 32) }
    var timerRunning by remember { mutableStateOf(false) }
    var timerLabel by remember { mutableStateOf("pasta") }

    // Stopwatch state
    var swRunning by remember { mutableStateOf(false) }
    var swBaseMs by remember { mutableLongStateOf(0L) }
    var swAccumMs by remember { mutableLongStateOf(0L) }
    var swDisplayMs by remember { mutableLongStateOf(0L) }
    var laps by remember { mutableStateOf<List<Long>>(emptyList()) }

    LaunchedEffect(timerRunning) {
        while (timerRunning && timerRemainingSec > 0) {
            delay(1000L)
            timerRemainingSec = (timerRemainingSec - 1).coerceAtLeast(0)
            if (timerRemainingSec == 0) {
                timerRunning = false
                context.startActivity(
                    Intent(context, AlarmRingingActivity::class.java).apply {
                        putExtra("hour", LocalTime.now().hour)
                        putExtra("minute", LocalTime.now().minute)
                        putExtra("label", "$timerLabel · timer done")
                    },
                )
            }
        }
    }

    LaunchedEffect(swRunning) {
        while (swRunning) {
            swDisplayMs = swAccumMs + (SystemClock.elapsedRealtime() - swBaseMs)
            delay(33L)
        }
    }

    if (creatingNew || editingAlarm != null) {
        AlarmEditorScreen(
            initial = editingAlarm ?: AlarmItem(
                id = (alarms.maxOfOrNull { it.id } ?: 0) + 1,
                hour = 6,
                minute = 30,
                label = "wake up",
            ),
            accent = accent,
            onSave = { item ->
                val updated = if (alarms.any { it.id == item.id }) {
                    alarms.map { if (it.id == item.id) item else it }
                } else {
                    alarms + item
                }.sortedWith(compareBy({ it.hour }, { it.minute }))
                alarms = updated
                AlarmStore.saveAndSchedule(context, updated)
                editingAlarm = null
                creatingNew = false
            },
            onCancel = {
                editingAlarm = null
                creatingNew = false
            },
        )
        return
    }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { PivotTitles.size })

    Column(
        Modifier
            .fillMaxSize()
            .background(ClockMetro.Bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 16.dp, top = 12.dp),
    ) {
        ClockText("ALARMS AND CLOCK", 13f, weight = FontWeight.SemiBold, trackingSp = 1f)
        Row(
            Modifier.padding(top = 4.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            PivotTitles.forEachIndexed { idx, title ->
                val active = pagerState.currentPage == idx
                ClockText(
                    text = title,
                    sizeSp = 26f,
                    weight = FontWeight.Light,
                    color = if (active) ClockMetro.Text else ClockMetro.TextDim,
                    modifier = Modifier.clickable(
                        remember { MutableInteractionSource() },
                        indication = null,
                    ) { scope.launch { pagerState.animateScrollToPage(idx) } },
                )
            }
        }

        HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { page ->
            when (page) {
                0 -> AlarmsPage(
                    alarms = alarms,
                    accent = accent,
                    onToggle = { target ->
                        val updated = alarms.map { if (it.id == target.id) it.copy(enabled = !it.enabled) else it }
                        alarms = updated
                        AlarmStore.saveAndSchedule(context, updated)
                    },
                    onEdit = { editingAlarm = it },
                    onPreviewRing = { item ->
                        context.startActivity(
                            Intent(context, AlarmRingingActivity::class.java).apply {
                                putExtra("hour", item.hour)
                                putExtra("minute", item.minute)
                                putExtra("label", item.label)
                                putExtra("silent_preview", true)
                            },
                        )
                    },
                    onNewAlarm = { creatingNew = true },
                )
                1 -> TimerPage(
                    totalSec = timerTotalSec,
                    remainingSec = timerRemainingSec,
                    running = timerRunning,
                    label = timerLabel,
                    accent = accent,
                    onToggleRun = {
                        if (timerRemainingSec == 0) timerRemainingSec = timerTotalSec
                        timerRunning = !timerRunning
                    },
                    onAddMinute = {
                        timerRemainingSec += 60
                        if (timerRemainingSec > timerTotalSec) timerTotalSec = timerRemainingSec
                    },
                    onReset = {
                        timerRunning = false
                        timerRemainingSec = timerTotalSec
                    },
                    onSelectPreset = { mins, lbl ->
                        timerRunning = false
                        timerTotalSec = mins * 60
                        timerRemainingSec = mins * 60
                        timerLabel = lbl
                    },
                )
                2 -> StopwatchPage(
                    elapsedMs = swDisplayMs,
                    running = swRunning,
                    laps = laps,
                    accent = accent,
                    onToggle = {
                        if (swRunning) {
                            swAccumMs += SystemClock.elapsedRealtime() - swBaseMs
                            swDisplayMs = swAccumMs
                            swRunning = false
                        } else {
                            swBaseMs = SystemClock.elapsedRealtime()
                            swRunning = true
                        }
                    },
                    onLap = {
                        if (swDisplayMs > 0L) {
                            val prevTotal = laps.sum()
                            val lapDelta = (swDisplayMs - prevTotal).coerceAtLeast(1L)
                            laps = listOf(lapDelta) + laps
                        }
                    },
                    onReset = {
                        swRunning = false
                        swAccumMs = 0L
                        swDisplayMs = 0L
                        laps = emptyList()
                    },
                )
                else -> WorldClockPage(accent = accent)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlarmsPage(
    alarms: List<AlarmItem>,
    accent: Color,
    onToggle: (AlarmItem) -> Unit,
    onEdit: (AlarmItem) -> Unit,
    onPreviewRing: (AlarmItem) -> Unit,
    onNewAlarm: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        ClockText(
            AlarmStore.nextAlarmSummary(alarms),
            13f,
            color = ClockMetro.TextMuted,
            modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
        )

        LazyColumn(Modifier.weight(1f)) {
            items(alarms, key = { it.id }) { alarm ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = { onEdit(alarm) },
                            onLongClick = { onPreviewRing(alarm) },
                        )
                        .padding(end = 16.dp, top = 14.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        ClockText(
                            text = alarm.timeString(),
                            sizeSp = 44f,
                            weight = FontWeight.ExtraLight,
                            trackingSp = -1.5f,
                            color = if (alarm.enabled) ClockMetro.Text else ClockMetro.TextDim,
                        )
                        ClockText(
                            text = alarm.subtitle(),
                            sizeSp = 13f,
                            color = if (alarm.enabled) ClockMetro.TextSoft else ClockMetro.TextDim,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    MetroSquareSwitch(
                        checked = alarm.enabled,
                        accent = accent,
                        onToggle = { onToggle(alarm) },
                    )
                }
                Box(Modifier.fillMaxWidth().padding(end = 16.dp).height(1.dp).background(ClockMetro.Line))
            }

            item {
                Row(
                    Modifier
                        .padding(top = 18.dp, bottom = 24.dp)
                        .clickable { onNewAlarm() },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ClockCircleButton(size = 44.dp, filled = false, accent = accent, onClick = onNewAlarm) {
                        drawPlusIcon(it)
                    }
                    ClockText("new alarm", 17f, weight = FontWeight.Light)
                }
            }
        }
    }
}

@Composable
private fun AlarmEditorScreen(
    initial: AlarmItem,
    accent: Color,
    onSave: (AlarmItem) -> Unit,
    onCancel: () -> Unit,
) {
    var hour by remember { mutableIntStateOf(initial.hour) }
    var minute by remember { mutableIntStateOf(initial.minute) }
    var repeatDays by remember { mutableStateOf(initial.repeatDays) }
    var label by remember { mutableStateOf(initial.label) }
    val sounds = listOf("morning light · gets louder", "metro chime · soft", "lumia pulse · bright")
    var soundIdx by remember { mutableIntStateOf(0) }

    Column(
        Modifier
            .fillMaxSize()
            .background(ClockMetro.Bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        ClockText("NEW ALARM", 13f, weight = FontWeight.SemiBold, trackingSp = 1f)

        // Looping square wheel pickers matching Clock.dc.html board 3
        Row(
            Modifier.fillMaxWidth().padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LoopingSquareWheel(
                value = hour,
                modulus = 24,
                step = 1,
                accent = accent,
                onChange = { hour = it },
                modifier = Modifier.weight(1f),
            )
            LoopingSquareWheel(
                value = minute,
                modulus = 60,
                step = 5,
                accent = accent,
                onChange = { minute = it },
                modifier = Modifier.weight(1f),
            )
        }

        ClockText("REPEAT", 13f, weight = FontWeight.SemiBold, trackingSp = 1f, modifier = Modifier.padding(top = 18.dp))
        val dayLetters = listOf("M", "T", "W", "T", "F", "S", "S")
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            dayLetters.forEachIndexed { idx, letter ->
                val dayNum = idx + 1
                val active = dayNum in repeatDays
                Box(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .then(
                            if (active) Modifier.background(accent)
                            else Modifier.border(2.dp, ClockMetro.BorderDim),
                        )
                        .clickable {
                            repeatDays = if (active) repeatDays - dayNum else repeatDays + dayNum
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    ClockText(letter, 15f)
                }
            }
        }

        Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            ClockText("name", 17f, weight = FontWeight.Light)
            BasicTextField(
                value = label,
                onValueChange = { label = it },
                singleLine = true,
                cursorBrush = SolidColor(accent),
                textStyle = TextStyle(
                    fontFamily = ClockMetro.Inter,
                    fontSize = 14.sp,
                    color = ClockMetro.TextMuted,
                ),
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            )
        }

        Column(
            Modifier
                .fillMaxWidth()
                .clickable { soundIdx = (soundIdx + 1) % sounds.size }
                .padding(vertical = 10.dp),
        ) {
            ClockText("sound", 17f, weight = FontWeight.Light)
            ClockText(sounds[soundIdx], 13f, color = ClockMetro.TextMuted, modifier = Modifier.padding(top = 2.dp))
        }

        Spacer(Modifier.weight(1f))

        Row(
            Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .height(48.dp)
                    .background(accent)
                    .clickable {
                        onSave(
                            initial.copy(
                                hour = hour,
                                minute = minute,
                                repeatDays = repeatDays,
                                label = label.ifBlank { "alarm" },
                                sound = sounds[soundIdx],
                                enabled = true,
                            ),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                ClockText("save", 16f, weight = FontWeight.SemiBold)
            }
            Box(
                Modifier
                    .weight(1f)
                    .height(48.dp)
                    .border(2.dp, Color.White)
                    .clickable { onCancel() },
                contentAlignment = Alignment.Center,
            ) {
                ClockText("cancel", 16f)
            }
        }
    }
}

@Composable
private fun LoopingSquareWheel(
    value: Int,
    modulus: Int,
    step: Int,
    accent: Color,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    var dragAccum by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier.pointerInput(value, modulus, step) {
            val stepPx = with(density) { 44.dp.toPx() }
            detectVerticalDragGestures(onDragEnd = { dragAccum = 0f }) { _, dy ->
                dragAccum += dy
                val delta = (-dragAccum / stepPx).toInt()
                if (delta != 0) {
                    dragAccum += delta * stepPx
                    onChange(((value + delta * step) % modulus + modulus) % modulus)
                }
            }
        },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val offsets = listOf(-2, -1, 0, 1, 2)
        offsets.forEach { off ->
            val v = ((value + off * step) % modulus + modulus) % modulus
            val isCenter = off == 0
            val alpha = if (off == -2 || off == 2) 0.4f else 1f
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(70.dp)
                    .alpha(alpha)
                    .then(
                        if (isCenter) Modifier.background(accent)
                        else Modifier.border(2.dp, ClockMetro.BorderDim),
                    )
                    .clickable { if (!isCenter) onChange(v) }
                    .padding(8.dp),
                contentAlignment = Alignment.BottomStart,
            ) {
                ClockText(
                    String.format(Locale.US, "%02d", v),
                    if (isCenter) 34f else 28f,
                    weight = FontWeight.Light,
                )
            }
        }
    }
}

@Composable
private fun TimerPage(
    totalSec: Int,
    remainingSec: Int,
    running: Boolean,
    label: String,
    accent: Color,
    onToggleRun: () -> Unit,
    onAddMinute: () -> Unit,
    onReset: () -> Unit,
    onSelectPreset: (Int, String) -> Unit,
) {
    val mins = remainingSec / 60
    val secs = remainingSec % 60
    val totM = totalSec / 60
    val totS = totalSec % 60
    val endsAt = remember(remainingSec) {
        LocalTime.now().plusSeconds(remainingSec.toLong()).format(DateTimeFormatter.ofPattern("HH:mm"))
    }
    val progress = if (totalSec > 0) (1f - remainingSec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f) else 0f

    Column(Modifier.fillMaxSize().padding(end = 16.dp, top = 46.dp)) {
        ClockText(
            String.format(Locale.US, "%02d:%02d", mins, secs),
            104f,
            weight = FontWeight.ExtraLight,
            trackingSp = -5f,
        )
        ClockText(
            String.format(Locale.US, "%s · of %02d:%02d · ends %s", label, totM, totS, endsAt),
            15f,
            color = ClockMetro.TextSoft,
            modifier = Modifier.padding(top = 6.dp),
        )

        // Thick 10dp Metro progress bar
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 26.dp)
                .height(10.dp)
                .background(ClockMetro.Line),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(progress.coerceAtLeast(0.02f))
                    .height(10.dp)
                    .background(accent),
            )
        }

        // Circular Metro controls: pause/start, +1 min, reset
        Row(
            Modifier.padding(top = 34.dp),
            horizontalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ClockCircleButton(64.dp, filled = true, accent = accent, onClick = onToggleRun) {
                    if (running) drawPauseIcon(it) else drawPlayIcon(it)
                }
                ClockText(if (running) "pause" else "start", 13f)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ClockCircleButton(64.dp, filled = false, accent = accent, onClick = onAddMinute) {
                    drawPlusIcon(it)
                }
                ClockText("+1 min", 13f)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ClockCircleButton(64.dp, filled = false, accent = accent, onClick = onReset) {
                    drawResetIcon(it)
                }
                ClockText("reset", 13f)
            }
        }

        // Quick preset row
        Row(
            Modifier.padding(top = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(3 to "tea", 5 to "eggs", 10 to "pasta", 25 to "focus").forEach { (m, lbl) ->
                Box(
                    Modifier
                        .border(1.dp, ClockMetro.BorderDim)
                        .clickable { onSelectPreset(m, lbl) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    ClockText("${m}m", 13f, color = ClockMetro.TextSoft)
                }
            }
        }

        ClockText(
            "A running timer stays in the shade as an ongoing card, and on the lock screen and Glance.",
            13f,
            color = ClockMetro.TextMuted,
            modifier = Modifier.padding(top = 24.dp),
            maxLines = 3,
        )
    }
}

@Composable
private fun StopwatchPage(
    elapsedMs: Long,
    running: Boolean,
    laps: List<Long>,
    accent: Color,
    onToggle: () -> Unit,
    onLap: () -> Unit,
    onReset: () -> Unit,
) {
    val totalSec = elapsedMs / 1000
    val mins = totalSec / 60
    val secs = totalSec % 60
    val cs = (elapsedMs % 1000) / 10
    val fastest = laps.minOrNull()

    Column(Modifier.fillMaxSize().padding(end = 16.dp, top = 40.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            ClockText(
                String.format(Locale.US, "%d:%02d", mins, secs),
                84f,
                weight = FontWeight.ExtraLight,
                trackingSp = -4f,
            )
            ClockText(
                String.format(Locale.US, ".%02d", cs),
                44f,
                weight = FontWeight.ExtraLight,
                modifier = Modifier.padding(bottom = 10.dp),
            )
        }

        Row(
            Modifier.padding(top = 28.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ClockCircleButton(64.dp, filled = true, accent = accent, onClick = onToggle) {
                    if (running) drawPauseIcon(it) else drawPlayIcon(it)
                }
                ClockText(if (running) "pause" else "start", 13f)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ClockCircleButton(64.dp, filled = false, accent = accent, onClick = onLap) {
                    drawFlagIcon(it)
                }
                ClockText("lap", 13f)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ClockCircleButton(64.dp, filled = false, accent = accent, onClick = onReset) {
                    drawResetIcon(it)
                }
                ClockText("reset", 13f)
            }
        }

        LazyColumn(Modifier.weight(1f)) {
            items(laps.indices.toList()) { idx ->
                val lapMs = laps[idx]
                val lapNum = laps.size - idx
                val isFastest = laps.size >= 2 && lapMs == fastest
                val deltaText = when {
                    isFastest -> "fastest"
                    fastest != null && lapMs > fastest && laps.size >= 2 -> {
                        val d = (lapMs - fastest) / 100
                        val ds = d / 10
                        val dt = d % 10
                        String.format(Locale.US, "+0:%02d.%d", ds, dt)
                    }
                    else -> ""
                }
                val lm = (lapMs / 1000) / 60
                val ls = (lapMs / 1000) % 60
                val lc = (lapMs % 1000) / 10
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ClockText("lap $lapNum", 17f, weight = FontWeight.Light, color = ClockMetro.TextMuted, modifier = Modifier.width(74.dp))
                    ClockText(String.format(Locale.US, "%d:%02d.%02d", lm, ls, lc), 17f, weight = FontWeight.Light, modifier = Modifier.weight(1f))
                    ClockText(
                        deltaText,
                        15f,
                        weight = FontWeight.Light,
                        color = if (isFastest) accent else ClockMetro.SlowDelta,
                    )
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(ClockMetro.Line))
            }
        }
    }
}

@Composable
private fun WorldClockPage(accent: Color) {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            tick++
        }
    }

    val cities = listOf(
        "Chișinău" to "Europe/Chisinau",
        "London" to "Europe/London",
        "New York" to "America/New_York",
        "San Francisco" to "America/Los_Angeles",
        "Tokyo" to "Asia/Tokyo",
    )
    val localOffsetSec = ZonedDateTime.now().offset.totalSeconds
    val fmt = DateTimeFormatter.ofPattern("HH:mm")

    LazyColumn(Modifier.fillMaxSize().padding(end = 16.dp, top = 8.dp)) {
        items(cities) { (city, zoneStr) ->
            val zdt = remember(tick, zoneStr) { ZonedDateTime.now(ZoneId.of(zoneStr)) }
            val diffH = (zdt.offset.totalSeconds - localOffsetSec) / 3600
            val diffStr = when {
                diffH == 0 -> "local time"
                diffH > 0 -> "+$diffH h ahead"
                else -> "$diffH h behind"
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    ClockText(city.lowercase(), 24f, weight = FontWeight.Light)
                    ClockText(
                        "${zdt.dayOfWeek.name.lowercase().take(3)} · $diffStr",
                        13f,
                        color = if (diffH == 0) accent else ClockMetro.TextMuted,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                ClockText(zdt.format(fmt), 42f, weight = FontWeight.ExtraLight, trackingSp = -1.5f)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(ClockMetro.Line))
        }
    }
}
