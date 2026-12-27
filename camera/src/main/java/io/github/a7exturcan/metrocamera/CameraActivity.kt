package io.github.a7exturcan.metrocamera

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.os.Bundle
import android.view.KeyEvent
import android.view.TextureView
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.util.Locale

class CameraActivity : ComponentActivity() {
    private lateinit var engine: CameraEngine
    private val keyHalfPressed = MutableStateFlow(false)
    private val keyShutterSignal = MutableStateFlow(0)

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        engine.refreshCameraRoll()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        engine = CameraEngine(applicationContext)
        ensurePermissions()
        engine.refreshCameraRoll()

        val initialMode = when (intent?.action) {
            "android.media.action.VIDEO_CAMERA" -> CaptureMode.VIDEO
            else -> CaptureMode.PHOTO
        }

        setContent {
            MetroCameraRoot(
                engine = engine,
                initialMode = initialMode,
                keyHalfPressedFlow = keyHalfPressed,
                keyShutterFlow = keyShutterSignal,
            )
        }
    }

    private fun ensurePermissions() {
        val need = buildList {
            if (ContextCompat.checkSelfPermission(this@CameraActivity, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.CAMERA)
            }
            if (ContextCompat.checkSelfPermission(this@CameraActivity, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (ContextCompat.checkSelfPermission(this@CameraActivity, Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.READ_MEDIA_IMAGES)
            }
        }
        if (need.isNotEmpty()) permLauncher.launch(need.toTypedArray())
    }

    /** Lumia 950 XL two-stage hardware camera key: KEYCODE_FOCUS (half press) + KEYCODE_CAMERA (full press). */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_FOCUS -> {
                if (event?.repeatCount == 0) {
                    keyHalfPressed.value = true
                    engine.triggerFocus(0.5f, 0.5f)
                }
                true
            }
            KeyEvent.KEYCODE_CAMERA -> {
                if (event?.repeatCount == 0) {
                    keyShutterSignal.value += 1
                }
                true
            }
            KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_UP -> {
                if (event?.repeatCount == 0) {
                    keyShutterSignal.value += 1
                }
                true
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_FOCUS) {
            keyHalfPressed.value = false
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onDestroy() {
        super.onDestroy()
        engine.release()
    }
}

@Composable
private fun MetroCameraRoot(
    engine: CameraEngine,
    initialMode: CaptureMode,
    keyHalfPressedFlow: MutableStateFlow<Boolean>,
    keyShutterFlow: MutableStateFlow<Int>,
) {
    val context = LocalContext.current
    val hud by engine.hud.collectAsStateWithLifecycle()
    val photos by engine.photos.collectAsStateWithLifecycle()
    val halfPressed by keyHalfPressedFlow.collectAsStateWithLifecycle()
    val shutterSig by keyShutterFlow.collectAsStateWithLifecycle()

    var mode by remember { mutableStateOf(initialMode) }
    var activeProParam by remember { mutableStateOf(ProParam.ISO) }
    var timerSec by remember { mutableIntStateOf(0) }
    var countdown by remember { mutableIntStateOf(0) }
    var showRoll by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var accentIndex by remember {
        val hex = runCatching {
            android.provider.Settings.Secure.getString(context.contentResolver, "metro_accent_color")
        }.getOrNull()?.trim()?.uppercase()
        val initIdx = when (hex) {
            "#1F4FE0" -> 1
            "#6A2BD9" -> 2
            "#0A7A4F" -> 3
            else -> 0
        }
        mutableIntStateOf(initIdx)
    }
    var showFocusReticle by remember { mutableStateOf(false) }
    var reticlePos by remember { mutableStateOf(Offset(0.5f, 0.5f)) }
    var shutterFlash by remember { mutableStateOf(false) }

    val accent = Metro.Accents[accentIndex].second

    // Auto-clear toast
    LaunchedEffect(hud.statusToast) {
        if (hud.statusToast != null) {
            delay(2000)
            engine.clearToast()
        }
    }

    // Auto-hide tap-to-focus reticle after 3.5s unless half-pressed
    LaunchedEffect(showFocusReticle, halfPressed) {
        if (showFocusReticle && !halfPressed) {
            delay(3500)
            showFocusReticle = false
        }
    }

    // Countdown timer trigger
    LaunchedEffect(countdown) {
        if (countdown > 0) {
            delay(1000)
            if (countdown == 1) {
                countdown = 0
                shutterFlash = true
                engine.captureStill()
            } else {
                countdown -= 1
            }
        }
    }

    LaunchedEffect(shutterFlash) {
        if (shutterFlash) {
            delay(120)
            shutterFlash = false
        }
    }

    fun fireShutter() {
        if (mode == CaptureMode.VIDEO || hud.recording) {
            engine.toggleRecording()
        } else if (timerSec > 0 && countdown == 0) {
            countdown = timerSec
        } else if (countdown == 0) {
            shutterFlash = true
            engine.captureStill()
        }
    }

    // Hardware camera key full-press trigger
    LaunchedEffect(shutterSig) {
        if (shutterSig > 0 && !showRoll) {
            fireShutter()
        }
    }

    if (showRoll) {
        BackHandler { showRoll = false }
        CameraRollScreen(
            photos = photos,
            accent = accent,
            onClose = { showRoll = false },
            onDelete = { engine.deletePhoto(it) },
        )
        return
    }

    var swipeAccum by remember { mutableStateOf(0f) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Metro.Bg)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (showSettings) {
                        showSettings = false
                        return@detectTapGestures
                    }
                    val nx = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0.1f, 0.9f)
                    val ny = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0.15f, 0.8f)
                    reticlePos = Offset(nx, ny)
                    showFocusReticle = true
                    engine.triggerFocus(nx, ny)
                }
            }
            .pointerInput(mode, hud.recording) {
                detectHorizontalDragGestures(
                    onDragStart = { swipeAccum = 0f },
                    onDragEnd = {
                        if (!hud.recording) {
                            if (swipeAccum > 180f) {
                                // Swipe right from viewfinder -> Camera Roll
                                engine.refreshCameraRoll()
                                showRoll = true
                            }
                        }
                        swipeAccum = 0f
                    },
                ) { _, dragAmount ->
                    swipeAccum += dragAmount
                }
            },
    ) {
        // Live Camera2 TextureView viewfinder (center-cropped for portrait 90-deg sensor)
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                TextureView(ctx).apply {
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                            configureCenterCropTransform(this@apply, w, h, hud.previewSize.width, hud.previewSize.height)
                            engine.attachSurface(st)
                        }

                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                            configureCenterCropTransform(this@apply, w, h, hud.previewSize.width, hud.previewSize.height)
                        }

                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            engine.detachSurface()
                            return true
                        }

                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                    }
                }
            },
            update = { tv ->
                if (tv.width > 0 && tv.height > 0) {
                    configureCenterCropTransform(tv, tv.width, tv.height, hud.previewSize.width, hud.previewSize.height)
                }
            },
        )

        // Optional 3x3 rule-of-thirds grid
        if (hud.gridEnabled) {
            Canvas(Modifier.fillMaxSize()) {
                val c = Color(0x4DFFFFFF)
                drawLine(c, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), 1.5f)
                drawLine(c, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), 1.5f)
                drawLine(c, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), 1.5f)
                drawLine(c, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), 1.5f)
            }
        }

        // Brief shutter flash feedback
        AnimatedVisibility(shutterFlash, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color(0x80FFFFFF)))
        }

        // Top circular controls (hidden during active recording, replaced by red timer badge)
        if (hud.recording) {
            val mins = hud.recordElapsedSec / 60
            val secs = hud.recordElapsedSec % 60
            val badge = String.format(Locale.US, "%02d:%02d", mins, secs)
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    Modifier
                        .background(Metro.RecordRed)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color.White))
                    MetroText(badge, 17f, weight = FontWeight.SemiBold)
                }
                Box(
                    Modifier
                        .background(Metro.Scrim)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    MetroText(
                        if (hud.video60fps) "720p · 60 fps · stereo" else "1080p · 30 fps · stereo",
                        13f,
                    )
                }
            }
        } else {
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MetroCircleButton(
                    active = hud.flashMode == FlashMode.ON || hud.flashMode == FlashMode.TORCH,
                    accent = accent,
                    onClick = { engine.cycleFlash() },
                ) { drawFlashIcon(it, slash = hud.flashMode == FlashMode.OFF) }

                MetroCircleButton(
                    active = timerSec > 0,
                    accent = accent,
                    onClick = {
                        timerSec = when (timerSec) {
                            0 -> 3
                            3 -> 10
                            else -> 0
                        }
                    },
                ) { drawTimerIcon(it) }

                MetroCircleButton(
                    active = hud.cameraCount <= 1 && hud.hdrEnabled,
                    accent = accent,
                    onClick = { engine.switchCameraOrToggleHdr() },
                ) { drawSwitchIcon(it) }

                MetroCircleButton(
                    active = showSettings,
                    accent = accent,
                    onClick = { showSettings = !showSettings },
                ) { drawSettingsIcon(it) }
            }
        }

        // Pro mode top strip + curved thumb arc dial
        if (mode == CaptureMode.PRO && !hud.recording) {
            ProStripBar(
                pro = hud.pro,
                activeParam = activeProParam,
                accent = accent,
                onSelect = { activeProParam = it },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 68.dp),
            )
            LumiaProArcDial(
                param = activeProParam,
                pro = hud.pro,
                accent = accent,
                onValueIndexChange = { idx ->
                    engine.updatePro { p ->
                        when (activeProParam) {
                            ProParam.WB -> p.copy(wbIndex = idx)
                            ProParam.FOCUS -> p.copy(focusIndex = idx)
                            ProParam.ISO -> p.copy(isoIndex = idx)
                            ProParam.SHUTTER -> p.copy(shutterIndex = idx)
                            ProParam.EV -> p.copy(evStep = idx - 6)
                        }
                    }
                },
            )
        }

        // Half-press / tap-to-focus reticle + EV slider
        if ((halfPressed || showFocusReticle) && !hud.recording && mode != CaptureMode.PRO) {
            FocusAndKeyOverlay(
                reticleNorm = reticlePos,
                afLocked = hud.afLocked,
                halfPressed = halfPressed,
                evStep = hud.pro.evStep,
                accent = accent,
                onEvStepChange = { step -> engine.updatePro { it.copy(evStep = step) } },
            )
        }

        // Large Metro countdown number
        if (countdown > 0) {
            MetroText(
                text = countdown.toString(),
                sizeSp = 120f,
                weight = FontWeight.ExtraLight,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        // Brief status toast pill
        hud.statusToast?.let { toast ->
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = if (mode == CaptureMode.PRO) 128.dp else 72.dp)
                    .background(Color(0xB3000000))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                MetroText(toast, 13f, weight = FontWeight.SemiBold)
            }
        }

        // Bottom dark gradient band: mode selector + thumbnail / shutter / video button
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                .navigationBarsPadding()
                .padding(top = 18.dp, bottom = 22.dp),
        ) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Live PureView capability pill strip
                if (!hud.recording) {
                    val badges = buildList {
                        if (mode == CaptureMode.VIDEO) {
                            add(if (hud.video60fps) "720p60" else "1080p30")
                        } else {
                            add("20 MP")
                            if (hud.hdrEnabled) add("HDR+")
                            if (hud.rawEnabled) add("RAW DNG")
                        }
                        if (hud.oisEnabled) add("OIS")
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        badges.forEach { tag ->
                            val highlight = tag == "HDR+" || tag == "RAW DNG" || tag == "720p60"
                            Box(
                                Modifier
                                    .background(if (highlight) accent.copy(alpha = 0.85f) else Color(0x88000000))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                MetroText(tag, 10f, weight = FontWeight.SemiBold, trackingSp = 0.8f)
                            }
                        }
                    }
                }

                // Mode bar: VIDEO | PHOTO | PRO
                Row(
                    Modifier
                        .background(Color(0x99000000))
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    CaptureMode.entries.forEach { m ->
                        val active = mode == m
                        MetroText(
                            text = m.label,
                            sizeSp = 13f,
                            weight = FontWeight.SemiBold,
                            trackingSp = 1f,
                            color = if (active) Color.White else Metro.TextSoft,
                            modifier = Modifier.clickable(
                                remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                if (!hud.recording) mode = m
                            },
                        )
                    }
                }

                // Controls row: last photo thumb | 78dp shutter | video/pause circle
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Last photo thumbnail
                    val latest = photos.firstOrNull()
                    val thumb by produceState<Bitmap?>(null, latest?.uri) {
                        value = latest?.let {
                            withContext(Dispatchers.IO) { loadSampledBitmap(context, it.uri, 160) }
                        }
                    }
                    Box(
                        Modifier
                            .size(48.dp)
                            .border(2.dp, Color.White)
                            .background(Metro.Card)
                            .clickable {
                                engine.refreshCameraRoll()
                                showRoll = true
                            },
                    ) {
                        thumb?.let {
                            Image(
                                bitmap = it.asImageBitmap(),
                                contentDescription = "Last photo",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        }
                    }

                    // 78dp Shutter (white circle in photo/pro, red inner dot in video, red square when recording)
                    Box(
                        Modifier
                            .size(78.dp)
                            .clip(CircleShape)
                            .border(4.dp, Color.White, CircleShape)
                            .clickable(remember { MutableInteractionSource() }, indication = null) { fireShutter() },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (hud.recording) {
                            Box(Modifier.size(30.dp).background(Metro.RecordRed))
                        } else if (mode == CaptureMode.VIDEO) {
                            Box(Modifier.size(60.dp).clip(CircleShape).background(Metro.RecordRed))
                        } else {
                            Box(Modifier.size(62.dp).clip(CircleShape).background(Color.White))
                        }
                    }

                    // Right button: Pause during recording, Video shortcut otherwise
                    if (hud.recording) {
                        MetroCircleButton(
                            size = 48.dp,
                            active = hud.recordPaused,
                            accent = accent,
                            onClick = { engine.togglePauseRecording() },
                        ) { drawPauseIcon(it) }
                    } else {
                        MetroCircleButton(
                            size = 48.dp,
                            active = mode == CaptureMode.VIDEO,
                            accent = accent,
                            onClick = {
                                mode = if (mode == CaptureMode.VIDEO) CaptureMode.PHOTO else CaptureMode.VIDEO
                            },
                        ) { drawVideoIcon(it) }
                    }
                }
            }
        }

        // Settings panel overlay
        if (showSettings) {
            Column(
                Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 64.dp, end = 16.dp)
                    .width(260.dp)
                    .background(Color(0xF00B0B0C))
                    .border(1.dp, Metro.Line)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MetroText("CAMERA SETTINGS", 12f, weight = FontWeight.SemiBold, trackingSp = 1.2f, color = accent)
                SettingToggleRow("HDR+ 20 MP", hud.hdrEnabled, accent) { engine.toggleHdr() }
                if (hud.rawSupported) {
                    SettingToggleRow("PureView RAW16 DNG", hud.rawEnabled, accent) { engine.toggleRaw() }
                }
                SettingToggleRow("Optical stabilization", hud.oisEnabled, accent) { engine.toggleOis() }
                SettingToggleRow("720p 60 fps video", hud.video60fps, accent) { engine.toggleVideo60() }
                SettingToggleRow("Rule-of-thirds grid", hud.gridEnabled, accent) { engine.toggleGrid() }
                Spacer(Modifier.height(2.dp))
                MetroText("accent", 12f, color = Metro.TextDim)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Metro.Accents.forEachIndexed { i, (_, col) ->
                        Box(
                            Modifier
                                .size(32.dp)
                                .background(col)
                                .then(if (i == accentIndex) Modifier.border(2.dp, Color.White) else Modifier)
                                .clickable { accentIndex = i },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(label: String, checked: Boolean, accent: Color, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MetroText(label, 15f, weight = FontWeight.Light)
        // Metro square toggle switch
        Box(
            Modifier
                .width(42.dp)
                .height(20.dp)
                .border(2.dp, if (checked) accent else Color.White)
                .background(if (checked) accent else Color.Transparent)
                .padding(2.dp),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(Modifier.width(12.dp).height(12.dp).background(Color.White))
        }
    }
}

private fun configureCenterCropTransform(tv: TextureView, viewW: Int, viewH: Int, bufW: Int, bufH: Int) {
    if (viewW == 0 || viewH == 0 || bufW == 0 || bufH == 0) return
    // Camera sensor is landscape (bufW x bufH) rotated 90 deg into portrait (bufH x bufW)
    val rotatedW = bufH.toFloat()
    val rotatedH = bufW.toFloat()
    val viewAspect = viewW.toFloat() / viewH.toFloat()
    val camAspect = rotatedW / rotatedH
    val sx: Float
    val sy: Float
    if (camAspect > viewAspect) {
        sx = camAspect / viewAspect
        sy = 1f
    } else {
        sx = 1f
        sy = viewAspect / camAspect
    }
    val m = Matrix()
    m.setScale(sx, sy, viewW / 2f, viewH / 2f)
    tv.setTransform(m)
}
