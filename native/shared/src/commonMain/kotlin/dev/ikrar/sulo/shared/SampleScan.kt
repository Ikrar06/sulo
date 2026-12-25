package dev.ikrar.sulo.shared

import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone

private const val SAMPLE_CODE = "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?qrpass=contoh-saja&sessid=1"

/** How the trial's made-up SIKOLA answers a scan. Without a word the camera is the phone's own, and every code real. */
public enum class SampleScan(internal val word: String, internal val code: String? = SAMPLE_CODE) {
    USUAL("", null),
    RECORDED("tercatat"),
    LATE("terlambat"),
    ABSENT("alpa"),

    /** The lecturer took it under a meeting of an earlier week. */
    OTHER_WEEK("pekan"),
    NOT_SEEN("belum"),
    NOT_READ("gagal"),
    REFUSED("bukan", "hadir kelas A"),

    /** Looks and looks, so the screen stands still for a picture. */
    LOOKING("cari", ""),
    WAITING("lama"),
    SIGN_IN("keluar"),
    BUSY("sibuk"),
    OFFLINE("putus"),
    ;

    public companion object {
        /** From the word given when starting the trial; anything unknown is the usual way. */
        public fun of(word: String?): SampleScan = entries.firstOrNull { it.word == word } ?: USUAL
    }
}

/** [slowness]: a recording played slower needs a SIKOLA that is as much slower. */
internal class SampleDoor(
    private val play: SampleScan, private val clock: SuloClock, private val zone: TimeZone, private val slowness: Int = 1,
) : AttendanceDoor {
    private var sent = false

    override suspend fun send(url: String): DoorAnswer {
        if (url != SAMPLE_CODE) return DoorAnswer.NotConnected
        sent = true
        delay(SEND_MS * slowness)
        return when (play) {
            SampleScan.BUSY -> DoorAnswer.Busy
            SampleScan.OFFLINE -> DoorAnswer.Offline
            SampleScan.SIGN_IN -> DoorAnswer.SignIn
            else -> DoorAnswer.Sent(sampleCourses(clock.now(), zone).first().id)
        }
    }

    override suspend fun meetings(courseId: String): MeetingsRead? {
        val now = clock.now()
        val list = sampleCourses(now, zone).first { it.id == courseId }.meetings.orEmpty()
        delay(if (sent && play == SampleScan.WAITING) LONG_MS else READ_MS * slowness)
        if (!sent) return MeetingsRead(list)
        if (play == SampleScan.OTHER_WEEK) {
            val missed = list.lastOrNull { it.status == MeetingStatus.ABSENT || it.status == MeetingStatus.EXCUSED }
            return MeetingsRead(list.map { if (it == missed) it.copy(status = MeetingStatus.PRESENT) else it }, confirmed = true)
        }
        val status = when (play) {
            SampleScan.NOT_READ -> return null
            SampleScan.LATE -> MeetingStatus.LATE
            SampleScan.ABSENT -> MeetingStatus.ABSENT
            SampleScan.NOT_SEEN -> MeetingStatus.NOT_YET
            else -> MeetingStatus.PRESENT
        }
        return MeetingsRead(list.map { if (isToday(it.at, now, zone)) it.copy(status = status) else it })
    }

    private companion object {
        const val SEND_MS = 1_300L
        const val READ_MS = 1_500L
        const val LONG_MS = 60_000L
    }
}
