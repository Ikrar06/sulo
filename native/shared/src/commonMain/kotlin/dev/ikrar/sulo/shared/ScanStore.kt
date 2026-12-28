package dev.ikrar.sulo.shared

import kotlinx.coroutines.CancellationException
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

public sealed interface DoorAnswer {
    /**
     * SIKOLA took the code, and led on to the attendance of this course: the code itself only holds the number of a meeting.
     * It leads there for a meeting that is closed too, so this alone proves nothing.
     */
    public data class Sent(val courseId: String) : DoorAnswer
    public data object SignIn : DoorAnswer

    /** Something else of Sulo's is talking to SIKOLA. */
    public data object Busy : DoorAnswer
    public data object Offline : DoorAnswer

    /** SIKOLA already has something for this meeting, not always "hadir". */
    public data object Already : DoorAnswer
    public data object CodeChanged : DoorAnswer

    /** The status is to be chosen by the student, which Sulo never does. */
    public data object Choose : DoorAnswer
    public data object NotYours : DoorAnswer

    /** SIKOLA struggles; nothing was sent. */
    public data object Later : DoorAnswer

    /** Switched off from afar; nothing was sent. */
    public data object Off : DoorAnswer

    /** It may have arrived or not. */
    public data object Unsure : DoorAnswer

    // SIKOLA's own page for a typed code

    /** SIKOLA could not be reached. */
    public data object NoAnswer : DoorAnswer
    public data object PageOff : DoorAnswer

    /** The course has no attendance on SIKOLA. */
    public data object NoPage : DoorAnswer
    public data object NotConnected : DoorAnswer
}

/** A course's meetings as SIKOLA lists them. [confirmed]: the page also says that the code just sent has been recorded. */
public data class MeetingsRead(val meetings: List<Meeting>, val confirmed: Boolean = false)

/**
 * The way to SIKOLA's attendance. What has left is finished even when nobody waits for it any more, and the next one waits
 * for that: SIKOLA ends the session of a request that is broken off halfway.
 */
public interface AttendanceDoor {
    /** Hands in one code: each follows one scan of the student's own, and none is ever sent again by itself. */
    public suspend fun send(url: String): DoorAnswer

    /** SIKOLA's own list of a course's meetings, read now; null when it could not be read. */
    public suspend fun meetings(courseId: String): MeetingsRead?
}

/**
 * "Pindai presensi": from the button to what SIKOLA shows afterwards. "Tercatat" comes only from SIKOLA's own list, read
 * after the scan. Called from the main thread only.
 */
public class ScanStore(
    private val courses: CourseStore,
    private val door: AttendanceDoor,
    private val clock: SuloClock,
    private val zone: TimeZone,
    private val scope: CoroutineScope,
    /** Whether the first explanation has been read. */
    private var introduced: Boolean = false,
    private val signedIn: () -> Boolean = { true },
    /** No class counts as going on then, whatever the timetable says. */
    private val isHoliday: () -> Boolean = { false },
    /** The trial's own code, held up by nobody: see [SampleScan]. */
    private val sample: String? = null,
    /** Writes down that the first explanation has been read. */
    private val keepIntroduced: () -> Unit = {},
) {
    /** The course whose page the button stood on; empty: the class going on. */
    private var courseId = ""
    private var job: Job? = null
    private var hintJob: Job? = null

    /** Never cut off: SIKOLA ends the session of a request that is broken off halfway. */
    private var beforeJob: Job? = null
    private val mutable = MutableStateFlow(ScanState())
    public val state: StateFlow<ScanState> = mutable.asStateFlow()

    /** The trial shows the camera's screen even on a machine without one. */
    public val plays: Boolean get() = sample != null

    /** For Swift, which needs something to draw before the first [observe] call comes back. */
    public fun current(): ScanState = state.value

    /** For Swift, which cannot collect a flow by itself. */
    public fun observe(onState: (ScanState) -> Unit): Subscription {
        val job = state.onEach { onState(it) }.launchIn(scope)
        return Subscription { job.cancel() }
    }

    /** "Pindai QR". */
    public fun scan(courseId: String = "") {
        if (!courses.state.value.scanOn || state.value.camera != null || state.value.moment != null) return
        this.courseId = courseId
        when {
            !signedIn() -> show(ScanTexts.signIn)
            !introduced -> show(ScanTexts.intro)
            else -> openCamera()
        }
    }

    /** "Pindai lagi", for the same course as before. */
    public fun again(): Unit = scan(courseId)

    /** "Lanjut" under the first explanation. */
    public fun proceed() {
        introduced = true
        keepIntroduced()
        openCamera()
    }

    /** "Masukkan kode" without a course: which one is it for? */
    public fun askCode() {
        if (!courses.state.value.scanOn) return
        stop()
        val now = runningId()
        val classes = courses.state.value.rows.map { ScanClass(it.id, it.name, it.initials, it.color, it.line, it.id == now) }
        show(ScanTexts.classes(classes.sortedByDescending { it.now }))
    }

    /** What the phone remembers about the first explanation. */
    internal fun introduce(isDone: Boolean) {
        introduced = isDone
    }

    public fun refusedPermission(): Unit = leaveCamera(ScanTexts.noPermission)

    public fun noCamera(): Unit = leaveCamera(ScanTexts.noCamera)

    /** What the camera sees, many times a second. Only the first good code counts. */
    public fun read(text: String): ScanRead {
        val view = state.value.camera ?: return ScanRead.IGNORED
        val url = AttendanceLink.urlFor(text)
        if (url == null) {
            if (view.refused) return ScanRead.IGNORED
            mutable.value = ScanState(camera = view.copy(hint = ScanTexts.REFUSED, refused = true))
            hintJob = scope.launch {
                delay(REFUSED_MS)
                state.value.camera?.let { mutable.value = ScanState(camera = it.copy(hint = ScanTexts.HINT, refused = false)) }
            }
            return ScanRead.REFUSED
        }
        stop()
        mutable.value = ScanState(moment = ScanMoment(ScanTexts.SENDING))
        job = scope.launch {
            // Shorter than this nobody could tell what is happening.
            val seen = launch { delay(LEAST_MS) }
            // One request at a time, and what was there before has to be known before.
            beforeJob?.join()
            val end = follow(url)
            seen.join()
            mutable.value = end
        }
        return ScanRead.TAKEN
    }

    /** SIKOLA's page for a typed code did not open. */
    internal fun pageFailed(answer: DoorAnswer) {
        if (state.value == ScanState()) show(sheetOf(answer))
    }

    /** Closes whatever is open. A visit under way is not waited for any more. */
    public fun close() {
        stop()
        mutable.value = ScanState()
    }

    /** Sends the code, then asks SIKOLA's list whether it is there. */
    private suspend fun follow(url: String): ScanState {
        val answer = orNull { door.send(url) } ?: DoorAnswer.Offline
        val sent = answer as? DoorAnswer.Sent ?: return ScanState(sheet = sheetOf(answer))
        mutable.value = ScanState(moment = ScanMoment(ScanTexts.CHECKING))
        val known = courses.followed().firstOrNull { it.id == sent.courseId }
        val before = known?.meetings
        val fresh = isFresh(known)
        val first = orNull { door.meetings(sent.courseId) }
        val early = first?.let { told(known, before, fresh, it) }
        if (early != null && early.sheet?.kind != ScanSheetKind.NOT_SEEN) return early
        // It may only not be there yet. Looked at once more, never sent once more.
        delay(LOOK_AGAIN_MS)
        val second = orNull { door.meetings(sent.courseId) } ?: return early ?: ScanState(sheet = ScanTexts.notRead(known?.link.orEmpty()))
        // SIKOLA says it only once, on the first page after the code.
        return told(known, before, fresh, second.copy(confirmed = second.confirmed || first?.confirmed == true))
    }

    /**
     * "Berhasil" only when SIKOLA's list has it. First what this scan changed in it, whatever its date: a class on another
     * day than usual may be taken under a meeting of another week. Then the class going on. Last SIKOLA's own word for it,
     * for a course whose list was not known before the scan.
     */
    private fun told(course: Course?, before: List<Meeting>?, fresh: Boolean, read: MeetingsRead): ScanState {
        val now = clock.now()
        // The code says which class it was, not the page the button stood on.
        val name = course?.shownName.orEmpty()
        course?.let { courses.meetingsRead(it.id, read.meetings, now) }
        // Since an old list something else may have changed: then only on SIKOLA's word.
        val changed = newlyThere(before, read.meetings)?.takeIf { fresh || read.confirmed }
        val here = recordedNow(read.meetings, now, zone)
        val seen = changed ?: here?.takeIf { it.status in THERE }
        return when {
            seen != null -> ScanState(moment = ScanTexts.recorded(name, seen.status, if (isToday(seen.at, now, zone)) null else dateLabel(seen.at, zone)))
            read.confirmed && read.meetings.any { it.status in THERE } -> ScanState(moment = ScanTexts.recorded(name))
            here != null -> ScanState(sheet = ScanTexts.otherwise(name, here.status, here.words))
            else -> ScanState(sheet = ScanTexts.notSeen(course?.link.orEmpty()))
        }
    }

    private suspend fun <T> orNull(ask: suspend () -> T): T? = try {
        ask()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun openCamera() {
        stop()
        // SIKOLA answers one request at a time, and a code on the screen does not wait for a file.
        courses.cancelSave()
        val id = courseId.ifEmpty { runningId().orEmpty() }
        val course = courses.followed().firstOrNull { it.id == id }
        val room = course?.slots?.let { slots -> (slots.firstOrNull(::runs) ?: slots.singleOrNull())?.room }.orEmpty()
        mutable.value = ScanState(camera = ScanView(listOfNotNull(course?.shownName, room.ifEmpty { null }).joinToString(", "), ScanTexts.HINT))
        lookBefore(id)
        val code = sample?.ifEmpty { null } ?: return
        job = scope.launch {
            delay(SAMPLE_LOOK_MS)
            read(code)
        }
    }

    /** What the list holds before the scan, read while the camera looks for the code. */
    private fun lookBefore(id: String) {
        val course = courses.followed().firstOrNull { it.id == id } ?: return
        if (isFresh(course) || beforeJob?.isActive == true) return
        beforeJob = scope.launch { orNull { door.meetings(id) }?.let { courses.meetingsRead(id, it.meetings, clock.now()) } }
    }

    /** Read so shortly ago that a change since then can only be this scan's. */
    private fun isFresh(course: Course?): Boolean = course?.meetings != null && course.meetingsReadAt.let { it != null && clock.now() - it in 0..FRESH_S }

    private fun runningId(): String? =
        if (isHoliday()) null else courses.followed().mapNotNull { c -> c.slots.filter(::runs).maxOfOrNull { it.start }?.let { c.id to it } }.maxByOrNull { it.second }?.first

    private fun runs(slot: ClassSlot): Boolean {
        val now = clock.now()
        return slot.day == localDate(now, zone).dayOfWeek.ordinal && Deadlines.minuteOf(now, zone) in slot.start - CLASS_LEAD until slot.end
    }

    private fun leaveCamera(sheet: ScanSheet) {
        if (state.value.camera == null) return
        stop()
        show(sheet)
    }

    private fun show(sheet: ScanSheet) {
        mutable.value = ScanState(sheet = sheet)
    }

    private fun stop() {
        job?.cancel()
        hintJob?.cancel()
    }

    public companion object {
        internal const val REFUSED_MS = 2_000L
        internal const val FRESH_S = 10 * 60L
        internal const val LEAST_MS = 2_200L
        internal const val LOOK_AGAIN_MS = 2_500L
        private const val SAMPLE_LOOK_MS = 2_400L

        /** The trial's store: no request anywhere. Only its own made-up code is ever "tercatat"; a real one is told apart. */
        public fun sample(courses: CourseStore, calendar: CalendarStore, clock: SuloClock, play: SampleScan, slowness: Int): ScanStore {
            val zone = TimeZone.currentSystemDefault()
            return ScanStore(
                courses, SampleDoor(play, clock, zone, slowness), clock, zone, MainScope(),
                introduced = play != SampleScan.USUAL,
                signedIn = { play != SampleScan.SIGN_IN },
                isHoliday = { calendar.facts().let { it.holiday(it.today) != null } },
                sample = play.code,
            )
        }
    }
}

private fun sheetOf(answer: DoorAnswer): ScanSheet = when (answer) {
    DoorAnswer.SignIn -> ScanTexts.signIn
    DoorAnswer.Busy -> ScanTexts.busy
    DoorAnswer.Offline -> ScanTexts.offline
    DoorAnswer.NotConnected -> ScanTexts.notConnected
    DoorAnswer.Already -> ScanTexts.already
    DoorAnswer.CodeChanged -> ScanTexts.codeChanged
    DoorAnswer.Choose -> ScanTexts.choose
    DoorAnswer.NotYours -> ScanTexts.notYours
    DoorAnswer.Later -> ScanTexts.later
    DoorAnswer.Off -> ScanTexts.off
    DoorAnswer.NoAnswer -> ScanTexts.noAnswer
    DoorAnswer.PageOff -> ScanTexts.pageOff
    DoorAnswer.NoPage -> ScanTexts.noPage
    is DoorAnswer.Sent, DoorAnswer.Unsure -> ScanTexts.notRead(link = "")
}

/**
 * What SIKOLA has for the class going on: today's meeting that began last, or the first one when all are still to come.
 * An earlier class of the same course on the same day must never be taken for this one. Null when it has no status yet,
 * and a status without a word for it says nothing.
 */
internal fun recordedNow(meetings: List<Meeting>, now: Long, zone: TimeZone): Meeting? {
    val today = meetings.filter { isToday(it.at, now, zone) }.sortedBy { it.at }
    val here = today.lastOrNull { it.at <= now + CLASS_LEAD * 60 } ?: today.firstOrNull()
    return here?.takeIf { it.status != MeetingStatus.NOT_YET && (it.status != MeetingStatus.UNKNOWN || it.words.isNotBlank()) }
}

private val THERE = setOf(MeetingStatus.PRESENT, MeetingStatus.LATE)

/**
 * The meeting, of any week, that is "hadir" or "terlambat" and was not in the list [before]. One scan changes one meeting:
 * when there are more, something else has happened to the list and it proves nothing.
 */
internal fun newlyThere(before: List<Meeting>?, after: List<Meeting>): Meeting? =
    // By when it was, not by its number: a meeting added in between moves the numbers.
    before?.let { after.filter { m -> m.status in THERE && before.none { it.at == m.at && it.status in THERE } }.singleOrNull() }
