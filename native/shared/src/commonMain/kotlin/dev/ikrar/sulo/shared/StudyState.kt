package dev.ikrar.sulo.shared

public enum class StudyShow { LOADING, NONE_YET, READY }

/** One point of the line: the IPK after that semester, on NEOSIA's scale. */
public data class GradePoint(val value: Int, val label: String)

public data class SemesterPick(
    val id: String,
    /** "Smt 4", "Semester 4" and "4", for the width there is. */
    val short: String,
    val name: String,
    val number: String,
    /** The IPS. Empty while covered. */
    val average: String,
    val credits: String,
    val chosen: Boolean,
    /** Null where nothing counts yet, and for all of them while covered. */
    val point: GradePoint?,
    val spoken: String,
)

public data class CourseGrade(
    val id: String,
    val name: String,
    val credits: String,
    /** Empty while covered. */
    val letter: String,
    /** "Tidak dihitung" or "Alih kredit" */
    val note: String,
    val counted: Boolean,
    val spoken: String,
)

/** [line]: "IPS 3,70 dari 22 SKS". [count]: "8 mata kuliah". */
public data class SemesterGrades(val title: String, val line: String, val count: String, val rows: List<CourseGrade>)

public data class StudyLine(val label: String, val value: String)

public data class MkpkPart(
    val load: String,
    val done: String,
    val share: Float,
    val lines: List<StudyLine>,
    /** "26 mata kuliah"; empty when the list has not been read. */
    val offered: String,
    val offers: List<StudyLine>,
)

public data class SimulatedCourse(val id: String, val name: String, val credits: String, val letter: String?, val repeats: Boolean)

public data class SimulationState(
    val courses: List<SimulatedCourse> = emptyList(),
    val credits: String = "",
    /** Empty while covered. */
    val average: String = "",
    val change: String = "",
    /** Taken once and with C or below: can be added to see what a second time would do. */
    val repeats: List<SimulatedCourse> = emptyList(),
    val changed: Boolean = false,
    val note: String = "",
)

public data class StudyState(
    val shows: StudyShow = StudyShow.LOADING,
    val covered: Boolean = true,
    /** "4 semester, data 14 November" */
    val count: String = "",
    val dated: String = "",
    val average: String = "",
    val spokenAverage: String = "",
    val credits: String = "",
    val creditShare: Float = 0f,
    /** Empty when NEOSIA has not said. */
    val left: String = "",
    val leftMore: String = "",
    val semesters: List<SemesterPick> = emptyList(),
    val axis: GradeAxis = axisOf(emptyList()),
    /** Said only when Sulo's sum and NEOSIA's differ. */
    val chartNote: String = "",
    val open: SemesterGrades? = null,
    /** Lines that belong to no semester. */
    val loose: SemesterGrades? = null,
    val mkpk: MkpkPart? = null,
    val adviser: String = "",
    val source: String = "",
    val improvable: List<CourseGrade> = emptyList(),
    val improvableCount: String = "",
    val simulation: SimulationState = SimulationState(),
) {
    /** From five semesters on there is only room for their numbers. */
    val narrow: Boolean get() = semesters.size > MOST_CARDS

    private companion object {
        const val MOST_CARDS = 4
    }
}
