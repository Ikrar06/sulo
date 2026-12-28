package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.shared.NoticeMemory
import dev.ikrar.sulo.shared.TroubleKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private const val NOW = 1_795_000_000L
private const val FILE = "https://github.com/Ikrar06/sulo/releases/download/v2.1.0/sulo.apk"

class LiveNoticesTest {
    private class Shelf : KeyValueStore {
        val all = mutableMapOf("global:currentUser" to "7")
        override suspend fun get(key: String): String? = all[key]
        override suspend fun set(key: String, value: String) { all[key] = value }
        override suspend fun remove(keys: List<String>) { all -= keys.toSet() }
        override suspend fun keys(prefix: String): List<String> = all.keys.filter { it.startsWith(prefix) }
    }

    private val shelf = Shelf()
    private val clock = object : Clock {
        override fun nowSeconds(): Long = NOW
        override fun timeZone(): String = "UTC"
    }

    private fun live(code: Int = 20_000) = LiveNotices(shelf, clock, code, isAndroid = true)

    private fun config(sections: String, enabled: Boolean = true) {
        shelf.all["global:remoteConfig"] = """{"enabled":$enabled,"minIntervalMinutes":180,"message":"Sebentar ya","fetchedAt":0$sections}"""
    }

    private fun release(least: Int) =
        ""","mobile":{"release":{"versionCode":20100,"versionName":"2.1.0","url":"$FILE","sha256":"${"a".repeat(64)}","minVersionCode":$least,"notes":{"id":"Lebih lancar.","en":"Smoother."}}}"""

    private fun last(outcome: String) {
        shelf.all["global:syncStatus"] = """{"lastAttemptAt":$NOW,"lastOutcome":$outcome}"""
    }

    @Test
    fun aNewVersionIsToldAndLaterIsKept() = runTest {
        config(release(least = 0))
        val version = live().facts().version!!
        assertEquals(listOf("2.1.0", "Lebih lancar.", FILE), listOf(version.name, version.notes, version.link))
        assertFalse(version.required)
        live().keep(NoticeMemory(), NoticeMemory(versionLater = 20_100 to NOW))
        assertEquals(20_100 to NOW, live().memory(isKnown = true).versionLater)
        assertNull(live(code = 20_100).facts().version)
    }

    @Test
    fun aVersionThatMustGoSaysSo() = runTest {
        config(release(least = 20_050))
        assertTrue(live().facts().version!!.required)
        assertFalse(live(code = 20_050).facts().version!!.required)
    }

    @Test
    fun aMessageIsForThisAppAndItsClosingIsKept() = runTest {
        fun message(id: String, apps: String) =
            """{"id":"$id","level":"info","title":{"id":"Judul","en":"Title"},"line":{"id":"Baris","en":"Line"},"body":{"id":"Isi","en":"Body"},"start":${NOW - 60},"end":${NOW + 60},"apps":["$apps"]}"""
        config(""","broadcasts":[${message("untuk-hp", "android")},${message("untuk-iphone", "ios")}]""")
        assertEquals(listOf("untuk-hp"), live().facts().broadcasts.map { it.id })
        assertEquals("Judul", live().facts().broadcasts.single().title)
        live().keep(NoticeMemory(), NoticeMemory(closed = setOf("untuk-hp")))
        assertEquals(setOf("untuk-hp"), live().memory(isKnown = true).closed)
    }

    @Test
    fun howTheLastReadWentIsTold() = runTest {
        config("")
        assertNull(live().facts().trouble)
        for ((outcome, kind) in listOf(
            """{"status":"offline"}""" to TroubleKind.OFFLINE, """{"status":"server_error"}""" to TroubleKind.UNREACHABLE,
            """{"status":"parser_broken"}""" to TroubleKind.CHANGED, """{"status":"sikola_action_needed"}""" to TroubleKind.NEEDS_SIKOLA,
        )) {
            last(outcome)
            assertEquals(kind, live().facts().trouble?.kind)
        }
        config("", enabled = false)
        assertEquals("Sebentar ya", live().facts().trouble?.words)
        shelf.all -= "global:currentUser"
        assertNull(live().facts().trouble, "nobody is signed in")
    }

    @Test
    fun whatIsNewIsForWhoWasHereBefore() = runTest {
        assertFalse(live().memory(isKnown = true).whatsNewSeen)
        live().keep(NoticeMemory(whatsNewSeen = false), NoticeMemory(whatsNewSeen = true))
        assertTrue(live().memory(isKnown = true).whatsNewSeen)
        shelf.all.clear()
        assertTrue(live().memory(isKnown = false).whatsNewSeen)
        assertTrue(live().memory(isKnown = true).whatsNewSeen, "a new student hears of the next version only")
    }
}
