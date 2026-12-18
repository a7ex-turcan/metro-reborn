package io.github.a7exturcan.metroreborn.data

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** The icon is always measured at this size, so the answer is the same on every phone. */
const val IconMeasure = 48

private const val HueBins = 36

/** Neighbouring hue bins that count as one colour: 40 degrees, so two greens are one green. */
private const val HueWindow = 4

/**
 * The colour a single-colour icon's tile takes, from the app's full icon drawn at
 * [IconMeasure] × [IconMeasure]. White, black and greys are left out. If one colour covers 60%
 * or more of what is left, that colour is the answer (the average of its pixels). Otherwise, or
 * with no colour at all, the answer is null and the tile takes the accent.
 *
 * [pixels] are ARGB; the result is an opaque ARGB colour, not yet darkened for white text.
 */
fun iconColour(pixels: IntArray): Int? {
    val bins = IntArray(HueBins)
    val binOf = IntArray(pixels.size) { -1 }
    var solid = 0
    var coloured = 0
    for (i in pixels.indices) {
        val c = pixels[i]
        if ((c ushr 24) < 128) continue
        solid++
        val r = ((c shr 16) and 0xFF) / 255f
        val g = ((c shr 8) and 0xFF) / 255f
        val b = (c and 0xFF) / 255f
        val hi = max(r, max(g, b))
        val lo = min(r, min(g, b))
        val light = (hi + lo) / 2f
        val spread = hi - lo
        val saturation = if (spread == 0f) 0f else spread / (1f - abs(2f * light - 1f))
        if (saturation < 0.2f || light < 0.12f || light > 0.9f) continue
        val hue = when (hi) {
            r -> ((g - b) / spread + 6f) % 6f
            g -> (b - r) / spread + 2f
            else -> (r - g) / spread + 4f
        } * 60f
        val bin = (hue / (360f / HueBins)).toInt().coerceIn(0, HueBins - 1)
        binOf[i] = bin
        bins[bin]++
        coloured++
    }
    // A stray coloured pixel or two on a grey icon is not a colour.
    if (coloured == 0 || coloured * 50 < solid) return null

    var best = 0
    var bestCount = -1
    for (start in 0 until HueBins) {
        var n = 0
        for (k in 0 until HueWindow) n += bins[(start + k) % HueBins]
        if (n > bestCount) {
            bestCount = n
            best = start
        }
    }
    if (bestCount * 10 < coloured * 6) return null

    var r = 0L
    var g = 0L
    var b = 0L
    for (i in pixels.indices) {
        val bin = binOf[i]
        if (bin < 0 || (bin - best + HueBins) % HueBins >= HueWindow) continue
        val c = pixels[i]
        r += (c shr 16) and 0xFF
        g += (c shr 8) and 0xFF
        b += c and 0xFF
    }
    return (0xFF shl 24) or ((r / bestCount).toInt() shl 16) or ((g / bestCount).toInt() shl 8) or (b / bestCount).toInt()
}
