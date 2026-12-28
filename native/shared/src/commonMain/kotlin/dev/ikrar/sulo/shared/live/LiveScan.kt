package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.presensi.AttendanceResult
import dev.ikrar.sulo.core.presensi.ScanAnswer
import dev.ikrar.sulo.core.presensi.ScanResult
import dev.ikrar.sulo.core.presensi.VisitEnd
import dev.ikrar.sulo.core.presensi.scanLink
import dev.ikrar.sulo.shared.AttendanceDoor
import dev.ikrar.sulo.shared.DoorAnswer
import dev.ikrar.sulo.shared.MeetingsRead

/** SIKOLA's attendance itself. [isOpen]: no account is being deleted. */
internal class LiveDoor(private val core: LiveCore, private val isOpen: () -> Boolean) : AttendanceDoor {
    override suspend fun send(url: String): DoorAnswer {
        val link = scanLink(url)?.takeIf { isOpen() } ?: return DoorAnswer.Later
        return doorAnswerOf(core.writes.sendScan(link))
    }

    override suspend fun meetings(courseId: String): MeetingsRead? {
        val course = courseId.toLongOrNull()?.takeIf { isOpen() } ?: return null
        val read = core.reads.attendanceAroundScan(course)
        if (read.status != AttendanceResult.OK || !isOpen()) return null
        return read.sessions?.let { MeetingsRead(meetingsOf(it), read.isConfirmed) }
    }
}

/** Null: the page was open, and nothing went wrong. */
internal fun doorAnswerOf(end: VisitEnd): DoorAnswer? = when (end) {
    VisitEnd.CLOSED -> null
    VisitEnd.SIGN_IN -> DoorAnswer.SignIn
    VisitEnd.LATER -> DoorAnswer.NoAnswer
    VisitEnd.OFF -> DoorAnswer.PageOff
    VisitEnd.NO_PAGE -> DoorAnswer.NoPage
}

internal fun doorAnswerOf(answer: ScanAnswer): DoorAnswer = when (answer.result) {
    // Taken for a course Sulo does not know: nothing to look it up in.
    ScanResult.SENT -> answer.courseId?.let { DoorAnswer.Sent("$it") } ?: DoorAnswer.Unsure
    ScanResult.ALREADY -> DoorAnswer.Already
    ScanResult.CODE_CHANGED -> DoorAnswer.CodeChanged
    ScanResult.CHOOSE -> DoorAnswer.Choose
    ScanResult.NOT_YOURS -> DoorAnswer.NotYours
    ScanResult.SIGN_IN -> DoorAnswer.SignIn
    ScanResult.OFFLINE -> DoorAnswer.Offline
    ScanResult.LATER -> DoorAnswer.Later
    ScanResult.OFF -> DoorAnswer.Off
    ScanResult.UNSURE -> DoorAnswer.Unsure
}
