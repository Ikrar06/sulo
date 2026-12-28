package dev.ikrar.sulo.shared

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

/** One cover over every IPK and grade in Sulo. Down again with every start of the app. */
public class GradeCover {
    private val mutable = MutableStateFlow(false)
    public val shown: StateFlow<Boolean> = mutable.asStateFlow()

    public fun toggle() {
        mutable.value = !mutable.value
    }

    internal fun set(shown: Boolean) {
        mutable.value = shown
    }
}

/**
 * "Studi dan nilai": what NEOSIA and SIPAKAMASE told the last time, and a simulation that is never kept.
 * Called from the main thread only.
 */
public class StudyStore(
    private val clock: SuloClock,
    private val zone: TimeZone,
    /** Null until it has been read from the phone. */
    initial: StudyRecord?,
    private val scope: CoroutineScope,
    private val cover: GradeCover = GradeCover(),
) {
    private var record: StudyRecord? = initial
    private var chosen: String? = null
    private var tries: List<Try> = initial.tries()
    private var added = 0
    private var goals: Pair<Int, Int?>? = null

    private val mutable = MutableStateFlow(build())
    public val state: StateFlow<StudyState> = mutable.asStateFlow()

    init {
        cover.shown.onEach { look() }.launchIn(scope)
    }

    /** For Swift, which needs something to draw before the first [observe] call comes back. */
    public fun current(): StudyState = state.value

    /** For Swift, which cannot collect a flow by itself. */
    public fun observe(onState: (StudyState) -> Unit): Subscription {
        val job = state.onEach { onState(it) }.launchIn(scope)
        return Subscription { job.cancel() }
    }

    public fun load(record: StudyRecord) {
        this.record = record
        tries = record.tries()
        look()
    }

    public fun look() {
        mutable.value = build()
    }

    internal fun follow(settings: Settings) {
        goals = settings.creditsAll to settings.mkpkLoad
        look()
    }

    /** Everything that came from there goes, a simulation built on it too. */
    internal fun forget(account: Account) {
        load(record?.without(account) ?: return)
    }

    public fun toggle() {
        cover.toggle()
        look()
    }

    public fun choose(semester: String) {
        chosen = semester
        look()
    }

    public fun grade(id: String, letter: String): Unit = change { list -> list.map { if (it.id == id) it.copy(letter = letter) else it } }

    public fun remove(id: String): Unit = change { list -> list.filter { it.id != id } }

    public fun add(name: String, credits: Int): Unit = change { it + Try("own${added++}", name.trim().ifEmpty { StudyTexts.NAMELESS }, credits, null, null) }

    /** Once more a course from the transcript: its old letter stops counting. */
    public fun repeat(id: String) {
        val old = record?.transcript?.firstOrNull { it.key == id } ?: return
        if (tries.none { it.replaces == id }) change { it + Try("again $id", old.name, old.credits, null, id) }
    }

    public fun reset(): Unit = change { record.tries() }

    private fun change(how: (List<Try>) -> List<Try>) {
        tries = how(tries)
        look()
    }

    /** [replaces]: the line of the transcript that this one would stand for. */
    private data class Try(val id: String, val name: String, val credits: Int, val letter: String?, val replaces: String?)

    private fun StudyRecord?.tries(): List<Try> = this?.enrolled.orEmpty().map { Try(it.id, it.name, it.credits, null, null) }

    private fun build(): StudyState {
        val shown = cover.shown.value
        val record = record?.aimedAt(goals) ?: return StudyState(covered = !shown)
        if (record.neosiaAt == null || record.transcript.isEmpty()) return StudyState(StudyShow.NONE_YET, covered = !shown)
        val order = semestersOf(record.transcript)
        val open = chosen?.takeIf { it in order } ?: order.lastOrNull()
        val picks = picksOf(record, order, open, shown)
        val counted = record.transcript.filter { it.counted }
        val official = record.gpa ?: counted.average()
        val done = record.creditsDone ?: counted.filter { (weightOf(it.letter) ?: 0) > 0 }.sumOf { it.credits }
        val date = dateLabel(localDate(record.neosiaAt, zone), localDate(clock.now(), zone))
        val improvable = record.transcript.improvable()
        return StudyState(
            shows = StudyShow.READY,
            covered = !shown,
            count = "${order.size} semester, data $date",
            dated = "Data $date",
            average = if (shown) official?.let(::gradeLabel) ?: "-" else "",
            spokenAverage = "IPK ${if (shown) official?.let(::gradeLabel) ?: "belum ada" else StudyTexts.HIDDEN}",
            credits = "$done dari ${record.creditsAll} SKS lulus",
            creditShare = (done.toFloat() / record.creditsAll.coerceAtLeast(1)).coerceIn(0f, 1f),
            left = record.semestersLeft?.let { "Sisa masa studi $it semester" }.orEmpty(),
            leftMore = if (record.semester != null && record.semestersMost != null) "Sekarang semester ${record.semester} dari maksimal ${record.semestersMost}" else "",
            semesters = picks,
            axis = axisOf(picks.mapNotNull { it.point?.value }),
            chartNote = if (shown && record.gpa != null && counted.average().let { it != null && it - record.gpa !in -1..1 }) StudyTexts.CHART_NOTE else "",
            open = open?.let { id -> gradesOf("Semester ${order.indexOf(id) + 1}", record.transcript.filter { it.semester == id }, shown) },
            loose = record.transcript.filter { it.semester == null }.takeIf { it.isNotEmpty() }?.let { gradesOf(StudyTexts.LOOSE, it, shown) },
            mkpk = record.mkpk?.let(::mkpkOf),
            adviser = record.adviser,
            source = StudyTexts.source(neosia = true, sipakamase = record.sipakamaseAt != null),
            // Being on this list says what the letter was, so the whole list is covered too.
            improvable = if (shown) improvable.map { rowOf(it, shown = true).copy(credits = "${it.credits} SKS${placeOf(it, order)}") } else emptyList(),
            improvableCount = if (shown) "${improvable.size}" else "",
            simulation = simulationOf(record, shown, date),
        )
    }

    private fun placeOf(row: GradedCourse, order: List<String>) = row.semester?.let { ", semester ${order.indexOf(it) + 1}" }.orEmpty()

    private fun picksOf(record: StudyRecord, order: List<String>, open: String?, shown: Boolean) = order.mapIndexed { i, id ->
        val rows = record.transcript.filter { it.semester == id }
        val so = record.transcript.filter { it.counted && it.semester != null && order.indexOf(it.semester) <= i }.average()
        val average = rows.average()?.let(::gradeLabel) ?: "-"
        val credits = "${rows.sumOf { it.credits }} SKS"
        SemesterPick(
            id, "${StudyTexts.SEMESTER_SHORT} ${i + 1}", "Semester ${i + 1}", "${i + 1}", if (shown) average else "", credits, id == open,
            so?.takeIf { shown }?.let { GradePoint(it, gradeLabel(it)) },
            spoken = "Semester ${i + 1}, $credits, " + if (shown) "IPS $average, IPK ${so?.let(::gradeLabel) ?: "-"}" else "nilai ${StudyTexts.HIDDEN}",
        )
    }

    private fun gradesOf(title: String, rows: List<GradedCourse>, shown: Boolean): SemesterGrades {
        val credits = "${rows.sumOf { it.credits }} SKS"
        val average = rows.average()
        return SemesterGrades(title, if (shown && average != null) "IPS ${gradeLabel(average)} dari $credits" else credits, "${rows.size} mata kuliah", rows.map { rowOf(it, shown) })
    }

    private fun rowOf(row: GradedCourse, shown: Boolean): CourseGrade {
        val note = when {
            !row.counted -> "Tidak dihitung"
            row.transfer -> "Alih kredit"
            else -> ""
        }
        val letter = row.letter?.trim().orEmpty().ifEmpty { "-" }
        val told = if (!shown) "nilai ${StudyTexts.HIDDEN}" else if (letter == "-") "belum ada nilai" else "nilai ${StudyTexts.spoken(letter)}"
        return CourseGrade(
            row.key, row.name.ifEmpty { row.code }, "${row.credits} SKS", if (shown) letter else "", note, row.counted,
            spoken = listOf(row.name.ifEmpty { row.code }, "${row.credits} SKS", told, note).filter { it.isNotEmpty() }.joinToString(", "),
        )
    }

    private fun mkpkOf(m: MkpkFacts): MkpkPart = MkpkPart(
        load = "Beban ${m.load} SKS",
        done = "${m.inTranscript}",
        share = (m.inTranscript.toFloat() / m.load.coerceAtLeast(1)).coerceIn(0f, 1f),
        lines = listOfNotNull(
            StudyLine("Di transkrip", "${m.inTranscript} SKS"),
            m.thisSemester?.let { StudyLine("Semester ini", "$it SKS") },
            m.notInNeosia?.let { StudyLine("Belum di NEOSIA", "${creditLabel(it)} SKS") },
            m.notConverted?.let { StudyLine("Belum dikonversi", "${creditLabel(it)} SKS") },
        ),
        offered = if (m.offered.isEmpty()) "" else "${m.offered.size} mata kuliah",
        offers = m.offered.map { StudyLine(it.name, "${it.credits} SKS") },
    )

    private fun simulationOf(record: StudyRecord, shown: Boolean, date: String): SimulationState {
        val replaced = tries.filter { it.letter != null }.mapNotNull { it.replaces }.toSet()
        val kept = record.transcript.filter { it.counted && it.key !in replaced }.map { it.credits to it.letter }
        val simulated = averageOf(kept + tries.map { it.credits to it.letter })
        val now = record.transcript.filter { it.counted }.average()
        val any = tries.any { it.letter != null }
        return SimulationState(
            courses = tries.map { SimulatedCourse(it.id, it.name, "${it.credits} SKS", it.letter, it.replaces != null) },
            credits = "${tries.sumOf { it.credits }} SKS",
            average = if (shown) simulated?.let(::gradeLabel) ?: "-" else "",
            change = if (shown || !any) StudyTexts.change(now, simulated.takeIf { any }) else "",
            repeats = if (shown) {
                record.transcript.improvable().filter { row -> tries.none { it.replaces == row.key } }.map { SimulatedCourse(it.key, it.name, "${it.credits} SKS", it.letter, true) }
            } else {
                emptyList()
            },
            changed = tries != record.tries(),
            note = StudyTexts.simulationNote(date),
        )
    }

    public companion object {
        /** The trial's page: made-up grades, no request anywhere. */
        public fun sample(clock: SuloClock, start: SampleStart, cover: GradeCover): StudyStore {
            val zone = TimeZone.currentSystemDefault()
            val full = sampleRecord(clock.now(), start)
            val scope = MainScope()
            val waits = start == SampleStart.LOADING || start == SampleStart.ARRIVING
            val store = StudyStore(clock, zone, full.takeIf { !waits }, scope, cover)
            if (start == SampleStart.ARRIVING) {
                scope.launch {
                    delay(SAMPLE_ARRIVES_MS)
                    store.load(full)
                }
            }
            return store
        }
    }
}
