package dev.ikrar.sulo.core.tasks

import dev.ikrar.sulo.core.html.Block
import dev.ikrar.sulo.core.html.blocks
import dev.ikrar.sulo.core.html.cellText
import dev.ikrar.sulo.core.html.classOf
import dev.ikrar.sulo.core.html.hasClassWord
import dev.ikrar.sulo.core.html.hasWord
import dev.ikrar.sulo.core.html.indexOfTag
import dev.ikrar.sulo.core.html.numberAfter
import dev.ikrar.sulo.core.request.ASSIGN_PAGE
import dev.ikrar.sulo.core.request.COURSE_REPORT_PAGE

// Only the grade and the assignment's name and link are read. Never comments, files, graders, weights or other rows.

private const val MAX_GRADE_TEXT = 60
private const val MAX_NAME = 200

/** The label of the grade row in the languages Sulo knows. In any other the answer is "unknown". */
private val GRADE_LABELS = setOf("grade", "nilai")

internal fun assignViewPath(cmId: Long): String = "$ASSIGN_PAGE?id=$cmId"
internal fun courseReportPath(courseId: Long): String = "$COURSE_REPORT_PAGE?id=$courseId"

private val UNKNOWN_GRADE = AssignGrade(GradeKind.UNKNOWN)

/** Empty and "-" are not graded, a number keeps its parts, and a text too long for a grade is unknown. */
internal fun gradeFromCell(html: String): AssignGrade {
    val value = cellText(html)
    if (value.isEmpty() || value == "-" || value == "–") return AssignGrade(GradeKind.NOT_GRADED)
    if (value.length > MAX_GRADE_TEXT) return UNKNOWN_GRADE
    val parts = POINTS.matchEntire(value) ?: return AssignGrade(GradeKind.GRADED, value)
    val (got, max, letter) = parts.destructured
    return AssignGrade(GradeKind.GRADED, value, decimal(got), max.ifEmpty { null }?.let(::decimal), letter.ifEmpty { null })
}

/** "85.00 / 100.00", "90,00 (A)", "85.00 / 100.00 (B+)". Both marks in one number would be a guess, and never match. */
private val POINTS = Regex("([0-9]+(?:[.,][0-9]+)?)(?: ?/ ?([0-9]+(?:[.,][0-9]+)?))?(?: ?\\(([A-Za-z]{1,2}[+-]?)\\))?")

private fun decimal(text: String): Double = text.replace(',', '.').toDouble()

internal class ReportItem(val name: String, val grade: AssignGrade)

/** Every assignment in the student's own grade report of a course, by cmId; null for a page without that table. */
internal fun parseCourseReport(html: String): Map<Long, ReportItem>? {
    val start = indexOfTag(html, "table", "user-grade")
    if (start < 0) return null
    val table = html.substring(start).substringBefore("</table>")
    if (!hasWord(table, "column-grade")) return null
    return blocks(table, "tr").mapNotNull { row -> reportItem(row.inner) }.toMap()
}

private fun reportItem(row: String): Pair<Long, ReportItem>? {
    val name = cell(row, "column-itemname")?.replace("&amp;", "&") ?: return null
    val (link, cmId) = blocks(name, "a").firstNotNullOfOrNull { link -> assignId(link)?.let { link to it } } ?: return null
    val grade = cell(row, "column-grade")?.let(::gradeFromCell) ?: UNKNOWN_GRADE
    return cmId to ReportItem(cellText(link.inner).take(MAX_NAME), grade)
}

/** The first header or data cell with this class. */
private fun cell(row: String, column: String): String? {
    var rest = row
    while (true) {
        val start = listOf(indexOfTag(rest, "td", column), indexOfTag(rest, "th", column)).filter { it >= 0 }.minOrNull() ?: return null
        rest = rest.substring(start)
        blocks(rest, "td", "th").firstOrNull()?.takeIf { hasClassWord(it.attributes, column) }?.let { return it.inner }
        rest = rest.substring(1)
    }
}

private fun assignId(link: Block): Long? {
    val href = link.attributes.substringAfter("href=\"", "").substringBefore('"')
    return numberAfter(href, "/mod/assign/view.php?id=", maxDigits = 10)
}

/** The assignment's own page, for a course whose report Sulo cannot read. */
internal fun parseAssignGrade(html: String): AssignGrade {
    val isGraded = gradingStatus(html)
    val rows = feedbackRows(html)
    if (rows.isEmpty()) return when (isGraded) {
        null -> UNKNOWN_GRADE
        true -> AssignGrade(GradeKind.NOT_SHOWN)
        false -> AssignGrade(GradeKind.NOT_GRADED)
    }
    val grade = rows.firstOrNull { it.first.removeSuffix(":").trim().lowercase() in GRADE_LABELS }?.second
        // A comment on an ungraded task. Otherwise the box may be in another language: never guess which row it is.
        ?: return if (isGraded == false) AssignGrade(GradeKind.NOT_GRADED) else UNKNOWN_GRADE
    if (hasImage(grade)) return UNKNOWN_GRADE
    // Here an empty cell means graded, but not shown to the student.
    return gradeFromCell(grade).let { if (it.kind == GradeKind.NOT_GRADED) AssignGrade(GradeKind.NOT_SHOWN) else it }
}

/** By the class of the status cell, which is the same in every language; null without one. */
private fun gradingStatus(html: String): Boolean? {
    val graded = indexOfTag(html, "td", "submissiongraded")
    val notGraded = indexOfTag(html, "td", "submissionnotgraded")
    return if (graded < 0 && notGraded < 0) null else notGraded < 0 || graded in 0 until notGraded
}

/** The feedback box as label and value; empty when the page has none. */
private fun feedbackRows(html: String): List<Pair<String, String>> {
    val start = generateSequence(html.indexOf("class=\"")) { html.indexOf("class=\"", it + 1) }.takeWhile { it >= 0 }
        .firstOrNull { classOf(html.substring(it, minOf(html.length, it + MAX_CLASS)))?.let { words -> hasWord(words, "feedbacktable") } == true } ?: return emptyList()
    val end = html.indexOf("</table>", start)
    if (end < 0) return emptyList()
    return blocks(html.substring(start, end), "tr").mapNotNull { row ->
        val cells = blocks(row.inner, "th", "td")
        if (cells.size < 2) null else cellText(cells[0].inner) to cells[1].inner
    }
}

private const val MAX_CLASS = 2000

private fun hasImage(cell: String): Boolean = Regex("<img(?![A-Za-z0-9_])", RegexOption.IGNORE_CASE).containsMatchIn(cell)
