package dev.ikrar.sulo.core.calendar

import dev.ikrar.sulo.core.prefs.CalendarNotice
import dev.ikrar.sulo.core.time.addDays

public enum class EventStage(internal val key: String) {
    WEEK_BEFORE("h7"),

    /** Only for the KRS windows of NEOSIA. */
    THREE_DAYS_BEFORE("h3"),
    DAY_BEFORE("h1"),
    LAST_DAY_TOMORROW("h1-akhir"),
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
