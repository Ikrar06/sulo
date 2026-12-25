package dev.ikrar.sulo.core.calendar

import dev.ikrar.sulo.core.time.addDays
import dev.ikrar.sulo.core.time.daysBetween

private val IMPORTANT = setOf(
    EventCategory.KRS, EventCategory.UTS, EventCategory.UAS, EventCategory.CLASSES, EventCategory.HOLIDAY, EventCategory.GRADES,
    EventCategory.APPEAL, EventCategory.ADMINISTRATION, EventCategory.EVALUATION,
)

/** Short enough to name a date in one line ("UAS mulai 14 hari lagi"); the others go by their title. */
private val WITH_SHORT_NAME = setOf(
    EventCategory.KRS, EventCategory.UTS, EventCategory.UAS, EventCategory.KKN, EventCategory.GRADUATION, EventCategory.HOLIDAY,
)

public val AcademicEvent.hasShortName: Boolean get() = category in WITH_SHORT_NAME

/** [daysLeft] until it starts; 0 while it runs. */
public data class ImportantDate(val event: AcademicEvent, val isRunning: Boolean, val daysLeft: Int)

/** What still matters to an active student: what runs now, the one that ends first on top, then what comes. */
public fun importantDates(calendar: AcademicCalendar, today: String, level: StudyLevel = StudyLevel.S1): List<ImportantDate> =
    calendar.events
        .filter { it.isForStudents && it.category in IMPORTANT && (StudyLevel.ALL in it.levels || level in it.levels) }
        .filter { it.end == null || it.end >= today }
        .map { ImportantDate(it, it.start <= today, maxOf(0, daysBetween(today, it.start))) }
        .sortedWith(compareBy({ it.daysLeft }, { it.event.end ?: "9999" }, { it.event.id }))

public enum class EventWhen {
    /** Its last day. */
    TODAY,
    TOMORROW,

    /** Starts in [EventCountdown.days] days. */
    IN_DAYS,

    /** Runs until [EventCountdown.until]. */
    RUNNING,

    /** Runs, and nobody published an end. */
    RUNNING_OPEN,
}

public data class EventCountdown(val kind: EventWhen, val days: Int? = null, val until: String? = null)

public fun eventCountdown(event: AcademicEvent, today: String): EventCountdown = when {
    event.start == addDays(today, 1) -> EventCountdown(EventWhen.TOMORROW)
    event.start > today -> EventCountdown(EventWhen.IN_DAYS, days = daysBetween(today, event.start))
    event.end == null -> EventCountdown(EventWhen.RUNNING_OPEN)
    event.end == today -> EventCountdown(EventWhen.TODAY)
    else -> EventCountdown(EventWhen.RUNNING, until = event.end)
}

/** Whether a study evaluation names the student's intake year. */
public fun AcademicEvent.namesIntake(year: Int): Boolean = details.any { line ->
    INTAKE.findAll(line).any { it.groupValues[1] == year.toString() }
}

private val INTAKE = Regex("angkatan\\s+([0-9]+)", RegexOption.IGNORE_CASE)
