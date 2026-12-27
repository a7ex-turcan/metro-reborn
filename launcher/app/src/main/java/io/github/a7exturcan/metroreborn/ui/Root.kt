package io.github.a7exturcan.metroreborn.ui

import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.a7exturcan.metroreborn.R
import io.github.a7exturcan.metroreborn.data.Keys
import io.github.a7exturcan.metroreborn.data.LiveBus
import io.github.a7exturcan.metroreborn.data.Prefs
import io.github.a7exturcan.metroreborn.data.WallpaperMode
import io.github.a7exturcan.metroreborn.ui.apps.AppList
import io.github.a7exturcan.metroreborn.ui.apps.MenuRow
import io.github.a7exturcan.metroreborn.ui.firstrun.FirstRun
import io.github.a7exturcan.metroreborn.ui.search.Search
import io.github.a7exturcan.metroreborn.ui.settings.SettingsScreen
import io.github.a7exturcan.metroreborn.ui.stage.Stage
import io.github.a7exturcan.metroreborn.ui.start.PullThreshold
import io.github.a7exturcan.metroreborn.ui.start.Start
import io.github.a7exturcan.metroreborn.ui.theme.Glyph
import io.github.a7exturcan.metroreborn.ui.theme.Glyphs
import io.github.a7exturcan.metroreborn.ui.theme.LocalAccent
import io.github.a7exturcan.metroreborn.ui.theme.Mr
import io.github.a7exturcan.metroreborn.ui.theme.MrText
import io.github.a7exturcan.metroreborn.ui.theme.Scale
import io.github.a7exturcan.metroreborn.ui.tiles.LocalWallpaper
import io.github.a7exturcan.metroreborn.ui.tiles.WallpaperModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Which stage pages exist right now: switched on in settings and with something to show. */
@Composable
fun stagePages(ui: LauncherUi, prefs: Prefs): List<StagePage> {
    val media by LiveBus.media.collectAsStateWithLifecycle()
    val photos by ui.feeds.photos.collectAsStateWithLifecycle()
    val calendar by ui.feeds.calendar.collectAsStateWithLifecycle()
    val weather by ui.feeds.weather.collectAsStateWithLifecycle()
    val hasMedia = media != null
    val hasPhotos = photos.isNotEmpty()
    val hasEvent = calendar.next != null
    val hasWeather = weather != null
    return remember(prefs.pageNowPlaying, prefs.pagePhotos, prefs.pageNextUp, prefs.pageWeather, hasMedia, hasPhotos, hasEvent, hasWeather) {
        buildList {
            if (prefs.pageNowPlaying && hasMedia) add(StagePage.NowPlaying)
            if (prefs.pagePhotos && hasPhotos) add(StagePage.Photos)
            if (prefs.pageNextUp && hasEvent) add(StagePage.NextUp)
            if (prefs.pageWeather && hasWeather) add(StagePage.Weather)
        }
    }
}

@Composable
private fun rememberWallpaper(ui: LauncherUi, prefs: Prefs, systemPath: String?, screen: Size, s: Float): WallpaperModel? {
    val nav = ui.nav
    val wanted = prefs.wallpaper != WallpaperMode.None
    val loaded by produceState<Pair<Bitmap, Bitmap>?>(null, prefs.wallpaperUri, systemPath, screen.height, wanted) {
        val uri = prefs.wallpaperUri
        val path = systemPath?.trim()?.takeIf { it.isNotEmpty() }
        value = if (!wanted || screen.height <= 0f) null else withContext(Dispatchers.IO) {
            val fromPath = path?.let { p ->
                val f = java.io.File(p)
                if (f.isFile && f.canRead()) {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(p, opts)
                    val target = screen.height.toInt().coerceAtLeast(1080)
                    var sample = 1
                    while (opts.outHeight / (sample * 2) >= target) sample *= 2
                    BitmapFactory.decodeFile(p, BitmapFactory.Options().apply { inSampleSize = sample })
                } else null
            }
            // Until a picture is chosen, and if the chosen one can't be read: the built-in panorama.
            val full = fromPath
                ?: uri?.let { ui.feeds.decodeSampled(Uri.parse(it), screen.height.toInt()) }
                ?: BitmapFactory.decodeResource(ui.activity.resources, R.drawable.default_wallpaper)
                ?: return@withContext null
            val tinyW = 48
            val tinyH = (tinyW.toFloat() * full.height / full.width).toInt().coerceAtLeast(1)
            full to Bitmap.createScaledBitmap(full, tinyW, tinyH, true)
        }
    }
    val pair = loaded
    return remember(pair, prefs.wallpaper, prefs.glass, screen) {
        if (pair == null || prefs.wallpaper == WallpaperMode.None) return@remember null
        val tiny = pair.second
        val pixels = IntArray(tiny.width * tiny.height).also { tiny.getPixels(it, 0, tiny.width, 0, 0, tiny.width, tiny.height) }
        var model: WallpaperModel? = null
        model = WallpaperModel(
            mode = prefs.wallpaper,
            glass = prefs.glass,
            image = pair.first.asImageBitmap(),
            tiny = tiny.asImageBitmap(),
            tinyPixels = pixels,
            screen = screen,
            // One wide picture behind everything: it pans slowly between the stage, Start and all apps.
            left = {
                val m = model!!
                val base = -(m.drawnWidth - screen.width) / 2f
                val room = (m.drawnWidth - screen.width) / 2f
                val pan = if (nav.reduceMotion) 0f else (180f * s).coerceAtMost(room) * (nav.stageP - nav.appsP)
                base + pan
            },
        )
        model
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LauncherRoot(ui: LauncherUi) {
    val prefsOrNull by ui.store.prefs.collectAsStateWithLifecycle()
    val prefs = prefsOrNull
    if (prefs == null) {
        Box(Modifier.fillMaxSize().background(Mr.Bg))
        return
    }
    val nav = ui.nav
    val density = LocalDensity.current
    val top = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val pages = stagePages(ui, prefs)
    val context = LocalContext.current
    fun readSecure(key: String): String? = runCatching {
        Settings.Secure.getString(context.contentResolver, key)
    }.getOrNull()

    var systemAccentHex by remember { mutableStateOf(readSecure("metro_accent_color")) }
    var systemWallpaperMode by remember { mutableStateOf(readSecure("metro_wallpaper_mode")) }
    var systemTileGlass by remember { mutableStateOf(readSecure("metro_tile_glass")) }
    var systemWallpaperPath by remember { mutableStateOf(readSecure("metro_wallpaper_path")) }

    DisposableEffect(context) {
        val obs = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                systemAccentHex = readSecure("metro_accent_color")
                systemWallpaperMode = readSecure("metro_wallpaper_mode")
                systemTileGlass = readSecure("metro_tile_glass")
                systemWallpaperPath = readSecure("metro_wallpaper_path")
            }
        }
        listOf("metro_accent_color", "metro_wallpaper_mode", "metro_tile_glass", "metro_wallpaper_path").forEach { key ->
            runCatching {
                context.contentResolver.registerContentObserver(
                    Settings.Secure.getUriFor(key),
                    false,
                    obs,
                )
            }
        }
        onDispose {
            runCatching { context.contentResolver.unregisterContentObserver(obs) }
        }
    }
    val effectivePrefs = remember(prefs, systemWallpaperMode, systemTileGlass) {
        val wp = systemWallpaperMode?.trim()?.takeIf { it.isNotEmpty() }?.let { WallpaperMode.of(it) } ?: prefs.wallpaper
        val gl = when (systemTileGlass?.trim()) {
            "1", "true" -> true
            "0", "false" -> false
            else -> prefs.glass
        }
        if (wp == prefs.wallpaper && gl == prefs.glass) prefs else prefs.copy(wallpaper = wp, glass = gl)
    }
    val accent = remember(systemAccentHex, effectivePrefs.accent) {
        val hex = systemAccentHex?.trim()
        if (!hex.isNullOrEmpty()) {
            runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(effectivePrefs.accent.color)
        } else {
            effectivePrefs.accent.color
        }
    }
    // A tap on a tile can open its stage page: it needs to know which pages exist right now.
    SideEffect { ui.pages = pages }

    // A home screen never closes on back: with nothing open, back does nothing.
    BackHandler { ui.back() }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(Mr.Bg).semantics {
            // The swipes, for anyone using TalkBack or Switch Access.
            customActions = listOf(
                CustomAccessibilityAction("open stage") { ui.openStage(pages); true },
                CustomAccessibilityAction("open all apps") { nav.openApps(); true },
                CustomAccessibilityAction("search") { nav.searching = true; true },
            )
        },
    ) {
        val screen = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val s = swipeScale(density.density)
        val wallpaper = rememberWallpaper(ui, effectivePrefs, systemWallpaperPath, screen, s)
        val blur by animateFloatAsState(if (nav.searching) 1f else 0f, tween(300), label = "searchBlur")
        val appsVisible by remember { derivedStateOf { nav.appsP > 0f || nav.place == Place.Apps } }
        // Pre-warm All Apps off-screen right after first frame so swiping left never cold-composes the list mid-gesture.
        var appsWarm by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(500L)
            appsWarm = true
        }

        CompositionLocalProvider(LocalAccent provides accent, LocalUi provides ui, LocalWallpaper provides wallpaper) {
            if (wallpaper != null && wallpaper.mode == WallpaperMode.Behind) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val r = blur * 10.dp.toPx() * 1.7f
                            renderEffect = if (r > 0.5f && !nav.reduceMotion) BlurEffect(r, r, TileMode.Clamp) else null
                            val z = 1f + 0.05f * blur
                            scaleX = z
                            scaleY = z
                        }
                        .drawBehind {
                            wallpaper.draw(this, Offset(wallpaper.left(), 0f))
                            // 32% dark everywhere, more behind the app list.
                            drawRect(Color.Black.copy(alpha = (0.32f + 0.42f * nav.appsP).coerceAtMost(0.8f)))
                        },
                )
            }

            Stage(ui, effectivePrefs, pages, top, bottom)

            // Fades in above Start as it is pulled down.
            PullPill(nav, accent, Modifier.padding(start = 16.dp, end = 16.dp, top = top + 10.dp).zIndex(1f))

            Box(Modifier.fillMaxSize().zIndex(1f)) {
                Start(ui, effectivePrefs, pages, top, bottom)
            }

            if (appsWarm || appsVisible) {
                Box(Modifier.fillMaxSize().zIndex(3f)) { AppList(ui, effectivePrefs, top, bottom) }
            }

            AnimatedVisibility(nav.searching, Modifier.zIndex(5f), enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
                Search(ui, effectivePrefs, top, bottom)
            }

            AnimatedVisibility(ui.overlay == Overlay.Settings, Modifier.zIndex(6f), enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
                SettingsScreen(ui, effectivePrefs, top, bottom)
            }

            if (!effectivePrefs.firstRunDone) {
                Box(Modifier.fillMaxSize().zIndex(7f)) { FirstRun(ui, effectivePrefs, top, bottom) }
            }

            val endMenu = ui.menu is MenuTarget.EndButtons
            BottomPanel(endMenu, bottom, onDismiss = { ui.menu = null }) {
                MenuRow(Glyphs.Hide, "hide these buttons") {
                    ui.store.edit { it[Keys.EndButtons] = false }
                    ui.menu = null
                }
                MenuRow(Glyphs.Settings, "settings") { ui.openSettings(0) }
            }

            val ask = ui.sheet
            BottomPanel(ask != null, bottom, onDismiss = { ui.sheet = null }) {
                if (ask != null) AskSheet(ask, onAllow = { ui.grant(ask) }, onLater = { ui.sheet = null })
            }
        }
    }
}

/** The search bar that shows while Start is pulled down: "keep pulling", then "release to search". */
@Composable
private fun PullPill(nav: Nav, accent: Color, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val th = with(density) { PullThreshold.toPx() }
    val from = with(density) { 40.dp.toPx() }
    val past by remember { derivedStateOf { nav.pullPx >= th } }
    Column(
        modifier.fillMaxWidth().graphicsLayer {
            alpha = ((nav.pullPx - from) / (th - from)).coerceIn(0f, 1f)
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val z = 0.9f + 0.1f * (nav.pullPx / th).coerceAtMost(1f)
                    scaleX = z
                    scaleY = z
                }
                .height(48.dp)
                .background(Mr.Surface)
                .border(2.dp, if (past) accent else Mr.Line)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Glyph(Glyphs.Search, 20.dp, color = Mr.TextSoft, stroke = 2f)
            MrText("search everything", 16f, color = Mr.TextDim, scale = Scale.Free)
        }
        MrText(if (past) "release to search" else "keep pulling", 13f, color = Mr.TextSoft, scale = Scale.Free)
    }
}

/** A panel that rises from the bottom over a dimmed screen. */
@Composable
fun BottomPanel(visible: Boolean, bottomInset: Dp, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    // A panel that rises while the keyboard is up would sit behind it.
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(visible) { if (visible) keyboard?.hide() }
    AnimatedVisibility(visible, Modifier.zIndex(9f), enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f))
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        )
    }
    AnimatedVisibility(
        visible, Modifier.zIndex(10f),
        enter = slideInVertically(tween(220)) { it } + fadeIn(tween(120)),
        exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(120)),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .background(Mr.Surface)
                    .clickable(remember { MutableInteractionSource() }, indication = null) {}
                    .padding(bottom = bottomInset),
            ) {
                content()
            }
        }
    }
}

/** Says why before handing over to Android's own dialog. */
@Composable
private fun AskSheet(ask: Ask, onAllow: () -> Unit, onLater: () -> Unit) {
    val accent = LocalAccent.current
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MrText(ask.label.uppercase(), 12f, weight = 700, tracking = 1f, scale = Scale.Free)
        MrText(ask.heading, 24f, weight = 300, lineHeight = 1.15f, maxLines = 3, scale = Scale.Free)
        MrText(ask.body, 14f, color = Mr.TextSoft, lineHeight = 1.4f, maxLines = 8, scale = Scale.Free)
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigButton("allow", accent, Color.White, Modifier.weight(1f), onClick = onAllow)
            BigButton("not now", null, Color.White, Modifier.weight(1f), onClick = onLater)
        }
        MrText(ask.foot, 12f, color = Mr.TextDim, lineHeight = 1.35f, maxLines = 3, scale = Scale.Free)
    }
}

/** A rectangular button: filled with [fill], or outlined when it is null. */
@Composable
fun BigButton(label: String, fill: Color?, text: Color, modifier: Modifier = Modifier, height: Dp = 48.dp, onClick: () -> Unit) {
    Box(
        modifier
            .height(height)
            .then(if (fill != null) Modifier.background(fill) else Modifier.border(2.dp, Color.White))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MrText(label, 15f, Modifier.padding(horizontal = 16.dp), weight = 600, color = text, scale = Scale.Free)
    }
}
