package dev.ikrar.sulo.core.courses

import dev.ikrar.sulo.core.model.ActiveReason
import dev.ikrar.sulo.core.model.CourseRecord
import dev.ikrar.sulo.core.moodle.EnrolledCourse
import dev.ikrar.sulo.core.request.NOW
import dev.ikrar.sulo.core.support.NAMES
import dev.ikrar.sulo.core.support.assertSame
import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.checkEach
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.int
import dev.ikrar.sulo.core.support.intOrNull
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.read
import dev.ikrar.sulo.core.support.text
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.booleanOrNull

class CourseVectorsTest {
    private val vectors = coreVectors("tasks")

    @Test
    fun namesAreTakenApartAndMadeReadable() = vectors.checkEach("names") { input, out ->
        assertSame(out["parsed"], parseCourseName(input.text))
        assertEquals(out["display"].text, toDisplayCase(input.text))
    }

    @Test
    fun theListIsShownInTheSameWay() = vectors.checkEach("lists") { input, out ->
        val courses = input.read<List<CourseRecord>>()
        val parts = partitionCourses(courses, NAMES)
        assertSame(out["alias"], courses.map(::courseAlias))
        assertSame(out["withClass"], courses.map(::courseNameWithClass))
        assertSame(out["sikola"], courses.map(::sikolaName))
        assertSame(out["active"], activeCourseIds(courses).toList())
        assertSame(out["followed"], parts.followed.map { it.id })
        assertSame(out["others"], parts.others.map { it.id })
        assertSame(out["colors"], assignCourseColors(courses, NAMES).entries.sortedBy { it.key }.map { listOf(it.key, it.value.toLong()) })
    }

    @Test
    fun theScoreHasTheSameReasons() = vectors.checkEach("scores") { input, out ->
        val name = parseCourseName("KIMIA")
        val course = CourseRecord(1, "KIMIA", "K", 0, input["enddate"].long, name, input["inProgress"].bool, input["past"].bool, 0, emptyList(), null, null, null)
            .scored(input["hasUpcomingEvents"].bool, NOW)
        assertEquals(out["score"].int, course.activeScore)
        assertSame<List<ActiveReason>>(out["reasons"], course.activeReasons)
    }

    @Test
    fun aFreshListKeepsWhatTheUserChose() = vectors.checkEach("build") { input, out ->
        fun ids(name: String) = input[name].jsonArray.map { it.long }
        val built = buildCourses(input["all"].jsonArray.map(::enrolled), ids("inProgress").toSet(), ids("upcoming").toSet(), input["previous"].read(), NOW)
        assertSame(out["built"], built)
        assertSame(out["fresh"], newInProgressIds(built, ids("confirmed")))
    }

    private fun enrolled(it: JsonElement) = EnrolledCourse(it["id"].long, it["fullname"].text, it["shortname"].text, it["startdate"].long, it["enddate"].long)

    @Test
    fun editsChangeOneCourse() = vectors.checkEach("edits") { input, out ->
        val courses = input["list"].read<List<CourseRecord>>()
        val id = input["id"].long
        val changed = when {
            "alias" in input.jsonObject -> setAlias(courses, id, input["alias"].text)
            "color" in input.jsonObject -> setColor(courses, id, input["color"].intOrNull)
            else -> setActivePin(courses, id, input["pin"].takeIf { it !is JsonNull }?.jsonPrimitive?.booleanOrNull)
        }
        assertSame(out, changed)
    }
}
