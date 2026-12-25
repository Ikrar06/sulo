package dev.ikrar.sulo.core.tasks

import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.ChangeLogEntry
import dev.ikrar.sulo.core.net.Address
import dev.ikrar.sulo.core.net.isPlainNumber
import dev.ikrar.sulo.core.request.ASSIGN_PAGE
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
public enum class GradeKind {
    @SerialName("graded") GRADED,
    @SerialName("not_graded") NOT_GRADED,

    /** Graded, but hidden from the student or not released yet. */
    @SerialName("not_shown") NOT_SHOWN,

    /** A page Sulo does not recognize: open SIKOLA instead. */
    @SerialName("unknown") UNKNOWN,
}

/** A grade as SIKOLA's page shows it. The numbers are only set when [text] is one. */
@Serializable
public data class AssignGrade(
    val kind: GradeKind,
    val text: String? = null,
    val got: Double? = null,
    val max: Double? = null,
    val letter: String? = null,
)

@Serializable
public data class TaskGradeEntry(
    /** When a page last gave this grade; null while every request so far failed. */
    val fetchedAt: Long? = null,
    val requestAt: Long,
    val grade: AssignGrade? = null,
)

/** The assignments known to be graded, by cmId, without a request: a grade was read, or SIKOLA sent word of one. */
internal fun gradedCmIds(changes: List<ChangeLogEntry>, answers: Map<String, TaskGradeEntry>): Set<Long> {
    val read = answers.filterValues { it.grade?.kind == GradeKind.GRADED }.keys.mapNotNull(String::toLongOrNull)
    val told = changes.filter { it.change.kind == ChangeKind.GRADE_FEEDBACK }
        .mapNotNull { entry -> entry.change.notification?.contexturl?.let(::assignmentId) }
    return (read + told).toSet()
}

private fun assignmentId(url: String): Long? {
    val address = Address.parse(url)?.takeIf { it.path == ASSIGN_PAGE } ?: return null
    return address.parameter("id")?.takeIf { isPlainNumber(it, 10) }?.toLong()
}
