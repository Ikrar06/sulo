package dev.ikrar.sulo.shared

/** One line of NEOSIA's transcript. */
public data class GradedCourse(
    val code: String,
    val name: String,
    val credits: Int,
    val letter: String?,
    /** NEOSIA's id of the semester. Null: of none. */
    val semester: String?,
    /** NEOSIA counts it in the IPK. */
    val counted: Boolean = true,
    val transfer: Boolean = false,
) {
    internal val key: String get() = "$code|${semester.orEmpty()}"
}

public data class Enrolment(val id: String, val name: String, val credits: Int)

public data class OfferedCourse(val name: String, val credits: Int)

/** Null: that one has not been read, so its row is left out. */
public data class MkpkFacts(
    /** 20, or 10 for the health programmes. */
    val load: Int = 20,
    val inTranscript: Int = 0,
    val thisSemester: Int? = null,
    /** Known to SIPAKAMASE, not yet to NEOSIA. */
    val notInNeosia: Double? = null,
    val notConverted: Double? = null,
    val offered: List<OfferedCourse> = emptyList(),
)

/** All that is known of someone's studies, already read elsewhere: the page never asks NEOSIA or SIPAKAMASE anything. */
public data class StudyRecord(
    val neosiaAt: Long? = null,
    val sipakamaseAt: Long? = null,
    /** NEOSIA's own IPK, in hundredths. */
    val gpa: Int? = null,
    val creditsDone: Int? = null,
    val creditsAll: Int = 144,
    val semester: Int? = null,
    val semestersLeft: Int? = null,
    val semestersMost: Int? = null,
    val transcript: List<GradedCourse> = emptyList(),
    val enrolled: List<Enrolment> = emptyList(),
    val adviser: String = "",
    /** Null: a curriculum without MKPK, or nothing read. */
    val mkpk: MkpkFacts? = null,
)

/** The student's own numbers count, also where NEOSIA has none. */
internal fun StudyRecord.aimedAt(goals: Pair<Int, Int?>?): StudyRecord {
    val (credits, load) = goals ?: return this
    return copy(creditsAll = credits, mkpk = load?.let { mkpk?.copy(load = it) })
}

internal fun StudyRecord.without(account: Account): StudyRecord = when (account) {
    Account.SIKOLA -> StudyRecord()
    Account.NEOSIA -> StudyRecord(sipakamaseAt = sipakamaseAt, mkpk = mkpk?.copy(inTranscript = 0, thisSemester = null, offered = emptyList()))
    Account.SIPAKAMASE -> copy(sipakamaseAt = null, mkpk = mkpk?.copy(notInNeosia = null, notConverted = null))
}

/** In order of study: by number when all of them are numbers. */
internal fun semestersOf(rows: List<GradedCourse>): List<String> {
    val ids = rows.mapNotNull { it.semester }.distinct()
    return if (ids.all { id -> id.toLongOrNull() != null }) ids.sortedBy { it.toLong() } else ids.sorted()
}

internal fun List<GradedCourse>.average(): Int? = averageOf(map { it.credits to it.letter })

/** C and below, as drawn. A list, never advice. */
internal fun List<GradedCourse>.improvable(): List<GradedCourse> =
    filter { it.counted && (weightOf(it.letter) ?: Int.MAX_VALUE) <= LETTERS.getValue("C") }.sortedBy { weightOf(it.letter) }
