package dev.ikrar.sulo.core.presensi

import dev.ikrar.sulo.core.net.Address
import dev.ikrar.sulo.core.remote.isAttendanceScanAllowed
import dev.ikrar.sulo.core.remote.readRemoteConfig
import dev.ikrar.sulo.core.request.ATTENDANCE_PAGE
import dev.ikrar.sulo.core.request.GateOutcome
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.request.SikolaGate
import dev.ikrar.sulo.core.request.refused
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.token.WebSession
import dev.ikrar.sulo.core.token.WebSessionKind
import dev.ikrar.sulo.core.token.WebSessionNeed
import dev.ikrar.sulo.core.model.RequestSource
import kotlinx.coroutines.withTimeoutOrNull

private const val SCAN_PAGE = "/mod/attendance/attendance.php"

public enum class VisitEnd {
    /** The student closed the page. What is recorded now is for SIKOLA's list to say. */
    CLOSED,
    SIGN_IN,

    /** No connection, SIKOLA struggles, or Sulo waits for it. */
    LATER,

    /** Switched off from afar. */
    OFF,

    /** The course has no attendance on SIKOLA. */
    NO_PAGE,
}

/**
 * "Masukkan kode": SIKOLA's own attendance page of one course, where the student types the code. Sulo opens it after
 * their tap and only watches which address it is on: it reads, fills and presses nothing there.
 */
public class AttendanceVisit(private val gate: SikolaGate, private val webSession: WebSession) {
    /**
     * [show] opens the page of this address and comes back when it is closed, with false when SIKOLA asked to sign in.
     * Until then nothing else asks SIKOLA anything: the page is a request of its own.
     */
    public suspend fun open(courseId: Long, show: suspend (path: String) -> Boolean): VisitEnd {
        val store = gate.store
        val user = currentUser(store) ?: return VisitEnd.SIGN_IN
        if (!isAttendanceScanAllowed(readRemoteConfig(store))) return VisitEnd.OFF
        val cmId = readAttendance(store, user).recap?.rows?.firstOrNull { it.courseId == courseId }?.cmid
            ?: attendanceActivities(readUser(store, user, UserKeys.snapshots))[courseId]
            ?: return VisitEnd.NO_PAGE
        when (webSession.open(WebSessionNeed.ATTENDANCE).kind) {
            WebSessionKind.ALIVE, WebSessionKind.OPENED -> Unit
            WebSessionKind.SIGN_IN -> return VisitEnd.SIGN_IN
            WebSessionKind.LATER -> return VisitEnd.LATER
        }
        var end = VisitEnd.LATER
        gate.logged("attendance-page", tellsSession = false) {
            val reason = gate.closedReason(RequestSource.ATTENDANCE)
            when {
                reason != null -> refused(reason)
                currentUser(store) != user -> GateOutcome(OutcomeKind.ACCOUNT_MISMATCH).also { end = VisitEnd.SIGN_IN }
                else -> {
                    // A page left open and forgotten must not hold everything else for ever.
                    val isStillIn = withTimeoutOrNull(LONGEST_MS) { show("$ATTENDANCE_PAGE?id=$cmId&view=$THIS_WEEK") } ?: true
                    end = if (isStillIn) VisitEnd.CLOSED else VisitEnd.SIGN_IN
                    GateOutcome(if (isStillIn) OutcomeKind.PAGE else OutcomeKind.LOGIN_REQUIRED)
                }
            }
        }
        return end
    }

    public companion object {
        private const val LONGEST_MS = 10 * 60_000L

        /**
         * A code is for a class that is going on, and the whole semester is a long way down. Not the view of one day (1):
         * the practice SIKOLA left the session just opened out of it (28 Dec 2026).
         */
        private const val THIS_WEEK = 2

        /** Of the pages of [origin], only those two may be opened there. */
        public fun mayOpen(url: String, origin: String): Boolean = pathOn(url, origin).let { it == SCAN_PAGE || it == ATTENDANCE_PAGE }

        public fun isLogin(url: String, origin: String): Boolean = pathOn(url, origin).let { it == "/login" || it?.startsWith("/login/") == true }

        private fun pathOn(url: String, origin: String): String? = Address.parse(url)?.takeIf { it.origin == origin }?.path
    }
}
