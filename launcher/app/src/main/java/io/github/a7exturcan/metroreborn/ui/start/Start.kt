package io.github.a7exturcan.metroreborn.ui.start

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.a7exturcan.metroreborn.data.LiveBus
import io.github.a7exturcan.metroreborn.data.Packing
import io.github.a7exturcan.metroreborn.data.PhotoAccess
import io.github.a7exturcan.metroreborn.data.Placed
import io.github.a7exturcan.metroreborn.data.Prefs
import io.github.a7exturcan.metroreborn.data.TileKind
import io.github.a7exturcan.metroreborn.data.TileSize
import io.github.a7exturcan.metroreborn.data.TileSpec
import io.github.a7exturcan.metroreborn.data.allowedSizes
import io.github.a7exturcan.metroreborn.data.birthdayWords
import io.github.a7exturcan.metroreborn.data.messagesFrom
import io.github.a7exturcan.metroreborn.data.messagesWords
import io.github.a7exturcan.metroreborn.data.pack
import io.github.a7exturcan.metroreborn.data.roleColor
import io.github.a7exturcan.metroreborn.data.roleGlyph
import io.github.a7exturcan.metroreborn.ui.LauncherUi
import io.github.a7exturcan.metroreborn.ui.MenuTarget
import io.github.a7exturcan.metroreborn.ui.Nav
import io.github.a7exturcan.metroreborn.ui.Place
import io.github.a7exturcan.metroreborn.ui.FlickDp
import io.github.a7exturcan.metroreborn.ui.Side
import io.github.a7exturcan.metroreborn.ui.StagePage
import io.github.a7exturcan.metroreborn.ui.settles
import io.github.a7exturcan.metroreborn.ui.swipeScale
import io.github.a7exturcan.metroreborn.ui.theme.Glyphs
import io.github.a7exturcan.metroreborn.ui.theme.HeaderShadow
import io.github.a7exturcan.metroreborn.ui.theme.Mr
import io.github.a7exturcan.metroreborn.ui.theme.MrText
import io.github.a7exturcan.metroreborn.ui.theme.Scale
import io.github.a7exturcan.metroreborn.ui.theme.mrStyle
import io.github.a7exturcan.metroreborn.ui.tiles.AppTile
import io.github.a7exturcan.metroreborn.ui.tiles.CalendarTile
import io.github.a7exturcan.metroreborn.ui.tiles.CircleButton
import io.github.a7exturcan.metroreborn.ui.tiles.LocalTileOrigin
import io.github.a7exturcan.metroreborn.ui.tiles.MusicTile
import io.github.a7exturcan.metroreborn.ui.tiles.PeopleTile
import io.github.a7exturcan.metroreborn.ui.tiles.PersonTile
import io.github.a7exturcan.metroreborn.ui.tiles.PhotosTile
import io.github.a7exturcan.metroreborn.ui.tiles.PlainTile
import io.github.a7exturcan.metroreborn.ui.tiles.ToggleTile
import io.github.a7exturcan.metroreborn.ui.tiles.WeatherTile
import io.github.a7exturcan.metroreborn.ui.tiles.cutAtStatusBar
import io.github.a7exturcan.metroreborn.ui.tiles.pressedLook
import io.github.a7exturcan.metroreborn.ui.tiles.rememberMinute
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale
import io.github.a7exturcan.metroreborn.ui.theme.currentLocale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Design pixels: pull to search moves 0.6 of the finger, stops at 180 and opens past 110. */
const val PullFactor = 0.6f
val PullMax = 180.dp
val PullThreshold = 110.dp

class GridSpec(val columns: Int, val cell: Dp, val width: Dp) {
    val pitch: Dp get() = cell + Mr.Gap
}

/**
 * Phones always get four columns. Wider screens add columns in pairs to keep tiles between
 * 72 and 104 dp, up to eight; past that the grid stops growing and is centred.
 */
fun gridFor(available: Dp): GridSpec {
    val inner = available - Mr.Margin * 2
    fun cell(cols: Int): Dp = (inner - Mr.Gap * (cols - 1)) / cols
    val options = if (available < 600.dp) listOf(4) else listOf(4, 6, 8)
    val cols = options.firstOrNull { cell(it) <= Mr.TileMax } ?: options.last()
    val c = if (cell(cols) > Mr.TileMax) Mr.TileMax else cell(cols)
    return GridSpec(cols, c, c * cols + Mr.Gap * (cols - 1))
}

/** Tile flip, driven by [Nav.flip]. Hinged on the right edge for the stage, the left for all apps. */
fun Modifier.turnstile(nav: Nav, order: () -> Float): Modifier = graphicsLayer {
    val k = nav.flip(order())
    if (k <= 0.001f) return@graphicsLayer
    if (nav.reduceMotion) {
        alpha = 1f - k
        return@graphicsLayer
    }
    val apps = nav.side == Side.Apps
    // Fully turned means gone: no faint edge-on slabs left behind the stage or the app list.
    alpha = if (k >= 1f) 0f else 1f - 0.95f * k
    transformOrigin = TransformOrigin(if (apps) 0f else 1f, 0.5f)
    rotationY = (if (apps) 88f else -88f) * k
    // CSS perspective of 1000 px, in the units Android's camera uses (72 per inch-ish).
    cameraDistance = 1000f * density / 72f
}

/** The stage page a tile stands for: a tap or a swipe right that starts on it opens that page. */
fun stagePageOf(kind: TileKind?): StagePage? = when (kind) {
    TileKind.Music -> StagePage.NowPlaying
    TileKind.Photos -> StagePage.Photos
    TileKind.Calendar -> StagePage.NextUp
    TileKind.Weather -> StagePage.Weather
    else -> null
}

fun tileName(ui: LauncherUi, spec: TileSpec): String = when (val k = spec.kind) {
    TileKind.Calendar -> "calendar"
    TileKind.Weather -> "weather"
    TileKind.Music -> "music"
    TileKind.Photos -> "photos"
    TileKind.People -> "people"
    is TileKind.Person -> ui.feeds.allContacts.value.firstOrNull { it.lookupKey == k.lookupKey }?.name?.lowercase(Locale.getDefault()) ?: "person"
    is TileKind.Toggle -> k.which.label
    is TileKind.StdApp -> k.role.label
    is TileKind.App -> ui.apps.find(k.component)?.label ?: "app"
}

@Composable
fun Start(
    ui: LauncherUi,
    prefs: Prefs,
    pages: List<StagePage>,
    topInset: Dp,
    bottomInset: Dp,
    modifier: Modifier = Modifier,
) {
    val nav = ui.nav
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scroll = rememberScrollState()
    val counts by LiveBus.counts.collectAsStateWithLifecycle()
    val messages by LiveBus.messages.collectAsStateWithLifecycle()
    val currentPages by rememberUpdatedState(pages)

    LaunchedEffect(ui.scrollTopSignal) {
        if (ui.scrollTopSignal > 0) scroll.animateScrollTo(0)
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val grid = remember(maxWidth) { gridFor(maxWidth) }
        val packing = remember(prefs.layout, grid.columns) { pack(prefs.layout, grid.columns) }
        val currentPacking by rememberUpdatedState(packing)
        val pitchPx = with(density) { grid.pitch.toPx() }
        val cellPx = with(density) { grid.cell.toPx() }
        val gridLeftPx = with(density) { ((maxWidth - grid.width) / 2).toPx() }
        val viewportPx = with(density) { maxHeight.toPx() }
        val widthPx = with(density) { maxWidth.toPx() }
        var gridTopPx by remember { mutableStateOf(0f) }
        // Where the buttons at the end of Start begin, when they are shown. Only read in gestures.
        val endTop = remember { floatArrayOf(Float.MAX_VALUE) }

        // Dragging a lifted tile.
        var dragId by remember { mutableStateOf<String?>(null) }
        var dragPos by remember { mutableStateOf(Offset.Zero) }
        var fingerY by remember { mutableStateOf(0f) }
        var lastMoveAt by remember { mutableLongStateOf(0L) }

        fun tileAt(content: Offset, packing: Packing, except: String? = null): Placed? {
            val x = content.x - gridLeftPx
            val y = content.y - gridTopPx
            return packing.tiles.firstOrNull { p ->
                p.spec.id != except &&
                    x >= p.col * pitchPx && x < p.col * pitchPx + p.cols * pitchPx - (pitchPx - cellPx) &&
                    y >= p.row * pitchPx && y < p.row * pitchPx + p.rows * pitchPx - (pitchPx - cellPx)
            }
        }

        fun stagePageAt(content: Offset): StagePage? = stagePageOf(tileAt(content, currentPacking)?.spec?.kind)

        // While a tile is held near the top or bottom edge, Start scrolls under it.
        LaunchedEffect(dragId) {
            if (dragId == null) return@LaunchedEffect
            val edge = with(density) { 72.dp.toPx() }
            val step = with(density) { 10.dp.toPx() }
            while (isActive) {
                val d = when {
                    fingerY < edge + with(density) { topInset.toPx() } -> -step
                    fingerY > viewportPx - edge -> step
                    else -> 0f
                }
                if (d != 0f) {
                    val moved = scroll.scrollBy(d)
                    dragPos = dragPos.copy(y = dragPos.y + moved)
                }
                delay(16)
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                // The arc can be pulled from the screen edge itself: claim the 200 dp around its
                // middle from Android's back gesture, the most it allows.
                .systemGestureExclusion { c ->
                    val half = with(density) { 100.dp.toPx() }
                    val wide = with(density) { 40.dp.toPx() }
                    if (currentPages.isEmpty()) Rect.Zero
                    else Rect(0f, c.size.height / 2f - half, wide, c.size.height / 2f + half)
                }
                .pointerInput(widthPx) {
                    val slop = viewConfiguration.touchSlop
                    val longPress = viewConfiguration.longPressTimeoutMillis
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        if (nav.place != Place.Start || nav.searching || ui.editing || nav.live) return@awaitEachGesture
                        val s = swipeScale(density.density)
                        val travel = widthPx.coerceAtLeast(1f)
                        val flick = FlickDp * s
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        val top0 = scroll.value
                        var mode = 0 // 1 pull, 2 stage, 3 all apps
                        var dragStartX = down.position.x
                        val content = Offset(down.position.x, down.position.y + top0)
                        ui.stageFrom = stagePageAt(content)
                        try {
                            while (true) {
                                val ev = awaitPointerEvent(PointerEventPass.Initial)
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                val dx = ch.position.x - down.position.x
                                val dy = ch.position.y - down.position.y
                                tracker.addPosition(ch.uptimeMillis, ch.position)
                                if (!ch.pressed) {
                                    // Past 96 dp, or a quick flick, settles smoothly preserving velocity.
                                    val vx = tracker.calculateVelocity().x
                                    when (mode) {
                                        1 -> nav.settlePull(nav.pullPx >= PullThreshold.toPx())
                                        2 -> nav.release(
                                            open = settles(nav.stageP * travel, 96f * s, vx, flick),
                                            velocityP = vx / travel,
                                        )
                                        3 -> nav.release(
                                            open = settles(nav.appsP * travel, 96f * s, -vx, flick),
                                            velocityP = -vx / travel,
                                        )
                                    }
                                    if (mode != 0) ch.consume()
                                    mode = 0
                                    break
                                }
                                if (mode == 0) {
                                    // A long press belongs to edit mode, not to a swipe.
                                    if (ch.uptimeMillis - down.uptimeMillis >= longPress || ui.editing) break
                                    if (abs(dx) < slop && abs(dy) < slop) continue
                                    // The first direction the finger moves decides the gesture.
                                    if (abs(dy) > abs(dx)) {
                                        // Pull to search only from the very top; anywhere else this is a scroll.
                                        if (dy > 0 && top0 <= 0) mode = 1 else break
                                    } else if (dx < 0) {
                                        mode = 3
                                        dragStartX = ch.position.x
                                        nav.grab(Side.Apps, closing = false)
                                    } else if (currentPages.isEmpty()) {
                                        nav.bounce(20.dp.toPx())
                                        ch.consume()
                                        break
                                    } else {
                                        mode = 2
                                        dragStartX = ch.position.x
                                        nav.page = ui.pickPage(currentPages, ui.stageFrom)
                                        nav.cancelPageSettle()
                                        nav.pageDy = 0f
                                        nav.grab(Side.Stage, closing = false)
                                    }
                                }
                                when (mode) {
                                    1 -> nav.pullPx = min(PullMax.toPx(), max(0f, dy) * PullFactor)
                                    2 -> nav.drag((ch.position.x - dragStartX).coerceIn(0f, travel) / travel)
                                    3 -> nav.drag((dragStartX - ch.position.x).coerceIn(0f, travel) / travel)
                                }
                                ch.consume()
                            }
                        } finally {
                            // The gesture was taken away mid-move: fall back to Start.
                            when (mode) {
                                1 -> nav.settlePull(false)
                                2, 3 -> nav.release(open = false)
                            }
                        }
                    }
                }
                .graphicsLayer {
                    translationY = nav.pullPx
                    translationX = nav.bouncePx
                },
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .cutAtStatusBar(topInset) { scroll.value > 0 }
                    .verticalScroll(scroll, enabled = dragId == null)
                    // Long press: edit mode. In edit mode: tap a tile to lift it, drag the lifted
                    // tile to move it, tap empty space to finish.
                    .pointerInput(ui.editing) {
                        val slop = viewConfiguration.touchSlop
                        val longPress = viewConfiguration.longPressTimeoutMillis
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (nav.place != Place.Start || nav.searching) return@awaitEachGesture
                            val hit = tileAt(down.position, currentPacking)
                            val onLifted = ui.editing && hit != null && hit.spec.id == ui.lifted
                            var moved = false
                            var grab = Offset.Zero

                            fun startDrag(p: Placed, at: Offset) {
                                val topLeft = Offset(gridLeftPx + p.col * pitchPx, gridTopPx + p.row * pitchPx)
                                grab = at - topLeft
                                dragPos = topLeft
                                fingerY = at.y - scroll.value
                                dragId = p.spec.id
                            }

                            try {
                                while (true) {
                                    val waited = if (dragId == null && !moved) {
                                        withTimeoutOrNull((down.uptimeMillis + longPress - currentEvent.changes.first().uptimeMillis).coerceAtLeast(1)) {
                                            awaitPointerEvent()
                                        }
                                    } else {
                                        awaitPointerEvent()
                                    }
                                    if (waited == null) {
                                        // Held still long enough.
                                        if (nav.live || nav.pullPx > 0f) break
                                        if (!ui.editing && down.position.y >= endTop[0]) {
                                            // On the buttons at the end of Start: their own menu.
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            ui.menu = MenuTarget.EndButtons
                                            break
                                        }
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        ui.beginEdit(hit?.spec?.id)
                                        if (hit != null) startDrag(hit, down.position) else moved = true
                                        continue
                                    }
                                    val ch = waited.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) {
                                        if (dragId == null && !moved && !ch.isConsumed && ui.editing) {
                                            // A tap while editing.
                                            if (hit != null) ui.lifted = hit.spec.id else ui.endEdit()
                                            ch.consume()
                                        }
                                        break
                                    }
                                    if (dragId != null) {
                                        dragPos = ch.position - grab
                                        fingerY = ch.position.y - scroll.value
                                        ch.consume()
                                        val id = dragId!!
                                        val me = currentPacking.tiles.firstOrNull { it.spec.id == id }
                                        if (me != null) {
                                            val centre = dragPos + Offset(me.cols * pitchPx / 2f, me.rows * pitchPx / 2f)
                                            val over = tileAt(centre, currentPacking, except = id)
                                            val now = ch.uptimeMillis
                                            if (over != null && now - lastMoveAt > 220) {
                                                lastMoveAt = now
                                                ui.move(id, ui.layout.indexOfFirst { it.id == over.spec.id })
                                            }
                                        }
                                    } else if ((ch.position - down.position).getDistance() > slop) {
                                        if (onLifted && hit != null) {
                                            startDrag(hit, down.position)
                                            ch.consume()
                                        } else {
                                            moved = true
                                        }
                                    }
                                }
                            } finally {
                                dragId = null
                            }
                        }
                    },
            ) {
                Spacer(Modifier.height(topInset + 12.dp))
                Box(Modifier.padding(horizontal = Mr.Margin).fillMaxWidth().heightIn(min = 56.dp)) {
                    if (ui.editing) {
                        EditBar(ui)
                    } else {
                        DateHeader(Modifier.turnstile(nav) { 0f })
                    }
                }
                Spacer(Modifier.height(20.dp))

                val rows = packing.rows
                val gridHeight = if (rows == 0) 0.dp else grid.pitch * rows - Mr.Gap
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(grid.width, gridHeight)
                        .onGloballyPositioned { gridTopPx = it.positionInParent().y },
                ) {
                    if (ui.editing) {
                        packing.holes.forEach { (c, r) ->
                            Box(
                                Modifier
                                    .offset(grid.pitch * c, grid.pitch * r)
                                    .size(grid.cell)
                                    .drawBehind {
                                        drawRoundRect(
                                            Color.White.copy(alpha = 0.22f),
                                            style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))),
                                            cornerRadius = CornerRadius(4.dp.toPx()),
                                        )
                                    },
                            )
                        }
                    }
                    packing.tiles.forEach { p ->
                        key(p.spec.id) {
                            val isDragged = dragId == p.spec.id
                            val isLifted = ui.editing && ui.lifted == p.spec.id
                            val target = IntOffset((p.col * pitchPx).toInt(), (p.row * pitchPx).toInt())
                            val placed by animateIntOffsetAsState(target, tween(220), label = "place")
                            val lift by animateFloatAsState(if (isLifted) 1.04f else 1f, tween(140), label = "lift")
                            val dim by animateFloatAsState(if (ui.editing && !isLifted) 0.55f else 1f, tween(180), label = "dim")
                            val w = grid.pitch * p.cols - Mr.Gap
                            val h = grid.pitch * p.rows - Mr.Gap
                            val source = remember { MutableInteractionSource() }
                            val pressed by source.collectIsPressedAsState()
                            val origin: () -> Offset = {
                                Offset(
                                    gridLeftPx + p.col * pitchPx + nav.bouncePx,
                                    gridTopPx + p.row * pitchPx - scroll.value + nav.pullPx,
                                )
                            }
                            Box(
                                Modifier
                                    .zIndex(if (isLifted || isDragged) 2f else 0f)
                                    .offset {
                                        if (isDragged) IntOffset((dragPos.x - gridLeftPx).toInt(), (dragPos.y - gridTopPx).toInt()) else placed
                                    }
                                    .size(w, h)
                                    .turnstile(nav) { order(p, pitchPx, scroll) }
                                    .graphicsLayer {
                                        scaleX = lift
                                        scaleY = lift
                                    }
                                    // Dimmed with a dark wash, not by fading: a faded tile would let
                                    // the stage's glow show through it.
                                    .drawWithContent {
                                        drawContent()
                                        if (dim < 1f) drawRoundRect(Mr.Bg.copy(alpha = 1f - dim), cornerRadius = CornerRadius(Mr.TileRadius.toPx()))
                                    }
                                    .pressedLook(pressed && !ui.editing && !nav.live, 0.96f)
                                    .tileSemantics(ui, p.spec, counts, messages, currentPages)
                                    .clickable(source, indication = null, enabled = !ui.editing) { ui.tapTile(p.spec) },
                            ) {
                                CompositionLocalProvider(LocalTileOrigin provides origin) {
                                    TileBody(ui, p.spec, grid.pitch * 2 - Mr.Gap, counts)
                                }
                                if (isLifted) EditHandles(ui, p.spec, counts)
                            }
                        }
                    }
                }

                if (prefs.endButtons || ui.assistiveTech) {
                    EndButtons(
                        ui, pages,
                        Modifier
                            .onGloballyPositioned { endTop[0] = it.positionInParent().y }
                            .padding(horizontal = Mr.Margin)
                            .padding(top = 20.dp)
                            .turnstile(nav) { 8f },
                    )
                } else {
                    endTop[0] = Float.MAX_VALUE
                }
                Spacer(Modifier.height(bottomInset + 16.dp))
            }

            ui.undo?.let { u ->
                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = Mr.Margin, end = Mr.Margin, bottom = bottomInset + 16.dp)
                        .fillMaxWidth()
                        .height(52.dp)
                        .background(Mr.TileOff)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    MrText("unpinned ${u.name}", 14f, Modifier.weight(1f), scale = Scale.Free)
                    Box(Modifier.heightIn(min = 44.dp).clickable { ui.undoUnpin() }, contentAlignment = Alignment.Center) {
                        MrText("undo", 14f, Modifier.padding(start = 16.dp), weight = 700, scale = Scale.Free)
                    }
                }
            }
        }
    }
}

/** Lower tiles flip later. The header is 0, the first row 1, and it grows by row and column. */
private fun order(p: Placed, pitchPx: Float, scroll: ScrollState): Float =
    1f + (p.row * pitchPx - scroll.value) / pitchPx * 0.75f + p.col * 0.3f

private fun Modifier.tileSemantics(
    ui: LauncherUi,
    spec: TileSpec,
    counts: Map<String, Int>,
    messages: Map<String, Int>,
    pages: List<StagePage>,
): Modifier = semantics {
    val name = tileName(ui, spec)
    val count = unreadFor(ui, spec, counts)
    val kind = spec.kind
    val fromThem = if (kind is TileKind.Person) {
        ui.feeds.allContacts.value.firstOrNull { it.lookupKey == kind.lookupKey }?.let { messagesWords(messagesFrom(it, messages)) }
    } else {
        null
    }
    contentDescription = when {
        fromThem != null -> "$name, $fromThem"
        count > 0 -> "$name, $count unread"
        else -> name
    }
    val page = stagePageOf(spec.kind)
    val actions = ArrayList<CustomAccessibilityAction>()
    if (page != null && page in pages) {
        actions.add(CustomAccessibilityAction("open on stage") { ui.openStage(pages, page); true })
    }
    actions.add(CustomAccessibilityAction("unpin") { ui.unpin(spec.id, name); true })
    customActions = actions
}

fun unreadFor(ui: LauncherUi, spec: TileSpec, counts: Map<String, Int>): Int = when (val k = spec.kind) {
    is TileKind.StdApp -> ui.apps.roles.value[k.role]?.let { counts[it.pkg] } ?: 0
    is TileKind.App -> ui.apps.find(k.component)?.let { counts[it.pkg] } ?: 0
    else -> 0
}

@Composable
private fun TileBody(ui: LauncherUi, spec: TileSpec, mediumSide: Dp, counts: Map<String, Int>) {
    val perms by ui.feeds.perms.collectAsStateWithLifecycle()
    when (val k = spec.kind) {
        TileKind.Calendar -> {
            val cal by ui.feeds.calendar.collectAsStateWithLifecycle()
            CalendarTile(spec.size, perms.calendar, cal.loaded, cal.next)
        }

        TileKind.Weather -> {
            val w by ui.feeds.weather.collectAsStateWithLifecycle()
            val prefs by ui.store.prefs.collectAsStateWithLifecycle()
            // Set up but nothing to show (offline, no position yet): a plain tile, no nagging line.
            val setUp = perms.location || !prefs?.city.isNullOrBlank()
            WeatherTile(spec.size, w, setUp)
        }

        TileKind.Music -> {
            val media by LiveBus.media.collectAsStateWithLifecycle()
            val prefs by ui.store.prefs.collectAsStateWithLifecycle()
            if (media == null && !perms.notifications && spec.size != TileSize.Small) {
                PlainTile(Glyphs.Music, "music", spec.size, line = "tap to set up")
            } else {
                MusicTile(
                    spec.size, media, prefs?.lastPlayed?.title, prefs?.lastPlayed?.artist,
                    onPlayPause = { LiveBus.playPause(ui.activity) },
                    onPrevious = { LiveBus.previous() },
                    onNext = { LiveBus.next() },
                )
            }
        }

        TileKind.Photos -> if (perms.photos == PhotoAccess.None) {
            PlainTile(Glyphs.Photos, "photos", spec.size, line = "tap to set up")
        } else {
            PhotosTile(spec.size, ui.feeds, mediumSide)
        }

        TileKind.People -> if (!perms.contacts) {
            PlainTile(Glyphs.People, "people", spec.size, line = "tap to set up")
        } else {
            PeopleTile(spec.size, ui.feeds, mediumSide)
        }

        is TileKind.Person -> {
            val all by ui.feeds.allContacts.collectAsStateWithLifecycle()
            val c = all.firstOrNull { it.lookupKey == k.lookupKey }
            val messages by LiveBus.messages.collectAsStateWithLifecycle()
            val birthdays by ui.feeds.birthdays.collectAsStateWithLifecycle()
            val locale = currentLocale()
            // Read again each minute, so "birthday tomorrow" turns into "birthday today" at midnight.
            val minute = rememberMinute()
            val today = remember(minute) { LocalDate.now() }
            PersonTile(
                spec.size, c, ui.feeds, mediumSide,
                newMessages = c?.let { messagesFrom(it, messages) } ?: 0,
                birthday = c?.let { birthdayWords(birthdays[it.lookupKey], today, locale) },
                onCall = { c?.let(ui::call) }, onMessage = { c?.let(ui::message) },
            )
        }

        is TileKind.Toggle -> {
            val on by when (k.which) {
                io.github.a7exturcan.metroreborn.data.ToggleKind.Torch -> ui.toggles.torch
                io.github.a7exturcan.metroreborn.data.ToggleKind.Silent -> ui.toggles.silent
                io.github.a7exturcan.metroreborn.data.ToggleKind.Wifi -> ui.toggles.wifi
                io.github.a7exturcan.metroreborn.data.ToggleKind.Rotate -> ui.toggles.rotate
            }.collectAsStateWithLifecycle()
            ToggleTile(k.which, on) { ui.toggle(k.which) }
        }

        is TileKind.StdApp -> {
            val roles by ui.apps.roles.collectAsStateWithLifecycle()
            val app = roles[k.role]
            AppTile(app, roleGlyph(k.role), roleColor(k.role), spec.size, app?.let { counts[it.pkg] } ?: 0)
        }

        is TileKind.App -> {
            val apps by ui.apps.apps.collectAsStateWithLifecycle()
            val app = apps.firstOrNull { it.component == k.component }
            AppTile(app, Glyphs.AllApps, Mr.TileOff, spec.size, app?.let { counts[it.pkg] } ?: 0)
        }
    }
}

/** The weekday large and thin, the day and month beside it. Never the time: the status bar has it. */
@Composable
private fun DateHeader(modifier: Modifier = Modifier) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(60_000 - System.currentTimeMillis() % 60_000)
            now = System.currentTimeMillis()
        }
    }
    val locale = currentLocale()
    val weekday = remember(now / 3_600_000, locale) { SimpleDateFormat("EEEE", locale).format(Date(now)).lowercase(locale) }
    val date = remember(now / 3_600_000, locale) { SimpleDateFormat("d MMMM", locale).format(Date(now)).lowercase(locale) }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription = "$weekday $date"
            heading()
        },
    ) {
        val available = with(density) { maxWidth.toPx() }
        val big = mrStyle(56f, 200, tracking = -2f, lineHeight = 1f, scale = Scale.Fixed, shadow = HeaderShadow)
        val small = mrStyle(15f, 400, color = Mr.TextDate, lineHeight = 1.35f, scale = Scale.Fixed, shadow = HeaderShadow)
        val wWeekday = measurer.measure(weekday, big, maxLines = 1).size.width
        val wDate = measurer.measure(date, small, maxLines = 1).size.width
        val gap = with(density) { 12.dp.toPx() }
        if (wWeekday + gap + wDate <= available) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                MrText(weekday, 56f, weight = 200, tracking = -2f, lineHeight = 1f, scale = Scale.Fixed, shadow = HeaderShadow)
                MrText(date, 15f, Modifier.padding(bottom = 4.dp), color = Mr.TextDate, lineHeight = 1.35f, scale = Scale.Fixed, shadow = HeaderShadow)
            }
        } else {
            // A long weekday: the date moves underneath, then the weekday shrinks, down to 40.
            val size = if (wWeekday <= available) 56f else (56f * available / wWeekday).coerceIn(40f, 56f)
            Column {
                MrText(weekday, size, weight = 200, tracking = -2f, lineHeight = 1f, scale = Scale.Fixed, shadow = HeaderShadow, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Visible)
                MrText(date, 15f, Modifier.padding(top = 4.dp), color = Mr.TextDate, scale = Scale.Fixed, shadow = HeaderShadow)
            }
        }
    }
}

@Composable
private fun EditBar(ui: LauncherUi) {
    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        MrText("EDITING START", 12f, Modifier.weight(1f), weight = 700, tracking = 1f, scale = Scale.Free)
        CircleButton(Glyphs.Settings, "Settings", { ui.openSettings() }, inner = 36.dp, glyphSize = 18.dp, stroke = 1.75f)
        Spacer(Modifier.width(4.dp))
        CircleButton(Glyphs.Check, "Done", { ui.endEdit() }, inner = 36.dp, fill = Color.White, tint = Mr.Bg, glyphSize = 18.dp, stroke = 2.5f)
    }
}

/** Unpin at the top right and resize at the bottom right of the lifted tile, with its dashed outline. */
@Composable
private fun EditHandles(ui: LauncherUi, spec: TileSpec, counts: Map<String, Int>) {
    val live = unreadFor(ui, spec, counts) > 0
    Box(
        Modifier.fillMaxSize().drawBehind {
            drawRoundRect(
                Color.White,
                style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
                cornerRadius = CornerRadius(5.dp.toPx()),
            )
        },
    ) {
        CircleButton(
            Glyphs.Close, "Unpin", { ui.unpin(spec.id, tileName(ui, spec)) },
            Modifier.align(Alignment.TopEnd).offset(14.dp, (-14).dp),
            inner = 30.dp, fill = Color.White, tint = Mr.Bg, glyphSize = 14.dp, stroke = 2.5f,
        )
        if (allowedSizes(spec.kind, live).size > 1) {
            CircleButton(
                Glyphs.Resize, "Resize", { ui.resize(spec.id, live) },
                Modifier.align(Alignment.BottomEnd).offset(14.dp, 14.dp),
                inner = 30.dp, fill = Color.White, tint = Mr.Bg, glyphSize = 14.dp, stroke = 2.5f,
            )
        }
    }
}

/** For anyone who can't swipe: the three ways in as buttons. Hidden unless asked for. */
@Composable
private fun EndButtons(ui: LauncherUi, pages: List<StagePage>, modifier: Modifier = Modifier) {
    // A long press anywhere on the row, a button included, opens its menu: Start's own
    // long-press handler does that, since it knows where this row begins.
    val menu = { ui.menu = MenuTarget.EndButtons }
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Mr.TileOff))
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 20.dp), horizontalArrangement = Arrangement.SpaceAround) {
            EndButton(Glyphs.Stage, "stage", menu) { ui.openStage(pages) }
            EndButton(Glyphs.Search, "search", menu) { ui.nav.searching = true }
            EndButton(Glyphs.AllApps, "all apps", menu) { ui.nav.openApps() }
        }
    }
}

@Composable
private fun EndButton(glyph: String, label: String, onLongClick: () -> Unit, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CircleButton(glyph, label, onClick, size = 56.dp, glyphSize = 22.dp, onLongClick = onLongClick)
        MrText(label, 13f, scale = Scale.Free)
    }
}
