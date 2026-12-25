package dev.ikrar.sulo.core.tasks

import dev.ikrar.sulo.core.calendar.escapeIcsText
import dev.ikrar.sulo.core.calendar.foldIcsLine
import dev.ikrar.sulo.core.support.checkEach
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.textOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject

class TaskEventVectorsTest {
    private val file = coreVectors("time")

    private fun event(task: JsonElement) =
        taskEvent(task["name"].text, task["courseName"].text, task["dueAt"].long, task["url"].textOrNull) { "Tugas $it di SIKOLA." }

    @Test
    fun theEventAndItsFile() {
        file.checkEach("taskEvent") { input, out ->
            assertEquals(TaskEvent(out["title"].text, out["startAt"].long, out["endAt"].long, out["notes"].text, out["url"].textOrNull), event(input))
        }
        file.checkEach("taskIcs") { input, out ->
            // The recorder stamps every file one day before 2 December 2026, 15.59 UTC.
            assertEquals(out.text, taskIcs(event(input), "tugas-123@sulo", 1_796_227_140L - 86_400))
        }
        file.checkEach("escapeText") { input, out -> assertEquals(out.text, escapeIcsText(input.text)) }
        file.checkEach("foldLine") { input, out -> assertEquals(out.text, foldIcsLine(input.text)) }
    }

    @Test
    fun onlyACleanSikolaLinkIsKept() = file.checkEach("cleanTaskLink") { input, out -> assertEquals(out.textOrNull, cleanTaskLink(input.textOrNull)) }

    @Test
    fun fileNamesInPlainLetters() {
        file.checkEach("taskIcsName") { input, out -> assertEquals(out.text, taskIcsName(input.text)) }
        val letters = file.getValue("plainLetters").jsonObject
        assertTrue(letters.size > 500)
        for (code in 0x80..0xffff) {
            val char = code.toChar()
            if (char.isSurrogate()) continue
            assertEquals("x${letters[code.toString(16)]?.text ?: "-"}x.ics", taskIcsName("x${char}x"), "U+${code.toString(16)}")
        }
    }
}
