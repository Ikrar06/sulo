package dev.ikrar.sulo.core.reminders

import dev.ikrar.sulo.core.calendar.AcademicEvent
import dev.ikrar.sulo.core.calendar.DayRange
import dev.ikrar.sulo.core.calendar.Holiday
import dev.ikrar.sulo.core.calendar.eventReminders
import dev.ikrar.sulo.core.calendar.holidayReminders
import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.neosia.ClassTime
import dev.ikrar.sulo.core.neosia.classesToday
import dev.ikrar.sulo.core.prefs.CalendarNotice
import dev.ikrar.sulo.core.prefs.prefsFrom
import dev.ikrar.sulo.core.radar.isMovedEarlier
import dev.ikrar.sulo.core.radar.newsCategory
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.assertSame
import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.checkEach
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.int
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.longOrNull
import dev.ikrar.sulo.core.support.plain
import dev.ikrar.sulo.core.support.read
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.textOrNull
import dev.ikrar.sulo.core.tasks.AssignGrade
import dev.ikrar.sulo.core.tasks.GradeBadge
import dev.ikrar.sulo.core.tasks.GradeKind
import dev.ikrar.sulo.core.tasks.GradeLine
import dev.ikrar.sulo.core.tasks.GradeOutcome
import dev.ikrar.sulo.core.tasks.GradeResult
import dev.ikrar.sulo.core.tasks.gradeBadge
import dev.ikrar.sulo.core.tasks.gradeLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

private val vectors = coreVectors("reminders")
private val calendar: List<AcademicEvent> = vectors.getValue("calendar").jsonArray.map(::event)
private val daysOff: List<Holiday> = vectors.getValue("daysOff").jsonArray.map(::dayOff)

/** The core's reader of the calendar file takes only what it knows; here the unknown fields are dropped first. */
private fun event(value: JsonElement): AcademicEvent =
    JsonObject(value.jsonObject.filterKeys { it in setOf("id", "semester", "kategori", "judul", "mulai", "selesai", "perkiraan", "audiens", "rincian") }).read()

private fun dayOff(x: JsonElement) = Holiday("x", x["nama"].text, x["mulai"].text, x["selesai"].text)

private fun List<JsonElement>.array() = JsonArray(this)
private fun strings(values: List<String>) = values.map(::JsonPrimitive).array()

private fun relogin(value: JsonElement) = value.jsonArray.map { Source.valueOf(it.text.uppercase()) }

private fun input(x: JsonElement): PlanInput {
    val dates = CampusDates(
        events = x["calendar"]["events"].jsonArray.map(::event),
        krsWindows = x["krsWindows"].jsonArray.map { KrsWindow(it["start"].text, it["end"].text, it["caption"].textOrNull) },
        nudges = x["nudges"].jsonArray.map { NudgePeriod(it["id"].text, Nudge.valueOf(it["nudge"].text.uppercase()), it["mulai"].text, it["selesai"].text) },
        daysOff = x["calendar"]["holidays"].jsonArray.map(::dayOff),
        classes = x["classes"].let { if (it is JsonNull) emptyList() else it["meetings"].jsonArray.map(::classTime) },
        holidays = x["classes"].let { if (it is JsonNull) emptyList() else it["holidays"].jsonArray.map(::holiday) },
    )
    val cycle = if ("lastCycleAt" in x.jsonObject) LastCycle(x["lastCycleAt"].longOrNull, x["deliveredUntil"].longOrNull) else null
    val session = x["session"]
    return PlanInput(
        x["now"].long, x["timeZone"].text, x["tasks"].read(), x["taskState"].read(), setOf(401, 402),
        prefsFrom(JsonObject(mapOf("reminders" to x["settings"], "updates" to x["updates"], "calendar" to x["calendar"]["settings"]))),
        x["sent"].read(), SessionView(SessionState.valueOf(session["state"].text), session["expiredAt"].longOrNull, session["dataAt"].longOrNull),
        x["changes"].read(), dates, cycle, relogin(x["relogin"]),
    )
}

private fun classTime(x: JsonElement) = ClassTime(x["name"].text, x["weekday"].int, x["start"].text, x["end"].text)
private fun holiday(x: JsonElement) = DayRange(x["mulai"].text, x["selesai"].text, x["nama"].text)

private fun told(n: Notice, now: Long): JsonObject {
    val more: Map<String, JsonElement> = when (n.kind) {
        NoticeKind.TASK -> mapOf("task" to JsonPrimitive(n.task?.eventId), "snoozed" to JsonPrimitive(n.isSnoozed))
        NoticeKind.TASKS -> mapOf("task" to JsonPrimitive(n.task?.eventId), "count" to JsonPrimitive(n.count))
        NoticeKind.MORNING -> mapOf("morning" to (n.morning?.let(::counts) ?: JsonNull), "relogin" to strings(n.relogin.map { if (it == Source.SIPAKAMASE) "Sipakamase" else it.name }))
        NoticeKind.NEWS -> mapOf("courseId" to JsonPrimitive(n.courseId), "news" to strings(n.news.map { it.id }))
        NoticeKind.NEWS_SUMMARY -> mapOf("count" to JsonPrimitive(n.count), "courses" to JsonPrimitive(n.courses))
        NoticeKind.CALENDAR -> mapOf("event" to JsonPrimitive(n.event?.id), "stage" to JsonPrimitive(n.stage?.key))
        NoticeKind.KRS -> mapOf("stage" to JsonPrimitive(n.stage?.key), "end" to JsonPrimitive(n.krs?.end), "caption" to JsonPrimitive(n.krs?.caption))
        NoticeKind.NUDGE -> mapOf("nudge" to JsonPrimitive(n.nudge?.key))
        NoticeKind.SESSION -> emptyMap()
    }
    val head = mapOf("id" to notificationId(n), "kind" to n.kind.key, "key" to n.key, "mood" to noticeMood(n, now).name.lowercase())
    return JsonObject(head.mapValues { JsonPrimitive(it.value) } + more)
}

private fun counts(m: MorningCounts) = JsonObject(
    mapOf(
        "overdue" to JsonPrimitive(m.overdue), "today" to JsonPrimitive(m.today), "tomorrow" to JsonPrimitive(m.tomorrow), "events" to strings(m.events),
        "classes" to m.classes.map { JsonObject(mapOf("name" to JsonPrimitive(it.name), "start" to JsonPrimitive(it.start))) }.array(),
    ),
)

class ReminderVectorsTest {
    @Test
    fun plans() = vectors.checkEach("plans") { x, out ->
        val plan = planReminders(input(x))
        assertEquals(out["send"].plain(), plan.send.map { told(it, x["now"].long) }.array().plain())
        assertEquals(out["done"].jsonArray.map { it.text }, plan.done.sorted())
        assertEquals(out["nextAt"].longOrNull, plan.nextAt)
    }

    /** Weeks of one account: every notification and everything stored, step by step. */
    @Test
    fun wholeWeeks() = runBlocking {
        for ((number, story) in vectors.getValue("stories").jsonArray.withIndex()) {
            val store = MemoryStore(mapOf("global:currentUser" to "7"))
            val turn = StoreTurn()
            for ((index, step) in story.jsonArray.withIndex()) {
                for ((key, value) in step["puts"].jsonObject) if (value is JsonNull) store.remove(listOf(key)) else store.set(key, value.toString())
                val now = step["now"].long
                cover(store, step["covered"].longOrNull)
                val before = store.data
                val shown = mutableListOf<String>()
                val request = CycleRequest(now, "Asia/Makassar", CampusDates(calendar, daysOff = daysOff), relogin(step["relogin"]))
                val result = runNotifyCycle(store, turn, request) { id, _ -> if (step["failing"].bool) error("no") else shown += id }
                val name = "story ${number + 1}, step $index"
                assertEquals(step["out"]["shown"].jsonArray.map { it.text }, shown, name)
                assertEquals(step["out"]["nextAt"].longOrNull, result.nextAt, name)
                cover(store, null)
                val changed = store.data.keys.filter { store.data[it] != before[it] }.associateWith { store.json(it) }
                for (key in changed.keys + step["out"]["changed"].jsonObject.keys) {
                    assertEquals((step["out"]["changed"].jsonObject[key] ?: store.json(key)).plain(), store.json(key).plain(), "$name: $key")
                }
            }
        }
    }

    /** TypeScript is told by its caller how far the last plan reached; here it is among the sent keys. */
    private suspend fun cover(store: MemoryStore, until: Long?) {
        val sent = store.json("u:7:notified").let { if (it is JsonObject) it.toMap() else emptyMap() } - "meta:covered"
        // Never written for an account without a cycle.
        if (sent.isEmpty()) return
        if (until == null && "meta:covered" !in store.data["u:7:notified"].orEmpty()) return
        store.set("u:7:notified", JsonObject(sent + listOfNotNull(until?.let { "meta:covered" to JsonPrimitive(it) })).toString())
    }

    @Test
    fun calendarReminders() = vectors.checkEach("calendarReminders") { x, out ->
        val wanted = x.jsonObject.filterValues { it.bool }.keys.map { CalendarNotice.valueOf(it.uppercase()) }.toSet()
        val found = eventReminders(calendar, wanted).map { mapOf("key" to it.key, "kind" to it.kind.name.lowercase(), "stage" to it.stage.key, "day" to it.day) }
        assertSame(out, found)
    }

    @Test
    fun daysOffAreToldOnce() = vectors.checkEach("holidayReminders") { x, out ->
        val found = holidayReminders(x["holidays"].jsonArray.map(::dayOff), CalendarNotice.entries.toSet(), x["today"].text)
        assertSame(out, found.map { mapOf("key" to it.key, "name" to it.event.title, "end" to it.event.end, "stage" to it.stage.key, "day" to it.day) })
    }

    @Test
    fun sentKeysThatStay() = vectors.checkEach("prune") { x, out ->
        val tasks = x["tasks"].jsonArray.map { Task(it.long, null, 1, "", "assign", null, "", false, 0, 0, null) }
        assertSame(out, pruneSent(x["sent"].read(), 1_794_535_200, tasks, x["live"].read<List<String>>().toSet()))
    }

    @Test
    fun names() = vectors.checkEach("names") { x, out -> assertEquals(out.text, shortName(x["name"].text, x["max"].int)) }

    @Test
    fun ids() = vectors.checkEach("ids") { x, out ->
        val target = parseNotificationId(x.text)
        assertEquals(NotificationTarget(out["kind"].text, out["eventId"].longOrNull, out["entryId"].textOrNull, out["courseId"].longOrNull), target)
    }

    @Test
    fun newsKinds() = vectors.checkEach("kinds") { x, out ->
        assertEquals(out["category"].textOrNull, newsCategory(x.read())?.name?.lowercase())
        assertEquals(out["earlier"].bool, isMovedEarlier(x.read()))
    }

    @Test
    fun classes() = vectors.checkEach("classes") { x, out ->
        val found = classesToday(x["meetings"].jsonArray.map(::classTime), x["day"].text, x["minute"].int, x["holidays"].jsonArray.map(::holiday))
        assertEquals(out.jsonArray.map { it.text }, found.map { it.name })
    }

    @Test
    fun gradesOnTheScreen() {
        vectors.checkEach("badges") { x, out ->
            val grade = if (x["graded"].bool) AssignGrade(GradeKind.GRADED, "90") else null
            val badge = gradeBadge(grade, x["gradesShown"].bool, x["privacyMode"].bool)
            assertEquals(out.textOrNull, badge?.let { if (it == GradeBadge.SHOWN) "value" else it.name.lowercase() })
        }
        val names = mapOf(GradeLine.GRADE to "value", GradeLine.NOT_GRADED to "none", GradeLine.SESSION_EXPIRED to "expired")
        vectors.checkEach("lines") { x, out ->
            val outcome = GradeOutcome(GradeResult.valueOf(x["status"].text.uppercase()), x["grade"].let { if (it is JsonNull) null else it.read() }, reason = x["reason"].textOrNull)
            assertEquals(out.text, gradeLine(outcome).let { names[it] ?: it.name.lowercase() })
        }
    }
}
