package dev.ikrar.sulo.core.neosia

import dev.ikrar.sulo.core.calendar.AcademicEvent
import dev.ikrar.sulo.core.calendar.Audience
import dev.ikrar.sulo.core.calendar.BUNDLED_CALENDAR
import dev.ikrar.sulo.core.calendar.EventCategory
import dev.ikrar.sulo.core.calendar.calendarFrom
import dev.ikrar.sulo.core.grades.transcriptOf
import dev.ikrar.sulo.core.net.readTechLog
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.prefs.CalendarNotice
import dev.ikrar.sulo.core.reminders.Nudge
import dev.ikrar.sulo.core.reminders.nudgePeriods
import dev.ikrar.sulo.core.reminders.readCampusDates
import dev.ikrar.sulo.core.request.TestClock
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.MemoryVault
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.text
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

private const val NOW = 1_800_000_000L

class NeosiaStoreTest {
    private val vectors = coreVectors("neosia")
    private val synthetic = vectors.getValue("synthetic")
    private val clock = TestClock(NOW)
    private val turn = StoreTurn()
    private val account = mapOf("global:currentUser" to "5", "u:5:courses" to "${vectors.getValue("courses")}")

    private fun message(endpoint: NeosiaEndpoint, data: JsonElement? = projectNeosia(endpoint, synthetic[endpoint.id])) =
        """{"type":"$CAPTURE_TYPE","v":2,"endpoint":"${endpoint.id}","status":"ok","at":1,"data":$data}"""

    /** NEOSIA connected and every page opened once. */
    private suspend fun full(store: KeyValueStore = MemoryStore(account)): KeyValueStore {
        NeosiaModule(store, clock, turn).connect()
        assertEquals(NeosiaEndpoint.entries.size, NeosiaInbox(store, clock, turn).take(NeosiaEndpoint.entries.map(::message)).size)
        return store
    }

    @Test
    fun aPrivateFieldIsDroppedEvenWhenItIsNamed() {
        val careless = Kept.Fields(mapOf("nim" to Kept.Plain, "NIK" to Kept.Plain, "nama" to Kept.Plain, "total" to Kept.Sum(listOf("nominal"))), others = Kept.Plain)
        val answer = Json.parseToJsonElement("""{"nim":"x","NIK":"x","nama":"A","Email":"x","nominal":5,"kode":"B","dua kata":1}""")
        assertEquals("""{"nama":"A","kode":"B"}""", "${project(careless, answer)}")
        assertTrue(NeosiaEndpoint.entries.flatMap { namesIn(it.kept) }.none { it in DROPPED_FIELDS })
    }

    @Test
    fun aTextShapedLikeAStudentNumberIsDropped() {
        // Put together here, so no file holds anything that looks like a real one.
        val number = "H07" + "1230001"
        val kept = listOf("x$number", "${number}2", "${number}_").filter { project(Kept.Plain, JsonPrimitive(it)) != null }
        assertEquals(listOf("x$number", "${number}2", "${number}_"), kept)
        for (text in listOf(number, number.lowercase(), "a $number.", "($number)")) assertNull(project(Kept.Plain, JsonPrimitive(text)), text)
    }

    @Test
    fun whatAnOlderVersionStoredIsNoComparison() = runBlocking<Unit> {
        val store = full() as MemoryStore
        val key = snapshotKey(NeosiaEndpoint.HOME)
        store.set(key, store.data.getValue(key).replace("\"v\":2", "\"v\":1"))
        val again = NeosiaInbox(store, clock, turn).take(listOf(message(NeosiaEndpoint.HOME))).single()
        assertTrue(again.isFirst && again.isChanged)
    }

    @Test
    fun aListIsCutAtItsLimit() {
        val long = JsonArray(List(MAX_ITEMS + 1) { JsonPrimitive(it) })
        assertEquals(MAX_ITEMS, (project(Kept.Each(Kept.Plain), long) as JsonArray).size)
    }

    private fun namesIn(kept: Kept): List<String> = when (kept) {
        Kept.Plain -> emptyList()
        is Kept.Sum -> kept.path
        is Kept.Each -> namesIn(kept.item)
        is Kept.Fields -> kept.named.keys.toList() + kept.named.values.flatMap(::namesIn) + kept.others?.let(::namesIn).orEmpty()
    }

    @Test
    fun nothingPrivateIsEverStored() = runBlocking<Unit> {
        val store = full() as MemoryStore
        val all = store.data.filterKeys { it.startsWith(NEOSIA_DATA_PREFIX) }.values.joinToString()
        val secrets = listOf("D000000001", "0000000000000001", "SINTETIS", "Jalan Sintetis", "7654321", "Bank", "survey.example", "87.65", "263.95", "1999-12-31", "Halo")
        assertTrue(secrets.none { it in all }, all)
        assertTrue("Dosen Satu" in all)
    }

    @Test
    fun aMessageThatIsTooLongIsRefused() {
        val good = message(NeosiaEndpoint.HOME)
        assertNotNull(parseCapture(good.padEnd(MAX_CAPTURE_CHARS)))
        assertNull(parseCapture(good.padEnd(MAX_CAPTURE_CHARS + 1)))
        assertNull(parseCapture("bukan json"))
    }

    @Test
    fun screensWithoutGradesDoNotSeeThem() = runBlocking<Unit> {
        val store = full()
        val plain = readNeosia(store)
        val withGrades = readNeosiaWithGrades(store)
        assertEquals(3.51, studyProfile(withGrades)?.gpa)
        assertEquals(2, transcriptOf(withGrades).size)
        assertNull(studyProfile(plain)?.gpa)
        assertNull(studyProfile(plain)?.semesterGpa)
        assertEquals(64.0, studyProfile(plain)?.creditsPassed)
        assertTrue(transcriptOf(plain).isEmpty())
        assertTrue(plain.snapshots.values.none { "3.51" in "${it.data}" || "3.6" in "${it.data}" || "nilai_huruf" in "${it.data}" })
        assertNull(nextNeosiaPage(plain, wasSignedIn = false, last = null), "the checklist is complete all the same")
    }

    @Test
    fun whatAnOlderVersionKeptIsIgnoredAndWhatIsNoLongerReadIsDeleted() = runBlocking<Unit> {
        val store = full() as MemoryStore
        store.set("neosia:snap:dashboard", store.data.getValue("neosia:snap:dashboard").replace("\"v\":2", "\"v\":1"))
        store.set("neosia:snap:getStatusPembayaran", "{}")
        assertNull(readNeosia(store)[NeosiaEndpoint.HOME])
        pruneNeosia(store)
        assertFalse("neosia:snap:getStatusPembayaran" in store.data)
        assertTrue("neosia:snap:dashboard" in store.data)
    }

    @Test
    fun anAnswerThatCannotBeStoredIsNotedByName() = runBlocking<Unit> {
        val memory = MemoryStore(account)
        val store = object : KeyValueStore by memory {
            override suspend fun set(key: String, value: String) {
                check(key != "neosia:snap:dashboard") { "isi: $value" }
                memory.set(key, value)
            }
        }
        NeosiaModule(store, clock, turn).connect()
        val stored = NeosiaInbox(store, clock, turn).take(listOf(message(NeosiaEndpoint.HOME), message(NeosiaEndpoint.SURVEY)))
        assertEquals(listOf(NeosiaEndpoint.SURVEY), stored.map { it.endpoint })
        assertEquals(listOf("neosia:dashboard store_failed"), readTechLog(store).map { "${it.fn} ${it.status}" })
    }

    @Test
    fun disconnectingForgetsEverythingButTheRest() = runBlocking<Unit> {
        val store = full() as MemoryStore
        val module = NeosiaModule(store, clock, turn)
        module.note(PageResult.SIGNED_IN, SeenBy.TAP)
        module.noteVisit()
        setCourseLink(store, turn, "23D12100001", 15)
        setCourseLink(store, turn, "23D12100002", null)
        assertEquals(mapOf("23D12100001" to 15L, "23D12100002" to null), readCourseLinks(store))
        assertTrue(isNeosiaOn(store))
        module.disconnect(SecretKeeper(MemoryVault()))
        assertFalse(isNeosiaOn(store))
        assertTrue(store.data.keys.none { it.startsWith(NEOSIA_DATA_PREFIX) })
        assertTrue("u:5:courses" in store.data)
        assertTrue(NeosiaInbox(store, clock, turn).take(listOf(message(NeosiaEndpoint.HOME))).isEmpty(), "off: nothing is taken")
    }

    @Test
    fun theSessionIsRememberedFromWhatPagesShowed() = runBlocking<Unit> {
        val module = NeosiaModule(MemoryStore(), clock, turn)
        assertNull(module.lastVisitAt())
        module.note(PageResult.SIGNED_IN, SeenBy.TAP)
        module.note(PageResult.CLOSED, SeenBy.TAP)
        assertTrue(module.wasSignedIn())
        clock.now += 5_400
        module.note(PageResult.NEEDS_LOGIN, SeenBy.VISIT)
        assertFalse(module.wasSignedIn())
        assertEquals(listOf(1.5), neosiaSessionHours(module.sessionLog()))
        repeat(80) { module.note(PageResult.SIGNED_IN, SeenBy.TAP) }
        assertEquals(60, module.sessionLog().size)
        module.noteVisit()
        assertEquals(clock.now, module.lastVisitAt())
    }

    @Test
    fun theInviteRestsAfterLater() = runBlocking<Unit> {
        val store = MemoryStore()
        assertTrue(showsInvite(readInviteDismissal(store), NOW, "2027-08-30", emptyList()))
        dismissInvite(store, NOW, "2027-08-30")
        assertFalse(showsInvite(readInviteDismissal(store), NOW + 86_400, "2027-08-31", emptyList()))
        val window = AcademicEvent(id = "krs", category = EventCategory.KRS, title = "", start = "2027-09-20", end = "2027-09-24")
        assertTrue(showsInvite(readInviteDismissal(store), NOW + 8 * 86_400, "2027-09-07", listOf(window)))
    }

    @Test
    fun theRemindersReadClassesAndWindowsOnlyWhileConnected() = runBlocking<Unit> {
        val calendar = assertNotNull(calendarFrom(BUNDLED_CALENDAR))
        val store = full()
        setCourseLink(store, turn, "23D12100002", 14)
        val dates = readCampusDates(store, calendar)
        assertEquals(calendar.events, dates.events)
        assertEquals(listOf("Pengisian KRS", "Perubahan KRS"), dates.krsWindows.map { it.caption })
        assertEquals(listOf("Mekanika Fluida" to 1, "Statistik kita" to 3), dates.classes.map { it.name to it.weekday })
        assertEquals(setOf(Nudge.GRADES, Nudge.KRS), dates.nudges.map { it.nudge }.toSet())
        assertTrue(dates.holidays.isNotEmpty())
        store.set("global:prefs", """{"calendar":{"krs":false}}""")
        assertTrue(readCampusDates(store, calendar).krsWindows.isEmpty())
        NeosiaModule(store, clock, turn).disconnect(SecretKeeper(MemoryVault()))
        val without = readCampusDates(store, calendar)
        assertEquals(calendar.events, without.events)
        assertTrue(without.krsWindows.isEmpty() && without.nudges.isEmpty() && without.classes.isEmpty())
    }

    @Test
    fun theSurveyLinkIsNeverKept() {
        val survey = assertNotNull(projectNeosia(NeosiaEndpoint.SURVEY, synthetic["check_survey_status"]))
        assertEquals(setOf("is_filled"), survey.jsonObject.keys)
        assertEquals("Dr. Dosen Sintetis Pembimbing, S.T., M.T.", projectNeosia(NeosiaEndpoint.ADVISOR, synthetic["getCurrentPenasihatAkademik"])!!["currentPenasihatAkademik"]!!["dosen"]["nama"].text)
    }

    private fun monday(name: String, start: String, end: String) =
        LinkedMeeting(ClassMeeting(null, name, null, null, 2.0, 1, start, end, null, emptyList()), null, isChosen = false, displayName = name, classLabel = null, color = null)

    @Test
    fun theClassOfThisMinuteAndTheNextOne() {
        val meetings = listOf(monday("Pagi", "08:00", "10:00"), monday("Tumpang", "09:00", "11:00"))
        val day = "2027-08-30"
        fun now(minute: Int) = classNow(meetings, day, minute, emptyList())?.displayName
        assertEquals(listOf(null, "Pagi", "Pagi", "Tumpang", "Tumpang", null), listOf(469, 470, 529, 530, 659, 660).map(::now))
        fun next(minute: Int) = nextClass(meetings, day, minute, emptyList())?.let { it.meeting.displayName to it.day }
        assertEquals("Pagi" to day, next(479))
        assertEquals("Tumpang" to day, next(480))
        assertEquals("Pagi" to "2027-09-06", next(540))
    }

    @Test
    fun aDateThatIsOnlyEstimatedOrForNewcomersCountsForNothing() {
        val calendar = assertNotNull(calendarFrom(BUNDLED_CALENDAR))
        fun event(category: EventCategory, isEstimate: Boolean = false, audience: Audience = Audience.STUDENTS) =
            AcademicEvent(id = "$category$isEstimate$audience", category = category, title = "X", start = "2027-09-01", end = null, isEstimate = isEstimate, audience = audience)
        val holidays = listOf(event(EventCategory.HOLIDAY), event(EventCategory.HOLIDAY, isEstimate = true))
        val own = calendar.copy(events = holidays, holidays = emptyList())
        assertEquals(1, holidayRanges(own).size)
        val windows = listOf(event(EventCategory.KRS), event(EventCategory.KRS, isEstimate = true), event(EventCategory.KRS, audience = Audience.APPLICANTS))
        assertEquals(1, nudgePeriods(windows, setOf(CalendarNotice.KRS)).size)
    }
}
