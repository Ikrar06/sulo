package dev.ikrar.sulo.widget

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** What the app sends to the widget (src/widget-native.ts) and what the widget shows of it. */
class WidgetRulesTest {
    private val now = 1_800_000_000L
    private val w = WidgetWords.DEFAULT

    private fun payload(vararg tasks: JSONObject, words: JSONObject? = null) =
        JSONObject().put("tasks", JSONArray().apply { tasks.forEach { put(it) } }).apply { if (words != null) put("words", words) }

    private fun task(id: Long, title: String = "Laporan", due: Any? = now + 3600) =
        JSONObject().put("eventId", id).put("title", title).put("course", "Mekanika Fluida").put("dueAt", due ?: JSONObject.NULL)

    @Test
    fun keepsTasksAndRoundTrips() {
        val data = WidgetRules.from(payload(task(1), task(2, due = null)))
        assertNotNull(data)
        assertEquals(listOf(WidgetTask(1, "Laporan", "Mekanika Fluida", now + 3600), WidgetTask(2, "Laporan", "Mekanika Fluida", null)), data!!.tasks)
        assertEquals(data, WidgetRules.parse(WidgetRules.toJson(data)))
    }

    @Test
    fun dropsWhatIsNotATaskAndKeepsAtMostFive() {
        val data = WidgetRules.from(payload(task(1, title = "  "), task(2, due = -5), JSONObject().put("title", "x"), *(10L..20L).map { task(it) }.toTypedArray()))!!
        assertEquals((10L..14L).toList(), data.tasks.map { it.eventId })
        assertEquals(200, WidgetRules.from(payload(task(1, title = "x".repeat(500))))!!.tasks[0].title.length)
        assertNull(WidgetRules.from(JSONObject()))
        assertNull(WidgetRules.parse("not json"))
        assertNull(WidgetRules.parse(null))
    }

    @Test
    fun wordsFromTheAppWithIndonesianForWhatIsMissing() {
        val words = WidgetRules.from(payload(words = JSONObject().put("title", "Upcoming tasks").put("hours", "{n} h").put("days", "days without number")))!!.words
        assertEquals("Upcoming tasks", words.title)
        assertEquals("{n} h", words.hours)
        assertEquals(w.days, words.days)
        assertEquals(w.overdue, words.overdue)
    }

    @Test
    fun timeLeftRoundsDownAndNeverSaysZero() {
        assertEquals("Terlambat", WidgetRules.left(now - 1, now, w))
        assertEquals("1 mnt", WidgetRules.left(now + 10, now, w))
        assertEquals("59 mnt", WidgetRules.left(now + 3599, now, w))
        assertEquals("1 jam", WidgetRules.left(now + 3600, now, w))
        assertEquals("23 jam", WidgetRules.left(now + 86_399, now, w))
        assertEquals("3 hari", WidgetRules.left(now + 86_400 * 3 + 5, now, w))
        assertEquals("Tanpa tenggat", WidgetRules.left(null, now, w))
    }

    @Test
    fun urgencyMatchesCore() {
        assertEquals(WidgetUrgency.OVERDUE, WidgetRules.urgency(now - 1, now))
        assertEquals(WidgetUrgency.DAY, WidgetRules.urgency(now + 3600, now))
        assertEquals(WidgetUrgency.THREE_DAYS, WidgetRules.urgency(now + 86_400 * 2, now))
        assertEquals(WidgetUrgency.NORMAL, WidgetRules.urgency(now + 86_400 * 3, now))
        assertEquals(WidgetUrgency.NORMAL, WidgetRules.urgency(null, now))
    }

    private val makassar = java.time.ZoneId.of("Asia/Makassar")
    private val f = FocusWords.DEFAULT

    @Test
    fun keepsTheCourseColorAndTheFocusWords() {
        val focus = JSONObject().put("open", "Open").put("allClear", "All clear").put("locale", "en")
            .put("phrases", JSONObject().put("late.d.one", "{n} day late").put("late.d.other", "{n} days late").put("left.h.other", "no number"))
        val data = WidgetRules.from(payload(task(1).put("color", 3), task(2).put("color", 42)).put("focusWords", focus))!!
        assertEquals(listOf(3, 0), data.tasks.map { it.color })
        assertEquals("Open", data.focus.open)
        assertEquals("en", data.focus.locale)
        assertEquals("1 day late", data.focus.phrase(true, 'd', 1))
        assertEquals("9 days late", data.focus.phrase(true, 'd', 9))
        assertEquals("5 jam lagi", data.focus.phrase(false, 'h', 5))
        assertEquals(data, WidgetRules.parse(WidgetRules.toJson(data)))
        assertEquals(FocusWords.DEFAULT, WidgetRules.from(payload(task(1)))!!.focus)
    }

    @Test
    fun focusLineLikeTheApp() {
        // 1_800_000_000 is 15 Jan 2027, 16.00 in Makassar (UTC+8).
        assertEquals("45 menit lagi", WidgetRules.focusLeft(now + 45 * 60, now, makassar, f))
        assertEquals("5 jam lagi", WidgetRules.focusLeft(now + 5 * 3600 + 59, now, makassar, f))
        // 16.00 to 09.00 two days on: 41 hours, 2 calendar days.
        assertEquals("2 hari lagi", WidgetRules.focusLeft(now + 41 * 3600, now, makassar, f))
        assertEquals("terlambat 10 menit", WidgetRules.focusLeft(now - 600, now, makassar, f))
        assertEquals("terlambat 3 jam", WidgetRules.focusLeft(now - 3 * 3600, now, makassar, f))
        // Due yesterday 23.00, now 16.00: 17 hours late, one calendar day.
        assertEquals("terlambat 1 hari", WidgetRules.focusLeft(now - 17 * 3600, now, makassar, f))
        assertNull(WidgetRules.focusLeft(null, now, makassar, f))
    }

    @Test
    fun focusDateInTheAppsLanguage() {
        assertEquals("Fri, 15 Jan, 4:00 PM", WidgetRules.focusDate(now, makassar, "en"))
        assertEquals("Jum, 15 Jan, 16.00", WidgetRules.focusDate(now, makassar, "id"))
    }

    @Test
    fun focusDropsItsChipWhenSmall() {
        assertEquals(true, WidgetRules.focusFull(0))
        assertEquals(false, WidgetRules.focusFull(120))
        assertEquals(true, WidgetRules.focusFull(200))
    }

    @Test
    fun rowsFitTheHeight() {
        assertEquals(3, WidgetRules.rowsFor(0))
        assertEquals(1, WidgetRules.rowsFor(80))
        assertEquals(2, WidgetRules.rowsFor(150))
        assertEquals(5, WidgetRules.rowsFor(1000))
    }
}
