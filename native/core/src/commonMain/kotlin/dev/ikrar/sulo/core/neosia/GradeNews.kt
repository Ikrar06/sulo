package dev.ikrar.sulo.core.neosia

import dev.ikrar.sulo.core.courses.courseAlias
import dev.ikrar.sulo.core.courses.toDisplayCase
import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.CourseRecord
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

private class Graded(val key: String, val code: String?, val name: String, val hasLetter: Boolean)

private fun gradedRows(transcript: JsonObject?): List<Graded> = transcript.rows("transkrip").mapNotNull { row ->
    val code = row.words("kode_mata_kuliah")
    val name = row.words("nama_mata_kuliah") ?: code ?: return@mapNotNull null
    Graded("${code ?: name}|${row.words("id_semester").orEmpty()}", code, name, row.words("nilai_huruf") != null)
}

/**
 * Rows of the transcript that gained a letter, as news that names the course only. A letter that changed is not told:
 * that would hint at the grade.
 */
internal fun gradeNews(capture: StoredCapture, courses: List<CourseRecord>, links: Map<String, Long?>): List<Change> {
    if (capture.endpoint != NeosiaEndpoint.TRANSCRIPT || capture.isFirst || !capture.isChanged) return emptyList()
    // Without the rows from before, every grade there is would look new.
    val previous = capture.previous?.fields?.takeIf { it["transkrip"] is JsonArray } ?: return emptyList()
    val before = gradedRows(previous).associate { it.key to it.hasLetter }
    return gradedRows(capture.next.fields).filter { it.hasLetter && before[it.key] != true }.map { row ->
        val course = linkedCourse(row.code, row.name, className = null, courses, links)
        Change(ChangeKind.NEOSIA_GRADE, courseId = course?.id, name = course?.let(::courseAlias) ?: toDisplayCase(row.name), key = row.key)
    }
}
