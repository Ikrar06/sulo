package dev.ikrar.sulo.core.courses

import dev.ikrar.sulo.core.model.CourseRecord
import dev.ikrar.sulo.core.text.collapseSpace

public const val ALIAS_MAX: Int = 60

/** Twelve colors were too close to tell apart at the size of a dot, so eight repeat. */
public const val COURSE_COLOR_COUNT: Int = 8

private fun List<CourseRecord>.changed(id: Long, change: (CourseRecord) -> CourseRecord): List<CourseRecord> =
    map { if (it.id == id) change(it) else it }

/** Blank text brings SIKOLA's name back. */
public fun setAlias(courses: List<CourseRecord>, id: Long, alias: String): List<CourseRecord> {
    val clean = alias.collapseSpace().take(ALIAS_MAX)
    return courses.changed(id) { it.copy(alias = clean.ifEmpty { null }) }
}

/** 1 to [COURSE_COLOR_COUNT]; null is automatic. Any other number changes nothing. */
public fun setColor(courses: List<CourseRecord>, id: Long, color: Int?): List<CourseRecord> {
    if (color != null && color !in 1..COURSE_COLOR_COUNT) return courses
    return courses.changed(id) { it.copy(color = color?.let { number -> "course-$number" }) }
}

/** Follow or not; null goes back to the score. */
public fun setActivePin(courses: List<CourseRecord>, id: Long, active: Boolean?): List<CourseRecord> =
    courses.changed(id) { it.copy(activePin = active) }

private fun chosenColor(course: CourseRecord): Int? =
    course.color?.removePrefix("course-")?.takeIf { it.length == 1 && course.color.startsWith("course-") }?.toIntOrNull()?.takeIf { it in 1..COURSE_COLOR_COUNT }

/**
 * A color for every course. In the order of their names they take turns, so two courses with the same color are
 * eight places apart. [names] orders names the way the reader's language does, which only the platform knows.
 */
public fun assignCourseColors(courses: List<CourseRecord>, names: Comparator<String>): Map<Long, Int> {
    val sorted = courses.sortedWith { a, b -> names.compare(courseAlias(a), courseAlias(b)).let { if (it != 0) it else a.id.compareTo(b.id) } }
    return sorted.withIndex().associate { (index, course) -> course.id to (chosenColor(course) ?: (index % COURSE_COLOR_COUNT + 1)) }
}

public data class CourseParts(val followed: List<CourseRecord>, val others: List<CourseRecord>)

/** Followed and not followed, each by the name shown. */
public fun partitionCourses(courses: List<CourseRecord>, names: Comparator<String>): CourseParts {
    val (followed, others) = courses.sortedWith { a, b -> names.compare(courseAlias(a), courseAlias(b)) }.partition(::isCourseActive)
    return CourseParts(followed, others)
}
