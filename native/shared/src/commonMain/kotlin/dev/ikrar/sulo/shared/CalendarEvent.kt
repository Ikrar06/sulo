package dev.ikrar.sulo.shared

/** One task as a calendar event, the same in the phone's own calendar and in Google's. */
public data class CalendarEvent(
    val title: String,
    val startAt: Long,
    val endAt: Long,
    val notes: String,
    /** Empty: the task has no page on SIKOLA. */
    val link: String,
    /** Google Calendar's own "new event" page, already filled in. */
    val google: String,
)

/** What the "add to calendar" sheet shows about a task. */
public data class AddQuestion(val name: String, val due: String, val event: CalendarEvent)

private const val LENGTH = 30 * 60L
private const val MAX_NAME = 200
private const val MAX_COURSE = 120
private const val SIKOLA = "https://sikola-v2.unhas.ac.id"
private val MODULES = setOf("assign", "quiz", "workshop", "lesson", "scorm", "h5pactivity")
private val TASK_PAGE = Regex("^https://sikola-v2\\.unhas\\.ac\\.id/mod/([a-z0-9]+)/view\\.php\\?(?:[^#]*&)?id=([0-9]{1,10})(?:[&#].*)?$")

/** Rebuilt from checked parts only: a session key or anything else in the address never reaches a calendar. */
internal fun cleanTaskLink(link: String): String {
    val (module, id) = TASK_PAGE.matchEntire(link)?.destructured ?: return ""
    return if (module in MODULES) "$SIKOLA/mod/$module/view.php?id=$id" else ""
}

private fun clip(text: String, max: Int) = if (text.length > max) text.take(max - 1) + "…" else text

/** 20261114T155900Z */
private fun stamp(at: Long): String =
    kotlin.time.Instant.fromEpochSeconds(at).toString().filter { it != '-' && it != ':' }

private const val PLAIN = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_.~"

internal fun encode(text: String): String = buildString {
    text.encodeToByteArray().forEach { byte ->
        val value = byte.toInt() and 0xFF
        val char = value.toChar()
        if (value < 128 && char in PLAIN) append(char) else append('%').append(value.toString(16).uppercase().padStart(2, '0'))
    }
}

/** Ends at the deadline and starts half an hour before. Null without a deadline. */
internal fun calendarEvent(task: SuloTask): CalendarEvent? {
    val due = task.due ?: return null
    val course = clip(task.course, MAX_COURSE)
    val title = "${clip(task.name, MAX_NAME)} ($course)"
    val link = cleanTaskLink(task.link)
    val about = when {
        !task.own -> "Tugas $course di SIKOLA."
        task.course == Texts.OWN_COURSE -> "Tugas sendiri."
        else -> "Tugas $course."
    }
    val notes = if (link.isEmpty()) about else "$about\n$link"
    val google = "https://calendar.google.com/calendar/render?action=TEMPLATE&text=${encode(title)}" +
        "&dates=${stamp(due - LENGTH)}%2F${stamp(due)}&details=${encode(notes)}"
    return CalendarEvent(title, due - LENGTH, due, notes, link, google)
}
