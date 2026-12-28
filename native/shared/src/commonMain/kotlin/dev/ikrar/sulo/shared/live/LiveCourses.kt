package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.courses.isCourseActive
import dev.ikrar.sulo.core.courses.setActivePin
import dev.ikrar.sulo.core.courses.setAlias
import dev.ikrar.sulo.core.courses.setColor
import dev.ikrar.sulo.core.courses.sikolaName
import dev.ikrar.sulo.core.model.CourseRecord
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.storage.UserEdits
import dev.ikrar.sulo.shared.Course
import dev.ikrar.sulo.shared.CourseColor

/** As the screens draw them. Materials, attendance and grades are read when a course opens. */
internal fun coursesOf(kept: List<CourseRecord>): List<Course> = kept.map { record ->
    Course(
        id = record.id.toString(),
        name = sikolaName(record),
        code = record.parsed.code.orEmpty(),
        nickname = record.alias.orEmpty(),
        color = record.color?.let { chosen -> CourseColor.entries.firstOrNull { chosen == "course-${it.ordinal + 1}" } },
        followed = isCourseActive(record),
        link = "${Limits.SIKOLA_ORIGIN}/course/view.php?id=${record.id}",
    )
}

/** Writes down what the student chose for a course, and only that. */
internal class CourseKeeper(private val edits: UserEdits) {
    suspend fun keep(before: Course, after: Course) {
        val id = after.id.toLongOrNull() ?: return
        val changes = listOfNotNull<(List<CourseRecord>) -> List<CourseRecord>>(
            { all: List<CourseRecord> -> setAlias(all, id, after.nickname) }.takeIf { before.nickname != after.nickname },
            { all: List<CourseRecord> -> setColor(all, id, after.color?.let { it.ordinal + 1 }) }.takeIf { before.color != after.color },
            { all: List<CourseRecord> -> setActivePin(all, id, after.followed) }.takeIf { before.followed != after.followed },
        )
        if (changes.isNotEmpty()) edits.courses { changes.fold(it) { all, change -> change(all) } }
    }
}
