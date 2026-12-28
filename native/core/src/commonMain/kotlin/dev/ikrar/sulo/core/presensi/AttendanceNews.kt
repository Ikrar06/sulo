package dev.ikrar.sulo.core.presensi

import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind

/**
 * Courses where meetings were added and none of them brought a point. A course that was not in the last recap is only
 * noted. Leave may bring no points either, so this never says "absent".
 */
internal fun noPoints(before: List<RecapRow>, after: List<RecapRow>): List<Change> {
    val old = before.associateBy { it.courseId }
    return after.filter { row -> old[row.courseId]?.let { hasEmptyMeeting(it, row) } == true }
        .map { Change(ChangeKind.NO_POINTS, courseId = it.courseId, taken = it.taken) }
}

private fun hasEmptyMeeting(old: RecapRow, row: RecapRow): Boolean {
    val points = row.points ?: return false
    // Before the first meeting there are no points yet; a course that gives none says nothing.
    val had = old.points?.got ?: if (old.taken == 0) 0.0 else return false
    return row.taken > old.taken && points.max > 0 && points.got <= had
}
