package dev.ikrar.sulo.core.time

import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.checkEach
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.double
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.int
import dev.ikrar.sulo.core.support.intOrNull
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.longOrNull
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.textOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull

class TimeVectorsTest {
    private val file = coreVectors("time")

    private fun JsonElement.window() = DayWindow(this["startMin"].int, this["endMin"].int)

    @Test
    fun localTime() {
        file.checkEach("localParts") { input, out ->
            assertEquals(LocalParts(out["dateKey"].text, out["minuteOfDay"].int), localParts(input["at"].long, input["zone"].text))
            assertEquals(out["key"].text, localDateKey(input["at"].long, input["zone"].text))
        }
        file.checkEach("zonedToUnix") { input, out -> assertEquals(out.long, zonedToUnix(input["day"].text, input["minute"].int, input["zone"].text)) }
        file.checkEach("addDays") { input, out -> assertEquals(out.text, addDays(input[0].text, input[1].int)) }
        file.checkEach("nextLocalTime") { input, out -> assertEquals(out.long, nextLocalTime(input["after"].long, input["minute"].int, input["zone"].text)) }
        file.checkEach("window") { input, out ->
            assertEquals(out["inside"].bool, inWindow(input["at"].long, input["window"].window(), input["zone"].text))
            assertEquals(out["end"].long, windowEnd(input["at"].long, input["window"].window(), input["zone"].text))
        }
    }

    @Test
    fun howFarADeadlineIs() {
        fun check(group: String, answer: (due: Long, now: Long, zone: String) -> String) = file.checkEach(group) { input, out ->
            assertEquals(out.text, answer(input["dueAt"].long, input["now"].long, input["zone"].text))
        }
        check("daysBetween") { due, now, zone -> calendarDaysBetween(now, due, zone).toString() }
        check("remaining") { due, now, zone -> remaining(due, now, zone).words(aroundLeft = false) }
        check("left") { due, now, zone -> timeLeft(due, now, zone).words(aroundLeft = true) }
        check("dueClock") { due, now, zone -> dueDay(due, now, zone).words() }
        check("countdownOrLate") { due, now, zone ->
            val lines = dueLines(due, now, zone, DueFormat.COUNTDOWN)
            lines.countdown?.words(" hari") ?: lines.left!!.words(aroundLeft = true)
        }
        file.checkEach("ago") { input, out -> assertEquals(out.text, ago(input["at"].long, input["now"].long)?.let { "ago(${it.words()})" } ?: "justNow") }
    }

    @Test
    fun theFullDueDate() {
        file.checkEach("due") { input, out ->
            val due = dueDate(input["at"].long, input["zone"].text)
            assertEquals(out["id"].text, due.wordsId())
            assertEquals(out["en"].text, due.wordsEn())
        }
        file.checkEach("dueLines") { input, out ->
            val lines = dueLines(input["dueAt"].long, input["now"].long, input["zone"].text, DueFormat.valueOf(input["format"].text.uppercase()))
            val first = lines.countdown?.words(" hari") ?: lines.left?.words(aroundLeft = true)
            assertEquals(out["primary"].text, first ?: lines.full.wordsId())
            assertEquals(out["secondary"].textOrNull, if (first == null) null else lines.full.wordsId())
        }
        file.checkEach("minuteRange") { input, out ->
            val (a, b) = listOf(wallClock(input[0].int), wallClock(input[1].int))
            assertEquals(out["id"].text, "${clockId(a.hour, a.minute)}–${clockId(b.hour, b.minute)}")
            assertEquals(out["en"].text, "${clockEn(a.hour, a.minute)}–${clockEn(b.hour, b.minute)}")
        }
    }

    @Test
    fun countdownNeverGoesNegative() = file.checkEach("countdown") { input, out ->
        val clock = countdown(input.long)
        val spoken = spokenCountdown(input.long)
        assertEquals(out["id"].textOrNull, clock?.words(" hari"))
        assertEquals(out["en"].textOrNull, clock?.words("d"))
        assertEquals(out["spokenId"].textOrNull, spoken?.let(::spokenId))
        assertEquals(out["spokenEn"].textOrNull, spoken?.let(::spokenEn))
    }

    @Test
    fun quietHoursAndStaleness() {
        file.checkEach("quietHour") { input, out ->
            val quiet = input["quiet"]
            val answer = if (quiet is JsonNull) isQuietHour(input["hour"].int) else isQuietHour(input["hour"].int, quiet["startHour"].int, quiet["endHour"].int)
            assertEquals(out.bool, answer)
        }
        file.checkEach("backgroundBlock") { input, out ->
            assertEquals(out.textOrNull, backgroundBlockReason(input["hour"].int, IdleState.valueOf(input["idle"].text.uppercase()))?.name)
        }
        file.checkEach("staleness") { input, out ->
            val last = input["last"].longOrNull
            assertEquals(out["hours"].intOrNull, hoursSince(last, input["now"].long))
            assertEquals(out["stale"].bool, isStale(last, input["now"].long))
            assertEquals(out["staleAfter1"].bool, isStale(last, input["now"].long, 1))
        }
    }

    @Test
    fun theOffsetOfAnInstallationIsDrawnOnce() = runTest {
        val cases = file.getValue("jitter") as kotlinx.serialization.json.JsonArray
        for (case in cases) {
            val input = case["in"]
            val store = MemoryStore(if (input["stored"] is JsonNull) emptyMap() else mapOf(JITTER_KEY to input["stored"].toString()))
            val jitter = ensureJitter(store, { input["random"].double }, input["range"].int)
            assertEquals(Jitter(case["out"]["minutes"].int, case["out"]["changed"].bool), jitter, "$input")
            assertEquals(case["out"]["after"], store.json(JITTER_KEY), "$input")
        }
    }
}
