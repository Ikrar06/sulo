package dev.ikrar.sulo.core.radar

import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeLogEntry
import dev.ikrar.sulo.core.model.CourseSnapshot
import dev.ikrar.sulo.core.model.RadarMeta
import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.moodle.CourseItem
import dev.ikrar.sulo.core.moodle.PopupNotification
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.NOW
import dev.ikrar.sulo.core.support.assertSame
import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.checkEach
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.longOrNull
import dev.ikrar.sulo.core.support.read
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.textOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray

class RadarVectorsTest {
    private val vectors = coreVectors("radar")

    private fun item(it: JsonElement) =
        CourseItem(it["cmId"].long, it["name"].text, it["module"].text, it["visible"].bool, it["uservisible"].bool, it["sectionId"].long, it["url"].textOrNull)

    private fun notification(it: JsonElement) = PopupNotification(
        it["id"].long, it["subject"].text, it["component"].text, it["eventtype"].text, it["timecreated"].long, it["read"].bool,
        it["contexturl"].textOrNull, it["customdata"].textOrNull,
    )

    @Test
    fun aCourseIsComparedWithItsLastSnapshot() = vectors.checkEach("diff") { input, out ->
        val diff = diffCourse(input["previous"].read<CourseSnapshot?>(), input["fresh"].jsonArray.map(::item), 5, 401, NOW)
        assertSame(out["next"], diff.next)
        assertSame(out["changes"], diff.changes)
    }

    @Test
    fun newTasksAndMovedDatesAreFound() = vectors.checkEach("tasks") { input, out ->
        assertSame(out, diffTasks(input["previous"].read(), input["next"].read(), input["baseline"].bool))
    }

    @Test
    fun oneThingIsLoggedOnce() = vectors.checkEach("log") { input, out ->
        val log = input["log"].read<List<ChangeLogEntry>>()
        val changes = input["changes"].read<List<Change>>()
        assertSame(out["log"], appendChanges(log, changes, NOW))
        assertEquals(out["seen"].bool, markAllSeen(log).all { it.seen })
        assertSame(out["opened"], countOpen(log, NOW).map { it.opens })
        assertSame(out["markers"], taskMarkers(log, NOW).entries.associate { it.key.toString() to it.value.name.lowercase() })
        assertSame(out["tasks"], changes.map(::isNewTaskActivity))
    }

    @Test
    fun onlyKnownPagesAreLinked() = vectors.checkEach("urls") { input, out ->
        assertEquals(out.textOrNull, cleanContextUrl(input.textOrNull, Limits.SIKOLA_ORIGIN))
    }

    /** 1.2.0 tidies such an address first; SIKOLA writes none like it. */
    @Test
    fun anAddressThatNeedsTidyingIsNotLinked() {
        assertNull(cleanContextUrl("${Limits.SIKOLA_ORIGIN}/mod/x/../assign/view.php?id=1", Limits.SIKOLA_ORIGIN))
        assertNull(cleanContextUrl("https://a" + "@sikola-v2.unhas.ac.id/course/view.php?id=4", Limits.SIKOLA_ORIGIN))
    }

    @Test
    fun theCourseComesFromTheNotificationsData() = vectors.checkEach("custom") { input, out ->
        assertEquals(out.longOrNull, courseIdOf(input.textOrNull))
    }

    @Test
    fun notificationsAfterTheLastOneAreNews() = vectors.checkEach("scan") { input, out ->
        val scan = scanNotifications(input["found"].jsonArray.map(::notification), input["lastId"].longOrNull, Limits.SIKOLA_ORIGIN)
        assertSame(out["changes"], scan.changes)
        assertEquals(out["lastId"].long, scan.lastId)
    }

    @Test
    fun coursesTakeTurns() = vectors.checkEach("turns") { input, out ->
        val radar = RadarMeta(input["checkedAt"].read(), notificationsLastId = 1, calendarBaseline = true, courseAccess = input["access"].read())
        val soon = coursesDueSoon(input["tasks"].read<List<Task>>(), NOW)
        assertSame(out["soon"], soon.sorted())
        val active = input["active"].jsonArray.map { it.long }.toSet()
        assertSame(out["picked"], pickCourses(active, radar, soon, if (input["all"].bool) RadarMode.FULL else RadarMode.NORMAL, NOW))
        assertEquals(emptyList(), pickCourses(active, radar, soon, RadarMode.SAVER, NOW))
    }
}
