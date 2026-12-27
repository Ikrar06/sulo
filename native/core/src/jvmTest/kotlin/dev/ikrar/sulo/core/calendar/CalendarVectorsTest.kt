package dev.ikrar.sulo.core.calendar

import dev.ikrar.sulo.core.prefs.CalendarGroup
import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.checkEach
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.int
import dev.ikrar.sulo.core.support.intOrNull
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.plain
import dev.ikrar.sulo.core.support.read
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.textOrNull
import dev.ikrar.sulo.core.support.vectors
import dev.ikrar.sulo.core.time.addDays
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** The calendar file the apps are built with. */
val BUNDLED_CALENDAR: JsonObject = vectors("packages/core/src/calendar/data/2026-2027.json")

class CalendarVectorsTest {
    private val vectors = coreVectors("calendar")
    private val small = vectors.getValue("small")
    private val calendars = mapOf("small" to small, "bundled" to BUNDLED_CALENDAR).mapValues { assertNotNull(calendarFrom(it.value), it.key) }

    private fun json(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is JsonElement -> value
        is Boolean -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is List<*> -> JsonArray(value.map(::json))
        is Map<*, *> -> JsonObject(value.entries.associate { "${it.key}" to json(it.value) })
        else -> JsonPrimitive("$value")
    }

    private fun assertJson(expected: JsonElement, actual: Any?) = assertEquals(expected.plain(), json(actual).plain())

    private fun change(node: JsonElement, path: List<JsonElement>, patch: JsonElement): JsonElement {
        val key = path.first()
        val rest = path.drop(1)
        if (node is JsonArray) return JsonArray(node.mapIndexed { i, item -> if (i != key.int) item else if (rest.isEmpty()) patch["set"] else change(item, rest, patch) })
        val fields = node.jsonObject
        return when {
            rest.isNotEmpty() -> JsonObject(fields + (key.text to change(fields.getValue(key.text), rest, patch)))
            "set" in patch.jsonObject -> JsonObject(fields + (key.text to patch["set"]))
            else -> JsonObject(fields - key.text)
        }
    }

    private fun lean(file: AcademicCalendar) = mapOf(
        "year" to file.year, "revision" to file.revision, "until" to file.validUntil, "decree" to file.decree, "pdf" to file.pdfUrl, "page" to file.pageUrl,
        "events" to file.events.map { listOf(it.id, it.semester, Json.encodeToJsonElement(it.category), it.title, it.start, it.end, it.isEstimate, Json.encodeToJsonElement(it.audience), it.details, Json.encodeToJsonElement(it.levels)) },
        "holidays" to file.holidays.map { listOf(it.id, it.name, it.start, it.end) },
        "weeks" to listOf(file.firstSemester, file.secondSemester).map { half ->
            half?.let { listOf(it.weeks.map { week -> listOf(week.number, week.monday) }, it.skipped.map { week -> listOf(week.monday, week.reason) }, it.utsWeek, it.uasWeek) }
        },
    )

    @Test
    fun aFileCountsOnlyWhenAllOfItIsRight() {
        vectors.checkEach("files") { patch, out ->
            assertJson(out, calendarFrom(change(small, patch["path"].jsonArray, patch))?.let(::lean))
        }
        vectors.checkEach("whole") { name, out -> assertJson(out, lean(calendars.getValue(name.text))) }
    }

    @Test
    fun aDayThatDoesNotExistSpoilsTheFile() {
        val text = small.toString()
        assertNotNull(parseCalendar(text))
        for (day in listOf("2027-13-02", "2027-02-30", "2027-00-02", "2027-08-00", "2027-08-32")) {
            assertNull(parseCalendar(text.replace("\"2027-08-02\"", "\"$day\"")), day)
        }
    }

    private fun weekJson(now: WeekNow): Map<String, Any?> = mapOf("semester" to now.semester?.key) + when (now.kind) {
        WeekKind.UNAVAILABLE -> mapOf("kind" to "unavailable")
        WeekKind.BEFORE -> mapOf("kind" to "before", "startsOn" to now.startsOn)
        WeekKind.NUMBERED -> mapOf("kind" to "week", "nomor" to now.number, "total" to now.total, "uts" to now.isUts, "uas" to now.isUas)
        WeekKind.SKIPPED -> mapOf("kind" to "excluded", "alasan" to now.reason)
        WeekKind.AFTER -> mapOf("kind" to "after")
    }

    private fun countdownJson(count: EventCountdown) = when (count.kind) {
        EventWhen.TODAY -> mapOf("kind" to "today")
        EventWhen.TOMORROW -> mapOf("kind" to "tomorrow")
        EventWhen.IN_DAYS -> mapOf("kind" to "days", "n" to count.days)
        EventWhen.RUNNING -> mapOf("kind" to "ongoing", "until" to count.until)
        EventWhen.RUNNING_OPEN -> mapOf("kind" to "ongoingOpen")
    }

    @Test
    fun theWeekAndTheNextDatesOfEveryDay() {
        vectors.checkEach("days") { input, out ->
            val file = calendars.getValue(input["calendar"].text)
            val day = input["day"].text
            assertJson(out["week"], weekJson(weekNow(file, day)))
            assertEquals(out["old"].bool, file.isOutOfDate(day))
            assertJson(out["next"], importantDates(file, day).take(4).map { listOf(it.event.id, it.isRunning, it.daysLeft, countdownJson(eventCountdown(it.event, day))) })
        }
        vectors.checkEach("levels") { level, out ->
            assertJson(out, importantDates(calendars.getValue("small"), "2027-08-10", level.read<StudyLevel>()).map { it.event.id })
        }
    }

    private fun part(it: WeekPart) = listOf(it.entry.id, it.column, it.span)

    @Test
    fun theMonthGrid() {
        vectors.checkEach("grids") { input, out ->
            val monday = input["monday"].text
            val shown = CalendarGroup.entries.filter { input["filter"][it.name.lowercase()].bool }.toSet()
            val tasks = input["tasks"].jsonArray.map { TaskOnDay(it["eventId"].long, it["name"].text, it["courseName"].text, it["courseColor"].int, it["dueAt"].long, it["dateKey"].text) }
            val classes = input["classes"].jsonArray.map {
                ClassOnDay(it["id"].text, it["dateKey"].text, it["name"].text, it["courseColor"].intOrNull, it["start"].text, it["end"].text, it["room"].textOrNull, it["holiday"].textOrNull)
            }
            val entries = calendarEntries(calendars.getValue(input["calendar"].text), shown, tasks, classes, input["estimates"].bool)
            assertJson(out["entries"], entries.map { listOf(it.id, it.group.name.lowercase(), it.title, it.start, it.end, it.isPeriod) })
            assertJson(out["next"], nextEntries(entries, monday).map { it.id })
            assertJson(out["days"], List(7) { day -> entriesOn(entries, addDays(monday, day)).map { it.id } })
            val layout = layoutWeek(entries, monday, input["lanes"].int)
            assertJson(out["bars"], layout.bars.map { part(it.part) + listOf(it.lane, it.part.continuesBefore, it.part.continuesAfter) })
            assertJson(out["hidden"], layout.hidden)
            assertJson(out["periods"], layout.periods.map(::part))
            assertJson(out["tints"], List(7) { layout.periodAt(it)?.entry?.id })
        }
    }

    @Test
    fun namesColoursAndMonths() {
        vectors.checkEach("categories") { name, out ->
            val category = name.read<EventCategory>()
            assertEquals(out["group"].text, category.group.name.lowercase())
            assertEquals(out["short"].bool, AcademicEvent("a", category = category, title = "", start = "").hasShortName)
        }
        vectors.checkEach("red") { name, out -> assertJson(out, holidayDays(calendars.getValue(name.text)).toList()) }
        vectors.checkEach("months") { month, out ->
            assertJson(out["grid"], monthGrid(month.text))
            assertJson(out["shifted"], listOf(-13, -1, 0, 1, 12).map { shiftMonth(month.text, it) })
        }
        vectors.checkEach("intakes") { year, out -> assertJson(out, calendars.getValue("small").events.filter { it.namesIntake(year.int) }.map { it.id }) }
        val feeds = mapOf("inti-s1" to PublicFeed.CORE_S1, "wisuda" to PublicFeed.GRADUATION, "libur-nasional" to PublicFeed.HOLIDAYS)
        vectors.checkEach("feeds") { id, out -> assertEquals(out.text, feeds.getValue(id.text).url) }
    }

    @Test
    fun aWeeklyClassInACalendarFile() {
        val weeks = assertNotNull(calendars.getValue("small").firstSemester)
        vectors.checkEach("classes") { input, out ->
            val cls = input["cls"]
            val weekly = WeeklyClass(cls["uidBase"].text, cls["summary"].text, cls["location"].textOrNull, cls["firstDate"].text, cls["start"].text, cls["end"].text)
            val holidays = input["holidays"].jsonArray.map { DayRange(it["mulai"].text, it["selesai"].text, "") }
            val repeats = repeatsOf(weekly, weeks, input["uasStart"].text, holidays)
            val lines = weeklyEventLines(weekly, repeats, "20270701T000000Z")
            assertJson(out, lines?.let { mapOf("until" to repeats.until, "exdates" to repeats.skipped, "lines" to it) })
        }
    }
}
