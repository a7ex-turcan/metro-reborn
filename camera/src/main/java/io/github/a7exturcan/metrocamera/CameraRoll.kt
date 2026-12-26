package io.github.a7exturcan.metrocamera

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CameraRollScreen(
    photos: List<MediaPhoto>,
    accent: Color,
    onClose: () -> Unit,
    onDelete: (MediaPhoto) -> Unit,
) {
    val context = LocalContext.current
    var showInfo by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(Metro.Bg)) {
        if (photos.isEmpty()) {
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MetroText("camera roll is empty", 24f, weight = FontWeight.Light)
                Box(
                    Modifier
                        .background(accent)
                        .clickable { onClose() }
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                ) {
                    MetroText("back to camera", 15f, weight = FontWeight.SemiBold)
                }
            }
            return
        }

        val pagerState = rememberPagerState(initialPage = 0, pageCount = { photos.size })
        val current = photos[pagerState.currentPage.coerceIn(0, photos.lastIndex)]

        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            val photo = photos[page]
            val bmp by produceState<Bitmap?>(null, photo.uri) {
                value = withContext(Dispatchers.IO) {
                    loadSampledBitmap(context, photo.uri, 1440)
                }
            }
            Box(Modifier.fillMaxSize().background(Metro.Bg)) {
                bmp?.let {
                    Image(
                        bitmap = it.asImageBitmap(),
                        contentDescription = photo.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
        }

        // Top gradient header matching Camera.dc.html
        val dateText = remember(current.dateTakenMs) {
            SimpleDateFormat("EEE, HH:mm", Locale.getDefault()).format(Date(current.dateTakenMs)).lowercase()
        }
        Column(
            Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0xB3000000), Color.Transparent)))
                .statusBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                MetroText(
                    "CAMERA ROLL · ${pagerState.currentPage + 1} OF ${photos.size}",
                    13f,
                    weight = FontWeight.SemiBold,
                    trackingSp = 1f,
                )
                MetroText(
                    "camera →",
                    13f,
                    weight = FontWeight.SemiBold,
                    color = accent,
                    modifier = Modifier.clickable { onClose() }.padding(4.dp),
                )
            }
            MetroText(dateText, 22f, weight = FontWeight.Light)
        }

        // Info panel when info tapped
        if (showInfo) {
            val mb = String.format(Locale.US, "%.2f MB", current.sizeBytes / (1024.0 * 1024.0))
            Column(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .background(Color(0xE60B0B0C))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MetroText("PHOTO INFO", 12f, weight = FontWeight.SemiBold, trackingSp = 1.2f, color = accent)
                MetroText(current.name, 18f, weight = FontWeight.Light)
                MetroText("${current.width} × ${current.height} · $mb", 14f, color = Metro.TextSoft)
                MetroText("Microsoft Lumia 950 XL · Sony IMX230 20 MP", 13f, color = Metro.TextDim)
                Box(
                    Modifier
                        .padding(top = 8.dp)
                        .background(accent)
                        .clickable { showInfo = false }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                ) {
                    MetroText("close", 14f, weight = FontWeight.SemiBold)
                }
            }
        }

        // Bottom circular action buttons matching Camera.dc.html
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xBF000000))))
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            RollAction("share", accent, onClick = {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "image/jpeg"
                    putExtra(Intent.EXTRA_STREAM, current.uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(share, "Share photo"))
            }) { drawShareIcon(it) }

            RollAction("edit", accent, onClick = {
                val edit = Intent(Intent.ACTION_EDIT).apply {
                    setDataAndType(current.uri, "image/jpeg")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runCatching { context.startActivity(Intent.createChooser(edit, "Edit photo")) }
            }) { drawEditIcon(it) }

            RollAction("info", accent, active = showInfo, onClick = { showInfo = !showInfo }) { drawInfoIcon(it) }

            RollAction("delete", accent, onClick = {
                showInfo = false
                onDelete(current)
            }) { drawDeleteIcon(it) }
        }
    }
}

@Composable
private fun RollAction(
    label: String,
    accent: Color,
    active: Boolean = false,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.drawscope.DrawScope.(Color) -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        MetroCircleButton(size = 48.dp, active = active, accent = accent, onClick = onClick, icon = icon)
        MetroText(label, 12f)
    }
}

fun loadSampledBitmap(context: android.content.Context, uri: android.net.Uri, maxDim: Int): Bitmap? {
    return try {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        var sample = 1
        while (opts.outWidth / sample > maxDim * 2 || opts.outHeight / sample > maxDim * 2) sample *= 2
        val dec = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, dec) } ?: return null
        val orientation = context.contentResolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL
        val deg = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (deg == 0f) raw else {
            val m = Matrix().apply { postRotate(deg) }
            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also {
                if (it !== raw) raw.recycle()
            }
        }
    } catch (_: Exception) {
        null
    }
}
