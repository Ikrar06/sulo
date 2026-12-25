package dev.ikrar.sulo.core.remote

import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.assertSame
import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.checkEach
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.int
import dev.ikrar.sulo.core.support.intOrNull
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.longOrNull
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.watch.workerConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull

class ConfigVectorsTest {
    private val vectors = coreVectors("watch")

    private fun both(it: JsonElement) = if (it is JsonNull) null else BothLanguages(it["id"].text, it["en"].text)

    private fun release(it: JsonElement): Release? = if (it is JsonNull) null else Release(
        it["versionCode"].int, it["versionName"].text, it["url"].text, it["sha256"].text, it["minVersionCode"].int, it["requiredFrom"].longOrNull,
        both(it["notes"]), it["size"].longOrNull, isReadOnlyAllowed = it["readOnlyAllowed"].let { allowed -> allowed is JsonNull || allowed.bool },
    )

    /** One odd field takes its default; one odd switch spoils the file. */
    @Test
    fun everySection() = vectors.checkEach("configs") { input, out ->
        val config = parseRemoteConfig(input.toString(), readAt = 5)
        assertEquals(out is JsonNull, config == null)
        if (config == null) return@checkEach
        assertSame(out["worker"], workerConfig(config))
        assertSame(out["keepAlive"], keepAliveOf(config))
        assertEquals(both(out["message"]), keepAliveMessage(config))
        val sources = sourcesOf(config)
        val sipakamase = out["sources"]["sipakamase"]
        assertEquals(SipakamaseSwitches(sipakamase["enabled"].bool, sipakamase["keep"].bool, sipakamase["keepIntervalMinutes"].int), sources.sipakamase)
        assertEquals(out["sources"]["neosia"]["scheduledVisit"].bool, sources.neosiaVisit)
        assertEquals(release(out["release"]), androidRelease(config))
        assertEquals(release(out["ios"]), iosRelease(config))
    }

    @Test
    fun cardOrScreen() = vectors.checkEach("releases") { input, out ->
        val dismissed = input["dismissed"].let { if (it is JsonNull) null else ReleaseDismissal(it["versionCode"].int, it["at"].long) }
        val notice = releaseNotice(release(input["info"]), input["installed"].int, dismissed, input["now"].long)
        assertEquals(ReleaseNotice(ReleaseNoticeKind.valueOf(out["kind"].text.uppercase()), out["requiredFrom"].longOrNull), notice)
    }

    @Test
    fun versionCodes() = vectors.checkEach("versions") { input, out -> assertEquals(out.intOrNull, versionCodeOf(input.text)) }

    @Test
    fun aClosedCardIsRemembered() = runBlocking {
        val store = MemoryStore()
        assertNull(readDismissal(store))
        val release = Release(20100, "2.1.0", "", "", 0, null, null)
        dismissRelease(store, release, 50)
        assertEquals(ReleaseDismissal(20100, 50), readDismissal(store))
        store.set("mobile:releaseDismissed", "\"rusak\"")
        assertNull(readDismissal(store))
    }
}
