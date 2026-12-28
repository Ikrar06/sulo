package dev.ikrar.sulo.core.neosia

import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.CourseRecord
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.radar.logNews
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import kotlinx.serialization.json.JsonObject

/** What goes away when NEOSIA is disconnected. */
internal val NEOSIA_NEWS = setOf(ChangeKind.NEOSIA_GRADE, ChangeKind.SCHEDULE_CHANGED, ChangeKind.KRS_APPROVED)

private fun krsOf(snapshot: NeosiaSnapshot?): JsonObject? = snapshot?.fields.child("kartu_rencana_studi")

private fun semesterOf(krs: JsonObject?): String? {
    val semester = krs.child("prodi_semester").child("semester")
    val year = semester.words("tahun_ajaran")
    val kind = semester.words("jenis")
    return semester.words("kode") ?: if (year != null && kind != null) "$year $kind" else null
}

private class ClassTimes(val meeting: ClassMeeting, val times: String)

/** By course and class, so a student who took another class hears nothing. */
private fun timesOf(snapshot: NeosiaSnapshot): Map<String, ClassTimes> =
    classMeetings(NeosiaData(mapOf(NeosiaEndpoint.KRS to snapshot))).groupBy { "${it.linkKey}|${it.className.orEmpty()}" }
        .mapValues { (_, meetings) -> ClassTimes(meetings.first(), meetings.joinToString { "${it.weekday} ${it.start}-${it.end} ${it.room.orEmpty()}" }) }

/** Classes that got another day, other hours or another room within one semester, and the word that the KRS is approved. */
internal fun krsNews(capture: StoredCapture, courses: List<CourseRecord>, links: Map<String, Long?>): List<Change> {
    if (capture.endpoint != NeosiaEndpoint.KRS || capture.isFirst || !capture.isChanged) return emptyList()
    val before = capture.previous ?: return emptyList()
    val semester = semesterOf(krsOf(capture.next))?.takeIf { it == semesterOf(krsOf(before)) } ?: return emptyList()
    val old = timesOf(before)
    val moved = timesOf(capture.next).filter { (key, now) -> old[key].let { it != null && it.times != now.times } }.map { (key, now) ->
        val course = linkedCourse(now.meeting.code, now.meeting.name, now.meeting.className, courses, links)
        Change(ChangeKind.SCHEDULE_CHANGED, courseId = course?.id, name = displayNameOf(now.meeting, course), key = "$semester:$key:${now.times}")
    }
    val isApproved = krsOf(before).flag("is_approved") == false && krsOf(capture.next).flag("is_approved") == true
    return moved + listOfNotNull(Change(ChangeKind.KRS_APPROVED, key = semester).takeIf { isApproved })
}

/** Adds what these answers brought to "Kabar terbaru": final grades, moved classes, the KRS. How many there were. */
public suspend fun recordNeosiaNews(store: KeyValueStore, turn: StoreTurn, captures: List<StoredCapture>, now: Long): Int =
    turn.run { logNeosiaNews(store, captures, now) }

/** Answer by answer, so the news of the latest one is on top. Call it inside the store's turn. */
internal suspend fun logNeosiaNews(store: KeyValueStore, captures: List<StoredCapture>, now: Long): Int {
    val userId = currentUser(store) ?: return 0
    val courses = readUser(store, userId, UserKeys.courses)
    val links = readCourseLinks(store)
    var count = 0
    for (capture in captures) {
        val news = gradeNews(capture, courses, links) + krsNews(capture, courses, links)
        if (news.isNotEmpty()) count += logNews(store, news, now)
    }
    return count
}
