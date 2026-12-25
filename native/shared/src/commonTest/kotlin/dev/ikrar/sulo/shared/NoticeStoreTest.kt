package dev.ikrar.sulo.shared

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class NoticeStoreTest {
    private val zone = TimeZone.of("Asia/Makassar")
    private fun at(text: String) = LocalDateTime.parse(text).toInstant(zone).epochSeconds
    private var now = at("2026-11-16T12:25")
    private val clock = SuloClock { now }

    private val fluid = Course("1", "Mekanika Fluida", slots = listOf(ClassSlot(0, 13 * 60, 14 * 60 + 40, "Ruang 105")))
    private fun message(id: String, level: BroadcastLevel, action: BroadcastAction = BroadcastAction.NONE) =
        Broadcast(id, level, "Judul $id", "Baris $id", "Satu.\n\nDua.", at("2026-11-16T09:24"), at("2026-11-17T09:00"), action)
    private val info = message("info", BroadcastLevel.INFO)
    private val down = message("down", BroadcastLevel.TROUBLE, BroadcastAction.OPEN_SIKOLA)
    private val important = message("important", BroadcastLevel.IMPORTANT, BroadcastAction.OPEN_UPDATE)
    private val newer = NewVersion("2.1", 20_100, "Lebih lancar.", link = "https://github.com/Ikrar06/sulo/releases")
    private val limited = newer.copy(required = true, requiredFrom = at("2026-11-20T00:00"))

    private class World(val notices: NoticeStore, val news: NewsStore, val today: TodayStore)

    private fun TestScope.world(facts: NoticeFacts, phone: PhoneKind = PhoneKind.ANDROID, memory: NoticeMemory = NoticeMemory()): World {
        val tasks = TaskListStore(clock, zone, emptyList(), backgroundScope, readAt = at("2026-11-15T21:10"))
        val courses = CourseStore(tasks, { _, _ -> true }, clock, zone, listOf(fluid), backgroundScope)
        val calendar = CalendarStore(tasks, courses, clock, zone, null, emptyList(), now, backgroundScope)
        val news = NewsStore(tasks, courses, clock, zone, emptyList(), backgroundScope)
        val notices = NoticeStore(tasks, news, phone, clock, zone, backgroundScope, facts, memory)
        return World(notices, news, TodayStore(tasks, courses, calendar, clock, zone, StudyFacts(neosiaAt = now), backgroundScope, news, notices = notices))
    }

    private fun NoticeStore.tap(label: String) = press(assertNotNull(current().sheet).buttons.first { it.label == label })

    @Test
    fun eachTroubleSaysWhatItIsAndKeepsTheData() = runTest {
        fun card(kind: TroubleKind) = assertNotNull(world(NoticeFacts(Trouble(kind))).notices.current().trouble)
        assertEquals("Data terakhirmu dari kemarin pukul 21.10", card(TroubleKind.OFFLINE).line)
        assertEquals(NoticeAct.OPEN_SIKOLA, card(TroubleKind.NEEDS_SIKOLA).notice?.act)
        assertEquals("Sulo istirahat sampai besok", card(TroubleKind.RESTING).title)
        assertEquals("Sulo mencoba lagi nanti", card(TroubleKind.UNREACHABLE).line)
        assertEquals("Sedang dibenahi.", world(NoticeFacts(Trouble(TroubleKind.STOPPED, "Sedang dibenahi."))).notices.current().trouble?.line)
    }

    @Test
    fun anEndedSessionComesBeforeWhatTheReadSaid() = runTest {
        val w = world(NoticeFacts(Trouble(TroubleKind.OFFLINE)))
        w.notices.session(true)
        assertEquals(NoticeAct.SIGN_IN, w.notices.current().trouble?.notice?.act)
        w.notices.load(NoticeFacts(Trouble(TroubleKind.STOPPED)))
        assertEquals("Sulo sedang dihentikan", w.notices.current().trouble?.title)
        w.notices.load(NoticeFacts())
        w.notices.session(false)
        assertNull(w.notices.current().trouble)
    }

    @Test
    fun troubleTakesTheCardButNotFromARunningClass() = runTest {
        val w = world(NoticeFacts(Trouble(TroubleKind.OFFLINE), listOf(info)))
        assertEquals("Tidak ada koneksi", w.today.current().card?.title)
        assertEquals("info", w.today.current().notice?.id)
        now = at("2026-11-16T13:30")
        w.today.look()
        assertEquals(TodayIcon.ATTENDANCE, w.today.current().card?.icon)
        assertEquals("Tidak ada koneksi", w.today.current().notice?.title)
    }

    @Test
    fun theReasonIsToldOnce() = runTest {
        val s = world(NoticeFacts(Trouble(TroubleKind.UNREACHABLE), listOf(down))).notices.current()
        assertEquals("Baca penjelasan dari Sulo", s.trouble?.line)
        assertEquals("down", s.trouble?.open?.target)
        assertNull(s.row)
        assertEquals("down", world(NoticeFacts(Trouble(TroubleKind.OFFLINE), listOf(down))).notices.current().row?.id, "another trouble does not lead there")
    }

    @Test
    fun oneRowInAFixedOrder() = runTest {
        fun row(vararg messages: Broadcast, version: NewVersion? = null, courses: Int = 0, asks: Boolean = false) =
            world(NoticeFacts(null, messages.toList(), version, courses, asks)).notices.current().row?.id
        assertEquals("version", row(info, down, important, version = limited))
        assertEquals("important", row(info, down, important, version = newer))
        assertEquals("down", row(info, down, version = newer))
        assertEquals("info", row(info, version = newer))
        assertEquals("version", row(version = newer, courses = 3, asks = true))
        assertEquals("courses", row(courses = 3, asks = true))
        assertEquals("ask", row(asks = true))
        assertNull(world(NoticeFacts(Trouble(TroubleKind.OFFLINE), asks = true)).notices.current().row, "nobody is asked while something is wrong")
    }

    @Test
    fun aClosedMessageIsReadInKabarUntilItEnds() = runTest {
        val w = world(NoticeFacts(broadcasts = listOf(down)))
        val row = assertNotNull(w.notices.current().row)
        w.notices.press(assertNotNull(row.open))
        val sheet = assertNotNull(w.notices.current().sheet)
        assertEquals("Pesan dari Sulo, hari ini pukul 09.24", sheet.line)
        assertEquals(listOf("Satu.", "Dua."), sheet.body)
        assertEquals(listOf("Buka SIKOLA", "Tutup pesan ini"), sheet.buttons.map { it.label })
        w.notices.tap("Tutup pesan ini")
        assertNull(w.notices.current().sheet)
        assertNull(w.notices.current().row)
        assertEquals(listOf("Judul down" to false), w.news.current().sections.flatMap { it.rows }.map { it.title to it.unread })
        assertFalse(w.news.hasUnread())
        now = down.end
        w.news.look()
        assertTrue(w.news.current().sections.isEmpty())
    }

    @Test
    fun hariIniFollowsByItself() = runTest {
        val w = world(NoticeFacts(broadcasts = listOf(down)))
        runCurrent()
        val row = assertNotNull(w.today.current().notice)
        w.notices.closeRow(row)
        runCurrent()
        assertNull(w.today.current().notice)
    }

    @Test
    fun anImportantOneStaysUntilItEnds() = runTest {
        val w = world(NoticeFacts(broadcasts = listOf(important)))
        val row = assertNotNull(w.notices.current().row)
        assertFalse(row.closes)
        w.notices.press(assertNotNull(row.open))
        assertEquals(listOf("Tutup"), w.notices.current().sheet?.buttons?.map { it.label }, "no newer version, so no button for one")
        w.notices.tap("Tutup")
        assertEquals("important", w.notices.current().row?.id)
        now = important.end
        w.notices.look()
        assertNull(w.notices.current().row)
    }

    @Test
    fun anOptionalVersionWaitsThreeDaysButStaysOnTheAboutPage() = runTest {
        val w = world(NoticeFacts(version = newer))
        w.notices.press(assertNotNull(w.notices.current().row?.open))
        assertEquals("Sulo 2.1 tersedia", w.notices.current().sheet?.title)
        w.notices.tap("Nanti saja")
        assertNull(w.notices.current().row)
        assertEquals("Sulo 2.1 sudah tersedia", w.notices.current().newer?.line)
        now += 3 * 86_400 - 1
        w.notices.look()
        assertNull(w.notices.current().row)
        now += 1
        w.notices.look()
        assertEquals("version", w.notices.current().row?.id)
        w.notices.press(NoticeButton("", NoticeAct.LATER, "version"))
        w.notices.load(NoticeFacts(version = newer.copy(name = "2.2", code = 20_200)))
        assertEquals("version", w.notices.current().row?.id, "a still newer one is told at once")
    }

    @Test
    fun aLimitNamesItsDayAndCannotBePutOff() = runTest {
        val w = world(NoticeFacts(version = limited))
        assertEquals("Masih bisa dipakai sampai Kamis", w.notices.current().row?.line)
        w.notices.press(assertNotNull(w.notices.current().row?.open))
        val sheet = assertNotNull(w.notices.current().sheet)
        assertEquals("Perbarui sebelum Jumat", sheet.title)
        assertEquals(listOf("Unduh versi baru", "Tutup"), sheet.buttons.map { it.label })
        assertNull(w.notices.current().gate)
        now = at("2026-11-20T00:00")
        w.notices.look()
        assertNotNull(w.notices.current().gate)
    }

    @Test
    fun theGateOpensToTheLastDataOnlyWhenAllowed() = runTest {
        val shut = world(NoticeFacts(version = newer.copy(required = true)))
        assertEquals(listOf("Unduh versi baru", "Lihat yang baru"), shut.notices.current().gate?.buttons?.map { it.label })
        shut.notices.press(NoticeButton("", NoticeAct.READ_ONLY))
        assertNotNull(shut.notices.current().gate)
        val w = world(NoticeFacts(version = newer.copy(required = true, readOnlyAllowed = true)), PhoneKind.IPHONE)
        val gate = assertNotNull(w.notices.current().gate)
        assertEquals("Versi ini sudah berhenti membaca SIKOLA. Datamu tetap ada di iPhone ini.", gate.line)
        assertEquals(listOf("Kirim tautan ke laptop", "Lihat caranya", "Lihat data terakhir"), gate.buttons.map { it.label })
        w.notices.press(gate.buttons.last())
        assertNull(w.notices.current().gate)
        assertEquals("Ini data terakhirmu, 15 November", w.today.also { it.look() }.current().card?.line)
        w.notices.press(assertNotNull(w.today.current().card?.open))
        assertNotNull(w.notices.current().gate)
    }

    @Test
    fun theQuestionComesAtMostTwice() = runTest {
        val w = world(NoticeFacts(asks = true))
        w.notices.closeRow(assertNotNull(w.notices.current().row))
        assertNull(w.notices.current().row)
        now += 3 * 86_400
        w.notices.look()
        w.notices.closeRow(assertNotNull(w.notices.current().row))
        now += 30 * 86_400
        w.notices.look()
        assertNull(w.notices.current().row)
    }

    @Test
    fun whatIsNewIsShownOnce() = runTest {
        val w = world(NoticeFacts(), memory = NoticeMemory(whatsNewSeen = false))
        assertEquals(3, w.notices.current().sheet?.things?.size)
        w.notices.leave()
        assertNull(w.notices.current().sheet)
        assertTrue(w.notices.memory.whatsNewSeen)
    }

    @Test
    fun leavingSuloForgetsWhatWasClosed() = runTest {
        val w = world(NoticeFacts(Trouble(TroubleKind.OFFLINE), listOf(info)))
        w.notices.closeRow(assertNotNull(w.notices.current().row))
        w.notices.forget()
        runCurrent()
        assertNull(w.notices.current().trouble)
        assertTrue(w.news.current().sections.isEmpty())
        assertEquals("info", w.notices.current().row?.id)
    }
}
