package io.github.a7exturcan.metroreborn.data

import java.time.LocalDate
import java.time.MonthDay
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.max

private val datedBirthday = Regex("^(?:\\d{4}|-)-(\\d{2})-(\\d{2})")
private val plainBirthday = Regex("^\\d{4}(\\d{2})(\\d{2})$")

/** A birthday as contacts apps store it: "1990-04-12", "--04-12" with no year, "19900412", or any of them with a time after. */
fun parseBirthday(text: String?): MonthDay? {
    val t = text?.trim() ?: return null
    val m = datedBirthday.find(t) ?: plainBirthday.find(t) ?: return null
    return try {
        MonthDay.of(m.groupValues[1].toInt(), m.groupValues[2].toInt())
    } catch (_: Exception) {
        null
    }
}

/** Days from [today] until [birthday] next comes round: 0 on the day itself. */
fun daysUntil(birthday: MonthDay, today: LocalDate): Int {
    // atYear moves 29 February to the 28th in a year without one.
    var next = birthday.atYear(today.year)
    if (next.isBefore(today)) next = birthday.atYear(today.year + 1)
    return ChronoUnit.DAYS.between(today, next).toInt()
}

/**
 * The person tile's line for a birthday within a week: "birthday today", "birthday tomorrow",
 * "birthday friday". Seven days out would name today's weekday, so the week stops at six.
 */
fun birthdayWords(birthday: MonthDay?, today: LocalDate, locale: Locale): String? {
    val days = daysUntil(birthday ?: return null, today)
    return when {
        days == 0 -> "birthday today"
        days == 1 -> "birthday tomorrow"
        days <= 6 -> "birthday " + today.plusDays(days.toLong()).dayOfWeek.getDisplayName(TextStyle.FULL, locale).lowercase(locale)
        else -> null
    }
}

/** How chat notifications are filed in [LiveBus.messages]: by contact when the app says which one, and by name. */
fun messageKeyForContact(lookupKey: String): String = "key:$lookupKey"

fun messageKeyForName(name: String): String = "name:" + fold(name.trim())

/** New messages from this person across the chat apps showing notifications right now. */
fun messagesFrom(contact: Contact, messages: Map<String, Int>): Int =
    max(messages[messageKeyForContact(contact.lookupKey)] ?: 0, messages[messageKeyForName(contact.name)] ?: 0)

/** "2 new messages", or null for none. Only ever a count: the launcher does not read what they say. */
fun messagesWords(count: Int): String? = when {
    count <= 0 -> null
    count == 1 -> "1 new message"
    count > 99 -> "99+ new messages"
    else -> "$count new messages"
}

/**
 * The people search offers before anything is typed: starred people first, then whoever is
 * called or messaged most from the launcher. Nobody is added just to fill the rows.
 * [contacts] is in name order, which settles ties.
 */
fun quickPeople(contacts: List<Contact>, reached: Map<String, Reached>, count: Int): List<Contact> {
    fun total(c: Contact) = reached[c.lookupKey]?.total ?: 0
    val starred = contacts.filter { it.starred }.sortedByDescending { total(it) }
    val often = contacts.filter { !it.starred && total(it) > 0 }.sortedByDescending { total(it) }
    return (starred + often).take(count)
}
