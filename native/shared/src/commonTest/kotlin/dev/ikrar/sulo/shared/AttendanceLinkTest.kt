package dev.ikrar.sulo.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AttendanceLinkTest {
    /** The cases of packages/core/src/sikola/attendance-link-vectors.json, one for one. All codes are made up. */
    private val cases = listOf<Triple<String, String, String?>>(
        Triple("rotating code", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?qrpass=Ab3dEf9hJk2mNp7&sessid=48213", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?qrpass=Ab3dEf9hJk2mNp7&sessid=48213"),
        Triple("session without a password", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?sessid=48213", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?sessid=48213"),
        Triple("parameters in the other order are rebuilt in one order", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?sessid=7&qrpass=hadir", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?qrpass=hadir&sessid=7"),
        Triple("spaces around the text are dropped", "  https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?sessid=7\n", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?sessid=7"),
        Triple("a typed password with a space and a symbol is encoded", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?qrpass=kelas A<1>&sessid=7", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?qrpass=kelas%20A%3C1%3E&sessid=7"),
        Triple("a password with letters outside ASCII is encoded as UTF-8", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?qrpass=kelasé&sessid=7", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?qrpass=kelas%C3%A9&sessid=7"),
        Triple("what is already encoded stays as it is", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?qrpass=a%20b+c=d&sessid=7", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?qrpass=a%20b+c=d&sessid=7"),
        Triple("an empty password counts as none", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?qrpass=&sessid=7", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?sessid=7"),
        Triple("empty", "", null),
        Triple("not a link", "hadir kelas A", null),
        Triple("http", "http://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?sessid=7", null),
        Triple("another host", "https://example.org/mod/attendance/attendance.php?sessid=7", null),
        Triple("a host that only starts like SIKOLA", "https://sikola-v2.unhas.ac.id.example.org/mod/attendance/attendance.php?sessid=7", null),
        Triple("a user part before the host", "https://sikola-v2.unhas.ac.id@example.org/mod/attendance/attendance.php?sessid=7", null),
        Triple("a port", "https://sikola-v2.unhas.ac.id:8443/mod/attendance/attendance.php?sessid=7", null),
        Triple("upper case host is not the constant", "https://SIKOLA-V2.unhas.ac.id/mod/attendance/attendance.php?sessid=7", null),
        Triple("another SIKOLA page", "https://sikola-v2.unhas.ac.id/mod/attendance/view.php?id=7", null),
        Triple("a path that climbs", "https://sikola-v2.unhas.ac.id/mod/attendance/../../login/logout.php?sessid=7", null),
        Triple("the teacher's take page", "https://sikola-v2.unhas.ac.id/mod/attendance/take.php?id=7&sessionid=7", null),
        Triple("no parameters", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php", null),
        Triple("no session", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?qrpass=abc", null),
        Triple("a session that is not a number", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?sessid=7a", null),
        Triple("a session of zero", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?sessid=0", null),
        Triple("a session too long", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?sessid=12345678901", null),
        Triple("an extra parameter", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?sessid=7&sesskey=abc", null),
        Triple("a status slipped in", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?sessid=7&status=1", null),
        Triple("the session twice", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?sessid=7&sessid=8", null),
        Triple("a fragment", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?sessid=7#x", null),
        Triple("a parameter without a value sign", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?sessid", null),
        Triple("a line break inside", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?qrpass=a\nb&sessid=7", null),
        Triple("a password too long", "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?qrpass=aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa&sessid=7", null),
        Triple("javascript", "javascript:alert(1)//https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?sessid=7", null),
    )

    @Test
    fun everySharedCaseIsAnsweredTheSame() = cases.forEach { (name, scanned, url) -> assertEquals(url, AttendanceLink.urlFor(scanned), name) }

    @Test
    fun halfALetterIsRefusedAndAWholeOneIsWrittenAsBytes() {
        val page = "https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php"
        assertNull(AttendanceLink.urlFor("$page?qrpass=a\uD83D&sessid=7"))
        assertEquals("$page?qrpass=%F0%9F%98%B8&sessid=7", AttendanceLink.urlFor("$page?qrpass=\uD83D\uDE38&sessid=7"))
    }
}
