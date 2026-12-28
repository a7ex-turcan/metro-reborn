package io.github.a7exturcan.metrophotos

import android.Manifest
import android.app.WallpaperManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Bg = Color(0xFF0B0B0C)
private val Surface = Color(0xFF1A1A1D)
private val Line = Color(0xFF26262A)
private val Muted = Color(0xFFA0A0A6)
private val Dim = Color(0xFF66666E)

data class PhotoEntry(
    val id: Long,
    val uri: Uri?,
    val filePath: String?,
    val name: String,
    val album: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val dateMs: Long,
) {
    val isDng: Boolean get() = name.endsWith(".dng", ignoreCase = true)
    val is20Mp: Boolean get() = width.toLong() * height.toLong() >= 18_000_000L
}

private enum class PhotosPivot(val label: String) {
    Collection("collection"),
    Albums("albums"),
    Wallpapers("wallpapers"),
}

class PhotosActivity : ComponentActivity() {
    private var reloadTick by mutableIntStateOf(0)
    private var incomingUri by mutableStateOf<Uri?>(null)

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { reloadTick++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED) {
            permLauncher.launch(Manifest.permission.READ_MEDIA_IMAGES)
        }
        incomingUri = if (intent?.action == Intent.ACTION_VIEW) intent.data else null
        setContent {
            MetroPhotosApp(reloadTick = reloadTick, initialUri = incomingUri)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_VIEW && intent.data != null) {
            incomingUri = intent.data
        }
    }
}

@Composable
private fun rememberMetroAccent(): Color {
    val context = LocalContext.current
    fun read(): Color {
        val raw = runCatching {
            Settings.Secure.getString(context.contentResolver, "metro_accent_color")
        }.getOrNull()?.trim()
        return if (!raw.isNullOrEmpty()) {
            runCatching { Color(android.graphics.Color.parseColor(raw)) }.getOrDefault(Color(0xFFE3007D))
        } else {
            Color(0xFFE3007D)
        }
    }
    var accent by remember { mutableStateOf(read()) }
    DisposableEffect(context) {
        val obs = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { accent = read() }
        }
        runCatching {
            context.contentResolver.registerContentObserver(
                Settings.Secure.getUriFor("metro_accent_color"),
                false,
                obs,
            )
        }
        onDispose { runCatching { context.contentResolver.unregisterContentObserver(obs) } }
    }
    return accent
}

@Composable
private fun MetroPhotosApp(reloadTick: Int, initialUri: Uri?) {
    val context = LocalContext.current
    val accent = rememberMetroAccent()
    var pivot by remember { mutableStateOf(PhotosPivot.Collection) }
    var selectedAlbum by remember { mutableStateOf<String?>(null) }
    var viewing by remember(initialUri) {
        mutableStateOf(
            initialUri?.let { u ->
                PhotoEntry(
                    id = -1L, uri = u, filePath = null,
                    name = "", album = "Camera", width = 0, height = 0, sizeBytes = 0L, dateMs = System.currentTimeMillis(),
                )
            },
        )
    }
    var toast by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }

    // When launched straight into the viewer (e.g. tapping a Spotlight photo), query ONLY that
    // single URI's metadata and skip loading the 300-item gallery grid until the user closes
    // the viewer — eliminating a 15-thread 20 MP decode burst during the Activity launch transition.
    val inGallery = viewing == null
    val photos by produceState<List<PhotoEntry>>(emptyList(), reloadTick, refresh, inGallery) {
        if (inGallery) {
            value = withContext(Dispatchers.IO) { loadAllPhotos(context) }
        }
    }
    val wallpapers by produceState<List<PhotoEntry>>(emptyList(), reloadTick, refresh, inGallery) {
        if (inGallery) {
            value = withContext(Dispatchers.IO) { loadStandardWallpapers() }
        }
    }

    LaunchedEffect(initialUri) {
        if (initialUri != null) {
            val resolved = withContext(Dispatchers.IO) { loadSinglePhoto(context, initialUri) }
            if (resolved != null && viewing?.uri == initialUri) {
                viewing = resolved
            }
        }
    }

    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2200L)
            toast = null
        }
    }

    if (viewing != null) {
        BackHandler { viewing = null }
        PhotoViewerScreen(
            photo = viewing!!,
            accent = accent,
            toast = toast,
            onClose = { viewing = null },
            onSetWallpaper = { entry ->
                applyWallpaper(context, entry) { ok ->
                    toast = if (ok) "applied to Start & Lock Screen" else "could not apply wallpaper"
                }
            },
            onShare = { entry ->
                entry.uri?.let { u ->
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "image/*"
                        putExtra(Intent.EXTRA_STREAM, u)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching { context.startActivity(Intent.createChooser(share, "share photo")) }
                }
            },
            onDelete = { entry ->
                entry.uri?.let { u ->
                    runCatching { context.contentResolver.delete(u, null, null) }
                    viewing = null
                    refresh++
                    toast = "deleted"
                }
            },
        )
        return
    }

    if (selectedAlbum != null) {
        BackHandler { selectedAlbum = null }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(top = 12.dp),
    ) {
        BasicText(
            text = if (selectedAlbum != null) selectedAlbum!!.uppercase(Locale.US) else "PHOTOS",
            style = TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp),
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        if (selectedAlbum == null) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                PhotosPivot.entries.forEach { p ->
                    val active = p == pivot
                    BasicText(
                        text = p.label,
                        style = TextStyle(
                            color = if (active) Color.White else Dim,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.ExtraLight,
                            letterSpacing = (-0.5).sp,
                        ),
                        modifier = Modifier.clickable(
                            remember { MutableInteractionSource() },
                            indication = null,
                        ) { pivot = p },
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = selectedAlbum!!.lowercase(Locale.US),
                    style = TextStyle(color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraLight),
                )
                BasicText(
                    text = "all albums",
                    style = TextStyle(color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.clickable { selectedAlbum = null },
                )
            }
        }

        val activeList = when {
            selectedAlbum != null -> photos.filter { it.album == selectedAlbum }
            pivot == PhotosPivot.Wallpapers -> wallpapers
            else -> photos
        }

        if (selectedAlbum == null && pivot == PhotosPivot.Albums) {
            val grouped = remember(photos, wallpapers) {
                val map = photos.groupBy { it.album }.toMutableMap()
                if (wallpapers.isNotEmpty() && !map.containsKey("MetroWallpapers")) {
                    map["MetroWallpapers"] = wallpapers
                }
                map.entries.sortedByDescending { it.value.size }
            }
            if (grouped.isEmpty()) {
                EmptyGallery("no albums yet", "photos from Camera and Downloads appear here")
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    items(grouped, key = { it.key }) { (album, list) ->
                        AlbumTile(album, list.first(), list.size, accent) {
                            selectedAlbum = album
                        }
                    }
                }
            }
        } else if (activeList.isEmpty()) {
            EmptyGallery(
                if (pivot == PhotosPivot.Wallpapers) "no standard wallpapers found" else "no photos yet",
                if (pivot == PhotosPivot.Wallpapers) "add images to Pictures/MetroWallpapers" else "shoot with Metro Camera to fill your collection",
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.fillMaxSize().padding(horizontal = 3.dp, vertical = 6.dp),
            ) {
                items(activeList, key = { "${it.id}_${it.filePath ?: it.uri}" }) { item ->
                    PhotoGridTile(item, accent) { viewing = item }
                }
            }
        }
    }
}

@Composable
private fun EmptyGallery(title: String, sub: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        BasicText(title, style = TextStyle(color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraLight))
        Spacer(Modifier.height(6.dp))
        BasicText(sub, style = TextStyle(color = Muted, fontSize = 14.sp))
    }
}

@Composable
private fun AlbumTile(name: String, cover: PhotoEntry, count: Int, accent: Color, onClick: () -> Unit) {
    val context = LocalContext.current
    val bmp by produceState<Bitmap?>(null, cover.uri, cover.filePath) {
        value = withContext(Dispatchers.IO) { decodePhoto(context, cover, 420) }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .background(Surface)
            .clickable(onClick = onClick),
    ) {
        bmp?.let {
            Image(it.asImageBitmap(), contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                .padding(10.dp),
        ) {
            Column {
                BasicText(
                    name.lowercase(Locale.US),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Light),
                )
                BasicText(
                    "$count items",
                    style = TextStyle(color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }
}

@Composable
private fun PhotoGridTile(photo: PhotoEntry, accent: Color, onClick: () -> Unit) {
    val context = LocalContext.current
    val bmp by produceState<Bitmap?>(null, photo.uri, photo.filePath) {
        value = withContext(Dispatchers.IO) { decodePhoto(context, photo, 340) }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .background(Surface)
            .clickable(onClick = onClick),
    ) {
        bmp?.let {
            Image(it.asImageBitmap(), contentDescription = photo.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        if (photo.isDng || photo.is20Mp) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .background(if (photo.isDng) accent else Color(0xAA000000))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                BasicText(
                    if (photo.isDng) "DNG" else "20MP",
                    style = TextStyle(color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold),
                )
            }
        }
    }
}

@Composable
private fun PhotoViewerScreen(
    photo: PhotoEntry,
    accent: Color,
    toast: String?,
    onClose: () -> Unit,
    onSetWallpaper: (PhotoEntry) -> Unit,
    onShare: (PhotoEntry) -> Unit,
    onDelete: (PhotoEntry) -> Unit,
) {
    val context = LocalContext.current
    var showChrome by remember { mutableStateOf(true) }
    var showInfo by remember { mutableStateOf(false) }

    // Key on stable URI (or filePath when uri is null) so resolving MediaStore metadata for
    // the same URI never cancels and restarts the in-flight Bitmap decode.
    val decodeKey: Any? = photo.uri ?: photo.filePath
    val fullBmp by produceState<Bitmap?>(null, decodeKey) {
        // 1280 targetPx decodes 20 MP at sample=4 (1336x1004, ~5.3 MB vs 21.5 MB) for crisp
        // full-screen viewing in < 80 ms without saturating DDR/MDP5 during Activity launch.
        value = withContext(Dispatchers.IO) { decodePhoto(context, photo, 1280) }
    }
    val exifSummary by produceState<String?>(null, decodeKey) {
        value = withContext(Dispatchers.IO) { readExifSummary(context, photo) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(remember { MutableInteractionSource() }, indication = null) {
                showChrome = !showChrome
            },
    ) {
        fullBmp?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = photo.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (showChrome) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    BasicText(
                        photo.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    )
                    val dimStr = if (photo.width > 0) "${photo.width} × ${photo.height}" else photo.album
                    val mbStr = if (photo.sizeBytes > 0) String.format(Locale.US, " · %.1f MB", photo.sizeBytes / (1024f * 1024f)) else ""
                    BasicText(
                        "$dimStr$mbStr",
                        style = TextStyle(color = Muted, fontSize = 12.sp),
                    )
                }
                BasicText(
                    "close",
                    style = TextStyle(color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.clickable(onClick = onClose).padding(start = 12.dp),
                )
            }

            if (showInfo) {
                val dateFmt = SimpleDateFormat("d MMM yyyy · HH:mm", Locale.US).format(Date(photo.dateMs))
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(start = 16.dp, end = 16.dp, bottom = 92.dp)
                        .background(Color(0xEE1A1A1D))
                        .border(1.dp, Line)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BasicText("DETAILS", style = TextStyle(color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp))
                    BasicText("taken: $dateFmt", style = TextStyle(color = Color.White, fontSize = 13.sp))
                    if (photo.width > 0) BasicText("resolution: ${photo.width} × ${photo.height}", style = TextStyle(color = Muted, fontSize = 12.sp))
                    if (!exifSummary.isNullOrBlank()) BasicText("camera: $exifSummary", style = TextStyle(color = Muted, fontSize = 12.sp))
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xDD000000))))
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ViewerAction("wallpaper", accent, { onSetWallpaper(photo) }) { drawFrameGlyph() }
                ViewerAction("info", if (showInfo) accent else null, { showInfo = !showInfo }) { drawInfoGlyph() }
                if (photo.uri != null) {
                    ViewerAction("share", null, { onShare(photo) }) { drawShareGlyph() }
                    ViewerAction("delete", null, { onDelete(photo) }) { drawTrashGlyph() }
                }
            }
        }

        toast?.let { msg ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 70.dp)
                    .background(accent)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                BasicText(msg, style = TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
            }
        }
    }
}

@Composable
private fun ViewerAction(label: String, fill: Color?, onClick: () -> Unit, icon: DrawScope.() -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(fill ?: Color(0x66000000))
                .border(2.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(20.dp)) { icon() }
        }
        BasicText(label, style = TextStyle(color = Color.White, fontSize = 11.sp))
    }
}

private fun DrawScope.drawFrameGlyph() {
    val sw = 2.dp.toPx()
    drawRect(Color.White, topLeft = Offset(2f, 3f), size = androidx.compose.ui.geometry.Size(size.width - 4f, size.height - 6f), style = Stroke(sw))
    drawLine(Color.White, Offset(4f, size.height - 5f), Offset(size.width * 0.45f, size.height * 0.45f), sw)
    drawLine(Color.White, Offset(size.width * 0.45f, size.height * 0.45f), Offset(size.width - 4f, size.height - 5f), sw)
}

private fun DrawScope.drawInfoGlyph() {
    val sw = 2.dp.toPx()
    drawCircle(Color.White, radius = 1.6f.dp.toPx(), center = Offset(size.width / 2f, size.height * 0.25f))
    drawLine(Color.White, Offset(size.width / 2f, size.height * 0.44f), Offset(size.width / 2f, size.height * 0.82f), sw)
}

private fun DrawScope.drawShareGlyph() {
    val sw = 2.dp.toPx()
    drawCircle(Color.White, 2.5f.dp.toPx(), Offset(size.width * 0.75f, size.height * 0.25f))
    drawCircle(Color.White, 2.5f.dp.toPx(), Offset(size.width * 0.25f, size.height * 0.50f))
    drawCircle(Color.White, 2.5f.dp.toPx(), Offset(size.width * 0.75f, size.height * 0.75f))
    drawLine(Color.White, Offset(size.width * 0.25f, size.height * 0.50f), Offset(size.width * 0.75f, size.height * 0.25f), sw)
    drawLine(Color.White, Offset(size.width * 0.25f, size.height * 0.50f), Offset(size.width * 0.75f, size.height * 0.75f), sw)
}

private fun DrawScope.drawTrashGlyph() {
    val sw = 2.dp.toPx()
    drawLine(Color.White, Offset(size.width * 0.18f, size.height * 0.26f), Offset(size.width * 0.82f, size.height * 0.26f), sw)
    drawRect(Color.White, Offset(size.width * 0.26f, size.height * 0.28f), androidx.compose.ui.geometry.Size(size.width * 0.48f, size.height * 0.56f), style = Stroke(sw))
}

private fun loadAllPhotos(context: Context): List<PhotoEntry> {
    val out = mutableListOf<PhotoEntry>()
    val proj = arrayOf(
        MediaStore.Images.Media._ID,
        MediaStore.Images.Media.DISPLAY_NAME,
        MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
        MediaStore.Images.Media.WIDTH,
        MediaStore.Images.Media.HEIGHT,
        MediaStore.Images.Media.SIZE,
        MediaStore.Images.Media.DATE_MODIFIED,
        MediaStore.Images.Media.DATA,
    )
    runCatching {
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            proj,
            null,
            null,
            "${MediaStore.Images.Media.DATE_MODIFIED} DESC",
        )?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val iName = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val iBucket = c.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            val iW = c.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
            val iH = c.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
            val iSize = c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            val iDate = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
            val iData = c.getColumnIndex(MediaStore.Images.Media.DATA)
            while (c.moveToNext() && out.size < 300) {
                val id = c.getLong(iId)
                out.add(
                    PhotoEntry(
                        id = id,
                        uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id),
                        filePath = if (iData >= 0) c.getString(iData) else null,
                        name = c.getString(iName) ?: "photo.jpg",
                        album = c.getString(iBucket) ?: "Camera",
                        width = c.getInt(iW),
                        height = c.getInt(iH),
                        sizeBytes = c.getLong(iSize),
                        dateMs = c.getLong(iDate) * 1000L,
                    ),
                )
            }
        }
    }
    return out
}

private fun loadStandardWallpapers(): List<PhotoEntry> {
    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "MetroWallpapers")
    val files = dir.listFiles()?.filter { it.isFile && it.extension.lowercase(Locale.US) in setOf("jpg", "jpeg", "png", "webp") }
        ?.sortedBy { it.name.lowercase(Locale.US) }.orEmpty()
    return files.mapIndexed { idx, f ->
        PhotoEntry(
            id = 1_000_000L + idx,
            uri = null,
            filePath = f.absolutePath,
            name = f.name,
            album = "MetroWallpapers",
            width = 2560,
            height = 1440,
            sizeBytes = f.length(),
            dateMs = f.lastModified(),
        )
    }
}

private fun loadSinglePhoto(context: Context, uri: Uri): PhotoEntry? = runCatching {
    val proj = arrayOf(
        MediaStore.Images.Media._ID,
        MediaStore.Images.Media.DISPLAY_NAME,
        MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
        MediaStore.Images.Media.WIDTH,
        MediaStore.Images.Media.HEIGHT,
        MediaStore.Images.Media.SIZE,
        MediaStore.Images.Media.DATE_MODIFIED,
        MediaStore.Images.Media.DATA,
    )
    context.contentResolver.query(uri, proj, null, null, null)?.use { c ->
        if (!c.moveToFirst()) return@runCatching null
        val iId = c.getColumnIndex(MediaStore.Images.Media._ID)
        val iName = c.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
        val iBucket = c.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
        val iW = c.getColumnIndex(MediaStore.Images.Media.WIDTH)
        val iH = c.getColumnIndex(MediaStore.Images.Media.HEIGHT)
        val iSize = c.getColumnIndex(MediaStore.Images.Media.SIZE)
        val iDate = c.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
        val iData = c.getColumnIndex(MediaStore.Images.Media.DATA)
        PhotoEntry(
            id = if (iId >= 0) c.getLong(iId) else -1L,
            uri = uri,
            filePath = if (iData >= 0) c.getString(iData) else null,
            name = (if (iName >= 0) c.getString(iName) else null) ?: "photo.jpg",
            album = (if (iBucket >= 0) c.getString(iBucket) else null) ?: "Camera",
            width = if (iW >= 0) c.getInt(iW) else 0,
            height = if (iH >= 0) c.getInt(iH) else 0,
            sizeBytes = if (iSize >= 0) c.getLong(iSize) else 0L,
            dateMs = if (iDate >= 0) c.getLong(iDate) * 1000L else System.currentTimeMillis(),
        )
    }
}.getOrNull()

private fun decodePhoto(context: Context, photo: PhotoEntry, targetPx: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    val raw = if (photo.filePath != null && File(photo.filePath).canRead()) {
        BitmapFactory.decodeFile(photo.filePath, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetPx && bounds.outHeight / (sample * 2) >= targetPx) sample *= 2
        BitmapFactory.decodeFile(photo.filePath, BitmapFactory.Options().apply { inSampleSize = sample })
    } else if (photo.uri != null) {
        context.contentResolver.openInputStream(photo.uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetPx && bounds.outHeight / (sample * 2) >= targetPx) sample *= 2
        context.contentResolver.openInputStream(photo.uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    } else null
    if (raw == null) return@runCatching null
    val orient = runCatching {
        val exif = when {
            photo.filePath != null && File(photo.filePath).canRead() -> ExifInterface(photo.filePath)
            photo.uri != null -> context.contentResolver.openInputStream(photo.uri)?.use { ExifInterface(it) }
            else -> null
        }
        exif?.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            ?: ExifInterface.ORIENTATION_NORMAL
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val deg = when (orient) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    if (deg == 0f) return@runCatching raw
    val m = Matrix().apply { postRotate(deg) }
    val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
    if (rotated !== raw) raw.recycle()
    rotated
}.getOrNull()

private fun readExifSummary(context: Context, photo: PhotoEntry): String? = runCatching {
    val exif = when {
        photo.filePath != null && File(photo.filePath).canRead() -> ExifInterface(photo.filePath)
        photo.uri != null -> context.contentResolver.openInputStream(photo.uri)?.use { ExifInterface(it) }
        else -> null
    } ?: return@runCatching null
    val parts = buildList {
        exif.getAttribute(ExifInterface.TAG_MODEL)?.takeIf { it.isNotBlank() }?.let { add(it) }
        exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.takeIf { it.isNotBlank() }?.let { add("f/$it") }
        exif.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS)?.takeIf { it.isNotBlank() }?.let { add("ISO $it") }
    }
    parts.joinToString(" · ").takeIf { it.isNotEmpty() }
}.getOrNull()

private fun applyWallpaper(context: Context, photo: PhotoEntry, onDone: (Boolean) -> Unit) {
    Thread {
        val ok = runCatching {
            val bmp = decodePhoto(context, photo, 2560) ?: return@runCatching false
            try {
                val wm = WallpaperManager.getInstance(context)
                wm.setBitmap(bmp, null, true, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
            } finally {
                bmp.recycle()
            }
            if (!photo.filePath.isNullOrBlank()) {
                val i = Intent().setClassName(
                    "io.github.a7exturcan.metrosettings",
                    "io.github.a7exturcan.metrosettings.SettingsActivity",
                ).putExtra("apply_wallpaper_path", photo.filePath)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(i) }
            }
            true
        }.getOrDefault(false)
        Handler(Looper.getMainLooper()).post { onDone(ok) }
    }.start()
}
