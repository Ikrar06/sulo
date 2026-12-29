package dev.ikrar.sulo.core.remote

import dev.ikrar.sulo.core.calendar.AcademicCalendar
import dev.ikrar.sulo.core.calendar.Holiday
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.FileFolder
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.request.TestClock
import dev.ikrar.sulo.core.support.MemoryShelf
import dev.ikrar.sulo.core.support.MemoryStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json

private const val NOW = 1_794_792_000L

/** The same cases as apps/extension/tests/broadcast-theme-rollout.test.ts. */
class PublicMessagesTest {
    private val whole = mapOf(
        "id" to "\"sikola-mati\"", "level" to "\"gangguan\"", "title" to both("SIKOLA sedang bermasalah"), "line" to both("Banyak yang tidak bisa masuk"),
        "body" to both("Tugas yang sudah ada di Sulo tetap bisa dilihat."), "start" to "${NOW - 60}", "end" to "${NOW + 3600}",
    )

    private fun both(text: String) = """{"id":"$text","en":"$text"}"""
    private fun json(fields: Map<String, String?>) = fields.filterValues { it != null }.entries.joinToString(",", "{", "}") { "\"${it.key}\":${it.value}" }
    private fun message(vararg over: Pair<String, String?>) = json(whole + over)
    private fun config(broadcasts: String = "[]", themes: String = "[]", rollout: String = "{}") =
        assertNotNull(parseRemoteConfig("""{"enabled":true,"minIntervalMinutes":60,"broadcasts":$broadcasts,"themes":$themes,"rollout":$rollout}""", NOW))
    private fun read(vararg messages: String) = parseBroadcasts(Json.parseToJsonElement(messages.joinToString(",", "[", "]")))
    private fun shown(vararg messages: String) = config(messages.joinToString(",", "[", "]")).broadcastsFor(SuloApp.ANDROID, 20_000, NOW).map { it.id }

    @Test
    fun aWholeMessageIsReadAndWhatMayBeMissingIsFilledIn() {
        val one = read(message()).single()
        assertEquals(BroadcastLevel.TROUBLE to BroadcastAction.NONE, one.level to one.action)
        assertEquals(SuloApp.entries.toSet() to 0L..2_100_000_000L, one.apps to one.versions)
        assertTrue(one.canClose)
        assertFalse(read(message("level" to "\"penting\"")).single().canClose)
    }

    @Test
    fun oneThatIsNotValidIsLeftOutAndTheOtherStays() {
        val odd = listOf(
            "end" to null, "end" to "${NOW - 61}", "end" to "${NOW + 90 * 86_400}", "level" to "\"darurat\"", "action" to "\"open-page\"", "action" to "null",
            "body" to both("Buka https://example.com"), "body" to both("Buka WWW.example.com"), "title" to """{"id":"Halo"}""", "title" to both("  "),
            "line" to both("a".repeat(46)), "apps" to """["android","windows"]""", "apps" to "[]", "apps" to "null",
            "minVersion" to "2100000001", "maxVersion" to "-1", "id" to "\"../x\"", "start" to "\"1\"",
        )
        for (over in odd) assertEquals(listOf("lain"), read(message(over), message("id" to "\"lain\"")).map { it.id }, "$over")
        assertEquals(emptyList(), listOf("null", "{}", "\"x\"").flatMap { parseBroadcasts(Json.parseToJsonElement(it)) } + parseBroadcasts(null))
        assertEquals(listOf(BroadcastLevel.TROUBLE), read(message(), message("level" to "\"info\"")).map { it.level }, "the first of two with one id")
    }

    @Test
    fun theMostPressingComesFirstAndOnlyWhereItIsMeantFor() {
        assertEquals(
            listOf("d", "c", "b", "a"),
            shown(message("id" to "\"a\"", "level" to "\"info\""), message("id" to "\"b\""), message("id" to "\"c\"", "start" to "${NOW - 5}"), message("id" to "\"d\"", "level" to "\"penting\"")),
        )
        assertEquals(
            listOf("mine"),
            shown(
                message("id" to "\"ios\"", "apps" to """["ios"]"""), message("id" to "\"old\"", "maxVersion" to "19999"), message("id" to "\"later\"", "start" to "${NOW + 1}"),
                message("id" to "\"over\"", "end" to "$NOW"), message("id" to "\"mine\"", "apps" to """["android"]""", "minVersion" to "20000", "maxVersion" to "20000"),
            ),
        )
    }

    @Test
    fun aFeatureReachesThePartItNames() = runBlocking {
        fun reached(rollout: String?, number: Int) = isReached(rollout?.let(Json::parseToJsonElement), "x", number)
        assertEquals(listOf(true, true, false, false), listOf(0, 9, 10, 99).map { reached("""{"x":10}""", it) })
        assertEquals(listOf(true, true, true, false), listOf(reached(null, 99), reached("{}", 99), reached("""{"x":100}""", 99), reached("""{"x":0}""", 0)))
        for (odd in listOf("\"50\"", "true", "null", "10.5", "-1", "101")) assertFalse(reached("""{"x":$odd}""", 0), odd)
        for (odd in listOf("null", "[]", "\"x\"", "5")) assertFalse(reached(odd, 0), odd)

        val store = MemoryStore()
        val half = config(rollout = """{"x":50}""")
        assertTrue(isReached(half, "x", store) { 0.49 })
        assertTrue(isReached(half, "x", store) { 0.99 }, "the number is drawn once")
        store.set("global:rolloutNumber", "100")
        assertFalse(isReached(half, "x", store) { 1.0 })
        assertEquals("99", store.data["global:rolloutNumber"])
    }

    @Test
    fun theRestOfTheConfigStandsWhenTheseAreBroken() {
        val config = config("\"x\"", "5", "[]")
        assertEquals(emptyList(), config.broadcastsFor(SuloApp.IOS, 1, NOW))
        assertEquals(emptyList(), parseThemes(config.themes))
    }
}

private val DAY_PICTURE = "RIFF0000WEBPterang".toByteArray()
private val NIGHT_PICTURE = "RIFF0000WEBPgelap!".toByteArray()

class SkyTest {
    private val picture = """{"size":20000,"sha256":"${"a".repeat(64)}"}"""
    private fun pair(sky: String) = """"$sky-terang":$picture,"$sky-gelap":$picture"""
    private fun theme(id: String = "wisuda-2027", start: String = "2027-02-08", end: String? = "\"2027-03-09\"", pictures: String = pair("hari") + "," + pair("lebar")) =
        """{"id":"$id","start":"$start","end":${end ?: "null"},"pictures":{$pictures}}"""
    private fun read(vararg themes: String) = parseThemes(Json.parseToJsonElement(themes.joinToString(",", "[", "]")))
    private fun ids(vararg themes: String) = read(*themes).map { it.id }

    @Test
    fun oneThatIsNotValidIsLeftOutAndTheOtherStays() {
        assertEquals(listOf("2027-03-09", null), read(theme(), theme("langit-baru", end = null)).map { it.end })
        val odd = listOf(
            theme(start = "2027-02-30"), theme(start = "2027-13-01"), theme(end = "\"2027-02-07\""), theme(end = "5"), theme(pictures = ""), theme(pictures = "\"hari-gelap\":$picture"),
            theme(pictures = "\"hari-pagi\":$picture"), theme(pictures = pair("hari") + ",\"logo.svg\":$picture"), theme(pictures = pair("hari") + ",\"hari-pagi-x\":$picture"),
            theme(pictures = pair("hari") + ""","hari-sore":{"size":300001,"sha256":"${"a".repeat(64)}"}"""), theme(pictures = pair("hari") + ""","hari-sore":{"size":5,"sha256":"abc"}"""), theme(".."),
        )
        for (one in odd) assertEquals(listOf("lain"), ids(one, theme("lain")), one)
    }

    @Test
    fun theOneThatBeganLastWinsAndALastingOneComesBack() {
        val all = read(theme("baru", "2027-01-01", null), theme(), theme("pendek", "2027-03-01", "\"2027-03-02\""))
        val days = listOf("2026-12-31", "2027-02-07", "2027-02-08", "2027-03-02", "2027-03-03", "2027-03-09", "2027-03-10")
        assertEquals(listOf(null, "baru", "wisuda-2027", "pendek", "wisuda-2027", "wisuda-2027", "baru"), days.map { themeOn(all, it)?.id })
        val two = read(theme("lama", "2026-01-01", null), theme())
        assertEquals(listOf(listOf("lama"), listOf("lama", "wisuda-2027"), listOf("wisuda-2027"), listOf("lama")), listOf("2027-01-31", "2027-02-01", "2027-03-09", "2027-03-10").map { day -> themesToFetch(two, day).map { it.id } })
    }

    private val said = """{"title":{"id":"Selamat Idulfitri","en":"Happy Eid"},"line":{"id":"Mohon maaf lahir dan batin","en":"Wishing you a joyful day"}}"""
    private fun occasion(end: String? = "2027-03-11", greeting: String = said, holiday: String = "\"Hari Raya Idulfitri\"") =
        """{"id":"idulfitri","start":"2027-03-10","end":${end?.let { "\"$it\"" } ?: "null"},"greeting":$greeting,"holiday":$holiday}"""

    @Test
    fun aGreetingNeedsNoPicturesAndLeavesTheSkyAlone() {
        val all = read(theme(end = null), occasion())
        assertEquals("wisuda-2027", themeOn(all, "2027-03-10")?.id)
        val days = listOf("2027-03-09", "2027-03-10", "2027-03-11", "2027-03-12")
        assertEquals(listOf(null, "Selamat Idulfitri", "Selamat Idulfitri", null), days.map { greetingOn(all, it)?.title?.id })
        assertEquals(listOf("wisuda-2027"), themesToFetch(all, "2027-03-10").map { it.id })
    }

    @Test
    fun onlyTheWrongPartOfAnOccasionIsDropped() {
        for (wrong in listOf(said.replace("Selamat Idulfitri", "a".repeat(33)), said.replace("Mohon maaf lahir dan batin", "www.contoh.id"), said.replace("\"en\":\"Happy Eid\"", "\"x\":1"), "5", "null")) {
            val one = read(occasion(greeting = wrong)).single()
            assertEquals(null to "Hari Raya Idulfitri", one.greeting to one.holiday, wrong)
        }
        for (wrong in listOf("\"\"", "\" \"", "\"${"a".repeat(46)}\"", "\"https://contoh.id\"", "5", "null")) assertEquals(null, read(occasion(holiday = wrong)).single().holiday, wrong)
        assertEquals(emptyList(), read(occasion(greeting = "5", holiday = "5"), occasion(end = null)))
        assertEquals(listOf("Hari Raya Idulfitri", null), listOf("2027-03-23", "2027-03-24").map { read(occasion(end = it)).single().holiday })
    }

    @Test
    fun aDayOffTakesThePlaceOfWhatTheFileCallsTheSameDays() {
        fun day(id: String, start: String, end: String = start) = Holiday(id, id, start, end)
        val file = AcademicCalendar("2026/2027", 1, "2027-08-31", "2026-11-01", "", "", "", emptyList(), listOf(day("sama", "2027-03-10"), day("panjang", "2027-03-11", "2027-03-12")), null, null)
        assertEquals(listOf("sulo-idulfitri", "panjang"), file.withFreeDays(read(occasion())).holidays.map { it.id })
        assertEquals(file, file.withFreeDays(read(theme())))
    }

    private class Killed : Error()

    private class Sky : HttpClient {
        val store = MemoryStore()
        val clock = TestClock(NOW)
        val shelf = MemoryShelf()
        val asked = mutableListOf<String>()
        var isKilled = false
        var bytes = mapOf("terang" to DAY_PICTURE, "gelap" to NIGHT_PICTURE)
        val sky = SkyPictures(Scheduler(this, store, clock, { 1.0 }, dispatcher = Dispatchers.Unconfined), store, clock, shelf, setOf(SkySurface.PAGE))

        override suspend fun send(request: HttpRequest): HttpReply {
            asked += request.url.substringAfterLast('/')
            check(!request.sendsCookies && request.body == null)
            val found = bytes[request.url.substringAfterLast('-').substringBefore('.')] ?: return HttpReply(HttpReplyKind.ANSWER, 404)
            return shelf.keep(request, found).also { if (isKilled) throw Killed() }
        }

        suspend fun publish(themes: String) =
            store.writeJson(REMOTE_CONFIG_KEY, parseRemoteConfig("""{"enabled":true,"minIntervalMinutes":60,"themes":$themes}""", NOW)!!)

        fun theme(id: String = "baru", start: String = "2020-01-01", end: String = "null", night: ByteArray = NIGHT_PICTURE): String {
            fun file(content: ByteArray) = """{"size":${content.size},"sha256":"${sha256Hex(content)}"}"""
            return """{"id":"$id","start":"$start","end":$end,"pictures":{"hari-terang":${file(DAY_PICTURE)},"hari-gelap":${file(night)},"lebar-terang":${file(DAY_PICTURE)},"lebar-gelap":${file(night)}}}"""
        }
    }

    private fun sky(test: suspend Sky.() -> Unit): Unit = runBlocking { Sky().test() }

    @Test
    fun aSkyIsShownOnceAllOfItIsHereAndGoesWhenItIsOver() = sky {
        publish("[${theme()}]")
        assertNull(sky.current(SkySurface.PAGE))
        sky.refresh()
        sky.refresh()
        assertEquals(listOf("hari-terang.webp", "hari-gelap.webp"), asked, "each once, and only the sizes of this device")
        val now = assertNotNull(sky.current(SkySurface.PAGE))
        assertEquals(listOf(DAY_PICTURE, NIGHT_PICTURE, DAY_PICTURE).map { sha256Hex(it) + ".webp" }, listOf(SkyLight.LIGHT, SkyLight.DARK, SkyLight.MORNING).map(now::nameFor))
        assertNull(sky.current(SkySurface.TABLET))
        assertEquals(mapOf("hari-terang" to now.nameFor(SkyLight.LIGHT), "hari-gelap" to now.nameFor(SkyLight.DARK)), sky.today())
        publish("[${theme(end = "\"2020-02-01\"")}]")
        assertNull(sky.current(SkySurface.PAGE))
        sky.refresh()
        assertEquals(emptyList(), shelf.names(FileFolder.SKY))
    }

    @Test
    fun aPictureThatIsNotTheNamedOneIsNeverShown() = sky {
        publish("[${theme()}]")
        for (wrong in listOf("RIFF0000WEBPbukan!".toByteArray(), "RIFF0000WEBP".toByteArray(), "<svg>".toByteArray())) {
            bytes = mapOf("terang" to DAY_PICTURE, "gelap" to wrong)
            clock.now += 86_400
            sky.refresh()
            assertNull(sky.current(SkySurface.PAGE))
        }
        assertEquals(4, asked.size)
        bytes = bytes + ("gelap" to NIGHT_PICTURE)
        sky.refresh()
        assertEquals(4, asked.size, "tried again only after a day")
        clock.now += 86_400
        sky.refresh()
        assertNotNull(sky.current(SkySurface.PAGE))
    }

    /** The app was killed between keeping the last picture and looking at it. */
    @Test
    fun aPictureNobodyCheckedIsNotShown() = sky {
        publish("[${theme()}]")
        bytes = mapOf("terang" to DAY_PICTURE)
        sky.refresh()
        clock.now += 86_400
        bytes = mapOf("gelap" to "bukan gambar".toByteArray())
        isKilled = true
        assertFailsWith<Killed> { sky.refresh() }
        assertEquals(2, shelf.names(FileFolder.SKY).size)
        assertNull(sky.current(SkySurface.PAGE))
    }

    /** Right size and hash, but no WebP: another kind of picture can carry a script. */
    @Test
    fun onlyWebpIsTaken() = sky {
        val svg = "<svg onload=x>    ".toByteArray()
        publish("[${theme(night = svg)}]")
        bytes = bytes + ("gelap" to svg)
        sky.refresh()
        assertNull(sky.current(SkySurface.PAGE))
        assertEquals(1, shelf.files.size)
    }
}
