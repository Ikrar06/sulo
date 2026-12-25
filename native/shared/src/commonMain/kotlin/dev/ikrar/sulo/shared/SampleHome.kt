package dev.ikrar.sulo.shared

import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone

/** What signing in brings in the trial: the made-up student's data, put into the stores part by part. */
internal class SampleHome(private val stores: SuloStores, private val you: YouStore, private val clock: SuloClock, private val start: SampleStart, private var fails: Boolean) {
    private val zone = TimeZone.currentSystemDefault()

    suspend fun read(done: (ReadPart, String) -> Unit): Boolean {
        delay(PART_MS)
        if (fails) {
            fails = false
            return false
        }
        fill()
        done(ReadPart.TASKS, "${stores.tasks.all().size} tugas")
        delay(PART_MS)
        done(ReadPart.COURSES, "${stores.courses.followed().size} mata kuliah")
        delay(PART_MS)
        done(ReadPart.CALENDAR, "Sudah siap")
        delay(PART_MS)
        done(ReadPart.ATTENDANCE, "Sudah siap")
        return true
    }

    fun fill() {
        val now = clock.now()
        val neosia = has(Account.NEOSIA)
        stores.tasks.load(sampleTasks(now, zone))
        stores.courses.load(courses().map { if (neosia) it else it.copy(slots = emptyList(), credits = null) })
        stores.news.load(sampleNews(now, zone))
        study()
        if (neosia) stores.calendar.load(sampleLoose(), now)
    }

    /** Later, one at a time. */
    fun connect(account: Account) {
        if (stores.courses.all().isEmpty()) return
        if (account == Account.NEOSIA) {
            val full = courses().associateBy { it.id }
            stores.courses.load(stores.courses.all().map { it.copy(slots = full[it.id]?.slots.orEmpty(), credits = full[it.id]?.credits, semester = full[it.id]?.semester) })
            stores.calendar.load(sampleLoose(), clock.now())
        }
        study()
    }

    private fun has(account: Account) = you.current().row(account).status == AccountStatus.CONNECTED

    private fun courses() = sampleCourses(clock.now(), zone, running = false, meetsToday = true).map { if (start == SampleStart.LONG) it.farTooLong() else it }

    private fun study() {
        val missing = listOf(Account.NEOSIA, Account.SIPAKAMASE).filterNot(::has)
        stores.study.load(missing.fold(sampleRecord(clock.now(), start)) { record, account -> record.without(account) })
        stores.today.load(missing.fold(sampleStudy(clock.now(), zone, start)) { facts, account -> facts.without(account) })
    }

    private companion object {
        const val PART_MS = 900L
    }
}
