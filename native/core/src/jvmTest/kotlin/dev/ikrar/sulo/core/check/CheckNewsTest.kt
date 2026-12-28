package dev.ikrar.sulo.core.check

import dev.ikrar.sulo.core.html.messageText
import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.coreJson
import dev.ikrar.sulo.core.radar.isNewTaskActivity
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.write.updateWrites
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.encodeToString

private const val DAY = 86_400L

class CheckNewsTest {
    private suspend fun CheckWorld.kinds() = news().map { it.change.kind }
    private suspend fun CheckWorld.soon() { later(300); check() }
    private fun mark(world: CheckWorld, course: Long = 2) = world.course(course).marks.first()

    private fun note(id: Long, component: String, type: String, course: Long, url: String? = null) =
        """{"id":$id,"subject":"Pesan","component":"$component","eventtype":"$type","timecreated":5,"read":false,"contexturl":${url?.let { "\"https://sikola-v2.unhas.ac.id$it\"" }},"customdata":"{\"courseid\":$course}"}"""

    @Test
    fun oldGradesCommentsAndAnnouncementsAreNoNews() = inWorld({
        mark(this).apply { raw = 80.0; comment = "Bagus" }
        course(1).forums += Forum(15, posts = mutableListOf(1L to "Kontrak kuliah"))
        work[21] = Work(isHandedIn = true)
        work[31] = Work(isHandedIn = true, isGroup = true)
    }) {
        soon()
        assertEquals(emptyList(), news())
    }

    @Test
    fun aGradeIsToldOnceAndNeverWithItsMark() = inWorld {
        mark(this).apply { raw = 87.5; at = serverNow }
        soon(); soon()
        val news = news().single()
        assertEquals(listOf(ChangeKind.GRADE, 2L, 21L, "Tugas", true), news.change.run { listOf(kind, courseId, cmId, name, news.notify) })
        assertFalse("87" in coreJson.encodeToString(news))
        later(DAY)
        mark(this).apply { raw = 91.0; at = serverNow }
        soon(); soon()
        assertEquals(listOf(ChangeKind.GRADE_CHANGED, ChangeKind.GRADE), kinds())
        later(DAY)
        mark(this).apply { raw = 87.5; at = serverNow }
        soon()
        assertEquals(listOf(ChangeKind.GRADE_CHANGED, ChangeKind.GRADE_CHANGED, ChangeKind.GRADE), kinds())
    }

    /** SIKOLA marks the change while the lecturer still hides the grade: saying so would give it away. */
    @Test
    fun aHiddenGradeIsNewsOnlyWhenItIsShown() = inWorld {
        mark(this).apply { raw = 87.5; at = serverNow; isHidden = true; comment = "Bagus" }
        soon()
        assertEquals(emptyList(), news())
        mark(this).isHidden = false
        later(300)
        check(CheckCause.OPENED)
        assertEquals(listOf(ChangeKind.GRADE), kinds())
        mark(this).isHidden = true
        later(300)
        check(CheckCause.OPENED)
        assertEquals(1, news().size, "taking it back is no news")
    }

    @Test
    fun aMarkOfChangeWithoutAnotherGradeIsNoNews() = inWorld({ mark(this).raw = 80.0 }) {
        mark(this).at = serverNow
        soon()
        assertEquals(listOf(2L), gradesAsked)
        assertEquals(emptyList(), news())
    }

    @Test
    fun aCommentIsAFactWithoutItsWords() = inWorld({ mark(this).raw = 80.0 }) {
        mark(this).apply { comment = "<p>JEBAKAN komentar</p>"; at = serverNow }
        soon(); soon()
        assertEquals(listOf(ChangeKind.COMMENT), kinds())
        mark(this, 1).apply { comment = "<p>&nbsp;</p>"; at = serverNow }
        soon()
        assertEquals(1, news().size, "an empty one is none")
    }

    /** Typed straight into the grade book: it has no activity, so SIKOLA never marks it. */
    @Test
    fun aGradeWithoutAnActivityIsFoundByTheWholeComparison() = inWorld {
        course(1).marks += Mark(900, 70.0, row = """"itemtype":"manual","itemmodule":null,"cmid":null""")
        course(1).marks += Mark(901, 60.0, row = """"itemtype":"category","itemmodule":null""")
        course(1).marks += Mark(902, 50.0, row = """"itemtype":"mod","itemmodule":"attendance","itemnumber":0,"cmid":16""")
        soon()
        assertEquals(emptyList(), news())
        later(300)
        check(CheckCause.OPENED)
        assertEquals(listOf<Any?>("900", null, null), news().single().change.run { listOf(key, cmId, url) })
    }

    @Test
    fun workThatIsGivenBackIsNews() = inWorld({ work[21] = Work() }) {
        work.getValue(21).apply { isHandedIn = true; at = serverNow }
        soon()
        assertEquals(emptyList(), news())
        repeat(2) {
            later(DAY)
            work.getValue(21).apply { isHandedIn = false; at = serverNow }
            soon(); soon()
            assertEquals(it + 1, news().size)
            work.getValue(21).apply { isHandedIn = true; at = serverNow }
            soon()
        }
        assertEquals(listOf(ChangeKind.RETURNED, ChangeKind.RETURNED), kinds())
        assertEquals(21L, news().first().change.cmId)
    }

    /** An opening reads every course whole, but only the marks say that this moved. */
    @Test
    fun openingSuloFindsItToo() = inWorld({ work[21] = Work(); course(1).forums += Forum(15) }) {
        work.getValue(21).apply { isHandedIn = true; at = serverNow }
        soon()
        work.getValue(21).apply { isHandedIn = false; at = serverNow }
        course(1).forums.single().apply { posts += 2L to "Kelas daring"; at = serverNow }
        later(300)
        check(CheckCause.OPENED)
        assertEquals(setOf(ChangeKind.RETURNED, ChangeKind.ANNOUNCEMENT), kinds().toSet())
    }

    @Test
    fun whatTheStudentDoesAloneIsNoNews() = inWorld({ work[21] = Work(hasOwnTick = true) }) {
        // Ticked off by hand, and back again.
        work.getValue(21).apply { isHandedIn = true; tickedAt = serverNow }
        soon()
        work.getValue(21).apply { isHandedIn = false; tickedAt = serverNow }
        soon()
        // Handed in, and taken back in Sulo.
        work.getValue(21).apply { isHandedIn = true; at = serverNow }
        soon()
        updateWrites(sikola.store, 7) { it.copy(takenBack = mapOf("21" to sikola.clock.now)) }
        work.getValue(21).apply { isHandedIn = false; at = serverNow }
        soon()
        assertEquals(emptyList(), news())
    }

    @Test
    fun theGroupHandingInIsNewsWithoutAName() = inWorld({ work[21] = Work(isGroup = true); work[31] = Work() }) {
        // Moodle writes the hand-in down for everyone in the group: the student has the mark of it too.
        for (one in work.values) one.apply { isHandedIn = true; at = serverNow }
        soon()
        assertEquals(1, sikola.sent.size, "nothing more is asked for it")
        soon()
        assertEquals(listOf<Any?>(ChangeKind.GROUP_HANDED_IN, 21L), news().single().change.run { listOf(kind, cmId) })
        later(DAY)
        work.getValue(21).isHandedIn = false
        soon()
        assertEquals(listOf(ChangeKind.RETURNED, ChangeKind.GROUP_HANDED_IN), kinds())
    }

    @Test
    fun completionThatFollowsTheGroupIsNoTick() = inWorld({ work[21] = Work(isGroup = true); work[31] = Work(isGroup = true, hasOwnTick = true) }) {
        for (one in work.values) one.apply { isHandedIn = true; tickedAt = serverNow }
        soon()
        assertEquals(listOf(21L), news().map { it.change.cmId })
    }

    @Test
    fun theStudentHandingInForTheGroupIsNoNews() = inWorld({ work[21] = Work(isGroup = true) }) {
        updateWrites(sikola.store, 7) { it.copy(handedIn = mapOf("21" to sikola.clock.now)) }
        work.getValue(21).apply { isHandedIn = true; at = serverNow }
        soon()
        assertEquals(emptyList(), news())
        // Given back, and then the others handed it in: the earlier time says nothing about that.
        later(DAY)
        work.getValue(21).isHandedIn = false
        soon()
        work.getValue(21).apply { isHandedIn = true; at = serverNow }
        soon()
        assertEquals(setOf(ChangeKind.RETURNED, ChangeKind.GROUP_HANDED_IN), kinds().toSet())
    }

    /** One thing the lecturer did: the comment says why it is given back. */
    @Test
    fun aCommentWithWorkThatIsGivenBackIsOneNews() = inWorld({ work[21] = Work() }) {
        work.getValue(21).apply { isHandedIn = true; at = serverNow }
        soon()
        work.getValue(21).apply { isHandedIn = false; at = serverNow }
        mark(this).apply { comment = "JEBAKAN perbaiki"; at = serverNow }
        soon(); soon()
        assertEquals(listOf(ChangeKind.RETURNED), kinds())
    }

    @Test
    fun anAnnouncementIsReadWhole() = inWorld({ course(1).forums += Forum(15, posts = mutableListOf(1L to "Kontrak kuliah")) }) {
        course(1).forums.single().apply { posts += 2L to "Kelas daring"; at = serverNow }
        notifications += note(50, "mod_forum", "posts", 1, "/mod/forum/discuss.php?d=2#p9")
        soon(); soon()
        val news = news().single()
        val expected = listOf(ChangeKind.ANNOUNCEMENT, "Kelas daring", "Dosen Contoh", "Kelas pindah.\nRuang 204", 50L)
        assertEquals(expected, news.change.run { listOf(kind, name, author, body, notification?.id) })
    }

    /** The world fails the test when Sulo asks for the discussions of such a forum. */
    @Test
    fun whatStudentsWriteIsNeverRead() = inWorld({ course(1).forums += Forum(15, "general", posts = mutableListOf(1L to "JEBAKAN tanya")) }) {
        course(1).forums.single().at = serverNow
        notifications += note(50, "mod_forum", "posts", 1, "/mod/forum/discuss.php?d=1")
        soon()
        later(300)
        check(CheckCause.OPENED)
        assertEquals(emptyList(), news())
    }

    @Test
    fun aForumThatAsksForWorkIsATask() = inWorld {
        val settings = listOf(""","grade_forum":100""", ""","completionreplies":2""", ""","assessed":1""", "")
        settings.forEachIndexed { index, setting ->
            val id = 15L + index
            course(1).modules += Module(id, "Forum $id", changedAt = serverNow, type = "forum", isComplete = true)
            course(1).forums += Forum(id, "general", setting)
        }
        soon()
        assertEquals(mapOf(15L to true, 16L to true, 17L to true, 18L to false), news().associate { it.change.cmId!! to isNewTaskActivity(it.change) })
        val forums = readUser(sikola.store, 7, UserKeys.newsNotes).forums
        assertEquals(listOf("16"), forums.filterValues { it.isAnswered }.keys.toList(), "opening a forum is no answer")
    }

    @Test
    fun sikolasOwnWordIsNeverToldTwice() = inWorld {
        mark(this).apply { raw = 87.5; at = serverNow }
        notifications += note(50, "mod_assign", "assign_notification", 2, "/mod/assign/view.php?id=21")
        notifications += note(51, "moodle", "newlogin", 2)
        notifications += note(52, "moodle", "coursecontentupdated", 3)
        soon()
        val news = news().single()
        assertEquals(listOf<Any?>(ChangeKind.GRADE, 50L), listOf(news.change.kind, news.change.notification?.id))
    }

    /** When SIKOLA refuses the grades, its own notification is all there is; the grade itself comes later. */
    @Test
    fun aGradeKnownFromSikolaIsNotToldAgain() = inWorld {
        course(2).refuses["gradereport_user_get_grade_items"] = "dberror"
        mark(this).apply { raw = 87.5; at = serverNow }
        notifications += note(50, "mod_assign", "assign_notification", 2, "/mod/assign/view.php?id=21")
        soon()
        assertEquals(listOf(ChangeKind.GRADE_FEEDBACK), kinds())
        course(2).refuses.clear()
        later(DAY)
        check()
        assertEquals(listOf(ChangeKind.GRADE_FEEDBACK), kinds())
    }

    @Test
    fun aCourseFollowedAgainStartsInSilence() = inWorld({ course(3).forums += Forum(35) }) {
        follow(1, 2)
        repeat(10) { later(DAY); check() }
        course(3).modules += Module(36, "Materi lama", changedAt = serverNow)
        mark(this, 3).apply { raw = 87.5; at = serverNow }
        course(3).forums.single().apply { posts += 2L to "Kelas daring"; at = serverNow }
        follow(1, 2, 3)
        soon()
        assertTrue(3L in contentsAsked && 3L in gradesAsked)
        assertEquals(emptyList(), news())
        course(3).modules += Module(37, "Materi baru", changedAt = serverNow)
        soon()
        assertEquals(listOf(37L), news().map { it.change.cmId })
    }

    /** All courses wait equally long then, so nothing is thrown away. */
    @Test
    fun aPhoneThatWasOffForTenDaysStillTells() = inWorld {
        course(3).modules += Module(36, "Materi baru", changedAt = serverNow)
        later(10 * DAY)
        check()
        assertEquals(listOf(36L), news().map { it.change.cmId })
    }

    @Test
    fun anAnnouncementThatIsNeverReachedIsAskedAgain() = inWorld({ course(1).forums += Forum(15) }) {
        course(1).forums.single().apply { posts += 2L to "Kelas daring"; at = serverNow }
        // Longer than the times overlap: only a mark that stayed behind asks about it again.
        later(1200)
        sikola.broken = { if ("forum_discussions" in it.body.orEmpty()) HttpReply(HttpReplyKind.ANSWER, 503) else null }
        check()
        sikola.broken = { null }
        later(3 * 3600)
        check()
        assertEquals(listOf(ChangeKind.ANNOUNCEMENT), kinds())
    }

    @Test
    fun aMessageBecomesPlainText() {
        assertEquals("Satu\nDua & tiga\nempat", messageText("<h3>Satu</h3><style>p{}</style><p>Dua &amp;\n tiga<br/>empat</p><script>jahat()"))
        assertEquals("a pre b", messageText("a <pre>pre</pre> b"))
    }

    @Test
    fun newsIsStoredAsItIs() {
        val change = Change(ChangeKind.ANNOUNCEMENT, 1, 2, key = "3", author = "Dosen", body = "Isi", isTask = null)
        assertEquals(change, coreJson.decodeFromString(coreJson.encodeToString(change)))
    }
}
