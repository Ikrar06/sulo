package dev.ikrar.sulo.core.check

import dev.ikrar.sulo.core.html.TextRun
import dev.ikrar.sulo.core.materials.CourseMaterials
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.platform.coreJson
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.tasks.HandInLimits
import dev.ikrar.sulo.core.tasks.TaskDetails
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.encodeToString

private const val FILES = "https://sikola-v2.unhas.ac.id/webservice/pluginfile.php/77/mod_assign"

class TaskTextTest {
    private suspend fun CheckWorld.details(cmId: Long = 21): TaskDetails = readUser(sikola.store, 7, UserKeys.taskDetails).getValue("$cmId")
    private fun CheckWorld.edit(change: Module.() -> Unit) = course(2).modules.single { it.id == 21L }.run { change(); changedAt = serverNow }
    private suspend fun CheckWorld.soon() { later(300); check() }
    private fun attached(name: String, size: Int = 5) = ""","introattachments":[{"filename":"$name","filepath":"/","filesize":$size,"fileurl":"$FILES/introattachment/0/$name","timemodified":9}]"""
    private fun ways(vararg configs: String) = ""","configs":[${configs.joinToString(",")}]"""
    private fun way(plugin: String, name: String, value: String) = """{"plugin":"$plugin","subtype":"assignsubmission","name":"$name","value":"$value"}"""

    @Test
    fun whatTheLecturerWroteIsReadWithTheChecks() = inWorld {
        edit {
            intro = """<h3>Tugas&nbsp;1</h3><p>Baca <b>bab  dua</b>, lalu <a href="https://contoh.id/a">isi ini</a>.<br>Dua lembar</p><ul><li>Satu</li><li>Dua</li></ul>
                <p><a href="$FILES/intro/Contoh%20isi.docx">contoh</a><img src="$FILES/intro/gambar.png"><img src="https://contoh.id/x.png"><a href="javascript:x()">jangan</a></p>
                <script>JEBAKAN()</script><span class="accesshide">JEBAKAN</span>"""
            settings = attached("Soal.pdf") + ways(way("file", "enabled", "1"), way("file", "maxfilesubmissions", "3"), way("file", "maxsubmissionsizebytes", "5242880"), way("file", "filetypeslist", ".pdf, .DOCX"), way("comments", "enabled", "1")) +
                ""","cutoffdate":900,"allowsubmissionsfromdate":0,"timelimit":0,"nosubmissions":0"""
        }
        soon()
        val found = details()
        assertEquals(
            listOf(
                listOf(TextRun("Tugas 1")), listOf(TextRun("Baca bab dua, lalu "), TextRun("isi ini", "https://contoh.id/a"), TextRun(".")), listOf(TextRun("Dua lembar")),
                listOf(TextRun("Satu")), listOf(TextRun("Dua")), listOf(TextRun("contohjangan")),
            ),
            found.text,
        )
        assertEquals(listOf("Soal.pdf", "Contoh isi.docx"), found.files.map { it.name })
        assertTrue(found.hasOutsidePictures)
        assertEquals(HandInLimits(3, 5_242_880, listOf(".pdf", ".docx")), found.limits)
        assertFalse(found.isElsewhere)
        assertEquals(900L to null, found.closesAt to found.opensAt)
        assertEquals(0, sikola.requestsTo("/mod/assign/").size)
    }

    @Test
    fun whatSuloCannotHandInIsSaid() = inWorld {
        suspend fun read(settings: String): TaskDetails { edit { this.settings = settings }; soon(); return details() }
        val file = arrayOf(way("file", "enabled", "1"), way("file", "maxfilesubmissions", "1"))
        assertTrue(read(ways(way("onlinetext", "enabled", "1"))).isElsewhere)
        assertTrue(read(ways(*file, way("onlinetext", "enabled", "1"))).isElsewhere)
        assertTrue(read(ways(*file) + ""","timelimit":3600""").isElsewhere)
        assertFalse(read(ways(*file, way("onlinetext", "enabled", "0"))).isElsewhere)
        assertEquals(HandInLimits(1, null, emptyList()), details().limits)
        assertNull(read(ways(*file, way("file", "filetypeslist", "document,.zip"))).limits!!.accepted)
        assertEquals(emptyList(), read(ways(*file, way("file", "filetypeslist", "*"))).limits!!.accepted)
        assertTrue(read(""","nosubmissions":1""").run { takesNothing && !isElsewhere && limits == null })
    }

    @Test
    fun anotherTextIsNewsOnce() = inWorld {
        work[21] = Work()
        soon()
        edit { intro = "<div>Baca <em>bab dua.</em></div>" }
        soon()
        assertFalse(news().any { it.change.kind == ChangeKind.TASK_TEXT }, "the same words in another dress")
        edit { intro = "<p>Baca bab tiga.</p>" }
        soon(); soon()
        val told = news().filter { it.change.kind == ChangeKind.TASK_TEXT }
        assertEquals(listOf<Any?>(2L, 21L, "Tugas", true, false), told.single().run { listOf(change.courseId, change.cmId, change.name, notify, change.isHandedIn) })
        assertFalse("bab" in coreJson.encodeToString(told))
        edit { settings = attached("Soal.pdf") }
        soon()
        edit { settings = attached("Soal.pdf", size = 6) }
        soon()
        assertEquals(3, news().count { it.change.kind == ChangeKind.TASK_TEXT })
    }

    @Test
    fun afterHandingInItIsLoggedWithoutANotification() = inWorld {
        work[21] = Work()
        soon()
        work.getValue(21).apply { isHandedIn = true; at = serverNow }
        soon()
        edit { intro = "<p>Lain.</p>" }
        soon()
        assertEquals(listOf(false), news().filter { it.change.kind == ChangeKind.TASK_TEXT }.map { it.notify })
    }

    @Test
    fun aTextThatWasHeldBackIsNoNews() = inWorld {
        edit { intro = null }
        soon()
        assertFalse(details().isShown)
        edit { intro = "<p>Sudah dibuka.</p>" }
        soon()
        // An update of Sulo that reads the text in another way.
        val older = readUser(sikola.store, 7, UserKeys.taskDetails).mapValues { it.value.copy(reading = 0, text = emptyList()) }
        sikola.store.set("u:7:taskDetails", coreJson.encodeToString(older))
        edit { intro = "<p>Sudah dibuka.</p>" }
        soon()
        assertEquals(emptyList(), news().filter { it.change.kind == ChangeKind.TASK_TEXT })
    }

    @Test
    fun aCourseThatChangedReadsItsMaterialsAgain() = inWorld {
        sikola.store.set("u:7:materials", coreJson.encodeToString(mapOf("1" to CourseMaterials(5, emptyMap()), "2" to CourseMaterials(5, emptyMap()))))
        edit { }
        soon()
        assertEquals(mapOf("1" to 5L, "2" to 0L), readUser(sikola.store, 7, UserKeys.materials).mapValues { it.value.at })
    }

    @Test
    fun aCourseFollowedAgainTellsNothingOfTheTimeBetween() = inWorld {
        follow(1, 3)
        soon()
        edit { intro = "<p>Selama tidak dipantau.</p>" }
        repeat(10) { later(86_400); check() }
        follow(1, 2, 3)
        soon()
        assertEquals("Selama tidak dipantau.", details().text.single().single().text)
        assertEquals(emptyList(), news().filter { it.change.kind == ChangeKind.TASK_TEXT })
    }
}
