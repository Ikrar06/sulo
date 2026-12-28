package dev.ikrar.sulo.core.sipakamase

import dev.ikrar.sulo.core.calendar.AcademicEvent
import dev.ikrar.sulo.core.calendar.EventCategory
import dev.ikrar.sulo.core.mkpk.MkpkCourse
import dev.ikrar.sulo.core.mkpk.MkpkNoticeKind
import dev.ikrar.sulo.core.mkpk.MkpkProgress
import dev.ikrar.sulo.core.mkpk.MkpkReminder
import dev.ikrar.sulo.core.mkpk.MkpkReminderKind
import dev.ikrar.sulo.core.mkpk.MkpkTranscript
import dev.ikrar.sulo.core.mkpk.estimatedLoad
import dev.ikrar.sulo.core.mkpk.facultyLetter
import dev.ikrar.sulo.core.mkpk.hasMkpkCurriculum
import dev.ikrar.sulo.core.mkpk.mkpkCourse
import dev.ikrar.sulo.core.mkpk.mkpkNotices
import dev.ikrar.sulo.core.mkpk.mkpkProgress
import dev.ikrar.sulo.core.mkpk.mkpkReminders
import dev.ikrar.sulo.core.mkpk.mkpkTranscript
import dev.ikrar.sulo.core.mkpk.sipakamaseSummary
import dev.ikrar.sulo.core.neosia.NeosiaData
import dev.ikrar.sulo.core.neosia.NeosiaEndpoint
import dev.ikrar.sulo.core.neosia.NeosiaSnapshot
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.CachePolicy
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.prefs.MkpkLoad
import dev.ikrar.sulo.core.request.STEPS_OF_1_2_0
import dev.ikrar.sulo.core.request.TestClock
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.MemoryVault
import dev.ikrar.sulo.core.support.NAMES
import dev.ikrar.sulo.core.support.assertSame
import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.checkEach
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.int
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.longOrNull
import dev.ikrar.sulo.core.support.plain
import dev.ikrar.sulo.core.support.read
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.textOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

private const val NOW = 1_800_000_000L

/** Its own schedule, and what left one list before the other was read. */
private val ONLY_IN_2_0_0 = setOf("sipakamase:checks", "sipakamase:gone")

class SipakamaseVectorsTest {
    private val vectors = coreVectors("sipakamase")
    private val pages = vectors.getValue("bases")
    private val pieces = Regex("<[^>]+>|[^<]+")

    private fun edited(page: String, edits: JsonElement): String {
        val parts = pieces.findAll(pages[page].text).map { it.value }.toMutableList()
        for (edit in (edits as? JsonNull)?.let { emptyList() } ?: edits.jsonArray) {
            val at = edit["at"].int
            parts[at] = when (edit["op"].text) {
                "drop" -> ""
                "twice" -> parts[at] + parts[at]
                else -> edit["text"].text
            }
        }
        return parts.joinToString("")
    }

    private fun fragment(id: String) = Fragment.valueOf(id.uppercase())

    private fun word(kind: ReadKind) = when (kind) {
        ReadKind.OK -> "ok"
        ReadKind.LOGIN -> "login"
        ReadKind.CHANGED -> "shape"
        ReadKind.FAILED -> "error"
    }

    @Test
    fun aPageIsReadWholeOrNotAtAll() {
        vectors.checkEach("pages") { case, out ->
            val fragment = fragment(case["fragment"].text)
            val read = readPage(fragment, edited(case["page"].text, case["edits"]))
            assertEquals(out["kind"].text, word(read.kind))
            when (fragment) {
                Fragment.RUNNING -> assertSame(out["data"], read.parts.running)
                Fragment.HISTORY -> assertSame(out["data"], read.parts.history)
                Fragment.COURSES -> assertSame(out["data"], read.parts.courses)
                Fragment.CLAIM -> assertSame(out["data"], read.parts.claim)
                Fragment.CONVERSIONS -> assertSame(out["data"], read.parts.conversions)
            }
        }
    }

    @Test
    fun courseCodes() {
        vectors.checkEach("codes") { code, out ->
            val course = mkpkCourse(code.textOrNull, " Nama ")
            assertEquals(out["course"].takeIf { it != JsonNull }?.let { Triple(it["code"].text, it["name"].text, it["sks"].int) }, course?.run { Triple(this.code, name, credits.toInt()) })
            assertEquals(out["unnamed"].textOrNull, mkpkCourse(code.textOrNull, null)?.name)
            assertEquals(out["letter"].textOrNull, facultyLetter(code.textOrNull))
            assertEquals(out["k23"].bool, hasMkpkCurriculum(code.textOrNull))
        }
    }

    @Test
    fun theTranscriptWithoutItsGrades() {
        vectors.checkEach("transcripts") { data, out -> assertSame(out, mkpkTranscript(data, 9)) }
        vectors.checkEach("letters") { letters, out ->
            val load = estimatedLoad(letters.read())
            assertEquals(out.longOrNull, if (load == MkpkLoad.TWENTY) 20L else if (load == MkpkLoad.TEN) 10L else null)
        }
    }

    @Test
    fun theProgressOfTheCard() {
        vectors.checkEach("progress") { state, out ->
            val snapshots = state["snapshots"].jsonObject.entries.associate { (id, kept) -> NeosiaEndpoint.entries.single { it.id == id } to kept.read<NeosiaSnapshot>() }
            val progress = mkpkProgress(NeosiaData(snapshots), state["transcript"].takeIf { it != JsonNull }?.read<MkpkTranscript>(), NAMES)
            assertEquals(out["applies"].bool, progress.applies)
            assertSame(out["passed"], progress.passed)
            assertSame(out["enrolled"], progress.enrolled)
            assertSame(out["offered"], progress.offered)
            assertSame(out["passedSks"], progress.passedCredits)
            assertSame(out["enrolledSks"], progress.enrolledCredits)
            assertEquals(out["transcriptAt"].longOrNull to out["krsAt"].longOrNull, progress.transcriptAt to progress.krsAt)
        }
    }

    private val kinds = MkpkReminderKind.entries.associateBy { "abcde"[it.ordinal].toString() }

    private fun reminder(from: JsonElement) =
        MkpkReminder(kinds.getValue(from["kind"].text), from["name"].textOrNull, from["sks"].textOrNull?.toDouble(), from["activities"].longOrNull?.toInt())

    @Test
    fun remindersAndSummary() {
        vectors.checkEach("cards") { card, out ->
            val data = card["data"].read<SipakamaseData>()
            val progress = MkpkProgress(true, card["passed"].read<List<MkpkCourse>>(), card["enrolled"].read<List<MkpkCourse>>(), emptyList(), null, null)
            assertEquals(out["reminders"].jsonArray.map(::reminder), mkpkReminders(data, progress))
            val state = ConnectionState.valueOf(card["state"].text.uppercase())
            val summary = sipakamaseSummary(data, Connection(state, 1, null))
            val expected = out["summary"]
            assertEquals(expected["readAt"].longOrNull, summary.readAt)
            assertSame(expected["notInNeosiaSks"], summary.notInNeosiaCredits)
            assertEquals(expected["notInNeosia"].jsonArray.map { it["name"].text to it["sks"].text.toDouble() }, summary.notInNeosia.orEmpty().map { it.name to it.credits })
            assertSame(expected["unconvertedSks"], summary.openCredits)
            assertEquals(expected["unconvertedActivities"].int, summary.openActivities)
            val lines = out["lines"].jsonArray.map { listOf(it["name"].text, it["stage"].text == "running", it["sksTotal"].textOrNull?.toDouble(), it["sksUnconverted"].textOrNull?.toDouble()) }
            assertEquals(lines, activityLines(data).map { listOf(it.activity.name, it.isInProgress, it.credits, it.openCredits) })
        }
    }

    @Test
    fun whatIsTold() {
        vectors.checkEach("plans") { case, out ->
            val events = case["events"].jsonArray.map { event ->
                val category = if (event["kategori"].text == "krs") EventCategory.KRS else EventCategory.GRADES
                AcademicEvent(id = event["id"].text, category = category, title = "", start = event["mulai"].text, end = event["selesai"].textOrNull)
            }
            val notices = mkpkNotices(case["reminders"].jsonArray.map(::reminder), case["news"].read(), events, case["sent"].jsonObject.keys, case["today"].text)
            val shown = notices.map { notice ->
                val body = when (notice.kind) {
                    MkpkNoticeKind.STATUS_CHANGED -> "news|${notice.name}|${notice.status}"
                    MkpkNoticeKind.NOT_PASSED -> "a|${notice.name}|${notice.days}"
                    MkpkNoticeKind.NOT_IN_KRS -> "c|${notice.name}"
                }
                notice.key to body
            }
            assertEquals(out.jsonArray.map { it["key"].text to it["body"].text }, shown)
        }
    }

    @Test
    fun paceAndInvite() {
        vectors.checkEach("paces") { case, out ->
            val pace = keepPace(SipakamaseSessionLog(null, null, case["gap"].long, case["ends"].read()), case["floor"].int)
            assertEquals(Triple(out["intervalMin"].int, out["basis"].text, out["tooSlow"].bool), Triple(pace.intervalMin, pace.basis.name.lowercase(), pace.isTooSlow))
        }
        vectors.checkEach("invites") { case, out ->
            val load = if (case["load"].textOrNull == "none") MkpkLoad.NONE else if (case["load"].textOrNull == null) null else MkpkLoad.TWENTY
            val card = showsMkpkCard(isNeosiaOn = true, hasMkpk = case["applies"].bool, load = load)
            assertEquals(out.bool, showsSipakamaseInvite(case["moduleOn"].bool, card, case["ready"].bool, case["dismissedAt"].longOrNull, NOW))
        }
    }

    /** Answers with the pages of a step; the order of everything asked is kept. */
    private inner class Site : HttpClient {
        var answers: JsonElement = JsonObject(emptyMap())
        var asked = emptyList<String>()

        override suspend fun send(request: HttpRequest): HttpReply {
            assertTrue(request.method == "GET" && request.sendsCookies && !request.followsRedirects && request.cache == CachePolicy.NO_STORE && request.body == null)
            val path = request.url.removePrefix(SIPAKAMASE_ORIGIN)
            asked = asked + path
            val answer = answers[Fragment.entries[SIPAKAMASE_READ_PATHS.indexOf(path)].name.lowercase()]
            return when {
                answer is JsonNull -> HttpReply(HttpReplyKind.ANSWER, 404)
                "broken" in answer.jsonObject -> throw IllegalStateException("no network")
                "status" in answer.jsonObject -> HttpReply(HttpReplyKind.ANSWER, answer["status"].int)
                else -> HttpReply(HttpReplyKind.ANSWER, 200, body = edited(answer["page"].text, answer["edits"]))
            }
        }
    }

    private inner class Story {
        val store = MemoryStore()
        val clock = TestClock(NOW)
        val site = Site()
        private val turn = StoreTurn()
        private val reads = SipakamaseReads(Scheduler(site, store, clock, { 1.0 }, backoffMinutes = STEPS_OF_1_2_0), store, clock, turn)
        private val module = SipakamaseModule(store, clock, turn)

        suspend fun play(step: JsonElement): Any? {
            site.asked = emptyList()
            when (step["do"].text) {
                "connect" -> module.connect()
                "disconnect" -> module.disconnect(SecretKeeper(MemoryVault()))
                "wait" -> clock.now += step["seconds"].long
                "server" -> site.answers = step["answers"]
                "config" -> store.set("global:remoteConfig", "${step["config"]}")
                "idle" -> reads.pauseAfterIdle()
                "worker" -> step["worker"].run { reads.addWorker(WorkerKeep(this["lastAt"].long, this["date"].text, this["count"].int, loginAt = this["loginAt"].long, okAt = this["okAt"].long)) }
                "keep" -> return reads.keep().run { wait?.let(::word) ?: "read ${word(answer!!)}" }
                "refresh" -> return reads.refresh().run { listOf(kind.name.lowercase(), retryAt, pages, stoppedBy?.let(::word)) }
            }
            return null
        }

        private fun word(wait: KeepWait) = if (wait == KeepWait.NOTHING_TO_WAIT_FOR) "not_waiting" else wait.name.lowercase()

        suspend fun plan() = readKeepPlan(store, clock)
    }

    private fun result(from: JsonElement): Any? = when {
        from is JsonNull -> null
        "wait" in from.jsonObject -> from["wait"].text
        "answer" in from.jsonObject -> "read ${from["answer"].text}"
        else -> listOf(from["kind"].text, from["retryAt"].longOrNull, from["pages"].longOrNull?.toInt() ?: 0, from["stoppedBy"].textOrNull)
    }

    @Test
    fun wholeRuns() {
        vectors.checkEach("stories") { steps, out ->
            val story = Story()
            runBlocking {
                steps.jsonArray.zip(out["steps"].jsonArray).forEachIndexed { i, (step, after) ->
                    val what = "step $i ${step["do"].text}"
                    assertEquals(result(after["result"]), story.play(step), what)
                    assertEquals(after["asked"].jsonArray.map { it.text }, story.site.asked, what)
                    assertSame(after["plan"], story.plan(), what)
                    val stored = story.store.data.keys - setOf("sipakamase:data", "global:remoteConfig") - ONLY_IN_2_0_0
                    assertEquals(after["store"].plain(), JsonObject(stored.associateWith(story.store::json)).plain(), what)
                    val data = story.store.json("sipakamase:data")
                    assertEquals(after["times"].plain(), if (data is JsonNull) data else JsonObject(mapOf("readAt" to data["readAt"], "changedAt" to data["changedAt"])).plain(), what)
                }
            }
            assertEquals(out["data"].plain(), story.store.json("sipakamase:data").plain())
        }
    }
}
