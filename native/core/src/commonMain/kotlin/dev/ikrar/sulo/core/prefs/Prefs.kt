package dev.ikrar.sulo.core.prefs

import dev.ikrar.sulo.core.text.trimSpace
import dev.ikrar.sulo.core.time.DueFormat

public const val NICKNAME_MAX: Int = 24

/** The names here are the stored ones, in small letters. */
public enum class Language { ID, EN }
public enum class Theme { SYSTEM, DARK, LIGHT }
public enum class Animation { AUTO, FULL, LITE }

/** The study program's MKPK credits, once the student confirmed them; NONE when it has no MKPK. */
public enum class MkpkLoad { TWENTY, TEN, NONE }

/** Which news may notify. All of it is logged either way. */
public data class NewsSettings(
    val materials: Boolean,
    val deadlines: Boolean,
    val grades: Boolean,
    val forum: Boolean,
    val attendance: Boolean = true,
    /** The academic calendar, NEOSIA classes and SIPAKAMASE activities. */
    val campus: Boolean = true,
)

public data class QuietHours(val enabled: Boolean, val startMin: Int, val endMin: Int)
public data class MorningSummary(val enabled: Boolean, val atMin: Int)

/** Times are minutes after local midnight. */
public data class ReminderSettings(
    val enabled: Boolean,
    /** Minutes before the due time, from [REMINDER_STAGES], the longest first. The last one is the last reminder. */
    val stages: List<Int>,
    val quiet: QuietHours,
    /** The last reminder comes in quiet hours too: many deadlines are at 23.59. */
    val lastStageDuringQuiet: Boolean,
    val morning: MorningSummary,
    /** When "Tunda sampai besok pagi" comes back. */
    val snoozeMorningMin: Int,
)

public val REMINDER_STAGES: List<Int> = listOf(4320, 1440, 360, 180, 60)

/** Academic calendar events that may notify. */
public enum class CalendarNotice { KRS, UKT, UTS, UAS, PEMBATALAN, PENGUNDURAN, SANGGAH, LIBUR }

/** What the calendar page can show; its chips are the legend and the filter. */
public enum class CalendarGroup { AKADEMIK, UJIAN, ADMINISTRASI, LIBUR, WISUDA, TUGAS, KULIAH, PENERIMAAN }

/** How this device shows Sulo. Not anybody's data, so it is not kept per account. */
public data class Prefs(
    /** Null follows the device. */
    val language: Language? = null,
    val dueFormat: DueFormat = DueFormat.BOTH,
    val reminders: ReminderSettings = DEFAULT_REMINDERS,
    val news: NewsSettings = NewsSettings(materials = true, deadlines = true, grades = true, forum = true),
    val theme: Theme = Theme.SYSTEM,
    /** Empty means none. */
    val nickname: String = "",
    /** The student's own choice, never read from a student number. */
    val intakeYear: Int? = null,
    val calendarNotices: Set<CalendarNotice> = CalendarNotice.entries.toSet(),
    /** Classes would fill every weekday, and admissions matter to applicants only. */
    val calendarGroups: Set<CalendarGroup> = CalendarGroup.entries.toSet() - CalendarGroup.KULIAH - CalendarGroup.PENERIMAAN,
    /** The classes on the 2.0.0 calendar; a key of its own, since [CalendarGroup.KULIAH] was off unless asked for. */
    val calendarClasses: Boolean = true,
    /** Hides names, grades and credits on the screen. */
    val privacyMode: Boolean = false,
    val creditsTarget: Int = 144,
    /** Null until confirmed. Sulo's own estimate is never kept here. */
    val mkpkLoad: MkpkLoad? = null,
    val mkpkReminders: Boolean = true,
    /** "Perbarui NEOSIA otomatis". */
    val neosiaAutoVisit: Boolean = false,
    /** iPhone: a word the day before the app's 7-day profile ends. */
    val refreshReminder: Boolean = true,
    val gradesShown: Boolean = false,
    val animation: Animation = Animation.AUTO,
    /** Writes to SIKOLA that go with a tap here. Off until the student turns them on: lecturers can see a tick. */
    val doneToSikola: Boolean = false,
    val ownToSikolaCalendar: Boolean = false,
)

public val DEFAULT_REMINDERS: ReminderSettings = ReminderSettings(
    enabled = true,
    stages = listOf(4320, 1440, 180),
    quiet = QuietHours(enabled = true, startMin = 22 * 60, endMin = 6 * 60),
    lastStageDuringQuiet = true,
    morning = MorningSummary(enabled = false, atMin = 7 * 60),
    snoozeMorningMin = 7 * 60,
)

/** Trimmed, and cut to [NICKNAME_MAX] characters without breaking an emoji in two. */
public fun normalizeNickname(raw: String): String {
    val text = raw.trimSpace()
    var end = 0
    var count = 0
    while (end < text.length && count < NICKNAME_MAX) {
        end += if (text[end].isHighSurrogate() && text.getOrNull(end + 1)?.isLowSurrogate() == true) 2 else 1
        count += 1
    }
    return text.substring(0, end).trimSpace()
}
