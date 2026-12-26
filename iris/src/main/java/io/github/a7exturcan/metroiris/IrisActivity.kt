package io.github.a7exturcan.metroiris

import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Bundle
import android.os.CancellationSignal
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay

enum class IrisScreen {
    SETUP,
    SCANNING,
    CONFIRM_SHEET,
}

class IrisActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        IrisMetro.syncAccent(this)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        IrisMetro.syncAccent(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val bm = getSystemService(BiometricManager::class.java)
        val bioStatus = bm?.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.BIOMETRIC_STRONG,
        ) ?: BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE

        val statusText = when (bioStatus) {
            BiometricManager.BIOMETRIC_SUCCESS -> "Siiri 850 nm NIR scanner · enrolled"
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> "Siiri 850 nm NIR scanner · ready to enrol"
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> "Siiri 850 nm NIR scanner · busy"
            else -> "Siiri 850 nm NIR scanner · Lumia 950 XL"
        }

        val initialScreen = when (intent.getStringExtra("screen")) {
            "scanning" -> IrisScreen.SCANNING
            "confirm" -> IrisScreen.CONFIRM_SHEET
            else -> IrisScreen.SETUP
        }

        setContent {
            var screen by remember { mutableStateOf(initialScreen) }
            var confirmMsg by remember { mutableStateOf("look at the red infrared light") }
            var confirmErr by remember { mutableStateOf(false) }

            fun launchSystemEnroll() {
                val enroll = Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
                    putExtra(
                        Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                        BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.BIOMETRIC_STRONG,
                    )
                }
                val ok = runCatching { startActivity(enroll); true }.getOrDefault(false)
                if (!ok) {
                    runCatching { startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
                }
            }

            fun runRealBiometricPrompt() {
                if (bioStatus != BiometricManager.BIOMETRIC_SUCCESS) {
                    confirmMsg = "enrol iris in settings first · ready"
                    confirmErr = true
                    return
                }
                confirmMsg = "scanning with Siiri 850 nm NIR…"
                confirmErr = false
                val prompt = BiometricPrompt.Builder(this)
                    .setTitle("confirm it's you")
                    .setSubtitle("Lumia 950 XL Windows Hello Iris")
                    .setNegativeButton("use PIN", mainExecutor) { _, _ ->
                        confirmMsg = "switched to PIN"
                        confirmErr = false
                    }
                    .build()
                prompt.authenticate(
                    CancellationSignal(),
                    mainExecutor,
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                            confirmMsg = "welcome back · iris recognised"
                            confirmErr = false
                        }

                        override fun onAuthenticationFailed() {
                            confirmMsg = "didn't recognise you · try again"
                            confirmErr = true
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                            confirmMsg = errString?.toString()?.lowercase() ?: "cancelled"
                            confirmErr = true
                        }
                    },
                )
            }

            when (screen) {
                IrisScreen.SETUP -> IrisSetupScreen(
                    hwStatus = statusText,
                    onStartScan = { screen = IrisScreen.SCANNING },
                    onOpenConfirm = { screen = IrisScreen.CONFIRM_SHEET },
                    onDismiss = { finish() },
                )
                IrisScreen.SCANNING -> {
                    BackHandler { screen = IrisScreen.SETUP }
                    IrisScanningScreen(
                        onSystemEnroll = { launchSystemEnroll() },
                        onDone = { screen = IrisScreen.CONFIRM_SHEET },
                    )
                }
                IrisScreen.CONFIRM_SHEET -> {
                    BackHandler { screen = IrisScreen.SETUP }
                    IrisConfirmSheetScreen(
                        message = confirmMsg,
                        isError = confirmErr,
                        onTriggerBiometric = { runRealBiometricPrompt() },
                        onCancel = { screen = IrisScreen.SETUP },
                    )
                }
            }
        }
    }
}

@Composable
private fun IrisSetupScreen(
    hwStatus: String,
    onStartScan: () -> Unit,
    onOpenConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(IrisMetro.Bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        IrisText("iris", 54f, weight = FontWeight.ExtraLight, trackingSp = -2f)
        IrisText(
            "Unlock by looking at your phone.",
            17f,
            weight = FontWeight.Light,
            color = IrisMetro.TextSoft,
            modifier = Modifier.padding(top = 6.dp),
        )
        IrisText(
            hwStatus,
            12f,
            weight = FontWeight.SemiBold,
            trackingSp = 0.6f,
            color = IrisMetro.Accent,
            modifier = Modifier.padding(top = 6.dp),
        )

        Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 30.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(120.dp)) {
                drawEyeIcon(IrisMetro.Accent, strokePx = 3.5.dp.toPx())
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            TipRow("Hold the phone 25 to 35 cm from your face.") { drawRulerIcon(it) }
            TipRow("Glasses are fine. Take sunglasses off.") { drawGlassesIcon(it) }
            TipRow("Works in the dark: the scanner uses infrared light.") { drawMoonIcon(it) }
            TipRow("Your iris stays on this phone, encrypted.") { drawLockIcon(it) }
        }

        Spacer(Modifier.weight(1f))

        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .background(IrisMetro.Accent)
                    .clickable { onStartScan() },
                contentAlignment = Alignment.Center,
            ) {
                IrisText("set up iris", 17f, weight = FontWeight.SemiBold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                IrisText(
                    "test prompt",
                    15f,
                    color = IrisMetro.TextSoft,
                    modifier = Modifier.clickable { onOpenConfirm() }.padding(6.dp),
                )
                IrisText(
                    "not now",
                    15f,
                    color = IrisMetro.TextMuted,
                    modifier = Modifier.clickable { onDismiss() }.padding(6.dp),
                )
            }
        }
    }
}

@Composable
private fun TipRow(text: String, icon: DrawScope.(Color) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .border(2.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(18.dp)) { icon(Color.White) }
        }
        IrisText(text, 15f, color = IrisMetro.Text)
    }
}

@Composable
private fun IrisScanningScreen(
    onSystemEnroll: () -> Unit,
    onDone: () -> Unit,
) {
    var progress by remember { mutableFloatStateOf(0.62f) }
    var running by remember { mutableStateOf(false) }

    LaunchedEffect(running) {
        if (running) {
            progress = 0.08f
            while (progress < 1f) {
                delay(180L)
                progress = (progress + 0.06f).coerceAtMost(1f)
            }
            running = false
        }
    }

    val pulse = rememberInfiniteTransition(label = "ir").animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "irPulse",
    )

    val pct = (progress * 100).toInt()
    val guidance = when {
        pct < 35 -> "centre your eyes"
        pct < 85 -> "a little closer"
        pct < 100 -> "almost there"
        else -> "iris ready"
    }

    Box(Modifier.fillMaxSize().background(IrisMetro.Bg)) {
        // Glowing red IR indicator dot at the top right under the 950 XL's physical IR emitter
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(start = 120.dp, top = 4.dp)
                .size(12.dp)
                .clip(CircleShape)
                .background(IrisMetro.IrRed.copy(alpha = pulse.value)),
        )

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 28.dp),
        ) {
            IrisText("IRIS · 2 OF 2", 13f, weight = FontWeight.SemiBold, trackingSp = 1f)
            IrisText(guidance, 36f, weight = FontWeight.ExtraLight, trackingSp = -1f, modifier = Modifier.padding(top = 4.dp))
            IrisText("Look at the red light at the top.", 15f, color = IrisMetro.TextMuted, modifier = Modifier.padding(top = 4.dp))

            // Horizontal infrared eye viewfinder matching Iris.dc.html board 2
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 44.dp)
                    .height(164.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(Color(0xFF28282E), Color(0xFF141418), Color(0xFF0B0B0C)),
                        ),
                    )
                    .border(2.dp, Color(0x40FFFFFF)),
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    // Dual subtle NIR eye alignment rings
                    val eyeR = h * 0.24f
                    drawCircle(Color(0x55FFFFFF), eyeR, Offset(w * 0.33f, h * 0.50f), style = Stroke(2.dp.toPx()))
                    drawCircle(IrisMetro.Accent.copy(alpha = 0.7f), eyeR * 0.46f, Offset(w * 0.33f, h * 0.50f), style = Stroke(2.dp.toPx()))
                    drawCircle(Color(0x55FFFFFF), eyeR, Offset(w * 0.67f, h * 0.50f), style = Stroke(2.dp.toPx()))
                    drawCircle(IrisMetro.Accent.copy(alpha = 0.7f), eyeR * 0.46f, Offset(w * 0.67f, h * 0.50f), style = Stroke(2.dp.toPx()))

                    // Horizontal IR scan sweep line
                    val sweepY = h * (0.18f + 0.64f * pulse.value)
                    drawLine(IrisMetro.Accent.copy(alpha = 0.55f), Offset(0f, sweepY), Offset(w, sweepY), strokeWidth = 2.dp.toPx())

                    // Crisp 22dp white corner brackets (3dp stroke)
                    val arm = 22.dp.toPx()
                    val sw = 3.dp.toPx()
                    // TL
                    drawLine(Color.White, Offset(0f, 0f), Offset(arm, 0f), sw)
                    drawLine(Color.White, Offset(0f, 0f), Offset(0f, arm), sw)
                    // TR
                    drawLine(Color.White, Offset(w, 0f), Offset(w - arm, 0f), sw)
                    drawLine(Color.White, Offset(w, 0f), Offset(w, arm), sw)
                    // BL
                    drawLine(Color.White, Offset(0f, h), Offset(arm, h), sw)
                    drawLine(Color.White, Offset(0f, h), Offset(0f, h - arm), sw)
                    // BR
                    drawLine(Color.White, Offset(w, h), Offset(w - arm, h), sw)
                    drawLine(Color.White, Offset(w, h), Offset(w, h - arm), sw)
                }
            }

            // Progress bar matching Iris.dc.html
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp)
                    .height(6.dp)
                    .background(IrisMetro.Line),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(progress)
                        .height(6.dp)
                        .background(IrisMetro.Accent),
                )
            }
            IrisText(
                "hold still · $pct%",
                13f,
                color = IrisMetro.TextMuted,
                modifier = Modifier.padding(top = 8.dp),
            )

            Row(
                Modifier.fillMaxWidth().padding(top = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(48.dp)
                        .background(IrisMetro.Accent)
                        .clickable { onSystemEnroll() },
                    contentAlignment = Alignment.Center,
                ) {
                    IrisText("system enrol", 15f, weight = FontWeight.SemiBold)
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(48.dp)
                        .border(2.dp, Color.White)
                        .clickable {
                            if (pct >= 100) onDone() else running = true
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    IrisText(if (pct >= 100) "continue" else "calibrate", 15f)
                }
            }

            Spacer(Modifier.weight(1f))

            IrisText(
                "Only your eyes are shown, in the scanner's own infrared. Nothing is saved but the iris pattern.",
                13f,
                color = IrisMetro.TextDim,
            )
        }
    }
}

@Composable
private fun IrisConfirmSheetScreen(
    message: String,
    isError: Boolean,
    onTriggerBiometric: () -> Unit,
    onCancel: () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(IrisMetro.Bg)) {
        // Dimmed app backdrop matching Iris.dc.html board 5
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IrisText("iris security", 34f, weight = FontWeight.ExtraLight, color = Color(0x80FFFFFF))
            Box(Modifier.fillMaxWidth().height(120.dp).background(Color(0x801A1A1D)))
            Box(Modifier.fillMaxWidth().height(60.dp).background(Color(0x801A1A1D)))
            Box(Modifier.fillMaxWidth().height(60.dp).background(Color(0x801A1A1D)))
        }
        Box(Modifier.fillMaxSize().background(Color(0x8C000000)))

        // Red IR lamp indicator dot
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(start = 120.dp, top = 4.dp)
                .size(10.dp)
                .clip(CircleShape)
                .background(IrisMetro.IrRed),
        )

        // Bottom Metro biometric confirmation sheet matching Iris.dc.html board 5
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(IrisMetro.Card)
                .navigationBarsPadding(),
        ) {
            Box(Modifier.fillMaxWidth().height(2.dp).background(IrisMetro.Accent))
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IrisText("WINDOWS HELLO · LUMIA 950 XL", 13f, weight = FontWeight.SemiBold, trackingSp = 1f)
                IrisText("confirm it's you", 30f, weight = FontWeight.ExtraLight, trackingSp = -0.5f)
                IrisText("to sign in", 15f, color = Color(0xFFC8C8CC))

                Row(
                    Modifier
                        .padding(top = 14.dp, bottom = 10.dp)
                        .clickable { onTriggerBiometric() },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(IrisMetro.Accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(Modifier.size(28.dp)) { drawEyeIcon(Color.White, strokePx = 2.2.dp.toPx()) }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        IrisText("look at your phone", 17f)
                        IrisText(
                            message,
                            13f,
                            color = if (isError) IrisMetro.ErrorSoft else IrisMetro.TextMuted,
                        )
                    }
                }

                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IrisText(
                        "cancel",
                        15f,
                        modifier = Modifier.clickable { onCancel() }.padding(8.dp),
                    )
                    Box(
                        Modifier
                            .height(44.dp)
                            .border(2.dp, Color.White)
                            .clickable { onTriggerBiometric() }
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        IrisText("use PIN", 15f)
                    }
                }
            }
        }
    }
}
