package io.github.a7exturcan.metrocalculator

import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DecimalFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.E
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

private val Bg = Color(0xFF0B0B0C)
private val Surface = Color(0xFF1A1A1D)
private val KeyNum = Color(0xFF141417)
private val KeyOp = Color(0xFF202025)
private val Line = Color(0xFF26262A)
private val Muted = Color(0xFFA0A0A6)
private val Dim = Color(0xFF66666E)

private enum class CalcPivot(val label: String) {
    Standard("standard"),
    Scientific("scientific"),
    Converter("converter"),
}

class CalculatorActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MetroCalculatorApp() }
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
private fun MetroCalculatorApp() {
    val accent = rememberMetroAccent()
    var pivot by remember { mutableStateOf(CalcPivot.Standard) }
    var expr by remember { mutableStateOf("") }
    var display by remember { mutableStateOf("0") }
    var history by remember { mutableStateOf<List<String>>(emptyList()) }
    var degrees by remember { mutableStateOf(true) }
    var justEvaluated by remember { mutableStateOf(false) }

    fun pushToken(tok: String) {
        if (justEvaluated) {
            if (tok.firstOrNull()?.isDigit() == true || tok == "." || tok == "π" || tok == "e") {
                expr = ""
                display = "0"
            }
            justEvaluated = false
        }
        expr += tok
        display = expr
    }

    fun applyUnary(fn: String) {
        val v = evalExpression(expr.ifBlank { display }, degrees) ?: return
        val res = when (fn) {
            "sin" -> sin(if (degrees) Math.toRadians(v) else v)
            "cos" -> cos(if (degrees) Math.toRadians(v) else v)
            "tan" -> tan(if (degrees) Math.toRadians(v) else v)
            "√" -> if (v >= 0) sqrt(v) else Double.NaN
            "x²" -> v * v
            "ln" -> if (v > 0) ln(v) else Double.NaN
            "log" -> if (v > 0) log10(v) else Double.NaN
            "1/x" -> if (v != 0.0) 1.0 / v else Double.NaN
            "±" -> -v
            "%" -> v / 100.0
            else -> v
        }
        if (res.isNaN() || res.isInfinite()) {
            display = "error"
            expr = ""
        } else {
            val formatted = formatNumber(res)
            history = (listOf("$fn(${formatNumber(v)}) = $formatted") + history).take(8)
            expr = formatted
            display = formatted
            justEvaluated = true
        }
    }

    fun evaluate() {
        val raw = expr.ifBlank { display }
        val res = evalExpression(raw, degrees)
        if (res == null || res.isNaN() || res.isInfinite()) {
            display = "error"
            expr = ""
        } else {
            val formatted = formatNumber(res)
            history = (listOf("$raw = $formatted") + history).take(8)
            expr = formatted
            display = formatted
            justEvaluated = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "CALCULATOR",
                style = TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.6.sp),
            )
            if (pivot == CalcPivot.Scientific) {
                Box(
                    modifier = Modifier
                        .background(Surface)
                        .border(1.dp, accent)
                        .clickable { degrees = !degrees }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    BasicText(
                        if (degrees) "DEG" else "RAD",
                        style = TextStyle(color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            CalcPivot.entries.forEach { p ->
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
                            fontSize = 28.sp,
                            fontWeight = if (active) FontWeight.Light else FontWeight.ExtraLight,
                        ),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .width(if (active) 40.dp else 0.dp)
                            .height(3.dp)
                            .background(accent),
                    )
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Line))

        if (pivot == CalcPivot.Converter) {
            ConverterPane(accent = accent)
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
                val isWide = maxWidth > maxHeight
                Column(modifier = Modifier.fillMaxSize()) {
                    // Expression + Result display
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(if (isWide) 0.24f else if (pivot == CalcPivot.Scientific) 0.26f else 0.34f)
                            .padding(horizontal = 20.dp, vertical = if (isWide) 4.dp else 12.dp),
                        verticalArrangement = Arrangement.Bottom,
                        horizontalAlignment = Alignment.End,
                    ) {
                        if (history.isNotEmpty() && !isWide) {
                            BasicText(
                                text = history.first(),
                                style = TextStyle(color = Dim, fontSize = 15.sp, textAlign = TextAlign.End),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                        BasicText(
                            text = display,
                            style = TextStyle(
                                color = Color.White,
                                fontSize = when {
                                    isWide -> 36.sp
                                    display.length > 12 -> 40.sp
                                    else -> 58.sp
                                },
                                fontWeight = FontWeight.Thin,
                                textAlign = TextAlign.End,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    val sciRows = listOf(
                        listOf("sin", "cos", "tan", "π", "e"),
                        listOf("ln", "log", "√", "x²", "^"),
                        listOf("(", ")", "1/x", "%", "±"),
                    )
                    val mainRows = listOf(
                        listOf("C", "⌫", "%", "÷"),
                        listOf("7", "8", "9", "×"),
                        listOf("4", "5", "6", "−"),
                        listOf("1", "2", "3", "+"),
                        listOf("±", "0", ".", "="),
                    )

                    if (isWide && pivot == CalcPivot.Scientific) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.76f)
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(0.45f).fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                sciRows.forEach { row ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        row.forEach { k ->
                                            CalcKey(
                                                label = k,
                                                bg = KeyOp,
                                                fg = Color.White,
                                                fontSize = 16.sp,
                                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                            ) {
                                                when (k) {
                                                    "sin", "cos", "tan", "ln", "log", "√", "x²", "1/x", "%", "±" -> applyUnary(k)
                                                    "π" -> pushToken(formatNumber(PI))
                                                    "e" -> pushToken(formatNumber(E))
                                                    else -> pushToken(k)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            Column(
                                modifier = Modifier.weight(0.55f).fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                mainRows.forEach { row ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        row.forEach { k ->
                                            val isEq = k == "="
                                            val isOp = k in listOf("C", "⌫", "%", "÷", "×", "−", "+", "±")
                                            CalcKey(
                                                label = k,
                                                bg = when {
                                                    isEq -> accent
                                                    isOp -> KeyOp
                                                    else -> KeyNum
                                                },
                                                fg = Color.White,
                                                fontSize = 20.sp,
                                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                            ) {
                                                when (k) {
                                                    "C" -> { expr = ""; display = "0"; justEvaluated = false }
                                                    "⌫" -> {
                                                        if (expr.isNotEmpty()) {
                                                            expr = expr.dropLast(1)
                                                            display = expr.ifEmpty { "0" }
                                                        }
                                                    }
                                                    "±" -> applyUnary("±")
                                                    "%" -> applyUnary("%")
                                                    "=" -> evaluate()
                                                    "÷" -> pushToken("/")
                                                    "×" -> pushToken("*")
                                                    "−" -> pushToken("-")
                                                    else -> pushToken(k)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        if (pivot == CalcPivot.Scientific) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(0.24f)
                                    .padding(horizontal = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                sciRows.forEach { row ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        row.forEach { k ->
                                            CalcKey(
                                                label = k,
                                                bg = KeyOp,
                                                fg = Color.White,
                                                fontSize = 17.sp,
                                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                            ) {
                                                when (k) {
                                                    "sin", "cos", "tan", "ln", "log", "√", "x²", "1/x", "%", "±" -> applyUnary(k)
                                                    "π" -> pushToken(formatNumber(PI))
                                                    "e" -> pushToken(formatNumber(E))
                                                    else -> pushToken(k)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(if (pivot == CalcPivot.Scientific) 0.50f else 0.66f)
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            mainRows.forEach { row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    row.forEach { k ->
                                        val isEq = k == "="
                                        val isOp = k in listOf("C", "⌫", "%", "÷", "×", "−", "+", "±")
                                        CalcKey(
                                            label = k,
                                            bg = when {
                                                isEq -> accent
                                                isOp -> KeyOp
                                                else -> KeyNum
                                            },
                                            fg = Color.White,
                                            fontSize = if (k in listOf("C", "⌫")) 22.sp else 28.sp,
                                            modifier = Modifier.weight(1f).fillMaxHeight(),
                                        ) {
                                            when (k) {
                                                "C" -> { expr = ""; display = "0"; justEvaluated = false }
                                                "⌫" -> {
                                                    if (expr.isNotEmpty()) {
                                                        expr = expr.dropLast(1)
                                                        display = expr.ifEmpty { "0" }
                                                    }
                                                }
                                                "±" -> applyUnary("±")
                                                "%" -> applyUnary("%")
                                                "=" -> evaluate()
                                                "÷" -> pushToken("/")
                                                "×" -> pushToken("*")
                                                "−" -> pushToken("-")
                                                else -> pushToken(k)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConverterPane(accent: Color) {
    val categories = listOf("length", "mass", "temp", "data")
    var catIdx by remember { mutableIntStateOf(0) }
    var input by remember { mutableStateOf("100") }

    val value = input.toDoubleOrNull() ?: 0.0
    val conversions: List<Pair<String, String>> = when (catIdx) {
        0 -> listOf(
            "meters" to formatNumber(value),
            "kilometers" to formatNumber(value / 1000.0),
            "centimeters" to formatNumber(value * 100.0),
            "feet" to formatNumber(value * 3.28084),
            "inches" to formatNumber(value * 39.3701),
            "miles" to formatNumber(value / 1609.344),
        )
        1 -> listOf(
            "kilograms" to formatNumber(value),
            "grams" to formatNumber(value * 1000.0),
            "pounds" to formatNumber(value * 2.20462),
            "ounces" to formatNumber(value * 35.274),
        )
        2 -> listOf(
            "celsius (°C)" to formatNumber(value),
            "fahrenheit (°F)" to formatNumber(value * 9.0 / 5.0 + 32.0),
            "kelvin (K)" to formatNumber(value + 273.15),
        )
        else -> listOf(
            "megabytes (MB)" to formatNumber(value),
            "gigabytes (GB)" to formatNumber(value / 1024.0),
            "kilobytes (KB)" to formatNumber(value * 1024.0),
            "megabits (Mb)" to formatNumber(value * 8.0),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            categories.forEachIndexed { idx, name ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(if (catIdx == idx) accent else Surface)
                        .clickable { catIdx = idx }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(name, style = TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(0.48f)) {
            conversions.forEachIndexed { idx, (unit, res) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (idx == 0) Color(0xFF1F1F25) else Surface)
                        .then(if (idx == 0) Modifier.border(1.dp, accent) else Modifier)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(unit, style = TextStyle(color = Muted, fontSize = 14.sp))
                    BasicText(
                        res,
                        style = TextStyle(
                            color = if (idx == 0) accent else Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Light,
                        ),
                    )
                }
            }
        }

        // Numeric keypad for converter
        val numRows = listOf(
            listOf("7", "8", "9"),
            listOf("4", "5", "6"),
            listOf("1", "2", "3"),
            listOf("C", "0", "."),
        )
        Column(
            modifier = Modifier.fillMaxWidth().weight(0.46f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            numRows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    row.forEach { k ->
                        CalcKey(
                            label = k,
                            bg = if (k == "C") KeyOp else KeyNum,
                            fg = Color.White,
                            fontSize = 24.sp,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        ) {
                            when (k) {
                                "C" -> input = "0"
                                "." -> if ('.' !in input) input += "."
                                else -> input = if (input == "0") k else (input + k).take(12)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalcKey(
    label: String,
    bg: Color,
    fg: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = fg, fontSize = fontSize, fontWeight = FontWeight.Light),
        )
    }
}

private fun formatNumber(v: Double): String {
    if (v.isNaN() || v.isInfinite()) return "error"
    if (abs(v) < 1e-12) return "0"
    if (abs(v) >= 1e12 || (abs(v) < 1e-6 && v != 0.0)) {
        return String.format(Locale.US, "%.6e", v)
    }
    val df = DecimalFormat("0.##########")
    return df.format(v)
}

private class ExprParser(private val s: String) {
    private var pos = 0

    private fun peek(): Char? = if (pos < s.length) s[pos] else null

    fun parseExpr(): Double {
        var x = parseTerm()
        while (true) {
            when (peek()) {
                '+' -> { pos++; x += parseTerm() }
                '-' -> { pos++; x -= parseTerm() }
                else -> return x
            }
        }
    }

    private fun parseTerm(): Double {
        var x = parsePower()
        while (true) {
            when (peek()) {
                '*' -> { pos++; x *= parsePower() }
                '/' -> { pos++; x /= parsePower() }
                else -> return x
            }
        }
    }

    private fun parsePower(): Double {
        val base = parseFactor()
        return if (peek() == '^') {
            pos++
            base.pow(parsePower())
        } else {
            base
        }
    }

    private fun parseFactor(): Double {
        when (peek()) {
            '+' -> { pos++; return parseFactor() }
            '-' -> { pos++; return -parseFactor() }
            '(' -> {
                pos++
                val x = parseExpr()
                if (peek() == ')') pos++
                return x
            }
        }
        val start = pos
        while (pos < s.length && (s[pos].isDigit() || s[pos] == '.' || s[pos] == 'E' || s[pos] == 'e')) {
            if ((s[pos] == 'E' || s[pos] == 'e') && pos + 1 < s.length && (s[pos + 1] == '+' || s[pos + 1] == '-')) {
                pos += 2
            } else {
                pos++
            }
        }
        if (pos == start) throw IllegalArgumentException("Unexpected char")
        return s.substring(start, pos).toDouble()
    }
}

/** Clean recursive-descent expression parser supporting +, -, *, /, ^, parentheses, and unary minus. */
private fun evalExpression(raw: String, @Suppress("UNUSED_PARAMETER") degrees: Boolean): Double? {
    val s = raw.replace(" ", "").replace("×", "*").replace("÷", "/").replace("−", "-")
    if (s.isEmpty()) return 0.0
    return runCatching { ExprParser(s).parseExpr() }.getOrNull()
}
