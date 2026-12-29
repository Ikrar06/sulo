package dev.ikrar.sulo.core.reminders

import dev.ikrar.sulo.core.calendar.AcademicEvent
import dev.ikrar.sulo.core.calendar.DayRange
import dev.ikrar.sulo.core.calendar.Holiday
import dev.ikrar.sulo.core.model.ChangeLogEntry
import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.model.TaskLocalState
import dev.ikrar.sulo.core.neosia.ClassTime
import dev.ikrar.sulo.core.prefs.Prefs
import dev.ikrar.sulo.core.time.DayWindow
import dev.ikrar.sulo.core.time.inWindow
import dev.ikrar.sulo.core.time.localDateKey
import dev.ikrar.sulo.core.time.windowEnd
import dev.ikrar.sulo.core.time.zonedToUnix

/** The session as the reminders see it. */
public data class SessionView(val state: SessionState, val expiredAt: Long?, /** The last good sync. */ val dataAt: Long?)

/** What the academic calendar and NEOSIA add. Empty where a source is off. */
public data class CampusDates(
    val events: List<AcademicEvent> = emptyList(),
    val krsWindows: List<KrsWindow> = emptyList(),
    val nudges: List<NudgePeriod> = emptyList(),
    val classes: List<ClassTime> = emptyList(),
    val holidays: List<DayRange> = emptyList(),
    /** National days off and those of Sulo's public data, with or without NEOSIA. */
    val daysOff: List<Holiday> = emptyList(),
)

public data class NudgePeriod(val id: String, val nudge: Nudge, val start: String, val end: String)

/** When the cycle before this one ran. */
internal data class LastCycle(
    /** Null for an account's first cycle: the student is looking at the list, so what already passed stays silent. */
    val at: Long?,
    /** Notifications up to here were handed to the system by the last plan, so they were shown. */
    val coveredUntil: Long? = null,
)

internal class PlanInput(
    val now: Long,
    val timeZone: String,
    val tasks: List<Task>,
    val taskState: Map<String, TaskLocalState>,
    val activeCourseIds: Set<Long>,
    val prefs: Prefs,
    /** Keys of what was already told, with the time. */
    val sent: Map<String, Long>,
    val session: SessionView,
    val news: List<ChangeLogEntry> = emptyList(),
    val dates: CampusDates = CampusDates(),
    /** Null for an account from before 1.2.0, once. */
    val lastCycle: LastCycle? = null,
    /** Other sources whose session ended. */
    val relogin: List<Source> = emptyList(),
) {
    val reminders = prefs.reminders
    private val quiet = DayWindow(reminders.quiet.startMin, reminders.quiet.endMin)
    val today: String = localDateKey(now, timeZone)

    fun isQuiet(at: Long): Boolean = reminders.quiet.enabled && inWindow(at, quiet, timeZone)

    /** [at], or the end of the quiet hours it falls in. */
    fun afterQuiet(at: Long): Long = if (reminders.quiet.enabled) windowEnd(at, quiet, timeZone) else at

    /** The student's morning time on [day]. */
    fun morningTime(day: String): Long = zonedToUnix(day, reminders.snoozeMorningMin, timeZone)
    fun morningOf(day: String): Long = afterQuiet(morningTime(day))
}

/** What one part of the plan says now, what it is done with, and when it wants to be asked again. */
internal data class Part(val send: List<Notice> = emptyList(), val done: List<String> = emptyList(), val wakes: List<Long> = emptyList()) {
    operator fun plus(other: Part) = Part(send + other.send, done + other.done, wakes + other.wakes)
}

internal fun List<Part>.together(): Part = fold(Part()) { all, part -> all + part }
