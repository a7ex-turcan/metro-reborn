package io.github.a7exturcan.metrosetup

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val Bg = Color(0xFF0B0B0C)
private val Card = Color(0xFF1A1A1D)
private val TileOff = Color(0xFF26262A)
private val TextSoft = Color(0xFFC8C8CC)
private val Muted = Color(0xFFB5B5BA)
private val Subtle = Color(0xFF8E8E95)

private data class AccentOption(val hex: String, val color: Color)

private val AccentOptions = listOf(
    AccentOption("#E3007D", Color(0xFFE3007D)),
    AccentOption("#1F4FE0", Color(0xFF1F4FE0)),
    AccentOption("#6A2BD9", Color(0xFF6A2BD9)),
    AccentOption("#0A7A4F", Color(0xFF0A7A4F)),
)

class SetupActivity : ComponentActivity() {
    private var initialStep by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        initialStep = intent?.getIntExtra("step", 0)?.coerceIn(0, 5) ?: 0
        setContent {
            MetroSetupFlow(
                initialStep = initialStep,
                onFinish = {
                    val home = Intent(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_HOME)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { startActivity(home) }
                    finish()
                },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        initialStep = intent.getIntExtra("step", 0).coerceIn(0, 5)
    }
}

private fun readAccentHex(context: Context): String {
    return runCatching {
        Settings.Secure.getString(context.contentResolver, "metro_accent_color")
    }.getOrNull()?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() } ?: "#E3007D"
}

private fun writeAccentHex(context: Context, hex: String) {
    val norm = hex.trim().uppercase(Locale.US)
    val seed = norm.removePrefix("#")
    runCatching {
        Settings.Secure.putString(context.contentResolver, "metro_accent_color", norm)
        val json = """{"_applied_timestamp":${System.currentTimeMillis()},"android.theme.customization.theme_style":"TONAL_SPOT","android.theme.customization.color_source":"preset","android.theme.customization.system_palette":"$seed","android.theme.customization.accent_color":"$seed"}"""
        Settings.Secure.putString(context.contentResolver, "theme_customization_overlay_packages", json)
    }
}

@Composable
private fun MetroSetupFlow(initialStep: Int, onFinish: () -> Unit) {
    val context = LocalContext.current
    var step by remember(initialStep) { mutableIntStateOf(initialStep) }
    var selectedLang by remember { mutableIntStateOf(0) }
    var accentHex by remember { mutableStateOf(readAccentHex(context)) }
    val accent = remember(accentHex) {
        runCatching { Color(android.graphics.Color.parseColor(accentHex)) }.getOrDefault(Color(0xFFE3007D))
    }
    var pinDigits by remember { mutableStateOf("") }

    BackHandler(enabled = step > 0) { step = (step - 1).coerceAtLeast(0) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 24.dp, vertical = 28.dp),
    ) {
        when (step) {
            0 -> LanguageStep(
                selected = selectedLang,
                accent = accent,
                onSelect = { selectedLang = it },
                onEmergency = {
                    runCatching { context.startActivity(Intent("com.android.phone.EmergencyDialer.DIAL")) }
                },
                onNext = { step = 1 },
            )
            1 -> WifiStep(
                accent = accent,
                onOpenWifi = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
                },
                onNext = { step = 2 },
            )
            2 -> ColourStep(
                accentHex = accentHex,
                accent = accent,
                onPick = { hex ->
                    accentHex = hex
                    writeAccentHex(context, hex)
                },
                onNext = { step = 3 },
            )
            3 -> PinStep(
                pin = pinDigits,
                accent = accent,
                onDigit = { d ->
                    if (pinDigits.length < 6) {
                        pinDigits += d
                        if (pinDigits.length == 6) step = 4
                    }
                },
                onBackspace = {
                    if (pinDigits.isNotEmpty()) pinDigits = pinDigits.dropLast(1)
                },
                onSkip = { step = 4 },
            )
            4 -> IrisStep(
                accent = accent,
                onSetupIris = {
                    val i = context.packageManager.getLaunchIntentForPackage("io.github.a7exturcan.metroiris")
                    if (i != null) context.startActivity(i)
                    step = 5
                },
                onLater = { step = 5 },
            )
            else -> DoneStep(accent = accent, onStart = onFinish)
        }
    }
}

@Composable
private fun LanguageStep(
    selected: Int,
    accent: Color,
    onSelect: (Int) -> Unit,
    onEmergency: () -> Unit,
    onNext: () -> Unit,
) {
    val langs = listOf(
        "English" to "United Kingdom",
        "Română" to "Moldova",
        "Русский" to "Молдова",
    )
    Column(modifier = Modifier.fillMaxSize()) {
        BasicText(
            "hello",
            style = TextStyle(color = Color.White, fontSize = 60.sp, fontWeight = FontWeight.ExtraLight, letterSpacing = (-2.5).sp),
        )
        BasicText(
            "salut · привет",
            style = TextStyle(color = Muted, fontSize = 26.sp, fontWeight = FontWeight.ExtraLight),
        )
        Spacer(Modifier.height(26.dp))
        BasicText(
            "Choose your language. You can add more later; the keyboard switches between them.",
            style = TextStyle(color = TextSoft, fontSize = 15.sp, lineHeight = 21.sp),
        )
        Spacer(Modifier.height(14.dp))
        langs.forEachIndexed { idx, (name, region) ->
            val on = idx == selected
            Box(Modifier.fillMaxWidth().height(1.dp).background(TileOff))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(idx) }
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .border(2.dp, if (on) accent else Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (on) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(accent))
                    }
                }
                Column {
                    BasicText(name, style = TextStyle(color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Light))
                    BasicText(region, style = TextStyle(color = Subtle, fontSize = 13.sp))
                }
            }
        }
        Spacer(Modifier.weight(1f))
        BottomActionRow(leftLabel = "emergency call", onLeft = onEmergency, rightLabel = "next", accent = accent, onRight = onNext)
    }
}

@Composable
private fun WifiStep(accent: Color, onOpenWifi: () -> Unit, onNext: () -> Unit) {
    val context = LocalContext.current
    val wifiConnected = remember {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        cm?.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }
    Column(modifier = Modifier.fillMaxSize()) {
        StepHeader("STEP 1 OF 4", "connect")
        Spacer(Modifier.height(14.dp))
        BasicText(
            "For the time, updates and the weather tile.",
            style = TextStyle(color = TextSoft, fontSize = 15.sp),
        )
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(TileOff))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenWifi)
                .padding(vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            WifiGlyph(if (wifiConnected) accent else Color.White, Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f)) {
                BasicText(
                    if (wifiConnected) "wi-fi connected" else "choose a wi-fi network",
                    style = TextStyle(
                        color = if (wifiConnected) accent else Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Light,
                    ),
                )
                BasicText(
                    if (wifiConnected) "connected · tap to switch network" else "tap to open network list",
                    style = TextStyle(color = Subtle, fontSize = 13.sp),
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(TileOff))
        Spacer(Modifier.weight(1f))
        BottomActionRow(leftLabel = "skip, use mobile data", onLeft = onNext, rightLabel = "next", accent = accent, onRight = onNext)
    }
}

@Composable
private fun ColourStep(accentHex: String, accent: Color, onPick: (String) -> Unit, onNext: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        StepHeader("STEP 2 OF 4", "pick a colour")
        Spacer(Modifier.height(14.dp))
        BasicText(
            "It runs through the whole phone: Start, toasts, the control centre, the lock screen and the keyboard.",
            style = TextStyle(color = TextSoft, fontSize = 15.sp, lineHeight = 21.sp),
        )
        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AccentOptions.forEach { opt ->
                val selected = opt.hex.equals(accentHex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(1f)
                        .then(if (selected) Modifier.border(3.dp, Color.White).padding(5.dp) else Modifier)
                        .background(opt.color)
                        .clickable { onPick(opt.hex) },
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        BasicText("preview", style = TextStyle(color = Subtle, fontSize = 13.sp))
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PreviewTile(accent, "3", Modifier.weight(1f))
            PreviewTile(TileOff, "", Modifier.weight(1f))
            PreviewTile(accent, "12", Modifier.weight(1f))
            PreviewTile(TileOff, "", Modifier.weight(1f))
        }
        Spacer(Modifier.weight(1f))
        BottomActionRow(leftLabel = "", onLeft = {}, rightLabel = "next", accent = accent, onRight = onNext)
    }
}

@Composable
private fun PreviewTile(bg: Color, badge: String, modifier: Modifier) {
    Box(
        modifier = modifier
            .height(64.dp)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(20.dp).border(2.dp, Color.White))
        if (badge.isNotEmpty()) {
            BasicText(
                badge,
                style = TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 4.dp),
            )
        }
    }
}

@Composable
private fun PinStep(
    pin: String,
    accent: Color,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onSkip: () -> Unit,
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("skip", "0", "‹"),
    )
    Column(modifier = Modifier.fillMaxSize()) {
        StepHeader("STEP 3 OF 4", "set a PIN")
        Spacer(Modifier.height(14.dp))
        BasicText(
            "Six digits. Iris comes next, and the PIN is its backup.",
            style = TextStyle(color = TextSoft, fontSize = 15.sp),
        )
        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(6) { i ->
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .then(
                            if (i < pin.length) Modifier.background(Color.White)
                            else Modifier.border(2.dp, Color.White),
                        ),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    row.forEach { key ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(60.dp)
                                .background(if (key == "skip" || key == "‹") Color.Transparent else Card)
                                .clickable {
                                    when (key) {
                                        "skip" -> onSkip()
                                        "‹" -> onBackspace()
                                        else -> onDigit(key)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                text = key,
                                style = TextStyle(
                                    color = if (key == "skip") Muted else Color.White,
                                    fontSize = if (key == "skip") 15.sp else 26.sp,
                                    fontWeight = FontWeight.Light,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IrisStep(accent: Color, onSetupIris: () -> Unit, onLater: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        StepHeader("STEP 4 OF 4", "unlock with your eyes")
        Spacer(Modifier.height(14.dp))
        BasicText(
            "Look at the phone to unlock it, even in the dark. It takes about a minute.",
            style = TextStyle(color = TextSoft, fontSize = 15.sp, lineHeight = 21.sp),
        )
        Spacer(Modifier.height(28.dp))
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            EyeHeroGlyph(accent, Modifier.size(120.dp))
        }
        Spacer(Modifier.height(24.dp))
        BasicText(
            "Your iris stays on this phone, encrypted. You can add it later in settings.",
            style = TextStyle(color = Subtle, fontSize = 13.sp, lineHeight = 19.sp),
        )
        Spacer(Modifier.weight(1f))
        BottomActionRow(leftLabel = "later", onLeft = onLater, rightLabel = "set up iris", accent = accent, onRight = onSetupIris)
    }
}

@Composable
private fun DoneStep(accent: Color, onStart: () -> Unit) {
    val checks = listOf("language", "wi-fi", "colour", "PIN", "iris")
    Column(modifier = Modifier.fillMaxSize()) {
        Spacer(Modifier.height(100.dp))
        BasicText(
            "all set",
            style = TextStyle(color = Color.White, fontSize = 60.sp, fontWeight = FontWeight.ExtraLight, letterSpacing = (-2.5).sp),
        )
        Spacer(Modifier.height(14.dp))
        BasicText(
            "Next, Start shows you around: which tiles come alive, and the three swipes.",
            style = TextStyle(color = TextSoft, fontSize = 17.sp, fontWeight = FontWeight.Light, lineHeight = 24.sp),
        )
        Spacer(Modifier.height(40.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).background(TileOff)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth().background(accent))
        }
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            checks.forEach { label ->
                BasicText("✓ $label", style = TextStyle(color = Muted, fontSize = 13.sp))
            }
        }
        Spacer(Modifier.weight(1f))
        BottomActionRow(leftLabel = "", onLeft = {}, rightLabel = "go to Start", accent = accent, onRight = onStart)
    }
}

@Composable
private fun StepHeader(kicker: String, title: String) {
    BasicText(
        kicker,
        style = TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp),
    )
    Spacer(Modifier.height(4.dp))
    BasicText(
        title,
        style = TextStyle(color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.ExtraLight, letterSpacing = (-1.5).sp, lineHeight = 48.sp),
    )
}

@Composable
private fun BottomActionRow(
    leftLabel: String,
    onLeft: () -> Unit,
    rightLabel: String,
    accent: Color,
    onRight: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leftLabel.isNotEmpty()) {
            BasicText(
                leftLabel,
                style = TextStyle(color = Muted, fontSize = 15.sp),
                modifier = Modifier.clickable(onClick = onLeft).padding(vertical = 12.dp),
            )
        } else {
            Spacer(Modifier.size(1.dp))
        }
        Box(
            modifier = Modifier
                .height(48.dp)
                .background(accent)
                .clickable(onClick = onRight)
                .padding(horizontal = 28.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(rightLabel, style = TextStyle(color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold))
        }
    }
}

@Composable
private fun WifiGlyph(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val st = Stroke(w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawArc(color, -135f, 90f, false, Offset(w * 0.08f, h * 0.26f), Size(w * 0.84f, h * 0.84f), style = st)
        drawArc(color, -135f, 90f, false, Offset(w * 0.22f, h * 0.42f), Size(w * 0.56f, h * 0.56f), style = st)
        drawCircle(color, w * 0.06f, Offset(w * 0.5f, h * 0.78f))
    }
}

@Composable
private fun EyeHeroGlyph(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val st = Stroke(w * 0.035f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val p = Path().apply {
            moveTo(w * 0.08f, h * 0.50f)
            cubicTo(w * 0.24f, h * 0.20f, w * 0.76f, h * 0.20f, w * 0.92f, h * 0.50f)
            cubicTo(w * 0.76f, h * 0.80f, w * 0.24f, h * 0.80f, w * 0.08f, h * 0.50f)
            close()
        }
        drawPath(p, color, style = st)
        drawCircle(color, w * 0.14f, Offset(w * 0.50f, h * 0.50f), style = st)
    }
}
