package io.github.a7exturcan.metroreborn.data

import io.github.a7exturcan.metroreborn.ui.settles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.MonthDay
import java.util.Locale
import kotlin.math.abs

/** The rules settled in "What Android allows" (#29 to #36). */
class AnswersTest {
    private val red = 0xFFEA4335.toInt()
    private val yellow = 0xFFFBBC05.toInt()
    private val green = 0xFF34A853.toInt()
    private val blue = 0xFF4285F4.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val clear = 0x00000000

    /** An icon of [IconMeasure] squared, filled with [parts] in the given shares. */
    private fun icon(vararg parts: Pair<Int, Float>): IntArray {
        val out = IntArray(IconMeasure * IconMeasure)
        var i = 0
        for ((colour, share) in parts) {
            val n = (out.size * share).toInt()
            for (k in 0 until n) if (i < out.size) out[i++] = colour
        }
        while (i < out.size) out[i++] = clear
        return out
    }

    @Test
    fun `a four-colour logo has no colour ahead, so the tile takes the accent`() {
        assertNull(iconColour(icon(white to 0.4f, red to 0.15f, yellow to 0.15f, green to 0.15f, blue to 0.15f)))
    }

    @Test
    fun `one colour over most of the icon wins, shades and all`() {
        val c = iconColour(icon(0xFF3FAE5A.toInt() to 0.6f, 0xFF2E8C45.toInt() to 0.3f, 0xFFFFD23F.toInt() to 0.08f))
        assertNotNull(c)
        val r = (c!! shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        assertTrue("expected a green, got ${Integer.toHexString(c)}", g > r && g > b)
    }

    @Test
    fun `white, black and grey leave nothing to take`() {
        assertNull(iconColour(icon(0xFFF2F2F2.toInt() to 0.7f, 0xFF9A9AA0.toInt() to 0.2f, 0xFF000000.toInt() to 0.1f)))
        assertNull(iconColour(icon()))
    }

    @Test
    fun `sixty percent of the coloured part is the line`() {
        assertNotNull(iconColour(icon(white to 0.5f, blue to 0.31f, red to 0.19f)))
        assertNull(iconColour(icon(white to 0.5f, blue to 0.28f, red to 0.22f)))
    }

    @Test
    fun `day and night differ only for clear skies`() {
        assertEquals(Sky.ClearDay, skyOf(0, isDay = true))
        assertEquals(Sky.ClearNight, skyOf(1, isDay = false))
        assertEquals(Sky.Cloud, skyOf(3, isDay = false))
        assertEquals(Sky.Fog, skyOf(48, isDay = true))
        assertEquals(Sky.Rain, skyOf(61, isDay = true))
        assertEquals(Sky.Rain, skyOf(81, isDay = false))
        assertEquals(Sky.Snow, skyOf(71, isDay = true))
        assertEquals(Sky.Snow, skyOf(86, isDay = true))
        assertEquals(Sky.Storm, skyOf(95, isDay = true))
    }

    @Test
    fun `temperatures use a real minus and hours follow the clock setting`() {
        assertEquals("−3°", degrees(-3))
        assertEquals("0°", degrees(0))
        assertEquals("09:00", hourLabel(9, is24 = true, minutes = true))
        assertEquals("14", hourLabel(14, is24 = true, minutes = false))
        assertEquals("12 am", hourLabel(0, is24 = false, minutes = true))
        assertEquals("2 pm", hourLabel(14, is24 = false, minutes = false))
    }

    @Test
    fun `only the hours still ahead are shown`() {
        val hours = (0 until 6).map { HourAhead(at = it * 3_600_000L, hour = it, temp = it, sky = Sky.Cloud) }
        val w = Weather(1, 2, 0, "overcast", Sky.Cloud, "", hours, emptyList(), 0)
        assertEquals(listOf(2, 3, 4, 5), w.hoursAhead(now = 3_600_000L + 1, count = 4).map { it.hour })
        assertEquals(listOf(5), w.hoursAhead(now = 4 * 3_600_000L, count = 4).map { it.hour })
    }

    @Test
    fun `birthdays are read with or without a year`() {
        assertEquals(MonthDay.of(4, 12), parseBirthday("1990-04-12"))
        assertEquals(MonthDay.of(4, 12), parseBirthday("--04-12"))
        assertEquals(MonthDay.of(4, 12), parseBirthday("19900412"))
        assertEquals(MonthDay.of(4, 12), parseBirthday("1990-04-12T00:00:00.000Z"))
        assertNull(parseBirthday("soon"))
        assertNull(parseBirthday("1990-13-40"))
        assertNull(parseBirthday(null))
    }

    @Test
    fun `a birthday shows for a week and names its day`() {
        val friday = LocalDate.of(2026, 12, 18)
        assertEquals("birthday today", birthdayWords(MonthDay.of(12, 18), friday, Locale.ENGLISH))
        assertEquals("birthday tomorrow", birthdayWords(MonthDay.of(12, 19), friday, Locale.ENGLISH))
        assertEquals("birthday thursday", birthdayWords(MonthDay.of(12, 24), friday, Locale.ENGLISH))
        assertNull(birthdayWords(MonthDay.of(12, 25), friday, Locale.ENGLISH))
        assertNull(birthdayWords(MonthDay.of(12, 17), friday, Locale.ENGLISH))
        assertNull(birthdayWords(null, friday, Locale.ENGLISH))
        // Across the new year, and 29 February in a year without one.
        assertEquals("birthday saturday", birthdayWords(MonthDay.of(1, 2), LocalDate.of(2026, 12, 29), Locale.ENGLISH))
        assertEquals(0, daysUntil(MonthDay.of(2, 29), LocalDate.of(2027, 2, 28)))
    }

    private fun person(id: Long, name: String, starred: Boolean = false) = Contact(id, "key$id", name, null, starred)

    @Test
    fun `new messages are found by contact or by name, and never counted twice`() {
        val ana = person(1, "Ana Pop")
        val both = mapOf(messageKeyForContact("key1") to 2, messageKeyForName("ana pop") to 2)
        assertEquals(2, messagesFrom(ana, both))
        assertEquals(3, messagesFrom(ana, mapOf(messageKeyForName("ANA POP") to 3)))
        assertEquals(0, messagesFrom(ana, mapOf(messageKeyForName("Dan") to 3)))
        assertEquals("1 new message", messagesWords(1))
        assertEquals("2 new messages", messagesWords(2))
        assertNull(messagesWords(0))
    }

    @Test
    fun `search offers starred people, then the ones reached most from here, and nobody else`() {
        val ana = person(1, "Ana", starred = true)
        val bo = person(2, "Bo")
        val cy = person(3, "Cy")
        val di = person(4, "Di", starred = true)
        val all = listOf(ana, bo, cy, di)
        assertEquals(emptyList<Contact>(), quickPeople(listOf(bo, cy), emptyMap(), 2))
        assertEquals(listOf(ana, di), quickPeople(all, mapOf("key3" to Reached(calls = 9)), 2))
        assertEquals(listOf(di, ana), quickPeople(all, mapOf("key4" to Reached(messages = 1)), 2))
        assertEquals(listOf(cy, bo), quickPeople(listOf(bo, cy), mapOf("key2" to Reached(calls = 1), "key3" to Reached(1, 4)), 2))
    }

    @Test
    fun `calls and messages from the launcher are counted and survive being written down`() {
        var map = emptyMap<String, Reached>()
        map = noted(map, "a", call = true)
        map = noted(map, "a", call = false)
        map = noted(map, "b", call = false)
        assertEquals(Reached(1, 1), map["a"])
        assertEquals(Reached(0, 1), map["b"])
        assertEquals(map, decodeReached(encodeReached(map)))
        assertEquals(emptyMap<String, Reached>(), decodeReached("not\tgood\n\n"))
        var many = emptyMap<String, Reached>()
        for (i in 0 until 60) many = noted(many, "k$i", call = true)
        assertEquals(40, many.size)
    }

    @Test
    fun `the brightness row follows Android's slider curve both ways`() {
        assertEquals(BrightnessMin, levelToBrightness(0f))
        assertEquals(BrightnessMax, levelToBrightness(1f))
        assertEquals(0f, brightnessToLevel(BrightnessMin), 0.001f)
        assertEquals(1f, brightnessToLevel(BrightnessMax), 0.001f)
        // Half way along the slider is far less than half the light.
        assertTrue(levelToBrightness(0.5f) in 15..30)
        var last = 0
        for (i in 0..100) {
            val stored = levelToBrightness(i / 100f)
            assertTrue("not rising at $i", stored >= last)
            last = stored
            // At the dark end the stored steps are coarser than the slider: the lowest step
            // alone covers the first 7 hundredths.
            assertTrue("round trip at $i", abs(brightnessToLevel(stored) - i / 100f) <= if (i < 25) 0.08f else 0.011f)
        }
    }

    @Test
    fun `a move finishes past its distance or on a flick, and a flick back cancels it`() {
        assertTrue(settles(moved = 130f, threshold = 120f, velocity = 0f, flick = 600f))
        assertFalse(settles(moved = 100f, threshold = 120f, velocity = 100f, flick = 600f))
        assertTrue(settles(moved = 30f, threshold = 120f, velocity = 900f, flick = 600f))
        assertFalse(settles(moved = 300f, threshold = 120f, velocity = -900f, flick = 600f))
    }
}
