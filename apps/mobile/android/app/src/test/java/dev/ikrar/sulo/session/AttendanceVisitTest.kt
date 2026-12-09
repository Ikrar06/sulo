package dev.ikrar.sulo.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AttendanceVisitTest {
    private val o = "https://sikola-v2.unhas.ac.id"

    @Test
    fun onlyTheAttendancePagesMayOpen() {
        assertTrue(AttendanceVisit.mayOpen("$o/mod/attendance/attendance.php?qrpass=abc&sessid=7"))
        assertTrue(AttendanceVisit.mayOpen("$o/mod/attendance/attendance.php?sessid=7&sesskey=abc"))
        assertTrue(AttendanceVisit.mayOpen("$o/mod/attendance/view.php?id=12"))
        for (no in listOf(
            "$o/my/", "$o/course/view.php?id=3", "$o/mod/attendance/take.php?id=1", "$o/mod/attendance/manage.php?id=1", "$o/mod/assign/view.php?id=1",
            "$o/login/logout.php?sesskey=abc", "$o/login/index.php", "$o/user/profile.php", "$o/mod/attendance/../../login/logout.php",
            "http://sikola-v2.unhas.ac.id/mod/attendance/view.php?id=1", "https://example.org/mod/attendance/view.php?id=1",
            "https://sikola-v2.unhas.ac.id.example.org/mod/attendance/view.php?id=1", "https://x@sikola-v2.unhas.ac.id/mod/attendance/view.php?id=1",
            "https://sikola-v2.unhas.ac.id:8443/mod/attendance/view.php?id=1", "javascript:alert(1)", "intent://x", "", null,
        )) assertFalse(no.toString(), AttendanceVisit.mayOpen(no))
    }

    @Test
    fun anEndedSessionIsSeenFromTheLoginPage() {
        assertTrue(AttendanceVisit.isLogin("$o/login/index.php"))
        assertFalse(AttendanceVisit.isLogin("$o/mod/attendance/view.php?id=1"))
        assertFalse(AttendanceVisit.isLogin("https://example.org/login/index.php"))
    }

    @Test
    fun theLandingPageNamesItsActivity() {
        assertEquals("12", AttendanceVisit.landedOn("$o/mod/attendance/view.php?id=12"))
        assertEquals("12", AttendanceVisit.landedOn("$o/mod/attendance/view.php?mode=1&id=12"))
        assertNull(AttendanceVisit.landedOn("$o/mod/attendance/view.php"))
        assertNull(AttendanceVisit.landedOn("$o/mod/attendance/view.php?id=abc"))
        assertNull(AttendanceVisit.landedOn("$o/mod/attendance/attendance.php?sessid=7"))
        assertNull(AttendanceVisit.landedOn("https://example.org/mod/attendance/view.php?id=12"))
    }

    @Test
    fun aCodeTypedByHandStartsFromTheActivitysOwnPage() {
        assertEquals("$o/mod/attendance/view.php?id=12", AttendanceVisit.viewUrl("12"))
        for (no in listOf("0", "-1", "1 2", "1&x=2", "abc", "", null)) assertNull(AttendanceVisit.viewUrl(no))
    }

    @Test
    fun aDirectAnswerIsReadFromItsStatusAndAddressOnly() {
        assertEquals(AttendanceVisit.Direct.Landed("12"), AttendanceVisit.direct(303, "$o/mod/attendance/view.php?id=12"))
        assertEquals(AttendanceVisit.Direct.Landed("12"), AttendanceVisit.direct(302, "/mod/attendance/view.php?id=12"))
        assertEquals(AttendanceVisit.Direct.Login, AttendanceVisit.direct(303, "$o/login/index.php"))
        for ((status, to) in listOf(
            200 to null, 200 to "$o/mod/attendance/view.php?id=12", 303 to null, 303 to "https://example.org/mod/attendance/view.php?id=12",
            303 to "$o/mod/attendance/attendance.php?sessid=7", 303 to "$o/my/", 500 to null, 303 to "$o/mod/attendance/view.php?id=0",
        )) assertEquals("$status $to", AttendanceVisit.Direct.ShowPage, AttendanceVisit.direct(status, to))
    }
}
