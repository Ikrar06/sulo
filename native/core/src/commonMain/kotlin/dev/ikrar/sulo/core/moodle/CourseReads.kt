package dev.ikrar.sulo.core.moodle

import dev.ikrar.sulo.core.json.asArray
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.request.CallResult
import dev.ikrar.sulo.core.request.MoodleCalls
import dev.ikrar.sulo.core.tasks.AssignGrade
import dev.ikrar.sulo.core.tasks.GradeKind
import dev.ikrar.sulo.core.tasks.ReportItem
import dev.ikrar.sulo.core.tasks.gradeFromCell
import dev.ikrar.sulo.core.text.trimSpace
import kotlinx.serialization.json.JsonObject

// What the token's own functions answer about a course. As in Answers.kt: only what Sulo uses, and an answer of
// another shape is broken as a whole, never an empty course.

/** Something about one activity moved. [name] is Moodle's code for what; the contents themselves are not in it. */
internal data class CourseUpdate(val cmId: Long, val name: String, val at: Long?, val itemIds: List<Long>) {
    /** The same update seen in two answers has the same key. */
    val key: String get() = "$cmId:$name:${at ?: itemIds.sorted().joinToString(",")}"
}

internal fun parseUpdates(result: CallResult): Parsed<List<CourseUpdate>> = parse(MoodleCalls.UPDATES, result) {
    list("instances") {
        val cmId = id("id")
        list("updates") {
            CourseUpdate(cmId, text("name"), numberIfAny("timeupdated")?.toLong(), if (has("itemids")) ids("itemids") else emptyList())
        }
    }.flatten()
}

/** The same course as [parseCourseState] gives. Descriptions and files are in the answer and are not read. */
internal fun parseCourseContents(result: CallResult): Parsed<CourseState> {
    val where = MoodleCalls.CONTENTS
    result.errorcode?.let { return Parsed(null, where, errorcode = it) }
    val sections = result.data.asArray() ?: return Parsed(null, where, problems = listOf("(root): ${FieldReader.WRONG_TYPE}"))
    return parse(where, CallResult(JsonObject(mapOf("section" to sections)), null)) {
        val read = list("section") {
            val id = id("id")
            val title = text("name")
            val items = list("modules") { contentsItem(id, title.trimSpace().ifEmpty { null }) }
            CourseSection(id, integer("section"), title, items.map { it.id }, isShown("visible"), isCurrent = false) to items
        }
        CourseState(courseId = 0, read.map { it.first }, read.flatMap { it.second })
    }
}

private fun FieldReader.contentsItem(sectionId: Long, section: String?) = CourseItem(
    id = id("id"),
    name = text("name"),
    module = text("modname"),
    isVisible = isShown("visible"),
    isOpenToUser = if (has("uservisible")) boolean("uservisible") else true,
    sectionId = sectionId,
    url = textIfPresent("url"),
    section = section,
    isComplete = completion()?.integerIfAny("state") in COMPLETE,
    hasOwnTick = completion()?.let { it.has("isautomatic") && !it.flagIfAny("isautomatic") } == true,
)

/** Complete, and complete with a pass. */
private val COMPLETE = setOf(1L, 2L)

private fun FieldReader.completion(): FieldReader? = if (has("completiondata")) childOrNull("completiondata") else null

/** 1 or 0 here, where the course state says true or false. */
private fun FieldReader.isShown(name: String): Boolean = (numberIfAny(name) ?: 1.0) != 0.0

/**
 * The student's grades for the assignments of one course, by cmId. A grade the lecturer still hides is only "not
 * shown". Comments, attendance and the totals of the course are in the answer and are not read.
 */
internal fun parseGradeItems(result: CallResult, userId: Long): Parsed<Map<Long, ReportItem>> = parse(MoodleCalls.GRADE_ITEMS, result) {
    val own = list("usergrades") {
        // Never anyone else's, whatever SIKOLA sends.
        if (integer("userid") != userId) problem("userid", "custom")
        list("gradeitems") { gradeItem() }
    }
    if (own.size != 1) problem("usergrades", "custom")
    own.flatten().filterNotNull().toMap()
}

private const val MAX_NAME = 200

/** In a box, because a row that is not an assignment is no problem. */
private fun FieldReader.gradeItem(): Row {
    val isAssignment = plainTextOf("itemtype") == "mod" && plainTextOf("itemmodule") == "assign"
    // Outcomes and other extra rows of an assignment are not its grade.
    val isMain = isAssignment && has("cmid") && (integerIfAny("itemnumber") ?: 0L) == 0L
    if (!isMain) return Row(null)
    return Row(id("cmid") to ReportItem(textIfAny("itemname").orEmpty().take(MAX_NAME), ownGrade()))
}

private class Row(val item: Pair<Long, ReportItem>?)

private fun List<Row>.filterNotNull(): List<Pair<Long, ReportItem>> = mapNotNull { it.item }

internal fun FieldReader.ownGrade(): AssignGrade {
    val isHidden = flagIfAny("gradeishidden") || flagIfAny("gradehiddenbydate")
    if (isHidden) return AssignGrade(GradeKind.NOT_SHOWN)
    if (numberIfAny("graderaw") == null) return AssignGrade(GradeKind.NOT_GRADED)
    val grade = gradeFromCell(plainTextOf("gradeformatted").orEmpty())
    // There is a number, but SIKOLA shows none of it.
    if (grade.kind == GradeKind.NOT_GRADED) return AssignGrade(GradeKind.NOT_SHOWN)
    return if (grade.got != null && grade.max == null) grade.copy(max = numberIfAny("grademax")) else grade
}
