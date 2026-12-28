package dev.ikrar.sulo.core.moodle

import dev.ikrar.sulo.core.html.cellText
import dev.ikrar.sulo.core.html.messageText
import dev.ikrar.sulo.core.json.asArray
import dev.ikrar.sulo.core.model.ForumSetup
import dev.ikrar.sulo.core.request.CallResult
import dev.ikrar.sulo.core.request.MoodleCalls
import dev.ikrar.sulo.core.tasks.GradeKind
import kotlinx.serialization.json.JsonObject

// What Sulo reads only to tell news. No answer here is kept as it came: a grade's comment becomes "there is one",
// and nobody of a group is ever read by name or number.

/** One row of the grade book. [raw] is only set when the lecturer shows it. */
internal data class BookItem(val id: Long, val name: String, val module: String?, val cmId: Long?, val raw: Double?, val hasComment: Boolean)

internal data class Announcement(val id: Long, val subject: String, val author: String, val body: String)

private const val MAX_NAME = 200
private const val MAX_BODY = 4000

/** Outcomes and other extra rows start here. */
private const val FIRST_OUTCOME = 1000L

/** Its grade moves with every meeting, and attendance has news of its own. */
private const val ATTENDANCE = "attendance"

/** Every row that is somebody's grade for something; never the totals of a category or of the course. */
internal fun parseGradeBook(result: CallResult, userId: Long): Parsed<List<BookItem>> = parse(MoodleCalls.GRADE_ITEMS, result) {
    val own = list("usergrades") {
        // Never anyone else's, whatever SIKOLA sends.
        if (integer("userid") != userId) problem("userid", "custom")
        list("gradeitems") { BookRow(bookItem()) }
    }
    if (own.size != 1) problem("usergrades", "custom")
    own.flatten().mapNotNull { it.item }
}

private class BookRow(val item: BookItem?)

private fun FieldReader.bookItem(): BookItem? {
    val type = plainTextOf("itemtype")
    val module = plainTextOf("itemmodule").takeIf { type == "mod" }
    val isGrade = type == "manual" || type == "mod" && module != ATTENDANCE && (integerIfAny("itemnumber") ?: 0L) < FIRST_OUTCOME
    if (!isGrade) return null
    val kind = ownGrade().kind
    val isHidden = flagIfAny("gradeishidden") || flagIfAny("gradehiddenbydate")
    return BookItem(
        id = id("id"),
        name = textIfAny("itemname").orEmpty().take(MAX_NAME),
        module = module,
        cmId = if (type == "mod" && integerIfAny("cmid") != null) id("cmid") else null,
        raw = numberIfAny("graderaw").takeIf { kind == GradeKind.GRADED },
        hasComment = !isHidden && plainTextOf("feedback")?.let { cellText(it).isNotEmpty() } == true,
    )
}

/** How forums are set up. The introduction is in the answer and is not read. */
internal fun parseForums(result: CallResult): Parsed<List<ForumSetup>> = parseRows(MoodleCalls.FORUMS, result) {
    fun isOn(name: String) = (numberIfAny(name) ?: 0.0) != 0.0
    ForumSetup(
        forumId = id("id"),
        cmId = id("cmid"),
        courseId = id("course"),
        name = text("name"),
        type = text("type"),
        dueAt = integerIfAny("duedate")?.takeIf { it > 0 },
        isGraded = isOn("grade_forum") || isOn("assessed"),
        asksForPosts = isOn("completiondiscussions") || isOn("completionreplies") || isOn("completionposts"),
    )
}

/** Only ever for a forum where lecturers alone can begin. */
internal fun parseAnnouncements(result: CallResult): Parsed<List<Announcement>> = parse(MoodleCalls.ANNOUNCEMENTS, result) {
    list("discussions") {
        Announcement(id("discussion"), cellText(text("name")).take(MAX_NAME), textIfAny("userfullname").orEmpty(), messageText(text("message")).take(MAX_BODY))
    }
}

/** The assignments that are group work, by cmId. Their texts and files are in the answer and are not read. */
internal fun parseGroupWork(result: CallResult): Parsed<Set<Long>> = parse(MoodleCalls.ASSIGNMENTS, result) {
    val all = list("courses") { list("assignments") { id("cmid") to ((numberIfAny("teamsubmission") ?: 0.0) != 0.0) } }.flatten()
    all.filter { it.second }.map { it.first }.toSet()
}

/** An answer that is a list and not an object. */
private fun <T : Any> parseRows(where: String, result: CallResult, read: FieldReader.() -> T): Parsed<List<T>> {
    result.errorcode?.let { return Parsed(null, where, errorcode = it) }
    val rows = result.data.asArray() ?: return Parsed(null, where, problems = listOf("(root): ${FieldReader.WRONG_TYPE}"))
    return parse(where, CallResult(JsonObject(mapOf("row" to rows)), null)) { list("row", read) }
}
