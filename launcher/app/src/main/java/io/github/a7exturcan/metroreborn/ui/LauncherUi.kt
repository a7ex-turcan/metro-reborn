package io.github.a7exturcan.metroreborn.ui

import android.Manifest
import android.content.ContentUris
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.a7exturcan.metroreborn.LauncherActivity
import io.github.a7exturcan.metroreborn.LauncherApp
import io.github.a7exturcan.metroreborn.data.AppEntry
import io.github.a7exturcan.metroreborn.data.Contact
import io.github.a7exturcan.metroreborn.data.Event
import io.github.a7exturcan.metroreborn.data.Keys
import io.github.a7exturcan.metroreborn.data.LiveBus
import io.github.a7exturcan.metroreborn.data.PhotoAccess
import io.github.a7exturcan.metroreborn.data.Role
import io.github.a7exturcan.metroreborn.data.TileKind
import io.github.a7exturcan.metroreborn.data.TileSize
import io.github.a7exturcan.metroreborn.data.TileSpec
import io.github.a7exturcan.metroreborn.data.ToggleKind
import io.github.a7exturcan.metroreborn.data.ToggleResult
import io.github.a7exturcan.metroreborn.data.nextSize
import io.github.a7exturcan.metroreborn.data.photoPermissions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A permission, with the words the explaining sheet uses before Android's own dialog. */
enum class Ask(val label: String, val heading: String, val body: String, val foot: String) {
    Notifications(
        "notifications", "show what's playing and what's unread",
        "metro reborn reads your notifications to show the song that is playing and unread counts on tiles. Nothing leaves your phone.",
        "Allow opens Android's notification access screen. Turn on metro reborn there.",
    ),
    Calendar(
        "calendar", "show your next event",
        "metro reborn reads your calendar to show what's next on this tile and on the stage. Nothing leaves your phone.",
        "Allow opens Android's own permission dialog.",
    ),
    Contacts(
        "contacts", "show your people",
        "metro reborn reads your contacts to show faces on the people tile and to find people in search. Nothing leaves your phone.",
        "Allow opens Android's own permission dialog.",
    ),
    Photos(
        "photos", "show your newest photos",
        "metro reborn reads your photos to show them on the photos tile and on the stage. Nothing leaves your phone.",
        "Allow opens Android's own permission dialog. You can pick only some photos.",
    ),
    Location(
        "location", "show the weather where you are",
        "metro reborn sends a rounded, approximate position to a weather service (Open-Meteo) to get the forecast. You can type a city in settings instead.",
        "Allow opens Android's own permission dialog.",
    ),
    Calls(
        "phone calls", "call from a tile",
        "metro reborn starts the call when you press a call button. The phone app takes over from there.",
        "Allow opens Android's own permission dialog.",
    ),
    DoNotDisturb(
        "do not disturb", "switch silent mode from a tile",
        "Android only lets an app silence the phone once it has do not disturb access. This is asked once.",
        "Allow opens Android's do not disturb access screen. Turn on metro reborn there.",
    ),
    SystemSettings(
        "system settings", "switch rotation and set brightness",
        "Android only lets an app change rotation and brightness once it may modify system settings. This is asked once.",
        "Allow opens Android's \"modify system settings\" screen. Turn on metro reborn there.",
    ),
}

enum class Overlay { None, Settings, FirstRun }

data class Undo(val tile: TileSpec, val index: Int, val name: String)

/** What a long press in the app list or search offers. */
sealed interface MenuTarget {
    data class App(val app: AppEntry) : MenuTarget
    data class Person(val contact: Contact) : MenuTarget
    data class Switch(val kind: ToggleKind) : MenuTarget
    data object EndButtons : MenuTarget
}

val LocalUi = staticCompositionLocalOf<LauncherUi> { error("LauncherUi not provided") }

/** Screen-level state and every action a tile, a row or a button can ask for. */
class LauncherUi(val app: LauncherApp, val activity: LauncherActivity, val scope: CoroutineScope) {
    val nav = Nav(scope)
    val store get() = app.store
    val feeds get() = app.feeds
    val apps get() = app.apps
    val toggles get() = app.toggles

    var editing by mutableStateOf(false)
    var lifted by mutableStateOf<String?>(null)
    var undo by mutableStateOf<Undo?>(null)
    var sheet by mutableStateOf<Ask?>(null)
    var menu by mutableStateOf<MenuTarget?>(null)
    var overlay by mutableStateOf(Overlay.None)
    var settingsPage by mutableStateOf(0)

    /** Bumped when Start should scroll back to the top (pressing home on Start). */
    var scrollTopSignal by mutableStateOf(0)

    /** TalkBack or Switch Access is running: the buttons at the end of Start show by themselves. */
    var assistiveTech by mutableStateOf(false)

    /** Which stage page a swipe that starts on a tile should open. */
    var stageFrom: StagePage? = null

    /** The stage pages that exist right now, kept up to date by the root. */
    var pages: List<StagePage> = emptyList()

    private var undoJob: Job? = null

    val layout: List<TileSpec> get() = store.prefs.value?.layout ?: emptyList()

    // ---- places ----

    fun goHome() {
        if (overlay == Overlay.Settings) overlay = Overlay.None
        menu = null
        sheet = null
        endEdit()
        if (nav.place == Place.Start && !nav.searching) scrollTopSignal++
        nav.home()
    }

    /** Back: closes the topmost thing. Returns false when there was nothing to close. */
    fun back(): Boolean {
        when {
            sheet != null -> sheet = null
            menu != null -> menu = null
            overlay == Overlay.Settings -> overlay = Overlay.None
            nav.searching -> nav.searching = false
            editing -> endEdit()
            nav.place != Place.Start -> nav.closeToStart()
            else -> return false
        }
        return true
    }

    fun openStage(pages: List<StagePage>, on: StagePage? = null) {
        if (pages.isEmpty()) return
        nav.page = pickPage(pages, on)
        nav.openStage()
    }

    /**
     * A swipe that starts on a tile with a stage page opens that page; otherwise now playing
     * while something plays, next up within two hours of an event, else the last page seen.
     */
    fun pickPage(pages: List<StagePage>, from: StagePage?): StagePage {
        if (from != null && from in pages) return from
        if (StagePage.NowPlaying in pages && LiveBus.media.value?.playing == true) return StagePage.NowPlaying
        val next = feeds.calendar.value.next
        if (StagePage.NextUp in pages && next != null && next.begin - System.currentTimeMillis() < 2 * 3600 * 1000L) return StagePage.NextUp
        val last = StagePage.entries.getOrNull(store.prefs.value?.lastStagePage ?: 0)
        return if (last != null && last in pages) last else pages.first()
    }

    fun rememberPage(page: StagePage) = store.edit { it[Keys.LastStagePage] = page.ordinal }

    // ---- launching ----

    fun launch(entry: AppEntry) {
        if (entry.isSelf) {
            openSettings()
            return
        }
        if (apps.launch(entry)) store.noteLaunch(entry.component)
    }

    fun openSettings(page: Int = 0) {
        endEdit()
        menu = null
        settingsPage = page
        overlay = Overlay.Settings
    }

    fun start(intent: Intent): Boolean = try {
        activity.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: Exception) {
        false
    }

    fun openCalendar(event: Event?) {
        if (event != null && start(Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.id))
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.begin)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end))
        ) return
        apps.launchRole(Role.Calendar)
    }

    fun openMusic() {
        val pkg = LiveBus.media.value?.pkg ?: store.prefs.value?.lastPlayed?.pkg
        if (pkg != null && apps.launchPackage(pkg)) return
        start(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC))
    }

    fun openPhotos(photo: Uri? = null) {
        if (photo != null) {
            if (start(Intent(Intent.ACTION_VIEW).setClassName("io.github.a7exturcan.metrophotos", "io.github.a7exturcan.metrophotos.PhotosActivity").setDataAndType(photo, "image/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))) return
            if (start(Intent(Intent.ACTION_VIEW).setDataAndType(photo, "image/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))) return
        }
        if (apps.launchPackage("io.github.a7exturcan.metrophotos")) return
        start(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY))
    }

    fun openPeople() {
        if (apps.launchPackage("io.github.a7exturcan.metropeople")) return
        if (!start(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CONTACTS))) {
            start(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI))
        }
    }

    fun openContact(c: Contact) {
        start(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.getLookupUri(c.id, c.lookupKey)))
    }

    /** The call button starts the call and the phone app takes over. */
    fun call(c: Contact) {
        if (!feeds.perms.value.calls) {
            pendingCall = c
            sheet = Ask.Calls
            return
        }
        val number = feeds.phoneNumber(c.id) ?: return openContact(c)
        val started = start(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null))) ||
            start(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))
        // The launcher can't read call history, so it keeps its own count for search.
        if (started) store.noteReached(c.lookupKey, call = true)
    }

    private var pendingCall: Contact? = null

    fun message(c: Contact) {
        val number = feeds.phoneNumber(c.id) ?: return openContact(c)
        if (start(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)))) store.noteReached(c.lookupKey, call = false)
    }

    fun webSearch(query: String) {
        if (!start(Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY, query))) {
            start(Intent(Intent.ACTION_VIEW, Uri.parse("https://duckduckgo.com/?q=" + Uri.encode(query))))
        }
    }

    fun join(event: Event) {
        event.joinUrl?.let { start(Intent(Intent.ACTION_VIEW, Uri.parse(it))) }
    }

    fun directions(event: Event) {
        start(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(event.place))))
    }

    fun toggle(kind: ToggleKind) {
        answer(toggles.tap(kind))
    }

    /** A slider position from 0 to 1. False when Android wants the one-time permission first. */
    fun setBrightness(level: Float): Boolean = answer(toggles.setBrightness(level))

    fun toggleAutoBrightness(): Boolean = answer(toggles.toggleAutoBrightness())

    /** Opens the explaining sheet when a switch needs its one-time permission. True when the switch went through. */
    private fun answer(result: ToggleResult): Boolean {
        when (result) {
            ToggleResult.NeedsDoNotDisturb -> sheet = Ask.DoNotDisturb
            ToggleResult.NeedsSystemSettings -> sheet = Ask.SystemSettings
            else -> return true
        }
        return false
    }

    // ---- tiles ----

    /** Tapping a tile outside its circles opens the app, or starts set-up when it can't show anything yet. */
    fun tapTile(spec: TileSpec) {
        val p = feeds.perms.value
        when (val k = spec.kind) {
            TileKind.Calendar -> if (!p.calendar) sheet = Ask.Calendar else openCalendar(feeds.calendar.value.next)
            TileKind.Weather -> when {
                // With a forecast to show, the tile opens the weather page on the stage.
                feeds.weather.value != null && StagePage.Weather in pages -> {
                    feeds.loadWeather(force = false)
                    openStage(pages, StagePage.Weather)
                }

                feeds.weather.value != null -> feeds.loadWeather(force = true)
                !p.location && store.prefs.value?.city.isNullOrBlank() -> sheet = Ask.Location
                else -> feeds.loadWeather(force = true)
            }

            TileKind.Music -> if (!p.notifications && LiveBus.media.value == null) sheet = Ask.Notifications else openMusic()
            TileKind.Photos -> if (p.photos == PhotoAccess.None) sheet = Ask.Photos else openPhotos()
            TileKind.People -> if (!p.contacts) sheet = Ask.Contacts else openPeople()
            is TileKind.Person -> feeds.allContacts.value.firstOrNull { it.lookupKey == k.lookupKey }?.let { openContact(it) }
            is TileKind.Toggle -> toggle(k.which)
            is TileKind.StdApp -> apps.roles.value[k.role]?.let { launch(it) } ?: apps.launchRole(k.role)
            is TileKind.App -> apps.find(k.component)?.let { launch(it) }
        }
    }

    fun beginEdit(liftId: String?) {
        editing = true
        lifted = liftId
    }

    fun endEdit() {
        editing = false
        lifted = null
    }

    fun unpin(id: String, name: String) {
        val list = layout
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return
        store.saveLayout(list.filterIndexed { n, _ -> n != i })
        lifted = null
        undo = Undo(list[i], i, name)
        undoJob?.cancel()
        undoJob = scope.launch {
            delay(4000)
            undo = null
        }
    }

    fun undoUnpin() {
        val u = undo ?: return
        val list = layout.toMutableList()
        list.add(u.index.coerceAtMost(list.size), u.tile)
        store.saveLayout(list)
        undo = null
        undoJob?.cancel()
    }

    fun resize(id: String, live: Boolean) {
        store.saveLayout(layout.map { if (it.id == id) it.copy(size = nextSize(it, live)) else it })
    }

    fun move(id: String, toIndex: Int) {
        val list = layout.toMutableList()
        val from = list.indexOfFirst { it.id == id }
        if (from < 0 || from == toIndex) return
        val t = list.removeAt(from)
        list.add(toIndex.coerceIn(0, list.size), t)
        store.saveLayout(list)
    }

    fun isPinned(kind: TileKind): Boolean = layout.any { it.id == kind.key }

    /** A new tile goes to the bottom of Start: medium if it has live content, otherwise small. */
    fun pin(kind: TileKind) {
        if (isPinned(kind)) return
        val size = when (kind) {
            is TileKind.Person -> TileSize.Medium
            TileKind.Calendar, TileKind.Weather, TileKind.Photos, TileKind.People -> TileSize.Medium
            TileKind.Music -> TileSize.Wide
            else -> TileSize.Small
        }
        store.saveLayout(layout + TileSpec(kind, size))
    }

    fun unpinKind(kind: TileKind) = store.saveLayout(layout.filter { it.id != kind.key })

    // ---- permissions ----

    /** The sheet's "allow": hand over to Android's own dialog or settings screen. */
    fun grant(ask: Ask) {
        sheet = null
        when (ask) {
            Ask.Notifications -> start(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                    Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                    android.content.ComponentName(activity, io.github.a7exturcan.metroreborn.data.NotificationListener::class.java).flattenToString(),
                ),
            ) || start(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))

            Ask.Calendar -> activity.request(arrayOf(Manifest.permission.READ_CALENDAR))
            Ask.Contacts -> activity.request(arrayOf(Manifest.permission.READ_CONTACTS))
            Ask.Photos -> activity.request(photoPermissions())
            Ask.Location -> activity.request(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION))
            Ask.Calls -> activity.request(arrayOf(Manifest.permission.CALL_PHONE)) {
                val c = pendingCall
                pendingCall = null
                if (c != null && feeds.perms.value.calls) call(c)
            }

            Ask.DoNotDisturb -> start(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            Ask.SystemSettings -> start(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${activity.packageName}")))
        }
    }

    /** "manage" in settings: Android's page for this app, where a permission can be taken back. */
    fun manage(ask: Ask) {
        when (ask) {
            Ask.Notifications, Ask.DoNotDisturb, Ask.SystemSettings -> grant(ask)
            else -> start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${activity.packageName}")))
        }
    }
}
