package dev.ikrar.sulo.core.neosia

import dev.ikrar.sulo.core.calendar.AcademicEvent
import dev.ikrar.sulo.core.calendar.BUNDLED_CALENDAR
import dev.ikrar.sulo.core.calendar.EventCategory
import dev.ikrar.sulo.core.calendar.calendarFrom
import dev.ikrar.sulo.core.grades.GRADE_LETTERS
import dev.ikrar.sulo.core.grades.estimatedGpa
import dev.ikrar.sulo.core.grades.gpaAxis
import dev.ikrar.sulo.core.grades.improvable
import dev.ikrar.sulo.core.grades.passedCredits
import dev.ikrar.sulo.core.grades.semesterNames
import dev.ikrar.sulo.core.grades.semestersOf
import dev.ikrar.sulo.core.grades.simulatedGpa
import dev.ikrar.sulo.core.grades.transcriptOf
import dev.ikrar.sulo.core.model.CourseRecord
import dev.ikrar.sulo.core.prefs.CalendarNotice
import dev.ikrar.sulo.core.reminders.KrsWindow
import dev.ikrar.sulo.core.reminders.nudgePeriods
import dev.ikrar.sulo.core.request.TestClock
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.NAMES
import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.checkEach
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.double
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.int
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.longOrNull
import dev.ikrar.sulo.core.support.plain
import dev.ikrar.sulo.core.support.read
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.textOrNull
import dev.ikrar.sulo.core.time.addDays
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

private const val NOW = 1_800_000_000L
private const val TODAY = "2027-08-30"

class NeosiaVectorsTest {
    private val vectors = coreVectors("neosia")
    private val synthetic = vectors.getValue("synthetic")
    private val courses = vectors.getValue("courses").read<List<CourseRecord>>()
    private val calendars =
        mapOf("small" to coreVectors("calendar").getValue("small"), "bundled" to BUNDLED_CALENDAR).mapValues { assertNotNull(calendarFrom(it.value)) }

    private fun json(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is JsonElement -> value
        is Boolean -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is List<*> -> JsonArray(value.map(::json))
        is Map<*, *> -> JsonObject(value.entries.associate { "${it.key}" to json(it.value) })
        else -> JsonPrimitive("$value")
    }

    private fun assertJson(expected: JsonElement, actual: Any?, what: String = "") = assertEquals(expected.plain(), json(actual).plain(), what)

    private fun change(node: JsonElement, path: List<JsonElement>, patch: JsonElement): JsonElement {
        val key = path.first()
        val rest = path.drop(1)
        val isSet = "set" in patch.jsonObject
        if (node is JsonArray) {
            if (rest.isEmpty() && !isSet) return JsonArray(node.filterIndexed { i, _ -> i != key.int })
            return JsonArray(node.mapIndexed { i, item -> if (i != key.int) item else if (rest.isEmpty()) patch["set"] else change(item, rest, patch) })
        }
        val fields = node.jsonObject
        return when {
            rest.isNotEmpty() -> JsonObject(fields + (key.text to change(fields.getValue(key.text), rest, patch)))
            isSet -> JsonObject(fields + (key.text to patch["set"]))
            else -> JsonObject(fields - key.text)
        }
    }

    private fun changed(value: JsonElement, patch: JsonElement) = if (patch is JsonNull) value else change(value, patch["path"].jsonArray, patch)
    private fun endpoint(id: String) = NeosiaEndpoint.entries.single { it.id == id }

    @Test
    fun onlyKnownAddressesAreRead() {
        vectors.checkEach("addresses") { url, out -> assertEquals(out.textOrNull, neosiaEndpointOf(url.text)?.id) }
    }

    @Test
    fun onlyNamedFieldsStay() {
        vectors.checkEach("answers") { case, out ->
            val id = case["endpoint"].text
            val answer = case["wrap"].jsonArray.reversed().fold(changed(synthetic[id], case["patch"])) { inner, key -> JsonObject(mapOf(key.text to inner)) }
            assertEquals(stableText(out), stableText(projectNeosia(endpoint(id), answer) ?: JsonNull))
        }
    }

    @Test
    fun onlyExactMessagesPass() {
        vectors.checkEach("messages") { case, out ->
            val id = case["endpoint"].text
            val good = json(mapOf("type" to CAPTURE_TYPE, "v" to 2, "endpoint" to id, "status" to "ok", "at" to 1, "data" to projectNeosia(endpoint(id), synthetic[id])))
            assertEquals(out.bool, parseCapture("${changed(good, case["patch"])}") != null)
        }
    }

    private fun dataOf(state: JsonElement) =
        NeosiaData(state["snapshots"].jsonObject.entries.associate { endpoint(it.key) to it.value.read<NeosiaSnapshot>() })

    private fun shown(window: KrsWindow?) = window?.let { listOf(it.start, it.end, it.caption, it.isFromCalendar) }
    private fun shown(meeting: ClassMeeting) = listOf(meeting.code, meeting.name, meeting.weekday, meeting.start)
    private fun shown(item: LinkedMeeting) = item.meeting.run {
        listOf(
            code, name, shortName, className, credits, weekday, start, end, room, lecturers, linkKey, item.course?.id, item.isChosen && item.course != null,
            item.displayName, item.classLabel, item.isOptedOut, item.color,
        )
    }

    private fun shown(readiness: KrsReadiness) = ReadinessItem.entries.mapNotNull { item ->
        val state = readiness.stateOf(item) ?: return@mapNotNull null
        val more = when (item) {
            ReadinessItem.WINDOW -> listOf(readiness.phase?.name?.lowercase())
            ReadinessItem.PAYMENT -> listOf(readiness.isPaid)
            ReadinessItem.SURVEY -> listOf(readiness.isSurveyFilled)
            ReadinessItem.CREDITS -> listOf(readiness.maxCredits, readiness.creditsLeft)
            ReadinessItem.KRS -> listOf(readiness.status?.name?.lowercase())
            ReadinessItem.ADVISOR -> listOf(readiness.advisor)
        }
        listOf(if (item == ReadinessItem.CREDITS) "sks" else item.name.lowercase(), state.name.lowercase()) + more
    }

    private val steps = mapOf(
        NeosiaPage.LOGIN to "login", NeosiaPage.HOME to "beranda", NeosiaPage.GRADES to "khs", NeosiaPage.KRS to "krs", null to "done",
    )

    @Test
    fun theScreensOfNeosia() {
        vectors.checkEach("states") { state, out ->
            val data = dataOf(state)
            val calendar = calendars.getValue(state["calendar"].text)
            val today = state["today"].text
            val minute = state["minute"].int
            val window = krsWindow(data, today, calendar.events)
            val holidays = holidayRanges(calendar)
            val meetings = linkedMeetings(classMeetings(data), courses, state["links"].jsonObject.mapValues { it.value.longOrNull }, NAMES)
            val next = nextClass(meetings, today, minute, holidays)
            val last = state["last"].textOrNull?.let { PageResult.valueOf(it.uppercase()) }
            val notices = setOfNotNull(CalendarNotice.KRS.takeIf { state["krs"].bool }, CalendarNotice.SANGGAH.takeIf { state["sanggah"].bool })
            val profile = studyProfile(data)
            assertJson(out["windows"], krsWindows(data).map(::shown), "windows")
            assertJson(out["window"], shown(window), "window")
            assertJson(out["card"], showsKrsCard(window, today), "card")
            assertJson(out["readiness"], shown(krsReadiness(data, window, today)), "readiness")
            assertJson(out["meetings"], meetings.map(::shown), "meetings")
            assertJson(out["distinct"], distinctClasses(meetings).map { shown(it.meeting) }, "distinct")
            assertJson(out["next"], next?.let { listOf(shown(it.meeting.meeting), it.day) }, "next")
            assertJson(out["now"], classNow(meetings, today, minute, holidays)?.let { shown(it.meeting) }, "now")
            assertJson(out["week"], meetingsBetween(meetings, today, addDays(today, 8), holidays).map { listOf(shown(it.meeting.meeting), it.day, it.holiday) }, "week")
            assertJson(out["profile"], profile?.run { listOf(semester, creditsPassed, gpa, semesterGpa, semestersAllowed, semestersLeft) }, "profile")
            assertJson(JsonArray(out["pages"].jsonArray.sortedBy { it[0].text }), NeosiaPage.entries.drop(1).sortedBy { it.url }.map { listOf(it.url, data.seenAt(it)) }, "pages")
            assertEquals(out["step"].text, steps.getValue(nextNeosiaPage(data, state["signedIn"].bool, last)), "step")
            assertEquals(out["status"]["lastSeenAt"].longOrNull, data.lastSeenAt)
            assertEquals(out["status"]["changedShape"].jsonArray.map { it.text }.toSet(), data.changedShape.map { it.id }.toSet())
            assertEquals(out["ics"].textOrNull, scheduleFile(data, calendar, today, "20270701T000000Z"))
            assertJson(out["nudges"], nudgePeriods(calendar.events, notices).map { listOf(it.id, it.nudge.name.lowercase(), it.start, it.end) }, "nudges")
        }
    }

    @Test
    fun theTranscript() {
        assertJson(vectors.getValue("letters"), GRADE_LETTERS)
        vectors.checkEach("states") { state, answer ->
            val out = answer["grades"]
            val data = dataOf(state)
            val rows = transcriptOf(data)
            val withC = state["withC"].bool
            val changes = rows.filterIndexed { i, _ -> i % 3 == 0 }.associate { it.key to if (withC) "A" else "C+" }
            assertJson(out["rows"], rows.map { listOf(it.key, it.code, it.name, it.credits, it.letter, it.semester, it.isCounted, it.isTransfer, it.isManual) }, "rows")
            assertJson(out["gpa"], estimatedGpa(rows), "gpa")
            assertJson(out["passed"], passedCredits(rows), "passed")
            assertJson(out["improvable"], improvable(rows, withC).map { it.key }, "improvable")
            assertJson(out["semesters"], semestersOf(rows).map { listOf(it.semester, it.rows.size, it.gpa, it.credits) }, "semesters")
            assertJson(JsonArray(out["names"].jsonArray.sortedBy { it[0].text }), semesterNames(data).entries.sortedBy { it.key }.map { (id, name) -> listOf(id, name.term, name.year, name.number) }, "names")
            assertJson(out["simulated"], simulatedGpa(rows, changes), "simulated")
        }
        vectors.checkEach("axes") { values, out ->
            val axis = gpaAxis(values.jsonArray.map { it.double })
            assertJson(out, mapOf("min" to axis.min, "max" to axis.max, "step" to axis.step, "ticks" to axis.ticks))
        }
    }

    @Test
    fun whatEachPageLeavesBehind() = vectors.checkEach("stories") { story, out ->
        val start = mapOf(
            "global:neosia" to """{"enabled":${story["on"].bool},"changedAt":1}""",
            "global:remoteConfig" to """{"enabled":${story["config"].bool},"minIntervalMinutes":180,"message":"","fetchedAt":0}""",
            "neosia:courseMap" to """{"23D12100003":15}""",
        )
        val account = mapOf("global:currentUser" to "5", "u:5:courses" to "${vectors.getValue("courses")}")
        val store = MemoryStore(if (story["account"].bool) start + account else start)
        val clock = TestClock(NOW)
        val turn = StoreTurn()
        val inbox = NeosiaInbox(store, clock, turn)
        runBlocking {
            story["steps"].jsonArray.zip(out.jsonArray).forEach { (step, seen) ->
                clock.now += step["wait"].long
                val stored = inbox.take(step["messages"].jsonArray.map { "$it" })
                assertJson(seen["results"], stored.map { listOf(it.endpoint.id, it.isChanged, it.isFirst) }, "results")
                assertEquals(seen["news"].int, recordNeosiaNews(store, turn, stored, clock.now), "news")
                seen["kept"].jsonObject.forEach { (id, kept) -> assertEquals(kept.plain(), store.json("neosia:snap:$id").plain(), id) }
                assertEquals(seen["log"].plain(), store.json("u:5:changes").plain(), "log")
            }
        }
    }

    private fun events(list: JsonElement) = list.jsonArray.mapIndexed { i, event ->
        AcademicEvent(id = "$i", category = event["kategori"].read<EventCategory>(), title = "", start = event["mulai"].text, end = event["selesai"].textOrNull)
    }

    @Test
    fun visitsTheInviteAndTheSessionLog() {
        vectors.checkEach("visits") { case, out ->
            assertEquals(out.bool, isNeosiaVisitDue(case["on"].bool, case["last"].longOrNull?.let { NOW - it }, NOW, TODAY, events(case["events"])))
        }
        vectors.checkEach("invites") { case, out ->
            val dismissal = case["dismissal"].takeIf { it !is JsonNull }?.read<InviteDismissal>()
            assertEquals(out.bool, showsInvite(dismissal, NOW, TODAY, events(case["events"])))
        }
        vectors.checkEach("logs") { log, out -> assertJson(out, neosiaSessionHours(log.read<List<NeosiaSessionEntry>>())) }
        vectors.checkEach("labels") { name, out -> assertEquals(out.textOrNull, classLabel(name.textOrNull, listOf("STATISTIKA", "Stat", null, "STATISTIKA LANJUT"))) }
        vectors.checkEach("keys") { of, out -> assertEquals(out.text, linkKeyOf(of["code"].textOrNull, of["name"].text)) }
    }
}
