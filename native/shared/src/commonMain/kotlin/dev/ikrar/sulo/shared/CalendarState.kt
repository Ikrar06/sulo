package dev.ikrar.sulo.shared

public enum class CalendarView { MONTH, LIST }

public enum class CalendarFilter {
    ALL,
    TASKS,
    CLASSES,

    /** All the campus has put on its calendar: KRS, UKT, exams, grades, graduation. */
    ACADEMIC,
    EXAMS,
    HOLIDAYS,
    ;

    /** Few enough to look past the month, to the end of the campus's calendar. */
    internal val farSighted: Boolean get() = this >= ACADEMIC
}

/** Where a day of the exam period stands in its row, so the band knows which ends to round. */
public enum class Band { NONE, ALONE, FIRST, MIDDLE, LAST }

public data class DayCell(
    /** "2026-11-16", handed back to [CalendarStore.choose]. */
    val key: String,
    val number: String,
    /** The whole day in words, for a screen reader. */
    val spoken: String,
    val inMonth: Boolean,
    val today: Boolean,
    val chosen: Boolean,
    /** Open deadlines, three at most. */
    val dots: Int,
    val band: Band,
    val holiday: Boolean,
)

public enum class TimedKind { CLASS, DEADLINE }

/** What a tap on a row opens. */
public enum class RowOpens { TASK, COURSE,
    /** A class from NEOSIA whose course on SIKOLA is not known yet. */
    LINK,
    NOTHING,
}

public data class TimedRow(
    val id: String,
    val kind: TimedKind,
    val time: String,
    val title: String,
    val line: String,
    /** The class running at this moment. */
    val now: Boolean,
    val opens: RowOpens,
    /** The task, course or class it opens. */
    val target: String,
)

/** Something that lasts whole days. */
public data class DatedRow(val id: String, val title: String, val line: String)

public data class DaySection(
    val key: String,
    val title: String,
    /** "16 November" beside "Hari ini". */
    val date: String,
    val timed: List<TimedRow>,
    val dated: List<DatedRow>,
    /** The next date that matters, only under today. It stands under a heading of its own, or it would read as today's. */
    val ahead: DatedRow? = null,
    /** "11 hari lagi" */
    val aheadIn: String = "",
) {
    public val empty: Boolean get() = timed.isEmpty() && dated.isEmpty()
}

public data class CalendarState(
    val loading: Boolean = true,
    val view: CalendarView = CalendarView.MONTH,
    val filter: CalendarFilter = CalendarFilter.ALL,
    /** "November", or "Jan 2027" in another year. */
    val title: String = "",
    /** "Pekan ke-12, jadwal per 14 November" */
    val line: String = "",
    val weeks: List<List<DayCell>> = emptyList(),
    /** Counts months, so the one beside it is one more or less. See [CalendarStore.month]. */
    val month: Int = 0,
    val day: DaySection = DaySection("", "", "", emptyList(), emptyList()),
    val emptyHint: String = "",
    val sections: List<DaySection> = emptyList(),
    /** Where the campus's dates come from, and its own page; empty without them. */
    val source: String = "",
    val official: String = "",
    /** Whether "Hari ini" has anywhere to go. */
    val away: Boolean = false,
    val refreshing: Boolean = false,
    /** One higher with every change, for the same reason as [TaskListState.revision]. */
    val revision: Int = 0,
)

/** One SIKOLA course a class may belong to. */
public data class LinkChoice(val courseId: String, val name: String, val line: String)

public data class LinkQuestion(val classId: String, val title: String, val line: String, val lecturer: String, val choices: List<LinkChoice>)

/** A class from NEOSIA that no SIKOLA course has claimed. */
public data class LooseClass(
    val id: String,
    val name: String,
    val slots: List<ClassSlot>,
    val lecturer: String = "",
    /** The student said it is not on SIKOLA, so it is not asked about again. */
    val settled: Boolean = false,
)
