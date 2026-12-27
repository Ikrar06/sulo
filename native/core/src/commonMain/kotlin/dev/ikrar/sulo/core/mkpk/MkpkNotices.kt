package dev.ikrar.sulo.core.mkpk

import dev.ikrar.sulo.core.account.isAccountPending
import dev.ikrar.sulo.core.calendar.AcademicEvent
import dev.ikrar.sulo.core.calendar.EventCategory
import dev.ikrar.sulo.core.neosia.NeosiaData
import dev.ikrar.sulo.core.neosia.isNeosiaOn
import dev.ikrar.sulo.core.neosia.readNeosia
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.prefs.readPrefs
import dev.ikrar.sulo.core.sipakamase.SIPAKAMASE_DATA_PREFIX
import dev.ikrar.sulo.core.sipakamase.StatusNews
import dev.ikrar.sulo.core.sipakamase.isSipakamaseOn
import dev.ikrar.sulo.core.sipakamase.readNews
import dev.ikrar.sulo.core.sipakamase.readSipakamaseData
import dev.ikrar.sulo.core.sipakamase.writeNews
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.core.time.DayWindow
import dev.ikrar.sulo.core.time.daysBetween
import dev.ikrar.sulo.core.time.localParts
import kotlin.coroutines.cancellation.CancellationException

private const val SENT_KEY = "${SIPAKAMASE_DATA_PREFIX}noticeSent"
private const val LEAD_DAYS = 30
private const val MAX_PER_RUN = 3

public enum class MkpkNoticeKind {
    /** [MkpkNotice.status] is new, in SIPAKAMASE's own words. */
    STATUS_CHANGED,

    /** A course of the KRS is not passed, and the grades close in [MkpkNotice.days] days. */
    NOT_PASSED,

    /** A passed course is not in the KRS while its window is open. */
    NOT_IN_KRS,
}

/** The app shows it under "mkpk|" and the key. */
public data class MkpkNotice(val kind: MkpkNoticeKind, val key: String, val name: String, val days: Int? = null, val status: String? = null)

/** The last day lecturers can enter grades, from today on. */
internal fun nextGradeDeadline(events: List<AcademicEvent>, today: String): String? =
    events.filter { it.category == EventCategory.GRADES && "batas-akhir-penginputan-nilai" in it.id }.map { it.lastDay }.filter { it >= today }.minOrNull()

/** The first day of the KRS window that is open. */
internal fun openKrsWindow(events: List<AcademicEvent>, today: String): String? =
    events.firstOrNull { it.category == EventCategory.KRS && today in it.start..it.lastDay }?.start

/** What may be told now, at most three at once. News first; a reminder once for each course and each deadline or window. */
internal fun mkpkNotices(reminders: List<MkpkReminder>, news: List<StatusNews>, events: List<AcademicEvent>, sent: Set<String>, today: String): List<MkpkNotice> {
    val changes = news.map { MkpkNotice(MkpkNoticeKind.STATUS_CHANGED, "news:${it.at}:${it.name}", it.name, status = it.to) }
    val deadline = nextGradeDeadline(events, today)
    val days = deadline?.let { daysBetween(today, it) }?.takeIf { it <= LEAD_DAYS }
    val window = openKrsWindow(events, today)
    val due = reminders.mapNotNull { reminder ->
        val name = reminder.name.orEmpty()
        when {
            reminder.kind == MkpkReminderKind.NOT_PASSED && days != null -> MkpkNotice(MkpkNoticeKind.NOT_PASSED, "a:$deadline:$name", name, days)
            reminder.kind == MkpkReminderKind.NOT_IN_KRS && window != null -> MkpkNotice(MkpkNoticeKind.NOT_IN_KRS, "c:$window:$name", name)
            else -> null
        }
    }
    return (changes + due.filter { it.key !in sent }.distinctBy { it.key }).take(MAX_PER_RUN)
}

public fun interface MkpkNotifier {
    public suspend fun show(notice: MkpkNotice)
}

/** Notes what it will show before showing it, so nothing is told twice. Sends no request. Gives how many were shown. */
public suspend fun runMkpkNotices(
    store: KeyValueStore, turn: StoreTurn, clock: Clock, events: List<AcademicEvent>, names: Comparator<String>, notifier: MkpkNotifier,
): Int {
    val notices = turn.run { planAndNote(store, clock, events, names) }
    return notices.count { notice ->
        try {
            notifier.show(notice)
            true
        } catch (stopped: CancellationException) {
            throw stopped
        } catch (_: Exception) {
            false
        }
    }
}

private suspend fun planAndNote(store: KeyValueStore, clock: Clock, events: List<AcademicEvent>, names: Comparator<String>): List<MkpkNotice> {
    if (!isSipakamaseOn(store) || isAccountPending(store)) return emptyList()
    val prefs = readPrefs(store)
    val news = readNews(store)
    if (!prefs.mkpkReminders) {
        // Nobody asked for it, so it does not wait either.
        if (news.isNotEmpty()) writeNews(store, emptyList())
        return emptyList()
    }
    val local = localParts(clock.nowSeconds(), clock.timeZone())
    val quiet = prefs.reminders.quiet
    if (quiet.enabled && DayWindow(quiet.startMin, quiet.endMin).contains(local.minuteOfDay)) return emptyList()

    val hasNeosia = isNeosiaOn(store)
    val progress = mkpkProgress(if (hasNeosia) readNeosia(store) else NeosiaData.EMPTY, if (hasNeosia) readMkpkTranscript(store) else null, names)
    val sent = store.readJson<Map<String, String>>(SENT_KEY).orEmpty()
    val notices = mkpkNotices(mkpkReminders(readSipakamaseData(store), progress), news, events, sent.keys, local.dateKey)
    val (told, reminded) = notices.partition { it.kind == MkpkNoticeKind.STATUS_CHANGED }
    if (reminded.isNotEmpty()) store.writeJson(SENT_KEY, sent + reminded.associate { it.key to local.dateKey })
    if (told.isNotEmpty()) writeNews(store, news.drop(told.size))
    return notices
}
