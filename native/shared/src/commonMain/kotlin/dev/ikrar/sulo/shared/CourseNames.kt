package dev.ikrar.sulo.shared

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** The longest nickname, as in 1.2.0. */
internal const val NICKNAME_MAX: Int = 60

private val SPACES = Regex("\\s+")
private val SMALL_WORDS = setOf("dan", "di", "ke", "dari", "untuk", "atau", "pada", "dengan", "yang", "dalam", "terhadap", "bagi", "serta")
private const val DAY_MINUTES = 24 * 60
private const val WEEK_MINUTES = 7 * DAY_MINUTES

/** The eight colours in 1.2.0's order, so a course keeps its hue after the update. */
private val AUTOMATIC = listOf(
    CourseColor.RED, CourseColor.ORANGE, CourseColor.YELLOW, CourseColor.GREEN,
    CourseColor.TEAL, CourseColor.BLUE, CourseColor.PURPLE, CourseColor.PINK,
)

internal fun cleanNickname(raw: String): String = raw.replace(SPACES, " ").trim().take(NICKNAME_MAX).trim()

/** "Mekanika Fluida" is MF, "Statistika" is ST. */
internal fun initialsOf(name: String): String {
    val words = name.trim().split(SPACES).filter { it.isNotEmpty() && it.lowercase() !in SMALL_WORDS }
    return when (words.size) {
        0 -> ""
        1 -> words[0].take(2)
        else -> "${words[0].first()}${words[1].first()}"
    }.uppercase()
}

internal fun List<Course>.byName(): List<Course> = sortedWith(compareBy({ it.shownName.lowercase() }, { it.id }))

/** Courses in the order of their names take the colours in turn, so two that share one are never neighbours. */
internal fun colorsOf(courses: List<Course>): Map<String, CourseColor> =
    courses.byName().mapIndexed { i, course -> course.id to (course.color ?: AUTOMATIC[i % AUTOMATIC.size]) }.toMap()

/** "Senin 13.00, Ruang 105": the class that comes next, or the one going on now. */
internal fun scheduleLine(slots: List<ClassSlot>, now: Long, zone: TimeZone): String {
    val t = Instant.fromEpochSeconds(now).toLocalDateTime(zone)
    val minute = t.date.dayOfWeek.ordinal * DAY_MINUTES + t.hour * 60 + t.minute
    val next = slots.minByOrNull {
        val untilEnd = (it.day * DAY_MINUTES + it.end - minute).mod(WEEK_MINUTES)
        if (untilEnd == 0) WEEK_MINUTES else untilEnd
    } ?: return ""
    val time = "${weekday(next.day)} ${two(next.start / 60)}.${two(next.start % 60)}"
    return if (next.room.isEmpty()) time else "$time, ${next.room}"
}

private fun two(n: Int) = n.toString().padStart(2, '0')
