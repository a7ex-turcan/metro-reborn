package io.github.a7exturcan.metrosettings

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.WallpaperManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private val Bg = Color(0xFF0B0B0C)
private val Surface = Color(0xFF1A1A1D)
private val TileOff = Color(0xFF26262A)
private val Line = Color(0xFF3A3A40)
private val Muted = Color(0xFFA0A0A6)
private val Subtle = Color(0xFF8E8E95)

private val Cobalt = Color(0xFF1F4FE0)
private val Teal = Color(0xFF0A6E8A)
private val Violet = Color(0xFF6A2BD9)
private val Emerald = Color(0xFF0A7A4F)
private val Orange = Color(0xFFC24A00)

private const val METRO_ACCENT_KEY = "metro_accent_color"

private data class AccentSwatch(val name: String, val hex: String, val color: Color)

private val Swatches = listOf(
    AccentSwatch("magenta", "#E3007D", Color(0xFFE3007D)),
    AccentSwatch("cobalt", "#1F4FE0", Color(0xFF1F4FE0)),
    AccentSwatch("violet", "#6A2BD9", Color(0xFF6A2BD9)),
    AccentSwatch("emerald", "#0A7A4F", Color(0xFF0A7A4F)),
)

private enum class Page { Home, Look, Iris, Battery, Display, About }

class SettingsActivity : ComponentActivity() {
    private var initialPage by mutableStateOf(Page.Home)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (handleToastIntent(intent) || handleWallpaperIntent(intent)) return
        initialPage = parsePage(intent)
        setContent {
            MetroSettingsApp(initialPage = initialPage, onConsumeInitial = { initialPage = it })
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (handleToastIntent(intent) || handleWallpaperIntent(intent)) return
        initialPage = parsePage(intent)
    }

    private fun handleWallpaperIntent(intent: Intent?): Boolean {
        val path = intent?.getStringExtra("apply_wallpaper_path")?.trim() ?: return false
        if (path.isEmpty()) return false
        runCatching {
            Settings.Secure.putString(contentResolver, "metro_wallpaper_path", path)
            val mode = Settings.Secure.getString(contentResolver, "metro_wallpaper_mode")?.trim()
            if (mode.isNullOrEmpty() || mode == "none") {
                Settings.Secure.putString(contentResolver, "metro_wallpaper_mode", "through")
            }
        }
        finish()
        return true
    }

    private fun handleToastIntent(intent: Intent?): Boolean {
        val raw = intent?.getStringExtra("toast") ?: return false
        val parts = raw.split("|", limit = 2)
        val title = parts.getOrNull(0)?.ifBlank { "ana" } ?: "ana"
        val body = parts.getOrNull(1)?.ifBlank { "coffee at 9? my treat" } ?: "coffee at 9? my treat"
        postMetroToast(this, title, body)
        finish()
        return true
    }

    private fun parsePage(intent: Intent?): Page = when (intent?.getStringExtra("page")?.lowercase()) {
        "look" -> Page.Look
        "iris" -> Page.Iris
        "battery" -> Page.Battery
        "display" -> Page.Display
        "about" -> Page.About
        else -> Page.Home
    }
}

private fun postMetroToast(context: Context, title: String, body: String) {
    val nm = context.getSystemService(NotificationManager::class.java) ?: return
    val channelId = "metro_toast_hun"
    val ch = NotificationChannel(channelId, "Metro heads-up toasts", NotificationManager.IMPORTANCE_HIGH).apply {
        description = "Heads-up toast previews"
        enableVibration(false)
    }
    nm.createNotificationChannel(ch)
    val n = Notification.Builder(context, channelId)
        .setSmallIcon(android.R.drawable.ic_dialog_email)
        .setContentTitle(title)
        .setContentText(body)
        .setCategory(Notification.CATEGORY_MESSAGE)
        .setAutoCancel(true)
        .build()
    nm.notify(9501, n)
}

private fun readSystemAccentHex(context: Context): String {
    val secure = runCatching {
        Settings.Secure.getString(context.contentResolver, METRO_ACCENT_KEY)
    }.getOrNull()
    if (!secure.isNullOrBlank()) return secure.trim().uppercase(Locale.US)
    return context.getSharedPreferences("metro_settings", Context.MODE_PRIVATE)
        .getString("accent", "#E3007D") ?: "#E3007D"
}

private fun writeSystemAccentHex(context: Context, hex: String): Boolean {
    val norm = hex.trim().uppercase(Locale.US)
    context.getSharedPreferences("metro_settings", Context.MODE_PRIVATE)
        .edit().putString("accent", norm).apply()
    val seed = norm.removePrefix("#")
    return runCatching {
        val ok = Settings.Secure.putString(context.contentResolver, METRO_ACCENT_KEY, norm)
        val json = """{"_applied_timestamp":${System.currentTimeMillis()},"android.theme.customization.theme_style":"TONAL_SPOT","android.theme.customization.color_source":"preset","android.theme.customization.system_palette":"$seed","android.theme.customization.accent_color":"$seed"}"""
        Settings.Secure.putString(
            context.contentResolver,
            "theme_customization_overlay_packages",
            json,
        )
        ok
    }.getOrDefault(false)
}

private fun listStandardWallpapers(): List<File> {
    val dirs = listOf(
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "MetroWallpapers"),
        File("/product/media/wallpapers"),
    )
    return dirs.flatMap { d ->
        d.listFiles()?.filter { f ->
            f.isFile && f.extension.lowercase(Locale.US) in setOf("jpg", "jpeg", "png", "webp")
        }.orEmpty()
    }.sortedBy { it.name.lowercase(Locale.US) }
}

private fun prettyWallpaperLabel(f: File): String {
    val n = f.nameWithoutExtension
        .removePrefix("fluid_fluid_textures_")
        .removePrefix("ms3_")
        .removePrefix("expedition_")
        .replace("_1x1", "")
        .replace("_", " ")
        .trim()
    return when {
        f.name.startsWith("fluid_") -> "fluid $n"
        else -> n
    }
}

private fun decodeThumb(file: File, targetPx: Int): Bitmap? = runCatching {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, opts)
    var sample = 1
    while (opts.outWidth / (sample * 2) >= targetPx && opts.outHeight / (sample * 2) >= targetPx) {
        sample *= 2
    }
    BitmapFactory.decodeFile(
        file.absolutePath,
        BitmapFactory.Options().apply { inSampleSize = sample },
    )
}.getOrNull()

private fun applySystemWallpaperAsync(context: Context, file: File) {
    Thread {
        runCatching {
            val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: return@runCatching
            try {
                val wm = WallpaperManager.getInstance(context)
                wm.setBitmap(bmp, null, true, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
            } finally {
                bmp.recycle()
            }
        }
    }.start()
}

private fun readSysProp(key: String, def: String): String = runCatching {
    val cls = Class.forName("android.os.SystemProperties")
    val m = cls.getMethod("get", String::class.java, String::class.java)
    (m.invoke(null, key, def) as? String) ?: def
}.getOrDefault(def)

private fun writeSysProp(key: String, value: String) {
    runCatching {
        val cls = Class.forName("android.os.SystemProperties")
        val m = cls.getMethod("set", String::class.java, String::class.java)
        m.invoke(null, key, value)
    }
}

private fun hexToColor(hex: String): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(Color(0xFFE3007D))

@Composable
private fun MetroSettingsApp(initialPage: Page, onConsumeInitial: (Page) -> Unit) {
    val context = LocalContext.current
    var page by remember(initialPage) { mutableStateOf(initialPage) }
    var accentHex by remember { mutableStateOf(readSystemAccentHex(context)) }
    val accent = hexToColor(accentHex)

    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                accentHex = readSystemAccentHex(context)
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(METRO_ACCENT_KEY),
                false,
                observer,
            )
        }
        onDispose {
            runCatching { context.contentResolver.unregisterContentObserver(observer) }
        }
    }

    BackHandler(enabled = page != Page.Home) {
        page = Page.Home
        onConsumeInitial(Page.Home)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        when (page) {
            Page.Home -> HomeScreen(
                accent = accent,
                onNavigate = { page = it },
            )
            Page.Look -> LookScreen(
                accent = accent,
                accentHex = accentHex,
                onPickAccent = { hex ->
                    accentHex = hex
                    writeSystemAccentHex(context, hex)
                },
            )
            Page.Iris -> IrisScreen(accent = accent)
            Page.Battery -> BatteryScreen(accent = accent)
            Page.Display -> DisplayScreen(accent = accent)
            Page.About -> AboutScreen(accent = accent)
        }
    }
}

private data class CategoryItem(
    val title: String,
    val subtitle: String,
    val tileColor: Color,
    val glyph: GlyphKind,
    val onClick: () -> Unit,
)

private enum class GlyphKind {
    Wifi, Bluetooth, Display, Sound, Look, Iris, Battery, Apps, Language, Access, About
}

@Composable
private fun HomeScreen(accent: Color, onNavigate: (Page) -> Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }

    val batInfo = remember { readBatteryInfo(context) }
    val wifiSummary = remember { readNetworkSummary(context) }
    val btSummary = remember { readBluetoothSummary(context) }
    val soundSummary = remember { readSoundSummary(context) }
    val appCount = remember {
        runCatching {
            context.packageManager.getInstalledApplications(PackageManager.GET_META_DATA).size
        }.getOrDefault(42)
    }

    val categories = listOf(
        CategoryItem("network", wifiSummary, Cobalt, GlyphKind.Wifi) {
            openAndroidSettings(context, Settings.ACTION_WIFI_SETTINGS)
        },
        CategoryItem("devices", btSummary, Cobalt, GlyphKind.Bluetooth) {
            openAndroidSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS)
        },
        CategoryItem("display", "brightness, glance, night light, text size", Teal, GlyphKind.Display) {
            onNavigate(Page.Display)
        },
        CategoryItem("sounds", soundSummary, Teal, GlyphKind.Sound) {
            openAndroidSettings(context, Settings.ACTION_SOUND_SETTINGS)
        },
        CategoryItem("look", "accent, wallpaper, lock screen", accent, GlyphKind.Look) {
            onNavigate(Page.Look)
        },
        CategoryItem("iris and PIN", "iris on, PIN, lock after 30 s", Violet, GlyphKind.Iris) {
            onNavigate(Page.Iris)
        },
        CategoryItem("battery", batInfo.summary, Emerald, GlyphKind.Battery) {
            onNavigate(Page.Battery)
        },
        CategoryItem("apps", "$appCount installed, defaults, permissions", Orange, GlyphKind.Apps) {
            openAndroidSettings(context, Settings.ACTION_APPLICATION_SETTINGS)
        },
        CategoryItem("language and region", "English, Română, Русский", Line, GlyphKind.Language) {
            openAndroidSettings(context, Settings.ACTION_LOCALE_SETTINGS)
        },
        CategoryItem("ease of access", "TalkBack, text size, remove animations", Line, GlyphKind.Access) {
            openAndroidSettings(context, Settings.ACTION_ACCESSIBILITY_SETTINGS)
        },
        CategoryItem("about", "Lumia 950 XL · LineageOS 24.0", Line, GlyphKind.About) {
            onNavigate(Page.About)
        },
    )

    val filtered = if (query.isBlank()) categories else {
        val q = query.trim().lowercase(Locale.US)
        categories.filter {
            it.title.lowercase(Locale.US).contains(q) ||
                it.subtitle.lowercase(Locale.US).contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        BasicText(
            text = "settings",
            style = TextStyle(
                color = Color.White,
                fontSize = 48.sp,
                fontWeight = FontWeight.ExtraLight,
                letterSpacing = (-2).sp,
                lineHeight = 52.sp,
            ),
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .border(2.dp, Line)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SearchGlyph(Modifier.size(18.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    BasicText(
                        text = "find a setting",
                        style = TextStyle(color = Subtle, fontSize = 15.sp),
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    cursorBrush = SolidColor(accent),
                    textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        filtered.forEach { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = item.onClick)
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(item.tileColor),
                    contentAlignment = Alignment.Center,
                ) {
                    CategoryGlyph(item.glyph, Modifier.size(22.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    BasicText(
                        text = item.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Light,
                        ),
                    )
                    BasicText(
                        text = item.subtitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(color = Muted, fontSize = 13.sp),
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun LookScreen(accent: Color, accentHex: String, onPickAccent: (String) -> Unit) {
    val context = LocalContext.current
    var musicOnLock by remember { mutableStateOf(true) }
    var wpMode by remember {
        mutableStateOf(
            runCatching {
                Settings.Secure.getString(context.contentResolver, "metro_wallpaper_mode")
            }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: "none",
        )
    }
    var glassTiles by remember {
        mutableStateOf(
            runCatching {
                Settings.Secure.getString(context.contentResolver, "metro_tile_glass") != "0"
            }.getOrDefault(true),
        )
    }
    var wpPath by remember {
        mutableStateOf(
            runCatching {
                Settings.Secure.getString(context.contentResolver, "metro_wallpaper_path")
            }.getOrNull()?.trim().orEmpty(),
        )
    }
    val standardWallpapers = remember { listStandardWallpapers() }
    var glanceOn by remember {
        mutableStateOf(
            runCatching {
                Settings.Secure.getInt(context.contentResolver, "doze_always_on", 1) == 1
            }.getOrDefault(true),
        )
    }
    var nightGlance by remember {
        mutableStateOf(
            runCatching {
                Settings.Secure.getInt(context.contentResolver, "metro_glance_night_mode", 0) == 1
            }.getOrDefault(false),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        PageHeader("SETTINGS", "look")
        SectionHeader("SYSTEM ACCENT", topPad = 16.dp)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Swatches.forEach { swatch ->
                val selected = swatch.hex.equals(accentHex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .then(
                            if (selected) {
                                Modifier
                                    .border(3.dp, Color.White)
                                    .padding(5.dp)
                            } else {
                                Modifier
                            },
                        )
                        .background(swatch.color)
                        .clickable { onPickAccent(swatch.hex) },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        BasicText(
            text = "Used by Start, toasts, the control centre, the lock screen and the keyboard.",
            style = TextStyle(color = Muted, fontSize = 13.sp, lineHeight = 19.sp),
        )
        InfoRow("preview heads-up toast", "test the live accent toast banner", chevron = true) {
            postMetroToast(context, "ana", "coffee at 9? my treat")
        }

        SectionHeader("START WALLPAPER", topPad = 18.dp)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            listOf("none" to "AMOLED black", "through" to "through tiles", "behind" to "behind tiles").forEach { (key, label) ->
                val selected = wpMode == key
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .then(
                            if (selected) Modifier.background(accent)
                            else Modifier.border(2.dp, Line),
                        )
                        .clickable {
                            wpMode = key
                            runCatching {
                                Settings.Secure.putString(context.contentResolver, "metro_wallpaper_mode", key)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = label,
                        style = TextStyle(
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                    )
                }
            }
        }
        ToggleRow(
            title = "translucent glass tiles",
            subtitle = "let the parallax panorama shine through Start tiles",
            checked = glassTiles,
            accent = accent,
            onToggle = { on ->
                glassTiles = on
                runCatching {
                    Settings.Secure.putString(context.contentResolver, "metro_tile_glass", if (on) "1" else "0")
                }
            },
        )

        if (standardWallpapers.isNotEmpty()) {
            SectionHeader("STANDARD WALLPAPERS (${standardWallpapers.size})", topPad = 14.dp)
            Spacer(Modifier.height(10.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                item(key = "builtin") {
                    val selected = wpPath.isEmpty()
                    Box(
                        modifier = Modifier
                            .width(86.dp)
                            .height(124.dp)
                            .background(Color(0xFF102448))
                            .then(if (selected) Modifier.border(3.dp, Color.White) else Modifier.border(1.dp, Line))
                            .clickable {
                                wpPath = ""
                                runCatching {
                                    Settings.Secure.putString(context.contentResolver, "metro_wallpaper_path", "")
                                }
                            }
                            .padding(6.dp),
                        contentAlignment = Alignment.BottomStart,
                    ) {
                        BasicText("default", style = TextStyle(color = Color.White, fontSize = 11.sp))
                    }
                }
                items(standardWallpapers, key = { it.absolutePath }) { file ->
                    val selected = wpPath == file.absolutePath
                    val thumb by produceState<Bitmap?>(null, file.absolutePath) {
                        value = withContext(Dispatchers.IO) { decodeThumb(file, 220) }
                    }
                    Box(
                        modifier = Modifier
                            .width(86.dp)
                            .height(124.dp)
                            .background(Surface)
                            .then(if (selected) Modifier.border(3.dp, Color.White) else Modifier.border(1.dp, Line))
                            .clickable {
                                wpPath = file.absolutePath
                                runCatching {
                                    Settings.Secure.putString(context.contentResolver, "metro_wallpaper_path", file.absolutePath)
                                    if (wpMode == "none") {
                                        wpMode = "through"
                                        Settings.Secure.putString(context.contentResolver, "metro_wallpaper_mode", "through")
                                    }
                                }
                                applySystemWallpaperAsync(context, file)
                            },
                    ) {
                        thumb?.let { bmp ->
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = prettyWallpaperLabel(file),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .background(Color(0x99000000))
                                .padding(horizontal = 5.dp, vertical = 3.dp),
                        ) {
                            BasicText(
                                text = prettyWallpaperLabel(file),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(color = Color.White, fontSize = 10.sp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            BasicText(
                text = "Tap any wallpaper to apply to Start and Lock Screen.",
                style = TextStyle(color = Muted, fontSize = 12.sp),
            )
        }

        SectionHeader("LOCK SCREEN", topPad = 20.dp)
        InfoRow("detailed status", "calendar · next event", trailing = "calendar") {
            openAndroidSettings(context, Settings.ACTION_DISPLAY_SETTINGS)
        }
        InfoRow("quick status", "messages, mail, alarm") {
            openAndroidSettings(context, Settings.ACTION_DISPLAY_SETTINGS)
        }
        ToggleRow(
            title = "music on the lock screen",
            subtitle = "while something plays",
            checked = musicOnLock,
            accent = accent,
            onToggle = { musicOnLock = it },
        )

        SectionHeader("GLANCE", topPad = 14.dp)
        ToggleRow(
            title = "glance screen",
            subtitle = "time, counts, next event when idle",
            checked = glanceOn,
            accent = accent,
            onToggle = { on ->
                glanceOn = on
                runCatching {
                    Settings.Secure.putInt(context.contentResolver, "doze_always_on", if (on) 1 else 0)
                }
            },
        )
        ToggleRow(
            title = "night mode",
            subtitle = "red glance from 23:00 to 07:00",
            checked = nightGlance,
            accent = accent,
            onToggle = { on ->
                nightGlance = on
                runCatching {
                    Settings.Secure.putInt(context.contentResolver, "metro_glance_night_mode", if (on) 1 else 0)
                }
            },
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun IrisScreen(accent: Color) {
    val context = LocalContext.current
    var unlockWithIris by remember { mutableStateOf(true) }
    var liftToScan by remember { mutableStateOf(true) }
    var dismissLock by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        PageHeader("SETTINGS", "iris and PIN")
        SectionHeader("IRIS", topPad = 16.dp)
        ToggleRow("unlock with iris", "set up · 850 nm NIR camera", unlockWithIris, accent) {
            unlockWithIris = it
        }
        ToggleRow("lift to scan", "starts when you pick the phone up", liftToScan, accent) {
            liftToScan = it
        }
        ToggleRow("dismiss the lock screen", "go straight to Start once recognised", dismissLock, accent) {
            dismissLock = it
        }
        InfoRow("improve recognition", "scan again in different light", chevron = true) {
            val launch = context.packageManager.getLaunchIntentForPackage("io.github.a7exturcan.metroiris")
            if (launch != null) context.startActivity(launch)
            else openAndroidSettings(context, Settings.ACTION_SECURITY_SETTINGS)
        }
        InfoRow("remove iris", "manage enrolled iris templates", chevron = true) {
            openAndroidSettings(context, Settings.ACTION_SECURITY_SETTINGS)
        }

        SectionHeader("PIN", topPad = 16.dp)
        InfoRow("change PIN", "6 digits") {
            openAndroidSettings(context, Settings.ACTION_SECURITY_SETTINGS)
        }
        InfoRow("ask for the PIN after", "30 seconds", trailing = "30 s") {
            openAndroidSettings(context, Settings.ACTION_SECURITY_SETTINGS)
        }
        Spacer(Modifier.height(10.dp))
        BasicText(
            text = "After a restart, or 72 hours without the PIN, Android asks for the PIN once before iris works again.",
            style = TextStyle(color = Muted, fontSize = 13.sp, lineHeight = 19.sp),
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun BatteryScreen(accent: Color) {
    val context = LocalContext.current
    val info = remember { readBatteryInfo(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        PageHeader("SETTINGS", "battery")
        Spacer(Modifier.height(20.dp))
        BasicText(
            text = "${info.pct}%",
            style = TextStyle(
                color = Color.White,
                fontSize = 54.sp,
                fontWeight = FontWeight.ExtraLight,
                letterSpacing = (-2).sp,
            ),
        )
        BasicText(
            text = info.stateLabel,
            style = TextStyle(color = Color(0xFFC8C8CC), fontSize = 15.sp),
        )
        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .background(TileOff),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth((info.pct / 100f).coerceIn(0f, 1f))
                    .background(accent),
            )
        }
        SectionHeader("LIVE CELL", topPad = 20.dp)
        InfoRow("temperature", String.format(Locale.US, "%.1f °C", info.tempC)) {}
        InfoRow("voltage", String.format(Locale.US, "%.2f V", info.voltageV)) {}
        InfoRow("battery saver & usage", "open Android battery details", chevron = true) {
            openAndroidSettings(context, Settings.ACTION_BATTERY_SAVER_SETTINGS)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun DisplayScreen(accent: Color) {
    val context = LocalContext.current
    val curBright = remember {
        runCatching {
            val v = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 160)
            ((v / 255f) * 100f).toInt().coerceIn(1, 100)
        }.getOrDefault(64)
    }
    var autoRotate by remember {
        mutableStateOf(
            runCatching {
                Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 1
            }.getOrDefault(true),
        )
    }
    var continuumDp by remember {
        mutableStateOf(readSysProp("persist.debug.cityman.dp", "0") == "1")
    }
    val dpStatus = remember {
        runCatching {
            java.io.File("/sys/class/drm/card0-DP-1/status").readText().trim()
        }.getOrDefault("disconnected")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        PageHeader("SETTINGS", "display")
        SectionHeader("BRIGHTNESS", topPad = 16.dp)
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .background(Surface)
                .clickable { openAndroidSettings(context, Settings.ACTION_DISPLAY_SETTINGS) },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(curBright / 100f)
                    .background(accent.copy(alpha = 0.45f)),
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText("brightness", style = TextStyle(color = Color.White, fontSize = 15.sp))
                BasicText("$curBright%", style = TextStyle(color = Color.White, fontSize = 13.sp))
            }
        }
        SectionHeader("PANEL", topPad = 18.dp)
        InfoRow("resolution", "1440 × 2560 AMOLED · 5.7 in · 60 Hz") {}
        ToggleRow("auto-rotate screen", "turn when the phone rotates", autoRotate, accent) { on ->
            autoRotate = on
            runCatching {
                Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (on) 1 else 0)
            }
        }
        SectionHeader("CONTINUUM · USB-C DISPLAY", topPad = 18.dp)
        ToggleRow(
            title = "USB-C DisplayPort Alt-Mode",
            subtitle = if (continuumDp) {
                "enabled · plug USB-C monitor for Desktop Mode (DP: $dpStatus)"
            } else {
                "off · PC USB 3.0 ADB mode · turn on before plugging a monitor"
            },
            checked = continuumDp,
            accent = accent,
            onToggle = { on ->
                continuumDp = on
                writeSysProp("persist.debug.cityman.dp", if (on) "1" else "0")
            },
        )
        InfoRow(
            "desktop layout",
            "Start expands automatically to 6–8 columns on external screens",
        ) {}
        InfoRow("more display settings", "night light, text size, sleep timeout", chevron = true) {
            openAndroidSettings(context, Settings.ACTION_DISPLAY_SETTINGS)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun AboutScreen(accent: Color) {
    val context = LocalContext.current
    val storage = remember { readStorageInfo() }
    var buildTaps by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        PageHeader("SETTINGS", "about")
        Spacer(Modifier.height(22.dp))
        BasicText(
            text = "Lumia 950 XL",
            style = TextStyle(
                color = Color.White,
                fontSize = 34.sp,
                fontWeight = FontWeight.ExtraLight,
                letterSpacing = (-1).sp,
            ),
        )
        BasicText(
            text = "cityman · mainline linux",
            style = TextStyle(color = Color(0xFFC8C8CC), fontSize = 15.sp),
        )

        SectionHeader("STORAGE", topPad = 22.dp)
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .background(TileOff),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(storage.usedFraction)
                    .background(accent),
            )
        }
        Spacer(Modifier.height(6.dp))
        BasicText(
            text = storage.summary,
            style = TextStyle(color = Muted, fontSize = 13.sp),
        )

        SectionHeader("SOFTWARE", topPad = 18.dp)
        InfoRow("LineageOS", "24.0 · metro build") {}
        InfoRow("Android", Build.VERSION.RELEASE.ifBlank { "17" }) {}
        InfoRow("security update", Build.VERSION.SECURITY_PATCH.ifBlank { "2026-12-01" }) {}
        InfoRow(
            title = "build number",
            subtitle = if (buildTaps >= 7) {
                "developer options unlocked · ${Build.DISPLAY}"
            } else if (buildTaps > 0) {
                "${7 - buildTaps} taps away from developer options"
            } else {
                Build.DISPLAY
            },
        ) {
            buildTaps = (buildTaps + 1).coerceAtMost(7)
            if (buildTaps == 7) {
                openAndroidSettings(context, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            }
        }

        SectionHeader("HARDWARE", topPad = 12.dp)
        InfoRow("Snapdragon 810 · 3 GB", "5.7 in, 1440 × 2560, 20 MP IMX230, iris scanner") {}
        InfoRow("setup wizard", "replay language, colour, PIN & iris onboarding", chevron = true) {
            val launch = context.packageManager.getLaunchIntentForPackage("io.github.a7exturcan.metrosetup")
            if (launch != null) context.startActivity(launch)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun PageHeader(parent: String, title: String) {
    BasicText(
        text = parent,
        style = TextStyle(
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
        ),
    )
    BasicText(
        text = title,
        style = TextStyle(
            color = Color.White,
            fontSize = 48.sp,
            fontWeight = FontWeight.ExtraLight,
            letterSpacing = (-2).sp,
            lineHeight = 52.sp,
        ),
    )
}

@Composable
private fun SectionHeader(title: String, topPad: Dp = 14.dp) {
    Spacer(Modifier.height(topPad))
    BasicText(
        text = title,
        style = TextStyle(
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
        ),
    )
}

@Composable
private fun InfoRow(
    title: String,
    subtitle: String,
    trailing: String? = null,
    chevron: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = title,
                style = TextStyle(
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Light,
                ),
            )
            if (subtitle.isNotEmpty()) {
                BasicText(
                    text = subtitle,
                    style = TextStyle(color = Muted, fontSize = 13.sp),
                )
            }
        }
        if (trailing != null) {
            BasicText(text = trailing, style = TextStyle(color = Color.White, fontSize = 15.sp))
        }
        if (chevron) {
            ChevronGlyph(Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) }
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = title,
                style = TextStyle(
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Light,
                ),
            )
            BasicText(
                text = subtitle,
                style = TextStyle(color = Muted, fontSize = 13.sp),
            )
        }
        MetroSwitch(checked = checked, accent = accent)
    }
}

@Composable
private fun MetroSwitch(checked: Boolean, accent: Color) {
    Box(
        modifier = Modifier
            .width(48.dp)
            .height(24.dp)
            .border(2.dp, if (checked) accent else Color.White)
            .background(if (checked) accent else Color.Transparent)
            .padding(horizontal = 3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .background(Color.White),
        )
    }
}

private fun openAndroidSettings(context: Context, action: String) {
    val intent = Intent(action).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
        .onFailure {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
}

private data class BatteryInfo(val pct: Int, val tempC: Float, val voltageV: Float, val stateLabel: String, val summary: String)

private fun readBatteryInfo(context: Context): BatteryInfo {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val pct = if (level >= 0 && scale > 0) ((level * 100) / scale).coerceIn(0, 100) else 87
    val tempC = (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300) / 10f
    val voltageV = (intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 4000) ?: 4000) / 1000f
    val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val stateLabel = when (status) {
        BatteryManager.BATTERY_STATUS_CHARGING -> "charging · USB"
        BatteryManager.BATTERY_STATUS_FULL -> "full"
        else -> "on battery"
    }
    val summary = String.format(Locale.US, "%d%% · %s · %.1f °C", pct, stateLabel, tempC)
    return BatteryInfo(pct, tempC, voltageV, stateLabel, summary)
}

private fun readNetworkSummary(context: Context): String {
    val airplane = runCatching {
        Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
    }.getOrDefault(false)
    if (airplane) return "airplane mode on"
    val cm = context.getSystemService(ConnectivityManager::class.java)
    val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
    val wifiConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    return if (wifiConnected) "wi-fi connected, airplane" else "wi-fi, mobile data, airplane"
}

private fun readBluetoothSummary(context: Context): String {
    val bm = context.getSystemService(BluetoothManager::class.java)
    val adapter: BluetoothAdapter? = bm?.adapter
    val btOn = runCatching { adapter?.isEnabled == true }.getOrDefault(false)
    return if (btOn) "bluetooth on, nfc, cast" else "bluetooth off, nfc, cast"
}

private fun readSoundSummary(context: Context): String {
    val am = context.getSystemService(AudioManager::class.java)
    return when (am?.ringerMode) {
        AudioManager.RINGER_MODE_SILENT -> "silent, ringtones"
        AudioManager.RINGER_MODE_VIBRATE -> "ringer on vibrate, ringtones"
        else -> "ringer on, ringtones"
    }
}

private data class StorageInfo(val usedFraction: Float, val summary: String)

private fun readStorageInfo(): StorageInfo {
    val stat = StatFs(Environment.getDataDirectory().path)
    val total = stat.totalBytes.coerceAtLeast(1L)
    val avail = stat.availableBytes.coerceIn(0L, total)
    val used = total - avail
    val gb = 1024.0 * 1024.0 * 1024.0
    val frac = (used.toDouble() / total.toDouble()).toFloat().coerceIn(0.02f, 1f)
    val summary = String.format(
        Locale.US,
        "%.1f GB of %.1f GB used · %.1f GB free",
        used / gb,
        total / gb,
        avail / gb,
    )
    return StorageInfo(frac, summary)
}

@Composable
private fun SearchGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val sw = size.minDimension * 0.11f
        val r = size.minDimension * 0.30f
        val c = Offset(size.width * 0.44f, size.height * 0.44f)
        drawCircle(Subtle, r, c, style = Stroke(sw))
        drawLine(Subtle, Offset(c.x + r * 0.72f, c.y + r * 0.72f), Offset(size.width * 0.88f, size.height * 0.88f), sw, StrokeCap.Round)
    }
}

@Composable
private fun ChevronGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val sw = size.minDimension * 0.11f
        val p = Path().apply {
            moveTo(size.width * 0.36f, size.height * 0.24f)
            lineTo(size.width * 0.64f, size.height * 0.50f)
            lineTo(size.width * 0.36f, size.height * 0.76f)
        }
        drawPath(p, Subtle, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun CategoryGlyph(kind: GlyphKind, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = size.minDimension * 0.085f
        val stroke = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (kind) {
            GlyphKind.Wifi -> {
                drawArc(Color.White, -135f, 90f, false, Offset(w * 0.08f, h * 0.26f), Size(w * 0.84f, h * 0.84f), style = stroke)
                drawArc(Color.White, -135f, 90f, false, Offset(w * 0.22f, h * 0.42f), Size(w * 0.56f, h * 0.56f), style = stroke)
                drawCircle(Color.White, sw * 0.7f, Offset(w * 0.5f, h * 0.78f))
            }
            GlyphKind.Bluetooth -> {
                val p = Path().apply {
                    moveTo(w * 0.30f, h * 0.28f)
                    lineTo(w * 0.70f, h * 0.68f)
                    lineTo(w * 0.50f, h * 0.86f)
                    lineTo(w * 0.50f, h * 0.14f)
                    lineTo(w * 0.70f, h * 0.32f)
                    lineTo(w * 0.30f, h * 0.72f)
                }
                drawPath(p, Color.White, style = stroke)
            }
            GlyphKind.Display -> {
                drawRect(Color.White, Offset(w * 0.12f, h * 0.18f), Size(w * 0.76f, h * 0.50f), style = stroke)
                drawLine(Color.White, Offset(w * 0.50f, h * 0.68f), Offset(w * 0.50f, h * 0.84f), sw, StrokeCap.Round)
                drawLine(Color.White, Offset(w * 0.32f, h * 0.84f), Offset(w * 0.68f, h * 0.84f), sw, StrokeCap.Round)
            }
            GlyphKind.Sound -> {
                val p = Path().apply {
                    moveTo(w * 0.16f, h * 0.38f)
                    lineTo(w * 0.34f, h * 0.38f)
                    lineTo(w * 0.54f, h * 0.20f)
                    lineTo(w * 0.54f, h * 0.80f)
                    lineTo(w * 0.34f, h * 0.62f)
                    lineTo(w * 0.16f, h * 0.62f)
                    close()
                }
                drawPath(p, Color.White, style = stroke)
                drawArc(Color.White, -45f, 90f, false, Offset(w * 0.48f, h * 0.32f), Size(w * 0.26f, h * 0.36f), style = stroke)
                drawArc(Color.White, -50f, 100f, false, Offset(w * 0.52f, h * 0.20f), Size(w * 0.38f, h * 0.60f), style = stroke)
            }
            GlyphKind.Look -> {
                drawLine(Color.White, Offset(w * 0.22f, h * 0.78f), Offset(w * 0.78f, h * 0.22f), sw * 1.3f, StrokeCap.Square)
                drawRect(Color.White, Offset(w * 0.18f, h * 0.62f), Size(w * 0.20f, h * 0.20f), style = stroke)
            }
            GlyphKind.Iris -> {
                val p = Path().apply {
                    moveTo(w * 0.10f, h * 0.50f)
                    quadraticTo(w * 0.50f, h * 0.15f, w * 0.90f, h * 0.50f)
                    quadraticTo(w * 0.50f, h * 0.85f, w * 0.10f, h * 0.50f)
                }
                drawPath(p, Color.White, style = stroke)
                drawCircle(Color.White, w * 0.13f, Offset(w * 0.50f, h * 0.50f), style = stroke)
            }
            GlyphKind.Battery -> {
                drawRect(Color.White, Offset(w * 0.12f, h * 0.30f), Size(w * 0.68f, h * 0.40f), style = stroke)
                drawLine(Color.White, Offset(w * 0.86f, h * 0.42f), Offset(w * 0.86f, h * 0.58f), sw * 1.2f, StrokeCap.Round)
                drawLine(Color.White, Offset(w * 0.30f, h * 0.42f), Offset(w * 0.30f, h * 0.58f), sw, StrokeCap.Round)
            }
            GlyphKind.Apps -> {
                val s = w * 0.28f
                drawRect(Color.White, Offset(w * 0.16f, h * 0.16f), Size(s, s), style = stroke)
                drawRect(Color.White, Offset(w * 0.56f, h * 0.16f), Size(s, s), style = stroke)
                drawRect(Color.White, Offset(w * 0.16f, h * 0.56f), Size(s, s), style = stroke)
                drawRect(Color.White, Offset(w * 0.56f, h * 0.56f), Size(s, s), style = stroke)
            }
            GlyphKind.Language -> {
                drawCircle(Color.White, w * 0.36f, Offset(w * 0.50f, h * 0.50f), style = stroke)
                drawLine(Color.White, Offset(w * 0.14f, h * 0.50f), Offset(w * 0.86f, h * 0.50f), sw)
                drawOval(Color.White, Offset(w * 0.32f, h * 0.14f), Size(w * 0.36f, h * 0.72f), style = stroke)
            }
            GlyphKind.Access -> {
                drawCircle(Color.White, w * 0.09f, Offset(w * 0.50f, h * 0.20f), style = stroke)
                drawLine(Color.White, Offset(w * 0.18f, h * 0.38f), Offset(w * 0.82f, h * 0.38f), sw, StrokeCap.Round)
                drawLine(Color.White, Offset(w * 0.50f, h * 0.38f), Offset(w * 0.50f, h * 0.62f), sw, StrokeCap.Round)
                drawLine(Color.White, Offset(w * 0.50f, h * 0.62f), Offset(w * 0.32f, h * 0.86f), sw, StrokeCap.Round)
                drawLine(Color.White, Offset(w * 0.50f, h * 0.62f), Offset(w * 0.68f, h * 0.86f), sw, StrokeCap.Round)
            }
            GlyphKind.About -> {
                drawCircle(Color.White, w * 0.36f, Offset(w * 0.50f, h * 0.50f), style = stroke)
                drawCircle(Color.White, sw * 0.65f, Offset(w * 0.50f, h * 0.33f))
                drawLine(Color.White, Offset(w * 0.50f, h * 0.46f), Offset(w * 0.50f, h * 0.70f), sw, StrokeCap.Round)
            }
        }
    }
}
