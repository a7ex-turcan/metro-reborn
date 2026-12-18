package io.github.a7exturcan.metroreborn.data

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.roundToInt

/** What a tap on a switch came to. */
enum class ToggleResult {
    Done,

    /** Android needs a one-time permission first: do not disturb access, or changing system settings. */
    NeedsDoNotDisturb,
    NeedsSystemSettings,

    /** Opened a system panel instead of switching in place. */
    OpenedPanel,
    Unavailable,
}

/** The four switches. Each shows the phone's real state and follows changes made elsewhere. */
class Toggles(private val context: Context) {
    val torch = MutableStateFlow(false)
    val silent = MutableStateFlow(false)
    val wifi = MutableStateFlow(false)
    val rotate = MutableStateFlow(false)

    /** Where Android's own brightness slider stands, 0 to 100. */
    val brightness = MutableStateFlow(0)
    val autoBrightness = MutableStateFlow(false)

    private val handler = Handler(Looper.getMainLooper())
    private val camera = context.getSystemService(CameraManager::class.java)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val wifiManager = context.applicationContext.getSystemService(WifiManager::class.java)
    private var torchId: String? = null

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchId) torch.value = enabled
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            if (cameraId == torchId) torch.value = false
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, intent: Intent?) = read()
    }

    private val settingsObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) = read()
    }

    init {
        try {
            torchId = camera.cameraIdList.firstOrNull {
                camera.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            camera.registerTorchCallback(torchCallback, handler)
        } catch (_: Exception) {
        }
        val filter = IntentFilter().apply {
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
        }
        context.registerReceiver(receiver, filter)
        val cr = context.contentResolver
        cr.registerContentObserver(Settings.System.getUriFor(Settings.System.ACCELEROMETER_ROTATION), false, settingsObserver)
        cr.registerContentObserver(Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS), false, settingsObserver)
        cr.registerContentObserver(Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS_MODE), false, settingsObserver)
        read()
    }

    fun read() {
        silent.value = audio.ringerMode != AudioManager.RINGER_MODE_NORMAL
        wifi.value = try {
            wifiManager.isWifiEnabled
        } catch (_: Exception) {
            false
        }
        val cr = context.contentResolver
        rotate.value = Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
        brightness.value = (brightnessToLevel(Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)) * 100).roundToInt()
        autoBrightness.value = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL) ==
            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
    }

    /** Android only lets an app change rotation and brightness once it may modify system settings. */
    val canWriteSettings: Boolean get() = Settings.System.canWrite(context)

    /** Sets the brightness to a slider position, 0 to 1. Setting it by hand leaves automatic brightness. */
    fun setBrightness(level: Float): ToggleResult {
        if (!canWriteSettings) return ToggleResult.NeedsSystemSettings
        return try {
            val cr = context.contentResolver
            if (autoBrightness.value) {
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                autoBrightness.value = false
            }
            val stored = levelToBrightness(level)
            if (stored != Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, -1)) {
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, stored)
            }
            brightness.value = (level.coerceIn(0f, 1f) * 100).roundToInt()
            ToggleResult.Done
        } catch (_: Exception) {
            ToggleResult.NeedsSystemSettings
        }
    }

    fun toggleAutoBrightness(): ToggleResult {
        if (!canWriteSettings) return ToggleResult.NeedsSystemSettings
        return try {
            Settings.System.putInt(
                context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
                if (autoBrightness.value) Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL else Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC,
            )
            read()
            ToggleResult.Done
        } catch (_: Exception) {
            ToggleResult.NeedsSystemSettings
        }
    }

    val hasTorch: Boolean get() = torchId != null

    fun isOn(kind: ToggleKind): Boolean = when (kind) {
        ToggleKind.Torch -> torch.value
        ToggleKind.Silent -> silent.value
        ToggleKind.Wifi -> wifi.value
        ToggleKind.Rotate -> rotate.value
    }

    fun tap(kind: ToggleKind): ToggleResult = when (kind) {
        ToggleKind.Torch -> {
            val id = torchId
            if (id == null) ToggleResult.Unavailable else try {
                camera.setTorchMode(id, !torch.value)
                ToggleResult.Done
            } catch (_: Exception) {
                ToggleResult.Unavailable
            }
        }

        ToggleKind.Silent -> {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (!nm.isNotificationPolicyAccessGranted) ToggleResult.NeedsDoNotDisturb else try {
                audio.ringerMode = if (silent.value) AudioManager.RINGER_MODE_NORMAL else AudioManager.RINGER_MODE_SILENT
                read()
                ToggleResult.Done
            } catch (_: Exception) {
                ToggleResult.NeedsDoNotDisturb
            }
        }

        // Apps have not been allowed to switch wi-fi since Android 10: open Android's panel.
        ToggleKind.Wifi -> if (open(Settings.Panel.ACTION_WIFI) || open(Settings.ACTION_WIFI_SETTINGS)) ToggleResult.OpenedPanel else ToggleResult.Unavailable

        ToggleKind.Rotate -> if (!Settings.System.canWrite(context)) ToggleResult.NeedsSystemSettings else try {
            Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (rotate.value) 0 else 1)
            read()
            ToggleResult.Done
        } catch (_: Exception) {
            ToggleResult.NeedsSystemSettings
        }
    }

    fun open(action: String, data: Uri? = null): Boolean = try {
        context.startActivity(Intent(action).apply { if (data != null) this.data = data }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: Exception) {
        false
    }
}
