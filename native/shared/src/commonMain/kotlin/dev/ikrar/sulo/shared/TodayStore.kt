package dev.ikrar.sulo.shared

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.datetime.TimeZone

/**
 * The first page: what the other stores already know, in the order it matters now. It asks nobody anything itself.
 * Called from the main thread only.
 */
public class TodayStore(
    private val tasks: TaskListStore,
    private val courses: CourseStore,
    private val calendar: CalendarStore,
    private val clock: SuloClock,
    private val zone: TimeZone,
    study: StudyFacts,
    private val scope: CoroutineScope,
    private val news: NewsStore? = null,
    private val cover: GradeCover = GradeCover(),
    private val notices: NoticeStore? = null,
) {
    private var study = study
    private var goals: Pair<Int, Int?>? = null
    private var privacy = false
    private var held = false
    private var waved = false
    private val studyShown get() = cover.shown.value

    /** What led the page last, before any trouble took its card. */
    private var lead: Top? = null
    private val mutable = MutableStateFlow(build())
    public val state: StateFlow<TodayState> = mutable.asStateFlow()

    init {
        tasks.state.onEach { look() }.launchIn(scope)
        courses.state.onEach { look() }.launchIn(scope)
        calendar.state.onEach { look() }.launchIn(scope)
        cover.shown.onEach { look() }.launchIn(scope)
        notices?.state?.onEach { look() }?.launchIn(scope)
        news?.state?.onEach { look() }?.launchIn(scope)
    }

    /** For Swift, which needs something to draw before the first [observe] call comes back. */
    public fun current(): TodayState = state.value

    /** For Swift, which cannot collect a flow by itself. */
    public fun observe(onState: (TodayState) -> Unit): Subscription {
        val job = state.onEach { onState(it) }.launchIn(scope)
        return Subscription { job.cancel() }
    }

    /** The clock has moved on. The screens call this at every full minute and when they come back into view. */
    public fun look() {
        mutable.value = build()
    }

    public fun toggleStudy() {
        cover.toggle()
        look()
    }

    /** The tick in front of a task. It can be taken back in the list, as always. */
    public fun finish(id: String) {
        tasks.toggleDone(id)
        look()
    }

    public fun refresh(): Unit = calendar.refresh()

    /** Until Sulo is started again. */
    public fun waveHeld() {
        waved = true
        look()
    }

    internal fun follow(settings: Settings, held: Boolean) {
        privacy = settings.privacy
        this.held = held && settings.watch
        goals = settings.creditsAll to settings.mkpkLoad
        look()
    }

    internal fun load(facts: StudyFacts) {
        study = facts
        look()
    }

    /** Everything that came from there goes. */
    internal fun forget(account: Account) {
        study = study.without(account)
        look()
    }

    /** Null as well while attendance is not to be seen by others, and while nothing is read yet. */
    public fun classNow(): ClassNow? {
        if (privacy || tasks.isLoading() || courses.isLoading()) return null
        val f = facts()
        val on = f.running ?: return null
        val day = f.today.toEpochDays()
        return ClassNow(
            "${on.id} $day", on.title, initialsOf(on.title), on.slot.room, clockLabel(on.slot.end),
            Deadlines.at(day, on.slot.start, zone), Deadlines.at(day, on.slot.end, zone), f.scanOn,
        )
    }

    /** Null while nothing is read yet. */
    public fun widgets(): WidgetFacts? {
        if (tasks.isLoading() || courses.isLoading()) return null
        val f = calendar.facts()
        return widgetFactsOf(f, courses.followed(), f.classes.isNotEmpty() || study.neosiaAt != null, courses.state.value.scanOn)
    }

    private fun facts() = TodayFacts(calendar.facts(), tasks.all().filter { !it.isPast }, courses.followed(), study.aimedAt(goals), courses.state.value.scanOn, tasks::canSubmit, tasks.countdown, privacy, courses::hasNew, notices?.greeting)

    private fun build(): TodayState {
        val refreshing = tasks.state.value.refreshing || courses.state.value.refreshing
        if (tasks.isLoading() || courses.isLoading()) return TodayState(refreshing = refreshing, studyShown = studyShown)
        val f = facts()
        val study = f.study
        val told = notices?.current()
        val inClass = f.running != null
        // A running class keeps its card: the trouble is told in the row then.
        val own = topOf(f).let { if (refreshing) it.steadied(lead, f) else it }
        lead = own
        val top = own.let { if (told?.trouble == null || inClass) it else it.copy(card = told.trouble, cardMeeting = null) }
        val season = f.krs?.takeIf { top.hero.kind == HeroKind.KRS }
        val upcoming = upcomingOf(f, top)
        return TodayState(
            loading = false,
            date = dateLineOf(f),
            updated = tasks.state.value.updated,
            hero = top.hero,
            card = top.card,
            notice = told?.troubleRow?.takeIf { inClass } ?: told?.row,
            krs = season?.let { krsPart(it, f) },
            upcoming = upcoming,
            unfinished = unfinishedOf(f, top, upcoming),
            allLabel = "${TodayTexts.ALL} ${f.calendar.tasks.size}",
            noTasks = f.tasks.isEmpty(),
            needs = needsOf(f),
            study = studyOf(study, studyShown),
            studyShown = studyShown,
            semester = semesterOf(f),
            days = daysOf(f),
            daysCount = daysCountOf(f),
            news = news?.latest().orEmpty(),
            unread = news?.hasUnread() == true,
            refreshing = refreshing,
            held = held && !waved,
        )
    }

    public companion object {
        /** The trial's page: made-up numbers, no request anywhere. */
        public fun sample(tasks: TaskListStore, courses: CourseStore, calendar: CalendarStore, news: NewsStore, clock: SuloClock, start: SampleStart, cover: GradeCover = GradeCover(), notices: NoticeStore? = null): TodayStore {
            val zone = TimeZone.currentSystemDefault()
            return TodayStore(tasks, courses, calendar, clock, zone, sampleStudy(clock.now(), zone, start), MainScope(), news, cover, notices)
        }
    }
}
