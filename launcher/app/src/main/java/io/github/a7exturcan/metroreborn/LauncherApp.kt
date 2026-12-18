package io.github.a7exturcan.metroreborn

import android.app.Application
import io.github.a7exturcan.metroreborn.data.AppsRepository
import io.github.a7exturcan.metroreborn.data.Feeds
import io.github.a7exturcan.metroreborn.data.Keys
import io.github.a7exturcan.metroreborn.data.LastArt
import io.github.a7exturcan.metroreborn.data.LiveBus
import io.github.a7exturcan.metroreborn.data.Store
import io.github.a7exturcan.metroreborn.data.Toggles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Holds the few long-lived objects the launcher needs. No dependency injection framework. */
class LauncherApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    lateinit var store: Store
        private set
    lateinit var apps: AppsRepository
        private set
    lateinit var feeds: Feeds
        private set
    lateinit var toggles: Toggles
        private set

    override fun onCreate() {
        super.onCreate()
        store = Store(this, scope)
        apps = AppsRepository(this, scope)
        feeds = Feeds(this, scope, store)
        toggles = Toggles(this)
        // Remember the last song so the music tile has something to show when nothing plays.
        LiveBus.onSong = { title, artist, pkg, art ->
            store.edit {
                it[Keys.LastTitle] = title
                it[Keys.LastArtist] = artist
                it[Keys.LastPkg] = pkg
            }
            if (art != null) scope.launch(Dispatchers.IO) { LastArt.save(this@LauncherApp, art) }
        }
        // Notification access can arrive while the launcher is already on screen (Android binds
        // the listener a moment after the switch is flipped): read the permissions again then.
        scope.launch { LiveBus.listenerConnected.collect { feeds.refresh() } }
    }
}
