package dev.ikrar.sulo.shared

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * The calendar: open deadlines, the weekly classes and the campus's dates on one page. It asks nobody anything itself,
 * it only lays out what the two other stores already have. Called from the main thread only.
 */
public class CalendarStore(
    private val tasks: TaskListStore,
    private val courses: CourseStore,
    private val clock: SuloClock,
    private val zone: TimeZone,
    /** Null: the public file has not been read, so there are no weeks, exams or holidays. */
    academic: AcademicCalendar?,
    loose: List<LooseClass> = emptyList(),
    /** When NEOSIA's timetable was last read; null for everyone who has not connected it. */
    scheduleReadAt: Long? = null,
    private val scope: CoroutineScope,
    /** Writes down which course a class belongs to; null: it is not on SIKOLA. */
    private val keep: (classId: String, courseId: String?) -> Unit = { _, _ -> },
    private val keepFilter: (CalendarFilter) -> Unit = {},
) {
    private var academic = academic
    private var looseClasses = loose
    private var scheduleReadAt = scheduleReadAt
    private var view = CalendarView.MONTH
    private var filter = CalendarFilter.ALL

    /** Null follows today, also past midnight. */
    private var chosen: LocalDate? = null
    private var shownMonth: LocalDate? = null
    private var revision = 0

    private val mutable = MutableStateFlow(build())
    public val state: StateFlow<CalendarState> = mutable.asStateFlow()

    init {
        tasks.state.onEach { publish() }.launchIn(scope)
        courses.state.onEach { publish() }.launchIn(scope)
    }

    /** For Swift, which needs something to draw before the first [observe] call comes back. */
    public fun current(): CalendarState = state.value

    /** For Swift, which cannot collect a flow by itself. */
    public fun observe(onState: (CalendarState) -> Unit): Subscription {
        val job = state.onEach { onState(it) }.launchIn(scope)
        return Subscription { job.cancel() }
    }

    public fun select(view: CalendarView) {
        this.view = view
        publish()
    }

    public fun select(filter: CalendarFilter) {
        if (filter == this.filter) return
        restore(filter)
        keepFilter(filter)
    }

    /** What was chosen the last time. */
    internal fun restore(filter: CalendarFilter) {
        this.filter = filter
        publish()
    }

    public fun previous(): Unit = turn(-1)

    public fun next(): Unit = turn(1)

    /** After a swipe: [index] as in [CalendarState.month]. */
    public fun turnTo(index: Int): Unit = turn(index - indexOf(shownMonth ?: firstOfMonth(today())))

    /** The days of any month, so the one beside it is there while a finger pulls it in. */
    public fun month(index: Int): List<List<DayCell>> =
        weeksOf(LocalDate(index.floorDiv(12), index.mod(12) + 1, 1), chosen ?: today(), facts())

    public fun goToday() {
        chosen = null
        shownMonth = null
        publish()
    }

    /** A day of the month before or after brings that month along. */
    public fun choose(key: String) {
        val day = LocalDate.parse(key)
        chosen = day.takeIf { it != today() }
        shownMonth = firstOfMonth(day).takeIf { it != firstOfMonth(today()) }
        publish()
    }

    /** The clock has moved on: another class may be running, or it is another day. */
    public fun look(): Unit = publish()

    public fun refresh() {
        tasks.refresh()
        courses.refresh()
    }

    public fun linkQuestion(classId: String): LinkQuestion? = looseClasses.firstOrNull { it.id == classId }?.let { loose ->
        val words = wordsOf(loose.name)
        LinkQuestion(
            classId = loose.id,
            title = loose.name,
            line = loose.slots.joinToString("\n", transform = ::slotLine),
            lecturer = loose.lecturer,
            choices = courses.followed()
                .sortedWith(compareBy({ course -> -wordsOf(course.name).count { it in words } }, { it.shownName.lowercase() }))
                .map { LinkChoice(it.id, it.shownName, contentsOf(it)) },
        )
    }

    /** From now on the class is that course's own. Null: it is not on SIKOLA. */
    public fun link(classId: String, courseId: String?) {
        val loose = looseClasses.firstOrNull { it.id == classId } ?: return
        if (courseId == null) {
            looseClasses = looseClasses.map { if (it.id == classId) it.copy(settled = true) else it }
        } else {
            looseClasses = looseClasses - loose
            courses.attach(courseId, loose.slots, loose.lecturer)
        }
        revision++
        publish()
        keep(classId, courseId)
    }

    internal fun load(academic: AcademicCalendar) {
        if (academic == this.academic) return
        this.academic = academic
        revision++
        publish()
    }

    internal fun load(loose: List<LooseClass>, readAt: Long) {
        looseClasses = loose
        scheduleReadAt = readAt
        revision++
        publish()
    }

    /** NEOSIA's timetable goes; the courses forget theirs by themselves. */
    internal fun forgetSchedule() {
        looseClasses = emptyList()
        scheduleReadAt = null
        revision++
        publish()
    }

    private fun turn(months: Int) {
        if (months == 0) return
        val first = (shownMonth ?: firstOfMonth(today())).plus(months, DateTimeUnit.MONTH)
        if (first == firstOfMonth(today())) return goToday()
        shownMonth = first
        chosen = first
        publish()
    }

    private fun indexOf(first: LocalDate) = first.year * 12 + first.month.ordinal

    private fun today() = localDate(clock.now(), zone)

    internal fun facts() = CalendarFacts(tasks.open(), classes(), academic, clock.now(), zone)

    private fun classes(): List<WeeklyClass> =
        courses.followed().flatMap { course ->
            course.slots.mapIndexed { i, slot -> WeeklyClass("${course.id}-$i", course.shownName, slot, RowOpens.COURSE, course.id) }
        } + looseClasses.flatMap { loose ->
            loose.slots.mapIndexed { i, slot ->
                WeeklyClass("${loose.id}-$i", loose.name, slot, RowOpens.LINK, loose.id, if (loose.settled) "" else "belum terhubung")
            }
        }

    private fun publish() {
        mutable.value = build()
    }

    private fun build(): CalendarState {
        val facts = facts()
        val today = facts.today
        val first = shownMonth ?: firstOfMonth(today)
        val day = chosen ?: today
        return CalendarState(
            loading = tasks.isLoading() || courses.isLoading(),
            view = view,
            filter = filter,
            title = if (first.year == today.year) monthName(first) else "${monthShort(first)} ${first.year}",
            line = lineOf(day, facts),
            weeks = weeksOf(first, day, facts),
            month = indexOf(first),
            day = DaySection(
                key = day.toString(),
                title = "${weekday(day.dayOfWeek.ordinal)}, ${dateLabel(day, today)}",
                date = "",
                timed = facts.timed(day),
                dated = facts.dated(day),
                ahead = if (day == today) facts.ahead() else null,
                aheadIn = if (day == today) facts.aheadIn() else "",
            ),
            emptyHint = if (facts.classes.isEmpty()) "Tanpa tenggat." else "Tanpa kelas dan tenggat.",
            sections = if (view == CalendarView.LIST) sections(first, facts) else emptyList(),
            source = academic?.let { "Kalender resmi, dicek ${dateLabel(it.checkedOn, today)}" }.orEmpty(),
            official = academic?.official.orEmpty(),
            away = day != today || first != firstOfMonth(today),
            refreshing = tasks.state.value.refreshing || courses.state.value.refreshing,
            revision = revision,
        )
    }

    /**
     * This month starts at today and always has two weeks to show. The campus's own dates are few, so there it goes on to the
     * end of the campus's calendar. Any other month is shown whole, which is also the way back to what has passed.
     */
    private fun sections(first: LocalDate, facts: CalendarFacts): List<DaySection> {
        val now = first == firstOfMonth(facts.today)
        val start = if (now) facts.today else first
        val monthEnd = first.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)
        val end = when {
            !now -> monthEnd
            filter.farSighted -> maxOf(monthEnd, facts.academic?.lastDay ?: monthEnd)
            else -> maxOf(monthEnd, start.plus(13, DateTimeUnit.DAY))
        }
        return generateSequence(start) { it.plus(1, DateTimeUnit.DAY) }.takeWhile { it <= end }.map { day ->
            DaySection(
                key = day.toString(),
                title = when (day) {
                    facts.today -> CalendarTexts.TODAY
                    facts.today.plus(1, DateTimeUnit.DAY) -> "Besok"
                    else -> weekday(day.dayOfWeek.ordinal)
                },
                date = dateLabel(day, facts.today),
                timed = facts.timed(day).filter {
                    when (filter) {
                        CalendarFilter.ALL -> true
                        CalendarFilter.TASKS -> it.kind == TimedKind.DEADLINE
                        CalendarFilter.CLASSES -> it.kind == TimedKind.CLASS
                        else -> false
                    }
                },
                dated = facts.listed(day, first = day == start, filter),
            )
        }.filter { !it.empty }.toList()
    }

    /** Speaks of the day that is shown, so February does not carry December's week. */
    private fun lineOf(day: LocalDate, facts: CalendarFacts): String {
        val academic = facts.academic
        val read = scheduleReadAt?.takeIf { facts.classes.isNotEmpty() }?.let { "jadwal per ${dateLabel(localDate(it, zone), facts.today)}" }
        val week = when {
            academic == null -> null
            day > academic.lastDay -> return "Kalender akademik yang baru belum ada"
            else -> when (val info = academic.weekOf(day)) {
                is WeekInfo.Numbered -> "Pekan ke-${info.number}"
                WeekInfo.Skipped -> return "Pekan tanpa kuliah"
                is WeekInfo.Before -> return "Kuliah mulai ${dateLabel(info.first, facts.today)}"
                WeekInfo.Outside -> return if (onBreak(academic, day)) "Libur semester" else "Di luar masa kuliah"
            }
        }
        return listOfNotNull(week, read).joinToString(", ").replaceFirstChar { it.uppercase() }
    }

    private fun onBreak(academic: AcademicCalendar, day: LocalDate) =
        academic.events.any { it.kind == AcademicKind.BREAK && !it.estimate && day in it.start..it.end }

    private fun slotLine(slot: ClassSlot): String =
        "${weekday(slot.day)} ${clockLabel(slot.start)} sampai ${clockLabel(slot.end)}" + if (slot.room.isEmpty()) "" else ", ${slot.room}"

    /** "4 tugas, 12 file"; what is not there, or has not been read, is left out. */
    private fun contentsOf(course: Course): String {
        val due = tasks.ofCourse(course.name).size
        val files = course.materials?.sumOf { it.materials.size } ?: 0
        return listOfNotNull("$due tugas".takeIf { due > 0 }, "$files file".takeIf { files > 0 }).joinToString(", ").ifEmpty { "Belum ada tugas" }
    }

    private fun wordsOf(name: String): Set<String> = name.lowercase().split(' ').filter { it.length > 2 }.toSet()

    public companion object {
        /** The trial's calendar around the real day: made-up dates, no request anywhere. */
        public fun sample(tasks: TaskListStore, courses: CourseStore, clock: SuloClock, start: SampleStart = SampleStart.FULL): CalendarStore {
            val zone = TimeZone.currentSystemDefault()
            val now = clock.now()
            return CalendarStore(
                tasks, courses, clock, zone, if (start == SampleStart.NOTHING) null else sampleAcademic(localDate(now, zone), start),
                if (start == SampleStart.UNCONNECTED || start == SampleStart.KRS || start == SampleStart.NOTHING) emptyList() else sampleLoose(),
                scheduleReadAt = (now - 2 * 86_400).takeIf { start != SampleStart.UNCONNECTED && start != SampleStart.NOTHING }, scope = MainScope(),
            )
        }
    }
}
