package io.github.a7exturcan.metroreborn.data

import android.Manifest
import android.app.NotificationManager
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.util.Log
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.util.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.text.util.LocalePreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.MonthDay
import java.time.ZoneOffset
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

enum class PhotoAccess { None, Some, All }

data class Perms(
    val notifications: Boolean = false,
    val calendar: Boolean = false,
    val contacts: Boolean = false,
    val photos: PhotoAccess = PhotoAccess.None,
    val location: Boolean = false,
    val calls: Boolean = false,
    val doNotDisturb: Boolean = false,
    val systemSettings: Boolean = false,
)

fun readPerms(context: Context): Perms {
    fun has(p: String) = context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    val photos = when {
        Build.VERSION.SDK_INT >= 33 && has(Manifest.permission.READ_MEDIA_IMAGES) -> PhotoAccess.All
        Build.VERSION.SDK_INT >= 34 && has(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> PhotoAccess.Some
        Build.VERSION.SDK_INT < 33 && has(Manifest.permission.READ_EXTERNAL_STORAGE) -> PhotoAccess.All
        else -> PhotoAccess.None
    }
    return Perms(
        notifications = LiveBus.hasListenerAccess(context),
        calendar = has(Manifest.permission.READ_CALENDAR),
        contacts = has(Manifest.permission.READ_CONTACTS),
        photos = photos,
        location = has(Manifest.permission.ACCESS_COARSE_LOCATION),
        calls = has(Manifest.permission.CALL_PHONE),
        doNotDisturb = context.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted,
        systemSettings = Settings.System.canWrite(context),
    )
}

fun photoPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

data class Event(
    val id: Long,
    val title: String,
    val begin: Long,
    val end: Long,
    val allDay: Boolean,
    val place: String,
    /** A video call link found in the event, for "join". */
    val joinUrl: String?,
)

data class CalendarState(val next: Event? = null, val loaded: Boolean = false)

data class Photo(val uri: Uri, val takenAt: Long, val folder: String)

data class Contact(
    val id: Long,
    val lookupKey: String,
    val name: String,
    val photoUri: String?,
    val starred: Boolean,
)

private val joinPattern = Regex("https://[\\w.-]*(meet\\.google\\.com|zoom\\.us|teams\\.microsoft\\.com|teams\\.live\\.com|webex\\.com|whereby\\.com|meet\\.jit\\.si)/[^\\s<>\"]+")

/** Everything the tiles read from the phone. Each feed is empty until its permission is granted. */
class Feeds(private val context: Context, private val scope: CoroutineScope, private val store: Store) {
    val perms = MutableStateFlow(readPerms(context))
    val calendar = MutableStateFlow(CalendarState())
    val photos = MutableStateFlow<List<Photo>>(emptyList())
    val photoCount = MutableStateFlow(0)
    val contacts = MutableStateFlow<List<Contact>>(emptyList())
    val allContacts = MutableStateFlow<List<Contact>>(emptyList())

    /** Birthdays from the contacts app, by contact lookup key. */
    val birthdays = MutableStateFlow<Map<String, MonthDay>>(emptyMap())
    val weather = MutableStateFlow<Weather?>(null)

    private val handler = Handler(Looper.getMainLooper())
    private var observing = Perms()
    private val calendarObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) = loadCalendar()
    }
    private val photosObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) = loadPhotos()
    }
    private val contactsObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) = loadContacts()
    }

    /** Called on resume and after every permission answer. */
    fun refresh() {
        val p = readPerms(context)
        perms.value = p
        val cr = context.contentResolver
        if (p.calendar && !observing.calendar) cr.registerContentObserver(CalendarContract.CONTENT_URI, true, calendarObserver)
        if (p.photos != PhotoAccess.None && observing.photos == PhotoAccess.None) {
            cr.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, photosObserver)
        }
        if (p.contacts && !observing.contacts) cr.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, contactsObserver)
        observing = p
        loadCalendar()
        loadPhotos()
        loadContacts()
        loadWeather(force = false)
    }

    fun loadCalendar() {
        if (!perms.value.calendar) {
            calendar.value = CalendarState(loaded = true)
            return
        }
        scope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
                ContentUris.appendId(it, now)
                ContentUris.appendId(it, now + 7L * 24 * 3600 * 1000)
            }.build()
            val cols = arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.EVENT_LOCATION,
                CalendarContract.Instances.DESCRIPTION,
            )
            var best: Event? = null
            try {
                context.contentResolver.query(
                    uri, cols,
                    "${CalendarContract.Instances.VISIBLE} = 1 AND ${CalendarContract.Instances.SELF_ATTENDEE_STATUS} != ${CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED}",
                    null, "${CalendarContract.Instances.BEGIN} ASC",
                )?.use { c ->
                    while (c.moveToNext()) {
                        val allDay = c.getInt(4) != 0
                        val end = c.getLong(3)
                        // An all-day event never counts as "next up": it has no time to count down to.
                        if (allDay || end <= now) continue
                        val place = c.getString(5)?.trim().orEmpty()
                        val text = place + " " + (c.getString(6) ?: "")
                        best = Event(
                            id = c.getLong(0),
                            title = c.getString(1)?.trim().orEmpty().ifEmpty { "busy" },
                            begin = c.getLong(2),
                            end = end,
                            allDay = false,
                            place = if (place.startsWith("http")) "" else place.lineSequence().firstOrNull().orEmpty().substringBefore(','),
                            joinUrl = joinPattern.find(text)?.value,
                        )
                        break
                    }
                }
            } catch (_: Exception) {
            }
            calendar.value = CalendarState(best, loaded = true)
        }
    }

    fun loadPhotos() {
        if (perms.value.photos == PhotoAccess.None) {
            photos.value = emptyList()
            photoCount.value = 0
            return
        }
        scope.launch(Dispatchers.IO) {
            val out = ArrayList<Photo>()
            var total = 0
            try {
                context.contentResolver.query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    arrayOf(
                        MediaStore.Images.Media._ID,
                        MediaStore.Images.Media.DATE_TAKEN,
                        MediaStore.Images.Media.DATE_ADDED,
                        MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
                    ),
                    null, null, "${MediaStore.Images.Media.DATE_ADDED} DESC",
                )?.use { c ->
                    total = c.count
                    while (c.moveToNext() && out.size < 24) {
                        val taken = c.getLong(1).takeIf { it > 0 } ?: (c.getLong(2) * 1000)
                        out.add(
                            Photo(
                                ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(0)),
                                taken,
                                c.getString(3)?.lowercase(Locale.getDefault()) ?: "photos",
                            ),
                        )
                    }
                }
            } catch (_: Exception) {
            }
            photos.value = out
            photoCount.value = total
        }
    }

    fun loadContacts() {
        if (!perms.value.contacts) {
            contacts.value = emptyList()
            allContacts.value = emptyList()
            birthdays.value = emptyMap()
            return
        }
        scope.launch(Dispatchers.IO) {
            val all = ArrayList<Contact>()
            try {
                context.contentResolver.query(
                    ContactsContract.Contacts.CONTENT_URI,
                    arrayOf(
                        ContactsContract.Contacts._ID,
                        ContactsContract.Contacts.LOOKUP_KEY,
                        ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                        ContactsContract.Contacts.PHOTO_URI,
                        ContactsContract.Contacts.STARRED,
                    ),
                    "${ContactsContract.Contacts.HAS_PHONE_NUMBER} = 1", null,
                    "${ContactsContract.Contacts.STARRED} DESC, ${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC",
                )?.use { c ->
                    while (c.moveToNext() && all.size < 2000) {
                        val name = c.getString(2)?.trim().orEmpty()
                        if (name.isEmpty()) continue
                        all.add(Contact(c.getLong(0), c.getString(1) ?: continue, name, c.getString(3), c.getInt(4) != 0))
                    }
                }
            } catch (_: Exception) {
            }
            allContacts.value = all
            // Favourites first; if there are fewer than four, people with a photo fill the rest.
            val starred = all.filter { it.starred }
            val rest = all.filter { !it.starred && it.photoUri != null } + all.filter { !it.starred && it.photoUri == null }
            contacts.value = (starred + rest).take(4)

            val born = HashMap<String, MonthDay>()
            try {
                context.contentResolver.query(
                    ContactsContract.Data.CONTENT_URI,
                    arrayOf(ContactsContract.Data.LOOKUP_KEY, ContactsContract.CommonDataKinds.Event.START_DATE),
                    "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.CommonDataKinds.Event.TYPE} = ${ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY}",
                    arrayOf(ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE), null,
                )?.use { c ->
                    while (c.moveToNext()) {
                        val day = parseBirthday(c.getString(1)) ?: continue
                        born[c.getString(0) ?: continue] = day
                    }
                }
            } catch (_: Exception) {
            }
            birthdays.value = born
        }
    }

    fun phoneNumber(contactId: Long): String? = try {
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?", arrayOf(contactId.toString()),
            "${ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY} DESC, ${ContactsContract.CommonDataKinds.Phone.IS_PRIMARY} DESC",
        )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    } catch (_: Exception) {
        null
    }

    suspend fun thumbnail(uri: Uri, px: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        try {
            val bmp: Bitmap? = if (uri.authority == MediaStore.AUTHORITY) {
                context.contentResolver.loadThumbnail(uri, Size(px, px), null)
            } else {
                decodeSampled(uri, px)
            }
            bmp?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    /** Decodes an image no larger than it needs to be to cover [px] on its short side. */
    fun decodeSampled(uri: Uri, px: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= px) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    } catch (_: Exception) {
        null
    }

    private var weatherBusy = false
    private var weatherRetries = 0

    /** Open-Meteo, no key. Location is rounded to about a kilometre before it leaves the phone. */
    fun loadWeather(force: Boolean) {
        val have = weather.value
        if (weatherBusy || (!force && have != null && System.currentTimeMillis() - have.fetchedAt < 30 * 60 * 1000)) return
        val city = store.prefs.value?.city.orEmpty()
        if (!perms.value.location && city.isBlank()) {
            weather.value = null
            return
        }
        weatherBusy = true
        scope.launch(Dispatchers.IO) {
            try {
                var lat: Double? = null
                var lon: Double? = null
                var place = ""
                if (city.isNotBlank()) {
                    val g = getJson("https://geocoding-api.open-meteo.com/v1/search?count=1&name=" + URLEncoder.encode(city, "UTF-8"))
                    val r = g?.optJSONArray("results")?.optJSONObject(0)
                    if (r != null) {
                        lat = r.getDouble("latitude")
                        lon = r.getDouble("longitude")
                        place = r.optString("name").lowercase(Locale.getDefault())
                    }
                }
                if (lat == null && perms.value.location) {
                    val lm = context.getSystemService(LocationManager::class.java)
                    val loc = try {
                        lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
                            ?: currentLocation(lm)
                    } catch (_: SecurityException) {
                        null
                    }
                    if (loc != null) {
                        lat = (loc.latitude * 100).roundToInt() / 100.0
                        lon = (loc.longitude * 100).roundToInt() / 100.0
                    }
                }
                if (lat != null && lon != null) {
                    val unit = if (LocalePreferences.getTemperatureUnit() == LocalePreferences.TemperatureUnit.FAHRENHEIT) "fahrenheit" else "celsius"
                    // Now, the hours ahead and five more days, in the place's own time.
                    val j = getJson(
                        "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                            "&current=temperature_2m,weather_code,is_day" +
                            "&hourly=temperature_2m,weather_code,is_day&forecast_hours=14" +
                            "&daily=weather_code,temperature_2m_max,temperature_2m_min&forecast_days=6" +
                            "&timezone=auto&temperature_unit=$unit",
                    )
                    val parsed = j?.let { readWeather(it, place) }
                    if (parsed != null) weather.value = parsed
                }
                if (lat == null) {
                    Log.i("metro-reborn", "weather: no position yet")
                    // A phone that has only just started may not know where it is yet: look again
                    // shortly, a few times, rather than leave the tile empty until it is tapped.
                    if (weatherRetries < 3) {
                        val wait = 15_000L * ++weatherRetries
                        scope.launch {
                            delay(wait)
                            loadWeather(force = true)
                        }
                    }
                } else {
                    weatherRetries = 0
                }
            } catch (e: Exception) {
                Log.w("metro-reborn", "weather: ${e.javaClass.simpleName}")
            } finally {
                weatherBusy = false
            }
        }
    }

    /** Asks for one fix when the phone has no recent position to hand. */
    private suspend fun currentLocation(lm: LocationManager): Location? {
        if (context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
        // With approximate access the fused provider only uses cell towers and wi-fi. Where that
        // finds nothing (no Google location, an emulator), ask the satellite provider, which
        // still hands back an approximate position.
        val providers = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .filter {
                try {
                    lm.isProviderEnabled(it)
                } catch (_: Exception) {
                    false
                }
            }
        for (provider in providers) {
            val found = withTimeoutOrNull(10_000) {
                suspendCancellableCoroutine { cont ->
                    val signal = CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    try {
                        lm.getCurrentLocation(provider, signal, context.mainExecutor) { loc -> if (cont.isActive) cont.resume(loc) }
                    } catch (_: SecurityException) {
                        // Location was taken away between the check above and this call.
                        if (cont.isActive) cont.resume(null)
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
            if (found != null) return found
        }
        return null
    }

    private fun readWeather(j: JSONObject, place: String): Weather? {
        val cur = j.optJSONObject("current") ?: return null
        val daily = j.optJSONObject("daily") ?: return null
        val highs = daily.getJSONArray("temperature_2m_max")
        val lows = daily.getJSONArray("temperature_2m_min")
        val zone = ZoneOffset.ofTotalSeconds(j.optInt("utc_offset_seconds"))

        val hours = ArrayList<HourAhead>()
        val hourly = j.optJSONObject("hourly")
        val times = hourly?.optJSONArray("time")
        val temps = hourly?.optJSONArray("temperature_2m")
        val codes = hourly?.optJSONArray("weather_code")
        val light = hourly?.optJSONArray("is_day")
        if (times != null && temps != null && codes != null) {
            for (i in 0 until minOf(times.length(), temps.length(), codes.length())) {
                if (temps.isNull(i)) continue
                val at = LocalDateTime.parse(times.getString(i))
                hours.add(
                    HourAhead(
                        at = at.toEpochSecond(zone) * 1000,
                        hour = at.hour,
                        temp = temps.getDouble(i).roundToInt(),
                        sky = skyOf(codes.optInt(i), light?.optInt(i, 1) != 0),
                    ),
                )
            }
        }

        val days = ArrayList<DayAhead>()
        val dates = daily.optJSONArray("time")
        val dayCodes = daily.optJSONArray("weather_code")
        if (dates != null && dayCodes != null) {
            // The first day is today, which the tile already shows as high and low.
            for (i in 1 until minOf(dates.length(), highs.length(), lows.length(), dayCodes.length())) {
                if (highs.isNull(i) || lows.isNull(i)) continue
                days.add(
                    DayAhead(
                        weekday = LocalDate.parse(dates.getString(i)).dayOfWeek.value,
                        high = highs.getDouble(i).roundToInt(),
                        low = lows.getDouble(i).roundToInt(),
                        sky = skyOf(dayCodes.optInt(i), true),
                    ),
                )
            }
        }

        val code = cur.optInt("weather_code")
        return Weather(
            temp = cur.getDouble("temperature_2m").roundToInt(),
            high = highs.getDouble(0).roundToInt(),
            low = lows.getDouble(0).roundToInt(),
            condition = conditionName(code),
            sky = skyOf(code, cur.optInt("is_day", 1) != 0),
            place = place,
            hours = hours,
            days = days.take(5),
            fetchedAt = System.currentTimeMillis(),
        )
    }

    private fun getJson(url: String): JSONObject? {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        return try {
            if (c.responseCode == 200) JSONObject(c.inputStream.bufferedReader().use { it.readText() }) else null
        } finally {
            c.disconnect()
        }
    }
}

/** "today", "tomorrow", or the weekday, for an event's start. */
fun dayWord(time: Long, now: Long = System.currentTimeMillis()): String {
    val a = Calendar.getInstance().apply { timeInMillis = now }
    val b = Calendar.getInstance().apply { timeInMillis = time }
    val days = ((startOfDay(b) - startOfDay(a)) / (24L * 3600 * 1000)).toInt()
    return when (days) {
        0 -> "today"
        1 -> "tomorrow"
        else -> b.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.LONG, Locale.getDefault())?.lowercase(Locale.getDefault()) ?: ""
    }
}

fun startOfDay(c: Calendar): Long = (c.clone() as Calendar).apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

fun durationWords(ms: Long): String {
    val min = (ms / 60000).toInt()
    return when {
        min < 60 -> "$min min"
        min % 60 == 0 -> "${min / 60} h"
        else -> "${min / 60} h ${min % 60} min"
    }
}
