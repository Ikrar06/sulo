package dev.ikrar.sulo.shared

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TaskDetailTest {
    private val zone = TimeZone.of("Asia/Makassar")
    private fun at(text: String) = LocalDateTime.parse(text).toInstant(zone).epochSeconds

    /** A Monday. */
    private val now = at("2026-11-16T17:38")
    private val today = SuloTask("today", "Laporan", "Fluida", at("2026-11-16T20:50"))

    private fun TestScope.store(vararg tasks: SuloTask) = TaskListStore({ now }, zone, tasks.toList(), backgroundScope)
    private fun detail(task: SuloTask) = detailOf(task, now, zone, submitOn = true)
    private fun SuloTask.facts() = detail(this).figures.map { "${it.label}: ${it.value}" }

    @Test
    fun figuresSayWhatStillMatters() {
        assertEquals(listOf("Sisa waktu: 3 jam", "Tenggat: 20.50", "Status: Belum terkumpul"), today.facts())
        assertEquals("", detail(today).dueLine)
        val late = today.copy(dueAt = at("2026-11-14T17:00"))
        assertEquals("Terlambat: 2 hari", late.facts().first())
        assertEquals("Sabtu, 14 November pukul 17.00", detail(late).dueLine)
        assertEquals(listOf("Tenggat: 14 November", "Status: Selesai"), late.copy(done = true).facts())
        val graded = late.copy(done = true, handedInAt = at("2026-11-09T10:00"), grade = "85,5 / 100")
        assertEquals(listOf("Terkumpul: 9 November", "Status: Sudah dinilai"), graded.facts())
        assertEquals(listOf("Tenggat: Belum ada", "Status: Belum selesai"), today.copy(dueAt = null, handIn = HandIn.ON_SIKOLA).facts())
    }

    @Test
    fun buttonsFollowWhereATaskIsHandedIn() {
        assertEquals(MainAction.SUBMIT, detail(today).main)
        assertEquals(listOf(TaskAction.OPEN_SIKOLA, TaskAction.CALENDAR, TaskAction.SNOOZE), detail(today).menu)
        assertEquals(MainAction.HAND_IN_ON_SIKOLA, detail(today.copy(handIn = HandIn.ON_SIKOLA)).main)
        val finished = detail(today.copy(done = true))
        assertEquals(MainAction.OPEN_ON_SIKOLA, finished.main)
        assertEquals(listOf(TaskAction.OPEN_SIKOLA), finished.menu)
        assertNull(finished.reminder)
        val own = detail(today.copy(handIn = HandIn.NOWHERE))
        assertEquals(MainAction.ONLY_TICK, own.main)
        assertEquals(TaskAction.EDIT, own.menu.first())
    }

    @Test
    fun theReminderCardNamesTheNextOne() {
        assertEquals(TaskCard("3 jam sebelum tenggat", "Hari ini, 17.50", "Ubah"), detail(today).reminder)
        val friday = today.copy(dueAt = at("2026-11-20T16:00"))
        assertEquals(TaskCard("3 hari sebelum tenggat", "Besok, 16.00", "Ubah"), detail(friday).reminder)
        val snoozed = friday.copy(snoozedUntil = at("2026-11-18T07:00"))
        assertEquals(TaskCard("Pengingat ditunda", "Rabu, 07.00", "Ubah"), detail(snoozed).reminder)
        assertTrue(detail(snoozed).snoozed)
        val near = today.copy(dueAt = now + 1_800)
        assertEquals(TaskCard("Tidak ada pengingat lagi", "Tenggatnya sudah dekat", ""), detail(near).reminder)
        assertFalse(TaskAction.SNOOZE in detail(near).menu)
        assertNull(detail(today.copy(dueAt = now - 60)).reminder)
    }

    @Test
    fun remindersKeepTheNightQuietExceptTheLast() {
        // One day before 23.30 is 23.30: it waits for the morning.
        assertEquals(Reminder(at("2026-11-17T06:00"), 86_400), nextReminder(at("2026-11-17T23:30"), null, now, zone))
        // Three hours before 02.00 is 23.00, and it still comes.
        assertEquals(Reminder(at("2026-11-16T23:00"), 10_800), nextReminder(at("2026-11-17T02:00"), null, now, zone))
    }

    @Test
    fun onlySnoozesThatWouldStillBeRemindedAreOffered() {
        assertEquals(listOf("1 jam lagi, 18.38", "3 jam lagi, 20.38"), snoozeOptions(today.due!!, now, zone).map { it.label })
        assertEquals("Besok pagi, 07.00", snoozeOptions(at("2026-11-18T12:00"), now, zone).last().label)
        assertEquals(emptyList(), snoozeOptions(now + 1_800, now, zone))
    }

    @Test
    fun aPersonalDeadlineCountsOnlyWhereTheLecturerGaveNone() = runTest {
        val s = store(today, today.copy(id = "free", dueAt = null))
        assertNull(s.detail("today")?.personalDue)
        assertEquals("Pasang", s.detail("free")?.personalDue?.button)
        s.setPersonalDue("free", at("2026-11-18T16:00"))
        assertEquals("Rabu, 18 Nov, 16.00", s.detail("free")?.personalDue?.title)
        assertEquals(TaskGroup.THIS_WEEK, s.state.value.sections.last().group)
        s.setPersonalDue("free", null)
        assertEquals(TaskGroup.NO_DUE_DATE, s.state.value.sections.last().group)
    }

    @Test
    fun aStepOrANoteAlwaysReachesTheScreen() = runTest {
        val s = store(today)
        val before = s.state.value
        s.addStep("today", "  Buat grafik ")
        assertNotEquals(before, s.state.value)
        s.addStep("today", "   ")
        val step = s.detail("today")!!.steps.single()
        assertEquals("Buat grafik", step.text)
        val untouched = s.state.value
        s.toggleStep("today", step.id)
        assertNotEquals(untouched, s.state.value)
        assertEquals("1 dari 1", s.detail("today")?.stepCount)
        s.removeStep("today", step.id)
        assertEquals("", s.detail("today")?.stepCount)
        s.setNote("today", "x".repeat(Limits.NOTE + 5))
        assertEquals(Limits.NOTE, s.detail("today")?.note?.length)
        repeat(Limits.STEPS + 1) { s.addStep("today", "Langkah $it") }
        assertEquals(Limits.STEPS, s.detail("today")?.steps?.map { it.id }?.toSet()?.size)
        assertFalse(s.detail("today")!!.canAddStep)
    }

    @Test
    fun ownTasksAreAddedChangedAndRemoved() = runTest {
        val s = store(today)
        s.saveOwn(null, OwnTaskDraft("   "))
        assertEquals(1, s.state.value.openCount)
        s.saveOwn(null, OwnTaskDraft("  Presentasi   kelompok ", "", at("2026-11-22T19:00")))
        assertEquals("Tugas ditambahkan", s.state.value.notice)
        assertFalse(s.state.value.canUndo)
        val row = s.state.value.sections.last().rows.single()
        assertEquals("Presentasi kelompok" to "Tugas sendiri", row.name to row.course)
        assertEquals("", s.draft(row.id).course)
        s.saveOwn(row.id, s.draft(row.id).copy(course = "Fluida", dueAt = null))
        assertEquals("Fluida", s.detail(row.id)?.course)
        s.saveOwn("today", OwnTaskDraft("Bukan milikku"))
        s.removeOwn("today")
        assertEquals("Laporan", s.detail("today")?.name)
        s.removeOwn(row.id)
        assertNull(s.detail(row.id))
        advanceTimeBy(TaskListStore.UNDO_MS + 1)
        assertEquals("", s.state.value.notice)
    }

    @Test
    fun theCalendarEventCarriesNothingPrivate() {
        val link = "https://sikola-v2.unhas.ac.id/mod/assign/view.php"
        val event = calendarEvent(today.copy(link = "$link?sesskey=rahasia&id=12&token=x"))!!
        assertEquals("$link?id=12", event.link)
        assertEquals("Laporan (Fluida)", event.title)
        assertEquals(1_800, event.endAt - event.startAt)
        assertTrue("text=Laporan%20%28Fluida%29&dates=20261116T122000Z%2F20261116T125000Z" in event.google, event.google)
        assertEquals("", cleanTaskLink("https://contoh.test/mod/assign/view.php?id=12"))
        assertEquals("", cleanTaskLink("https://sikola-v2.unhas.ac.id/mod/forum/view.php?id=12"))
        assertEquals("Tugas sendiri.", calendarEvent(today.copy(course = Texts.OWN_COURSE, handIn = HandIn.NOWHERE))?.notes)
        assertNull(calendarEvent(today.copy(dueAt = null)))
    }

    @Test
    fun pickersAndMomentsAgree() {
        val moment = at("2026-11-22T19:00")
        assertEquals(moment, Deadlines.at(Deadlines.dayOf(moment, zone), Deadlines.minuteOf(moment, zone), zone))
        assertEquals("Minggu, 22 Nov", dayLabel(moment, zone))
        assertEquals("Tenggatnya hari ini, 20.50. Ingatkan lagi kapan?", Texts.snoozeQuestion(momentLabel(today.due!!, now, zone)))
    }
}
