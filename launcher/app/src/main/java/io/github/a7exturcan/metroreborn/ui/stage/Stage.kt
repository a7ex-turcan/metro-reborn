package io.github.a7exturcan.metroreborn.ui.stage

import android.graphics.Bitmap
import android.text.format.DateFormat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.a7exturcan.metroreborn.data.Event
import io.github.a7exturcan.metroreborn.data.LiveBus
import io.github.a7exturcan.metroreborn.data.MediaState
import io.github.a7exturcan.metroreborn.data.Photo
import io.github.a7exturcan.metroreborn.data.Prefs
import io.github.a7exturcan.metroreborn.data.WallpaperMode
import io.github.a7exturcan.metroreborn.data.Weather
import io.github.a7exturcan.metroreborn.data.dayWord
import io.github.a7exturcan.metroreborn.data.degrees
import io.github.a7exturcan.metroreborn.data.durationWords
import io.github.a7exturcan.metroreborn.data.hourLabel
import io.github.a7exturcan.metroreborn.ui.LauncherUi
import io.github.a7exturcan.metroreborn.ui.Nav
import io.github.a7exturcan.metroreborn.ui.Place
import io.github.a7exturcan.metroreborn.ui.Side
import io.github.a7exturcan.metroreborn.ui.FlickDp
import io.github.a7exturcan.metroreborn.ui.StagePage
import io.github.a7exturcan.metroreborn.ui.settles
import io.github.a7exturcan.metroreborn.ui.swipeScale
import io.github.a7exturcan.metroreborn.ui.theme.Glyph
import io.github.a7exturcan.metroreborn.ui.theme.Glyphs
import io.github.a7exturcan.metroreborn.ui.theme.LocalAccent
import io.github.a7exturcan.metroreborn.ui.theme.Mr
import io.github.a7exturcan.metroreborn.ui.theme.MrText
import io.github.a7exturcan.metroreborn.ui.theme.Scale
import io.github.a7exturcan.metroreborn.ui.theme.currentLocale
import io.github.a7exturcan.metroreborn.ui.tiles.CircleButton
import io.github.a7exturcan.metroreborn.ui.tiles.Cover
import io.github.a7exturcan.metroreborn.ui.tiles.LocalWallpaper
import io.github.a7exturcan.metroreborn.ui.tiles.SongProgress
import io.github.a7exturcan.metroreborn.ui.tiles.amPm
import io.github.a7exturcan.metroreborn.ui.tiles.rememberMinute
import io.github.a7exturcan.metroreborn.ui.tiles.rememberPicture
import io.github.a7exturcan.metroreborn.ui.tiles.skyColour
import io.github.a7exturcan.metroreborn.ui.tiles.skyGlyph
import io.github.a7exturcan.metroreborn.ui.tiles.timeText
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

/** Fast 3-pass separable box blur on a tiny pre-scaled backdrop bitmap (~0.3 ms on CPU once per
 *  track change), completely avoiding a 140 px full-screen GPU BlurEffect stall on Adreno 430. */
private fun blurSmallBitmap(src: Bitmap, size: Int = 48, radius: Int = 4, passes: Int = 3): ImageBitmap {
    val scaled = Bitmap.createScaledBitmap(src, size, size, true)
    val work = if (scaled.config == Bitmap.Config.ARGB_8888 && scaled.isMutable) {
        scaled
    } else {
        scaled.copy(Bitmap.Config.ARGB_8888, true).also { if (scaled !== src) scaled.recycle() }
    }
    val w = work.width
    val h = work.height
    val pix = IntArray(w * h)
    val tmp = IntArray(w * h)
    work.getPixels(pix, 0, w, 0, 0, w, h)
    val div = radius * 2 + 1
    repeat(passes) {
        // Horizontal pass
        for (y in 0 until h) {
            val row = y * w
            var rSum = 0; var gSum = 0; var bSum = 0
            for (k in -radius..radius) {
                val c = pix[row + k.coerceIn(0, w - 1)]
                rSum += (c ushr 16) and 0xFF
                gSum += (c ushr 8) and 0xFF
                bSum += c and 0xFF
            }
            for (x in 0 until w) {
                tmp[row + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val add = pix[row + (x + radius + 1).coerceIn(0, w - 1)]
                val rem = pix[row + (x - radius).coerceIn(0, w - 1)]
                rSum += ((add ushr 16) and 0xFF) - ((rem ushr 16) and 0xFF)
                gSum += ((add ushr 8) and 0xFF) - ((rem ushr 8) and 0xFF)
                bSum += (add and 0xFF) - (rem and 0xFF)
            }
        }
        // Vertical pass
        for (x in 0 until w) {
            var rSum = 0; var gSum = 0; var bSum = 0
            for (k in -radius..radius) {
                val c = tmp[k.coerceIn(0, h - 1) * w + x]
                rSum += (c ushr 16) and 0xFF
                gSum += (c ushr 8) and 0xFF
                bSum += c and 0xFF
            }
            for (y in 0 until h) {
                pix[y * w + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val add = tmp[(y + radius + 1).coerceIn(0, h - 1) * w + x]
                val rem = tmp[(y - radius).coerceIn(0, h - 1) * w + x]
                rSum += ((add ushr 16) and 0xFF) - ((rem ushr 16) and 0xFF)
                gSum += ((add ushr 8) and 0xFF) - ((rem ushr 8) and 0xFF)
                bSum += (add and 0xFF) - (rem and 0xFF)
            }
        }
    }
    work.setPixels(pix, 0, w, 0, 0, w, h)
    return work.asImageBitmap()
}

/**
 * The stage: full-screen pages for what is happening now. At rest it shows as a blurred arc on
 * the left edge of Start; dragging right grows the arc into the whole screen.
 */
@Composable
fun Stage(ui: LauncherUi, prefs: Prefs, pages: List<StagePage>, topInset: Dp, bottomInset: Dp) {
    if (pages.isEmpty()) return
    val nav = ui.nav
    val currentPages by rememberUpdatedState(pages)
    val media by LiveBus.media.collectAsStateWithLifecycle()
    val photos by ui.feeds.photos.collectAsStateWithLifecycle()
    val calendar by ui.feeds.calendar.collectAsStateWithLifecycle()
    val weather by ui.feeds.weather.collectAsStateWithLifecycle()
    val onTop = nav.place == Place.Stage && !nav.closing
    // Keep Stage above Start for the entire open/drag/close flight without recomposing Stage on
    // every frame of nav.stageP (derivedStateOf only invalidates when crossing 0.002f).
    val aboveStart by remember {
        derivedStateOf { nav.place == Place.Stage || (nav.side == Side.Stage && nav.stageP > 0.002f) }
    }
    val markers by animateFloatAsState(if (onTop && pages.size > 1) 1f else 0f, tween(300), label = "markers")
    val arcPath = remember { Path() }
    val activeAccent = stageColour(prefs, media)
    val arcColor = when (nav.page) {
        StagePage.NowPlaying -> activeAccent
        StagePage.Photos -> photos.firstOrNull()?.let { activeAccent } ?: Mr.Cobalt
        StagePage.NextUp -> Mr.Cobalt
        StagePage.Weather -> weather?.let { skyColour(it.sky) } ?: activeAccent
    }
    val arcPhoto = remember(nav.page, media?.art, photos.firstOrNull()?.uri) {
        if (nav.page == StagePage.NowPlaying) {
            media?.art?.let { blurSmallBitmap(it.asAndroidBitmap(), size = 36, radius = 5, passes = 3) }
        } else {
            null
        }
    }
    val photoThumb = if (nav.page == StagePage.Photos && photos.isNotEmpty()) {
        rememberPicture(ui.feeds, photos.first().uri, 96.dp)
    } else {
        null
    }
    val blurredPhotoArc = remember(photoThumb) {
        photoThumb?.let { blurSmallBitmap(it.asAndroidBitmap(), size = 36, radius = 5, passes = 3) }
    }

    // A page that went away (the song stopped) can't stay the current one.
    LaunchedEffect(pages) {
        if (nav.page !in pages) nav.page = ui.pickPage(pages, null)
    }
    LaunchedEffect(nav.page, nav.place) {
        if (nav.place == Place.Stage) ui.rememberPage(nav.page)
    }

    BoxWithConstraints(Modifier.fillMaxSize().zIndex(if (aboveStart) 2f else 0f)) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val density = LocalDensity.current
        val s = swipeScale(density.density)
        val exclHalf = with(density) { 100.dp.toPx() }
        val exclWide = with(density) { 40.dp.toPx() }
        val widthRatio = maxWidth.value / 390f

        fun yOf(page: StagePage): Float {
            val n = currentPages.size
            val i = currentPages.indexOf(nav.page).coerceAtLeast(0)
            val j = currentPages.indexOf(page)
            val dy = nav.pageDy
            return when {
                j == i -> dy
                dy < 0f && j == (i + 1) % n -> h + dy
                dy > 0f && j == (i - 1 + n) % n -> -h + dy
                else -> Float.NaN
            }
        }

        // Stationary gesture wrapper: MUST NOT be translated so ch.position and VelocityTracker
        // stay in fixed screen coordinates. Attached ONLY while Stage is open so Start below
        // receives touches unimpeded when Stage is closed.
        val gestureMod = if (nav.place == Place.Stage) {
            Modifier
                .systemGestureExclusion { c ->
                    // Claim up to Android's 200 dp per-edge allowance on the right edge while Stage is open.
                    val cy = c.size.height / 2f
                    Rect(c.size.width - exclWide, cy - exclHalf, c.size.width.toFloat(), cy + exclHalf)
                }
                .pointerInput(w) {
                    val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        if (nav.place != Place.Stage || nav.live) return@awaitEachGesture
                        val travel = w.coerceAtLeast(1f)
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        var mode = 0 // 1 between pages, 2 closing
                        var base = 0f
                        var dragStartX = down.position.x
                        try {
                            while (true) {
                                val ev = awaitPointerEvent(PointerEventPass.Initial)
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                val dx = ch.position.x - down.position.x
                                val dy = ch.position.y - down.position.y
                                tracker.addPosition(ch.uptimeMillis, ch.position)
                                if (!ch.pressed) {
                                    if (mode == 1) finishPaging(nav, currentPages, h, 80f * s)
                                    // Past 96 dp, or a quick flick to the left, closes smoothly with velocity.
                                    if (mode == 2) {
                                        val vx = tracker.calculateVelocity().x
                                        val shouldClose = settles((1f - nav.stageP) * travel, 96f * s, -vx, FlickDp * s)
                                        nav.release(open = !shouldClose, velocityP = vx / travel)
                                    }
                                    if (mode != 0) ch.consume()
                                    mode = 0
                                    break
                                }
                                if (mode == 0) {
                                    if (abs(dx) < slop && abs(dy) < slop) continue
                                    if (abs(dy) > abs(dx)) {
                                        if (currentPages.size < 2) break
                                        mode = 1
                                        nav.cancelPageSettle()
                                        base = nav.pageDy
                                    } else if (dx < 0) {
                                        mode = 2
                                        dragStartX = ch.position.x
                                        nav.grab(Side.Stage, closing = true)
                                    } else {
                                        break
                                    }
                                }
                                if (mode == 1) nav.pageDy = (base + dy).coerceIn(-h, h)
                                if (mode == 2) {
                                    val movedLeft = (dragStartX - ch.position.x).coerceIn(0f, travel)
                                    nav.drag(1f - movedLeft / travel)
                                }
                                ch.consume()
                            }
                        } finally {
                            if (mode == 1) finishPaging(nav, currentPages, h, Float.MAX_VALUE)
                            if (mode == 2) nav.release(open = true)
                        }
                    }
                }
        } else {
            Modifier
        }

        Box(Modifier.fillMaxSize().then(gestureMod)) {
            // Iconic curved blurry Spotlight edge arc on the left edge of Start at rest (p == 0).
            // Uses a pre-blurred 36x36 bitmap + curved oval clip + soft edge fade -> 0 ms GPU blur
            // cost during drags and fades out cleanly over p = 0..0.08 as the opaque Stage slides in.
            if (prefs.showArc) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = nav.stageP
                            val hideForApps = nav.side == Side.Apps && nav.appsP > 0f
                            alpha = if (hideForApps || p >= 0.08f) 0f else (1f - p / 0.08f).coerceIn(0f, 1f)
                        }
                        .drawBehind {
                            val rx = 56f * s
                            val ry = size.height * 0.56f
                            arcPath.reset()
                            arcPath.addOval(Rect(-rx, size.height / 2f - ry, rx, size.height / 2f + ry))
                            clipPath(arcPath) {
                                val bmp = arcPhoto ?: blurredPhotoArc
                                if (bmp != null) {
                                    drawImage(
                                        bmp,
                                        dstSize = IntSize((rx * 1.4f).toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)),
                                        filterQuality = FilterQuality.Medium,
                                        alpha = 0.85f,
                                    )
                                } else {
                                    drawRect(
                                        Brush.horizontalGradient(
                                            listOf(arcColor.copy(alpha = 0.80f), arcColor.copy(alpha = 0.35f), Color.Transparent),
                                            startX = 0f,
                                            endX = rx,
                                        ),
                                        size = androidx.compose.ui.geometry.Size(rx, size.height),
                                    )
                                }
                                // Soft blurry feathered falloff into the Start background
                                drawRect(
                                    Brush.horizontalGradient(
                                        listOf(Color.Transparent, Mr.Bg.copy(alpha = 0.45f), Mr.Bg),
                                        startX = rx * 0.35f,
                                        endX = rx,
                                    ),
                                    size = androidx.compose.ui.geometry.Size(rx, size.height),
                                )
                            }
                        },
                )
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = nav.stageP
                        if (p <= 0.002f) {
                            alpha = 0f
                            translationX = -size.width
                            return@graphicsLayer
                        }
                        if (nav.reduceMotion) {
                            translationX = 0f
                            alpha = p
                            return@graphicsLayer
                        }
                        translationX = -size.width * (1f - p)
                        alpha = (p / 0.06f).coerceIn(0f, 1f)
                    },
            ) {
            pages.forEach { page ->
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val y = yOf(page)
                        if (y.isNaN()) {
                            // Out of sight and out of reach: a hidden page must not take taps.
                            alpha = 0f
                            translationY = h * 3f
                        } else {
                            translationY = if (nav.reduceMotion) 0f else y
                            alpha = 1f - min(1f, abs(y) / h) * (if (nav.reduceMotion) 1f else 0.6f)
                        }
                    },
                ) {
                    // Text moves a little faster than the picture, and fades in with the reveal.
                    val text = Modifier.graphicsLayer {
                        val y = yOf(page)
                        translationY = if (y.isNaN() || nav.reduceMotion) 0f else y * 0.35f
                        alpha = nav.stageP
                    }
                    val active = nav.place == Place.Stage && nav.page == page
                    when (page) {
                        StagePage.NowPlaying -> NowPlayingPage(ui, prefs, media, text, topInset, active)
                        StagePage.Photos -> PhotosPage(ui, photos, text, bottomInset)
                        StagePage.NextUp -> NextUpPage(ui, calendar.next, text, topInset, widthRatio)
                        StagePage.Weather -> WeatherPage(weather, text, topInset, bottomInset, widthRatio)
                    }
                }
            }

            StageClock(Modifier.padding(start = 16.dp, top = topInset + 12.dp).graphicsLayer { alpha = nav.stageP })

            // Page markers on the right edge: they grow and shrink with the drag.
            Column(Modifier.align(Alignment.CenterEnd).graphicsLayer { alpha = markers }) {
                pages.forEachIndexed { j, page ->
                    Box(
                        Modifier
                            .size(44.dp)
                            .semantics {
                                contentDescription = page.label
                                role = Role.Tab
                                selected = nav.page == page
                            }
                            .clickable(remember { MutableInteractionSource() }, indication = null, enabled = onTop) {
                                val i = pages.indexOf(nav.page)
                                if (j != i) nav.settlePage(if (j > i) 1 else -1, page, h)
                            }
                            .drawBehind {
                                val n = currentPages.size
                                val i = currentPages.indexOf(nav.page).coerceAtLeast(0)
                                val pos = i - nav.pageDy / h
                                val dRaw = (((j - pos) % n) + n) % n
                                val dist = min(dRaw, n - dRaw)
                                val g = (1f - dist).coerceIn(0f, 1f)
                                val bw = 6.dp.toPx()
                                val bh = (6f + 18f * g).dp.toPx()
                                drawRect(
                                    Color.White.copy(alpha = 0.45f + 0.55f * g),
                                    topLeft = Offset((size.width - bw) / 2f, (size.height - bh) / 2f),
                                    size = androidx.compose.ui.geometry.Size(bw, bh),
                                )
                            },
                    )
                }
            }
            }
        }
    }
}

private fun finishPaging(nav: Nav, pages: List<StagePage>, h: Float, threshold: Float) {
    val n = pages.size
    val i = pages.indexOf(nav.page).coerceAtLeast(0)
    val dy = nav.pageDy
    when {
        n > 1 && dy < -threshold -> nav.settlePage(1, pages[(i + 1) % n], h)
        n > 1 && dy > threshold -> nav.settlePage(-1, pages[(i - 1 + n) % n], h)
        else -> nav.settlePage(0, nav.page, h)
    }
}

/** Our small clock: the stage hides the status bar, like a photo viewer. */
@Composable
private fun StageClock(modifier: Modifier = Modifier) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(60_000 - System.currentTimeMillis() % 60_000)
            now = System.currentTimeMillis()
        }
    }
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        MrText(timeText(now), 20f, weight = 300, scale = Scale.Fixed)
        val ap = amPm(now)
        if (ap.isNotEmpty()) MrText(" $ap", 12f, Modifier.padding(bottom = 2.dp), color = Mr.TextSecond, scale = Scale.Fixed)
    }
}

/** The colour the now playing page takes: the cover's vivid colour, or the accent. */
@Composable
fun stageColour(prefs: Prefs, media: MediaState?): Color {
    val accent = LocalAccent.current
    return if (prefs.stageColourFromArt) media?.vivid ?: accent else accent
}

@Composable
private fun NowPlayingPage(ui: LauncherUi, prefs: Prefs, media: MediaState?, text: Modifier, topInset: Dp, active: Boolean) {
    val colour = stageColour(prefs, media)
    val onColour = if (colour.luminance() > 0.4f) Color(0xFF06100A) else Color.White
    // Pre-blur a 48x48 copy of the cover once on CPU (~0.3 ms) so NowPlaying never runs a
    // full-screen 140 px GPU BlurEffect per frame during slide animations on Adreno 430.
    val backdrop = remember(media?.art) {
        media?.art?.let { blurSmallBitmap(it.asAndroidBitmap(), size = 48, radius = 4, passes = 3) }
    }
    val filter = remember {
        ColorFilter.colorMatrix(
            ColorMatrix().apply {
                setToSaturation(1.3f)
                timesAssign(ColorMatrix(floatArrayOf(0.55f, 0f, 0f, 0f, 0f, 0f, 0.55f, 0f, 0f, 0f, 0f, 0f, 0.55f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
            },
        )
    }
    Box(Modifier.fillMaxSize().clipToBounds().background(Mr.Bg)) {
        if (backdrop != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        // Fill the screen with the pre-blurred middle of the cover (bilinear upscale = 0 ms GPU blur).
                        val side = (backdrop.width * size.width / size.height).toInt().coerceIn(1, backdrop.width)
                        drawImage(
                            backdrop,
                            srcOffset = IntOffset((backdrop.width - side) / 2, 0), srcSize = IntSize(side, backdrop.height),
                            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                            colorFilter = filter, filterQuality = FilterQuality.Medium,
                        )
                    },
            )
        } else {
            Box(Modifier.fillMaxSize().drawBehind { drawRect(colour.copy(alpha = 0.25f)) })
        }
        if (media == null) return@Box
        BoxWithConstraints(Modifier.fillMaxSize().padding(top = topInset + 64.dp, start = 16.dp, end = 16.dp)) {
            val cover = min(maxWidth.value - 28f, maxHeight.value - 330f).coerceAtLeast(160f).dp
            Column(
                Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null) { ui.openMusic() },
            ) {
                Cover(media.art, Modifier.size(cover))
                Column(text) {
                    MrText(
                        media.title, 64f, Modifier.padding(top = 24.dp).offset(x = (-4).dp).fillMaxWidth(),
                        weight = 200, tracking = -3.5f, lineHeight = 0.95f, scale = Scale.Fixed,
                        softWrap = false, overflow = TextOverflow.Clip,
                    )
                    val line = listOf(media.artist, media.album).filter { it.isNotBlank() }.joinToString(" · ")
                    MrText(line, 20f, Modifier.padding(top = 10.dp), weight = 300, scale = Scale.Free)
                    SongProgress(media, colour, Color.White.copy(alpha = 0.25f), Modifier.padding(top = 22.dp), running = active)
                    Row(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircleButton(Glyphs.Previous, "Previous", { LiveBus.previous() }, size = 52.dp, glyphSize = 18.dp, filledGlyph = true)
                        CircleButton(
                            if (media.playing) Glyphs.Pause else Glyphs.Play, if (media.playing) "Pause" else "Play",
                            { LiveBus.playPause(ui.activity) },
                            size = 68.dp, glyphSize = 24.dp, fill = colour, tint = onColour, filledGlyph = true,
                        )
                        CircleButton(Glyphs.Next, "Next", { LiveBus.next() }, size = 52.dp, glyphSize = 18.dp, filledGlyph = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotosPage(ui: LauncherUi, photos: List<Photo>, text: Modifier, bottomInset: Dp) {
    var index by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize().background(Mr.Bg)) {
        if (photos.isEmpty()) return@Box
        val photo = photos[index.coerceIn(0, photos.size - 1)]
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val bmp = rememberPicture(ui.feeds, photo.uri, maxHeight)
            if (bmp != null) {
                Image(
                    bmp, "photo from ${photoDate(photo.takenAt)}",
                    Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null) { ui.openPhotos(photo.uri) },
                    contentScale = ContentScale.Crop,
                )
            }
        }
        // Photos have no titles, so the label is the date and the folder. Swipes stay free for
        // leaving and changing page: two circles step through the photos.
        Row(
            text.align(Alignment.BottomStart).padding(start = 16.dp, end = 60.dp, bottom = bottomInset + 72.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.background(Mr.Chip).padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                MrText(photoDate(photo.takenAt), 22f, weight = 300, scale = Scale.Free)
                MrText("${photo.folder} · ${index + 1} of ${photos.size}", 13f, color = Mr.TextSecond, scale = Scale.Free)
            }
            Box(Modifier.weight(1f))
            if (photos.size > 1) {
                CircleButton(Glyphs.ChevronLeft, "Previous photo", { index = (index + photos.size - 1) % photos.size }, glyphSize = 18.dp, stroke = 2.5f, backdrop = Mr.Chip)
                CircleButton(Glyphs.ChevronRight, "Next photo", { index = (index + 1) % photos.size }, glyphSize = 18.dp, stroke = 2.5f, backdrop = Mr.Chip)
            }
        }
    }
}

private fun photoDate(time: Long): String =
    SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(time)).lowercase(Locale.getDefault())

@Composable
private fun NextUpPage(ui: LauncherUi, event: Event?, text: Modifier, topInset: Dp, s: Float) {
    val wp = LocalWallpaper.current
    val context = LocalContext.current
    // A stage without its own picture uses the wallpaper, darkened.
    val useWallpaper = wp?.image != null && wp.mode != WallpaperMode.None
    Box(
        Modifier.fillMaxSize().drawBehind {
            if (useWallpaper && wp != null) {
                drawRect(Mr.Bg)
                wp.draw(this, Offset(wp.left(), 0f))
                drawRect(Color.Black.copy(alpha = 0.5f))
            } else {
                drawRect(Mr.Cobalt)
            }
        },
    ) {
        if (event == null) return@Box
        Column(
            text.fillMaxSize().padding(top = topInset + 92.dp, start = 16.dp, end = 16.dp)
                .clickable(remember { MutableInteractionSource() }, indication = null) { ui.openCalendar(event) },
        ) {
            val now = System.currentTimeMillis()
            MrText(if (event.begin <= now) "now" else dayWord(event.begin, now), 20f, weight = 600, scale = Scale.Free)
            val is24 = DateFormat.is24HourFormat(context)
            Row(verticalAlignment = Alignment.Bottom) {
                // 128 px fits five digits across a 390 px screen; scale with the real width.
                MrText(
                    timeText(event.begin), 128f * min(1f, s).coerceAtLeast(0.7f),
                    Modifier.offset(x = (-5).dp), weight = 200, tracking = -7f, lineHeight = 1f, scale = Scale.Fixed,
                    softWrap = false, overflow = TextOverflow.Visible,
                )
                if (!is24) MrText(amPm(event.begin), 20f, Modifier.padding(bottom = 22.dp), weight = 300, scale = Scale.Fixed)
            }
            MrText(event.title, 48f, Modifier.padding(top = 8.dp), weight = 300, tracking = -1.5f, lineHeight = 1.1f, scale = Scale.Fixed, maxLines = 2)
            val detail = listOf(event.place, durationWords(event.end - event.begin)).filter { it.isNotBlank() }.joinToString(" · ")
            MrText(detail, 17f, Modifier.padding(top = 10.dp), color = Color(0xFFE3E9FC), scale = Scale.Free)
            Row(Modifier.padding(top = 40.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                if (event.joinUrl != null) {
                    LabelledCircle("join") {
                        CircleButton(Glyphs.Video, "Join", { ui.join(event) }, size = 56.dp, glyphSize = 22.dp, fill = Color.White, tint = Mr.Cobalt)
                    }
                }
                if (event.place.isNotBlank()) {
                    LabelledCircle("directions") {
                        CircleButton(Glyphs.Directions, "Directions", { ui.directions(event) }, size = 56.dp, glyphSize = 22.dp)
                    }
                }
            }
        }
    }
}

/** Now, the next five hours and five days, on the colour of the sky. */
@Composable
private fun WeatherPage(weather: Weather?, text: Modifier, topInset: Dp, bottomInset: Dp, s: Float) {
    val context = LocalContext.current
    val locale = currentLocale()
    Box(Modifier.fillMaxSize().clipToBounds().background(weather?.let { skyColour(it.sky) } ?: Mr.TileOff)) {
        if (weather == null) return@Box
        // The sky's glyph, very large and faint, running off the right edge.
        Glyph(
            skyGlyph(weather.sky), 420.dp,
            Modifier.align(Alignment.TopEnd).offset(x = 150.dp, y = topInset + 52.dp),
            color = Color.White.copy(alpha = 0.12f), stroke = 0.6f,
        )
        BoxWithConstraints(
            // The right side stays clear of the page markers.
            text.fillMaxSize().padding(top = topInset + 100.dp, start = 16.dp, end = 36.dp, bottom = bottomInset + 16.dp),
        ) {
            val big = 160f * min(1f, s).coerceAtLeast(0.7f)
            // A short screen shows fewer days rather than cutting one in half.
            val days = weather.days.take(((maxHeight - big.dp - 180.dp) / 44.dp).toInt().coerceIn(0, 5))
            val hours = weather.hoursAhead(rememberMinute(), 5)
            val is24 = DateFormat.is24HourFormat(context)
            Column(Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
                val place = if (weather.place.isBlank()) "" else " · ${weather.place}"
                MrText("weather$place".uppercase(locale), 13f, weight = 600, tracking = 1f, scale = Scale.Free)
                MrText(
                    degrees(weather.temp), big, Modifier.offset(x = (-8).dp),
                    weight = 200, tracking = -10f, lineHeight = 0.95f, scale = Scale.Fixed,
                    softWrap = false, overflow = TextOverflow.Visible,
                )
                MrText(
                    "${weather.condition} · h ${degrees(weather.high)} · l ${degrees(weather.low)}", 22f,
                    weight = 300, maxLines = 2, lineHeight = 1.2f, scale = Scale.Free,
                )
                if (hours.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().padding(top = 28.dp, end = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        hours.forEach { h ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                MrText(hourLabel(h.hour, is24, minutes = false), 13f, scale = Scale.Free)
                                Glyph(skyGlyph(h.sky), 22.dp)
                                MrText(degrees(h.temp), 17f, scale = Scale.Free)
                            }
                        }
                    }
                }
                Column(Modifier.padding(top = 24.dp)) {
                    days.forEach { d ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .drawBehind { drawRect(Color.White.copy(alpha = 0.2f), size = androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx())) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            val name = DayOfWeek.of(d.weekday).getDisplayName(TextStyle.SHORT, locale).lowercase(locale).trimEnd('.')
                            MrText(name, 17f, Modifier.width(44.dp), scale = Scale.Fixed)
                            Glyph(skyGlyph(d.sky), 22.dp)
                            Box(Modifier.weight(1f))
                            MrText(degrees(d.high), 17f, scale = Scale.Fixed)
                            MrText(degrees(d.low), 17f, Modifier.width(44.dp), color = Color(0xFFCFE3EA), align = TextAlign.End, scale = Scale.Fixed)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LabelledCircle(label: String, circle: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        circle()
        MrText(label, 13f, scale = Scale.Free)
    }
}
