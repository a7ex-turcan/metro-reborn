package io.github.a7exturcan.metroclock

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

data class AlarmItem(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val label: String,
    val sound: String = "morning light · gets louder",
    val repeatDays: Set<Int> = setOf(1, 2, 3, 4, 5), // 1=Mon .. 7=Sun
    val enabled: Boolean = true,
) {
    fun timeString(): String = String.format(Locale.US, "%02d:%02d", hour, minute)

    fun repeatSummary(): String = when {
        repeatDays.isEmpty() -> "once"
        repeatDays == setOf(1, 2, 3, 4, 5) -> "weekdays"
        repeatDays == setOf(6, 7) -> "sat, sun"
        repeatDays.size == 7 -> "every day"
        else -> {
            val names = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")
            repeatDays.sorted().joinToString(", ") { names[it - 1] }
        }
    }

    fun subtitle(): String = "${repeatSummary()} · $label"

    fun nextTrigger(now: LocalDateTime = LocalDateTime.now()): LocalDateTime {
        var candidate = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
        if (!candidate.isAfter(now)) candidate = candidate.plusDays(1)
        if (repeatDays.isEmpty()) return candidate
        for (i in 0 until 8) {
            val d = candidate.plusDays(i.toLong())
            if (d.dayOfWeek.value in repeatDays) return d
        }
        return candidate
    }
}

object AlarmStore {
    private const val PREFS = "metro_clock_prefs"
    private const val KEY_ALARMS = "alarms_json"

    private fun defaults(): List<AlarmItem> = listOf(
        AlarmItem(1, 6, 30, "wake up", repeatDays = setOf(1, 2, 3, 4, 5), enabled = true),
        AlarmItem(2, 8, 0, "weekend", repeatDays = setOf(6, 7), enabled = true),
        AlarmItem(3, 15, 45, "afternoon", repeatDays = emptySet(), enabled = false),
        AlarmItem(4, 22, 30, "wind down", repeatDays = setOf(1, 2, 3, 4, 5, 6, 7), enabled = false),
    )

    fun load(context: Context): List<AlarmItem> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ALARMS, null)
            ?: return defaults()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val daysArr = o.optJSONArray("days")
                    val days = mutableSetOf<Int>()
                    if (daysArr != null) {
                        for (j in 0 until daysArr.length()) days.add(daysArr.getInt(j))
                    }
                    add(
                        AlarmItem(
                            id = o.getInt("id"),
                            hour = o.getInt("hour"),
                            minute = o.getInt("minute"),
                            label = o.optString("label", "alarm"),
                            sound = o.optString("sound", "morning light · gets louder"),
                            repeatDays = days,
                            enabled = o.optBoolean("enabled", true),
                        ),
                    )
                }
            }
        }.getOrElse { defaults() }
    }

    fun saveAndSchedule(context: Context, list: List<AlarmItem>) {
        val arr = JSONArray()
        list.forEach { a ->
            val o = JSONObject()
            o.put("id", a.id)
            o.put("hour", a.hour)
            o.put("minute", a.minute)
            o.put("label", a.label)
            o.put("sound", a.sound)
            o.put("enabled", a.enabled)
            o.put("days", JSONArray(a.repeatDays.sorted()))
            arr.put(o)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ALARMS, arr.toString())
            .apply()
        list.forEach { scheduleAlarm(context, it) }
    }

    fun scheduleAlarm(context: Context, alarm: AlarmItem) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("id", alarm.id)
            putExtra("hour", alarm.hour)
            putExtra("minute", alarm.minute)
            putExtra("label", alarm.label)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            alarm.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (!alarm.enabled) {
            am.cancel(pi)
            return
        }
        val triggerMs = alarm.nextTrigger().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val showIntent = PendingIntent.getActivity(
            context,
            alarm.id,
            Intent(context, ClockActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        runCatching {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerMs, showIntent), pi)
        }
    }

    fun nextAlarmSummary(alarms: List<AlarmItem>): String {
        val now = LocalDateTime.now()
        val enabled = alarms.filter { it.enabled }
        if (enabled.isEmpty()) return "no alarms set"
        val best = enabled.minBy { it.nextTrigger(now) }
        val next = best.nextTrigger(now)
        val dur = Duration.between(now, next)
        val totalMin = dur.toMinutes().coerceAtLeast(1)
        val h = totalMin / 60
        val m = totalMin % 60
        val dayWord = when {
            next.toLocalDate() == now.toLocalDate() -> "today"
            next.toLocalDate() == now.toLocalDate().plusDays(1) -> "tomorrow"
            else -> next.dayOfWeek.name.lowercase().take(3)
        }
        return "next: $dayWord at ${best.timeString()}, in ${h} h ${m} min"
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ring = Intent(context, AlarmRingingActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("hour", intent.getIntExtra("hour", 6))
            putExtra("minute", intent.getIntExtra("minute", 30))
            putExtra("label", intent.getStringExtra("label") ?: "wake up")
        }
        context.startActivity(ring)
    }
}
