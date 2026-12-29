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

private const val ON_TODAY = 2

/** As many as 1.2.0 keeps. */
private const val MOST = 200

/**
 * What happened, newest first. It reads nothing itself: the last read is the task list's, so every page tells the same time.
 * Called from the main thread only.
 */
public class NewsStore(
    private val tasks: TaskListStore,
    private val courses: CourseStore,
    private val clock: SuloClock,
    private val zone: TimeZone,
    /** Null until the first read is done. */
    initial: List<News>?,
    private val scope: CoroutineScope,
    private val gate: NewsGate = NewsGate {},
    /** `write.notificationsRead.enabled` from Sulo's public data. Off unless it says otherwise. */
    private var markOn: Boolean = false,
    /** Writes down which are read, or not read any more. */
    private val keep: (ids: Set<String>, seen: Boolean) -> Unit = { _, _ -> },
    /** Writes down which kinds may not notify. */
    private val keepSilent: (Set<NewsCategory>) -> Unit = {},
) {
    private var loaded: List<News>? = initial
    private var sulo: List<News> = emptyList()
    private var category: NewsCategory? = null
    private var courseId: String? = null
    private var silent: Set<NewsCategory> = emptySet()

    /** What "Urungkan" makes unread again. */
    private var marked: Set<String> = emptySet()
    private var undoJob: Job? = null

    private val mutable = MutableStateFlow(build())
    public val state: StateFlow<NewsState> = mutable.asStateFlow()

    init {
        tasks.state.onEach { look() }.launchIn(scope)
        courses.state.onEach { look() }.launchIn(scope)
    }

    /** For Swift, which needs something to draw before the first [observe] call comes back. */
    public fun current(): NewsState = state.value

    /** For Swift, which cannot collect a flow by itself. */
    public fun observe(onState: (NewsState) -> Unit): Subscription {
        val job = state.onEach { onState(it) }.launchIn(scope)
        return Subscription { job.cancel() }
    }

    public fun load(news: List<News>) {
        loaded = news
        look()
    }

    /** Messages from Sulo that were closed on Hari ini. */
    internal fun fromSulo(messages: List<News>) {
        if (messages == sulo) return
        sulo = messages
        look()
    }

    /** The clock has moved on. */
    public fun look() {
        mutable.value = build()
    }

    public fun refresh(): Unit = tasks.refresh()

    /** Null: all of them. Both together also when a notification leads here. */
    public fun filter(category: NewsCategory?, courseId: String?) {
        this.category = category
        this.courseId = courseId
        look()
    }

    /** One of them wherever it stands, also behind a filter. */
    public fun find(id: String): NewsRow? = loaded?.firstOrNull { it.id == id }?.let(::rowOf)

    /** The student tapped this one. */
    public fun open(id: String) {
        // Really opened now, so a swipe before it cannot be taken back any more.
        if (id in marked) offerBack(marked - id)
        val news = loaded?.firstOrNull { it.id == id }?.takeIf { !it.seen } ?: return
        mark(setOf(id))
        if (markOn) gate.opened(news.id)
    }

    /** The student swiped this one away. */
    public fun markRead(id: String): Unit = markHere { it.id == id }

    public fun markAll(): Unit = markHere { true }

    public fun undo() {
        val back = marked
        loaded = loaded?.map { if (it.id in back) it.copy(seen = false) else it }
        if (back.isNotEmpty()) keep(back, false)
        offerBack(emptySet())
    }

    public fun notify(category: NewsCategory, on: Boolean) {
        silent = if (on) silent - category else silent + category
        look()
        keepSilent(silent)
    }

    /** The public data was read. */
    internal fun allowMark(on: Boolean) {
        markOn = on
    }

    internal fun silence(categories: Set<NewsCategory>) {
        silent = categories
        look()
    }

    /** Everything of these kinds goes. */
    internal fun forget(kinds: Set<NewsKind>) {
        loaded = loaded?.filter { it.kind !in kinds }
        look()
    }

    internal fun forget() {
        loaded = emptyList()
        category = null
        courseId = null
        silent = emptySet()
        offerBack(emptySet())
    }

    /** Null for everything that has a page of its own. */
    public fun article(id: String): NewsArticle? {
        val news = visible().firstOrNull { it.id == id }?.takeIf { opens(it).first == NewsOpens.ARTICLE } ?: return null
        val row = rowOf(news)
        return NewsArticle(row.title, news.author, row.line, news.body, news.link)
    }

    /** The newest ones not read yet, for Hari ini. */
    internal fun latest(): List<NewsRow> = visible().filter { !it.seen }.take(ON_TODAY).map(::rowOf)

    /** For whoever comes back after a long pause. */
    internal fun unseenSince(at: Long): List<News> = visible().filter { !it.seen && it.at >= at && it.kind != NewsKind.SULO }

    internal fun hasUnread(): Boolean = visible().any { !it.seen }

    private fun mark(ids: Set<String>) {
        loaded = loaded?.map { if (it.id in ids) it.copy(seen = true) else it }
        look()
        keep(ids, true)
    }

    /** Only here: SIKOLA hears of what was really opened. */
    private fun markHere(which: (News) -> Boolean) {
        val ids = loaded.orEmpty().filter { !it.seen && which(it) }.map { it.id }.toSet()
        if (ids.isEmpty()) return
        mark(ids)
        offerBack(ids)
    }

    /** Offers to take these back, for a few seconds. Empty: no offer. */
    private fun offerBack(ids: Set<String>) {
        undoJob?.cancel()
        marked = ids
        look()
        if (ids.isEmpty()) return
        undoJob = scope.launch {
            delay(TaskListStore.UNDO_MS)
            marked = emptySet()
            look()
        }
    }

    private fun courseOf(news: News): Course? = courses.followed().firstOrNull { it.name == news.course }

    private fun visible(): List<News> {
        val now = clock.now()
        return (loaded.orEmpty() + sulo)
            .filter { (it.course.isEmpty() || courseOf(it) != null) && (it.until == null || now < it.until) }
            .sortedByDescending { it.at }
            .take(MOST)
    }

    private fun build(): NewsState {
        val followed = courses.followed()
        val chosen = followed.firstOrNull { it.id == courseId }
        val base = NewsState(
            category = category,
            categoryLabel = category?.let(NewsTexts::label) ?: NewsTexts.ALL_KINDS,
            courseId = chosen?.id,
            courseLabel = chosen?.shownName ?: NewsTexts.ALL_COURSES,
            courses = followed.map { NewsCourse(it.id, it.shownName) }.takeIf { it.size > 1 }.orEmpty(),
            notices = NewsTexts.notices(silent),
            refreshing = tasks.state.value.refreshing,
            notice = if (marked.isEmpty()) "" else NewsTexts.MARKED,
            canUndo = marked.isNotEmpty(),
        )
        if (loaded == null || courses.isLoading() || tasks.isLoading()) return base
        val all = visible()
        val shown = all.filter { (category == null || it.kind.category == category) && (chosen == null || it.course == chosen.name) }
        val now = clock.now()
        return base.copy(
            shows = when {
                all.isEmpty() -> NewsShow.NONE_YET
                shown.isEmpty() -> NewsShow.NO_MATCH
                else -> NewsShow.LIST
            },
            count = NewsTexts.count(all.count { !it.seen }, tasks.state.value.updated),
            unread = all.any { !it.seen },
            sections = shown.groupBy { NewsTexts.groupOf(it.at, now, zone) }.map { (group, news) -> NewsSection(group.title, news.map(::rowOf)) },
            noMatch = NewsTexts.noMatch(category, chosen?.shownName),
        )
    }

    private fun rowOf(news: News): NewsRow {
        val (opens, target) = opens(news)
        return NewsRow(
            news.id, news.kind.icon, NewsTexts.title(news), NewsTexts.line(news, courseOf(news)?.shownName.orEmpty(), clock.now(), zone),
            unread = !news.seen, opens, target, if (opens == NewsOpens.COURSE) tabOf(news.kind) else CourseTab.MATERIALS,
        )
    }

    private fun opens(news: News): Pair<NewsOpens, String> {
        val course = courseOf(news)
        return when {
            news.kind == NewsKind.HIDDEN || news.kind == NewsKind.REMOVED -> NewsOpens.NOTHING to ""
            news.kind == NewsKind.ANNOUNCEMENT || news.kind == NewsKind.SULO -> NewsOpens.ARTICLE to news.id
            news.taskId != null && tasks.find(news.taskId) != null -> NewsOpens.TASK to news.taskId
            news.kind.isPeriod -> NewsOpens.CALENDAR to news.due?.let { localDate(it, zone).toString() }.orEmpty()
            news.kind == NewsKind.SCHEDULE -> NewsOpens.CALENDAR to ""
            news.kind in FROM_NEOSIA || news.kind in FROM_SIPAKAMASE -> NewsOpens.STUDY to ""
            course != null && news.kind != NewsKind.OTHER -> NewsOpens.COURSE to course.id
            news.link.isNotEmpty() -> NewsOpens.LINK to news.link
            else -> NewsOpens.NOTHING to ""
        }
    }

    private fun tabOf(kind: NewsKind) = when (kind) {
        NewsKind.GRADE, NewsKind.GRADE_CHANGED -> CourseTab.GRADES
        NewsKind.TASK, NewsKind.DUE, NewsKind.INSTRUCTIONS, NewsKind.RETURNED, NewsKind.GROUP, NewsKind.COMMENT -> CourseTab.TASKS
        NewsKind.ATTENDANCE, NewsKind.NO_POINTS -> CourseTab.ATTENDANCE
        else -> CourseTab.MATERIALS
    }

    public companion object {
        /** The trial's page: made-up news, no request anywhere. */
        public fun sample(tasks: TaskListStore, courses: CourseStore, clock: SuloClock, start: SampleStart): NewsStore {
            val zone = TimeZone.currentSystemDefault()
            val all = sampleNews(clock.now(), zone)
            val news = when (start) {
                SampleStart.LOADING, SampleStart.ARRIVING -> null
                SampleStart.NONE_YET, SampleStart.NOTHING -> emptyList()
                SampleStart.LONG -> all.map { it.farTooLong() }
                else -> all
            }
            val scope = MainScope()
            val store = NewsStore(tasks, courses, clock, zone, news, scope)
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
