package io.github.a7exturcan.metroreborn.data

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Parcelable
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.KeyEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.os.BundleCompat
import androidx.palette.graphics.Palette
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

data class MediaState(
    val pkg: String,
    val title: String,
    val artist: String,
    val album: String,
    val art: ImageBitmap?,
    /** A vivid colour from the cover, or null when the cover has none. */
    val vivid: Color?,
    val playing: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val speed: Float,
    /** SystemClock.elapsedRealtime() when [positionMs] was true. */
    val positionAt: Long,
) {
    fun progress(now: Long = SystemClock.elapsedRealtime()): Float {
        if (durationMs <= 0) return 0f
        val pos = if (playing) positionMs + ((now - positionAt) * speed).toLong() else positionMs
        return (pos.toFloat() / durationMs).coerceIn(0f, 1f)
    }
}

/** What the notification listener publishes. The UI only reads these. */
object LiveBus {
    val media = MutableStateFlow<MediaState?>(null)

    /** Unread counts per package, from the notifications currently showing. */
    val counts = MutableStateFlow<Map<String, Int>>(emptyMap())

    /**
     * New messages per sender, from the chat notifications currently showing: who and how many,
     * never what they say. Keys come from [messageKeyForContact] and [messageKeyForName].
     */
    val messages = MutableStateFlow<Map<String, Int>>(emptyMap())
    val listenerConnected = MutableStateFlow(false)

    @Volatile
    var controller: MediaController? = null

    /** Set by the app so the service can remember the last song across restarts. */
    @Volatile
    var onSong: ((title: String, artist: String, pkg: String, art: Bitmap?) -> Unit)? = null

    fun playPause(context: Context) {
        val c = controller
        if (c != null) {
            if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause() else c.transportControls.play()
        } else {
            // Nothing is holding a session: ask Android to resume whatever played last.
            val am = context.getSystemService(AudioManager::class.java)
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY))
        }
    }

    fun next() = controller?.transportControls?.skipToNext()
    fun previous() = controller?.transportControls?.skipToPrevious()

    fun hasListenerAccess(context: Context): Boolean {
        // Ask the notification service itself; the old settings string can lag behind it.
        return try {
            context.getSystemService(NotificationManager::class.java)
                .isNotificationListenerAccessGranted(ComponentName(context, NotificationListener::class.java))
        } catch (_: Exception) {
            false
        }
    }
}

fun vividColour(bmp: Bitmap): Color? {
    val p = Palette.from(bmp).maximumColorCount(16).generate()
    val s = p.vibrantSwatch ?: p.lightVibrantSwatch ?: return null
    val hsl = s.hsl
    // Only a clearly saturated, reasonably bright colour counts as vivid.
    if (hsl[1] < 0.45f || hsl[2] < 0.25f) return null
    return Color(s.rgb)
}

class NotificationListener : NotificationListenerService() {
    private val handler = Handler(Looper.getMainLooper())
    private var sessions: MediaSessionManager? = null
    private var current: MediaController? = null
    private var lastArtKey: String? = null
    private var lastArt: ImageBitmap? = null
    private var lastVivid: Color? = null

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list -> pick(list ?: emptyList()) }

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onSessionDestroyed() = refreshSessions()
    }

    override fun onListenerConnected() {
        LiveBus.listenerConnected.value = true
        sessions = getSystemService(MediaSessionManager::class.java)
        try {
            sessions?.addOnActiveSessionsChangedListener(sessionsListener, ComponentName(this, NotificationListener::class.java), handler)
        } catch (_: SecurityException) {
        }
        refreshSessions()
        recount()
    }

    override fun onListenerDisconnected() {
        LiveBus.listenerConnected.value = false
        try {
            sessions?.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (_: Exception) {
        }
        current?.unregisterCallback(callback)
        current = null
        LiveBus.controller = null
        LiveBus.media.value = null
        LiveBus.counts.value = emptyMap()
        LiveBus.messages.value = emptyMap()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = recount()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = recount()

    private fun recount() {
        val active = try {
            activeNotifications ?: emptyArray()
        } catch (_: Exception) {
            emptyArray()
        }
        val counts = HashMap<String, Int>()
        val senders = HashMap<String, Int>()
        for (sbn in active) {
            val n = sbn.notification ?: continue
            if (!sbn.isClearable) continue
            if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) continue
            if (n.category == Notification.CATEGORY_TRANSPORT) continue
            counts[sbn.packageName] = (counts[sbn.packageName] ?: 0) + (if (n.number > 0) n.number else 1)
            try {
                countSenders(n, senders)
            } catch (_: Exception) {
                // A notification we can't unpack just isn't counted for a person.
            }
        }
        LiveBus.counts.value = counts
        LiveBus.messages.value = senders
    }

    /**
     * Adds this notification's new messages to their senders. Only the sender and the number of
     * messages are looked at; the text is never read. Group chats are left out: the person tile
     * is about messages from that one person.
     */
    private fun countSenders(n: Notification, into: HashMap<String, Int>) {
        val extras = n.extras ?: return
        if (extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION)) return
        fun add(key: String, count: Int) {
            into[key] = (into[key] ?: 0) + count
        }
        val bundles = BundleCompat.getParcelableArray(extras, Notification.EXTRA_MESSAGES, Parcelable::class.java)
        if (bundles != null && bundles.isNotEmpty()) {
            for (m in Notification.MessagingStyle.Message.getMessagesFromBundleArray(bundles)) {
                // No sender means the phone's owner wrote it.
                val sender = m.senderPerson ?: continue
                sender.name?.toString()?.takeIf { it.isNotBlank() }?.let { add(messageKeyForName(it), 1) }
                contactKey(sender.uri)?.let { add(messageKeyForContact(it), 1) }
            }
            return
        }
        // A chat app that doesn't list its messages: one conversation, titled with the sender.
        if (n.category != Notification.CATEGORY_MESSAGE) return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.takeIf { it.isNotBlank() } ?: return
        add(messageKeyForName(title), if (n.number > 0) n.number else 1)
    }

    /** The lookup key in a contact link such as content://com.android.contacts/contacts/lookup/KEY/12. */
    private fun contactKey(uri: String?): String? {
        if (uri.isNullOrBlank()) return null
        val u = Uri.parse(uri)
        if (u.scheme != "content" || u.authority != "com.android.contacts") return null
        val parts = u.pathSegments
        val i = parts.indexOf("lookup")
        return parts.getOrNull(i + 1)?.takeIf { i >= 0 && it.isNotBlank() }
    }

    private fun refreshSessions() {
        val list = try {
            sessions?.getActiveSessions(ComponentName(this, NotificationListener::class.java)) ?: emptyList()
        } catch (_: SecurityException) {
            emptyList()
        }
        pick(list)
    }

    private fun pick(list: List<MediaController>) {
        val best = list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list.firstOrNull()
        if (best?.sessionToken != current?.sessionToken) {
            current?.unregisterCallback(callback)
            current = best
            best?.registerCallback(callback, handler)
            LiveBus.controller = best
        }
        publish()
    }

    private fun publish() {
        val c = current
        val md = c?.metadata
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        if (c == null || md == null || title.isNullOrBlank()) {
            LiveBus.media.value = null
            return
        }
        val artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: ""
        val album = md.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        val key = "${c.packageName}|$title|$artist|$album"
        var songChanged = false
        var bmp: Bitmap? = null
        if (key != lastArtKey || lastArt == null) {
            bmp = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
                ?: loadUri(md.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI) ?: md.getString(MediaMetadata.METADATA_KEY_ART_URI))
            songChanged = key != lastArtKey
            lastArtKey = key
            lastArt = bmp?.asImageBitmap()
            lastVivid = bmp?.let { vividColour(it) }
        }
        val st = c.playbackState
        LiveBus.media.value = MediaState(
            pkg = c.packageName,
            title = title,
            artist = artist,
            album = album,
            art = lastArt,
            vivid = lastVivid,
            playing = st?.state == PlaybackState.STATE_PLAYING,
            positionMs = st?.position ?: 0L,
            durationMs = md.getLong(MediaMetadata.METADATA_KEY_DURATION),
            speed = st?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
            positionAt = st?.lastPositionUpdateTime?.takeIf { it > 0 } ?: SystemClock.elapsedRealtime(),
        )
        if (songChanged || bmp != null) LiveBus.onSong?.invoke(title, artist, c.packageName, bmp)
    }

    private fun loadUri(s: String?): Bitmap? {
        if (s.isNullOrBlank()) return null
        return try {
            contentResolver.openInputStream(Uri.parse(s))?.use { BitmapFactory.decodeStream(it) }
        } catch (_: Exception) {
            null
        }
    }
}

/** The cover of the last song, kept on disk for the "last played" tile. */
object LastArt {
    private fun file(context: Context) = File(context.filesDir, "last_art.png")

    fun save(context: Context, bmp: Bitmap) {
        try {
            val scaled = if (bmp.width > 512) Bitmap.createScaledBitmap(bmp, 512, 512 * bmp.height / bmp.width, true) else bmp
            file(context).outputStream().use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } catch (_: Exception) {
        }
    }

    fun load(context: Context): ImageBitmap? = try {
        val f = file(context)
        if (f.exists()) BitmapFactory.decodeFile(f.path)?.asImageBitmap() else null
    } catch (_: Exception) {
        null
    }
}
