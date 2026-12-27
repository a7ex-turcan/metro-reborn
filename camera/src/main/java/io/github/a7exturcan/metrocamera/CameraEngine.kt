package io.github.a7exturcan.metrocamera

import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.DngCreator
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.MeteringRectangle
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.ExifInterface
import android.media.Image
import android.media.ImageReader
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.provider.MediaStore
import android.util.Log
import android.util.Range
import android.util.Size
import android.view.Surface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class FlashMode(val label: String) {
    AUTO("auto"),
    ON("on"),
    TORCH("torch"),
    OFF("off"),
}

enum class CaptureMode(val label: String) {
    VIDEO("VIDEO"),
    PHOTO("PHOTO"),
    PRO("PRO"),
}

enum class ProParam(val label: String) {
    WB("WB"),
    FOCUS("FOCUS"),
    ISO("ISO"),
    SHUTTER("SHUTTER"),
    EV("EV"),
}

data class ProState(
    val wbIndex: Int = 0,       // 0=auto, 1=2800K, 2=4000K, 3=5600K, 4=6500K, 5=7500K
    val focusIndex: Int = 0,    // 0=auto, 1=inf, 2=2m, 3=1m, 4=0.5m, 5=0.2m, 6=macro
    val isoIndex: Int = 0,      // 0=auto, 1=100, 2=200, 3=400, 4=800, 5=1600, 6=3200
    val shutterIndex: Int = 0,  // 0=auto, 1=1/1000, 2=1/500, 3=1/250, 4=1/125, 5=1/60, 6=1/30, 7=1/15
    val evStep: Int = 0,        // -6..+6 (1/3 EV steps => -2.0..+2.0)
) {
    companion object {
        val WbLabels = listOf("auto", "2800 K", "4000 K", "5600 K", "6500 K", "7500 K")
        val WbModes = listOf(
            CameraMetadata.CONTROL_AWB_MODE_AUTO,
            CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT,
            CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT,
            CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT,
            CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT,
            CameraMetadata.CONTROL_AWB_MODE_SHADE,
        )
        val FocusLabels = listOf("auto", "∞", "2 m", "1 m", "0.5 m", "0.2 m", "macro")
        val FocusDiopters = listOf(-1f, 0.0f, 0.5f, 1.0f, 2.0f, 5.0f, 9.5f)
        val IsoLabels = listOf("auto", "100", "200", "400", "800", "1600", "3200")
        val IsoValues = listOf(0, 100, 200, 400, 800, 1600, 3200)
        val ShutterLabels = listOf("auto", "1/1000", "1/500", "1/250", "1/125", "1/60", "1/30", "1/15")
        val ShutterNs = listOf(0L, 1_000_000L, 2_000_000L, 4_000_000L, 8_000_000L, 16_666_667L, 33_333_333L, 66_666_667L)
        val EvSteps = (-6..6).toList()

        fun formatEv(step: Int): String = when {
            step == 0 -> "0"
            step > 0 -> String.format(Locale.US, "+%.1f", step / 3.0f)
            else -> String.format(Locale.US, "%.1f", step / 3.0f)
        }
    }

    fun shortValue(param: ProParam): String = when (param) {
        ProParam.WB -> WbLabels[wbIndex]
        ProParam.FOCUS -> FocusLabels[focusIndex]
        ProParam.ISO -> IsoLabels[isoIndex]
        ProParam.SHUTTER -> ShutterLabels[shutterIndex]
        ProParam.EV -> formatEv(evStep)
    }
}

data class MediaPhoto(
    val uri: Uri,
    val name: String,
    val dateTakenMs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
)

data class CameraHudState(
    val cameraReady: Boolean = false,
    val previewSize: Size = Size(1280, 960),
    val sensorOrientation: Int = 90,
    val afLocked: Boolean = false,
    val afStateLabel: String = "",
    val lastIso: Int = 100,
    val lastShutterNs: Long = 16_666_667L,
    val capturing: Boolean = false,
    val recording: Boolean = false,
    val recordPaused: Boolean = false,
    val recordElapsedSec: Int = 0,
    val flashMode: FlashMode = FlashMode.AUTO,
    val hdrEnabled: Boolean = true,
    val rawSupported: Boolean = false,
    val rawEnabled: Boolean = false,
    val oisEnabled: Boolean = true,
    val video60fps: Boolean = false,
    val gridEnabled: Boolean = false,
    val pro: ProState = ProState(),
    val statusToast: String? = null,
    val cameraCount: Int = 1,
)

class CameraEngine(private val context: Context) {
    private val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val thread = HandlerThread("MetroCamera2").apply { start() }
    private val handler = Handler(thread.looper)

    private var camera: CameraDevice? = null
    private var cameraChars: CameraCharacteristics? = null
    private var session: CameraCaptureSession? = null
    private var jpegReader: ImageReader? = null
    private var rawReader: ImageReader? = null
    private var rawSize: Size? = null
    private var pendingRawImage: Image? = null
    private var pendingRawResult: TotalCaptureResult? = null
    private var previewSurface: Surface? = null
    private var surfaceTexture: SurfaceTexture? = null
    private var recorder: MediaRecorder? = null
    private var recordUri: Uri? = null
    private var recordFile: File? = null
    private var activeCameraId: String = "0"
    private var activeArrayW = 5344
    private var activeArrayH = 4016
    private var stillSize = Size(5344, 4016)
    private var aeCompRange = Range(-6, 6)
    private var maxDiopter = 10f
    private var recordTimerRunnable: Runnable? = null

    private val _hud = MutableStateFlow(CameraHudState())
    val hud: StateFlow<CameraHudState> = _hud

    private val _photos = MutableStateFlow<List<MediaPhoto>>(emptyList())
    val photos: StateFlow<List<MediaPhoto>> = _photos

    fun refreshCameraRoll() {
        handler.post {
            val list = mutableListOf<MediaPhoto>()
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATE_TAKEN,
                MediaStore.Images.Media.DATE_MODIFIED,
                MediaStore.Images.Media.WIDTH,
                MediaStore.Images.Media.HEIGHT,
                MediaStore.Images.Media.SIZE,
            )
            try {
                context.contentResolver.query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    null,
                    null,
                    "${MediaStore.Images.Media.DATE_MODIFIED} DESC",
                )?.use { c ->
                    val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                    val nameCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                    val takenCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
                    val modCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
                    val wCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                    val hCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
                    val sCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                    var count = 0
                    while (c.moveToNext() && count < 60) {
                        val id = c.getLong(idCol)
                        val taken = c.getLong(takenCol).takeIf { it > 0 } ?: (c.getLong(modCol) * 1000L)
                        list.add(
                            MediaPhoto(
                                uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id),
                                name = c.getString(nameCol) ?: "IMG.jpg",
                                dateTakenMs = taken,
                                width = c.getInt(wCol),
                                height = c.getInt(hCol),
                                sizeBytes = c.getLong(sCol),
                            ),
                        )
                        count++
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "refreshCameraRoll failed", e)
            }
            _photos.value = list
        }
    }

    fun attachSurface(st: SurfaceTexture) {
        handler.post {
            surfaceTexture = st
            openCameraInternal()
        }
    }

    fun detachSurface() {
        handler.post {
            stopRecordingInternal(discard = false)
            closeSessionAndCamera()
            surfaceTexture = null
        }
    }

    @SuppressLint("MissingPermission")
    private fun openCameraInternal() {
        val st = surfaceTexture ?: return
        if (camera != null) return
        try {
            val ids = manager.cameraIdList
            if (ids.isEmpty()) return
            if (activeCameraId !in ids) {
                activeCameraId = ids.firstOrNull { id ->
                    manager.getCameraCharacteristics(id)
                        .get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                } ?: ids[0]
            }
            val chars = manager.getCameraCharacteristics(activeCameraId)
            cameraChars = chars
            val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val sensorOrient = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            val activeRect = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
            if (activeRect != null) {
                activeArrayW = activeRect.width()
                activeArrayH = activeRect.height()
            }
            aeCompRange = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE) ?: Range(-6, 6)
            maxDiopter = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 10f

            val previewSizes = map?.getOutputSizes(SurfaceTexture::class.java)?.toList().orEmpty()
            val chosenPreview = previewSizes.firstOrNull { it.width == 1280 && it.height == 960 }
                ?: previewSizes.firstOrNull { it.width == 1920 && it.height == 1080 }
                ?: previewSizes.maxByOrNull { it.width * it.height }
                ?: Size(1280, 960)

            val jpegSizes = map?.getOutputSizes(ImageFormat.JPEG)?.toList().orEmpty()
            stillSize = jpegSizes.maxByOrNull { it.width.toLong() * it.height.toLong() } ?: Size(5344, 4016)
            val rawSizes = map?.getOutputSizes(ImageFormat.RAW_SENSOR)?.toList().orEmpty()
            rawSize = rawSizes.maxByOrNull { it.width.toLong() * it.height.toLong() }

            st.setDefaultBufferSize(chosenPreview.width, chosenPreview.height)
            previewSurface = Surface(st)

            _hud.value = _hud.value.copy(
                previewSize = chosenPreview,
                sensorOrientation = sensorOrient,
                cameraCount = ids.size,
                rawSupported = rawSize != null,
            )

            manager.openCamera(
                activeCameraId,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(cam: CameraDevice) {
                        camera = cam
                        createPhotoSession()
                    }

                    override fun onDisconnected(cam: CameraDevice) {
                        cam.close()
                        camera = null
                        _hud.value = _hud.value.copy(cameraReady = false)
                    }

                    override fun onError(cam: CameraDevice, error: Int) {
                        Log.e(TAG, "CameraDevice error $error")
                        cam.close()
                        camera = null
                        _hud.value = _hud.value.copy(cameraReady = false, statusToast = "camera error $error")
                    }
                },
                handler,
            )
        } catch (e: Exception) {
            Log.e(TAG, "openCamera failed", e)
            _hud.value = _hud.value.copy(statusToast = "camera unavailable")
        }
    }

    private fun createPhotoSession() {
        val cam = camera ?: return
        val surf = previewSurface ?: return
        try {
            session?.close()
            session = null
            jpegReader?.close()
            rawReader?.close()
            rawReader = null
            pendingRawImage?.close()
            pendingRawImage = null
            pendingRawResult = null
            jpegReader = ImageReader.newInstance(stillSize.width, stillSize.height, ImageFormat.JPEG, 2).apply {
                setOnImageAvailableListener({ reader ->
                    val img = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                    try {
                        val buf = img.planes[0].buffer
                        val bytes = ByteArray(buf.remaining())
                        buf.get(bytes)
                        saveJpegToMediaStore(bytes)
                    } finally {
                        img.close()
                    }
                }, handler)
            }
            val configs = mutableListOf(OutputConfiguration(surf), OutputConfiguration(jpegReader!!.surface))
            val rs = rawSize
            if (_hud.value.rawEnabled && rs != null) {
                rawReader = ImageReader.newInstance(rs.width, rs.height, ImageFormat.RAW_SENSOR, 1).apply {
                    setOnImageAvailableListener({ reader ->
                        val img = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                        pendingRawImage?.close()
                        pendingRawImage = img
                        tryFlushDng()
                    }, handler)
                }
                configs.add(OutputConfiguration(rawReader!!.surface))
            }
            val sessionConfig = SessionConfiguration(
                SessionConfiguration.SESSION_REGULAR,
                configs,
                { r -> handler.post(r) },
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(s: CameraCaptureSession) {
                        session = s
                        _hud.value = _hud.value.copy(cameraReady = true)
                        applyRepeatingPreview()
                    }

                    override fun onConfigureFailed(s: CameraCaptureSession) {
                        Log.e(TAG, "Photo session configure failed")
                        _hud.value = _hud.value.copy(cameraReady = false, statusToast = "preview failed")
                    }
                },
            )
            cam.createCaptureSession(sessionConfig)
        } catch (e: Exception) {
            Log.e(TAG, "createPhotoSession failed", e)
        }
    }

    private fun applyControlsToBuilder(b: CaptureRequest.Builder, forStill: Boolean) {
        val state = _hud.value
        val pro = state.pro

        // OIS
        b.set(
            CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
            if (state.oisEnabled) CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
            else CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF,
        )

        // HDR+ scene mode on still capture
        if (state.hdrEnabled && forStill) {
            b.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_USE_SCENE_MODE)
            b.set(CaptureRequest.CONTROL_SCENE_MODE, CaptureRequest.CONTROL_SCENE_MODE_HDR)
        } else {
            b.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
        }

        // White balance
        b.set(CaptureRequest.CONTROL_AWB_MODE, ProState.WbModes[pro.wbIndex])

        // Focus: auto vs manual diopters
        if (pro.focusIndex == 0) {
            b.set(
                CaptureRequest.CONTROL_AF_MODE,
                if (state.recording) CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
                else CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE,
            )
        } else {
            b.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            val d = ProState.FocusDiopters[pro.focusIndex].coerceIn(0f, maxDiopter)
            b.set(CaptureRequest.LENS_FOCUS_DISTANCE, d)
        }

        // Flash + AE / Manual ISO & Shutter
        val manualIso = ProState.IsoValues[pro.isoIndex]
        val manualShutter = ProState.ShutterNs[pro.shutterIndex]
        if (manualIso > 0 || manualShutter > 0L) {
            b.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            b.set(CaptureRequest.SENSOR_SENSITIVITY, if (manualIso > 0) manualIso else state.lastIso.coerceIn(100, 3200))
            b.set(CaptureRequest.SENSOR_EXPOSURE_TIME, if (manualShutter > 0L) manualShutter else state.lastShutterNs.coerceIn(1_000_000L, 66_666_667L))
            b.set(
                CaptureRequest.FLASH_MODE,
                when (state.flashMode) {
                    FlashMode.TORCH -> CaptureRequest.FLASH_MODE_TORCH
                    FlashMode.ON -> if (forStill) CaptureRequest.FLASH_MODE_SINGLE else CaptureRequest.FLASH_MODE_OFF
                    else -> CaptureRequest.FLASH_MODE_OFF
                },
            )
        } else {
            val aeComp = pro.evStep.coerceIn(aeCompRange.lower, aeCompRange.upper)
            b.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, aeComp)
            when (state.flashMode) {
                FlashMode.OFF -> {
                    b.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                    b.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
                }
                FlashMode.AUTO -> {
                    b.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH)
                    b.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
                }
                FlashMode.ON -> {
                    b.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH)
                    b.set(CaptureRequest.FLASH_MODE, if (forStill) CaptureRequest.FLASH_MODE_SINGLE else CaptureRequest.FLASH_MODE_OFF)
                }
                FlashMode.TORCH -> {
                    b.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                    b.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
                }
            }
        }

        if (state.recording) {
            val fps = if (state.video60fps) Range(60, 60) else Range(30, 30)
            b.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, fps)
        }
    }

    private fun applyRepeatingPreview(afRegion: MeteringRectangle? = null) {
        val cam = camera ?: return
        val sess = session ?: return
        val surf = previewSurface ?: return
        try {
            val template = if (_hud.value.recording) CameraDevice.TEMPLATE_RECORD else CameraDevice.TEMPLATE_PREVIEW
            val b = cam.createCaptureRequest(template).apply {
                addTarget(surf)
                recorder?.surface?.takeIf { _hud.value.recording }?.let { addTarget(it) }
                applyControlsToBuilder(this, forStill = false)
                if (afRegion != null) {
                    set(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(afRegion))
                    set(CaptureRequest.CONTROL_AE_REGIONS, arrayOf(afRegion))
                }
            }
            sess.setRepeatingRequest(
                b.build(),
                object : CameraCaptureSession.CaptureCallback() {
                    override fun onCaptureCompleted(
                        s: CameraCaptureSession,
                        request: CaptureRequest,
                        result: TotalCaptureResult,
                    ) {
                        val afState = result.get(CaptureResult.CONTROL_AF_STATE)
                        val locked = afState == CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED ||
                            afState == CaptureResult.CONTROL_AF_STATE_PASSIVE_FOCUSED
                        val iso = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: _hud.value.lastIso
                        val exp = result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: _hud.value.lastShutterNs
                        val cur = _hud.value
                        if (cur.afLocked != locked || cur.lastIso != iso) {
                            _hud.value = cur.copy(
                                afLocked = locked,
                                lastIso = iso,
                                lastShutterNs = exp,
                            )
                        }
                    }
                },
                handler,
            )
        } catch (e: Exception) {
            Log.w(TAG, "applyRepeatingPreview failed", e)
        }
    }

    fun triggerFocus(normX: Float = 0.5f, normY: Float = 0.5f) {
        handler.post {
            val cam = camera ?: return@post
            val sess = session ?: return@post
            val surf = previewSurface ?: return@post
            // Map portrait screen (normX, normY) to landscape 90-deg sensor active array
            val sx = (normY.coerceIn(0.05f, 0.95f) * activeArrayW).toInt()
            val sy = ((1f - normX.coerceIn(0.05f, 0.95f)) * activeArrayH).toInt()
            val half = 420
            val region = MeteringRectangle(
                (sx - half).coerceAtLeast(0),
                (sy - half).coerceAtLeast(0),
                (half * 2).coerceAtMost(activeArrayW),
                (half * 2).coerceAtMost(activeArrayH),
                MeteringRectangle.METERING_WEIGHT_MAX,
            )
            // Switch back to Auto Focus if user taps to focus or half-presses shutter
            if (_hud.value.pro.focusIndex != 0) {
                _hud.value = _hud.value.copy(pro = _hud.value.pro.copy(focusIndex = 0))
            }
            try {
                // Update repeating request with the new AF/AE metering region first (avoids
                // Camera3 out-of-order shutter notifications on single-VFE pipelines).
                applyRepeatingPreview(afRegion = region)
            } catch (e: Exception) {
                Log.w(TAG, "triggerFocus failed", e)
            }
        }
    }

    fun captureStill() {
        handler.post {
            val cam = camera ?: return@post
            val sess = session ?: return@post
            val reader = jpegReader ?: return@post
            if (_hud.value.capturing || _hud.value.recording) return@post
            _hud.value = _hud.value.copy(capturing = true)
            try {
                val b = cam.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                    addTarget(reader.surface)
                    if (_hud.value.rawEnabled) {
                        rawReader?.surface?.let { addTarget(it) }
                    }
                    previewSurface?.let { addTarget(it) }
                    applyControlsToBuilder(this, forStill = true)
                    set(CaptureRequest.JPEG_ORIENTATION, _hud.value.sensorOrientation)
                    set(CaptureRequest.JPEG_QUALITY, 95.toByte())
                }
                sess.capture(
                    b.build(),
                    object : CameraCaptureSession.CaptureCallback() {
                        override fun onCaptureCompleted(
                            s: CameraCaptureSession,
                            request: CaptureRequest,
                            result: TotalCaptureResult,
                        ) {
                            if (_hud.value.rawEnabled && rawReader != null) {
                                pendingRawResult = result
                                tryFlushDng()
                            }
                            _hud.value = _hud.value.copy(capturing = false)
                        }

                        override fun onCaptureFailed(
                            s: CameraCaptureSession,
                            request: CaptureRequest,
                            failure: android.hardware.camera2.CaptureFailure,
                        ) {
                            _hud.value = _hud.value.copy(capturing = false, statusToast = "capture failed")
                        }
                    },
                    handler,
                )
            } catch (e: Exception) {
                Log.e(TAG, "captureStill failed", e)
                _hud.value = _hud.value.copy(capturing = false, statusToast = "capture error")
            }
        }
    }

    private fun saveJpegToMediaStore(bytes: ByteArray) {
        try {
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val name = "METRO_$ts.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/Camera")
                put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                val mp = String.format(Locale.US, "%.1f MB", bytes.size / (1024f * 1024f))
                _hud.value = _hud.value.copy(statusToast = "saved 20 MP · $mp")
                refreshCameraRoll()
            }
        } catch (e: Exception) {
            Log.e(TAG, "saveJpegToMediaStore failed", e)
            _hud.value = _hud.value.copy(statusToast = "save failed")
        }
    }

    private fun tryFlushDng() {
        val img = pendingRawImage ?: return
        val res = pendingRawResult ?: return
        val chars = cameraChars ?: return
        pendingRawImage = null
        pendingRawResult = null
        try {
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "METRO_$ts.dng")
                put(MediaStore.Images.Media.MIME_TYPE, "image/x-adobe-dng")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/Camera")
                put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    DngCreator(chars, res).use { dng ->
                        val exifOrient = when (_hud.value.sensorOrientation) {
                            90 -> ExifInterface.ORIENTATION_ROTATE_90
                            180 -> ExifInterface.ORIENTATION_ROTATE_180
                            270 -> ExifInterface.ORIENTATION_ROTATE_270
                            else -> ExifInterface.ORIENTATION_NORMAL
                        }
                        dng.setOrientation(exifOrient)
                        dng.writeImage(out, img)
                    }
                }
                _hud.value = _hud.value.copy(statusToast = "saved 20 MP JPEG + RAW DNG")
            }
        } catch (e: Exception) {
            Log.e(TAG, "tryFlushDng failed", e)
            _hud.value = _hud.value.copy(statusToast = "DNG save failed")
        } finally {
            img.close()
        }
    }

    fun toggleRecording() {
        handler.post {
            if (_hud.value.recording) {
                stopRecordingInternal(discard = false)
            } else {
                startRecordingInternal()
            }
        }
    }

    fun togglePauseRecording() {
        handler.post {
            val rec = recorder ?: return@post
            if (!_hud.value.recording) return@post
            try {
                if (_hud.value.recordPaused) {
                    rec.resume()
                    _hud.value = _hud.value.copy(recordPaused = false)
                } else {
                    rec.pause()
                    _hud.value = _hud.value.copy(recordPaused = true)
                }
            } catch (e: Exception) {
                Log.w(TAG, "pause/resume recording failed", e)
            }
        }
    }

    private fun startRecordingInternal() {
        val cam = camera ?: return
        val surf = previewSurface ?: return
        try {
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "METRO_VID_$ts.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/Camera")
            }
            val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return
            recordUri = uri
            val pfd = context.contentResolver.openFileDescriptor(uri, "rw") ?: return

            val fps = if (_hud.value.video60fps) 60 else 30
            val w = if (_hud.value.video60fps) 1280 else 1920
            val h = if (_hud.value.video60fps) 720 else 1080
            val mr = MediaRecorder(context).apply {
                setAudioSource(MediaRecorder.AudioSource.CAMCORDER)
                setVideoSource(MediaRecorder.VideoSource.SURFACE)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setOutputFile(pfd.fileDescriptor)
                setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setVideoEncodingBitRate(if (fps == 60) 14_000_000 else 16_000_000)
                setVideoFrameRate(fps)
                setVideoSize(w, h)
                setAudioEncodingBitRate(192_000)
                setAudioSamplingRate(48_000)
                setAudioChannels(2)
                setOrientationHint(_hud.value.sensorOrientation)
                prepare()
            }
            pfd.close()
            recorder = mr

            session?.close()
            session = null
            val configs = listOf(OutputConfiguration(surf), OutputConfiguration(mr.surface))
            val sc = SessionConfiguration(
                SessionConfiguration.SESSION_REGULAR,
                configs,
                { r -> handler.post(r) },
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(s: CameraCaptureSession) {
                        session = s
                        _hud.value = _hud.value.copy(recording = true, recordPaused = false, recordElapsedSec = 0)
                        applyRepeatingPreview()
                        mr.start()
                        scheduleRecordTick()
                    }

                    override fun onConfigureFailed(s: CameraCaptureSession) {
                        stopRecordingInternal(discard = true)
                    }
                },
            )
            cam.createCaptureSession(sc)
        } catch (e: Exception) {
            Log.e(TAG, "startRecording failed", e)
            _hud.value = _hud.value.copy(statusToast = "video failed")
            stopRecordingInternal(discard = true)
        }
    }

    private fun scheduleRecordTick() {
        recordTimerRunnable?.let { handler.removeCallbacks(it) }
        val r = object : Runnable {
            override fun run() {
                val cur = _hud.value
                if (!cur.recording) return
                if (!cur.recordPaused) {
                    _hud.value = cur.copy(recordElapsedSec = cur.recordElapsedSec + 1)
                }
                handler.postDelayed(this, 1000L)
            }
        }
        recordTimerRunnable = r
        handler.postDelayed(r, 1000L)
    }

    private fun stopRecordingInternal(discard: Boolean) {
        recordTimerRunnable?.let { handler.removeCallbacks(it) }
        recordTimerRunnable = null
        val mr = recorder
        recorder = null
        if (mr != null) {
            try {
                mr.stop()
            } catch (_: Exception) {
            }
            try {
                mr.reset()
                mr.release()
            } catch (_: Exception) {
            }
        }
        if (discard) {
            recordUri?.let { runCatching { context.contentResolver.delete(it, null, null) } }
        } else if (recordUri != null) {
            _hud.value = _hud.value.copy(statusToast = "video saved")
        }
        recordUri = null
        recordFile = null
        val wasRecording = _hud.value.recording
        _hud.value = _hud.value.copy(recording = false, recordPaused = false, recordElapsedSec = 0)
        if (wasRecording && camera != null) {
            createPhotoSession()
        }
    }

    fun cycleFlash() {
        handler.post {
            val next = when (_hud.value.flashMode) {
                FlashMode.AUTO -> FlashMode.ON
                FlashMode.ON -> FlashMode.TORCH
                FlashMode.TORCH -> FlashMode.OFF
                FlashMode.OFF -> FlashMode.AUTO
            }
            _hud.value = _hud.value.copy(flashMode = next, statusToast = "flash · ${next.label}")
            applyRepeatingPreview()
        }
    }

    fun switchCameraOrToggleHdr() {
        handler.post {
            val ids = runCatching { manager.cameraIdList }.getOrDefault(emptyArray())
            if (ids.size > 1) {
                val idx = ids.indexOf(activeCameraId)
                activeCameraId = ids[(idx + 1) % ids.size]
                closeSessionAndCamera()
                openCameraInternal()
            } else {
                val next = !_hud.value.hdrEnabled
                _hud.value = _hud.value.copy(hdrEnabled = next, statusToast = if (next) "HDR+ 20 MP on" else "HDR+ off")
                applyRepeatingPreview()
            }
        }
    }

    fun updatePro(transform: (ProState) -> ProState) {
        handler.post {
            _hud.value = _hud.value.copy(pro = transform(_hud.value.pro))
            applyRepeatingPreview()
        }
    }

    fun toggleHdr() {
        handler.post {
            _hud.value = _hud.value.copy(hdrEnabled = !_hud.value.hdrEnabled)
            applyRepeatingPreview()
        }
    }

    fun toggleRaw() {
        handler.post {
            if (rawSize == null) return@post
            val next = !_hud.value.rawEnabled
            _hud.value = _hud.value.copy(
                rawEnabled = next,
                statusToast = if (next) "20 MP RAW16 DNG + JPEG on" else "RAW16 DNG off",
            )
            if (camera != null && !_hud.value.recording) {
                createPhotoSession()
            }
        }
    }

    fun toggleOis() {
        handler.post {
            _hud.value = _hud.value.copy(oisEnabled = !_hud.value.oisEnabled)
            applyRepeatingPreview()
        }
    }

    fun toggleVideo60() {
        handler.post {
            _hud.value = _hud.value.copy(video60fps = !_hud.value.video60fps)
        }
    }

    fun toggleGrid() {
        _hud.value = _hud.value.copy(gridEnabled = !_hud.value.gridEnabled)
    }

    fun clearToast() {
        _hud.value = _hud.value.copy(statusToast = null)
    }

    fun deletePhoto(photo: MediaPhoto) {
        handler.post {
            runCatching { context.contentResolver.delete(photo.uri, null, null) }
            refreshCameraRoll()
        }
    }

    private fun closeSessionAndCamera() {
        try {
            session?.close()
        } catch (_: Exception) {
        }
        session = null
        try {
            camera?.close()
        } catch (_: Exception) {
        }
        camera = null
        try {
            jpegReader?.close()
        } catch (_: Exception) {
        }
        jpegReader = null
        try {
            rawReader?.close()
        } catch (_: Exception) {
        }
        rawReader = null
        pendingRawImage?.close()
        pendingRawImage = null
        pendingRawResult = null
        previewSurface?.release()
        previewSurface = null
        _hud.value = _hud.value.copy(cameraReady = false)
    }

    fun release() {
        handler.post {
            stopRecordingInternal(discard = false)
            closeSessionAndCamera()
            thread.quitSafely()
        }
    }

    companion object {
        private const val TAG = "MetroCamera"
    }
}
