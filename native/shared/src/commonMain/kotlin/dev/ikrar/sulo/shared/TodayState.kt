package dev.ikrar.sulo.shared

/** What leads the page. The first that fits wins, in the order [heroOf] asks. */
public enum class HeroKind { RUNNING, SOON, LATER, DONE, FREE, HOLIDAY, NO_TIMETABLE, KRS }

public data class Hero(
    val kind: HeroKind,
    val chip: String,
    val title: String,
    val line: String,
    /** How far the running class is, 0 to 1. Null: no bar. */
    val progress: Float? = null,
    val from: String = "",
    val left: String = "",
)

/** The class that is on, for the iPhone's Lock Screen. [start] and [end] in unix seconds. */
public data class ClassNow(
    /** The class and the day. */
    val key: String,
    val title: String,
    val initials: String,
    val room: String,
    /** "14.40" */
    val until: String,
    val start: Long,
    val end: Long,
    val scan: Boolean,
)

/** The glass icon at the start of a card or row. */
public enum class TodayIcon { ATTENDANCE, MATERIAL, TASK, CLOCK, CALENDAR, SURVEY, ACTIVITY, GRADE, NOTICE, SULO,

    /** Sulo's own app icon. */
    APP,
}

public enum class TodayAction { SCAN, CODE, COURSE, TASK, HAND_IN, CONNECT_NEOSIA, OPEN_NEOSIA, OPEN_SIPAKAMASE }

/** [target] is a course's or a task's id; empty when the action needs none. */
public data class TodayButton(val label: String, val action: TodayAction, val target: String = "")

public data class TodayCard(
    val icon: TodayIcon,
    val title: String,
    val line: String,
    val main: TodayButton? = null,
    val other: TodayButton? = null,
    /** The one wide button of a card about trouble. */
    val notice: NoticeButton? = null,
    /** The whole card leads there. */
    val open: NoticeButton? = null,
)

/** [time] is a clock time, or a day when the rows span several. */
public data class UpcomingRow(val id: String, val time: String, val title: String, val line: String, val kind: TimedKind, val opens: RowOpens, val target: String)

public data class Upcoming(val title: String, val count: String, val rows: List<UpcomingRow>)

public data class NeedRow(val icon: TodayIcon, val title: String, val line: String, val action: TodayAction)

/** [value] is empty for as long as it is covered. */
public data class StudyTile(val label: String, val value: String, val line: String, val share: Float, val spoken: String)

public enum class WeekPart { PAST, NOW, AHEAD }

public data class WeekBlock(val part: WeekPart, val exam: Boolean)

public data class SemesterTile(val label: String, val value: String, val line: String, val more: String)

public data class SemesterPart(val count: String, val weeks: List<WeekBlock>, val tiles: List<SemesterTile>)

/** One of the next seven days; [key] opens it in the calendar. */
public data class DayTile(val key: String, val name: String, val number: String, val dots: Int, val today: Boolean, val spoken: String)

public enum class StepState { DONE, ACTION, WAITING }

public data class KrsStep(val title: String, val line: String, val state: StepState)

public data class KrsPart(val read: String, val steps: List<KrsStep>, val dates: List<DatedRow>)

public data class TodayState(
    val loading: Boolean = true,
    /** "Senin, pekan ke-12" */
    val date: String = "",
    /** "Diperbarui 12 menit lalu" */
    val updated: String = "",
    val hero: Hero = Hero(HeroKind.FREE, "", "", ""),
    val card: TodayCard? = null,
    val notice: NoticeRow? = null,
    val krs: KrsPart? = null,
    val upcoming: Upcoming? = null,
    /** The most pressing ones that stand nowhere else on the page. */
    val unfinished: List<TaskRow> = emptyList(),
    /** "Lihat semua 12" */
    val allLabel: String = "",
    /** Not one task this semester. */
    val noTasks: Boolean = false,
    val needs: List<NeedRow> = emptyList(),
    val study: List<StudyTile> = emptyList(),
    val studyShown: Boolean = false,
    val semester: SemesterPart? = null,
    val days: List<DayTile> = emptyList(),
    val daysCount: String = "",
    val news: List<NewsRow> = emptyList(),
    /** The dot on the bell. */
    val unread: Boolean = false,
    val refreshing: Boolean = false,
    /** The phone keeps Sulo from looking for news, and the student has not waved this away. */
    val held: Boolean = false,
)
