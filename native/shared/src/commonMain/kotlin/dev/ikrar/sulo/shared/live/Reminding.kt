package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.account.readPending
import dev.ikrar.sulo.core.calendar.AcademicCalendar
import dev.ikrar.sulo.core.model.ChangeLogEntry
import dev.ikrar.sulo.core.neosia.NeosiaModule
import dev.ikrar.sulo.core.neosia.NeosiaSessionEvent
import dev.ikrar.sulo.core.neosia.isNeosiaOn
import dev.ikrar.sulo.core.notify.ChannelKind
import dev.ikrar.sulo.core.reminders.CycleRequest
import dev.ikrar.sulo.core.reminders.Notice
import dev.ikrar.sulo.core.reminders.NoticeKind
import dev.ikrar.sulo.core.reminders.Source
import dev.ikrar.sulo.core.reminders.parseNotificationId
import dev.ikrar.sulo.core.reminders.readCampusDates
import dev.ikrar.sulo.core.reminders.runNotifyCycle
import dev.ikrar.sulo.core.remote.readRemoteConfig
import dev.ikrar.sulo.core.sipakamase.ConnectionState
import dev.ikrar.sulo.core.sipakamase.readConnection
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.UserEdits
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.tasks.of
import dev.ikrar.sulo.core.write.WriteFeature
import dev.ikrar.sulo.core.write.writeAllowed
import dev.ikrar.sulo.shared.HandIn
import dev.ikrar.sulo.shared.colorsOf
import dev.ikrar.sulo.shared.initialsOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone

/** The phone's notifications. */
public interface NoticeBoard {
    /** Sulo is on the screen: news is seen there already. */
    public val isOpen: Boolean

    /** Without the student's leave nothing appears, and nothing is asked. */
    public suspend fun show(notice: PhoneNotice)

    /** Look again then. Null: nothing is waited for. */
    public fun wakeAt(at: Long?)

    /** Takes away those that are no longer true. */
    public fun remove(isOver: (id: String) -> Boolean)
}

/** Says what is due, from what the phone holds already. Asks nothing of any site. */
internal class Reminding(
    private val core: LiveCore,
    private val turn: StoreTurn,
    private val zone: () -> TimeZone,
) {
    private val store = core.store

    /** One at a time: two would both find the same thing untold. */
    private val one = Mutex()

    suspend fun run(board: NoticeBoard): Unit = one.withLock {
        val user = currentUser(store)
        if (user == null || readPending(store) != null) {
            board.wakeAt(null)
            board.remove { true }
            return@withLock
        }
        val now = core.clock.nowSeconds()
        val facts = factsOf(user, now)
        val request = CycleRequest(now, zone().id, readCampusDates(store, core.calendar()), endedElsewhere())
        val result = runNotifyCycle(store, turn, request) { _, notice ->
            if (!board.isOpen || notice.kind !in SEEN_IN_SULO) {
                val said = facts.say(notice)
                board.remove { isReplaced(it, said.id) }
                board.show(said)
            }
        }
        board.wakeAt(result.nextAt)
        board.remove(facts::isOver)
    }

    /** Nothing of whoever was here before stays, and a look that is under way cannot put it back. */
    suspend fun silence(board: NoticeBoard): Unit = one.withLock {
        board.wakeAt(null)
        board.remove { true }
    }

    /** "3 jam lagi" takes the place of "1 hari lagi", and one summary that of the last. */
    private fun isReplaced(old: String, new: String): Boolean {
        val about = parseNotificationId(new)
        return old != new && (about.eventId != null || about.kind == SUMMARY) && parseNotificationId(old) == about
    }

    suspend fun snooze(edits: UserEdits, eventId: Long) {
        val until = core.clock.nowSeconds() + SNOOZE_SEC
        edits.taskState { all -> all + (eventId.toString() to all.of(eventId).copy(snoozedUntil = until)) }
    }

    /** In Sulo alone. */
    suspend fun tick(edits: UserEdits, eventId: Long) {
        val now = core.clock.nowSeconds()
        edits.taskState { all -> all + (eventId.toString() to all.of(eventId).copy(doneManually = true, doneAt = now)) }
    }

    private suspend fun factsOf(user: Long, now: Long): Facts {
        val kept = readTasks(store, user)
        val log = readUser(store, user, UserKeys.changes)
        return Facts(kept, log, now, zone(), writeAllowed(readRemoteConfig(store), WriteFeature.SUBMIT))
    }

    /** SIKOLA's own session is the core's to judge. */
    private suspend fun endedElsewhere(): List<Source> = listOfNotNull(
        Source.NEOSIA.takeIf { isNeosiaOn(store) && NeosiaModule(store, core.clock, turn).sessionLog().lastOrNull()?.event == NeosiaSessionEvent.NEEDS_LOGIN },
        Source.SIPAKAMASE.takeIf { readConnection(store).state == ConnectionState.NEEDS_LOGIN },
    )

    /** What the phone holds at this moment, to put a notice into words with. */
    private class Facts(kept: KeptTasks, private val log: List<ChangeLogEntry>, now: Long, zone: TimeZone, maySubmit: Boolean) {
        private val courses = coursesOf(kept.courses).associateBy { it.id }
        private val colors = colorsOf(courses.values.toList())
        private val open = tasksOf(kept).filter { !it.done && !it.isPast }
        private val openIds = open.map { it.id }.toSet()
        private val sendable = open.filter { maySubmit && it.handIn == HandIn.UPLOAD }.map { it.id }.toSet()
        private val words = NoticeFacts(
            now, zone,
            courseName = { id -> courses[id?.toString()]?.shownName.orEmpty() },
            newsOf = { notice -> newsOf(notice.news, kept, zone) },
            pending = kept.pending(openIds),
            canSubmit = { it.eventId.toString() in sendable },
        )

        fun say(notice: Notice): PhoneNotice {
            val course = courses[(notice.task?.takeIf { notice.kind == NoticeKind.TASK }?.courseId ?: notice.courseId)?.toString()]
            return phoneNotice(notice, words, course?.let { NoticeTile(initialsOf(it.shownName), colors.getValue(it.id)) })
        }

        /** The task is done, or the news was read in Sulo. */
        fun isOver(id: String): Boolean {
            val about = parseNotificationId(id)
            val told = log.filter { if (about.entryId != null) it.id == about.entryId else about.courseId != null && it.change.courseId == about.courseId }
            return when {
                about.eventId != null -> about.eventId.toString() !in openIds
                told.isNotEmpty() -> told.all { it.seen }
                about.kind == SUMMARY -> openIds.isEmpty()
                else -> false
            }
        }
    }

    internal companion object {
        /** The first part of the id of several deadlines together. */
        private const val SUMMARY = "summary"
        private val SEEN_IN_SULO = setOf(NoticeKind.NEWS, NoticeKind.NEWS_SUMMARY)

        /** Told once, when Sulo stops looking because nobody opened it for so long. */
        val PAUSED = PhoneNotice(
            "watch|paused", ChannelKind.PAUSED, "Pemantauan dijeda", listOf("Sulo sudah 14 hari tidak dibuka. Buka Sulo untuk memantau lagi."),
        )
    }
}
