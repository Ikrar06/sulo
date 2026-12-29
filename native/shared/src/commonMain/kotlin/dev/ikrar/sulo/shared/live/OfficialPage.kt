package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.presensi.AttendanceVisit
import dev.ikrar.sulo.shared.Account

/** SIKOLA's or SIPAKAMASE's own page, for the app's web view. */
public class OfficialPage(private val origin: String, private val account: Account) {
    public val address: String get() = if (account == Account.SIKOLA) "$origin/login/index.php" else "$origin/login"

    /** Nothing else is followed inside Sulo. */
    public fun isHere(url: String?): Boolean = url != null && url.startsWith("$origin/")

    /** The attendance pages a typed code may lead to, and no others. */
    public fun isAttendance(url: String): Boolean = AttendanceVisit.mayOpen(url, origin)
    public fun isLogin(url: String): Boolean = AttendanceVisit.isLogin(url, origin)
    internal fun at(path: String): String = origin + path

    /** Any page there that is not part of signing in. */
    public fun isSignedIn(url: String?): Boolean {
        if (url == null || !isHere(url)) return false
        val path = url.removePrefix(origin).substringBefore('?').substringBefore('#')
        return path != "/login" && !path.startsWith("/login/")
    }
}
