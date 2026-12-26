package io.github.a7exturcan.metroclock

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import java.util.Locale

/**
 * Full-screen blurred-wallpaper alarm ringing screen matching Clock.dc.html board 2.
 * Volume keys and Lumia 950 XL physical camera key snooze immediately!
 */
class AlarmRingingActivity : ComponentActivity() {
    private var ringtone: Ringtone? = null
    private var label: String = "wake up"
    private var hour: Int = 6
    private var minute: Int = 30

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        hour = intent.getIntExtra("hour", 6)
        minute = intent.getIntExtra("minute", 30)
        label = intent.getStringExtra("label") ?: "wake up"
        val silentPreview = intent.getBooleanExtra("silent_preview", false)

        if (!silentPreview) {
            runCatching {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ringtone = RingtoneManager.getRingtone(this, uri)?.apply { play() }
            }
        }

        val timeText = String.format(Locale.US, "%d:%02d", hour, minute)

        setContent {
            val wp = remember {
                runCatching { BitmapFactory.decodeResource(resources, R.drawable.default_wallpaper)?.asImageBitmap() }.getOrNull()
            }
            Box(Modifier.fillMaxSize().background(ClockMetro.Bg)) {
                wp?.let {
                    Image(
                        bitmap = it,
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                renderEffect = BlurEffect(48f, 48f, TileMode.Clamp)
                                scaleX = 1.12f
                                scaleY = 1.12f
                            },
                        contentScale = ContentScale.Crop,
                    )
                }
                Box(Modifier.fillMaxSize().background(Color(0x88000000)))

                Column(
                    Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(start = 24.dp, end = 24.dp, top = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Canvas(Modifier.size(18.dp)) { drawAlarmBellIcon(Color.White) }
                        ClockText("ALARM", 13f, weight = FontWeight.SemiBold, trackingSp = 1f)
                    }
                    ClockText(timeText, 118f, weight = FontWeight.ExtraLight, trackingSp = -6f)
                    ClockText(label, 26f, weight = FontWeight.Light)
                    ClockText("Lumia 950 XL · snooze ready", 15f, color = Color(0xFFE4E4E8))
                }

                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 38.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .background(ClockMetro.DefaultAccent)
                            .clickable { snoozeAndClose() },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    ) {
                        Canvas(Modifier.size(22.dp)) { drawZzzIcon(Color.White) }
                        ClockText("snooze 9 min", 18f, weight = FontWeight.SemiBold)
                    }

                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .border(2.dp, Color.White)
                            .clickable { dismissAndClose() },
                        contentAlignment = Alignment.Center,
                    ) {
                        ClockText("dismiss", 17f)
                    }

                    ClockText(
                        "volume keys snooze · camera key too",
                        13f,
                        color = Color(0xFFB5B5BA),
                        align = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_CAMERA,
            KeyEvent.KEYCODE_FOCUS,
            -> {
                snoozeAndClose()
                true
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }

    private fun snoozeAndClose() {
        stopTone()
        val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(this, AlarmReceiver::class.java).apply {
            putExtra("hour", hour)
            putExtra("minute", minute)
            putExtra("label", "$label · snoozed")
        }
        val pi = PendingIntent.getBroadcast(
            this,
            999,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        runCatching {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 9 * 60_000L, pi)
        }
        finish()
    }

    private fun dismissAndClose() {
        stopTone()
        finish()
    }

    private fun stopTone() {
        runCatching { ringtone?.stop() }
        ringtone = null
    }

    override fun onDestroy() {
        stopTone()
        super.onDestroy()
    }
}
