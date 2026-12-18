package io.github.a7exturcan.metroreborn.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.a7exturcan.metroreborn.ui.theme.Accent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class WallpaperMode(val key: String) {
    None("none"), Behind("behind"), Through("through");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: None
    }
}

data class LastPlayed(val title: String, val artist: String, val pkg: String)

data class Prefs(
    val accent: Accent = Accent.Pink,
    val glass: Boolean = true,
    val wallpaper: WallpaperMode = WallpaperMode.None,
    val wallpaperUri: String? = null,
    val pageNowPlaying: Boolean = true,
    val pagePhotos: Boolean = true,
    val pageNextUp: Boolean = true,
    val pageWeather: Boolean = true,
    val stageColourFromArt: Boolean = true,
    val showArc: Boolean = true,
    val endButtons: Boolean = false,
    val firstRunDone: Boolean = false,
    val city: String = "",
    val lastStagePage: Int = 0,
    val layout: List<TileSpec> = DefaultLayout,
    val recents: List<String> = emptyList(),
    /** The last few things searched for, newest first. */
    val searches: List<String> = emptyList(),
    val lastPlayed: LastPlayed? = null,
    /** How often each person was called or messaged from the launcher, by contact lookup key. */
    val reached: Map<String, Reached> = emptyMap(),
)

/** Calls and messages started from the launcher. The launcher counts these itself: it can't read call history. */
data class Reached(val calls: Int = 0, val messages: Int = 0) {
    val total: Int get() = calls + messages
}

fun encodeReached(map: Map<String, Reached>): String =
    map.entries.joinToString("\n") { (key, r) -> "$key\t${r.calls}\t${r.messages}" }

fun decodeReached(text: String?): Map<String, Reached> {
    if (text.isNullOrBlank()) return emptyMap()
    val out = LinkedHashMap<String, Reached>()
    for (line in text.split('\n')) {
        val parts = line.split('\t')
        if (parts.size != 3 || parts[0].isEmpty()) continue
        out[parts[0]] = Reached(parts[1].toIntOrNull() ?: continue, parts[2].toIntOrNull() ?: continue)
    }
    return out
}

/** One more call or message to [key]. Only the 40 people reached most are kept. */
fun noted(map: Map<String, Reached>, key: String, call: Boolean): Map<String, Reached> {
    val now = map[key] ?: Reached()
    val next = if (call) now.copy(calls = now.calls + 1) else now.copy(messages = now.messages + 1)
    return (map - key + (key to next)).entries.sortedByDescending { it.value.total }.take(40).associate { it.key to it.value }
}

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore("launcher")

object Keys {
    val Accent = stringPreferencesKey("accent")
    val Glass = booleanPreferencesKey("glass")
    val Wallpaper = stringPreferencesKey("wallpaper")
    val WallpaperUri = stringPreferencesKey("wallpaper_uri")
    val PageNowPlaying = booleanPreferencesKey("page_now_playing")
    val PagePhotos = booleanPreferencesKey("page_photos")
    val PageNextUp = booleanPreferencesKey("page_next_up")
    val PageWeather = booleanPreferencesKey("page_weather")
    val StageColourFromArt = booleanPreferencesKey("stage_colour_art")
    val ShowArc = booleanPreferencesKey("show_arc")
    val EndButtons = booleanPreferencesKey("end_buttons")
    val FirstRunDone = booleanPreferencesKey("first_run_done")
    val City = stringPreferencesKey("city")
    val LastStagePage = intPreferencesKey("last_stage_page")
    val Layout = stringPreferencesKey("layout")
    val Recents = stringPreferencesKey("recents")
    val Searches = stringPreferencesKey("searches")
    val LastTitle = stringPreferencesKey("last_title")
    val LastArtist = stringPreferencesKey("last_artist")
    val LastPkg = stringPreferencesKey("last_pkg")
    val Reached = stringPreferencesKey("reached")
}

class Store(private val context: Context, private val scope: CoroutineScope) {
    /** Null until the first read finishes, so nothing draws with the wrong settings. */
    val prefs: StateFlow<Prefs?> = context.dataStore.data
        .map { p ->
            Prefs(
                accent = Accent.of(p[Keys.Accent]),
                glass = p[Keys.Glass] ?: true,
                wallpaper = WallpaperMode.of(p[Keys.Wallpaper]),
                wallpaperUri = p[Keys.WallpaperUri],
                pageNowPlaying = p[Keys.PageNowPlaying] ?: true,
                pagePhotos = p[Keys.PagePhotos] ?: true,
                pageNextUp = p[Keys.PageNextUp] ?: true,
                pageWeather = p[Keys.PageWeather] ?: true,
                stageColourFromArt = p[Keys.StageColourFromArt] ?: true,
                showArc = p[Keys.ShowArc] ?: true,
                endButtons = p[Keys.EndButtons] ?: false,
                firstRunDone = p[Keys.FirstRunDone] ?: false,
                city = p[Keys.City] ?: "",
                lastStagePage = p[Keys.LastStagePage] ?: 0,
                layout = decodeLayout(p[Keys.Layout]) ?: DefaultLayout,
                recents = p[Keys.Recents]?.split('\n')?.filter { it.isNotBlank() } ?: emptyList(),
                searches = p[Keys.Searches]?.split('\n')?.filter { it.isNotBlank() } ?: emptyList(),
                lastPlayed = p[Keys.LastTitle]?.let { LastPlayed(it, p[Keys.LastArtist] ?: "", p[Keys.LastPkg] ?: "") },
                reached = decodeReached(p[Keys.Reached]),
            )
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    fun edit(block: (MutablePreferences) -> Unit) {
        scope.launch { context.dataStore.edit { block(it) } }
    }

    fun saveLayout(tiles: List<TileSpec>) = edit { it[Keys.Layout] = encodeLayout(tiles) }

    fun noteSearch(query: String) {
        val q = query.trim()
        if (q.length < 2) return
        val now = prefs.value?.searches ?: emptyList()
        val next = (listOf(q) + now.filter { !it.equals(q, ignoreCase = true) }).take(4)
        edit { it[Keys.Searches] = next.joinToString("\n") }
    }

    /** A call or a message to this person was started from the launcher. */
    fun noteReached(lookupKey: String, call: Boolean) = edit {
        it[Keys.Reached] = encodeReached(noted(decodeReached(it[Keys.Reached]), lookupKey, call))
    }

    fun noteLaunch(component: String) {
        val now = prefs.value?.recents ?: emptyList()
        val next = (listOf(component) + now.filter { it != component }).take(8)
        edit { it[Keys.Recents] = next.joinToString("\n") }
    }
}
