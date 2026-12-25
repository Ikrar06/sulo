package dev.ikrar.sulo.core.mkpk

import dev.ikrar.sulo.core.json.asNumber
import dev.ikrar.sulo.core.neosia.NeosiaData
import dev.ikrar.sulo.core.neosia.NeosiaEndpoint
import dev.ikrar.sulo.core.neosia.child
import dev.ikrar.sulo.core.neosia.flag
import dev.ikrar.sulo.core.neosia.rows
import dev.ikrar.sulo.core.neosia.words
import dev.ikrar.sulo.core.net.roundHalfUp
import kotlinx.serialization.json.JsonObject

public data class MkpkProgress(
    /** The student's curriculum has MKPK; without it there is no card. */
    val applies: Boolean,
    val passed: List<MkpkCourse>,
    /** In this semester's KRS and not passed yet. */
    val enrolled: List<MkpkCourse>,
    /** On offer this semester, neither passed nor in the KRS. */
    val offered: List<MkpkCourse>,
    /** When each was last seen; null for never. */
    val transcriptAt: Long?,
    val krsAt: Long?,
) {
    val passedCredits: Double get() = passed.sumOf { it.credits }
    val enrolledCredits: Double get() = enrolled.sumOf { it.credits }
}

/** 0.58 + 0.92 is 1.5 and nothing else. */
internal fun sumOfCredits(credits: List<Double>): Double = roundHalfUp(credits.sum() * 100) / 100.0

private fun courseOf(line: JsonObject): MkpkCourse? {
    val subject = line.child("mata_kuliah")
    val course = mkpkCourse(subject.words("kode"), subject.words("nama_resmi") ?: subject.words("nama_singkat")) ?: return null
    return course.copy(credits = line["sks"].asNumber()?.takeIf { it > 0 } ?: course.credits)
}

private fun isRunning(line: JsonObject): Boolean = line.flag("is_batal") != true

/** From what NEOSIA already told; [names] is the platform's order of names. */
public fun mkpkProgress(data: NeosiaData, transcript: MkpkTranscript?, names: Comparator<String>): MkpkProgress {
    val order = compareBy(names, MkpkCourse::name).thenBy { it.credits }.thenBy { it.code }
    val passed = transcript?.passed.orEmpty()
    val passedCodes = passed.map { it.code }.toSet()
    val krs = data[NeosiaEndpoint.KRS].child("kartu_rencana_studi").rows("kelas_kuliahs").filter(::isRunning)
    val enrolled = krs.mapNotNull(::courseOf).filter { it.code !in passedCodes }.associateBy { it.code }
    val semesters = data[NeosiaEndpoint.OFFERED_CLASSES].child("semesters")
    val offered = semesters?.keys.orEmpty().flatMap { semesters.rows(it) }.filter(::isRunning).mapNotNull(::courseOf)
        .filter { it.code !in passedCodes && it.code !in enrolled }.distinctBy { it.code }
    val isK23 = transcript?.k23 == true || krs.any { hasMkpkCurriculum(it.child("mata_kuliah").words("kode")) }
    return MkpkProgress(
        applies = isK23 || passed.isNotEmpty() || enrolled.isNotEmpty(),
        passed = passed.sortedWith(order),
        enrolled = enrolled.values.sortedWith(order),
        offered = offered.sortedWith(order),
        transcriptAt = transcript?.at,
        krsAt = data.snapshots[NeosiaEndpoint.KRS]?.seenAt,
    )
}
