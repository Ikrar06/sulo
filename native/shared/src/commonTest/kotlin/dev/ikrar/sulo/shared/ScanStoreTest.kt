package dev.ikrar.sulo.shared

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ScanStoreTest {
    private val zone = TimeZone.of("Asia/Makassar")
    private fun at(text: String) = LocalDateTime.parse(text).toInstant(zone).epochSeconds

    /** A Monday, during the first course's class. */
    private var now = at("2026-11-16T13:07")
    private val code = "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?qrpass=contoh&sessid=7"
    private val fluid = Course("1", "Mekanika Fluida", slots = listOf(ClassSlot(0, 13 * 60, 15 * 60 + 30, "Ruang 105")), link = "https://example.org/1")
    private val ethics = Course("2", "Etika Profesi", slots = listOf(ClassSlot(0, 7 * 60 + 30, 9 * 60, "Ruang 203")))
    private val left = Course("3", "Fisika Dasar", followed = false)

    private class Door(val lists: List<List<Meeting>?> = emptyList(), val before: List<Meeting>? = null, val confirmed: Boolean = false, val answer: suspend () -> DoorAnswer = { DoorAnswer.Sent("1") }) : AttendanceDoor {
        val sent = mutableListOf<String>()
        var looks = 0
        override suspend fun send(url: String): DoorAnswer { sent += url; return answer() }
        override suspend fun meetings(courseId: String): MeetingsRead? {
            if (sent.isEmpty()) return before?.let { MeetingsRead(it) }
            // SIKOLA says it once, on the first page after the code.
            return lists[looks.coerceAtMost(lists.lastIndex)]?.let { MeetingsRead(it, confirmed && looks == 0) }.also { looks++ }
        }
    }

    private fun meeting(status: MeetingStatus, time: String = "2026-11-16T13:00", words: String = "") = Meeting("m$time", 1, at(time), status, words)
    private fun visited(vararg meetings: Meeting) = Door(listOf(meetings.toList()))

    private fun TestScope.scanned(store: ScanStore): ScanState {
        store.scan()
        store.read(code)
        advanceTimeBy(ScanStore.LEAST_MS + ScanStore.LOOK_AGAIN_MS + 1)
        return store.state.value
    }

    private fun TestScope.courses(scanOn: Boolean = true) =
        CourseStore(TaskListStore({ now }, zone, emptyList(), backgroundScope), { _, _ -> true }, { now }, zone, listOf(fluid, ethics, left), backgroundScope, scanOn = scanOn)

    private fun TestScope.store(
        door: Door = visited(), courses: CourseStore = courses(), introduced: Boolean = true, signedIn: Boolean = true, holiday: Boolean = false,
    ) = ScanStore(courses, door, { now }, zone, backgroundScope, introduced, { signedIn }, { holiday })

    @Test
    fun switchedOffFromAfarNothingOpens() = runTest {
        val store = store(courses = courses(scanOn = false))
        store.scan()
        store.askCode()
        assertEquals(ScanState(), store.state.value)
    }

    @Test
    fun theFirstScanExplainsOnce() = runTest {
        val store = store(introduced = false)
        store.scan()
        assertEquals(ScanSheetKind.INTRO, store.state.value.sheet?.kind)
        store.close()
        store.scan()
        assertEquals(ScanSheetKind.INTRO, store.state.value.sheet?.kind, "closed without agreeing: asked again")
        store.proceed()
        assertNotNull(store.state.value.camera)
        store.close()
        store.scan()
        assertNull(store.state.value.sheet)
        assertNotNull(store.state.value.camera)
    }

    @Test
    fun theCameraNamesTheClassGoingOn() = runTest {
        val store = store()
        store.scan()
        assertEquals("Mekanika Fluida, Ruang 105", store.state.value.camera?.course)
        store.close()
        store.scan("2")
        assertEquals("Etika Profesi, Ruang 203", store.state.value.camera?.course)
        store.close()
        now = at("2026-11-16T18:00")
        store.scan()
        assertEquals("", store.state.value.camera?.course)
    }

    @Test
    fun anotherCodeIsRefusedForTwoSecondsAndNothingIsSent() = runTest {
        val door = visited()
        val store = store(door)
        store.scan()
        assertEquals(ScanRead.REFUSED, store.read("hadir kelas A"))
        assertEquals(ScanRead.IGNORED, store.read("hadir kelas A"))
        assertTrue(store.state.value.camera!!.refused)
        advanceTimeBy(ScanStore.REFUSED_MS + 1)
        assertEquals(ScanTexts.HINT, store.state.value.camera?.hint)
        assertTrue(door.sent.isEmpty())
    }

    @Test
    fun oneCodeIsOneVisit() = runTest {
        val door = Door { CompletableDeferred<DoorAnswer>().await() }
        val store = store(door)
        store.scan()
        assertEquals(ScanRead.TAKEN, store.read(code))
        assertEquals(ScanRead.IGNORED, store.read(code))
        runCurrent()
        assertEquals(listOf(code), door.sent)
        assertNull(store.state.value.camera)
        assertEquals(ScanMoment(ScanTexts.SENDING), store.state.value.moment)
        assertFalse("contoh" in store.state.value.toString(), "the code is never part of the state")
    }

    @Test
    fun successComesOnlyFromSikolasListAndReachesTheCourse() = runTest {
        val courses = courses()
        val door = visited(meeting(MeetingStatus.PRESENT))
        val store = store(door, courses)
        store.scan()
        store.read(code)
        runCurrent()
        assertFalse(store.state.value.moment!!.done, "taken by SIKOLA is not yet recorded")
        advanceTimeBy(ScanStore.LEAST_MS + 1)
        assertEquals(ScanMoment("Presensi berhasil", true, "Mekanika Fluida", "Tercatat hadir di SIKOLA"), store.state.value.moment)
        assertNull(store.state.value.sheet)
        assertEquals(1, door.looks)
        assertEquals(MeetingStatus.PRESENT, courses.followed().first { it.id == "1" }.meetings?.single()?.status)
        assertEquals(now, courses.followed().first { it.id == "1" }.meetingsReadAt)
    }

    @Test
    fun whatIsNotThereYetIsLookedAtOnceMoreAndNeverSentAgain() = runTest {
        for (first in listOf(null, listOf(meeting(MeetingStatus.NOT_YET)))) {
            val door = Door(listOf(first, listOf(meeting(MeetingStatus.LATE))))
            assertEquals("Tercatat terlambat di SIKOLA", scanned(store(door)).moment?.line)
            assertEquals(2 to 1, door.looks to door.sent.size)
        }
        val never = visited(meeting(MeetingStatus.NOT_YET))
        assertEquals(ScanSheetKind.NOT_SEEN, scanned(store(never)).sheet?.kind)
        assertEquals(2 to 1, never.looks to never.sent.size)
    }

    @Test
    fun aMeetingOfAnotherWeekCountsWhenThisScanChangedIt() = runTest {
        val usual = listOf(meeting(MeetingStatus.PRESENT, "2026-11-02T13:00"), meeting(MeetingStatus.NOT_YET, "2026-11-09T13:00"), meeting(MeetingStatus.NOT_YET))
        val after = usual.map { if (it.at == at("2026-11-09T13:00")) it.copy(status = MeetingStatus.PRESENT) else it }
        val end = scanned(store(Door(listOf(after), before = usual)))
        assertEquals("Hadir di pertemuan 9 November", end.moment?.line)
        assertTrue(end.moment!!.done)
        // Nothing changed: what stood there all along proves nothing.
        assertEquals(ScanSheetKind.NOT_SEEN, scanned(store(Door(listOf(usual), before = usual))).sheet?.kind)
        // One scan changes one meeting: a list that changed all over proves nothing.
        val moved = usual.map { it.copy(at = it.at + 1, status = MeetingStatus.PRESENT) }.dropLast(1)
        assertEquals(ScanSheetKind.NOT_SEEN, scanned(store(Door(listOf(moved), before = usual))).sheet?.kind)
        // Nobody knows what stood there before.
        assertEquals(ScanSheetKind.NOT_SEEN, scanned(store(Door(listOf(after)))).sheet?.kind)
    }

    /** Opened on Hari ini without a class in the timetable: the course is known only once SIKOLA has taken the code. */
    @Test
    fun withoutAListBeforeSikolasOwnWordCounts() = runTest {
        now = at("2026-11-18T19:00")
        val list = listOf(meeting(MeetingStatus.PRESENT, "2026-11-02T13:00"), meeting(MeetingStatus.PRESENT, "2026-11-09T13:00"))
        val end = scanned(store(Door(listOf(list), confirmed = true)))
        assertEquals("Tercatat di SIKOLA", end.moment?.line)
        assertEquals("Mekanika Fluida", end.moment?.course)
        // Without its word nothing is claimed, and its word alone is not enough when the list has nothing.
        assertEquals(ScanSheetKind.NOT_SEEN, scanned(store(Door(listOf(list)))).sheet?.kind)
        val empty = list.map { it.copy(status = MeetingStatus.NOT_YET) }
        assertEquals(ScanSheetKind.NOT_SEEN, scanned(store(Door(listOf(empty), confirmed = true))).sheet?.kind)
        // Said on the first page, there on the second.
        assertTrue(scanned(store(Door(listOf(empty, list), confirmed = true))).moment!!.done)
    }

    @Test
    fun anOldListTellsTheDayOnlyOnSikolasWord() = runTest {
        now = at("2026-11-18T19:00")
        val usual = listOf(meeting(MeetingStatus.NOT_YET, "2026-11-02T13:00"), meeting(MeetingStatus.NOT_YET, "2026-11-09T13:00"))
        fun old() = courses().also { it.meetingsRead("1", usual, now - 86_400) }
        val one = usual.mapIndexed { i, m -> if (i == 1) m.copy(status = MeetingStatus.PRESENT) else m }
        assertEquals("Hadir di pertemuan 9 November", scanned(store(Door(listOf(one), confirmed = true), old())).moment?.line)
        assertEquals(ScanSheetKind.NOT_SEEN, scanned(store(Door(listOf(one)), old())).sheet?.kind, "last week's own class may only have been filled in")
        val both = usual.map { it.copy(status = MeetingStatus.PRESENT) }
        assertEquals("Tercatat di SIKOLA", scanned(store(Door(listOf(both), confirmed = true), old())).moment?.line, "which of the two is not known")
    }

    @Test
    fun theListBeforeIsReadOnceWhileTheCameraLooks() = runTest {
        val courses = courses()
        var reads = 0
        val door = object : AttendanceDoor {
            override suspend fun send(url: String): DoorAnswer = DoorAnswer.Offline
            override suspend fun meetings(courseId: String): MeetingsRead { reads++; return MeetingsRead(listOf(meeting(MeetingStatus.NOT_YET))) }
        }
        val store = ScanStore(courses, door, { now }, zone, backgroundScope, true)
        repeat(3) { store.scan(); runCurrent(); store.close() }
        assertEquals(1, reads)
        now += ScanStore.FRESH_S + 1
        store.scan()
        runCurrent()
        assertEquals(2, reads)
    }

    @Test
    fun anAbsenceIsToldWithoutCheering() = runTest {
        val end = scanned(store(visited(meeting(MeetingStatus.ABSENT))))
        assertNull(end.moment)
        assertEquals("Tercatat tidak hadir" to "Mekanika Fluida", end.sheet?.title to end.sheet?.hint)
    }

    @Test
    fun onlyTheClassGoingOnCounts() = runTest {
        val others = listOf(
            emptyList(),
            listOf(meeting(MeetingStatus.PRESENT, "2026-11-09T13:00")),
            listOf(meeting(MeetingStatus.UNKNOWN)),
            // This morning's class of the same course says nothing of this one.
            listOf(meeting(MeetingStatus.PRESENT, "2026-11-16T07:30"), meeting(MeetingStatus.NOT_YET)),
        )
        for (list in others) {
            val end = scanned(store(visited(*list.toTypedArray())))
            assertNull(end.moment, "$list")
            assertEquals(ScanSheetKind.NOT_SEEN, end.sheet?.kind, "$list")
            assertEquals("https://example.org/1", end.sheet?.link)
        }
        val later = listOf(meeting(MeetingStatus.PRESENT), meeting(MeetingStatus.NOT_YET, "2026-11-16T16:00"))
        assertEquals(MeetingStatus.PRESENT, recordedNow(later, now, zone)?.status)
        assertEquals(MeetingStatus.PRESENT, recordedNow(listOf(meeting(MeetingStatus.PRESENT, "2026-11-16T14:00")), now, zone)?.status, "opened early")
    }

    @Test
    fun aListThatCouldNotBeReadSaysNeither() = runTest {
        assertEquals("Cek presensimu di SIKOLA", scanned(store(Door(listOf(null)))).sheet?.title)
    }

    @Test
    fun whatGoesWrongHasItsOwnWords() = runTest {
        val answers = mapOf(
            DoorAnswer.SignIn to ScanTexts.signIn, DoorAnswer.Busy to ScanTexts.busy, DoorAnswer.Offline to ScanTexts.offline, DoorAnswer.NotConnected to ScanTexts.notConnected,
            DoorAnswer.Already to ScanTexts.already, DoorAnswer.CodeChanged to ScanTexts.codeChanged, DoorAnswer.Choose to ScanTexts.choose,
            DoorAnswer.NotYours to ScanTexts.notYours, DoorAnswer.Later to ScanTexts.later, DoorAnswer.Off to ScanTexts.off,
        )
        for ((answer, sheet) in answers) assertEquals(ScanState(sheet = sheet), scanned(store(Door { answer })))
        assertEquals(ScanTexts.offline, scanned(store(Door { error("no net") })).sheet)
    }

    /** Nothing says which course it was, so there is no page to lead to either. */
    @Test
    fun aCodeThatMayHaveArrivedPromisesNothing() = runTest {
        val sheet = scanned(store(Door { DoorAnswer.Unsure })).sheet!!
        assertEquals("Cek presensimu di SIKOLA", sheet.title)
        assertEquals(listOf(ScanAction.CLOSE), sheet.buttons.map { it.action })
    }

    @Test
    fun aSessionThatIsOverIsToldBeforeTheCamera() = runTest {
        val store = store(signedIn = false)
        store.scan()
        assertEquals(ScanTexts.signIn, store.state.value.sheet)
        assertNull(store.state.value.camera)
    }

    @Test
    fun closingEndsTheWaiting() = runTest {
        val answer = CompletableDeferred<DoorAnswer>()
        val store = store(Door { answer.await() })
        store.scan()
        store.read(code)
        runCurrent()
        store.close()
        answer.complete(DoorAnswer.Offline)
        runCurrent()
        assertEquals(ScanState(), store.state.value)
    }

    @Test
    fun withoutPermissionTheCodeCanStillBeTyped() = runTest {
        val store = store()
        store.refusedPermission()
        assertNull(store.state.value.sheet, "only from the camera's screen")
        store.scan()
        store.refusedPermission()
        assertEquals(listOf(ScanAction.SETTINGS, ScanAction.CODE, ScanAction.CLOSE), store.state.value.sheet?.buttons?.map { it.action })
        store.askCode()
        assertEquals(listOf("Mekanika Fluida", "Etika Profesi"), store.state.value.sheet?.classes?.map { it.name })
        assertEquals(listOf(true, false), store.state.value.sheet?.classes?.map { it.now })
    }

    @Test
    fun onAHolidayNoClassIsGoingOn() = runTest {
        val store = store(holiday = true)
        store.askCode()
        assertTrue(store.state.value.sheet!!.classes.none { it.now })
        store.close()
        store.scan()
        assertEquals("", store.state.value.camera?.course)
    }

    @Test
    fun inTheTrialARealCodeIsNeverRecorded() = runTest {
        for (play in SampleScan.entries) assertEquals(DoorAnswer.NotConnected, SampleDoor(play, { now }, zone).send(code), play.name)
        val own = SampleDoor(SampleScan.RECORDED, { now }, zone)
        val sent = own.send(SampleScan.RECORDED.code!!) as DoorAnswer.Sent
        assertEquals(MeetingStatus.PRESENT, recordedNow(own.meetings(sent.courseId)!!.meetings, now, zone)?.status)
    }

    /** The trial shows what it is asked for, also when its clock has moved on by some seconds between the two lists. */
    @Test
    fun theTrialsAnswersAreTheOnesAskedFor() = runTest {
        suspend fun line(play: SampleScan): String? {
            val all = CourseStore(TaskListStore({ now }, zone, emptyList(), backgroundScope), { _, _ -> true }, { now }, zone, sampleCourses(now, zone), backgroundScope, scanOn = true)
            val store = ScanStore(all, SampleDoor(play, { now++ }, zone), { now }, zone, backgroundScope, true)
            store.scan()
            store.read(play.code!!)
            advanceTimeBy(12_000)
            return store.state.value.run { moment?.line ?: sheet?.title }
        }
        assertEquals("Tercatat hadir di SIKOLA", line(SampleScan.RECORDED))
        assertEquals("Tercatat terlambat di SIKOLA", line(SampleScan.LATE))
        assertEquals("Tercatat tidak hadir", line(SampleScan.ABSENT))
        assertEquals("Kehadiranmu belum terlihat", line(SampleScan.NOT_SEEN))
        assertEquals("Hadir di pertemuan 2 November", line(SampleScan.OTHER_WEEK))
    }

    @Test
    fun everyLineStaysShort() {
        val sheets = with(ScanTexts) { listOf(intro, classes(emptyList()), notSeen(""), notRead(""), noPermission, noCamera, signIn, busy, offline, notConnected) }
        for (line in sheets.flatMap { listOf(it.title, it.hint) } + ScanTexts.points + ScanTexts.steps) assertTrue(line.length <= 52, line)
        assertEquals(listOf("1×", "1,5×", "3×"), listOf(1f, 1.52f, 3f).map(ScanTexts::zoom))
    }
}
