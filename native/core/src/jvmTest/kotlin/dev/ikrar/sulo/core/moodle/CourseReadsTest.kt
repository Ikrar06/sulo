package dev.ikrar.sulo.core.moodle

import dev.ikrar.sulo.core.request.CallResult
import dev.ikrar.sulo.core.tasks.GradeKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

class CourseReadsTest {
    private fun answer(json: String) = CallResult(Json.parseToJsonElement(json), null)
    private fun item(rest: String) = """{"itemtype":"mod","itemmodule":"assign","itemnumber":0,"cmid":5,"itemname":"Tugas",$rest}"""
    private fun report(items: String, user: Int = 7) = parseGradeItems(answer("""{"usergrades":[{"userid":$user,"gradeitems":[$items]}]}"""), 7)

    /** Broken is never empty: an empty course would read as "everything was removed". */
    @Test
    fun anotherShapeIsBroken() {
        for (wrong in listOf("{}", "null", "[{}]", """[{"id":1,"name":"a","section":0,"modules":[{"id":2}]}]""")) {
            val parsed = parseCourseContents(answer(wrong))
            assertNull(parsed.data, wrong)
            assertTrue(parsed.problems.isNotEmpty(), wrong)
        }
        assertNull(parseUpdates(answer("""{"warnings":[]}""")).data)
        assertNull(parseGradeItems(answer("""{"usergrades":[]}"""), 7).data)
        assertEquals(emptyList(), parseCourseContents(answer("[]")).data!!.items)
    }

    @Test
    fun aHiddenActivityIsKnownAsHidden() {
        val module = """{"id":2,"name":"Kuis","modname":"quiz","visible":0,"uservisible":false}"""
        val item = parseCourseContents(answer("""[{"id":1,"name":" ","section":0,"modules":[$module]}]""")).data!!.items.single()
        assertEquals(listOf(false, false, null, null), listOf(item.isVisible, item.isOpenToUser, item.section, item.url))
    }

    @Test
    fun someoneElsesGradesAreNeverTaken() {
        assertNull(report(item(""""graderaw":80,"gradeformatted":"80,00""""), user = 8).data)
    }

    @Test
    fun readsWhatALecturerShows() {
        val kinds = listOf(
            """"graderaw":80,"gradeformatted":"80,00","grademax":100""" to GradeKind.GRADED,
            """"graderaw":2,"gradeformatted":"Baik"""" to GradeKind.GRADED,
            """"graderaw":0,"gradeformatted":"0,00"""" to GradeKind.GRADED,
            """"graderaw":null,"gradeformatted":"-"""" to GradeKind.NOT_GRADED,
            """"graderaw":80,"gradeformatted":"80,00","gradeishidden":true""" to GradeKind.NOT_SHOWN,
            """"graderaw":80,"gradeformatted":"80,00","gradehiddenbydate":true""" to GradeKind.NOT_SHOWN,
            """"graderaw":80,"gradeformatted":"-"""" to GradeKind.NOT_SHOWN,
        )
        for ((fields, kind) in kinds) assertEquals(kind, report(item(fields)).data!!.getValue(5).grade.kind, fields)
    }

    @Test
    fun onlyAssignmentsAreKept() {
        val others = """{"itemtype":"course","graderaw":70},{"itemtype":"mod","itemmodule":"attendance","cmid":6,"graderaw":81},{"itemtype":"mod","itemmodule":"assign","itemnumber":1000,"cmid":5,"graderaw":1}"""
        assertEquals(setOf(5L), report(others + "," + item(""""graderaw":80,"gradeformatted":"80,00"""")).data!!.keys)
    }
}
