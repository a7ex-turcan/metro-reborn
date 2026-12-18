package io.github.a7exturcan.metroreborn.data

import org.json.JSONArray
import org.json.JSONObject

enum class TileSize(val key: String, val cols: Int, val rows: Int) {
    Small("s", 1, 1),
    Medium("m", 2, 2),
    Wide("w", 4, 2);

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Small
    }
}

enum class ToggleKind(val key: String, val label: String) {
    Torch("torch", "torch"),
    Silent("silent", "silent"),
    Wifi("wifi", "wi-fi"),
    Rotate("rotate", "rotate");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key }
    }
}

/** The six jobs that get our own glyph and colour, whichever app on the phone does them. */
enum class Role(val key: String, val label: String) {
    Phone("phone", "phone"),
    Messages("messages", "messages"),
    Camera("camera", "camera"),
    Calendar("calendar", "calendar"),
    Mail("mail", "mail"),
    Settings("settings", "settings");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key }
    }
}

sealed interface TileKind {
    val key: String

    data object Calendar : TileKind { override val key = "calendar" }
    data object Weather : TileKind { override val key = "weather" }
    data object Music : TileKind { override val key = "music" }
    data object Photos : TileKind { override val key = "photos" }
    data object People : TileKind { override val key = "people" }
    data class Person(val lookupKey: String) : TileKind { override val key = "person:$lookupKey" }
    data class Toggle(val which: ToggleKind) : TileKind { override val key = "toggle:${which.key}" }
    data class StdApp(val role: Role) : TileKind { override val key = "role:${role.key}" }

    /** [component] is a flattened ComponentName. */
    data class App(val component: String) : TileKind { override val key = "app:$component" }

    companion object {
        fun parse(key: String): TileKind? = when {
            key == "calendar" -> Calendar
            key == "weather" -> Weather
            key == "music" -> Music
            key == "photos" -> Photos
            key == "people" -> People
            key.startsWith("person:") -> Person(key.removePrefix("person:"))
            key.startsWith("toggle:") -> ToggleKind.of(key.removePrefix("toggle:"))?.let { Toggle(it) }
            key.startsWith("role:") -> Role.of(key.removePrefix("role:"))?.let { StdApp(it) }
            key.startsWith("app:") -> App(key.removePrefix("app:"))
            else -> null
        }
    }
}

data class TileSpec(val kind: TileKind, val size: TileSize) {
    /** One tile per kind key, so the key doubles as a stable id. */
    val id: String get() = kind.key
}

/**
 * Sizes each kind may take, in the order resize steps through them.
 * [live] is whether a plain app tile has something to show at medium (an unread count).
 */
fun allowedSizes(kind: TileKind, live: Boolean = false): List<TileSize> = when (kind) {
    TileKind.Music, TileKind.Calendar, TileKind.Weather -> listOf(TileSize.Small, TileSize.Medium, TileSize.Wide)
    TileKind.Photos, TileKind.People -> listOf(TileSize.Medium, TileSize.Wide)
    is TileKind.Person -> listOf(TileSize.Small, TileSize.Medium)
    is TileKind.Toggle -> listOf(TileSize.Small)
    is TileKind.App, is TileKind.StdApp -> if (live) listOf(TileSize.Small, TileSize.Medium) else listOf(TileSize.Small)
}

fun nextSize(spec: TileSpec, live: Boolean): TileSize {
    val sizes = allowedSizes(spec.kind, live)
    val i = sizes.indexOf(spec.size)
    return sizes[(i + 1) % sizes.size]
}

/** What a fresh install shows: the Start from the designs. */
val DefaultLayout: List<TileSpec> = listOf(
    TileSpec(TileKind.Calendar, TileSize.Medium),
    TileSpec(TileKind.Weather, TileSize.Medium),
    TileSpec(TileKind.StdApp(Role.Phone), TileSize.Small),
    TileSpec(TileKind.StdApp(Role.Messages), TileSize.Small),
    TileSpec(TileKind.StdApp(Role.Mail), TileSize.Small),
    TileSpec(TileKind.StdApp(Role.Camera), TileSize.Small),
    TileSpec(TileKind.Music, TileSize.Wide),
    TileSpec(TileKind.Photos, TileSize.Medium),
    TileSpec(TileKind.People, TileSize.Medium),
    TileSpec(TileKind.StdApp(Role.Settings), TileSize.Small),
    TileSpec(TileKind.Toggle(ToggleKind.Torch), TileSize.Small),
    TileSpec(TileKind.Toggle(ToggleKind.Silent), TileSize.Small),
    TileSpec(TileKind.Toggle(ToggleKind.Wifi), TileSize.Small),
)

fun encodeLayout(tiles: List<TileSpec>): String {
    val a = JSONArray()
    tiles.forEach { a.put(JSONObject().put("k", it.kind.key).put("s", it.size.key)) }
    return a.toString()
}

fun decodeLayout(json: String?): List<TileSpec>? {
    if (json.isNullOrBlank()) return null
    return try {
        val a = JSONArray(json)
        val seen = HashSet<String>()
        buildList {
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val kind = TileKind.parse(o.getString("k")) ?: continue
                if (!seen.add(kind.key)) continue
                val size = TileSize.of(o.optString("s"))
                add(TileSpec(kind, if (size in allowedSizes(kind, live = true)) size else allowedSizes(kind).first()))
            }
        }
    } catch (_: Exception) {
        null
    }
}

data class Placed(val spec: TileSpec, val col: Int, val row: Int) {
    val cols: Int get() = spec.size.cols
    val rows: Int get() = spec.size.rows
}

data class Packing(val tiles: List<Placed>, val rows: Int, val holes: List<Pair<Int, Int>>)

/**
 * Lays tiles out in order on a grid of [columns], each in the first spot it fits, so the grid
 * packs upward. A cell stays empty only when no later tile fits it.
 */
fun pack(tiles: List<TileSpec>, columns: Int): Packing {
    val used = ArrayList<BooleanArray>()
    fun free(c: Int, r: Int, w: Int, h: Int): Boolean {
        for (y in r until r + h) {
            if (y >= used.size) continue
            for (x in c until c + w) if (used[y][x]) return false
        }
        return true
    }
    val out = ArrayList<Placed>(tiles.size)
    for (t in tiles) {
        val w = t.size.cols.coerceAtMost(columns)
        val h = t.size.rows
        var r = 0
        var done = false
        while (!done) {
            var c = 0
            while (c + w <= columns && !done) {
                if (free(c, r, w, h)) {
                    while (used.size < r + h) used.add(BooleanArray(columns))
                    for (y in r until r + h) for (x in c until c + w) used[y][x] = true
                    out.add(Placed(t, c, r))
                    done = true
                }
                c++
            }
            r++
        }
    }
    val holes = ArrayList<Pair<Int, Int>>()
    for (y in used.indices) for (x in 0 until columns) if (!used[y][x]) holes.add(x to y)
    return Packing(out, used.size, holes)
}
