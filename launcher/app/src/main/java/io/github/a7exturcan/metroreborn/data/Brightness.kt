package io.github.a7exturcan.metroreborn.data

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Android stores screen brightness as a number from 1 to 255, but its own slider is not linear
 * in that number: it follows the hybrid log-gamma curve, so equal steps of the slider look like
 * equal steps of light. These are the same two conversions, so the brightness row in search
 * reads and moves like Android's slider. A level is a slider position from 0 to 1.
 */
private const val R = 0.5f
private const val A = 0.17883277f
private const val B = 0.28466892f
private const val C = 0.55991073f

const val BrightnessMin = 1
const val BrightnessMax = 255

fun brightnessToLevel(stored: Int): Float {
    val n = ((stored - BrightnessMin).toFloat() / (BrightnessMax - BrightnessMin)).coerceIn(0f, 1f) * 12f
    return (if (n <= 1f) sqrt(n) * R else A * ln(n - B) + C).coerceIn(0f, 1f)
}

fun levelToBrightness(level: Float): Int {
    val l = level.coerceIn(0f, 1f)
    val n = if (l <= R) (l / R).pow(2) else exp((l - C) / A) + B
    return (BrightnessMin + (BrightnessMax - BrightnessMin) * n / 12f).roundToInt().coerceIn(BrightnessMin, BrightnessMax)
}
