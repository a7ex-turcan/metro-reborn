package io.github.a7exturcan.metroreborn.ui.tiles

import android.net.Uri
import android.text.format.DateFormat
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.a7exturcan.metroreborn.data.AppEntry
import io.github.a7exturcan.metroreborn.data.AppIcon
import io.github.a7exturcan.metroreborn.data.Contact
import io.github.a7exturcan.metroreborn.data.Event
import io.github.a7exturcan.metroreborn.data.Feeds
import io.github.a7exturcan.metroreborn.data.LastArt
import io.github.a7exturcan.metroreborn.data.LiveBus
import io.github.a7exturcan.metroreborn.data.MediaState
import io.github.a7exturcan.metroreborn.data.Sky
import io.github.a7exturcan.metroreborn.data.TileSize
import io.github.a7exturcan.metroreborn.data.ToggleKind
import io.github.a7exturcan.metroreborn.data.Weather
import io.github.a7exturcan.metroreborn.data.dayWord
import io.github.a7exturcan.metroreborn.data.degrees
import io.github.a7exturcan.metroreborn.data.hourLabel
import io.github.a7exturcan.metroreborn.data.messagesWords
import io.github.a7exturcan.metroreborn.data.durationWords
import io.github.a7exturcan.metroreborn.ui.theme.Glyph
import io.github.a7exturcan.metroreborn.ui.theme.Glyphs
import io.github.a7exturcan.metroreborn.ui.theme.LocalAccent
import io.github.a7exturcan.metroreborn.ui.theme.Mr
import io.github.a7exturcan.metroreborn.ui.theme.MrText
import io.github.a7exturcan.metroreborn.ui.theme.Scale
import kotlinx.coroutines.delay
import java.util.Date
import java.util.Locale
import io.github.a7exturcan.metroreborn.ui.theme.currentLocale

private val thumbs = LruCache<String, ImageBitmap>(48)

/** Loads a picture off the main thread and keeps the last few in memory. */
@Composable
fun rememberPicture(feeds: Feeds, uri: Uri?, size: Dp): ImageBitmap? {
    val px = with(LocalDensity.current) { size.roundToPx() }
    val key = "$uri@$px"
    val state by produceState(initialValue = uri?.let { thumbs.get(key) }, key) {
        if (uri != null && value == null) {
            value = feeds.thumbnail(uri, px)?.also { thumbs.put(key, it) }
        }
    }
    return state
}

/** Android's 12 or 24 hour setting decides how a time reads. */
@Composable
fun timeText(time: Long): String {
    val context = LocalContext.current
    val is24 = DateFormat.is24HourFormat(context)
    return remember(time, is24) {
        val pattern = if (is24) "HH:mm" else "h:mm"
        DateFormat.format(pattern, Date(time)).toString()
    }
}

@Composable
fun amPm(time: Long): String {
    val context = LocalContext.current
    if (DateFormat.is24HourFormat(context)) return ""
    return remember(time) { DateFormat.format("a", Date(time)).toString().lowercase(Locale.getDefault()) }
}

/** A tile that has nothing live to show yet: glyph top left, name bottom left. */
@Composable
fun PlainTile(
    glyph: String,
    name: String,
    size: TileSize,
    color: Color = Mr.TileOff,
    line: String? = null,
) {
    TileFrame(color, Modifier.fillMaxSize()) {
        if (size == TileSize.Small) {
            Glyph(glyph, 28.dp, Modifier.align(Alignment.Center))
        } else {
            Glyph(glyph, 28.dp, Modifier.align(Alignment.TopStart).padding(12.dp))
            Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
                if (line != null) MrText(line, 13f, color = Mr.TextSoft)
                MrText(name, 12f)
            }
        }
    }
}

@Composable
fun CalendarTile(size: TileSize, permitted: Boolean, loaded: Boolean, event: Event?) {
    if (!permitted) {
        PlainTile(Glyphs.Calendar, "calendar", size, line = "tap to set up")
        return
    }
    if (size == TileSize.Small) {
        PlainTile(Glyphs.Calendar, "calendar", size, color = Mr.Cobalt)
        return
    }
    TileFrame(Mr.Cobalt, Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val now = System.currentTimeMillis()
                val day = event?.let { dayWord(it.begin, now) }
                when {
                    !loaded -> Unit
                    event == null -> MrText("no events this week", 26f, weight = 300, lineHeight = 1.1f, maxLines = 2)
                    day == "today" || day == "tomorrow" -> {
                        MrText(if (event.begin <= now) "now" else day, 13f, weight = 600)
                        Row(verticalAlignment = Alignment.Bottom) {
                            MrText(timeText(event.begin), 30f, weight = 300, tracking = -1f, lineHeight = 1.1f)
                            val ap = amPm(event.begin)
                            if (ap.isNotEmpty()) MrText(" $ap", 13f, Modifier.padding(bottom = 4.dp))
                        }
                        MrText(event.title, 17f, weight = 600)
                        val detail = listOf(event.place, durationWords(event.end - event.begin)).filter { it.isNotBlank() }.joinToString(" · ")
                        MrText(detail, 13f, color = Color(0xFFE3E9FC))
                    }

                    else -> {
                        MrText("free today", 26f, weight = 300, lineHeight = 1.1f)
                        MrText("next: $day ${timeText(event.begin)}${amPm(event.begin).let { if (it.isEmpty()) "" else " $it" }}, ${event.title}", 13f, maxLines = 2, lineHeight = 1.25f)
                    }
                }
            }
            MrText("calendar", 12f)
        }
    }
}

/** One flat colour per kind of sky, never a photo. White text passes 4.5:1 on each. */
fun skyColour(sky: Sky): Color = when (sky) {
    Sky.ClearDay -> Color(0xFF9A5300)
    Sky.ClearNight -> Color(0xFF1B2A6B)
    Sky.Cloud -> Color(0xFF4A5563)
    Sky.Rain -> Color(0xFF2F5F8A)
    Sky.Snow -> Mr.Teal
    Sky.Fog -> Color(0xFF5C5C63)
    Sky.Storm -> Color(0xFF4B2A7A)
}

fun skyGlyph(sky: Sky): String = when (sky) {
    Sky.ClearDay -> Glyphs.Sun
    Sky.ClearNight -> Glyphs.Moon
    Sky.Cloud -> Glyphs.Cloud
    Sky.Rain -> Glyphs.Rain
    Sky.Snow -> Glyphs.Snow
    Sky.Fog -> Glyphs.Fog
    Sky.Storm -> Glyphs.Storm
}

@Composable
fun WeatherTile(size: TileSize, weather: Weather?, setUp: Boolean) {
    if (weather == null) {
        PlainTile(Glyphs.Weather, "weather", size, line = if (setUp) null else "tap to set up")
        return
    }
    val t = degrees(weather.temp)
    val highLow = "h ${degrees(weather.high)} · l ${degrees(weather.low)}"
    // The sky's glyph, large and faint, behind the text.
    val faint = Color.White.copy(alpha = 0.18f)
    TileFrame(skyColour(weather.sky), Modifier.fillMaxSize()) {
        when (size) {
            TileSize.Small -> Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.SpaceBetween) {
                MrText(t, 28f, weight = 200, tracking = -1f, lineHeight = 1f, scale = Scale.Fixed)
                MrText(weather.condition, 12f)
            }

            TileSize.Medium -> {
                Glyph(skyGlyph(weather.sky), 120.dp, Modifier.align(Alignment.BottomEnd).offset(22.dp, 22.dp), color = faint, stroke = 1f)
                Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        MrText(t, 56f, weight = 200, tracking = -3f, lineHeight = 1f, scale = Scale.Fixed)
                        MrText(weather.condition, 15f, Modifier.padding(top = 6.dp), weight = 600)
                        MrText(highLow, 13f)
                    }
                    MrText("weather", 12f)
                }
            }

            TileSize.Wide -> {
                Glyph(skyGlyph(weather.sky), 150.dp, Modifier.align(Alignment.BottomEnd).offset(30.dp, 30.dp), color = faint, stroke = 1f)
                val is24 = DateFormat.is24HourFormat(LocalContext.current)
                val hours = weather.hoursAhead(rememberMinute(), 4)
                Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                        MrText(t, 64f, weight = 200, tracking = -3f, lineHeight = 1f, scale = Scale.Fixed)
                        MrText("weather", 12f)
                    }
                    Column(Modifier.weight(1f).padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        MrText(weather.condition, 15f, weight = 600, maxLines = 2, lineHeight = 1.2f)
                        MrText(highLow, 13f)
                    }
                    // The next four hours; the furthest one a little quieter.
                    Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.End) {
                        hours.forEachIndexed { i, h ->
                            MrText(
                                "${hourLabel(h.hour, is24, minutes = true)} ${degrees(h.temp)}", 13f,
                                color = if (i == 3) Color(0xFFD6E8EE) else Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A thin bar that fills as the song plays. Only ticks while it is on screen and playing. */
@Composable
fun SongProgress(media: MediaState, color: Color, track: Color, modifier: Modifier = Modifier, running: Boolean = true) {
    var now by remember { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
    LaunchedEffect(media.playing, media.positionAt, running) {
        now = android.os.SystemClock.elapsedRealtime()
        while (media.playing && running) {
            delay(1000)
            now = android.os.SystemClock.elapsedRealtime()
        }
    }
    val p = media.progress(now)
    Box(
        modifier.fillMaxWidth().height(3.dp).drawBehind {
            drawRect(track)
            drawRect(color, size = Size(size.width * p, size.height))
        },
    )
}

@Composable
fun MusicTile(
    size: TileSize,
    media: MediaState?,
    lastTitle: String?,
    lastArtist: String?,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val accent = LocalAccent.current
    val context = LocalContext.current
    if (size == TileSize.Small) {
        PlainTile(Glyphs.Music, "music", size, color = accent)
        return
    }
    if (media == null) {
        // Nothing playing: the last song, dimmed, with one circle to pick it up again.
        if (lastTitle == null) {
            PlainTile(Glyphs.Music, "music", size)
            return
        }
        val art = remember(lastTitle) { LastArt.load(context) }
        TileFrame(Mr.TileOff, Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxSize()) {
                if (size == TileSize.Wide) Cover(art, Modifier.fillMaxHeight().aspectRatio(1f), dim = true)
                Column(Modifier.fillMaxSize().padding(start = 14.dp, top = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        MrText("last played", 12f, weight = 600, color = Mr.TextSecond)
                        MrText(lastTitle, 20f, weight = 600, lineHeight = 1.15f, maxLines = 2)
                        MrText(lastArtist.orEmpty(), 14f, color = Mr.TextSecond)
                    }
                    CircleButton(Glyphs.Play, "Play", onPlayPause, fill = Color.White, tint = Mr.Bg, filledGlyph = true, glyphSize = 18.dp)
                }
            }
        }
        return
    }
    val playGlyph = if (media.playing) Glyphs.Pause else Glyphs.Play
    val playLabel = if (media.playing) "Pause" else "Play"
    if (size == TileSize.Medium) {
        TileFrame(accent, Modifier.fillMaxSize(), solid = media.art != null) {
            Cover(media.art, Modifier.fillMaxSize())
            CircleButton(
                playGlyph, playLabel, onPlayPause,
                Modifier.align(Alignment.BottomEnd).padding(10.dp),
                fill = Color.White, tint = accent, filledGlyph = true, glyphSize = 18.dp,
            )
        }
        return
    }
    TileFrame(accent, Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize()) {
            Cover(media.art, Modifier.fillMaxHeight().aspectRatio(1f))
            Column(
                Modifier.fillMaxSize().padding(start = 14.dp, top = 12.dp, end = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    MrText(if (media.playing) "now playing" else "paused", 12f, weight = 600)
                    MrText(media.title, 20f, Modifier.padding(top = 2.dp), weight = 600, lineHeight = 1.15f, maxLines = 2)
                    MrText(media.artist, 14f, Modifier.padding(top = 2.dp))
                }
                SongProgress(media, Color.White, Color.White.copy(alpha = 0.35f))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CircleButton(Glyphs.Previous, "Previous song", onPrevious, filledGlyph = true)
                    CircleButton(playGlyph, playLabel, onPlayPause, fill = Color.White, tint = accent, filledGlyph = true, glyphSize = 18.dp)
                    CircleButton(Glyphs.Next, "Next song", onNext, filledGlyph = true)
                }
            }
        }
    }
}

@Composable
fun Cover(art: ImageBitmap?, modifier: Modifier = Modifier, dim: Boolean = false) {
    Box(modifier.background(Mr.Bg), contentAlignment = Alignment.Center) {
        if (art != null) {
            Image(
                art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                alpha = if (dim) 0.5f else 1f,
            )
        } else {
            Glyph(Glyphs.Music, 40.dp, color = Mr.TextDim)
        }
    }
}

@Composable
fun PhotosTile(size: TileSize, feeds: Feeds, tileSide: Dp) {
    val photos by feeds.photos.collectAsStateWithLifecycle()
    if (photos.isEmpty()) {
        PlainTile(Glyphs.Photos, "photos", size)
        return
    }
    // No controls on this tile, so it may change on its own: a new photo every few seconds.
    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(photos.size) {
        while (photos.size > 1) {
            delay(9000)
            index = (index + 1) % minOf(photos.size, 8)
        }
    }
    TileFrame(Mr.TileOff, Modifier.fillMaxSize(), solid = true) {
        Crossfade(photos[index % photos.size].uri, animationSpec = tween(700), label = "photo") { uri ->
            val bmp = rememberPicture(feeds, uri, tileSide * (if (size == TileSize.Wide) 2 else 1))
            if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Chip("photos", Modifier.align(Alignment.BottomStart).padding(10.dp))
    }
}

private val InitialColours = listOf(Mr.Emerald, Mr.Violet, Mr.Cobalt, Mr.Orange, Mr.Teal)

fun initials(name: String): String =
    name.split(' ', '-').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }.lowercase(Locale.getDefault())

/** A face, or the person's initials on a colour square when they have no photo. */
@Composable
fun Face(contact: Contact, feeds: Feeds, side: Dp, modifier: Modifier = Modifier, textSize: Float = 22f, textWeight: Int = 300) {
    val bmp = rememberPicture(feeds, contact.photoUri?.let(Uri::parse), side)
    Box(
        modifier.background(InitialColours[(contact.id % InitialColours.size).toInt().let { if (it < 0) -it else it }]),
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null) {
            Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            MrText(initials(contact.name), textSize, weight = textWeight)
        }
    }
}

@Composable
fun PeopleTile(size: TileSize, feeds: Feeds, tileSide: Dp) {
    val people by feeds.contacts.collectAsStateWithLifecycle()
    if (people.isEmpty()) {
        PlainTile(Glyphs.People, "people", size)
        return
    }
    TileFrame(Mr.Bg, Modifier.fillMaxSize(), solid = true) {
        val gap = 2.dp
        when {
            size == TileSize.Wide -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                people.take(4).forEach { Face(it, feeds, tileSide, Modifier.weight(1f).fillMaxHeight()) }
            }

            people.size == 1 -> Face(people[0], feeds, tileSide, Modifier.fillMaxSize(), 40f)
            people.size == 2 -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                people.forEach { Face(it, feeds, tileSide, Modifier.weight(1f).fillMaxHeight()) }
            }

            people.size == 3 -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                Face(people[0], feeds, tileSide, Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gap)) {
                    Face(people[1], feeds, tileSide / 2, Modifier.weight(1f).fillMaxWidth())
                    Face(people[2], feeds, tileSide / 2, Modifier.weight(1f).fillMaxWidth())
                }
            }

            else -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap)) {
                for (r in 0..1) Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (c in 0..1) Face(people[r * 2 + c], feeds, tileSide / 2, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
        Chip("people", Modifier.align(Alignment.BottomStart).padding(10.dp))
    }
}

/**
 * One person. Under the name, in this order: new messages from them (a count from chat
 * notifications, never the text), a birthday within a week, or nothing. The small tile shows
 * the count only.
 */
@Composable
fun PersonTile(
    size: TileSize,
    contact: Contact?,
    feeds: Feeds,
    tileSide: Dp,
    newMessages: Int,
    birthday: String?,
    onCall: () -> Unit,
    onMessage: () -> Unit,
) {
    if (contact == null) {
        PlainTile(Glyphs.Person, "person", size)
        return
    }
    TileFrame(Mr.Bg, Modifier.fillMaxSize(), solid = true) {
        Face(contact, feeds, tileSide, Modifier.fillMaxSize(), if (size == TileSize.Small) 30f else 56f, textWeight = 200)
        if (size == TileSize.Small) {
            if (newMessages > 0) {
                Box(
                    Modifier.align(Alignment.BottomEnd).height(26.dp).widthIn(min = 26.dp).background(LocalAccent.current).padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    MrText(countText(newMessages), 15f, weight = 600, scale = Scale.Fixed)
                }
            }
        } else {
            val line = messagesWords(newMessages) ?: birthday
            Column(
                Modifier.align(Alignment.TopStart).padding(top = 10.dp).background(Mr.Chip).padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                MrText(contact.name.lowercase(currentLocale()), 17f, weight = 600)
                if (line != null) MrText(line, 12f, color = Mr.TextSecond)
            }
            Row(Modifier.align(Alignment.BottomStart).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircleButton(Glyphs.Phone, "Call ${contact.name}", onCall, fill = Color.White, tint = Mr.Bg, glyphSize = 18.dp)
                CircleButton(Glyphs.Chat, "Message ${contact.name}", onMessage, glyphSize = 18.dp, backdrop = Color(0x590B0B0C))
            }
        }
    }
}

fun toggleGlyph(kind: ToggleKind): String = when (kind) {
    ToggleKind.Torch -> Glyphs.Torch
    ToggleKind.Silent -> Glyphs.Silent
    ToggleKind.Wifi -> Glyphs.Wifi
    ToggleKind.Rotate -> Glyphs.Rotate
}

/** A small tile is one switch: the circle is the control, the tile colour is the state. */
@Composable
fun ToggleTile(kind: ToggleKind, on: Boolean, onTap: () -> Unit) {
    val accent = LocalAccent.current
    TileFrame(if (on) accent else Mr.TileOff, Modifier.fillMaxSize()) {
        CircleButton(
            toggleGlyph(kind), "${kind.label}, ${if (on) "on" else "off"}", onTap,
            Modifier.align(Alignment.TopStart).padding(4.dp),
            size = 44.dp, glyphSize = 18.dp, stroke = 1.75f,
            opensPanel = kind == ToggleKind.Wifi,
            inner = 36.dp,
        )
        MrText("${kind.label} · ${if (on) "on" else "off"}", 12f, Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 6.dp, end = 4.dp))
    }
}

/** The icon of an app, drawn the way its kind calls for. [box] is the square it sits in. */
@Composable
fun AppIconImage(icon: AppIcon, box: Dp, modifier: Modifier = Modifier) {
    when (icon) {
        is AppIcon.Ours -> Glyph(icon.glyph, box, modifier)
        is AppIcon.Mono -> Image(icon.mask, null, modifier.size(box), colorFilter = ColorFilter.tint(Color.White))
        is AppIcon.Full -> Image(icon.image, null, modifier.size(box))
    }
}

@Composable
fun AppTile(app: AppEntry?, fallbackGlyph: String, fallbackColor: Color, size: TileSize, count: Int) {
    val icon = app?.icon ?: AppIcon.Ours(fallbackGlyph, fallbackColor)
    TileFrame(icon.tileColor(LocalAccent.current), Modifier.fillMaxSize()) {
        val box = when (icon) {
            is AppIcon.Full -> 44.dp
            is AppIcon.Mono -> 34.dp
            is AppIcon.Ours -> 28.dp
        }
        if (size == TileSize.Small) {
            AppIconImage(icon, box, Modifier.align(Alignment.Center))
            if (count > 0) {
                MrText(countText(count), 15f, Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 6.dp), weight = 600)
            }
        } else {
            // The icon top left, the name bottom left, the unread count large bottom right.
            // Never the notification's text. With nothing unread the count goes.
            Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                AppIconImage(icon, box)
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MrText(app?.label.orEmpty(), 12f, Modifier.weight(1f).padding(bottom = 4.dp))
                    if (count > 0) MrText(countText(count), 56f, weight = 200, tracking = -2f, lineHeight = 1f, scale = Scale.Fixed)
                }
            }
        }
    }
}

/** Dashed outline for a grid cell nothing fits, shown only while editing. */
@Composable
fun HoleOutline(modifier: Modifier = Modifier) {
    Box(
        modifier.drawBehind {
            drawRoundRect(
                Color.White.copy(alpha = 0.25f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = 1.dp.toPx(),
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                ),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()),
            )
        },
    )
}
