package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.calendar.AcademicEvent
import dev.ikrar.sulo.core.calendar.EventCategory
import dev.ikrar.sulo.core.calendar.EventStage
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.notify.ChannelKind
import dev.ikrar.sulo.core.notify.channelKindOf
import dev.ikrar.sulo.core.reminders.MorningCounts
import dev.ikrar.sulo.core.reminders.Notice
import dev.ikrar.sulo.core.reminders.NoticeKind
import dev.ikrar.sulo.core.reminders.Nudge
import dev.ikrar.sulo.core.reminders.Source
import dev.ikrar.sulo.core.reminders.notificationId
import dev.ikrar.sulo.shared.CourseColor
import dev.ikrar.sulo.shared.Deadlines
import dev.ikrar.sulo.shared.MascotMood
import dev.ikrar.sulo.shared.News
import dev.ikrar.sulo.shared.NewsKind
import dev.ikrar.sulo.shared.NewsTexts
import dev.ikrar.sulo.shared.SkyMood
import dev.ikrar.sulo.shared.clockLabel
import dev.ikrar.sulo.shared.cutMiddle
import dev.ikrar.sulo.shared.dateLabel
import dev.ikrar.sulo.shared.localDate
import dev.ikrar.sulo.shared.weekday
import kotlin.experimental.ExperimentalObjCName
import kotlin.native.ObjCName
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil

/** Swift has another NoticeAct, of the messages inside Sulo. */
@OptIn(ExperimentalObjCName::class)
@ObjCName("PhoneNoticeAct")
public enum class NoticeAct(public val label: String) {
    /** Opens the page to hand in; nothing is ever sent from a notification. */
    SUBMIT("Kumpulkan"),
    SNOOZE("Tunda 1 jam"),

    /** Only in Sulo, unless the student chose otherwise in the settings. */
    DONE("Selesai"),
}

/** Where a tap leads. */
public enum class NoticePlace { TODAY, TASK, TASKS, /** One piece of news: to what it is about. */ NEWS, ALL_NEWS, COURSE, CALENDAR, SIGN_IN, ACCOUNTS, NEOSIA }

/** [id]: a task, a piece of news, a course, a day such as "2026-11-18", or the account to sign in to. */
public data class NoticeTap(val to: NoticePlace, val id: String = "")

/** The course at the right, as Sulo draws it. */
public data class NoticeTile(val initials: String, val color: CourseColor)

/**
 * The wide picture of an opened notification: Sulo under a sky, for a deadline with its time. It never says more than
 * the title. The time left is not on it, because a picture does not change along.
 */
@OptIn(ExperimentalObjCName::class)
@ObjCName("NoticeSky")
public data class NoticeCard(val sky: SkyMood, val mood: MascotMood, /** "23.59"; empty for a grade. */ val clock: String = "", /** "Malam ini" */ val day: String = "")

/**
 * A notification in words. The phone may show one line of the title and nothing else, so the time or the fact stands
 * there. Never a grade, an IPK or a lecturer's comment.
 */
public class PhoneNotice(
    public val id: String,
    public val channel: ChannelKind,
    public val title: String,
    /** Under each other. */
    public val lines: List<String>,
    public val acts: List<NoticeAct> = emptyList(),
    /** The task it is about. */
    public val taskId: String? = null,
    /** When it is no longer true: the deadline itself. */
    public val until: Long? = null,
    public val tile: NoticeTile? = null,
    public val card: NoticeCard? = null,
    public val tap: NoticeTap = NoticeTap(NoticePlace.TODAY),
) {
    /** All that a locked phone shows when it hides the rest. */
    public val covered: String get() = when (channel) {
        ChannelKind.NEWS -> "1 kabar"
        ChannelKind.DUE -> when {
            taskId != null -> "1 tenggat"
            // "3 tenggat hari ini" names nothing either.
            tap.to == NoticePlace.TASKS -> title
            else -> "1 pengingat"
        }
        else -> "Pesan dari Sulo"
    }

    public val body: String get() = lines.joinToString("\n")
}

/** What the words need besides the notice. */
internal class NoticeFacts(
    /** When it is shown, not when it was planned. */
    val now: Long,
    val zone: TimeZone,
    /** As the student calls it. */
    val courseName: (Long?) -> String,
    /** The news of one notice, as the page tells it. */
    val newsOf: (Notice) -> List<News>,
    /** What waits, the overdue too. */
    val pending: List<Task> = emptyList(),
    /** Handing in is switched on, and possible for this task. */
    val canSubmit: (Task) -> Boolean = { false },
)

internal const val SNOOZE_SEC = 3_600L
private const val MINUTE = 60L

/** In minutes of the day. */
private const val NOON = 720
private const val MOST_OF_A_YEAR = 300

/** Two lines of a notification at most. */
private const val NAME_MAX = 90
private const val SHORT_NAME = 40
private const val EACH_MOST = 3

private fun name(text: String, most: Int = NAME_MAX): String = cutMiddle(text.trim().replace(Regex("\\s+"), " ")) { it.length <= most }

/** "3 jam", "2 jam 40 menit", "45 menit". An alarm that comes a moment late still says "3 jam". */
internal fun leftLabel(seconds: Long): String {
    val exact = maxOf(1, (seconds + MINUTE / 2) / MINUTE)
    if (exact < 60) return "$exact menit"
    val minutes = (exact + 2) / 5 * 5
    if (minutes >= 1_440) return "${minutes / 1_440} hari"
    val rest = minutes % 60
    return "${minutes / 60} jam" + if (rest == 0L) "" else " $rest menit"
}

/** "Kuis 1, Modul 2, dan 3 lainnya". */
private fun listed(names: List<String>, all: Int = names.size): String {
    val parts = names.take(2) + listOfNotNull((all - 2).takeIf { it > 0 }?.let { "$it lainnya" })
    return if (parts.size < 3) parts.joinToString(" dan ") else parts.dropLast(1).joinToString(", ") + ", dan " + parts.last()
}

/** Null today. */
private fun NoticeFacts.dayOf(at: Long): String? {
    val today = localDate(now, zone)
    val day = localDate(at, zone)
    return when (today.daysUntil(day)) {
        0 -> null
        1 -> "besok"
        in 2..6 -> weekday(day.dayOfWeek.ordinal)
        else -> shortDate(day)
    }
}

/** The year only where the month alone would mislead. */
private fun NoticeFacts.shortDate(day: LocalDate): String = localDate(now, zone).let { today -> dateLabel(day, if (today.daysUntil(day) in -MOST_OF_A_YEAR..MOST_OF_A_YEAR) day else today) }

/** "23.59", "besok 23.59", "Rabu 23.59" */
private fun NoticeFacts.moment(at: Long): String = listOfNotNull(dayOf(at), clockLabel(at, zone)).joinToString(" ")

private fun NoticeFacts.nearest(task: Task, isDaySaid: Boolean): String {
    val at = task.dueAt ?: return name(task.name)
    val day = dayOf(at)?.takeIf { !isDaySaid }?.let { "$it " }.orEmpty()
    return "Terdekat: ${name(task.name)}, ${day}pukul ${clockLabel(at, zone)}"
}

private fun NoticeFacts.date(day: String): String = LocalDate.parse(day).let { "${weekday(it.dayOfWeek.ordinal)}, ${shortDate(it)}" }

private class Said(val title: String, vararg lines: String?) {
    val lines = lines.filterNot { it.isNullOrBlank() }.filterNotNull().distinct()
}

internal fun phoneNotice(notice: Notice, facts: NoticeFacts, tile: NoticeTile? = null): PhoneNotice {
    val id = notificationId(notice)
    val task = notice.task.takeIf { notice.kind == NoticeKind.TASK }
    val said = when (notice.kind) {
        NoticeKind.TASK -> facts.due(notice)
        NoticeKind.TASKS -> facts.dues(notice)
        NoticeKind.MORNING -> facts.morning(notice.morning, notice.relogin)
        NoticeKind.SESSION -> signIn(listOf(Source.SIKOLA))
        NoticeKind.NEWS -> facts.news(notice)
        NoticeKind.NEWS_SUMMARY -> Said("${notice.count} kabar baru" + if (notice.courses > 1) " dari ${notice.courses} mata kuliah" else "", "Buka Kabar untuk melihatnya.")
        NoticeKind.CALENDAR -> facts.dated(notice.event, notice.stage)
        NoticeKind.KRS -> Said(
            if (notice.stage == EventStage.THREE_DAYS_BEFORE) "KRS ditutup 3 hari lagi" else "KRS ditutup besok",
            name(notice.krs?.caption ?: "Pengisian KRS"), notice.krs?.end?.let { "Sampai ${facts.date(it)}" },
        )
        NoticeKind.NUDGE -> if (notice.nudge == Nudge.KRS) Said("KRS sudah dibuka", "Buka NEOSIA untuk mengisi KRS-mu.") else Said("Nilai mungkin sudah keluar", "Buka KHS di NEOSIA untuk memeriksanya.")
    }
    return PhoneNotice(id, channelKindOf(id), said.title, said.lines, task?.let(facts::actsFor).orEmpty(), task?.eventId?.toString(), facts.endOf(notice), tile, facts.cardOf(notice, task), tapOf(notice))
}

/** From then on its words are wrong: the deadline has passed, or "besok" is today. */
private fun NoticeFacts.endOf(notice: Notice): Long? = when (notice.kind) {
    NoticeKind.TASK, NoticeKind.TASKS -> notice.task?.dueAt
    NoticeKind.MORNING, NoticeKind.CALENDAR, NoticeKind.KRS -> localDate(now, zone).plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone).epochSeconds
    else -> null
}

private fun tapOf(notice: Notice): NoticeTap = when (notice.kind) {
    NoticeKind.TASK -> NoticeTap(NoticePlace.TASK, notice.task?.eventId.toString())
    NoticeKind.TASKS -> NoticeTap(NoticePlace.TASKS)
    NoticeKind.MORNING -> if (notice.relogin.isEmpty()) NoticeTap(NoticePlace.TODAY) else signInTap(notice.relogin)
    NoticeKind.SESSION -> signInTap(listOf(Source.SIKOLA))
    NoticeKind.NEWS -> when {
        notice.news.size == 1 -> NoticeTap(NoticePlace.NEWS, notice.news.first().id)
        notice.courseId != null -> NoticeTap(NoticePlace.COURSE, notice.courseId.toString())
        else -> NoticeTap(NoticePlace.ALL_NEWS)
    }
    NoticeKind.NEWS_SUMMARY -> NoticeTap(NoticePlace.ALL_NEWS)
    NoticeKind.CALENDAR -> NoticeTap(NoticePlace.CALENDAR, notice.event?.start.orEmpty())
    NoticeKind.KRS -> NoticeTap(NoticePlace.CALENDAR, notice.krs?.end.orEmpty())
    NoticeKind.NUDGE -> NoticeTap(NoticePlace.NEOSIA)
}

private fun signInTap(ended: List<Source>): NoticeTap =
    ended.singleOrNull()?.let { NoticeTap(NoticePlace.SIGN_IN, it.name) } ?: NoticeTap(NoticePlace.ACCOUNTS)

private val GRADES = setOf(ChangeKind.GRADE, ChangeKind.GRADE_CHANGED, ChangeKind.GRADE_FEEDBACK, ChangeKind.NEOSIA_GRADE)

/** Only a deadline and a grade have one: if everything had a picture, nothing would stand out. */
private fun NoticeFacts.cardOf(notice: Notice, task: Task?): NoticeCard? {
    val at = task?.dueAt
    if (at != null) {
        val sky = SkyMood.at(at, dark = false, zone)
        val today = if (sky == SkyMood.NIGHT && Deadlines.minuteOf(at, zone) >= NOON) "Malam ini" else "Hari ini"
        val mood = if (at - now > SNOOZE_SEC) MascotMood.KEEN else MascotMood.WORRIED
        return NoticeCard(sky, mood, clockLabel(at, zone), dayOf(at)?.replaceFirstChar { it.uppercase() } ?: today)
    }
    val isOfGrades = notice.news.isNotEmpty() && notice.news.all { it.change.kind in GRADES }
    return if (isOfGrades) NoticeCard(SkyMood.NOON, MascotMood.HAPPY) else null
}

/** A deadline less than an hour away has nothing left to put off to. */
private fun NoticeFacts.actsFor(task: Task): List<NoticeAct> = listOfNotNull(
    NoticeAct.SUBMIT.takeIf { canSubmit(task) },
    NoticeAct.SNOOZE.takeIf { (task.dueAt ?: 0) - now > SNOOZE_SEC },
    NoticeAct.DONE,
)

private fun NoticeFacts.due(notice: Notice): Said {
    val task = notice.task ?: return Said("Tenggat mendekat")
    val at = task.dueAt ?: return Said(name(task.name))
    return Said("Tenggat ${moment(at)}, ${leftLabel(at - now)} lagi", name(task.name), courseName(task.courseId))
}

private fun NoticeFacts.dues(notice: Notice): Said {
    val nearest = notice.task
    // As many as there are fall before this one, so all of them are on its day or sooner.
    val last = pending.mapNotNull { it.dueAt }.filter { it >= now }.sorted().getOrNull(notice.count - 1)?.let { localDate(it, zone) }
    val first = nearest?.dueAt?.let { localDate(it, zone) }
    val days = if (last != null && last == first) localDate(now, zone).daysUntil(last) else null
    val whenever = when (days) {
        0 -> "hari ini"
        1 -> "besok"
        else -> "mendekat"
    }
    return Said("${notice.count} tenggat $whenever", nearest?.let { nearest(it, isDaySaid = days == 0 || days == 1) })
}

private fun signIn(sources: List<Source>) = Said("Masuk lagi ke ${listed(sources.map { it.name })}", "Supaya pengingatmu tetap baru.")

private fun NoticeFacts.morning(counts: MorningCounts?, relogin: List<Source>): Said {
    if (counts == null) return signIn(relogin.ifEmpty { listOf(Source.SIKOLA) })
    val first = pending.filter { (it.dueAt ?: 0) >= now }.minByOrNull { it.dueAt ?: 0 }?.takeIf { counts.today + counts.tomorrow > 0 }
    val classes = counts.classes.size
    val event = counts.events.takeIf { it.isNotEmpty() }?.let { all -> listed(all.map { name(it, 56) }) }
    val today = listOfNotNull("$classes kelas".takeIf { classes > 0 }, "${counts.today} tenggat".takeIf { counts.today > 0 })
    val late = "${counts.overdue} tugas terlambat"
    val title = when {
        today.isNotEmpty() -> "Hari ini ${today.joinToString(" dan ")}"
        counts.tomorrow > 0 -> "Besok ${counts.tomorrow} tenggat"
        counts.overdue > 0 -> late
        else -> "Hari ini: $event"
    }
    return Said(
        title,
        counts.classes.firstOrNull()?.let { "Kelas pertama ${it.start.replace(':', '.')}, ${name(it.name, SHORT_NAME)}" },
        first?.let { nearest(it, isDaySaid = counts.today > 0 || today.isEmpty()) },
        late.takeIf { counts.overdue > 0 && title != late },
        event?.takeIf { it !in title }?.let { "Hari ini: $it" },
        "Dari kalender akademik".takeIf { event != null && event in title },
        relogin.takeIf { it.isNotEmpty() }?.let { signIn(it).title },
    )
}

private fun NoticeFacts.dated(event: AcademicEvent?, stage: EventStage?): Said {
    if (event == null) return Said("Tanggal penting mendekat")
    val runs = event.end != null && event.end != event.start
    if (event.category == EventCategory.HOLIDAY) {
        return Said(if (stage == EventStage.SAME_DAY) "Hari ini libur" else "Besok libur", name(event.title), if (runs) "Sampai ${date(event.end ?: event.start)}" else date(event.start))
    }
    val title = when (stage) {
        EventStage.WEEK_BEFORE -> "${if (runs) "Mulai seminggu" else "Seminggu"} lagi, ${date(event.start)}"
        EventStage.LAST_DAY_TOMORROW -> "Berakhir besok, ${date(event.end ?: event.start)}"
        else -> "${if (runs) "Mulai besok" else "Besok"}, ${date(event.start)}"
    }
    return Said(title, name(event.title), "Dari kalender akademik")
}

/** Kinds of which several can be counted in one word. */
private val COUNTED = mapOf(
    NewsKind.MATERIAL to "materi baru", NewsKind.TASK to "tugas baru", NewsKind.DUE to "tenggat berubah",
    NewsKind.ANNOUNCEMENT to "pengumuman baru", NewsKind.FINAL_GRADE to "nilai akhir keluar",
)

private fun NoticeFacts.news(notice: Notice): Said {
    val all = newsOf(notice)
    val course = courseName(notice.courseId)
    val only = all.singleOrNull() ?: return several(notice, all, course)
    return Said(fact(only, notice), name(only.name), NewsTexts.source(only.kind) ?: course.ifEmpty { "Dari SIKOLA" })
}

private fun NoticeFacts.several(notice: Notice, all: List<News>, course: String): Said {
    val kind = all.map { it.kind }.distinct().singleOrNull()
    val count = "${notice.news.size} ${COUNTED[kind] ?: "kabar baru"}"
    // Of different kinds each says what it is: a grade must not hide behind the name of its task.
    if (kind == null && all.size in 2..EACH_MOST) {
        return Said(count, *all.map { fact(it, notice) + if (it.name.isBlank()) "" else ": ${name(it.name, SHORT_NAME)}" }.toTypedArray(), course)
    }
    val names = all.map { it.name }.filter { it.isNotBlank() }.distinct().map { name(it, SHORT_NAME) }
    return Said(count, listed(names, maxOf(names.size, notice.news.size)).takeIf { names.isNotEmpty() }, course)
}

/** "Nilai baru keluar", "Tenggat diundur ke Senin 23.59": without the name. */
private fun NoticeFacts.fact(news: News, notice: Notice): String {
    val due = news.due
    val was = news.was
    return when {
        // SIKOLA tells a grade and a comment with the same message.
        notice.news.any { it.id == news.id && it.change.kind == ChangeKind.GRADE_FEEDBACK } -> "Nilai atau komentar baru"
        news.kind == NewsKind.TASK && due != null -> "Tugas baru, tenggat ${moment(due)}"
        news.kind == NewsKind.DUE && due != null -> "Tenggat " + (if (was == null) "ditetapkan" else if (due < was) "dimajukan ke" else "diundur ke") + " ${moment(due)}"
        news.kind == NewsKind.DUE -> "Tenggat dihapus dosen"
        else -> NewsTexts.title(news.copy(name = ""))
    }
}
