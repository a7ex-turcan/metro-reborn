package io.github.a7exturcan.metroweather

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.format.TextStyle as JTextStyle
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

private val Bg = Color(0xFF0B0B0C)
private val Surface = Color(0xFF1A1A1D)
private val Line = Color(0xFF26262A)
private val Muted = Color(0xFFA0A0A6)
private val Dim = Color(0xFF66666E)

data class CityChoice(val name: String, val lat: Double, val lon: Double)

private val PresetCities = listOf(
    CityChoice("Bucharest", 44.4268, 26.1025),
    CityChoice("London", 51.5074, -0.1278),
    CityChoice("Redmond", 47.6740, -122.1215),
    CityChoice("Zurich", 47.3769, 8.5417),
    CityChoice("Tokyo", 35.6762, 139.6503),
    CityChoice("New York", 40.7128, -74.0060),
)

data class HourlySlot(val label: String, val tempC: Int, val code: Int)
data class DailySlot(val day: String, val hiC: Int, val loC: Int, val code: Int, val precipPct: Int)

data class WeatherSnapshot(
    val city: String,
    val tempC: Double,
    val feelsLikeC: Double,
    val humidityPct: Int,
    val windKmh: Double,
    val surfacePressureHpa: Double,
    val code: Int,
    val hourly: List<HourlySlot>,
    val daily: List<DailySlot>,
    val updatedAt: Long,
)

private enum class WeatherPivot(val label: String) {
    Now("now"),
    Forecast("forecast"),
    Barometer("barometer"),
}

class WeatherActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MetroWeatherApp() }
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
private fun MetroWeatherApp() {
    val context = LocalContext.current
    val accent = rememberMetroAccent()
    val scope = rememberCoroutineScope()

    var pivot by remember { mutableStateOf(WeatherPivot.Now) }
    var city by remember { mutableStateOf(loadSavedCity(context)) }
    var weather by remember { mutableStateOf<WeatherSnapshot?>(loadCachedWeather(context)) }
    var loading by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var showCityPicker by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }

    // Live hardware sensors: STMicroelectronics ZPA2326 Barometer + TSL2772 ALS
    var pressureHpa by remember { mutableFloatStateOf(0f) }
    var pressureSamples by remember { mutableStateOf<List<Float>>(emptyList()) }
    var barometerName by remember { mutableStateOf("not detected") }
    var lux by remember { mutableFloatStateOf(-1f) }
    var alsName by remember { mutableStateOf("not detected") }

    DisposableEffect(context) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val baro = sm.getDefaultSensor(Sensor.TYPE_PRESSURE)
        val light = sm.getDefaultSensor(Sensor.TYPE_LIGHT)
        if (baro != null) barometerName = "${baro.name} (${baro.vendor})"
        if (light != null) alsName = "${light.name} (${light.vendor})"

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_PRESSURE -> {
                        val p = event.values[0]
                        if (p in 300f..1200f) {
                            pressureHpa = p
                            pressureSamples = (pressureSamples + p).takeLast(48)
                        }
                    }
                    Sensor.TYPE_LIGHT -> {
                        lux = event.values[0]
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        if (baro != null) sm.registerListener(listener, baro, SensorManager.SENSOR_DELAY_UI)
        if (light != null) sm.registerListener(listener, light, SensorManager.SENSOR_DELAY_NORMAL)
        onDispose { sm.unregisterListener(listener) }
    }

    LaunchedEffect(city, refreshTick) {
        loading = true
        statusMsg = null
        val fresh = withContext(Dispatchers.IO) { fetchOpenMeteo(city) }
        if (fresh != null) {
            weather = fresh
            saveCachedWeather(context, fresh)
        } else if (weather == null) {
            statusMsg = "offline · live ZPA2326 barometer active"
        }
        loading = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = "WEATHER · ${city.name.uppercase()}",
                    style = TextStyle(
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.6.sp,
                    ),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .background(Surface)
                            .border(1.dp, Line)
                            .clickable { showCityPicker = !showCityPicker }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        BasicText("city", style = TextStyle(color = Color.White, fontSize = 12.sp))
                    }
                    Box(
                        modifier = Modifier
                            .background(accent)
                            .clickable { refreshTick++ }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        BasicText(
                            if (loading) "..." else "sync",
                            style = TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
            }

            // Metro Pivots
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                WeatherPivot.entries.forEach { p ->
                    val active = p == pivot
                    Column(
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { pivot = p },
                    ) {
                        BasicText(
                            text = p.label,
                            maxLines = 1,
                            softWrap = false,
                            style = TextStyle(
                                color = if (active) Color.White else Dim,
                                fontSize = 32.sp,
                                fontWeight = if (active) FontWeight.Light else FontWeight.ExtraLight,
                            ),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(if (active) 44.dp else 0.dp)
                                .height(3.dp)
                                .background(accent),
                        )
                    }
                }
            }

            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Line))

            when (pivot) {
                WeatherPivot.Now -> NowPivot(
                    weather = weather,
                    pressureHpa = pressureHpa,
                    lux = lux,
                    statusMsg = statusMsg,
                    accent = accent,
                    onOpenBarometer = { pivot = WeatherPivot.Barometer },
                )
                WeatherPivot.Forecast -> ForecastPivot(weather = weather, accent = accent)
                WeatherPivot.Barometer -> BarometerPivot(
                    pressureHpa = pressureHpa,
                    samples = pressureSamples,
                    barometerName = barometerName,
                    lux = lux,
                    alsName = alsName,
                    seaLevelRef = weather?.surfacePressureHpa?.toFloat() ?: 1013.25f,
                    accent = accent,
                )
            }
        }

        if (showCityPicker) {
            CityPickerOverlay(
                accent = accent,
                onDismiss = { showCityPicker = false },
                onPick = { picked ->
                    city = picked
                    saveCity(context, picked)
                    showCityPicker = false
                },
                onUseGps = {
                    scope.launch {
                        val loc = readLastLocation(context)
                        if (loc != null) {
                            city = loc
                            saveCity(context, loc)
                        }
                        showCityPicker = false
                    }
                },
                onSearch = { query, onResult ->
                    scope.launch {
                        val found = withContext(Dispatchers.IO) { geocodeCity(query) }
                        onResult(found)
                    }
                },
            )
        }
    }
}

@Composable
private fun NowPivot(
    weather: WeatherSnapshot?,
    pressureHpa: Float,
    lux: Float,
    statusMsg: String?,
    accent: Color,
    onOpenBarometer: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        item {
            Spacer(modifier = Modifier.height(20.dp))
            if (weather != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        BasicText(
                            text = "${weather.tempC.roundToInt()}°",
                            style = TextStyle(
                                color = Color.White,
                                fontSize = 92.sp,
                                fontWeight = FontWeight.Thin,
                                lineHeight = 92.sp,
                            ),
                        )
                        BasicText(
                            text = wmoLabel(weather.code),
                            style = TextStyle(color = accent, fontSize = 22.sp, fontWeight = FontWeight.Light),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        BasicText(
                            text = "feels like ${weather.feelsLikeC.roundToInt()}°C",
                            style = TextStyle(color = Muted, fontSize = 14.sp),
                        )
                    }
                    WeatherGlyph(code = weather.code, accent = accent)
                }

                Spacer(modifier = Modifier.height(22.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatTile(
                        label = "HUMIDITY",
                        value = "${weather.humidityPct}%",
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        label = "WIND",
                        value = "${weather.windKmh.roundToInt()} km/h",
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        label = "PRESSURE",
                        value = if (pressureHpa > 0f) {
                            String.format(Locale.US, "%.1f hPa", pressureHpa)
                        } else {
                            String.format(Locale.US, "%.0f hPa", weather.surfacePressureHpa)
                        },
                        accentValue = pressureHpa > 0f,
                        accent = accent,
                        modifier = Modifier.weight(1f).clickable(onClick = onOpenBarometer),
                    )
                }
            } else {
                BasicText(
                    text = statusMsg ?: "fetching forecast...",
                    style = TextStyle(color = Muted, fontSize = 18.sp, fontWeight = FontWeight.Light),
                )
            }
        }

        // Live ZPA2326 Hardware Barometer Card right on Now screen
        item {
            Spacer(modifier = Modifier.height(16.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Surface)
                    .border(1.dp, if (pressureHpa > 0f) accent else Line)
                    .clickable(onClick = onOpenBarometer)
                    .padding(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    BasicText(
                        text = "LIVE ZPA2326 BAROMETER",
                        style = TextStyle(color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp),
                    )
                    BasicText(
                        text = if (pressureHpa > 0f) "HARDWARE SENSOR" else "WAITING",
                        style = TextStyle(color = Muted, fontSize = 10.sp, letterSpacing = 1.2.sp),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    BasicText(
                        text = if (pressureHpa > 0f) String.format(Locale.US, "%.2f hPa", pressureHpa) else "— hPa",
                        style = TextStyle(color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Light),
                    )
                    val alt = if (pressureHpa > 0f) barometricAltitudeM(pressureHpa) else 0.0
                    BasicText(
                        text = if (pressureHpa > 0f) {
                            String.format(Locale.US, "est. alt %.0f m · %s", alt, pressureTendencyLabel(pressureHpa))
                        } else {
                            "tap for sensor view"
                        },
                        style = TextStyle(color = Muted, fontSize = 12.sp),
                    )
                }
                if (lux >= 0f) {
                    Spacer(modifier = Modifier.height(6.dp))
                    BasicText(
                        text = String.format(Locale.US, "TSL2772 ambient light: %.0f lux", lux),
                        style = TextStyle(color = Dim, fontSize = 12.sp),
                    )
                }
            }
        }

        // Next 12 hours strip
        if (weather != null && weather.hourly.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(22.dp))
                BasicText(
                    text = "NEXT HOURS",
                    style = TextStyle(color = Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp),
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    weather.hourly.take(12).forEach { h ->
                        Column(
                            modifier = Modifier
                                .width(72.dp)
                                .background(Surface)
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            BasicText(h.label, style = TextStyle(color = Muted, fontSize = 12.sp))
                            Spacer(modifier = Modifier.height(8.dp))
                            BasicText(
                                "${h.tempC}°",
                                style = TextStyle(color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Light),
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            BasicText(
                                wmoShort(h.code),
                                style = TextStyle(color = accent, fontSize = 11.sp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ForecastPivot(weather: WeatherSnapshot?, accent: Color) {
    if (weather == null || weather.daily.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(20.dp)) {
            BasicText("no 7-day forecast cached yet", style = TextStyle(color = Muted, fontSize = 16.sp))
        }
        return
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        item {
            BasicText(
                text = "7-DAY OUTLOOK · ${weather.city.uppercase()}",
                style = TextStyle(color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp),
                modifier = Modifier.padding(top = 18.dp, bottom = 12.dp),
            )
        }
        items(weather.daily) { d ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Surface)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    BasicText(
                        text = d.day,
                        style = TextStyle(color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Light),
                    )
                    BasicText(
                        text = "${wmoLabel(d.code)} · ${d.precipPct}% precip",
                        style = TextStyle(color = Muted, fontSize = 12.sp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                    BasicText(
                        text = "${d.hiC}°",
                        style = TextStyle(color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Normal),
                    )
                    BasicText(
                        text = "${d.loC}°",
                        style = TextStyle(color = Dim, fontSize = 18.sp, fontWeight = FontWeight.Light),
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun BarometerPivot(
    pressureHpa: Float,
    samples: List<Float>,
    barometerName: String,
    lux: Float,
    alsName: String,
    seaLevelRef: Float,
    accent: Color,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        item {
            Spacer(modifier = Modifier.height(18.dp))
            BasicText(
                text = "REAL-TIME ATMOSPHERIC PRESSURE",
                style = TextStyle(color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp),
            )
            Spacer(modifier = Modifier.height(6.dp))
            BasicText(
                text = if (pressureHpa > 0f) String.format(Locale.US, "%.2f", pressureHpa) else "—",
                style = TextStyle(color = Color.White, fontSize = 72.sp, fontWeight = FontWeight.Thin, lineHeight = 74.sp),
            )
            BasicText(
                text = "hectopascals (hPa / mbar)",
                style = TextStyle(color = Muted, fontSize = 15.sp),
            )

            Spacer(modifier = Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val alt = if (pressureHpa > 0f) barometricAltitudeM(pressureHpa) else 0.0
                val inHg = pressureHpa * 0.02953f
                StatTile(
                    label = "EST. ALTITUDE",
                    value = if (pressureHpa > 0f) String.format(Locale.US, "%.1f m", alt) else "—",
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    label = "INCHES HG",
                    value = if (pressureHpa > 0f) String.format(Locale.US, "%.2f\"", inHg) else "—",
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    label = "TENDENCY",
                    value = if (pressureHpa > 0f) pressureTendencyLabel(pressureHpa) else "—",
                    accentValue = true,
                    accent = accent,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
            BasicText(
                text = "LIVE PRESSURE TRACE (${samples.size} SAMPLES)",
                style = TextStyle(color = Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
                    .background(Surface)
                    .border(1.dp, Line)
                    .padding(12.dp),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Horizontal reference grid lines
                    for (i in 0..3) {
                        val y = size.height * i / 3f
                        drawLine(Color(0xFF2B2B31), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    }
                    if (samples.size >= 2) {
                        val minV = (samples.minOrNull() ?: 1000f) - 0.15f
                        val maxV = (samples.maxOrNull() ?: 1020f) + 0.15f
                        val span = (maxV - minV).coerceAtLeast(0.3f)
                        val path = Path()
                        samples.forEachIndexed { idx, v ->
                            val x = size.width * idx / (samples.size - 1).coerceAtLeast(1)
                            val y = size.height * (1f - ((v - minV) / span).coerceIn(0f, 1f))
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, color = accent, style = Stroke(width = 4f))
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Surface)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BasicText(
                    text = "HARDWARE ENVIRONMENT SENSORS",
                    style = TextStyle(color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp),
                )
                BasicText(
                    text = "Barometer: $barometerName",
                    style = TextStyle(color = Color.White, fontSize = 14.sp),
                )
                BasicText(
                    text = "Ambient light: $alsName" + if (lux >= 0f) String.format(Locale.US, " (%.1f lux)", lux) else "",
                    style = TextStyle(color = Muted, fontSize = 13.sp),
                )
                BasicText(
                    text = String.format(Locale.US, "ISA sea-level ref: 1013.25 hPa · local forecast ref: %.1f hPa", seaLevelRef),
                    style = TextStyle(color = Dim, fontSize = 12.sp),
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accentValue: Boolean = false,
    accent: Color = Color.White,
) {
    Column(
        modifier = modifier
            .background(Surface)
            .padding(12.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = Muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp),
        )
        Spacer(modifier = Modifier.height(6.dp))
        BasicText(
            text = value,
            style = TextStyle(
                color = if (accentValue) accent else Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Light,
            ),
        )
    }
}

@Composable
private fun WeatherGlyph(code: Int, accent: Color) {
    Canvas(modifier = Modifier.width(86.dp).height(86.dp)) {
        val w = size.width
        val h = size.height
        val isClear = code in listOf(0, 1)
        val isRain = code in listOf(51, 53, 55, 61, 63, 65, 80, 81, 82, 95, 96, 99)
        if (isClear || code == 2) {
            drawCircle(
                color = accent,
                radius = w * 0.24f,
                center = Offset(w * 0.62f, h * 0.34f),
            )
        }
        if (!isClear) {
            drawRect(
                color = Color.White,
                topLeft = Offset(w * 0.14f, h * 0.44f),
                size = androidx.compose.ui.geometry.Size(w * 0.72f, h * 0.24f),
            )
            drawCircle(color = Color.White, radius = w * 0.18f, center = Offset(w * 0.36f, h * 0.44f))
            drawCircle(color = Color.White, radius = w * 0.14f, center = Offset(w * 0.62f, h * 0.48f))
        }
        if (isRain) {
            for (i in 0..2) {
                val x = w * (0.28f + i * 0.22f)
                drawLine(accent, Offset(x, h * 0.76f), Offset(x - 6f, h * 0.92f), strokeWidth = 4f)
            }
        }
    }
}

@Composable
private fun CityPickerOverlay(
    accent: Color,
    onDismiss: () -> Unit,
    onPick: (CityChoice) -> Unit,
    onUseGps: () -> Unit,
    onSearch: (String, (CityChoice?) -> Unit) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var searchErr by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg.copy(alpha = 0.96f))
            .padding(20.dp),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            BasicText("choose city", style = TextStyle(color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Light))
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(
                    value = query,
                    onValueChange = { query = it; searchErr = null },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier
                        .weight(1f)
                        .background(Surface)
                        .border(1.dp, accent)
                        .padding(12.dp),
                )
                Box(
                    modifier = Modifier
                        .background(accent)
                        .clickable {
                            if (query.isNotBlank()) {
                                onSearch(query.trim()) { res ->
                                    if (res != null) onPick(res) else searchErr = "not found"
                                }
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    BasicText("find", style = TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold))
                }
            }
            searchErr?.let {
                Spacer(modifier = Modifier.height(6.dp))
                BasicText(it, style = TextStyle(color = accent, fontSize = 13.sp))
            }
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accent)
                    .clickable(onClick = onUseGps)
                    .padding(12.dp),
            ) {
                BasicText("use device location", style = TextStyle(color = Color.White, fontSize = 15.sp))
            }
            Spacer(modifier = Modifier.height(16.dp))
            PresetCities.forEach { c ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Surface)
                        .clickable { onPick(c) }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                ) {
                    BasicText(c.name, style = TextStyle(color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Light))
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .border(1.dp, Line)
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            ) {
                BasicText("cancel", style = TextStyle(color = Muted, fontSize = 14.sp))
            }
        }
    }
}

private fun barometricAltitudeM(pressureHpa: Float): Double =
    44330.0 * (1.0 - (pressureHpa.toDouble() / 1013.25).pow(0.19029495))

private fun pressureTendencyLabel(hpa: Float): String = when {
    hpa >= 1022f -> "High · Fair"
    hpa >= 1009f -> "Normal · Steady"
    hpa >= 998f -> "Low · Unsettled"
    else -> "Storm · Falling"
}

private fun wmoLabel(code: Int): String = when (code) {
    0 -> "clear sky"
    1 -> "mostly clear"
    2 -> "partly cloudy"
    3 -> "overcast"
    45, 48 -> "fog"
    51, 53, 55 -> "drizzle"
    61, 63, 65 -> "rain"
    71, 73, 75, 77 -> "snow"
    80, 81, 82 -> "rain showers"
    85, 86 -> "snow showers"
    95, 96, 99 -> "thunderstorm"
    else -> "cloudy"
}

private fun wmoShort(code: Int): String = when (code) {
    0, 1 -> "clear"
    2 -> "pt cld"
    3 -> "cloud"
    45, 48 -> "fog"
    51, 53, 55, 61, 63, 65, 80, 81, 82 -> "rain"
    71, 73, 75, 77, 85, 86 -> "snow"
    95, 96, 99 -> "storm"
    else -> "cloud"
}

private fun fetchOpenMeteo(city: CityChoice): WeatherSnapshot? = runCatching {
    val u = String.format(
        Locale.US,
        "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
            "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m,surface_pressure" +
            "&hourly=temperature_2m,weather_code&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
            "&forecast_days=7&timezone=auto",
        city.lat,
        city.lon,
    )
    val conn = (URL(u).openConnection() as HttpURLConnection).apply {
        connectTimeout = 7000
        readTimeout = 7000
    }
    val body = conn.inputStream.bufferedReader().use { it.readText() }
    val root = JSONObject(body)
    val cur = root.getJSONObject("current")
    val hourlyObj = root.getJSONObject("hourly")
    val hTimes = hourlyObj.getJSONArray("time")
    val hTemps = hourlyObj.getJSONArray("temperature_2m")
    val hCodes = hourlyObj.getJSONArray("weather_code")
    val hourly = buildList {
        val limit = minOf(24, hTimes.length())
        for (i in 0 until limit) {
            val t = hTimes.getString(i)
            val hh = t.substringAfter('T', t).take(5)
            add(HourlySlot(hh, hTemps.getDouble(i).roundToInt(), hCodes.getInt(i)))
        }
    }
    val dailyObj = root.getJSONObject("daily")
    val dTimes = dailyObj.getJSONArray("time")
    val dCodes = dailyObj.getJSONArray("weather_code")
    val dHi = dailyObj.getJSONArray("temperature_2m_max")
    val dLo = dailyObj.getJSONArray("temperature_2m_min")
    val dPrec = dailyObj.optJSONArray("precipitation_probability_max")
    val daily = buildList {
        for (i in 0 until dTimes.length()) {
            val d = runCatching { LocalDate.parse(dTimes.getString(i)) }.getOrNull()
            val lbl = when {
                i == 0 -> "today"
                i == 1 -> "tomorrow"
                d != null -> d.dayOfWeek.getDisplayName(JTextStyle.FULL, Locale.getDefault()).lowercase()
                else -> dTimes.getString(i)
            }
            add(
                DailySlot(
                    day = lbl,
                    hiC = dHi.getDouble(i).roundToInt(),
                    loC = dLo.getDouble(i).roundToInt(),
                    code = dCodes.getInt(i),
                    precipPct = dPrec?.optInt(i, 0) ?: 0,
                ),
            )
        }
    }
    WeatherSnapshot(
        city = city.name,
        tempC = cur.getDouble("temperature_2m"),
        feelsLikeC = cur.getDouble("apparent_temperature"),
        humidityPct = cur.getInt("relative_humidity_2m"),
        windKmh = cur.getDouble("wind_speed_10m"),
        surfacePressureHpa = cur.optDouble("surface_pressure", 1013.25),
        code = cur.getInt("weather_code"),
        hourly = hourly,
        daily = daily,
        updatedAt = System.currentTimeMillis(),
    )
}.getOrNull()

private fun geocodeCity(query: String): CityChoice? = runCatching {
    val q = URLEncoder.encode(query, "UTF-8")
    val conn = (URL("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=1").openConnection() as HttpURLConnection).apply {
        connectTimeout = 6000
        readTimeout = 6000
    }
    val body = conn.inputStream.bufferedReader().use { it.readText() }
    val results = JSONObject(body).optJSONArray("results") ?: return@runCatching null
    if (results.length() == 0) return@runCatching null
    val r = results.getJSONObject(0)
    CityChoice(r.getString("name"), r.getDouble("latitude"), r.getDouble("longitude"))
}.getOrNull()

private fun readLastLocation(context: Context): CityChoice? {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        != PackageManager.PERMISSION_GRANTED
    ) return null
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val loc = runCatching {
        lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            ?: lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
    }.getOrNull() ?: return null
    return CityChoice("Current location", loc.latitude, loc.longitude)
}

private const val PREFS = "metro_weather_prefs"

private fun loadSavedCity(context: Context): CityChoice {
    val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val name = sp.getString("city_name", null) ?: return PresetCities.first()
    val lat = sp.getFloat("city_lat", 44.4268f).toDouble()
    val lon = sp.getFloat("city_lon", 26.1025f).toDouble()
    return CityChoice(name, lat, lon)
}

private fun saveCity(context: Context, city: CityChoice) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        .putString("city_name", city.name)
        .putFloat("city_lat", city.lat.toFloat())
        .putFloat("city_lon", city.lon.toFloat())
        .apply()
}

private fun saveCachedWeather(context: Context, snap: WeatherSnapshot) {
    val o = JSONObject().apply {
        put("city", snap.city)
        put("tempC", snap.tempC)
        put("feelsLikeC", snap.feelsLikeC)
        put("humidityPct", snap.humidityPct)
        put("windKmh", snap.windKmh)
        put("surfacePressureHpa", snap.surfacePressureHpa)
        put("code", snap.code)
        put("updatedAt", snap.updatedAt)
    }
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        .putString("last_weather", o.toString())
        .apply()
}

private fun loadCachedWeather(context: Context): WeatherSnapshot? {
    val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("last_weather", null)
        ?: return null
    return runCatching {
        val o = JSONObject(raw)
        WeatherSnapshot(
            city = o.getString("city"),
            tempC = o.getDouble("tempC"),
            feelsLikeC = o.getDouble("feelsLikeC"),
            humidityPct = o.getInt("humidityPct"),
            windKmh = o.getDouble("windKmh"),
            surfacePressureHpa = o.optDouble("surfacePressureHpa", 1013.25),
            code = o.getInt("code"),
            hourly = emptyList(),
            daily = emptyList(),
            updatedAt = o.optLong("updatedAt", 0L),
        )
    }.getOrNull()
}
