package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.calendar.AcademicCalendar
import dev.ikrar.sulo.core.courses.toDisplayCase
import dev.ikrar.sulo.core.grades.transcriptOf
import dev.ikrar.sulo.core.mkpk.MkpkProgress
import dev.ikrar.sulo.core.mkpk.MkpkTranscript
import dev.ikrar.sulo.core.mkpk.SipakamaseSummary
import dev.ikrar.sulo.core.mkpk.mkpkProgress
import dev.ikrar.sulo.core.mkpk.readMkpkTranscript
import dev.ikrar.sulo.core.mkpk.sipakamaseSummary
import dev.ikrar.sulo.core.model.CourseRecord
import dev.ikrar.sulo.core.neosia.KrsStatus
import dev.ikrar.sulo.core.neosia.LinkedMeeting
import dev.ikrar.sulo.core.neosia.NeosiaData
import dev.ikrar.sulo.core.neosia.StudyProfile
import dev.ikrar.sulo.core.neosia.classMeetings
import dev.ikrar.sulo.core.neosia.enrolledCourses
import dev.ikrar.sulo.core.neosia.isNeosiaOn
import dev.ikrar.sulo.core.neosia.krsReadiness
import dev.ikrar.sulo.core.neosia.krsWindow
import dev.ikrar.sulo.core.neosia.linkKey
import dev.ikrar.sulo.core.neosia.linkedMeetings
import dev.ikrar.sulo.core.neosia.readCourseLinks
import dev.ikrar.sulo.core.neosia.readNeosiaWithGrades
import dev.ikrar.sulo.core.neosia.studyProfile
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.sipakamase.ConnectionState
import dev.ikrar.sulo.core.sipakamase.readConnection
import dev.ikrar.sulo.core.sipakamase.readSipakamaseData
import dev.ikrar.sulo.shared.AccountStatus
import dev.ikrar.sulo.shared.ClassSlot
import dev.ikrar.sulo.shared.Course
import dev.ikrar.sulo.shared.Enrolment
import dev.ikrar.sulo.shared.GradedCourse
import dev.ikrar.sulo.shared.KrsFacts
import dev.ikrar.sulo.shared.LooseClass
import dev.ikrar.sulo.shared.MkpkFacts
import dev.ikrar.sulo.shared.OfferedCourse
import dev.ikrar.sulo.shared.StudyFacts
import dev.ikrar.sulo.shared.StudyRecord
import dev.ikrar.sulo.shared.gradeLabel
import kotlin.math.roundToInt
import kotlinx.datetime.LocalDate

private const val DAYS = 7
private val NAMES: Comparator<String> = compareBy { it.lowercase() }

/** All the core keeps from NEOSIA and SIPAKAMASE. Read for the screen only: it holds the grades. */
internal class KeptStudy(
    /** Null: not connected. */
    val neosia: NeosiaData?,
    val mkpk: MkpkTranscript?,
    val links: Map<String, Long?>,
    val sipakamase: SipakamaseSummary,
)

internal suspend fun readStudy(store: KeyValueStore): KeptStudy {
    val isOn = isNeosiaOn(store)
    return KeptStudy(
        neosia = if (isOn) readNeosiaWithGrades(store) else null,
        mkpk = if (isOn) readMkpkTranscript(store) else null,
        links = if (isOn) readCourseLinks(store) else emptyMap(),
        sipakamase = sipakamaseSummary(readSipakamaseData(store), readConnection(store)),
    )
}

internal val KeptStudy.neosiaStatus: AccountStatus get() = if (neosia == null) AccountStatus.NOT_CONNECTED else AccountStatus.CONNECTED

internal val KeptStudy.sipakamaseStatus: AccountStatus
    get() = when (sipakamase.state) {
        ConnectionState.OFF -> AccountStatus.NOT_CONNECTED
        ConnectionState.NEEDS_LOGIN -> AccountStatus.ENDED
        else -> AccountStatus.CONNECTED
    }

private fun KeptStudy.progress(): MkpkProgress? = neosia?.let { mkpkProgress(it, mkpk, NAMES) }?.takeIf { it.applies }

/** "Studi dan nilai". */
internal fun recordOf(kept: KeptStudy): StudyRecord {
    val data = kept.neosia ?: return StudyRecord(sipakamaseAt = kept.sipakamase.readAt)
    val profile: StudyProfile? = studyProfile(data)
    return StudyRecord(
        neosiaAt = data.lastSeenAt,
        sipakamaseAt = kept.sipakamase.readAt,
        gpa = profile?.gpa?.hundredths(),
        creditsDone = profile?.creditsPassed?.roundToInt(),
        semester = profile?.semester,
        semestersLeft = profile?.semestersLeft?.roundToInt(),
        semestersMost = profile?.semestersAllowed?.roundToInt(),
        transcript = transcriptOf(data).map { row ->
            GradedCourse(row.code ?: row.key, toDisplayCase(row.name), row.credits.roundToInt(), row.letter, row.semester, row.isCounted, row.isTransfer)
        },
        enrolled = enrolledCourses(data).map { Enrolment(it.key, toDisplayCase(it.name), it.credits.roundToInt()) },
        adviser = krsReadiness(data, window = null, today = "").advisor.orEmpty(),
        mkpk = kept.progress()?.let { progress ->
            MkpkFacts(
                inTranscript = progress.passedCredits.roundToInt(),
                thisSemester = progress.krsAt?.let { progress.enrolledCredits.roundToInt() },
                notInNeosia = kept.sipakamase.notInNeosiaCredits,
                notConverted = kept.sipakamase.openCredits,
                offered = progress.offered.map { OfferedCourse(it.name, it.credits.roundToInt()) },
            )
        },
    )
}

/** What "Hari ini" says of it. [today]: "2026-12-28". */
internal fun factsOf(kept: KeptStudy, calendar: AcademicCalendar, today: String): StudyFacts {
    val own = StudyFacts(sipakamaseAt = kept.sipakamase.readAt, loose = kept.sipakamase.openActivities)
    val data = kept.neosia ?: return own
    val profile = studyProfile(data)
    val ready = krsReadiness(data, krsWindow(data, today, calendar.events), today)
    return own.copy(
        neosiaAt = data.lastSeenAt,
        gpa = profile?.gpa?.hundredths()?.let(::gradeLabel),
        creditsDone = profile?.creditsPassed?.roundToInt() ?: 0,
        creditsAll = StudyRecord().creditsAll,
        mkpkDone = kept.progress()?.passedCredits?.roundToInt(),
        surveyMissing = ready.isSurveyFilled == false,
        krs = ready.window?.let { window ->
            KrsFacts(
                start = LocalDate.parse(window.start),
                end = LocalDate.parse(window.end),
                paid = ready.isPaid,
                survey = ready.isSurveyFilled,
                credits = ready.maxCredits?.roundToInt(),
                chosen = ready.status?.let { it != KrsStatus.EMPTY },
                sent = ready.status == KrsStatus.SUBMITTED,
                approved = ready.status == KrsStatus.APPROVED || ready.status == KrsStatus.LOCKED,
                adviser = ready.advisor.orEmpty(),
            )
        },
    )
}

/** NEOSIA's timetable: what belongs to a course of SIKOLA, and what no course has claimed. */
internal class Timetable(private val meetings: List<LinkedMeeting>) {
    private val byCourse = meetings.filter { it.course != null }.groupBy { it.course?.id.toString() }

    val loose: List<LooseClass> = meetings.filter { it.course == null }.groupBy { it.meeting.linkKey }.map { (key, slots) ->
        LooseClass(key, slots.first().displayName, slots.map(::slotOf), slots.lecturer(), settled = slots.first().isOptedOut)
    }

    fun on(course: Course): Course {
        val own = byCourse[course.id] ?: return course
        return course.copy(slots = own.map(::slotOf).distinct(), credits = own.first().meeting.credits?.roundToInt(), lecturer = own.lecturer())
    }

    private fun List<LinkedMeeting>.lecturer() = first().meeting.lecturers.joinToString(", ")
}

internal fun timetableOf(kept: KeptStudy, courses: List<CourseRecord>): Timetable =
    Timetable(linkedMeetings(kept.neosia?.let(::classMeetings).orEmpty(), courses, kept.links, NAMES))

private fun slotOf(linked: LinkedMeeting): ClassSlot = with(linked.meeting) {
    // NEOSIA's Sunday is 0; here Monday is.
    ClassSlot(day = (weekday + DAYS - 1) % DAYS, start = minutesOf(start), end = minutesOf(end), room = room.orEmpty())
}

private fun minutesOf(clock: String): Int = clock.substringBefore(':').toInt() * 60 + clock.substringAfter(':').toInt()

private fun Double.hundredths(): Int = (this * 100).roundToInt()
