package io.github.a7exturcan.metroreborn.ui.settings

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.a7exturcan.metroreborn.BuildConfig
import io.github.a7exturcan.metroreborn.R
import io.github.a7exturcan.metroreborn.data.Keys
import io.github.a7exturcan.metroreborn.data.LiveBus
import io.github.a7exturcan.metroreborn.data.PhotoAccess
import io.github.a7exturcan.metroreborn.data.Prefs
import io.github.a7exturcan.metroreborn.data.WallpaperMode
import io.github.a7exturcan.metroreborn.ui.Ask
import io.github.a7exturcan.metroreborn.ui.BigButton
import io.github.a7exturcan.metroreborn.ui.LauncherUi
import io.github.a7exturcan.metroreborn.ui.theme.Accent
import io.github.a7exturcan.metroreborn.ui.theme.Glyph
import io.github.a7exturcan.metroreborn.ui.theme.Glyphs
import io.github.a7exturcan.metroreborn.ui.theme.LocalAccent
import io.github.a7exturcan.metroreborn.ui.theme.Mr
import io.github.a7exturcan.metroreborn.ui.theme.MrText
import io.github.a7exturcan.metroreborn.ui.theme.Scale
import io.github.a7exturcan.metroreborn.ui.theme.mrStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

private val Pivots = listOf("look", "stage", "permissions", "about")

@Composable
fun Section(title: String) {
    MrText(title.uppercase(), 12f, Modifier.padding(top = 24.dp, bottom = 10.dp).semantics { heading() }, weight = 700, tracking = 1f, scale = Scale.Free)
}

/** The square Metro switch: an outline with a block that sits left or right. */
@Composable
fun MrSwitch(on: Boolean, modifier: Modifier = Modifier) {
    val accent = LocalAccent.current
    Box(
        modifier.size(40.dp, 20.dp).drawBehind {
            if (on) drawRect(accent)
            drawRect(Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            val k = 12.dp.toPx()
            val pad = 4.dp.toPx()
            drawRect(Color.White, topLeft = Offset(if (on) size.width - k - pad else pad, pad), size = Size(k, size.height - pad * 2))
        },
    )
}

@Composable
fun SwitchRow(title: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Switch
                stateDescription = if (on) "on" else "off"
            }
            .clickable(remember { MutableInteractionSource() }, indication = null) { onChange(!on) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            MrText(title, 17f, maxLines = 2, scale = Scale.Free)
            if (sub.isNotEmpty()) MrText(sub, 12f, color = Mr.TextDim, maxLines = 3, lineHeight = 1.35f, scale = Scale.Free)
        }
        MrSwitch(on)
    }
}

@Composable
fun SettingsScreen(ui: LauncherUi, prefs: Prefs, topInset: Dp, bottomInset: Dp) {
    val page = ui.settingsPage
    Box(Modifier.fillMaxSize().background(Mr.Bg), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize().imePadding().padding(top = topInset + 8.dp)) {
            MrText(
                "settings", 64f, Modifier.padding(start = 12.dp).semantics { heading() },
                weight = 200, tracking = -3f, lineHeight = 1f, scale = Scale.Fixed,
            )
            // Metro pivots: the page names in a row, the current one bright.
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 4.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Pivots.forEachIndexed { i, name ->
                    Box(
                        Modifier.heightIn(min = 44.dp).semantics {
                            role = Role.Tab
                            selected = i == page
                        }.clickable(remember { MutableInteractionSource() }, indication = null) { ui.settingsPage = i },
                        contentAlignment = Alignment.Center,
                    ) {
                        MrText(name, 26f, weight = 300, color = if (i == page) Color.White else Mr.Disabled, scale = Scale.Fixed)
                    }
                }
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = bottomInset + 24.dp),
            ) {
                when (page) {
                    0 -> LookPage(ui, prefs)
                    1 -> StagePagePrefs(ui, prefs)
                    2 -> PermissionsPage(ui, prefs)
                    else -> AboutPage()
                }
            }
        }
    }
}

@Composable
private fun LookPage(ui: LauncherUi, prefs: Prefs) {
    Section("accent")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Accent.entries.forEach { a ->
            val on = a == prefs.accent
            Box(
                Modifier
                    .size(48.dp)
                    .then(if (on) Modifier.border(2.dp, Color.White) else Modifier)
                    .padding(4.dp)
                    .background(a.color)
                    .semantics {
                        contentDescription = a.label
                        role = Role.RadioButton
                        selected = on
                    }
                    .clickable { ui.store.edit { it[Keys.Accent] = a.key } },
            )
        }
    }

    Section("tiles")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Choice("solid", !prefs.glass, Modifier.weight(1f)) { ui.store.edit { it[Keys.Glass] = false } }
        Choice("glass", prefs.glass, Modifier.weight(1f)) { ui.store.edit { it[Keys.Glass] = true } }
    }
    if (prefs.glass && prefs.wallpaper != WallpaperMode.Behind) {
        MrText("glass shows with the wallpaper behind tiles", 12f, Modifier.padding(top = 6.dp), color = Mr.TextDim, scale = Scale.Free)
    }

    Section("wallpaper")
    // No picture chosen yet: behind and through use the built-in panorama straight away, and
    // the previews show whichever picture is in use.
    val picture = rememberWallpaperThumb(ui, prefs.wallpaperUri)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WallpaperMode.entries.forEach { m ->
            val label = when (m) {
                WallpaperMode.None -> "none"
                WallpaperMode.Behind -> "behind tiles"
                WallpaperMode.Through -> "through tiles"
            }
            WallpaperChoice(m, label, m == prefs.wallpaper, picture, Modifier.weight(1f)) {
                ui.store.edit { it[Keys.Wallpaper] = m.key }
            }
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .heightIn(min = 60.dp)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .clickable(remember { MutableInteractionSource() }, indication = null) { ui.activity.pickWallpaper() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(44.dp).background(Mr.TileOff), contentAlignment = Alignment.Center) {
            if (picture != null) Image(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Glyph(Glyphs.Image, 20.dp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            MrText("choose image", 17f, scale = Scale.Free)
            MrText(
                if (prefs.wallpaperUri == null) "now: the built-in panorama" else "now: a picture you chose",
                13f, color = Mr.TextSoft, maxLines = 2, scale = Scale.Free,
            )
        }
    }

    Section("start")
    SwitchRow(
        "buttons at the end of Start",
        "stage, search and all apps. On by itself with TalkBack or Switch Access",
        prefs.endButtons,
    ) { v -> ui.store.edit { it[Keys.EndButtons] = v } }
}

@Composable
private fun Choice(label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(48.dp)
            .then(if (on) Modifier.background(Color.White) else Modifier.border(2.dp, Mr.Line))
            .semantics {
                role = Role.RadioButton
                selected = on
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MrText(label, 15f, weight = if (on) 600 else 400, color = if (on) Mr.Bg else Color.White, scale = Scale.Free)
    }
}

/** A small copy of the wallpaper in use, for the previews: the chosen picture, or the built-in panorama. */
@Composable
private fun rememberWallpaperThumb(ui: LauncherUi, uri: String?): ImageBitmap? {
    val thumb by produceState<ImageBitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            val chosen = uri?.let { ui.feeds.decodeSampled(Uri.parse(it), 200) }
            val bmp = chosen ?: BitmapFactory.decodeResource(
                ui.activity.resources, R.drawable.default_wallpaper,
                BitmapFactory.Options().apply { inSampleSize = 8 },
            )
            bmp?.asImageBitmap()
        }
    }
    return thumb
}

/** Draws [img] scaled to cover [frame], showing only the part of it that falls inside [window]. */
private fun DrawScope.drawCover(img: ImageBitmap, frame: Rect, window: Rect) {
    val scale = max(frame.width / img.width, frame.height / img.height)
    val left = frame.left - (img.width * scale - frame.width) / 2f
    val top = frame.top - (img.height * scale - frame.height) / 2f
    val x = ((window.left - left) / scale).toInt().coerceIn(0, img.width - 1)
    val y = ((window.top - top) / scale).toInt().coerceIn(0, img.height - 1)
    drawImage(
        img,
        srcOffset = IntOffset(x, y),
        srcSize = IntSize((window.width / scale).toInt().coerceIn(1, img.width - x), (window.height / scale).toInt().coerceIn(1, img.height - y)),
        dstOffset = IntOffset(window.left.roundToInt(), window.top.roundToInt()),
        dstSize = IntSize(window.width.roundToInt(), window.height.roundToInt()),
        filterQuality = FilterQuality.Medium,
    )
}

/** A little picture of four tiles showing what each wallpaper mode does, over the wallpaper in use. */
@Composable
private fun WallpaperChoice(mode: WallpaperMode, label: String, on: Boolean, picture: ImageBitmap?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val accent = LocalAccent.current
    Column(
        modifier.semantics {
            role = Role.RadioButton
            selected = on
        }.clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .drawBehind {
                    val tiles = listOf(Mr.Cobalt, Mr.Teal, accent, Mr.TileOff)
                    val whole = Rect(Offset.Zero, size)
                    val inset = 8.dp.toPx()
                    val gap = 3.dp.toPx()
                    val grid = Rect(inset, inset, size.width - inset, size.height - inset)
                    val cell = Size((grid.width - gap) / 2f, (grid.height - gap) / 2f)
                    drawRect(Mr.Bg)
                    // Behind: the picture fills the screen and the tiles sit on it as glass.
                    if (mode == WallpaperMode.Behind && picture != null) drawCover(picture, whole, whole)
                    for (i in 0 until 4) {
                        val at = Offset(grid.left + (i % 2) * (cell.width + gap), grid.top + (i / 2) * (cell.height + gap))
                        when {
                            mode == WallpaperMode.None -> drawRect(tiles[i], at, cell)
                            mode == WallpaperMode.Behind -> drawRect(tiles[i].copy(alpha = 0.72f), at, cell)
                            // Through: each tile is a window onto the one picture.
                            picture != null -> drawCover(picture, grid, Rect(at, cell))
                            else -> drawRect(Mr.TileOff, at, cell)
                        }
                    }
                }
                .border(2.dp, if (on) Color.White else Mr.Line),
        )
        MrText(label, 12f, scale = Scale.Free)
    }
}

@Composable
private fun StagePagePrefs(ui: LauncherUi, prefs: Prefs) {
    val accent = LocalAccent.current
    val media by LiveBus.media.collectAsStateWithLifecycle()
    Section("pages")
    SwitchRow("now playing", "when something is playing", prefs.pageNowPlaying) { v -> ui.store.edit { it[Keys.PageNowPlaying] = v } }
    SwitchRow("photos", "your newest photos", prefs.pagePhotos) { v -> ui.store.edit { it[Keys.PagePhotos] = v } }
    SwitchRow("next up", "your next event, from 2 hours before", prefs.pageNextUp) { v -> ui.store.edit { it[Keys.PageNextUp] = v } }
    SwitchRow("weather", "now, the next hours and 5 days", prefs.pageWeather) { v -> ui.store.edit { it[Keys.PageWeather] = v } }

    Section("stage colour")
    RadioRow("from the artwork", "when the cover has a vivid colour; otherwise the accent", prefs.stageColourFromArt, media?.vivid ?: Mr.Lime) {
        ui.store.edit { it[Keys.StageColourFromArt] = true }
    }
    RadioRow("always the accent", "", !prefs.stageColourFromArt, accent) {
        ui.store.edit { it[Keys.StageColourFromArt] = false }
    }

    Section("on start")
    SwitchRow("show the arc", "the blurred peek on the left edge", prefs.showArc) { v -> ui.store.edit { it[Keys.ShowArc] = v } }
}

@Composable
private fun RadioRow(title: String, sub: String, on: Boolean, swatch: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .semantics(mergeDescendants = true) {
                role = Role.RadioButton
                selected = on
            }
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(22.dp).border(2.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
            if (on) Box(Modifier.size(10.dp).background(Color.White, CircleShape))
        }
        Column(Modifier.weight(1f)) {
            MrText(title, 17f, scale = Scale.Free)
            if (sub.isNotEmpty()) MrText(sub, 12f, color = Mr.TextDim, maxLines = 3, lineHeight = 1.35f, scale = Scale.Free)
        }
        Box(Modifier.size(28.dp).background(swatch))
    }
}

@Composable
private fun PermissionsPage(ui: LauncherUi, prefs: Prefs) {
    val p by ui.feeds.perms.collectAsStateWithLifecycle()
    MrText(
        "What metro reborn can see, and what each one is for. Only the weather tile sends anything: a rough position, to get the forecast.",
        13f, Modifier.padding(top = 16.dp, bottom = 8.dp), color = Mr.TextDim, maxLines = 5, lineHeight = 1.4f, scale = Scale.Free,
    )
    PermRow(ui, Ask.Notifications, "now playing, unread counts", p.notifications, "allowed")
    PermRow(ui, Ask.Calendar, "calendar tile, next up", p.calendar, "allowed")
    PermRow(ui, Ask.Contacts, "people tile, search", p.contacts, "allowed")
    PermRow(ui, Ask.Photos, "photos tile and stage", p.photos != PhotoAccess.None, if (p.photos == PhotoAccess.Some) "some photos" else "allowed")
    PermRow(ui, Ask.Location, "weather", p.location, "approximate")
    if (!p.location) CityField(ui, prefs)
    PermRow(ui, Ask.Calls, "call from a tile", p.calls, "allowed")
    PermRow(ui, Ask.DoNotDisturb, "silent switch", p.doNotDisturb, "allowed")
    PermRow(ui, Ask.SystemSettings, "rotate, brightness", p.systemSettings, "allowed")
}

@Composable
private fun PermRow(ui: LauncherUi, ask: Ask, what: String, granted: Boolean, grantedWord: String) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            MrText(ask.label, 17f, scale = Scale.Free)
            MrText("$what · ${if (granted) grantedWord else "not yet"}", 12f, color = Mr.TextDim, maxLines = 2, scale = Scale.Free)
        }
        if (granted) {
            BigButton("manage", null, Color.White, Modifier.width(96.dp), height = 40.dp) { ui.manage(ask) }
        } else {
            BigButton("allow", Color.White, Mr.Bg, Modifier.width(96.dp), height = 40.dp) { ui.sheet = ask }
        }
    }
}

/** Without location, the weather tile can use a city typed here. */
@Composable
private fun CityField(ui: LauncherUi, prefs: Prefs) {
    var text by remember(prefs.city) { mutableStateOf(prefs.city) }
    val focus = LocalFocusManager.current
    val accent = LocalAccent.current
    fun save() {
        ui.store.edit { it[Keys.City] = text.trim() }
        focus.clearFocus()
        ui.feeds.weather.value = null
        ui.scope.let { ui.activity.window.decorView.postDelayed({ ui.feeds.loadWeather(force = true) }, 300) }
    }
    Column(Modifier.padding(bottom = 6.dp)) {
        MrText("or a city for the weather", 12f, Modifier.padding(bottom = 6.dp), color = Mr.TextDim, scale = Scale.Free)
        Row(
            Modifier.fillMaxWidth().height(48.dp).background(Mr.Surface).border(2.dp, Mr.Line).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (text.isEmpty()) MrText("city", 16f, color = Mr.TextDim, scale = Scale.Free)
                BasicTextField(
                    text, { text = it },
                    Modifier.fillMaxWidth().semantics { contentDescription = "City for the weather" },
                    singleLine = true, textStyle = mrStyle(16f, scale = Scale.Free), cursorBrush = SolidColor(accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                )
            }
            if (text.trim() != prefs.city) {
                Box(Modifier.heightIn(min = 44.dp).clickable { save() }, contentAlignment = Alignment.Center) {
                    MrText("save", 15f, Modifier.padding(start = 12.dp), weight = 600, scale = Scale.Free)
                }
            }
        }
    }
}

@Composable
private fun AboutPage() {
    Spacer(Modifier.height(16.dp))
    MrText("metro reborn", 24f, weight = 300, scale = Scale.Free)
    MrText("version ${BuildConfig.VERSION_NAME}", 13f, color = Mr.TextDim, scale = Scale.Free)
    MrText(
        "A modern take on Metro, the design language of Windows Phone and Zune: what matters sits on tiles, and what is happening now is one swipe away.",
        15f, Modifier.padding(top = 16.dp), color = Mr.TextSecond, maxLines = 8, lineHeight = 1.45f, scale = Scale.Free,
    )
    Section("credits")
    MrText("Weather data by Open-Meteo.com", 15f, maxLines = 2, scale = Scale.Free)
    MrText("Inter typeface by The Inter Project Authors, SIL Open Font License 1.1", 15f, Modifier.padding(top = 6.dp), maxLines = 3, lineHeight = 1.4f, scale = Scale.Free)
}
