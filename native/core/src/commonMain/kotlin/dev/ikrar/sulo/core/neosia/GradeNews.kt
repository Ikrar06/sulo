package dev.ikrar.sulo.core.neosia

import dev.ikrar.sulo.core.courses.courseAlias
import dev.ikrar.sulo.core.courses.toDisplayCase
import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.CourseRecord
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.radar.appendChanges
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.storage.writeUserIfCurrent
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
    val before = gradedRows(capture.previous?.fields).associate { it.key to it.hasLetter }
    return gradedRows(capture.next.fields).filter { it.hasLetter && before[it.key] != true }.map { row ->
        val course = linkedCourse(row.code, row.name, className = null, courses, links)
        Change(ChangeKind.NEOSIA_GRADE, courseId = course?.id, name = course?.let(::courseAlias) ?: toDisplayCase(row.name), key = row.key)
    }
}

/** Adds the new grades of these captures to "Kabar terbaru". How many there were. */
public suspend fun recordNewGrades(store: KeyValueStore, turn: StoreTurn, captures: List<StoredCapture>, now: Long): Int = turn.run {
    val userId = currentUser(store) ?: return@run 0
    val courses = readUser(store, userId, UserKeys.courses)
    val links = readCourseLinks(store)
    val news = captures.map { gradeNews(it, courses, links) }.filter { it.isNotEmpty() }
    if (news.isNotEmpty()) {
        val log = news.fold(readUser(store, userId, UserKeys.changes)) { log, changes -> appendChanges(log, changes, now) }
        writeUserIfCurrent(store, userId, UserKeys.changes, log)
    }
    news.sumOf { it.size }
}
