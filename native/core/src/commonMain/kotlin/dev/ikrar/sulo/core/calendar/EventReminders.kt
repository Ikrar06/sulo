package dev.ikrar.sulo.core.calendar

import dev.ikrar.sulo.core.prefs.CalendarNotice
import dev.ikrar.sulo.core.neosia.weekday
import dev.ikrar.sulo.core.time.addDays

public enum class EventStage(internal val key: String) {
    WEEK_BEFORE("h7"),

    /** Only for the KRS windows of NEOSIA. */
    THREE_DAYS_BEFORE("h3"),
    DAY_BEFORE("h1"),
    LAST_DAY_TOMORROW("h1-akhir"),

    /** Only for days off learnt of too late for the day before. */
    SAME_DAY("h0"),
}

internal data class EventReminder(val key: String, val stage: EventStage, val kind: CalendarNotice, val event: AcademicEvent, val day: String)

private val WEEK_AHEAD = setOf(CalendarNotice.KRS, CalendarNotice.UKT, CalendarNotice.UAS)

/** Their last day is itself a deadline. "UAS ends tomorrow" helps nobody. */
private val WITH_END =
    setOf(CalendarNotice.KRS, CalendarNotice.UKT, CalendarNotice.SANGGAH, CalendarNotice.PEMBATALAN, CalendarNotice.PENGUNDURAN)

public fun noticeKind(event: AcademicEvent): CalendarNotice? {
    fun names(words: String) = event.title.contains(words, ignoreCase = true)
    return when {
        !event.isForStudents -> null
        event.category == EventCategory.KRS -> CalendarNotice.KRS
        event.category == EventCategory.UTS -> CalendarNotice.UTS
        event.category == EventCategory.UAS -> CalendarNotice.UAS
        event.category == EventCategory.APPEAL -> CalendarNotice.SANGGAH
        names("pembayaran ukt") -> CalendarNotice.UKT
        names("pembatalan") || names("penggantian mata kuliah") -> CalendarNotice.PEMBATALAN
        names("pengunduran diri") -> CalendarNotice.PENGUNDURAN
        else -> null
    }
}

/** Every reminder of the kinds that are on, each with the one day it belongs to. */
internal fun eventReminders(events: List<AcademicEvent>, wanted: Set<CalendarNotice>): List<EventReminder> = events.flatMap { event ->
    val kind = noticeKind(event)?.takeIf { it in wanted } ?: return@flatMap emptyList()
    val dayBefore = addDays(event.start, -1)
    val beforeEnd = event.end?.let { addDays(it, -1) }
    val days = listOfNotNull(
        (EventStage.WEEK_BEFORE to addDays(event.start, -7)).takeIf { kind in WEEK_AHEAD },
        EventStage.DAY_BEFORE to dayBefore,
        beforeEnd?.takeIf { kind in WITH_END && it > dayBefore }?.let { EventStage.LAST_DAY_TOMORROW to it },
    )
    days.map { (stage, day) -> EventReminder("k:${event.id}:${stage.key}:$day", stage, kind, event, day) }
}

private fun isWeekend(day: String): Boolean = weekday(day).let { it == 0 || it == 6 }

/** Days off that touch are one run, called by the first. A run of nothing but weekend is left out: nobody gains a day by it. */
internal fun holidayRuns(holidays: List<Holiday>): List<AcademicEvent> = holidays.sortedBy { it.start }
    .fold(emptyList<Holiday>()) { runs, next ->
        val last = runs.lastOrNull()
        if (last != null && next.start <= addDays(last.end, 1)) runs.dropLast(1) + last.copy(end = maxOf(last.end, next.end)) else runs + next
    }
    .filterNot { run -> generateSequence(run.start) { addDays(it, 1) }.takeWhile { it <= run.end }.all(::isWeekend) }
    .map { AcademicEvent("libur:${it.start}", category = EventCategory.HOLIDAY, title = it.name, start = it.start, end = it.end, audience = Audience.EVERYONE) }

/** The one reminder each run of days off may still get. The key holds no name, so correcting that tells nobody twice. */
internal fun holidayReminders(holidays: List<Holiday>, wanted: Set<CalendarNotice>, today: String): List<EventReminder> {
    if (CalendarNotice.LIBUR !in wanted) return emptyList()
    return holidayRuns(holidays).filter { it.start >= today }.map { run ->
        val isToday = run.start == today
        EventReminder("k:${run.id}", if (isToday) EventStage.SAME_DAY else EventStage.DAY_BEFORE, CalendarNotice.LIBUR, run, if (isToday) today else addDays(run.start, -1))
    }
}
