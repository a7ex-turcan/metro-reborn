package io.github.a7exturcan.metrocalendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JTextStyle
import java.util.Locale
import java.util.TimeZone

private val Bg = Color(0xFF0B0B0C)
private val Surface = Color(0xFF1A1A1D)
private val Line = Color(0xFF26262A)
private val Muted = Color(0xFFA0A0A6)
private val Dim = Color(0xFF66666E)

data class CalEvent(
    val id: Long,
    val title: String,
    val location: String,
    val startMs: Long,
    val endMs: Long,
    val allDay: Boolean,
    val fromProvider: Boolean,
) {
    fun startDateTime(): LocalDateTime =
        Instant.ofEpochMilli(startMs).atZone(ZoneId.systemDefault()).toLocalDateTime()

    fun endDateTime(): LocalDateTime =
        Instant.ofEpochMilli(endMs).atZone(ZoneId.systemDefault()).toLocalDateTime()

    fun startDate(): LocalDate = startDateTime().toLocalDate()
}

private enum class CalPivot(val label: String) {
    Agenda("agenda"),
    Month("month"),
    Week("week"),
}

class CalendarActivity : ComponentActivity() {
    private var permTick by mutableIntStateOf(0)

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { permTick++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val missing = arrayOf(
            Manifest.permission.READ_CALENDAR,
            Manifest.permission.WRITE_CALENDAR,
        ).filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) {
            permLauncher.launch(missing.toTypedArray())
        }
        setContent { MetroCalendarApp(permTick = permTick) }
    }
}

@Composable
private fun rememberMetroAccent(): Color {
    val context = LocalContext.current
    fun read(): Color {
        val raw = runCatching {
            Settings.Secure.getString(context.contentResolver, "metro_accent_color")
        }.getOrNull()?.trim()
        return if (!raw.isNullOrEmpty()) {
            runCatching { Color(android.graphics.Color.parseColor(raw)) }.getOrDefault(Color(0xFFE3007D))
        } else {
            Color(0xFFE3007D)
        }
    }
    var accent by remember { mutableStateOf(read()) }
    DisposableEffect(context) {
        val obs = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { accent = read() }
        }
        runCatching {
            context.contentResolver.registerContentObserver(
                Settings.Secure.getUriFor("metro_accent_color"),
                false,
                obs,
            )
        }
        onDispose { runCatching { context.contentResolver.unregisterContentObserver(obs) } }
    }
    return accent
}

@Composable
private fun MetroCalendarApp(permTick: Int) {
    val context = LocalContext.current
    val accent = rememberMetroAccent()
    val today = remember { LocalDate.now() }

    var pivot by remember { mutableStateOf(CalPivot.Agenda) }
    var selectedDate by remember { mutableStateOf(today) }
    var currentMonth by remember { mutableStateOf(YearMonth.from(today)) }
    var events by remember { mutableStateOf<List<CalEvent>>(emptyList()) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var creating by remember { mutableStateOf(false) }
    var inspecting by remember { mutableStateOf<CalEvent?>(null) }

    LaunchedEffect(permTick, refreshTick, currentMonth) {
        events = withContext(Dispatchers.IO) { loadAllEvents(context, currentMonth) }
    }

    BackHandler(enabled = creating || inspecting != null) {
        creating = false
        inspecting = null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header + app title + new event action
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = "CALENDAR",
                    style = TextStyle(
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.6.sp,
                    ),
                )
                Box(
                    modifier = Modifier
                        .background(accent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { creating = true }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    BasicText(
                        text = "+ new event",
                        style = TextStyle(
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }

            // Oversized Metro Pivot bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                CalPivot.entries.forEach { p ->
                    val active = p == pivot
                    Column(
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { pivot = p },
                    ) {
                        BasicText(
                            text = p.label,
                            style = TextStyle(
                                color = if (active) Color.White else Dim,
                                fontSize = 36.sp,
                                fontWeight = if (active) FontWeight.Light else FontWeight.ExtraLight,
                            ),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(if (active) 44.dp else 0.dp)
                                .height(3.dp)
                                .background(accent),
                        )
                    }
                }
            }

            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Line))

            when (pivot) {
                CalPivot.Agenda -> AgendaPivot(
                    today = today,
                    events = events,
                    accent = accent,
                    onSelect = { inspecting = it },
                    onCreate = { creating = true },
                )
                CalPivot.Month -> MonthPivot(
                    today = today,
                    month = currentMonth,
                    selected = selectedDate,
                    events = events,
                    accent = accent,
                    onMonthChange = { currentMonth = it },
                    onSelectDate = { selectedDate = it },
                    onSelectEvent = { inspecting = it },
                )
                CalPivot.Week -> WeekPivot(
                    today = today,
                    selected = selectedDate,
                    events = events,
                    accent = accent,
                    onSelectDate = { selectedDate = it },
                    onSelectEvent = { inspecting = it },
                )
            }
        }

        if (creating) {
            NewEventOverlay(
                initialDate = selectedDate,
                accent = accent,
                onDismiss = { creating = false },
                onSave = { title, location, date, startHour, startMin, durationMin ->
                    saveEvent(context, title, location, date, startHour, startMin, durationMin)
                    creating = false
                    refreshTick++
                },
            )
        }

        inspecting?.let { ev ->
            EventDetailOverlay(
                event = ev,
                accent = accent,
                onDismiss = { inspecting = null },
                onDelete = {
                    deleteEvent(context, ev)
                    inspecting = null
                    refreshTick++
                },
            )
        }
    }
}

@Composable
private fun AgendaPivot(
    today: LocalDate,
    events: List<CalEvent>,
    accent: Color,
    onSelect: (CalEvent) -> Unit,
    onCreate: () -> Unit,
) {
    val upcoming = remember(events, today) {
        events.filter { !it.startDate().isBefore(today) }.sortedBy { it.startMs }
    }
    val grouped = remember(upcoming) { upcoming.groupBy { it.startDate() } }
    val dayFmt = remember { DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        // Hero Today block
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp, bottom = 18.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                BasicText(
                    text = today.dayOfMonth.toString(),
                    style = TextStyle(
                        color = accent,
                        fontSize = 74.sp,
                        fontWeight = FontWeight.Thin,
                        lineHeight = 74.sp,
                    ),
                )
                Column(modifier = Modifier.padding(bottom = 10.dp)) {
                    BasicText(
                        text = today.dayOfWeek.getDisplayName(JTextStyle.FULL, Locale.getDefault()).lowercase(),
                        style = TextStyle(color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Light),
                    )
                    BasicText(
                        text = "${today.month.getDisplayName(JTextStyle.FULL, Locale.getDefault()).lowercase()} ${today.year}",
                        style = TextStyle(color = Muted, fontSize = 15.sp),
                    )
                }
            }
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Line))
        }

        if (upcoming.isEmpty()) {
            item {
                Column(modifier = Modifier.padding(top = 36.dp)) {
                    BasicText(
                        text = "nothing scheduled",
                        style = TextStyle(color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Light),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    BasicText(
                        text = "Your agenda is clear. Tap + new event to add appointments to your calendar.",
                        style = TextStyle(color = Muted, fontSize = 15.sp, lineHeight = 22.sp),
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Box(
                        modifier = Modifier
                            .border(2.dp, accent)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onCreate() }
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                    ) {
                        BasicText(
                            text = "ADD FIRST EVENT",
                            style = TextStyle(
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.4.sp,
                            ),
                        )
                    }
                }
            }
        } else {
            grouped.forEach { (date, dayEvents) ->
                item(key = "hdr-$date") {
                    val label = when (date) {
                        today -> "TODAY · ${date.format(dayFmt).uppercase()}"
                        today.plusDays(1) -> "TOMORROW · ${date.format(dayFmt).uppercase()}"
                        else -> date.format(dayFmt).uppercase()
                    }
                    BasicText(
                        text = label,
                        style = TextStyle(
                            color = if (date == today) accent else Muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.4.sp,
                        ),
                        modifier = Modifier.padding(top = 20.dp, bottom = 10.dp),
                    )
                }
                items(dayEvents, key = { "${it.fromProvider}-${it.id}-${it.startMs}" }) { ev ->
                    EventRow(event = ev, accent = accent, onClick = { onSelect(ev) })
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun MonthPivot(
    today: LocalDate,
    month: YearMonth,
    selected: LocalDate,
    events: List<CalEvent>,
    accent: Color,
    onMonthChange: (YearMonth) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onSelectEvent: (CalEvent) -> Unit,
) {
    val eventDays = remember(events, month) {
        events.map { it.startDate() }.filter { YearMonth.from(it) == month }.toSet()
    }
    val dayEvents = remember(events, selected) {
        events.filter { it.startDate() == selected }.sortedBy { it.startMs }
    }
    val firstOfMonth = month.atDay(1)
    val startOffset = (firstOfMonth.dayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
    val totalDays = month.lengthOfMonth()
    val cells = ((startOffset + totalDays + 6) / 7) * 7
    val weekdays = listOf("M", "T", "W", "T", "F", "S", "S")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "${month.month.getDisplayName(JTextStyle.FULL, Locale.getDefault()).lowercase()} ${month.year}",
                style = TextStyle(color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Light),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .background(Surface)
                        .border(1.dp, Line)
                        .clickable { onMonthChange(month.minusMonths(1)) }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    BasicText("<", style = TextStyle(color = Color.White, fontSize = 16.sp))
                }
                Box(
                    modifier = Modifier
                        .background(Surface)
                        .border(1.dp, Line)
                        .clickable { onMonthChange(month.plusMonths(1)) }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    BasicText(">", style = TextStyle(color = Color.White, fontSize = 16.sp))
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            weekdays.forEach { d ->
                Box(
                    modifier = Modifier.weight(1f).padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = d,
                        style = TextStyle(
                            color = Muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp,
                        ),
                    )
                }
            }
        }

        for (row in 0 until (cells / 7)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                for (col in 0 until 7) {
                    val idx = row * 7 + col
                    val dayNum = idx - startOffset + 1
                    val valid = dayNum in 1..totalDays
                    val date = if (valid) month.atDay(dayNum) else null
                    val isToday = date == today
                    val isSel = date == selected
                    val hasEv = date != null && date in eventDays

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .padding(vertical = 1.5.dp)
                            .background(
                                when {
                                    isToday -> accent
                                    isSel -> Surface
                                    valid -> Color(0xFF121214)
                                    else -> Color.Transparent
                                },
                            )
                            .then(
                                if (isSel && !isToday) Modifier.border(2.dp, accent) else Modifier,
                            )
                            .then(
                                if (date != null) Modifier.clickable { onSelectDate(date) } else Modifier,
                            )
                            .padding(5.dp),
                    ) {
                        if (valid) {
                            BasicText(
                                text = dayNum.toString(),
                                style = TextStyle(
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = if (isToday || isSel) FontWeight.SemiBold else FontWeight.Normal,
                                ),
                                modifier = Modifier.align(Alignment.TopStart),
                            )
                            if (hasEv) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(if (isToday) Color.White else accent)
                                        .align(Alignment.BottomEnd),
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Line))
        BasicText(
            text = "${selected.dayOfWeek.getDisplayName(JTextStyle.FULL, Locale.getDefault()).uppercase()} · ${selected.month.getDisplayName(JTextStyle.SHORT, Locale.getDefault()).uppercase()} ${selected.dayOfMonth}",
            style = TextStyle(color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.3.sp),
            modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
        )

        if (dayEvents.isEmpty()) {
            BasicText(
                text = "no events on this day",
                style = TextStyle(color = Dim, fontSize = 15.sp),
                modifier = Modifier.padding(top = 6.dp, bottom = 24.dp),
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 24.dp)) {
                dayEvents.forEach { ev ->
                    EventRow(event = ev, accent = accent, onClick = { onSelectEvent(ev) })
                }
            }
        }
    }
}

@Composable
private fun WeekPivot(
    today: LocalDate,
    selected: LocalDate,
    events: List<CalEvent>,
    accent: Color,
    onSelectDate: (LocalDate) -> Unit,
    onSelectEvent: (CalEvent) -> Unit,
) {
    val monday = selected.minusDays(((selected.dayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7).toLong())
    val weekDays = (0L..6L).map { monday.plusDays(it) }
    val dayEvents = remember(events, selected) {
        events.filter { it.startDate() == selected }.sortedBy { it.startMs }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            weekDays.forEach { d ->
                val isToday = d == today
                val isSel = d == selected
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .background(if (isToday) accent else if (isSel) Surface else Color(0xFF121214))
                        .then(if (isSel && !isToday) Modifier.border(2.dp, accent) else Modifier)
                        .clickable { onSelectDate(d) }
                        .padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BasicText(
                        text = d.dayOfWeek.getDisplayName(JTextStyle.NARROW, Locale.getDefault()),
                        style = TextStyle(color = if (isToday) Color.White else Muted, fontSize = 11.sp),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    BasicText(
                        text = d.dayOfMonth.toString(),
                        style = TextStyle(color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Light),
                    )
                }
            }
        }

        LazyColumn(modifier = Modifier.weight(1f)) {
            items((8..20).toList()) { hour ->
                val slotEvents = dayEvents.filter { !it.allDay && it.startDateTime().hour == hour }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.5.dp, Color(0xFF1A1A1E))
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    BasicText(
                        text = String.format(Locale.US, "%02d:00", hour),
                        style = TextStyle(color = Dim, fontSize = 12.sp),
                        modifier = Modifier.width(52.dp),
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (slotEvents.isEmpty()) {
                            Spacer(modifier = Modifier.height(14.dp))
                        } else {
                            slotEvents.forEach { ev ->
                                EventRow(event = ev, accent = accent, onClick = { onSelectEvent(ev) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EventRow(event: CalEvent, accent: Color, onClick: () -> Unit) {
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()) }
    val timeText = if (event.allDay) {
        "all day"
    } else {
        "${event.startDateTime().format(timeFmt)} – ${event.endDateTime().format(timeFmt)}"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Surface)
            .clickable(onClick = onClick)
            .padding(end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(5.dp)
                .height(62.dp)
                .background(accent),
        )
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            BasicText(
                text = event.title.ifBlank { "(untitled event)" },
                style = TextStyle(color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Normal),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            BasicText(
                text = if (event.location.isNotBlank()) "$timeText · ${event.location}" else timeText,
                style = TextStyle(color = Muted, fontSize = 13.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NewEventOverlay(
    initialDate: LocalDate,
    accent: Color,
    onDismiss: () -> Unit,
    onSave: (String, String, LocalDate, Int, Int, Int) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(initialDate) }
    var hour by remember { mutableIntStateOf(10) }
    var duration by remember { mutableIntStateOf(60) }
    val today = remember { LocalDate.now() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg.copy(alpha = 0.96f))
            .padding(20.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            BasicText(
                text = "new event",
                style = TextStyle(color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Light),
            )
            Spacer(modifier = Modifier.height(20.dp))

            BasicText("TITLE", style = TextStyle(color = Muted, fontSize = 11.sp, letterSpacing = 1.4.sp))
            Spacer(modifier = Modifier.height(6.dp))
            BasicTextField(
                value = title,
                onValueChange = { title = it },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 18.sp),
                cursorBrush = SolidColor(accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Surface)
                    .border(1.dp, if (title.isNotEmpty()) accent else Line)
                    .padding(14.dp),
            )

            Spacer(modifier = Modifier.height(16.dp))
            BasicText("LOCATION", style = TextStyle(color = Muted, fontSize = 11.sp, letterSpacing = 1.4.sp))
            Spacer(modifier = Modifier.height(6.dp))
            BasicTextField(
                value = location,
                onValueChange = { location = it },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                cursorBrush = SolidColor(accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Surface)
                    .border(1.dp, Line)
                    .padding(14.dp),
            )

            Spacer(modifier = Modifier.height(18.dp))
            BasicText("DAY", style = TextStyle(color = Muted, fontSize = 11.sp, letterSpacing = 1.4.sp))
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "today" to today,
                    "tomorrow" to today.plusDays(1),
                    "+2 days" to today.plusDays(2),
                    "next wk" to today.plusDays(7),
                ).forEach { (lbl, d) ->
                    val active = date == d
                    Box(
                        modifier = Modifier
                            .background(if (active) accent else Surface)
                            .clickable { date = d }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        BasicText(lbl, style = TextStyle(color = Color.White, fontSize = 13.sp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            BasicText("START TIME", style = TextStyle(color = Muted, fontSize = 11.sp, letterSpacing = 1.4.sp))
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(9, 10, 12, 14, 16, 18).forEach { h ->
                    val active = hour == h
                    Box(
                        modifier = Modifier
                            .background(if (active) accent else Surface)
                            .clickable { hour = h }
                            .padding(horizontal = 11.dp, vertical = 9.dp),
                    ) {
                        BasicText(
                            String.format(Locale.US, "%02d:00", h),
                            style = TextStyle(color = Color.White, fontSize = 13.sp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            BasicText("DURATION", style = TextStyle(color = Muted, fontSize = 11.sp, letterSpacing = 1.4.sp))
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30 to "30 min", 60 to "1 hour", 120 to "2 hours").forEach { (mins, lbl) ->
                    val active = duration == mins
                    Box(
                        modifier = Modifier
                            .background(if (active) accent else Surface)
                            .clickable { duration = mins }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    ) {
                        BasicText(lbl, style = TextStyle(color = Color.White, fontSize = 13.sp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(accent)
                        .clickable {
                            val clean = title.trim().ifEmpty { "Meeting" }
                            onSave(clean, location.trim(), date, hour, 0, duration)
                        }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText("save", style = TextStyle(color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold))
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(Surface)
                        .border(1.dp, Line)
                        .clickable(onClick = onDismiss)
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText("cancel", style = TextStyle(color = Color.White, fontSize = 16.sp))
                }
            }
        }
    }
}

@Composable
private fun EventDetailOverlay(
    event: CalEvent,
    accent: Color,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
) {
    val fmt = remember { DateTimeFormatter.ofPattern("EEE, MMM d · HH:mm", Locale.getDefault()) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg.copy(alpha = 0.92f))
            .clickable(onClick = onDismiss)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Surface)
                .border(2.dp, accent)
                .clickable(enabled = false) {}
                .padding(20.dp),
        ) {
            BasicText(
                text = event.title,
                style = TextStyle(color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Light),
            )
            Spacer(modifier = Modifier.height(8.dp))
            BasicText(
                text = "${event.startDateTime().format(fmt)} – ${event.endDateTime().format(DateTimeFormatter.ofPattern("HH:mm"))}",
                style = TextStyle(color = accent, fontSize = 14.sp),
            )
            if (event.location.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                BasicText(text = event.location, style = TextStyle(color = Muted, fontSize = 14.sp))
            }
            Spacer(modifier = Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(Color(0xFF8C1D18))
                        .clickable(onClick = onDelete)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText("delete", style = TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold))
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, Line)
                        .clickable(onClick = onDismiss)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText("close", style = TextStyle(color = Color.White, fontSize = 14.sp))
                }
            }
        }
    }
}

private const val LOCAL_PREFS = "metro_calendar_local"
private const val LOCAL_KEY = "events_json"

private fun loadLocalEvents(context: Context): List<CalEvent> {
    val raw = context.getSharedPreferences(LOCAL_PREFS, Context.MODE_PRIVATE)
        .getString(LOCAL_KEY, null) ?: return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    CalEvent(
                        id = o.getLong("id"),
                        title = o.getString("title"),
                        location = o.optString("location", ""),
                        startMs = o.getLong("startMs"),
                        endMs = o.getLong("endMs"),
                        allDay = o.optBoolean("allDay", false),
                        fromProvider = false,
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())
}

private fun saveLocalEvents(context: Context, list: List<CalEvent>) {
    val arr = JSONArray()
    list.forEach { e ->
        arr.put(
            JSONObject().apply {
                put("id", e.id)
                put("title", e.title)
                put("location", e.location)
                put("startMs", e.startMs)
                put("endMs", e.endMs)
                put("allDay", e.allDay)
            },
        )
    }
    context.getSharedPreferences(LOCAL_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(LOCAL_KEY, arr.toString())
        .apply()
}

private fun loadAllEvents(context: Context, month: YearMonth): List<CalEvent> {
    val out = mutableListOf<CalEvent>()
    out.addAll(loadLocalEvents(context))

    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR)
        != PackageManager.PERMISSION_GRANTED
    ) {
        return out
    }

    val startMs = month.minusMonths(1).atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val endMs = month.plusMonths(3).atEndOfMonth().atTime(23, 59).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
    ContentUris.appendId(builder, startMs)
    ContentUris.appendId(builder, endMs)
    val projection = arrayOf(
        CalendarContract.Instances.EVENT_ID,
        CalendarContract.Instances.TITLE,
        CalendarContract.Instances.EVENT_LOCATION,
        CalendarContract.Instances.BEGIN,
        CalendarContract.Instances.END,
        CalendarContract.Instances.ALL_DAY,
    )
    runCatching {
        context.contentResolver.query(
            builder.build(),
            projection,
            null,
            null,
            "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                out.add(
                    CalEvent(
                        id = c.getLong(0),
                        title = c.getString(1) ?: "",
                        location = c.getString(2) ?: "",
                        startMs = c.getLong(3),
                        endMs = c.getLong(4),
                        allDay = c.getInt(5) != 0,
                        fromProvider = true,
                    ),
                )
            }
        }
    }
    return out.sortedBy { it.startMs }
}

private fun findWritableCalendarId(context: Context): Long? {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR)
        != PackageManager.PERMISSION_GRANTED
    ) return null
    val proj = arrayOf(CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL)
    return runCatching {
        context.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, proj, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val lvl = c.getInt(1)
                if (lvl >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR) {
                    return@use c.getLong(0)
                }
            }
            null
        }
    }.getOrNull()
}

private fun saveEvent(
    context: Context,
    title: String,
    location: String,
    date: LocalDate,
    startHour: Int,
    startMin: Int,
    durationMin: Int,
) {
    val startMs = LocalDateTime.of(date, LocalTime.of(startHour, startMin))
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val endMs = startMs + durationMin * 60_000L

    val calId = findWritableCalendarId(context)
    if (calId != null) {
        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calId)
            put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.EVENT_LOCATION, location)
            put(CalendarContract.Events.DTSTART, startMs)
            put(CalendarContract.Events.DTEND, endMs)
            put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
        }
        val inserted = runCatching {
            context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
        }.getOrNull()
        if (inserted != null) return
    }

    val existing = loadLocalEvents(context).toMutableList()
    val nextId = (existing.maxOfOrNull { it.id } ?: 0L) + 1L
    existing.add(CalEvent(nextId, title, location, startMs, endMs, false, fromProvider = false))
    saveLocalEvents(context, existing)
}

private fun deleteEvent(context: Context, event: CalEvent) {
    if (event.fromProvider) {
        runCatching {
            val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.id)
            context.contentResolver.delete(uri, null, null)
        }
    } else {
        val updated = loadLocalEvents(context).filterNot { it.id == event.id }
        saveLocalEvents(context, updated)
    }
}
