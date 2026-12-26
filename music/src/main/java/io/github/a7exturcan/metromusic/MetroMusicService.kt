package io.github.a7exturcan.metromusic

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaMetadata
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.PI
import kotlin.math.sin

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val year: String,
    val durationMs: Long,
    val primaryColor: Int,
    val secondaryColor: Int,
    val chordHz: DoubleArray,
    val contentUri: Uri? = null,
)

data class PlayerUiState(
    val tracks: List<Track> = BuiltInTracks,
    val index: Int = 0,
    val playing: Boolean = false,
    val positionMs: Long = 84_000L,
    val shuffle: Boolean = false,
    val repeat: Boolean = false,
    val lovedIds: Set<String> = emptySet(),
) {
    val current: Track get() = tracks.getOrElse(index) { BuiltInTracks.first() }
}

val BuiltInTracks: List<Track> = listOf(
    Track(
        id = "glasshouse",
        title = "glasshouse",
        artist = "lumen drift",
        album = "night signals",
        year = "2026",
        durationMs = 232_000L,
        primaryColor = 0xFFE3007D.toInt(),
        secondaryColor = 0xFF1F4FE0.toInt(),
        chordHz = doubleArrayOf(220.0, 261.63, 329.63, 392.0),
    ),
    Track(
        id = "tidewater",
        title = "tidewater",
        artist = "lumen drift",
        album = "night signals",
        year = "2026",
        durationMs = 250_000L,
        primaryColor = 0xFF0A6E8A.toInt(),
        secondaryColor = 0xFF6A2BD9.toInt(),
        chordHz = doubleArrayOf(196.0, 246.94, 293.66, 369.99),
    ),
    Track(
        id = "small-hours",
        title = "small hours",
        artist = "vera okoro",
        album = "afterglow",
        year = "2025",
        durationMs = 207_000L,
        primaryColor = 0xFFB6E21E.toInt(),
        secondaryColor = 0xFF0A7A4F.toInt(),
        chordHz = doubleArrayOf(174.61, 220.0, 261.63, 329.63),
    ),
    Track(
        id = "neon-harbour",
        title = "neon harbour",
        artist = "dusk patrol",
        album = "meridian",
        year = "2026",
        durationMs = 264_000L,
        primaryColor = 0xFF6A2BD9.toInt(),
        secondaryColor = 0xFFE3007D.toInt(),
        chordHz = doubleArrayOf(164.81, 207.65, 246.94, 329.63),
    ),
)

object ArtCache {
    private val map = HashMap<String, Bitmap>()

    fun bitmapFor(track: Track): Bitmap = map.getOrPut(track.album + "|" + track.primaryColor) {
        val size = 512
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, size.toFloat(), size.toFloat(),
                track.primaryColor, track.secondaryColor, Shader.TileMode.CLAMP,
            )
        }
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bg)

        val tile = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x26FFFFFF }
        c.drawRect(36f, 36f, 224f, 224f, tile)
        c.drawRect(244f, 36f, 476f, 160f, tile)
        c.drawRect(244f, 180f, 476f, 476f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22000000 })

        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xDDFFFFFF.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 10f
        }
        c.drawCircle(256f, 256f, 128f, ring)
        c.drawCircle(256f, 256f, 44f, ring)

        val accentBar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = track.primaryColor }
        c.drawRect(36f, 420f, 224f, 476f, accentBar)
        bmp
    }
}

object MusicBus {
    val state = MutableStateFlow(PlayerUiState())
}

class MetroMusicService : Service() {
    private lateinit var session: MediaSession
    private val mainHandler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    @Volatile private var synthRunning = false
    private var synthThread: Thread? = null
    private var playStartElapsed = 0L
    private var playStartPosMs = 0L

    private val ticker = object : Runnable {
        override fun run() {
            val st = MusicBus.state.value
            if (st.playing) {
                val nowPos = (playStartPosMs + (SystemClock.elapsedRealtime() - playStartElapsed))
                    .coerceAtMost(st.current.durationMs)
                if (nowPos >= st.current.durationMs) {
                    if (st.repeat) {
                        seekTo(0L)
                    } else {
                        skipBy(1)
                    }
                } else {
                    MusicBus.state.value = st.copy(positionMs = nowPos)
                }
                mainHandler.postDelayed(this, 500L)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        scanDeviceMusic()
        createChannel()
        session = MediaSession(this, "MetroMusicSession").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = play()
                override fun onPause() = pause()
                override fun onSkipToNext() = skipBy(1)
                override fun onSkipToPrevious() = skipBy(-1)
                override fun onSeekTo(pos: Long) = seekTo(pos)
                override fun onStop() = pause()
            })
            isActive = true
        }
        publishSession()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY -> play()
            ACTION_PAUSE -> pause()
            ACTION_TOGGLE -> if (MusicBus.state.value.playing) pause() else play()
            ACTION_NEXT -> skipBy(1)
            ACTION_PREV -> skipBy(-1)
            ACTION_SELECT -> {
                val idx = intent.getIntExtra(EXTRA_INDEX, 0)
                selectTrack(idx, autoPlay = true)
            }
            ACTION_SEEK -> {
                val pos = intent.getLongExtra(EXTRA_POS_MS, 0L)
                seekTo(pos)
            }
            ACTION_LOVE -> {
                val cur = MusicBus.state.value
                val id = cur.current.id
                val next = if (id in cur.lovedIds) cur.lovedIds - id else cur.lovedIds + id
                MusicBus.state.value = cur.copy(lovedIds = next)
            }
            ACTION_SHUFFLE -> {
                val cur = MusicBus.state.value
                MusicBus.state.value = cur.copy(shuffle = !cur.shuffle)
            }
            ACTION_REPEAT -> {
                val cur = MusicBus.state.value
                MusicBus.state.value = cur.copy(repeat = !cur.repeat)
            }
            else -> publishSession()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopAudio()
        mainHandler.removeCallbacks(ticker)
        session.isActive = false
        session.release()
        super.onDestroy()
    }

    private fun scanDeviceMusic() {
        val found = ArrayList<Track>()
        runCatching {
            val proj = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.YEAR,
                MediaStore.Audio.Media.DURATION,
            )
            contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                proj,
                "${MediaStore.Audio.Media.IS_MUSIC} != 0",
                null,
                "${MediaStore.Audio.Media.TITLE} ASC",
            )?.use { c ->
                val colors = intArrayOf(0xFFE3007D.toInt(), 0xFF1F4FE0.toInt(), 0xFF6A2BD9.toInt(), 0xFF0A7A4F.toInt())
                var i = 0
                while (c.moveToNext() && found.size < 40) {
                    val id = c.getLong(0)
                    val title = c.getString(1)?.lowercase() ?: continue
                    val artist = c.getString(2)?.lowercase() ?: "unknown artist"
                    val album = c.getString(3)?.lowercase() ?: "singles"
                    val year = c.getString(4)?.takeIf { it.isNotBlank() && it != "0" } ?: "2026"
                    val dur = c.getLong(5).coerceAtLeast(30_000L)
                    found.add(
                        Track(
                            id = "ms-$id",
                            title = title,
                            artist = artist,
                            album = album,
                            year = year,
                            durationMs = dur,
                            primaryColor = colors[i % colors.size],
                            secondaryColor = colors[(i + 1) % colors.size],
                            chordHz = doubleArrayOf(220.0, 261.63, 329.63),
                            contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id),
                        ),
                    )
                    i++
                }
            }
        }
        val combined = if (found.isNotEmpty()) found + BuiltInTracks else BuiltInTracks
        MusicBus.state.value = MusicBus.state.value.copy(tracks = combined)
    }

    private fun selectTrack(index: Int, autoPlay: Boolean) {
        val cur = MusicBus.state.value
        val clamped = index.coerceIn(0, (cur.tracks.size - 1).coerceAtLeast(0))
        MusicBus.state.value = cur.copy(index = clamped, positionMs = 0L)
        playStartPosMs = 0L
        playStartElapsed = SystemClock.elapsedRealtime()
        if (autoPlay || cur.playing) {
            play()
        } else {
            publishSession()
        }
    }

    private fun skipBy(delta: Int) {
        val cur = MusicBus.state.value
        val n = cur.tracks.size.coerceAtLeast(1)
        val nextIdx = ((cur.index + delta) % n + n) % n
        selectTrack(nextIdx, autoPlay = cur.playing)
    }

    private fun seekTo(posMs: Long) {
        val cur = MusicBus.state.value
        val clamped = posMs.coerceIn(0L, cur.current.durationMs)
        playStartPosMs = clamped
        playStartElapsed = SystemClock.elapsedRealtime()
        MusicBus.state.value = cur.copy(positionMs = clamped)
        runCatching { mediaPlayer?.seekTo(clamped.toInt()) }
        publishSession()
    }

    private fun play() {
        val cur = MusicBus.state.value
        playStartPosMs = cur.positionMs
        playStartElapsed = SystemClock.elapsedRealtime()
        MusicBus.state.value = cur.copy(playing = true)
        startAudio(cur.current, cur.positionMs)
        mainHandler.removeCallbacks(ticker)
        mainHandler.postDelayed(ticker, 500L)
        publishSession()
        startForeground(NOTIF_ID, buildNotification())
    }

    private fun pause() {
        val cur = MusicBus.state.value
        val pos = if (cur.playing) {
            (playStartPosMs + (SystemClock.elapsedRealtime() - playStartElapsed)).coerceAtMost(cur.current.durationMs)
        } else {
            cur.positionMs
        }
        stopAudio()
        mainHandler.removeCallbacks(ticker)
        MusicBus.state.value = cur.copy(playing = false, positionMs = pos)
        publishSession()
        stopForeground(STOP_FOREGROUND_DETACH)
        getSystemService(NotificationManager::class.java)?.notify(NOTIF_ID, buildNotification())
    }

    private fun startAudio(track: Track, seekMs: Long) {
        stopAudio()
        val uri = track.contentUri
        if (uri != null) {
            runCatching {
                mediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build(),
                    )
                    setDataSource(this@MetroMusicService, uri)
                    prepare()
                    seekTo(seekMs.toInt().coerceAtLeast(0))
                    start()
                }
            }
            return
        }
        // Soft warm ambient chord synth for built-in demo tracks
        synthRunning = true
        val freqs = track.chordHz
        synthThread = Thread {
            val sr = 44100
            val minBuf = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
                .coerceAtLeast(4096)
            val at = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sr)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build(),
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull() ?: return@Thread
            val samples = ShortArray(2048)
            var frame = 0L
            runCatching {
                at.play()
                while (synthRunning) {
                    var i = 0
                    while (i < samples.size) {
                        val t = frame.toDouble() / sr
                        val lfo = 0.65 + 0.35 * sin(2.0 * PI * 0.25 * t)
                        var sumL = 0.0
                        var sumR = 0.0
                        for (k in freqs.indices) {
                            val f = freqs[k]
                            sumL += sin(2.0 * PI * f * t)
                            sumR += sin(2.0 * PI * (f + 0.35 * (k + 1)) * t)
                        }
                        val gain = 1400.0 * lfo / freqs.size
                        samples[i] = (sumL * gain).toInt().coerceIn(-32767, 32767).toShort()
                        samples[i + 1] = (sumR * gain).toInt().coerceIn(-32767, 32767).toShort()
                        frame++
                        i += 2
                    }
                    at.write(samples, 0, samples.size)
                }
            }
            runCatching { at.stop(); at.release() }
        }.apply { isDaemon = true; start() }
    }

    private fun stopAudio() {
        synthRunning = false
        synthThread?.interrupt()
        synthThread = null
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }

    private fun publishSession() {
        val st = MusicBus.state.value
        val track = st.current
        val art = ArtCache.bitmapFor(track)
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, track.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, track.artist)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, track.album)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, track.durationMs)
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art)
                .build(),
        )
        val actions = PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_SKIP_TO_NEXT or
            PlaybackState.ACTION_SKIP_TO_PREVIOUS or
            PlaybackState.ACTION_SEEK_TO
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .setState(
                    if (st.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    st.positionMs,
                    if (st.playing) 1f else 0f,
                    SystemClock.elapsedRealtime(),
                )
                .build(),
        )
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val ch = NotificationChannel(CHANNEL_ID, "Now Playing", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Metro Music playback controls"
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun buildNotification(): Notification {
        val st = MusicBus.state.value
        val track = st.current
        val openPi = PendingIntent.getActivity(
            this, 0,
            Intent(this, MusicActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        fun svcAction(req: Int, action: String) = PendingIntent.getService(
            this, req,
            Intent(this, MetroMusicService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val toggleIcon = if (st.playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val toggleTitle = if (st.playing) "Pause" else "Play"
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setLargeIcon(ArtCache.bitmapFor(track))
            .setContentTitle(track.title)
            .setContentText(track.artist)
            .setContentIntent(openPi)
            .setOngoing(st.playing)
            .addAction(Notification.Action.Builder(android.R.drawable.ic_media_previous, "Previous", svcAction(1, ACTION_PREV)).build())
            .addAction(Notification.Action.Builder(toggleIcon, toggleTitle, svcAction(2, ACTION_TOGGLE)).build())
            .addAction(Notification.Action.Builder(android.R.drawable.ic_media_next, "Next", svcAction(3, ACTION_NEXT)).build())
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2),
            )
            .build()
    }

    companion object {
        const val CHANNEL_ID = "metro_music_playback"
        const val NOTIF_ID = 7801
        const val ACTION_PLAY = "io.github.a7exturcan.metromusic.PLAY"
        const val ACTION_PAUSE = "io.github.a7exturcan.metromusic.PAUSE"
        const val ACTION_TOGGLE = "io.github.a7exturcan.metromusic.TOGGLE"
        const val ACTION_NEXT = "io.github.a7exturcan.metromusic.NEXT"
        const val ACTION_PREV = "io.github.a7exturcan.metromusic.PREV"
        const val ACTION_SELECT = "io.github.a7exturcan.metromusic.SELECT"
        const val ACTION_SEEK = "io.github.a7exturcan.metromusic.SEEK"
        const val ACTION_LOVE = "io.github.a7exturcan.metromusic.LOVE"
        const val ACTION_SHUFFLE = "io.github.a7exturcan.metromusic.SHUFFLE"
        const val ACTION_REPEAT = "io.github.a7exturcan.metromusic.REPEAT"
        const val EXTRA_INDEX = "index"
        const val EXTRA_POS_MS = "pos_ms"

        fun send(context: Context, action: String, block: Intent.() -> Unit = {}) {
            val i = Intent(context, MetroMusicService::class.java).setAction(action).apply(block)
            if (action == ACTION_PLAY || action == ACTION_TOGGLE || action == ACTION_SELECT) {
                context.startForegroundService(i)
            } else {
                context.startService(i)
            }
        }
    }
}
