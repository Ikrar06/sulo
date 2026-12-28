package dev.ikrar.sulo.core.neosia

import dev.ikrar.sulo.core.calendar.AcademicEvent
import dev.ikrar.sulo.core.calendar.EventCategory
import dev.ikrar.sulo.core.check.CheckCause
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.ClientRefusal
import dev.ikrar.sulo.core.net.Domain
import dev.ikrar.sulo.core.net.Outgoing
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.request.NativeLimits
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.signin.LOST
import dev.ikrar.sulo.core.signin.NEOSIA_DOOR
import dev.ikrar.sulo.core.signin.SignInSite
import dev.ikrar.sulo.core.signin.SignInWorld
import dev.ikrar.sulo.core.signin.html
import dev.ikrar.sulo.core.signin.json
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.time.localDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield

private const val HOUR = 3_600L
private const val DAY = 24 * HOUR
private val ALL = listOf("getTranskripMahasiswa", "belanja_krs", "checkJadwalBelanjaKRS", "semester")
private val MAIN = ALL.take(2)

private fun transcript(vararg grades: Pair<String, String?>) =
    grades.joinToString(",", """{"mahasiswa":{"nim":"JEBAKANnim"},"transkrip":[""", """],"current_indeks_prestasi":{"indeks_prestasi_kumulatif":3.5}}""") { (code, letter) ->
        """{"kode_mata_kuliah":"$code","nama_mata_kuliah":"MATA KULIAH $code","sks":3,"id_semester":9,"nilai_huruf":${letter?.let { "\"$it\"" }},"nilai_angka":"JEBAKANangka"}"""
    }

private fun krs(room: String = "A1", isApproved: Boolean = false, semester: String = "20261", className: String = "A") =
    """{"kartu_rencana_studi":{"is_approved":$isApproved,"prodi_semester":{"semester":{"kode":"$semester"}},"kelas_kuliahs":[{"nama":"$className",
        "mata_kuliah":{"kode":"21D01110402","nama_resmi":"STATISTIKA"},"jadwal_kuliahs":[{"day_of_week":1,"start_time":"08:00:00","end_time":"10:00:00","ruang":{"nama":"$room"}}]}]}}"""

class NeosiaReadsTest {
    private val world = SignInWorld()
    private var events = emptyList<AcademicEvent>()
    private val reads = readsOf(world)

    private fun readsOf(world: SignInWorld) =
        NeosiaReads(Scheduler(world, world.store, world.clock, { 1.0 }), world.auto, world.store, world.clock, world.turn) { events }

    private suspend fun ready() {
        world.connectAll()
        world.neosiaHas = mapOf(
            ALL[0] to transcript("K1" to "A", "K2" to null), ALL[1] to krs(), ALL[2] to """{"status":true,"prodiSemesterJadwalKrses":[]}""",
            ALL[3] to """{"semesters":[{"id":9,"kode":"20261"}]}""",
        )
        world.turnOn(SignInSite.NEOSIA)
    }

    /** What one check asked for. */
    private suspend fun asked(cause: CheckCause, later: Long = 0): List<String> {
        world.clock.now += later
        val before = world.neosiaAsked.size
        reads.check(cause)
        return world.neosiaAsked.drop(before)
    }

    private fun isOpen(category: EventCategory) {
        val today = world.clock.localDate()
        events = listOf(AcademicEvent(id = "x", category = category, title = "", start = today, end = "2099-01-01"))
    }

    private suspend fun news() = readUser(world.store, 7, UserKeys.changes).map { it.change }

    private suspend fun has(path: String, answer: String) {
        world.neosiaHas = world.neosiaHas + (path to answer)
        assertEquals(NeosiaCheckKind.READ, reads.check(CheckCause.PULLED).kind)
        world.clock.now += 120
    }

    @Test
    fun withoutSigningInByItselfNothingIsEverAsked() = runBlocking<Unit> {
        world.connectAll()
        for (cause in CheckCause.entries) assertEquals(NeosiaCheckKind.OFF, reads.check(cause).kind)
        ready()
        world.auto.turnOff(SignInSite.NEOSIA)
        val before = world.sent.size
        for (cause in CheckCause.entries) assertEquals(NeosiaCheckKind.OFF, reads.check(cause).kind)
        assertEquals(before, world.sent.size)
    }

    @Test
    fun nothingWhileNeosiaIsDisconnectedOrSuloIsStoppedForEveryone() = runBlocking<Unit> {
        ready()
        world.store.set("global:remoteConfig", """{"enabled":false,"minIntervalMinutes":180,"message":"","fetchedAt":0}""")
        assertEquals(NeosiaCheckKind.OFF, reads.check(CheckCause.PULLED).kind)
        world.store.remove(listOf("global:remoteConfig"))
        world.neosia.disconnect(world.secrets)
        assertEquals(NeosiaCheckKind.OFF, reads.check(CheckCause.PULLED).kind)
        assertEquals(emptyList(), world.neosiaAsked)
    }

    @Test
    fun theFirstCheckReadsAllFourAndIsNoNews() = runBlocking<Unit> {
        ready()
        val first = reads.check(CheckCause.BACKGROUND)
        assertEquals(NeosiaCheckKind.READ to 0, first.kind to first.news)
        assertEquals(ALL, world.neosiaAsked)
        assertEquals(ALL.size, first.read.size)
        assertTrue(news().isEmpty())
        assertEquals(1, classMeetings(readNeosia(world.store)).size)
        assertEquals(3.5, studyProfile(readNeosiaWithGrades(world.store))?.gpa)
        world.assertNothingLeaked(first)
    }

    @Test
    fun mostOfTheYearOnceADayAndOnceAWeek() = runBlocking<Unit> {
        ready()
        assertEquals(ALL, asked(CheckCause.BACKGROUND))
        assertEquals(emptyList(), asked(CheckCause.BACKGROUND, 3 * HOUR))
        assertEquals(emptyList(), asked(CheckCause.OPENED, 3 * HOUR))
        assertEquals(MAIN, asked(CheckCause.OPENED, 18 * HOUR - 60))
        repeat(5) { assertEquals(MAIN, asked(CheckCause.BACKGROUND, DAY)) }
        assertEquals(ALL, asked(CheckCause.BACKGROUND, DAY))
    }

    @Test
    fun oftenWhileTheKrsTheGradesOrTheAppealsAreOpen() = runBlocking<Unit> {
        ready()
        reads.check(CheckCause.BACKGROUND)
        for (category in listOf(EventCategory.KRS, EventCategory.GRADES, EventCategory.APPEAL)) {
            isOpen(category)
            assertEquals(emptyList(), asked(CheckCause.BACKGROUND, 2 * HOUR), "$category")
            assertEquals(MAIN, asked(CheckCause.BACKGROUND, HOUR), "$category")
            assertEquals(emptyList(), asked(CheckCause.OPENED, HOUR - 60), "$category")
            assertEquals(MAIN, asked(CheckCause.OPENED, 60), "$category")
        }
        events = emptyList()
        assertEquals(emptyList(), asked(CheckCause.BACKGROUND, 3 * HOUR))
    }

    @Test
    fun neosiasOwnKrsDaysCountToo() = runBlocking<Unit> {
        ready()
        val today = world.clock.localDate()
        world.neosiaHas = world.neosiaHas + (ALL[2] to """{"status":true,"prodiSemesterJadwalKrses":[{"tanggal_mulai":"$today","tanggal_berakhir":"2099-01-01","semester_tipe_jadwal":{"name":"KRS","caption":"KRS"}}]}""")
        reads.check(CheckCause.BACKGROUND)
        assertEquals(MAIN, asked(CheckCause.BACKGROUND, 3 * HOUR))
    }

    @Test
    fun aPullAsksAtOnceButNotTwiceInTwoMinutes() = runBlocking<Unit> {
        ready()
        reads.check(CheckCause.BACKGROUND)
        assertEquals(MAIN, asked(CheckCause.PULLED))
        assertEquals(emptyList(), asked(CheckCause.PULLED, 119))
        assertEquals(MAIN, asked(CheckCause.PULLED, 1))
    }

    @Test
    fun aClockSetBackKeepsNothingWaiting() = runBlocking<Unit> {
        ready()
        reads.check(CheckCause.PULLED)
        world.clock.now -= 60
        assertEquals(ALL, asked(CheckCause.BACKGROUND))
        assertEquals(MAIN, asked(CheckCause.PULLED))
    }

    @Test
    fun eachPieceOfNewsIsToldOnceWithoutTheGrade() = runBlocking<Unit> {
        ready()
        reads.check(CheckCause.BACKGROUND)
        has(ALL[0], transcript("K1" to "B", "K2" to null))
        assertTrue(news().isEmpty(), "a letter that changed would hint at the grade")
        has(ALL[0], transcript("K1" to "B", "K2" to "E"))
        has(ALL[1], krs(room = "B2"))
        has(ALL[1], krs(room = "B2", isApproved = true))
        has(ALL[1], krs(room = "B2", isApproved = true))
        assertEquals(listOf(ChangeKind.KRS_APPROVED, ChangeKind.SCHEDULE_CHANGED, ChangeKind.NEOSIA_GRADE), news().map { it.kind })
        assertEquals(listOf(null, "Statistika", "Mata Kuliah K2"), news().map { it.name })
        assertFalse("\"E\"" in world.store.data.getValue("u:7:changes"))
        world.neosiaHas = world.neosiaHas + (ALL[1] to krs(room = "C3", isApproved = true))
        assertEquals(1, reads.check(CheckCause.PULLED).news, "approved only once")
        world.clock.now += 120
        has(ALL[1], krs(room = "C3", className = "B"))
        has(ALL[1], krs(room = "D4", className = "B", semester = "20262"))
        assertEquals(4, news().size, "another class or semester is the student's own doing")

        world.neosia.disconnect(world.secrets)
        assertTrue(news().isEmpty())
    }

    @Test
    fun aSessionThatEndedIsRenewedOnceInTheMiddle() = runBlocking<Unit> {
        ready()
        world.during = { if (it.url.endsWith("checkJadwalBelanjaKRS") && world.knocks(SignInSite.NEOSIA) == 1) world.liveToken = null }
        assertEquals(NeosiaCheckKind.READ, reads.check(CheckCause.BACKGROUND).kind)
        assertEquals(2, world.knocks(SignInSite.NEOSIA))
        assertEquals(ALL.take(3) + ALL[2] + ALL[3], world.neosiaAsked)
        world.assertNothingLeaked()
    }

    @Test
    fun dataThatStaysClosedIsLeftAloneForSixHours() = runBlocking<Unit> {
        ready()
        world.dataClosed = true
        assertEquals(NeosiaCheckKind.CLOSED, reads.check(CheckCause.BACKGROUND).kind)
        assertEquals(2, world.neosiaAsked.size)
        assertEquals(emptyList(), asked(CheckCause.PULLED, 5 * HOUR))
        world.dataClosed = false
        assertEquals(ALL, asked(CheckCause.BACKGROUND, HOUR))
    }

    @Test
    fun aLostLineOrBrokenNeosiaKeepsWhatWasKnown() = runBlocking<Unit> {
        ready()
        reads.check(CheckCause.BACKGROUND)
        val known = readNeosiaWithGrades(world.store).snapshots.mapValues { it.value.data }
        for (trouble in listOf(LOST, json("{}", 500), json("{}", 503), html("<html>", 200), json("""{"transkrip":[""", 200), json("{}", 404))) {
            world.instead = { trouble.takeIf { _ -> it.url != NEOSIA_DOOR } }
            world.clock.now += 7 * DAY
            reads.check(CheckCause.BACKGROUND)
            assertEquals(known, readNeosiaWithGrades(world.store).snapshots.mapValues { it.value.data }, "$trouble")
        }
        assertTrue(news().isEmpty())
        world.assertNothingLeaked()
    }

    @Test
    fun anAnswerWithoutSenseIsAskedAgainAfterAnHour() = runBlocking<Unit> {
        ready()
        world.instead = { html("<html>").takeIf { _ -> it.url != NEOSIA_DOOR } }
        assertEquals(ALL, asked(CheckCause.BACKGROUND))
        assertEquals(emptyList(), asked(CheckCause.BACKGROUND, HOUR / 2))
        world.instead = { null }
        assertEquals(ALL, asked(CheckCause.OPENED, HOUR / 2))
    }

    @Test
    fun anotherShapeIsNotedAndTheOldDataStays() = runBlocking<Unit> {
        ready()
        reads.check(CheckCause.BACKGROUND)
        world.neosiaHas = world.neosiaHas + (ALL[0] to """{"baru":[]}""")
        reads.check(CheckCause.PULLED)
        val data = readNeosiaWithGrades(world.store)
        assertEquals(setOf(NeosiaEndpoint.TRANSCRIPT), data.changedShape)
        assertEquals(3.5, studyProfile(data)?.gpa)
    }

    @Test
    fun aListThatIsGoneLeavesTheOldDataAndNoFalseNews() = runBlocking<Unit> {
        ready()
        reads.check(CheckCause.BACKGROUND)
        val known = readNeosiaWithGrades(world.store).snapshots.mapValues { it.value.data }
        val changed = mapOf(ALL[0] to """{"nilai":[],"current_indeks_prestasi":{"indeks_prestasi_kumulatif":3.5}}""", ALL[1] to """{"kartu_rencana_studi":{"is_approved":true,"kelas":[]}}""")
        val normal = world.neosiaHas
        world.neosiaHas = normal + changed
        reads.check(CheckCause.PULLED)
        assertEquals(known, readNeosiaWithGrades(world.store).snapshots.mapValues { it.value.data })
        assertEquals(setOf(NeosiaEndpoint.TRANSCRIPT, NeosiaEndpoint.KRS), readNeosiaWithGrades(world.store).changedShape)
        world.neosiaHas = normal
        world.clock.now += 120
        assertEquals(0, reads.check(CheckCause.PULLED).news)
        assertTrue(readNeosiaWithGrades(world.store).changedShape.isEmpty())

        world.clock.now += 120
        has(ALL[1], """{"kartu_rencana_studi":null}""")
        assertTrue(classMeetings(readNeosia(world.store)).isEmpty(), "a new semester without a KRS")
    }

    @Test
    fun rowsThatComeAfterAnAnswerWithoutThemAreNoNews() = runBlocking<Unit> {
        ready()
        world.neosiaHas = world.neosiaHas + (ALL[0] to """{"current_indeks_prestasi":{"indeks_prestasi_kumulatif":3.5}}""")
        reads.check(CheckCause.BACKGROUND)
        has(ALL[0], transcript("K1" to "A", "K2" to "B"))
        assertTrue(news().isEmpty())
    }

    @Test
    fun theDayHasAnEndAndTheStudentsOwnPullsComeLast() = runBlocking<Unit> {
        ready()
        val limit = NativeLimits.CAMPUS_AUTO_READS
        world.store.set("neosia:reads", """{"day":"${world.clock.localDate()}","count":${limit - 1}}""")
        assertEquals(1, asked(CheckCause.BACKGROUND).size)
        assertEquals(0, asked(CheckCause.OPENED).size)
        assertEquals(NeosiaCheckKind.FRESH, reads.check(CheckCause.BACKGROUND).kind, "not a line that is lost")
        assertEquals(ALL, asked(CheckCause.PULLED))
        world.store.set("neosia:reads", """{"day":"${world.clock.localDate()}","count":${NativeLimits.CAMPUS_DAILY_READS}}""")
        assertEquals(0, asked(CheckCause.PULLED).size)
        assertTrue(asked(CheckCause.BACKGROUND, DAY).isNotEmpty())
    }

    @Test
    fun nothingIsKeptOnceAnotherAccountCameOrNeosiaWasDisconnected() = runBlocking<Unit> {
        for (change in listOf<suspend (SignInWorld) -> Unit>({ it.store.set("global:currentUser", "8") }, { it.neosia.disconnect(it.secrets) })) {
            val other = SignInWorld()
            other.connectAll()
            other.neosiaHas = other.neosiaHas + (ALL[0] to transcript("K1" to "A"))
            other.turnOn(SignInSite.NEOSIA)
            other.during = { if (it.url.endsWith(ALL[0])) change(other) }
            readsOf(other).check(CheckCause.OPENED)
            assertTrue(other.store.data.keys.none { it.startsWith("neosia:snap:") }, "${other.store.data.keys}")
        }
    }

    @Test
    fun twoChecksAtOnceAskOnce() = runBlocking<Unit> {
        ready()
        world.during = { yield() }
        val kinds = listOf(CheckCause.BACKGROUND, CheckCause.OPENED).map { async { reads.check(it).kind } }.awaitAll()
        assertEquals(listOf(NeosiaCheckKind.READ, NeosiaCheckKind.FRESH), kinds)
        assertEquals(ALL, world.neosiaAsked)
    }

    @Test
    fun theDoorOpensOnlyForTheFourAddressesWithTheToken() = runBlocking<Unit> {
        val scheduler = Scheduler(world, world.store, world.clock, { 1.0 })
        val token = Secret("JEBAKAN")
        val api = "https://api.neosia.unhas.ac.id/api/mahasiswa"
        suspend fun refusal(domain: Domain, url: String, method: String = "GET", body: String? = null, bearer: Secret? = token) =
            scheduler.request(domain, Outgoing(url, method, body = body, trigger = "x", bearer = bearer)).refusal
        assertEquals(ClientRefusal.DOMAIN_DENIED, refusal(Domain.NEOSIA, "$api/belanja_krs", bearer = null))
        val never = listOf(
            "$api/mahasiswa", "$api/pengunduran-diri-semester", "$api/dashboard", "$api/check_survey_status", "$api/transkrip/renew", "$api/belanja_krs/", "$api/belanja_krs/1",
            "$api/belanja_krs?x=1", "$api/semester#x", "$api/../me", "https://api.neosia.unhas.ac.id/api/me", NEOSIA_DOOR, "http://api.neosia.unhas.ac.id/api/mahasiswa/semester",
            "https://api.neosia.unhas.ac.id.example/api/mahasiswa/semester",
        )
        for (url in never) assertEquals(ClientRefusal.NOT_ALLOWLISTED, refusal(Domain.NEOSIA, url), url)
        assertEquals(ClientRefusal.NOT_ALLOWLISTED, refusal(Domain.NEOSIA, "$api/belanja_krs", method = "POST"))
        assertEquals(ClientRefusal.NOT_ALLOWLISTED, refusal(Domain.NEOSIA, "$api/belanja_krs", body = "x"))
        assertEquals(ClientRefusal.NOT_ALLOWLISTED, refusal(Domain.SIKOLA, "https://sikola-v2.unhas.ac.id/my/"))
        assertEquals(ClientRefusal.NOT_ALLOWLISTED, refusal(Domain.SIPAKAMASE, "https://sipakamase.unhas.ac.id/cklaim/content"))
        assertEquals(emptyList(), world.sent)
        assertEquals(ALL, NEOSIA_READ_PATHS.map { it.substringAfterLast('/') })
    }
}
