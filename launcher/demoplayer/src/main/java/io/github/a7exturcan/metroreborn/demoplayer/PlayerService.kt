package io.github.a7exturcan.metroreborn.demoplayer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock

class Track(val title: String, val artist: String, val album: String, val seconds: Int, val back: Int, val shape: Int)

/** Made-up songs. The third cover is grey on purpose: the stage then falls back to the accent. */
val Tracks = listOf(
    Track("night drive", "the lanterns", "open roads", 222, 0xFF10131A.toInt(), 0xFF7CFC3A.toInt()),
    Track("paper boats", "mira vale", "low tide", 187, 0xFFE8542A.toInt(), 0xFFFFE2B8.toInt()),
    Track("static", "grey hours", "untitled", 254, 0xFF3A3A3A.toInt(), 0xFF9A9A9A.toInt()),
)

/**
 * Holds a media session that says a song is playing, moves its position along, and answers
 * play, pause, next, previous and seek. There is no sound.
 */
class PlayerService : Service() {
    private lateinit var session: MediaSession
    private val handler = Handler(Looper.getMainLooper())
    private var index = 0
    private var playing = true
    private var position = 0L
    private var positionAt = SystemClock.elapsedRealtime()

    private val tick = object : Runnable {
        override fun run() {
            if (playing && now() >= Tracks[index].seconds * 1000L) skip(1)
            handler.postDelayed(this, 1000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        session = MediaSession(this, "demo-player").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = setPlaying(true)
                override fun onPause() = setPlaying(false)
                override fun onSkipToNext() = skip(1)
                override fun onSkipToPrevious() = if (now() > 3000) seek(0) else skip(-1)
                override fun onSeekTo(pos: Long) = seek(pos)
                override fun onStop() = setPlaying(false)
            })
            setSessionActivity(
                PendingIntent.getActivity(this@PlayerService, 0, Intent(this@PlayerService, PlayerActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
            )
            isActive = true
        }
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("playback", "Playback", NotificationManager.IMPORTANCE_LOW))
        publish()
        handler.post(tick)
        current = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "toggle" -> setPlaying(!playing)
            "next" -> skip(1)
            "previous" -> skip(-1)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        session.release()
        current = null
        super.onDestroy()
    }

    private fun now(): Long = if (playing) position + (SystemClock.elapsedRealtime() - positionAt) else position

    private fun setPlaying(on: Boolean) {
        position = now()
        positionAt = SystemClock.elapsedRealtime()
        playing = on
        publish()
    }

    private fun seek(pos: Long) {
        position = pos.coerceIn(0, Tracks[index].seconds * 1000L)
        positionAt = SystemClock.elapsedRealtime()
        publish()
    }

    private fun skip(by: Int) {
        index = (index + by + Tracks.size) % Tracks.size
        position = 0
        positionAt = SystemClock.elapsedRealtime()
        publish()
    }

    val track get() = Tracks[index]
    val isPlaying get() = playing

    private fun publish() {
        val t = Tracks[index]
        val art = cover(t)
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, t.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, t.artist)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, t.album)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, t.seconds * 1000L)
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art)
                .build(),
        )
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_SEEK_TO,
                )
                .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, position, if (playing) 1f else 0f, positionAt)
                .build(),
        )
        val notification = Notification.Builder(this, "playback")
            .setSmallIcon(R.drawable.ic_demo)
            .setContentTitle(t.title)
            .setContentText(t.artist)
            .setLargeIcon(art)
            .setOngoing(playing)
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken))
            .build()
        startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        onChange?.invoke()
    }

    /** A flat cover: a colour, a ring and a bar. */
    private fun cover(t: Track): Bitmap {
        val size = 600
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(t.back)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = t.shape }
        p.style = Paint.Style.STROKE
        p.strokeWidth = 26f
        c.drawCircle(size / 2f, size * 0.44f, 150f, p)
        c.drawCircle(size / 2f, size * 0.44f, 70f, p)
        p.style = Paint.Style.FILL
        c.drawRect(90f, size - 130f, size - 90f, size - 100f, p)
        return bmp
    }

    companion object {
        var current: PlayerService? = null
        var onChange: (() -> Unit)? = null
    }
}
