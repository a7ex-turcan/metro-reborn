package io.github.a7exturcan.metroreborn.ui.search

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import java.util.Locale
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.a7exturcan.metroreborn.data.Contact
import io.github.a7exturcan.metroreborn.data.LiveBus
import io.github.a7exturcan.metroreborn.data.Prefs
import io.github.a7exturcan.metroreborn.data.TileKind
import io.github.a7exturcan.metroreborn.data.ToggleKind
import io.github.a7exturcan.metroreborn.data.WallpaperMode
import io.github.a7exturcan.metroreborn.data.fold
import io.github.a7exturcan.metroreborn.data.matchesWords
import io.github.a7exturcan.metroreborn.data.quickPeople
import io.github.a7exturcan.metroreborn.ui.Ask
import io.github.a7exturcan.metroreborn.ui.LauncherUi
import io.github.a7exturcan.metroreborn.ui.MenuTarget
import io.github.a7exturcan.metroreborn.ui.apps.AppMenu
import io.github.a7exturcan.metroreborn.ui.apps.MenuRow
import io.github.a7exturcan.metroreborn.ui.apps.MiniAppTile
import io.github.a7exturcan.metroreborn.ui.apps.scrollIntoView
import io.github.a7exturcan.metroreborn.ui.theme.Glyph
import io.github.a7exturcan.metroreborn.ui.theme.Glyphs
import io.github.a7exturcan.metroreborn.ui.theme.LocalAccent
import io.github.a7exturcan.metroreborn.ui.theme.Mr
import io.github.a7exturcan.metroreborn.ui.theme.MrText
import io.github.a7exturcan.metroreborn.ui.theme.Scale
import io.github.a7exturcan.metroreborn.ui.theme.mrStyle
import io.github.a7exturcan.metroreborn.ui.tiles.CircleButton
import io.github.a7exturcan.metroreborn.ui.tiles.Face
import io.github.a7exturcan.metroreborn.ui.tiles.LocalWallpaper
import io.github.a7exturcan.metroreborn.ui.tiles.TileShape
import io.github.a7exturcan.metroreborn.ui.tiles.cutAtStatusBar
import io.github.a7exturcan.metroreborn.ui.theme.currentLocale
import kotlin.math.abs
import kotlin.math.roundToInt

private class Action(
    val label: String,
    /** Other words that find this action. */
    val words: String,
    val glyph: String,
    val state: String,
    val on: Boolean = false,
    val pin: MenuTarget? = null,
    /** A person's row shows their face instead of a glyph. */
    val face: Contact? = null,
    val run: () -> Unit,
)

@Composable
private fun SectionTitle(text: String) {
    MrText(text, 15f, Modifier.semantics { heading() }, weight = 600, color = Mr.TextDim, scale = Scale.Free)
}

/** A row with a circle on the left: a quick action, the web row, or a hint. [leading] replaces the circle. */
@Composable
private fun ActionRow(
    glyph: String,
    label: String,
    state: String,
    on: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    star: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
) {
    val accent = LocalAccent.current
    @OptIn(ExperimentalFoundationApi::class)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (state.isNotEmpty()) stateDescription = state
            }
            .combinedClickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick, onLongClick = onLongClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (leading != null) {
            leading()
        } else {
            Box(
                Modifier.size(44.dp).background(if (on) accent else Color.Transparent, CircleShape).border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(glyph, 18.dp, stroke = 2f)
            }
        }
        MrText(label, 17f, Modifier.weight(1f), weight = 300, scale = Scale.Free)
        if (state.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (star) Glyph(Glyphs.Star, 14.dp, filled = true)
                MrText(state, 13f, color = Mr.TextSoft, scale = Scale.Free)
            }
        }
    }
}

/**
 * Brightness is a slider, not a switch: the row fills to the level, a drag across it sets the
 * level, and a tap switches automatic brightness on and off.
 */
@Composable
private fun BrightnessRow(ui: LauncherUi) {
    val accent = LocalAccent.current
    val level by ui.toggles.brightness.collectAsStateWithLifecycle()
    val auto by ui.toggles.autoBrightness.collectAsStateWithLifecycle()
    var dragging by remember { mutableStateOf(false) }
    var dragLevel by remember { mutableFloatStateOf(0f) }
    val shown = if (dragging) dragLevel else level / 100f
    val percent = (shown * 100).roundToInt()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clipToBounds()
                .background(Mr.Surface)
                .drawWithContent {
                    drawRect(accent.copy(alpha = 0.45f), size = Size(size.width * shown, size.height))
                    drawContent()
                    if (dragging) {
                        // A knob under the finger, only while it moves.
                        val at = Offset(size.width * shown, size.height / 2f)
                        drawCircle(Color.White.copy(alpha = 0.35f), 20.dp.toPx(), at)
                        drawCircle(Color.White, 19.dp.toPx(), at, style = Stroke(2.dp.toPx()))
                    }
                }
                .semantics(mergeDescendants = true) {
                    contentDescription = "Brightness"
                    stateDescription = if (auto) "automatic" else "$percent percent"
                    progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f)
                    setProgress { v -> ui.setBrightness(v) }
                    onClick(if (auto) "switch automatic brightness off" else "switch automatic brightness on") { ui.toggleAutoBrightness() }
                }
                .pointerInput(Unit) {
                    val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        var along = false
                        try {
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) {
                                    if (along) {
                                        ch.consume()
                                    } else if (!ch.isConsumed && (ch.position - down.position).getDistance() < slop) {
                                        ui.toggleAutoBrightness()
                                        ch.consume()
                                    }
                                    break
                                }
                                if (!along) {
                                    val dx = ch.position.x - down.position.x
                                    val dy = ch.position.y - down.position.y
                                    if (abs(dx) < slop && abs(dy) < slop) continue
                                    // Up and down scrolls the results; only a move along the row sets the level.
                                    if (abs(dy) > abs(dx)) break
                                    along = true
                                }
                                val to = (ch.position.x / size.width).coerceIn(0f, 1f)
                                // The first time, Android wants its permission: the sheet explains and the drag ends.
                                if (!ui.setBrightness(to)) break
                                dragLevel = to
                                dragging = true
                                ch.consume()
                            }
                        } finally {
                            dragging = false
                        }
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(44.dp).border(2.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
                    Glyph(Glyphs.Sun, 20.dp, stroke = 2f)
                }
                MrText("brightness", 17f, Modifier.weight(1f), scale = Scale.Free)
                MrText(if (auto && !dragging) "auto" else "$percent%", 15f, scale = Scale.Free)
            }
        }
        MrText(
            if (auto) "drag across the row to set · tap to switch automatic off" else "drag across the row to set · tap for automatic",
            13f, color = Mr.TextDim, maxLines = 2, scale = Scale.Free,
        )
    }
}

/**
 * Search over everything on the phone: apps, people, and the switches. Nothing is sent anywhere
 * unless the "search the web" row is pressed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Search(ui: LauncherUi, prefs: Prefs, topInset: Dp, bottomInset: Dp) {
    val accent = LocalAccent.current
    val apps by ui.apps.apps.collectAsStateWithLifecycle()
    val contacts by ui.feeds.allContacts.collectAsStateWithLifecycle()
    val perms by ui.feeds.perms.collectAsStateWithLifecycle()
    val media by LiveBus.media.collectAsStateWithLifecycle()
    val torch by ui.toggles.torch.collectAsStateWithLifecycle()
    val silent by ui.toggles.silent.collectAsStateWithLifecycle()
    val wifi by ui.toggles.wifi.collectAsStateWithLifecycle()
    val rotate by ui.toggles.rotate.collectAsStateWithLifecycle()
    val wallpaper = LocalWallpaper.current
    val seeThrough = wallpaper?.image != null && wallpaper.mode == WallpaperMode.Behind
    var query by remember { mutableStateOf("") }
    val scroll = rememberScrollState()
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val q = remember(query) { fold(query.trim()) }

    LaunchedEffect(Unit) {
        ui.toggles.read()
        focus.requestFocus()
    }

    fun close() {
        keyboard?.hide()
        ui.menu = null
        ui.nav.searching = false
    }

    fun done(block: () -> Unit) {
        ui.store.noteSearch(query)
        block()
        close()
    }

    fun onOff(b: Boolean) = if (b) "on" else "off"

    val switches = listOf(
        Action("torch", "torch flashlight light", Glyphs.Torch, onOff(torch), torch, MenuTarget.Switch(ToggleKind.Torch)) { ui.toggle(ToggleKind.Torch) },
        Action("silent mode", "silent mode sound mute quiet", Glyphs.Silent, onOff(silent), silent, MenuTarget.Switch(ToggleKind.Silent)) { ui.toggle(ToggleKind.Silent) },
        // Wi-fi opens Android's panel: the arrow says so.
        Action("wi-fi", "wi-fi wifi internet network", Glyphs.Wifi, onOff(wifi) + " ↗", false, MenuTarget.Switch(ToggleKind.Wifi)) { ui.toggle(ToggleKind.Wifi) },
    )
    val more = listOf(
        Action("rotate", "rotate rotation screen orientation", Glyphs.Rotate, onOff(rotate), rotate, MenuTarget.Switch(ToggleKind.Rotate)) { ui.toggle(ToggleKind.Rotate) },
    )
    val locale = currentLocale()
    // Up to two people: starred first, then whoever is called or messaged most from the launcher,
    // which it counts itself. Each row offers what is done most with that person.
    val people = quickPeople(contacts, prefs.reached, 2).map { c ->
        val reached = prefs.reached[c.lookupKey]
        val message = reached != null && reached.messages > reached.calls
        val first = c.name.substringBefore(' ').lowercase(locale)
        Action(
            if (message) "message $first" else "call $first", "call phone message text ${c.name}",
            if (message) Glyphs.Chat else Glyphs.Phone, if (c.starred) "starred" else "often, from here",
            pin = MenuTarget.Person(c), face = c,
        ) { done { if (message) ui.message(c) else ui.call(c) } }
    }
    // Brightness is a slider with a row of its own, shown only when it is asked for.
    val brightnessFound = q.isNotEmpty() && listOf("brightness", "screen", "display").any { it.startsWith(q) }
    val lastSong = media?.let { it.artist.ifBlank { it.title } } ?: prefs.lastPlayed?.let { it.artist.ifBlank { it.title } }
    val play = lastSong?.let {
        Action("play ${it.lowercase(locale)}","play music $it ${media?.title ?: prefs.lastPlayed?.title ?: ""}", Glyphs.Play, "") { LiveBus.playPause(ui.activity) }
    }
    val all = switches + people + listOfNotNull(play) + more

    val foundApps = if (q.isEmpty()) emptyList() else apps.filter { matchesWords(it.folded, q) }.take(8)
    val foundPeople = if (q.isEmpty()) emptyList() else contacts.filter { matchesWords(fold(it.name), q) }.take(5)
    val mathResult = remember(query) { evalMathExpression(query) }
    val metroSettingsHits = remember(q) {
        if (q.isEmpty()) emptyList()
        else MetroSettingShortcut.All.filter { s ->
            s.words.split(' ').any { fold(it).startsWith(q) } || fold(s.label).contains(q)
        }.take(4)
    }
    val actions = if (q.isEmpty()) switches + people + listOfNotNull(play) else all.filter { a -> a.words.split(' ').any { fold(it).startsWith(q) } }
    val nothing = q.isNotEmpty() && mathResult == null && metroSettingsHits.isEmpty() && foundApps.isEmpty() && foundPeople.isEmpty() && actions.isEmpty() && !brightnessFound

    Box(
        Modifier
            .fillMaxSize()
            .background(if (seeThrough) Mr.Bg.copy(alpha = 0.82f) else Mr.Bg)
            .clickable(remember { MutableInteractionSource() }, indication = null) { ui.menu = null },
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = 480.dp)
                .fillMaxSize()
                .imePadding()
                .cutAtStatusBar(topInset) { scroll.value > 0 }
                .verticalScroll(scroll)
                .padding(start = 16.dp, end = 16.dp, top = topInset + 10.dp, bottom = bottomInset + 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier.weight(1f).height(48.dp).background(Mr.Surface).border(2.dp, accent).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Glyph(Glyphs.Search, 20.dp, color = Mr.TextSoft, stroke = 2f)
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) MrText("search everything", 16f, color = Mr.TextDim, scale = Scale.Free)
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "Search everything" },
                            singleLine = true,
                            textStyle = mrStyle(16f, scale = Scale.Free),
                            cursorBrush = SolidColor(accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                // Enter opens the best match, or the web when the phone has nothing.
                                when {
                                    foundApps.isNotEmpty() -> done { ui.launch(foundApps.first()) }
                                    foundPeople.isNotEmpty() -> done { ui.openContact(foundPeople.first()) }
                                    q.isNotEmpty() -> done { ui.webSearch(query.trim()) }
                                }
                            }),
                        )
                    }
                }
                Box(Modifier.heightIn(min = 48.dp).clickable(remember { MutableInteractionSource() }, indication = null) { close() }, contentAlignment = Alignment.Center) {
                    MrText("cancel", 15f, scale = Scale.Free)
                }
            }

            if (q.isEmpty() && prefs.searches.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("recent")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        prefs.searches.forEach { c ->
                            Box(
                                Modifier.heightIn(min = 40.dp).border(2.dp, Mr.Line).clickable { query = c }.padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                MrText(c, 15f, scale = Scale.Free)
                            }
                        }
                    }
                }
            }

            if (nothing) {
                MrText("nothing on your phone for “${query.trim()}”", 17f, weight = 300, maxLines = 3, scale = Scale.Free)
            }

            if (mathResult != null) {
                var copied by remember(mathResult) { mutableStateOf(false) }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Mr.Surface)
                        .border(2.dp, accent)
                        .clickable {
                            val cm = ui.activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("metro-calc", mathResult))
                            copied = true
                        }
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MrText(if (copied) "COPIED TO CLIPBOARD" else "CALCULATOR · TAP TO COPY", 11f, weight = 700, tracking = 1f, color = accent, scale = Scale.Free)
                    MrText("= $mathResult", 34f, weight = 200, scale = Scale.Free)
                }
            }

            if (metroSettingsHits.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionTitle("settings")
                    metroSettingsHits.forEach { hit ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .semantics(mergeDescendants = true) { role = Role.Button }
                                .clickable(remember { MutableInteractionSource() }, indication = null) {
                                    done {
                                        runCatching {
                                            if (hit.page == "setup") {
                                                val i = Intent().setClassName(
                                                    "io.github.a7exturcan.metrosetup",
                                                    "io.github.a7exturcan.metrosetup.SetupActivity",
                                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                ui.activity.startActivity(i)
                                            } else {
                                                val i = Intent().setClassName(
                                                    "io.github.a7exturcan.metrosettings",
                                                    "io.github.a7exturcan.metrosettings.SettingsActivity",
                                                ).putExtra("page", hit.page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                ui.activity.startActivity(i)
                                            }
                                        }
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(Modifier.size(40.dp).background(accent), contentAlignment = Alignment.Center) {
                                Glyph(Glyphs.Settings, 20.dp, stroke = 1.8f)
                            }
                            Column(Modifier.weight(1f)) {
                                MrText(hit.label, 18f, weight = 300, scale = Scale.Free)
                                MrText(hit.subtitle, 12f, color = Mr.TextDim, scale = Scale.Free)
                            }
                        }
                    }
                }
            }

            foundPeople.firstOrNull()?.let { top -> TopPerson(ui, top, onUse = { done(it) }) }

            if (foundApps.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("apps")
                    foundApps.chunked(4).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (i in 0 until 4) {
                                val app = row.getOrNull(i)
                                if (app == null) Box(Modifier.weight(1f)) else {
                                    MiniAppTile(app, { done { ui.launch(app) } }, { ui.menu = MenuTarget.App(app) }, Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    (ui.menu as? MenuTarget.App)?.let { AppMenu(ui, it.app) }
                }
            }

            if (foundPeople.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionTitle("people")
                    foundPeople.drop(1).forEach { c ->
                        ActionRow(Glyphs.Person, c.name.lowercase(locale),"", false, { done { ui.openContact(c) } }, { ui.menu = MenuTarget.Person(c) })
                    }
                }
            }

            if (actions.isNotEmpty() || brightnessFound) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.padding(bottom = 6.dp)) { SectionTitle(if (q.isEmpty()) "quick actions" else "actions") }
                    actions.forEach { a ->
                        val face = a.face
                        ActionRow(
                            a.glyph, a.label, a.state, a.on, a.run, a.pin?.let { target -> { ui.menu = target } },
                            star = face?.starred == true,
                            leading = face?.let { c -> { Face(c, ui.feeds, 44.dp, Modifier.size(44.dp).clip(CircleShape), 17f) } },
                        )
                    }
                    if (brightnessFound) Box(Modifier.padding(top = 6.dp)) { BrightnessRow(ui) }
                }
            }

            if (brightnessFound) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionTitle("settings")
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .semantics(mergeDescendants = true) { role = Role.Button }
                            .clickable(remember { MutableInteractionSource() }, indication = null) {
                                done { ui.toggles.open(Settings.ACTION_DISPLAY_SETTINGS) }
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(3.dp)).background(Mr.Line), contentAlignment = Alignment.Center) {
                            Glyph(Glyphs.Settings, 22.dp, stroke = 1.75f)
                        }
                        MrText("display and brightness", 19f, weight = 300, scale = Scale.Free)
                    }
                }
            }

            when (val m = ui.menu) {
                is MenuTarget.Person -> PinMenu(ui, TileKind.Person(m.contact.lookupKey))
                is MenuTarget.Switch -> PinMenu(ui, TileKind.Toggle(m.kind))
                else -> Unit
            }

            if (q.isNotEmpty()) {
                ActionRow(Glyphs.Globe, "search the web for “${query.trim()}”", "", false, { done { ui.webSearch(query.trim()) } })
            }

            if (q.isNotEmpty() && !perms.contacts) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionTitle("people")
                    ActionRow(Glyphs.Person, "allow contacts to search people", "", false, { ui.sheet = Ask.Contacts })
                }
            }
        }
    }
}

/** People and switches pin the same way apps do. */
@Composable
private fun PinMenu(ui: LauncherUi, kind: TileKind) {
    val pinned = ui.isPinned(kind)
    Column(Modifier.fillMaxWidth().scrollIntoView().background(Mr.Surface).padding(vertical = 4.dp)) {
        MenuRow(Glyphs.Pin, if (pinned) "unpin from start" else "pin to start") {
            if (pinned) ui.unpinKind(kind) else ui.pin(kind)
            ui.menu = null
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopPerson(ui: LauncherUi, c: Contact, onUse: (() -> Unit) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(TileShape)
            .background(Mr.Surface)
            .combinedClickable(
                remember { MutableInteractionSource() }, indication = null,
                onClick = { onUse { ui.openContact(c) } },
                onLongClick = { ui.menu = MenuTarget.Person(c) },
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Face(c, ui.feeds, 64.dp, Modifier.size(64.dp))
        Column(Modifier.weight(1f)) {
            MrText("top result", 12f, weight = 600, color = Mr.TextDim, scale = Scale.Free)
            MrText(c.name.lowercase(currentLocale()), 22f, weight = 300, scale = Scale.Free)
        }
        CircleButton(Glyphs.Phone, "Call ${c.name}", { onUse { ui.call(c) } }, fill = Color.White, tint = Mr.Emerald, glyphSize = 18.dp)
        CircleButton(Glyphs.Chat, "Message ${c.name}", { onUse { ui.message(c) } })
    }
}

private data class MetroSettingShortcut(val label: String, val subtitle: String, val page: String, val words: String) {
    companion object {
        val All = listOf(
            MetroSettingShortcut("look & tiles", "accent colour, wallpaper through tiles, glance", "look", "look accent colour color theme wallpaper tiles glass glance night red"),
            MetroSettingShortcut("display & continuum", "brightness, USB-C external display, rotation", "display", "display screen continuum monitor hdmi usb-c external desktop brightness"),
            MetroSettingShortcut("iris & PIN", "Windows Hello 850 nm iris scanner & PIN", "iris", "iris hello face biometric pin lock security"),
            MetroSettingShortcut("battery", "live cell health, temperature, voltage", "battery", "battery power charge charging cell health"),
            MetroSettingShortcut("about this phone", "Lumia 950 XL · LineageOS 24.0 · storage", "about", "about phone hardware storage version lineage"),
            MetroSettingShortcut("setup wizard", "replay language, colour, PIN & iris onboarding", "setup", "setup wizard oobe onboarding first run"),
        )
    }
}

/** Lightweight safe recursive-descent arithmetic evaluator for instant calculator results in Search. */
private class MathParser(private val s: String) {
    var pos = 0

    fun parseExpr(): Double? {
        var v = parseTerm() ?: return null
        while (pos < s.length && (s[pos] == '+' || s[pos] == '-')) {
            val op = s[pos++]
            val rhs = parseTerm() ?: return null
            v = if (op == '+') v + rhs else v - rhs
        }
        return v
    }

    private fun parseTerm(): Double? {
        var v = parseFactor() ?: return null
        while (pos < s.length && (s[pos] == '*' || s[pos] == '/' || s[pos] == '%')) {
            val op = s[pos++]
            val rhs = parseFactor() ?: return null
            v = when (op) {
                '*' -> v * rhs
                '/' -> if (rhs == 0.0) return null else v / rhs
                else -> if (rhs == 0.0) return null else v % rhs
            }
        }
        return v
    }

    private fun parseFactor(): Double? {
        if (pos >= s.length) return null
        if (s[pos] == '+') { pos++; return parseFactor() }
        if (s[pos] == '-') { pos++; return parseFactor()?.let { -it } }
        if (s[pos] == '(') {
            pos++
            val inner = parseExpr() ?: return null
            if (pos >= s.length || s[pos] != ')') return null
            pos++
            return inner
        }
        val start = pos
        while (pos < s.length && (s[pos] in '0'..'9' || s[pos] == '.')) pos++
        if (pos == start) return null
        return s.substring(start, pos).toDoubleOrNull()
    }
}

private fun evalMathExpression(raw: String): String? {
    val s = raw.trim().replace("×", "*").replace("÷", "/").replace(" ", "")
    if (s.length < 3) return null
    if (!s.any { it == '+' || it == '-' || it == '*' || it == '/' || it == '%' }) return null
    if (!s.all { it in '0'..'9' || it in "+-*/().%" }) return null
    val p = MathParser(s)
    val res = p.parseExpr() ?: return null
    if (p.pos != s.length || res.isNaN() || res.isInfinite()) return null
    val rounded = res.toLong()
    return if (abs(res - rounded.toDouble()) < 1e-9) {
        rounded.toString()
    } else {
        String.format(Locale.US, "%.4f", res).trimEnd('0').trimEnd('.')
    }
}
