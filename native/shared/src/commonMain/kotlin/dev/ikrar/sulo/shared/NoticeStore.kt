package dev.ikrar.sulo.shared

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil

private const val DAY_S = 86_400L

/** What the student has answered, kept on the device. */
public data class NoticeMemory(
    /** Messages closed, by id. */
    val closed: Set<String> = emptySet(),
    val versionLater: Pair<Int, Long>? = null,
    val askLater: Long? = null,
    val askDone: Boolean = false,
    /** Courses whose arrival was told. */
    val coursesSeen: Boolean = false,
    /** The version whose news was shown. */
    val whatsNewSeen: Boolean = true,
)

/** What came from outside: Sulo's public data, and how the last read of SIKOLA went. */
public data class NoticeFacts(
    val trouble: Trouble? = null,
    val broadcasts: List<Broadcast> = emptyList(),
    val version: NewVersion? = null,
    /** Courses that were not there last time. */
    val newCourses: Int = 0,
    /** The owner asks how Sulo is doing, and this student has used it long enough. */
    val asks: Boolean = false,
    /** From the owner, for a day without classes: a title and a line. */
    val greeting: Pair<String, String>? = null,
)

/**
 * Trouble, new versions and messages: which one is told, and where. On Hari ini at most one card and one row; whoever loses waits.
 * Called from the main thread only.
 */
public class NoticeStore(
    private val tasks: TaskListStore,
    private val news: NewsStore,
    private val phone: PhoneKind,
    private val clock: SuloClock,
    private val zone: TimeZone,
    private val scope: CoroutineScope,
    private var facts: NoticeFacts = NoticeFacts(),
    memory: NoticeMemory = NoticeMemory(),
    /** What the student just answered, to be kept on the phone. */
    private val keep: (before: NoticeMemory, now: NoticeMemory) -> Unit = { _, _ -> },
) {
    public var memory: NoticeMemory = memory
        private set
    private var sessionEnded = false
    private var readOnly = false
    private var opened: String? = if (memory.whatsNewSeen) null else NEWS
    private val mutable = MutableStateFlow(build())
    public val state: StateFlow<NoticeState> = mutable.asStateFlow()

    init {
        tasks.state.onEach { look() }.launchIn(scope)
        tellKabar()
    }

    internal val greeting: Pair<String, String>? get() = facts.greeting

    /** For Swift, which needs something to draw before the first [observe] call comes back. */
    public fun current(): NoticeState = state.value

    /** For Swift, which cannot collect a flow by itself. */
    public fun observe(onState: (NoticeState) -> Unit): Subscription {
        val job = state.onEach { onState(it) }.launchIn(scope)
        return Subscription { job.cancel() }
    }

    /** The clock has moved on: a message ends, a date comes. */
    public fun look() {
        mutable.value = build()
    }

    public fun load(next: NoticeFacts) {
        facts = next
        // Told and looked at: the next ones are told again.
        if (next.newCourses == 0) memory = memory.copy(coursesSeen = false)
        tellKabar()
        look()
    }

    internal fun session(ended: Boolean) {
        sessionEnded = ended
        look()
    }

    /** What the store can do itself. For whatever [NoticeAct.leadsOut] it only puts the sheet away. */
    public fun press(button: NoticeButton) {
        when (button.act) {
            NoticeAct.READ -> opened = button.target
            NoticeAct.OPEN_GATE -> readOnly = false
            NoticeAct.READ_ONLY -> readOnly = true
            NoticeAct.LATER -> later(button.target)
            NoticeAct.CLOSE -> close(button.target)
            NoticeAct.OPEN_FORM -> close(ASK)
            NoticeAct.OPEN_COURSES -> close(COURSES)
            else -> Unit
        }
        if (button.act != NoticeAct.READ) leave()
        look()
    }

    /** The sheet was pulled away. */
    public fun leave() {
        if (opened == NEWS) answer(memory.copy(whatsNewSeen = true))
        opened = null
        look()
    }

    internal fun forget() {
        memory = NoticeMemory()
        facts = facts.copy(trouble = null, newCourses = 0)
        opened = null
        sessionEnded = false
        tellKabar()
        look()
    }

    private fun answer(next: NoticeMemory) {
        val before = memory
        memory = next
        if (next != before) keep(before, next)
    }

    private fun later(id: String) {
        val now = clock.now()
        answer(
            when (id) {
                VERSION -> facts.version?.let { memory.copy(versionLater = it.code to now) } ?: memory
                // The second time is the last.
                ASK -> if (memory.askLater == null) memory.copy(askLater = now) else memory.copy(askDone = true)
                else -> memory
            },
        )
    }

    private fun close(id: String) {
        answer(
            when (id) {
                ASK -> memory.copy(askDone = true)
                COURSES -> memory.copy(coursesSeen = true)
                NEWS -> memory.copy(whatsNewSeen = true)
                else -> memory.copy(closed = memory.closed + id)
            },
        )
        tellKabar()
    }

    /** A closed message can still be read there, until it ends. */
    private fun tellKabar(): Unit = news.fromSulo(
        facts.broadcasts.filter { it.id in memory.closed }.map { News("sulo-${it.id}", NewsKind.SULO, it.start, it.title, body = it.body, seen = true, until = it.end) },
    )

    private fun build(): NoticeState {
        val now = clock.now()
        val version = facts.version
        val due = version?.takeIf { it.required && (it.requiredFrom == null || now >= it.requiredFrom) }
        val live = facts.broadcasts.filter { now in it.start until it.end }.sortedWith(compareBy<Broadcast> { it.level }.thenByDescending { it.start })
        val open = live.filter { it.id !in memory.closed || it.level == BroadcastLevel.IMPORTANT }
        val trouble = if (due != null) null else facts.trouble?.takeIf { !sessionEnded || it.kind < TroubleKind.SESSION_ENDED } ?: Trouble(TroubleKind.SESSION_ENDED).takeIf { sessionEnded }
        // The card leads to the reason, so the reason needs no row of its own. Also when it was closed there before.
        val why = live.firstOrNull { it.level == BroadcastLevel.TROUBLE }?.takeIf { trouble?.kind == TroubleKind.UNREACHABLE }
        val card = if (due != null) mustCard() else trouble?.let { cardOf(it, why) }
        return NoticeState(
            gate = due?.takeIf { !readOnly || !it.readOnlyAllowed }?.let(::gateOf),
            trouble = card,
            troubleRow = card?.let(::asRow),
            row = if (due != null) null else rowOf(open.filter { it != why }, version, trouble != null, now),
            sheet = opened?.let { sheetOf(it, live, version, now) },
            newer = version?.let { NoticeRow(VERSION, TodayIcon.APP, YouTexts.VERSION_LINE, NoticeTexts.available(it.name), read(VERSION), read(VERSION, NoticeTexts.LOOK, main = true)) },
            updateLink = version?.link.orEmpty(),
        )
    }

    // The card on the sky

    private fun mustCard() = TodayCard(
        TodayIcon.SULO, NoticeTexts.SULO_MUST, tasks.readAt()?.let { "Ini data terakhirmu, ${dayOf(it)}" }.orEmpty(), open = NoticeButton("", NoticeAct.OPEN_GATE),
    )

    private fun cardOf(trouble: Trouble, why: Broadcast?): TodayCard {
        val title = NoticeTexts.troubleTitle(trouble.kind)
        fun plain(icon: TodayIcon, line: String, button: NoticeButton? = null, open: NoticeButton? = null) = TodayCard(icon, title, line, notice = button, open = open)
        return when (trouble.kind) {
            TroubleKind.STOPPED -> plain(TodayIcon.SULO, trouble.words.ifEmpty { NoticeTexts.STILL_THERE })
            TroubleKind.SESSION_ENDED -> plain(TodayIcon.SULO, lastFrom(), NoticeButton(YouTexts.SIGN_IN_AGAIN, NoticeAct.SIGN_IN, main = true))
            TroubleKind.OFFLINE -> plain(TodayIcon.SULO, lastFrom())
            TroubleKind.CHANGED -> plain(TodayIcon.SULO, NoticeTexts.STILL_THERE)
            TroubleKind.NEEDS_SIKOLA -> plain(TodayIcon.NOTICE, "Setelah itu Sulo lanjut memperbarui", NoticeButton(NoticeTexts.OPEN_SIKOLA, NoticeAct.OPEN_SIKOLA, main = true))
            TroubleKind.RESTING -> plain(TodayIcon.CLOCK, NoticeTexts.STILL_THERE)
            TroubleKind.UNREACHABLE -> plain(TodayIcon.SULO, if (why == null) "Sulo mencoba lagi nanti" else NoticeTexts.READ_WHY, open = why?.let { read(it.id) })
        }
    }

    private fun asRow(card: TodayCard) = NoticeRow("trouble", card.icon, card.title, card.line, card.open ?: card.notice, card.notice)

    // The row on the page

    private fun rowOf(messages: List<Broadcast>, version: NewVersion?, troubled: Boolean, now: Long): NoticeRow? {
        val message = messages.firstOrNull()
        val waits = version != null && !version.required && memory.versionLater?.let { (code, at) -> code == version.code && now - at < LATER_DAYS * DAY_S } == true
        return when {
            version != null && version.required ->
                NoticeRow(VERSION, TodayIcon.APP, NoticeTexts.SULO_MUST, NoticeTexts.until(lastDay(version)), read(VERSION), read(VERSION, NoticeTexts.UPDATE, main = true))
            message != null -> NoticeRow(
                message.id, if (message.level == BroadcastLevel.INFO) TodayIcon.NOTICE else TodayIcon.SULO, message.title, message.line, read(message.id),
                button = read(message.id, NoticeTexts.LOOK).takeIf { message.level == BroadcastLevel.IMPORTANT }, closes = message.level != BroadcastLevel.IMPORTANT,
            )
            version != null && !waits -> NoticeRow(VERSION, TodayIcon.APP, NoticeTexts.available(version.name), NoticeTexts.OPTIONAL, read(VERSION), read(VERSION, NoticeTexts.LOOK))
            facts.newCourses > 0 && !memory.coursesSeen ->
                NoticeButton(NoticeTexts.LOOK, NoticeAct.OPEN_COURSES).let { NoticeRow(COURSES, TodayIcon.MATERIAL, NoticeTexts.courses(facts.newCourses), NoticeTexts.COURSES_LINE, it, it) }
            // Not the moment to ask while something is wrong, or while a newer version might answer it.
            facts.asks && !troubled && version == null && !memory.askDone && memory.askLater?.let { now - it < LATER_DAYS * DAY_S } != true ->
                NoticeRow(ASK, TodayIcon.SULO, NoticeTexts.ASK_TITLE, NoticeTexts.ASK_LINE, read(ASK), closes = true)
            else -> null
        }
    }

    /** What the cross on the row does. A question that is waved away may come once more. */
    public fun closeRow(row: NoticeRow): Unit = press(NoticeButton("", if (row.id == ASK) NoticeAct.LATER else NoticeAct.CLOSE, row.id))

    // The sheets

    private fun sheetOf(id: String, live: List<Broadcast>, version: NewVersion?, now: Long): NoticeSheet? = when (id) {
        VERSION -> version?.let(::versionSheet)
        NEWS_AHEAD -> version?.let { NoticeSheet(id, NoticeTexts.newIn(it.name), "", listOf(it.notes), emptyList(), listOf(LEAVE)) }
        ASK -> NoticeSheet(
            id, NoticeTexts.ASK_TITLE, "", listOf(NoticeTexts.ASK_BODY), emptyList(),
            listOf(
                NoticeButton(NoticeTexts.ASK_FILL, NoticeAct.OPEN_FORM, ASK, main = true), NoticeButton(NoticeTexts.LATER, NoticeAct.LATER, ASK),
                NoticeButton(NoticeTexts.ASK_NEVER, NoticeAct.CLOSE, ASK),
            ),
        )
        NEWS -> NoticeSheet(
            id, YouTexts.NEW_TITLE, "", emptyList(), YouTexts.newThings,
            listOf(NoticeButton(NoticeTexts.START_USING, NoticeAct.LEAVE, main = true), NoticeButton(YouTexts.ALL_NEW, NoticeAct.OPEN_ALL_NEW)),
        )
        // A message that has ended meanwhile leaves nothing to read.
        else -> live.firstOrNull { it.id == id }?.let { messageSheet(it, version, now) }
    }

    private fun messageSheet(message: Broadcast, version: NewVersion?, now: Long): NoticeSheet {
        val main = when (message.action) {
            BroadcastAction.OPEN_SIKOLA -> NoticeButton(NoticeTexts.OPEN_SIKOLA, NoticeAct.OPEN_SIKOLA, main = true)
            // Without a newer version there is nothing to open.
            BroadcastAction.OPEN_UPDATE -> version?.let { read(VERSION, NoticeTexts.UPDATE, main = true) }
            BroadcastAction.NONE -> null
        }
        val away = if (message.level == BroadcastLevel.IMPORTANT || message.id in memory.closed) LEAVE else NoticeButton(NoticeTexts.CLOSE_MESSAGE, NoticeAct.CLOSE, message.id)
        val line = "${NewsTexts.FROM_SULO}, ${momentOf(message.start, now)}"
        return NoticeSheet(message.id, message.title, line, message.body.split("\n\n").map { it.trim() }.filter { it.isNotEmpty() }, emptyList(), listOfNotNull(main, away))
    }

    private fun versionSheet(version: NewVersion): NoticeSheet {
        val day = version.requiredFrom?.takeIf { version.required }
        val body = listOfNotNull(day?.let { NoticeTexts.stopsOn(dayName(it)) }, version.notes.takeIf { it.isNotEmpty() }, NoticeTexts.viaLaptop().takeIf { !phone.android })
        val last = if (version.required) LEAVE else NoticeButton(NoticeTexts.LATER, NoticeAct.LATER, VERSION)
        return NoticeSheet(VERSION, if (day != null) NoticeTexts.before(dayName(day)) else NoticeTexts.sheetTitle(version.name), "", body, emptyList(), ways() + last)
    }

    private fun gateOf(version: NewVersion): UpdateGate {
        val news = read(NEWS_AHEAD, NoticeTexts.WHAT_IS_NEW).takeIf { phone.android && version.notes.isNotEmpty() }
        return UpdateGate(
            NoticeTexts.SULO_MUST, NoticeTexts.gateLine(phone),
            ways() + listOfNotNull(news, NoticeButton(NoticeTexts.LAST_DATA, NoticeAct.READ_ONLY).takeIf { version.readOnlyAllowed }),
        )
    }

    /** An Android opens the file in its browser; an iPhone gets a new version from a laptop. */
    private fun ways() = if (phone.android) {
        listOf(NoticeButton(NoticeTexts.DOWNLOAD, NoticeAct.DOWNLOAD, main = true))
    } else {
        listOf(NoticeButton(NoticeTexts.SEND_LINK, NoticeAct.SEND_LINK, main = true), NoticeButton(NoticeTexts.SHOW_HOW, NoticeAct.SHOW_HOW))
    }

    private fun read(id: String, label: String = "", main: Boolean = false) = NoticeButton(label, NoticeAct.READ, id, main)

    // Days and hours

    private fun lastFrom() = NoticeTexts.lastFrom(tasks.readAt()?.let { momentOf(it, clock.now(), " pukul ") }.orEmpty())

    /** "hari ini pukul 09.24", "kemarin pukul 21.10", "9 Desember pukul 08.00" */
    private fun momentOf(at: Long, now: Long, between: String = " pukul "): String {
        val day = localDate(at, zone)
        val today = localDate(now, zone)
        return when (day.daysUntil(today)) {
            0 -> "hari ini"
            1 -> "kemarin"
            else -> dateLabel(day, today)
        } + between + clockLabel(at, zone)
    }

    private fun dayOf(at: Long) = dateLabel(localDate(at, zone), localDate(clock.now(), zone))

    /** The coming days by name, later ones by date. */
    private fun dayName(at: Long): String {
        val day = localDate(at, zone)
        val today = localDate(clock.now(), zone)
        return if (today.daysUntil(day) in 0..6) weekday(day.dayOfWeek.ordinal) else dateLabel(day, today)
    }

    /** The last day this version still reads SIKOLA. */
    private fun lastDay(version: NewVersion) = dayName((version.requiredFrom ?: clock.now()) - 1)

    public companion object {
        public const val LATER_DAYS: Int = 3
        internal const val VERSION = "version"
        internal const val NEWS_AHEAD = "news-ahead"
        internal const val NEWS = "news"
        internal const val ASK = "ask"
        internal const val COURSES = "courses"
        private val LEAVE = NoticeButton(NoticeTexts.LEAVE, NoticeAct.LEAVE)

        /** The trial's page: made-up trouble and messages, no request anywhere. */
        public fun sample(tasks: TaskListStore, news: NewsStore, phone: PhoneKind, clock: SuloClock, start: SampleNotice): NoticeStore {
            val zone = TimeZone.currentSystemDefault()
            return NoticeStore(tasks, news, phone, clock, zone, MainScope(), start.facts(clock.now(), zone, phone), NoticeMemory(whatsNewSeen = start != SampleNotice.UPDATED))
        }
    }
}
