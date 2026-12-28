package dev.ikrar.sulo.shared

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

/** Ends one [TaskListStore.observe]. */
public fun interface Subscription {
    public fun cancel()
}

/**
 * The task list both phones draw. A tap changes the state at once; what follows (storage, later SIKOLA) comes after.
 * Called from the main thread only.
 */
public class TaskListStore(
    private val clock: SuloClock,
    private val zone: TimeZone,
    /** Null until the first read is done. */
    initial: List<SuloTask>?,
    private val scope: CoroutineScope,
    /** True: all of it was read just now. Whoever reads for real says when with [load], since a read can also fail. */
    private val fetch: suspend () -> Boolean = {
        delay(SAMPLE_FETCH_MS)
        true
    },
    /** `write.submit.enabled` from Sulo's public data. Off unless it says otherwise. */
    private var submitOn: Boolean = false,
    /** When SIKOLA was last read, for every page. */
    private var readAt: Long? = null,
    /** Writes one change down: what it was (null: new) and what it is now (null: gone). The screen does not wait for it. */
    private val keep: (before: SuloTask?, after: SuloTask?) -> Unit = { _, _ -> },
) {
    private var loaded: List<SuloTask>? = initial
    private val tasks: List<SuloTask> get() = loaded.orEmpty()

    /** Set by [CourseStore]: how each course is called here, and the ones the student does not follow. */
    private var courseNames: Map<String, String> = emptyMap()
    private var hiddenCourses: Set<String> = emptySet()

    /** What the screens may show. The tasks themselves keep SIKOLA's names, so a second nickname finds them too. */
    private val visible: List<SuloTask> get() = tasks.filter { it.own || it.course !in hiddenCourses }.map(::named)
    private var filter = TaskFilter.ALL
    private var searching = false
    private var query = ""
    private var refreshing = false
    private var undoId: String? = null
    private var notice = ""
    private var revision = 0
    private var made = 0
    private var reminders = ReminderSettings()
    internal var countdown = false
        private set

    /** Just ticked: kept in its place for a moment, so the tick is seen before the row leaves. */
    private var lingering: Set<String> = emptySet()
    private var undoJob: Job? = null
    private var refreshJob: Job? = null

    private val mutable = MutableStateFlow(build())
    public val state: StateFlow<TaskListState> = mutable.asStateFlow()

    internal fun readAt(): Long? = readAt

    /** For Swift, which needs something to draw before the first [observe] call comes back. */
    public fun current(): TaskListState = state.value

    /** For Swift, which cannot collect a flow by itself. */
    public fun observe(onState: (TaskListState) -> Unit): Subscription {
        val job = state.onEach { onState(it) }.launchIn(scope)
        return Subscription { job.cancel() }
    }

    public fun load(tasks: List<SuloTask>, at: Long? = clock.now()) {
        if (loaded != tasks) revision++
        loaded = tasks
        readAt = at
        publish()
    }

    /** Sulo's public data was read: whether handing in goes from here. */
    internal fun allowSubmit(on: Boolean) {
        if (on == submitOn) return
        submitOn = on
        revision++
        publish()
    }

    /** The clock has moved on. */
    public fun look(): Unit = publish()

    internal fun follow(settings: Settings) {
        if (settings.reminders == reminders && settings.countdown == countdown) return
        reminders = settings.reminders
        countdown = settings.countdown
        revision++
        publish()
    }

    /** The student left: nothing of theirs stays, their own tasks and notes neither. */
    internal fun forget() {
        undoJob?.cancel()
        refreshJob?.cancel()
        refreshing = false
        loaded = emptyList()
        courseNames = emptyMap()
        hiddenCourses = emptySet()
        filter = TaskFilter.ALL
        searching = false
        query = ""
        undoId = null
        notice = ""
        readAt = null
        lingering = emptySet()
        revision++
        publish()
    }

    internal fun showCourses(names: Map<String, String>, hidden: Set<String>) {
        if (names == courseNames && hidden == hiddenCourses) return
        courseNames = names
        hiddenCourses = hidden
        revision++
        publish()
    }

    /** By SIKOLA's name, followed or not. */
    internal fun ofCourse(course: String): List<SuloTask> = tasks.filter { it.course == course }

    /** What the calendar may put on a day. */
    internal fun open(): List<SuloTask> = visible.filter { !it.done && !it.isPast }

    internal fun all(): List<SuloTask> = visible

    /** Nothing was read yet, not even from the phone. */
    public fun isLoading(): Boolean = loaded == null

    private fun named(task: SuloTask): SuloTask = task.copy(course = courseNames[task.course] ?: task.course)

    public fun openSearch() {
        searching = true
        publish()
    }

    /** Leaves the filter as it was before the search. */
    public fun closeSearch() {
        searching = false
        query = ""
        publish()
    }

    public fun search(query: String) {
        this.query = query
        publish()
    }

    public fun select(filter: TaskFilter) {
        this.filter = filter
        publish()
    }

    public fun toggleDone(id: String) {
        val task = tasks.firstOrNull { it.id == id } ?: return
        if (task.isDoneOnSikola) return say(Texts.DONE_ON_SIKOLA, undo = null)
        val done = !task.done
        setDone(id, done)
        lingering = lingering + id
        say(if (done) Texts.TICKED else "", undo = id.takeIf { done })
        scope.launch {
            delay(LINGER_MS)
            lingering = lingering - id
            publish()
        }
    }

    public fun undo() {
        val id = undoId ?: return
        setDone(id, false)
        say("", undo = null)
    }

    /** One refresh at a time; pulling again while one runs does nothing. */
    public fun refresh() {
        if (refreshing) return
        refreshing = true
        publish()
        refreshJob = scope.launch {
            try {
                if (fetch()) readAt = clock.now()
            } finally {
                refreshing = false
                publish()
            }
        }
    }

    public fun detail(id: String): TaskDetail? = task(id)?.let { detailOf(named(it), clock.now(), zone, submitOn, reminders) }

    public fun toggleStep(id: String, stepId: String): Unit = edit(id) { it.withStepToggled(stepId) }

    public fun removeStep(id: String, stepId: String): Unit = edit(id) { it.withoutStep(stepId) }

    public fun addStep(id: String, text: String): Unit = edit(id) { it.withStep(newId("step"), text) }

    public fun setNote(id: String, note: String): Unit = edit(id) { it.copy(note = note.take(Limits.NOTE)) }

    /** Null brings the usual reminders back. */
    public fun snooze(id: String, until: Long?): Unit = edit(id) { it.copy(snoozedUntil = until) }

    /** Null takes it away. A real deadline always stays. */
    public fun setPersonalDue(id: String, at: Long?): Unit =
        edit(id) { it.copy(personalDueAt = at, snoozedUntil = null) }

    public fun snoozeOptions(id: String): List<SnoozeOption> =
        task(id)?.due?.let { snoozeOptions(it, clock.now(), zone, reminders) }.orEmpty()

    /** "Tenggatnya hari ini, 20.40. Kapan Sulo perlu mengingatkanmu lagi?" */
    public fun snoozeQuestion(id: String): String =
        task(id)?.due?.let { Texts.snoozeQuestion(momentLabel(it, clock.now(), zone)) }.orEmpty()

    public fun calendarEvent(id: String): CalendarEvent? = task(id)?.let(::named)?.let(::calendarEvent)

    /** Null for a task without a deadline. */
    public fun addQuestion(id: String): AddQuestion? {
        val task = task(id) ?: return null
        val event = calendarEvent(id) ?: return null
        return AddQuestion(task.name, momentLabel(event.endAt, clock.now(), zone), event)
    }

    /** The courses a task of one's own can belong to. */
    public fun courses(): List<String> = visible.filter { !it.own }.map { it.course }.distinct().sorted()

    /** What the sheet starts with: the task being changed, or nothing. */
    public fun draft(id: String?): OwnTaskDraft = id?.let(::task)?.takeIf { it.own }?.let(::named)?.asDraft() ?: OwnTaskDraft()

    /** Adds a task when [id] is null, changes that one otherwise. */
    public fun saveOwn(id: String?, draft: OwnTaskDraft) {
        if (!draft.ready) return
        val known = draft.copy(course = courseNames.entries.firstOrNull { it.value == draft.course }?.key ?: draft.course)
        if (id != null) return edit(id) { if (it.own) it.withDraft(known) else it }
        val task = SuloTask(newOwnId(), "", "", null, handIn = HandIn.NOWHERE).withDraft(known)
        loaded = tasks + task
        keep(null, task)
        revision++
        say(Texts.ADDED, undo = null)
    }

    /** Its steps and note go with it. */
    public fun removeOwn(id: String) {
        val task = task(id)?.takeIf { it.own } ?: return
        loaded = tasks - task
        keep(task, null)
        revision++
        if (undoId == id) undoId = null
        say(Texts.REMOVED, undo = null)
    }

    internal val takesFiles: Boolean get() = submitOn

    internal fun canSubmit(id: String): Boolean = submitOn && task(id)?.handIn == HandIn.UPLOAD

    internal fun find(id: String): SuloTask? = task(id)?.let(::named)

    internal fun others(id: String): List<SuloTask> = visible.filter { it.id != id }

    /** SIKOLA has the files, so the task is finished and its reminders stop. */
    internal fun handedIn(id: String, files: List<TaskFile>, at: Long) {
        if (undoId == id) undoId = null
        edit(id) { it.copy(done = true, handedInAt = at, handedInFiles = files, draft = emptyList(), snoozedUntil = null) }
    }

    /** The files are there but not handed in, so the task stays open and its reminders go on. */
    internal fun drafted(id: String, files: List<PickedFile>, elsewhere: Boolean = false): Unit = edit(id) { it.copy(draft = files, draftElsewhere = elsewhere) }

    /** Nothing is handed in any more: to do again, as if it never was. */
    internal fun takenBack(id: String) {
        edit(id) { it.copy(done = false, isDoneOnSikola = false, handedInAt = null, handedInFiles = emptyList(), draft = emptyList(), draftElsewhere = false) }
        say(TakeBackTexts.DONE, undo = null)
    }

    /** One of the files is out; the others stay handed in. */
    internal fun removed(id: String, left: List<TaskFile>, at: Long) {
        handedIn(id, left, at)
        say(TakeBackTexts.REMOVED, undo = null)
    }

    /** Whether what is handed in may still be changed or taken back from here. */
    internal fun mayChange(id: String): Boolean = canSubmit(id) && task(id)?.mayChange(clock.now()) == true

    private fun task(id: String) = tasks.firstOrNull { it.id == id }

    /** The clock keeps it apart from an earlier run's, the counter from others of the same second. */
    private fun newId(kind: String) = "$kind-${clock.now()}-${made++}"

    /** A number below zero, as the core gives them, so it never meets one of SIKOLA's. */
    private fun newOwnId(): String = "${minOf(-(clock.now() * 100), (tasks.mapNotNull { it.id.toLongOrNull() }.minOrNull() ?: 0L).coerceAtMost(0) - 1)}"

    private fun edit(id: String, change: (SuloTask) -> SuloTask) {
        put(id, change)
        publish()
    }

    private fun put(id: String, change: (SuloTask) -> SuloTask) {
        val before = task(id) ?: return
        val after = change(before)
        loaded = tasks.map { if (it.id == id) after else it }
        revision++
        if (after != before) keep(before, after)
    }

    /** One short message at a time, gone by itself. */
    private fun say(words: String, undo: String?) {
        undoJob?.cancel()
        undoId = undo
        notice = words
        publish()
        if (words.isEmpty()) return
        undoJob = scope.launch {
            delay(UNDO_MS)
            undoId = null
            notice = ""
            publish()
        }
    }

    private fun setDone(id: String, done: Boolean): Unit = put(id) { it.copy(done = done, tickedAt = clock.now().takeIf { done }) }

    private fun publish() {
        mutable.value = build()
    }

    private fun build(): TaskListState {
        val now = clock.now()
        val sections = sections(now)
        return TaskListState(
            openCount = open().size,
            doneCount = visible.count { it.done },
            filter = filter,
            sections = sections,
            shows = shows(sections),
            searching = searching,
            query = query,
            refreshing = refreshing,
            updated = updatedLabel(readAt, now),
            canUndo = undoId != null,
            notice = notice,
            revision = revision,
        )
    }

    private fun sections(now: Long): List<TaskSection> {
        // The filters are out of sight while searching, so a search looks through everything, finished tasks last.
        if (hasQuery()) {
            val (open, finished) = tasks.filter { found(it, query) || found(named(it), query) }.filter { it.own || it.course !in hiddenCourses }.map(::named).partition { !it.done || it.id in lingering }
            return byDeadline(open, now) + finished(finished, now)
        }
        val shown = visible.filter { matches(it, now) }
        return if (filter == TaskFilter.DONE) finished(shown, now) else byDeadline(shown, now)
    }

    private fun hasQuery() = searching && query.isNotBlank()

    private fun shows(sections: List<TaskSection>): ListShows = when {
        loaded == null -> ListShows.LOADING
        sections.isNotEmpty() -> ListShows.LIST
        hasQuery() -> ListShows.NO_MATCH
        visible.isEmpty() -> ListShows.NONE_YET
        filter != TaskFilter.DONE && open().isEmpty() -> ListShows.ALL_CLEAR
        else -> ListShows.NOTHING_HERE
    }

    private fun byDeadline(shown: List<SuloTask>, now: Long) = shown
        .sortedWith(compareBy({ it.due ?: Long.MAX_VALUE }, { it.name }))
        .groupBy { groupOf(it.due, now, zone) }
        .map { (group, list) -> TaskSection(group, list.map { row(it, group, now) }) }
        .sortedBy { it.group.ordinal }

    /** One group, the newest deadline first. */
    private fun finished(shown: List<SuloTask>, now: Long): List<TaskSection> {
        if (shown.isEmpty()) return emptyList()
        val rows = shown.sortedWith(compareBy({ -(it.due ?: 0L) }, { it.name })).map { row(it, TaskGroup.DONE, now) }
        return listOf(TaskSection(TaskGroup.DONE, rows))
    }

    private fun matches(task: SuloTask, now: Long): Boolean {
        val open = !task.done || task.id in lingering
        if (task.isPast && !task.done) return open && task.id in lingering
        return when (filter) {
            TaskFilter.ALL -> open
            TaskFilter.OVERDUE -> open && groupOf(task.due, now, zone) == TaskGroup.OVERDUE
            TaskFilter.THIS_WEEK -> open && groupOf(task.due, now, zone) in setOf(TaskGroup.TODAY, TaskGroup.THIS_WEEK)
            TaskFilter.DONE -> task.done || task.id in lingering
        }
    }

    private fun row(task: SuloTask, group: TaskGroup, now: Long) = TaskRow(
        id = task.id,
        name = task.name,
        course = task.course,
        due = if (task.done) doneLabel(task.due, now, zone) else dueLabel(task.due, now, zone, countdown),
        urgency = urgencyOf(group),
        done = task.done,
    )

    public companion object {
        public const val LINGER_MS: Long = 550
        public const val UNDO_MS: Long = 6_000
        private const val SAMPLE_FETCH_MS = 1_200L

        /** The trial's store: made-up tasks around the real time, no request anywhere. */
        public fun sample(clock: SuloClock, start: SampleStart): TaskListStore {
            val zone = TimeZone.currentSystemDefault()
            val all = sampleTasks(clock.now(), zone)
            val tasks = when (start) {
                SampleStart.LOADING, SampleStart.ARRIVING -> null
                SampleStart.NONE_YET, SampleStart.NOTHING -> emptyList()
                SampleStart.ALL_CLEAR -> all.map { it.copy(done = true) }
                SampleStart.LONG -> all.map { it.farTooLong() }
                else -> all
            }
            val scope = MainScope()
            val store = TaskListStore(clock, zone, tasks, scope, submitOn = true, readAt = (clock.now() - 5 * 60).takeIf { tasks != null })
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
