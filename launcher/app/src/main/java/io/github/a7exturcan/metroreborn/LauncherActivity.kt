package io.github.a7exturcan.metroreborn

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.database.ContentObserver
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.a7exturcan.metroreborn.data.Keys
import io.github.a7exturcan.metroreborn.ui.LauncherRoot
import io.github.a7exturcan.metroreborn.ui.LauncherUi
import io.github.a7exturcan.metroreborn.ui.Place
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

class LauncherActivity : ComponentActivity() {
    private val app get() = application as LauncherApp
    private var ui: LauncherUi? = null
    private var afterRequest: (() -> Unit)? = null

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        app.feeds.refresh()
        afterRequest?.invoke()
        afterRequest = null
    }

    private val homeRole = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

    private val wallpaperPicker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) saveWallpaper(uri)
    }

    private val animationObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = readMotion()
    }

    private val accessibilityListener = AccessibilityManager.AccessibilityStateChangeListener { readAssistiveTech() }
    private val touchExplorationListener = AccessibilityManager.TouchExplorationStateChangeListener { readAssistiveTech() }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // Phones stay portrait; tablets and unfolded foldables rotate.
        requestedOrientation = if (resources.configuration.smallestScreenWidthDp < 600) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        contentResolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, animationObserver)
        val am = getSystemService(AccessibilityManager::class.java)
        am.addAccessibilityStateChangeListener(accessibilityListener)
        am.addTouchExplorationStateChangeListener(touchExplorationListener)

        setContent {
            val scope = rememberCoroutineScope()
            val state = remember { LauncherUi(app, this, scope).also { ui = it } }
            LaunchedEffect(Unit) {
                readMotion()
                readAssistiveTech()
            }
            // The stage hides the status bar, like a photo viewer, and shows its own small clock.
            LaunchedEffect(Unit) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                snapshotFlow { state.nav.place == Place.Stage }.collect { onStage ->
                    if (onStage) controller.hide(WindowInsetsCompat.Type.statusBars()) else controller.show(WindowInsetsCompat.Type.statusBars())
                }
            }
            LauncherRoot(state)
        }
    }

    override fun onResume() {
        super.onResume()
        app.feeds.refresh()
        app.toggles.read()
        readMotion()
        readAssistiveTech()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Pressing home while already home: back to Start, and to the top of it.
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) ui?.goHome()
    }

    override fun onDestroy() {
        contentResolver.unregisterContentObserver(animationObserver)
        val am = getSystemService(AccessibilityManager::class.java)
        am.removeAccessibilityStateChangeListener(accessibilityListener)
        am.removeTouchExplorationStateChangeListener(touchExplorationListener)
        super.onDestroy()
    }

    /** Android's "remove animations" setting. */
    private fun readMotion() {
        val scale = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        ui?.nav?.reduceMotion = scale == 0f
    }

    /** TalkBack (touch exploration) or Switch Access running. */
    private fun readAssistiveTech() {
        val am = getSystemService(AccessibilityManager::class.java)
        val switchAccess = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.id.contains("switchaccess", ignoreCase = true) }
        ui?.assistiveTech = am.isTouchExplorationEnabled || switchAccess
    }

    fun request(perms: Array<String>, then: (() -> Unit)? = null) {
        afterRequest = then
        permissions.launch(perms)
    }

    /** Android's own "default home app" prompt. */
    fun requestHomeRole() {
        val rm = getSystemService(RoleManager::class.java)
        if (rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
            try {
                homeRole.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME))
                return
            } catch (_: Exception) {
            }
            try {
                startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
            } catch (_: Exception) {
            }
        }
    }

    fun pickWallpaper() {
        wallpaperPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    /** Keeps a copy of the chosen picture, so it stays available without holding a permission. */
    private fun saveWallpaper(uri: Uri) {
        app.scope.launch(Dispatchers.IO) {
            try {
                val target = File(filesDir, "wallpaper-${System.currentTimeMillis()}")
                contentResolver.openInputStream(uri)?.use { input -> target.outputStream().use { input.copyTo(it) } }
                filesDir.listFiles { f -> f.name.startsWith("wallpaper-") && f != target }?.forEach { it.delete() }
                app.store.edit { it[Keys.WallpaperUri] = Uri.fromFile(target).toString() }
            } catch (_: Exception) {
            }
        }
    }
}
