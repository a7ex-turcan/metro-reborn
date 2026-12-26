package io.github.a7exturcan.metromusic

import android.content.Intent
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val Bg = Color(0xFF0B0B0C)
private val TrackBg = Color(0xFF2A2A2E)
private val Muted = Color(0xFFB5B5BA)
private val Subtle = Color(0xFF8E8E95)
private val TabOff = Color(0xFF74747B)

private enum class MusicTab(val label: String) {
    NowPlaying("now playing"),
    Albums("albums"),
    Artists("artists"),
    Playlists("playlists"),
}

class MusicActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (intent?.getBooleanExtra("autoplay", false) == true) {
            MetroMusicService.send(this, MetroMusicService.ACTION_PLAY)
        } else {
            runCatching { startService(Intent(this, MetroMusicService::class.java)) }
        }
        setContent { MetroMusicApp() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra("autoplay", false)) {
            MetroMusicService.send(this, MetroMusicService.ACTION_PLAY)
        }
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
private fun MetroMusicApp() {
    val context = LocalContext.current
    val accent = rememberMetroAccent()
    val ui by MusicBus.state.collectAsState()
    var tab by remember { mutableStateOf(MusicTab.NowPlaying) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp),
    ) {
        BasicText(
            text = "music + video",
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            style = TextStyle(
                color = Color.White,
                fontSize = 96.sp,
                fontWeight = FontWeight.ExtraLight,
                letterSpacing = (-5).sp,
                lineHeight = 96.sp,
            ),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(top = 2.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            MusicTab.entries.forEach { t ->
                BasicText(
                    text = t.label,
                    style = TextStyle(
                        color = if (tab == t) Color.White else TabOff,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Light,
                    ),
                    modifier = Modifier.clickable { tab = t },
                )
            }
        }

        when (tab) {
            MusicTab.NowPlaying -> NowPlayingPane(ui = ui, accent = accent)
            MusicTab.Albums -> CollectionPane(
                groups = ui.tracks.groupBy { it.album },
                subtitle = { list -> "${list.first().artist} · ${list.size} tracks" },
                onPick = { track ->
                    val idx = ui.tracks.indexOf(track).coerceAtLeast(0)
                    MetroMusicService.send(context, MetroMusicService.ACTION_SELECT) {
                        putExtra(MetroMusicService.EXTRA_INDEX, idx)
                    }
                    tab = MusicTab.NowPlaying
                },
            )
            MusicTab.Artists -> CollectionPane(
                groups = ui.tracks.groupBy { it.artist },
                subtitle = { list -> "${list.map { it.album }.distinct().size} album · ${list.size} tracks" },
                onPick = { track ->
                    val idx = ui.tracks.indexOf(track).coerceAtLeast(0)
                    MetroMusicService.send(context, MetroMusicService.ACTION_SELECT) {
                        putExtra(MetroMusicService.EXTRA_INDEX, idx)
                    }
                    tab = MusicTab.NowPlaying
                },
            )
            MusicTab.Playlists -> {
                val loved = ui.tracks.filter { it.id in ui.lovedIds }.ifEmpty { ui.tracks }
                CollectionPane(
                    groups = mapOf(
                        "favourites" to loved,
                        "night drive" to ui.tracks,
                    ),
                    subtitle = { list -> "${list.size} tracks" },
                    onPick = { track ->
                        val idx = ui.tracks.indexOf(track).coerceAtLeast(0)
                        MetroMusicService.send(context, MetroMusicService.ACTION_SELECT) {
                            putExtra(MetroMusicService.EXTRA_INDEX, idx)
                        }
                        tab = MusicTab.NowPlaying
                    },
                )
            }
        }
    }
}

@Composable
private fun NowPlayingPane(ui: PlayerUiState, accent: Color) {
    val context = LocalContext.current
    val track = ui.current
    val art = remember(track.id) { ArtCache.bitmapFor(track).asImageBitmap() }
    val loved = track.id in ui.lovedIds
    val frac = if (track.durationMs > 0) (ui.positionMs.toFloat() / track.durationMs).coerceIn(0f, 1f) else 0f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(212.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(accent),
        ) {
            Image(
                bitmap = art,
                contentDescription = track.album,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .background(Bg)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                BasicText(
                    text = "${track.album} · ${track.year}",
                    style = TextStyle(
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.4.sp,
                    ),
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                BasicText(
                    text = track.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        color = Color.White,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.8).sp,
                    ),
                )
                BasicText(
                    text = track.artist,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = Muted, fontSize = 16.sp),
                )
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clickable { MetroMusicService.send(context, MetroMusicService.ACTION_LOVE) },
                contentAlignment = Alignment.Center,
            ) {
                HeartGlyph(filled = loved, color = if (loved) accent else Color.White, modifier = Modifier.size(24.dp))
            }
        }

        Spacer(Modifier.height(16.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
                .pointerInput(track.id) {
                    detectTapGestures { offset ->
                        val p = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        MetroMusicService.send(context, MetroMusicService.ACTION_SEEK) {
                            putExtra(MetroMusicService.EXTRA_POS_MS, (track.durationMs * p).toLong())
                        }
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(TrackBg),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(frac)
                        .background(accent),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(formatMs(ui.positionMs), style = TextStyle(color = Subtle, fontSize = 13.sp))
            BasicText(formatMs(track.durationMs), style = TextStyle(color = Subtle, fontSize = 13.sp))
        }

        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clickable { MetroMusicService.send(context, MetroMusicService.ACTION_SHUFFLE) },
                contentAlignment = Alignment.Center,
            ) {
                ShuffleGlyph(if (ui.shuffle) accent else Color.White, Modifier.size(22.dp))
            }
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .border(2.dp, Color.White, CircleShape)
                    .clip(CircleShape)
                    .clickable { MetroMusicService.send(context, MetroMusicService.ACTION_PREV) },
                contentAlignment = Alignment.Center,
            ) {
                PrevGlyph(Modifier.size(20.dp))
            }
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(accent)
                    .clickable { MetroMusicService.send(context, MetroMusicService.ACTION_TOGGLE) },
                contentAlignment = Alignment.Center,
            ) {
                if (ui.playing) PauseGlyph(Modifier.size(28.dp)) else PlayGlyph(Modifier.size(28.dp))
            }
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .border(2.dp, Color.White, CircleShape)
                    .clip(CircleShape)
                    .clickable { MetroMusicService.send(context, MetroMusicService.ACTION_NEXT) },
                contentAlignment = Alignment.Center,
            ) {
                NextGlyph(Modifier.size(20.dp))
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clickable { MetroMusicService.send(context, MetroMusicService.ACTION_REPEAT) },
                contentAlignment = Alignment.Center,
            ) {
                RepeatGlyph(if (ui.repeat) accent else Color.White, Modifier.size(22.dp))
            }
        }

        Spacer(Modifier.height(22.dp))
        BasicText(
            text = "up next",
            style = TextStyle(color = Subtle, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
        )
        Spacer(Modifier.height(10.dp))
        val upNext = ui.tracks.indices.filter { it != ui.index }
        upNext.forEach { idx ->
            val t = ui.tracks[idx]
            val thumb = remember(t.id) { ArtCache.bitmapFor(t).asImageBitmap() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        MetroMusicService.send(context, MetroMusicService.ACTION_SELECT) {
                            putExtra(MetroMusicService.EXTRA_INDEX, idx)
                        }
                    }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Image(
                    bitmap = thumb,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(3.dp)),
                )
                Column(modifier = Modifier.weight(1f)) {
                    BasicText(
                        text = t.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(color = Color.White, fontSize = 17.sp),
                    )
                    BasicText(
                        text = t.artist,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(color = Subtle, fontSize = 13.sp),
                    )
                }
                BasicText(formatMs(t.durationMs), style = TextStyle(color = Subtle, fontSize = 13.sp))
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun CollectionPane(
    groups: Map<String, List<Track>>,
    subtitle: (List<Track>) -> String,
    onPick: (Track) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        groups.forEach { (name, items) ->
            val first = items.first()
            val art = remember(first.id) { ArtCache.bitmapFor(first).asImageBitmap() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(first) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Image(
                    bitmap = art,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(3.dp)),
                )
                Column(modifier = Modifier.weight(1f)) {
                    BasicText(
                        text = name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Light),
                    )
                    BasicText(
                        text = subtitle(items),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(color = Subtle, fontSize = 13.sp),
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%d:%02d", totalSec / 60, totalSec % 60)
}

@Composable
private fun HeartGlyph(filled: Boolean, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val p = Path().apply {
            moveTo(w * 0.50f, h * 0.84f)
            cubicTo(w * 0.14f, h * 0.60f, w * 0.10f, h * 0.30f, w * 0.28f, h * 0.20f)
            cubicTo(w * 0.40f, h * 0.14f, w * 0.48f, h * 0.24f, w * 0.50f, h * 0.30f)
            cubicTo(w * 0.52f, h * 0.24f, w * 0.60f, h * 0.14f, w * 0.72f, h * 0.20f)
            cubicTo(w * 0.90f, h * 0.30f, w * 0.86f, h * 0.60f, w * 0.50f, h * 0.84f)
            close()
        }
        if (filled) drawPath(p, color) else drawPath(p, color, style = Stroke(w * 0.08f))
    }
}

@Composable
private fun PlayGlyph(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val p = Path().apply {
            moveTo(w * 0.28f, h * 0.16f)
            lineTo(w * 0.84f, h * 0.50f)
            lineTo(w * 0.28f, h * 0.84f)
            close()
        }
        drawPath(p, Color.White)
    }
}

@Composable
private fun PauseGlyph(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(Color.White, Offset(w * 0.24f, h * 0.18f), androidx.compose.ui.geometry.Size(w * 0.18f, h * 0.64f))
        drawRect(Color.White, Offset(w * 0.58f, h * 0.18f), androidx.compose.ui.geometry.Size(w * 0.18f, h * 0.64f))
    }
}

@Composable
private fun PrevGlyph(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(Color.White, Offset(w * 0.18f, h * 0.20f), androidx.compose.ui.geometry.Size(w * 0.12f, h * 0.60f))
        val p = Path().apply {
            moveTo(w * 0.82f, h * 0.20f)
            lineTo(w * 0.34f, h * 0.50f)
            lineTo(w * 0.82f, h * 0.80f)
            close()
        }
        drawPath(p, Color.White)
    }
}

@Composable
private fun NextGlyph(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val p = Path().apply {
            moveTo(w * 0.18f, h * 0.20f)
            lineTo(w * 0.66f, h * 0.50f)
            lineTo(w * 0.18f, h * 0.80f)
            close()
        }
        drawPath(p, Color.White)
        drawRect(Color.White, Offset(w * 0.70f, h * 0.20f), androidx.compose.ui.geometry.Size(w * 0.12f, h * 0.60f))
    }
}

@Composable
private fun ShuffleGlyph(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.09f
        val st = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val p1 = Path().apply {
            moveTo(w * 0.12f, h * 0.28f); lineTo(w * 0.34f, h * 0.28f)
            lineTo(w * 0.66f, h * 0.72f); lineTo(w * 0.88f, h * 0.72f)
        }
        val p2 = Path().apply {
            moveTo(w * 0.12f, h * 0.72f); lineTo(w * 0.34f, h * 0.72f)
            lineTo(w * 0.66f, h * 0.28f); lineTo(w * 0.88f, h * 0.28f)
        }
        drawPath(p1, color, style = st)
        drawPath(p2, color, style = st)
    }
}

@Composable
private fun RepeatGlyph(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.09f
        val st = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val p1 = Path().apply {
            moveTo(w * 0.16f, h * 0.44f); lineTo(w * 0.16f, h * 0.28f); lineTo(w * 0.80f, h * 0.28f)
        }
        val p2 = Path().apply {
            moveTo(w * 0.84f, h * 0.56f); lineTo(w * 0.84f, h * 0.72f); lineTo(w * 0.20f, h * 0.72f)
        }
        drawPath(p1, color, style = st)
        drawPath(p2, color, style = st)
    }
}
