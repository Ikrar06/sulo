package dev.ikrar.sulo.core.tasks

import dev.ikrar.sulo.core.calendar.escapeIcsText
import dev.ikrar.sulo.core.calendar.foldIcsLine
import dev.ikrar.sulo.core.net.Address
import dev.ikrar.sulo.core.net.asciiLowercase
import dev.ikrar.sulo.core.net.isPlainNumber
import dev.ikrar.sulo.core.request.Limits
import kotlin.time.Instant

/** Activities that carry a deadline and so count as tasks. Module codes, never the translated names. */
public val TASK_MODULES: Set<String> = setOf("assign", "quiz", "workshop", "lesson", "scorm", "h5pactivity")

/** A calendar event ends at the due time and starts this much earlier. */
public const val EVENT_MINUTES: Int = 30
private const val MAX_NAME = 200
private const val MAX_COURSE = 120
private const val MAX_FILE_NAME = 60

/** One task as a calendar event: no grade, no student number, and only the cleaned SIKOLA link. */
public data class TaskEvent(
    val title: String,
    val startAt: Long,
    val endAt: Long,
    val notes: String,
    val url: String?,
)

/** A task's SIKOLA link rebuilt from checked parts, so a sesskey or token never travels along; null when it is not one. */
public fun cleanTaskLink(url: String?): String? {
    val address = Address.parse(url ?: return null) ?: return null
    if (address.origin != Limits.SIKOLA_ORIGIN) return null
    val module = TASK_MODULES.firstOrNull { address.path == "/mod/$it/view.php" } ?: return null
    val id = address.parameter("id")?.takeIf { isPlainNumber(it, maxDigits = 10) } ?: return null
    return "${Limits.SIKOLA_ORIGIN}/mod/$module/view.php?id=$id"
}

private fun clip(text: String, max: Int): String = if (text.length > max) text.take(max - 1) + "…" else text

/** [details] writes the first line of the notes from the course name, in the app's own words. */
public fun taskEvent(name: String, courseName: String, dueAt: Long, url: String?, details: (String) -> String): TaskEvent {
    val course = clip(courseName, MAX_COURSE)
    val link = cleanTaskLink(url)
    return TaskEvent(
        title = "${clip(name, MAX_NAME)} ($course)",
        startAt = dueAt - EVENT_MINUTES * 60,
        endAt = dueAt,
        notes = if (link == null) details(course) else "${details(course)}\n$link",
        url = link,
    )
}

/** 20261114T155900Z. */
private fun icsTime(at: Long): String = Instant.fromEpochSeconds(at).toString().filter { it != '-' && it != ':' }

/** One event as an .ics file. The same [uid] for a task means a second import updates the first. */
public fun taskIcs(event: TaskEvent, uid: String, stamp: Long): String {
    val lines = listOfNotNull(
        "BEGIN:VCALENDAR",
        "VERSION:2.0",
        "PRODID:-//Sulo//Tugas (tidak resmi)//ID",
        "CALSCALE:GREGORIAN",
        "METHOD:PUBLISH",
        "BEGIN:VEVENT",
        "UID:$uid",
        "DTSTAMP:${icsTime(stamp)}",
        "DTSTART:${icsTime(event.startAt)}",
        "DTEND:${icsTime(event.endAt)}",
        "SUMMARY:${escapeIcsText(event.title)}",
        "DESCRIPTION:${escapeIcsText(event.notes)}",
        event.url?.let { "URL:$it" },
        "END:VEVENT",
        "END:VCALENDAR",
    )
    return lines.joinToString("") { foldIcsLine(it) + "\r\n" }
}

/** A file name from the task's name: plain letters, digits and dashes, never empty. */
public fun taskIcsName(name: String): String {
    val plain = StringBuilder()
    for (char in name) {
        when (val letter = plainLetter(char)) {
            null -> if (!plain.endsWith('-')) plain.append('-')
            else -> plain.append(letter)
        }
    }
    val slug = plain.toString().trim('-').take(MAX_FILE_NAME)
    return "${slug.ifEmpty { "tugas" }}.ics"
}

/** Null: not a letter or digit. Empty: an accent on its own, which simply disappears. */
private fun plainLetter(char: Char): String? {
    if (char in 'a'..'z' || char in '0'..'9' || char in 'A'..'Z') return char.toString().asciiLowercase()
    if (char in '\u0300'..'\u036f') return ""
    return accentedLetters[char]?.toString()
}
