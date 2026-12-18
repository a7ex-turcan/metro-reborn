package io.github.a7exturcan.metroreborn.data

/** What the sky is doing, in the seven kinds the weather tile has a colour and a glyph for. */
enum class Sky { ClearDay, ClearNight, Cloud, Rain, Snow, Fog, Storm }

/** WMO weather code to sky. Day and night differ only for clear skies. */
fun skyOf(code: Int, isDay: Boolean): Sky = when (code) {
    0, 1 -> if (isDay) Sky.ClearDay else Sky.ClearNight
    2, 3 -> Sky.Cloud
    45, 48 -> Sky.Fog
    in 51..67, in 80..82 -> Sky.Rain
    in 71..77, 85, 86 -> Sky.Snow
    95, 96, 99 -> Sky.Storm
    else -> Sky.Cloud
}

/** WMO weather codes, in the words the tile uses. */
fun conditionName(code: Int): String = when (code) {
    0 -> "clear"
    1 -> "mostly clear"
    2 -> "partly cloudy"
    3 -> "overcast"
    45, 48 -> "fog"
    51, 53, 55 -> "drizzle"
    56, 57 -> "freezing drizzle"
    61 -> "light rain"
    63 -> "rain"
    65 -> "heavy rain"
    66, 67 -> "freezing rain"
    71 -> "light snow"
    73 -> "snow"
    75 -> "heavy snow"
    77 -> "snow grains"
    80, 81 -> "showers"
    82 -> "heavy showers"
    85, 86 -> "snow showers"
    95 -> "thunderstorm"
    96, 99 -> "thunderstorm, hail"
    else -> "weather"
}

/** One hour of the forecast. [hour] is the hour of the day where the forecast is for. */
data class HourAhead(val at: Long, val hour: Int, val temp: Int, val sky: Sky)

/** One day of the forecast. [weekday] runs from 1, Monday, to 7, Sunday. */
data class DayAhead(val weekday: Int, val high: Int, val low: Int, val sky: Sky)

data class Weather(
    val temp: Int,
    val high: Int,
    val low: Int,
    val condition: String,
    val sky: Sky,
    /** The city typed in settings, as the weather service names it. Empty when the position came from the phone. */
    val place: String,
    val hours: List<HourAhead>,
    /** From tomorrow on. */
    val days: List<DayAhead>,
    val fetchedAt: Long,
) {
    /** The next [count] hours that are still ahead at [now], soonest first. */
    fun hoursAhead(now: Long, count: Int): List<HourAhead> = hours.filter { it.at > now }.take(count)
}

/** "−3°": a real minus sign, never a hyphen. */
fun degrees(t: Int): String = "${t.toString().replace('-', '−')}°"

/** An hour of the day as the forecast shows it: "09" or "9 am", with ":00" on the tile's 24-hour list. */
fun hourLabel(hour: Int, is24: Boolean, minutes: Boolean): String = when {
    is24 -> hour.toString().padStart(2, '0') + if (minutes) ":00" else ""
    else -> "${if (hour % 12 == 0) 12 else hour % 12} ${if (hour < 12) "am" else "pm"}"
}
