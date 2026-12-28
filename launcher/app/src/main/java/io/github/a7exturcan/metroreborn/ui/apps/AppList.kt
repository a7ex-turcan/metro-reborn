package io.github.a7exturcan.metroreborn.ui.apps

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.a7exturcan.metroreborn.data.AppEntry
import io.github.a7exturcan.metroreborn.data.AppIcon
import io.github.a7exturcan.metroreborn.data.LetterGroup
import io.github.a7exturcan.metroreborn.data.Prefs
import io.github.a7exturcan.metroreborn.data.Role as AppRole
import io.github.a7exturcan.metroreborn.data.TileKind
import io.github.a7exturcan.metroreborn.data.WallpaperMode
import io.github.a7exturcan.metroreborn.ui.LauncherUi
import io.github.a7exturcan.metroreborn.ui.MenuTarget
import io.github.a7exturcan.metroreborn.ui.Place
import io.github.a7exturcan.metroreborn.ui.FlickDp
import io.github.a7exturcan.metroreborn.ui.Side
import io.github.a7exturcan.metroreborn.ui.settles
import io.github.a7exturcan.metroreborn.ui.swipeScale
import io.github.a7exturcan.metroreborn.ui.theme.Glyph
import io.github.a7exturcan.metroreborn.ui.theme.Glyphs
import io.github.a7exturcan.metroreborn.ui.theme.LocalAccent
import io.github.a7exturcan.metroreborn.ui.theme.Mr
import io.github.a7exturcan.metroreborn.ui.theme.MrText
import io.github.a7exturcan.metroreborn.ui.theme.Scale
import io.github.a7exturcan.metroreborn.ui.tiles.AppIconImage
import io.github.a7exturcan.metroreborn.ui.tiles.LocalWallpaper
import io.github.a7exturcan.metroreborn.ui.tiles.TileShape
import io.github.a7exturcan.metroreborn.ui.tiles.pressedLook
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min

/** The tile kind an app pins as: one of the six standard jobs, or the app itself. */
fun pinKind(app: AppEntry): TileKind = app.role?.let { TileKind.StdApp(it) } ?: TileKind.App(app.component)

/** A box that looks like the search field and opens search when tapped. */
@Composable
fun SearchField(placeholder: String, onClick: () -> Unit, modifier: Modifier = Modifier, border: Color = Mr.Line) {
    Row(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(Mr.Surface)
            .border(2.dp, border)
            .semantics { role = Role.Button }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Glyph(Glyphs.Search, 20.dp, color = Mr.TextSoft, stroke = 2f)
        MrText(placeholder, 16f, color = Mr.TextDim, scale = Scale.Free)
    }
}

/** A small tile as the app list and search show it: icon top left, name bottom left. */
@Composable
fun MiniAppTile(app: AppEntry, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    @OptIn(ExperimentalFoundationApi::class)
    Box(
        modifier
            .height(84.dp)
            .pressedLook(pressed, 0.96f)
            .clip(TileShape)
            .background(app.icon.tileColor(LocalAccent.current))
            .semantics { contentDescription = app.label }
            .combinedClickable(source, indication = null, onClick = onClick, onLongClick = onLongClick)
            .padding(8.dp),
    ) {
        AppIconImage(app.icon, if (app.icon is AppIcon.Full) 32.dp else 24.dp, Modifier.align(Alignment.TopStart))
        MrText(app.label, 12f, Modifier.align(Alignment.BottomStart))
    }
}

/** The 40 dp square beside an app's name. */
@Composable
fun AppIconBox(icon: AppIcon, size: Dp = 40.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(3.dp)).background(icon.tileColor(LocalAccent.current)), contentAlignment = Alignment.Center) {
        when (icon) {
            is AppIcon.Full -> AppIconImage(icon, size * 0.8f)
            is AppIcon.Mono -> AppIconImage(icon, size * 0.7f)
            is AppIcon.Ours -> AppIconImage(icon, 22.dp)
        }
    }
}

/** A row of the long-press menu. */
@Composable
fun MenuRow(glyph: String, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Glyph(glyph, 18.dp, stroke = 1.75f)
        MrText(label, 16f, scale = Scale.Free)
    }
}

/** A menu that opens near the bottom of the screen scrolls itself fully into view, clear of the gesture bar. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.scrollIntoView(): Modifier {
    val requester = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val extra = with(LocalDensity.current) { 56.dp.toPx() }
    LaunchedEffect(size) {
        if (size != IntSize.Zero) requester.bringIntoView(Rect(0f, 0f, size.width.toFloat(), size.height + extra))
    }
    return this.bringIntoViewRequester(requester).onSizeChanged { size = it }
}

/** Long press an app: pin to start, app info, uninstall. */
@Composable
fun AppMenu(ui: LauncherUi, app: AppEntry) {
    val kind = pinKind(app)
    val pinned = ui.isPinned(kind)
    Column(Modifier.fillMaxWidth().scrollIntoView().background(Mr.Surface).padding(vertical = 4.dp)) {
        if (!app.isSelf) {
            MenuRow(Glyphs.Pin, if (pinned) "unpin from start" else "pin to start") {
                if (pinned) ui.unpinKind(kind) else ui.pin(kind)
                ui.menu = null
            }
            MenuRow(Glyphs.Info, "app info") {
                ui.apps.appInfo(app)
                ui.menu = null
            }
            MenuRow(Glyphs.Trash, "uninstall") {
                ui.apps.uninstall(app)
                ui.menu = null
            }
        } else {
            MenuRow(Glyphs.Settings, "open settings") { ui.openSettings() }
        }
    }
}

/** Space above the first thing in the list, below the status bar. */
private val ListTopGap = 12.dp

/** A letter's row: 6 dp above the square, the 48 dp square, 4 dp below. */
private val LetterHeaderHeight = 58.dp

/** How far above the list's resting top a letter pins: its square then sits where the search box sits at rest. */
private val PinLift = 6.dp

/** A letter of the list: an outlined square that opens the letter grid. */
@Composable
private fun LetterHeader(letter: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(top = 6.dp, bottom = 4.dp)
            .size(48.dp)
            .border(2.dp, LocalAccent.current)
            .semantics {
                contentDescription = "Letter $letter, open letter grid"
                role = Role.Button
            }
            .clickable(onClick = onClick),
    ) {
        MrText(letter, 26f, Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 4.dp), weight = 300, lineHeight = 1f, scale = Scale.Fixed)
    }
}

/**
 * The group whose letter is pinned: the one the row on the pin line belongs to, or -1 above the
 * first letter. [headerIndex] is each letter's place in the list; offsets are the list's own,
 * where 0 is the resting top.
 */
private fun pinnedGroup(info: LazyListLayoutInfo, headerIndex: IntArray, pinOffset: Int): Int {
    val at = info.visibleItemsInfo.firstOrNull { it.offset + it.size > pinOffset } ?: return -1
    var g = headerIndex.indexOfLast { it <= at.index }
    // A letter that has not reached the line yet still belongs to the one before it.
    if (g >= 0 && headerIndex[g] == at.index && at.offset > pinOffset) g--
    return g
}

/** Top of the pinned letter in pixels from the top of the list's box: on the pin line, or higher when the next letter pushes it. */
private fun pinnedTop(info: LazyListLayoutInfo, headerIndex: IntArray, group: Int, pinOffset: Int, headerHeight: Int): Int {
    val next = headerIndex.getOrNull(group + 1)
    val nextOffset = if (next == null) null else info.visibleItemsInfo.firstOrNull { it.index == next }?.offset
    val top = if (nextOffset == null) pinOffset else min(pinOffset, nextOffset - headerHeight)
    return top - info.viewportStartOffset
}

/** The letter of the group at the top of the list stays put while its apps scroll, until the next letter pushes it out. */
@Composable
private fun PinnedLetter(
    listState: LazyListState,
    groups: List<LetterGroup>,
    headerIndex: IntArray,
    topInset: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val pinOffset = with(density) { -PinLift.roundToPx() }
    val headerHeight = with(density) { LetterHeaderHeight.roundToPx() }
    val inset = with(density) { topInset.roundToPx() }
    val pinned by remember(listState, headerIndex, pinOffset) { derivedStateOf { pinnedGroup(listState.layoutInfo, headerIndex, pinOffset) } }
    val letter = groups.getOrNull(pinned)?.letter ?: return
    Box(
        modifier
            .padding(top = topInset)
            .height(ListTopGap + LetterHeaderHeight)
            // A letter on its way out leaves under the status bar.
            .clipToBounds()
            // The same letter is in the list for screen readers: this copy is only for the eye.
            .clearAndSetSemantics { },
    ) {
        LetterHeader(
            letter, onClick,
            Modifier
                .offset { IntOffset(0, pinnedTop(listState.layoutInfo, headerIndex, pinned, pinOffset, headerHeight) - inset) }
                .graphicsLayer {
                    val info = listState.layoutInfo
                    val pushed = pinOffset - info.viewportStartOffset - pinnedTop(info, headerIndex, pinned, pinOffset, headerHeight)
                    alpha = (1f - pushed.toFloat() / headerHeight).coerceIn(0f, 1f)
                },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppList(ui: LauncherUi, prefs: Prefs, topInset: Dp, bottomInset: Dp) {
    val nav = ui.nav
    val groups by ui.apps.groups.collectAsStateWithLifecycle()
    val letters by ui.apps.letters.collectAsStateWithLifecycle()
    val apps by ui.apps.apps.collectAsStateWithLifecycle()
    val wallpaper = LocalWallpaper.current
    // Only "behind tiles" has a picture behind the list; "through tiles" shows it in tiles alone.
    val seeThrough = wallpaper?.image != null && wallpaper.mode == WallpaperMode.Behind
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var jump by remember { mutableStateOf(false) }
    val menuApp = (ui.menu as? MenuTarget.App)?.app
    val recents = remember(prefs.recents, apps) { prefs.recents.mapNotNull { c -> apps.firstOrNull { it.component == c } }.take(4) }
    // Where each letter sits in the list: search, recent (optional), then per group one letter and its apps.
    val headerIndex = remember(groups, recents.isNotEmpty()) {
        var next = 1 + (if (recents.isNotEmpty()) 1 else 0)
        IntArray(groups.size) { g -> next.also { next += 1 + groups[g].apps.size } }
    }
    val density = LocalDensity.current
    val pinOffset = with(density) { -PinLift.roundToPx() }
    val headerHeight = with(density) { LetterHeaderHeight.roundToPx() }
    val exclHalf = with(density) { 100.dp.toPx() }
    val exclWide = with(density) { 40.dp.toPx() }

    // Back closes the letter grid before it leaves the list.
    BackHandler(jump) { jump = false }
    LaunchedEffect(nav.place) { if (nav.place != Place.Apps) jump = false }

    // Stationary gesture wrapper: MUST NOT be translated so ch.position and VelocityTracker
    // stay in fixed screen coordinates. Attached ONLY while All Apps is open so Start below
    // (at zIndex 1 vs AppList's zIndex 3) receives touches unimpeded when All Apps is closed.
    val gestureMod = if (nav.place == Place.Apps) {
        Modifier
            .systemGestureExclusion { c ->
                // Claim up to Android's 200 dp per-edge allowance on the left edge while All Apps is open.
                val cy = c.size.height / 2f
                Rect(0f, cy - exclHalf, exclWide, cy + exclHalf)
            }
            .pointerInput(Unit) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (nav.place != Place.Apps || nav.live) return@awaitEachGesture
                    val s = swipeScale(density.density)
                    val travel = size.width.toFloat().coerceAtLeast(1f)
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var closing = false
                    var dragStartX = down.position.x
                    try {
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            val dx = ch.position.x - down.position.x
                            val dy = ch.position.y - down.position.y
                            tracker.addPosition(ch.uptimeMillis, ch.position)
                            if (!ch.pressed) {
                                if (closing) {
                                    // Past 96 dp, or a quick flick to the right, closes smoothly with velocity.
                                    val vx = tracker.calculateVelocity().x
                                    val shouldClose = settles((1f - nav.appsP) * travel, 96f * s, vx, FlickDp * s)
                                    nav.release(open = !shouldClose, velocityP = -vx / travel)
                                    ch.consume()
                                    closing = false
                                }
                                break
                            }
                            if (!closing) {
                                if (abs(dx) < slop && abs(dy) < slop) continue
                                // Up and down scrolls the list; only a drag to the right leaves.
                                if (abs(dy) > abs(dx) || dx < 0) break
                                closing = true
                                dragStartX = ch.position.x
                                nav.grab(Side.Apps, closing = true)
                            }
                            val movedRight = (ch.position.x - dragStartX).coerceIn(0f, travel)
                            nav.drag(1f - movedRight / travel)
                            ch.consume()
                        }
                    } finally {
                        if (closing) nav.release(open = true)
                    }
                }
            }
    } else {
        Modifier
    }

    Box(Modifier.fillMaxSize().then(gestureMod)) {
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = nav.appsP
                translationX = size.width * (1f - p)
                alpha = if (p <= 0f) 0f else if (nav.reduceMotion) p else 1f
            }
            .background(if (seeThrough) Color.Transparent else Mr.Bg),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            Modifier
                .fillMaxHeight()
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                // Rows under the pinned letter can't be seen, so they must not take taps either.
                // The finger still scrolls the list from there.
                .pointerInput(headerIndex, pinOffset, headerHeight) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val info = listState.layoutInfo
                        val g = pinnedGroup(info, headerIndex, pinOffset)
                        if (g >= 0 && down.position.y < pinnedTop(info, headerIndex, g, pinOffset, headerHeight) + headerHeight) down.consume()
                    }
                }
                // Only allocate the full-screen Offscreen FBO for the pinned-letter erase mask
                // while All Apps is resting at full open (appsP >= 0.999); skip during swipe-back
                // so Adreno 430 glides at 60 fps without 14 MB FBO realloc/blits per frame.
                .graphicsLayer {
                    compositingStrategy =
                        if (nav.appsP >= 0.999f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                }
                .drawWithContent {
                    drawContent()
                    if (nav.appsP < 0.999f) return@drawWithContent
                    val info = listState.layoutInfo
                    val g = pinnedGroup(info, headerIndex, pinOffset)
                    val goneAbove: Float
                    val wholeBelow: Float
                    if (g < 0) {
                        // Above the first letter the rows are cut at the bottom of the status bar
                        // with an 8 dp fade. At the top of the list nothing reaches that far.
                        goneAbove = topInset.toPx()
                        wholeBelow = goneAbove + 8.dp.toPx()
                    } else {
                        val bottom = (pinnedTop(info, headerIndex, g, pinOffset, headerHeight) + headerHeight).toFloat()
                        goneAbove = bottom - 4.dp.toPx()
                        wholeBelow = bottom + 6.dp.toPx()
                    }
                    drawRect(Color.Black, size = Size(size.width, goneAbove), blendMode = BlendMode.DstOut)
                    drawRect(
                        Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = goneAbove, endY = wholeBelow),
                        topLeft = Offset(0f, goneAbove), size = Size(size.width, wholeBelow - goneAbove), blendMode = BlendMode.DstOut,
                    )
                },
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topInset + ListTopGap, bottom = bottomInset + 24.dp),
        ) {
            item(key = "search") {
                SearchField("search apps, people, settings", { nav.searching = true }, Modifier.padding(bottom = 16.dp))
            }
            if (recents.isNotEmpty()) {
                item(key = "recent") {
                    Column(Modifier.padding(bottom = 16.dp)) {
                        MrText("recent", 15f, Modifier.padding(bottom = 8.dp), weight = 600, color = Mr.TextDim, scale = Scale.Free)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (i in 0 until 4) {
                                val app = recents.getOrNull(i)
                                if (app != null) {
                                    MiniAppTile(app, { ui.launch(app) }, { ui.menu = MenuTarget.App(app) }, Modifier.weight(1f))
                                } else {
                                    Box(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
            groups.forEach { group ->
                item(key = "letter:${group.letter}") {
                    LetterHeader(group.letter, { jump = true })
                }
                group.apps.forEach { app ->
                    item(key = app.component + "@" + app.user.hashCode()) {
                        Column {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .alpha(if (menuApp != null && menuApp.component != app.component) 0.45f else 1f)
                                    .combinedClickable(
                                        remember { MutableInteractionSource() }, indication = null,
                                        onClick = { if (ui.menu != null) ui.menu = null else ui.launch(app) },
                                        onLongClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            ui.menu = MenuTarget.App(app)
                                        },
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                AppIconBox(app.icon)
                                // Names keep their own casing, stay on one line and end in an ellipsis.
                                MrText(app.label, 19f, Modifier.weight(1f).semantics { contentDescription = app.label }, weight = 300, scale = Scale.Free)
                            }
                            if (menuApp != null && menuApp.component == app.component) AppMenu(ui, app)
                        }
                    }
                }
            }
        }

        PinnedLetter(
            listState, groups, headerIndex, topInset, { jump = true },
            Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = 16.dp),
        )

        if (jump) {
            LetterGrid(
                letters = letters,
                present = groups.map { it.letter }.toSet(),
                bottomInset = bottomInset,
                onDismiss = { jump = false },
                onTop = {
                    jump = false
                    scope.launch { listState.scrollToItem(0) }
                },
                onPick = { letter ->
                    jump = false
                    // Land the letter exactly where it pins, so the one before it is already gone.
                    val index = headerIndex.getOrNull(groups.indexOfFirst { it.letter == letter })
                    if (index != null) scope.launch { listState.scrollToItem(index, -pinOffset) }
                },
            )
        }
    }
    }
}

/** Every letter the phone's languages use, four across. Letters with no apps are greyed out. */
@Composable
private fun LetterGrid(letters: List<String>, present: Set<String>, bottomInset: Dp, onDismiss: () -> Unit, onTop: () -> Unit, onPick: (String) -> Unit) {
    // The last square goes back to the top of the list.
    val top = "top"
    val accent = LocalAccent.current
    Box(
        Modifier
            .fillMaxSize()
            .background(Mr.Bg.copy(alpha = 0.96f))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomInset + 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 448.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            (letters + top).chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in 0 until 4) {
                        val l = row.getOrNull(i)
                        if (l == null) {
                            Box(Modifier.weight(1f))
                        } else {
                            val isTop = l === top
                            val ok = isTop || l in present
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(76.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (isTop) Mr.Line else if (ok) accent else Mr.Surface)
                                    .semantics { contentDescription = if (isTop) "Back to the top" else if (ok) "Jump to $l" else "$l, no apps" }
                                    .clickable(enabled = ok) { if (isTop) onTop() else onPick(l) },
                            ) {
                                MrText(
                                    l, if (isTop) 18f else 30f, Modifier.align(Alignment.BottomStart).padding(start = 10.dp, bottom = 8.dp),
                                    weight = 300, lineHeight = 1f, color = if (ok) Color.White else Mr.Disabled, scale = Scale.Fixed,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
