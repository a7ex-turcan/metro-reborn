package io.github.a7exturcan.metrophone

import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Full-screen Metro Incoming Call & In-Call UI matching designs/Calls.dc.html boards 1 & 3.
 */
class CallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        if (intent.getBooleanExtra("demo", false)) {
            val startActive = intent.getBooleanExtra("active", false)
            val name = intent.getStringExtra("name") ?: "ana marin"
            val num = intent.getStringExtra("number") ?: "+373 69 ••• 412"
            CallBus.startDemoIncoming(name, num)
            if (startActive) CallBus.answer()
        }

        setContent {
            val call by CallBus.state.collectAsStateWithLifecycle()
            LaunchedEffect(call.phase) {
                if (call.phase == CallPhase.DISCONNECTED || call.phase == CallPhase.NONE) {
                    delay(180)
                    finish()
                }
            }
            val wp = remember {
                runCatching { BitmapFactory.decodeResource(resources, R.drawable.default_wallpaper)?.asImageBitmap() }.getOrNull()
            }
            if (call.phase == CallPhase.RINGING) {
                IncomingCallScreen(call = call, backdrop = wp, onEnd = { finish() })
            } else {
                InCallScreen(call = call, backdrop = wp)
            }
        }
    }
}

@Composable
private fun IncomingCallScreen(
    call: ActiveCallUi,
    backdrop: androidx.compose.ui.graphics.ImageBitmap?,
    onEnd: () -> Unit,
) {
    var showReplies by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(PhoneMetro.Bg)) {
        if (backdrop != null) {
            Image(
                bitmap = backdrop,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(Modifier.fillMaxSize().background(PhoneMetro.Accent))
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.0f to Color(0xA6000000),
                    0.4f to Color(0x1A000000),
                    0.6f to Color(0x1A000000),
                    1.0f to Color(0xCC000000),
                ),
            ),
        )

        Column(
            Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PhoneText("INCOMING CALL", 13f, weight = FontWeight.SemiBold, trackingSp = 1f)
            PhoneText(call.callerName, 54f, weight = FontWeight.ExtraLight, trackingSp = -2f)
            PhoneText("mobile · ${call.callerNumber}", 15f, color = Color(0xFFE4E4E8))
        }

        if (showReplies) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0xF01A1A1D))
                    .navigationBarsPadding()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PhoneText("TEXT REPLY", 12f, weight = FontWeight.SemiBold, trackingSp = 1f, color = PhoneMetro.Accent)
                listOf("On my way, call you soon.", "In a meeting, can I call you back?", "Can't talk right now.").forEach { reply ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .background(PhoneMetro.TileOff)
                            .clickable {
                                CallBus.declineOrEnd()
                                onEnd()
                            }
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                    ) {
                        PhoneText(reply, 15f)
                    }
                }
            }
        } else {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 24.dp, end = 24.dp, bottom = 40.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhoneCircleButton(72.dp, PhoneMetro.DeclineRed, onClick = { CallBus.declineOrEnd() }) { drawHangupIcon(it) }
                    PhoneText("decline", 13f)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhoneCircleButton(56.dp, null, onClick = { showReplies = true }) { drawMessageIcon(it) }
                    PhoneText("text reply", 13f)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhoneCircleButton(72.dp, PhoneMetro.AnswerGreen, onClick = { CallBus.answer() }) { drawHandsetIcon(it) }
                    PhoneText("answer", 13f)
                }
            }
        }
    }
}

@Composable
private fun InCallScreen(
    call: ActiveCallUi,
    backdrop: androidx.compose.ui.graphics.ImageBitmap?,
) {
    var elapsedSec by remember { mutableLongStateOf(0L) }
    var showDtmf by remember { mutableStateOf(false) }
    var dtmfDigits by remember { mutableStateOf("") }

    LaunchedEffect(call.phase, call.connectedAtMs) {
        while (call.phase == CallPhase.ACTIVE || call.phase == CallPhase.HOLDING) {
            val base = if (call.connectedAtMs > 0L) call.connectedAtMs else System.currentTimeMillis()
            elapsedSec = ((System.currentTimeMillis() - base) / 1000L).coerceAtLeast(0L)
            delay(1000L)
        }
    }

    val statusLine = when (call.phase) {
        CallPhase.DIALING -> "dialing…"
        CallPhase.HOLDING -> "on hold · ${String.format(Locale.US, "%02d:%02d", elapsedSec / 60, elapsedSec % 60)}"
        else -> "mobile · ${String.format(Locale.US, "%02d:%02d", elapsedSec / 60, elapsedSec % 60)}"
    }

    Box(Modifier.fillMaxSize().background(PhoneMetro.Bg)) {
        // Caller header matching Calls.dc.html board 3
        Row(
            Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 26.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Box(Modifier.size(96.dp).background(PhoneMetro.Accent), contentAlignment = Alignment.Center) {
                if (backdrop != null) {
                    Image(
                        bitmap = backdrop,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    PhoneText(call.callerName.take(1).uppercase(), 42f, weight = FontWeight.ExtraLight)
                }
            }
            Column(Modifier.padding(bottom = 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                PhoneText(call.callerName, 40f, weight = FontWeight.ExtraLight, trackingSp = -1.5f)
                PhoneText(statusLine, 15f, color = PhoneMetro.TextMuted)
            }
        }

        // Center: 3x2 Metro toggle tiles OR DTMF keypad
        if (showDtmf) {
            Column(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    PhoneText(dtmfDigits.ifEmpty { "keypad" }, 28f, weight = FontWeight.Light)
                    PhoneText(
                        "hide",
                        14f,
                        color = PhoneMetro.Accent,
                        weight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { showDtmf = false }.padding(8.dp),
                    )
                }
                listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("*", "0", "#")).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { d ->
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(58.dp)
                                    .background(PhoneMetro.Card)
                                    .clickable {
                                        dtmfDigits += d
                                        CallBus.playDtmf(d[0])
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                PhoneText(d, 26f, weight = FontWeight.Light)
                            }
                        }
                    }
                }
            }
        } else {
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 196.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CallTile("mute", call.muted, { CallBus.toggleMute() }, Modifier.weight(1f)) { drawMuteIcon(it) }
                    CallTile("speaker", call.speakerOn, { CallBus.toggleSpeaker() }, Modifier.weight(1f)) { drawSpeakerIcon(it) }
                    CallTile("keypad", showDtmf, { showDtmf = true }, Modifier.weight(1f)) { drawKeypadIcon(it) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CallTile("add call", false, {}, Modifier.weight(1f)) { drawPlusIcon(it) }
                    CallTile("hold", call.phase == CallPhase.HOLDING, { CallBus.toggleHold() }, Modifier.weight(1f)) { drawHoldIcon(it) }
                    CallTile("bluetooth", call.bluetoothOn, { CallBus.toggleBluetooth() }, Modifier.weight(1f)) { drawBluetoothIcon(it) }
                }
            }
        }

        // Bottom full-width red End Call bar matching Calls.dc.html board 3
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 32.dp)
                .height(64.dp)
                .background(PhoneMetro.DeclineRed)
                .clickable { CallBus.declineOrEnd() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        ) {
            Canvas(Modifier.size(26.dp)) { drawHangupIcon(Color.White) }
            PhoneText("end call", 17f, weight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun CallTile(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: DrawScope.(Color) -> Unit,
) {
    Column(
        modifier = modifier
            .height(96.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) PhoneMetro.Accent else PhoneMetro.TileOff)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        PhoneCircleButton(40.dp, null, onClick = onClick, icon = icon)
        PhoneText(label, 13f)
    }
}
