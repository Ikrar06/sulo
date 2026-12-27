package dev.ikrar.sulo.core.check

import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.SkipReason
import dev.ikrar.sulo.core.model.SyncResult
import dev.ikrar.sulo.core.platform.coreJson
import dev.ikrar.sulo.core.request.NativeLimits
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.tasks.GradeKind
import dev.ikrar.sulo.core.token.needsSignIn
import dev.ikrar.sulo.core.view.StatusLine
import dev.ikrar.sulo.core.view.readStatusLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString

private const val HALF_DAY = 12 * 3600L

class CheckRunTest {
    private fun world(test: suspend CheckWorld.() -> Unit): Unit = runBlocking {
        with(CheckWorld()) {
            // The user follows all three.
            sikola.tokens.obtain()
            check()
            val all = readUser(sikola.store, 7, UserKeys.courses).map { it.copy(activePin = true) }
            sikola.store.set("u:7:courses", coreJson.encodeToString(all))
            later(3600)
            check(check(CheckCause.OPENED).status == SyncResult.OK)
            sikola.endWeb()
            later(3600)
            test()
            sikola.assertNothingLeaked(news())
        }
    }

    @Test
    fun theFirstLookIsOnlyABaseline() = world {
        assertEquals(emptyList(), news())
        assertEquals(setOf("1", "2", "3"), readUser(sikola.store, 7, UserKeys.snapshots).keys)
        assertEquals(setOf("1", "2", "3"), readUser(sikola.store, 7, UserKeys.checks).courses.keys)
    }

    @Test
    fun aQuietCheckIsOneRequest() = world {
        assertEquals(SyncResult.OK, check().status)
        assertEquals(1, sikola.sent.size)
        assertEquals(listOf(1L, 2L, 3L), askedAbout("core_course_get_updates_since"))
        assertEquals(emptyList(), contentsAsked + gradesAsked)
    }

    @Test
    fun onlyTheCourseThatChangedIsRead() = world {
        course(2).modules += Module(25, "Materi baru", changedAt = serverNow)
        later(300)
        check()
        assertEquals(listOf(2L), contentsAsked)
        assertEquals(listOf(25L), news().map { it.change.cmId })
        assertEquals("Pekan 1", readUser(sikola.store, 7, UserKeys.snapshots).getValue("2").items.getValue("25").section)
        // The same mark is still in the next answer, because the times overlap.
        later(300)
        check()
        assertEquals(emptyList(), contentsAsked)
        assertEquals(1, news().size)
    }

    /** Moodle marks no change when a lecturer shows what was hidden. */
    @Test
    fun whatWasHiddenBeforeIsFoundByTheWholeComparison() = world {
        course(1).modules += Module(15, "Dulu tersembunyi", changedAt = 5)
        check()
        assertEquals(emptyList(), news())
        later(300)
        check(CheckCause.OPENED)
        assertEquals(listOf(1L, 2L, 3L), contentsAsked.sorted())
        assertEquals(listOf(15L), news().map { it.change.cmId })
    }

    @Test
    fun everythingIsComparedTwiceADay() = world {
        later(HALF_DAY)
        check()
        assertEquals(3, contentsAsked.size)
        assertEquals(3, gradesAsked.size)
        later(300)
        check()
        assertEquals(0, contentsAsked.size)
    }

    @Test
    fun aCourseThatFailsKeepsItsDataAndIsAskedAgain() = world {
        val before = readUser(sikola.store, 7, UserKeys.snapshots).getValue("2")
        course(2).modules += Module(25, "Materi baru", changedAt = serverNow)
        course(3).modules += Module(35, "Materi lain", changedAt = serverNow)
        course(2).refuses["core_course_get_contents"] = "dberror"
        later(300)
        assertEquals(SyncResult.OK, check().status)
        assertEquals(before, readUser(sikola.store, 7, UserKeys.snapshots).getValue("2"))
        assertEquals(listOf(35L), news().map { it.change.cmId }, "a failure in one course never holds the next one")
        course(2).refuses.clear()
        // Long after the mark of change: it was never taken as seen.
        later(2 * 3600)
        check()
        assertEquals(listOf(25L, 35L), news().mapNotNull { it.change.cmId }.sorted())
    }

    @Test
    fun aCourseThatIsClosedIsLeftAloneForADay() = world {
        course(1).refuses += mapOf("core_course_get_updates_since" to "requireloginerror", "core_course_get_contents" to "requireloginerror")
        check()
        assertEquals(emptyList(), contentsAsked)
        assertEquals(setOf("1", "2", "3"), readUser(sikola.store, 7, UserKeys.snapshots).keys)
        later(300)
        check()
        assertEquals(listOf(2L, 3L), askedAbout("core_course_get_updates_since"))
        assertEquals(1, sikola.sent.size)
    }

    @Test
    fun aGradeIsReadWhenItIsMarked() = world {
        course(2).marks.single().apply { raw = 87.5; at = serverNow }
        later(300)
        check()
        assertEquals(listOf(2L), gradesAsked)
        assertEquals(emptyList(), contentsAsked)
        val grade = readUser(sikola.store, 7, UserKeys.taskGrades).getValue("21").grade!!
        assertEquals(listOf(GradeKind.GRADED, 87.5, 100.0), listOf(grade.kind, grade.got, grade.max))
    }

    @Test
    fun aGradeTheLecturerStillHidesStaysHidden() = world {
        course(2).marks.single().apply { raw = 87.5; at = serverNow; isHidden = true }
        later(300)
        check()
        assertEquals(GradeKind.NOT_SHOWN, readUser(sikola.store, 7, UserKeys.taskGrades).getValue("21").grade!!.kind)
        assertFalse("87" in sikola.store.data.filterKeys { it.startsWith("u:7:taskGrades") }.toString())
    }

    @Test
    fun gradesThatAreRefusedNeverFailTheCheck() = world {
        course(1).refuses["gradereport_user_get_grade_items"] = "nopermissiontoviewgrades"
        later(HALF_DAY)
        assertEquals(SyncResult.OK, check().status)
        assertEquals(setOf(1L, 2L, 3L), gradesAsked.toSet())
        later(300)
        check(CheckCause.OPENED)
        assertEquals(setOf(2L, 3L), gradesAsked.toSet(), "not every time again")
        assertEquals(3, contentsAsked.size)
    }

    @Test
    fun aNotificationSendsSuloToThatCourse() = world {
        course(3).modules += Module(35, "Tanpa tanda", changedAt = 5)
        notifications += """{"id":50,"subject":"Baru","component":"moodle","eventtype":"coursecontentupdated","timecreated":5,"read":false,"contexturl":null,"customdata":"{\"courseid\":3}"}"""
        check()
        assertEquals(listOf(3L), contentsAsked)
        assertTrue(news().any { it.change.cmId == 35L && it.change.kind == ChangeKind.ADDED })
        later(300)
        check()
        assertEquals(emptyList(), contentsAsked)
    }

    /** SIKOLA's own time counts: a clock two hours ahead would ask for a time that has not come yet. */
    @Test
    fun aWrongClockOnThePhoneMissesNothing() = world {
        phoneAhead = 2 * 3600L
        check(CheckCause.OPENED)
        later(300)
        course(2).modules += Module(25, "Materi baru", changedAt = serverNow)
        later(300)
        check()
        assertEquals(listOf(25L), news().map { it.change.cmId })
    }

    @Test
    fun theWebSessionEndingIsNoReasonToSignIn() = world {
        assertEquals(SyncResult.OK, check().status)
        assertFalse(needsSignIn(sikola.store))
        assertNull(readStatusLine(sikola.store, sikola.clock, isOnline = true, areNotificationsAllowed = true, NativeLimits.gateSettings()))
        sikola.token = null
        later(300)
        check()
        assertTrue(needsSignIn(sikola.store))
        assertEquals(StatusLine.SESSION_EXPIRED, readStatusLine(sikola.store, sikola.clock, isOnline = true, areNotificationsAllowed = true))
        assertEquals(3, readUser(sikola.store, 7, UserKeys.snapshots).size)
    }

    @Test
    fun aServiceThatIsOffIsNotTheEndOfTheToken() = world {
        sikola.serviceOff = true
        check()
        assertTrue(needsSignIn(sikola.store))
        sikola.serviceOff = false
        later(300)
        assertEquals(SyncResult.OK, check().status)
        assertFalse(needsSignIn(sikola.store))
    }

    @Test
    fun nothingIsStoredForAnAccountThatWasDeletedMeanwhile() = world {
        sikola.during = { sikola.store.remove(sikola.store.data.keys.toList()) }
        check()
        assertEquals(emptySet(), sikola.store.data.keys.filter { it.startsWith("u:") }.toSet())
        sikola.during = {}
    }

    @Test
    fun twoOpeningsInARowAreOneCheck() = world {
        check(CheckCause.OPENED)
        later(30)
        assertEquals(SkipReason.FRESH, check(CheckCause.OPENED).reason)
        assertEquals(0, sikola.sent.size)
        assertEquals(SyncResult.OK, check(CheckCause.AFTER_ACTION).status)
    }

    @Test
    fun aDayOfChecksStaysFarBelowTheGuard() = world {
        repeat(24 * 12) { later(300); assertEquals(SyncResult.OK, check().status, "check $it") }
    }
}
