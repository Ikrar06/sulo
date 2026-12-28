package dev.ikrar.sulo.core.materials

import dev.ikrar.sulo.core.courses.parseCourseName
import dev.ikrar.sulo.core.model.CourseRecord
import dev.ikrar.sulo.core.net.parseForm
import dev.ikrar.sulo.core.net.valueOf
import dev.ikrar.sulo.core.platform.DownloadProgress
import dev.ikrar.sulo.core.platform.FileFolder
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.platform.coreJson
import dev.ikrar.sulo.core.request.BACKOFF_KEY
import dev.ikrar.sulo.core.request.readBackoff
import dev.ikrar.sulo.core.request.recordNetworkFailure
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.support.MemoryShelf
import dev.ikrar.sulo.core.token.TOKEN
import dev.ikrar.sulo.core.token.TokenWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString

private const val SITE = "https://sikola-v2.unhas.ac.id"

class MaterialReadsTest {
    private class World {
        val sikola = TokenWorld()
        val shelf = MemoryShelf()
        val reads = MaterialReads(sikola.tokens, sikola.store, sikola.clock, StoreTurn(), shelf)
        var answer: (HttpRequest) -> HttpReply = { shelf.keep(it, ByteArray(10), mapOf("Content-Disposition" to "inline", "Content-Length" to "10")) }
        val downloads get() = sikola.requestsTo("pluginfile.php")

        init {
            sikola.answers = { function, args ->
                check(function == "core_course_get_contents" && args.keys == setOf("courseid"))
                CONTENTS
            }
            sikola.broken = { if ("pluginfile.php" in it.url) answer(it) else null }
        }

        fun refusal(code: String, status: Int = 200) = HttpReply(HttpReplyKind.ANSWER, status, mapOf("Content-Type" to "application/json"), """{"error":"JEBAKAN","errorcode":"$code"}""")

        suspend fun list(): Map<String, Material> = readUser(sikola.store, 7, UserKeys.materials).getValue("5").items
    }

    private fun world(test: suspend World.() -> Unit): Unit = runBlocking {
        val world = World()
        world.sikola.store.set("u:7:courses", coreJson.encodeToString(listOf(course)))
        world.sikola.tokens.obtain()
        world.test()
        world.sikola.assertNothingLeaked(world.shelf.files.keys, world.reads.saved())
    }

    private val course = CourseRecord(5, "Basis Data", "BD", 0, 0, parseCourseName("Basis Data"), inProgress = true, past = false, 0, emptyList(), true, null, null)
    private val file = SikolaFile("Bab 1.PDF", "/pluginfile.php/91/mod_resource/content/3/Bab%201.PDF", 10, 500)

    @Test
    fun aCourseShowsItsFilesFoldersAndLinks() = world {
        assertEquals(MaterialResult.OK, reads.open(5))
        val items = list()
        assertEquals(setOf("51", "52", "53", "54"), items.keys)
        assertEquals(listOf(file), items.getValue("51").files)
        assertEquals(listOf("a.docx", "b.docx"), items.getValue("52").files.map { it.name })
        assertEquals("https://contoh.id/video", items.getValue("53").link)
        assertNull(items.getValue("54").link, "an address with a session in it")
        val asked = sikola.sent.size
        reads.open(5)
        assertEquals(asked, sikola.sent.size)
        reads.open(5, isAgain = true)
        assertEquals(asked + 1, sikola.sent.size)
        sikola.clock.now += 86_400
        reads.open(5)
        assertEquals(asked + 2, sikola.sent.size)
        assertEquals(MaterialResult.FAILED, reads.open(6), "not a course of the student's")
        assertEquals(asked + 2, sikola.sent.size)
    }

    @Test
    fun aFileComesOnceAndIsKept() = world {
        val progress = DownloadProgress()
        val got = reads.download(file, progress)
        assertEquals(MaterialResult.OK, got.result)
        assertTrue(assertNotNull(got.name).endsWith(".pdf"))
        assertEquals(10L, progress.received.value)
        val request = downloads.single()
        assertEquals("$SITE/webservice/pluginfile.php/91/mod_resource/content/3/Bab%201.PDF", request.url)
        assertEquals("POST" to TOKEN, request.method to parseForm(request.body!!).valueOf("token"))
        assertFalse(request.sendsCookies)
        assertEquals(got, reads.download(file))
        assertEquals(1, downloads.size)
        assertEquals(SavedState.SAVED, savedState(file, reads.saved()))

        val newer = file.copy(changedAt = 900)
        assertEquals(SavedState.REPLACED, savedState(newer, reads.saved()))
        assertEquals(got, reads.download(newer))
        assertEquals(2, downloads.size)
        assertEquals(1, shelf.files.size)
        reads.remove(listOf(got.name!!))
        assertEquals(SavedState.NOT_SAVED, savedState(newer, reads.saved()))
        assertEquals(0, shelf.files.size)
    }

    @Test
    fun onlyWhatLecturersPutUpIsEverAskedFor() = world {
        val others = listOf(
            "/pluginfile.php/91/assignsubmission_file/submission_files/3/tugas.pdf", "/pluginfile.php/91/mod_forum/post/3/x.pdf", "/pluginfile.php/91/user/draft/3/x.pdf",
            "/pluginfile.php/91/mod_resource/content/../../../user/x", "/pluginfile.php/91/mod_resource/content/3/x.pdf?token=1", "/mod/resource/view.php", "/pluginfile.php/91/mod_resource/content/3/x y.pdf",
        )
        for (path in others) assertEquals(MaterialResult.FAILED, reads.download(SikolaFile("x.pdf", path)).result, path)
        assertEquals(0, downloads.size)
        assertEquals(file.path, lecturersFilePath("$SITE/webservice${file.path}?forcedownload=1"))
        assertNull(lecturersFilePath("https://sikola-v2.unhas.ac.id.contoh.id${file.path}"))
    }

    @Test
    fun nothingHalfIsKept() = world {
        answer = { shelf.keep(it, ByteArray(4), mapOf("Content-Length" to "10")) }
        assertEquals(MaterialResult.FAILED, reads.download(file).result)
        assertEquals(0, shelf.files.size)
        val ends = mapOf(HttpReplyKind.STOPPED to MaterialResult.STOPPED, HttpReplyKind.FILE_NOT_KEPT to MaterialResult.NOT_KEPT, HttpReplyKind.NETWORK_ERROR to MaterialResult.NO_CONNECTION, HttpReplyKind.TIMEOUT to MaterialResult.NO_CONNECTION)
        // A wait that is there already is neither made longer nor ended by a tap.
        recordNetworkFailure(sikola.store, sikola.clock, { 1.0 }, BACKOFF_KEY, listOf(5))
        val wait = readBackoff(sikola.store)
        for ((kind, result) in ends) {
            answer = { HttpReply(kind) }
            assertEquals(result, reads.download(file).result)
            assertEquals(wait, readBackoff(sikola.store), "$kind")
        }
        answer = { refusal("filenotfound", 404) }
        assertEquals(MaterialResult.GONE, reads.download(file).result)
        answer = { shelf.keep(it, ByteArray(10)) }
        assertEquals(MaterialResult.OK, reads.download(file).result, "none of it starts a wait")
    }

    @Test
    fun anEndedTokenIsRenewedOnceAndWithoutOneSikolaItselfOpens() = world {
        sikola.nextToken = "JEBAKANtoken00000000000000000002"
        sikola.token = null
        answer = { if (sikola.token == null) refusal("invalidtoken") else shelf.keep(it, ByteArray(10)) }
        assertEquals(MaterialResult.OK, reads.download(file).result)
        assertEquals(2, downloads.size)
        sikola.endWeb()
        sikola.token = null
        assertEquals(MaterialResult.ELSEWHERE, reads.download(file.copy(changedAt = 1)).result)
    }

    @Test
    fun theMaintainerCanSwitchItOffAndWhatIsHereStays() = world {
        reads.download(file)
        sikola.store.set("global:remoteConfig", """{"enabled":true,"minIntervalMinutes":60,"message":"","fetchedAt":1,"mobile":{"materials":{"enabled":false}}}""")
        assertEquals(MaterialResult.OK, reads.download(file).result)
        assertEquals(MaterialResult.ELSEWHERE, reads.download(file.copy(changedAt = 1)).result)
        assertEquals(MaterialResult.ELSEWHERE, reads.open(5))
    }

    /** Signed out, or another account, while a large file was still coming. */
    @Test
    fun aFileOfAnAccountThatIsGoneIsNotKept() = world {
        sikola.during = { if ("pluginfile.php" in it.url) sikola.store.set("global:currentUser", "8") }
        assertEquals(MaterialResult.FAILED, reads.download(file).result)
        assertEquals(emptyList(), shelf.names(FileFolder.MATERIALS))
    }
}

private fun content(url: String, name: String, size: Int = 10) = """{"type":"file","filename":"$name","filepath":"/","filesize":$size,"fileurl":"$url","timemodified":500}"""

private val CONTENTS = """[{"id":1,"name":"Pekan 1","modules":[
{"id":51,"modname":"resource","name":"Bab 1","contents":[${content("$SITE/webservice/pluginfile.php/91/mod_resource/content/3/Bab%201.PDF?forcedownload=1", "Bab 1.PDF")}]},
{"id":52,"modname":"folder","name":"Contoh","contents":[${content("$SITE/webservice/pluginfile.php/92/mod_folder/content/1/a.docx", "a.docx")},${content("$SITE/webservice/pluginfile.php/92/mod_folder/content/1/s/b.docx", "b.docx")},${content("https://contoh.id/pluginfile.php/92/mod_folder/content/1/c.docx", "c.docx")}]},
{"id":53,"modname":"url","name":"Video","contents":[{"type":"url","filename":"Video","fileurl":"https://contoh.id/video"}]},
{"id":54,"modname":"url","name":"Aneh","contents":[{"type":"url","filename":"x","fileurl":"$SITE/x?sesskey=JEBAKAN"}]},
{"id":55,"modname":"quiz","name":"Kuis"},{"id":56,"modname":"forum","name":"Forum"}]}]"""
