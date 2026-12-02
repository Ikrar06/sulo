package dev.ikrar.sulo.session

import java.net.URI

/**
 * Where SIKOLA's attendance pages may go inside the scanner's page screen
 * (1.2.0), and what Sulo learns from where it went. Sulo never reads the
 * page: it only watches the address, as the sign-in screen does. Pure, no
 * android.*; unit-tested.
 */
object AttendanceVisit {
    private const val SCAN_PAGE = "/mod/attendance/attendance.php"
    const val VIEW_PAGE = "/mod/attendance/view.php"
    private val NUMBER = Regex("^[1-9][0-9]{0,9}$")

    private fun onSikola(url: String?): URI? {
        val uri = url?.let { runCatching { URI(it) }.getOrNull() } ?: return null
        return if (uri.scheme == "https" && uri.host == Sikola.HOST && (uri.port == -1 || uri.port == 443) && uri.userInfo == null) uri else null
    }

    /**
     * Whether the screen may go to this address: the attendance activity's
     * student pages and nothing else. The login page is not followed: an
     * ended session closes the screen instead (see [isLogin]).
     */
    fun mayOpen(url: String?): Boolean {
        val path = onSikola(url)?.path ?: return false
        return path == SCAN_PAGE || path == VIEW_PAGE
    }

    /** SIKOLA sent the student to sign in: the session Sulo holds has ended. */
    fun isLogin(url: String?): Boolean {
        val path = onSikola(url)?.path ?: return false
        return path == "/login" || path.startsWith("/login/")
    }

    /**
     * The activity id of the attendance page the visit landed on
     * (`view.php?id=<number>`): where SIKOLA sends the student after
     * recording, and also when nothing was recorded. Null anywhere else.
     */
    fun landedOn(url: String?): String? {
        val uri = onSikola(url) ?: return null
        if (uri.path != VIEW_PAGE) return null
        val id = uri.rawQuery?.split('&')?.firstOrNull { it.startsWith("id=") }?.substringAfter('=') ?: return null
        return id.takeIf { NUMBER.matches(it) }
    }

    /** The attendance page of one activity, for typing a code by hand; null for anything but a number. */
    fun viewUrl(cmid: String?): String? = cmid?.takeIf { NUMBER.matches(it) }?.let { "${Sikola.ORIGIN}$VIEW_PAGE?id=$it" }
}
