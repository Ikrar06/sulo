package dev.ikrar.sulo.shared

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

/**
 * The courses, and what the student set about them. A nickname or a course no longer followed also changes the task
 * list, so this store tells that one. Called from the main thread only.
 */
public class CourseStore(
    private val tasks: TaskListStore,
    private val gate: MaterialGate,
    private val clock: SuloClock,
    private val zone: TimeZone,
    /** Null until the first read is done. */
    initial: List<Course>?,
    private val scope: CoroutineScope,
    private val fetch: suspend () -> Unit = { delay(SAMPLE_FETCH_MS) },
    /** `mobile.attendanceScan.enabled` and `mobile.materials` from Sulo's public data. Off unless it says otherwise. */
    private var scanOn: Boolean = false,
    private var materialsOn: Boolean = false,
    /** Writes one change of the student's down. The screen does not wait for it. */
    private val keep: (before: Course, after: Course) -> Unit = { _, _ -> },
    /** Reads one tab of one course, unless that is known already, and loads what it found. Null: there is nothing to read. */
    private val read: (suspend (courseId: String, tab: CourseTab) -> Unit)? = null,
) {
    private var loaded: List<Course>? = initial
    private val courses: List<Course> get() = loaded.orEmpty()
    private var refreshing = false
    private var notice = ""
    private var revision = 0

    /** Opened since the last read, so what is new there has been seen. */
    private var seen: Set<String> = emptySet()

    private var reading: Set<Pair<String, CourseTab>> = emptySet()

    /** Asked for and still not there. */
    private var unread: Set<Pair<String, CourseTab>> = emptySet()

    /** While "Tidak dipantau" is open its rows stay, so a switch can be put back. */
    private var othersOpen: Set<String>? = null
    /** Seen only on an open course, which looks again only when [revision] says so. */
    private var saving: String? = null
        set(value) {
            if (field != value) revision++
            field = value
        }
    private var asking: Pair<String, String>? = null
    private var saveJob: Job? = null
    private var refreshJob: Job? = null
    /** Attendance and lecturers are not told while someone may be looking along. */
    private var privacy = false
    private var noticeJob: Job? = null

    init {
        tellTasks()
    }

    private val mutable = MutableStateFlow(build())
    public val state: StateFlow<CourseListState> = mutable.asStateFlow()

    /** For Swift, which needs something to draw before the first [observe] call comes back. */
    public fun current(): CourseListState = state.value

    /** For Swift, which cannot collect a flow by itself. */
    public fun observe(onState: (CourseListState) -> Unit): Subscription {
        val job = state.onEach { onState(it) }.launchIn(scope)
        return Subscription { job.cancel() }
    }

    public fun load(courses: List<Course>) {
        seen = emptySet()
        change { courses }
    }

    /** One refresh at a time; pulling again while one runs does nothing. */
    public fun refresh() {
        if (refreshing) return
        refreshing = true
        publish()
        refreshJob = scope.launch {
            val worked = worked { fetch(); true }
            refreshing = false
            say(if (worked) "" else CourseTexts.NOT_REFRESHED)
        }
    }

    public fun detail(id: String): CourseDetail? = find(id)?.let { course ->
        val now = clock.now()
        val attendance = attendanceOf(course.meetings.orEmpty(), course.attendancePercent.takeIf { !privacy }, now, zone)
        CourseDetail(
            id = course.id,
            name = course.shownName,
            line = lineOf(course, now),
            lecturer = if (privacy) "" else course.lecturer,
            link = course.link,
            materialsShow = if (materialsOn) partOf(id, CourseTab.MATERIALS, course.materials?.any { it.materials.isNotEmpty() }) else PartShows.OFF,
            weeks = if (materialsOn) weeksOf(course.materials.orEmpty(), saving, zone, id) else emptyList(),
            attendanceShows = partOf(id, CourseTab.ATTENDANCE, course.meetings?.isNotEmpty()),
            attendance = attendance,
            gradesShow = partOf(id, CourseTab.GRADES, course.grades?.items?.isNotEmpty()),
            grades = course.grades?.let { gradesOf(it, now, zone) },
        )
    }

    /** Changes with the task list's state, not with this one's. */
    public fun tasksOf(id: String): CourseTasks {
        val course = find(id) ?: return courseTasksOf(emptyList(), clock.now(), zone)
        val view = courseTasksOf(tasks.ofCourse(course.name), clock.now(), zone)
        return if (tasks.isLoading()) view.copy(shows = PartShows.LOADING) else view
    }

    public fun settings(id: String): CourseSettings? =
        find(id)?.let { CourseSettings(it.id, it.nickname, it.name, it.color, it.followed, it.link) }

    public fun opened(id: String) {
        if (id in seen) return
        seen = seen + id
        publish()
    }

    /** The student looks at this tab, or taps "Coba lagi" on it. */
    public fun look(id: String, tab: CourseTab) {
        val ask = read ?: return
        val part = id to tab
        if (part in reading || find(id) == null || tab == CourseTab.MATERIALS && !materialsOn) return
        reading = reading + part
        mark(unread - part)
        scope.launch {
            worked { ask(id, tab); true }
            reading = reading - part
            if (find(id)?.holds(tab) == false) mark(unread + part)
        }
    }

    /** A saved file, and no app on this phone that opens it. */
    public fun cannotOpen(): Unit = say(CourseTexts.NOT_OPENED)

    private fun mark(parts: Set<Pair<String, CourseTab>>) {
        if (parts == unread) return
        unread = parts
        revision++
        publish()
    }

    private fun Course.holds(tab: CourseTab): Boolean = when (tab) {
        CourseTab.MATERIALS -> materials != null
        CourseTab.TASKS -> true
        CourseTab.ATTENDANCE -> meetings != null
        CourseTab.GRADES -> grades != null
    }

    /** What Sulo's public data says about materials now. */
    internal fun allowMaterials(isOn: Boolean) {
        if (materialsOn == isOn) return
        materialsOn = isOn
        revision++
        publish()
    }

    /** The same about "Pindai presensi". */
    internal fun allowScan(isOn: Boolean) {
        if (scanOn == isOn) return
        scanOn = isOn
        revision++
        publish()
    }

    /** Blank brings SIKOLA's name back. */
    public fun rename(id: String, nickname: String): Unit = choose(id) { it.copy(nickname = cleanNickname(nickname)) }

    /** Null lets Sulo pick. */
    public fun recolor(id: String, color: CourseColor?): Unit = choose(id) { it.copy(color = color) }

    public fun follow(id: String, followed: Boolean): Unit = choose(id) { it.copy(followed = followed) }

    public fun openOthers() {
        othersOpen = courses.filter { !it.followed }.map { it.id }.toSet()
        publish()
    }

    public fun closeOthers() {
        othersOpen = null
        publish()
    }

    /** Puts one file on the phone, after the student's tap. A large one asks first; a second one has to wait its turn. */
    public fun save(courseId: String, fileId: String) {
        val file = savable(courseId, fileId) ?: return
        if ((file.bytes ?: 0) > LARGE_BYTES) {
            asking = courseId to fileId
            publish()
        } else {
            download(courseId, fileId)
        }
    }

    public fun confirmSave() {
        val (courseId, fileId) = asking ?: return
        asking = null
        if (savable(courseId, fileId) == null) publish() else download(courseId, fileId)
    }

    public fun dismissQuestion() {
        asking = null
        publish()
    }

    public fun cancelSave() {
        saveJob?.cancel()
        saving = null
        publish()
    }

    internal fun all(): List<Course> = courses

    /** Its colour and its line, for where it is chosen. The line does not change with the tick. */
    internal fun lookOf(course: Course, isRunning: Boolean): Pair<CourseColor, String> =
        colorsOf(courses).getValue(course.id) to (if (isRunning) lineOf(course, clock.now()) else otherLine(course).ifEmpty { course.code })

    /** Something in it came that was not looked at yet. */
    internal fun hasNew(id: String): Boolean = id !in seen

    internal fun followed(): List<Course> = courses.filter { it.followed }

    internal fun isLoading(): Boolean = loaded == null

    /** A class from NEOSIA turned out to be this course's. */
    internal fun attach(id: String, slots: List<ClassSlot>, lecturer: String): Unit =
        edit(id) { it.copy(slots = (it.slots + slots).distinct(), lecturer = it.lecturer.ifEmpty { lecturer }) }

    /** SIKOLA's list for one course, read again after a scan. */
    internal fun meetingsRead(id: String, meetings: List<Meeting>, at: Long): Unit = edit(id) { it.copy(meetings = meetings, meetingsReadAt = at) }

    /** NEOSIA's part of a course: when it meets, its credits and its semester. */
    internal fun forgetSchedule(): Unit = change { list -> list.map { it.copy(slots = emptyList(), credits = null, semester = null) } }

    /** The student left. */
    internal fun forget() {
        saveJob?.cancel()
        refreshJob?.cancel()
        refreshing = false
        saving = null
        asking = null
        othersOpen = null
        unread = emptySet()
        say("")
        load(emptyList())
    }

    internal fun follow(settings: Settings) {
        if (privacy == settings.privacy) return
        privacy = settings.privacy
        revision++
        publish()
    }

    internal fun saved(): List<Material> = courses.flatMap { it.materials.orEmpty() }.flatMap { it.materials }.filter { it.saved }

    /** The files leave the phone; on SIKOLA nothing changes. */
    internal fun forgetSaved(): Unit = change { list ->
        list.map { course -> course.copy(materials = course.materials?.map { week -> week.copy(materials = week.materials.map { it.copy(saved = false) }) }) }
    }

    private fun savable(courseId: String, fileId: String): Material? {
        if (saving != null || !materialsOn) return null
        return file(courseId, fileId)?.takeIf { !it.saved && it.kind != FileKind.LINK && it.kind != FileKind.QUIZ }
    }

    private fun download(courseId: String, fileId: String) {
        saving = fileKey(courseId, fileId)
        say("")
        saveJob = scope.launch {
            val worked = worked { gate.save(courseId, fileId) }
            saving = null
            if (worked) edit(courseId) { it.withSaved(fileId) } else say(CourseTexts.NOT_SAVED)
        }
    }

    private suspend fun worked(call: suspend () -> Boolean): Boolean = try {
        call()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    private fun Course.withSaved(fileId: String): Course = copy(
        materials = materials?.map { week ->
            week.copy(materials = week.materials.map { if (it.id == fileId) it.copy(saved = true) else it })
        },
    )

    private fun find(id: String) = courses.firstOrNull { it.id == id }

    private fun file(courseId: String, fileId: String) =
        find(courseId)?.materials.orEmpty().flatMap { it.materials }.firstOrNull { it.id == fileId }

    /** The student's own choice, which is written down. */
    private fun choose(id: String, change: (Course) -> Course) {
        val before = find(id) ?: return
        edit(id, change)
        find(id)?.takeIf { it != before }?.let { keep(before, it) }
    }

    private fun edit(id: String, change: (Course) -> Course): Unit =
        change { list -> list.map { if (it.id == id) change(it) else it } }

    private fun change(next: (List<Course>) -> List<Course>) {
        loaded = next(courses)
        revision++
        tellTasks()
        publish()
    }

    private fun tellTasks() {
        val hidden = courses.filter { !it.followed }.map { it.name }.toSet() - courses.filter { it.followed }.map { it.name }.toSet()
        tasks.showCourses(courses.associate { it.name to it.shownName }, hidden)
    }

    /** One short message at a time, gone by itself. */
    private fun say(words: String) {
        noticeJob?.cancel()
        notice = words
        publish()
        if (words.isEmpty()) return
        noticeJob = scope.launch {
            delay(TaskListStore.UNDO_MS)
            notice = ""
            publish()
        }
    }

    private fun publish() {
        mutable.value = build()
    }

    private fun build(): CourseListState {
        val now = clock.now()
        val colors = colorsOf(courses)
        val (followed, others) = courses.byName().partition { it.followed }
        return CourseListState(
            shows = when {
                loaded == null -> CoursesShow.LOADING
                followed.isEmpty() -> CoursesShow.NONE_YET
                else -> CoursesShow.LIST
            },
            count = countOf(followed),
            rows = followed.map {
                CourseRow(
                    it.id, it.shownName, initialsOf(it.shownName), colors.getValue(it.id), lineOf(it, now),
                    fresh = materialsOn && it.id !in seen && it.materials.orEmpty().any { week -> week.fresh },
                    percent = it.attendancePercent.takeIf { !privacy },
                )
            },
            othersLabel = if (others.isEmpty()) "" else "${others.size} mata kuliah lain tidak dipantau",
            others = courses.byName().filter { course -> othersOpen?.let { course.id in it } ?: !course.followed }.map {
                OtherCourse(it.id, it.shownName, initialsOf(it.shownName), otherLine(it), it.followed)
            },
            canChoose = others.isNotEmpty(),
            scanOn = scanOn,
            refreshing = refreshing,
            notice = notice,
            question = asking?.let { (courseId, fileId) -> file(courseId, fileId) }?.let {
                SaveQuestion("File ini ${sizeLabel(it.bytes ?: 0)}", CourseTexts.LARGE_HINT)
            },
            revision = revision,
        )
    }

    private fun countOf(followed: List<Course>): String {
        if (loaded == null) return ""
        if (followed.isEmpty()) return "Belum ada yang dipantau"
        val credits = followed.mapNotNull { it.credits }
        // A sum with one course missing would look like the student takes less than they do.
        val sum = if (credits.size == followed.size) ", ${credits.sum()} SKS" else ""
        return "${followed.size} mata kuliah$sum"
    }

    /** Without NEOSIA there is no schedule; the code still tells two classes apart. */
    private fun lineOf(course: Course, now: Long): String = scheduleLine(course.slots, now, zone).ifEmpty { course.code }

    private fun otherLine(course: Course): String {
        if (course.semester != null) return "Semester ${course.semester}"
        val count = tasks.ofCourse(course.name).size
        return if (count == 0) "" else "$count tugas di SIKOLA"
    }

    private fun partOf(id: String, tab: CourseTab, filled: Boolean?): PartShows = when (filled) {
        null -> if (id to tab in unread) PartShows.FAILED else PartShows.LOADING
        true -> PartShows.READY
        false -> PartShows.EMPTY
    }

    public companion object {
        /** From here on a file asks before it is saved. */
        internal const val LARGE_BYTES: Long = 25 * MB
        private const val SAMPLE_FETCH_MS = 1_200L
        private const val SAMPLE_SAVE_MS = 1_800L

        /** The trial's store: made-up courses, no request and no file anywhere. */
        public fun sample(tasks: TaskListStore, clock: SuloClock, start: SampleStart): CourseStore {
            val zone = TimeZone.currentSystemDefault()
            val all = sampleCourses(clock.now(), zone, running = start == SampleStart.IN_CLASS, meetsToday = start != SampleStart.FREE)
            val courses = when (start) {
                SampleStart.LOADING, SampleStart.ARRIVING -> null
                SampleStart.NOTHING -> emptyList()
                SampleStart.NONE_YET -> all.map { it.copy(followed = false) }
                SampleStart.UNCONNECTED, SampleStart.KRS -> all.map { it.copy(slots = emptyList()) }
                SampleStart.LONG -> all.map { it.farTooLong() }
                else -> all
            }
            val gate = MaterialGate { _, _ -> delay(SAMPLE_SAVE_MS); true }
            val scope = MainScope()
            val store = CourseStore(tasks, gate, clock, zone, courses, scope, scanOn = true, materialsOn = true)
            if (start == SampleStart.ARRIVING) {
                scope.launch {
                    delay(SAMPLE_ARRIVES_MS)
                    store.load(all)
                }
            }
            return store
        }
    }
}
