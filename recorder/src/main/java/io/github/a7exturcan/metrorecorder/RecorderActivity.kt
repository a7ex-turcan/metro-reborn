package io.github.a7exturcan.metrorecorder

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ln

private val Bg = Color(0xFF0B0B0C)
private val Surface = Color(0xFF1A1A1D)
private val Line = Color(0xFF26262A)
private val Muted = Color(0xFFA0A0A6)
private val Dim = Color(0xFF66666E)
private val RecRed = Color(0xFFE53935)

data class RecordingEntry(
    val file: File,
    val durationMs: Long,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val bookmarks: List<Long>,
)

private enum class RecPivot(val label: String) {
    Record("record"),
    Library("recordings"),
}

class RecorderActivity : ComponentActivity() {
    private var permTick by mutableIntStateOf(0)

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { permTick++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
        val autoRecord = intent?.getBooleanExtra("auto_record", false) == true
        setContent { MetroRecorderApp(permTick = permTick, autoRecord = autoRecord) }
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
private fun MetroRecorderApp(permTick: Int, autoRecord: Boolean) {
    val context = LocalContext.current
    val accent = rememberMetroAccent()

    var pivot by remember { mutableStateOf(RecPivot.Record) }
    var recording by remember { mutableStateOf(false) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var startWallMs by remember { mutableLongStateOf(0L) }
    var waveform by remember { mutableStateOf<List<Float>>(List(48) { 0.04f }) }
    var bookmarks by remember { mutableStateOf<List<Long>>(emptyList()) }
    var currentFile by remember { mutableStateOf<File?>(null) }
    var recorderRef by remember { mutableStateOf<MediaRecorder?>(null) }
    var statusText by remember { mutableStateOf("HAAC 48 kHz stereo MEMS ready") }

    var recordings by remember { mutableStateOf<List<RecordingEntry>>(emptyList()) }
    var refreshTick by remember { mutableIntStateOf(0) }

    var playingPath by remember { mutableStateOf<String?>(null) }
    var playPosMs by remember { mutableLongStateOf(0L) }
    var playerRef by remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopPlayback() {
        runCatching {
            playerRef?.stop()
            playerRef?.release()
        }
        playerRef = null
        playingPath = null
        playPosMs = 0L
    }

    fun startRecording() {
        if (recording) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            statusText = "microphone permission required"
            return
        }
        stopPlayback()
        val dir = recordingsDir(context)
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val out = File(dir, "HAAC_$ts.m4a")
        val mr = runCatching {
            MediaRecorder(context).apply {
                setAudioSource(MediaRecorder.AudioSource.CAMCORDER)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(48_000)
                setAudioChannels(2)
                setAudioEncodingBitRate(192_000)
                setOutputFile(out.absolutePath)
                prepare()
                start()
            }
        }.getOrElse { err ->
            // Fallback to MIC mono if CAMCORDER stereo route is busy
            runCatching {
                MediaRecorder(context).apply {
                    setAudioSource(MediaRecorder.AudioSource.MIC)
                    setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setAudioSamplingRate(48_000)
                    setAudioChannels(2)
                    setAudioEncodingBitRate(192_000)
                    setOutputFile(out.absolutePath)
                    prepare()
                    start()
                }
            }.getOrElse {
                statusText = "recorder error: ${err.message}"
                return
            }
        }
        recorderRef = mr
        currentFile = out
        startWallMs = System.currentTimeMillis()
        elapsedMs = 0L
        bookmarks = emptyList()
        waveform = List(48) { 0.06f }
        recording = true
        statusText = "recording · 48 kHz stereo AAC (192 kbps)"
    }

    fun stopRecording() {
        if (!recording) return
        recording = false
        val mr = recorderRef
        recorderRef = null
        runCatching {
            mr?.stop()
            mr?.release()
        }
        currentFile?.let { f ->
            if (bookmarks.isNotEmpty()) {
                saveBookmarks(context, f.name, bookmarks)
            }
            statusText = "saved ${f.name} (${formatDuration(elapsedMs)})"
        }
        refreshTick++
    }

    fun togglePlayback(entry: RecordingEntry) {
        if (playingPath == entry.file.absolutePath) {
            stopPlayback()
            return
        }
        stopPlayback()
        val mp = runCatching {
            MediaPlayer().apply {
                setDataSource(entry.file.absolutePath)
                prepare()
                setOnCompletionListener { stopPlayback() }
                start()
            }
        }.getOrNull() ?: return
        playerRef = mp
        playingPath = entry.file.absolutePath
        playPosMs = 0L
    }

    LaunchedEffect(permTick, refreshTick) {
        recordings = loadRecordings(context)
    }

    LaunchedEffect(autoRecord) {
        if (autoRecord) startRecording()
    }

    // Live amplitude + timer ticker while recording
    LaunchedEffect(recording) {
        while (recording) {
            elapsedMs = System.currentTimeMillis() - startWallMs
            val amp = runCatching { recorderRef?.maxAmplitude ?: 0 }.getOrDefault(0)
            // Log-compressed meter so quiet room speech & loud HAAC peaks both animate crisply
            val norm = if (amp <= 0) {
                0.05f
            } else {
                (ln(1.0 + amp.toDouble()) / ln(32768.0)).toFloat().coerceIn(0.06f, 1.0f)
            }
            waveform = (waveform.drop(1) + norm)
            delay(80L)
        }
    }

    // Playback progress ticker
    LaunchedEffect(playingPath) {
        while (playingPath != null) {
            playPosMs = runCatching { playerRef?.currentPosition?.toLong() ?: 0L }.getOrDefault(0L)
            delay(120L)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (recording) stopRecording()
            stopPlayback()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "VOICE RECORDER · HAAC STEREO",
                style = TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.6.sp),
            )
            if (recording) {
                Box(modifier = Modifier.background(RecRed).padding(horizontal = 8.dp, vertical = 3.dp)) {
                    BasicText("REC", style = TextStyle(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp))
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            RecPivot.entries.forEach { p ->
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
            RecPivot.Record -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        BasicText(
                            text = formatDuration(elapsedMs),
                            style = TextStyle(
                                color = if (recording) Color.White else Muted,
                                fontSize = 72.sp,
                                fontWeight = FontWeight.Thin,
                            ),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        BasicText(
                            text = statusText,
                            style = TextStyle(color = accent, fontSize = 13.sp),
                        )
                    }

                    // Live animated HAAC waveform canvas
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .background(Surface)
                            .border(1.dp, if (recording) accent else Line)
                            .padding(horizontal = 12.dp, vertical = 16.dp),
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val midY = size.height / 2f
                            drawLine(Color(0xFF2B2B31), Offset(0f, midY), Offset(size.width, midY), strokeWidth = 1f)
                            val count = waveform.size.coerceAtLeast(1)
                            val gap = 4f
                            val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
                            waveform.forEachIndexed { idx, v ->
                                val barH = (v * size.height * 0.90f).coerceAtLeast(4f)
                                val x = idx * (barW + gap)
                                drawRect(
                                    color = if (recording) accent else Color(0xFF3E3E46),
                                    topLeft = Offset(x, midY - barH / 2f),
                                    size = Size(barW, barH),
                                )
                            }
                        }
                    }

                    // Bookmarks strip
                    Column {
                        BasicText(
                            text = "BOOKMARKS (${bookmarks.size})",
                            style = TextStyle(color = Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (bookmarks.isEmpty()) {
                            BasicText(
                                text = "tap mark while recording to flag key moments",
                                style = TextStyle(color = Dim, fontSize = 13.sp),
                            )
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                bookmarks.takeLast(5).forEachIndexed { i, ts ->
                                    Box(
                                        modifier = Modifier
                                            .background(Surface)
                                            .border(1.dp, accent)
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                    ) {
                                        BasicText(
                                            "#${i + 1} ${formatDuration(ts)}",
                                            style = TextStyle(color = Color.White, fontSize = 12.sp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Sharp Metro transport controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1.4f)
                                .background(if (recording) RecRed else accent)
                                .clickable { if (recording) stopRecording() else startRecording() }
                                .padding(vertical = 18.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                text = if (recording) "STOP & SAVE" else "RECORD STEREO",
                                style = TextStyle(
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 1.4.sp,
                                ),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(Surface)
                                .border(1.dp, if (recording) accent else Line)
                                .clickable(enabled = recording) {
                                    bookmarks = bookmarks + elapsedMs
                                }
                                .padding(vertical = 18.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                text = "+ MARK",
                                style = TextStyle(
                                    color = if (recording) Color.White else Dim,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 1.4.sp,
                                ),
                            )
                        }
                    }
                }
            }

            RecPivot.Library -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                ) {
                    if (recordings.isEmpty()) {
                        item {
                            Column(modifier = Modifier.padding(top = 36.dp)) {
                                BasicText(
                                    "no recordings yet",
                                    style = TextStyle(color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Light),
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                BasicText(
                                    "Record stereo audio with the Lumia 950 XL HAAC MEMS microphones at 48 kHz AAC.",
                                    style = TextStyle(color = Muted, fontSize = 15.sp, lineHeight = 22.sp),
                                )
                            }
                        }
                    } else {
                        item { Spacer(modifier = Modifier.height(14.dp)) }
                        items(recordings, key = { it.file.absolutePath }) { entry ->
                            val isPlaying = playingPath == entry.file.absolutePath
                            val dateFmt = remember { SimpleDateFormat("MMM d · HH:mm", Locale.getDefault()) }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Surface)
                                    .border(1.dp, if (isPlaying) accent else Line)
                                    .clickable { togglePlayback(entry) }
                                    .padding(14.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        BasicText(
                                            text = entry.file.nameWithoutExtension,
                                            style = TextStyle(color = Color.White, fontSize = 17.sp),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        BasicText(
                                            text = "${formatDuration(if (isPlaying) playPosMs else entry.durationMs)} · ${entry.sizeBytes / 1024} KB · ${dateFmt.format(Date(entry.modifiedMs))}",
                                            style = TextStyle(color = if (isPlaying) accent else Muted, fontSize = 12.sp),
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .background(if (isPlaying) accent else Color(0xFF28282E))
                                                .clickable { togglePlayback(entry) }
                                                .padding(horizontal = 12.dp, vertical = 7.dp),
                                        ) {
                                            BasicText(
                                                if (isPlaying) "stop" else "play",
                                                style = TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .border(1.dp, Line)
                                                .clickable {
                                                    if (isPlaying) stopPlayback()
                                                    entry.file.delete()
                                                    refreshTick++
                                                }
                                                .padding(horizontal = 10.dp, vertical = 7.dp),
                                        ) {
                                            BasicText("del", style = TextStyle(color = Muted, fontSize = 12.sp))
                                        }
                                    }
                                }
                                if (entry.bookmarks.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    BasicText(
                                        text = "bookmarks: " + entry.bookmarks.joinToString(" · ") { formatDuration(it) },
                                        style = TextStyle(color = Dim, fontSize = 11.sp),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        item { Spacer(modifier = Modifier.height(24.dp)) }
                    }
                }
            }
        }
    }
}

private fun recordingsDir(context: Context): File {
    val pub = File(Environment.getExternalStorageDirectory(), "Recordings/MetroRecorder")
    if (pub.exists() || pub.mkdirs()) {
        if (pub.canWrite()) return pub
    }
    val ext = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
    return File(ext, "Recordings").apply { mkdirs() }
}

private fun loadRecordings(context: Context): List<RecordingEntry> {
    val dirs = listOfNotNull(
        File(Environment.getExternalStorageDirectory(), "Recordings/MetroRecorder"),
        File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir, "Recordings"),
    ).distinctBy { it.absolutePath }

    val files = dirs.flatMap { d ->
        d.listFiles { f -> f.isFile && (f.extension.equals("m4a", true) || f.extension.equals("aac", true) || f.extension.equals("wav", true)) }
            ?.toList().orEmpty()
    }.sortedByDescending { it.lastModified() }

    return files.map { f ->
        val dur = runCatching {
            val mmr = MediaMetadataRetriever()
            mmr.setDataSource(f.absolutePath)
            val d = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            mmr.release()
            d
        }.getOrDefault(0L)
        RecordingEntry(
            file = f,
            durationMs = dur,
            sizeBytes = f.length(),
            modifiedMs = f.lastModified(),
            bookmarks = loadBookmarks(context, f.name),
        )
    }
}

private fun saveBookmarks(context: Context, name: String, marks: List<Long>) {
    context.getSharedPreferences("metro_recorder_bm", Context.MODE_PRIVATE).edit()
        .putString(name, marks.joinToString(","))
        .apply()
}

private fun loadBookmarks(context: Context, name: String): List<Long> {
    val raw = context.getSharedPreferences("metro_recorder_bm", Context.MODE_PRIVATE)
        .getString(name, null) ?: return emptyList()
    return raw.split(",").mapNotNull { it.toLongOrNull() }
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", min, sec)
}
