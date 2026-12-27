package dev.ikrar.sulo.core.grades

import dev.ikrar.sulo.core.neosia.NeosiaData
import dev.ikrar.sulo.core.neosia.NeosiaEndpoint
import dev.ikrar.sulo.core.neosia.amount
import dev.ikrar.sulo.core.neosia.flag
import dev.ikrar.sulo.core.neosia.rows
import dev.ikrar.sulo.core.neosia.words
import dev.ikrar.sulo.core.text.isSpace

/** One course of the transcript. */
public data class TranscriptRow(
    val key: String,
    val code: String?,
    val name: String,
    val credits: Double,
    val letter: String?,
    /** The id NEOSIA gives the semester. */
    val semester: String?,
    /** Whether NEOSIA counts it in the GPA; an earlier attempt is not. */
    val isCounted: Boolean,
    val isTransfer: Boolean,
    val isManual: Boolean,
)

/** Needs data that was read with grades. */
public fun transcriptOf(data: NeosiaData): List<TranscriptRow> = data[NeosiaEndpoint.TRANSCRIPT].rows("transkrip").mapIndexed { index, row ->
    val code = row.words("kode_mata_kuliah")
    val semester = row.words("id_semester")
    TranscriptRow(
        key = "${code ?: "row$index"}|${semester.orEmpty()}",
        code = code,
        name = row.words("nama_mata_kuliah") ?: code ?: "-",
        credits = maxOf(0.0, row.amount("sks") ?: 0.0),
        letter = row.words("nilai_huruf")?.filterNot(::isSpace)?.uppercase(),
        semester = semester,
        isCounted = row.flag("is_used") ?: true,
        isTransfer = row.flag("is_alih_kredit") ?: false,
        isManual = row.flag("is_manual") ?: false,
    )
}

private fun gpaOf(rows: List<TranscriptRow>): Double? {
    val weighed = rows.mapNotNull { row -> gradeWeight(row.letter)?.takeIf { row.credits > 0 }?.let { it to row.credits } }
    return if (weighed.isEmpty()) null else round2(weighed.sumOf { it.first * it.second } / weighed.sumOf { it.second })
}

/** Sulo's own count, an estimate; the official GPA is the one NEOSIA gives. */
public fun estimatedGpa(rows: List<TranscriptRow>): Double? = gpaOf(rows.filter { it.isCounted })

/** The estimate with some letters changed, by [TranscriptRow.key]. Nothing is stored. */
public fun simulatedGpa(rows: List<TranscriptRow>, letters: Map<String, String>): Double? =
    estimatedGpa(rows.map { row -> letters[row.key]?.let { row.copy(letter = it) } ?: row })

/** Counted credits with a letter above E. */
public fun passedCredits(rows: List<TranscriptRow>): Double = rows.filter { it.isCounted && (gradeWeight(it.letter) ?: 0.0) > 0 }.sumOf { it.credits }

/** Counted rows with a D or E, and C when asked. A plain list, never advice. */
public fun improvable(rows: List<TranscriptRow>, withC: Boolean = false): List<TranscriptRow> {
    val letters = if (withC) setOf("C", "D", "E") else setOf("D", "E")
    return rows.filter { it.isCounted && it.letter in letters }
}

/** The rows of one semester; [semester] is null for rows without one. */
public data class SemesterGrades(val semester: String?, val rows: List<TranscriptRow>, /** Every letter counts here. */ val gpa: Double?, val credits: Double)

/** In the order they were studied: as numbers when all of them are. */
private fun studyOrder(ids: List<String>): List<String> {
    val isNumeric = ids.all { id -> id.all { it in '0'..'9' } }
    return if (isNumeric) ids.distinct().sortedBy { it.toDouble() } else ids.distinct().sorted()
}

/** Newest first; rows without a semester come last. */
public fun semestersOf(rows: List<TranscriptRow>): List<SemesterGrades> {
    val order: List<String?> = studyOrder(rows.mapNotNull { it.semester }).reversed()
    val unplaced = if (rows.any { it.semester == null }) listOf(null) else emptyList()
    return (order + unplaced).map { semester ->
        val own = rows.filter { it.semester == semester }
        SemesterGrades(semester, own, gpaOf(own), own.sumOf { it.credits })
    }
}

/** NEOSIA's name for a semester, or its place in the student's own order, from 1, when there is no name. */
public data class SemesterName(/** "Ganjil" or "Genap", as NEOSIA writes it. */ val term: String?, val year: String?, val number: Int)

public fun semesterNames(data: NeosiaData): Map<String, SemesterName> {
    val known = data[NeosiaEndpoint.SEMESTERS].rows("semesters")
    return studyOrder(transcriptOf(data).mapNotNull { it.semester }).withIndex().associate { (index, id) ->
        val found = known.firstOrNull { it.words("id") == id } ?: known.firstOrNull { it.words("kode") == id }
        id to SemesterName(found.words("jenis"), found.words("tahun_ajaran"), index + 1)
    }
}
